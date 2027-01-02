package com.music.openchord.desktop.platform

import com.music.bitchord.data.appearance.BedsideClockFace
import com.music.bitchord.data.appearance.BedsideNightTint
import com.music.bitchord.data.appearance.BlurQuality
import com.music.bitchord.data.appearance.CustomizationDefaults
import com.music.bitchord.data.appearance.DeckColorMode
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.appearance.DeckSkinParseResult
import com.music.bitchord.data.appearance.DeckSkinReader
import com.music.bitchord.data.appearance.HomeStyle
import com.music.bitchord.data.appearance.IpodTheme
import com.music.bitchord.data.appearance.IpodWheelColor
import com.music.bitchord.data.appearance.LyricsMotionStyle
import com.music.bitchord.data.lyrics.LyricMotionStyle
import com.music.bitchord.playback.SoundOctave
import com.music.bitchord.playback.SoundRoom
import com.music.bitchord.playback.SoundStyle
import com.music.bitchord.playback.clampSoundSpeed
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.appearance.AudioVisualizerStyle
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.data.appearance.PlaylistStyle
import com.music.bitchord.data.appearance.SongSwipeAction
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.withCorrectedType
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.data.settings.MixBlend
import com.music.bitchord.data.settings.MixTransitionView
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.data.settings.SmartAnalysis
import com.music.bitchord.data.settings.TransitionWindow
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.playback.audiolab.AudioLabState
import com.music.bitchord.ui.player.AutoMixArtworkPreferences
import com.music.bitchord.ui.player.FloatingLyricsPreferences
import com.music.bitchord.ui.player.MAX_LYRICS_OFFSET_MS
import com.music.bitchord.ui.player.MIN_LYRICS_OFFSET_MS
import com.music.bitchord.ui.player.PlayerSettingsSource
import com.music.bitchord.ui.player.RepeatModes
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Typed preference entry matching Android's `Backup.PrefValue` wire representation so
 * Android and Desktop settings snapshots round-trip without numeric/type ambiguity.
 */
@Serializable
data class StoredPrefValue(
    val type: String,
    val value: String? = null,
    val values: List<String> = emptyList(),
) {
    fun decoded(): Any? = when (type) {
        BOOLEAN -> value?.toBooleanStrictOrNull()
        INT -> value?.toIntOrNull()
        LONG -> value?.toLongOrNull()
        FLOAT -> value?.toFloatOrNull()
        STRING -> value
        STRING_SET -> values.toSet()
        else -> null
    }

    companion object {
        const val BOOLEAN = "bool"
        const val INT = "int"
        const val LONG = "long"
        const val FLOAT = "float"
        const val STRING = "string"
        const val STRING_SET = "stringSet"

        fun of(value: Any?): StoredPrefValue? = when (value) {
            is Boolean -> StoredPrefValue(BOOLEAN, value.toString())
            is Int -> StoredPrefValue(INT, value.toString())
            is Long -> StoredPrefValue(LONG, value.toString())
            is Float -> StoredPrefValue(FLOAT, value.toString())
            is String -> StoredPrefValue(STRING, value)
            is Set<*> -> StoredPrefValue(STRING_SET, values = value.filterIsInstance<String>())
            else -> null
        }
    }
}

/** Desktop theme mode matching Android's `ThemeMode` (`theme_mode`). */
enum class DesktopThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromWireName(raw: String?): DesktopThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DARK
    }
}

/** Typeface choices matching Android's `AppFont` (`app_font`). */
enum class AppFont(val label: String, val subtitle: String) {
    DEFAULT("OpenChord Sans", "Clean geometric UI sans-serif (default)"),
    LEGACY("Classic Sans", "Original OpenChord UI typeface"),
    OUTFIT("Outfit", "Rounded modern geometric display"),
    SPACE_MONO("Space Mono", "Technical monospace studio feel"),
    IBM_PLEX("IBM Plex", "Crisp editorial grotesk"),
    BELLOTA("Bellota", "Soft expressive rounded letterforms"),
    SYSTEM("System Default", "Operating system default UI font"),
    CUSTOM("Custom Font", "User-imported .ttf or .otf typeface");

