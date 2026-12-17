package com.music.openchord.desktop.platform

import com.music.bitchord.data.MonotonicClock
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.YouTubeAddressFamily
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.settings.AudioQuality
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopStreamHooksTest {
    @Test
    fun `config store persists strings and longs across reloads`() {
        val tempDir = Files.createTempDirectory("openchord-itx-config-test")
        val configFile = tempDir.resolve("nested/innertubex_config.json")
        try {
            val store = FileBackedInnerTubeConfigStore(configFile)
            assertNull(store.getString("json"))
            assertNull(store.getLong("cached_at_ms"))

            store.putString("json", """{"clients":["WEB_REMIX"]}""")
            store.putString("etag", "\"abc123\"")
            store.putLong("cached_at_ms", 1_765_000_000_000L)

            val reloaded = FileBackedInnerTubeConfigStore(configFile)
            assertEquals("""{"clients":["WEB_REMIX"]}""", reloaded.getString("json"))
            assertEquals("\"abc123\"", reloaded.getString("etag"))
            assertEquals(1_765_000_000_000L, reloaded.getLong("cached_at_ms"))
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `config store handles corrupt json gracefully`() {
        val tempDir = Files.createTempDirectory("openchord-itx-corrupt-test")
        val configFile = tempDir.resolve("innertubex_config.json")
        try {
            Files.writeString(configFile, "{not valid json")
            val store = FileBackedInnerTubeConfigStore(configFile)
            assertNull(store.getString("json"))
            store.putString("source_url", "https://example.com")
            assertEquals("https://example.com", FileBackedInnerTubeConfigStore(configFile).getString("source_url"))
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `install wires clock, track log, language, and stream resolver hooks`() {
        val tempDir = Files.createTempDirectory("openchord-stream-hooks-test")
        val dirs = DesktopPaths.Directories(
            configDir = tempDir.resolve("config"),
            dataDir = tempDir.resolve("data"),
            cacheDir = tempDir.resolve("cache"),
        )
        try {
            val settings = DesktopSettingsStore(dirs.settingsFile())
            DesktopStreamHooks.install(dirs, settings)

            val t1 = MonotonicClock.nowMs()
            val t2 = MonotonicClock.nowMs()
            assertTrue(t2 >= t1)

            settings.setAudioQualityWifi(AudioQuality.LOW)
            assertEquals(64, StreamResolver.maxKbps())
            settings.setAudioQualityWifi(AudioQuality.LOSSLESS)
            assertEquals(Int.MAX_VALUE, StreamResolver.maxKbps())

            settings.setYoutubePremiumAudio(false)
            assertEquals(false, StreamResolver.premiumAudio())
            settings.setYoutubePremiumAudio(true)
            assertEquals(true, StreamResolver.premiumAudio())

            assertNull(Innertube.appLanguage())
            settings.setAppLanguage("ja")
            assertEquals("ja", Innertube.appLanguage())
            settings.setAppLanguage("")
            assertNull(Innertube.appLanguage())

            val headers = TrackLog.headerLines()
            assertTrue(headers.any { it.contains("OpenChord") })
            assertTrue(Files.isDirectory(dirs.dataDir.resolve("innertubex_players")))

            YouTubeAddressFamily.networkKey = { "desktop-net-1" }
            val trial = YouTubeAddressFamily.beginTrial()
            assertTrue(trial == "desktop-net-1")
            YouTubeAddressFamily.endTrial(trial!!, played = true)
            assertTrue(YouTubeAddressFamily.ipv4Only())
            val ipv4File = dirs.dataDir.resolve("youtube_ipv4_networks.txt")
            assertTrue(Files.isRegularFile(ipv4File))
            assertTrue(Files.readString(ipv4File).contains("desktop-net-1"))
        } finally {
            DesktopNetworkKey.resetForTest()
            YouTubeAddressFamily.networkKey = { YouTubeAddressFamily.UNKNOWN_NETWORK }
            tempDir.toFile().deleteRecursively()
        }
    }
}
