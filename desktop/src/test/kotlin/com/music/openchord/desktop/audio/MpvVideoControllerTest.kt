package com.music.openchord.desktop.audio

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Path

class MpvVideoControllerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class NoOpIpcSession : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>()
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()
        override suspend fun sendCommand(vararg args: JsonElement): JsonElement = JsonObject(emptyMap())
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
}
