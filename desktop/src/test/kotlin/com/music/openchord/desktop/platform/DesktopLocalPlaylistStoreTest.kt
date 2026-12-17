package com.music.openchord.desktop.platform

import com.music.bitchord.data.model.Song
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopLocalPlaylistStoreTest {

    private lateinit var tempDir: Path
    private lateinit var storeFile: Path

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("openchord-local-playlist-test")
        storeFile = tempDir.resolve("local_playlists.json")
    }

    @After
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun `savePlaylist persists and reloads across store instances`() {
        val store = DesktopLocalPlaylistStore(storeFile)
        val created = store.savePlaylist(
            title = "Roadtrip Mix",
            songs = listOf(
                song("vid1", "Song One", "Artist A"),
                song("vid2", "Song Two", "Artist B"),
                song("vid1", "Song One Dup", "Artist A"),
            ),
        )

        assertTrue(created.browseId.startsWith(DesktopLocalPlaylist.BROWSE_ID_PREFIX))
        assertEquals("Roadtrip Mix", created.title)
        assertEquals(listOf("vid1", "vid2"), created.songs.map { it.videoId })
        assertTrue(Files.isRegularFile(storeFile))

        val reloaded = DesktopLocalPlaylistStore(storeFile)
        assertEquals(1, reloaded.playlists.value.size)
        val loaded = reloaded.getPlaylist(created.browseId)
        assertNotNull(loaded)
        assertEquals("Roadtrip Mix", loaded!!.title)
        assertEquals(listOf("vid1", "vid2"), loaded.songs.map { it.videoId })
    }

    @Test
    fun `appendSongs deduplicates by videoId and preserves existing order`() {
        val store = DesktopLocalPlaylistStore(storeFile)
        val created = store.savePlaylist(
            title = "Imports",
            songs = listOf(song("v1", "First", "Artist 1")),
        )

        val updated = store.appendSongs(
            id = created.browseId,
            songs = listOf(
                song("v1", "First Duplicate", "Artist 1"),
                song("v2", "Second", "Artist 2"),
                song("v3", "Third", "Artist 3"),
                song("v2", "Second Duplicate", "Artist 2"),
            ),
        )

        assertNotNull(updated)
        assertEquals(listOf("v1", "v2", "v3"), updated!!.songs.map { it.videoId })

        val reloaded = DesktopLocalPlaylistStore(storeFile)
        assertEquals(listOf("v1", "v2", "v3"), reloaded.getPlaylist(created.id)!!.songs.map { it.videoId })
    }

    @Test
    fun `renamePlaylist removeSong and deletePlaylist update store and disk`() {
        val store = DesktopLocalPlaylistStore(storeFile)
        val created = store.savePlaylist(
            title = "Initial Name",
            songs = listOf(
                song("a", "Track A", "Artist A"),
                song("b", "Track B", "Artist B"),
                song("c", "Track C", "Artist C"),
            ),
        )

        val renamed = store.renamePlaylist(created.browseId, "  Renamed List  ")
        assertEquals("Renamed List", renamed?.title)
        assertEquals("Renamed List", store.getPlaylist(created.id)?.title)

        val afterRemove = store.removeSong(created.browseId, song("b", "Track B", "Artist B"))
        assertEquals(listOf("a", "c"), afterRemove?.songs?.map { it.videoId })

        val reloaded = DesktopLocalPlaylistStore(storeFile)
        val loaded = reloaded.getPlaylist(created.browseId)
        assertEquals("Renamed List", loaded?.title)
        assertEquals(listOf("a", "c"), loaded?.songs?.map { it.videoId })

        assertTrue(reloaded.deletePlaylist(created.browseId))
        assertFalse(reloaded.deletePlaylist(created.browseId))
        assertNull(reloaded.getPlaylist(created.id))
        assertTrue(reloaded.playlists.value.isEmpty())

        val afterDeleteReload = DesktopLocalPlaylistStore(storeFile)
        assertTrue(afterDeleteReload.playlists.value.isEmpty())
    }

    @Test
    fun `deferLoad hydrates lazily once`() {
        val writer = DesktopLocalPlaylistStore(storeFile)
        writer.savePlaylist("Deferred", listOf(song("z1", "Lazy Song", "Artist Z")))

        val deferred = DesktopLocalPlaylistStore(storeFile, deferLoad = true)
        assertTrue(deferred.playlists.value.isEmpty())
        deferred.hydrate()
        assertEquals(1, deferred.playlists.value.size)
        assertEquals("Deferred", deferred.playlists.value.single().title)
    }

    private fun song(videoId: String, title: String, artist: String): Song = Song(
        videoId = videoId,
        title = title,
        artist = artist,
        thumbnailUrl = "https://img.example/$videoId.jpg",
    )
}
