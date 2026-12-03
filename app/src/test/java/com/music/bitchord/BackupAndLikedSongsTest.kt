package com.music.bitchord

import com.music.bitchord.data.LikedSongsBacking
import com.music.bitchord.data.LikedSongsEngine
import com.music.bitchord.data.isDeviceOnlyFile
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.Backup
import com.music.bitchord.download.PlaylistSync
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAndLikedSongsTest {

    private class MemoryBacking : LikedSongsBacking {
        var raw: String? = null
        override fun read(): String? = raw
        override fun write(raw: String) {
            this.raw = raw
        }
    }

    private fun ytSong(id: String, title: String = "Track $id") = Song(
        videoId = id,
        title = title,
        artist = "Artist $id",
        thumbnailUrl = "https://example.com/$id.jpg",
    )

    @Test
    fun `backup suggested filename uses openchord prefix and iso date`() {
        val name = Backup.suggestedName()
        assertTrue("Expected openchord-backup filename, got $name", name.matches(Regex("""^openchord-backup-\d{4}-\d{2}-\d{2}\.json$""")))
    }

    @Test
    fun `likes persist across restart when signed out and flush once signed in`() = runBlocking {
        val backing = MemoryBacking()
        val firstRun = LikedSongsEngine(backing)
        val song = ytSong("vid1", "Midnight Signal")

        firstRun.recordRating(song.videoId, LikeStatus.LIKE, song, queueForAccountSync = true)
        assertEquals(LikeStatus.LIKE, firstRun.localRatingOf("vid1"))
        assertEquals(listOf(song.videoId), firstRun.likedSongs.value.map { it.videoId })
        assertEquals(LikeStatus.LIKE, firstRun.pendingSync.value["vid1"])

        // Simulate app restart while still signed out or offline.
        val restarted = LikedSongsEngine(backing)
        assertEquals(LikeStatus.LIKE, restarted.localRatingOf("vid1"))
        assertEquals(listOf("vid1"), restarted.likedSongs.value.map { it.videoId })
        assertEquals(LikeStatus.LIKE, restarted.pendingSync.value["vid1"])

        // Offline failure keeps the pending sync entry without losing local like.
        val syncedOffline = restarted.flushPending(
            canSyncRemote = { true },
            rateRemote = { _, _ -> Result.failure(RuntimeException("offline")) },
        )
        assertEquals(0, syncedOffline)
        assertEquals(LikeStatus.LIKE, restarted.localRatingOf("vid1"))
        assertEquals(LikeStatus.LIKE, restarted.pendingSync.value["vid1"])

        // Reconnect / sign-in flushes pending ratings to YouTube.
        val sent = mutableListOf<Pair<String, LikeStatus>>()
        val syncedOnline = restarted.flushPending(
            canSyncRemote = { true },
            rateRemote = { id, status ->
                sent += id to status
                Result.success(Unit)
            },
        )
        assertEquals(1, syncedOnline)
        assertEquals(listOf("vid1" to LikeStatus.LIKE), sent)
        assertTrue(restarted.pendingSync.value.isEmpty())
        assertEquals(LikeStatus.LIKE, restarted.localRatingOf("vid1"))
    }

    @Test
    fun `clearSyncedOnAccountChange drops synced hearts but keeps pending ratings`() {
        val backing = MemoryBacking()
        val engine = LikedSongsEngine(backing)
        val syncedSong = ytSong("synced1")
        val pendingSong = ytSong("pending1")

        engine.recordRating(syncedSong.videoId, LikeStatus.LIKE, syncedSong, queueForAccountSync = false)
        engine.recordRating(pendingSong.videoId, LikeStatus.LIKE, pendingSong, queueForAccountSync = true)

        engine.clearSyncedOnAccountChange()

        assertEquals(null, engine.localRatingOf("synced1"))
        assertEquals(LikeStatus.LIKE, engine.localRatingOf("pending1"))
        assertEquals(listOf("pending1"), engine.likedSongs.value.map { it.videoId })
    }

    @Test
    fun `mergeLikedSongs combines local likes and excludes pending unlikes`() {
        val localA = ytSong("localA")
        val cloudB = ytSong("cloudB")
        val cloudUnliked = ytSong("cloudUnliked")

        val merged = PlaylistSync.mergeLikedSongs(
            cloudSongs = listOf(cloudB, cloudUnliked),
            localLiked = listOf(localA),
            localRatings = mapOf(
                "localA" to LikeStatus.LIKE,
                "cloudUnliked" to LikeStatus.INDIFFERENT,
            ),
        )

        assertEquals(listOf("localA", "cloudB"), merged.map { it.videoId })
    }

    @Test
    fun `isDeviceOnlyFile distinguishes local files from downloaded youtube tracks`() {
        val localMp3 = Song(
            videoId = "content://media/external/audio/media/42",
            title = "Local",
            artist = "Artist",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/42",
        )
        val downloadedYt = Song(
            videoId = "dQw4w9WgXcQ",
            title = "Downloaded YT",
            artist = "Artist",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/99",
        )
        val streamingYt = ytSong("abc123")

        assertTrue(localMp3.isDeviceOnlyFile)
        assertFalse(downloadedYt.isDeviceOnlyFile)
        assertFalse(streamingYt.isDeviceOnlyFile)
    }
}
