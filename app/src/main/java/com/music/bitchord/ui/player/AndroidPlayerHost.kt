package com.music.bitchord.ui.player

import com.music.bitchord.wear.WearBridge
import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.appearance.AudioVisualizerStyle
import com.music.bitchord.data.appearance.BedsideClockFace
import com.music.bitchord.data.appearance.BedsideNightTint
import com.music.bitchord.data.appearance.DeckColorMode
import com.music.bitchord.data.appearance.DeckSkinParseResult
import com.music.bitchord.data.appearance.IpodTheme
import com.music.bitchord.data.appearance.IpodWheelColor
import com.music.bitchord.data.appearance.LyricsMotionStyle
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.playback.MusicOnlyPlayback
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.playback.AudioRouting
import com.music.bitchord.playback.AutoMixVisualFeed
import com.music.bitchord.playback.audio.bitperfect.BitPerfectOutput
import com.music.bitchord.playback.audio.bitperfect.DacVolume
import com.music.bitchord.playback.cast.CastController
import com.music.bitchord.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberSnapshotBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.snapshotBackdropSource
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.menuBackdropFrost
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The phone's answers to [PlayerHost]: AppSettings, the Media3 Canvas decoder,
 * AudioRouting and the music stream's volume, the party, and the lyric
 * translation endpoint — each exactly what the player read directly before it
 * moved into the shared module.
 */
class AndroidPlayerHost(context: Context) : PlayerHost {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val main = Handler(Looper.getMainLooper())

    override val equalizerAvailable: Boolean get() = onOpenEqualizerRequest != null

    override fun openEqualizer() {
        onOpenEqualizerRequest?.invoke()
    }

    override val canToggleVersion: Boolean get() = onSelectVersionRequest != null

    override val versionSwitchPending: StateFlow<Boolean> =
        combine(
            versionSwitchPendingState,
            AppSettings.versionAlignmentInProgress,
        ) { resolving, aligning -> resolving || aligning }
            .stateIn(scope, SharingStarted.Eagerly, false)

    override val versionSwitchTargetVideo: StateFlow<Boolean?> get() = versionSwitchTargetVideoState.asStateFlow()

    override fun selectPlaybackVersion(video: Boolean) {
        onSelectVersionRequest?.invoke(video)
    }

    override val autoMixVisualState get() = AutoMixVisualFeed.state

    override fun onAutoMixScrubIntent() = AutoMixVisualFeed.cancel()

    @Composable
    override fun autoMixIncomingReveal(
        eased: () -> Float,
        reducedMotion: () -> Boolean,
        generation: Long,
        blur: Boolean,
    ): Modifier = androidAutoMixIncomingReveal(eased, reducedMotion, generation, blur)

    override val supportsAutoMixCanvas: Boolean get() = true


