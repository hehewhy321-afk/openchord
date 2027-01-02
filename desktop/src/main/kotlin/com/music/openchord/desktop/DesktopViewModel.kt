package com.music.openchord.desktop

import com.music.bitchord.data.AppleArtistPhotos
import com.music.bitchord.data.LikeState
import com.music.bitchord.data.TopPicks
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.innertube.InnerTubeXResolver
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.appearance.AudioVisualizerStyle
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.data.vibe.VibeMixResult
import com.music.bitchord.data.vibe.VibePromptEngine
import com.music.bitchord.connect.ConnectHandoffCandidate
import com.music.bitchord.connect.ConnectPeerSnapshot
import com.music.bitchord.connect.selectConnectHandoffCandidate
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.scrobbling.ResonanceManager
import com.music.bitchord.data.sources.builtin.SharedSourceManager
import com.music.openchord.desktop.platform.DesktopSourceRuntime
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.model.ArtistPage
import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeFeed
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.TopPickMood
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.withoutRepeatsOf
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.playback.audiolab.AudioLabController
import com.music.bitchord.playback.audiolab.AudioLabState
import com.music.bitchord.playback.audiolab.AudioTap
import com.music.bitchord.playback.audiolab.AutoEqRepository
import com.music.bitchord.playback.audiolab.LiveAudioSpectrumAnalyzer
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.playback.QueueWindow
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.player.PartyUi
import com.music.bitchord.ui.player.RepeatModes
import com.music.openchord.desktop.audio.DesktopVideoStream
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvVideoController
import com.music.openchord.desktop.audio.PlaybackStateSnapshot
import com.music.openchord.desktop.auth.DesktopAccountSession
import com.music.openchord.desktop.auth.DesktopAuthStore
import com.music.openchord.desktop.auth.hasRequiredYoutubeAuthCookies
import com.music.openchord.desktop.auth.normalizeCookieHeader
import com.music.openchord.desktop.connect.DesktopConnectManager
import com.music.openchord.desktop.connect.DesktopConnectStore
import com.music.openchord.desktop.connect.DesktopPlaybackAdapter
import com.music.openchord.desktop.connect.DesktopPlaybackSnapshot
import com.music.openchord.desktop.media.DesktopLyricsController
import com.music.openchord.desktop.media.DesktopPlaybackTracker
import com.music.openchord.desktop.media.DesktopSmbClient
import com.music.openchord.desktop.media.DesktopWebDavClient
import com.music.openchord.desktop.media.LocalAudioScanner
import com.music.openchord.desktop.media.SmbStreamProxy
import com.music.openchord.desktop.os.DiscordRpcClient
import com.music.openchord.desktop.os.MediaKeysBridge
import com.music.openchord.desktop.os.MediaTransportCallbacks
import com.music.openchord.desktop.platform.DesktopBackup
import com.music.openchord.desktop.platform.DesktopBackupSummary
import com.music.openchord.desktop.platform.DesktopBorderEffect
import com.music.openchord.desktop.platform.DesktopDownloadsManager
import com.music.openchord.desktop.platform.DesktopLikesStore
import com.music.openchord.desktop.platform.DesktopListenTogetherClient
import com.music.openchord.desktop.platform.DesktopListeningStats
import com.music.openchord.desktop.platform.DesktopLocalPlaylist
import com.music.openchord.desktop.platform.DesktopLocalPlaylistStore
import com.music.openchord.desktop.platform.DesktopPaths
import com.music.openchord.desktop.platform.DesktopReplaySnapshot
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopUpdateInfo
import com.music.openchord.desktop.platform.DesktopUpdater
import com.music.openchord.desktop.platform.DownloadedTrackEntry
import com.music.openchord.desktop.platform.ListenTogetherConnectionState
import java.io.Closeable
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Top-level navigation destinations in the desktop shell. */
enum class DesktopTab {
    HOME,
    EXPLORE,
    MIXES,
    LIBRARY,
    REPLAY,
    DOWNLOADS,
    SEARCH,
    LOCAL,
    SOURCES,
    SETTINGS,
}

/** Detail page entry pushed onto [DesktopViewModel.detailStack]. */
data class DesktopDetailPage(
    val browseId: String,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val songs: UiState<List<Song>> = UiState.Loading,
    val type: BrowseType = BrowseType.OTHER,
    val continuation: String? = null,
    val sections: List<HomeShelf> = emptyList(),
    val description: String? = null,
    val loadingMore: Boolean = false,
    val moodParams: String? = null,
    val moodShelves: UiState<List<HomeShelf>>? = null,
    val gridItems: List<ShelfItem>? = null,
)

