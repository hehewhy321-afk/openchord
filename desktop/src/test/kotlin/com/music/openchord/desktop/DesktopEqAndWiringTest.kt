package com.music.openchord.desktop

import com.music.bitchord.data.LikeState
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvEqualizer
import com.music.openchord.desktop.audio.MpvEvent
import com.music.openchord.desktop.audio.MpvIpcSession
import com.music.openchord.desktop.auth.DesktopAccountSession
import com.music.openchord.desktop.auth.DesktopAuthStore
import com.music.openchord.desktop.os.MediaKeysBridge
import com.music.openchord.desktop.os.MediaTransportCallbacks
import com.music.openchord.desktop.platform.DesktopAppUiHost
import com.music.openchord.desktop.platform.DesktopDownloadsManager
import com.music.openchord.desktop.platform.DesktopLikesStore
import com.music.openchord.desktop.platform.DesktopListeningStats
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.ResolvedDownload
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopEqAndWiringTest {

    private lateinit var tempDir: Path

    @Before
    fun setUp() {
        LikeState.clear()
        Innertube.selectChannel(null, null, null)
        Innertube.cookie = null
        tempDir = Files.createTempDirectory("openchord-eq-wiring-test")
    }

    @After
    fun tearDown() {
        LikeState.clear()
        Innertube.selectChannel(null, null, null)
        Innertube.cookie = null
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun `MpvEqualizer returns empty chain when disabled or flat and clamps active bands`() {
        assertEquals("", MpvEqualizer.buildFilterChain(enabled = false, bandsDb = EqualizerPreset.BASS_BOOST.bands))
        assertEquals("", MpvEqualizer.buildFilterChain(enabled = true, bandsDb = EqualizerPreset.FLAT.bands))
        assertEquals("", MpvEqualizer.buildFilterChain(enabled = true, bandsDb = emptyList()))

        val clampedChain = MpvEqualizer.buildFilterChain(
            enabled = true,
            bandsDb = listOf(24f, -19f, 0f, Float.NaN, 3.5f),
        )
        assertTrue(clampedChain.startsWith("lavfi=["))
        assertTrue(clampedChain.endsWith("]"))
        assertTrue(clampedChain.contains("equalizer=f=60:"))
        assertTrue(clampedChain.contains("g=12.00"))
        assertTrue(clampedChain.contains("equalizer=f=150:"))
        assertTrue(clampedChain.contains("g=-12.00"))
        assertTrue(clampedChain.contains("equalizer=f=2500:"))
        assertTrue(clampedChain.contains("g=3.50"))
        assertFalse(clampedChain.contains("f=400:"))
        assertFalse(clampedChain.contains("f=1000:"))
        assertFalse(clampedChain.contains("f=6000:"))
        assertFalse(clampedChain.contains("f=14000:"))

        val allActiveChain = MpvEqualizer.buildFilterChain(
            enabled = true,
            bandsDb = List(EqLayout.MANUAL_BANDS_HZ.size) { 2f },
        )
        EqLayout.MANUAL_BANDS_HZ.forEach { hz ->
            assertTrue("Missing band $hz in $allActiveChain", allActiveChain.contains("f=${hz.toInt()}:"))
        }
    }

    @Test(timeout = 15_000L)
    fun `MpvAudioEngine applies initial equalizer on connect and updates af over IPC`(): Unit = runBlocking {
        val fake = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fake })
        try {
            engine.setEqualizer(enabled = true, bandsDb = EqualizerPreset.BASS_BOOST.bands)
            engine.loadTrack(1L, "https://example.com/1.opus", emptyMap(), startPlaying = true)

            val initialAf = fake.commands.firstOrNull {
                it[0].jsonPrimitive.content == "set_property" &&
                    it[1].jsonPrimitive.content == "af"
            }
            assertNotNull("Expected initial af command on connect", initialAf)
            assertEquals(
                MpvEqualizer.buildFilterChain(true, EqualizerPreset.BASS_BOOST.bands),
                initialAf!![2].jsonPrimitive.content,
            )

            engine.setEqualizer(enabled = false, bandsDb = EqualizerPreset.BASS_BOOST.bands)
            withTimeout(5_000) {
                while (
                    fake.commands.none {
                        it[0].jsonPrimitive.content == "set_property" &&
                            it[1].jsonPrimitive.content == "af" &&
                            it[2].jsonPrimitive.content == ""
                    }
                ) {
                    delay(10)
                }
            }
        } finally {
            engine.shutdown()
        }
    }

    @Test
    fun `DesktopSettingsStore persists equalizer, downloadLikedSongs, and minimizeToTray keys`() {
        val settingsFile = tempDir.resolve("settings.json")
        val store = DesktopSettingsStore(settingsFile)

        assertFalse(store.equalizerEnabled.value)
        assertEquals(EqualizerPreset.FLAT, store.equalizerPreset.value)
        assertEquals(EqualizerPreset.FLAT.bands, store.equalizerBands.value)
        assertFalse(store.downloadLikedSongs.value)
        assertFalse(store.minimizeToTray.value)

        store.setEqualizerEnabled(true)
        store.setEqualizerPreset(EqualizerPreset.ROCK)
        assertEquals(EqualizerPreset.ROCK, store.equalizerPreset.value)
        assertEquals(EqualizerPreset.ROCK.bands, store.equalizerBands.value)

        store.setEqualizerBands(listOf(20f, -20f, 1f, 0f, 0f, 0f, 0f))
        assertEquals(EqualizerPreset.CUSTOM, store.equalizerPreset.value)
        assertEquals(listOf(12f, -12f, 1f, 0f, 0f, 0f, 0f), store.equalizerBands.value)

        store.setDownloadLikedSongs(true)
        store.setMinimizeToTray(true)

        val exported = store.exportPrefs()
        assertEquals("true", exported[DesktopSettingsStore.KEY_EQ_ENABLED]?.value)
        assertEquals("12.0,-12.0,1.0,0.0,0.0,0.0,0.0", exported[DesktopSettingsStore.KEY_EQ_BANDS]?.value)
        assertEquals("true", exported[DesktopSettingsStore.KEY_DOWNLOAD_LIKED_SONGS]?.value)
        assertEquals("true", exported[DesktopSettingsStore.KEY_MINIMIZE_TO_TRAY]?.value)

        val reloaded = DesktopSettingsStore(settingsFile)
        assertTrue(reloaded.equalizerEnabled.value)
        assertEquals(EqualizerPreset.CUSTOM, reloaded.equalizerPreset.value)
        assertEquals(listOf(12f, -12f, 1f, 0f, 0f, 0f, 0f), reloaded.equalizerBands.value)
        assertTrue(reloaded.downloadLikedSongs.value)
        assertTrue(reloaded.minimizeToTray.value)
    }

    @Test(timeout = 15_000L)
    fun `DesktopViewModel wires offline likes, downloadLikedSongs, offline playback URI, and EQ`(): Unit = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val audioBytes = "fake-opus-stream-payload".toByteArray()
        server.createContext("/audio") { exchange ->
            exchange.sendResponseHeaders(200, audioBytes.size.toLong())
            exchange.responseBody.use { it.write(audioBytes) }
        }
        server.start()

        val settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
        val likesStore = DesktopLikesStore(tempDir.resolve("likes.json"))
        val downloadsManager = DesktopDownloadsManager(
            downloadsDir = tempDir.resolve("downloads"),
            indexFile = tempDir.resolve("downloads/index.json"),
            resolver = { song ->
                ResolvedDownload(
                    url = "http://127.0.0.1:${server.address.port}/audio?id=${song.videoId}",
                    extension = "opus",
                )
            },
        )
        val authStore = DesktopAuthStore(tempDir.resolve("auth.json"))
        val stats = DesktopListeningStats(tempDir.resolve("listening"))
        val appUiHost = DesktopAppUiHost(settings = settings, downloadedIdsFlow = downloadsManager.downloadedIds)

        val remoteRates = CopyOnWriteArrayList<Pair<String, LikeStatus>>()
        val remoteSuccess = AtomicInteger(0)
        val resolveStreamCalls = AtomicInteger(0)
        val fakeMediaBridge = RecordingMediaKeysBridge()
        val fakeSession = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fakeSession })

        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            authStore = authStore,
            likesStore = likesStore,
            downloadsManager = downloadsManager,
            listeningStats = stats,
            mediaKeysBridge = fakeMediaBridge,
            rateRemote = { id, status ->
                remoteRates += id to status
                if (remoteSuccess.get() > 0) Result.success(Unit)
                else Result.failure(RuntimeException("offline"))
            },
            resolveStream = { song ->
                resolveStreamCalls.incrementAndGet()
                ResolvedStream("https://remote.example/${song.videoId}")
            },
            autoLoadHome = false,
        )

        try {
            assertEquals(downloadsManager.downloadedIds, appUiHost.downloadedIdsFlow)
            assertNotNull(fakeMediaBridge.callbacks)

            // 1. Offline like persists in DesktopLikesStore & queues pendingSync without sign-in
            val song1 = Song("vid-like-1", "Offline Track", "Offline Artist", null, durationText = "2:00")
            vm.toggleLike(song1)
            assertTrue(vm.isLiked("vid-like-1"))
            assertEquals(LikeStatus.LIKE, likesStore.localRatingOf("vid-like-1"))
            assertEquals(LikeStatus.LIKE, likesStore.pendingSync.value["vid-like-1"])
            assertTrue(remoteRates.isEmpty())

            // 2. Enabling downloadLikedSongs automatically downloads liked tracks
            vm.setDownloadLikedSongs(true)
            withTimeout(5_000) {
                while ("vid-like-1" !in downloadsManager.downloadedIds.value) delay(20)
            }
            assertTrue("vid-like-1" in appUiHost.downloadedIdsFlow.value)

            // 3. Playing a downloaded song uses local file URI without calling remote resolveStream
            vm.playSong(song1)
            withTimeout(5_000) {
                while (fakeSession.loadUrls.isEmpty()) delay(15)
            }
            assertTrue(fakeSession.loadUrls.last().startsWith("file:"))
            assertEquals(0, resolveStreamCalls.get())

            // 4. Signing in attempts flush, retains on failure, and clears on retry when remote succeeds
            authStore.saveAndActivate(
                DesktopAccountSession(
                    accountId = "acct-1",
                    name = "Test User",
                    email = "test@example.com",
                    cookie = "SAPISID=abc",
                ),
            )
            vm.retryPendingLikesSync()
            withTimeout(5_000) {
                while (remoteRates.isEmpty()) delay(15)
            }
            assertEquals(LikeStatus.LIKE, likesStore.pendingSync.value["vid-like-1"])

            remoteSuccess.set(1)
            vm.retryPendingLikesSync()
            withTimeout(5_000) {
                while (likesStore.pendingSync.value.isNotEmpty()) delay(15)
            }

            // 5. Equalizer changes in ViewModel update settings and forward af to MpvAudioEngine
            vm.setEqualizerEnabled(true)
            vm.setEqualizerPreset(EqualizerPreset.BASS_BOOST)
            val expectedBass = MpvEqualizer.buildFilterChain(true, EqualizerPreset.BASS_BOOST.bands)
            withTimeout(5_000) {
                while (
                    fakeSession.commands.none {
                        it[0].jsonPrimitive.content == "set_property" &&
                            it[1].jsonPrimitive.content == "af" &&
                            it[2].jsonPrimitive.content == expectedBass
                    }
                ) {
                    delay(15)
                }
            }

            vm.setEqualizerBand(0, 9f)
            assertEquals(EqualizerPreset.CUSTOM, settings.equalizerPreset.value)
            assertEquals(9f, settings.equalizerBands.value[0], 0.01f)

            // 6. MediaKeysBridge receives metadata and dispatches transport callbacks; close() closes it
            fakeMediaBridge.callbacks!!.onPause()
            delay(40)
            assertFalse(engine.state.value.isPlaying)
        } finally {
            vm.close()
            assertTrue(fakeMediaBridge.closed)
            engine.shutdown()
            server.stop(0)
        }
    }

    @Test(timeout = 15_000L)
    fun `DesktopViewModel records listening stats and exports or imports backup`(): Unit = runBlocking {
        val settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
        val stats = DesktopListeningStats(tempDir.resolve("listening"))
        val fakeSession = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fakeSession })
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            listeningStats = stats,
            resolveStream = { song -> ResolvedStream("https://example.com/${song.videoId}") },
            autoLoadHome = false,
        )
        try {
            val song = Song("stat-1", "Tracked Song", "Tracked Artist", null, albumName = "Tracked Album")
            vm.playSong(song)
            withTimeout(5_000) {
                engine.armedTrackGeneration.first { it == 1L }
                engine.state.first { it.isPlaying && !it.isLoading }
            }
            // Wait briefly while engine isPlaying == true so elapsed ms > 0
            delay(80)
            vm.clearQueue()

            assertTrue(stats.months().isNotEmpty())
            val backupPath = tempDir.resolve("exported-backup.json")
            val exportedMonths = vm.exportBackup(backupPath).getOrThrow()
            assertEquals(1, exportedMonths)
            assertTrue(Files.isRegularFile(backupPath))

            settings.setEqualizerEnabled(true)
            val summary = vm.importBackup(backupPath).getOrThrow()
            assertEquals(1, summary.months)
            assertFalse(settings.equalizerEnabled.value)
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    private class RecordingMediaKeysBridge : MediaKeysBridge {
        var callbacks: MediaTransportCallbacks? = null
        var closed = false

        override fun start(callbacks: MediaTransportCallbacks) {
            this.callbacks = callbacks
        }

        override fun updateNowPlaying(
            title: String,
            artist: String,
            album: String?,
            artUrl: String?,
            trackId: String,
            durationUs: Long,
            isPlaying: Boolean,
        ) = Unit

        override fun updatePosition(positionUs: Long) = Unit

        override fun close() {
            closed = true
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
