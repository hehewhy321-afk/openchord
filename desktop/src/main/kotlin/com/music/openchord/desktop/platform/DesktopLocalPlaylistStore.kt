package com.music.openchord.desktop.platform

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A locally imported or created playlist persisted under [DesktopPaths.Directories.dataDir].
 */
data class DesktopLocalPlaylist(
    val id: String,
    val title: String,
    val songs: List<Song>,
) {
    val browseId: String get() = "$BROWSE_ID_PREFIX$id"

    fun toShelfItem(): ShelfItem = ShelfItem(
        title = title,
        subtitle = if (songs.size == 1) "1 track · Local" else "${songs.size} tracks · Local",
        thumbnailUrl = songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
        videoId = null,
        browseId = browseId,
    )

    companion object {
        const val BROWSE_ID_PREFIX = "local:playlist:"

        fun isLocalBrowseId(browseId: String): Boolean = browseId.startsWith(BROWSE_ID_PREFIX)
    }
}

@Serializable
private data class StoredPlaylistArtistRef(
    val name: String,
    val browseId: String? = null,
)

@Serializable
private data class StoredPlaylistSong(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String? = null,
    val durationText: String? = null,
    val artistId: String? = null,
    val artists: List<StoredPlaylistArtistRef> = emptyList(),
    val albumId: String? = null,
    val albumName: String? = null,
    val isVideo: Boolean = false,
    val isVideoOrigin: Boolean = isVideo,
    val localUri: String? = null,
    val localPath: String? = null,
) {
    fun toSong(): Song = Song(
        videoId = videoId,
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        durationText = durationText,
        artistId = artistId,
        artists = artists.map { ArtistRef(name = it.name, browseId = it.browseId) },
        albumId = albumId,
        albumName = albumName,
        isVideo = isVideo,
        isVideoOrigin = isVideoOrigin,
        localUri = localUri,
        localPath = localPath,
    )

    companion object {
        fun from(song: Song): StoredPlaylistSong = StoredPlaylistSong(
            videoId = song.videoId,
            title = song.title,
            artist = song.artist,
            thumbnailUrl = song.thumbnailUrl,
            durationText = song.durationText,
            artistId = song.artistId,
            artists = song.artists.map { StoredPlaylistArtistRef(name = it.name, browseId = it.browseId) },
            albumId = song.albumId,
            albumName = song.albumName,
            isVideo = song.isVideo,
            isVideoOrigin = song.isVideoOrigin,
            localUri = song.localUri,
            localPath = song.localPath,
        )
    }
}

@Serializable
private data class StoredLocalPlaylist(
    val id: String,
    val title: String,
    val songs: List<StoredPlaylistSong> = emptyList(),
) {
    fun toDomain(): DesktopLocalPlaylist = DesktopLocalPlaylist(
        id = id,
        title = title,
        songs = songs.map(StoredPlaylistSong::toSong),
    )

    companion object {
        fun from(playlist: DesktopLocalPlaylist): StoredLocalPlaylist = StoredLocalPlaylist(
            id = playlist.id,
            title = playlist.title,
            songs = playlist.songs.map(StoredPlaylistSong::from),
        )
    }
}

@Serializable
private data class LocalPlaylistsSnapshot(
    val playlists: List<StoredLocalPlaylist> = emptyList(),
)

/**
 * JSON-backed persistent store for locally imported/saved desktop playlists under `local_playlists.json`.
 */
