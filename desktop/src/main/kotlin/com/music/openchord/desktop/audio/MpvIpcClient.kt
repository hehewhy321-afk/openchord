package com.music.openchord.desktop.audio

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.ByteChannel
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Asynchronous unsolicited notifications emitted by `mpv` over JSON-IPC. */
sealed interface MpvEvent {
    data class PropertyChange(
        val id: Int,
        val name: String,
        val data: JsonElement?,
    ) : MpvEvent

    data class EndFile(
        val reason: String,
        val error: String? = null,
    ) : MpvEvent

    data object Shutdown : MpvEvent
}

/** Raised when an `mpv` IPC command fails or the IPC channel closes unexpectedly. */
class MpvIpcException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

/** Minimal IPC session contract implemented by [MpvIpcClient] and test doubles. */
interface MpvIpcSession : Closeable {
    val events: SharedFlow<MpvEvent>
    suspend fun sendCommand(vararg args: JsonElement): JsonElement
    suspend fun observeProperty(id: Int, name: String)
}

/**
 * Cross-platform `mpv` JSON-IPC client supporting Linux Unix domain sockets,
 * Windows named pipes (`\\.\pipe\...` via [RandomAccessFile]), and generic
 * stream/channel transports for offline testing.
 */
class MpvIpcClient(
    private val externalScope: CoroutineScope? = null,
) : MpvIpcSession {

    private interface IpcTransport : Closeable {
        /** Reads up to `buffer.size` bytes; returns `-1` on EOF or `0` if non-blocking poll has no data yet. */
        fun readChunk(buffer: ByteArray): Int
        fun writeAll(bytes: ByteArray)
    }

    private class StreamTransport(
        private val input: InputStream,
        private val output: OutputStream,
    ) : IpcTransport {
        override fun readChunk(buffer: ByteArray): Int = input.read(buffer)

        override fun writeAll(bytes: ByteArray) {
            output.write(bytes)
            output.flush()
        }

        override fun close() {
            runCatching { input.close() }
            runCatching { output.close() }
        }
    }

    private class ChannelTransport(
        private val channel: ByteChannel,
        private val closeable: Closeable = channel,
    ) : IpcTransport {
        override fun readChunk(buffer: ByteArray): Int =
            channel.read(ByteBuffer.wrap(buffer))

        override fun writeAll(bytes: ByteArray) {
            val buf = ByteBuffer.wrap(bytes)
            while (buf.hasRemaining()) {
                channel.write(buf)
            }
        }

        override fun close() {
            runCatching { closeable.close() }
        }
    }

    /**
     * Windows named-pipe transport using [RandomAccessFile].
     *
     * Synchronous Win32 pipe handles serialize concurrent `ReadFile` and `WriteFile` calls,
     * so we check `FileInputStream(fd).available()` (`PeekNamedPipe` in OpenJDK) under
     * [pipeLock] before reading, preventing `writeAll` from blocking behind an idle read.
     */
    private class NamedPipeTransport(
        private val raf: RandomAccessFile,
    ) : IpcTransport {
        private val fis = FileInputStream(raf.fd)
        private val pipeLock = Any()

        override fun readChunk(buffer: ByteArray): Int = synchronized(pipeLock) {
            val available = fis.available()
            if (available <= 0) return 0
            raf.read(buffer, 0, minOf(available, buffer.size))
        }

        override fun writeAll(bytes: ByteArray) = synchronized(pipeLock) {
            raf.write(bytes)
        }

        override fun close() {
            runCatching { raf.close() }
        }
    }

    private val ownedScope: CoroutineScope? =
        if (externalScope == null) CoroutineScope(SupervisorJob() + Dispatchers.IO) else null
    private val scope: CoroutineScope = externalScope ?: ownedScope!!

    private val json = Json { ignoreUnknownKeys = true }
    private val writeMutex = Mutex()
    private val nextRequestId = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<JsonElement>>()
    private val closed = AtomicBoolean(false)

    private val _events = MutableSharedFlow<MpvEvent>(
        replay = 0,
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()

    @Volatile
    private var transport: IpcTransport? = null

    @Volatile
    private var readerJob: Job? = null

    /** Connects to an `mpv` IPC endpoint (Windows named pipe or Linux Unix domain socket). */
    suspend fun connect(
        endpoint: String,
        isWindows: Boolean = isWindowsOs(),
        timeoutMs: Long = 5_000L,
        isProcessAlive: () -> Boolean = { true },
    ) {
        check(!closed.get()) { "MpvIpcClient is already closed" }
        val connectedTransport = withContext(Dispatchers.IO) {
            val deadlineNanos = System.nanoTime() + timeoutMs * 1_000_000L
            var lastError: Throwable? = null
            while (System.nanoTime() < deadlineNanos && isProcessAlive()) {
                try {
                    return@withContext if (isWindows) {
                        NamedPipeTransport(RandomAccessFile(endpoint, "rw"))
                    } else {
                        val channel = SocketChannel.open(StandardProtocolFamily.UNIX)
                        try {
                            channel.connect(UnixDomainSocketAddress.of(Path.of(endpoint)))
                            ChannelTransport(channel)
                        } catch (t: Throwable) {
                            runCatching { channel.close() }
                            throw t
                        }
                    }
                } catch (e: IOException) {
                    lastError = e
                    delay(25L)
                }
            }
            throw MpvIpcException(
                "Timed out connecting to mpv IPC endpoint '$endpoint'",
                lastError,
            )
        }
        startWithTransport(connectedTransport)
    }

    /** Attaches raw streams and starts the background IPC reader loop. */
    fun attachStreams(input: InputStream, output: OutputStream) {
        startWithTransport(StreamTransport(input, output))
    }

    /** Attaches a [ByteChannel] (such as a [SocketChannel]) and starts the IPC reader loop. */
    fun attachChannel(channel: ByteChannel, closeable: Closeable = channel) {
        startWithTransport(ChannelTransport(channel, closeable))
    }

    override suspend fun sendCommand(vararg args: JsonElement): JsonElement {
        val activeTransport = transport
            ?: throw MpvIpcException("IPC client is not connected")
        if (closed.get()) throw MpvIpcException("IPC connection closed")

        val requestId = nextRequestId.getAndIncrement()
        val deferred = CompletableDeferred<JsonElement>()
        pending[requestId] = deferred

        val payload = JsonObject(
            mapOf(
                "command" to JsonArray(args.toList()),
                "request_id" to JsonPrimitive(requestId),
            ),
        )
        val wireBytes = (json.encodeToString(JsonObject.serializer(), payload) + "\n")
            .toByteArray(StandardCharsets.UTF_8)

        try {
            writeMutex.withLock {
                if (closed.get()) throw MpvIpcException("IPC connection closed")
                withContext(Dispatchers.IO) {
                    activeTransport.writeAll(wireBytes)
                }
            }
        } catch (t: Throwable) {
            pending.remove(requestId)
            throw if (t is MpvIpcException) t else MpvIpcException("Failed writing mpv IPC command", t)
        }

        return try {
            deferred.await()
        } finally {
            pending.remove(requestId)
        }
    }

    override suspend fun observeProperty(id: Int, name: String) {
        sendCommand(
            JsonPrimitive("observe_property"),
            JsonPrimitive(id),
            JsonPrimitive(name),
        )
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        failAllPending("IPC connection closed")
        readerJob?.cancel()
        readerJob = null
        transport?.close()
        transport = null
        ownedScope?.cancel()
    }

    private fun startWithTransport(newTransport: IpcTransport) {
        check(transport == null) { "Transport already attached" }
        check(!closed.get()) { "MpvIpcClient is already closed" }
        transport = newTransport
        readerJob = scope.launch(Dispatchers.IO) {
            readLoop(newTransport)
        }
    }

    private suspend fun CoroutineScope.readLoop(activeTransport: IpcTransport) {
        val readBuffer = ByteArray(4096)
        val lineBuffer = ByteArrayOutputStream()
        var idlePolls = 0

        try {
            while (isActive && !closed.get()) {
                val readCount = activeTransport.readChunk(readBuffer)
                when {
                    readCount < 0 -> break
                    readCount == 0 -> {
                        idlePolls++
                        val backoffMs = if (idlePolls < 10) 2L else 10L
                        delay(backoffMs)
                    }
                    else -> {
                        idlePolls = 0
                        consumeBytes(readBuffer, readCount, lineBuffer)
                    }
                }
            }
        } catch (_: Throwable) {
            // Transport closed or broken pipe; handled in finally.
        } finally {
            failAllPending("IPC connection closed")
        }
    }

    private fun consumeBytes(
        buffer: ByteArray,
        length: Int,
        lineBuffer: ByteArrayOutputStream,
    ) {
        for (i in 0 until length) {
            val b = buffer[i]
            if (b == '\n'.code.toByte()) {
                val raw = lineBuffer.toByteArray()
                lineBuffer.reset()
                val trimmedLen = if (raw.isNotEmpty() && raw[raw.size - 1] == '\r'.code.toByte()) {
                    raw.size - 1
                } else {
                    raw.size
                }
                if (trimmedLen > 0) {
                    val line = String(raw, 0, trimmedLen, StandardCharsets.UTF_8)
                    handleLine(line)
                }
            } else {
                lineBuffer.write(b.toInt())
            }
        }
    }

    private fun handleLine(line: String) {
        if (line.isBlank()) return
        val obj = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull() ?: return

        val requestId = obj["request_id"]?.jsonPrimitive?.intOrNull
        if (requestId != null) {
            val deferred = pending.remove(requestId) ?: return
            val error = obj["error"]?.jsonPrimitive?.contentOrNull
            if (error != null && error != "success") {
                deferred.completeExceptionally(
                    MpvIpcException("mpv error ($error) for request $requestId"),
                )
            } else {
                deferred.complete(obj["data"] ?: JsonNull)
            }
            return
        }

        val eventName = obj["event"]?.jsonPrimitive?.contentOrNull ?: return
        when (eventName) {
            "property-change" -> {
                val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return
                _events.tryEmit(MpvEvent.PropertyChange(id = id, name = name, data = obj["data"]))
            }
            "end-file" -> {
                val reason = obj["reason"]?.jsonPrimitive?.contentOrNull ?: "unknown"
                val fileError = obj["file_error"]?.jsonPrimitive?.contentOrNull
                _events.tryEmit(MpvEvent.EndFile(reason = reason, error = fileError))
            }
            "shutdown" -> {
                _events.tryEmit(MpvEvent.Shutdown)
            }
        }
    }

    private fun failAllPending(reason: String) {
        val entries = pending.entries.toList()
        for ((id, deferred) in entries) {
            if (pending.remove(id, deferred)) {
                deferred.completeExceptionally(MpvIpcException(reason))
            }
        }
    }

    companion object {
        /** Connects to an active `mpv` IPC server and returns a ready client. */
        suspend fun connect(
            endpoint: String,
            isWindows: Boolean = isWindowsOs(),
            timeoutMs: Long = 5_000L,
            isProcessAlive: () -> Boolean = { true },
            scope: CoroutineScope? = null,
        ): MpvIpcClient = MpvIpcClient(scope).apply {
            connect(endpoint, isWindows, timeoutMs, isProcessAlive)
        }

        /** Wraps a pair of streams (useful for unit tests and pipe adapters). */
        fun fromStreams(
            input: InputStream,
            output: OutputStream,
            scope: CoroutineScope? = null,
        ): MpvIpcClient = MpvIpcClient(scope).apply {
            attachStreams(input, output)
        }

        /** Wraps a [ByteChannel] such as a [SocketChannel]. */
        fun fromChannel(
            channel: ByteChannel,
            closeable: Closeable = channel,
            scope: CoroutineScope? = null,
        ): MpvIpcClient = MpvIpcClient(scope).apply {
            attachChannel(channel, closeable)
        }
    }
}