    override val settings: PlayerSettingsSource = object : PlayerSettingsSource {
        override val animatedCanvas get() = AppSettings.animatedCanvas
        override val audioQualityCellular get() = AppSettings.audioQualityCellular
        override val audioQualityWifi get() = AppSettings.audioQualityWifi
        override val canvasOverCellular get() = AppSettings.canvasOverCellular
        override val fullBleedArtwork get() = AppSettings.fullBleedArtwork
        override val showTotalDuration get() = AppSettings.showTotalDuration
        override val hideSongStatus get() = AppSettings.hideSongStatus
        override val hideLyricsPreview get() = AppSettings.hideLyricsPreview
        override val showQueueHistory get() = AppSettings.showQueueHistory
        override val hideVolumeBar get() = AppSettings.hideVolumeBar
        override val hideStatusBar get() = AppSettings.hideStatusBarInPlayer
        override val lastPlayerScreen get() = AppSettings.lastPlayerScreen
        override val playerTheme get() = AppSettings.playerTheme
        override val deckLayout get() = AppSettings.playerDeckLayout
        override val deckThemeId get() = AppSettings.playerDeckThemeId
        override val deckColorMode get() = AppSettings.playerDeckColorMode
        override val deckCustomAccent get() = AppSettings.playerDeckCustomAccent
        override val deckCustomSkins get() = AppSettings.playerDeckCustomSkins
        override val lyricsBlur get() = AppSettings.lyricsBlur
        override val lyricsMotionStyle get() = AppSettings.lyricsMotionStyle
        override val lyricMotionStyle get() = AppSettings.lyricMotionStyle
        override val playbackSpeed get() = AppSettings.playbackSpeed
        override val soundStyle get() = AppSettings.soundStyle
        override val soundPitchSemitones get() = AppSettings.soundPitchSemitones
        override val soundOctave get() = AppSettings.soundOctave
        override val soundRoom get() = AppSettings.soundRoom
        override val mixEnabled get() = AppSettings.mixEnabled
        override val bitPerfectEnabled get() = com.music.bitchord.playback.audio.bitperfect.BitPerfectOutput.ready
        override val lyricsGlow get() = AppSettings.lyricsGlow
        override val lyricsTinted get() = AppSettings.lyricsTinted
        override val lyricsTextScale get() = AppSettings.lyricsTextScale
        override val lyricsLineSpacingScale get() = AppSettings.lyricsLineSpacingScale
        override val coverCornerRadiusDp get() = AppSettings.coverCornerRadiusDp
        override val homeStyle get() = AppSettings.homeStyle
        override val playlistStyle get() = AppSettings.playlistStyle
        override val playerSliderStyle get() = AppSettings.playerSliderStyle
        override val visualizerStyle get() = AppSettings.visualizerStyle
        override val blurStrengthDp get() = AppSettings.blurStrengthDp
        override val blurQuality get() = AppSettings.blurQuality
        override val elementBlur get() = AppSettings.elementBlur
        override val animationSpeed get() = AppSettings.animationSpeed
        override val hideNavBarInPlayer get() = AppSettings.hideNavBarInPlayer
        override val keepScreenOnInPlayer get() = AppSettings.keepScreenOnInPlayer
        override val hidePlayerHandle get() = AppSettings.hidePlayerHandle
        override val swipeDownAnywhereToClose get() = AppSettings.swipeDownAnywhereToClose
        override val posterVisualizer get() = AppSettings.posterVisualizer
        override val ipodTheme get() = AppSettings.ipodTheme
        override val ipodWheelColor get() = AppSettings.ipodWheelColor
        override val ipodTallScreen get() = AppSettings.ipodTallScreen
        override val bedsideClockFace get() = AppSettings.bedsideClockFace
        override val bedsideNightTint get() = AppSettings.bedsideNightTint
        override val bedsideKeepAwake get() = AppSettings.bedsideKeepAwake
        override val swipeRightAction get() = AppSettings.swipeRightAction
        override val swipeLeftAction get() = AppSettings.swipeLeftAction
        override val lyricsOffsetMs get() = AppSettings.lyricsOffsetMs
        override val lyricsSourceOrder get() = AppSettings.lyricsSourceOrder
        override val meteredConnection get() = AppSettings.meteredConnection
        override val streamCeilingOverride get() = AppSettings.streamCeilingOverride
        override val preferUsbDac get() = AppSettings.preferUsbDac
        override val disableSpotifyCanvas get() = AppSettings.disableSpotifyCanvas
        override val prioritizeSpotifyCanvas get() = AppSettings.effectivePrioritizeSpotifyCanvas
        override val reduceAnimation get() = AppSettings.reduceAnimation
        override val reduceDynamicBlur get() = AppSettings.reduceDynamicBlur
        override val disableBlendEffects get() = AppSettings.disableBlendEffects
        override val showNerdStats get() = AppSettings.showNerdStats
        override val showBestPart get() = AppSettings.showBestPart
        override val showListenTogetherButton get() = AppSettings.showListenTogetherButton
        override val showPlayerDownloadButton get() = AppSettings.showPlayerDownloadButton
        override val artwork3dTilt get() = AppSettings.artwork3dTilt
        override val smartAnalysis get() = AppSettings.smartAnalysis
        override val automixDetail get() = AppSettings.automixDetail
        override val smartFadeEnabled get() = AppSettings.smartFadeEnabled
        override val portraitCoverArt get() = AppSettings.portraitCoverArt
        override val karaokeFeature get() = AppSettings.karaokeFeature
        override val karaokeEnabled get() = AppSettings.karaokeEnabled
        override val karaokeMix get() = AppSettings.karaokeMix
        override val karaokeStatus get() = AppSettings.karaokeStatus
        override val karaokeUnsupported get() = com.music.bitchord.playback.karaoke.KaraokeDevice.unsupported
        override val karaokeVocalsOnly get() = com.music.bitchord.playback.karaoke.KaraokeDevice.vocalsOnly
        override val autoMixArtwork get() = AppSettings.autoMixArtwork
        override val smartMixInProgress get() = AppSettings.smartMixInProgress
        override val smartMixBlend get() = AppSettings.smartMixBlend
        override val smartMixView get() = AppSettings.smartMixView
        override val smartMixProgress get() = AppSettings.smartMixProgress
        override val smartMixPreview get() = AppSettings.smartMixPreview
        override val smartTransitionWindow get() = AppSettings.smartTransitionWindow
        override val spotifyCanvasAutoHide get() = AppSettings.effectiveSpotifyCanvasAutoHide
        override val syncedLyrics get() = AppSettings.syncedLyrics
        override val translationLanguage get() = AppSettings.translationLanguage
        override val versionAlignmentInProgress get() = AppSettings.versionAlignmentInProgress

        override fun setLastPlayerScreen(value: LastPlayerScreen) = AppSettings.setLastPlayerScreen(value)
        override fun setLyricsOffsetMs(value: Int) = AppSettings.setLyricsOffsetMs(value)
        override fun setLyricMotionStyle(value: com.music.bitchord.data.lyrics.LyricMotionStyle) = AppSettings.setLyricMotionStyle(value)
        override fun setPlaybackSpeed(value: Float) = AppSettings.setPlaybackSpeed(value)
        override fun setSoundStyle(value: com.music.bitchord.playback.SoundStyle) = AppSettings.setSoundStyle(value)
        override fun setSoundPitchSemitones(value: Int) = AppSettings.setSoundPitchSemitones(value)
        override fun setSoundOctave(value: com.music.bitchord.playback.SoundOctave) = AppSettings.setSoundOctave(value)
        override fun setSoundRoom(value: com.music.bitchord.playback.SoundRoom) = AppSettings.setSoundRoom(value)
        override fun resetSoundEffects() = AppSettings.resetSoundEffects()
        override fun setSmartFadeEnabled(value: Boolean) = AppSettings.setSmartFadeEnabled(value)
        override fun setMixEnabled(value: Boolean) = AppSettings.setMixEnabled(value)
        override fun setMixViewOpen(open: Boolean) {
            AppSettings.mixViewOpen.value = open
        }
        override fun setDeckLayout(value: PlayerAppearanceLayout) = AppSettings.setPlayerDeckLayout(value)
        override fun setDeckThemeId(value: String) = AppSettings.setPlayerDeckThemeId(value)
        override fun setDeckColorMode(value: DeckColorMode) = AppSettings.setPlayerDeckColorMode(value)
        override fun setDeckCustomAccent(value: Int?) = AppSettings.setPlayerDeckCustomAccent(value)
        override fun setPlayerSliderStyle(value: PlayerSliderStyle) = AppSettings.setPlayerSliderStyle(value)
        override fun setVisualizerStyle(value: AudioVisualizerStyle) = AppSettings.setVisualizerStyle(value)
        override fun importDeckSkinJson(jsonText: String): DeckSkinParseResult =
            AppSettings.importCustomDeckSkin(jsonText)
        override fun removeCustomDeckSkin(skinId: String) = AppSettings.removeCustomDeckSkin(skinId)
        override fun resetAppearanceToClassic() = AppSettings.resetPlayerAppearanceToClassic()
        override fun setPosterVisualizer(value: Boolean) = AppSettings.setPosterVisualizer(value)
        override fun setIpodTheme(value: IpodTheme) = AppSettings.setIpodTheme(value)
        override fun setIpodWheelColor(value: IpodWheelColor) = AppSettings.setIpodWheelColor(value)
        override fun setIpodTallScreen(value: Boolean) = AppSettings.setIpodTallScreen(value)
        override fun setBedsideClockFace(value: BedsideClockFace) = AppSettings.setBedsideClockFace(value)
        override fun setBedsideNightTint(value: BedsideNightTint) = AppSettings.setBedsideNightTint(value)
        override fun setBedsideKeepAwake(value: Boolean) = AppSettings.setBedsideKeepAwake(value)
        override fun setLyricsMotionStyle(value: LyricsMotionStyle) = AppSettings.setLyricsMotionStyle(value)
        override fun setLyricsGlow(value: Boolean) = AppSettings.setLyricsGlow(value)
        override fun setLyricsTinted(value: Boolean) = AppSettings.setLyricsTinted(value)
        override fun setKaraokeEnabled(enabled: Boolean) = AppSettings.setKaraokeEnabled(enabled)
        override fun setKaraokeLevel(stem: KaraokeStem, level: Float) = AppSettings.setKaraokeLevel(stem, level)
    }