    companion object {
        fun fromWireName(raw: String?): AppFont =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

/** Animated window/player border light effects for Desktop. */
enum class DesktopBorderEffect(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
) {
    NONE("none", "Off", "No border lighting"),
    NEON_GLOW("neon_glow", "Neon Glow", "Crisp luminous edge glow"),
    PRISM_FLOW("prism_flow", "Prism Flow", "Flowing rainbow spectrum perimeter"),
    BREATHING("breathing", "Breathing", "Slow ambient halo pulse"),
    MUSIC_SYNC("music_sync", "Music Sync", "Reactive beat-synced border pulse"),
    AURORA_EDGE("aurora_edge", "Aurora Edge", "Northern-lights gradient shimmer");

    companion object {
        fun fromWireName(raw: String?): DesktopBorderEffect =
            entries.firstOrNull {
                it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            } ?: NONE
    }
}

/** Expanded desktop lyrics presets mapping cleanly to [LyricsMotionStyle]. */
enum class DesktopLyricsPreset(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
    val mappedMotionStyle: LyricsMotionStyle,
) {
    AUTO("auto", "Auto", "Follows active motion style", LyricsMotionStyle.MOTION),
    WORD_BY_WORD("word_by_word", "Word by Word", "Syllable lift with optical bloom", LyricsMotionStyle.MOTION),
    SPRING_BUMP("spring_bump", "Spring Bump", "Bouncy active-word lift & glow", LyricsMotionStyle.MOTION),
    KINETIC_WAVE("kinetic_wave", "Kinetic Wave", "Smooth flowing wave sweep", LyricsMotionStyle.LEGACY),
    KARAOKE_POP("karaoke_pop", "Karaoke Pop", "Crisp word lift without glow", LyricsMotionStyle.BORING),
    GLASS_FLOAT("glass_float", "Glass Float", "Luminous floating wave & bloom", LyricsMotionStyle.LEGACY),
    LEGACY("legacy", "Legacy", "Classic smooth wave & glow", LyricsMotionStyle.LEGACY),
    PLAIN("plain", "Plain", "Clean highlight sweep without glow", LyricsMotionStyle.PLAIN);

    companion object {
        fun fromWireName(raw: String?): DesktopLyricsPreset =
            entries.firstOrNull {
                it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            } ?: AUTO
    }
}

/** Download quality rung matching Android's `DownloadQuality` (`audio_quality_download`). */
enum class DesktopDownloadQuality(
    val maxKbps: Int,
    val label: String,
    val detail: String,
    val keepsLossless: Boolean,
) {
    STANDARD(128, "Standard", "~128 kbps Opus · smaller files", false),
    HIGH(Int.MAX_VALUE, "High", "Best lossy audio available", false),
    LOSSLESS(Int.MAX_VALUE, "Lossless", "Bit-exact when available, best Opus otherwise", true);

    companion object {
        fun fromWireName(raw: String?): DesktopDownloadQuality =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LOSSLESS
    }
}

/** Local library sort order matching Android's `LocalMusicSort` (`local_music_sort`). */
enum class DesktopLocalMusicSort(val label: String) {
    TITLE_ASC("Title (A–Z)"),
    TITLE_DESC("Title (Z–A)"),
    DATE_ADDED("Date Added"),
    DATE_MODIFIED("Date Modified");

    companion object {
        fun fromWireName(raw: String?): DesktopLocalMusicSort =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TITLE_ASC
    }
}

/**
 * File-backed desktop settings store implementing [PlayerSettingsSource] using exact Android
 * `AppSettings` key strings (`Map<String, StoredPrefValue>`). Any unrecognized Android-only
 * keys present on disk or imported are preserved verbatim across load/save cycles.
 */
class DesktopSettingsStore(private val file: Path) : PlayerSettingsSource {

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = false
    }
    private val mapSerializer = MapSerializer(String.serializer(), StoredPrefValue.serializer())
    private val historySerializer = ListSerializer(SearchHistoryEntity.serializer())
    private val stringListSerializer = ListSerializer(String.serializer())
    private val rawPrefs = LinkedHashMap<String, StoredPrefValue>()

    private val _animatedCanvas = MutableStateFlow(true)
    override val animatedCanvas: StateFlow<Boolean> = _animatedCanvas.asStateFlow()

    private val _audioQualityCellular = MutableStateFlow(AudioQuality.LOSSLESS)
    override val audioQualityCellular: StateFlow<AudioQuality> = _audioQualityCellular.asStateFlow()

    private val _audioQualityWifi = MutableStateFlow(AudioQuality.LOSSLESS)
    override val audioQualityWifi: StateFlow<AudioQuality> = _audioQualityWifi.asStateFlow()

    private val _canvasOverCellular = MutableStateFlow(false)
    override val canvasOverCellular: StateFlow<Boolean> = _canvasOverCellular.asStateFlow()

    private val _fullBleedArtwork = MutableStateFlow(true)
    override val fullBleedArtwork: StateFlow<Boolean> = _fullBleedArtwork.asStateFlow()

    private val _portraitCoverArt = MutableStateFlow(false)
    override val portraitCoverArt: StateFlow<Boolean> = _portraitCoverArt.asStateFlow()

    private val _showTotalDuration = MutableStateFlow(false)
    override val showTotalDuration: StateFlow<Boolean> = _showTotalDuration.asStateFlow()

    private val _hideSongStatus = MutableStateFlow(false)
    override val hideSongStatus: StateFlow<Boolean> = _hideSongStatus.asStateFlow()

    private val _hideLyricsPreview = MutableStateFlow(false)
    override val hideLyricsPreview: StateFlow<Boolean> = _hideLyricsPreview.asStateFlow()

    private val _showQueueHistory = MutableStateFlow(false)
    override val showQueueHistory: StateFlow<Boolean> = _showQueueHistory.asStateFlow()

    private val _hideVolumeBar = MutableStateFlow(false)
    override val hideVolumeBar: StateFlow<Boolean> = _hideVolumeBar.asStateFlow()

    private val _hideStatusBar = MutableStateFlow(false)
    override val hideStatusBar: StateFlow<Boolean> = _hideStatusBar.asStateFlow()

    private val _lastPlayerScreen = MutableStateFlow(LastPlayerScreen.MAIN)
    override val lastPlayerScreen: StateFlow<LastPlayerScreen> = _lastPlayerScreen.asStateFlow()

    private val _playerTheme = MutableStateFlow(PlayerTheme.DEFAULT)
    override val playerTheme: StateFlow<PlayerTheme> = _playerTheme.asStateFlow()

    private val _deckLayout = MutableStateFlow(PlayerAppearanceLayout.CLASSIC)
    override val deckLayout: StateFlow<PlayerAppearanceLayout> = _deckLayout.asStateFlow()

    private val _deckThemeId = MutableStateFlow(DeckSkin.FallbackCream.id)
    override val deckThemeId: StateFlow<String> = _deckThemeId.asStateFlow()

    private val _deckColorMode = MutableStateFlow(DeckColorMode.ALBUM_ART)
    override val deckColorMode: StateFlow<DeckColorMode> = _deckColorMode.asStateFlow()

    private val _deckCustomAccent = MutableStateFlow<Int?>(null)
    override val deckCustomAccent: StateFlow<Int?> = _deckCustomAccent.asStateFlow()

    private val _deckCustomSkins = MutableStateFlow<List<DeckSkin>>(emptyList())
    override val deckCustomSkins: StateFlow<List<DeckSkin>> = _deckCustomSkins.asStateFlow()

    private val _lyricsBlur = MutableStateFlow(true)
    override val lyricsBlur: StateFlow<Boolean> = _lyricsBlur.asStateFlow()

    private val _lyricsMotionStyle = MutableStateFlow(LyricsMotionStyle.MOTION)
    override val lyricsMotionStyle: StateFlow<LyricsMotionStyle> = _lyricsMotionStyle.asStateFlow()

    private val _lyricMotionStyle = MutableStateFlow(LyricMotionStyle.KaraokeSweep)
    override val lyricMotionStyle: StateFlow<LyricMotionStyle> = _lyricMotionStyle.asStateFlow()

    private val _soundStyle = MutableStateFlow(SoundStyle.ORIGINAL)
    override val soundStyle: StateFlow<SoundStyle> = _soundStyle.asStateFlow()

    private val _soundPitchSemitones = MutableStateFlow(0)
    override val soundPitchSemitones: StateFlow<Int> = _soundPitchSemitones.asStateFlow()

    private val _soundOctave = MutableStateFlow(SoundOctave.ORIGINAL)
    override val soundOctave: StateFlow<SoundOctave> = _soundOctave.asStateFlow()

    private val _soundRoom = MutableStateFlow(SoundRoom.QUIET)
    override val soundRoom: StateFlow<SoundRoom> = _soundRoom.asStateFlow()

    private val _mixEnabled = MutableStateFlow(false)
    override val mixEnabled: StateFlow<Boolean> = _mixEnabled.asStateFlow()

    private val _showResumeBanner = MutableStateFlow(true)
    val showResumeBanner: StateFlow<Boolean> = _showResumeBanner.asStateFlow()

    private val _showPlayerDownloadButton = MutableStateFlow(true)
    override val showPlayerDownloadButton: StateFlow<Boolean> = _showPlayerDownloadButton.asStateFlow()

    private val _artwork3dTilt = MutableStateFlow(true)
    override val artwork3dTilt: StateFlow<Boolean> = _artwork3dTilt.asStateFlow()

    private val _lyricsGlow = MutableStateFlow(true)
    override val lyricsGlow: StateFlow<Boolean> = _lyricsGlow.asStateFlow()

    private val _lyricsTinted = MutableStateFlow(true)
    override val lyricsTinted: StateFlow<Boolean> = _lyricsTinted.asStateFlow()

    private val _lyricsTextScale = MutableStateFlow(CustomizationDefaults.LYRICS_TEXT_SCALE)
    override val lyricsTextScale: StateFlow<Float> = _lyricsTextScale.asStateFlow()

    private val _lyricsLineSpacingScale = MutableStateFlow(CustomizationDefaults.LYRICS_LINE_SPACING_SCALE)
    override val lyricsLineSpacingScale: StateFlow<Float> = _lyricsLineSpacingScale.asStateFlow()

    private val _coverCornerRadiusDp = MutableStateFlow(CustomizationDefaults.COVER_CORNER_RADIUS_DP)
    override val coverCornerRadiusDp: StateFlow<Float> = _coverCornerRadiusDp.asStateFlow()

    private val _homeStyle = MutableStateFlow(HomeStyle.LISTEN_NOW)
    override val homeStyle: StateFlow<HomeStyle> = _homeStyle.asStateFlow()

    private val _playlistStyle = MutableStateFlow(PlaylistStyle.CLASSIC)
    override val playlistStyle: StateFlow<PlaylistStyle> = _playlistStyle.asStateFlow()

    private val _playerSliderStyle = MutableStateFlow(PlayerSliderStyle.CLASSIC)
    override val playerSliderStyle: StateFlow<PlayerSliderStyle> = _playerSliderStyle.asStateFlow()

    private val _visualizerStyle = MutableStateFlow(AudioVisualizerStyle.SPECTRUM_BARS)
    override val visualizerStyle: StateFlow<AudioVisualizerStyle> = _visualizerStyle.asStateFlow()

    private val _blurStrengthDp = MutableStateFlow(CustomizationDefaults.BLUR_STRENGTH_DP)
    override val blurStrengthDp: StateFlow<Float> = _blurStrengthDp.asStateFlow()

    private val _blurQuality = MutableStateFlow(BlurQuality.HIGH)
    override val blurQuality: StateFlow<BlurQuality> = _blurQuality.asStateFlow()

    private val _elementBlur = MutableStateFlow(true)
    override val elementBlur: StateFlow<Boolean> = _elementBlur.asStateFlow()

    private val _animationSpeed = MutableStateFlow(CustomizationDefaults.ANIMATION_SPEED)
    override val animationSpeed: StateFlow<Float> = _animationSpeed.asStateFlow()

    private val _hideNavBarInPlayer = MutableStateFlow(false)
    override val hideNavBarInPlayer: StateFlow<Boolean> = _hideNavBarInPlayer.asStateFlow()

    private val _hidePlayerHandle = MutableStateFlow(false)
    override val hidePlayerHandle: StateFlow<Boolean> = _hidePlayerHandle.asStateFlow()

    private val _swipeDownAnywhereToClose = MutableStateFlow(false)
    override val swipeDownAnywhereToClose: StateFlow<Boolean> = _swipeDownAnywhereToClose.asStateFlow()

    private val _posterVisualizer = MutableStateFlow(true)
    override val posterVisualizer: StateFlow<Boolean> = _posterVisualizer.asStateFlow()

    private val _ipodTheme = MutableStateFlow(IpodTheme.SILVER)
    override val ipodTheme: StateFlow<IpodTheme> = _ipodTheme.asStateFlow()

    private val _ipodWheelColor = MutableStateFlow(IpodWheelColor.THEME)
    override val ipodWheelColor: StateFlow<IpodWheelColor> = _ipodWheelColor.asStateFlow()

    private val _ipodTallScreen = MutableStateFlow(false)
    override val ipodTallScreen: StateFlow<Boolean> = _ipodTallScreen.asStateFlow()

    private val _bedsideClockFace = MutableStateFlow(BedsideClockFace.BIG)
    override val bedsideClockFace: StateFlow<BedsideClockFace> = _bedsideClockFace.asStateFlow()

    private val _bedsideNightTint = MutableStateFlow(BedsideNightTint.ORANGE)
    override val bedsideNightTint: StateFlow<BedsideNightTint> = _bedsideNightTint.asStateFlow()

    private val _bedsideKeepAwake = MutableStateFlow(true)
    override val bedsideKeepAwake: StateFlow<Boolean> = _bedsideKeepAwake.asStateFlow()

    private val _swipeRightAction = MutableStateFlow(SongSwipeAction.QUEUE)
    override val swipeRightAction: StateFlow<SongSwipeAction> = _swipeRightAction.asStateFlow()

    private val _swipeLeftAction = MutableStateFlow(SongSwipeAction.QUEUE)
    override val swipeLeftAction: StateFlow<SongSwipeAction> = _swipeLeftAction.asStateFlow()

    private val _lyricsOffsetMs = MutableStateFlow(0)
    override val lyricsOffsetMs: StateFlow<Int> = _lyricsOffsetMs.asStateFlow()

    private val _lyricsSourceOrder = MutableStateFlow(LyricsSource.offered)
    override val lyricsSourceOrder: StateFlow<List<LyricsSource>> = _lyricsSourceOrder.asStateFlow()

    private val _meteredConnection = MutableStateFlow<Boolean?>(null)
    override val meteredConnection: StateFlow<Boolean?> = _meteredConnection.asStateFlow()

    private val _streamCeilingOverride = MutableStateFlow<AudioQuality?>(null)
    override val streamCeilingOverride: StateFlow<AudioQuality?> = _streamCeilingOverride.asStateFlow()

    private val _preferUsbDac = MutableStateFlow(false)
    override val preferUsbDac: StateFlow<Boolean> = _preferUsbDac.asStateFlow()

    private val _disableSpotifyCanvas = MutableStateFlow(false)
    override val disableSpotifyCanvas: StateFlow<Boolean> = _disableSpotifyCanvas.asStateFlow()

    private val _prioritizeSpotifyCanvas = MutableStateFlow(false)
    override val prioritizeSpotifyCanvas: StateFlow<Boolean> = _prioritizeSpotifyCanvas.asStateFlow()

    private val _reduceAnimation = MutableStateFlow(false)
    override val reduceAnimation: StateFlow<Boolean> = _reduceAnimation.asStateFlow()

    private val _reduceDynamicBlur = MutableStateFlow(false)
    override val reduceDynamicBlur: StateFlow<Boolean> = _reduceDynamicBlur.asStateFlow()

    private val _disableBlendEffects = MutableStateFlow(false)
    override val disableBlendEffects: StateFlow<Boolean> = _disableBlendEffects.asStateFlow()

    private val _showNerdStats = MutableStateFlow(false)
    override val showNerdStats: StateFlow<Boolean> = _showNerdStats.asStateFlow()

    private val _showBestPart = MutableStateFlow(true)
    override val showBestPart: StateFlow<Boolean> = _showBestPart.asStateFlow()

    private val _showListenTogetherButton = MutableStateFlow(false)
    override val showListenTogetherButton: StateFlow<Boolean> = _showListenTogetherButton.asStateFlow()

    private val _smartAnalysis = MutableStateFlow(SmartAnalysis())
    override val smartAnalysis: StateFlow<SmartAnalysis> = _smartAnalysis.asStateFlow()

    private val _automixDetail = MutableStateFlow<String?>(null)
    override val automixDetail: StateFlow<String?> = _automixDetail.asStateFlow()

    private val _smartFadeEnabled = MutableStateFlow(false)
    override val smartFadeEnabled: StateFlow<Boolean> = _smartFadeEnabled.asStateFlow()

    private val _autoMixArtwork = MutableStateFlow(AutoMixArtworkPreferences())
    override val autoMixArtwork: StateFlow<AutoMixArtworkPreferences> = _autoMixArtwork.asStateFlow()

    private val _smartMixInProgress = MutableStateFlow(false)
    override val smartMixInProgress: StateFlow<Boolean> = _smartMixInProgress.asStateFlow()

    private val _smartMixBlend = MutableStateFlow<MixBlend?>(null)
    override val smartMixBlend: StateFlow<MixBlend?> = _smartMixBlend.asStateFlow()

    private val _smartMixView = MutableStateFlow<MixTransitionView?>(null)
    override val smartMixView: StateFlow<MixTransitionView?> = _smartMixView.asStateFlow()

    private val _smartMixProgress = MutableStateFlow(0f)
    override val smartMixProgress: StateFlow<Float> = _smartMixProgress.asStateFlow()

    private val _smartMixPreview = MutableStateFlow<MixTransitionView?>(null)
    override val smartMixPreview: StateFlow<MixTransitionView?> = _smartMixPreview.asStateFlow()

    private val _smartTransitionWindow = MutableStateFlow<TransitionWindow?>(null)
    override val smartTransitionWindow: StateFlow<TransitionWindow?> = _smartTransitionWindow.asStateFlow()

    private val _spotifyCanvasAutoHide = MutableStateFlow(true)
    override val spotifyCanvasAutoHide: StateFlow<Boolean> = _spotifyCanvasAutoHide.asStateFlow()

    private val _syncedLyrics = MutableStateFlow(true)
    override val syncedLyrics: StateFlow<Boolean> = _syncedLyrics.asStateFlow()

    private val _translationLanguage = MutableStateFlow("")
    override val translationLanguage: StateFlow<String> = _translationLanguage.asStateFlow()

    private val _versionAlignmentInProgress = MutableStateFlow(false)
    override val versionAlignmentInProgress: StateFlow<Boolean> = _versionAlignmentInProgress.asStateFlow()

    private val _mixViewOpen = MutableStateFlow(false)
    val mixViewOpen: StateFlow<Boolean> = _mixViewOpen.asStateFlow()

    // ── Shared AppUiHost / StreamResolver / Desktop settings ────────────────

    private val _autoplay = MutableStateFlow(true)
    val autoplay: StateFlow<Boolean> = _autoplay.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatModes.OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    override val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _youtubePremiumAudio = MutableStateFlow(false)
    val youtubePremiumAudio: StateFlow<Boolean> = _youtubePremiumAudio.asStateFlow()

    private val _pinnedPlaylists = MutableStateFlow<List<String>>(emptyList())
    val pinnedPlaylists: StateFlow<List<String>> = _pinnedPlaylists.asStateFlow()

    private val _librarySort = MutableStateFlow(LibrarySort.DEFAULT)
    val librarySort: StateFlow<LibrarySort> = _librarySort.asStateFlow()

    private val _swipeToPlayNext = MutableStateFlow(false)
    val swipeToPlayNext: StateFlow<Boolean> = _swipeToPlayNext.asStateFlow()

    private val _lyricsSources = MutableStateFlow(LyricsSource.offered.toSet())
    val lyricsSources: StateFlow<Set<LyricsSource>> = _lyricsSources.asStateFlow()

    private val _prioritizeSyllableSync = MutableStateFlow(true)
    val prioritizeSyllableSync: StateFlow<Boolean> = _prioritizeSyllableSync.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<SearchHistoryEntity>>(emptyList())
    val searchHistory: StateFlow<List<SearchHistoryEntity>> = _searchHistory.asStateFlow()

    private val _desktopVolume = MutableStateFlow(1.0f)
    val desktopVolume: StateFlow<Float> = _desktopVolume.asStateFlow()

    private val _mpvPathOverride = MutableStateFlow<String?>(null)
    val mpvPathOverride: StateFlow<String?> = _mpvPathOverride.asStateFlow()

    private val _appLanguage = MutableStateFlow("")
    val appLanguage: StateFlow<String> = _appLanguage.asStateFlow()

    private val _localFolders = MutableStateFlow<List<String>>(emptyList())
    val localFolders: StateFlow<List<String>> = _localFolders.asStateFlow()

    private val _equalizerEnabled = MutableStateFlow(false)
    val equalizerEnabled: StateFlow<Boolean> = _equalizerEnabled.asStateFlow()

    private val _audioLabState = MutableStateFlow(AudioLabState())
    val audioLabState: StateFlow<AudioLabState> = _audioLabState.asStateFlow()

    private val _equalizerBands = MutableStateFlow(EqualizerPreset.FLAT.bands)
    val equalizerBands: StateFlow<List<Float>> = _equalizerBands.asStateFlow()

    private val _equalizerPreset = MutableStateFlow(EqualizerPreset.FLAT)
    val equalizerPreset: StateFlow<EqualizerPreset> = _equalizerPreset.asStateFlow()

    private val _downloadLikedSongs = MutableStateFlow(false)
    val downloadLikedSongs: StateFlow<Boolean> = _downloadLikedSongs.asStateFlow()

    private val _minimizeToTray = MutableStateFlow(false)
    val minimizeToTray: StateFlow<Boolean> = _minimizeToTray.asStateFlow()

    private val _discordRpcEnabled = MutableStateFlow(true)
    val discordRpcEnabled: StateFlow<Boolean> = _discordRpcEnabled.asStateFlow()

    private val _listenTogetherServerUrl = MutableStateFlow(DesktopListenTogetherClient.DEFAULT_SERVER_URL)
    val listenTogetherServerUrl: StateFlow<String> = _listenTogetherServerUrl.asStateFlow()

    private val _webdavUrl = MutableStateFlow("")
    val webdavUrl: StateFlow<String> = _webdavUrl.asStateFlow()

    private val _webdavUsername = MutableStateFlow("")
    val webdavUsername: StateFlow<String> = _webdavUsername.asStateFlow()

    private val _webdavPassword = MutableStateFlow("")
    val webdavPassword: StateFlow<String> = _webdavPassword.asStateFlow()

    private val _smbHost = MutableStateFlow("")
    val smbHost: StateFlow<String> = _smbHost.asStateFlow()

    private val _smbShare = MutableStateFlow("")
    val smbShare: StateFlow<String> = _smbShare.asStateFlow()

    private val _smbBasePath = MutableStateFlow("")
    val smbBasePath: StateFlow<String> = _smbBasePath.asStateFlow()

    private val _smbUsername = MutableStateFlow("")
    val smbUsername: StateFlow<String> = _smbUsername.asStateFlow()

    private val _smbPassword = MutableStateFlow("")
    val smbPassword: StateFlow<String> = _smbPassword.asStateFlow()

    // ── Desktop Effects, Theme & Android Parity Settings ────────────────────

    private val _themeMode = MutableStateFlow(DesktopThemeMode.DARK)
    val themeMode: StateFlow<DesktopThemeMode> = _themeMode.asStateFlow()

    private val _minimalPlayerMode = MutableStateFlow(false)
    val minimalPlayerMode: StateFlow<Boolean> = _minimalPlayerMode.asStateFlow()

    private val _borderEffect = MutableStateFlow(DesktopBorderEffect.NONE)
    val borderEffect: StateFlow<DesktopBorderEffect> = _borderEffect.asStateFlow()

    private val _borderEffectThicknessDp = MutableStateFlow(DEFAULT_BORDER_THICKNESS_DP)
    val borderEffectThicknessDp: StateFlow<Float> = _borderEffectThicknessDp.asStateFlow()

    private val _borderEffectIntensity = MutableStateFlow(DEFAULT_BORDER_INTENSITY)
    val borderEffectIntensity: StateFlow<Float> = _borderEffectIntensity.asStateFlow()

    private val _borderSyncSensitivity = MutableStateFlow(DEFAULT_BORDER_SYNC_SENSITIVITY)
    val borderSyncSensitivity: StateFlow<Float> = _borderSyncSensitivity.asStateFlow()

    private val _borderCustomColorArgb = MutableStateFlow<Int?>(null)
    val borderCustomColorArgb: StateFlow<Int?> = _borderCustomColorArgb.asStateFlow()

    private val _desktopLyricsPreset = MutableStateFlow(DesktopLyricsPreset.AUTO)
    val desktopLyricsPreset: StateFlow<DesktopLyricsPreset> = _desktopLyricsPreset.asStateFlow()

    private val _appFont = MutableStateFlow(AppFont.DEFAULT)
    val appFont: StateFlow<AppFont> = _appFont.asStateFlow()

    private val _customFontPath = MutableStateFlow("")
    val customFontPath: StateFlow<String> = _customFontPath.asStateFlow()

    private val _customFontName = MutableStateFlow("")
    val customFontName: StateFlow<String> = _customFontName.asStateFlow()

    private val _fullBleedDetailArtwork = MutableStateFlow(false)
    val fullBleedDetailArtwork: StateFlow<Boolean> = _fullBleedDetailArtwork.asStateFlow()

    private val _liquidGlass = MutableStateFlow(false)
    val liquidGlass: StateFlow<Boolean> = _liquidGlass.asStateFlow()

    private val _glassPerformance = MutableStateFlow(false)
    val glassPerformance: StateFlow<Boolean> = _glassPerformance.asStateFlow()

    private val _progressiveBlur = MutableStateFlow(false)
    val progressiveBlur: StateFlow<Boolean> = _progressiveBlur.asStateFlow()

    private val _preferMusicOnly = MutableStateFlow(false)
    val preferMusicOnly: StateFlow<Boolean> = _preferMusicOnly.asStateFlow()

    private val _hideRecents = MutableStateFlow(false)
    val hideRecents: StateFlow<Boolean> = _hideRecents.asStateFlow()

    private val _hideHomeVideos = MutableStateFlow(false)
    val hideHomeVideos: StateFlow<Boolean> = _hideHomeVideos.asStateFlow()

    private val _hideTopPicks = MutableStateFlow(false)
    val hideTopPicks: StateFlow<Boolean> = _hideTopPicks.asStateFlow()

    private val _hideHomeMoods = MutableStateFlow(false)
    val hideHomeMoods: StateFlow<Boolean> = _hideHomeMoods.asStateFlow()

    private val _squareVideoThumbnails = MutableStateFlow(false)
    val squareVideoThumbnails: StateFlow<Boolean> = _squareVideoThumbnails.asStateFlow()

    private val _crossfadeSeconds = MutableStateFlow(0f)
    val crossfadeSeconds: StateFlow<Float> = _crossfadeSeconds.asStateFlow()

    private val _automixPerformanceMode = MutableStateFlow(AutomixPerformanceMode.BALANCED)
    val automixPerformanceMode: StateFlow<AutomixPerformanceMode> = _automixPerformanceMode.asStateFlow()

    private val _skipSilence = MutableStateFlow(false)
    val skipSilence: StateFlow<Boolean> = _skipSilence.asStateFlow()

    private val _sleepTimerFadeOut = MutableStateFlow(true)
    val sleepTimerFadeOut: StateFlow<Boolean> = _sleepTimerFadeOut.asStateFlow()

    private val _spatialAudio = MutableStateFlow(false)
    val spatialAudio: StateFlow<Boolean> = _spatialAudio.asStateFlow()

    private val _loudnessNormalization = MutableStateFlow(true)
    val loudnessNormalization: StateFlow<Boolean> = _loudnessNormalization.asStateFlow()

    private val _loudnessOffOnSpeaker = MutableStateFlow(true)
    val loudnessOffOnSpeaker: StateFlow<Boolean> = _loudnessOffOnSpeaker.asStateFlow()

    private val _directSourceStream = MutableStateFlow(false)
    val directSourceStream: StateFlow<Boolean> = _directSourceStream.asStateFlow()

    private val _smartVersionAlignment = MutableStateFlow(true)
    val smartVersionAlignment: StateFlow<Boolean> = _smartVersionAlignment.asStateFlow()

    private val _dontRepeatSuggestions = MutableStateFlow(false)
    val dontRepeatSuggestions: StateFlow<Boolean> = _dontRepeatSuggestions.asStateFlow()

    private val _downloadQuality = MutableStateFlow(DesktopDownloadQuality.LOSSLESS)
    val downloadQuality: StateFlow<DesktopDownloadQuality> = _downloadQuality.asStateFlow()

    private val _syncDownloadedPlaylists = MutableStateFlow(false)
    val syncDownloadedPlaylists: StateFlow<Boolean> = _syncDownloadedPlaylists.asStateFlow()

    private val _audioCacheLimitMb = MutableStateFlow(DEFAULT_AUDIO_CACHE_LIMIT_MB)
    val audioCacheLimitMb: StateFlow<Int> = _audioCacheLimitMb.asStateFlow()

    private val _filterNonMusicAudio = MutableStateFlow(true)
    val filterNonMusicAudio: StateFlow<Boolean> = _filterNonMusicAudio.asStateFlow()

    private val _localMusicSort = MutableStateFlow(DesktopLocalMusicSort.TITLE_ASC)
    val localMusicSort: StateFlow<DesktopLocalMusicSort> = _localMusicSort.asStateFlow()

    private val _lastfmEnabled = MutableStateFlow(false)
    val lastfmEnabled: StateFlow<Boolean> = _lastfmEnabled.asStateFlow()

    private val _lastfmScrobbleEnabled = MutableStateFlow(false)
    val lastfmScrobbleEnabled: StateFlow<Boolean> = _lastfmScrobbleEnabled.asStateFlow()

    private val _lastfmNowPlaying = MutableStateFlow(false)
    val lastfmNowPlaying: StateFlow<Boolean> = _lastfmNowPlaying.asStateFlow()

    private val _lastfmPrimaryArtistOnly = MutableStateFlow(false)
    val lastfmPrimaryArtistOnly: StateFlow<Boolean> = _lastfmPrimaryArtistOnly.asStateFlow()

    private val _scrobbleMinDuration = MutableStateFlow(DEFAULT_SCROBBLE_MIN_DURATION)
    val scrobbleMinDuration: StateFlow<Int> = _scrobbleMinDuration.asStateFlow()

    private val _scrobbleDelayPercent = MutableStateFlow(DEFAULT_SCROBBLE_DELAY_PERCENT)
    val scrobbleDelayPercent: StateFlow<Float> = _scrobbleDelayPercent.asStateFlow()

    private val _listenBrainzEnabled = MutableStateFlow(false)
    val listenBrainzEnabled: StateFlow<Boolean> = _listenBrainzEnabled.asStateFlow()

    private val _listenBrainzToken = MutableStateFlow("")
    val listenBrainzToken: StateFlow<String> = _listenBrainzToken.asStateFlow()

    private val _listenBrainzPrimaryArtistOnly = MutableStateFlow(false)
    val listenBrainzPrimaryArtistOnly: StateFlow<Boolean> = _listenBrainzPrimaryArtistOnly.asStateFlow()

    private val _resonanceEnabled = MutableStateFlow(false)
    val resonanceEnabled: StateFlow<Boolean> = _resonanceEnabled.asStateFlow()

    private val _resonanceServer = MutableStateFlow("")
    val resonanceServer: StateFlow<String> = _resonanceServer.asStateFlow()

    private val _resonanceUsername = MutableStateFlow("")
    val resonanceUsername: StateFlow<String> = _resonanceUsername.asStateFlow()

    private val _resonanceApiKey = MutableStateFlow("")
    val resonanceApiKey: StateFlow<String> = _resonanceApiKey.asStateFlow()

    private val _resonancePrimaryArtistOnly = MutableStateFlow(false)
    val resonancePrimaryArtistOnly: StateFlow<Boolean> = _resonancePrimaryArtistOnly.asStateFlow()

    private val _resonanceThresholdPercent = MutableStateFlow(50)
    val resonanceThresholdPercent: StateFlow<Int> = _resonanceThresholdPercent.asStateFlow()

    private val _discordUseDetails = MutableStateFlow(false)
    val discordUseDetails: StateFlow<Boolean> = _discordUseDetails.asStateFlow()

    private val _discordShowAudioQuality = MutableStateFlow(true)
    val discordShowAudioQuality: StateFlow<Boolean> = _discordShowAudioQuality.asStateFlow()

    private val _discordActivityName = MutableStateFlow("")
    val discordActivityName: StateFlow<String> = _discordActivityName.asStateFlow()

    private val _floatingLyricsEnabled = MutableStateFlow(false)
    val floatingLyricsEnabled: StateFlow<Boolean> = _floatingLyricsEnabled.asStateFlow()

    private val _floatingLyricsAutoOnMinimize = MutableStateFlow(true)
    val floatingLyricsAutoOnMinimize: StateFlow<Boolean> = _floatingLyricsAutoOnMinimize.asStateFlow()

    private val _floatingLyricsLocked = MutableStateFlow(false)
    val floatingLyricsLocked: StateFlow<Boolean> = _floatingLyricsLocked.asStateFlow()

    private val _floatingLyricsFontSize = MutableStateFlow(FloatingLyricsPreferences.DEFAULT_FONT_SIZE_SP)
    val floatingLyricsFontSize: StateFlow<Float> = _floatingLyricsFontSize.asStateFlow()

    private val _floatingLyricsOpacity = MutableStateFlow(FloatingLyricsPreferences.DEFAULT_OPACITY)
    val floatingLyricsOpacity: StateFlow<Float> = _floatingLyricsOpacity.asStateFlow()

    private val _floatingLyricsWidthScale = MutableStateFlow(FloatingLyricsPreferences.DEFAULT_WIDTH_SCALE)
    val floatingLyricsWidthScale: StateFlow<Float> = _floatingLyricsWidthScale.asStateFlow()

    private val _floatingLyricsCornerDp = MutableStateFlow(FloatingLyricsPreferences.DEFAULT_CORNER_DP)
    val floatingLyricsCornerDp: StateFlow<Int> = _floatingLyricsCornerDp.asStateFlow()

    private val _floatingLyricsShowThumbnail = MutableStateFlow(true)
    val floatingLyricsShowThumbnail: StateFlow<Boolean> = _floatingLyricsShowThumbnail.asStateFlow()

    private val _floatingLyricsShowControls = MutableStateFlow(true)
    val floatingLyricsShowControls: StateFlow<Boolean> = _floatingLyricsShowControls.asStateFlow()

    private val _floatingLyricsX = MutableStateFlow<Int?>(null)
    val floatingLyricsX: StateFlow<Int?> = _floatingLyricsX.asStateFlow()

    private val _floatingLyricsY = MutableStateFlow<Int?>(null)
    val floatingLyricsY: StateFlow<Int?> = _floatingLyricsY.asStateFlow()

    private val _floatingLyricsPreferences = MutableStateFlow(FloatingLyricsPreferences())
    val floatingLyricsPreferences: StateFlow<FloatingLyricsPreferences> = _floatingLyricsPreferences.asStateFlow()

    /** Effective stream quality ceiling for the current connection and override. */
    val effectiveAudioQuality: AudioQuality
        get() = ceilingFor(
            wifi = _audioQualityWifi.value,
            cellular = _audioQualityCellular.value,
            metered = _meteredConnection.value,
            override = _streamCeilingOverride.value,
        )

    init {
        loadFromDisk()
    }

    /** Returns an immutable snapshot of all stored key-value preferences, including unknown Android keys. */
    fun exportPrefs(): Map<String, StoredPrefValue> = synchronized(lock) { rawPrefs.toMap() }

    /**
     * Replaces imported preferences while keeping device-local desktop settings intact,
     * preserving unrecognized Android keys verbatim, and persisting to disk.
     */
    fun importPrefs(incoming: Map<String, StoredPrefValue>) {
        synchronized(lock) {
            val keptLocal = rawPrefs.filterKeys { it in DEVICE_LOCAL }
            rawPrefs.clear()
            rawPrefs.putAll(keptLocal)
            incoming.forEach { (key, prefValue) ->
                if (key !in DEVICE_LOCAL) {
                    rawPrefs[key] = prefValue
                }
            }
            applyRawLocked()
            persistLocked()
        }
    }

    // ── Setters ─────────────────────────────────────────────────────────────

    fun setAudioQualityWifi(value: AudioQuality) =
        updateString(KEY_QUALITY_WIFI, value.name, _audioQualityWifi, value)

    fun setAudioQualityCellular(value: AudioQuality) =
        updateString(KEY_QUALITY_CELLULAR, value.name, _audioQualityCellular, value)

    fun setYoutubePremiumAudio(value: Boolean) {
        updateBoolean(KEY_YOUTUBE_PREMIUM_AUDIO, value, _youtubePremiumAudio)
        StreamResolver.forgetResolved()
    }

    fun setAutoplay(value: Boolean) = updateBoolean(KEY_AUTOPLAY, value, _autoplay)

    fun setShuffleEnabled(value: Boolean) = updateBoolean(KEY_SHUFFLE_ENABLED, value, _shuffleEnabled)

    fun setRepeatMode(value: Int) = updateInt(KEY_REPEAT_MODE, value, _repeatMode)

    override fun setPlaybackSpeed(value: Float) = updateFloat(KEY_SPEED, clampSoundSpeed(value), _playbackSpeed)

    fun setDesktopVolume(value: Float) {
        val clamped = value.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1.0f
        updateFloat(KEY_DESKTOP_VOLUME, clamped, _desktopVolume)
    }

    fun setMpvPathOverride(value: String?) {
        val normalized = value?.trim()?.takeIf { it.isNotEmpty() }
        synchronized(lock) {
            _mpvPathOverride.value = normalized
            if (normalized == null) rawPrefs.remove(KEY_MPV_PATH_OVERRIDE)
            else rawPrefs[KEY_MPV_PATH_OVERRIDE] = StoredPrefValue(StoredPrefValue.STRING, normalized)
            persistLocked()
        }
    }

    fun setAppLanguage(value: String) = updateString(KEY_APP_LANGUAGE, value.trim(), _appLanguage, value.trim())

    fun setPinnedPlaylists(value: List<String>) {
        val normalized = value.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_PINNED_PLAYLISTS)
        updateString(KEY_PINNED_PLAYLISTS, normalized.joinToString(","), _pinnedPlaylists, normalized)
    }

