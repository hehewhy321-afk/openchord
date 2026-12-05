package com.music.openchord.desktop.platform

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AudioQuality
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopBackupAndStatsTest {

    private lateinit var tempDir: Path

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("openchord-backup-test")
    }

    @After
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun `suggestedName matches openchord-backup-yyyy-MM-dd json`() {
        val name = DesktopBackup.suggestedName()
        assertTrue(
            "Expected openchord-backup-yyyy-MM-dd.json, got $name",
            name.matches(Regex("""^openchord-backup-\d{4}-\d{2}-\d{2}\.json$""")),
        )
        assertEquals("openchord-backup-${LocalDate.now()}.json", name)
    }

    @Test
    fun `DesktopListeningStats records monthly StoredBucket JSON files and persists across reloads`() {
        val statsDir = tempDir.resolve("listening")
        val stats = DesktopListeningStats(statsDir)

        val decTimestamp = LocalDate.of(2026, 12, 5)
            .atTime(14, 30)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val song = Song(
            videoId = "abc123",
            title = "Neon Drift",
            artist = "Synth Pilot feat. Guest",
            thumbnailUrl = "https://example.com/art.jpg",
            artistId = "UC_ARTIST",
            albumId = "MPREb_ALBUM",
            albumName = "Night Run",
        )

        stats.recordPlay(song, playedMs = 95_000L, countsAsPlay = true, timestampMs = decTimestamp)
        stats.recordPlay(song, playedMs = 30_000L, countsAsPlay = false, timestampMs = decTimestamp + 1000L)

        val bucketFile = statsDir.resolve("2026-12.json")
        assertTrue(Files.isRegularFile(bucketFile))

        val rawBuckets = DesktopListeningStats(statsDir).exportAllRaw()
        assertEquals(1, rawBuckets.size)
        val obj = rawBuckets.single().jsonObject
        assertEquals(1, obj["version"]!!.jsonPrimitive.int)
        assertEquals("2026-12", obj["month"]!!.jsonPrimitive.content)

        val track = obj["tracks"]!!.jsonArray.single().jsonObject
        assertEquals("abc123", track["id"]!!.jsonPrimitive.content)
        assertEquals(125_000L, track["ms"]!!.jsonPrimitive.long)
        assertEquals(1, track["plays"]!!.jsonPrimitive.int)

        val artist = obj["artists"]!!.jsonArray.single().jsonObject
        assertEquals("Synth Pilot", artist["name"]!!.jsonPrimitive.content)
        assertEquals(125_000L, artist["ms"]!!.jsonPrimitive.long)

        val album = obj["albums"]!!.jsonArray.single().jsonObject
        assertEquals("Night Run", album["name"]!!.jsonPrimitive.content)
        assertEquals(125_000L, album["ms"]!!.jsonPrimitive.long)

        val hours = obj["hours"]!!.jsonArray
        assertEquals(24, hours.size)
        assertEquals(125_000L, hours[14].jsonPrimitive.long)
    }

    @Test
    fun `Android BackupFile import and export round-trips unknown Android prefs and listening buckets losslessly`() {
        val settingsFile = tempDir.resolve("settings.json")
        val statsDir = tempDir.resolve("listening")
        val backupIn = tempDir.resolve("android-backup.json")
        val backupOut = tempDir.resolve("desktop-export.json")

        val androidBackupJson = """
            {
              "app": "bitchord",
              "version": 1,
              "versionName": "2.4.0-android",
              "exportedAt": "2026-12-01T08:00:00Z",
              "settings": {
                "audio_quality_wifi": { "type": "string", "value": "HIGH", "values": [] },
                "hide_nav_bar_in_player": { "type": "bool", "value": "true", "values": [] },
                "bit_perfect_mode": { "type": "string", "value": "USB_DIRECT", "values": [] },
                "android_int_flag": { "type": "int", "value": "77", "values": [] },
                "android_str_set": { "type": "stringSet", "value": null, "values": ["x", "y"] }
              },
              "listening": [
                {
                  "version": 1,
                  "month": "2026-11",
                  "android_unknown_root": "preserve-me",
                  "tracks": [
                    {
                      "id": "track_android",
                      "title": "Android Track",
                      "artist": "Mobile Artist",
                      "ms": 180000,
                      "plays": 3,
                      "last": 1790000000000,
                      "unknown_track_nested": { "gain": -2.5 },
                      "days": {
                        "2026-11-10": { "ms": 180000, "plays": 3 }
                      }
                    }
                  ],
                  "artists": [],
                  "albums": [],
                  "hours": [0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,180000,0,0,0],
                  "days": { "10": 180000 },
                  "trackDays": {
                    "2026-11-10": { "ms": 180000, "plays": 3 }
                  }
                }
              ]
            }
        """.trimIndent()
        Files.writeString(backupIn, androidBackupJson)

        val settings = DesktopSettingsStore(settingsFile)
        val stats = DesktopListeningStats(statsDir)

        val summary = DesktopBackup.importFrom(backupIn, settings, stats)
        assertEquals(1, summary.months)
        assertEquals(5, summary.settings)
        assertEquals("2.4.0-android", summary.from)
        assertEquals("2026-12-01T08:00:00Z", summary.at)

        assertEquals(AudioQuality.HIGH, settings.audioQualityWifi.value)
        assertTrue(settings.hideNavBarInPlayer.value)

        // Update a desktop setting & record a new month play on desktop.
        settings.setDesktopVolume(0.42f)
        val decTs = LocalDate.of(2026, 12, 4)
            .atTime(9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        stats.recordPlay(
            Song(videoId = "desk1", title = "Desktop Song", artist = "Desk Artist", thumbnailUrl = null),
            playedMs = 60_000L,
            countsAsPlay = true,
            timestampMs = decTs,
        )

        DesktopBackup.exportTo(backupOut, settings, stats)
        val exportedJson = Json.parseToJsonElement(Files.readString(backupOut)).jsonObject

        assertEquals("bitchord", exportedJson["app"]!!.jsonPrimitive.content)
        assertEquals(1, exportedJson["version"]!!.jsonPrimitive.int)

        val exportedSettings = exportedJson["settings"]!!.jsonObject
        assertEquals("USB_DIRECT", exportedSettings["bit_perfect_mode"]!!.jsonObject["value"]!!.jsonPrimitive.content)
        assertEquals("77", exportedSettings["android_int_flag"]!!.jsonObject["value"]!!.jsonPrimitive.content)
        assertEquals(
            listOf("x", "y"),
            exportedSettings["android_str_set"]!!.jsonObject["values"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
        assertEquals("0.42", exportedSettings["desktop_volume"]!!.jsonObject["value"]!!.jsonPrimitive.content)

        val exportedListening = exportedJson["listening"]!!.jsonArray
        assertEquals(2, exportedListening.size)
        val novBucket = exportedListening.first { it.jsonObject["month"]!!.jsonPrimitive.content == "2026-11" }.jsonObject
        assertEquals("preserve-me", novBucket["android_unknown_root"]!!.jsonPrimitive.content)
        val novTrack = novBucket["tracks"]!!.jsonArray.single().jsonObject
        assertEquals(
            -2.5,
            novTrack["unknown_track_nested"]!!.jsonObject["gain"]!!.jsonPrimitive.content.toDouble(),
            0.0001,
        )
        assertTrue(novBucket.containsKey("trackDays"))

        val decBucket = exportedListening.first { it.jsonObject["month"]!!.jsonPrimitive.content == "2026-12" }.jsonObject
        assertEquals("desk1", decBucket["tracks"]!!.jsonArray.single().jsonObject["id"]!!.jsonPrimitive.content)
    }

    @Test
    fun `importFrom rejects wrong app tag, newer schema version, and corrupt json without touching existing state`() {
        val settingsFile = tempDir.resolve("settings.json")
        val statsDir = tempDir.resolve("listening")
        val settings = DesktopSettingsStore(settingsFile)
        val stats = DesktopListeningStats(statsDir)

        settings.setAutoplay(false)
        val ts = LocalDate.of(2026, 12, 1).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        stats.recordPlay(Song("keep1", "Keep", "Artist", null), playedMs = 10_000L, countsAsPlay = true, timestampMs = ts)

        val wrongApp = tempDir.resolve("wrong-app.json")
        Files.writeString(wrongApp, """{"app":"other","version":1,"settings":{"autoplay":{"type":"bool","value":"true"}},"listening":[]}""")
        val wrongAppErr = runCatching { DesktopBackup.importFrom(wrongApp, settings, stats) }.exceptionOrNull()
        assertTrue(wrongAppErr is IllegalArgumentException)

        val newerVersion = tempDir.resolve("newer.json")
        Files.writeString(newerVersion, """{"app":"bitchord","version":99,"settings":{"autoplay":{"type":"bool","value":"true"}},"listening":[]}""")
        val newerVersionErr = runCatching { DesktopBackup.importFrom(newerVersion, settings, stats) }.exceptionOrNull()
        assertTrue(newerVersionErr is IllegalArgumentException)

        val corrupt = tempDir.resolve("corrupt.json")
        Files.writeString(corrupt, "{not valid json")
        val corruptErr = runCatching { DesktopBackup.importFrom(corrupt, settings, stats) }.exceptionOrNull()
        assertFalse(corruptErr == null)

        // Existing state remains completely untouched
        assertFalse(settings.autoplay.value)
        assertEquals(1, stats.exportAllRaw().size)
    }

    @Test
    fun `importFrom populates Replay snapshot with top tracks, artists, albums, and playable songs`() {
        val settingsFile = tempDir.resolve("settings.json")
        val statsDir = tempDir.resolve("listening")
        val backupIn = tempDir.resolve("mobile-backup.json")
        val mobileJson = """
            {
              "app": "bitchord",
              "version": 1,
              "versionName": "1.10.5",
              "exportedAt": "2026-12-05T12:00:00Z",
              "settings": {
                "autoplay": { "type": "bool", "value": "true", "values": [] }
              },
              "listening": [
                {
                  "version": 1,
                  "month": "2026-12",
                  "tracks": [
                    {
                      "id": "yt-track-1",
                      "title": "Midnight Signal",
                      "artist": "Solaris",
                      "album": "Night Waves",
                      "albumId": "MPREb_1",
                      "artistId": "UC_1",
                      "art": "https://example.com/art1.jpg",
                      "ms": 240000,
                      "plays": 4,
                      "last": 1795000000000
                    },
                    {
                      "id": "yt-track-2",
                      "title": "Dawn Chorus",
                      "artist": "Solaris",
                      "ms": 120000,
                      "plays": 2,
                      "last": 1796000000000
                    }
                  ],
                  "artists": [],
                  "albums": []
                }
              ]
            }
        """.trimIndent()
        Files.writeString(backupIn, mobileJson)

        val settings = DesktopSettingsStore(settingsFile)
        val stats = DesktopListeningStats(statsDir)
        val summary = DesktopBackup.importFrom(backupIn, settings, stats)

        assertEquals(2, summary.tracks)
        assertEquals(1, summary.artists)
        assertEquals(1, summary.albums)

        val replay = stats.snapshot.value
        assertEquals(2, replay.uniqueTrackCount)
        assertEquals(6, replay.totalPlays)
        assertEquals(360_000L, replay.totalMs)
        assertEquals("yt-track-1", replay.topTracks.first().videoId)
        assertEquals("Midnight Signal", replay.topTracks.first().toSong().title)
        assertEquals("yt-track-2", replay.recentTracks.first().videoId)
        assertEquals("Solaris", replay.topArtists.first().name)
        assertEquals("Night Waves", replay.topAlbums.first().name)
    }
}