    override fun cachedCanvas(song: Song): CanvasArtwork? = CanvasRepository.cached(song)

    override suspend fun canvasFor(song: Song): CanvasArtwork? = CanvasRepository.canvasFor(song)

    override suspend fun bestPartMs(song: Song): Long? =
        com.music.bitchord.ui.replay.year.BestParts.startFor(app, song)
            .takeIf { it.source != com.music.bitchord.ui.replay.year.BestPartStart.Source.FALLBACK }
            ?.startMs

    @Composable
    override fun CanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) = AndroidCanvasVideo(spec, modifier)

    override val musicVideoSupported: Boolean get() = true

    @Composable
    override fun MusicVideo(videoId: String, fit: Boolean, onRenderedChanged: (Boolean) -> Unit, modifier: Modifier) =
        AndroidMusicVideo(videoId, fit, onRenderedChanged, modifier)

    override fun showsMusicVideoPicture(videoId: String): Boolean = MusicOnlyPlayback.showsPicture(videoId)

    override val musicVideoAspect: StateFlow<Float> get() = MusicVideoEngine.aspect

    override val musicVideoQuality: StateFlow<MusicVideoQualityUi> get() = MusicVideoEngine.quality

    override fun setMusicVideoQuality(height: Int?) = MusicVideoEngine.setQuality(height)

    @Composable
    override fun rememberRemoteArtworkUrl(song: Song?): String? {
        if (song != null) {
            val customMap by com.music.bitchord.data.artwork.CustomArtworkStore.entries.collectAsStateWithLifecycle()
            if (customMap.isNotEmpty()) {
                com.music.bitchord.data.artwork.CustomArtworkStore.imageUriForSong(song, app)?.let { return it }
            }
        }
        return com.music.bitchord.ui.components.rememberRemoteArtworkUrl(song)
    }

    override fun downloadState(song: Song): StateFlow<com.music.bitchord.ui.components.TrackDownloadUi> {
        val id = song.videoId
        return combine(
            com.music.bitchord.download.Downloads.saved,
            com.music.bitchord.download.Downloads.active,
        ) { saved, active ->
            val act = active[id]
            when {
                act is com.music.bitchord.download.DownloadState.Running ->
                    com.music.bitchord.ui.components.TrackDownloadUi.Downloading(act.fraction)
                act != null ->
                    com.music.bitchord.ui.components.TrackDownloadUi.Downloading(null)
                id in saved ->
                    com.music.bitchord.ui.components.TrackDownloadUi.Downloaded
                else ->
                    com.music.bitchord.ui.components.TrackDownloadUi.Idle
            }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000L), com.music.bitchord.ui.components.TrackDownloadUi.Idle)
    }

    override fun toggleDownload(song: Song) {
        if (song.localUri != null || song.videoId.isBlank()) return
        val id = song.videoId
        when {
            id in com.music.bitchord.download.Downloads.active.value ->
                com.music.bitchord.download.Downloads.cancel(id)
            id in com.music.bitchord.download.Downloads.saved.value ->
                scope.launch { com.music.bitchord.download.Downloads.delete(app, id) }
            else ->
                com.music.bitchord.download.Downloads.enqueue(app, song)
        }
    }

    @Composable
    override fun rememberArtworkTilt(): androidx.compose.runtime.State<Pair<Float, Float>> {
        val enabled by AppSettings.artwork3dTilt.collectAsStateWithLifecycle()
        val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
        return rememberGyroTilt(enabled = enabled && !reduce)
    }

    // Lazy, all three: the player is not the first thing the process does, and
    // none of these objects should be woken for a launch that never opens it.
    override val volume: SystemVolume by lazy { CastAwareVolume(MusicStreamVolume(app), scope) }

    @Composable
    override fun rememberAudioOutputs(): List<AudioOutputDevice> {
        val outputs = rememberAndroidAudioOutputs()
        val cast by CastController.state.collectAsStateWithLifecycle()
        val watch by WearBridge.watchOutput.collectAsStateWithLifecycle()
        val pcPeer by com.music.bitchord.connect.LanConnect.speakerPeer.collectAsStateWithLifecycle()
        // While a receiver is the speaker no output of this phone is the one
        // playing, so none of them is lit; the Cast, watch, or PC row is.
        return if (cast.casting || watch.active || pcPeer != null) outputs.map { it.copy(isActive = false) } else outputs
    }

    @Composable
    override fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit = rememberAndroidOutputPicker(onOpen)

    override fun selectAudioOutput(id: Int?) {
        // Picking an output of this phone is picking this phone: the receiver
        // is let go of, and the music carries on here if it was playing.
        if (CastController.state.value.casting) CastController.disconnect(resumeHere = true)
        com.music.bitchord.connect.LanConnect.leavePeer(resumeHere = true)
        AudioRouting.select(id)
        WearBridge.leaveWatchOutput()
    }

    override val connectPeers: StateFlow<List<ConnectPeerUi>> by lazy {
        combine(
            com.music.bitchord.connect.LanConnect.peers,
            com.music.bitchord.connect.LanConnect.speakerPeer,
        ) { peers, activeId ->
            peers.map { peer ->
                ConnectPeerUi(
                    id = peer.id,
                    name = peer.name,
                    form = peer.form,
                    active = peer.id == activeId,
                )
            }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())
    }

    override fun selectConnectPeer(id: String) = com.music.bitchord.connect.LanConnect.selectPeer(id)

    override fun selectPhoneOutput() = com.music.bitchord.connect.LanConnect.leavePeer(resumeHere = true)

    override val watchOutput: StateFlow<WatchOutputUi> by lazy {
        WearBridge.watchOutput
            .map { WatchOutputUi(available = it.available, name = it.name, active = it.active) }
            .stateIn(scope, SharingStarted.Eagerly, WatchOutputUi())
    }

    override fun refreshWatchOutput() = WearBridge.refreshWatchOutput(app)

    override fun selectWatchOutput() {
        // One speaker at a time: a receiver lets go first, quietly, and the
        // watch picks the queue up from where the phone's player is.
        if (CastController.state.value.casting) CastController.disconnect(resumeHere = false)
        com.music.bitchord.connect.LanConnect.leavePeer(resumeHere = false)
        WearBridge.selectWatchOutput()
    }

    override val outputFormat: StateFlow<OutputFormatUi> by lazy {
        combine(AudioOutputStatus.current, BitPerfectOutput.status) { status, bitPerfect ->
            status.toOutputFormat(bitPerfect)
        }.stateIn(
            scope,
            SharingStarted.Eagerly,
            AudioOutputStatus.current.value.toOutputFormat(BitPerfectOutput.status.value),
        )
    }

    override val party: StateFlow<PartyUi> by lazy {
        combine(
            ListenTogether.state,
            ListenTogether.karaokeSync,
        ) { state, karaoke -> state.toPartyUi(karaoke) }
            .stateIn(scope, SharingStarted.Eagerly, ListenTogether.state.value.toPartyUi(ListenTogether.karaokeSync.value))
    }

    override val partyReactions get() = ListenTogether.reactions

    override fun sendPartyReaction(emoji: String) = ListenTogether.sendReaction(emoji)

    override fun togglePartyQueueVote(videoId: String) = ListenTogether.toggleQueueVote(videoId)

    override fun publishPartyKaraokeSync(
        enabled: Boolean,
        vocalLevel: Float,
        lineIndex: Int,
        positionMs: Long,
        trackVideoId: String,
    ) = ListenTogether.publishKaraokeSync(enabled, vocalLevel, lineIndex, positionMs, trackVideoId)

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
        main.post { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }
    }

    override val castState: StateFlow<CastUi> by lazy {
        CastController.ensureStarted(app)
        CastController.state
            .map { CastUi(supported = it.supported, connectedName = it.connectedName, connecting = it.connecting) }
            .stateIn(scope, SharingStarted.Eagerly, CastUi())
    }

    @Composable
    override fun CastDialog(hazeState: HazeState, onDismiss: () -> Unit) =
        com.music.bitchord.ui.components.CastDialog(hazeState = hazeState, onDismiss = onDismiss)

    @Composable
    override fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit) =
        com.music.bitchord.ui.components.AudioPipelineDialog(
            hazeState = hazeState,
            onDismiss = onDismiss,
            isPlaying = isPlaying,
        )

    // The ⋯ menu's own material: a still of the player, blurred under each
    // panel exactly as [menuBackdropFrost] blurs it under the menu. Below
    // Android 12 there is no RenderEffect to blur it with.
    @Composable
    override fun rememberPlayerFrost(): PlayerFrost? {
        if (!isGlassSupported()) return null
        val backdrop = rememberSnapshotBackdrop()
        return remember(backdrop) { BackdropPlayerFrost(backdrop) }
    }

    // The phone is the platform that can turn picked lyrics into a picture: a
    // bitmap, a canvas, the gallery and the chooser are all Android's here. The
    // desktop has no answer to it, so it never sees the pick mode at all.
    override val lyricsShareAvailable: Boolean get() = true

    @Composable
    override fun LyricsShareSheet(
        hazeState: HazeState,
        request: LyricsShareRequest,
        onDismiss: () -> Unit,
    ) = AndroidLyricsShareSheet(hazeState = hazeState, request = request, onDismiss = onDismiss)

    companion object {
        @Volatile
        var onOpenEqualizerRequest: (() -> Unit)? = null

        @Volatile
        var onSelectVersionRequest: ((Boolean) -> Unit)? = null

        @Volatile
        var onOpenLyricVideoFromShareRequest: ((LyricsShareRequest) -> Unit)? = null

        val versionSwitchPendingState = MutableStateFlow(false)
        val versionSwitchTargetVideoState = MutableStateFlow<Boolean?>(null)
    }
}

