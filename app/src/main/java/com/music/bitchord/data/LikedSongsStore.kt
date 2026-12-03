// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * True when [this] is an audio file from device storage with no YouTube identity behind it.
 *
 * Downloaded YouTube tracks carry a [Song.localUri] alongside their real YouTube `videoId`, so
 * checking [Song.localUri] alone cannot distinguish a local MP3 from an offline YouTube track.
 */
val Song.isDeviceOnlyFile: Boolean
    get() = localUri != null && (videoId == localUri || "://" in videoId || videoId.startsWith("local:"))

@Serializable
internal data class StoredLikedSong(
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
internal data class LikedSongsSnapshot(
    val likedSongs: List<StoredLikedSong> = emptyList(),
    val localRatings: Map<String, String> = emptyMap(),
    val pendingSync: Map<String, String> = emptyMap(),
)

interface LikedSongsBacking {
    fun read(): String?
    fun write(raw: String)
}

/**
 * Persistent local store and offline sync queue for liked tracks.
 *
 * Ratings always succeed locally regardless of sign-in or network state:
 * - [likedSongs] holds metadata for liked tracks (newest first), allowing "Download liked songs"
 *   and the UI to work completely offline or without a signed-in account.
 * - [localRatings] remembers explicit ratings across process restarts even when offline.
 * - [pendingSync] tracks rating changes not yet acknowledged by YouTube Music so they can be
 *   flushed automatically once the user is both signed in and online.
 */
class LikedSongsEngine(
    private val backing: LikedSongsBacking,
) {
    private val lock = Any()
    private val syncMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private val _likedSongs = MutableStateFlow<List<Song>>(emptyList())
    val likedSongs: StateFlow<List<Song>> = _likedSongs.asStateFlow()

    private val _localRatings = MutableStateFlow<Map<String, LikeStatus>>(emptyMap())
    val localRatings: StateFlow<Map<String, LikeStatus>> = _localRatings.asStateFlow()

    private val _pendingSync = MutableStateFlow<Map<String, LikeStatus>>(emptyMap())
    val pendingSync: StateFlow<Map<String, LikeStatus>> = _pendingSync.asStateFlow()

    private var songsState: List<StoredLikedSong> = emptyList()
    private var ratingsState: LinkedHashMap<String, LikeStatus> = linkedMapOf()
    private var pendingState: LinkedHashMap<String, LikeStatus> = linkedMapOf()

    init {
        load()
    }

    private fun load() {
        val raw = backing.read() ?: return
        val snapshot = runCatching {
            json.decodeFromString(LikedSongsSnapshot.serializer(), raw)
        }.getOrNull() ?: return

        synchronized(lock) {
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
    }

    fun localRatingOf(videoId: String): LikeStatus? = _localRatings.value[videoId]

    fun recordRating(
        videoId: String,
        status: LikeStatus,
        song: Song? = null,
        queueForAccountSync: Boolean = true,
    ) {
        synchronized(lock) {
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
    }

    fun markSynced(videoId: String, status: LikeStatus) {
        synchronized(lock) {
            if (pendingState[videoId] == status) {
                pendingState.remove(videoId)
                publishAndPersistLocked()
            }
        }
    }

    /**
     * Drops synced account ratings during an explicit sign-out or account switch while retaining
     * any ratings still waiting to sync.
     */
    fun clearSyncedOnAccountChange() {
        synchronized(lock) {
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
    }

    suspend fun flushPending(
        canSyncRemote: () -> Boolean,
        rateRemote: suspend (String, LikeStatus) -> Result<Unit>,
        onUnlikedRemote: suspend (String) -> Unit = {},
    ): Int {
        if (!canSyncRemote()) return 0
        return syncMutex.withLock {
            if (!canSyncRemote()) return@withLock 0
            val snapshot = synchronized(lock) { pendingState.entries.map { it.key to it.value } }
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
        backing.write(encoded)
    }

    private fun parseStatus(raw: String): LikeStatus? =
        LikeStatus.entries.firstOrNull { it.name == raw }
}

/**
 * Application-wide persistent local store & offline-sync queue for liked tracks.
 */
object LikedSongsStore {
    private const val PREF_NAME = "openchord_liked_songs"
    private const val KEY_SNAPSHOT = "liked_songs_snapshot_v1"

    @Volatile
    private var engine: LikedSongsEngine? = null

    private val _likedSongs = MutableStateFlow<List<Song>>(emptyList())
    val likedSongs: StateFlow<List<Song>> = _likedSongs.asStateFlow()

    private val _localRatings = MutableStateFlow<Map<String, LikeStatus>>(emptyMap())
    val localRatings: StateFlow<Map<String, LikeStatus>> = _localRatings.asStateFlow()

    private val _pendingSync = MutableStateFlow<Map<String, LikeStatus>>(emptyMap())
    val pendingSync: StateFlow<Map<String, LikeStatus>> = _pendingSync.asStateFlow()

    fun init(context: Context) {
        if (engine != null) return
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val instance = LikedSongsEngine(PrefsBacking(prefs))
        engine = instance
        syncSnapshots(instance)
        seedToLikeState(onlyPending = false)
    }

    private fun syncSnapshots(instance: LikedSongsEngine) {
        _likedSongs.value = instance.likedSongs.value
        _localRatings.value = instance.localRatings.value
        _pendingSync.value = instance.pendingSync.value
    }

    fun seedToLikeState(onlyPending: Boolean = false) {
        val source = if (onlyPending) _pendingSync.value else _localRatings.value
        source.forEach { (videoId, status) ->
            LikeState.set(videoId, status)
        }
    }

    fun localRatingOf(videoId: String): LikeStatus? =
        engine?.localRatingOf(videoId) ?: _localRatings.value[videoId]

    fun recordRating(
        videoId: String,
        status: LikeStatus,
        song: Song? = null,
        queueForAccountSync: Boolean = true,
    ) {
        val currentEngine = engine
        if (currentEngine != null) {
            currentEngine.recordRating(videoId, status, song, queueForAccountSync)
            syncSnapshots(currentEngine)
        } else {
            _localRatings.value += (videoId to status)
            if (status == LikeStatus.LIKE && song != null) {
                _likedSongs.value = listOf(song) + _likedSongs.value.filterNot { it.videoId == videoId }
            } else if (status != LikeStatus.LIKE) {
                _likedSongs.value = _likedSongs.value.filterNot { it.videoId == videoId }
            }
            if (queueForAccountSync) {
                _pendingSync.value += (videoId to status)
            } else {
                _pendingSync.value -= videoId
            }
        }
        LikeState.set(videoId, status)
    }

    fun markSynced(videoId: String, status: LikeStatus) {
        val currentEngine = engine
        if (currentEngine != null) {
            currentEngine.markSynced(videoId, status)
            syncSnapshots(currentEngine)
        } else {
            if (_pendingSync.value[videoId] == status) {
                _pendingSync.value -= videoId
            }
        }
    }

    fun clearSyncedOnAccountChange() {
        val currentEngine = engine
        if (currentEngine != null) {
            currentEngine.clearSyncedOnAccountChange()
            syncSnapshots(currentEngine)
        }
        seedToLikeState(onlyPending = true)
    }

    suspend fun flushPending(
        canSyncRemote: () -> Boolean,
        rateRemote: suspend (String, LikeStatus) -> Result<Unit> = { id, status -> YtMusicRepository.rate(id, status) },
        onUnlikedRemote: suspend (String) -> Unit = {},
    ): Int {
        val currentEngine = engine ?: return 0
        val count = currentEngine.flushPending(canSyncRemote, rateRemote, onUnlikedRemote)
        syncSnapshots(currentEngine)
        return count
    }

    private class PrefsBacking(private val prefs: SharedPreferences) : LikedSongsBacking {
        override fun read(): String? = prefs.getString(KEY_SNAPSHOT, null)
        override fun write(raw: String) {
            prefs.edit().putString(KEY_SNAPSHOT, raw).apply()
        }
    }
}
