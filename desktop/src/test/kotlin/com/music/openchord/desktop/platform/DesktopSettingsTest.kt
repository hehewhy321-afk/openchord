package com.music.openchord.desktop.platform

import com.music.bitchord.data.appearance.BedsideClockFace
import com.music.bitchord.data.appearance.BedsideNightTint
import com.music.bitchord.data.appearance.BlurQuality
import com.music.bitchord.data.appearance.DeckColorMode
import com.music.bitchord.data.appearance.HomeStyle
import com.music.bitchord.data.appearance.IpodTheme
import com.music.bitchord.data.appearance.IpodWheelColor
import com.music.bitchord.data.appearance.LyricsMotionStyle
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.data.appearance.PlaylistStyle
import com.music.bitchord.data.appearance.SongSwipeAction
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.ui.player.RepeatModes
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSettingsTest {
    @Test
    fun `paths respect XDG variables on linux and AppData on windows`() {
        val linux = DesktopPaths.resolve(
            osName = "Linux",
            env = mapOf(
                "XDG_CONFIG_HOME" to "/tmp/cfg",
                "XDG_DATA_HOME" to "/tmp/data",
                "XDG_CACHE_HOME" to "/tmp/cache",
            ),
            userHome = "/home/user",
        )
        assertEquals("/tmp/cfg/OpenChord", linux.configDir.toString().replace('\\', '/'))
        assertEquals("/tmp/data/OpenChord", linux.dataDir.toString().replace('\\', '/'))
        assertEquals("/tmp/cache/OpenChord", linux.cacheDir.toString().replace('\\', '/'))

        val linuxDefaults = DesktopPaths.resolve(
            osName = "Linux",
            env = mapOf("XDG_CONFIG_HOME" to "", "XDG_DATA_HOME" to "  "),
            userHome = "/home/user",
        )
        assertEquals("/home/user/.config/OpenChord", linuxDefaults.configDir.toString().replace('\\', '/'))
        assertEquals("/home/user/.local/share/OpenChord", linuxDefaults.dataDir.toString().replace('\\', '/'))
        assertEquals("/home/user/.cache/OpenChord", linuxDefaults.cacheDir.toString().replace('\\', '/'))

        val win = DesktopPaths.resolve(
            osName = "Windows 11",
            env = mapOf(
                "APPDATA" to "C:/Users/U/AppData/Roaming",
                "LOCALAPPDATA" to "C:/Users/U/AppData/Local",
            ),
            userHome = "C:/Users/U",
        )
        assertTrue(win.configDir.toString().replace('\\', '/').endsWith("Roaming/OpenChord"))
        assertTrue(win.dataDir.toString().replace('\\', '/').endsWith("Local/OpenChord"))
        assertTrue(win.cacheDir.toString().replace('\\', '/').endsWith("Local/OpenChord/Cache"))
    }

    @Test
    fun `preserves unrecognized android keys when updating desktop settings`() {
        val tempDir = Files.createTempDirectory("openchord-settings-test")
        val settingsFile = tempDir.resolve("settings.json")
        try {
            val first = DesktopSettingsStore(settingsFile)
            first.importPrefs(
                mapOf(
                    "bit_perfect_mode" to StoredPrefValue("string", "USB_DIRECT"),
                    "hide_nav_bar_in_player" to StoredPrefValue("bool", "true"),
                    "audio_quality_wifi" to StoredPrefValue("string", "HIGH"),
                    "custom_android_only_flag" to StoredPrefValue("int", "42"),
                    "android_string_set" to StoredPrefValue("stringSet", values = listOf("a", "b")),
                ),
            )
            first.setDesktopVolume(0.65f)
            first.setMpvPathOverride("C:/tools/mpv/mpv.exe")

            val reloaded = DesktopSettingsStore(settingsFile)
            val exported = reloaded.exportPrefs()
            assertEquals("USB_DIRECT", exported["bit_perfect_mode"]?.value)
            assertEquals("42", exported["custom_android_only_flag"]?.value)
            assertEquals(listOf("a", "b"), exported["android_string_set"]?.values)
            assertEquals(true, reloaded.hideNavBarInPlayer.value)
            assertEquals(AudioQuality.HIGH, reloaded.audioQualityWifi.value)
            assertEquals(0.65f, reloaded.desktopVolume.value, 0.001f)
            assertEquals("C:/tools/mpv/mpv.exe", reloaded.mpvPathOverride.value)
        } finally {
            settingsFile.toFile().delete()
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `persists android-compatible keys and all player settings across reloads`() {
        val tempDir = Files.createTempDirectory("openchord-settings-roundtrip")
        val settingsFile = tempDir.resolve("nested/settings.json")
        try {
            val store = DesktopSettingsStore(settingsFile)
            store.setAudioQualityWifi(AudioQuality.MEDIUM)
            store.setAudioQualityCellular(AudioQuality.LOW)
            store.setPlayerTheme(PlayerTheme.LEGACY)
            store.setDeckLayout(PlayerAppearanceLayout.CLASSIC_WALKMAN)
            store.setDeckThemeId("walkman_cream")
            store.setDeckColorMode(DeckColorMode.CUSTOM)
            store.setDeckCustomAccent(0xFF112233.toInt())
            store.setAutoplay(false)
            store.setRepeatMode(RepeatModes.ALL)
            store.setShuffleEnabled(true)
            store.setYoutubePremiumAudio(true)
            store.setPinnedPlaylists(listOf("VL_1", "VL_2"))
            store.setLibrarySort(LibrarySort.TITLE_DESC)
            store.setSwipeToPlayNext(true)
            store.setLastPlayerScreen(LastPlayerScreen.LYRICS)
            store.setLyricsOffsetMs(750)
            store.setLyricsMotionStyle(LyricsMotionStyle.PLAIN)
            store.setLyricsGlow(false)
            store.setLyricsTinted(false)
            store.setLyricsTextScale(1.25f)
            store.setLyricsLineSpacingScale(1.1f)
            store.setCoverCornerRadiusDp(20f)
            store.setHomeStyle(HomeStyle.HOP_IN)
            store.setPlaylistStyle(PlaylistStyle.FLOW)
            store.setPlayerSliderStyle(PlayerSliderStyle.NEON_GLOW)
            store.setBlurStrengthDp(32f)
            store.setBlurQuality(BlurQuality.LOW)
            store.setElementBlur(false)
            store.setAnimationSpeed(1.5f)
            store.setPosterVisualizer(false)
            store.setIpodTheme(IpodTheme.BLACK)
            store.setIpodWheelColor(IpodWheelColor.RED)
            store.setIpodTallScreen(true)
            store.setBedsideClockFace(BedsideClockFace.ANALOG)
            store.setBedsideNightTint(BedsideNightTint.COVER)
            store.setBedsideKeepAwake(false)
            store.setSwipeLeftAction(SongSwipeAction.LIKE)
            store.addSearchHistory(
                SearchHistoryEntity(
                    id = "vid123",
                    title = "Track",
                    subtitle = "Artist",
                    artworkUrl = "https://example.com/art.jpg",
                    entityType = EntityType.TRACK,
                    timestamp = 1000L,
                ),
            )

            val exported = store.exportPrefs()
            assertEquals("MEDIUM", exported["audio_quality_wifi"]?.value)
            assertEquals("LOW", exported["audio_quality_cellular"]?.value)
            assertEquals("LEGACY", exported["player_theme"]?.value)
            assertEquals(PlayerAppearanceLayout.CLASSIC_WALKMAN.wireName, exported["player_deck_layout"]?.value)
            assertEquals("walkman_cream", exported["player_deck_theme_id"]?.value)
            assertEquals(DeckColorMode.CUSTOM.wireName, exported["player_deck_color_mode"]?.value)
            assertEquals("false", exported["autoplay"]?.value)
            assertEquals("2", exported["repeat_mode"]?.value)
            assertEquals("true", exported["shuffle_enabled"]?.value)
            assertEquals("true", exported["youtube_premium_audio"]?.value)
            assertEquals("VL_1,VL_2", exported["pinned_playlists"]?.value)
            assertEquals("TITLE_DESC", exported["library_sort"]?.value)
            assertEquals("true", exported["swipe_to_play_next"]?.value)
            assertEquals("LYRICS", exported["last_player_screen"]?.value)
            assertEquals("750", exported["lyrics_offset_ms"]?.value)

            val reloaded = DesktopSettingsStore(settingsFile)
            assertEquals(AudioQuality.MEDIUM, reloaded.audioQualityWifi.value)
            assertEquals(AudioQuality.LOW, reloaded.audioQualityCellular.value)
            assertEquals(PlayerTheme.LEGACY, reloaded.playerTheme.value)
            assertEquals(PlayerAppearanceLayout.CLASSIC_WALKMAN, reloaded.deckLayout.value)
            assertEquals("walkman_cream", reloaded.deckThemeId.value)
            assertEquals(DeckColorMode.CUSTOM, reloaded.deckColorMode.value)
            assertEquals(0xFF112233.toInt(), reloaded.deckCustomAccent.value)
            assertFalse(reloaded.autoplay.value)
            assertEquals(RepeatModes.ALL, reloaded.repeatMode.value)
            assertTrue(reloaded.shuffleEnabled.value)
            assertTrue(reloaded.youtubePremiumAudio.value)
            assertEquals(listOf("VL_1", "VL_2"), reloaded.pinnedPlaylists.value)
            assertEquals(LibrarySort.TITLE_DESC, reloaded.librarySort.value)
            assertTrue(reloaded.swipeToPlayNext.value)
            assertEquals(SongSwipeAction.PLAY_NEXT, reloaded.swipeRightAction.value)
            assertEquals(SongSwipeAction.LIKE, reloaded.swipeLeftAction.value)
            assertEquals(LastPlayerScreen.LYRICS, reloaded.lastPlayerScreen.value)
            assertEquals(750, reloaded.lyricsOffsetMs.value)
            assertEquals(LyricsMotionStyle.PLAIN, reloaded.lyricsMotionStyle.value)
            assertFalse(reloaded.lyricsGlow.value)
            assertFalse(reloaded.lyricsTinted.value)
            assertEquals(1.25f, reloaded.lyricsTextScale.value, 0.001f)
            assertEquals(1.1f, reloaded.lyricsLineSpacingScale.value, 0.001f)
            assertEquals(20f, reloaded.coverCornerRadiusDp.value, 0.001f)
            assertEquals(HomeStyle.HOP_IN, reloaded.homeStyle.value)
            assertEquals(PlaylistStyle.FLOW, reloaded.playlistStyle.value)
            assertEquals(PlayerSliderStyle.NEON_GLOW, reloaded.playerSliderStyle.value)
            assertEquals(PlayerSliderStyle.NEON_GLOW.wireName, exported["player_slider_style"]?.value)
            assertEquals(32f, reloaded.blurStrengthDp.value, 0.001f)
            assertEquals(BlurQuality.LOW, reloaded.blurQuality.value)
            assertFalse(reloaded.elementBlur.value)
            assertEquals(1.5f, reloaded.animationSpeed.value, 0.001f)
            assertFalse(reloaded.posterVisualizer.value)
            assertEquals(IpodTheme.BLACK, reloaded.ipodTheme.value)
            assertEquals(IpodWheelColor.RED, reloaded.ipodWheelColor.value)
            assertTrue(reloaded.ipodTallScreen.value)
            assertEquals(BedsideClockFace.ANALOG, reloaded.bedsideClockFace.value)
            assertEquals(BedsideNightTint.COVER, reloaded.bedsideNightTint.value)
            assertFalse(reloaded.bedsideKeepAwake.value)
            assertEquals(1, reloaded.searchHistory.value.size)
            assertEquals("vid123", reloaded.searchHistory.value.first().id)

            reloaded.setMpvPathOverride(null)
            assertNull(reloaded.mpvPathOverride.value)
            assertEquals(LyricsSource.offered, reloaded.lyricsSourceOrder.value)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `enforces pinned playlist limit, custom deck skins, effective quality, and corrupt file recovery`() {
        val tempDir = Files.createTempDirectory("openchord-settings-edge")
        val settingsFile = tempDir.resolve("settings.json")
        try {
            Files.writeString(settingsFile, "{broken json")
            val store = DesktopSettingsStore(settingsFile)
            assertEquals(AudioQuality.LOSSLESS, store.effectiveAudioQuality)

            assertTrue(store.togglePinnedPlaylist("PL_1"))
            assertTrue(store.togglePinnedPlaylist("PL_2"))
            assertTrue(store.togglePinnedPlaylist("PL_3"))
            assertTrue(store.togglePinnedPlaylist("PL_4"))
            assertTrue(store.togglePinnedPlaylist("PL_5"))
            assertFalse(store.togglePinnedPlaylist("PL_6"))
            assertFalse(store.togglePinnedPlaylist("PL_3"))
            assertEquals(listOf("PL_1", "PL_2", "PL_4", "PL_5"), store.pinnedPlaylists.value)

            val customSkinJson = com.music.bitchord.data.appearance.DeckSkinReader.toJson(
                com.music.bitchord.data.appearance.DeckSkin.FallbackCream.copy(
                    id = "custom_test_deck",
                    name = "Custom Test",
                ),
            )
            val importResult = store.importDeckSkinJson(customSkinJson)
            assertTrue(importResult is com.music.bitchord.data.appearance.DeckSkinParseResult.Success)
            store.setDeckThemeId("custom_test_deck")

            val reloaded = DesktopSettingsStore(settingsFile)
            assertEquals(1, reloaded.deckCustomSkins.value.size)
            assertEquals("custom_test_deck", reloaded.deckThemeId.value)

            reloaded.removeCustomDeckSkin("custom_test_deck")
            assertTrue(reloaded.deckCustomSkins.value.isEmpty())
            assertEquals(com.music.bitchord.data.appearance.DeckSkin.FallbackCream.id, reloaded.deckThemeId.value)

            reloaded.setDeckLayout(PlayerAppearanceLayout.CLASSIC_WALKMAN)
            reloaded.setDeckColorMode(DeckColorMode.THEME)
            reloaded.resetAppearanceToClassic()
            assertEquals(PlayerAppearanceLayout.CLASSIC, reloaded.deckLayout.value)
            assertEquals(DeckColorMode.ALBUM_ART, reloaded.deckColorMode.value)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }
}
