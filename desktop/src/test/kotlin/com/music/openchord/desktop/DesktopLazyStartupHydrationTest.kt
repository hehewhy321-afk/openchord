package com.music.openchord.desktop

import com.music.bitchord.data.LikeState
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.builtin.SharedSourceKind
import com.music.openchord.desktop.auth.DesktopAccountSession
import com.music.openchord.desktop.auth.DesktopAuthStore
import com.music.openchord.desktop.platform.DesktopDownloadsManager
import com.music.openchord.desktop.platform.DesktopLikesStore
import com.music.openchord.desktop.platform.DesktopListeningStats
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopSourceRuntime
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopLazyStartupHydrationTest {

    private lateinit var tempDir: Path

    @Before
    fun setUp() {
        LikeState.clear()
        tempDir = Files.createTempDirectory("openchord-lazy-startup-test")
    }

    @After
    fun tearDown() {
        LikeState.clear()
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun `deferLoad skips synchronous disk reads at construction and hydrates cleanly on IO`() {
        val authFile = tempDir.resolve("auth.json")
        val likesFile = tempDir.resolve("likes.json")
        val downloadsDir = tempDir.resolve("downloads")
        val indexFile = downloadsDir.resolve("index.json")
        val listeningDir = tempDir.resolve("listening")
        val settingsFile = tempDir.resolve("settings.json")

        // Seed persisted data across all stores.
        val seedAuth = DesktopAuthStore(authFile)
        seedAuth.saveAndActivate(
            DesktopAccountSession(
                accountId = "acc-1",
                name = "Test Listener",
                cookie = "SAPISID=abc123; __Secure-3PAPISID=xyz789",
            ),
        )

        val seedSong = Song(videoId = "v-lazy-1", title = "Lazy Song", artist = "Tester", thumbnailUrl = null)
        val seedLikes = DesktopLikesStore(likesFile)
        seedLikes.recordRating(seedSong.videoId, LikeStatus.LIKE, seedSong, queueForAccountSync = true)

        Files.createDirectories(downloadsDir)
        val audioFile = downloadsDir.resolve("v-lazy-1.webm")
        Files.writeString(audioFile, "fake-audio")
        Files.writeString(
            indexFile,
            """[{"videoId":"v-lazy-1","title":"Lazy Song","artist":"Tester","filePath":${Json.encodeToString(kotlinx.serialization.serializer<String>(), audioFile.toAbsolutePath().toString())},"addedAtMs":1000}]""",
        )

        val seedStats = DesktopListeningStats(listeningDir)
        val ts = LocalDate.of(2026, 12, 1).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        seedStats.recordPlay(seedSong, playedMs = 45_000L, countsAsPlay = true, timestampMs = ts)

        val seedSettings = DesktopSettingsStore(settingsFile)
        val seedSourceMgr = DesktopSourceRuntime.createManager(seedSettings)
        seedSourceMgr.setEnabled(SharedSourceKind.JIOSAAVN.name.lowercase(), false)

        // Now construct all stores with deferLoad = true (startup path): zero disk hydration yet.
        LikeState.clear()
        val deferredAuth = DesktopAuthStore(authFile, deferLoad = true)
        val deferredLikes = DesktopLikesStore(likesFile, seedLikeStateOnInit = false, deferLoad = true)
        val deferredDownloads = DesktopDownloadsManager(
            downloadsDir = downloadsDir,
            indexFile = indexFile,
            resolver = { null },
            deferLoad = true,
        )
        val deferredStats = DesktopListeningStats(listeningDir, deferLoad = true)
        val reloadedSettings = DesktopSettingsStore(settingsFile)
        val deferredSources = DesktopSourceRuntime.attach(reloadedSettings, deferLoad = true)

        assertFalse(deferredAuth.isHydrated)
        assertFalse(deferredAuth.signedIn.value)
        assertFalse(deferredLikes.isHydrated)
        assertTrue(deferredLikes.likedSongs.value.isEmpty())
        assertFalse(deferredDownloads.isHydrated)
        assertTrue(deferredDownloads.downloadedIds.value.isEmpty())
        assertFalse(deferredStats.isHydrated)
        assertEquals(0, deferredStats.snapshot.value.totalPlays)

        // Hydrate asynchronously (as Main.kt LaunchedEffect(Dispatchers.IO) does).
        deferredAuth.hydrate()
        deferredLikes.hydrate(seedLikeState = true)
        deferredDownloads.hydrate()
        deferredStats.hydrate()
        DesktopSourceRuntime.hydrate(reloadedSettings)

        assertTrue(deferredAuth.isHydrated)
        assertTrue(deferredAuth.signedIn.value)
        assertEquals("Test Listener", deferredAuth.activeSession.value?.name)

        assertTrue(deferredLikes.isHydrated)
        assertEquals(listOf("v-lazy-1"), deferredLikes.likedSongs.value.map { it.videoId })
        assertEquals(LikeStatus.LIKE, LikeState.overrides.value["v-lazy-1"])

        assertTrue(deferredDownloads.isHydrated)
        assertEquals(setOf("v-lazy-1"), deferredDownloads.downloadedIds.value)

        assertTrue(deferredStats.isHydrated)
        assertEquals(1, deferredStats.snapshot.value.totalPlays)
        assertEquals(45_000L, deferredStats.snapshot.value.totalMs)

        val jiosaavn = deferredSources.configs.value.first { it.kind == SharedSourceKind.JIOSAAVN }
        assertFalse(jiosaavn.enabled)
    }

    @Test
    fun `mutating a deferLoad store before explicit hydrate loads disk state first instead of clobbering`() {
        val likesFile = tempDir.resolve("likes-safe.json")
        val firstSong = Song(videoId = "first", title = "First", artist = "A", thumbnailUrl = null)
        val secondSong = Song(videoId = "second", title = "Second", artist = "B", thumbnailUrl = null)

        DesktopLikesStore(likesFile).recordRating(firstSong.videoId, LikeStatus.LIKE, firstSong)

        val deferred = DesktopLikesStore(likesFile, deferLoad = true)
        deferred.recordRating(secondSong.videoId, LikeStatus.LIKE, secondSong)

        assertEquals(setOf("first", "second"), deferred.likedSongs.value.map { it.videoId }.toSet())
    }
}
