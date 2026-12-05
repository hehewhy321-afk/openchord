package com.music.openchord.desktop.audio

import com.music.bitchord.data.model.Song
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MpvVideoControllerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class NoOpIpcSession(
        private val rejectNumericOptions: Boolean = false,
    ) : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>()
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()
        val commands = CopyOnWriteArrayList<List<JsonElement>>()

        override suspend fun sendCommand(vararg args: JsonElement): JsonElement {
            val list = args.toList()
            commands.add(list)
            if (rejectNumericOptions && list.firstOrNull()?.jsonPrimitive?.content == "loadfile") {
                val options = list.lastOrNull() as? JsonObject
                if (options != null && options.values.any { (it as? JsonPrimitive)?.isString == false }) {
                    throw MpvIpcException("mpv error (invalid parameter) for request 1")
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
        assertTrue(cmd.contains("--hwdec=auto-safe"))
        assertTrue(cmd.contains("--no-audio"))
        assertTrue(cmd.contains("--mute=yes"))
        assertTrue(cmd.contains("--keep-open=yes"))
        assertFalse(cmd.contains("--no-video"))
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
}