    fun togglePinnedPlaylist(browseId: String): Boolean {
        val current = _pinnedPlaylists.value
        val updated = when {
            browseId in current -> current - browseId
            current.size >= MAX_PINNED_PLAYLISTS -> return false
            else -> current + browseId
        }
        setPinnedPlaylists(updated)
        return browseId in updated
    }

    fun setLibrarySort(value: LibrarySort) = updateString(KEY_LIBRARY_SORT, value.name, _librarySort, value)

    fun setSwipeToPlayNext(value: Boolean) {
        val mapped = if (value) SongSwipeAction.PLAY_NEXT else SongSwipeAction.QUEUE
        synchronized(lock) {
            _swipeToPlayNext.value = value
            _swipeRightAction.value = mapped
            rawPrefs[KEY_SWIPE_TO_PLAY_NEXT] = StoredPrefValue(StoredPrefValue.BOOLEAN, value.toString())
            rawPrefs[KEY_SWIPE_RIGHT_ACTION] = StoredPrefValue(StoredPrefValue.STRING, mapped.wireName)
            persistLocked()
        }
    }

    fun setSwipeRightAction(value: SongSwipeAction) {
        synchronized(lock) {
            _swipeRightAction.value = value
            if (value == SongSwipeAction.PLAY_NEXT || value == SongSwipeAction.QUEUE) {
                val playNext = value == SongSwipeAction.PLAY_NEXT
                _swipeToPlayNext.value = playNext
                rawPrefs[KEY_SWIPE_TO_PLAY_NEXT] = StoredPrefValue(StoredPrefValue.BOOLEAN, playNext.toString())
            }
            rawPrefs[KEY_SWIPE_RIGHT_ACTION] = StoredPrefValue(StoredPrefValue.STRING, value.wireName)
            persistLocked()
        }
    }

    fun setSwipeLeftAction(value: SongSwipeAction) =
        updateString(KEY_SWIPE_LEFT_ACTION, value.wireName, _swipeLeftAction, value)

    fun addSearchHistory(entity: SearchHistoryEntity) {
        val corrected = entity.withCorrectedType()
        val deduped = _searchHistory.value.filterNot { it.id.equals(corrected.id, ignoreCase = true) }
        saveSearchHistory((listOf(corrected) + deduped).take(MAX_SEARCH_HISTORY))
    }

    fun removeSearchHistory(id: String) =
        saveSearchHistory(_searchHistory.value.filterNot { it.id.equals(id, ignoreCase = true) })

    fun clearSearchHistory() = saveSearchHistory(emptyList())

    private fun saveSearchHistory(entries: List<SearchHistoryEntity>) {
        val encoded = json.encodeToString(historySerializer, entries)
        updateString(KEY_HISTORY, encoded, _searchHistory, entries)
    }

    fun setLocalFolders(folders: List<String>) {
        val normalized = folders.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val encoded = json.encodeToString(stringListSerializer, normalized)
        updateString(KEY_LOCAL_FOLDERS, encoded, _localFolders, normalized)
    }

    fun addLocalFolder(path: String): Boolean {
        val clean = path.trim()
        if (clean.isEmpty() || clean in _localFolders.value) return false
        setLocalFolders(_localFolders.value + clean)
        return true
    }

    fun removeLocalFolder(path: String) {
        setLocalFolders(_localFolders.value - path)
    }

    fun setEqualizerEnabled(value: Boolean) = updateBoolean(KEY_EQ_ENABLED, value, _equalizerEnabled)