/**
 * The output's format line, and whether the track is reaching the DAC
 * bit-perfect. On the exclusive output the format is the one written to
 * the DAC, not the ordinary AudioTrack's, which is idle meanwhile.
 */
private fun AudioOutputStatus.Snapshot.toOutputFormat(bitPerfect: BitPerfectOutput.Status): OutputFormatUi {
    val encoding = if (bitPerfect.active) "${bitPerfect.outputBits}-bit PCM" else AudioOutputStatus.encodingLabel(this)
    val rate = (if (bitPerfect.active) bitPerfect.sampleRateHz else actualSampleRateHz)?.takeIf { it > 0 }
    val format = if (rate == null) {
        encoding
    } else {
        "$encoding · ${"%.1f".format(Locale.ROOT, rate / 1000f).removeSuffix(".0")} kHz"
    }
    val dacLimited = bitPerfect.active && bitPerfect.dacLimited
    return OutputFormatUi(
        summary = if (dacLimited) "$format · DAC max" else format,
        bitPerfect = bitPerfect.active && bitPerfect.exact,
        dacLimited = dacLimited,
    )
}

private fun ListenTogether.State.toPartyUi(
    karaokeSync: com.music.bitchord.data.listentogether.PartyKaraokeSync? = null,
): PartyUi {
    val myId = you?.memberId
    val queueItems = queue.items
    val votesMap = queueItems.associate { it.videoId to it.votes }.filterValues { it > 0 }
    val myVotes = if (myId != null) {
        queueItems.filter { myId in it.votedBy }.map { it.videoId }.toSet()
    } else {
        emptySet()
    }
    return PartyUi(
        inParty = inParty,
        controlsLocked = controlsLocked,
        members = members,
        you = you,
        code = code,
        karaokeSync = karaokeSync ?: playback.karaoke,
        queueVotes = votesMap,
        myVotes = myVotes,
    )
}

