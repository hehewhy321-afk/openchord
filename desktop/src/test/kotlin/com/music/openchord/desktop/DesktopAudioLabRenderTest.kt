package com.music.openchord.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.ImageComposeScene
import com.music.bitchord.playback.audiolab.AudioLabController
import com.music.bitchord.playback.audiolab.AudioLabState
import com.music.bitchord.playback.audiolab.EightDPresets
import com.music.bitchord.playback.audiolab.LabEqPresets
import com.music.bitchord.playback.audiolab.LabEqSettings
import com.music.bitchord.playback.audiolab.LoudnessSettings
import com.music.bitchord.playback.audiolab.ReverbPresets
import com.music.bitchord.playback.audiolab.ReverbSettings
import com.music.bitchord.playback.audiolab.SpatialSettings
import com.music.bitchord.playback.audiolab.StageSettings
import com.music.bitchord.ui.audiolab.AudioLabFlowHost
import com.music.bitchord.ui.audiolab.AudioLabHostBridge
import com.music.bitchord.ui.audiolab.AudioLabSubPage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopAudioLabRenderTest {

    @Test
    fun `Mochy Audio Lab hub, equalizer, fx, and 3D stage render cleanly on Desktop Compose`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val initialState = AudioLabState(
            eq = LabEqSettings(
                enabled = true,
                presetId = "rock",
                nodes = LabEqPresets.BuiltIn.first { it.id == "rock" }.nodes,
                preamp = -1.5,
                autoPreamp = true,
            ),
            reverb = ReverbSettings(enabled = true).withPreset(ReverbPresets.All.first { it.id == "hall" }),
            eightD = EightDPresets.Balanced,
            loudness = LoudnessSettings(enabled = true, boostDb = 4f, compression = 0.35f),
            spatial = SpatialSettings(enabled = true),
            stage = StageSettings(enabled = true),
        )
        val controller = AudioLabController(
            initialState = initialState,
            autoEqRepository = null,
            scope = scope,
            onStateChanged = {},
        )
        val host = AudioLabHostBridge(
            qualitySummary = "Lossless",
            qualityResolution = 1f,
            transitionSummary = "Automix",
            transitionActive = true,
            audioPassSummary = "mpv Audio",
            normalizationEnabled = true,
            currentVolume = 0.72f,
            atmosDecoderLabel = "mpv FFmpeg",
            atmosSpatializerLabel = "lavfi DSP",
        )
        val outDir = System.getenv("OPENCHORD_RENDER_DIR")?.takeIf { it.isNotBlank() }?.let(::File)

        try {
            val pages = listOf(
                AudioLabSubPage.Hub to "audiolab_hub_desktop.png",
                AudioLabSubPage.Equalizer to "audiolab_equalizer_desktop.png",
                AudioLabSubPage.AudioFx to "audiolab_fx_desktop.png",
                AudioLabSubPage.Stage to "audiolab_stage_desktop.png",
            )
            for ((page, fileName) in pages) {
                val scene = ImageComposeScene(width = 1080, height = 820) {
                    MaterialTheme(colorScheme = darkColorScheme()) {
                        AudioLabFlowHost(
                            controller = controller,
                            host = host,
                            onExit = {},
                            initialPage = page,
                        )
                    }
                }
                try {
                    val image = scene.render(nanoTime = 1_000_000_000L)
                    val pngBytes = image.encodeToData(EncodedImageFormat.PNG)?.bytes
                    assertTrue("Rendered PNG for $page should be non-empty", pngBytes != null && pngBytes.size > 2048)
                    if (outDir != null && pngBytes != null) {
                        outDir.mkdirs()
                        File(outDir, fileName).writeBytes(pngBytes)
                    }
                } finally {
                    scene.close()
                }
            }
        } finally {
            scope.cancel()
        }
    }
}