    fun setAudioLabState(state: AudioLabState) {
        synchronized(lock) {
            _audioLabState.value = state
            runCatching { json.encodeToString(AudioLabState.serializer(), state) }
                .getOrNull()
                ?.let { encoded ->
                    rawPrefs[KEY_AUDIO_LAB_STATE] = StoredPrefValue(StoredPrefValue.STRING, encoded)
                    persistLocked()
                }
        }
    }

    fun setEqualizerBands(values: List<Float>) {
        val clamped = clampEqualizerBands(values)
        synchronized(lock) {
            _equalizerBands.value = clamped
            _equalizerPreset.value = EqualizerPreset.matching(clamped)
            rawPrefs[KEY_EQ_BANDS] = StoredPrefValue(StoredPrefValue.STRING, clamped.joinToString(","))
            persistLocked()
        }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        if (preset == EqualizerPreset.CUSTOM) return
        setEqualizerBands(preset.bands)
    }

    fun setDownloadLikedSongs(value: Boolean) = updateBoolean(KEY_DOWNLOAD_LIKED_SONGS, value, _downloadLikedSongs)

    fun setMinimizeToTray(value: Boolean) = updateBoolean(KEY_MINIMIZE_TO_TRAY, value, _minimizeToTray)

    fun setDiscordRpcEnabled(value: Boolean) = updateBoolean(KEY_DISCORD_RPC_ENABLED, value, _discordRpcEnabled)

    fun setListenTogetherServerUrl(value: String) {
        val cleaned = value.trim().trimEnd('/').ifBlank { DesktopListenTogetherClient.DEFAULT_SERVER_URL }
        updateString(KEY_LISTEN_TOGETHER_SERVER_URL, cleaned, _listenTogetherServerUrl, cleaned)
    }

    fun setWebdavUrl(value: String) {
        val cleaned = value.trim().trimEnd('/')
        updateString(KEY_WEBDAV_URL, cleaned, _webdavUrl, cleaned)
    }

    fun setWebdavUsername(value: String) {
        val cleaned = value.trim()
        updateString(KEY_WEBDAV_USERNAME, cleaned, _webdavUsername, cleaned)
    }

    fun setWebdavPassword(value: String) {
        updateString(KEY_WEBDAV_PASSWORD, value, _webdavPassword, value)
    }

    fun setSmbHost(value: String) {
        val cleaned = value.trim()
        updateString(KEY_SMB_HOST, cleaned, _smbHost, cleaned)
    }

    fun setSmbShare(value: String) {
        val cleaned = value.trim().trim('/')
        updateString(KEY_SMB_SHARE, cleaned, _smbShare, cleaned)
    }

    fun setSmbBasePath(value: String) {
        val cleaned = value.trim().trim('/', '\\').replace('\\', '/')
        updateString(KEY_SMB_BASE_PATH, cleaned, _smbBasePath, cleaned)
    }

    fun setSmbUsername(value: String) {
        val cleaned = value.trim()
        updateString(KEY_SMB_USERNAME, cleaned, _smbUsername, cleaned)
    }

    fun setSmbPassword(value: String) {
        updateString(KEY_SMB_PASSWORD, value, _smbPassword, value)
    }

