package com.music.openchord.desktop.audio

import com.metrolist.innertubex.extraction.StreamResolveException
import com.music.bitchord.data.model.Song
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MpvVideoControllerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class NoOpIpcSession(
        private val rejectNumericOptions: Boolean = false,
        private val timePosSecProvider: (() -> Double?)? = null,
    ) : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>()
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()
        val commands = CopyOnWriteArrayList<List<JsonElement>>()

        override suspend fun sendCommand(vararg args: JsonElement): JsonElement {
            val list = args.toList()
            commands.add(list)
            val cmdName = list.firstOrNull()?.jsonPrimitive?.content
            if (rejectNumericOptions && cmdName == "loadfile") {
                val options = list.lastOrNull() as? JsonObject
                if (options != null && options.values.any { (it as? JsonPrimitive)?.isString == false }) {
                    throw MpvIpcException("mpv error (invalid parameter) for request 1")
                }
            }
            if (cmdName == "get_property" && list.getOrNull(1)?.jsonPrimitive?.content == "time-pos") {
                val pos = timePosSecProvider?.invoke()
                if (pos != null) {
                    return JsonPrimitive(pos)
                }
            }
            return JsonObject(emptyMap())
        }

        override suspend fun observeProperty(id: Int, name: String) = Unit
        override fun close() = Unit
    }

    @Test
    fun `MpvProcessSupervisor buildCommand uses silent no-audio and video flags when noAudio is enabled`() {
        val dir = tempFolder.newFolder("mpv-video").toPath()
        val supervisor = MpvProcessSupervisor(
            dataDir = dir,
            isWindows = true,
            noAudio = true,
        )

        val cmd = supervisor.buildCommand(
            binary = Path.of("C:\\mpv\\mpv.exe"),
            endpoint = "\\\\.\\pipe\\test-video",
            videoWid = 987654L,
        )

        assertTrue(cmd.contains("--wid=987654"))
        assertTrue(cmd.contains("--vo=gpu,direct3d"))
        assertTrue(cmd.contains("--gpu-api=d3d11,auto"))
        assertTrue(cmd.contains("--hwdec=auto-safe"))
        assertTrue(cmd.contains("--profile=fast"))
        assertTrue(cmd.contains("--framedrop=vo"))
        assertTrue(cmd.contains("--cache=yes"))
        assertTrue(cmd.contains("--demuxer-max-bytes=48MiB"))
        assertTrue(cmd.contains("--demuxer-readahead-secs=15"))
        assertTrue(cmd.contains("--vd-lavc-fast"))
        assertTrue(cmd.contains("--hr-seek=no"))
        assertTrue(cmd.contains("--interpolation=no"))
        assertTrue(cmd.contains("--video-sync=audio"))
        assertTrue(cmd.contains("--no-audio"))
        assertTrue(cmd.contains("--mute=yes"))
        assertTrue(cmd.contains("--keep-open=yes"))
        assertFalse(cmd.contains("--hr-seek=yes"))
        assertFalse(cmd.contains("--no-video"))
    }

    @Test
    fun `computeVideoSyncAdjustment uses deadband, smooth speed nudging, and hard seek only above 1500ms`() {
        // Within 150ms deadband: reset to baseSpeed, no seek.
        val deadband = MpvVideoController.computeVideoSyncAdjustment(
            audioPositionMs = 10_100L,
            videoPositionMs = 10_000L,
            baseSpeed = 1.0f,
            isPlaying = true,
            canSeekNow = true,
        )
        assertEquals(1.0f, deadband.speed, 0.0001f)
        assertNull(deadband.seekToMs)

        // Video behind audio by 400ms (150ms..1500ms): smooth speed-up in 1.01..1.04, NO seek!
        val behind = MpvVideoController.computeVideoSyncAdjustment(
            audioPositionMs = 10_400L,
            videoPositionMs = 10_000L,
            baseSpeed = 1.0f,
            isPlaying = true,
            canSeekNow = true,
        )
        assertTrue("Expected speed nudge in 1.01..1.04, got ${behind.speed}", behind.speed in 1.01f..1.04f)
        assertNull(behind.seekToMs)

        // Video ahead of audio by 800ms (150ms..1500ms): smooth slow-down in 0.96..0.99, NO seek!
        val ahead = MpvVideoController.computeVideoSyncAdjustment(
            audioPositionMs = 10_000L,
            videoPositionMs = 10_800L,
            baseSpeed = 1.0f,
            isPlaying = true,
            canSeekNow = true,
        )
        assertTrue("Expected speed nudge in 0.96..0.99, got ${ahead.speed}", ahead.speed in 0.96f..0.99f)
        assertNull(ahead.seekToMs)

        // Drift > 1500ms: hard seek to audioPositionMs and reset to baseSpeed.
        val largeDrift = MpvVideoController.computeVideoSyncAdjustment(
            audioPositionMs = 25_000L,
            videoPositionMs = 22_000L,
            baseSpeed = 1.25f,
            isPlaying = true,
            canSeekNow = true,
        )
        assertEquals(1.25f, largeDrift.speed, 0.0001f)
        assertEquals(25_000L, largeDrift.seekToMs)
    }

    @Test
    fun `selectPreferredVideoStream prefers smooth H264 or VP9 up to 1080p 60fps over 4K AV1`() {
        val av1_4k = DesktopVideoStream(
            videoId = "v1",
            url = "https://example.com/4k-av1.mp4",
            width = 3840,
            height = 2160,
            mimeType = "video/mp4",
            codecs = "av01.0.12M.08",
            fps = 60,
        )
        val av1_1080 = DesktopVideoStream(
            videoId = "v1",
            url = "https://example.com/1080-av1.mp4",
            width = 1920,
            height = 1080,
            mimeType = "video/mp4",
            codecs = "av01.0.08M.08",
            fps = 60,
        )
        val h264_1080_120 = DesktopVideoStream(
            videoId = "v1",
            url = "https://example.com/1080-120fps.mp4",
            width = 1920,
            height = 1080,
            mimeType = "video/mp4",
            codecs = "avc1.64002a",
            fps = 120,
        )
        val vp9_720 = DesktopVideoStream(
            videoId = "v1",
            url = "https://example.com/720-vp9.webm",
            width = 1280,
            height = 720,
            mimeType = "video/webm",
            codecs = "vp09.00.31.08",
            fps = 60,
        )
        val h264_1080 = DesktopVideoStream(
            videoId = "v1",
            url = "https://example.com/1080-h264.mp4",
            width = 1920,
            height = 1080,
            mimeType = "video/mp4",
            codecs = "avc1.640028",
            fps = 60,
        )

        val picked = MpvVideoController.selectPreferredVideoStream(
            listOf(av1_4k, av1_1080, h264_1080_120, vp9_720, h264_1080),
        )
        assertEquals(h264_1080.url, picked?.url)

        val pickedVp9OverAv1 = MpvVideoController.selectPreferredVideoStream(
            listOf(av1_4k, av1_1080, vp9_720),
        )
        assertEquals(vp9_720.url, pickedVp9OverAv1?.url)
    }

    @Test
    fun `MpvVideoController nudges playback speed for medium drift without seeking and seeks only on large drift`() =
        runBlocking {
            val dir = tempFolder.newFolder("video-sync-nudge").toPath()
            val audioSession = NoOpIpcSession(rejectNumericOptions = true)
            val videoPosSec = AtomicReference(10.0)
            val videoSession = NoOpIpcSession(
                rejectNumericOptions = true,
                timePosSecProvider = { videoPosSec.get() },
            )
            val audioEngine = MpvAudioEngine(sessionFactory = { audioSession })
            val controller = MpvVideoController(
                dataDir = dir,
                audioEngine = audioEngine,
                resolveVideoStream = { id ->
                    DesktopVideoStream(
                        videoId = id,
                        url = "https://example.com/video.mp4",
                        width = 1920,
                        height = 1080,
                        mimeType = "video/mp4",
                        codecs = "avc1.640028",
                    )
                },
                sessionFactoryOverride = { videoSession },
            )

            try {
                audioEngine.loadTrack(
                    generation = 1L,
                    url = "https://example.com/audio.opus",
                    startPlaying = true,
                    startPositionMs = 10_400L, // 400ms ahead of videoPosSec (10.0s)
                )
                controller.attachVideoSurface(777888L)
                controller.setTargetSong(
                    Song(
                        videoId = "vid-sync",
                        title = "Sync Video",
                        artist = "Artist",
                        thumbnailUrl = null,
                        fromAutoplay = false,
                        isVideo = true,
                    ),
                    enabled = true,
                )

                var attempts = 0
                while (controller.state.value.status != DesktopVideoStatus.PLAYING && attempts++ < 60) {
                    delay(25)
                }
                assertEquals(DesktopVideoStatus.PLAYING, controller.state.value.status)

                // Wait for sync loop tick(s) with 400ms drift.
                delay(700)
                val seeksDuringMediumDrift = videoSession.commands.filter {
                    it.firstOrNull()?.jsonPrimitive?.content == "seek"
                }
                assertTrue("Medium 400ms drift must NOT trigger hard seek", seeksDuringMediumDrift.isEmpty())

                val speedCmds = videoSession.commands.filter {
                    it.size >= 3 &&
                        it[0].jsonPrimitive.content == "set_property" &&
                        it[1].jsonPrimitive.content == "speed"
                }
                val nudgedSpeed = speedCmds.last()[2].jsonPrimitive.doubleOrNull ?: 1.0
                assertTrue("Expected speed nudge > 1.005 for 400ms behind drift, got $nudgedSpeed", nudgedSpeed in 1.005..1.045)

                // Now simulate large >1500ms drift (user seek / severe desync).
                audioEngine.seekMs(25_000L)
                videoPosSec.set(10.0)
                var seekAttempts = 0
                while (seekAttempts++ < 60) {
                    val hasSeek = videoSession.commands.any { it.firstOrNull()?.jsonPrimitive?.content == "seek" }
                    if (hasSeek) break
                    delay(50)
                }
                assertTrue(
                    "Large >1500ms drift must trigger absolute seek",
                    videoSession.commands.any { it.firstOrNull()?.jsonPrimitive?.content == "seek" },
                )
            } finally {
                controller.shutdown()
                audioEngine.shutdown()
            }
        }

    @Test
    fun `MpvVideoController reports UNAVAILABLE when neither direct extract nor MV version yields a video stream`() =
        runBlocking {
            val dir = tempFolder.newFolder("video-ctrl").toPath()
            val audioEngine = MpvAudioEngine(sessionFactory = { NoOpIpcSession() })
            val controller = MpvVideoController(
                dataDir = dir,
                audioEngine = audioEngine,
                resolveVideoVersion = { null },
                resolveVideoStream = { null },
            )

            try {
                controller.attachVideoSurface(123456L)
                controller.setTargetSong(
                    Song(
                        videoId = "abc",
                        title = "No Video Track",
                        artist = "Artist",
                        thumbnailUrl = null,
                        fromAutoplay = false,
                    ),
                    enabled = true,
                )
                var attempts = 0
                while (controller.state.value.status == DesktopVideoStatus.IDLE ||
                    controller.state.value.status == DesktopVideoStatus.RESOLVING
                ) {
                    if (attempts++ > 40) break
                    delay(25)
                }
                assertEquals(DesktopVideoStatus.UNAVAILABLE, controller.state.value.status)

                controller.setTargetSong(null, enabled = false)
                delay(50)
                assertEquals(DesktopVideoStatus.IDLE, controller.state.value.status)
            } finally {
                controller.shutdown()
                audioEngine.shutdown()
            }
        }

    @Test
    fun `MpvVideoController formats loadfile start option as string for mpv 0_42 compatibility`() =
        runBlocking {
            val dir = tempFolder.newFolder("video-start-opt").toPath()
            val audioSession = NoOpIpcSession(rejectNumericOptions = true)
            val videoSession = NoOpIpcSession(rejectNumericOptions = true)
            val audioEngine = MpvAudioEngine(sessionFactory = { audioSession })
            val controller = MpvVideoController(
                dataDir = dir,
                audioEngine = audioEngine,
                resolveVideoStream = { id ->
                    DesktopVideoStream(
                        videoId = id,
                        url = "https://example.com/video.mp4",
                        width = 1920,
                        height = 1080,
                    )
                },
                sessionFactoryOverride = { videoSession },
            )

            try {
                audioEngine.loadTrack(
                    generation = 1L,
                    url = "https://example.com/audio.opus",
                    startPlaying = true,
                    startPositionMs = 12_500L,
                )
                controller.attachVideoSurface(555666L)
                controller.setTargetSong(
                    Song(
                        videoId = "vid-123",
                        title = "Test Video",
                        artist = "Artist",
                        thumbnailUrl = null,
                        fromAutoplay = false,
                        isVideo = true,
                    ),
                    enabled = true,
                )

                var attempts = 0
                while (controller.state.value.status == DesktopVideoStatus.IDLE ||
                    controller.state.value.status == DesktopVideoStatus.RESOLVING
                ) {
                    if (attempts++ > 60) break
                    delay(25)
                }

                assertEquals(DesktopVideoStatus.PLAYING, controller.state.value.status)
                assertEquals("1080p", controller.state.value.resolutionLabel)

                val loadCmd = videoSession.commands.last { it.first().jsonPrimitive.content == "loadfile" }
                val optionsObj = loadCmd.last().jsonObject
                val startPrim = optionsObj["start"]!!.jsonPrimitive
                assertTrue("start option must be serialized as JSON string for mpv", startPrim.isString)
                assertEquals("12.500", startPrim.content)
            } finally {
                controller.shutdown()
                audioEngine.shutdown()
            }
        }

    @Test
    fun `audio and video MpvProcessSupervisor instances allocate distinct IPC endpoints`() {
        val root = tempFolder.newFolder("mpv-distinct-ipc").toPath()
        val fakeExe = root.resolve("bin/mpv.exe").also {
            Files.createDirectories(it.parent)
            Files.writeString(it, "fake")
        }
        val stubProcess: (List<String>) -> Process = {
            object : Process() {
                @Volatile var destroyed = false
                override fun getOutputStream() = ByteArrayOutputStream()
                override fun getInputStream() = ByteArrayInputStream(ByteArray(0))
                override fun getErrorStream() = ByteArrayInputStream(ByteArray(0))
                override fun waitFor() = 0
                override fun exitValue() = 0
                override fun destroy() { destroyed = true }
                override fun isAlive() = !destroyed
            }
        }

        val audioSupervisor = MpvProcessSupervisor(
            dataDir = root.resolve("data"),
            overridePath = { fakeExe.toString() },
            appDir = null,
            pathEnv = "",
            isWindows = true,
            noAudio = false,
            processStarter = stubProcess,
        )
        val videoSupervisor = MpvProcessSupervisor(
            dataDir = root.resolve("data"),
            overridePath = { fakeExe.toString() },
            appDir = null,
            pathEnv = "",
            isWindows = true,
            noAudio = true,
            processStarter = stubProcess,
        )
        try {
            val audioLaunch = audioSupervisor.start()
            val videoLaunch = videoSupervisor.start(123456L)
            assertNotEquals(audioLaunch.endpoint, videoLaunch.endpoint)
            assertTrue(audioLaunch.endpoint.startsWith("""\\.\pipe\openchord-mpv-audio-"""))
            assertTrue(videoLaunch.endpoint.startsWith("""\\.\pipe\openchord-mpv-video-"""))
        } finally {
            audioSupervisor.close()
            videoSupervisor.close()
        }
    }

    @Test
    fun `resolveVideoWithFallbacks uses hedged visionOS client and NewPipe fallback`(): Unit = runBlocking {
        val visionStream = DesktopVideoStream(
            videoId = "vid_1",
            url = "https://example.com/vision.mp4",
            height = 720,
        )
        val hedged = MpvVideoController.resolveVideoWithFallbacks(
            videoId = "vid_1",
            visionOsDelayMs = 20L,
            extractUsual = { _, _, _ ->
                delay(200L)
                DesktopVideoStream("vid_1", "https://example.com/slow.mp4", height = 1080)
            },
            extractVisionOs = { _, _ -> visionStream },
            extractNewPipe = { _, _ -> null },
        )
        assertEquals("https://example.com/vision.mp4", hedged?.url)

        val ageRecovered = MpvVideoController.resolveVideoWithFallbacks(
            videoId = "vid_2",
            visionOsDelayMs = 500L,
            extractUsual = { _, _, ageRestricted ->
                if (!ageRestricted) {
                    throw StreamResolveException(StreamResolveException.Reason.AGE_RESTRICTED, "age gate")
                }
                DesktopVideoStream("vid_2", "https://example.com/age.mp4", height = 720)
            },
            extractVisionOs = { _, _ -> null },
            extractNewPipe = { _, _ -> null },
        )
        assertEquals("https://example.com/age.mp4", ageRecovered?.url)

        val newPipeRecovered = MpvVideoController.resolveVideoWithFallbacks(
            videoId = "vid_3",
            visionOsDelayMs = 50L,
            extractUsual = { _, _, _ ->
                throw StreamResolveException(StreamResolveException.Reason.NO_PLAYABLE_STREAM, "refused")
            },
            extractVisionOs = { _, _ -> null },
            extractNewPipe = { _, _ ->
                DesktopVideoStream("vid_3", "https://example.com/newpipe.mp4", height = 720)
            },
        )
        assertEquals("https://example.com/newpipe.mp4", newPipeRecovered?.url)

        var newPipeCalledForNoMusicVideo = false
        val noVideo = MpvVideoController.resolveVideoWithFallbacks(
            videoId = "vid_4",
            visionOsDelayMs = 50L,
            extractUsual = { _, _, _ ->
                throw StreamResolveException(StreamResolveException.Reason.NO_MUSIC_VIDEO, "still cover")
            },
            extractVisionOs = { _, _ -> null },
            extractNewPipe = { _, _ ->
                newPipeCalledForNoMusicVideo = true
                DesktopVideoStream("vid_4", "https://example.com/unused.mp4", height = 720)
            },
        )
        assertNull(noVideo)
        assertFalse(newPipeCalledForNoMusicVideo)
    }
}
