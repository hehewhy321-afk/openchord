package com.music.openchord.desktop.audio

import java.io.Closeable
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** Thrown when no usable `mpv` executable can be found from override, bundle, or `PATH`. */
class MissingMpvException(
    val searchedPaths: List<String>,
) : RuntimeException("mpv binary not found. Searched: ${searchedPaths.joinToString(", ")}")

/** Resolves the `mpv` executable in priority order: user override, bundled app dir, then `PATH`. */
object MpvBinaryResolver {
    /** Returns the first valid `mpv` binary path, or `null` if none exists. */
    fun findBinary(
        overridePath: String?,
        appDir: Path?,
        pathEnv: String,
        isWindows: Boolean,
    ): Path? = candidatePaths(overridePath, appDir, pathEnv, isWindows)
        .firstOrNull { isValidBinary(it, isWindows) }

    /** Lists all candidate paths inspected by [findBinary], in resolution order. */
    fun searchedLocations(
        overridePath: String?,
        appDir: Path?,
        pathEnv: String,
        isWindows: Boolean,
    ): List<String> = candidatePaths(overridePath, appDir, pathEnv, isWindows)
        .map { it.toString() }

    /** Best-effort discovery of the packaged desktop application directory, if running from one. */
    fun defaultAppDir(): Path? {
        val resourcesDir = System.getProperty("compose.application.resources.dir")
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Path.of(it) }.getOrNull() }
        if (resourcesDir != null) return resourcesDir

        val jpackageApp = System.getProperty("jpackage.app-path")
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Path.of(it).parent }.getOrNull() }
        return jpackageApp
    }

    private fun candidatePaths(
        overridePath: String?,
        appDir: Path?,
        pathEnv: String,
        isWindows: Boolean,
    ): List<Path> {
        val candidates = mutableListOf<Path>()
        val exeName = if (isWindows) "mpv.exe" else "mpv"

        overridePath?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            runCatching { Path.of(raw) }.getOrNull()?.let { candidates.add(it) }
        }

        if (appDir != null) {
            candidates.add(appDir.resolve("bin").resolve(exeName))
            candidates.add(appDir.resolve(exeName))
        }

        val separator = if (isWindows) ';' else ':'
        for (entry in pathEnv.split(separator)) {
            val dir = entry.trim().removeSurrounding("\"")
            if (dir.isEmpty()) continue
            runCatching { Path.of(dir).resolve(exeName) }.getOrNull()?.let { candidates.add(it) }
        }

        return candidates
    }

    private fun isValidBinary(path: Path, isWindows: Boolean): Boolean =
        Files.isRegularFile(path) && (isWindows || Files.isExecutable(path))
}

/** Details of a running `mpv` IPC server instance started by [MpvProcessSupervisor]. */
data class LaunchedMpv(
    val endpoint: String,
    val binaryPath: Path,
    val isWindows: Boolean,
)

/**
 * Supervises a dedicated headless `mpv` subprocess in idle JSON-IPC mode.
 *
 * Callers pass [dataDir] directly so the audio package has no coupling to platform path
 * resolution. Closing the supervisor terminates the subprocess and cleans up any Unix socket.
 */
class MpvProcessSupervisor(
    private val dataDir: Path,
    private val overridePath: () -> String? = { null },
    private val appDir: Path? = MpvBinaryResolver.defaultAppDir(),
    private val pathEnv: String = System.getenv("PATH").orEmpty(),
    private val isWindows: Boolean = isWindowsOs(),
    private val processStarter: (List<String>) -> Process = { cmd ->
        ProcessBuilder(cmd)
            .redirectErrorStream(true)
            .start()
    },
) : Closeable {
    private val lock = Any()
    private val instanceSeq = AtomicLong(0L)

    @Volatile
    private var activeProcess: Process? = null

    @Volatile
    private var activeLaunch: LaunchedMpv? = null

    @Volatile
    private var unixSocketPath: Path? = null

    @Volatile
    private var shutdownHook: Thread? = null

    /** Returns `true` if the supervised `mpv` subprocess is currently running. */
    fun isAlive(): Boolean = activeProcess?.isAlive == true

    /**
     * Ensures `mpv` is running in idle IPC mode and returns its connection endpoint.
     *
     * @throws MissingMpvException if no `mpv` binary can be located.
     */
    fun start(): LaunchedMpv = synchronized(lock) {
        val currentProcess = activeProcess
        val currentLaunch = activeLaunch
        if (currentProcess != null && currentProcess.isAlive && currentLaunch != null) {
            return currentLaunch
        }

        val override = overridePath()
        val binary = MpvBinaryResolver.findBinary(override, appDir, pathEnv, isWindows)
            ?: throw MissingMpvException(
                MpvBinaryResolver.searchedLocations(override, appDir, pathEnv, isWindows),
            )

        Files.createDirectories(dataDir)

        val seq = instanceSeq.incrementAndGet()
        val pid = ProcessHandle.current().pid()
        val endpoint = if (isWindows) {
            unixSocketPath = null
            """\\.\pipe\openchord-mpv-$pid-$seq"""
        } else {
            val sock = dataDir.resolve("mpv-$pid-$seq.sock")
            Files.deleteIfExists(sock)
            unixSocketPath = sock
            sock.toAbsolutePath().toString()
        }

        val command = listOf(
            binary.toString(),
            "--no-video",
            "--no-terminal",
            "--idle=yes",
            "--force-window=no",
            "--audio-display=no",
            "--prefetch-playlist=yes",
            "--gapless-audio=weak",
            "--input-ipc-server=$endpoint",
        )

        val process = processStarter(command)
        drainStreamAsync(process.inputStream)

        val launched = LaunchedMpv(
            endpoint = endpoint,
            binaryPath = binary,
            isWindows = isWindows,
        )
        activeProcess = process
        activeLaunch = launched
        installShutdownHook()
        return launched
    }

    override fun close() {
        val process: Process?
        val sockPath: Path?
        val hook: Thread?
        synchronized(lock) {
            process = activeProcess
            activeProcess = null
            activeLaunch = null
            sockPath = unixSocketPath
            unixSocketPath = null
            hook = shutdownHook
            shutdownHook = null
        }

        if (hook != null) {
            runCatching { Runtime.getRuntime().removeShutdownHook(hook) }
        }
        terminateProcess(process)
        if (sockPath != null) {
            runCatching { Files.deleteIfExists(sockPath) }
        }
    }

    private fun installShutdownHook() {
        if (shutdownHook != null) return
        val hook = Thread({
            terminateProcess(activeProcess)
            unixSocketPath?.let { runCatching { Files.deleteIfExists(it) } }
        }, "openchord-mpv-shutdown")
        runCatching {
            Runtime.getRuntime().addShutdownHook(hook)
            shutdownHook = hook
        }
    }

    private fun terminateProcess(process: Process?) {
        if (process == null) return
        if (!process.isAlive) return
        runCatching {
            process.destroy()
            if (!process.waitFor(500, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                process.waitFor(500, TimeUnit.MILLISECONDS)
            }
        }
    }

    private fun drainStreamAsync(stream: InputStream) {
        thread(isDaemon = true, name = "openchord-mpv-output-drain") {
            runCatching {
                stream.use { input ->
                    val buffer = ByteArray(2048)
                    while (input.read(buffer) != -1) {
                        // Discard mpv console output so the OS pipe buffer never stalls mpv.
                    }
                }
            }
        }
    }
}

internal fun isWindowsOs(): Boolean =
    System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)
