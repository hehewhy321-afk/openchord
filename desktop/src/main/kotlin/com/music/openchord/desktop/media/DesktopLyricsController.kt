package com.music.openchord.desktop.media

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.ui.LyricsProviderState
import com.music.openchord.desktop.platform.DesktopSettingsStore
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Parameters passed to the lyrics provider fetcher used by [DesktopLyricsController]. */
data class LyricsFetchRequest(
    val song: Song,
    val durationMs: Long,
    val sources: Set<LyricsSource>,
    val order: List<LyricsSource>,
    val prioritizeSyllableSync: Boolean,
    val onSourceStarted: (LyricsSource) -> Unit,
    val onSourceResult: (LyricsSource, LyricsRepository.Result?) -> Unit,
    val onSourceCancelled: (LyricsSource) -> Unit,
)

/** Result returned by a lyrics provider batch fetch. */
data class LyricsFetchOutcome(
    val selected: LyricsRepository.Result? = null,
    val providerResults: Map<LyricsSource, LyricsRepository.Result?> = emptyMap(),
)

/**
 * Coordinates desktop lyrics fetching, per-provider state tracking, in-memory
 * per-song caching, stale request cancellation, and manual provider switching.
 */
class DesktopLyricsController(
    private val settings: DesktopSettingsStore? = null,
    externalScope: CoroutineScope? = null,
    private val fetchFromProviders: suspend (LyricsFetchRequest) -> LyricsFetchOutcome = ::defaultFetchFromProviders,
) {
    private val ownedScope: CoroutineScope? =
        if (externalScope == null) CoroutineScope(SupervisorJob() + Dispatchers.Default) else null
    private val scope: CoroutineScope = externalScope ?: ownedScope!!

    private val stateLock = Any()
    private val generationCounter = AtomicLong(0L)

    private var currentSong: Song? = null
    private var currentDurationMs: Long = 0L
    private var selectedSource: LyricsSource? = null
    private val providerResults = LinkedHashMap<LyricsSource, LyricsRepository.Result>()
    private var loadJob: Job? = null
    private val manualJobs = LinkedHashMap<LyricsSource, Job>()

    private val songCache = object : LinkedHashMap<String, CachedLyrics>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedLyrics>): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    private val _lyrics = MutableStateFlow<List<LyricLine>?>(null)
    val lyrics: StateFlow<List<LyricLine>?> = _lyrics.asStateFlow()

    private val _source = MutableStateFlow<LyricsSource?>(null)
    val source: StateFlow<LyricsSource?> = _source.asStateFlow()

    private val _providerStates = MutableStateFlow<Map<LyricsSource, LyricsProviderState>>(emptyMap())
    val providerStates: StateFlow<Map<LyricsSource, LyricsProviderState>> = _providerStates.asStateFlow()

    private val _unavailable = MutableStateFlow(false)
    val unavailable: StateFlow<Boolean> = _unavailable.asStateFlow()

    fun loadForSong(
        song: Song,
        durationMs: Long = song.durationMillis(),
        forceRefresh: Boolean = false,
    ) {
        val generation: Long
        val sourcesSnapshot: Set<LyricsSource>
        val orderSnapshot: List<LyricsSource>
        val prioritizeSyllableSync: Boolean

        synchronized(stateLock) {
            loadJob?.cancel()
            loadJob = null
            manualJobs.values.forEach { it.cancel() }
            manualJobs.clear()

            generation = generationCounter.incrementAndGet()
            currentSong = song
            currentDurationMs = durationMs
            providerResults.clear()
            selectedSource = null

            if (!forceRefresh) {
                val cached = songCache[song.videoId]
                val cacheValid = cached != null && (cached.selected != null || cached.durationMs == durationMs || durationMs <= 0L)
                if (cached != null && cacheValid) {
                    providerResults.putAll(cached.providerResults)
                    selectedSource = cached.selected?.source
                    _providerStates.value = cached.providerStates
                    _lyrics.value = cached.selected?.lines
                    _source.value = cached.selected?.source
                    _unavailable.value = cached.unavailable
                    return
                }
            }

            _lyrics.value = null
            _source.value = null
            _unavailable.value = false
            _providerStates.value = initialProviderStates()

            sourcesSnapshot = settings?.lyricsSources?.value ?: LyricsSource.offered.toSet()
            orderSnapshot = settings?.lyricsSourceOrder?.value ?: LyricsSource.offered
            prioritizeSyllableSync = settings?.prioritizeSyllableSync?.value ?: false
        }

        if (sourcesSnapshot.isEmpty()) {
            synchronized(stateLock) {
                if (generation == generationCounter.get()) {
                    _unavailable.value = true
                }
            }
            return
        }

        loadJob = scope.launch {
            val outcome = try {
                fetchFromProviders(
                    LyricsFetchRequest(
                        song = song,
                        durationMs = durationMs,
                        sources = sourcesSnapshot,
                        order = orderSnapshot,
                        prioritizeSyllableSync = prioritizeSyllableSync,
                        onSourceStarted = { provider -> onProviderStarted(generation, provider) },
                        onSourceResult = { provider, result -> onProviderFinished(generation, provider, result) },
                        onSourceCancelled = { provider -> onProviderCancelled(generation, provider) },
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                LyricsFetchOutcome()
            }

            synchronized(stateLock) {
                if (generation != generationCounter.get()) return@launch

                outcome.providerResults.forEach { (provider, res) ->
                    if (res != null && res.lines.isNotEmpty()) {
                        providerResults[provider] = res
                        _providerStates.update { it + (provider to LyricsProviderState.FOUND) }
                    } else if (_providerStates.value[provider] != LyricsProviderState.FOUND) {
                        _providerStates.update { it + (provider to LyricsProviderState.NOT_FOUND) }
                    }
                }

                val picked = selectedSource?.let { providerResults[it] }
                    ?: outcome.selected?.takeIf { it.lines.isNotEmpty() }

                if (picked != null && picked.lines.isNotEmpty()) {
                    providerResults[picked.source] = picked
                    selectedSource = picked.source
                    _providerStates.update { it + (picked.source to LyricsProviderState.FOUND) }
                    _lyrics.value = picked.lines
                    _source.value = picked.source
                    _unavailable.value = false
                } else {
                    _lyrics.value = null
                    _source.value = null
                    _unavailable.value = true
                }

                persistCacheLocked(song.videoId, durationMs, picked)
            }
        }
    }

    fun selectProvider(source: LyricsSource) {
        val song: Song
        val durationMs: Long
        val generation: Long

        synchronized(stateLock) {
            song = currentSong ?: return
            durationMs = currentDurationMs
            generation = generationCounter.get()

            when (_providerStates.value[source]) {
                LyricsProviderState.FOUND -> {
                    selectedSource = source
                    val cached = providerResults[source]
                    if (cached != null) {
                        _lyrics.value = cached.lines
                        _source.value = cached.source
                        _unavailable.value = false
                        persistCacheLocked(song.videoId, durationMs, cached)
                    }
                    return
                }
                LyricsProviderState.FETCHING -> {
                    selectedSource = source
                    return
                }
                LyricsProviderState.NOT_FOUND -> return
                LyricsProviderState.NOT_FETCHED, null -> {
                    selectedSource = source
                    if (manualJobs[source]?.isActive == true) return
                }
            }
        }

        val job = scope.launch {
            val outcome = try {
                fetchFromProviders(
                    LyricsFetchRequest(
                        song = song,
                        durationMs = durationMs,
                        sources = setOf(source),
                        order = listOf(source),
                        prioritizeSyllableSync = false,
                        onSourceStarted = { provider -> onProviderStarted(generation, provider) },
                        onSourceResult = { provider, result -> onProviderFinished(generation, provider, result) },
                        onSourceCancelled = { provider -> onProviderCancelled(generation, provider) },
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                LyricsFetchOutcome()
            }

            synchronized(stateLock) {
                if (generation != generationCounter.get()) return@launch
                manualJobs.remove(source)

                val result = (outcome.providerResults[source] ?: outcome.selected)?.takeIf { it.lines.isNotEmpty() }
                if (result != null) {
                    providerResults[source] = result
                    _providerStates.update { it + (source to LyricsProviderState.FOUND) }
                    if (selectedSource == source) {
                        _lyrics.value = result.lines
                        _source.value = result.source
                        _unavailable.value = false
                        persistCacheLocked(song.videoId, durationMs, result)
                    }
                } else {
                    _providerStates.update { it + (source to LyricsProviderState.NOT_FOUND) }
                    if (_lyrics.value == null) {
                        _unavailable.value = true
                    }
                    persistCacheLocked(song.videoId, durationMs, _source.value?.let(providerResults::get))
                }
            }
        }

        synchronized(stateLock) {
            if (generation == generationCounter.get()) {
                manualJobs[source] = job
            } else {
                job.cancel()
            }
        }
    }

    fun clear() {
        synchronized(stateLock) {
            loadJob?.cancel()
            loadJob = null
            manualJobs.values.forEach { it.cancel() }
            manualJobs.clear()
            generationCounter.incrementAndGet()
            currentSong = null
            currentDurationMs = 0L
            selectedSource = null
            providerResults.clear()
            _lyrics.value = null
            _source.value = null
            _providerStates.value = emptyMap()
            _unavailable.value = false
        }
    }

    fun close() {
        clear()
        ownedScope?.cancel()
    }

    private fun onProviderStarted(generation: Long, source: LyricsSource) {
        synchronized(stateLock) {
            if (generation != generationCounter.get()) return
            _providerStates.update { it + (source to LyricsProviderState.FETCHING) }
        }
    }

    private fun onProviderFinished(
        generation: Long,
        source: LyricsSource,
        result: LyricsRepository.Result?,
    ) {
        synchronized(stateLock) {
            if (generation != generationCounter.get()) return
            val validResult = result?.takeIf { it.lines.isNotEmpty() }
            if (validResult == null) {
                _providerStates.update { it + (source to LyricsProviderState.NOT_FOUND) }
                return
            }
            providerResults[source] = validResult
            _providerStates.update { it + (source to LyricsProviderState.FOUND) }
            if (selectedSource == source) {
                _lyrics.value = validResult.lines
                _source.value = validResult.source
                _unavailable.value = false
            }
        }
    }

    private fun onProviderCancelled(generation: Long, source: LyricsSource) {
        synchronized(stateLock) {
            if (generation != generationCounter.get()) return
            _providerStates.update { states ->
                if (states[source] == LyricsProviderState.FETCHING) {
                    states + (source to LyricsProviderState.NOT_FETCHED)
                } else {
                    states
                }
            }
        }
    }

    private fun persistCacheLocked(
        videoId: String,
        durationMs: Long,
        selected: LyricsRepository.Result?,
    ) {
        songCache[videoId] = CachedLyrics(
            durationMs = durationMs,
            selected = selected,
            providerStates = _providerStates.value,
            providerResults = providerResults.toMap(),
            unavailable = selected == null,
        )
    }

    private data class CachedLyrics(
        val durationMs: Long,
        val selected: LyricsRepository.Result?,
        val providerStates: Map<LyricsSource, LyricsProviderState>,
        val providerResults: Map<LyricsSource, LyricsRepository.Result>,
        val unavailable: Boolean,
    )

    private companion object {
        const val MAX_CACHE_ENTRIES = 50

        fun initialProviderStates(): Map<LyricsSource, LyricsProviderState> =
            LyricsSource.offered.associateWith { LyricsProviderState.NOT_FETCHED }

        suspend fun defaultFetchFromProviders(request: LyricsFetchRequest): LyricsFetchOutcome {
            val found = LyricsRepository.lyrics(
                videoId = request.song.videoId,
                title = request.song.title,
                artist = request.song.artist,
                durationMs = request.durationMs,
                album = request.song.albumName,
                sources = request.sources,
                order = request.order,
                prioritizeSyllableSync = request.prioritizeSyllableSync,
                onSourceStarted = request.onSourceStarted,
                onSourceResult = request.onSourceResult,
                onSourceCancelled = request.onSourceCancelled,
            )
            return LyricsFetchOutcome(selected = found)
        }
    }
}