class DesktopLocalPlaylistStore(
    private val file: Path = DesktopPaths.current().dataDir.resolve("local_playlists.json"),
    deferLoad: Boolean = false,
) {
    private val lock = Any()
    private val idSeq = AtomicLong(0L)
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _playlists = MutableStateFlow<List<DesktopLocalPlaylist>>(emptyList())
    val playlists: StateFlow<List<DesktopLocalPlaylist>> = _playlists.asStateFlow()

    private var state: List<DesktopLocalPlaylist> = emptyList()
    private var loaded: Boolean = !deferLoad

    init {
        if (!deferLoad) {
            load()
        }
    }

    /** Hydrates playlists from disk once (safe to call from a background IO thread). */
    fun hydrate() {
        synchronized(lock) {
            if (!loaded) {
                loadLocked()
            }
        }
    }

    /** Reloads playlists from [file]. */
    fun load() {
        synchronized(lock) {
            loadLocked()
        }
    }

    fun savePlaylist(title: String, songs: List<Song>): DesktopLocalPlaylist {
        val cleanTitle = title.trim().ifBlank { "Imported Playlist" }
        val dedupedSongs = songs.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }
        val id = "local_pl_${System.currentTimeMillis()}_${idSeq.incrementAndGet()}"
        val playlist = DesktopLocalPlaylist(id = id, title = cleanTitle, songs = dedupedSongs)
        synchronized(lock) {
            ensureLoadedLocked()
            state = listOf(playlist) + state.filterNot { it.id == id }
            publishAndPersistLocked()
        }
        return playlist
    }

    /**
     * Appends [songs] to the playlist matching [id], deduplicating by `videoId` while preserving order.
     * Returns the updated playlist, or `null` if no matching playlist exists.
     */
    fun appendSongs(id: String, songs: List<Song>): DesktopLocalPlaylist? {
        val cleanId = normalizeId(id)
        if (cleanId.isBlank()) return null
        return synchronized(lock) {
            ensureLoadedLocked()
            val index = state.indexOfFirst { matchesId(it, id, cleanId) }
            if (index < 0) return@synchronized null
            val existing = state[index]
            val seenIds = existing.songs.mapTo(HashSet()) { it.videoId }
            val additions = songs.filter { song ->
                song.videoId.isNotBlank() && seenIds.add(song.videoId)
            }
            if (additions.isEmpty()) return@synchronized existing
            val updated = existing.copy(songs = existing.songs + additions)
            state = state.toMutableList().apply { set(index, updated) }
            publishAndPersistLocked()
            updated
        }
    }

    fun renamePlaylist(id: String, newTitle: String): DesktopLocalPlaylist? {
        val trimmed = newTitle.trim()
        if (trimmed.isBlank()) return null
        val cleanId = normalizeId(id)
        return synchronized(lock) {
            ensureLoadedLocked()
            val index = state.indexOfFirst { matchesId(it, id, cleanId) }
            if (index < 0) return@synchronized null
            val updated = state[index].copy(title = trimmed)
            state = state.toMutableList().apply { set(index, updated) }
            publishAndPersistLocked()
            updated
        }
    }

    fun removeSong(id: String, song: Song): DesktopLocalPlaylist? {
        val cleanId = normalizeId(id)
        return synchronized(lock) {
            ensureLoadedLocked()
            val index = state.indexOfFirst { matchesId(it, id, cleanId) }
            if (index < 0) return@synchronized null
            val existing = state[index]
            val removeIdx = existing.songs.indexOfFirst { it.videoId == song.videoId }
            if (removeIdx < 0) return@synchronized existing
            val updated = existing.copy(
                songs = existing.songs.filterIndexed { i, _ -> i != removeIdx },
            )
            state = state.toMutableList().apply { set(index, updated) }
            publishAndPersistLocked()
            updated
        }
    }

    fun deletePlaylist(id: String): Boolean {
        val cleanId = normalizeId(id)
        return synchronized(lock) {
            ensureLoadedLocked()
            val next = state.filterNot { matchesId(it, id, cleanId) }
            if (next.size == state.size) return@synchronized false
            state = next
            publishAndPersistLocked()
            true
        }
    }

    fun getPlaylist(id: String): DesktopLocalPlaylist? {
        val cleanId = normalizeId(id)
        return synchronized(lock) {
            ensureLoadedLocked()
            state.firstOrNull { matchesId(it, id, cleanId) }
        }
    }

    private fun ensureLoadedLocked() {
        if (!loaded) {
            loadLocked()
        }
    }

    private fun loadLocked() {
        loaded = true
        if (!Files.isRegularFile(file)) {
            state = emptyList()
            _playlists.value = emptyList()
            return
        }
        val raw = runCatching { Files.readString(file) }.getOrNull().orEmpty()
        if (raw.isBlank()) {
            state = emptyList()
            _playlists.value = emptyList()
            return
        }
        val decoded = runCatching {
            json.decodeFromString(LocalPlaylistsSnapshot.serializer(), raw)
        }.getOrNull() ?: return
        state = decoded.playlists.distinctBy { it.id }.map(StoredLocalPlaylist::toDomain)
        _playlists.value = state
    }

    private fun publishAndPersistLocked() {
        _playlists.value = state
        val payload = json.encodeToString(
            LocalPlaylistsSnapshot.serializer(),
            LocalPlaylistsSnapshot(playlists = state.map(StoredLocalPlaylist::from)),
        )
        writeTextAtomically(file, payload)
    }

    private fun normalizeId(id: String): String =
        id.trim()
            .removePrefix(DesktopLocalPlaylist.BROWSE_ID_PREFIX)
            .removePrefix("VL")

    private fun matchesId(playlist: DesktopLocalPlaylist, rawId: String, cleanId: String): Boolean =
        playlist.id == cleanId || playlist.id == rawId || playlist.browseId == rawId
}
