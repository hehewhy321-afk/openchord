package com.music.openchord.desktop.os

import java.io.Closeable
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Coordinates single-instance desktop ownership via an OS [FileLock] and a loopback wake socket
 * so launching OpenChord a second time raises the existing window instead of racing over shared caches.
 */
class DesktopInstanceLock private constructor(
    private val channel: FileChannel,
    private val fileLock: FileLock,
    private val serverSocket: ServerSocket?,
    private val portFile: Path,
    private val onFocusRequest: () -> Unit,
) : Closeable {

    private val closed = AtomicBoolean(false)
    private val readyLatch = CountDownLatch(1)

    @Volatile
    private var focusCallback: () -> Unit = onFocusRequest

    private var listenerThread: Thread? = null

    init {
        val socket = serverSocket
        if (socket != null) {
            listenerThread = thread(isDaemon = true, name = "openchord-instance-wake") {
                readyLatch.countDown()
                while (!closed.get() && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    runCatching {
                        client.use { sock ->
                            sock.soTimeout = 1_500
                            val msg = sock.getInputStream().bufferedReader(StandardCharsets.UTF_8).readLine()
                            if (msg == CMD_SHOW) {
                                focusCallback()
                            }
                            sock.getOutputStream().write("OK\n".toByteArray(StandardCharsets.UTF_8))
                            sock.getOutputStream().flush()
                        }
                    }
                }
            }
        } else {
            readyLatch.countDown()
        }
    }

    private fun awaitReady(timeoutMs: Long) {
        runCatching { readyLatch.await(timeoutMs, TimeUnit.MILLISECONDS) }
    }

    /** Updates the callback invoked when another OpenChord launch asks to show/focus this window. */
    fun setFocusHandler(handler: () -> Unit) {
        focusCallback = handler
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { serverSocket?.close() }
        runCatching { Files.deleteIfExists(portFile) }
        runCatching { fileLock.release() }
        runCatching { channel.close() }
    }

    companion object {
        private const val LOCK_FILE = "openchord.lock"
        private const val PORT_FILE = "openchord.port"
        private const val CMD_SHOW = "SHOW"

        /**
         * Attempts to acquire the primary instance lock inside [dataDir].
         *
         * Returns a live [DesktopInstanceLock] if this process is the primary instance, or `null`
         * if another instance already holds the lock (after sending a `SHOW` signal to it).
         */
        fun tryAcquire(
            dataDir: Path,
            onFocusRequest: () -> Unit = {},
        ): DesktopInstanceLock? {
            Files.createDirectories(dataDir)
            val lockFile = dataDir.resolve(LOCK_FILE)
            val portFile = dataDir.resolve(PORT_FILE)
            val channel = FileChannel.open(
                lockFile,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
            )
            val lock = runCatching { channel.tryLock() }.getOrNull()
            if (lock == null) {
                runCatching { channel.close() }
                signalExistingInstance(portFile)
                return null
            }

            val server = runCatching {
                ServerSocket(0, 4, InetAddress.getLoopbackAddress())
            }.getOrNull()
            if (server != null) {
                runCatching { Files.writeString(portFile, server.localPort.toString()) }
            }
            return DesktopInstanceLock(
                channel = channel,
                fileLock = lock,
                serverSocket = server,
                portFile = portFile,
                onFocusRequest = onFocusRequest,
            ).also { it.awaitReady(500L) }
        }

        private fun signalExistingInstance(portFile: Path) {
            val port = runCatching { Files.readString(portFile).trim().toIntOrNull() }.getOrNull() ?: return
            if (port !in 1..65535) return
            repeat(3) { attempt ->
                val ok = runCatching {
                    Socket().use { sock ->
                        sock.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 2_000)
                        sock.soTimeout = 2_000
                        sock.getOutputStream().write("$CMD_SHOW\n".toByteArray(StandardCharsets.UTF_8))
                        sock.getOutputStream().flush()
                        sock.getInputStream().bufferedReader(StandardCharsets.UTF_8).readLine()
                    }
                    true
                }.getOrDefault(false)
                if (ok) return
                if (attempt < 2) {
                    runCatching { Thread.sleep(50L) }
                }
            }
        }
    }
}
