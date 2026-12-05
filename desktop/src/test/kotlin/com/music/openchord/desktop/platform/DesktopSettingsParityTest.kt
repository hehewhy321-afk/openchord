package com.music.openchord.desktop.platform

import com.music.bitchord.data.appearance.LyricsMotionStyle
import com.music.bitchord.data.settings.AutomixPerformanceMode
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSettingsParityTest {

    @Test
    fun `persists theme mode, minimal mode, and border light effects with clamping`() {
        val tempDir = Files.createTempDirectory("openchord-settings-effects")
        val settingsFile = tempDir.resolve("settings.json")
        try {
            val store = DesktopSettingsStore(settingsFile)
            assertEquals(DesktopThemeMode.DARK, store.themeMode.value)
            assertFalse(store.minimalPlayerMode.value)
            assertEquals(DesktopBorderEffect.NONE, store.borderEffect.value)

            store.setThemeMode(DesktopThemeMode.LIGHT)
            store.setMinimalPlayerMode(true)
            store.setBorderEffect(DesktopBorderEffect.MUSIC_SYNC)
            store.setBorderEffectThicknessDp(22f) // clamps to 14f
            store.setBorderEffectIntensity(1.8f) // clamps to 1f
            store.setBorderSyncSensitivity(0.05f) // clamps to 0.2f
            store.setBorderCustomColorArgb(0xFF00B8D4.toInt())

            assertEquals(14f, store.borderEffectThicknessDp.value, 0.001f)
            assertEquals(1f, store.borderEffectIntensity.value, 0.001f)
            assertEquals(0.2f, store.borderSyncSensitivity.value, 0.001f)

            val reloaded = DesktopSettingsStore(settingsFile)
            assertEquals(DesktopThemeMode.LIGHT, reloaded.themeMode.value)
            assertTrue(reloaded.minimalPlayerMode.value)
            assertEquals(DesktopBorderEffect.MUSIC_SYNC, reloaded.borderEffect.value)
            assertEquals(14f, reloaded.borderEffectThicknessDp.value, 0.001f)
            assertEquals(1f, reloaded.borderEffectIntensity.value, 0.001f)
            assertEquals(0.2f, reloaded.borderSyncSensitivity.value, 0.001f)
            assertEquals(0xFF00B8D4.toInt(), reloaded.borderCustomColorArgb.value)

            reloaded.setBorderCustomColorArgb(null)
            reloaded.setBorderEffectThicknessDp(1f) // clamps to 2f
            reloaded.setBorderSyncSensitivity(5f) // clamps to 2f
            val reloaded2 = DesktopSettingsStore(settingsFile)
            assertNull(reloaded2.borderCustomColorArgb.value)
            assertEquals(2f, reloaded2.borderEffectThicknessDp.value, 0.001f)
            assertEquals(2f, reloaded2.borderSyncSensitivity.value, 0.001f)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `lyrics preset syncs lyricsMotionStyle and custom font falls back safely`() {
        val tempDir = Files.createTempDirectory("openchord-settings-lyrics-font")
        val settingsFile = tempDir.resolve("settings.json")
        try {
            val store = DesktopSettingsStore(settingsFile)
            assertEquals(DesktopLyricsPreset.AUTO, store.desktopLyricsPreset.value)
            assertEquals(LyricsMotionStyle.MOTION, store.lyricsMotionStyle.value)

            store.setDesktopLyricsPreset(DesktopLyricsPreset.KARAOKE_POP)
            assertEquals(LyricsMotionStyle.BORING, store.lyricsMotionStyle.value)

            store.setDesktopLyricsPreset(DesktopLyricsPreset.KINETIC_WAVE)
            assertEquals(LyricsMotionStyle.LEGACY, store.lyricsMotionStyle.value)

            store.setDesktopLyricsPreset(DesktopLyricsPreset.PLAIN)
            assertEquals(LyricsMotionStyle.PLAIN, store.lyricsMotionStyle.value)

            store.setCustomFont("/fonts/SpaceGrotesk.ttf", "SpaceGrotesk.ttf")
            assertEquals(AppFont.CUSTOM, store.appFont.value)
            assertEquals("/fonts/SpaceGrotesk.ttf", store.customFontPath.value)
            assertEquals("SpaceGrotesk.ttf", store.customFontName.value)

            val reloaded = DesktopSettingsStore(settingsFile)
            assertEquals(DesktopLyricsPreset.PLAIN, reloaded.desktopLyricsPreset.value)
            assertEquals(LyricsMotionStyle.PLAIN, reloaded.lyricsMotionStyle.value)
            assertEquals(AppFont.CUSTOM, reloaded.appFont.value)
            assertEquals("/fonts/SpaceGrotesk.ttf", reloaded.customFontPath.value)

            reloaded.setCustomFont("", "")
            assertEquals(AppFont.DEFAULT, reloaded.appFont.value)
            assertEquals("", reloaded.customFontPath.value)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `persists all android parity settings and round-trips exact android wire keys`() {
        val tempDir = Files.createTempDirectory("openchord-settings-parity")
        val settingsFile = tempDir.resolve("settings.json")
        try {
            val store = DesktopSettingsStore(settingsFile)
            store.setAppFont(AppFont.OUTFIT)
            store.setFullBleedDetailArtwork(true)
            store.setLiquidGlass(true)
            store.setGlassPerformance(true)
            store.setProgressiveBlur(true)
            store.setPreferMusicOnly(true)
            store.setHideRecents(true)
            store.setHideHomeVideos(true)
            store.setHideTopPicks(true)
            store.setHideHomeMoods(true)
            store.setSquareVideoThumbnails(true)
            store.setCrossfadeSeconds(15f) // clamps to 12f
            store.setAutomixPerformanceMode(AutomixPerformanceMode.PERFORMANCE)
            store.setSkipSilence(true)
            store.setSleepTimerFadeOut(false)
            store.setSpatialAudio(true)
            store.setLoudnessNormalization(false)
            store.setLoudnessOffOnSpeaker(false)
            store.setDirectSourceStream(true)
            store.setSmartVersionAlignment(false)
            store.setDontRepeatSuggestions(true)
            store.setDownloadQuality(DesktopDownloadQuality.HIGH)
            store.setSyncDownloadedPlaylists(true)
            store.setAudioCacheLimitMb(1024)
            store.setFilterNonMusicAudio(false)
            store.setLocalMusicSort(DesktopLocalMusicSort.DATE_MODIFIED)
            store.setLastfmEnabled(true)
            store.setLastfmScrobbleEnabled(true)
            store.setLastfmNowPlaying(true)
            store.setLastfmPrimaryArtistOnly(true)
            store.setScrobbleMinDuration(45)
            store.setScrobbleDelayPercent(0.75f)
            store.setListenBrainzEnabled(true)
            store.setListenBrainzToken("lb-secret-token")
            store.setListenBrainzPrimaryArtistOnly(true)
            store.setDiscordUseDetails(true)
            store.setDiscordShowAudioQuality(false)
            store.setDiscordActivityName("OpenChord Studio")

            val exported = store.exportPrefs()
            assertEquals("OUTFIT", exported[DesktopSettingsStore.KEY_APP_FONT]?.value)
            assertEquals("12.0", exported[DesktopSettingsStore.KEY_CROSSFADE]?.value)
            assertEquals("HIGH", exported[DesktopSettingsStore.KEY_QUALITY_DOWNLOAD]?.value)
            assertEquals((1024L * 1024L * 1024L).toString(), exported[DesktopSettingsStore.KEY_CACHE_LIMIT]?.value)
            assertEquals("DATE_MODIFIED", exported[DesktopSettingsStore.KEY_LOCAL_MUSIC_SORT]?.value)
            assertEquals("lb-secret-token", exported[DesktopSettingsStore.KEY_LISTENBRAINZ_TOKEN]?.value)
            assertEquals("OpenChord Studio", exported[DesktopSettingsStore.KEY_DISCORD_ACTIVITY_NAME]?.value)

            val reloaded = DesktopSettingsStore(settingsFile)
            assertEquals(AppFont.OUTFIT, reloaded.appFont.value)
            assertTrue(reloaded.fullBleedDetailArtwork.value)
            assertTrue(reloaded.liquidGlass.value)
            assertTrue(reloaded.glassPerformance.value)
            assertTrue(reloaded.progressiveBlur.value)
            assertTrue(reloaded.preferMusicOnly.value)
            assertTrue(reloaded.hideRecents.value)
            assertTrue(reloaded.hideHomeVideos.value)
            assertTrue(reloaded.hideTopPicks.value)
            assertTrue(reloaded.hideHomeMoods.value)
            assertTrue(reloaded.squareVideoThumbnails.value)
            assertEquals(12f, reloaded.crossfadeSeconds.value, 0.001f)
            assertEquals(AutomixPerformanceMode.PERFORMANCE, reloaded.automixPerformanceMode.value)
            assertTrue(reloaded.skipSilence.value)
            assertFalse(reloaded.sleepTimerFadeOut.value)
            assertTrue(reloaded.spatialAudio.value)
            assertFalse(reloaded.loudnessNormalization.value)
            assertFalse(reloaded.loudnessOffOnSpeaker.value)
            assertTrue(reloaded.directSourceStream.value)
            assertFalse(reloaded.smartVersionAlignment.value)
            assertTrue(reloaded.dontRepeatSuggestions.value)
            assertEquals(DesktopDownloadQuality.HIGH, reloaded.downloadQuality.value)
            assertTrue(reloaded.syncDownloadedPlaylists.value)
            assertEquals(1024, reloaded.audioCacheLimitMb.value)
            assertFalse(reloaded.filterNonMusicAudio.value)
            assertEquals(DesktopLocalMusicSort.DATE_MODIFIED, reloaded.localMusicSort.value)
            assertTrue(reloaded.lastfmEnabled.value)
            assertTrue(reloaded.lastfmScrobbleEnabled.value)
            assertTrue(reloaded.lastfmNowPlaying.value)
            assertTrue(reloaded.lastfmPrimaryArtistOnly.value)
            assertEquals(45, reloaded.scrobbleMinDuration.value)
            assertEquals(0.75f, reloaded.scrobbleDelayPercent.value, 0.001f)
            assertTrue(reloaded.listenBrainzEnabled.value)
            assertEquals("lb-secret-token", reloaded.listenBrainzToken.value)
            assertTrue(reloaded.listenBrainzPrimaryArtistOnly.value)
            assertTrue(reloaded.discordUseDetails.value)
            assertFalse(reloaded.discordShowAudioQuality.value)
            assertEquals("OpenChord Studio", reloaded.discordActivityName.value)

            reloaded.setAudioCacheLimitMb(0)
            val unlimited = DesktopSettingsStore(settingsFile)
            assertEquals(0, unlimited.audioCacheLimitMb.value)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }
}
