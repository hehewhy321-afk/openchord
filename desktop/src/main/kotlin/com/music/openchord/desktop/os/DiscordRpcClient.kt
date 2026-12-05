package com.music.openchord.desktop.os

import com.music.bitchord.data.discord.DiscordApplication
import com.music.bitchord.data.model.Song
import java.io.Closeable
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Local Discord Rich Presence IPC client speaking Discord's binary socket protocol
 * (`[op: Int32LE, len: Int32LE, utf8Json]`) over `discord-ipc-0..9`.
 *
 * Connects lazily on the first active presence update and degrades into safe no-ops
 * whenever no Discord client is running or the socket drops.
 */
class DiscordRpcClient(
    private val clientId: String = DiscordApplication.ID,
    private val osName: String = System.getProperty("os.name").orEmpty(),
    private val env: Map<String, String> = System.getenv(),
    private val pipePrefix: String = DEFAULT_WINDOWS_PIPE_PREFIX,
) : Closeable {

    private interface RpcTransport : Closeable {
        fun writeAll(bytes: ByteArray)
        fun drainAvailable()
    }

    private class NamedPipeTransport(private val raf: RandomAccessFile) : RpcTransport {
        private val fis = FileInputStream(raf.fd)

        override fun writeAll(bytes: ByteArray) {
            raf.write(bytes)
        }

        override fun drainAvailable() {
            val deadlineNanos = System.nanoTime() + HANDSHAKE_DRAIN_WAIT_NS
            while (System.nanoTime() < deadlineNanos) {
                val available = runCatching { fis.available() }.getOrDefault(0)
                if (available > 0) {
                    val buf = ByteArray(minOf(available, 4096))
                    raf.read(buf, 0, buf.size)
                    return
                }
                Thread.sleep(5L)
            }
        }

        override fun close() {
            runCatching { raf.close() }
        }
    }

    private class UnixSocketTransport(private val channel: SocketChannel) : RpcTransport {
        override fun writeAll(bytes: ByteArray) {
            val buf = ByteBuffer.wrap(bytes)
            while (buf.hasRemaining()) {
                channel.write(buf)
            }
        }

        override fun drainAvailable() {
            val wasBlocking = channel.isBlocking
            try {
                channel.configureBlocking(false)
                val buf = ByteBuffer.allocate(4096)
                val deadlineNanos = System.nanoTime() + HANDSHAKE_DRAIN_WAIT_NS
                while (System.nanoTime() < deadlineNanos) {
                    buf.clear()
                    val read = channel.read(buf)
                    if (read > 0 || read < 0) return
                    Thread.sleep(5L)
                }
            } finally {
                runCatching { channel.configureBlocking(wasBlocking) }
            }
        }

        override fun close() {
            runCatching { channel.close() }
        }
    }

    private val lock = Any()
    private val closed = AtomicBoolean(false)

    @Volatile
    private var transport: RpcTransport? = null

    val isConnected: Boolean
        get() = !closed.get() && transport != null

    /**
     * Encodes a Discord IPC frame as `[op: Int32LE, len: Int32LE, payloadUtf8Bytes]`.
     */
    fun encodeFrame(op: Int, json: String): ByteArray {
        val payload = json.toByteArray(StandardCharsets.UTF_8)
        return ByteBuffer.allocate(8 + payload.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(op)
            .putInt(payload.size)
            .put(payload)
            .array()
    }

    /**
     * Publishes or updates the active listening presence. Passing `null` for [song]
     * clears any existing activity without initiating a new connection if disconnected.
     */
    fun updatePresence(
        song: Song?,
        isPlaying: Boolean,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
    ) {
        if (closed.get()) return
        if (song == null) {
            clearPresence()
            return
        }

        synchronized(lock) {
            if (closed.get()) return
            val active = ensureConnectedLocked() ?: return
            val payload = buildSetActivityPayload(
                song = song,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
            )
            sendFrameLocked(active, OP_FRAME, payload.toString())
        }
    }

    /**
     * Clears the current Discord activity if a connection is active.
     */
    fun clearPresence() {
        synchronized(lock) {
            if (closed.get()) return
            val active = transport ?: return
            val payload = buildJsonObject {
                put("cmd", "SET_ACTIVITY")
                putJsonObject("args") {
                    put("pid", currentPid())
                    put("activity", JsonNull)
                }
                put("nonce", UUID.randomUUID().toString())
            }
            sendFrameLocked(active, OP_FRAME, payload.toString())
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(lock) {
            val active = transport ?: return
            runCatching {
                active.writeAll(encodeFrame(OP_CLOSE, """{"v":1,"client_id":"$clientId"}"""))
            }
            runCatching { active.close() }
            transport = null
        }
    }

    private fun ensureConnectedLocked(): RpcTransport? {
        transport?.let { return it }
        if (closed.get()) return null

        val isWindows = osName.contains("windows", ignoreCase = true)
        val candidates = if (isWindows) {
            (0..9).map { "$pipePrefix$it" }
        } else {
            candidateUnixSockets()
        }

        for (candidate in candidates) {
            val opened = if (isWindows) {
                openWindowsPipe(candidate)
            } else {
                openUnixSocket(Path.of(candidate))
            } ?: continue

            val handshakeOk = runCatching {
                val handshake = buildJsonObject {
                    put("v", 1)
                    put("client_id", clientId)
                }.toString()
                opened.writeAll(encodeFrame(OP_HANDSHAKE, handshake))
                opened.drainAvailable()
            }.isSuccess

            if (handshakeOk) {
                transport = opened
                return opened
            }
            runCatching { opened.close() }
        }
        return null
    }

    private fun openWindowsPipe(pipePath: String): RpcTransport? =
        runCatching {
            NamedPipeTransport(RandomAccessFile(pipePath, "rw"))
        }.getOrNull()

    private fun openUnixSocket(path: Path): RpcTransport? {
        if (!Files.exists(path)) return null
        var channel: SocketChannel? = null
        return try {
            channel = SocketChannel.open(StandardProtocolFamily.UNIX)
            channel.connect(UnixDomainSocketAddress.of(path))
            UnixSocketTransport(channel)
        } catch (_: Throwable) {
            runCatching { channel?.close() }
            null
        }
    }

    private fun candidateUnixSockets(): List<String> {
        val dirs = linkedSetOf<String>()
        val xdg = env["XDG_RUNTIME_DIR"]?.trim()?.takeIf { it.isNotEmpty() }
        if (xdg != null) {
            dirs += xdg
            dirs += "$xdg/app/com.discordapp.Discord"
            dirs += "$xdg/snap.discord"
        }
        dirs += "/tmp"
        val out = ArrayList<String>(dirs.size * 10)
        for (dir in dirs) {
            val clean = dir.trimEnd('/')
            for (index in 0..9) {
                out += "$clean/discord-ipc-$index"
            }
        }
        return out
    }

    private fun sendFrameLocked(active: RpcTransport, op: Int, json: String) {
        try {
            active.writeAll(encodeFrame(op, json))
        } catch (_: IOException) {
            runCatching { active.close() }
            transport = null
        } catch (_: Throwable) {
            runCatching { active.close() }
            transport = null
        }
    }

    private fun buildSetActivityPayload(
        song: Song,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
    ): JsonObject {
        val title = sanitizePresenceText(song.title).ifEmpty { "Unknown Track" }
        val artist = sanitizePresenceText(song.artist).ifEmpty { "Unknown Artist" }
        val album = song.albumName?.let(::sanitizePresenceText)?.takeIf { it.isNotEmpty() }
        val largeImage = song.thumbnailUrl?.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }

        return buildJsonObject {
            put("cmd", "SET_ACTIVITY")
            putJsonObject("args") {
                put("pid", currentPid())
                putJsonObject("activity") {
                    put("type", ACTIVITY_TYPE_LISTENING)
                    put("details", title)
                    put("state", if (isPlaying) "by $artist" else "by $artist (Paused)")
                    if (isPlaying && durationMs > 0L) {
                        val nowMs = System.currentTimeMillis()
                        val startMs = (nowMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
                        val endMs = startMs + durationMs
                        putJsonObject("timestamps") {
                            put("start", startMs)
                            put("end", endMs)
                        }
                    }
                    putJsonObject("assets") {
                        if (largeImage != null) {
                            put("large_image", largeImage)
                        }
                        put("large_text", album ?: "OpenChord")
                        put("small_text", if (isPlaying) "Playing" else "Paused")
                    }
                }
            }
            put("nonce", UUID.randomUUID().toString())
        }
    }

    private fun sanitizePresenceText(raw: String): String {
        val trimmed = raw.trim().take(128)
        return when {
            trimmed.isEmpty() -> ""
            trimmed.length == 1 -> "$trimmed "
            else -> trimmed
        }
    }

    private fun currentPid(): Int =
        runCatching { ProcessHandle.current().pid().toInt() }.getOrDefault(1)

    companion object {
        const val OP_HANDSHAKE = 0
        const val OP_FRAME = 1
        const val OP_CLOSE = 2
        private const val ACTIVITY_TYPE_LISTENING = 2
        private const val DEFAULT_WINDOWS_PIPE_PREFIX = """\\.\pipe\discord-ipc-"""
        private const val HANDSHAKE_DRAIN_WAIT_NS = 50_000_000L
    }
}
