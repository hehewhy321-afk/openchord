package com.music.openchord.desktop.platform

import com.music.bitchord.data.LikeState
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class StoredLikedSong(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String? = null,
    val durationText: String? = null,
    val artistId: String? = null,
    val albumId: String? = null,
    val albumName: String? = null,
    val isVideo: Boolean = false,
    val isVideoOrigin: Boolean = isVideo,
) {
    fun toSong(): Song = Song(
        videoId = videoId,
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        durationText = durationText,
        artistId = artistId,
        albumId = albumId,
        albumName = albumName,
        isVideo = isVideo,
        isVideoOrigin = isVideoOrigin,
    )

    companion object {
        fun from(song: Song): StoredLikedSong = StoredLikedSong(
            videoId = song.videoId,
            title = song.title,
            artist = song.artist,
            thumbnailUrl = song.thumbnailUrl,
            durationText = song.durationText,
            artistId = song.artistId,
            albumId = song.albumId,
            albumName = song.albumName,
            isVideo = song.isVideo,
            isVideoOrigin = song.isVideoOrigin,
        )
    }
}

@Serializable
private data class LikedSongsSnapshot(
    val likedSongs: List<StoredLikedSong> = emptyList(),
    val localRatings: Map<String, String> = emptyMap(),
    val pendingSync: Map<String, String> = emptyMap(),
)

/**
 * JSON-backed persistent offline-first store and pending sync queue for liked tracks on Desktop.
 *
 * Matches Android's `LikedSongsEngine` / `LikedSongsStore` semantics:
 * - Ratings persist locally immediately regardless of sign-in or network connectivity.
 * - [pendingSync] holds unacknowledged rating changes until [flushPending] succeeds remotely.
 * - Updates [LikeState] so shared UI components reflect local ratings immediately.
 */
