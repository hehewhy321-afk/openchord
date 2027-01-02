package com.music.bitchord.data.vibe

import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class VibePromptEngineTest {

    private fun song(id: String, title: String, artist: String, duration: String = "3:30") = Song(
        videoId = id,
        title = title,
        artist = artist,
        thumbnailUrl = null,
        durationText = duration,
        fromAutoplay = false,
    )

    @Test
    fun parsesLateNightRainyUrduIndiePrompt() {
        val profile = VibePromptEngine.parsePrompt("Play late-night rainy drive Urdu indie")
        assertTrue("late-night" in profile.moods)
        assertTrue("rainy" in profile.moods)
        assertTrue("drive" in profile.moods)
        assertTrue("Urdu" in profile.languages)
        assertTrue("Indie" in profile.genres)
        assertTrue(profile.generatedTitle.contains("Urdu"))
        assertTrue(profile.searchQueries.isNotEmpty())
        assertTrue(profile.energy < 0.55f)
    }

    @Test
    fun extractsBpmEraAndArtistHints() {
        val profile = VibePromptEngine.parsePrompt("90s hip-hop gym energy 140 bpm like Eminem")
        assertEquals(140, profile.targetBpm)
        assertTrue("90s" in profile.eras)
        assertTrue("Hip-Hop" in profile.genres)
        assertTrue("workout" in profile.moods)
        assertTrue(profile.artistHints.any { it.contains("Eminem", ignoreCase = true) })
        assertTrue(profile.energy > 0.6f)
    }

    @Test
    fun blendsLibraryDeduplicatesCapsArtistAndSurvivesFailures() = runBlocking {
        val likes = listOf(
            song("lib1", "Rainy Lahore", "Urdu Indie Band"),
            song("lib2", "Unrelated Song", "Random Pop"),
        )
        val result = VibePromptEngine.generate(
            prompt = "rainy Urdu indie",
            likedSongs = likes,
            targetCount = 10,
            searchSongs = { query ->
                if (query.contains("music")) {
                    listOf(
                        song("lib1", "Rainy Lahore", "Urdu Indie Band"), // duplicate
                        song("s1", "Track 1", "Same Artist"),
                        song("s2", "Track 2", "Same Artist"),
                        song("s3", "Track 3", "Same Artist"),
                        song("s4", "Track 4", "Same Artist"), // should be capped
                        song("long1", "Hour Mix", "DJ Long", duration = "45:00"), // filtered
                        song("s5", "Fresh Track", "Other Artist"),
                    )
                } else {
                    throw RuntimeException("Transient network error")
                }
            },
            fetchRadio = { seed ->
                listOf(
                    song("r1", "Radio Gem $seed", "Radio Artist"),
                )
            },
        )

        val ids = result.tracks.map { it.song.videoId }
        assertTrue("lib1" in ids)
        assertEquals(1, ids.count { it == "lib1" })
        assertTrue("long1" !in ids)
        assertTrue(result.tracks.count { it.song.artist == "Same Artist" } <= 3)
        assertTrue("r1" in ids)
    }

    @Test
    fun prioritizesRequestedArtistWithOfCueAndAllowsMoreThanThreeTracks() = runBlocking {
        val profile = VibePromptEngine.parsePrompt("sad song of talha anjum")
        assertTrue("sad" in profile.moods)
        assertTrue(profile.artistHints.any { it.equals("talha anjum", ignoreCase = true) })
        assertTrue(profile.searchQueries.first().contains("talha anjum", ignoreCase = true))
        assertTrue(profile.generatedTitle.contains("Talha Anjum", ignoreCase = true))

        val result = VibePromptEngine.generate(
            prompt = "sad song of talha anjum",
            targetCount = 10,
            searchSongs = { q ->
                if (q.contains("talha anjum", ignoreCase = true)) {
                    listOf(
                        song("ta1", "Downers at Dusk", "Talha Anjum, Umair"),
                        song("ta2", "Gumaan", "Young Stunners, Talha Anjum"),
                        song("ta3", "Afsanay", "Talha Anjum, Talhah Yunus"),
                        song("ta4", "Secrets", "Talha Anjum"),
                        song("ta5", "Melancholy", "Talha Anjum"),
                        song("other1", "Random Sad Song", "Other Artist"),
                    )
                } else {
                    emptyList()
                }
            },
            fetchRadio = { emptyList() },
        )

        val taTracks = result.tracks.filter { it.song.artist.contains("Talha Anjum", ignoreCase = true) }
        assertEquals(5, taTracks.size)
        assertTrue(result.tracks.first().song.artist.contains("Talha Anjum", ignoreCase = true))
    }
}
