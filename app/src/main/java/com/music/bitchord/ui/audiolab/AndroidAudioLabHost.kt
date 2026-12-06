package com.music.bitchord.ui.audiolab

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.BitPerfectMode
import com.music.bitchord.data.sources.DeviceCodecs
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.playback.AudioRouting
import com.music.bitchord.playback.audiolab.AudioLabController
import com.music.bitchord.playback.audiolab.AutoEqRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** Process-wide [AudioLabController] backed by [AppSettings.audioLabState] and local AutoEQ cache. */
object AndroidAudioLabController {
    @Volatile
    private var instance: AudioLabController? = null

    val controllerOrNull: AudioLabController?
        get() = instance

    fun get(context: Context): AudioLabController = instance ?: synchronized(this) {
        instance ?: AudioLabController(
            initialState = AppSettings.audioLabState.value,
            autoEqRepository = AutoEqRepository(File(context.applicationContext.filesDir, "autoeq")),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            onStateChanged = { next -> AppSettings.setAudioLabState(next) },
        ).also { instance = it }
    }
}

@Composable
fun AndroidAudioLabScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val controller = remember(context) { AndroidAudioLabController.get(context) }

    val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val crossfadeSeconds by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val smartFade by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val bitPerfect by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
    val normalization by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val output by AudioOutputStatus.current.collectAsStateWithLifecycle()

    var currentVolume by remember { mutableFloatStateOf(readMusicVolume(context)) }
    var atmosSpatializer by remember { mutableStateOf("Checking…") }

    LaunchedEffect(context) {
        atmosSpatializer = withContext(Dispatchers.Default) { spatializerLabel(context) }
        while (true) {
            currentVolume = readMusicVolume(context)
            delay(250)
        }
    }

    val qualities = AudioQuality.entries
    val qualityIdx = qualities.indexOf(wifiQuality).coerceAtLeast(0)
    val qualityResolution = when (wifiQuality) {
        AudioQuality.LOW -> 0.15f
        AudioQuality.MEDIUM -> 0.45f
        AudioQuality.HIGH -> 0.72f
        AudioQuality.LOSSLESS -> 1f
    }

    val transitionIdx = when {
        smartFade -> 2
        crossfadeSeconds > 0 -> 1
        else -> 0
    }
    val transitionSummary = when (transitionIdx) {
        2 -> "Automix"
        1 -> "Crossfade ${crossfadeSeconds}s"
        else -> "Off"
    }

    val usbPlugged = output.isUsb || output.routeKind == AudioRouting.Kind.USB
    val bitPerfectActive = bitPerfect != BitPerfectMode.OFF && (usbPlugged || output.sink.contains("Bit", ignoreCase = true))
    val audioPassSummary = when {
        bitPerfectActive -> "Bit-Perfect Active"
        usbPlugged -> output.deviceName.ifBlank { "USB DAC" }
        output.routeKind == AudioRouting.Kind.BLUETOOTH -> "Bluetooth"
        else -> if (bitPerfect == BitPerfectMode.OFF) "Standard" else "Armed (${bitPerfect.name.replace('_', ' ')})"
    }

    val host = AudioLabHostBridge(
        qualitySummary = wifiQuality.name.lowercase().replaceFirstChar { it.uppercase() },
        qualityResolution = qualityResolution,
        transitionSummary = transitionSummary,
        transitionActive = transitionIdx != 0,
        audioPassSummary = audioPassSummary,
        usbDacPlugged = usbPlugged,
        bitPerfectBypassActive = bitPerfectActive,
        normalizationEnabled = normalization,
        onNormalizationChange = { enabled -> AppSettings.setLoudnessNormalization(enabled) },
        currentVolume = currentVolume,
        atmosDecoderLabel = if (DeviceCodecs.playsDolbyAtmos) "Supported" else "Stereo Fallback",
        atmosSpatializerLabel = atmosSpatializer,
        qualityOptions = qualities.map { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
        selectedQualityIndex = qualityIdx,
        onSelectQualityIndex = { i -> qualities.getOrNull(i)?.let { q -> AppSettings.setAudioQualityWifi(q) } },
        qualityFootnote = "Controls Wi-Fi streaming quality ceiling. Lossless streams are preserved through the Float32 DSP chain.",
        transitionOptions = listOf("Off", "Crossfade", "Automix"),
        selectedTransitionIndex = transitionIdx,
        onSelectTransitionIndex = { idx ->
            when (idx) {
                0 -> {
                    AppSettings.setSmartFadeEnabled(false)
                    AppSettings.setCrossfadeSeconds(0)
                }
                1 -> {
                    AppSettings.setSmartFadeEnabled(false)
                    if (crossfadeSeconds <= 0) AppSettings.setCrossfadeSeconds(4)
                }
                else -> AppSettings.setSmartFadeEnabled(true)
            }
        },
        crossfadeSeconds = crossfadeSeconds.coerceAtLeast(1).toFloat(),
        onCrossfadeSecondsChange = { sec -> AppSettings.setCrossfadeSeconds(sec.roundToInt().coerceIn(0, 12)) },
        gaplessEnabled = true,
        onGaplessChange = {},
        audioPassEnabled = bitPerfect != BitPerfectMode.OFF,
        onAudioPassChange = { on ->
            AppSettings.setBitPerfectMode(if (on) BitPerfectMode.USB_DIRECT else BitPerfectMode.OFF)
        },
        audioPassRouteDetail = output.deviceName.ifBlank { output.routeKind.name },
        audioPassFootnote = "Bit-Perfect USB DAC / exclusive output bypasses software EQ and Audio FX so original PCM samples reach the DAC untouched.",
    )

    AudioLabFlowHost(
        controller = controller,
        host = host,
        onExit = onBack,
    )
}

private fun readMusicVolume(context: Context): Float = runCatching {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    (am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max).coerceIn(0f, 1f)
}.getOrDefault(0.7f)

private fun spatializerLabel(context: Context): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) return "Software"
    return runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val sp = am.spatializer
        when {
            !sp.isAvailable -> "Unavailable"
            sp.isEnabled -> "System On"
            else -> "System Off"
        }
    }.getOrDefault("Software")
}
