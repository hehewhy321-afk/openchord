package com.music.bitchord.data.playlist

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.data.spotify.SpotifyImportTrack
import com.music.bitchord.data.spotify.SpotifyImporter
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaylistFileImporterTest {

    @Test
    fun parsesExportifyCsvWithBomQuotesAndMsDuration() {
        val csv = "\uFEFF" +
            "Track URI,Track Name,Artist Name(s),Album Name,Track Duration (ms),ISRC\n" +
            "spotify:track:123,\"Bohemian Rhapsody - Remastered 2011\",\"Queen\",\"A Night at the Opera\",354947,GBUM71029604\n" +
            "spotify:track:456,\"Hello, \"\"World\"\"\",\"Artist A, Artist B\",\"Album, Vol. 1\",185000,US1234567890"

        val parsed = PlaylistFileImporter.parse(csv, "my_rock_mix.csv")
        assertEquals(PlaylistImportFormat.CSV, parsed.format)
        assertEquals("my_rock_mix", parsed.title)
        assertEquals(2, parsed.tracks.size)

        val t1 = parsed.tracks[0]
        assertEquals("Bohemian Rhapsody - Remastered 2011", t1.title)
        assertEquals("Queen", t1.artist)
        assertEquals("A Night at the Opera", t1.album)
        assertEquals(354, t1.durationSec)
        assertNull(t1.videoIdHint)

        val t2 = parsed.tracks[1]
        assertEquals("Hello, \"World\"", t2.title)
        assertEquals("Artist A, Artist B", t2.artist)
        assertEquals("Album, Vol. 1", t2.album)
        assertEquals(185, t2.durationSec)
    }

    @Test
    fun parsesSemicolonSoundiizCsvAndSniffsWithoutFileName() {
        val csv = """
            title;artist;album;duration;isrc
            Blinding Lights;The Weeknd;After Hours;3:20;USUG11904206
            Yellow;Coldplay;Parachutes;266;GBAYE0000267
        """.trimIndent()

        val parsed = PlaylistFileImporter.parse(csv, fileName = null)
        assertEquals(PlaylistImportFormat.CSV, parsed.format)
        assertEquals("Imported Playlist", parsed.title)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Blinding Lights", parsed.tracks[0].title)
        assertEquals("The Weeknd", parsed.tracks[0].artist)
        assertEquals("After Hours", parsed.tracks[0].album)
        assertEquals(200, parsed.tracks[0].durationSec)
        assertEquals(266, parsed.tracks[1].durationSec)
    }

    @Test
    fun parsesTsvWithMultilineQuotedCellAndSniffsTsv() {
        val tsv = "Song Name\tArtist\tAlbum\tDuration (sec)\n" +
            "\"Line 1\nLine 2\"\t\"Daft Punk\"\tDiscovery\t320\n" +
            "Supermarket\tLogic\tEverybody\t290"

        val parsed = PlaylistFileImporter.parse(tsv)
        assertEquals(PlaylistImportFormat.TSV, parsed.format)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Line 1\nLine 2", parsed.tracks[0].title)
        assertEquals("Daft Punk", parsed.tracks[0].artist)
        assertEquals(320, parsed.tracks[0].durationSec)
        // 11-char title "Supermarket" must NOT be mistaken for a YouTube videoId
        assertEquals("Supermarket", parsed.tracks[1].title)
        assertNull(parsed.tracks[1].videoIdHint)
    }

    @Test
    fun parsesYouTubeTakeoutCsvWithVideoIdsAndUrls() {
        val takeout = """
            Video ID,Playlist Video Creation Timestamp
            dQw4w9WgXcQ,2024-01-01T00:00:00Z
        """.trimIndent()
        val parsedTakeout = PlaylistFileImporter.parse(takeout, "Favorites.csv")
        assertEquals(1, parsedTakeout.tracks.size)
        assertEquals("dQw4w9WgXcQ", parsedTakeout.tracks[0].videoIdHint)

        val withUrl = """
            title,artist,url
            Numb,Linkin Park,https://music.youtube.com/watch?v=kXYiU_JCYtU&feature=share
            Short Clip,Tester,https://youtu.be/9bZkp7q19f0?si=abc
        """.trimIndent()
        val parsedUrls = PlaylistFileImporter.parse(withUrl)
        assertEquals("kXYiU_JCYtU", parsedUrls.tracks[0].videoIdHint)
        assertEquals("9bZkp7q19f0", parsedUrls.tracks[1].videoIdHint)
    }

    @Test
    fun parsesM3u8WithPlaylistTitleExtinfFilenameFallbackAndYouTubeUrls() {
        val m3u = """
            #EXTM3U
            #PLAYLIST:Late Night Drive
            #EXTINF:234,Queen - Bohemian Rhapsody
            C:\Music\Queen - Bohemian Rhapsody.mp3
            C:\Music\FLAC\01. Pink Floyd - Time.flac
            /home/user/Music/02 - Track%20Only+Mix.mp3
            #EXTINF:-1,Chill Beats
            https://www.youtube.com/watch?v=5qap5aO4i9A
            https://youtu.be/jfKfPfyJRdk
        """.trimIndent()

        val parsed = PlaylistFileImporter.parse(m3u)
        assertEquals(PlaylistImportFormat.M3U, parsed.format)
        assertEquals("Late Night Drive", parsed.title)
        assertEquals(5, parsed.tracks.size)

        assertEquals("Bohemian Rhapsody", parsed.tracks[0].title)
        assertEquals("Queen", parsed.tracks[0].artist)
        assertEquals(234, parsed.tracks[0].durationSec)

        assertEquals("Time", parsed.tracks[1].title)
        assertEquals("Pink Floyd", parsed.tracks[1].artist)

        assertEquals("Track Only+Mix", parsed.tracks[2].title)
        assertEquals("", parsed.tracks[2].artist)

        assertEquals("Chill Beats", parsed.tracks[3].title)
        assertNull(parsed.tracks[3].durationSec)
        assertEquals("5qap5aO4i9A", parsed.tracks[3].videoIdHint)

        assertEquals("jfKfPfyJRdk", parsed.tracks[4].videoIdHint)
    }

    @Test
    fun parsesPlsOutOfOrderWithFilenameFallback() {
        val pls = """
            [playlist]
            PlaylistName=Winamp Classics
            Title2=Daft Punk - Get Lucky
            Length2=369
            File2=https://music.youtube.com/watch?v=5NV6Rdv1a3I
            File1=/music/03. Coldplay - Viva La Vida.mp3
            Length1=-1
            NumberOfEntries=2
            Version=2
        """.trimIndent()

        val parsed = PlaylistFileImporter.parse(pls)
        assertEquals(PlaylistImportFormat.PLS, parsed.format)
        assertEquals("Winamp Classics", parsed.title)
        assertEquals(2, parsed.tracks.size)

        assertEquals("Viva La Vida", parsed.tracks[0].title)
        assertEquals("Coldplay", parsed.tracks[0].artist)
        assertNull(parsed.tracks[0].durationSec)

        assertEquals("Get Lucky", parsed.tracks[1].title)
        assertEquals("Daft Punk", parsed.tracks[1].artist)
        assertEquals(369, parsed.tracks[1].durationSec)
        assertEquals("5NV6Rdv1a3I", parsed.tracks[1].videoIdHint)
    }

    @Test
    fun parsesNamespacedXspfAndProtectsPlaylistTitle() {
        val xspf = """
            <?xml version="1.0" encoding="UTF-8"?>
            <playlist version="1" xmlns="http://xspf.org/ns/0/">
              <title>Indie Essentials</title>
              <trackList>
                <track>
                  <title>Do I Wanna Know?</title>
                  <creator>Arctic Monkeys</creator>
                  <album>AM</album>
                  <duration>272000</duration>
                  <location>https://www.youtube.com/watch?v=bpOSxM0rNPM</location>
                </track>
                <track>
                  <creator>Tame Impala</creator>
                  <location>/music/The Less I Know The Better.flac</location>
                </track>
              </trackList>
            </playlist>
        """.trimIndent()

        val parsed = PlaylistFileImporter.parse(xspf)
        assertEquals(PlaylistImportFormat.XSPF, parsed.format)
        assertEquals("Indie Essentials", parsed.title)
        assertEquals(2, parsed.tracks.size)

        assertEquals("Do I Wanna Know?", parsed.tracks[0].title)
        assertEquals("Arctic Monkeys", parsed.tracks[0].artist)
        assertEquals("AM", parsed.tracks[0].album)
        assertEquals(272, parsed.tracks[0].durationSec)
        assertEquals("bpOSxM0rNPM", parsed.tracks[0].videoIdHint)

        assertEquals("The Less I Know The Better", parsed.tracks[1].title)
        assertEquals("Tame Impala", parsed.tracks[1].artist)
    }

    @Test
    fun xspfDisablesXxeCompletely() {
        val secretFile = File.createTempFile("xxe_secret", ".txt").apply {
            writeText("TOP_SECRET_LEAK")
            deleteOnExit()
        }
        val uri = secretFile.toURI().toString()
        val xxePayload = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE playlist [
              <!ENTITY leak SYSTEM "$uri">
            ]>
            <playlist version="1" xmlns="http://xspf.org/ns/0/">
              <title>&leak;</title>
              <trackList>
                <track>
                  <title>&leak;</title>
                  <creator>Attacker</creator>
                </track>
              </trackList>
            </playlist>
        """.trimIndent()

        val parsed = PlaylistFileImporter.parse(xxePayload, "evil.xspf")
        assertEquals(PlaylistImportFormat.XSPF, parsed.format)
        assertFalse(parsed.title.contains("TOP_SECRET_LEAK"))
        assertTrue(parsed.tracks.none { it.title.contains("TOP_SECRET_LEAK") })
    }

    @Test
    fun parsesJsonArrayAndNestedPlaylistObject() {
        val arrayJson = """
            [
              {"title": "Starboy", "artist": "The Weeknd", "durationSec": 230},
              {"trackName": "Midnight City", "artistName": "M83", "albumName": "Hurry Up, We're Dreaming", "durationMs": 243000}
            ]
        """.trimIndent()

        val parsedArray = PlaylistFileImporter.parse(arrayJson)
        assertEquals(PlaylistImportFormat.JSON, parsedArray.format)
        assertEquals(2, parsedArray.tracks.size)
        assertEquals("Starboy", parsedArray.tracks[0].title)
        assertEquals("The Weeknd", parsedArray.tracks[0].artist)
        assertEquals(230, parsedArray.tracks[0].durationSec)
        assertEquals("Midnight City", parsedArray.tracks[1].title)
        assertEquals("M83", parsedArray.tracks[1].artist)
        assertEquals("Hurry Up, We're Dreaming", parsedArray.tracks[1].album)
        assertEquals(243, parsedArray.tracks[1].durationSec)

        val nestedJson = """
            {
              "name": "Synthwave",
              "items": [
                {
                  "track": {
                    "name": "Nightcall",
                    "artists": [{"name": "Kavinsky"}],
                    "album": {"name": "OutRun"},
                    "duration_ms": 258000,
                    "url": "https://www.youtube.com/watch?v=MV_3Dpw-BRY"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsedNested = PlaylistFileImporter.parse(nestedJson)
        assertEquals(PlaylistImportFormat.JSON, parsedNested.format)
        assertEquals("Synthwave", parsedNested.title)
        assertEquals(1, parsedNested.tracks.size)
        assertEquals("Nightcall", parsedNested.tracks[0].title)
        assertEquals("Kavinsky", parsedNested.tracks[0].artist)
        assertEquals("OutRun", parsedNested.tracks[0].album)
        assertEquals(258, parsedNested.tracks[0].durationSec)
        assertEquals("MV_3Dpw-BRY", parsedNested.tracks[0].videoIdHint)
    }

    @Test
    fun parsesTxtFormatsAndProtectsBareSongTitles() {
        val txt = """
            # My text playlist
            1. Queen - Bohemian Rhapsody
            02) Daft Punk - Instant Crush
            Yellow by Coldplay
            Stand by Me
            • Bare Song Title
            https://youtu.be/dQw4w9WgXcQ
        """.trimIndent()

        val parsed = PlaylistFileImporter.parse(txt, "roadtrip.txt")
        assertEquals(PlaylistImportFormat.TXT, parsed.format)
        assertEquals("roadtrip", parsed.title)
        assertEquals(6, parsed.tracks.size)

        assertEquals("Bohemian Rhapsody", parsed.tracks[0].title)
        assertEquals("Queen", parsed.tracks[0].artist)

        assertEquals("Instant Crush", parsed.tracks[1].title)
        assertEquals("Daft Punk", parsed.tracks[1].artist)

        assertEquals("Yellow", parsed.tracks[2].title)
        assertEquals("Coldplay", parsed.tracks[2].artist)

        // "Stand by Me" must NOT split on "by"
        assertEquals("Stand by Me", parsed.tracks[3].title)
        assertEquals("", parsed.tracks[3].artist)

        assertEquals("Bare Song Title", parsed.tracks[4].title)
        assertEquals("", parsed.tracks[4].artist)

        assertEquals("dQw4w9WgXcQ", parsed.tracks[5].videoIdHint)
    }

    @Test
    fun normalizesPackagingWhilePreservingRealTakeMarkers() {
        assertEquals(
            "Levitating",
            PlaylistFileImporter.normalizeTitleForSearch("Levitating (feat. DaBaby) [Official Music Video]"),
        )
        assertEquals(
            "Come Together",
            PlaylistFileImporter.normalizeTitleForSearch("Come Together [Remastered 2009] (Audio) - Official Video"),
        )
        assertEquals(
            "Hotel California (Live)",
            PlaylistFileImporter.normalizeTitleForSearch("Hotel California (Live) (Lyrics)"),
        )
        assertEquals(
            "Daft Punk",
            PlaylistFileImporter.normalizeArtistForSearch("Daft Punk (feat. Pharrell Williams)"),
        )
    }

    @Test
    fun relaxedAutoFindAndLanguagePreferencePickExpectedCandidate() {
        val tamilSong = Song(
            videoId = "tam1",
            title = "Munbe Vaa",
            artist = "Shreya Ghoshal, Naresh Iyer",
            thumbnailUrl = null,
            albumName = "Sillunu Oru Kaadhal",
        )
        val hindiVersion = Song(
            videoId = "hin1",
            title = "Munbe Vaa (Hindi Version)",
            artist = "Shreya Ghoshal",
            thumbnailUrl = null,
        )
        val karaoke = Song(
            videoId = "kar1",
            title = "Munbe Vaa (Karaoke)",
            artist = "Karaoke",
            thumbnailUrl = null,
        )

        val target = TrackMatcher.Target(title = "Munbe Vaa", artist = "Shreya Ghoshal")
        val langPick = PlaylistFileImporter.pickLanguageAwareBest(
            listOf(hindiVersion, tamilSong),
            target,
            cleanLang = "Tamil",
        )
        assertEquals("tam1", langPick?.videoId)

        val relaxedPick = PlaylistFileImporter.bestRelaxedMatch(
            candidates = listOf(karaoke, tamilSong),
            wantedTitle = "Munbe Vaa",
            wantedArtist = "Naresh",
            wantedAlbum = "Sillunu Oru Kaadhal",
        )
        assertNotNull(relaxedPick)
        assertEquals("tam1", relaxedPick.videoId)
    }

    @Test
    fun resolveAndAutoFindHandleEmptyListsCleanly() = runBlocking {
        var progressCalls = 0
        val emptyFileRes = PlaylistFileImporter.resolveToSongs(emptyList()) { _, _ -> progressCalls++ }
        assertTrue(emptyFileRes.first.isEmpty())
        assertTrue(emptyFileRes.second.isEmpty())
        assertEquals(0, progressCalls)

        val emptyAutoFind = PlaylistFileImporter.autoFindMissingTracks(emptyList())
        assertTrue(emptyAutoFind.first.isEmpty())
        assertTrue(emptyAutoFind.second.isEmpty())

        val emptySpotifyRes = SpotifyImporter.resolveToSongs(emptyList())
        assertTrue(emptySpotifyRes.first.isEmpty())
        assertTrue(emptySpotifyRes.second.isEmpty())

        val emptySpotifyAuto = SpotifyImporter.autoFindMissingTracks(emptyList<SpotifyImportTrack>())
        assertTrue(emptySpotifyAuto.first.isEmpty())
        assertTrue(emptySpotifyAuto.second.isEmpty())
    }
}
