package com.music.openchord.desktop

import com.music.bitchord.data.LikeState
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.HomeFeed
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.withoutRepeatsOf
import com.music.bitchord.playback.QueueWindow
import com.music.bitchord.ui.player.RepeatModes
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.PlaybackStateSnapshot
import com.music.openchord.desktop.platform.DesktopSettingsStore
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Top-level navigation destinations in the Milestone 1 desktop shell. */
enum class DesktopTab {
    HOME,
    SEARCH,
}

/** Resolved playback URL and per-track HTTP headers handed to [MpvAudioEngine]. */
data class ResolvedStream(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * Coordinates desktop Home feed, debounced Search, queue playback via [MpvAudioEngine],
 * local [LikeState] toggles, and non-crashing error/banner surfacing.
 */
class DesktopViewModel(
    val settings: DesktopSettingsStore,
    val engine: MpvAudioEngine,
    private val fetchHome: suspend () -> Result<HomeFeed> = { YtMusicRepository.home() },
    private val fetchMoreHome: suspend (String) -> Result<HomeFeed> = { token -> YtMusicRepository.moreHome(token) },
    private val fetchSearchPage: suspend (String, SearchFilter) -> Result<YtMusicRepository.SearchPage> = { q, f ->
        YtMusicRepository.searchPage(q, f, anonymous = true)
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
) {
    private val ownedScope: CoroutineScope? =
        if (externalScope == null) CoroutineScope(SupervisorJob() + Dispatchers.Default) else null
    private val scope: CoroutineScope = externalScope ?: ownedScope!!

    private val _activeTab = MutableStateFlow(DesktopTab.HOME)
    val activeTab: StateFlow<DesktopTab> = _activeTab.asStateFlow()

    // ── Home ─────────────────────────────────────────────────────────────────

    private val _homeState = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val homeState: StateFlow<UiState<List<HomeShelf>>> = _homeState.asStateFlow()

    private val _homeRefreshing = MutableStateFlow(false)
    val homeRefreshing: StateFlow<Boolean> = _homeRefreshing.asStateFlow()

    private val _homeLoadingMore = MutableStateFlow(false)
    val homeLoadingMore: StateFlow<Boolean> = _homeLoadingMore.asStateFlow()

    private var homeContinuation: String? = null
    private var homeLoadJob: Job? = null

    // ── Search ───────────────────────────────────────────────────────────────

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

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

    // ── Queue & Playback ─────────────────────────────────────────────────────

    private val queueLock = Any()
    private var queueWindow: QueueWindow? = null

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong: StateFlow<Song?> = _currentSong.asStateFlow()

    val playbackState: StateFlow<PlaybackStateSnapshot> = engine.state

    val mpvMissing: StateFlow<Boolean> = engine.state
        .map { it.mpvMissing }
        .stateIn(scope, SharingStarted.Eagerly, engine.state.value.mpvMissing)

    val likedOverrides: StateFlow<Map<String, LikeStatus>> = LikeState.overrides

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

    init {
        engine.setVolume(settings.desktopVolume.value)

        scope.launch {
            engine.trackEnded.collect { endedGeneration ->
                if (endedGeneration == loadGeneration.get()) {
                    handleTrackEnded()
                }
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
            }
        }

        if (autoLoadHome) {
            loadHome()
        }
    }

    fun selectTab(tab: DesktopTab) {
        _activeTab.value = tab
    }

    fun showMessage(message: String) {
        if (message.isNotBlank()) {
            _snackbarMessages.tryEmit(message)
        }
    }

    fun dismissError() {
        _errorBanner.value = null
    }

    // ── Home Loading ─────────────────────────────────────────────────────────

    fun loadHome() {
        homeLoadJob?.cancel()
        homeContinuation = null
        _homeState.value = UiState.Loading
        homeLoadJob = scope.launch {
            val result = fetchHome()
            _homeState.value = result.fold(
                onSuccess = { feed ->
                    homeContinuation = feed.continuation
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
        }
    }

    fun refreshHome() {
        if (_homeRefreshing.value) return
        _homeRefreshing.value = true
        scope.launch {
            try {
                fetchHome().fold(
                    onSuccess = { feed ->
                        homeContinuation = feed.continuation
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

    // ── Queue & Playback ─────────────────────────────────────────────────────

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

    fun playQueue(songs: List<Song>, startIndex: Int = 0) {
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
        startLoadingSong(snapshot[safeIndex])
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

    fun next() {
        val targetIndex = synchronized(queueLock) {
            val window = queueWindow ?: return@synchronized null
            val repeatAll = settings.repeatMode.value == RepeatModes.ALL
            val entry = window.next(repeatAll = repeatAll) ?: return@synchronized null
            _currentIndex.value = entry.canonicalIndex
            _currentSong.value = _queue.value.getOrNull(entry.canonicalIndex)
            entry.canonicalIndex
        } ?: return

        _queue.value.getOrNull(targetIndex)?.let(::startLoadingSong)
    }

    fun previous() {
        if (engine.state.value.positionMs > PREVIOUS_RESTART_THRESHOLD_MS) {
            engine.seekMs(0L)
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
            engine.seekMs(0L)
        } else {
            _queue.value.getOrNull(targetIndex)?.let(::startLoadingSong)
        }
    }

    fun togglePlayPause() {
        engine.togglePlayPause()
    }

    fun seekToMs(ms: Long) {
        engine.seekMs(ms)
    }

    fun setVolume(fraction: Float) {
        val clamped = fraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        engine.setVolume(clamped)
        settings.setDesktopVolume(clamped)
    }

    fun isLiked(videoId: String): Boolean =
        LikeState.overrides.value[videoId] == LikeStatus.LIKE

    fun toggleLike(song: Song) = toggleLike(song.videoId)

    fun toggleLike(videoId: String) {
        val nextStatus = if (isLiked(videoId)) LikeStatus.INDIFFERENT else LikeStatus.LIKE
        LikeState.set(videoId, nextStatus)
    }

    private fun handleTrackEnded() {
        val repeatMode = settings.repeatMode.value
        if (repeatMode == RepeatModes.ONE) {
            _currentSong.value?.let(::startLoadingSong)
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
        } else {
            engine.setPlaying(false)
        }
    }

    private fun startLoadingSong(song: Song) {
        val generation = loadGeneration.incrementAndGet()
        trackLoadJob?.cancel()
        _errorBanner.value = null
        trackLoadJob = scope.launch {
            try {
                val resolved = resolveStream(song)
                if (generation != loadGeneration.get()) return@launch
                engine.loadTrack(
                    generation = generation,
                    url = resolved.url,
                    headers = resolved.headers,
                    startPlaying = true,
                )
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

    fun close() {
        trackLoadJob?.cancel()
        homeLoadJob?.cancel()
        suggestJob?.cancel()
        searchJob?.cancel()
        ownedScope?.cancel()
    }

    private fun searchResultKey(row: SearchResult): String = when (row) {
        is SearchResult.TopTrack -> "v:${row.song.videoId}"
        is SearchResult.Track -> "v:${row.song.videoId}"
        is SearchResult.Browse -> "b:${row.item.browseId}"
    }

    private companion object {
        const val DEFAULT_SEARCH_DEBOUNCE_MS = 220L
        const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L

        suspend fun defaultStreamResolver(song: Song): ResolvedStream {
            val local = song.localPath ?: song.localUri
            if (!local.isNullOrBlank()) {
                return ResolvedStream(url = local)
            }
            val url = StreamResolver.resolve(song.videoId)
            return ResolvedStream(url = url, headers = StreamResolver.mediaHeadersFor(url))
        }
    }
}