    fun setAnimatedCanvas(value: Boolean) = updateBoolean(KEY_ANIMATED_CANVAS, value, _animatedCanvas)
    fun setCanvasOverCellular(value: Boolean) = updateBoolean(KEY_CANVAS_OVER_CELLULAR, value, _canvasOverCellular)
    fun setDisableSpotifyCanvas(value: Boolean) = updateBoolean(KEY_DISABLE_SPOTIFY_CANVAS, value, _disableSpotifyCanvas)
    fun setSpotifyCanvasAutoHide(value: Boolean) = updateBoolean(KEY_SPOTIFY_CANVAS_AUTO_HIDE, value, _spotifyCanvasAutoHide)
    fun setPrioritizeSpotifyCanvas(value: Boolean) = updateBoolean(KEY_PRIORITIZE_SPOTIFY_CANVAS, value, _prioritizeSpotifyCanvas)
    fun setFullBleedArtwork(value: Boolean) = updateBoolean(KEY_FULL_BLEED_ARTWORK, value, _fullBleedArtwork)
    fun setPortraitCoverArt(value: Boolean) = updateBoolean(KEY_PORTRAIT_COVER_ART, value, _portraitCoverArt)
    fun setShowTotalDuration(value: Boolean) = updateBoolean(KEY_SHOW_TOTAL_DURATION, value, _showTotalDuration)
    fun setHideSongStatus(value: Boolean) = updateBoolean(KEY_HIDE_SONG_STATUS, value, _hideSongStatus)
    fun setHideLyricsPreview(value: Boolean) = updateBoolean(KEY_HIDE_LYRICS_PREVIEW, value, _hideLyricsPreview)
    fun setShowQueueHistory(value: Boolean) = updateBoolean(KEY_SHOW_QUEUE_HISTORY, value, _showQueueHistory)
    fun setHideVolumeBar(value: Boolean) = updateBoolean(KEY_HIDE_VOLUME_BAR, value, _hideVolumeBar)
    fun setPlayerTheme(value: PlayerTheme) = updateString(KEY_PLAYER_THEME, value.name, _playerTheme, value)
    fun setLyricsBlur(value: Boolean) = updateBoolean(KEY_LYRICS_BLUR, value, _lyricsBlur)
    fun setSyncedLyrics(value: Boolean) = updateBoolean(KEY_SYNCED_LYRICS, value, _syncedLyrics)
    fun setTranslationLanguage(value: String) = updateString(KEY_TRANSLATION_LANGUAGE, value, _translationLanguage, value)
    fun setPrioritizeSyllableSync(value: Boolean) = updateBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, value, _prioritizeSyllableSync)
    fun setPreferUsbDac(value: Boolean) = updateBoolean(KEY_PREFER_USB_DAC, value, _preferUsbDac)
    fun setReduceAnimation(value: Boolean) = updateBoolean(KEY_REDUCE_ANIMATION, value, _reduceAnimation)
    fun setReduceDynamicBlur(value: Boolean) = updateBoolean(KEY_REDUCE_BLUR, value, _reduceDynamicBlur)
    fun setDisableBlendEffects(value: Boolean) = updateBoolean(KEY_DISABLE_BLEND_EFFECTS, value, _disableBlendEffects)
    fun setShowNerdStats(value: Boolean) = updateBoolean(KEY_NERD_STATS, value, _showNerdStats)
    fun setShowBestPart(value: Boolean) = updateBoolean(KEY_BEST_PART, value, _showBestPart)
    fun setShowListenTogetherButton(value: Boolean) = updateBoolean(KEY_LISTEN_TOGETHER_BUTTON, value, _showListenTogetherButton)
    override fun setSmartFadeEnabled(value: Boolean) = updateBoolean(KEY_SMART_FADE, value, _smartFadeEnabled)

    fun setLyricsSources(value: Set<LyricsSource>) {
        synchronized(lock) {
            _lyricsSources.value = value
            rawPrefs[KEY_LYRICS_SOURCES] = StoredPrefValue(StoredPrefValue.STRING, value.joinToString(",") { it.name })
            rawPrefs[KEY_LYRICS_SOURCES_SEEN] = StoredPrefValue(
                StoredPrefValue.STRING,
                LyricsSource.offered.joinToString(",") { it.name },
            )
            persistLocked()
        }
    }

    fun setLyricsSourceOrder(value: List<LyricsSource>) =
        updateString(KEY_LYRICS_SOURCE_ORDER, value.joinToString(",") { it.name }, _lyricsSourceOrder, value)

    fun setCoverCornerRadiusDp(value: Float) {
        val clamped = CustomizationDefaults.clampCoverCornerRadius(value)
        updateFloat(KEY_COVER_CORNER_RADIUS_DP, clamped, _coverCornerRadiusDp)
    }

    fun setHomeStyle(value: HomeStyle) = updateString(KEY_HOME_STYLE, value.wireName, _homeStyle, value)
    fun setPlaylistStyle(value: PlaylistStyle) = updateString(KEY_PLAYLIST_STYLE, value.wireName, _playlistStyle, value)
    override fun setPlayerSliderStyle(value: PlayerSliderStyle) = updateString(KEY_PLAYER_SLIDER_STYLE, value.wireName, _playerSliderStyle, value)
    override fun setVisualizerStyle(value: AudioVisualizerStyle) = updateString(KEY_VISUALIZER_STYLE, value.wireName, _visualizerStyle, value)

    fun setBlurStrengthDp(value: Float) {
        val clamped = CustomizationDefaults.clampBlurStrength(value)
        updateFloat(KEY_BLUR_STRENGTH_DP, clamped, _blurStrengthDp)
    }

    fun setBlurQuality(value: BlurQuality) = updateString(KEY_BLUR_QUALITY, value.wireName, _blurQuality, value)
    fun setElementBlur(value: Boolean) = updateBoolean(KEY_ELEMENT_BLUR, value, _elementBlur)

    fun setAnimationSpeed(value: Float) {
        val clamped = CustomizationDefaults.clampAnimationSpeed(value)
        updateFloat(KEY_ANIMATION_SPEED, clamped, _animationSpeed)
    }

    fun setLyricsTextScale(value: Float) {
        val clamped = CustomizationDefaults.clampLyricsTextScale(value)
        updateFloat(KEY_LYRICS_TEXT_SCALE, clamped, _lyricsTextScale)
    }

    fun setLyricsLineSpacingScale(value: Float) {
        val clamped = CustomizationDefaults.clampLyricsLineSpacingScale(value)
        updateFloat(KEY_LYRICS_LINE_SPACING_SCALE, clamped, _lyricsLineSpacingScale)
    }

    override fun setLastPlayerScreen(value: LastPlayerScreen) {
        if (_lastPlayerScreen.value == value) return
        updateString(KEY_LAST_PLAYER_SCREEN, value.name, _lastPlayerScreen, value)
    }

    override fun setLyricsOffsetMs(value: Int) {
        val normalized = value.coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        if (_lyricsOffsetMs.value == normalized) return
        updateInt(KEY_LYRICS_OFFSET_MS, normalized, _lyricsOffsetMs)
    }

    override fun setMixViewOpen(open: Boolean) {
        _mixViewOpen.value = open
    }

    override fun setDeckLayout(value: PlayerAppearanceLayout) =
        updateString(KEY_PLAYER_DECK_LAYOUT, value.wireName, _deckLayout, value)

    override fun setDeckThemeId(value: String) {
        val clean = value.trim().ifEmpty { DeckSkin.FallbackCream.id }
        updateString(KEY_PLAYER_DECK_THEME_ID, clean, _deckThemeId, clean)
    }

    override fun setDeckColorMode(value: DeckColorMode) =
        updateString(KEY_PLAYER_DECK_COLOR_MODE, value.wireName, _deckColorMode, value)

    override fun setDeckCustomAccent(value: Int?) {
        synchronized(lock) {
            _deckCustomAccent.value = value
            if (value == null) rawPrefs.remove(KEY_PLAYER_DECK_CUSTOM_ACCENT)
            else rawPrefs[KEY_PLAYER_DECK_CUSTOM_ACCENT] = StoredPrefValue(StoredPrefValue.INT, value.toString())
            persistLocked()
        }
    }

    override fun importDeckSkinJson(jsonText: String): DeckSkinParseResult {
        val result = DeckSkinReader.parse(jsonText, isCustom = true)
        if (result is DeckSkinParseResult.Success) {
            synchronized(lock) {
                val updated = _deckCustomSkins.value.filterNot { it.id == result.skin.id } + result.skin
                _deckCustomSkins.value = updated
                val serialized = updated.joinToString(separator = CUSTOM_SKIN_SEPARATOR) { DeckSkinReader.toJson(it) }
                rawPrefs[KEY_PLAYER_DECK_CUSTOM_SKINS] = StoredPrefValue(StoredPrefValue.STRING, serialized)
                persistLocked()
            }
        }
        return result
    }

    override fun removeCustomDeckSkin(skinId: String) {
        synchronized(lock) {
            val updated = _deckCustomSkins.value.filterNot { it.id == skinId }
            _deckCustomSkins.value = updated
            if (updated.isEmpty()) {
                rawPrefs.remove(KEY_PLAYER_DECK_CUSTOM_SKINS)
            } else {
                val serialized = updated.joinToString(separator = CUSTOM_SKIN_SEPARATOR) { DeckSkinReader.toJson(it) }
                rawPrefs[KEY_PLAYER_DECK_CUSTOM_SKINS] = StoredPrefValue(StoredPrefValue.STRING, serialized)
            }
            if (_deckThemeId.value == skinId) {
                _deckThemeId.value = DeckSkin.FallbackCream.id
                rawPrefs[KEY_PLAYER_DECK_THEME_ID] = StoredPrefValue(StoredPrefValue.STRING, DeckSkin.FallbackCream.id)
            }
            persistLocked()
        }
    }

    override fun resetAppearanceToClassic() {
        setDeckLayout(PlayerAppearanceLayout.CLASSIC)
        setDeckColorMode(DeckColorMode.ALBUM_ART)
    }

    override fun setPosterVisualizer(value: Boolean) = updateBoolean(KEY_POSTER_VISUALIZER, value, _posterVisualizer)
    override fun setIpodTheme(value: IpodTheme) = updateString(KEY_IPOD_THEME, value.wireName, _ipodTheme, value)
    override fun setIpodWheelColor(value: IpodWheelColor) = updateString(KEY_IPOD_WHEEL_COLOR, value.wireName, _ipodWheelColor, value)
    override fun setIpodTallScreen(value: Boolean) = updateBoolean(KEY_IPOD_TALL_SCREEN, value, _ipodTallScreen)
    override fun setBedsideClockFace(value: BedsideClockFace) = updateString(KEY_BEDSIDE_CLOCK_FACE, value.wireName, _bedsideClockFace, value)
    override fun setBedsideNightTint(value: BedsideNightTint) = updateString(KEY_BEDSIDE_NIGHT_TINT, value.wireName, _bedsideNightTint, value)
    override fun setBedsideKeepAwake(value: Boolean) = updateBoolean(KEY_BEDSIDE_KEEP_AWAKE, value, _bedsideKeepAwake)
    override fun setLyricsMotionStyle(value: LyricsMotionStyle) = updateString(KEY_LYRICS_MOTION_STYLE, value.wireName, _lyricsMotionStyle, value)
    override fun setLyricMotionStyle(value: LyricMotionStyle) = updateString(KEY_LYRIC_MOTION_STYLE_18, value.name, _lyricMotionStyle, value)
    override fun setSoundStyle(value: SoundStyle) = updateString(KEY_SOUND_STYLE, value.name, _soundStyle, value)
    override fun setSoundPitchSemitones(value: Int) = updateInt(KEY_SOUND_PITCH, value.coerceIn(-6, 6), _soundPitchSemitones)
    override fun setSoundOctave(value: SoundOctave) = updateString(KEY_SOUND_OCTAVE, value.name, _soundOctave, value)
    override fun setSoundRoom(value: SoundRoom) = updateString(KEY_SOUND_ROOM, value.name, _soundRoom, value)
    override fun setMixEnabled(value: Boolean) = updateBoolean(KEY_MIX_ENABLED, value, _mixEnabled)
    fun setShowResumeBanner(value: Boolean) = updateBoolean(KEY_SHOW_RESUME_BANNER, value, _showResumeBanner)
    fun setShowPlayerDownloadButton(value: Boolean) =
        updateBoolean(KEY_SHOW_PLAYER_DOWNLOAD_BUTTON, value, _showPlayerDownloadButton)
    fun setArtwork3dTilt(value: Boolean) = updateBoolean(KEY_ARTWORK_3D_TILT, value, _artwork3dTilt)
    override fun resetSoundEffects() {
        synchronized(lock) {
            _playbackSpeed.value = 1.0f
            _soundStyle.value = SoundStyle.ORIGINAL
            _soundPitchSemitones.value = 0
            _soundOctave.value = SoundOctave.ORIGINAL
            _soundRoom.value = SoundRoom.QUIET
            rawPrefs[KEY_SPEED] = StoredPrefValue(StoredPrefValue.FLOAT, "1.0")
            rawPrefs[KEY_SOUND_STYLE] = StoredPrefValue(StoredPrefValue.STRING, SoundStyle.ORIGINAL.name)
            rawPrefs[KEY_SOUND_PITCH] = StoredPrefValue(StoredPrefValue.INT, "0")
            rawPrefs[KEY_SOUND_OCTAVE] = StoredPrefValue(StoredPrefValue.STRING, SoundOctave.ORIGINAL.name)
            rawPrefs[KEY_SOUND_ROOM] = StoredPrefValue(StoredPrefValue.STRING, SoundRoom.QUIET.name)
            persistLocked()
        }
    }
    override fun setLyricsGlow(value: Boolean) = updateBoolean(KEY_LYRICS_GLOW, value, _lyricsGlow)
    override fun setLyricsTinted(value: Boolean) = updateBoolean(KEY_LYRICS_TINTED, value, _lyricsTinted)

    fun setHideNavBarInPlayer(value: Boolean) = updateBoolean(KEY_HIDE_NAV_BAR_IN_PLAYER, value, _hideNavBarInPlayer)
    fun setHidePlayerHandle(value: Boolean) = updateBoolean(KEY_HIDE_PLAYER_HANDLE, value, _hidePlayerHandle)
    fun setSwipeDownAnywhereToClose(value: Boolean) = updateBoolean(KEY_SWIPE_DOWN_ANYWHERE, value, _swipeDownAnywhereToClose)

    fun setThemeMode(value: DesktopThemeMode) = updateString(KEY_THEME, value.name, _themeMode, value)
    fun setMinimalPlayerMode(value: Boolean) = updateBoolean(KEY_MINIMAL_PLAYER_MODE, value, _minimalPlayerMode)

    fun setBorderEffect(value: DesktopBorderEffect) = updateString(KEY_BORDER_EFFECT, value.wireName, _borderEffect, value)

    fun setBorderEffectThicknessDp(value: Float) {
        val clamped = clampBorderThicknessDp(value)
        updateFloat(KEY_BORDER_EFFECT_THICKNESS_DP, clamped, _borderEffectThicknessDp)
    }

    fun setBorderEffectIntensity(value: Float) {
        val clamped = clampBorderIntensity(value)
        updateFloat(KEY_BORDER_EFFECT_INTENSITY, clamped, _borderEffectIntensity)
    }

    fun setBorderSyncSensitivity(value: Float) {
        val clamped = clampBorderSyncSensitivity(value)
        updateFloat(KEY_BORDER_SYNC_SENSITIVITY, clamped, _borderSyncSensitivity)
    }

    fun setBorderCustomColorArgb(value: Int?) {
        synchronized(lock) {
            _borderCustomColorArgb.value = value
            if (value == null) rawPrefs.remove(KEY_BORDER_CUSTOM_COLOR_ARGB)
            else rawPrefs[KEY_BORDER_CUSTOM_COLOR_ARGB] = StoredPrefValue(StoredPrefValue.INT, value.toString())
            persistLocked()
        }
    }

    fun setDesktopLyricsPreset(value: DesktopLyricsPreset) {
        synchronized(lock) {
            _desktopLyricsPreset.value = value
            rawPrefs[KEY_DESKTOP_LYRICS_PRESET] = StoredPrefValue(StoredPrefValue.STRING, value.wireName)
            if (value != DesktopLyricsPreset.AUTO) {
                _lyricsMotionStyle.value = value.mappedMotionStyle
                rawPrefs[KEY_LYRICS_MOTION_STYLE] = StoredPrefValue(StoredPrefValue.STRING, value.mappedMotionStyle.wireName)
            }
            persistLocked()
        }
    }

    fun setAppFont(value: AppFont) = updateString(KEY_APP_FONT, value.name, _appFont, value)

    fun setCustomFont(path: String, name: String) {
        val cleanPath = path.trim()
        val cleanName = name.trim()
        synchronized(lock) {
            _customFontPath.value = cleanPath
            _customFontName.value = cleanName
            if (cleanPath.isEmpty()) {
                rawPrefs.remove(KEY_CUSTOM_FONT_PATH)
                rawPrefs.remove(KEY_CUSTOM_FONT_NAME)
                if (_appFont.value == AppFont.CUSTOM) {
                    _appFont.value = AppFont.DEFAULT
                    rawPrefs[KEY_APP_FONT] = StoredPrefValue(StoredPrefValue.STRING, AppFont.DEFAULT.name)
                }
            } else {
                rawPrefs[KEY_CUSTOM_FONT_PATH] = StoredPrefValue(StoredPrefValue.STRING, cleanPath)
                rawPrefs[KEY_CUSTOM_FONT_NAME] = StoredPrefValue(StoredPrefValue.STRING, cleanName)
                _appFont.value = AppFont.CUSTOM
                rawPrefs[KEY_APP_FONT] = StoredPrefValue(StoredPrefValue.STRING, AppFont.CUSTOM.name)
            }
            persistLocked()
        }
    }

    fun setFullBleedDetailArtwork(value: Boolean) = updateBoolean(KEY_FULL_BLEED_DETAIL_ARTWORK, value, _fullBleedDetailArtwork)
    fun setLiquidGlass(value: Boolean) = updateBoolean(KEY_LIQUID_GLASS, value, _liquidGlass)
    fun setGlassPerformance(value: Boolean) = updateBoolean(KEY_GLASS_PERFORMANCE, value, _glassPerformance)
    fun setProgressiveBlur(value: Boolean) = updateBoolean(KEY_PROGRESSIVE_BLUR, value, _progressiveBlur)
    fun setPreferMusicOnly(value: Boolean) = updateBoolean(KEY_PREFER_MUSIC_ONLY, value, _preferMusicOnly)
    fun setHideRecents(value: Boolean) = updateBoolean(KEY_HIDE_RECENTS, value, _hideRecents)
    fun setHideHomeVideos(value: Boolean) = updateBoolean(KEY_HIDE_HOME_VIDEOS, value, _hideHomeVideos)
    fun setHideTopPicks(value: Boolean) = updateBoolean(KEY_HIDE_TOP_PICKS, value, _hideTopPicks)
    fun setHideHomeMoods(value: Boolean) = updateBoolean(KEY_HIDE_HOME_MOODS, value, _hideHomeMoods)
    fun setSquareVideoThumbnails(value: Boolean) = updateBoolean(KEY_SQUARE_VIDEO_THUMBNAILS, value, _squareVideoThumbnails)

    fun setCrossfadeSeconds(value: Float) {
        val clamped = clampCrossfadeSeconds(value)
        updateFloat(KEY_CROSSFADE, clamped, _crossfadeSeconds)
    }

    fun setAutomixPerformanceMode(value: AutomixPerformanceMode) =
        updateString(KEY_AUTOMIX_PERFORMANCE_MODE, value.name, _automixPerformanceMode, value)

    fun setSkipSilence(value: Boolean) = updateBoolean(KEY_SKIP_SILENCE, value, _skipSilence)
    fun setSleepTimerFadeOut(value: Boolean) = updateBoolean(KEY_SLEEP_TIMER_FADE_OUT, value, _sleepTimerFadeOut)
    fun setSpatialAudio(value: Boolean) = updateBoolean(KEY_SPATIAL_AUDIO, value, _spatialAudio)
    fun setLoudnessNormalization(value: Boolean) = updateBoolean(KEY_LOUDNESS_NORMALIZATION, value, _loudnessNormalization)
    fun setLoudnessOffOnSpeaker(value: Boolean) = updateBoolean(KEY_LOUDNESS_OFF_ON_SPEAKER, value, _loudnessOffOnSpeaker)
    fun setDirectSourceStream(value: Boolean) = updateBoolean(KEY_DIRECT_SOURCE_STREAM, value, _directSourceStream)
    fun setSmartVersionAlignment(value: Boolean) = updateBoolean(KEY_SMART_VERSION_ALIGNMENT, value, _smartVersionAlignment)
    fun setDontRepeatSuggestions(value: Boolean) = updateBoolean(KEY_DONT_REPEAT_SUGGESTIONS, value, _dontRepeatSuggestions)
    fun setDownloadQuality(value: DesktopDownloadQuality) = updateString(KEY_QUALITY_DOWNLOAD, value.name, _downloadQuality, value)
    fun setSyncDownloadedPlaylists(value: Boolean) = updateBoolean(KEY_SYNC_DOWNLOADED_PLAYLISTS, value, _syncDownloadedPlaylists)

    fun setAudioCacheLimitMb(value: Int) {
        val clamped = value.coerceIn(0, MAX_AUDIO_CACHE_LIMIT_MB)
        val bytes = if (clamped == 0) UNLIMITED_CACHE_LIMIT_BYTES else clamped.toLong() * BYTES_PER_MIB
        synchronized(lock) {
            _audioCacheLimitMb.value = clamped
            rawPrefs[KEY_CACHE_LIMIT] = StoredPrefValue(StoredPrefValue.LONG, bytes.toString())
            persistLocked()
        }
    }

    fun setFilterNonMusicAudio(value: Boolean) = updateBoolean(KEY_FILTER_NON_MUSIC_AUDIO, value, _filterNonMusicAudio)
    fun setLocalMusicSort(value: DesktopLocalMusicSort) = updateString(KEY_LOCAL_MUSIC_SORT, value.name, _localMusicSort, value)

    fun setLastfmEnabled(value: Boolean) = updateBoolean(KEY_LASTFM_ENABLED, value, _lastfmEnabled)
    fun setLastfmScrobbleEnabled(value: Boolean) = updateBoolean(KEY_LASTFM_SCROBBLE_ENABLED, value, _lastfmScrobbleEnabled)
    fun setLastfmNowPlaying(value: Boolean) = updateBoolean(KEY_LASTFM_NOW_PLAYING, value, _lastfmNowPlaying)
    fun setLastfmPrimaryArtistOnly(value: Boolean) = updateBoolean(KEY_LASTFM_PRIMARY_ARTIST_ONLY, value, _lastfmPrimaryArtistOnly)

    fun setScrobbleMinDuration(value: Int) =
        updateInt(KEY_SCROBBLE_MIN_DURATION, value.coerceIn(MIN_SCROBBLE_DURATION_SEC, MAX_SCROBBLE_DURATION_SEC), _scrobbleMinDuration)

    fun setScrobbleDelayPercent(value: Float) {
        val clamped = value.takeIf { it.isFinite() }?.coerceIn(MIN_SCROBBLE_DELAY_PERCENT, MAX_SCROBBLE_DELAY_PERCENT)
            ?: DEFAULT_SCROBBLE_DELAY_PERCENT
        updateFloat(KEY_SCROBBLE_DELAY_PERCENT, clamped, _scrobbleDelayPercent)
    }

    fun setListenBrainzEnabled(value: Boolean) = updateBoolean(KEY_LISTENBRAINZ_ENABLED, value, _listenBrainzEnabled)

    fun setListenBrainzToken(value: String) {
        val clean = value.trim()
        updateString(KEY_LISTENBRAINZ_TOKEN, clean, _listenBrainzToken, clean)
    }

    fun setListenBrainzPrimaryArtistOnly(value: Boolean) =
        updateBoolean(KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY, value, _listenBrainzPrimaryArtistOnly)

    fun setResonanceEnabled(value: Boolean) = updateBoolean(KEY_RESONANCE_ENABLED, value, _resonanceEnabled)
    fun setResonanceServer(value: String) =
        updateString(KEY_RESONANCE_SERVER, value.trim(), _resonanceServer, value.trim())
    fun setResonanceUsername(value: String) =
        updateString(KEY_RESONANCE_USERNAME, value.trim(), _resonanceUsername, value.trim())
    fun setResonanceApiKey(value: String) =
        updateString(KEY_RESONANCE_API_KEY, value.trim(), _resonanceApiKey, value.trim())
    fun setResonancePrimaryArtistOnly(value: Boolean) =
        updateBoolean(KEY_RESONANCE_PRIMARY_ARTIST_ONLY, value, _resonancePrimaryArtistOnly)
    fun setResonanceThresholdPercent(value: Int) {
        val clamped = value.coerceIn(10, 100)
        updateInt(KEY_RESONANCE_THRESHOLD_PERCENT, clamped, _resonanceThresholdPercent)
    }

    fun setDiscordUseDetails(value: Boolean) = updateBoolean(KEY_DISCORD_USE_DETAILS, value, _discordUseDetails)
    fun setDiscordShowAudioQuality(value: Boolean) = updateBoolean(KEY_DISCORD_SHOW_AUDIO_QUALITY, value, _discordShowAudioQuality)

    fun setDiscordActivityName(value: String) {
        val clean = value.trim()
        updateString(KEY_DISCORD_ACTIVITY_NAME, clean, _discordActivityName, clean)
    }

    fun setFloatingLyricsEnabled(value: Boolean) {
        synchronized(lock) {
            _floatingLyricsEnabled.value = value
            rawPrefs[KEY_FLOATING_LYRICS_ENABLED] = StoredPrefValue(StoredPrefValue.BOOLEAN, value.toString())
            publishFloatingLyricsPreferencesLocked()
            persistLocked()
        }
    }

    fun setFloatingLyricsAutoOnMinimize(value: Boolean) {
        synchronized(lock) {
            _floatingLyricsAutoOnMinimize.value = value
            rawPrefs[KEY_FLOATING_LYRICS_AUTO_ON_MINIMIZE] = StoredPrefValue(StoredPrefValue.BOOLEAN, value.toString())
            publishFloatingLyricsPreferencesLocked()
            persistLocked()
        }
    }

    fun setFloatingLyricsLocked(value: Boolean) {
        synchronized(lock) {
            _floatingLyricsLocked.value = value
            rawPrefs[KEY_FLOATING_LYRICS_LOCKED] = StoredPrefValue(StoredPrefValue.BOOLEAN, value.toString())
            publishFloatingLyricsPreferencesLocked()
            persistLocked()
        }
    }

    fun setFloatingLyricsFontSize(value: Float) {
        val clamped = FloatingLyricsPreferences.clampFontSizeSp(value)
        synchronized(lock) {
            _floatingLyricsFontSize.value = clamped
            rawPrefs[KEY_FLOATING_LYRICS_FONT_SIZE] = StoredPrefValue(StoredPrefValue.FLOAT, clamped.toString())
            publishFloatingLyricsPreferencesLocked()
            persistLocked()
        }
    }

    fun setFloatingLyricsOpacity(value: Float) {
        val clamped = FloatingLyricsPreferences.clampOpacity(value)
        synchronized(lock) {
            _floatingLyricsOpacity.value = clamped
            rawPrefs[KEY_FLOATING_LYRICS_OPACITY] = StoredPrefValue(StoredPrefValue.FLOAT, clamped.toString())
            publishFloatingLyricsPreferencesLocked()
            persistLocked()
        }
    }

    fun setFloatingLyricsWidthScale(value: Float) {
        val clamped = FloatingLyricsPreferences.clampWidthScale(value)
        synchronized(lock) {
            _floatingLyricsWidthScale.value = clamped
            rawPrefs[KEY_FLOATING_LYRICS_WIDTH_SCALE] = StoredPrefValue(StoredPrefValue.FLOAT, clamped.toString())
            publishFloatingLyricsPreferencesLocked()
            persistLocked()
        }
    }

    fun setFloatingLyricsCornerDp(value: Int) {
        val clamped = FloatingLyricsPreferences.clampCornerDp(value)
        synchronized(lock) {
            _floatingLyricsCornerDp.value = clamped
            rawPrefs[KEY_FLOATING_LYRICS_CORNER_DP] = StoredPrefValue(StoredPrefValue.INT, clamped.toString())
            publishFloatingLyricsPreferencesLocked()
            persistLocked()
        }
    }

    fun setFloatingLyricsShowThumbnail(value: Boolean) {
        synchronized(lock) {
            _floatingLyricsShowThumbnail.value = value
            rawPrefs[KEY_FLOATING_LYRICS_SHOW_THUMBNAIL] = StoredPrefValue(StoredPrefValue.BOOLEAN, value.toString())
            publishFloatingLyricsPreferencesLocked()
            persistLocked()
        }
    }

    fun setFloatingLyricsShowControls(value: Boolean) {
        synchronized(lock) {
            _floatingLyricsShowControls.value = value
            rawPrefs[KEY_FLOATING_LYRICS_SHOW_CONTROLS] = StoredPrefValue(StoredPrefValue.BOOLEAN, value.toString())
            publishFloatingLyricsPreferencesLocked()
            persistLocked()
        }
    }

    fun setFloatingLyricsPosition(x: Int, y: Int) {
        synchronized(lock) {
            _floatingLyricsX.value = x
            _floatingLyricsY.value = y
            rawPrefs[KEY_FLOATING_LYRICS_X] = StoredPrefValue(StoredPrefValue.INT, x.toString())
            rawPrefs[KEY_FLOATING_LYRICS_Y] = StoredPrefValue(StoredPrefValue.INT, y.toString())
            persistLocked()
        }
    }

    private fun publishFloatingLyricsPreferencesLocked() {
        _floatingLyricsPreferences.value = FloatingLyricsPreferences(
            enabled = _floatingLyricsEnabled.value,
            autoShowOnMinimize = _floatingLyricsAutoOnMinimize.value,
            locked = _floatingLyricsLocked.value,
            fontSizeSp = _floatingLyricsFontSize.value,
            opacity = _floatingLyricsOpacity.value,
            widthScale = _floatingLyricsWidthScale.value,
            cornerDp = _floatingLyricsCornerDp.value,
            showThumbnail = _floatingLyricsShowThumbnail.value,
            showControls = _floatingLyricsShowControls.value,
        ).clamped()
    }

    // ── Internal Persistence ────────────────────────────────────────────────

    private fun loadFromDisk() {
        synchronized(lock) {
            rawPrefs.clear()
            if (Files.isRegularFile(file)) {
                val text = runCatching { Files.readString(file) }.getOrNull().orEmpty()
                if (text.isNotBlank()) {
                    runCatching { json.decodeFromString(mapSerializer, text) }
                        .getOrNull()
                        ?.let { rawPrefs.putAll(it) }
                }
            }
            applyRawLocked()
        }
    }

    private fun applyRawLocked() {
        migrateLegacyQualityLocked()
        _audioQualityWifi.value = readQuality(KEY_QUALITY_WIFI)
        _audioQualityCellular.value = readQuality(KEY_QUALITY_CELLULAR)
        _animatedCanvas.value = readBool(KEY_ANIMATED_CANVAS, true)
        _canvasOverCellular.value = readBool(KEY_CANVAS_OVER_CELLULAR, false)
        _disableSpotifyCanvas.value = readBool(KEY_DISABLE_SPOTIFY_CANVAS, false)
        _prioritizeSpotifyCanvas.value = readBool(KEY_PRIORITIZE_SPOTIFY_CANVAS, false)
        _spotifyCanvasAutoHide.value = readBool(KEY_SPOTIFY_CANVAS_AUTO_HIDE, true)
        _fullBleedArtwork.value = readBool(KEY_FULL_BLEED_ARTWORK, true)
        _portraitCoverArt.value = readBool(KEY_PORTRAIT_COVER_ART, false)
        _showTotalDuration.value = readBool(KEY_SHOW_TOTAL_DURATION, false)
        _hideSongStatus.value = readBool(KEY_HIDE_SONG_STATUS, false)
        _hideLyricsPreview.value = readBool(KEY_HIDE_LYRICS_PREVIEW, false)
        _showQueueHistory.value = readBool(KEY_SHOW_QUEUE_HISTORY, false)
        _hideVolumeBar.value = readBool(KEY_HIDE_VOLUME_BAR, false)
        _hideNavBarInPlayer.value = readBool(KEY_HIDE_NAV_BAR_IN_PLAYER, false)
        _hidePlayerHandle.value = readBool(KEY_HIDE_PLAYER_HANDLE, false)
        _swipeDownAnywhereToClose.value = readBool(KEY_SWIPE_DOWN_ANYWHERE, false)
        _lastPlayerScreen.value = readEnum(KEY_LAST_PLAYER_SCREEN, LastPlayerScreen.MAIN)
        _playerTheme.value = runCatching {
            PlayerTheme.valueOf(readString(KEY_PLAYER_THEME).orEmpty())
        }.getOrElse {
            if (readBool(KEY_LEGACY_MESH_GRADIENT, false)) PlayerTheme.LEGACY else PlayerTheme.DEFAULT
        }
        _deckLayout.value = PlayerAppearanceLayout.fromWireName(readString(KEY_PLAYER_DECK_LAYOUT))
        _deckThemeId.value = readString(KEY_PLAYER_DECK_THEME_ID)?.trim()?.takeIf { it.isNotEmpty() }
            ?: DeckSkin.FallbackCream.id
        _deckColorMode.value = DeckColorMode.fromWireName(readString(KEY_PLAYER_DECK_COLOR_MODE))
        _deckCustomAccent.value = readIntOrNull(KEY_PLAYER_DECK_CUSTOM_ACCENT)
        _deckCustomSkins.value = readString(KEY_PLAYER_DECK_CUSTOM_SKINS)
            ?.split(CUSTOM_SKIN_SEPARATOR)
            ?.mapNotNull { chunk -> DeckSkinReader.parseOrNull(chunk.trim(), isCustom = true) }
            ?: emptyList()
        _coverCornerRadiusDp.value = CustomizationDefaults.clampCoverCornerRadius(
            readFloat(KEY_COVER_CORNER_RADIUS_DP, CustomizationDefaults.COVER_CORNER_RADIUS_DP),
        )
        _homeStyle.value = HomeStyle.fromWireName(readString(KEY_HOME_STYLE))
        _playlistStyle.value = PlaylistStyle.fromWireName(readString(KEY_PLAYLIST_STYLE))
        _playerSliderStyle.value = PlayerSliderStyle.fromWireName(readString(KEY_PLAYER_SLIDER_STYLE))
        _visualizerStyle.value = AudioVisualizerStyle.fromWireName(readString(KEY_VISUALIZER_STYLE))
        _blurStrengthDp.value = CustomizationDefaults.clampBlurStrength(
            readFloat(KEY_BLUR_STRENGTH_DP, CustomizationDefaults.BLUR_STRENGTH_DP),
        )
        _blurQuality.value = BlurQuality.fromWireName(readString(KEY_BLUR_QUALITY))
        _elementBlur.value = readBool(KEY_ELEMENT_BLUR, true)
        _animationSpeed.value = CustomizationDefaults.clampAnimationSpeed(
            readFloat(KEY_ANIMATION_SPEED, CustomizationDefaults.ANIMATION_SPEED),
        )
        _lyricsBlur.value = readBool(KEY_LYRICS_BLUR, true)
        _lyricsMotionStyle.value = LyricsMotionStyle.fromWireName(readString(KEY_LYRICS_MOTION_STYLE))
        _lyricMotionStyle.value = LyricMotionStyle.fromName(readString(KEY_LYRIC_MOTION_STYLE_18))
        _soundStyle.value = SoundStyle.fromName(readString(KEY_SOUND_STYLE))
        _soundPitchSemitones.value = readInt(KEY_SOUND_PITCH, 0).coerceIn(-6, 6)
        _soundOctave.value = SoundOctave.fromName(readString(KEY_SOUND_OCTAVE))
        _soundRoom.value = SoundRoom.fromName(readString(KEY_SOUND_ROOM))
        _mixEnabled.value = readBool(KEY_MIX_ENABLED, false)
        _showResumeBanner.value = readBool(KEY_SHOW_RESUME_BANNER, true)
        _showPlayerDownloadButton.value = readBool(KEY_SHOW_PLAYER_DOWNLOAD_BUTTON, true)
        _artwork3dTilt.value = readBool(KEY_ARTWORK_3D_TILT, true)
        _lyricsGlow.value = readBool(KEY_LYRICS_GLOW, true)
        _lyricsTinted.value = readBool(KEY_LYRICS_TINTED, true)
        _lyricsTextScale.value = CustomizationDefaults.clampLyricsTextScale(
            readFloat(KEY_LYRICS_TEXT_SCALE, CustomizationDefaults.LYRICS_TEXT_SCALE),
        )
        _lyricsLineSpacingScale.value = CustomizationDefaults.clampLyricsLineSpacingScale(
            readFloat(KEY_LYRICS_LINE_SPACING_SCALE, CustomizationDefaults.LYRICS_LINE_SPACING_SCALE),
        )
        _lyricsOffsetMs.value = readInt(KEY_LYRICS_OFFSET_MS, 0)
            .coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        _lyricsSources.value = readLyricsSources()
        _lyricsSourceOrder.value = readLyricsSourceOrder()
        _prioritizeSyllableSync.value = readBool(KEY_PRIORITIZE_SYLLABLE_SYNC, true)
        _syncedLyrics.value = readBool(KEY_SYNCED_LYRICS, true)
        _translationLanguage.value = readString(KEY_TRANSLATION_LANGUAGE).orEmpty()
        _posterVisualizer.value = readBool(KEY_POSTER_VISUALIZER, true)
        _ipodTheme.value = IpodTheme.fromWireName(readString(KEY_IPOD_THEME))
        _ipodWheelColor.value = IpodWheelColor.fromWireName(readString(KEY_IPOD_WHEEL_COLOR))
        _ipodTallScreen.value = readBool(KEY_IPOD_TALL_SCREEN, false)
        _bedsideClockFace.value = BedsideClockFace.fromWireName(readString(KEY_BEDSIDE_CLOCK_FACE))
        _bedsideNightTint.value = BedsideNightTint.fromWireName(readString(KEY_BEDSIDE_NIGHT_TINT))
        _bedsideKeepAwake.value = readBool(KEY_BEDSIDE_KEEP_AWAKE, true)

        _swipeToPlayNext.value = readBool(KEY_SWIPE_TO_PLAY_NEXT, false)
        val defaultRightSwipe = if (_swipeToPlayNext.value) SongSwipeAction.PLAY_NEXT else SongSwipeAction.QUEUE
        _swipeRightAction.value = SongSwipeAction.fromWireName(readString(KEY_SWIPE_RIGHT_ACTION), defaultRightSwipe)
        _swipeLeftAction.value = SongSwipeAction.fromWireName(readString(KEY_SWIPE_LEFT_ACTION), defaultRightSwipe)

        _preferUsbDac.value = readBool(KEY_PREFER_USB_DAC, false)
        _reduceAnimation.value = readBool(KEY_REDUCE_ANIMATION, false)
        _reduceDynamicBlur.value = readBool(KEY_REDUCE_BLUR, false)
        _disableBlendEffects.value = readBool(KEY_DISABLE_BLEND_EFFECTS, false)
        _showNerdStats.value = readBool(KEY_NERD_STATS, false)
        _showBestPart.value = readBool(KEY_BEST_PART, true)
        _showListenTogetherButton.value = readBool(KEY_LISTEN_TOGETHER_BUTTON, false)
        _smartFadeEnabled.value = readBool(KEY_SMART_FADE, false)
        _autoMixArtwork.value = AutoMixArtworkPreferences(
            artTransition = readBool(KEY_AUTOMIX_ART_TRANSITION, false),
            miniPlayerTransition = readBool(KEY_AUTOMIX_MINI_ART_TRANSITION, false),
        )

        _autoplay.value = readBool(KEY_AUTOPLAY, true)
        _shuffleEnabled.value = readBool(KEY_SHUFFLE_ENABLED, false)
        _repeatMode.value = readInt(KEY_REPEAT_MODE, RepeatModes.OFF)
        _playbackSpeed.value = readFloat(KEY_SPEED, 1.0f)
        _youtubePremiumAudio.value = readBool(KEY_YOUTUBE_PREMIUM_AUDIO, false)
        _pinnedPlaylists.value = readString(KEY_PINNED_PLAYLISTS)
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        _librarySort.value = readEnum(KEY_LIBRARY_SORT, LibrarySort.DEFAULT)
        _searchHistory.value = readString(KEY_HISTORY)?.let { encoded ->
            runCatching {
                json.decodeFromString(historySerializer, encoded).map { it.withCorrectedType() }
            }.getOrNull()
        } ?: emptyList()

        _desktopVolume.value = readFloat(KEY_DESKTOP_VOLUME, 1.0f)
            .takeIf { it.isFinite() }
            ?.coerceIn(0f, 1f)
            ?: 1.0f
        _mpvPathOverride.value = readString(KEY_MPV_PATH_OVERRIDE)?.trim()?.takeIf { it.isNotEmpty() }
        _appLanguage.value = readString(KEY_APP_LANGUAGE).orEmpty()
        _localFolders.value = readString(KEY_LOCAL_FOLDERS)?.let { encoded ->
            runCatching { json.decodeFromString(stringListSerializer, encoded) }.getOrNull()
        }?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct() ?: emptyList()

        _equalizerEnabled.value = readBool(KEY_EQ_ENABLED, false)
        _audioLabState.value = readString(KEY_AUDIO_LAB_STATE)?.let { raw ->
            runCatching { json.decodeFromString(AudioLabState.serializer(), raw) }.getOrNull()
        } ?: AudioLabState()
        _equalizerBands.value = readEqualizerBands()
        _equalizerPreset.value = EqualizerPreset.matching(_equalizerBands.value)
        _downloadLikedSongs.value = readBool(KEY_DOWNLOAD_LIKED_SONGS, false)
        _minimizeToTray.value = readBool(KEY_MINIMIZE_TO_TRAY, false)
        _discordRpcEnabled.value = readBool(KEY_DISCORD_RPC_ENABLED, true)
        _listenTogetherServerUrl.value = readString(KEY_LISTEN_TOGETHER_SERVER_URL)
            ?.trim()
            ?.trimEnd('/')
            ?.takeIf { it.isNotEmpty() }
            ?: DesktopListenTogetherClient.DEFAULT_SERVER_URL
        _webdavUrl.value = readString(KEY_WEBDAV_URL).orEmpty().trim().trimEnd('/')
        _webdavUsername.value = readString(KEY_WEBDAV_USERNAME).orEmpty().trim()
        _webdavPassword.value = readString(KEY_WEBDAV_PASSWORD).orEmpty()
        _smbHost.value = readString(KEY_SMB_HOST).orEmpty().trim()
        _smbShare.value = readString(KEY_SMB_SHARE).orEmpty().trim().trim('/')
        _smbBasePath.value = readString(KEY_SMB_BASE_PATH).orEmpty().trim().trim('/', '\\').replace('\\', '/')
        _smbUsername.value = readString(KEY_SMB_USERNAME).orEmpty().trim()
        _smbPassword.value = readString(KEY_SMB_PASSWORD).orEmpty()

        _themeMode.value = DesktopThemeMode.fromWireName(readString(KEY_THEME))
        _minimalPlayerMode.value = readBool(KEY_MINIMAL_PLAYER_MODE, false)
        _borderEffect.value = DesktopBorderEffect.fromWireName(readString(KEY_BORDER_EFFECT))
        _borderEffectThicknessDp.value = clampBorderThicknessDp(readFloat(KEY_BORDER_EFFECT_THICKNESS_DP, DEFAULT_BORDER_THICKNESS_DP))
        _borderEffectIntensity.value = clampBorderIntensity(readFloat(KEY_BORDER_EFFECT_INTENSITY, DEFAULT_BORDER_INTENSITY))
        _borderSyncSensitivity.value = clampBorderSyncSensitivity(readFloat(KEY_BORDER_SYNC_SENSITIVITY, DEFAULT_BORDER_SYNC_SENSITIVITY))
        _borderCustomColorArgb.value = readIntOrNull(KEY_BORDER_CUSTOM_COLOR_ARGB)

        val loadedPreset = DesktopLyricsPreset.fromWireName(readString(KEY_DESKTOP_LYRICS_PRESET))
        _desktopLyricsPreset.value = loadedPreset
        if (loadedPreset != DesktopLyricsPreset.AUTO) {
            _lyricsMotionStyle.value = loadedPreset.mappedMotionStyle
        }

        val loadedFontPath = readString(KEY_CUSTOM_FONT_PATH).orEmpty().trim()
        val loadedFontName = readString(KEY_CUSTOM_FONT_NAME).orEmpty().trim()
        _customFontPath.value = loadedFontPath
        _customFontName.value = loadedFontName
        val loadedFont = AppFont.fromWireName(readString(KEY_APP_FONT))
        _appFont.value = if (loadedFont == AppFont.CUSTOM && loadedFontPath.isBlank()) AppFont.DEFAULT else loadedFont

        _fullBleedDetailArtwork.value = readBool(KEY_FULL_BLEED_DETAIL_ARTWORK, false)
        _liquidGlass.value = readBool(KEY_LIQUID_GLASS, false)
        _glassPerformance.value = readBool(KEY_GLASS_PERFORMANCE, false)
        _progressiveBlur.value = readBool(KEY_PROGRESSIVE_BLUR, false)
        _preferMusicOnly.value = readBool(KEY_PREFER_MUSIC_ONLY, false)
        _hideRecents.value = readBool(KEY_HIDE_RECENTS, false)
        _hideHomeVideos.value = readBool(KEY_HIDE_HOME_VIDEOS, false)
        _hideTopPicks.value = readBool(KEY_HIDE_TOP_PICKS, false)
        _hideHomeMoods.value = readBool(KEY_HIDE_HOME_MOODS, false)
        _squareVideoThumbnails.value = readBool(KEY_SQUARE_VIDEO_THUMBNAILS, false)
        _crossfadeSeconds.value = clampCrossfadeSeconds(readFloat(KEY_CROSSFADE, 0f))
        _automixPerformanceMode.value = readEnum(KEY_AUTOMIX_PERFORMANCE_MODE, AutomixPerformanceMode.BALANCED)
        _skipSilence.value = readBool(KEY_SKIP_SILENCE, false)
        _sleepTimerFadeOut.value = readBool(KEY_SLEEP_TIMER_FADE_OUT, true)
        _spatialAudio.value = readBool(KEY_SPATIAL_AUDIO, false)
        _loudnessNormalization.value = readBool(KEY_LOUDNESS_NORMALIZATION, true)
        _loudnessOffOnSpeaker.value = readBool(KEY_LOUDNESS_OFF_ON_SPEAKER, true)
        _directSourceStream.value = readBool(KEY_DIRECT_SOURCE_STREAM, false)
        _smartVersionAlignment.value = readBool(KEY_SMART_VERSION_ALIGNMENT, true)
        _dontRepeatSuggestions.value = readBool(KEY_DONT_REPEAT_SUGGESTIONS, false)
        _downloadQuality.value = DesktopDownloadQuality.fromWireName(readString(KEY_QUALITY_DOWNLOAD))
        _syncDownloadedPlaylists.value = readBool(KEY_SYNC_DOWNLOADED_PLAYLISTS, false)

        val rawCacheBytes = rawPrefs[KEY_CACHE_LIMIT]?.value?.toLongOrNull()
        _audioCacheLimitMb.value = when {
            rawCacheBytes == null -> DEFAULT_AUDIO_CACHE_LIMIT_MB
            rawCacheBytes <= 0L -> 0
            else -> (rawCacheBytes / BYTES_PER_MIB).toInt().coerceIn(1, MAX_AUDIO_CACHE_LIMIT_MB)
        }

        _filterNonMusicAudio.value = readBool(KEY_FILTER_NON_MUSIC_AUDIO, true)
        _localMusicSort.value = DesktopLocalMusicSort.fromWireName(readString(KEY_LOCAL_MUSIC_SORT))
        _lastfmEnabled.value = readBool(KEY_LASTFM_ENABLED, false)
        _lastfmScrobbleEnabled.value = readBool(KEY_LASTFM_SCROBBLE_ENABLED, false)
        _lastfmNowPlaying.value = readBool(KEY_LASTFM_NOW_PLAYING, false)
        _lastfmPrimaryArtistOnly.value = readBool(KEY_LASTFM_PRIMARY_ARTIST_ONLY, false)
        _scrobbleMinDuration.value = readInt(KEY_SCROBBLE_MIN_DURATION, DEFAULT_SCROBBLE_MIN_DURATION)
            .coerceIn(MIN_SCROBBLE_DURATION_SEC, MAX_SCROBBLE_DURATION_SEC)
        _scrobbleDelayPercent.value = readFloat(KEY_SCROBBLE_DELAY_PERCENT, DEFAULT_SCROBBLE_DELAY_PERCENT)
            .takeIf { it.isFinite() }
            ?.coerceIn(MIN_SCROBBLE_DELAY_PERCENT, MAX_SCROBBLE_DELAY_PERCENT)
            ?: DEFAULT_SCROBBLE_DELAY_PERCENT
        _listenBrainzEnabled.value = readBool(KEY_LISTENBRAINZ_ENABLED, false)
        _listenBrainzToken.value = readString(KEY_LISTENBRAINZ_TOKEN).orEmpty().trim()
        _listenBrainzPrimaryArtistOnly.value = readBool(KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY, false)
        _resonanceEnabled.value = readBool(KEY_RESONANCE_ENABLED, false)
        _resonanceServer.value = readString(KEY_RESONANCE_SERVER).orEmpty().trim()
        _resonanceUsername.value = readString(KEY_RESONANCE_USERNAME).orEmpty().trim()
        _resonanceApiKey.value = readString(KEY_RESONANCE_API_KEY).orEmpty().trim()
        _resonancePrimaryArtistOnly.value = readBool(KEY_RESONANCE_PRIMARY_ARTIST_ONLY, false)
        _resonanceThresholdPercent.value = readInt(KEY_RESONANCE_THRESHOLD_PERCENT, 50).coerceIn(10, 100)
        _discordUseDetails.value = readBool(KEY_DISCORD_USE_DETAILS, false)
        _discordShowAudioQuality.value = readBool(KEY_DISCORD_SHOW_AUDIO_QUALITY, true)
        _discordActivityName.value = readString(KEY_DISCORD_ACTIVITY_NAME).orEmpty().trim()

        _floatingLyricsEnabled.value = readBool(KEY_FLOATING_LYRICS_ENABLED, false)
        _floatingLyricsAutoOnMinimize.value = readBool(KEY_FLOATING_LYRICS_AUTO_ON_MINIMIZE, true)
        _floatingLyricsLocked.value = readBool(KEY_FLOATING_LYRICS_LOCKED, false)
        _floatingLyricsFontSize.value = FloatingLyricsPreferences.clampFontSizeSp(
            readFloat(KEY_FLOATING_LYRICS_FONT_SIZE, FloatingLyricsPreferences.DEFAULT_FONT_SIZE_SP),
        )
        _floatingLyricsOpacity.value = FloatingLyricsPreferences.clampOpacity(
            readFloat(KEY_FLOATING_LYRICS_OPACITY, FloatingLyricsPreferences.DEFAULT_OPACITY),
        )
        _floatingLyricsWidthScale.value = FloatingLyricsPreferences.clampWidthScale(
            readFloat(KEY_FLOATING_LYRICS_WIDTH_SCALE, FloatingLyricsPreferences.DEFAULT_WIDTH_SCALE),
        )
        _floatingLyricsCornerDp.value = FloatingLyricsPreferences.clampCornerDp(
            readInt(KEY_FLOATING_LYRICS_CORNER_DP, FloatingLyricsPreferences.DEFAULT_CORNER_DP),
        )
        _floatingLyricsShowThumbnail.value = readBool(KEY_FLOATING_LYRICS_SHOW_THUMBNAIL, true)
        _floatingLyricsShowControls.value = readBool(KEY_FLOATING_LYRICS_SHOW_CONTROLS, true)
        _floatingLyricsX.value = readIntOrNull(KEY_FLOATING_LYRICS_X)
        _floatingLyricsY.value = readIntOrNull(KEY_FLOATING_LYRICS_Y)
        publishFloatingLyricsPreferencesLocked()
    }

    private fun migrateLegacyQualityLocked() {
        val legacy = rawPrefs.remove(KEY_QUALITY_LEGACY) ?: return
        rawPrefs.putIfAbsent(KEY_QUALITY_WIFI, legacy)
        rawPrefs.putIfAbsent(KEY_QUALITY_CELLULAR, legacy)
    }

    private fun persistLocked() {
        writeTextAtomically(file, json.encodeToString(mapSerializer, rawPrefs))
    }

    private fun <T> updateString(key: String, rawValue: String, flow: MutableStateFlow<T>, flowValue: T) {
        synchronized(lock) {
            flow.value = flowValue
            rawPrefs[key] = StoredPrefValue(StoredPrefValue.STRING, rawValue)
            persistLocked()
        }
    }

    private fun updateBoolean(key: String, value: Boolean, flow: MutableStateFlow<Boolean>) {
        synchronized(lock) {
            flow.value = value
            rawPrefs[key] = StoredPrefValue(StoredPrefValue.BOOLEAN, value.toString())
            persistLocked()
        }
    }

    private fun updateInt(key: String, value: Int, flow: MutableStateFlow<Int>) {
        synchronized(lock) {
            flow.value = value
            rawPrefs[key] = StoredPrefValue(StoredPrefValue.INT, value.toString())
            persistLocked()
        }
    }

    private fun updateFloat(key: String, value: Float, flow: MutableStateFlow<Float>) {
        synchronized(lock) {
            flow.value = value
            rawPrefs[key] = StoredPrefValue(StoredPrefValue.FLOAT, value.toString())
            persistLocked()
        }
    }

    private fun readString(key: String): String? = rawPrefs[key]?.value

    /** Reads a raw preference string (used by shared source modules & server lists). */
    fun getRawString(key: String): String? = synchronized(lock) { rawPrefs[key]?.value }

    /** Persists or removes a raw preference string (used by shared source modules & server lists). */
    fun setRawString(key: String, value: String?) {
        synchronized(lock) {
            if (value == null) {
                rawPrefs.remove(key)
            } else {
                rawPrefs[key] = StoredPrefValue(StoredPrefValue.STRING, value)
            }
            persistLocked()
        }
    }

    private fun readBool(key: String, default: Boolean): Boolean =
        rawPrefs[key]?.value?.toBooleanStrictOrNull() ?: default

    private fun readInt(key: String, default: Int): Int =
        rawPrefs[key]?.value?.toIntOrNull() ?: default

    private fun readIntOrNull(key: String): Int? = rawPrefs[key]?.value?.toIntOrNull()

    private fun readFloat(key: String, default: Float): Float =
        rawPrefs[key]?.value?.toFloatOrNull() ?: default

    private inline fun <reified E : Enum<E>> readEnum(key: String, default: E): E {
        val raw = readString(key) ?: return default
        return enumValues<E>().firstOrNull { it.name == raw } ?: default
    }

    private fun readQuality(key: String): AudioQuality = readEnum(key, AudioQuality.LOSSLESS)

    private fun readLyricsSources(): Set<LyricsSource> {
        val stored = readString(KEY_LYRICS_SOURCES) ?: return LyricsSource.offered.toSet()
        val chosen = stored.split(",").toSources()
        val seen = readString(KEY_LYRICS_SOURCES_SEEN)?.split(",")?.toSources() ?: LEGACY_SOURCES
        return (chosen + LyricsSource.entries.filter { it !in seen }).filterNot { it.hidden }.toSet()
    }

    private fun List<String>.toSources(): Set<LyricsSource> =
        mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }.toSet()

    private fun readLyricsSourceOrder(): List<LyricsSource> {
        val stored = readString(KEY_LYRICS_SOURCE_ORDER) ?: return LyricsSource.offered
        val saved = stored.split(",").mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }
        return LyricsSource.ordered(saved)
    }

    private fun readEqualizerBands(): List<Float> {
        val stored = readString(KEY_EQ_BANDS)
            ?.split(",")
            ?.mapNotNull { it.trim().toFloatOrNull() }
            .orEmpty()
        return clampEqualizerBands(stored)
    }

    private fun clampEqualizerBands(values: List<Float>): List<Float> =
        List(EqLayout.MANUAL_COUNT) { index ->
            val raw = values.getOrElse(index) { 0f }
            if (raw.isFinite()) {
                raw.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
            } else {
                0f
            }
        }

    private fun ceilingFor(
        wifi: AudioQuality,
        cellular: AudioQuality,
        metered: Boolean?,
        override: AudioQuality?,
    ): AudioQuality {
        val chosen = if (metered == true) cellular else wifi
        val cap = override ?: return chosen
        return if (chosen.ordinal > cap.ordinal) cap else chosen
    }

    private fun clampBorderThicknessDp(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(MIN_BORDER_THICKNESS_DP, MAX_BORDER_THICKNESS_DP)
            ?: DEFAULT_BORDER_THICKNESS_DP

    private fun clampBorderIntensity(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: DEFAULT_BORDER_INTENSITY

    private fun clampBorderSyncSensitivity(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(MIN_BORDER_SYNC_SENSITIVITY, MAX_BORDER_SYNC_SENSITIVITY)
            ?: DEFAULT_BORDER_SYNC_SENSITIVITY

    private fun clampCrossfadeSeconds(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(0f, MAX_CROSSFADE_SECONDS) ?: 0f

    companion object {
        private const val MAX_PINNED_PLAYLISTS = 5
        private const val MAX_SEARCH_HISTORY = 20
        private const val CUSTOM_SKIN_SEPARATOR = "\n---\n"
        private const val BYTES_PER_MIB = 1024L * 1024L
        private const val UNLIMITED_CACHE_LIMIT_BYTES = -1L

        const val DEFAULT_BORDER_THICKNESS_DP = 4f
        const val MIN_BORDER_THICKNESS_DP = 2f
        const val MAX_BORDER_THICKNESS_DP = 14f
        const val DEFAULT_BORDER_INTENSITY = 0.75f
        const val DEFAULT_BORDER_SYNC_SENSITIVITY = 1.0f
        const val MIN_BORDER_SYNC_SENSITIVITY = 0.2f
        const val MAX_BORDER_SYNC_SENSITIVITY = 2.0f
        const val MAX_CROSSFADE_SECONDS = 12f
        const val DEFAULT_AUDIO_CACHE_LIMIT_MB = 512
        const val MAX_AUDIO_CACHE_LIMIT_MB = 16384
        const val DEFAULT_SCROBBLE_MIN_DURATION = 30
        const val MIN_SCROBBLE_DURATION_SEC = 10
        const val MAX_SCROBBLE_DURATION_SEC = 240
        const val DEFAULT_SCROBBLE_DELAY_PERCENT = 0.5f
        const val MIN_SCROBBLE_DELAY_PERCENT = 0.1f
        const val MAX_SCROBBLE_DELAY_PERCENT = 0.95f

        // Exact Android AppSettings / SearchHistory key strings:
        const val KEY_QUALITY_LEGACY = "audio_quality"
        const val KEY_QUALITY_WIFI = "audio_quality_wifi"
        const val KEY_QUALITY_CELLULAR = "audio_quality_cellular"
        const val KEY_SMART_FADE = "smart_fade_enabled"
        const val KEY_AUTOMIX_ART_TRANSITION = "automix_art_transition"
        const val KEY_AUTOMIX_MINI_ART_TRANSITION = "automix_mini_art_transition"
        const val KEY_PREFER_USB_DAC = "prefer_usb_dac"
        const val KEY_YOUTUBE_PREMIUM_AUDIO = "youtube_premium_audio"
        const val KEY_SPEED = "playback_speed"
        const val KEY_AUTOPLAY = "autoplay"
        const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
        const val KEY_REPEAT_MODE = "repeat_mode"
        const val KEY_NERD_STATS = "show_nerd_stats"
        const val KEY_BEST_PART = "show_best_part"
        const val KEY_LISTEN_TOGETHER_BUTTON = "show_listen_together_button"
        const val KEY_REDUCE_ANIMATION = "reduce_animation"
        const val KEY_HIDE_VOLUME_BAR = "hide_volume_bar"
        const val KEY_HIDE_SONG_STATUS = "hide_song_status"
        const val KEY_HIDE_LYRICS_PREVIEW = "hide_lyrics_preview"
        const val KEY_SHOW_QUEUE_HISTORY = "show_queue_history"
        const val KEY_SWIPE_TO_PLAY_NEXT = "swipe_to_play_next"
        const val KEY_REDUCE_BLUR = "reduce_dynamic_blur"
        const val KEY_DISABLE_BLEND_EFFECTS = "disable_blend_effects"
        const val KEY_LYRICS_BLUR = "lyrics_blur"
        const val KEY_LYRICS_OFFSET_MS = "lyrics_offset_ms"
        const val KEY_TRANSLATION_LANGUAGE = "translation_language"
        const val KEY_ANIMATED_CANVAS = "animated_canvas"
        const val KEY_CANVAS_OVER_CELLULAR = "canvas_over_cellular"
        const val KEY_DISABLE_SPOTIFY_CANVAS = "disable_spotify_canvas"
        const val KEY_SPOTIFY_CANVAS_AUTO_HIDE = "spotify_canvas_auto_hide"
        const val KEY_PRIORITIZE_SPOTIFY_CANVAS = "prioritize_spotify_canvas"
        const val KEY_FULL_BLEED_ARTWORK = "full_bleed_artwork"
        const val KEY_PORTRAIT_COVER_ART = "portrait_cover_art"
        const val KEY_SHOW_TOTAL_DURATION = "show_total_duration"
        const val KEY_PLAYER_THEME = "player_theme"
        const val KEY_LEGACY_MESH_GRADIENT = "legacy_mesh_gradient"
        const val KEY_PLAYER_DECK_LAYOUT = "player_deck_layout"
        const val KEY_PLAYER_DECK_THEME_ID = "player_deck_theme_id"
        const val KEY_PLAYER_DECK_COLOR_MODE = "player_deck_color_mode"
        const val KEY_PLAYER_DECK_CUSTOM_ACCENT = "player_deck_custom_accent"
        const val KEY_PLAYER_DECK_CUSTOM_SKINS = "player_deck_custom_skins"
        const val KEY_COVER_CORNER_RADIUS_DP = "cover_corner_radius_dp"
        const val KEY_PLAYLIST_STYLE = "playlist_style"
        const val KEY_PLAYER_SLIDER_STYLE = "player_slider_style"
        const val KEY_HOME_STYLE = "home_style"
        const val KEY_BLUR_STRENGTH_DP = "blur_strength_dp"
        const val KEY_BLUR_QUALITY = "blur_quality"
        const val KEY_ELEMENT_BLUR = "element_blur"
        const val KEY_ANIMATION_SPEED = "animation_speed"
        const val KEY_LYRICS_MOTION_STYLE = "lyrics_motion_style"
        const val KEY_LYRICS_GLOW = "lyrics_glow"
        const val KEY_LYRICS_TINTED = "lyrics_tinted"
        const val KEY_LYRICS_TEXT_SCALE = "lyrics_text_scale"
        const val KEY_LYRICS_LINE_SPACING_SCALE = "lyrics_line_spacing_scale"
        const val KEY_HIDE_NAV_BAR_IN_PLAYER = "hide_nav_bar_in_player"
        const val KEY_HIDE_PLAYER_HANDLE = "hide_player_handle"
        const val KEY_SWIPE_DOWN_ANYWHERE = "swipe_down_anywhere_to_close"
        const val KEY_SWIPE_RIGHT_ACTION = "swipe_right_action"
        const val KEY_SWIPE_LEFT_ACTION = "swipe_left_action"
        const val KEY_POSTER_VISUALIZER = "poster_visualizer"
        const val KEY_IPOD_THEME = "ipod_theme"
        const val KEY_IPOD_WHEEL_COLOR = "ipod_wheel_color"
        const val KEY_IPOD_TALL_SCREEN = "ipod_tall_screen"
        const val KEY_BEDSIDE_CLOCK_FACE = "bedside_clock_face"
        const val KEY_BEDSIDE_NIGHT_TINT = "bedside_night_tint"
        const val KEY_BEDSIDE_KEEP_AWAKE = "bedside_keep_awake"
        const val KEY_LAST_PLAYER_SCREEN = "last_player_screen"
        const val KEY_SYNCED_LYRICS = "synced_lyrics"
        const val KEY_LYRICS_SOURCES = "lyrics_sources"
        const val KEY_LYRICS_SOURCES_SEEN = "lyrics_sources_seen"
        const val KEY_LYRICS_SOURCE_ORDER = "lyrics_source_order"
        const val KEY_PRIORITIZE_SYLLABLE_SYNC = "prioritize_syllable_sync"
        const val KEY_LIBRARY_SORT = "library_sort"
        const val KEY_PINNED_PLAYLISTS = "pinned_playlists"
        const val KEY_HISTORY = "search_history"
        const val KEY_DOWNLOAD_LIKED_SONGS = "download_liked_songs"
        const val KEY_EQ_ENABLED = "equalizer_enabled"
        const val KEY_EQ_BANDS = "equalizer_bands"
        const val KEY_AUDIO_LAB_STATE = "audio_lab_state"
        const val KEY_DISCORD_RPC_ENABLED = "discord_rpc_enabled"
        const val KEY_WEBDAV_URL = "webdav_url"
        const val KEY_WEBDAV_USERNAME = "webdav_username"
        const val KEY_WEBDAV_PASSWORD = "webdav_password"
        const val KEY_SMB_HOST = "smb_host"
        const val KEY_SMB_SHARE = "smb_share"
        const val KEY_SMB_BASE_PATH = "smb_base_path"
        const val KEY_SMB_USERNAME = "smb_username"
        const val KEY_SMB_PASSWORD = "smb_password"

        // Desktop-specific keys:
        const val KEY_DESKTOP_VOLUME = "desktop_volume"
        const val KEY_MPV_PATH_OVERRIDE = "mpv_path_override"
        const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_LOCAL_FOLDERS = "desktop_local_folders"
        const val KEY_MINIMIZE_TO_TRAY = "desktop_minimize_to_tray"
        const val KEY_LISTEN_TOGETHER_SERVER_URL = "listen_together_server_url"

        // Desktop-specific effect & mode keys:
        const val KEY_MINIMAL_PLAYER_MODE = "desktop_minimal_player_mode"
        const val KEY_BORDER_EFFECT = "desktop_border_effect"
        const val KEY_BORDER_EFFECT_THICKNESS_DP = "desktop_border_effect_thickness_dp"
        const val KEY_BORDER_EFFECT_INTENSITY = "desktop_border_effect_intensity"
        const val KEY_BORDER_SYNC_SENSITIVITY = "desktop_border_sync_sensitivity"
        const val KEY_BORDER_CUSTOM_COLOR_ARGB = "desktop_border_custom_color_argb"
        const val KEY_DESKTOP_LYRICS_PRESET = "desktop_lyrics_preset"
        const val KEY_VISUALIZER_STYLE = "visualizer_style"

        // Exact Android parity keys:
        const val KEY_THEME = "theme_mode"
        const val KEY_APP_FONT = "app_font"
        const val KEY_CUSTOM_FONT_PATH = "custom_font_path"
        const val KEY_CUSTOM_FONT_NAME = "custom_font_name"
        const val KEY_FULL_BLEED_DETAIL_ARTWORK = "full_bleed_detail_artwork"
        const val KEY_LIQUID_GLASS = "liquid_glass"
        const val KEY_GLASS_PERFORMANCE = "glass_performance"
        const val KEY_PROGRESSIVE_BLUR = "progressive_blur"
        const val KEY_PREFER_MUSIC_ONLY = "prefer_music_only"
        const val KEY_HIDE_RECENTS = "hide_recents"
        const val KEY_HIDE_HOME_VIDEOS = "hide_home_videos"
        const val KEY_HIDE_TOP_PICKS = "hide_top_picks"
        const val KEY_HIDE_HOME_MOODS = "hide_home_moods"
        const val KEY_SQUARE_VIDEO_THUMBNAILS = "square_video_thumbnails"
        const val KEY_CROSSFADE = "crossfade_seconds"
        const val KEY_AUTOMIX_PERFORMANCE_MODE = "automix_performance_mode"
        const val KEY_SKIP_SILENCE = "skip_silence"
        const val KEY_SLEEP_TIMER_FADE_OUT = "sleep_timer_fade_out"
        const val KEY_SPATIAL_AUDIO = "spatial_audio"
        const val KEY_LOUDNESS_NORMALIZATION = "loudness_normalization"
        const val KEY_LOUDNESS_OFF_ON_SPEAKER = "loudness_off_on_speaker"
        const val KEY_DIRECT_SOURCE_STREAM = "direct_source_stream"
        const val KEY_SMART_VERSION_ALIGNMENT = "smart_version_alignment"
        const val KEY_DONT_REPEAT_SUGGESTIONS = "dont_repeat_suggestions"
        const val KEY_QUALITY_DOWNLOAD = "audio_quality_download"
        const val KEY_SYNC_DOWNLOADED_PLAYLISTS = "sync_downloaded_playlists"
        const val KEY_CACHE_LIMIT = "audio_cache_limit_bytes"
        const val KEY_FILTER_NON_MUSIC_AUDIO = "filter_non_music_audio"
        const val KEY_LOCAL_MUSIC_SORT = "local_music_sort"
        const val KEY_LASTFM_ENABLED = "lastfm_enabled"
        const val KEY_LASTFM_SCROBBLE_ENABLED = "lastfm_scrobble_enabled"
        const val KEY_LASTFM_NOW_PLAYING = "lastfm_now_playing"
        const val KEY_LASTFM_PRIMARY_ARTIST_ONLY = "lastfm_primary_artist_only"
        const val KEY_SCROBBLE_MIN_DURATION = "scrobble_min_duration"
        const val KEY_SCROBBLE_DELAY_PERCENT = "scrobble_delay_percent"
        const val KEY_LISTENBRAINZ_ENABLED = "listenbrainz_enabled"
        const val KEY_LISTENBRAINZ_TOKEN = "listenbrainz_token"
        const val KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY = "listenbrainz_primary_artist_only"
        const val KEY_RESONANCE_ENABLED = "resonance_enabled"
        const val KEY_RESONANCE_SERVER = "resonance_server"
        const val KEY_RESONANCE_USERNAME = "resonance_username"
        const val KEY_RESONANCE_API_KEY = "resonance_api_key"
        const val KEY_RESONANCE_PRIMARY_ARTIST_ONLY = "resonance_primary_artist_only"
        const val KEY_RESONANCE_THRESHOLD_PERCENT = "resonance_threshold_percent"
        const val KEY_DISCORD_USE_DETAILS = "discord_use_details"
        const val KEY_DISCORD_SHOW_AUDIO_QUALITY = "discord_show_audio_quality"
        const val KEY_DISCORD_ACTIVITY_NAME = "discord_activity_name"
        const val KEY_FLOATING_LYRICS_ENABLED = "floating_lyrics_enabled"
        const val KEY_FLOATING_LYRICS_AUTO_ON_MINIMIZE = "floating_lyrics_auto_on_minimize"
        const val KEY_FLOATING_LYRICS_LOCKED = "floating_lyrics_locked"
        const val KEY_FLOATING_LYRICS_FONT_SIZE = "floating_lyrics_font_size"
        const val KEY_FLOATING_LYRICS_OPACITY = "floating_lyrics_opacity"
        const val KEY_FLOATING_LYRICS_WIDTH_SCALE = "floating_lyrics_width_scale"
        const val KEY_FLOATING_LYRICS_CORNER_DP = "floating_lyrics_corner_dp"
        const val KEY_FLOATING_LYRICS_SHOW_THUMBNAIL = "floating_lyrics_show_thumbnail"
        const val KEY_FLOATING_LYRICS_SHOW_CONTROLS = "floating_lyrics_show_controls"
        const val KEY_FLOATING_LYRICS_X = "floating_lyrics_x"
        const val KEY_FLOATING_LYRICS_Y = "floating_lyrics_y"
        const val KEY_SOURCE_MODULES = "source_modules_json"
        const val KEY_LYRIC_MOTION_STYLE_18 = "lyric_motion_style_18"
        const val KEY_SOUND_STYLE = "sound_style"
        const val KEY_SOUND_PITCH = "sound_pitch_semitones"
        const val KEY_SOUND_OCTAVE = "sound_octave"
        const val KEY_SOUND_ROOM = "sound_room"
        const val KEY_MIX_ENABLED = "mix_enabled"
        const val KEY_SHOW_RESUME_BANNER = "show_resume_banner"
        const val KEY_SHOW_PLAYER_DOWNLOAD_BUTTON = "show_player_download_button"
        const val KEY_ARTWORK_3D_TILT = "artwork_3d_tilt"

        private val DEVICE_LOCAL = setOf(
            KEY_MPV_PATH_OVERRIDE,
            KEY_LOCAL_FOLDERS,
            KEY_WEBDAV_PASSWORD,
            KEY_SMB_PASSWORD,
            KEY_RESONANCE_API_KEY,
        )

        private val LEGACY_SOURCES = setOf(
            LyricsSource.LYRICS_PLUS,
            LyricsSource.BETTER_LYRICS,
            LyricsSource.SIMP_MUSIC,
            LyricsSource.KUGOU,
            LyricsSource.LRCLIB,
            LyricsSource.GENIUS,
        )
    }
}
