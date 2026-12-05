package com.music.openchord.desktop.audio

import java.io.ByteArrayOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MpvIpcClientTest {

    @Test
    fun `binary resolver prefers override then bundled then PATH and returns null when missing`() {
        val tempRoot = Files.createTempDirectory("mpv-resolver-test")
        try {
            val overrideFile = tempRoot.resolve("custom/mpv.exe").also {
                Files.createDirectories(it.parent)
                Files.writeString(it, "override")
                it.toFile().setExecutable(true)
            }
            val appDir = tempRoot.resolve("app").also {
                val bin = it.resolve("bin")
                Files.createDirectories(bin)
                val bundled = bin.resolve("mpv.exe")
                Files.writeString(bundled, "bundled")
                bundled.toFile().setExecutable(true)
            }
            val pathDir = tempRoot.resolve("pathbin").also {
                Files.createDirectories(it)
                val pathBin = it.resolve("mpv.exe")
                Files.writeString(pathBin, "path")
                pathBin.toFile().setExecutable(true)
            }

            // 1. Override wins over bundled and PATH
            val resolvedOverride = MpvBinaryResolver.findBinary(
                overridePath = overrideFile.toString(),
                appDir = appDir,
                pathEnv = pathDir.toString(),
                isWindows = true,
            )
            assertEquals(overrideFile, resolvedOverride)

            // 2. Missing override falls back to bundled appDir/bin/mpv.exe
            val resolvedBundled = MpvBinaryResolver.findBinary(
                overridePath = tempRoot.resolve("nonexistent.exe").toString(),
                appDir = appDir,
                pathEnv = pathDir.toString(),
                isWindows = true,
            )
            assertEquals(appDir.resolve("bin/mpv.exe"), resolvedBundled)

            // 3. Missing override & bundled falls back to PATH (Linux colon-separated)
            // Use a relative path so Windows drive letters ('C:') do not collide with ':' separator.
            val linuxPathDir = Files.createDirectories(
                Path.of("build/tmp/mpv-linux-path-${System.nanoTime()}"),
            )
            try {
                val linuxBin = linuxPathDir.resolve("mpv")
                Files.writeString(linuxBin, "linux")
                linuxBin.toFile().setExecutable(true)
                val resolvedPath = MpvBinaryResolver.findBinary(
                    overridePath = null,
                    appDir = tempRoot.resolve("empty-app"),
                    pathEnv = "/does/not/exist:$linuxPathDir",
                    isWindows = false,
                )
                assertEquals(linuxBin, resolvedPath)
            } finally {
                linuxPathDir.toFile().deleteRecursively()
            }

            // 4. Nothing exists -> returns null without crashing
            val missing = MpvBinaryResolver.findBinary(
                overridePath = null,
                appDir = tempRoot.resolve("empty-app"),
                pathEnv = "/does/not/exist",
                isWindows = true,
            )
            assertNull(missing)
        } finally {
            tempRoot.toFile().deleteRecursively()
        }
    }

    @Test
    fun `process supervisor throws MissingMpvException when mpv absent and launches expected flags when present`() {
        val tempRoot = Files.createTempDirectory("mpv-supervisor-test")
        try {
            val missingSupervisor = MpvProcessSupervisor(
                dataDir = tempRoot.resolve("data"),
                overridePath = { null },
                appDir = tempRoot.resolve("no-app"),
                pathEnv = "",
                isWindows = false,
            )
            try {
                missingSupervisor.start()
                fail("Expected MissingMpvException")
            } catch (e: MissingMpvException) {
                assertTrue(e.searchedPaths.isNotEmpty())
            }

            val fakeBin = tempRoot.resolve("bin/mpv").also {
                Files.createDirectories(it.parent)
                Files.writeString(it, "fake")
                it.toFile().setExecutable(true)
            }
            var capturedCommand: List<String>? = null
            val fakeProcess = FakeProcess()
            val supervisor = MpvProcessSupervisor(
                dataDir = tempRoot.resolve("data"),
                overridePath = { fakeBin.toString() },
                appDir = null,
                pathEnv = "",
                isWindows = false,
                processStarter = { cmd ->
                    capturedCommand = cmd
                    fakeProcess
                },
            )
            val launched = supervisor.start()
            val cmd = capturedCommand
            assertNotNull(cmd)
            assertEquals(fakeBin.toString(), cmd!![0])
            assertTrue(cmd.contains("--no-video"))
            assertTrue(cmd.contains("--no-terminal"))
            assertTrue(cmd.contains("--idle=yes"))
            assertTrue(cmd.contains("--force-window=no"))
            assertTrue(cmd.contains("--audio-display=no"))
            assertTrue(cmd.contains("--prefetch-playlist=yes"))
            assertTrue(cmd.contains("--gapless-audio=weak"))
            assertTrue(cmd.any { it == "--input-ipc-server=${launched.endpoint}" })

            supervisor.close()
            assertTrue(fakeProcess.destroyed)
        } finally {
            tempRoot.toFile().deleteRecursively()
        }
    }

    @Test
    fun `process supervisor switches between headless no-video and wid video mode with fallback`() {
        val tempRoot = Files.createTempDirectory("mpv-supervisor-video-test")
        try {
            val fakeBin = tempRoot.resolve("bin/mpv").also {
                Files.createDirectories(it.parent)
                Files.writeString(it, "fake")
                it.toFile().setExecutable(true)
            }
            val capturedCommands = mutableListOf<List<String>>()
            var failVideoLaunch = false
            val supervisor = MpvProcessSupervisor(
                dataDir = tempRoot.resolve("data"),
                overridePath = { fakeBin.toString() },
                appDir = null,
                pathEnv = "",
                isWindows = false,
                processStarter = { cmd ->
                    capturedCommands += cmd
                    if (failVideoLaunch && cmd.any { it.startsWith("--wid=") }) {
                        throw IllegalStateException("X11 BadWindow")
                    }
                    FakeProcess()
                },
            )

            // Starts headless by default
            val headless = supervisor.start()
            assertNull(headless.videoWid)
            assertTrue(capturedCommands.last().contains("--no-video"))

            // Restarts with --wid=987654 and omits --no-video
            val videoLaunch = supervisor.restartForVideo(987654L)
            assertEquals(987654L, videoLaunch.videoWid)
            val videoCmd = capturedCommands.last()
            assertTrue(videoCmd.contains("--wid=987654"))
            assertFalse(videoCmd.contains("--no-video"))

            // Detaching video restarts back in --no-video mode
            val detached = supervisor.restartForVideo(null)
            assertNull(detached.videoWid)
            assertTrue(capturedCommands.last().contains("--no-video"))

            // Failed video launch falls back gracefully to --no-video
            failVideoLaunch = true
            val fallback = supervisor.restartForVideo(112233L)
            assertNull(fallback.videoWid)
            assertTrue(capturedCommands.last().contains("--no-video"))

            supervisor.close()
        } finally {
            tempRoot.toFile().deleteRecursively()
        }
    }

    @Test(timeout = 10_000L)
    fun `ipc client handles fragmented utf8 reads CRLF multi-line chunks and interleaved events`(): Unit = runBlocking {
        val clientToServer = PipedOutputStream()
        val serverReads = PipedInputStream(clientToServer, 8192)
        val serverToClient = PipedOutputStream()
        val clientReads = PipedInputStream(serverToClient, 8192)

        val client = MpvIpcClient.fromStreams(clientReads, clientToServer)
        try {
            val collectedEvents = mutableListOf<MpvEvent>()
            val eventJob = launch {
                client.events.take(3).toList(collectedEvents)
            }
            // Give collector a moment to subscribe
            delay(30)

            val serverJob = async(Dispatchers.IO) {
                val outboundLine = readLineBlocking(serverReads)
                val parsedRequest = Json.parseToJsonElement(outboundLine).jsonObject
                val reqId = parsedRequest["request_id"]!!.jsonPrimitive.content.toInt()

                // Send fragmented CRLF + multi-line payload with interleaved unsolicited events and UTF-8 title
                val frame1 = "{\"event\":\"property-change\",\"id\":1,\"name\":\"time-pos\",\"data\":42.5}\r\n" +
                    "{\"event\":\"end-file\",\"reason\":\"eof\"}\n" +
                    "{\"data\":\"Track — 🎵\","
                val frame2 = "\"request_id\":$reqId,\"error\":\"success\"}\r\n" +
                    "{\"event\":\"shutdown\"}\r\n"

                val bytes1 = frame1.toByteArray(StandardCharsets.UTF_8)
                // Split right inside the multibyte emoji in frame1!
                val splitAt = bytes1.size - 12
                serverToClient.write(bytes1, 0, splitAt)
                serverToClient.flush()
                delay(20)
                serverToClient.write(bytes1, splitAt, bytes1.size - splitAt)
                serverToClient.flush()
                delay(20)
                serverToClient.write(frame2.toByteArray(StandardCharsets.UTF_8))
                serverToClient.flush()
            }

            val result = withTimeout(3_000) {
                client.sendCommand(JsonPrimitive("get_property"), JsonPrimitive("media-title"))
            }
            assertEquals("Track — 🎵", result.jsonPrimitive.content)

            withTimeout(3_000) {
                serverJob.await()
                eventJob.join()
            }
            assertEquals(3, collectedEvents.size)
            val prop = collectedEvents[0] as MpvEvent.PropertyChange
            assertEquals(1, prop.id)
            assertEquals("time-pos", prop.name)
            assertEquals(42.5, prop.data!!.jsonPrimitive.content.toDouble(), 0.001)
            val endFile = collectedEvents[1] as MpvEvent.EndFile
            assertEquals("eof", endFile.reason)
            assertTrue(collectedEvents[2] is MpvEvent.Shutdown)
        } finally {
            client.close()
        }
    }

    @Test(timeout = 10_000L)
    fun `ipc client escapes special characters cleanly and reports mpv error replies`(): Unit = runBlocking {
        val clientToServer = PipedOutputStream()
        val serverReads = PipedInputStream(clientToServer, 8192)
        val serverToClient = PipedOutputStream()
        val clientReads = PipedInputStream(serverToClient, 8192)

        val client = MpvIpcClient.fromStreams(clientReads, clientToServer)
        try {
            val trickyValue = "Song \"Test\" [Live] \\ C:/a\nnextline — 日本語"
            val serverJob = async(Dispatchers.IO) {
                val line1 = readLineBlocking(serverReads)
                val req1 = Json.parseToJsonElement(line1).jsonObject
                assertEquals(trickyValue, req1["command"]!!.jsonArray[1].jsonPrimitive.content)
                val req1Id = req1["request_id"]!!.jsonPrimitive.content.toInt()
                serverToClient.write("{\"data\":null,\"request_id\":$req1Id,\"error\":\"success\"}\n".toByteArray())
                serverToClient.flush()

                val line2 = readLineBlocking(serverReads)
                val req2Id = Json.parseToJsonElement(line2).jsonObject["request_id"]!!.jsonPrimitive.content.toInt()
                serverToClient.write("{\"request_id\":$req2Id,\"error\":\"property not found\"}\n".toByteArray())
                serverToClient.flush()
            }

            withTimeout(3_000) {
                client.sendCommand(
                    JsonPrimitive("loadfile"),
                    JsonPrimitive(trickyValue),
                    JsonPrimitive("replace"),
                )
            }

            try {
                withTimeout(3_000) {
                    client.sendCommand(JsonPrimitive("get_property"), JsonPrimitive("bad-prop"))
                }
                fail("Expected MpvIpcException for error reply")
            } catch (e: MpvIpcException) {
                assertTrue(e.message!!.contains("property not found"))
            }
            serverJob.await()
        } finally {
            client.close()
        }
    }

    @Test(timeout = 10_000L)
    fun `ipc client works over SocketChannel transport`(): Unit = runBlocking {
        val server = ServerSocketChannel.open().apply {
            bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
        }
        val port = (server.localAddress as InetSocketAddress).port
        val serverJob = async(Dispatchers.IO) {
            server.accept().use { accepted ->
                val buf = ByteBuffer.allocate(4096)
                val out = ByteArrayOutputStream()
                while (true) {
                    buf.clear()
                    val n = accepted.read(buf)
                    if (n <= 0) break
                    out.write(buf.array(), 0, n)
                    if (out.toByteArray().contains('\n'.code.toByte())) break
                }
                val req = Json.parseToJsonElement(out.toString(StandardCharsets.UTF_8).trim()).jsonObject
                val id = req["request_id"]!!.jsonPrimitive.content.toInt()
                val reply = "{\"data\":100,\"request_id\":$id,\"error\":\"success\"}\n"
                accepted.write(ByteBuffer.wrap(reply.toByteArray(StandardCharsets.UTF_8)))
            }
        }

        val clientChannel = SocketChannel.open(InetSocketAddress(InetAddress.getLoopbackAddress(), port))
        val client = MpvIpcClient.fromChannel(clientChannel)
        try {
            val result = withTimeout(3_000) {
                client.sendCommand(JsonPrimitive("get_property"), JsonPrimitive("volume"))
            }
            assertEquals("100", result.jsonPrimitive.content)
            serverJob.await()
        } finally {
            client.close()
            server.close()
        }
    }

    @Test(timeout = 10_000L)
    fun `ipc client connects over UnixDomainSocketAddress`(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("mpv-unix-sock")
        val sockPath = tempDir.resolve("test.sock")
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).apply {
            bind(UnixDomainSocketAddress.of(sockPath))
        }
        val serverJob = async(Dispatchers.IO) {
            server.accept().use { accepted ->
                val buf = ByteBuffer.allocate(4096)
                val out = ByteArrayOutputStream()
                while (true) {
                    buf.clear()
                    val n = accepted.read(buf)
                    if (n <= 0) break
                    out.write(buf.array(), 0, n)
                    if (out.toByteArray().contains('\n'.code.toByte())) break
                }
                val req = Json.parseToJsonElement(out.toString(StandardCharsets.UTF_8).trim()).jsonObject
                val id = req["request_id"]!!.jsonPrimitive.content.toInt()
                val reply = "{\"data\":\"ok\",\"request_id\":$id,\"error\":\"success\"}\n"
                accepted.write(ByteBuffer.wrap(reply.toByteArray(StandardCharsets.UTF_8)))
            }
        }

        val client = MpvIpcClient.connect(
            endpoint = sockPath.toString(),
            isWindows = false,
            timeoutMs = 2_000L,
        )
        try {
            val result = withTimeout(3_000) {
                client.sendCommand(JsonPrimitive("get_property"), JsonPrimitive("idle-active"))
            }
            assertEquals("ok", result.jsonPrimitive.content)
            serverJob.await()
        } finally {
            client.close()
            server.close()
            tempDir.toFile().deleteRecursively()
        }
    }

    private fun readLineBlocking(input: PipedInputStream): String {
        val bytes = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1 || b == '\n'.code) break
            bytes.write(b)
        }
        return bytes.toString(StandardCharsets.UTF_8)
    }

    private class FakeProcess : Process() {
        @Volatile
        var destroyed: Boolean = false
        private val emptyIn = PipedInputStream()
        private val emptyOut = ByteArrayOutputStream()

        override fun getOutputStream() = emptyOut
        override fun getInputStream() = emptyIn
        override fun getErrorStream() = PipedInputStream()
        override fun waitFor(): Int = 0
        override fun exitValue(): Int = 0
        override fun destroy() {
            destroyed = true
        }
        override fun isAlive(): Boolean = !destroyed
    }
}