class DesktopLikesStore(
    private val file: Path,
    private val seedLikeStateOnInit: Boolean = true,
    deferLoad: Boolean = false,
) {
    private val lock = Any()
    private val syncMutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val _likedSongs = MutableStateFlow<List<Song>>(emptyList())
    val likedSongs: StateFlow<List<Song>> = _likedSongs.asStateFlow()

    private val _localRatings = MutableStateFlow<Map<String, LikeStatus>>(emptyMap())
    val localRatings: StateFlow<Map<String, LikeStatus>> = _localRatings.asStateFlow()

    private val _pendingSync = MutableStateFlow<Map<String, LikeStatus>>(emptyMap())
    val pendingSync: StateFlow<Map<String, LikeStatus>> = _pendingSync.asStateFlow()

    private var songsState: List<StoredLikedSong> = emptyList()
    private var ratingsState: LinkedHashMap<String, LikeStatus> = linkedMapOf()
    private var pendingState: LinkedHashMap<String, LikeStatus> = linkedMapOf()
    private var loaded: Boolean = !deferLoad

    init {
        if (!deferLoad) {
            load()
            if (seedLikeStateOnInit) {
                seedToLikeState(onlyPending = false)
            }
        }
    }

    /** Hydrates liked songs and ratings from disk once (safe on background IO thread). */
    fun hydrate(seedLikeState: Boolean = seedLikeStateOnInit) {
        val loadedNow = synchronized(lock) {
            if (loaded) {
                false
            } else {
                loadLocked()
                true
            }
        }
        if (loadedNow && seedLikeState) {
            seedToLikeState(onlyPending = false)
        }
    }

    internal val isHydrated: Boolean
        get() = synchronized(lock) { loaded }

    /** Seeds [LikeState] from stored local ratings (or only pending ratings when [onlyPending] is true). */
    fun seedToLikeState(onlyPending: Boolean = false) {
        val source = if (onlyPending) _pendingSync.value else _localRatings.value
        source.forEach { (videoId, status) ->
            LikeState.set(videoId, status)
        }
    }

    fun localRatingOf(videoId: String): LikeStatus? = _localRatings.value[videoId]

    fun recordRating(
        videoId: String,
        status: LikeStatus,
        song: Song? = null,
        queueForAccountSync: Boolean = true,
    ) {
        if (videoId.isBlank()) return
        synchronized(lock) {
            ensureLoadedLocked()
            ratingsState[videoId] = status
            if (status == LikeStatus.LIKE) {
                val existing = songsState.firstOrNull { it.videoId == videoId }
                val stored = song?.let(StoredLikedSong::from) ?: existing
                if (stored != null) {
                    songsState = listOf(stored) + songsState.filterNot { it.videoId == videoId }
                }
            } else {
                songsState = songsState.filterNot { it.videoId == videoId }
            }
            if (queueForAccountSync) {
                pendingState[videoId] = status
            } else {
                pendingState.remove(videoId)
            }
            publishAndPersistLocked()
        }
        LikeState.set(videoId, status)
    }

    fun markSynced(videoId: String, status: LikeStatus) {
        synchronized(lock) {
            ensureLoadedLocked()
            if (pendingState[videoId] == status) {
                pendingState.remove(videoId)
                publishAndPersistLocked()
            }
        }
    }

    /**
     * Drops synced account ratings during sign-out or account switch while keeping
     * ratings still waiting in [pendingSync].
     */
    fun clearSyncedOnAccountChange() {
        synchronized(lock) {
            ensureLoadedLocked()
            if (pendingState.isEmpty()) {
                songsState = emptyList()
                ratingsState.clear()
            } else {
                ratingsState = LinkedHashMap(pendingState)
                val keptIds = pendingState.filterValues { it == LikeStatus.LIKE }.keys
                songsState = songsState.filter { it.videoId in keptIds }
            }
            publishAndPersistLocked()
        }
        LikeState.clear()
        seedToLikeState(onlyPending = true)
    }

    suspend fun flushPending(
        canSyncRemote: () -> Boolean,
        rateRemote: suspend (String, LikeStatus) -> Result<Unit> = { id, status ->
            YtMusicRepository.rate(id, status)
        },
        onUnlikedRemote: suspend (String) -> Unit = {},
    ): Int {
        if (!canSyncRemote()) return 0
        return syncMutex.withLock {
            if (!canSyncRemote()) return@withLock 0
            val snapshot = synchronized(lock) {
                ensureLoadedLocked()
                pendingState.entries.map { it.key to it.value }
            }
            if (snapshot.isEmpty()) return@withLock 0
            var syncedCount = 0
            for ((videoId, status) in snapshot) {
                if (!canSyncRemote()) break
                val result = rateRemote(videoId, status)
                if (result.isSuccess) {
                    syncedCount++
                    markSynced(videoId, status)
                    if (status == LikeStatus.INDIFFERENT) {
                        runCatching { onUnlikedRemote(videoId) }
                    }
                }
            }
            syncedCount
        }
    }

    private fun ensureLoadedLocked() {
        if (!loaded) {
            loadLocked()
        }
    }

    private fun load() {
        synchronized(lock) {
            loadLocked()
        }
    }

    private fun loadLocked() {
        loaded = true
        if (!Files.isRegularFile(file)) return
        val raw = runCatching { Files.readString(file) }.getOrNull() ?: return
        if (raw.isBlank()) return
        val snapshot = runCatching {
            json.decodeFromString(LikedSongsSnapshot.serializer(), raw)
        }.getOrNull() ?: return

        songsState = snapshot.likedSongs.distinctBy { it.videoId }
        ratingsState = LinkedHashMap<String, LikeStatus>().apply {
            snapshot.localRatings.forEach { (id, name) ->
                parseStatus(name)?.let { put(id, it) }
            }
        }
        pendingState = LinkedHashMap<String, LikeStatus>().apply {
            snapshot.pendingSync.forEach { (id, name) ->
                parseStatus(name)?.let { put(id, it) }
            }
        }
        publishLocked()
    }

    private fun publishLocked() {
        _likedSongs.value = songsState.map(StoredLikedSong::toSong)
        _localRatings.value = ratingsState.toMap()
        _pendingSync.value = pendingState.toMap()
    }

    private fun publishAndPersistLocked() {
        publishLocked()
        val encoded = json.encodeToString(
            LikedSongsSnapshot.serializer(),
            LikedSongsSnapshot(
                likedSongs = songsState,
                localRatings = ratingsState.mapValues { it.value.name },
                pendingSync = pendingState.mapValues { it.value.name },
            ),
        )
        writeTextAtomically(file, encoded)
    }

    private fun parseStatus(raw: String): LikeStatus? =
        LikeStatus.entries.firstOrNull { it.name == raw }
}
