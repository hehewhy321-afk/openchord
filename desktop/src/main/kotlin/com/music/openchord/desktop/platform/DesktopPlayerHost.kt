package com.music.openchord.desktop.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.listentogether.PartyReaction
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.AudioOutputDevice
import com.music.bitchord.ui.player.AudioOutputKind
import com.music.bitchord.ui.player.CanvasVideoSpec
import com.music.bitchord.ui.player.LyricsRomanizationResult
import com.music.bitchord.ui.player.LyricsTranslationResult
import com.music.bitchord.ui.player.OutputFormatUi
import com.music.bitchord.ui.player.PartyUi
import com.music.bitchord.ui.player.PlayerHost
import com.music.bitchord.ui.player.PlayerSettingsSource
import com.music.bitchord.ui.player.SystemVolume
import com.music.openchord.desktop.audio.AudioDeviceInfo
import com.music.openchord.desktop.audio.DesktopVideoStatus
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvVideoController
import com.music.openchord.desktop.audio.MpvVideoSurface
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.music.bitchord.ui.components.TrackDownloadUi

/**
 * Desktop implementation of [PlayerHost], bridging `:sharedUi` player infrastructure
 * to [DesktopSettingsStore], [MpvAudioEngine], and [LyricsTranslation].
 */
class DesktopPlayerHost(
    settings: DesktopSettingsStore,
    private val engine: MpvAudioEngine,
    private val onBannerMessage: (String) -> Unit = {},
    externalScope: CoroutineScope? = null,
    override val party: StateFlow<PartyUi> = MutableStateFlow(PartyUi()).asStateFlow(),
    override val partyReactions: SharedFlow<PartyReaction> = MutableSharedFlow<PartyReaction>().asSharedFlow(),
    private val onSendPartyReaction: (String) -> Unit = {},
    private val onTogglePartyQueueVote: (String) -> Unit = {},
    private val onPublishPartyKaraokeSync: (Boolean, Float, Int, Long, String) -> Unit = { _, _, _, _, _ -> },
    private val videoModeEnabled: StateFlow<Boolean> = MutableStateFlow(true),
    private val videoController: MpvVideoController? = null,
    private val onSelectVersion: ((Boolean) -> Unit)? = null,
    private val onOpenEqualizer: (() -> Unit)? = null,
    override val versionSwitchPending: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow(),
    override val versionSwitchTargetVideo: StateFlow<Boolean?> = MutableStateFlow(null).asStateFlow(),
    private val downloadedIds: StateFlow<Set<String>> = MutableStateFlow<Set<String>>(emptySet()).asStateFlow(),
    private val downloadProgress: StateFlow<Map<String, Float>> = MutableStateFlow<Map<String, Float>>(emptyMap()).asStateFlow(),
    private val onToggleDownload: ((Song) -> Unit)? = null,
) : PlayerHost {

    override val canToggleVersion: Boolean get() = onSelectVersion != null

    override fun selectPlaybackVersion(video: Boolean) {
        onSelectVersion?.invoke(video)
    }

    override val equalizerAvailable: Boolean get() = onOpenEqualizer != null

    override fun openEqualizer() {
        onOpenEqualizer?.invoke()
    }

    override fun downloadState(song: Song): StateFlow<TrackDownloadUi> {
        if (song.localPath != null || song.videoId.startsWith("local:")) {
            return MutableStateFlow(TrackDownloadUi.Downloaded).asStateFlow()
        }
        return combine(downloadedIds, downloadProgress) { saved, active ->
            val progress = active[song.videoId]
            when {
                progress != null -> TrackDownloadUi.Downloading(progress)
                song.videoId in saved -> TrackDownloadUi.Downloaded
                else -> TrackDownloadUi.Idle
            }
        }.stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = when {
                downloadProgress.value[song.videoId] != null -> TrackDownloadUi.Downloading(downloadProgress.value[song.videoId])
                song.videoId in downloadedIds.value -> TrackDownloadUi.Downloaded
                else -> TrackDownloadUi.Idle
            },
        )
    }

    override fun toggleDownload(song: Song) {
        onToggleDownload?.invoke(song)
    }

    override fun sendPartyReaction(emoji: String) = onSendPartyReaction(emoji)
    override fun togglePartyQueueVote(videoId: String) = onTogglePartyQueueVote(videoId)
    override fun publishPartyKaraokeSync(
        enabled: Boolean,
        vocalLevel: Float,
        lineIndex: Int,
        positionMs: Long,
        trackVideoId: String,
    ) = onPublishPartyKaraokeSync(enabled, vocalLevel, lineIndex, positionMs, trackVideoId)

    private val scope: CoroutineScope = externalScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val settings: PlayerSettingsSource = settings

    private val selectedDeviceName = MutableStateFlow<String?>(null)

    override val volume: SystemVolume = DesktopSystemVolume(
        settingsStore = settings,
        engine = engine,
        scope = scope,
    )

    override val outputFormat: StateFlow<OutputFormatUi> =
        engine.activeSampleRateHz
            .map(::formatOutputUi)
            .stateIn(
                scope = scope,
                started = SharingStarted.Eagerly,
                initialValue = formatOutputUi(engine.activeSampleRateHz.value),
            )

    override val musicVideoSupported: Boolean get() = true

    override fun showsMusicVideoPicture(videoId: String): Boolean = videoModeEnabled.value

    @Composable
    override fun MusicVideo(
        videoId: String,
        fit: Boolean,
        onRenderedChanged: (Boolean) -> Unit,
        modifier: Modifier,
    ) {
        val attached by engine.videoAttached.collectAsStateWithLifecycle()
        val videoState = videoController?.state?.collectAsStateWithLifecycle()?.value
        val active = if (videoController != null) {
            videoState?.status == DesktopVideoStatus.PLAYING
        } else {
            attached
        }
        LaunchedEffect(videoId, active) {
            onRenderedChanged(active)
        }
        // Keep SwingPanel free of overlaid Compose controls so heavyweight AWT painting stays clean.
        MpvVideoSurface(
            engine = engine,
            videoController = videoController,
            modifier = modifier,
        )
    }

    override val lyricsShareAvailable: Boolean get() = false

    override fun cachedCanvas(song: Song): CanvasArtwork? = null

    override suspend fun canvasFor(song: Song): CanvasArtwork? = null

    @Composable
    override fun CanvasVideo(spec: CanvasVideoSpec, modifier: androidx.compose.ui.Modifier) = Unit

    @Composable
    override fun rememberRemoteArtworkUrl(song: Song?): String? = song?.thumbnailUrl

    @Composable
    override fun rememberAudioOutputs(): List<AudioOutputDevice> {
        val rawDevices by engine.devices.collectAsStateWithLifecycle()
        val activeName by selectedDeviceName.collectAsStateWithLifecycle()
        return mapAudioOutputs(rawDevices, activeName)
    }

    /** Returns the current mapped audio outputs for non-Composable callers and tests. */
    fun currentAudioOutputs(): List<AudioOutputDevice> =
        mapAudioOutputs(engine.devices.value, selectedDeviceName.value)

    @Composable
    override fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit = onOpen

    override fun selectAudioOutput(id: Int?) {
        val mapped = currentAudioOutputs()
        val chosen = if (id == null) {
            null
        } else {
            val index = mapped.indexOfFirst { it.id == id }
            engine.devices.value.getOrNull(index)
        }
        val targetName = chosen?.name ?: "auto"
        selectedDeviceName.value = targetName
        engine.selectAudioDevice(targetName)
    }

    override suspend fun translateLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsTranslationResult =
        when (val result = LyricsTranslation.translate(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.Result.Translated -> LyricsTranslationResult.Translated(result.lines)
            is LyricsTranslation.Result.SameLanguage -> LyricsTranslationResult.SameLanguage(result.language)
            LyricsTranslation.Result.Unavailable -> LyricsTranslationResult.Unavailable
        }

    override suspend fun romanizeLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsRomanizationResult =
        when (val result = LyricsTranslation.romanize(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.RomanizationResult.Romanized -> LyricsRomanizationResult.Romanized(result.lines)
            LyricsTranslation.RomanizationResult.AlreadyRomanized -> LyricsRomanizationResult.AlreadyRomanized
            LyricsTranslation.RomanizationResult.Unavailable -> LyricsRomanizationResult.Unavailable
        }

    override fun showMessage(message: String) {
        onBannerMessage(message)
    }

    @Composable
    override fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit) {
        val format by outputFormat.collectAsStateWithLifecycle()
        val activeOutput = rememberAudioOutputs().firstOrNull { it.isActive }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Desktop Audio Pipeline") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Engine: mpv JSON-IPC",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Output: ${activeOutput?.name?.ifBlank { null } ?: "System Default"}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Format: ${format.summary.ifBlank { if (isPlaying) "PCM" else "Idle" }}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            },
        )
    }

    private fun mapAudioOutputs(
        devices: List<AudioDeviceInfo>,
        activeName: String?,
    ): List<AudioOutputDevice> {
        if (devices.isEmpty()) return emptyList()
        val effectiveActive = activeName?.takeIf { candidate -> devices.any { it.name == candidate } }
            ?: devices.first().name
        return devices.mapIndexed { index, info ->
            val label = info.description.ifBlank { info.name }
            AudioOutputDevice(
                id = stableIdFor(index, info.name),
                name = label,
                kind = inferKind(info),
                isActive = info.name == effectiveActive,
            )
        }
    }

    private fun stableIdFor(index: Int, name: String): Int =
        ((name.hashCode() and 0x7FFF_0000) or (index and 0xFFFF)).coerceAtLeast(1)

    private fun inferKind(info: AudioDeviceInfo): AudioOutputKind {
        val haystack = "${info.name} ${info.description}".lowercase(Locale.ROOT)
        return when {
            "bluetooth" in haystack || "bluez" in haystack -> AudioOutputKind.BLUETOOTH
            "usb" in haystack || "dac" in haystack -> AudioOutputKind.USB
            "hdmi" in haystack || "displayport" in haystack -> AudioOutputKind.HDMI
            "headphone" in haystack || "analog" in haystack || "jack" in haystack -> AudioOutputKind.WIRED
            else -> AudioOutputKind.OTHER
        }
    }

    private fun formatOutputUi(sampleRateHz: Int?): OutputFormatUi {
        val rate = sampleRateHz?.takeIf { it > 0 } ?: return OutputFormatUi()
        val kHz = "%.1f".format(Locale.ROOT, rate / 1000f).removeSuffix(".0")
        return OutputFormatUi(
            summary = "PCM · $kHz kHz",
            bitPerfect = false,
            dacLimited = false,
        )
    }

    private class DesktopSystemVolume(
        private val settingsStore: DesktopSettingsStore,
        private val engine: MpvAudioEngine,
        scope: CoroutineScope,
    ) : SystemVolume {
        private val _level = MutableStateFlow(settingsStore.desktopVolume.value)
        override val level: StateFlow<Float> = _level.asStateFlow()

        init {
            engine.setVolume(_level.value)
            scope.launch {
                engine.state.map { it.volume }.collect { engineVol ->
                    _level.value = engineVol
                }
            }
        }

        override fun set(level: Float) {
            val clamped = level.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            _level.value = clamped
            engine.setVolume(clamped)
            settingsStore.setDesktopVolume(clamped)
        }

        override fun refresh() {
            _level.value = engine.state.value.volume
        }
    }
}