/**
 * The volume bar's level: the receiver's while the music is on one, the DAC's
 * own while direct USB output drives it, the music stream's otherwise. The two are different numbers on different devices, and
 * the bar must never show one while moving the other.
 */
private class CastAwareVolume(
    private val system: SystemVolume,
    scope: CoroutineScope,
) : SystemVolume {
    override val level: StateFlow<Float> = combine(
        system.level,
        CastController.volume,
        CastController.state.map { it.casting },
        WearBridge.watchOutput,
        DacVolume.level,
        com.music.bitchord.connect.LanConnect.speakerVolume,
    ) { values ->
        val phone = values[0] as Float
        val receiver = values[1] as Float
        val casting = values[2] as Boolean
        val watch = values[3] as com.music.bitchord.wear.WatchOutputState
        val dac = values[4] as Float?
        val pcVol = values[5] as Float?
        when {
            casting -> receiver
            watch.active -> watch.volume
            pcVol != null -> pcVol
            // Direct USB: the music stream no longer reaches the DAC, so its
            // own hardware volume is the only one that means anything.
            dac != null -> dac
            else -> phone
        }
    }
        .stateIn(scope, SharingStarted.Eagerly, system.level.value)

    override fun set(level: Float) {
        when {
            CastController.state.value.casting -> CastController.setVolume(level)
            WearBridge.watchOutput.value.active -> WearBridge.setWatchVolume(level)
            com.music.bitchord.connect.LanConnect.speakerPeer.value != null ->
                com.music.bitchord.connect.LanConnect.setPeerVolume(level)
            DacVolume.level.value != null -> DacVolume.set(level)
            else -> system.set(level)
        }
    }

    override fun refresh() = system.refresh()
}

/**
 * The music stream's volume. Hardware keys and the system panel change it
 * behind the app's back, so Settings is watched and the level follows.
 */
private class MusicStreamVolume(private val context: Context) : SystemVolume {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val _level = MutableStateFlow(read())
    override val level: StateFlow<Float> = _level.asStateFlow()

    init {
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = refresh()
            },
        )
    }

    private fun max(): Int = manager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15

    private fun read(): Float =
        (manager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat() / max()

    override fun set(level: Float) {
        manager?.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max()).roundToInt(), 0)
    }

    override fun refresh() {
        _level.value = read()
    }
}

private class BackdropPlayerFrost(private val backdrop: SnapshotBackdrop) : PlayerFrost {
    @Composable
    override fun Modifier.frostSource(): Modifier = snapshotBackdropSource(backdrop)

    override fun capture() = backdrop.capture()

    override fun release() = backdrop.release()

    override fun Modifier.frostPanel(shape: Shape, fill: Color): Modifier = menuBackdropFrost(backdrop, shape, fill)
}
