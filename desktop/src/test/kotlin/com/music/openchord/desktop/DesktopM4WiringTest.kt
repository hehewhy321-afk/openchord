package com.music.openchord.desktop

import com.music.bitchord.data.LikeState
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.listentogether.JoinRequest
import com.music.bitchord.data.listentogether.PartyMember
import com.music.bitchord.data.listentogether.PartyMembership
import com.music.bitchord.data.listentogether.PartyPlayback
import com.music.bitchord.data.listentogether.PartyQueue
import com.music.bitchord.data.listentogether.PartySnapshot
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvBinaryResolver
import com.music.openchord.desktop.audio.MpvEvent
import com.music.openchord.desktop.audio.MpvIpcSession
import com.music.openchord.desktop.media.DesktopWebDavClient
import com.music.openchord.desktop.media.SmbReadableSource
import com.music.openchord.desktop.media.SmbStreamProxy
import com.music.openchord.desktop.platform.DesktopListenTogetherClient
import com.music.openchord.desktop.platform.DesktopPlayerHost
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopUpdateInfo
import com.music.openchord.desktop.platform.ListenTogetherConnectionState
import com.music.openchord.desktop.platform.PartyTransport
import com.music.openchord.desktop.platform.PartyWebSocketSession
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopM4WiringTest {

    private lateinit var tempDir: Path

    @Before
    fun setUp() {
        LikeState.clear()
        Innertube.selectChannel(null, null, null)
        Innertube.cookie = null
        tempDir = Files.createTempDirectory("openchord-m4-wiring-test")
    }

    @After
    fun tearDown() {
        LikeState.clear()
        Innertube.selectChannel(null, null, null)
        Innertube.cookie = null
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun `MpvBinaryResolver resolves AppImage usr_bin and compose resources dir`() {
        // 1. resolveAppDir normalizes jpackage opt/openchord/bin/OpenChord -> opt/openchord
        val appImageRoot = tempDir.resolve("OpenChord.AppDir")
        val jpackageBin = appImageRoot.resolve("opt/openchord/bin/OpenChord")
        val resolvedFromJpackage = MpvBinaryResolver.resolveAppDir(
            jpackageAppPath = jpackageBin.toString(),
            resourcesDir = appImageRoot.resolve("opt/openchord/lib/app/resources").toString(),
        )
        assertEquals(appImageRoot.resolve("opt/openchord"), resolvedFromJpackage)

        // 2. AppImage <appDir>/../../usr/bin/mpv (from opt/openchord)
        val usrBinMpv = appImageRoot.resolve("usr/bin/mpv")
        Files.createDirectories(usrBinMpv.parent)
        Files.writeString(usrBinMpv, "#!/bin/sh\n")
        usrBinMpv.toFile().setExecutable(true)

        val foundFromOptOpenChord = MpvBinaryResolver.findBinary(
            overridePath = null,
            appDir = appImageRoot.resolve("opt/openchord"),
            pathEnv = "",
            isWindows = false,
            resourcesDir = null,
        )
        assertEquals(usrBinMpv, foundFromOptOpenChord)

        // 3. AppImage <appDir>/../usr/bin/mpv and <appDir>/usr/bin/mpv
        val parentUsrBin = tempDir.resolve("case-parent")
        val parentMpv = parentUsrBin.resolve("usr/bin/mpv")
        Files.createDirectories(parentMpv.parent)
        Files.writeString(parentMpv, "#!/bin/sh\n")
        parentMpv.toFile().setExecutable(true)

        assertEquals(
            parentMpv,
            MpvBinaryResolver.findBinary(
                overridePath = null,
                appDir = parentUsrBin.resolve("opt"),
                pathEnv = "",
                isWindows = false,
                resourcesDir = null,
            ),
        )
        assertEquals(
            parentMpv,
            MpvBinaryResolver.findBinary(
                overridePath = null,
                appDir = parentUsrBin,
                pathEnv = "",
                isWindows = false,
                resourcesDir = null,
            ),
        )

        // 4. compose.application.resources.dir lookup
        val resDir = tempDir.resolve("compose-resources")
        val resMpv = resDir.resolve("bin/mpv.exe")
        Files.createDirectories(resMpv.parent)
        Files.writeString(resMpv, "mpv")
        val foundFromResources = MpvBinaryResolver.findBinary(
            overridePath = null,
            appDir = tempDir.resolve("empty-app"),
            pathEnv = "",
            isWindows = true,
            resourcesDir = resDir,
        )
        assertEquals(resMpv, foundFromResources)
    }

    @Test
    fun `DesktopSettingsStore persists Discord RPC, Listen Together URL, WebDAV, and SMB settings`() {
        val settingsFile = tempDir.resolve("settings.json")
        val store = DesktopSettingsStore(settingsFile)

        assertTrue(store.discordRpcEnabled.value)
        assertEquals(DesktopListenTogetherClient.DEFAULT_SERVER_URL, store.listenTogetherServerUrl.value)
        assertEquals("", store.webdavUrl.value)
        assertEquals("", store.smbHost.value)

        store.setDiscordRpcEnabled(false)
        store.setListenTogetherServerUrl("https://party.example.com")
        store.setWebdavUrl("https://dav.example.com/music")
        store.setWebdavUsername("alice")
        store.setWebdavPassword("dav-secret")
        store.setSmbHost("nas.local:445")
        store.setSmbShare("music")
        store.setSmbBasePath("FLAC")
        store.setSmbUsername("bob")
        store.setSmbPassword("smb-secret")

        val exported = store.exportPrefs()
        assertEquals("false", exported[DesktopSettingsStore.KEY_DISCORD_RPC_ENABLED]?.value)
        assertEquals("https://party.example.com", exported[DesktopSettingsStore.KEY_LISTEN_TOGETHER_SERVER_URL]?.value)
        assertEquals("https://dav.example.com/music", exported[DesktopSettingsStore.KEY_WEBDAV_URL]?.value)
        assertEquals("alice", exported[DesktopSettingsStore.KEY_WEBDAV_USERNAME]?.value)
        assertEquals("nas.local:445", exported[DesktopSettingsStore.KEY_SMB_HOST]?.value)
        assertEquals("music", exported[DesktopSettingsStore.KEY_SMB_SHARE]?.value)
        assertEquals("FLAC", exported[DesktopSettingsStore.KEY_SMB_BASE_PATH]?.value)
        assertEquals("bob", exported[DesktopSettingsStore.KEY_SMB_USERNAME]?.value)

        val reloaded = DesktopSettingsStore(settingsFile)
        assertFalse(reloaded.discordRpcEnabled.value)
        assertEquals("https://party.example.com", reloaded.listenTogetherServerUrl.value)
        assertEquals("https://dav.example.com/music", reloaded.webdavUrl.value)
        assertEquals("alice", reloaded.webdavUsername.value)
        assertEquals("dav-secret", reloaded.webdavPassword.value)
        assertEquals("nas.local:445", reloaded.smbHost.value)
        assertEquals("music", reloaded.smbShare.value)
        assertEquals("FLAC", reloaded.smbBasePath.value)
        assertEquals("bob", reloaded.smbUsername.value)
        assertEquals("smb-secret", reloaded.smbPassword.value)
    }

    @Test(timeout = 10_000L)
    fun `DesktopViewModel surfaces and dismisses updater banner`(): Unit = runBlocking {
        val settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val expectedUpdate = DesktopUpdateInfo(
            version = "9.9.9",
            releaseUrl = "https://github.com/hehewhy321-afk/openchord/releases/tag/v9.9.9",
            assetName = "OpenChord-v9.9.9-windows-x64.msi",
            assetUrl = "https://github.com/hehewhy321-afk/openchord/releases/download/v9.9.9/OpenChord-v9.9.9-windows-x64.msi",
        )
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            autoLoadHome = false,
            checkUpdate = { expectedUpdate },
            checkUpdatesOnStartup = true,
        )
        try {
            withTimeout(2_000) {
                while (vm.availableUpdate.value == null) delay(10)
            }
            assertEquals(expectedUpdate, vm.availableUpdate.value)
            assertFalse(vm.updateBannerDismissed.value)

            vm.dismissUpdateBanner()
            assertTrue(vm.updateBannerDismissed.value)

            vm.checkForUpdates(userInitiated = true)
            withTimeout(2_000) {
                while (vm.updateBannerDismissed.value) delay(10)
            }
            assertEquals(expectedUpdate, vm.availableUpdate.value)
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 10_000L)
    fun `DesktopViewModel updates Discord RPC on song and play changes while respecting toggle`(): Unit = runBlocking {
        val settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
        val fakeSession = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fakeSession })
        val rpc = RecordingDiscordPresenceBridge()
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            discordPresence = rpc,
            resolveStream = { song -> ResolvedStream("https://example.com/${song.videoId}") },
            autoLoadHome = false,
        )
        try {
            val song = Song("rpc-1", "Signal", "Chvrches", "https://example.com/art.jpg", albumName = "Screen Violence")
            vm.playSong(song)
            withTimeout(2_000) {
                while (rpc.updates.none { it.song?.videoId == "rpc-1" && it.isPlaying }) delay(10)
            }

            // Disabling Discord RPC clears presence and suppresses subsequent updates
            vm.setDiscordRpcEnabled(false)
            withTimeout(2_000) {
                while (rpc.clears == 0) delay(10)
            }
            val countAfterDisable = rpc.updates.size
            val song2 = Song("rpc-2", "Miracle", "Chvrches", null)
            vm.playSong(song2)
            delay(100)
            assertEquals(countAfterDisable, rpc.updates.size)

            // Re-enabling resumes presence updates for current track
            vm.setDiscordRpcEnabled(true)
            withTimeout(2_000) {
                while (rpc.updates.none { it.song?.videoId == "rpc-2" }) delay(10)
            }
        } finally {
            vm.close()
            engine.shutdown()
            assertTrue(rpc.closed)
        }
    }

    @Test(timeout = 10_000L)
    fun `DesktopViewModel lists WebDAV and SMB sources, resolves playback headers and proxy, and stops proxy on close`(): Unit = runBlocking {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/music") { exchange ->
            val xml = """
                <?xml version="1.0" encoding="utf-8"?>
                <d:multistatus xmlns:d="DAV:">
                  <d:response>
                    <d:href>/music/</d:href>
                    <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
                  </d:response>
                  <d:response>
                    <d:href>/music/M83%20-%20Midnight%20City.flac</d:href>
                    <d:propstat><d:prop>
                      <d:displayname>M83 - Midnight City.flac</d:displayname>
                      <d:resourcetype/>
                    </d:prop></d:propstat>
                  </d:response>
                </d:multistatus>
            """.trimIndent().toByteArray()
            exchange.sendResponseHeaders(207, xml.size.toLong())
            exchange.responseBody.use { it.write(xml) }
        }
        server.start()

        val settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
        val fakeSession = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fakeSession })
        val smbProxy = SmbStreamProxy()
        val smbPayload = "smb-flac-bytes".toByteArray()

        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            smbProxy = smbProxy,
            smbLister = { _, _, _, _, _, proxy ->
                val url = proxy.registerReadableTarget("Daft Punk - Giorgio.flac") {
                    object : SmbReadableSource {
                        override val size: Long = smbPayload.size.toLong()
                        private val stream = ByteArrayInputStream(smbPayload)
                        override fun readAt(offset: Long, buffer: ByteArray, length: Int): Int {
                            if (offset >= smbPayload.size) return -1
                            val count = minOf(length, (smbPayload.size - offset).toInt())
                            System.arraycopy(smbPayload, offset.toInt(), buffer, 0, count)
                            return count
                        }
                        override fun close() = stream.close()
                    }
                }
                Result.success(
                    listOf(
                        Song(
                            videoId = "smb:nas/music/Giorgio.flac",
                            title = "Giorgio",
                            artist = "Daft Punk",
                            thumbnailUrl = null,
                            localUri = url,
                            playbackSource = "SMB",
                            playbackSourceType = PlaybackSourceType.BROWSE,
                            playbackSourceId = "local:smb",
                        ),
                    ),
                )
            },
            autoLoadHome = false,
        )

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}/music"
            vm.saveWebDavConfig(baseUrl, "alice", "pass123")
            vm.refreshWebDavSources()
            withTimeout(3_000) {
                while (vm.webdavSongs.value.isEmpty()) delay(15)
            }
            val webdavSong = vm.webdavSongs.value.first()
            assertEquals("Midnight City", webdavSong.title)
            assertEquals("M83", webdavSong.artist)

            // Playing a WebDAV song attaches Basic Authorization header for mpv
            vm.playSong(webdavSong)
            withTimeout(2_000) {
                while (fakeSession.loadUrls.isEmpty()) delay(10)
            }
            val expectedAuth = DesktopWebDavClient.basicAuthHeader("alice", "pass123")
            assertTrue(
                fakeSession.commands.any { cmd ->
                    cmd[0].jsonPrimitive.content == "set_property" &&
                        cmd[1].jsonPrimitive.content == "http-header-fields" &&
                        cmd[2].toString().contains(expectedAuth)
                },
            )

            // SMB source listing registers loopback proxy stream
            vm.saveSmbConfig("nas.local", "music", "", "bob", "secret")
            vm.refreshSmbSources()
            withTimeout(2_000) {
                while (vm.smbSongs.value.isEmpty()) delay(15)
            }
            val smbSong = vm.smbSongs.value.first()
            assertTrue(smbSong.localUri.orEmpty().startsWith("http://127.0.0.1:${smbProxy.port}/stream/"))
            assertTrue(smbProxy.isRunning)

            vm.playSong(smbSong)
            withTimeout(2_000) {
                while (fakeSession.loadUrls.size < 2) delay(10)
            }
            assertEquals(smbSong.localUri, fakeSession.loadUrls.last())
        } finally {
            vm.close()
            assertFalse(smbProxy.isRunning)
            engine.shutdown()
            server.stop(0)
        }
    }

    @Test(timeout = 10_000L)
    fun `DesktopViewModel wires Listen Together create, join, leave, and DesktopPlayerHost party StateFlow`(): Unit = runBlocking {
        val settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val fakeTransport = FakePartyTransport()
        val partyClient = DesktopListenTogetherClient(
            transport = fakeTransport,
            initialServerUrl = "https://party.example.com",
            deviceId = "dev-desktop-1",
        )
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            listenTogetherClient = partyClient,
            autoLoadHome = false,
        )
        val playerHost = DesktopPlayerHost(
            settings = settings,
            engine = engine,
            party = vm.party,
        )

        try {
            assertFalse(playerHost.party.value.inParty)

            vm.createListenTogetherRoom("Host Listener")
            withTimeout(2_000) {
                while (!vm.party.value.inParty) delay(10)
            }
            assertEquals("ROOM42", vm.partyRoomCode.value)
            assertEquals("ROOM42", playerHost.party.value.code)
            assertTrue(playerHost.party.value.inParty)

            withTimeout(2_000) {
                while (vm.partyConnectionState.value != ListenTogetherConnectionState.LIVE) delay(10)
            }

            vm.leaveListenTogetherRoom()
            withTimeout(2_000) {
                while (vm.party.value.inParty) delay(10)
            }
            assertNull(vm.partyRoomCode.value)
            assertFalse(playerHost.party.value.inParty)

            vm.joinListenTogetherRoom("JOIN99", "Guest Listener")
            withTimeout(2_000) {
                while (vm.partyRoomCode.value != "JOIN99") delay(10)
            }
            assertTrue(playerHost.party.value.inParty)
            assertEquals("JOIN99", playerHost.party.value.code)
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    private data class PresenceCall(
        val song: Song?,
        val isPlaying: Boolean,
        val positionMs: Long,
        val durationMs: Long,
    )

    private class RecordingDiscordPresenceBridge : DesktopViewModel.DiscordPresenceBridge {
        val updates = CopyOnWriteArrayList<PresenceCall>()
        var clears = 0
        var closed = false

        override fun updatePresence(song: Song?, isPlaying: Boolean, positionMs: Long, durationMs: Long) {
            updates.add(PresenceCall(song, isPlaying, positionMs, durationMs))
        }

        override fun clearPresence() {
            clears += 1
        }

        override fun close() {
            closed = true
        }
    }

    private class FakePartyTransport : PartyTransport {
        private val incoming = Channel<String>(Channel.UNLIMITED)

        override suspend fun createParty(httpBase: String, request: JoinRequest): PartyMembership {
            val host = PartyMember(memberId = "m1", displayName = request.displayName, isHost = true)
            return PartyMembership(
                code = "ROOM42",
                token = "tok-create",
                you = host,
                party = PartySnapshot(
                    code = "ROOM42",
                    hostOnlyControl = false,
                    members = listOf(host),
                    playback = PartyPlayback(),
                    queue = PartyQueue(),
                ),
            )
        }

        override suspend fun joinParty(
            httpBase: String,
            code: String,
            request: JoinRequest,
            rejoinToken: String?,
        ): PartyMembership {
            val guest = PartyMember(memberId = "m2", displayName = request.displayName, isHost = false)
            return PartyMembership(
                code = code,
                token = "tok-join",
                you = guest,
                party = PartySnapshot(
                    code = code,
                    hostOnlyControl = false,
                    members = listOf(guest),
                    playback = PartyPlayback(),
                    queue = PartyQueue(),
                ),
            )
        }

        override suspend fun leaveParty(httpBase: String, code: String, token: String) = Unit

        override suspend fun openWebSocket(
            wsBase: String,
            code: String,
            token: String,
            onConnected: suspend (PartyWebSocketSession) -> Unit,
        ) {
            val session = object : PartyWebSocketSession {
                override suspend fun send(text: String) = Unit
                override suspend fun receiveOrNull(): String? = incoming.receiveCatching().getOrNull()
                override suspend fun close() {
                    incoming.close()
                }
            }
            onConnected(session)
        }

        override fun close() {
            incoming.close()
        }
    }

    private class FakeMpvIpcSession : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>(
            replay = 0,
            extraBufferCapacity = 64,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()

        val commands = CopyOnWriteArrayList<List<JsonElement>>()
        val loadUrls = CopyOnWriteArrayList<String>()

        override suspend fun sendCommand(vararg args: JsonElement): JsonElement {
            val list = args.toList()
            commands.add(list)
            if (list.firstOrNull()?.jsonPrimitive?.content == "loadfile") {
                loadUrls.add(list[1].jsonPrimitive.content)
            }
            return JsonNull
        }

        override suspend fun observeProperty(id: Int, name: String) = Unit
        override fun close() = Unit
    }
}
