package com.music.openchord.desktop

import com.music.bitchord.data.discord.DiscordApplication
import com.music.bitchord.data.listentogether.JoinRequest
import com.music.bitchord.data.listentogether.PartyMember
import com.music.bitchord.data.listentogether.PartyMembership
import com.music.bitchord.data.listentogether.PartyPlayback
import com.music.bitchord.data.listentogether.PartyQueue
import com.music.bitchord.data.listentogether.PartySnapshot
import com.music.bitchord.data.listentogether.PartyTrack
import com.music.bitchord.data.model.Song
import com.music.openchord.desktop.media.DesktopSmbClient
import com.music.openchord.desktop.media.DesktopWebDavClient
import com.music.openchord.desktop.media.SmbReadableSource
import com.music.openchord.desktop.media.SmbStreamProxy
import com.music.openchord.desktop.os.DiscordRpcClient
import com.music.openchord.desktop.platform.DesktopListenTogetherClient
import com.music.openchord.desktop.platform.DesktopUpdateInfo
import com.music.openchord.desktop.platform.DesktopUpdater
import com.music.openchord.desktop.platform.ListenTogetherConnectionState
import com.music.openchord.desktop.platform.PartyTransport
import com.music.openchord.desktop.platform.PartyWebSocketSession
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopM4FeaturesTest {

    // ---- 1. DiscordRpcClient ------------------------------------------------

    @Test
    fun `DiscordRpcClient encodes binary IPC frame with Int32LE op and length`() {
        val client = DiscordRpcClient(clientId = DiscordApplication.ID)
        val jsonPayload = """{"v":1,"client_id":"${DiscordApplication.ID}"}"""
        val frame = client.encodeFrame(op = 0, json = jsonPayload)

        val expectedPayloadBytes = jsonPayload.toByteArray(StandardCharsets.UTF_8)
        assertEquals(8 + expectedPayloadBytes.size, frame.size)

        val header = ByteBuffer.wrap(frame, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0, header.int)
        assertEquals(expectedPayloadBytes.size, header.int)

        val body = frame.copyOfRange(8, frame.size)
        assertArrayEquals(expectedPayloadBytes, body)

        // Verify non-zero op code and multi-byte UTF-8 length accuracy
        val utf8Json = """{"cmd":"SET_ACTIVITY","details":"Café ♪"}"""
        val utf8Bytes = utf8Json.toByteArray(StandardCharsets.UTF_8)
        val activityFrame = client.encodeFrame(op = 1, json = utf8Json)
        val activityHeader = ByteBuffer.wrap(activityFrame, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, activityHeader.int)
        assertEquals(utf8Bytes.size, activityHeader.int)
        assertArrayEquals(utf8Bytes, activityFrame.copyOfRange(8, activityFrame.size))
    }

    @Test
    fun `DiscordRpcClient safely no-ops when Discord pipe or socket is unavailable`() {
        val missingSocketDir = java.nio.file.Files.createTempDirectory("discord-rpc-missing")
        try {
            val client = DiscordRpcClient(
                clientId = DiscordApplication.ID,
                osName = "Linux",
                env = mapOf("XDG_RUNTIME_DIR" to missingSocketDir.toString()),
                pipePrefix = """\\.\pipe\nonexistent-openchord-test-discord-ipc-""",
            )
            val song = Song(
                videoId = "vid-1",
                title = "Midnight City",
                artist = "M83",
                thumbnailUrl = "https://example.com/cover.jpg",
                albumName = "Hurry Up, We're Dreaming",
            )

            // Disconnected guards must never throw
            client.clearPresence()
            client.updatePresence(song = song, isPlaying = true, positionMs = 15_000L, durationMs = 240_000L)
            assertFalse(client.isConnected)
            client.updatePresence(song = null, isPlaying = false, positionMs = 0L, durationMs = 0L)
            client.clearPresence()
            client.close()
            client.close()
        } finally {
            missingSocketDir.toFile().deleteRecursively()
        }
    }

    // ---- 2. DesktopWebDavClient & DesktopSmbClient & SmbStreamProxy ---------

    @Test
    fun `DesktopWebDavClient formats Basic Auth header and parses PROPFIND XML over HTTP`() = runBlocking {
        val expectedHeader = "Basic " + Base64.getEncoder().encodeToString("alice:s3cr3t!".toByteArray(StandardCharsets.UTF_8))
        assertEquals(expectedHeader, DesktopWebDavClient.basicAuthHeader("alice", "s3cr3t!"))
        assertEquals("", DesktopWebDavClient.basicAuthHeader("", ""))

        val capturedAuthHeaders = mutableListOf<String?>()
        val capturedDepths = mutableListOf<String?>()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        try {
            server.createContext("/") { exchange ->
                capturedAuthHeaders += exchange.requestHeaders.getFirst("Authorization")
                capturedDepths += exchange.requestHeaders.getFirst("Depth")
                val path = exchange.requestURI.rawPath
                val xml = when {
                    path == "/music/" || path == "/music" -> """
                        <?xml version="1.0" encoding="utf-8"?>
                        <d:multistatus xmlns:d="DAV:">
                          <d:response>
                            <d:href>/music/</d:href>
                            <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
                          </d:response>
                          <d:response>
                            <d:href>/music/Album%20One/</d:href>
                            <d:propstat><d:prop>
                              <d:displayname>Album One</d:displayname>
                              <d:resourcetype><d:collection/></d:resourcetype>
                            </d:prop></d:propstat>
                          </d:response>
                          <d:response>
                            <d:href>/music/M83%20-%20Wait.flac</d:href>
                            <d:propstat><d:prop>
                              <d:displayname>M83 - Wait.flac</d:displayname>
                              <d:resourcetype/>
                              <d:getcontenttype>audio/flac</d:getcontenttype>
                            </d:prop></d:propstat>
                          </d:response>
                        </d:multistatus>
                    """.trimIndent()
                    path == "/music/Album%20One/" || path == "/music/Album%20One" -> """
                        <?xml version="1.0" encoding="utf-8"?>
                        <d:multistatus xmlns:d="DAV:">
                          <d:response>
                            <d:href>/music/Album%20One/</d:href>
                            <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
                          </d:response>
                          <d:response>
                            <d:href>/music/Album%20One/cover.jpg</d:href>
                            <d:propstat><d:prop>
                              <d:displayname>cover.jpg</d:displayname>
                              <d:resourcetype/>
                            </d:prop></d:propstat>
                          </d:response>
                          <d:response>
                            <d:href>/music/Album%20One/Artist%20Two%20-%20Track%202.mp3</d:href>
                            <d:propstat><d:prop>
                              <d:displayname>Artist Two - Track 2.mp3</d:displayname>
                              <d:resourcetype/>
                              <d:getcontenttype>audio/mpeg</d:getcontenttype>
                            </d:prop></d:propstat>
                          </d:response>
                          <d:response>
                            <d:href>/music/Album%20One/readme.txt</d:href>
                            <d:propstat><d:prop>
                              <d:displayname>readme.txt</d:displayname>
                              <d:resourcetype/>
                            </d:prop></d:propstat>
                          </d:response>
                        </d:multistatus>
                    """.trimIndent()
                    else -> ""
                }
                val bytes = xml.toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.set("Content-Type", "application/xml; charset=utf-8")
                exchange.sendResponseHeaders(207, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            val baseUrl = "http://127.0.0.1:${server.address.port}/music"
            val testResult = DesktopWebDavClient.testConnection(baseUrl, "alice", "s3cr3t!")
            assertTrue(testResult.isSuccess)

            val tracksResult = DesktopWebDavClient.listAudioTracks(baseUrl, "alice", "s3cr3t!")
            assertTrue(tracksResult.isSuccess)
            val tracks = tracksResult.getOrThrow()
            assertEquals(2, tracks.size)

            assertTrue(capturedAuthHeaders.all { it == expectedHeader })
            assertEquals("0", capturedDepths.first())
            assertTrue(capturedDepths.drop(1).all { it == "1" })

            val first = tracks.first { it.title == "Wait" }
            assertEquals("M83", first.artist)
            assertEquals("webdav:http://127.0.0.1:${server.address.port}/music/M83%20-%20Wait.flac", first.videoId)
            assertEquals("WebDAV", first.playbackSource)

            val second = tracks.first { it.title == "Track 2" }
            assertEquals("Artist Two", second.artist)
            assertEquals("Album One", second.albumName)
            assertEquals("http://127.0.0.1:${server.address.port}/music/Album%20One/cover.jpg", second.thumbnailUrl)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `DesktopSmbClient formats SMB paths cleanly`() {
        assertEquals("music\\Album\\track.flac", DesktopSmbClient.smbPath("/music/Album/track.flac"))
        assertEquals("192.168.1.10" to 445, DesktopSmbClient.splitHostPort("smb://192.168.1.10/Share"))
        assertEquals("nas.local" to 1445, DesktopSmbClient.splitHostPort("nas.local:1445"))
    }

    @Test
    fun `SmbStreamProxy binds loopback, enforces per-track tokens, rejects bad tokens, and serves HTTP 200 and 206 Range`() {
        val payload = ByteArray(1024) { index -> (index % 251).toByte() }
        val proxy = SmbStreamProxy()
        proxy.start()
        try {
            val streamUri = URI.create(
                proxy.registerReadableTarget(
                    fileName = "Artist - Sample.flac",
                    contentType = "audio/flac",
                ) {
                    object : SmbReadableSource {
                        override val size: Long = payload.size.toLong()
                        override fun readAt(offset: Long, buffer: ByteArray, length: Int): Int {
                            if (offset >= payload.size) return -1
                            val toCopy = minOf(length, payload.size - offset.toInt())
                            System.arraycopy(payload, offset.toInt(), buffer, 0, toCopy)
                            return toCopy
                        }
                        override fun close() = Unit
                    }
                },
            )
            assertEquals("127.0.0.1", streamUri.host)
            assertTrue(proxy.port > 0)

            // 1. Unknown token -> 404
            val badTokenConn = URI.create("http://127.0.0.1:${proxy.port}/stream/invalid-token-xyz")
                .toURL().openConnection() as HttpURLConnection
            assertTrue(badTokenConn.responseCode in listOf(403, 404))
            badTokenConn.disconnect()

            // 2. Path traversal attempt -> 403 or 404
            val traversalConn = URI.create("http://127.0.0.1:${proxy.port}/stream/../secret")
                .toURL().openConnection() as HttpURLConnection
            assertTrue(traversalConn.responseCode in listOf(403, 404))
            traversalConn.disconnect()

            // 3. Valid token full GET -> HTTP 200 with exact bytes
            val fullConn = streamUri.toURL().openConnection() as HttpURLConnection
            assertEquals(200, fullConn.responseCode)
            assertEquals("bytes", fullConn.getHeaderField("Accept-Ranges"))
            assertEquals(payload.size.toString(), fullConn.getHeaderField("Content-Length"))
            val fullBody = fullConn.inputStream.use { it.readBytes() }
            assertArrayEquals(payload, fullBody)
            fullConn.disconnect()

            // 4. Valid token Range GET -> HTTP 206 with exact slice
            val rangeConn = streamUri.toURL().openConnection() as HttpURLConnection
            rangeConn.setRequestProperty("Range", "bytes=100-249")
            assertEquals(206, rangeConn.responseCode)
            assertEquals("bytes 100-249/1024", rangeConn.getHeaderField("Content-Range"))
            assertEquals("150", rangeConn.getHeaderField("Content-Length"))
            val rangeBody = rangeConn.inputStream.use { it.readBytes() }
            assertArrayEquals(payload.copyOfRange(100, 250), rangeBody)
            rangeConn.disconnect()

            // 5. Open-ended Range GET -> HTTP 206 to EOF
            val tailConn = streamUri.toURL().openConnection() as HttpURLConnection
            tailConn.setRequestProperty("Range", "bytes=900-")
            assertEquals(206, tailConn.responseCode)
            assertEquals("bytes 900-1023/1024", tailConn.getHeaderField("Content-Range"))
            val tailBody = tailConn.inputStream.use { it.readBytes() }
            assertArrayEquals(payload.copyOfRange(900, 1024), tailBody)
            tailConn.disconnect()
        } finally {
            proxy.stop()
        }
    }

    // ---- 3. DesktopUpdater --------------------------------------------------

    @Test
    fun `DesktopUpdater compares semver versions accurately including pre-releases`() {
        assertTrue(DesktopUpdater.isNewer("1.11.0", "1.10.4"))
        assertTrue(DesktopUpdater.isNewer("v1.11.0", "1.10.4"))
        assertTrue(DesktopUpdater.isNewer("1.10.4", "1.10.4-beta1"))
        assertTrue(DesktopUpdater.isNewer("1.11.0", "1.10.4-beta1"))
        assertTrue(DesktopUpdater.isNewer("1.10.4-beta2", "1.10.4-beta1"))
        assertTrue(DesktopUpdater.isNewer("2.0.0", "1.99.99"))

        assertFalse(DesktopUpdater.isNewer("1.10.4", "1.10.4"))
        assertFalse(DesktopUpdater.isNewer("1.10.3", "1.10.4"))
        assertFalse(DesktopUpdater.isNewer("1.10.4-beta1", "1.10.4"))
        assertFalse(DesktopUpdater.isNewer("1.10.4-beta1", "1.10.4-beta2"))
    }

    @Test
    fun `DesktopUpdater selects Windows and Linux release assets cleanly`() = runBlocking {
        val releaseJson = """
            {
              "tag_name": "v1.11.0",
              "html_url": "https://github.com/hehewhy321-afk/openchord/releases/tag/v1.11.0",
              "body": "Desktop parity release",
              "assets": [
                {
                  "name": "OpenChord-v1.11.0.apk",
                  "browser_download_url": "https://example.com/OpenChord-v1.11.0.apk",
                  "state": "uploaded",
                  "size": 1000
                },
                {
                  "name": "OpenChord-1.11.0-windows-x64.zip",
                  "browser_download_url": "https://example.com/OpenChord-1.11.0-windows-x64.zip",
                  "state": "uploaded",
                  "size": 2000
                },
                {
                  "name": "OpenChord-1.11.0-windows-x64.msi",
                  "browser_download_url": "https://example.com/OpenChord-1.11.0-windows-x64.msi",
                  "state": "uploaded",
                  "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                  "size": 3000
                },
                {
                  "name": "OpenChord-1.11.0-linux-x86_64.tar.gz",
                  "browser_download_url": "https://example.com/OpenChord-1.11.0-linux-x86_64.tar.gz",
                  "state": "uploaded",
                  "size": 4000
                },
                {
                  "name": "OpenChord-1.11.0-linux-x86_64.AppImage",
                  "browser_download_url": "https://example.com/OpenChord-1.11.0-linux-x86_64.AppImage",
                  "state": "uploaded",
                  "size": 5000
                },
                {
                  "name": "openchord_1.11.0_amd64.deb",
                  "browser_download_url": "https://example.com/openchord_1.11.0_amd64.deb",
                  "state": "uploaded",
                  "size": 4500
                },
                {
                  "name": "openchord-1.11.0-1.x86_64.rpm",
                  "browser_download_url": "https://example.com/openchord-1.11.0-1.x86_64.rpm",
                  "state": "uploaded",
                  "size": 4600
                }
              ]
            }
        """.trimIndent()

        val winInfo: DesktopUpdateInfo? = DesktopUpdater.checkLatest(
            currentVersion = "1.10.4",
            osName = "Windows 11",
            fetchReleaseJson = { releaseJson },
        )
        assertNotNull(winInfo)
        assertEquals("1.11.0", winInfo!!.version)
        assertEquals("OpenChord-1.11.0-windows-x64.msi", winInfo.assetName)
        assertEquals("https://example.com/OpenChord-1.11.0-windows-x64.msi", winInfo.assetUrl)
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", winInfo.assetSha256)

        val linuxInfo = DesktopUpdater.checkLatest(
            currentVersion = "1.10.4",
            osName = "Linux",
            fetchReleaseJson = { releaseJson },
        )
        assertNotNull(linuxInfo)
        assertEquals("OpenChord-1.11.0-linux-x86_64.AppImage", linuxInfo!!.assetName)

        // Windows fallback to .zip when .msi is absent
        val zipOnlyJson = releaseJson.replace(".msi", ".msi.disabled")
        val winZipInfo = DesktopUpdater.checkLatest(
            currentVersion = "1.10.4",
            osName = "Windows 10",
            fetchReleaseJson = { zipOnlyJson },
        )
        assertEquals("OpenChord-1.11.0-windows-x64.zip", winZipInfo?.assetName)

        // Linux fallback order .AppImage -> .deb -> .rpm -> .tar.gz
        val noAppImageJson = releaseJson.replace(".AppImage", ".AppImage.disabled")
        val linuxDebInfo = DesktopUpdater.checkLatest(
            currentVersion = "1.10.4",
            osName = "Linux",
            fetchReleaseJson = { noAppImageJson },
        )
        assertEquals("openchord_1.11.0_amd64.deb", linuxDebInfo?.assetName)

        // Already up to date -> null
        assertNull(
            DesktopUpdater.checkLatest(
                currentVersion = "1.11.0",
                osName = "Linux",
                fetchReleaseJson = { releaseJson },
            ),
        )
    }

    // ---- 4. DesktopListenTogetherClient -------------------------------------

    @Test
    fun `DesktopListenTogetherClient handles create, join, sync, server frames, and leave transitions`() = runBlocking {
        val fakeTransport = FakePartyTransport()
        val client = DesktopListenTogetherClient(
            transport = fakeTransport,
            initialServerUrl = "https://party.example.com/",
        )
        try {
            assertEquals("https://party.example.com", client.serverUrl.value)
            assertNull(client.roomCode.value)
            assertFalse(client.party.value.inParty)
            assertEquals(ListenTogetherConnectionState.OFFLINE, client.connectionState.value)

            // Configurable server URL normalizes cleanly
            client.setServerUrl("http://localhost:8080/")
            assertEquals("http://localhost:8080", client.serverUrl.value)

            // 1. Create room
            val createResult = client.createRoom(displayName = "DesktopHost")
            assertTrue(createResult.isSuccess)
            assertEquals("ABC123", createResult.getOrNull())
            assertEquals("ABC123", client.roomCode.value)
            assertTrue(client.party.value.inParty)
            assertEquals("ABC123", client.party.value.code)
            assertEquals("DesktopHost", client.party.value.you?.displayName)
            assertTrue(client.party.value.you?.isHost == true)
            // Wait for WebSocket session to open, then welcome -> LIVE
            withTimeout(2_000) {
                while (fakeTransport.activeSession == null) delay(10)
            }
            fakeTransport.activeSession!!.emitIncoming(
                """
                {
                  "type": "welcome",
                  "you": {"memberId": "m-1", "displayName": "DesktopHost", "isHost": true, "connected": true},
                  "party": {
                    "code": "ABC123",
                    "maxMembers": 5,
                    "hostOnlyControl": false,
                    "members": [{"memberId": "m-1", "displayName": "DesktopHost", "isHost": true, "connected": true}],
                    "playback": {"seq": 1, "isPlaying": false, "positionMs": 0},
                    "queue": {"seq": 1, "index": -1, "items": []}
                  }
                }
                """.trimIndent(),
            )
            withTimeout(2_000) {
                while (client.connectionState.value != ListenTogetherConnectionState.LIVE) delay(10)
            }

            // 2. Publish track state -> sends setTrack control frame matching backend protocol
            val song = Song(
                videoId = "yt-abc",
                title = "Veridis Quo",
                artist = "Daft Punk",
                thumbnailUrl = "https://img.example.com/vq.jpg",
            )
            val syncResult = client.publishTrackState(song = song, positionMs = 42_000L, isPlaying = true)
            assertTrue(syncResult.isSuccess)

            val sentFrameText = withTimeout(2_000) {
                while (true) {
                    val next = fakeTransport.activeSession!!.sentFrames.receive()
                    val obj = Json.parseToJsonElement(next).jsonObject
                    if (obj["type"]?.jsonPrimitive?.content == "control") return@withTimeout next
                }
                @Suppress("UNREACHABLE_CODE")
                ""
            }
            val sentJson = Json.parseToJsonElement(sentFrameText).jsonObject
            assertEquals("control", sentJson["type"]?.jsonPrimitive?.content)
            assertEquals("setTrack", sentJson["action"]?.jsonPrimitive?.content)
            assertEquals("42000", sentJson["positionMs"]?.jsonPrimitive?.content)
            assertEquals("true", sentJson["isPlaying"]?.jsonPrimitive?.content)
            val trackObj = sentJson["track"]!!.jsonObject
            assertEquals("yt-abc", trackObj["videoId"]?.jsonPrimitive?.content)
            assertEquals("Veridis Quo", trackObj["title"]?.jsonPrimitive?.content)
            assertEquals("Daft Punk", trackObj["artist"]?.jsonPrimitive?.content)

            // 3. Server state & members frames update PartyUi and playback
            fakeTransport.activeSession!!.emitIncoming(
                """
                {
                  "type": "members",
                  "members": [
                    {"memberId": "m-1", "displayName": "DesktopHost", "isHost": true, "connected": true},
                    {"memberId": "m-2", "displayName": "Friend", "isHost": false, "connected": true}
                  ],
                  "maxMembers": 5,
                  "hostOnlyControl": true
                }
                """.trimIndent(),
            )
            fakeTransport.activeSession!!.emitIncoming(
                """
                {
                  "type": "state",
                  "playback": {
                    "seq": 2,
                    "track": {"videoId": "yt-abc", "title": "Veridis Quo", "artist": "Daft Punk"},
                    "isPlaying": true,
                    "positionMs": 42000,
                    "anchorMs": 1000,
                    "effectivePositionMs": 42500
                  }
                }
                """.trimIndent(),
            )
            withTimeout(2_000) {
                while (client.party.value.members.size != 2 || client.playback.value.seq != 2L) delay(10)
            }
            assertFalse(client.party.value.controlsLocked) // host is never locked

            // 4. Leave room resets state cleanly
            client.leaveRoom()
            assertNull(client.roomCode.value)
            assertFalse(client.party.value.inParty)
            assertTrue(client.party.value.members.isEmpty())
            assertEquals(ListenTogetherConnectionState.OFFLINE, client.connectionState.value)
            assertEquals("ABC123", fakeTransport.lastLeftCode)

            // 5. Join room as non-host listener with hostOnlyControl=true locks controls
            val joinResult = client.joinRoom(code = "xyz789", displayName = "Listener")
            assertTrue(joinResult.isSuccess)
            assertEquals("XYZ789", client.roomCode.value)
            assertTrue(client.party.value.inParty)
            assertTrue(client.party.value.controlsLocked)
            assertEquals("Listener", client.party.value.you?.displayName)
        } finally {
            client.close()
        }
    }

    private class FakePartySession : PartyWebSocketSession {
        val incomingFrames = Channel<String>(Channel.UNLIMITED)
        val sentFrames = Channel<String>(Channel.UNLIMITED)
        @Volatile var closed = false

        suspend fun emitIncoming(text: String) {
            incomingFrames.send(text)
        }

        override suspend fun send(text: String) {
            sentFrames.send(text)
        }

        override suspend fun receiveOrNull(): String? =
            incomingFrames.receiveCatching().getOrNull()

        override suspend fun close() {
            closed = true
            incomingFrames.close()
        }
    }

    private class FakePartyTransport : PartyTransport {
        @Volatile var activeSession: FakePartySession? = null
        @Volatile var lastLeftCode: String? = null

        override suspend fun createParty(httpBase: String, request: JoinRequest): PartyMembership {
            val you = PartyMember(
                memberId = "m-1",
                userId = request.userId,
                displayName = request.displayName,
                isHost = true,
                connected = true,
            )
            return PartyMembership(
                code = "ABC123",
                token = "tok-host",
                you = you,
                party = PartySnapshot(
                    code = "ABC123",
                    members = listOf(you),
                    playback = PartyPlayback(seq = 1),
                    queue = PartyQueue(seq = 1),
                ),
            )
        }

        override suspend fun joinParty(
            httpBase: String,
            code: String,
            request: JoinRequest,
            rejoinToken: String?,
        ): PartyMembership {
            val host = PartyMember(memberId = "m-host", displayName = "Host", isHost = true, connected = true)
            val you = PartyMember(
                memberId = "m-2",
                userId = request.userId,
                displayName = request.displayName,
                isHost = false,
                connected = true,
            )
            return PartyMembership(
                code = code,
                token = "tok-listener",
                you = you,
                party = PartySnapshot(
                    code = code,
                    hostOnlyControl = true,
                    members = listOf(host, you),
                    playback = PartyPlayback(seq = 1),
                    queue = PartyQueue(seq = 1),
                ),
            )
        }

        override suspend fun leaveParty(httpBase: String, code: String, token: String) {
            lastLeftCode = code
        }

        override suspend fun openWebSocket(
            wsBase: String,
            code: String,
            token: String,
            onConnected: suspend (PartyWebSocketSession) -> Unit,
        ) {
            val session = FakePartySession()
            activeSession = session
            try {
                onConnected(session)
            } finally {
                session.close()
            }
        }

        override fun close() = Unit
    }
}
