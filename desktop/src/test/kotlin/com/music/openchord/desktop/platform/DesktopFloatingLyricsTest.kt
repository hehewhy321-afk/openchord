// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.openchord.desktop.platform

import com.music.bitchord.ui.player.FloatingLyricsPreferences
import com.music.openchord.desktop.ui.DesktopFloatingLyricsPolicy
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopFloatingLyricsTest {

    @Test
    fun `DesktopSettingsStore persists floating lyrics settings with bounds clamping and Android wire keys`() {
        val tempDir = Files.createTempDirectory("openchord-floating-lyrics")
        val settingsFile = tempDir.resolve("settings.json")
        try {
            val store = DesktopSettingsStore(settingsFile)
            assertFalse(store.floatingLyricsEnabled.value)
            assertTrue(store.floatingLyricsAutoOnMinimize.value)
            assertFalse(store.floatingLyricsLocked.value)
            assertEquals(FloatingLyricsPreferences.DEFAULT_FONT_SIZE_SP, store.floatingLyricsFontSize.value, 0.001f)
            assertEquals(FloatingLyricsPreferences.DEFAULT_OPACITY, store.floatingLyricsOpacity.value, 0.001f)
            assertEquals(FloatingLyricsPreferences.DEFAULT_WIDTH_SCALE, store.floatingLyricsWidthScale.value, 0.001f)
            assertEquals(FloatingLyricsPreferences.DEFAULT_CORNER_DP, store.floatingLyricsCornerDp.value)
            assertTrue(store.floatingLyricsShowThumbnail.value)
            assertTrue(store.floatingLyricsShowControls.value)
            assertNull(store.floatingLyricsX.value)
            assertNull(store.floatingLyricsY.value)

            store.setFloatingLyricsEnabled(true)
            store.setFloatingLyricsAutoOnMinimize(false)
            store.setFloatingLyricsLocked(true)
            store.setFloatingLyricsFontSize(30f) // clamps to 20f
            store.setFloatingLyricsOpacity(0.1f) // clamps to 0.45f
            store.setFloatingLyricsWidthScale(2.4f) // clamps to 1.35f
            store.setFloatingLyricsCornerDp(50) // clamps to 36
            store.setFloatingLyricsShowThumbnail(false)
            store.setFloatingLyricsShowControls(false)
            store.setFloatingLyricsPosition(420, 180)

            assertEquals(20f, store.floatingLyricsFontSize.value, 0.001f)
            assertEquals(0.45f, store.floatingLyricsOpacity.value, 0.001f)
            assertEquals(1.35f, store.floatingLyricsWidthScale.value, 0.001f)
            assertEquals(36, store.floatingLyricsCornerDp.value)
            assertEquals(420, store.floatingLyricsX.value)
            assertEquals(180, store.floatingLyricsY.value)

            val combined = store.floatingLyricsPreferences.value
            assertTrue(combined.enabled)
            assertFalse(combined.autoShowOnMinimize)
            assertTrue(combined.locked)
            assertFalse(combined.showThumbnail)
            assertFalse(combined.showControls)

            val exported = store.exportPrefs()
            assertEquals("true", exported[DesktopSettingsStore.KEY_FLOATING_LYRICS_ENABLED]?.value)
            assertEquals("false", exported[DesktopSettingsStore.KEY_FLOATING_LYRICS_AUTO_ON_MINIMIZE]?.value)
            assertEquals("true", exported[DesktopSettingsStore.KEY_FLOATING_LYRICS_LOCKED]?.value)
            assertEquals("20.0", exported[DesktopSettingsStore.KEY_FLOATING_LYRICS_FONT_SIZE]?.value)
            assertEquals("0.45", exported[DesktopSettingsStore.KEY_FLOATING_LYRICS_OPACITY]?.value)
            assertEquals("1.35", exported[DesktopSettingsStore.KEY_FLOATING_LYRICS_WIDTH_SCALE]?.value)
            assertEquals("36", exported[DesktopSettingsStore.KEY_FLOATING_LYRICS_CORNER_DP]?.value)
            assertEquals("420", exported[DesktopSettingsStore.KEY_FLOATING_LYRICS_X]?.value)
            assertEquals("180", exported[DesktopSettingsStore.KEY_FLOATING_LYRICS_Y]?.value)

            val reloaded = DesktopSettingsStore(settingsFile)
            assertTrue(reloaded.floatingLyricsEnabled.value)
            assertFalse(reloaded.floatingLyricsAutoOnMinimize.value)
            assertTrue(reloaded.floatingLyricsLocked.value)
            assertEquals(20f, reloaded.floatingLyricsFontSize.value, 0.001f)
            assertEquals(0.45f, reloaded.floatingLyricsOpacity.value, 0.001f)
            assertEquals(1.35f, reloaded.floatingLyricsWidthScale.value, 0.001f)
            assertEquals(36, reloaded.floatingLyricsCornerDp.value)
            assertFalse(reloaded.floatingLyricsShowThumbnail.value)
            assertFalse(reloaded.floatingLyricsShowControls.value)
            assertEquals(420, reloaded.floatingLyricsX.value)
            assertEquals(180, reloaded.floatingLyricsY.value)

            // Verify lower bounds too
            reloaded.setFloatingLyricsFontSize(5f)
            reloaded.setFloatingLyricsOpacity(2f)
            reloaded.setFloatingLyricsWidthScale(0.1f)
            reloaded.setFloatingLyricsCornerDp(-4)
            assertEquals(11f, reloaded.floatingLyricsFontSize.value, 0.001f)
            assertEquals(1f, reloaded.floatingLyricsOpacity.value, 0.001f)
            assertEquals(0.8f, reloaded.floatingLyricsWidthScale.value, 0.001f)
            assertEquals(0, reloaded.floatingLyricsCornerDp.value)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `DesktopFloatingLyricsPolicy enforces minimize, tray-hide, dismiss reset, and locked drag suppression`() {
        val autoPrefs = FloatingLyricsPreferences(enabled = true, autoShowOnMinimize = true)
        val alwaysPrefs = FloatingLyricsPreferences(enabled = true, autoShowOnMinimize = false)

        // Auto-show on minimize: hidden when main window visible & not minimized
        assertFalse(
            DesktopFloatingLyricsPolicy.shouldShow(
                preferences = autoPrefs,
                mainWindowVisible = true,
                mainWindowMinimized = false,
                hasSong = true,
                dismissed = false,
            ),
        )
        // Shown when minimized
        assertTrue(
            DesktopFloatingLyricsPolicy.shouldShow(
                preferences = autoPrefs,
                mainWindowVisible = true,
                mainWindowMinimized = true,
                hasSong = true,
                dismissed = false,
            ),
        )
        // Shown when hidden to tray
        assertTrue(
            DesktopFloatingLyricsPolicy.shouldShow(
                preferences = autoPrefs,
                mainWindowVisible = false,
                mainWindowMinimized = false,
                hasSong = true,
                dismissed = false,
            ),
        )
        // Always-show mode: shown even when main window is visible
        assertTrue(
            DesktopFloatingLyricsPolicy.shouldShow(
                preferences = alwaysPrefs,
                mainWindowVisible = true,
                mainWindowMinimized = false,
                hasSong = true,
                dismissed = false,
            ),
        )
        // Dismissed suppresses until reset on main window restore
        assertFalse(
            DesktopFloatingLyricsPolicy.shouldShow(
                preferences = alwaysPrefs,
                mainWindowVisible = false,
                mainWindowMinimized = true,
                hasSong = true,
                dismissed = true,
            ),
        )
        assertTrue(DesktopFloatingLyricsPolicy.shouldResetDismissed(mainWindowVisible = true, mainWindowMinimized = false))
        assertFalse(DesktopFloatingLyricsPolicy.shouldResetDismissed(mainWindowVisible = true, mainWindowMinimized = true))
        assertFalse(DesktopFloatingLyricsPolicy.shouldResetDismissed(mainWindowVisible = false, mainWindowMinimized = false))

        // Locked drag suppression: window does not move at all
        val lockedPos = DesktopFloatingLyricsPolicy.dragTo(
            startX = 300,
            startY = 200,
            pointerDeltaX = 150,
            pointerDeltaY = -80,
            locked = true,
            windowWidth = 340,
            windowHeight = 100,
            screenWidth = 1920,
            screenHeight = 1080,
        )
        assertEquals(300 to 200, lockedPos)

        // Unlocked drag moves and clamps inside screen bounds
        val unlockedPos = DesktopFloatingLyricsPolicy.dragTo(
            startX = 300,
            startY = 200,
            pointerDeltaX = 2000,
            pointerDeltaY = -500,
            locked = false,
            windowWidth = 340,
            windowHeight = 100,
            screenWidth = 1920,
            screenHeight = 1080,
        )
        assertEquals(1580 to 0, unlockedPos)
    }
}