/** Resolved playback URL and per-track HTTP headers handed to [MpvAudioEngine]. */
data class ResolvedStream(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

/** Result of creating or importing a playlist on desktop (YouTube Music or local store). */
data class ImportedPlaylistResult(
    val playlistId: String,
    val title: String,
    val isLocal: Boolean,
    val addedCount: Int,
)

private data class SoundEffectTuple(
    val style: com.music.bitchord.playback.SoundStyle,
    val pitchSemitones: Int,
    val octave: com.music.bitchord.playback.SoundOctave,
    val room: com.music.bitchord.playback.SoundRoom,
    val speed: Float,
)

/**
 * Coordinates desktop navigation, Home/Explore/Mixes/Library feeds, debounced Search,
 * detail back-stack, auth/multi-account sessions, local music scanning, lyrics,
 * queue playback via [MpvAudioEngine], and player expansion/dialogs.
 */
class DesktopViewModel(
    val settings: DesktopSettingsStore,
    val engine: MpvAudioEngine,
    private val fetchHome: suspend () -> Result<HomeFeed> = { YtMusicRepository.home() },
    private val fetchMoreHome: suspend (String) -> Result<HomeFeed> = { token -> YtMusicRepository.moreHome(token) },
    private val fetchSearchPage: suspend (String, SearchFilter) -> Result<YtMusicRepository.SearchPage> = { q, f ->
        YtMusicRepository.searchPage(q, f, anonymous = Innertube.cookie == null)
    },
    private val fetchSearchContinuation: suspend (String, SearchFilter) -> Result<YtMusicRepository.SearchPage> = { token, f ->
        YtMusicRepository.searchContinuation(token, f)
    },
    private val fetchSuggestions: suspend (String) -> Result<List<String>> = { q ->
        YtMusicRepository.searchSuggestions(q)
    },
    private val fetchTypeahead: suspend (String) -> Result<YtMusicRepository.SearchPage> = { q ->
        YtMusicRepository.searchTypeahead(q)
    },
    private val resolveStream: suspend (Song) -> ResolvedStream = ::defaultStreamResolver,
    private val searchDebounceMs: Long = DEFAULT_SEARCH_DEBOUNCE_MS,
    externalScope: CoroutineScope? = null,
    autoLoadHome: Boolean = true,
    val authStore: DesktopAuthStore? = null,
    val sourceManager: SharedSourceManager = DesktopSourceRuntime.attach(settings),
    val lyricsController: DesktopLyricsController = DesktopLyricsController(settings = settings),
    private val fetchExplore: suspend () -> Result<List<MoodGenreSection>> = { YtMusicRepository.moodAndGenres() },
    private val fetchMoodGenreShelves: suspend (String, String?) -> Result<List<HomeShelf>> = { browseId, params ->
        YtMusicRepository.moodGenreShelves(browseId, params)
    },
    private val fetchMixes: suspend () -> Result<List<KeyedMix>> = { YtMusicRepository.mixedForYouKeyed() },
    private val fetchLibrary: suspend () -> Result<LibraryPage> = { YtMusicRepository.library() },
    private val fetchLibraryPlaylists: suspend () -> Result<List<ShelfItem>> = {
        YtMusicRepository.libraryPlaylists()
    },
    private val fetchAccount: suspend () -> Result<Account> = { YtMusicRepository.account() },
    private val fetchBrowseSongs: suspend (String) -> Result<YtMusicRepository.SongPage> = { browseId ->
        YtMusicRepository.browseSongs(browseId)
    },
    private val fetchMoreSongs: suspend (String) -> Result<YtMusicRepository.SongPage> = { token ->
        YtMusicRepository.moreSongs(token)
    },
    private val fetchArtistPage: suspend (String) -> Result<ArtistPage> = { browseId ->
        YtMusicRepository.artistPage(browseId)
    },
    private val fetchPlaylistEntries: suspend (String) -> Result<List<Song>> = { browseId ->
        YtMusicRepository.playlistEntries(browseId)
    },
    private val fetchArtistIdByName: suspend (String) -> Result<String?> = { name ->
        YtMusicRepository.findArtistPageId(name)
    },
    private val scanLocalAudio: (List<Path>) -> List<Song> = { folders ->
        LocalAudioScanner.scanFolders(folders, coverCacheDir = DesktopPaths.current().cacheDir)
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    val likesStore: DesktopLikesStore? = null,
    val downloadsManager: DesktopDownloadsManager? = null,
    val listeningStats: DesktopListeningStats? = null,
    private val mediaKeysBridge: MediaKeysBridge? = null,
    private val rateRemote: suspend (String, LikeStatus) -> Result<Unit> = { id, status ->
        YtMusicRepository.rate(id, status)
    },
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val discordPresence: DiscordPresenceBridge? = DefaultDiscordPresenceBridge(),
    val smbProxy: SmbStreamProxy = SmbStreamProxy(),
    private val webDavLister: suspend (String, String, String) -> Result<List<Song>> = { url, user, pass ->
        DesktopWebDavClient.listAudioTracks(url = url, username = user, password = pass)
    },
    private val webDavTester: suspend (String, String, String) -> Result<Unit> = { url, user, pass ->
        DesktopWebDavClient.testConnection(url = url, username = user, password = pass)
    },
    private val smbLister: suspend (String, String, String, String, String, SmbStreamProxy) -> Result<List<Song>> =
        { host, share, basePath, user, pass, proxy ->
            DesktopSmbClient.listAudioTracks(
                host = host,
                share = share,
                basePath = basePath,
                username = user,
                password = pass,
                proxy = proxy,
            )
        },
    private val smbTester: suspend (String, String, String, String, String) -> Result<Unit> =
        { host, share, basePath, user, pass ->
            DesktopSmbClient.testConnection(
                host = host,
                share = share,
                basePath = basePath,
                username = user,
                password = pass,
            )
        },
    val listenTogetherClient: DesktopListenTogetherClient = DesktopListenTogetherClient(
        initialServerUrl = settings.listenTogetherServerUrl.value,
    ),
    private val checkUpdate: suspend () -> DesktopUpdateInfo? = { DesktopUpdater.checkLatest() },
    checkUpdatesOnStartup: Boolean = autoLoadHome,
    private val fetchMoodGenreArtwork: suspend (String, String?) -> Result<String?> = { browseId, params ->
        YtMusicRepository.moodGenreArtwork(browseId, params)
    },
    private val resolveAudioVersion: suspend (Song) -> Song = { YtMusicRepository.resolveAudio(it) },
    private val resolveVideoVersion: suspend (Song) -> Song? = { YtMusicRepository.resolveVideo(it) },
    private val resolveVideoStream: suspend (String) -> DesktopVideoStream? =
        MpvVideoController.Companion::defaultVideoStreamResolver,
    private val deferredStartupDelayMs: Long = 0L,
    private val mediaKeysBridgeFactory: (() -> MediaKeysBridge)? = null,
    val localPlaylistStore: DesktopLocalPlaylistStore? = null,
    private val createRemotePlaylist: suspend (String, PlaylistPrivacy, List<String>) -> Result<String> = { title, privacy, ids ->
        YtMusicRepository.createPlaylist(title, privacy, ids)
    },
    private val addToRemotePlaylist: suspend (String, List<String>) -> Result<Map<String, String>> = { playlistId, ids ->
        YtMusicRepository.addToPlaylist(playlistId, ids)
    },
    connectStoreFile: Path? = DesktopPaths.current().dataDir.resolve("connect_paired.json"),
    private val enableConnectDiscovery: Boolean = autoLoadHome,
    private val fetchHomeRecents: suspend () -> Result<HomeShelf?> = { YtMusicRepository.homeRecentlyPlayed() },
    private val fetchHomeSupplement: suspend (String) -> Result<List<HomeShelf>> = { browseId ->
        YtMusicRepository.homeSupplement(browseId)
    },
    private val buildTopPicksFn: suspend (List<HomeShelf>, TopPicks.LocalTaste) -> List<TopPick> = { shelves, taste ->
        TopPicks.build(shelves, taste)
    },
    private val fetchRadio: suspend (String, Boolean) -> Result<List<Song>> = { videoId, isVideo ->
        YtMusicRepository.radio(videoId, preferVideo = isVideo)
    },
    private val ensureSessionScope: suspend () -> Unit = { Innertube.ensureSessionScope() },
    val playbackTracker: DesktopPlaybackTracker = DesktopPlaybackTracker(),
    private val topPicksCacheFile: Path? = null,
) {
    interface DiscordPresenceBridge : Closeable {
        fun updatePresence(song: Song?, isPlaying: Boolean, positionMs: Long, durationMs: Long)
        fun clearPresence()
    }

    private class DefaultDiscordPresenceBridge(
        private val client: DiscordRpcClient = DiscordRpcClient(),
    ) : DiscordPresenceBridge {
        override fun updatePresence(song: Song?, isPlaying: Boolean, positionMs: Long, durationMs: Long) {
            client.updatePresence(song, isPlaying, positionMs, durationMs)
        }

        override fun clearPresence() {
            client.clearPresence()
        }

        override fun close() {
            client.close()
        }
    }
    private val ownedScope: CoroutineScope? =
        if (externalScope == null) CoroutineScope(SupervisorJob() + Dispatchers.Default) else null
    private val scope: CoroutineScope = externalScope ?: ownedScope!!
    private val closed = AtomicBoolean(false)

    val videoController: MpvVideoController = MpvVideoController(
        dataDir = DesktopPaths.current().dataDir,
        overridePath = { settings.mpvPathOverride.value },
        audioEngine = engine,
        resolveVideoVersion = resolveVideoVersion,
        resolveVideoStream = resolveVideoStream,
        ioDispatcher = ioDispatcher,
    )

    private val _activeTab = MutableStateFlow(DesktopTab.HOME)
    val activeTab: StateFlow<DesktopTab> = _activeTab.asStateFlow()

    // ── Auth & Account ───────────────────────────────────────────────────────

    private val fallbackSignedIn = MutableStateFlow(false)
    private val fallbackSessions = MutableStateFlow<List<DesktopAccountSession>>(emptyList())
    private val fallbackActiveSession = MutableStateFlow<DesktopAccountSession?>(null)

    val signedIn: StateFlow<Boolean> = authStore?.signedIn ?: fallbackSignedIn.asStateFlow()
    val accountSessions: StateFlow<List<DesktopAccountSession>> =
        authStore?.sessions ?: fallbackSessions.asStateFlow()
    val activeSession: StateFlow<DesktopAccountSession?> =
        authStore?.activeSession ?: fallbackActiveSession.asStateFlow()

    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()

    // ── Home ─────────────────────────────────────────────────────────────────

    private val _homeState = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val homeState: StateFlow<UiState<List<HomeShelf>>> = _homeState.asStateFlow()

    private val _homeRefreshing = MutableStateFlow(false)
    val homeRefreshing: StateFlow<Boolean> = _homeRefreshing.asStateFlow()

    private val _homeLoadingMore = MutableStateFlow(false)
    val homeLoadingMore: StateFlow<Boolean> = _homeLoadingMore.asStateFlow()

    private val _homeRecentlyPlayedLoading = MutableStateFlow(false)
    val homeRecentlyPlayedLoading: StateFlow<Boolean> = _homeRecentlyPlayedLoading.asStateFlow()

    private val _topPicks = MutableStateFlow<List<TopPick>?>(null)
    val topPicks: StateFlow<List<TopPick>?> = _topPicks.asStateFlow()

    private val _topPicksLoading = MutableStateFlow(false)
    val topPicksLoading: StateFlow<Boolean> = _topPicksLoading.asStateFlow()

    private var topPicksJob: Job? = null
    private var topPicksSlotShown: String? = null
    private var homeContinuation: String? = null
    private var homeLoadJob: Job? = null
    @Volatile
    private var homeStale: Boolean = false
    @Volatile
    private var lastHomeSyncMs: Long = 0L
    private var autoplayJob: Job? = null
    private var autoplaySeedId: String? = null
    private val recentAutoplayIds = LinkedHashSet<String>()

    // ── Explore ──────────────────────────────────────────────────────────────

    private val _exploreState = MutableStateFlow<UiState<List<MoodGenreSection>>>(UiState.Loading)
    val exploreState: StateFlow<UiState<List<MoodGenreSection>>> = _exploreState.asStateFlow()

    private val _exploreRefreshing = MutableStateFlow(false)
    val exploreRefreshing: StateFlow<Boolean> = _exploreRefreshing.asStateFlow()

    private var exploreLoadJob: Job? = null
    private var exploreArtworkJob: Job? = null
    private var exploreAttempted = false

    // ── Mixes ────────────────────────────────────────────────────────────────

    private val _mixesState = MutableStateFlow<UiState<List<KeyedMix>>>(UiState.Loading)
    val mixesState: StateFlow<UiState<List<KeyedMix>>> = _mixesState.asStateFlow()

    private val _mixesRefreshing = MutableStateFlow(false)
    val mixesRefreshing: StateFlow<Boolean> = _mixesRefreshing.asStateFlow()

    private var mixesLoadJob: Job? = null
    private var mixesAttempted = false

    // ── Library ──────────────────────────────────────────────────────────────

    val localPlaylists: StateFlow<List<DesktopLocalPlaylist>> =
        localPlaylistStore?.playlists ?: MutableStateFlow(emptyList<DesktopLocalPlaylist>()).asStateFlow()

    private val _remoteLibraryState = MutableStateFlow<UiState<LibraryPage>>(UiState.Loading)
    private val _libraryState = MutableStateFlow<UiState<LibraryPage>>(UiState.Loading)
    val libraryState: StateFlow<UiState<LibraryPage>> = _libraryState.asStateFlow()

    private val _remoteLibraryPlaylists = MutableStateFlow<List<ShelfItem>>(emptyList())
    private val _libraryPlaylists = MutableStateFlow<List<ShelfItem>>(emptyList())
    val libraryPlaylists: StateFlow<List<ShelfItem>> = _libraryPlaylists.asStateFlow()

    private val _libraryRefreshing = MutableStateFlow(false)
    val libraryRefreshing: StateFlow<Boolean> = _libraryRefreshing.asStateFlow()

    private var libraryLoadJob: Job? = null
    private var libraryAttempted = false

    // ── Local Audio ──────────────────────────────────────────────────────────

    val localFolders: StateFlow<List<String>> = settings.localFolders

    private val _localSongs = MutableStateFlow<List<Song>>(emptyList())
    val localSongs: StateFlow<List<Song>> = _localSongs.asStateFlow()

    private val _localScanning = MutableStateFlow(false)
    val localScanning: StateFlow<Boolean> = _localScanning.asStateFlow()

    private var localScanJob: Job? = null
    private var localAttempted = false

    // ── Network Sources (WebDAV & SMB) ───────────────────────────────────────

    private val _webdavSongs = MutableStateFlow<List<Song>>(emptyList())
    val webdavSongs: StateFlow<List<Song>> = _webdavSongs.asStateFlow()

    private val _webdavLoading = MutableStateFlow(false)
    val webdavLoading: StateFlow<Boolean> = _webdavLoading.asStateFlow()

    private val _webdavError = MutableStateFlow<String?>(null)
    val webdavError: StateFlow<String?> = _webdavError.asStateFlow()

    private var webdavLoadJob: Job? = null
    private var webdavAttempted = false

    private val _smbSongs = MutableStateFlow<List<Song>>(emptyList())
    val smbSongs: StateFlow<List<Song>> = _smbSongs.asStateFlow()

    private val _smbLoading = MutableStateFlow(false)
    val smbLoading: StateFlow<Boolean> = _smbLoading.asStateFlow()

    private val _smbError = MutableStateFlow<String?>(null)
    val smbError: StateFlow<String?> = _smbError.asStateFlow()

    private var smbLoadJob: Job? = null
    private var smbAttempted = false

    // ── Listen Together Party ────────────────────────────────────────────────

    val party: StateFlow<PartyUi> = listenTogetherClient.party
    val partyRoomCode: StateFlow<String?> = listenTogetherClient.roomCode
    val partyConnectionState: StateFlow<ListenTogetherConnectionState> = listenTogetherClient.connectionState
    val partyServerUrl: StateFlow<String> = listenTogetherClient.serverUrl
    val partyLastError: StateFlow<String?> = listenTogetherClient.lastError
    val partyClockSynced: StateFlow<Boolean> = listenTogetherClient.clockSynced
    val partyRoundTripMs: StateFlow<Long> = listenTogetherClient.roundTripMs

    private val _listenTogetherDialogOpen = MutableStateFlow(false)
    val listenTogetherDialogOpen: StateFlow<Boolean> = _listenTogetherDialogOpen.asStateFlow()

    @Volatile
    private var lastAppliedPartySeq: Long = -1L

    @Volatile
    private var suppressPartyPublish: Boolean = false

    // ── Updates ──────────────────────────────────────────────────────────────

    private val _availableUpdate = MutableStateFlow<DesktopUpdateInfo?>(null)
    val availableUpdate: StateFlow<DesktopUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _checkingForUpdates = MutableStateFlow(false)
    val checkingForUpdates: StateFlow<Boolean> = _checkingForUpdates.asStateFlow()

    private val _updateBannerDismissed = MutableStateFlow(false)
    val updateBannerDismissed: StateFlow<Boolean> = _updateBannerDismissed.asStateFlow()

    private var updateCheckJob: Job? = null

    // ── Detail Stack ─────────────────────────────────────────────────────────

    private val _detailStack = MutableStateFlow<List<DesktopDetailPage>>(emptyList())
    val detailStack: StateFlow<List<DesktopDetailPage>> = _detailStack.asStateFlow()

    private val detailLoadJobs = LinkedHashMap<String, Job>()

    // ── Search ───────────────────────────────────────────────────────────────

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    val searchQuery: StateFlow<String> get() = query

    private val _filter = MutableStateFlow(SearchFilter.ALL)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    private val _searchResults = MutableStateFlow<UiState<List<SearchResult>>?>(null)
    val searchResults: StateFlow<UiState<List<SearchResult>>?> = _searchResults.asStateFlow()

    private val _searchLoadingMore = MutableStateFlow(false)
    val searchLoadingMore: StateFlow<Boolean> = _searchLoadingMore.asStateFlow()

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _typeaheadResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val typeaheadResults: StateFlow<List<SearchResult>> = _typeaheadResults.asStateFlow()

    private val _searchScrollReset = MutableStateFlow(0)
    val searchScrollReset: StateFlow<Int> = _searchScrollReset.asStateFlow()

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = settings.searchHistory

    private val searchRequestSeq = AtomicLong(0L)
    private var searchContinuation: String? = null
    private var suggestJob: Job? = null
    private var searchJob: Job? = null

    // ── Queue, Playback & Lyrics ─────────────────────────────────────────────

    private val queueLock = Any()
    private var queueWindow: QueueWindow? = null

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong: StateFlow<Song?> = _currentSong.asStateFlow()

    val playbackState: StateFlow<PlaybackStateSnapshot> = engine.state
    val playbackPosition: PlaybackPosition = PlaybackPosition()

    private val _mpvMissing = MutableStateFlow(engine.state.value.mpvMissing)
    val mpvMissing: StateFlow<Boolean> = _mpvMissing.asStateFlow()

    val likedOverrides: StateFlow<Map<String, LikeStatus>> = LikeState.overrides

    val downloadedEntries: StateFlow<Map<String, DownloadedTrackEntry>> =
        downloadsManager?.entries ?: MutableStateFlow<Map<String, DownloadedTrackEntry>>(emptyMap()).asStateFlow()
    val downloadedIds: StateFlow<Set<String>> =
        downloadsManager?.downloadedIds ?: MutableStateFlow<Set<String>>(emptySet()).asStateFlow()
    val downloadProgress: StateFlow<Map<String, Float>> =
        downloadsManager?.activeProgress ?: MutableStateFlow<Map<String, Float>>(emptyMap()).asStateFlow()
    @Volatile
    private var activeMediaKeysBridge: MediaKeysBridge? = mediaKeysBridge

    val downloadedSongs: StateFlow<List<Song>> = downloadedEntries
        .map { map -> map.values.sortedByDescending { it.addedAtMs }.map(DownloadedTrackEntry::toSong) }
        .stateIn(
            scope,
            SharingStarted.Eagerly,
            downloadsManager?.entries?.value?.values
                ?.sortedByDescending { it.addedAtMs }
                ?.map(DownloadedTrackEntry::toSong)
                .orEmpty(),
        )
    val likedSongs: StateFlow<List<Song>> =
        likesStore?.likedSongs ?: MutableStateFlow<List<Song>>(emptyList()).asStateFlow()
    val replaySnapshot: StateFlow<DesktopReplaySnapshot> =
        listeningStats?.snapshot ?: MutableStateFlow(DesktopReplaySnapshot()).asStateFlow()
    val pendingLikesCount: StateFlow<Int> = (likesStore?.pendingSync ?: MutableStateFlow(emptyMap()))
        .map { it.size }
        .stateIn(scope, SharingStarted.Eagerly, likesStore?.pendingSync?.value?.size ?: 0)

    val lyrics: StateFlow<List<LyricLine>?> = lyricsController.lyrics
    val lyricsSource: StateFlow<LyricsSource?> = lyricsController.source
    val lyricsProviderStates: StateFlow<Map<LyricsSource, LyricsProviderState>> = lyricsController.providerStates
    val lyricsUnavailable: StateFlow<Boolean> = lyricsController.unavailable

    // ── UI Overlay States ────────────────────────────────────────────────────

    private val _playerExpanded = MutableStateFlow(false)
    val playerExpanded: StateFlow<Boolean> = _playerExpanded.asStateFlow()

    private val _signInOpen = MutableStateFlow(false)
    val signInOpen: StateFlow<Boolean> = _signInOpen.asStateFlow()

    private val _appearanceOpen = MutableStateFlow(false)
    val appearanceOpen: StateFlow<Boolean> = _appearanceOpen.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private var lastSeenEngineError: String? = null

    private val _snackbarMessages = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val loadGeneration = AtomicLong(0L)
    private var trackLoadJob: Job? = null
    private var versionSwitchJob: Job? = null
    private val _versionSwitchPending = MutableStateFlow(false)
    val versionSwitchPending: StateFlow<Boolean> = _versionSwitchPending.asStateFlow()
    private val _versionSwitchTargetVideo = MutableStateFlow<Boolean?>(null)
    val versionSwitchTargetVideo: StateFlow<Boolean?> = _versionSwitchTargetVideo.asStateFlow()
    private var energyPulseJob: Job? = null

    private val _videoModeEnabled = MutableStateFlow(false)
    val videoModeEnabled: StateFlow<Boolean> = _videoModeEnabled.asStateFlow()

    private val _audioEnergy = MutableStateFlow(0f)
    val audioEnergy: StateFlow<Float> = _audioEnergy.asStateFlow()

    private val _vibePromptOpen = MutableStateFlow(false)
    val vibePromptOpen: StateFlow<Boolean> = _vibePromptOpen.asStateFlow()

    private val _vibePromptInput = MutableStateFlow("")
    val vibePromptInput: StateFlow<String> = _vibePromptInput.asStateFlow()

    private val _vibePromptLoading = MutableStateFlow(false)
    val vibePromptLoading: StateFlow<Boolean> = _vibePromptLoading.asStateFlow()

    private val _vibePromptProgress = MutableStateFlow("")
    val vibePromptProgress: StateFlow<String> = _vibePromptProgress.asStateFlow()

    private val _vibePromptError = MutableStateFlow<String?>(null)
    val vibePromptError: StateFlow<String?> = _vibePromptError.asStateFlow()

    private val _vibePromptResult = MutableStateFlow<VibeMixResult?>(null)
    val vibePromptResult: StateFlow<VibeMixResult?> = _vibePromptResult.asStateFlow()

    private val _connectHandoff = MutableStateFlow<ConnectHandoffCandidate?>(null)
    val connectHandoff: StateFlow<ConnectHandoffCandidate?> = _connectHandoff.asStateFlow()

    private val desktopSpectrumAnalyzer = LiveAudioSpectrumAnalyzer(bandCount = 28)
    private var vibeMixJob: Job? = null

    private val statsLock = Any()
    private var activeStatsSong: Song? = null
    private var activePlayStartNano: Long? = null
    private var accumulatedSongMs: Long = 0L
    private var countedPlayForCurrentLoad: Boolean = false
    private var resonanceScrobbledForCurrentLoad: Boolean = false
    private var activeSongStartedEpochSec: Long = 0L

    private var lastMediaSongId: String? = null
    private var lastMediaPlaying: Boolean? = null
    private var lastMediaDurationMs: Long = -1L

    private var lastDiscordSongId: String? = null
    private var lastDiscordPlaying: Boolean? = null
    private var lastDiscordDurationMs: Long = -1L
    private var forceDiscordSync: Boolean = false
    private val discordActions = Channel<() -> Unit>(Channel.UNLIMITED)

    val audioLabController: AudioLabController = AudioLabController(
        initialState = settings.audioLabState.value,
        autoEqRepository = runCatching {
            AutoEqRepository(DesktopPaths.current().cacheDir.resolve("autoeq").toFile())
        }.getOrNull(),
        scope = scope,
        onStateChanged = { next ->
            settings.setAudioLabState(next)
            engine.applyAudioLab(next)
        },
    )

    val connectManager: DesktopConnectManager? = connectStoreFile?.let { file ->
        DesktopConnectManager(
            store = DesktopConnectStore(file),
            adapter = object : DesktopPlaybackAdapter {
                override fun snapshot(): DesktopPlaybackSnapshot = DesktopPlaybackSnapshot(
                    active = _currentSong.value != null,
                    playing = engine.state.value.isPlaying,
                    buffering = engine.state.value.isLoading,
                    ended = false,
                    currentSong = _currentSong.value,
                    queue = _queue.value,
                    currentIndex = _currentIndex.value,
                    positionMs = engine.state.value.positionMs,
                    durationMs = engine.state.value.durationMs,
                    volume = engine.state.value.volume,
                    repeatMode = settings.repeatMode.value,
                    shuffle = settings.shuffleEnabled.value,
                )

                override fun play() = engine.setPlaying(true)
                override fun pause() = engine.setPlaying(false)
                override fun next() = this@DesktopViewModel.next()
                override fun previous() = this@DesktopViewModel.previous()
                override fun seekToMs(ms: Long) = this@DesktopViewModel.seekToMs(ms)
                override fun setVolume(fraction: Float) = this@DesktopViewModel.setVolume(fraction)
                override fun setMuted(muted: Boolean) {
                    engine.setVolume(if (muted) 0f else settings.desktopVolume.value.coerceAtLeast(0.25f))
                }
                override fun setRepeatMode(mode: Int) = settings.setRepeatMode(mode)
                override fun setShuffle(enabled: Boolean) {
                    if (settings.shuffleEnabled.value != enabled) toggleShuffle()
                }
                override fun setAutoplay(enabled: Boolean) = settings.setAutoplay(enabled)
                override fun playQueue(
                    songs: List<Song>,
                    startIndex: Int,
                    startPositionMs: Long,
                    autoPlay: Boolean,
                ) = this@DesktopViewModel.playQueue(
                    songs = songs,
                    startIndex = startIndex,
                    startPositionMs = startPositionMs,
                    autoPlay = autoPlay,
                )
                override fun jumpToIndex(index: Int, id: String?) {
                    val list = _queue.value
                    val target = when {
                        id != null -> list.indexOfFirst { it.videoId == id }.takeIf { it >= 0 } ?: index
                        else -> index
                    }
                    if (target in list.indices) jumpToQueueIndex(target)
                }
                override fun onPeerFavorite(videoId: String, liked: Boolean) {
                    if (isLiked(videoId) != liked) toggleLike(videoId)
                }
            },
            scope = scope,
            appVersion = DesktopAppInfo.versionName(),
        )
    }
    private val discordWorkerJob: Job? = if (discordPresence != null) {
        scope.launch(ioDispatcher) {
            for (action in discordActions) {
                runCatching { action() }
            }
        }
    } else {
        null
    }

    init {
        engine.setVolume(settings.desktopVolume.value)
        engine.setSpeed(settings.playbackSpeed.value)
        engine.setEqualizer(settings.equalizerEnabled.value, settings.equalizerBands.value)
        engine.applySoundEffects(
            style = settings.soundStyle.value,
            pitchSemitones = settings.soundPitchSemitones.value,
            octave = settings.soundOctave.value,
            room = settings.soundRoom.value,
            speed = settings.playbackSpeed.value,
        )
        val initialAudioLab = settings.audioLabState.value
        if (initialAudioLab.shapesSound || !initialAudioLab.playback.isNormal || initialAudioLab.volume.enabled) {
            engine.applyAudioLab(initialAudioLab)
        }
        if (authStore?.isHydrated == true) {
            authStore.applyToInnertube()
        }
        if (likesStore?.isHydrated == true) {
            likesStore.seedToLikeState(onlyPending = false)
        }
        recomputeLibraryState()
        recomputeLibraryPlaylists()

        if (localPlaylistStore != null) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                localPlaylistStore.playlists.collect {
                    recomputeLibraryState()
                    recomputeLibraryPlaylists()
                }
            }
        }

        if (autoLoadHome) {
            loadHome()
        }

        val runSecondaryStartup: () -> Unit = {
            val bridge = activeMediaKeysBridge ?: mediaKeysBridgeFactory?.invoke()?.also {
                if (!closed.get()) {
                    activeMediaKeysBridge = it
                } else {
                    runCatching { it.close() }
                }
            }
            bridge?.start(
                MediaTransportCallbacks(
                    onPlay = { engine.setPlaying(true) },
                    onPause = { engine.setPlaying(false) },
                    onPlayPause = ::togglePlayPause,
                    onNext = ::next,
                    onPrevious = ::previous,
                    onStop = { engine.setPlaying(false) },
                    onSeekOffsetUs = { offsetUs ->
                        seekToMs(engine.state.value.positionMs + offsetUs / 1_000L)
                    },
                ),
            )
            if (settings.downloadLikedSongs.value && likesStore != null && downloadsManager != null) {
                val initialLiked = likesStore.likedSongs.value
                if (initialLiked.isNotEmpty()) {
                    scope.launch {
                        downloadsManager.syncLikedSongs(initialLiked)
                    }
                }
            }
            if (autoLoadHome) {
                if (authStore?.signedIn?.value == true) {
                    refreshAccount()
                    loadLibraryPlaylists()
                }
                if (settings.localFolders.value.isNotEmpty()) {
                    scanLocalLibrary()
                }
            }
            if (checkUpdatesOnStartup) {
                checkForUpdates(userInitiated = false)
            }
            if (enableConnectDiscovery) {
                connectManager?.start(enableDiscovery = true)
            }
        }
        if (deferredStartupDelayMs > 0L) {
            scope.launch(ioDispatcher) {
                delay(deferredStartupDelayMs)
                if (!closed.get()) {
                    runSecondaryStartup()
                }
            }
        } else {
            runSecondaryStartup()
        }

        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            combine(settings.equalizerEnabled, settings.equalizerBands) { enabled, bands ->
                enabled to bands
            }
                .drop(1)
                .collect { (enabled, bands) ->
                    engine.setEqualizer(enabled, bands)
                }
        }

        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            combine(
                settings.soundStyle,
                settings.soundPitchSemitones,
                settings.soundOctave,
                settings.soundRoom,
                settings.playbackSpeed,
            ) { style, pitch, octave, room, speed ->
                SoundEffectTuple(style, pitch, octave, room, speed)
            }
                .drop(1)
                .collect { eff ->
                    engine.applySoundEffects(
                        style = eff.style,
                        pitchSemitones = eff.pitchSemitones,
                        octave = eff.octave,
                        room = eff.room,
                        speed = eff.speed,
                    )
                }
        }

        scope.launch {
            signedIn.collect { isSignedIn ->
                if (isSignedIn) {
                    flushPendingLikes()
                }
            }
        }

        scope.launch {
            _currentSong.collect { song ->
                publishMediaKeysMetadata(song, engine.state.value)
                publishDiscordPresence(song, engine.state.value)
            }
        }

        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            settings.discordRpcEnabled.drop(1).collect { enabled ->
                if (!enabled) {
                    lastDiscordSongId = null
                    lastDiscordPlaying = null
                    lastDiscordDurationMs = -1L
                    discordPresence?.let { bridge ->
                        discordActions.trySend { bridge.clearPresence() }
                    }
                } else {
                    forceDiscordSync = true
                    publishDiscordPresence(_currentSong.value, engine.state.value)
                }
            }
        }

        scope.launch {
            listenTogetherClient.playback.collect { pb ->
                applyRemotePartyPlayback(pb)
            }
        }

        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            engine.trackEnded.collect { endedGeneration ->
                if (endedGeneration == loadGeneration.get()) {
                    handleTrackEnded()
                }
            }
        }

        scope.launch {
            playbackTracker.registeredPlays.drop(1).collect {
                homeStale = true
                if (signedIn.value && _homeState.value is UiState.Success) {
                    refreshHomeRecents()
                }
            }
        }

        connectManager?.let { mgr ->
            scope.launch {
                kotlinx.coroutines.flow.combine(
                    mgr.peers,
                    mgr.dismissedHandoffs,
                    engine.state,
                    _currentSong,
                ) { peers, dismissed, snap, localSong ->
                    val now = System.currentTimeMillis()
                    val snapshots = peers.map { p ->
                        val st = p.state
                        val dur = (st?.durationMs?.takeIf { it > 0L } ?: st?.track?.durationMs ?: 0L)
                        val interp = if (st != null && st.playing && !st.buffering && p.stateAtMs > 0L) {
                            (st.positionMs + (now - p.stateAtMs).coerceAtLeast(0L)).let {
                                if (dur > 0L) it.coerceAtMost(dur) else it
                            }
                        } else {
                            st?.positionMs ?: 0L
                        }
                        ConnectPeerSnapshot(
                            id = p.id,
                            name = p.name,
                            platform = p.platform,
                            form = p.form,
                            state = st,
                            queue = p.queue,
                            interpolatedPositionMs = interp,
                        )
                    }
                    selectConnectHandoffCandidate(
                        peers = snapshots,
                        localIsPlaying = snap.isPlaying,
                        localCurrentTrackId = localSong?.videoId,
                        localPositionMs = snap.positionMs,
                        dismissedKeys = dismissed,
                    )
                }.collect { _connectHandoff.value = it }
            }
        }

        scope.launch {
            engine.state.collect { snap ->
                val err = snap.error
                if (err != null && err != lastSeenEngineError) {
                    lastSeenEngineError = err
                    _errorBanner.value = err
                } else if (err == null) {
                    lastSeenEngineError = null
                }
                _mpvMissing.value = snap.mpvMissing
                playbackPosition.report(snap.positionMs, isPlaying = snap.isPlaying)
                updateAudioEnergy(isPlaying = snap.isPlaying && !snap.isLoading)
                updateListeningStats(isPlaying = snap.isPlaying)
                val playingSong = _currentSong.value
                if (playingSong != null && snap.isPlaying && !snap.isLoading) {
                    playbackTracker.onPlaying(playingSong.videoId)
                    playbackTracker.onProgress(playingSong.videoId, (snap.positionMs / 1_000L).coerceAtLeast(0L))
                }
                publishMediaKeysMetadata(playingSong, snap)
                publishDiscordPresence(playingSong, snap)
                activeMediaKeysBridge?.updatePosition(snap.positionMs.coerceAtLeast(0L) * 1_000L)
            }
        }
    }

    /**
     * Completes post-hydration startup work (account refresh, library playlists, local scan,
     * liked-song download sync, and update check) once deferred disk stores are ready.
     */
    fun runPostFrameAccountRefreshAndScan(checkUpdates: Boolean = true) {
        if (closed.get()) return
        if (settings.downloadLikedSongs.value && likesStore != null && downloadsManager != null) {
            val initialLiked = likesStore.likedSongs.value
            if (initialLiked.isNotEmpty()) {
                scope.launch {
                    downloadsManager.syncLikedSongs(initialLiked)
                }
            }
        }
        if (authStore?.signedIn?.value == true) {
            refreshAccount()
            loadLibraryPlaylists()
        }
        recomputeLibraryState()
        recomputeLibraryPlaylists()
        if (settings.localFolders.value.isNotEmpty()) {
            scanLocalLibrary()
        }
        if (checkUpdates) {
            checkForUpdates(userInitiated = false)
        }
    }

    // ── Navigation & Dialog Controls ─────────────────────────────────────────

    fun selectTab(tab: DesktopTab) {
        _activeTab.value = tab
        when (tab) {
            DesktopTab.HOME -> onHomeShown()
            DesktopTab.EXPLORE -> if (!exploreAttempted) loadExplore()
            DesktopTab.SEARCH -> if (!exploreAttempted) loadExplore()
            DesktopTab.MIXES -> if (signedIn.value && !mixesAttempted) loadMixes()
            DesktopTab.LIBRARY -> if (signedIn.value && !libraryAttempted) {
                loadLibrary()
                loadLibraryPlaylists()
            }
            DesktopTab.LOCAL -> if (!localAttempted) scanLocalLibrary()
            DesktopTab.SOURCES -> {
                if (!webdavAttempted && DesktopWebDavClient.isConfigured(settings.webdavUrl.value)) {
                    refreshWebDavSources()
                }
                if (!smbAttempted && settings.smbHost.value.isNotBlank() && settings.smbShare.value.isNotBlank()) {
                    refreshSmbSources()
                }
            }
            DesktopTab.HOME,
            DesktopTab.REPLAY,
            DesktopTab.DOWNLOADS,
            DesktopTab.SEARCH,
            DesktopTab.SETTINGS,
            -> Unit
        }
    }

    fun expandPlayer() {
        if (_currentSong.value != null) {
            _playerExpanded.value = true
        }
    }

    fun collapsePlayer() {
        _playerExpanded.value = false
    }

    fun openSignIn() {
        _signInOpen.value = true
    }

    fun closeSignIn() {
        _signInOpen.value = false
    }

    fun openAppearance() {
        _appearanceOpen.value = true
    }

    fun closeAppearance() {
        _appearanceOpen.value = false
    }

    fun openListenTogether() {
        _listenTogetherDialogOpen.value = true
    }

    fun closeListenTogether() {
        _listenTogetherDialogOpen.value = false
    }

    fun dismissUpdateBanner() {
        _updateBannerDismissed.value = true
    }

    fun checkForUpdates(userInitiated: Boolean = true) {
        updateCheckJob?.cancel()
        _checkingForUpdates.value = true
        updateCheckJob = scope.launch {
            try {
                val update = runCatching { checkUpdate() }.getOrNull()
                if (update != null) {
                    _availableUpdate.value = update
                    _updateBannerDismissed.value = false
                } else if (userInitiated) {
                    showMessage("You're up to date (v${DesktopAppInfo.versionName()})")
                }
            } finally {
                _checkingForUpdates.value = false
            }
        }
    }

    fun setDiscordRpcEnabled(enabled: Boolean) {
        settings.setDiscordRpcEnabled(enabled)
    }

    fun showMessage(message: String) {
        if (message.isNotBlank()) {
            _snackbarMessages.tryEmit(message)
        }
    }

    fun dismissError() {
        _errorBanner.value = null
    }

    // ── Auth & Account ───────────────────────────────────────────────────────

    fun completeSignIn(
        rawCookie: String,
        pageId: String? = null,
        dataSyncId: String? = null,
        authUser: String? = null,
    ) {
        val normalized = normalizeCookieHeader(rawCookie)
        if (!hasRequiredYoutubeAuthCookies(normalized)) {
            showMessage("Cookie must include a valid SAPISID or __Secure-3PAPISID value")
            return
        }

        Innertube.cookie = normalized
        Innertube.selectChannel(
            pageId = pageId,
            dataSyncId = dataSyncId,
            authUser = authUser,
        )
        runCatching { InnerTubeXResolver.onSessionChanged() }
        _signInOpen.value = false

        scope.launch {
            kotlinx.coroutines.withTimeoutOrNull(3_000L) {
                runCatching { ensureSessionScope() }
            }
            val fetchedAccount = fetchAccount().getOrNull()
            val accountId = pageId?.trim()?.takeIf { it.isNotEmpty() }
                ?: fetchedAccount?.email?.trim()?.takeIf { it.isNotEmpty() }
                ?: "ytm-${normalized.hashCode().toUInt()}"
            val session = DesktopAccountSession(
                accountId = accountId,
                name = fetchedAccount?.name?.takeIf { it.isNotBlank() } ?: "YouTube Music",
                email = fetchedAccount?.email?.takeIf { it.isNotBlank() },
                cookie = normalized,
                pageId = pageId,
                dataSyncId = dataSyncId,
                authUser = authUser,
            )
            authStore?.saveAndActivate(session)
            authStore?.applyToInnertube()
            _account.value = fetchedAccount ?: Account(
                name = session.name,
                email = session.email.orEmpty(),
                thumbnailUrl = null,
            )
            showMessage("Signed in as ${session.name}")
            reloadAccountFeeds()
            flushPendingLikes()
        }
    }

    fun switchAccount(accountId: String) {
        val store = authStore ?: return
        if (!store.switchAccount(accountId)) return
        store.applyToInnertube()
        runCatching { InnerTubeXResolver.onSessionChanged() }
        likesStore?.clearSyncedOnAccountChange()
        _account.value = null
        reloadAccountFeeds()
        retryPendingLikesSync()
    }

    fun signOut() {
        authStore?.signOut()
        authStore?.applyToInnertube()
        runCatching { InnerTubeXResolver.onSessionChanged() }
        likesStore?.clearSyncedOnAccountChange()
        _account.value = null
        mixesAttempted = false
        libraryAttempted = false
        _mixesState.value = UiState.Loading
        _remoteLibraryState.value = UiState.Loading
        _remoteLibraryPlaylists.value = emptyList()
        recomputeLibraryState()
        recomputeLibraryPlaylists()
        loadHome()
    }

    fun reloadAccountFeeds() {
        loadHome()
        if (signedIn.value) {
            refreshAccount()
            loadMixes()
            loadLibrary()
            loadLibraryPlaylists()
        }
    }

    private fun refreshAccount() {
        scope.launch {
            fetchAccount().onSuccess { acc ->
                _account.value = acc
            }
        }
    }

    // ── Home Loading ─────────────────────────────────────────────────────────

    fun onHomeShown() {
        if (homeStale || (lastHomeSyncMs > 0L && clockMs() - lastHomeSyncMs >= HOME_AUTO_SYNC_INTERVAL_MS)) {
            if (_homeState.value is UiState.Success) {
                if (homeStale && clockMs() - lastHomeSyncMs < HOME_AUTO_SYNC_INTERVAL_MS) {
                    homeStale = false
                    refreshHomeRecents()
                } else {
                    homeStale = false
                    refreshHome()
                }
            } else if (_homeState.value is UiState.Error) {
                loadHome()
            }
        }
    }

    fun onWindowForegrounded() {
        if (topPicksSlotShown != null && topPicksSlotShown != topPicksSlot()) {
            loadTopPicks(rebuild = false)
        }
        onHomeShown()
    }

    private fun refreshHomeRecents() {
        if (!signedIn.value) return
        scope.launch {
            fetchHomeRecents().onSuccess { shelf ->
                if (shelf != null) {
                    prependHomeShelf(shelf)
                }
            }
        }
    }

    private fun prependHomeShelf(shelf: HomeShelf) {
        _homeState.update { current ->
            val existing = (current as? UiState.Success)?.data.orEmpty()
            val key = shelf.title.lowercase(Locale.ROOT)
            UiState.Success(listOf(shelf) + existing.filterNot { it.title.lowercase(Locale.ROOT) == key })
        }
    }

    private fun desktopLocalTaste(): TopPicks.LocalTaste {
        val snap = listeningStats?.snapshot?.value ?: return TopPicks.LocalTaste()
        return TopPicks.LocalTaste(
            artists = snap.topArtists.take(10).map { ArtistRef(name = it.name, browseId = it.id) },
            songs = snap.topTracks.take(5).map { it.toSong() },
            genres = emptyList(),
        )
    }

    private fun topPicksSlot(now: LocalDateTime = LocalDateTime.now()): String =
        "${now.toLocalDate()}T%02d".format(now.hour)

    private fun loadTopPicks(rebuild: Boolean) {
        topPicksJob?.cancel()
        val cacheFile = topPicksCacheFile ?: DesktopPaths.current().cacheDir.resolve("top_picks.json")
        val identity = activeSession.value?.accountId ?: account.value?.email
        val slot = topPicksSlot()
        topPicksJob = scope.launch {
            val stored = withContext(ioDispatcher) {
                runCatching {
                    if (Files.isRegularFile(cacheFile)) Files.readString(cacheFile) else null
                }.getOrNull()?.let(TopPicks::decode)
            }?.takeIf { it.listener == identity && it.picks.isNotEmpty() }
            stored?.let { AppleArtistPhotos.seed(it.photos) }
            if (stored != null) {
                _topPicks.value = stored.picks
                topPicksSlotShown = stored.day
            } else if (!rebuild) {
                _topPicks.value = null
            }
            if (!rebuild && stored?.day == slot) {
                _topPicksLoading.value = false
                return@launch
            }
            _topPicksLoading.value = _topPicks.value == null
            val shelvesSnapshot = (_homeState.value as? UiState.Success)?.data.orEmpty()
            val built = runCatching { buildTopPicksFn(shelvesSnapshot, desktopLocalTaste()) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
            _topPicksLoading.value = false
            if (built == null) {
                if (_topPicks.value == null) _topPicks.value = emptyList()
                return@launch
            }
            _topPicks.value = built
            topPicksSlotShown = slot
            withContext(ioDispatcher) {
                runCatching {
                    Files.createDirectories(cacheFile.parent)
                    Files.writeString(
                        cacheFile,
                        TopPicks.encode(TopPicks.Stored(identity, slot, built, AppleArtistPhotos.snapshot())),
                    )
                }
            }
        }
    }

    fun openTopPick(pick: TopPick, title: String) {
        val browseId = pick.browseId
        if (browseId != null && pick.watch == null) {
            openBrowse(
                browseId = browseId,
                title = pick.title.ifBlank { title },
                subtitle = pick.subtitle,
                thumbnailUrl = pick.images.firstOrNull(),
                type = inferBrowseType(browseId),
            )
            return
        }
        scope.launch {
            val songs = TopPicks.queue(pick).getOrNull().orEmpty()
            if (songs.isNotEmpty()) {
                playQueue(songs, 0)
            } else if (browseId != null) {
                openBrowse(
                    browseId = browseId,
                    title = pick.title.ifBlank { title },
                    subtitle = pick.subtitle,
                    thumbnailUrl = pick.images.firstOrNull(),
                    type = inferBrowseType(browseId),
                )
            } else {
                showMessage("Couldn't open \"$title\"")
            }
        }
    }

    fun playMood(mood: TopPickMood, title: String) {
        scope.launch {
            val songs = TopPicks.queue(TopPicks.moodStation(mood)).getOrNull().orEmpty()
            if (songs.isNotEmpty()) {
                playQueue(songs, 0)
            } else {
                showMessage("No tracks found for $title")
            }
        }
    }

    fun loadHome() {
        homeLoadJob?.cancel()
        homeContinuation = null
        homeStale = false
        _homeState.value = UiState.Loading
        _homeRecentlyPlayedLoading.value = signedIn.value
        homeLoadJob = scope.launch {
            val recentsDeferred = if (signedIn.value) async { runCatching { fetchHomeRecents().getOrNull() }.getOrNull() } else null
            val result = fetchHome()
            _homeState.value = result.fold(
                onSuccess = { feed ->
                    homeContinuation = feed.continuation
                    lastHomeSyncMs = clockMs()
                    if (feed.shelves.isEmpty()) {
                        UiState.Error("No recommendations available")
                    } else {
                        UiState.Success(feed.shelves)
                    }
                },
                onFailure = { err ->
                    UiState.Error(err.message ?: "Failed to load Home feed")
                },
            )
            loadTopPicks(rebuild = false)
            if (recentsDeferred != null) {
                val recentShelf = recentsDeferred.await()
                _homeRecentlyPlayedLoading.value = false
                if (recentShelf != null) {
                    prependHomeShelf(recentShelf)
                }
            }
            if (_homeState.value is UiState.Success) {
                for (browseId in YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS) {
                    launch {
                        fetchHomeSupplement(browseId).onSuccess { shelves ->
                            if (shelves.isEmpty()) return@onSuccess
                            _homeState.update { current ->
                                val existing = (current as? UiState.Success)?.data ?: return@update current
                                val fresh = shelves.withoutRepeatsOf(existing)
                                if (fresh.isEmpty()) current else UiState.Success(existing + fresh)
                            }
                        }
                    }
                }
            }
        }
    }

    fun refreshHome() {
        if (_homeRefreshing.value) return
        _homeRefreshing.value = true
        homeStale = false
        scope.launch {
            try {
                val recentsDeferred = if (signedIn.value) async { runCatching { fetchHomeRecents().getOrNull() }.getOrNull() } else null
                fetchHome().fold(
                    onSuccess = { feed ->
                        homeContinuation = feed.continuation
                        lastHomeSyncMs = clockMs()
                        if (feed.shelves.isNotEmpty()) {
                            _homeState.value = UiState.Success(feed.shelves)
                        }
                    },
                    onFailure = { err ->
                        if (_homeState.value !is UiState.Success) {
                            _homeState.value = UiState.Error(err.message ?: "Failed to refresh Home")
                        } else {
                            showMessage(err.message ?: "Refresh failed")
                        }
                    },
                )
                if (recentsDeferred != null) {
                    recentsDeferred.await()?.let(::prependHomeShelf)
                }
                if (topPicksJob?.isActive != true) {
                    loadTopPicks(rebuild = true)
                }
            } finally {
                _homeRefreshing.value = false
            }
        }
    }

    fun loadMoreHome() {
        val token = homeContinuation ?: return
        if (_homeLoadingMore.value) return
        _homeLoadingMore.value = true
        scope.launch {
            try {
                fetchMoreHome(token).onSuccess { nextFeed ->
                    homeContinuation = nextFeed.continuation
                    val existing = (_homeState.value as? UiState.Success)?.data.orEmpty()
                    val fresh = nextFeed.shelves.withoutRepeatsOf(existing)
                    if (fresh.isNotEmpty()) {
                        _homeState.value = UiState.Success(existing + fresh)
                    }
                }
            } finally {
                _homeLoadingMore.value = false
            }
        }
    }

    // ── Explore ──────────────────────────────────────────────────────────────

    fun loadExplore() {
        exploreAttempted = true
        exploreLoadJob?.cancel()
        exploreArtworkJob?.cancel()
        _exploreState.value = UiState.Loading
        exploreLoadJob = scope.launch {
            val result = fetchExplore()
            _exploreState.value = result.fold(
                onSuccess = { sections ->
                    if (sections.isEmpty()) UiState.Error("No moods or genres available")
                    else UiState.Success(sections)
                },
                onFailure = { err ->
                    UiState.Error(err.message ?: "Failed to load Explore")
                },
            )
            result.getOrNull()?.takeIf { it.isNotEmpty() }?.let { sections ->
                backfillExploreArtwork(sections)
            }
        }
    }

    fun refreshExplore() {
        if (_exploreRefreshing.value) return
        _exploreRefreshing.value = true
        exploreArtworkJob?.cancel()
        scope.launch {
            try {
                fetchExplore().fold(
                    onSuccess = { sections ->
                        if (sections.isNotEmpty()) {
                            _exploreState.value = UiState.Success(sections)
                            backfillExploreArtwork(sections)
                        }
                    },
                    onFailure = { err ->
                        if (_exploreState.value !is UiState.Success) {
                            _exploreState.value = UiState.Error(err.message ?: "Failed to refresh Explore")
                        } else {
                            showMessage(err.message ?: "Explore refresh failed")
                        }
                    },
                )
            } finally {
                _exploreRefreshing.value = false
            }
        }
    }

    private fun backfillExploreArtwork(sections: List<MoodGenreSection>) {
        val pendingTargets = sections
            .asSequence()
            .flatMap { it.items.asSequence() }
            .filter { it.thumbnailUrl == null && it.browseId.isNotBlank() }
            .distinctBy { it.browseId to it.params }
            .toList()
        if (pendingTargets.isEmpty()) return

        exploreArtworkJob?.cancel()
        exploreArtworkJob = scope.launch {
            val semaphore = Semaphore(EXPLORE_ARTWORK_CONCURRENCY)
            coroutineScope {
                for (genre in pendingTargets) {
                    launch {
                        val artUrl = semaphore.withPermit {
                            runCatching {
                                fetchMoodGenreArtwork(genre.browseId, genre.params).getOrNull()
                            }.getOrNull()?.takeIf { it.isNotBlank() }
                        } ?: return@launch

                        _exploreState.update { current ->
                            val success = current as? UiState.Success ?: return@update current
                            var changed = false
                            val updatedSections = success.data.map { section ->
                                val updatedItems = section.items.map { item ->
                                    if (item.browseId == genre.browseId &&
                                        item.params == genre.params &&
                                        item.thumbnailUrl == null
                                    ) {
                                        changed = true
                                        item.copy(thumbnailUrl = artUrl)
                                    } else {
                                        item
                                    }
                                }
                                if (updatedItems != section.items) section.copy(items = updatedItems) else section
                            }
                            if (changed) UiState.Success(updatedSections) else current
                        }
                    }
                }
            }
        }
    }

    // ── Mixes ────────────────────────────────────────────────────────────────

    fun loadMixes() {
        if (!signedIn.value) return
        mixesAttempted = true
        mixesLoadJob?.cancel()
        _mixesState.value = UiState.Loading
        mixesLoadJob = scope.launch {
            _mixesState.value = fetchMixes().fold(
                onSuccess = { mixes -> UiState.Success(mixes) },
                onFailure = { err -> UiState.Error(err.message ?: "Failed to load Mixes") },
            )
        }
    }

    fun refreshMixes() {
        if (!signedIn.value || _mixesRefreshing.value) return
        _mixesRefreshing.value = true
        scope.launch {
            try {
                fetchMixes().fold(
                    onSuccess = { mixes -> _mixesState.value = UiState.Success(mixes) },
                    onFailure = { err ->
                        if (_mixesState.value !is UiState.Success) {
                            _mixesState.value = UiState.Error(err.message ?: "Failed to refresh Mixes")
                        } else {
                            showMessage(err.message ?: "Mixes refresh failed")
                        }
                    },
                )
            } finally {
                _mixesRefreshing.value = false
            }
        }
    }

    // ── Library ──────────────────────────────────────────────────────────────

    fun loadLibrary() {
        if (!signedIn.value) {
            recomputeLibraryState()
            return
        }
        libraryAttempted = true
        libraryLoadJob?.cancel()
        _remoteLibraryState.value = UiState.Loading
        recomputeLibraryState()
        libraryLoadJob = scope.launch {
            val result = fetchLibrary()
            result.onSuccess { page -> seedLikedSongsFromRemote(page.likedSongs) }
            _remoteLibraryState.value = result.fold(
                onSuccess = { page -> UiState.Success(page) },
                onFailure = { err -> UiState.Error(err.message ?: "Failed to load Library") },
            )
            recomputeLibraryState()
        }
    }

    fun refreshLibrary() {
        if (!signedIn.value || _libraryRefreshing.value) {
            recomputeLibraryState()
            recomputeLibraryPlaylists()
            return
        }
        _libraryRefreshing.value = true
        scope.launch {
            try {
                loadLibraryPlaylists()
                fetchLibrary().fold(
                    onSuccess = { page ->
                        seedLikedSongsFromRemote(page.likedSongs)
                        _remoteLibraryState.value = UiState.Success(page)
                        recomputeLibraryState()
                    },
                    onFailure = { err ->
                        if (_remoteLibraryState.value !is UiState.Success) {
                            _remoteLibraryState.value = UiState.Error(err.message ?: "Failed to refresh Library")
                            recomputeLibraryState()
                        } else {
                            showMessage(err.message ?: "Library refresh failed")
                        }
                    },
                )
            } finally {
                _libraryRefreshing.value = false
            }
        }
    }

    fun loadLibraryPlaylists() {
        if (!signedIn.value) {
            recomputeLibraryPlaylists()
            return
        }
        scope.launch {
            fetchLibraryPlaylists().onSuccess { items ->
                _remoteLibraryPlaylists.value = items
                recomputeLibraryPlaylists()
            }
        }
    }

    private fun recomputeLibraryState() {
        val localItems = localPlaylists.value.map(DesktopLocalPlaylist::toShelfItem)
        val remote = _remoteLibraryState.value
        _libraryState.value = when {
            !signedIn.value -> {
                if (localItems.isEmpty()) {
                    UiState.Loading
                } else {
                    UiState.Success(
                        LibraryPage(
                            likedSongs = emptyList(),
                            librarySongs = emptyList(),
                            shelves = listOf(HomeShelf(title = YtMusicRepository.PLAYLISTS_SHELF, items = localItems)),
                        ),
                    )
                }
            }
            remote is UiState.Success -> {
                if (localItems.isEmpty()) {
                    remote
                } else {
                    val existingShelves = remote.data.shelves
                    val hasPlaylistsShelf = existingShelves.any { it.title == YtMusicRepository.PLAYLISTS_SHELF }
                    val mergedShelves = if (hasPlaylistsShelf) {
                        existingShelves.map { shelf ->
                            if (shelf.title == YtMusicRepository.PLAYLISTS_SHELF) {
                                shelf.copy(items = (localItems + shelf.items).distinctBy { it.browseId ?: it.title })
                            } else {
                                shelf
                            }
                        }
                    } else {
                        listOf(HomeShelf(title = YtMusicRepository.PLAYLISTS_SHELF, items = localItems)) + existingShelves
                    }
                    UiState.Success(remote.data.copy(shelves = mergedShelves))
                }
            }
            else -> remote
        }
    }

    private fun recomputeLibraryPlaylists() {
        val localItems = localPlaylists.value.map(DesktopLocalPlaylist::toShelfItem)
        _libraryPlaylists.value = (localItems + _remoteLibraryPlaylists.value).distinctBy { it.browseId ?: it.title }
    }

    /**
     * Imports a playlist either to YouTube Music (when signed in and creation succeeds)
     * or to [localPlaylistStore] as a persistent local playlist fallback.
     */
    suspend fun createImportedPlaylist(
        title: String,
        privacy: PlaylistPrivacy,
        songs: List<Song>,
    ): Result<ImportedPlaylistResult> {
        val cleanTitle = title.trim().ifBlank { "Imported Playlist" }
        val uniqueSongs = songs.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }
        if (uniqueSongs.isEmpty()) {
            return Result.failure(IllegalArgumentException("No matched tracks to save"))
        }
        if (signedIn.value) {
            val remoteResult = createRemotePlaylist(cleanTitle, privacy, uniqueSongs.map { it.videoId })
            if (remoteResult.isSuccess) {
                val rawId = remoteResult.getOrThrow().removePrefix("VL")
                val browseId = "VL$rawId"
                val createdItem = ShelfItem(
                    title = cleanTitle,
                    subtitle = if (uniqueSongs.size == 1) "1 song" else "${uniqueSongs.size} songs",
                    thumbnailUrl = uniqueSongs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                    videoId = null,
                    browseId = browseId,
                )
                _remoteLibraryPlaylists.update { list ->
                    listOf(createdItem) + list.filterNot { it.browseId == browseId }
                }
                val currentRemote = _remoteLibraryState.value
                if (currentRemote is UiState.Success) {
                    val shelves = currentRemote.data.shelves
                    val updatedShelves = if (shelves.any { it.title == YtMusicRepository.PLAYLISTS_SHELF }) {
                        shelves.map { shelf ->
                            if (shelf.title == YtMusicRepository.PLAYLISTS_SHELF) {
                                shelf.copy(items = listOf(createdItem) + shelf.items.filterNot { it.browseId == browseId })
                            } else {
                                shelf
                            }
                        }
                    } else {
                        listOf(HomeShelf(title = YtMusicRepository.PLAYLISTS_SHELF, items = listOf(createdItem))) + shelves
                    }
                    _remoteLibraryState.value = UiState.Success(currentRemote.data.copy(shelves = updatedShelves))
                }
                recomputeLibraryState()
                recomputeLibraryPlaylists()
                loadLibrary()
                loadLibraryPlaylists()
                return Result.success(
                    ImportedPlaylistResult(
                        playlistId = rawId,
                        title = cleanTitle,
                        isLocal = false,
                        addedCount = uniqueSongs.size,
                    ),
                )
            }
        }
        val store = localPlaylistStore
            ?: return Result.failure(IllegalStateException("Local playlist store is unavailable"))
        val saved = store.savePlaylist(cleanTitle, uniqueSongs)
        recomputeLibraryState()
        recomputeLibraryPlaylists()
        return Result.success(
            ImportedPlaylistResult(
                playlistId = saved.browseId,
                title = saved.title,
                isLocal = true,
                addedCount = saved.songs.size,
            ),
        )
    }

    /**
     * Appends newly matched tracks to an existing imported playlist (local or YouTube Music),
     * returning the number of tracks added.
     */
    suspend fun appendSongsToImportedPlaylist(
        playlistId: String,
        songs: List<Song>,
    ): Result<Int> {
        val uniqueSongs = songs.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }
        if (uniqueSongs.isEmpty()) return Result.success(0)

        if (DesktopLocalPlaylist.isLocalBrowseId(playlistId) || localPlaylistStore?.getPlaylist(playlistId) != null) {
            val store = localPlaylistStore
                ?: return Result.failure(IllegalStateException("Local playlist store is unavailable"))
            val beforeCount = store.getPlaylist(playlistId)?.songs?.size ?: 0
            val updated = store.appendSongs(playlistId, uniqueSongs)
                ?: return Result.failure(IllegalStateException("Local playlist not found"))
            syncLocalDetailPage(updated)
            recomputeLibraryState()
            recomputeLibraryPlaylists()
            return Result.success((updated.songs.size - beforeCount).coerceAtLeast(0))
        }

        val cleanId = playlistId.removePrefix("VL")
        val remoteResult = addToRemotePlaylist(cleanId, uniqueSongs.map { it.videoId })
        if (remoteResult.isFailure) {
            return Result.failure(remoteResult.exceptionOrNull() ?: IllegalStateException("Failed to add tracks"))
        }
        val browseId = "VL$cleanId"
        _detailStack.update { stack ->
            stack.map { page ->
                if (page.browseId == browseId && page.songs is UiState.Success) {
                    val existing = page.songs.data
                    val seen = existing.mapTo(HashSet()) { it.videoId }
                    val added = uniqueSongs.filter { seen.add(it.videoId) }
                    page.copy(songs = UiState.Success(existing + added))
                } else {
                    page
                }
            }
        }
        loadLibrary()
        loadLibraryPlaylists()
        return Result.success(uniqueSongs.size)
    }

    fun renameLocalPlaylist(browseId: String, newTitle: String) {
        val store = localPlaylistStore ?: return
        val updated = store.renamePlaylist(browseId, newTitle)
        if (updated != null) {
            syncLocalDetailPage(updated)
            recomputeLibraryState()
            recomputeLibraryPlaylists()
            showMessage("Renamed playlist to \"${updated.title}\"")
        }
    }

    fun removeSongFromLocalPlaylist(browseId: String, song: Song) {
        val store = localPlaylistStore ?: return
        val updated = store.removeSong(browseId, song)
        if (updated != null) {
            syncLocalDetailPage(updated)
            recomputeLibraryState()
            recomputeLibraryPlaylists()
            showMessage("Removed \"${song.title}\" from playlist")
        }
    }

    fun deleteLocalPlaylist(browseId: String) {
        val store = localPlaylistStore ?: return
        if (store.deletePlaylist(browseId)) {
            _detailStack.update { stack ->
                stack.filterNot {
                    it.browseId == browseId || it.browseId == "${DesktopLocalPlaylist.BROWSE_ID_PREFIX}$browseId"
                }
            }
            recomputeLibraryState()
            recomputeLibraryPlaylists()
            showMessage("Deleted local playlist")
        }
    }

    private fun localPlaylistSubtitle(trackCount: Int): String =
        if (trackCount == 1) "1 track · Local playlist" else "$trackCount tracks · Local playlist"

    private fun syncLocalDetailPage(playlist: DesktopLocalPlaylist) {
        _detailStack.update { stack ->
            stack.map { page ->
                if (page.browseId == playlist.browseId) {
                    page.copy(
                        title = playlist.title,
                        subtitle = localPlaylistSubtitle(playlist.songs.size),
                        thumbnailUrl = playlist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                        songs = UiState.Success(playlist.songs),
                        type = BrowseType.PLAYLIST,
                    )
                } else {
                    page
                }
            }
        }
    }

    // ── Local Library ────────────────────────────────────────────────────────

    fun addLocalFolder(path: String) {
        if (settings.addLocalFolder(path)) {
            scanLocalLibrary()
        } else {
            showMessage("Folder already added or invalid")
        }
    }

    fun removeLocalFolder(path: String) {
        settings.removeLocalFolder(path)
        scanLocalLibrary()
    }

    fun scanLocalLibrary() {
        localAttempted = true
        localScanJob?.cancel()
        val folders = settings.localFolders.value.map { Path.of(it) }
        if (folders.isEmpty()) {
            _localSongs.value = emptyList()
            _localScanning.value = false
            return
        }
        _localScanning.value = true
        localScanJob = scope.launch {
            try {
                val scanned = withContext(ioDispatcher) {
                    scanLocalAudio(folders)
                }
                _localSongs.value = scanned
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                showMessage(t.message ?: "Local folder scan failed")
            } finally {
                _localScanning.value = false
            }
        }
    }

    // ── Network Sources (WebDAV & SMB) ───────────────────────────────────────

    fun saveWebDavConfig(url: String, username: String, password: String) {
        settings.setWebdavUrl(url)
        settings.setWebdavUsername(username)
        settings.setWebdavPassword(password)
        _webdavError.value = null
    }

    fun testWebDavConnection(url: String, username: String, password: String) {
        scope.launch {
            val result = webDavTester(url, username, password)
            result.fold(
                onSuccess = {
                    _webdavError.value = null
                    showMessage("WebDAV connection succeeded")
                },
                onFailure = { err ->
                    val msg = err.message ?: "WebDAV connection failed"
                    _webdavError.value = msg
                    showMessage(msg)
                },
            )
        }
    }

    fun refreshWebDavSources() {
        webdavAttempted = true
        val url = settings.webdavUrl.value
        if (!DesktopWebDavClient.isConfigured(url)) {
            _webdavSongs.value = emptyList()
            _webdavError.value = "Enter a valid WebDAV server URL first"
            return
        }
        webdavLoadJob?.cancel()
        _webdavLoading.value = true
        _webdavError.value = null
        val username = settings.webdavUsername.value
        val password = settings.webdavPassword.value
        webdavLoadJob = scope.launch {
            try {
                webDavLister(url, username, password).fold(
                    onSuccess = { songs ->
                        _webdavSongs.value = songs
                        _webdavError.value = null
                    },
                    onFailure = { err ->
                        _webdavError.value = err.message ?: "Failed to list WebDAV tracks"
                    },
                )
            } finally {
                _webdavLoading.value = false
            }
        }
    }

    fun saveSmbConfig(
        host: String,
        share: String,
        basePath: String,
        username: String,
        password: String,
    ) {
        settings.setSmbHost(host)
        settings.setSmbShare(share)
        settings.setSmbBasePath(basePath)
        settings.setSmbUsername(username)
        settings.setSmbPassword(password)
        _smbError.value = null
    }

    fun testSmbConnection(
        host: String,
        share: String,
        basePath: String,
        username: String,
        password: String,
    ) {
        scope.launch {
            val result = smbTester(host, share, basePath, username, password)
            result.fold(
                onSuccess = {
                    _smbError.value = null
                    showMessage("SMB connection succeeded")
                },
                onFailure = { err ->
                    val msg = err.message ?: "SMB connection failed"
                    _smbError.value = msg
                    showMessage(msg)
                },
            )
        }
    }

    fun refreshSmbSources() {
        smbAttempted = true
        val host = settings.smbHost.value
        val share = settings.smbShare.value
        if (host.isBlank() || share.isBlank()) {
            _smbSongs.value = emptyList()
            _smbError.value = "Enter an SMB host and share name first"
            return
        }
        smbLoadJob?.cancel()
        _smbLoading.value = true
        _smbError.value = null
        val basePath = settings.smbBasePath.value
        val username = settings.smbUsername.value
        val password = settings.smbPassword.value
        smbLoadJob = scope.launch {
            try {
                smbLister(host, share, basePath, username, password, smbProxy).fold(
                    onSuccess = { songs ->
                        _smbSongs.value = songs
                        _smbError.value = null
                    },
                    onFailure = { err ->
                        _smbError.value = err.message ?: "Failed to list SMB tracks"
                    },
                )
            } finally {
                _smbLoading.value = false
            }
        }
    }

    // ── Listen Together Party ────────────────────────────────────────────────

    fun setListenTogetherServerUrl(url: String) {
        settings.setListenTogetherServerUrl(url)
        listenTogetherClient.setServerUrl(settings.listenTogetherServerUrl.value)
    }

    fun createListenTogetherRoom(displayName: String = "") {
        scope.launch {
            val cleanName = displayName.trim().ifBlank { defaultPartyDisplayName() }
            listenTogetherClient.createRoom(displayName = cleanName).fold(
                onSuccess = { code ->
                    showMessage("Created Listen Together room $code")
                    val current = _currentSong.value
                    if (current != null) {
                        listenTogetherClient.publishTrackState(
                            song = current,
                            positionMs = engine.state.value.positionMs.coerceAtLeast(0L),
                            isPlaying = engine.state.value.isPlaying,
                        )
                    }
                },
                onFailure = { err ->
                    showMessage(err.message ?: "Could not create room")
                },
            )
        }
    }

    fun joinListenTogetherRoom(code: String, displayName: String = "") {
        scope.launch {
            val cleanName = displayName.trim().ifBlank { defaultPartyDisplayName() }
            listenTogetherClient.joinRoom(code = code, displayName = cleanName).fold(
                onSuccess = { joined ->
                    showMessage("Joined Listen Together room $joined")
                },
                onFailure = { err ->
                    showMessage(err.message ?: "Could not join room")
                },
            )
        }
    }

    fun leaveListenTogetherRoom() {
        scope.launch {
            listenTogetherClient.leaveRoom()
            lastAppliedPartySeq = -1L
            showMessage("Left Listen Together room")
        }
    }

    fun sendPartyReaction(emoji: String) {
        scope.launch {
            listenTogetherClient.sendReaction(emoji)
        }
    }

    fun togglePartyQueueVote(videoId: String) {
        scope.launch {
            listenTogetherClient.toggleQueueVote(videoId)
        }
    }

    fun publishPartyKaraokeSync(
        enabled: Boolean,
        vocalLevel: Float,
        lineIndex: Int,
        positionMs: Long,
        trackVideoId: String,
    ) {
        scope.launch {
            listenTogetherClient.publishKaraokeSync(
                enabled = enabled,
                vocalLevel = vocalLevel,
                lineIndex = lineIndex,
                positionMs = positionMs,
                trackVideoId = trackVideoId,
            )
        }
    }

    // ── Connect Auto-Resume Handoff ──────────────────────────────────────────

    fun acceptConnectHandoff() {
        val candidate = _connectHandoff.value ?: return
        val ok = connectManager?.takeOverFromPhone(candidate.peerId) == true
        if (ok) {
            _connectHandoff.value = null
        }
    }

    fun dismissConnectHandoff() {
        val candidate = _connectHandoff.value ?: return
        connectManager?.dismissHandoff(candidate.dismissalKey)
        _connectHandoff.value = null
    }

    // ── AI / Mood Vibe Mix DJ ────────────────────────────────────────────────

    fun openVibePrompt(initialPrompt: String? = null) {
        _vibePromptOpen.value = true
        _vibePromptError.value = null
        if (!initialPrompt.isNullOrBlank()) {
            _vibePromptInput.value = initialPrompt
            generateVibeMix(initialPrompt)
        }
    }

    fun closeVibePrompt() {
        _vibePromptOpen.value = false
    }

    fun setVibePromptInput(text: String) {
        _vibePromptInput.value = text
    }

    fun generateVibeMix(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            _vibePromptError.value = "Describe a mood, era, genre, or tempo first."
            return
        }
        vibeMixJob?.cancel()
        _vibePromptInput.value = clean
        _vibePromptLoading.value = true
        _vibePromptError.value = null
        _vibePromptProgress.value = "Parsing vibe..."
        vibeMixJob = scope.launch(ioDispatcher) {
            val liked = likesStore?.likedSongs?.value.orEmpty()
            val recent = (_homeState.value as? UiState.Success)?.data
                ?.firstOrNull { it.title.equals(YtMusicRepository.RECENT_TITLE, ignoreCase = true) || it.title.equals("Recents", ignoreCase = true) }
                ?.items
                ?.mapNotNull { item ->
                    val vid = item.videoId ?: return@mapNotNull null
                    Song(videoId = vid, title = item.title, artist = item.subtitle, thumbnailUrl = item.thumbnailUrl)
                }
                .orEmpty()
            runCatching {
                VibePromptEngine.generate(
                    prompt = clean,
                    likedSongs = liked,
                    recentHistory = recent,
                    targetCount = 25,
                    onProgress = { status -> _vibePromptProgress.value = status },
                    fetchRadio = { videoId -> fetchRadio(videoId, false).getOrDefault(emptyList()) },
                )
            }.onSuccess { result ->
                _vibePromptResult.value = result
                _vibePromptLoading.value = false
                _vibePromptProgress.value = ""
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _vibePromptError.value = err.message ?: "Could not generate vibe mix."
                _vibePromptLoading.value = false
                _vibePromptProgress.value = ""
            }
        }
    }

    fun playVibeMix(songs: List<Song>, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        val ordered = if (shuffle) songs.shuffled() else songs
        playQueue(ordered, 0, startPositionMs = 0L, autoPlay = true)
        _vibePromptOpen.value = false
    }

    fun queueVibeMix(songs: List<Song>) {
        if (songs.isEmpty()) return
        songs.forEach { addToQueue(it) }
        showMessage("Added ${songs.size} tracks to queue")
    }

    fun saveVibeMixAsPlaylist(title: String, songs: List<Song>) {
        val store = localPlaylistStore
        if (store == null) {
            showMessage("Local playlist storage is unavailable.")
            return
        }
        val cleanTitle = title.trim().ifBlank { "Vibe Mix" }
        scope.launch(ioDispatcher) {
            store.savePlaylist(cleanTitle, songs)
            recomputeLibraryState()
            recomputeLibraryPlaylists()
            showMessage("Saved \"$cleanTitle\" (${songs.size} tracks)")
        }
    }

    // ── Detail Stack ─────────────────────────────────────────────────────────

    fun openShelfItem(item: ShelfItem, shelf: HomeShelf? = null) {
        if (item.videoId != null && shelf != null) {
            playShelfItem(item, shelf)
            return
        }
        val browseId = item.browseId
        if (browseId != null) {
            openBrowse(
                browseId = browseId,
                title = item.title,
                subtitle = item.subtitle.takeIf { it.isNotBlank() },
                thumbnailUrl = item.thumbnailUrl,
                type = inferBrowseType(browseId),
            )
        } else if (item.videoId != null) {
            playSong(
                Song(
                    videoId = item.videoId!!,
                    title = item.title,
                    artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                    thumbnailUrl = item.thumbnailUrl,
                    isVideo = item.isVideo,
                ),
            )
        }
    }

    fun openBrowseItem(item: BrowseItem) {
        openBrowse(
            browseId = item.browseId,
            title = item.title,
            subtitle = item.subtitle.takeIf { it.isNotBlank() },
            thumbnailUrl = item.thumbnailUrl,
            type = item.type,
        )
    }

    fun openMoodGenre(genre: MoodGenre) {
        val key = "mood:${genre.browseId}:${genre.params.orEmpty()}"
        if (_detailStack.value.lastOrNull()?.browseId == key &&
            _detailStack.value.lastOrNull()?.moodShelves is UiState.Loading
        ) {
            return
        }
        _detailStack.update {
            it + DesktopDetailPage(
                browseId = key,
                title = genre.title,
                subtitle = "Mood & Genre",
                thumbnailUrl = genre.thumbnailUrl,
                songs = UiState.Success(emptyList()),
                type = BrowseType.OTHER,
                moodParams = genre.params,
                moodShelves = UiState.Loading,
            )
        }
        detailLoadJobs[key]?.cancel()
        detailLoadJobs[key] = scope.launch {
            val result = fetchMoodGenreShelves(genre.browseId, genre.params)
            _detailStack.update { stack ->
                stack.map { page ->
                    if (page.browseId == key && page.moodShelves is UiState.Loading) {
                        page.copy(
                            moodShelves = result.fold(
                                onSuccess = { shelves ->
                                    if (shelves.isEmpty()) UiState.Error("No playlists found")
                                    else UiState.Success(shelves)
                                },
                                onFailure = { err -> UiState.Error(err.message ?: "Failed to load category") },
                            ),
                        )
                    } else {
                        page
                    }
                }
            }
        }
    }

    fun openLibraryShelfGrid(shelf: HomeShelf) {
        _detailStack.update {
            it + DesktopDetailPage(
                browseId = "grid:${shelf.title}",
                title = shelf.title,
                subtitle = "${shelf.items.size} items",
                thumbnailUrl = shelf.items.firstOrNull()?.thumbnailUrl,
                songs = UiState.Success(emptyList()),
                type = BrowseType.OTHER,
                gridItems = shelf.items,
            )
        }
    }

    fun openArtist(browseId: String?, name: String) {
        if (!browseId.isNullOrBlank()) {
            openBrowse(
                browseId = browseId,
                title = name,
                subtitle = "Artist",
                thumbnailUrl = null,
                type = BrowseType.ARTIST,
            )
            return
        }
        scope.launch {
            val resolved = fetchArtistIdByName(name).getOrNull()
            if (resolved != null) {
                openBrowse(
                    browseId = resolved,
                    title = name,
                    subtitle = "Artist",
                    thumbnailUrl = null,
                    type = BrowseType.ARTIST,
                )
            } else {
                showMessage("No artist page found for $name")
            }
        }
    }

    fun openBrowse(
        browseId: String,
        title: String,
        subtitle: String? = null,
        thumbnailUrl: String? = null,
        type: BrowseType = inferBrowseType(browseId),
    ) {
        val resolvedType = if (type == BrowseType.OTHER) inferBrowseType(browseId) else type
        val top = _detailStack.value.lastOrNull()
        if (top != null && top.browseId == browseId && top.songs is UiState.Loading) {
            return
        }

        _detailStack.update {
            it + DesktopDetailPage(
                browseId = browseId,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumbnailUrl,
                songs = UiState.Loading,
                type = resolvedType,
            )
        }
        loadDetailPage(browseId = browseId, resolvedType = resolvedType, initialTitle = title, initialSubtitle = subtitle, initialArt = thumbnailUrl)
    }

    fun retryTopDetail() {
        val top = _detailStack.value.lastOrNull() ?: return
        if (top.moodShelves != null && top.browseId.startsWith("mood:")) {
            val rawBrowseId = top.browseId.removePrefix("mood:").substringBefore(':')
            _detailStack.update { stack ->
                stack.dropLast(1) + top.copy(moodShelves = UiState.Loading)
            }
            detailLoadJobs[top.browseId]?.cancel()
            detailLoadJobs[top.browseId] = scope.launch {
                val result = fetchMoodGenreShelves(rawBrowseId, top.moodParams)
                _detailStack.update { stack ->
                    stack.map { page ->
                        if (page.browseId == top.browseId) {
                            page.copy(
                                moodShelves = result.fold(
                                    onSuccess = { UiState.Success(it) },
                                    onFailure = { UiState.Error(it.message ?: "Failed to load category") },
                                ),
                            )
                        } else {
                            page
                        }
                    }
                }
            }
            return
        }
        _detailStack.update { stack ->
            stack.dropLast(1) + top.copy(songs = UiState.Loading)
        }
        loadDetailPage(top.browseId, top.type, top.title, top.subtitle, top.thumbnailUrl)
    }

    private fun loadDetailPage(
        browseId: String,
        resolvedType: BrowseType,
        initialTitle: String,
        initialSubtitle: String?,
        initialArt: String?,
    ) {
        detailLoadJobs[browseId]?.cancel()
        val localPlaylist = localPlaylistStore?.getPlaylist(browseId)
        if (localPlaylist != null) {
            syncLocalDetailPage(localPlaylist)
            return
        }
        if (DesktopLocalPlaylist.isLocalBrowseId(browseId)) {
            _detailStack.update { stack ->
                stack.map { page ->
                    if (page.browseId == browseId && page.songs is UiState.Loading) {
                        page.copy(songs = UiState.Error("Playlist not found"))
                    } else {
                        page
                    }
                }
            }
            return
        }
        detailLoadJobs[browseId] = scope.launch {
            if (resolvedType == BrowseType.ARTIST) {
                val result = fetchArtistPage(browseId)
                _detailStack.update { stack ->
                    stack.map { page ->
                        if (page.browseId == browseId && page.songs is UiState.Loading) {
                            result.fold(
                                onSuccess = { artist ->
                                    val statsSubtitle = listOfNotNull(
                                        artist.monthlyListenerCount?.takeIf { it.isNotBlank() },
                                        artist.subscriberCountText?.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ").ifBlank { initialSubtitle }
                                    val fallbackArt = initialArt ?: artist.thumbnailUrl
                                    val songsWithArt = artist.songs.map { song ->
                                        if (song.thumbnailUrl == null && fallbackArt != null) {
                                            song.copy(thumbnailUrl = fallbackArt)
                                        } else {
                                            song
                                        }
                                    }
                                    val songsState = if (songsWithArt.isEmpty() && artist.sections.isEmpty()) {
                                        UiState.Error("No tracks available")
                                    } else {
                                        UiState.Success(songsWithArt)
                                    }
                                    page.copy(
                                        title = artist.name?.takeIf { it.isNotBlank() } ?: initialTitle,
                                        subtitle = statsSubtitle,
                                        thumbnailUrl = artist.thumbnailUrl ?: initialArt,
                                        songs = songsState,
                                        sections = artist.sections,
                                        description = artist.description,
                                    )
                                },
                                onFailure = { err ->
                                    page.copy(songs = UiState.Error(err.message ?: "Failed to load artist"))
                                },
                            )
                        } else {
                            page
                        }
                    }
                }
            } else {
                val result = fetchBrowseSongs(browseId)
                if (browseId == YtMusicRepository.LIKED_MUSIC) {
                    result.onSuccess { songPage ->
                        seedLikedSongsFromRemote(songPage.songs)
                    }
                }
                _detailStack.update { stack ->
                    stack.map { page ->
                        if (page.browseId == browseId && page.songs is UiState.Loading) {
                            result.fold(
                                onSuccess = { songPage ->
                                    val header = songPage.header
                                    val resolvedTitle = initialTitle.ifBlank { header?.title.orEmpty() }
                                        .ifBlank { page.title }
                                    val resolvedSubtitle = when {
                                        resolvedType == BrowseType.ALBUM && header != null && header.subtitle.isNotBlank() ->
                                            header.subtitle
                                        initialSubtitle.isNullOrBlank() -> header?.subtitle
                                        else -> initialSubtitle
                                    }
                                    val resolvedArt = initialArt ?: header?.thumbnailUrl
                                    val songsWithArt = songPage.songs.map { song ->
                                        if (song.thumbnailUrl == null && resolvedArt != null) {
                                            song.copy(thumbnailUrl = resolvedArt)
                                        } else {
                                            song
                                        }
                                    }
                                    val songsState = if (songsWithArt.isEmpty()) {
                                        UiState.Error("No tracks here")
                                    } else {
                                        UiState.Success(songsWithArt)
                                    }
                                    page.copy(
                                        title = resolvedTitle,
                                        subtitle = resolvedSubtitle,
                                        thumbnailUrl = resolvedArt,
                                        songs = songsState,
                                        continuation = songPage.continuation,
                                        description = songPage.description,
                                    )
                                },
                                onFailure = { err ->
                                    page.copy(songs = UiState.Error(err.message ?: "Failed to load tracks"))
                                },
                            )
                        } else {
                            page
                        }
                    }
                }
            }
        }
    }

    fun loadMoreDetail() {
        val top = _detailStack.value.lastOrNull() ?: return
        val token = top.continuation ?: return
        if (top.loadingMore) return

        val targetBrowseId = top.browseId
        _detailStack.update { stack ->
            stack.map { page ->
                if (page.browseId == targetBrowseId) page.copy(loadingMore = true) else page
            }
        }
        scope.launch {
            val result = fetchMoreSongs(token)
            if (targetBrowseId == YtMusicRepository.LIKED_MUSIC) {
                result.onSuccess { nextPage ->
                    seedLikedSongsFromRemote(nextPage.songs)
                }
            }
            _detailStack.update { stack ->
                stack.map { page ->
                    if (page.browseId != targetBrowseId) {
                        page
                    } else {
                        result.fold(
                            onSuccess = { nextPage ->
                                val current = (page.songs as? UiState.Success)?.data.orEmpty()
                                val nextSongs = nextPage.songs.map { song ->
                                    if (song.thumbnailUrl == null && page.thumbnailUrl != null) {
                                        song.copy(thumbnailUrl = page.thumbnailUrl)
                                    } else {
                                        song
                                    }
                                }
                                val merged = (current + nextSongs).distinctBy { it.videoId }
                                page.copy(
                                    songs = UiState.Success(merged),
                                    continuation = nextPage.continuation,
                                    loadingMore = false,
                                )
                            },
                            onFailure = { err ->
                                showMessage(err.message ?: "Failed to load more tracks")
                                page.copy(loadingMore = false)
                            },
                        )
                    }
                }
            }
        }
    }

    suspend fun loadPlaylistEntries(browseId: String): Result<List<Song>> = fetchPlaylistEntries(browseId)

    fun popDetail(): Boolean {
        val current = _detailStack.value
        if (current.isEmpty()) return false
        val popped = current.last()
        detailLoadJobs.remove(popped.browseId)?.cancel()
        _detailStack.value = current.dropLast(1)
        return true
    }

    fun clearDetail() {
        detailLoadJobs.values.forEach { it.cancel() }
        detailLoadJobs.clear()
        _detailStack.value = emptyList()
    }

    // ── Search ───────────────────────────────────────────────────────────────

    fun onQueryChange(newValue: String) {
        _query.value = newValue
        suggestJob?.cancel()
        val trimmed = newValue.trim()
        if (trimmed.isEmpty()) {
            searchRequestSeq.incrementAndGet()
            searchJob?.cancel()
            searchContinuation = null
            _searchLoadingMore.value = false
            _suggestions.value = emptyList()
            _typeaheadResults.value = emptyList()
            _searchResults.value = null
            _searchScrollReset.value += 1
            return
        }

        val seq = searchRequestSeq.incrementAndGet()
        suggestJob = scope.launch {
            delay(searchDebounceMs)
            if (seq != searchRequestSeq.get()) return@launch
            coroutineScope {
                val suggestionsDeferred = async {
                    runCatching { fetchSuggestions(trimmed).getOrDefault(emptyList()) }
                        .getOrDefault(emptyList())
                }
                val typeaheadDeferred = async {
                    runCatching { fetchTypeahead(trimmed).getOrNull()?.rows.orEmpty() }
                        .getOrDefault(emptyList())
                }
                val completions = suggestionsDeferred.await()
                val typeahead = typeaheadDeferred.await()
                if (seq != searchRequestSeq.get()) return@coroutineScope

                if (completions.isNotEmpty() || typeahead.isNotEmpty()) {
                    _suggestions.value = listOf(trimmed) + completions.filterNot { it.equals(trimmed, ignoreCase = true) }
                    _typeaheadResults.value = typeahead
                } else {
                    _suggestions.value = emptyList()
                    _typeaheadResults.value = emptyList()
                    runSearch(trimmed, _filter.value)
                }
            }
        }
    }

    fun updateSearchQuery(query: String) = onQueryChange(query)

    fun clearSearch() = onQueryChange("")

    fun submitSearch() {
        val trimmed = _query.value.trim()
        if (trimmed.isEmpty()) return
        suggestJob?.cancel()
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        runSearch(trimmed, _filter.value)
    }

    fun searchFor(term: String) {
        val trimmed = term.trim()
        _query.value = term
        suggestJob?.cancel()
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        if (trimmed.isNotEmpty()) {
            runSearch(trimmed, _filter.value)
        }
    }

    fun onFilterChange(newFilter: SearchFilter) {
        if (_filter.value == newFilter) return
        _filter.value = newFilter
        val trimmed = _query.value.trim()
        if (trimmed.isNotEmpty()) {
            suggestJob?.cancel()
            _suggestions.value = emptyList()
            _typeaheadResults.value = emptyList()
            runSearch(trimmed, newFilter)
        }
    }

    fun loadMoreSearchResults() {
        val token = searchContinuation ?: return
        if (_searchLoadingMore.value) return
        val expectedSeq = searchRequestSeq.get()
        val activeFilter = _filter.value
        _searchLoadingMore.value = true
        scope.launch {
            try {
                fetchSearchContinuation(token, activeFilter).onSuccess { page ->
                    if (expectedSeq != searchRequestSeq.get()) return@onSuccess
                    searchContinuation = page.continuation
                    val current = (_searchResults.value as? UiState.Success)?.data.orEmpty()
                    val merged = (current + page.rows).distinctBy(::searchResultKey)
                    _searchResults.value = UiState.Success(merged)
                }
            } finally {
                if (expectedSeq == searchRequestSeq.get()) {
                    _searchLoadingMore.value = false
                }
            }
        }
    }

    fun recordSearchEntity(entity: SearchHistoryEntity) {
        settings.addSearchHistory(entity)
    }

    fun removeSearchHistory(id: String) {
        settings.removeSearchHistory(id)
    }

    fun clearSearchHistory() {
        settings.clearSearchHistory()
    }

    private fun runSearch(query: String, filter: SearchFilter) {
        val seq = searchRequestSeq.incrementAndGet()
        searchJob?.cancel()
        searchContinuation = null
        _searchLoadingMore.value = false
        _searchScrollReset.value += 1
        _searchResults.value = UiState.Loading

        searchJob = scope.launch {
            val result = fetchSearchPage(query, filter)
            if (seq != searchRequestSeq.get()) return@launch
            _searchResults.value = result.fold(
                onSuccess = { page ->
                    searchContinuation = page.continuation
                    UiState.Success(page.rows)
                },
                onFailure = { err ->
                    UiState.Error(err.message ?: "Search failed")
                },
            )
        }
    }

    // ── Queue, Playback & Lyrics ─────────────────────────────────────────────

    fun playShelfItem(item: ShelfItem, shelf: HomeShelf) {
        val videoId = item.videoId ?: return
        val shelfSongs = shelf.items.mapNotNull { candidate ->
            val vid = candidate.videoId ?: return@mapNotNull null
            Song(
                videoId = vid,
                title = candidate.title,
                artist = InnertubeParser.artistFromSubtitle(candidate.subtitle),
                thumbnailUrl = candidate.thumbnailUrl,
                isVideo = candidate.isVideo,
                playbackSource = shelf.title,
                playbackSourceType = PlaybackSourceType.HOME,
            )
        }
        val startIndex = shelfSongs.indexOfFirst { it.videoId == videoId }.coerceAtLeast(0)
        if (shelfSongs.isNotEmpty()) {
            playQueue(shelfSongs, startIndex)
        }
    }

    fun playSong(song: Song) {
        playQueue(listOf(song), startIndex = 0)
    }

    fun playQueue(
        songs: List<Song>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
    ) {
        if (songs.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        val snapshot = songs.toList()
        synchronized(queueLock) {
            queueWindow = QueueWindow.startAt(
                canonicalSize = snapshot.size,
                canonicalIndex = safeIndex,
                shuffle = settings.shuffleEnabled.value,
            )
            _queue.value = snapshot
            _currentIndex.value = safeIndex
            _currentSong.value = snapshot[safeIndex]
        }
        startLoadingSong(snapshot[safeIndex], startPositionMs = startPositionMs, startPlaying = autoPlay)
    }

    fun enqueueNext(song: Song) {
        val currentQueue = _queue.value
        val curIndex = _currentIndex.value
        if (currentQueue.isEmpty() || curIndex !in currentQueue.indices) {
            playSong(song)
            return
        }
        val insertIndex = curIndex + 1
        val updated = currentQueue.toMutableList().apply { add(insertIndex, song) }
        synchronized(queueLock) {
            queueWindow = QueueWindow.startAt(
                canonicalSize = updated.size,
                canonicalIndex = curIndex,
                shuffle = settings.shuffleEnabled.value,
            )
            _queue.value = updated
        }
        showMessage("Playing \"${song.title}\" next")
    }

    fun addToQueue(song: Song) {
        addAllToQueue(listOf(song))
        showMessage("Added \"${song.title}\" to queue")
    }

    fun addAllToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        if (_queue.value.isEmpty() || _currentIndex.value !in _queue.value.indices) {
            playQueue(songs, startIndex = 0)
            return
        }
        synchronized(queueLock) {
            val updated = _queue.value + songs
            queueWindow = queueWindow?.extendTo(updated.size)
                ?: QueueWindow.startAt(updated.size, _currentIndex.value, settings.shuffleEnabled.value)
            _queue.value = updated
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        var moved = false
        synchronized(queueLock) {
            val list = _queue.value
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
            val updated = list.toMutableList()
            val item = updated.removeAt(fromIndex)
            updated.add(toIndex, item)
            val cur = _currentIndex.value
            val nextCur = when {
                cur == fromIndex -> toIndex
                fromIndex < cur && toIndex >= cur -> cur - 1
                fromIndex > cur && toIndex <= cur -> cur + 1
                else -> cur
            }
            _queue.value = updated
            if (nextCur in updated.indices) {
                _currentIndex.value = nextCur
                _currentSong.value = updated[nextCur]
                queueWindow = QueueWindow.startAt(
                    canonicalSize = updated.size,
                    canonicalIndex = nextCur,
                    shuffle = settings.shuffleEnabled.value,
                )
            }
            moved = true
        }
        if (moved) {
            // Keep current playing stream undisturbed while queue order updates.
        }
    }

    fun removeQueueItem(index: Int) {
        var songToLoad: Song? = null
        var becameEmpty = false
        synchronized(queueLock) {
            val list = _queue.value
            if (index !in list.indices) return
            val updated = list.toMutableList().apply { removeAt(index) }
            if (updated.isEmpty()) {
                becameEmpty = true
            } else {
                val cur = _currentIndex.value
                val nextCur = when {
                    index == cur -> index.coerceAtMost(updated.lastIndex)
                    index < cur -> cur - 1
                    else -> cur
                }.coerceIn(0, updated.lastIndex)
                _queue.value = updated
                _currentIndex.value = nextCur
                val target = updated[nextCur]
                _currentSong.value = target
                queueWindow = QueueWindow.startAt(
                    canonicalSize = updated.size,
                    canonicalIndex = nextCur,
                    shuffle = settings.shuffleEnabled.value,
                )
                if (index == cur) {
                    songToLoad = target
                }
            }
        }
        if (becameEmpty) {
            clearQueue()
        } else {
            songToLoad?.let(::startLoadingSong)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val target = synchronized(queueLock) {
            val list = _queue.value
            if (index !in list.indices) return@synchronized null
            val window = queueWindow
            if (window != null) {
                window.jumpTo(index)
            } else {
                queueWindow = QueueWindow.startAt(list.size, index, settings.shuffleEnabled.value)
            }
            _currentIndex.value = index
            list[index].also { _currentSong.value = it }
        } ?: return

        startLoadingSong(target)
    }

    fun clearQueue() {
        playbackTracker.onPlaybackFinished((engine.state.value.positionMs / 1_000L).coerceAtLeast(0L))
        flushListeningSegment(forceCountPlay = false, resetTrack = true)
        autoplayJob?.cancel()
        autoplaySeedId = null
        trackLoadJob?.cancel()
        loadGeneration.incrementAndGet()
        synchronized(queueLock) {
            queueWindow = null
            _queue.value = emptyList()
            _currentIndex.value = -1
            _currentSong.value = null
        }
        _playerExpanded.value = false
        engine.setPlaying(false)
        lyricsController.clear()
        lastDiscordSongId = null
        lastDiscordPlaying = null
        lastDiscordDurationMs = -1L
        discordPresence?.let { bridge ->
            discordActions.trySend { bridge.clearPresence() }
        }
    }

    fun next() {
        val targetIndex = synchronized(queueLock) {
            val window = queueWindow ?: return@synchronized null
            val repeatAll = settings.repeatMode.value == RepeatModes.ALL
            val entry = window.next(repeatAll = repeatAll) ?: return@synchronized null
            _currentIndex.value = entry.canonicalIndex
            _currentSong.value = _queue.value.getOrNull(entry.canonicalIndex)
            entry.canonicalIndex
        }
        if (targetIndex != null) {
            _queue.value.getOrNull(targetIndex)?.let(::startLoadingSong)
            return
        }
        // Single-song / end-of-queue skip: fetch AutoPlay tracks on demand and advance immediately.
        val seed = _currentSong.value ?: return
        if (!settings.autoplay.value || settings.repeatMode.value == RepeatModes.ALL) return
        if (!YT_VIDEO_ID_REGEX.matches(seed.videoId)) return
        autoplayJob?.cancel()
        autoplaySeedId = seed.videoId
        autoplayJob = scope.launch {
            val added = fetchAndAppendAutoplay(seed)
            if (added > 0) {
                val nextIdx = synchronized(queueLock) {
                    val window = queueWindow ?: return@synchronized null
                    val entry = window.next(repeatAll = false) ?: return@synchronized null
                    _currentIndex.value = entry.canonicalIndex
                    _currentSong.value = _queue.value.getOrNull(entry.canonicalIndex)
                    entry.canonicalIndex
                }
                nextIdx?.let { _queue.value.getOrNull(it)?.let(::startLoadingSong) }
            } else {
                autoplaySeedId = null
            }
        }
    }

    fun previous() {
        if (engine.state.value.positionMs > PREVIOUS_RESTART_THRESHOLD_MS) {
            seekToMs(0L)
            return
        }
        val targetIndex = synchronized(queueLock) {
            val window = queueWindow ?: return@synchronized null
            val entry = window.previous() ?: return@synchronized null
            _currentIndex.value = entry.canonicalIndex
            _currentSong.value = _queue.value.getOrNull(entry.canonicalIndex)
            entry.canonicalIndex
        }

        if (targetIndex == null) {
            seekToMs(0L)
        } else {
            _queue.value.getOrNull(targetIndex)?.let(::startLoadingSong)
        }
    }

    fun togglePlayPause() {
        val nextPlaying = !engine.state.value.isPlaying
        engine.togglePlayPause()
        if (!suppressPartyPublish && party.value.inParty && !party.value.controlsLocked) {
            val pos = engine.state.value.positionMs.coerceAtLeast(0L)
            scope.launch {
                if (nextPlaying) listenTogetherClient.play(pos) else listenTogetherClient.pause(pos)
            }
        }
    }

    fun seekToMs(ms: Long) {
        playbackPosition.seeks += 1
        forceDiscordSync = true
        engine.seekMs(ms)
        if (!suppressPartyPublish && party.value.inParty && !party.value.controlsLocked) {
            scope.launch {
                listenTogetherClient.seek(ms.coerceAtLeast(0L))
            }
        }
    }

    fun seekFraction(fraction: Float) {
        val duration = engine.state.value.durationMs
        if (duration > 0L) {
            seekToMs((fraction.coerceIn(0f, 1f) * duration).toLong())
        }
    }

    fun setVolume(fraction: Float) {
        val clamped = fraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        engine.setVolume(clamped)
        settings.setDesktopVolume(clamped)
    }

    fun toggleShuffle() {
        val next = !settings.shuffleEnabled.value
        settings.setShuffleEnabled(next)
        synchronized(queueLock) {
            queueWindow?.setShuffle(next)
        }
    }

    fun cycleRepeatMode() {
        val previous = settings.repeatMode.value
        val next = when (previous) {
            RepeatModes.OFF -> RepeatModes.ALL
            RepeatModes.ALL -> RepeatModes.ONE
            else -> RepeatModes.OFF
        }
        settings.setRepeatMode(next)
        if (previous == RepeatModes.ALL && next != RepeatModes.ALL && settings.autoplay.value) {
            maybeQueueAutoplay(force = true)
        }
    }

    fun toggleAutoplay() {
        val enable = !settings.autoplay.value
        settings.setAutoplay(enable)
        if (enable) {
            maybeQueueAutoplay(force = true)
        } else {
            stripUnplayedAutoplay()
        }
    }

    private fun stripUnplayedAutoplay() {
        autoplayJob?.cancel()
        autoplaySeedId = null
        synchronized(queueLock) {
            val cur = _currentIndex.value
            val list = _queue.value
            if (cur < 0 || cur >= list.lastIndex) return
            val kept = list.take(cur + 1) + list.drop(cur + 1).filterNot { it.queueTier == QueueTier.AUTOPLAY }
            if (kept.size != list.size) {
                _queue.value = kept
                queueWindow = QueueWindow.startAt(kept.size, cur, settings.shuffleEnabled.value)
            }
        }
    }

    private fun maybeQueueAutoplay(force: Boolean = false) {
        if (!settings.autoplay.value || settings.repeatMode.value == RepeatModes.ALL) return
        val current = _currentSong.value ?: return
        if (!YT_VIDEO_ID_REGEX.matches(current.videoId)) return
        val upcomingCount = (_queue.value.size - (_currentIndex.value + 1)).coerceAtLeast(0)
        if (!force && upcomingCount > AUTOPLAY_PREFETCH_THRESHOLD) return
        if (!force && autoplaySeedId == current.videoId) return
        autoplaySeedId = current.videoId
        autoplayJob?.cancel()
        autoplayJob = scope.launch {
            val added = fetchAndAppendAutoplay(current)
            if (added == 0) {
                autoplaySeedId = null
            }
        }
    }

    private suspend fun fetchAndAppendAutoplay(seed: Song): Int {
        val related = fetchRadio(seed.videoId, seed.isVideo).getOrNull().orEmpty()
        if (related.isEmpty()) return 0
        if (!settings.autoplay.value || settings.repeatMode.value == RepeatModes.ALL) return 0
        val existingIds = _queue.value.mapTo(HashSet()) { it.videoId }
        val fresh = related
            .filter { YT_VIDEO_ID_REGEX.matches(it.videoId) && it.videoId !in existingIds && it.videoId !in recentAutoplayIds }
            .distinctBy { it.videoId }
            .take(MAX_AUTOPLAY_BATCH)
            .map {
                it.copy(
                    queueTier = QueueTier.AUTOPLAY,
                    playbackSource = seed.playbackSource,
                    playbackSourceType = seed.playbackSourceType,
                )
            }
        if (fresh.isEmpty()) return 0
        addAllToQueue(fresh)
        for (song in fresh) {
            recentAutoplayIds.add(song.videoId)
            while (recentAutoplayIds.size > MAX_RECENT_AUTOPLAY_IDS) {
                val oldest = recentAutoplayIds.firstOrNull() ?: break
                recentAutoplayIds.remove(oldest)
            }
        }
        return fresh.size
    }

    fun selectLyricsProvider(source: LyricsSource) {
        lyricsController.selectProvider(source)
    }

    fun isLiked(videoId: String): Boolean {
        val effective = LikeState.overrides.value[videoId] ?: likesStore?.localRatingOf(videoId)
        return effective == LikeStatus.LIKE
    }

    fun toggleLike(song: Song) {
        if (song.videoId.isBlank()) return
        val nextStatus = if (isLiked(song.videoId)) LikeStatus.INDIFFERENT else LikeStatus.LIKE
        if (likesStore != null) {
            likesStore.recordRating(song.videoId, nextStatus, song = song, queueForAccountSync = true)
            scope.launch {
                flushPendingLikes()
            }
            if (nextStatus == LikeStatus.LIKE && settings.downloadLikedSongs.value) {
                syncLikedSongs()
            }
        } else {
            LikeState.set(song.videoId, nextStatus)
        }
    }

    fun toggleLike(videoId: String) {
        if (videoId.isBlank()) return
        val matched = findSongByVideoId(videoId)
        if (matched != null) {
            toggleLike(matched)
            return
        }
        val nextStatus = if (isLiked(videoId)) LikeStatus.INDIFFERENT else LikeStatus.LIKE
        if (likesStore != null) {
            likesStore.recordRating(videoId, nextStatus, song = null, queueForAccountSync = true)
            scope.launch {
                flushPendingLikes()
            }
        } else {
            LikeState.set(videoId, nextStatus)
        }
    }

    fun retryPendingLikesSync() {
        scope.launch {
            flushPendingLikes()
        }
    }

    fun downloadSong(song: Song) {
        val mgr = downloadsManager ?: return
        scope.launch {
            mgr.downloadSong(song).fold(
                onSuccess = { showMessage("Downloaded \"${song.title}\"") },
                onFailure = { err -> showMessage(err.message ?: "Failed to download \"${song.title}\"") },
            )
        }
    }

    fun cancelDownload(videoId: String) {
        downloadsManager?.cancelDownload(videoId)
    }

    fun removeDownload(videoId: String) {
        downloadsManager?.removeDownload(videoId)
    }

    fun deleteDownload(videoId: String) {
        downloadsManager?.deleteDownload(videoId)
    }

    fun toggleVideoMode() {
        val next = !_videoModeEnabled.value
        _videoModeEnabled.value = next
        videoController.setTargetSong(_currentSong.value, next)
    }

    fun canSwitchAudioVideo(song: Song?): Boolean {
        if (song == null || song.videoId.isBlank()) return false
        val isLocal = song.localUri != null &&
            (song.videoId == song.localUri || "://" in song.videoId || song.videoId.startsWith("local:"))
        if (isLocal) return false
        if (song.videoId.startsWith("webdav:") || song.playbackSourceId == DesktopWebDavClient.BROWSE_ID) return false
        val rawLocal = song.localPath ?: song.localUri
        if (rawLocal != null && rawLocal.startsWith("smb://", ignoreCase = true)) return false
        return true
    }

    fun toggleAudioVideoVersion(song: Song) {
        if (!canSwitchAudioVideo(song)) return
        versionSwitchJob?.cancel()
        val targetVideo = !song.isVideo
        _versionSwitchPending.value = true
        _versionSwitchTargetVideo.value = targetVideo
        versionSwitchJob = scope.launch {
            try {
                val resumePosMs = if (_currentSong.value?.videoId == song.videoId) {
                    engine.state.value.positionMs.coerceAtLeast(0L)
                } else {
                    0L
                }
                val resolved = runCatching {
                    if (song.isVideo) {
                        resolveAudioVersion(song)
                    } else {
                        resolveVideoVersion(song)
                    }
                }.getOrNull()

                if (resolved == null || resolved.videoId == song.videoId) {
                    val msg = if (song.isVideo) {
                        "No audio-only version available for \"${song.title}\""
                    } else {
                        "No music video available for \"${song.title}\""
                    }
                    showMessage(msg)
                    return@launch
                }

                val updatedSong = resolved.copy(
                    isVideoOrigin = song.isVideoOrigin || resolved.isVideo,
                    queueTier = song.queueTier,
                    queueEntryId = song.queueEntryId,
                    radioName = song.radioName,
                    playbackSource = song.playbackSource,
                    playbackSourceType = song.playbackSourceType,
                    playbackSourceId = song.playbackSourceId,
                )

                var swappedCurrent = false
                synchronized(queueLock) {
                    val list = _queue.value
                    val curIdx = _currentIndex.value
                    val idx = when {
                        curIdx in list.indices && list[curIdx].videoId == song.videoId -> curIdx
                        else -> list.indexOfFirst { it.videoId == song.videoId }
                    }
                    if (idx >= 0) {
                        val mutable = list.toMutableList()
                        mutable[idx] = updatedSong
                        _queue.value = mutable
                        if (idx == curIdx) {
                            _currentSong.value = updatedSong
                            swappedCurrent = true
                        }
                    } else if (_currentSong.value?.videoId == song.videoId) {
                        _currentSong.value = updatedSong
                        swappedCurrent = true
                    }
                }

                if (swappedCurrent) {
                    playbackTracker.onVersionSwapped(song.videoId, updatedSong.videoId)
                    _videoModeEnabled.value = updatedSong.isVideo
                    videoController.setTargetSong(updatedSong, updatedSong.isVideo)
                    startLoadingSong(updatedSong, startPositionMs = resumePosMs)
                }
            } finally {
                _versionSwitchPending.value = false
                _versionSwitchTargetVideo.value = null
            }
        }
    }

    fun setDownloadLikedSongs(enabled: Boolean) {
        settings.setDownloadLikedSongs(enabled)
        if (enabled) {
            syncLikedSongs()
        }
    }

    fun syncLikedSongs() {
        val mgr = downloadsManager ?: return
        val liked = likesStore?.likedSongs?.value.orEmpty()
        if (liked.isEmpty()) return
        scope.launch {
            mgr.syncLikedSongs(liked)
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        settings.setEqualizerEnabled(enabled)
        engine.setEqualizer(enabled, settings.equalizerBands.value)
    }

    fun setEqualizerBand(index: Int, db: Float) {
        if (index !in 0 until EqLayout.MANUAL_COUNT) return
        val updated = MutableList(EqLayout.MANUAL_COUNT) { idx ->
            settings.equalizerBands.value.getOrElse(idx) { 0f }
        }
        updated[index] = db
        settings.setEqualizerBands(updated)
        engine.setEqualizer(settings.equalizerEnabled.value, settings.equalizerBands.value)
    }

    fun setEqualizerBands(bandsDb: List<Float>) {
        settings.setEqualizerBands(bandsDb)
        engine.setEqualizer(settings.equalizerEnabled.value, settings.equalizerBands.value)
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        settings.setEqualizerPreset(preset)
        engine.setEqualizer(settings.equalizerEnabled.value, settings.equalizerBands.value)
    }

    fun setMinimizeToTray(enabled: Boolean) {
        settings.setMinimizeToTray(enabled)
    }

    fun setPlayerSliderStyle(style: PlayerSliderStyle) {
        settings.setPlayerSliderStyle(style)
    }

    fun exportBackup(destination: Path): Result<Int> {
        val stats = listeningStats ?: return Result.failure(IllegalStateException("Listening stats unavailable"))
        return runCatching {
            DesktopBackup.exportTo(destination, settings, stats)
        }
    }

    fun importBackup(source: Path): Result<DesktopBackupSummary> {
        val stats = listeningStats ?: return Result.failure(IllegalStateException("Listening stats unavailable"))
        return runCatching {
            DesktopBackup.importFrom(source, settings, stats)
        }.onSuccess { summary ->
            engine.setVolume(settings.desktopVolume.value)
            engine.setSpeed(settings.playbackSpeed.value)
            engine.setEqualizer(settings.equalizerEnabled.value, settings.equalizerBands.value)
            engine.applySoundEffects(
                style = settings.soundStyle.value,
                pitchSemitones = settings.soundPitchSemitones.value,
                octave = settings.soundOctave.value,
                room = settings.soundRoom.value,
                speed = settings.playbackSpeed.value,
            )
            val restoredLab = settings.audioLabState.value
            audioLabController.replaceState(restoredLab, notify = false)
            if (restoredLab.shapesSound || !restoredLab.playback.isNormal || restoredLab.volume.enabled) {
                engine.applyAudioLab(restoredLab)
            }
            if (settings.localFolders.value.isNotEmpty()) {
                scanLocalLibrary()
            }
            if (settings.downloadLikedSongs.value) {
                syncLikedSongs()
            }
            if (summary.tracks > 0) {
                _activeTab.value = DesktopTab.REPLAY
            }
        }
    }

    private suspend fun flushPendingLikes() {
        likesStore?.flushPending(
            canSyncRemote = { signedIn.value },
            rateRemote = rateRemote,
        )
    }

    private fun findSongByVideoId(videoId: String): Song? {
        _currentSong.value?.takeIf { it.videoId == videoId }?.let { return it }
        _queue.value.firstOrNull { it.videoId == videoId }?.let { return it }
        _localSongs.value.firstOrNull { it.videoId == videoId }?.let { return it }
        likesStore?.likedSongs?.value?.firstOrNull { it.videoId == videoId }?.let { return it }
        return downloadsManager?.entries?.value?.get(videoId)?.toSong()
    }

    private fun handleTrackEnded() {
        val endedSong = _currentSong.value
        playbackTracker.onTrackChanged((engine.state.value.positionMs / 1_000L).coerceAtLeast(0L))
        flushListeningSegment(forceCountPlay = true, resetTrack = true)
        val repeatMode = settings.repeatMode.value
        if (repeatMode == RepeatModes.ONE) {
            endedSong?.let(::startLoadingSong)
            return
        }

        val nextSong = synchronized(queueLock) {
            val window = queueWindow ?: return@synchronized null
            val entry = window.advanceAutomatically(repeatAll = repeatMode == RepeatModes.ALL)
                ?: return@synchronized null
            _currentIndex.value = entry.canonicalIndex
            val song = _queue.value.getOrNull(entry.canonicalIndex)
            _currentSong.value = song
            song
        }

        if (nextSong != null) {
            startLoadingSong(nextSong)
        } else if (endedSong != null && settings.autoplay.value && repeatMode != RepeatModes.ALL && YT_VIDEO_ID_REGEX.matches(endedSong.videoId)) {
            autoplayJob?.cancel()
            autoplaySeedId = endedSong.videoId
            autoplayJob = scope.launch {
                val added = fetchAndAppendAutoplay(endedSong)
                if (added > 0) {
                    val autoNext = synchronized(queueLock) {
                        val window = queueWindow ?: return@synchronized null
                        val entry = window.advanceAutomatically(repeatAll = false) ?: return@synchronized null
                        _currentIndex.value = entry.canonicalIndex
                        _queue.value.getOrNull(entry.canonicalIndex)?.also { _currentSong.value = it }
                    }
                    if (autoNext != null) {
                        startLoadingSong(autoNext)
                    } else {
                        engine.setPlaying(false)
                    }
                } else {
                    autoplaySeedId = null
                    engine.setPlaying(false)
                }
            }
        } else {
            engine.setPlaying(false)
        }
    }

    private fun seedLikedSongsFromRemote(songs: List<Song>) {
        val store = likesStore ?: return
        if (songs.isEmpty()) return
        val pending = store.pendingSync.value
        var addedAny = false
        for (song in songs) {
            if (song.videoId.isBlank() || song.videoId in pending) continue
            if (store.localRatingOf(song.videoId) != LikeStatus.LIKE) {
                addedAny = true
            }
            store.recordRating(
                videoId = song.videoId,
                status = LikeStatus.LIKE,
                song = song,
                queueForAccountSync = false,
            )
        }
        if (addedAny && settings.downloadLikedSongs.value) {
            syncLikedSongs()
        }
    }

    private fun startLoadingSong(
        song: Song,
        startPositionMs: Long = 0L,
        startPlaying: Boolean = true,
    ) {
        val prevSong = activeStatsSong
        if (prevSong != null && prevSong.videoId != song.videoId) {
            playbackTracker.onTrackChanged((engine.state.value.positionMs / 1_000L).coerceAtLeast(0L))
        }
        flushListeningSegment(forceCountPlay = false, resetTrack = true)
        videoController.setTargetSong(song, _videoModeEnabled.value)
        synchronized(statsLock) {
            activeStatsSong = song
            accumulatedSongMs = 0L
            countedPlayForCurrentLoad = false
            resonanceScrobbledForCurrentLoad = false
            activeSongStartedEpochSec = clockMs() / 1000L
        }
        maybeQueueAutoplay()
        val generation = loadGeneration.incrementAndGet()
        trackLoadJob?.cancel()
        _errorBanner.value = null
        lyricsController.loadForSong(song)
        trackLoadJob = scope.launch {
            try {
                val offlineUri = withContext(ioDispatcher) {
                    downloadsManager?.localFileUriFor(song.videoId)
                }
                val resolved = if (offlineUri != null) {
                    ResolvedStream(url = offlineUri)
                } else {
                    resolvePlaybackStream(song)
                }
                if (generation != loadGeneration.get()) return@launch
                engine.loadTrack(
                    generation = generation,
                    url = resolved.url,
                    headers = resolved.headers,
                    startPlaying = startPlaying,
                    startPositionMs = startPositionMs,
                )
                if (!suppressPartyPublish && party.value.inParty && !party.value.controlsLocked) {
                    scope.launch {
                        listenTogetherClient.publishTrackState(
                            song = song,
                            positionMs = startPositionMs.coerceAtLeast(0L),
                            isPlaying = startPlaying,
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                if (generation == loadGeneration.get()) {
                    engine.setPlaying(false)
                    _errorBanner.value = t.message ?: "Unable to play \"${song.title}\""
                }
            }
        }
    }

    private fun updateAudioEnergy(isPlaying: Boolean) {
        val needsMetering = isPlaying && (
            settings.visualizerStyle.value != AudioVisualizerStyle.OFF ||
                settings.borderEffect.value != DesktopBorderEffect.NONE
            )
        engine.setAudioMeteringEnabled(needsMetering)
        if (!isPlaying) {
            energyPulseJob?.cancel()
            energyPulseJob = null
            if (_audioEnergy.value != 0f) {
                _audioEnergy.value = 0f
            }
            return
        }
        if (energyPulseJob?.isActive == true) return
        energyPulseJob = scope.launch {
            val startNs = System.nanoTime()
            while (isActive) {
                val realFrame = desktopSpectrumAnalyzer.update(isPlaying = true)
                val energy = if (realFrame.isActive) {
                    (realFrame.bass * 0.58f + realFrame.overallEnergy * 0.42f).coerceIn(0.08f, 1.0f)
                } else {
                    val tSec = (System.nanoTime() - startNs) / 1_000_000_000.0
                    val primary = sin(tSec * 4.4)
                    val harmonic = sin(tSec * 9.7)
                    (0.42 + 0.18 * primary + 0.12 * harmonic).toFloat().coerceIn(0.15f, 0.85f)
                }
                _audioEnergy.value = energy
                delay(AUDIO_ENERGY_INTERVAL_MS)
            }
        }
    }

    private fun updateListeningStats(isPlaying: Boolean) {
        val song = _currentSong.value
        if (isPlaying && song != null) {
            synchronized(statsLock) {
                if (activeStatsSong?.videoId != song.videoId) {
                    flushLocked(forceCountPlay = false, resetTrack = true)
                    activeStatsSong = song
                }
                if (activePlayStartNano == null) {
                    activePlayStartNano = System.nanoTime()
                    if (settings.resonanceEnabled.value) {
                        val srv = settings.resonanceServer.value
                        val usr = settings.resonanceUsername.value
                        val key = settings.resonanceApiKey.value
                        if (ResonanceManager.isConfigured(srv, usr, key)) {
                            val posMs = engine.state.value.positionMs.coerceAtLeast(0L)
                            val durMs = engine.state.value.durationMs.takeIf { it > 0L }
                            val primaryOnly = settings.resonancePrimaryArtistOnly.value
                            scope.launch(ioDispatcher) {
                                ResonanceManager.submitPlayingNow(
                                    server = srv,
                                    username = usr,
                                    apiKey = key,
                                    song = song,
                                    positionMs = posMs,
                                    durationMsOverride = durMs,
                                    primaryArtistOnly = primaryOnly,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            flushListeningSegment(forceCountPlay = false, resetTrack = false)
        }
    }

    private fun flushListeningSegment(forceCountPlay: Boolean, resetTrack: Boolean) {
        synchronized(statsLock) {
            flushLocked(forceCountPlay = forceCountPlay, resetTrack = resetTrack)
        }
    }

    private fun flushLocked(forceCountPlay: Boolean, resetTrack: Boolean) {
        val song = activeStatsSong
        val startNano = activePlayStartNano
        val elapsedMs = if (startNano != null) {
            ((System.nanoTime() - startNano) / 1_000_000L).coerceIn(0L, MAX_SEGMENT_MS)
        } else {
            0L
        }
        activePlayStartNano = null

        if (song != null) {
            accumulatedSongMs += elapsedMs
            val shouldCountPlay = !countedPlayForCurrentLoad && (
                accumulatedSongMs >= PLAY_COUNT_THRESHOLD_MS ||
                    (forceCountPlay && accumulatedSongMs >= MIN_EOF_PLAY_MS)
                )
            if (shouldCountPlay) {
                countedPlayForCurrentLoad = true
            }
            if (elapsedMs > 0L || shouldCountPlay) {
                listeningStats?.recordPlay(
                    song = song,
                    playedMs = elapsedMs,
                    countsAsPlay = shouldCountPlay,
                    timestampMs = clockMs(),
                )
            }
            if (!resonanceScrobbledForCurrentLoad && settings.resonanceEnabled.value) {
                val srv = settings.resonanceServer.value
                val usr = settings.resonanceUsername.value
                val key = settings.resonanceApiKey.value
                if (ResonanceManager.isConfigured(srv, usr, key)) {
                    val durMs = engine.state.value.durationMs.takeIf { it > 0L }
                    val threshold = if (durMs != null) {
                        ResonanceManager.thresholdMs(durMs, settings.resonanceThresholdPercent.value)
                    } else {
                        PLAY_COUNT_THRESHOLD_MS
                    }
                    val crossed = (threshold > 0L && accumulatedSongMs >= threshold) ||
                        (forceCountPlay && accumulatedSongMs >= PLAY_COUNT_THRESHOLD_MS)
                    if (crossed) {
                        resonanceScrobbledForCurrentLoad = true
                        val artist = if (settings.resonancePrimaryArtistOnly.value) {
                            ResonanceManager.primaryArtistOf(song.artist)
                        } else {
                            song.artist
                        }
                        val listenedAt = activeSongStartedEpochSec.takeIf { it > 0L } ?: (clockMs() / 1000L)
                        scope.launch(ioDispatcher) {
                            ResonanceManager.submitListen(
                                server = srv,
                                username = usr,
                                apiKey = key,
                                artist = artist,
                                track = song.title,
                                album = song.albumName,
                                durationMs = durMs,
                                listenedAtSeconds = listenedAt,
                            )
                        }
                    }
                }
            }
        }

        if (resetTrack) {
            activeStatsSong = null
            accumulatedSongMs = 0L
            countedPlayForCurrentLoad = false
            resonanceScrobbledForCurrentLoad = false
            activeSongStartedEpochSec = 0L
        }
    }

    private fun publishMediaKeysMetadata(song: Song?, snap: PlaybackStateSnapshot) {
        val bridge = activeMediaKeysBridge ?: return
        if (song == null) return
        val durationMs = snap.durationMs.coerceAtLeast(0L)
        if (
            lastMediaSongId == song.videoId &&
            lastMediaPlaying == snap.isPlaying &&
            lastMediaDurationMs == durationMs
        ) {
            return
        }
        lastMediaSongId = song.videoId
        lastMediaPlaying = snap.isPlaying
        lastMediaDurationMs = durationMs
        bridge.updateNowPlaying(
            title = song.title,
            artist = song.artist,
            album = song.albumName,
            artUrl = song.thumbnailUrl,
            trackId = song.videoId,
            durationUs = durationMs * 1_000L,
            isPlaying = snap.isPlaying,
        )
    }

    private fun publishDiscordPresence(song: Song?, snap: PlaybackStateSnapshot) {
        val bridge = discordPresence ?: return
        if (!settings.discordRpcEnabled.value) return
        if (song == null) {
            if (lastDiscordSongId != null) {
                lastDiscordSongId = null
                lastDiscordPlaying = null
                lastDiscordDurationMs = -1L
                discordActions.trySend { bridge.clearPresence() }
            }
            return
        }
        val durationMs = snap.durationMs.coerceAtLeast(0L)
        val shouldPublish = forceDiscordSync ||
            lastDiscordSongId != song.videoId ||
            lastDiscordPlaying != snap.isPlaying ||
            lastDiscordDurationMs != durationMs
        if (!shouldPublish) return
        forceDiscordSync = false
        lastDiscordSongId = song.videoId
        lastDiscordPlaying = snap.isPlaying
        lastDiscordDurationMs = durationMs
        val posMs = snap.positionMs.coerceAtLeast(0L)
        val playing = snap.isPlaying
        discordActions.trySend {
            bridge.updatePresence(
                song = song,
                isPlaying = playing,
                positionMs = posMs,
                durationMs = durationMs,
            )
        }
    }

    private suspend fun resolvePlaybackStream(song: Song): ResolvedStream {
        if (song.videoId.startsWith("webdav:") || song.playbackSourceId == DesktopWebDavClient.BROWSE_ID) {
            val targetUrl = song.localUri ?: song.localPath
            if (!targetUrl.isNullOrBlank()) {
                val auth = DesktopWebDavClient.basicAuthHeader(
                    username = settings.webdavUsername.value,
                    password = settings.webdavPassword.value,
                )
                val headers = if (auth.isNotBlank()) mapOf("Authorization" to auth) else emptyMap()
                return ResolvedStream(url = targetUrl, headers = headers)
            }
        }
        val rawLocal = song.localPath ?: song.localUri
        if (rawLocal != null && rawLocal.startsWith("smb://", ignoreCase = true)) {
            val host = settings.smbHost.value
            val share = settings.smbShare.value
            if (host.isNotBlank() && share.isNotBlank()) {
                val (_, port) = DesktopSmbClient.splitHostPort(host)
                val prefix = "smb://${host.substringBefore('/')}/${share.trim('/')}/"
                val relPath = rawLocal.removePrefix(prefix).substringAfter("$share/", rawLocal.substringAfterLast('/'))
                val proxiedUrl = smbProxy.registerTarget(
                    host = host,
                    port = port,
                    share = share,
                    path = relPath,
                    username = settings.smbUsername.value,
                    password = settings.smbPassword.value,
                )
                return ResolvedStream(url = proxiedUrl)
            }
        }
        return resolveStream(song)
    }

    private fun applyRemotePartyPlayback(pb: com.music.bitchord.data.listentogether.PartyPlayback) {
        if (!party.value.inParty) return
        val remoteTrack = pb.track ?: return
        if (pb.seq <= lastAppliedPartySeq) return
        lastAppliedPartySeq = pb.seq
        val current = _currentSong.value
        val targetPos = listenTogetherClient.partyPositionMs() ?: pb.positionMs
        suppressPartyPublish = true
        try {
            if (current?.videoId != remoteTrack.videoId) {
                val song = Song(
                    videoId = remoteTrack.videoId,
                    title = remoteTrack.title.ifBlank { "Party Track" },
                    artist = remoteTrack.artist,
                    thumbnailUrl = remoteTrack.thumbnailUrl,
                    playbackSource = "Listen Together",
                )
                playSong(song)
                if (!pb.isPlaying) {
                    engine.setPlaying(false)
                }
                if (targetPos > 1_500L) {
                    engine.seekMs(targetPos)
                }
            } else {
                if (pb.isPlaying != engine.state.value.isPlaying) {
                    engine.setPlaying(pb.isPlaying)
                }
                val drift = kotlin.math.abs(engine.state.value.positionMs - targetPos)
                if (drift > PARTY_SEEK_DRIFT_MS) {
                    engine.seekMs(targetPos)
                }
            }
        } finally {
            suppressPartyPublish = false
        }
    }

    private fun defaultPartyDisplayName(): String =
        account.value?.name?.takeIf { it.isNotBlank() }
            ?: activeSession.value?.name?.takeIf { it.isNotBlank() }
            ?: System.getProperty("user.name")?.trim()?.takeIf { it.isNotBlank() }
            ?: "Desktop Listener"

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        playbackTracker.onPlaybackFinished((engine.state.value.positionMs / 1_000L).coerceAtLeast(0L))
        playbackTracker.close()
        autoplayJob?.cancel()
        topPicksJob?.cancel()
        flushListeningSegment(forceCountPlay = false, resetTrack = true)
        trackLoadJob?.cancel()
        versionSwitchJob?.cancel()
        energyPulseJob?.cancel()
        _audioEnergy.value = 0f
        homeLoadJob?.cancel()
        exploreLoadJob?.cancel()
        exploreArtworkJob?.cancel()
        mixesLoadJob?.cancel()
        libraryLoadJob?.cancel()
        localScanJob?.cancel()
        webdavLoadJob?.cancel()
        smbLoadJob?.cancel()
        updateCheckJob?.cancel()
        detailLoadJobs.values.forEach { it.cancel() }
        detailLoadJobs.clear()
        suggestJob?.cancel()
        searchJob?.cancel()
        lyricsController.close()
        discordActions.close()
        discordWorkerJob?.cancel()
        runCatching { activeMediaKeysBridge?.close() }
        activeMediaKeysBridge = null
        runCatching { discordPresence?.clearPresence() }
        runCatching { discordPresence?.close() }
        runCatching { smbProxy.close() }
        runCatching { connectManager?.stop() }
        runCatching { listenTogetherClient.close() }
        runCatching { videoController.shutdown() }
        ownedScope?.cancel()
    }

    private fun searchResultKey(row: SearchResult): String = when (row) {
        is SearchResult.TopTrack -> "v:${row.song.videoId}"
        is SearchResult.Track -> "v:${row.song.videoId}"
        is SearchResult.Browse -> "b:${row.item.browseId}"
    }

    private fun inferBrowseType(browseId: String): BrowseType = when {
        browseId.startsWith("UC") -> BrowseType.ARTIST
        browseId.startsWith("MPREb") || browseId.startsWith("VLOLAK") || browseId.startsWith("OLAK") ->
            BrowseType.ALBUM
        browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") ||
            DesktopLocalPlaylist.isLocalBrowseId(browseId) ->
            BrowseType.PLAYLIST
        else -> BrowseType.OTHER
    }

    private companion object {
        const val DEFAULT_SEARCH_DEBOUNCE_MS = 220L
        const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L
        const val PLAY_COUNT_THRESHOLD_MS = 30_000L
        const val MIN_EOF_PLAY_MS = 5_000L
        const val MAX_SEGMENT_MS = 3_600_000L
        const val PARTY_SEEK_DRIFT_MS = 2_500L
        const val EXPLORE_ARTWORK_CONCURRENCY = 4
        const val AUDIO_ENERGY_INTERVAL_MS = 80L
        const val HOME_AUTO_SYNC_INTERVAL_MS = 180_000L
        const val AUTOPLAY_PREFETCH_THRESHOLD = 2
        const val MAX_AUTOPLAY_BATCH = 10
        const val MAX_RECENT_AUTOPLAY_IDS = 100
        val YT_VIDEO_ID_REGEX = Regex("""[A-Za-z0-9_-]{11}""")

        suspend fun defaultStreamResolver(song: Song): ResolvedStream {
            val local = song.localPath ?: song.localUri
            if (!local.isNullOrBlank()) {
                return ResolvedStream(url = local)
            }
            DesktopSourceRuntime.resolveForSong(
                song = song,
                maxKbps = StreamResolver.maxKbps(),
            )?.let { resolved ->
                TrackLog.i(
                    "DesktopSources",
                    "Resolved '${song.title}' via ${resolved.sourceName} (${resolved.stream.qualityLabel})",
                )
                return ResolvedStream(
                    url = resolved.stream.url,
                    headers = resolved.stream.headers,
                )
            }
            val url = StreamResolver.resolve(song.videoId)
            return ResolvedStream(url = url, headers = StreamResolver.mediaHeadersFor(url))
        }
    }
}
