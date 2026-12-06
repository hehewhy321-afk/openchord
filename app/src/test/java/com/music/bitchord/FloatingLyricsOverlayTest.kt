// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord

import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.floating.FloatingLyricsOverlayPolicy
import com.music.bitchord.ui.player.FloatingLyricsPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingLyricsOverlayTest {

    @Test
    fun `FloatingLyricsOverlayPolicy gates on permission, foreground minimize, screen, and dismiss`() {
        val autoPrefs = FloatingLyricsPreferences(enabled = true, autoShowOnMinimize = true)
        val alwaysPrefs = FloatingLyricsPreferences(enabled = true, autoShowOnMinimize = false)

        // Backgrounded + enabled + permission + song + screenOn -> show
        assertTrue(
            FloatingLyricsOverlayPolicy.shouldShow(
                preferences = autoPrefs,
                appVisible = false,
                hasSong = true,
                dismissed = false,
                canDrawOverlays = true,
                screenOn = true,
            ),
        )
        // App in foreground + autoShowOnMinimize -> hide
        assertFalse(
            FloatingLyricsOverlayPolicy.shouldShow(
                preferences = autoPrefs,
                appVisible = true,
                hasSong = true,
                dismissed = false,
                canDrawOverlays = true,
                screenOn = true,
            ),
        )
        // App in foreground + autoShowOnMinimize = false -> show
        assertTrue(
            FloatingLyricsOverlayPolicy.shouldShow(
                preferences = alwaysPrefs,
                appVisible = true,
                hasSong = true,
                dismissed = false,
                canDrawOverlays = true,
                screenOn = true,
            ),
        )
        // Missing SYSTEM_ALERT_WINDOW permission -> hide
        assertFalse(
            FloatingLyricsOverlayPolicy.shouldShow(
                preferences = autoPrefs,
                appVisible = false,
                hasSong = true,
                dismissed = false,
                canDrawOverlays = false,
                screenOn = true,
            ),
        )
        // Screen off -> hide
        assertFalse(
            FloatingLyricsOverlayPolicy.shouldShow(
                preferences = autoPrefs,
                appVisible = false,
                hasSong = true,
                dismissed = false,
                canDrawOverlays = true,
                screenOn = false,
            ),
        )
        // Dismissed -> hide
        assertFalse(
            FloatingLyricsOverlayPolicy.shouldShow(
                preferences = autoPrefs,
                appVisible = false,
                hasSong = true,
                dismissed = true,
                canDrawOverlays = true,
                screenOn = true,
            ),
        )
    }

    @Test
    fun `FloatingLyricsOverlayPolicy suppresses drag when locked and snaps to nearest edge`() {
        assertFalse(FloatingLyricsOverlayPolicy.canStartDrag(locked = true))
        assertTrue(FloatingLyricsOverlayPolicy.canStartDrag(locked = false))

        // Resting on left half -> docks left (end = false)
        assertFalse(
            FloatingLyricsOverlayPolicy.shouldDockEnd(
                coverCenterX = 200f,
                velocityX = 0f,
                screenWidthPx = 1080,
            ),
        )
        // Fast rightward fling from left half -> carries across center and docks right (end = true)
        assertTrue(
            FloatingLyricsOverlayPolicy.shouldDockEnd(
                coverCenterX = 400f,
                velocityX = 2_000f,
                screenWidthPx = 1080,
            ),
        )
        // Fast leftward fling from right half -> docks left (end = false)
        assertFalse(
            FloatingLyricsOverlayPolicy.shouldDockEnd(
                coverCenterX = 700f,
                velocityX = -2_000f,
                screenWidthPx = 1080,
            ),
        )
    }

    @Test
    fun `AppSettings floating lyrics setters clamp bounds and update combined preference flow`() {
        val prevEnabled = AppSettings.floatingLyricsEnabled.value
        val prevAuto = AppSettings.floatingLyricsAutoOnMinimize.value
        val prevLocked = AppSettings.floatingLyricsLocked.value
        val prevFont = AppSettings.floatingLyricsFontSize.value
        val prevOpacity = AppSettings.floatingLyricsOpacity.value
        val prevWidth = AppSettings.floatingLyricsWidthScale.value
        val prevCorner = AppSettings.floatingLyricsCornerDp.value
        val prevThumb = AppSettings.floatingLyricsShowThumbnail.value
        val prevControls = AppSettings.floatingLyricsShowControls.value
        try {
            AppSettings.setFloatingLyricsEnabled(true)
            AppSettings.setFloatingLyricsAutoOnMinimize(false)
            AppSettings.setFloatingLyricsLocked(true)
            AppSettings.setFloatingLyricsFontSize(99f)
            AppSettings.setFloatingLyricsOpacity(0.1f)
            AppSettings.setFloatingLyricsWidthScale(0.2f)
            AppSettings.setFloatingLyricsCornerDp(100)
            AppSettings.setFloatingLyricsShowThumbnail(false)
            AppSettings.setFloatingLyricsShowControls(false)
            AppSettings.setFloatingLyricsPosition(120, 340)

            assertEquals(FloatingLyricsPreferences.MAX_FONT_SIZE_SP, AppSettings.floatingLyricsFontSize.value, 0.001f)
            assertEquals(FloatingLyricsPreferences.MIN_OPACITY, AppSettings.floatingLyricsOpacity.value, 0.001f)
            assertEquals(FloatingLyricsPreferences.MIN_WIDTH_SCALE, AppSettings.floatingLyricsWidthScale.value, 0.001f)
            assertEquals(FloatingLyricsPreferences.MAX_CORNER_DP, AppSettings.floatingLyricsCornerDp.value)
            assertEquals(120, AppSettings.floatingLyricsX.value)
            assertEquals(340, AppSettings.floatingLyricsY.value)

            val combined = AppSettings.floatingLyricsPreferences.value
            assertTrue(combined.enabled)
            assertFalse(combined.autoShowOnMinimize)
            assertTrue(combined.locked)
            assertEquals(FloatingLyricsPreferences.MAX_FONT_SIZE_SP, combined.fontSizeSp, 0.001f)
            assertEquals(FloatingLyricsPreferences.MIN_OPACITY, combined.opacity, 0.001f)
            assertEquals(FloatingLyricsPreferences.MIN_WIDTH_SCALE, combined.widthScale, 0.001f)
            assertEquals(FloatingLyricsPreferences.MAX_CORNER_DP, combined.cornerDp)
            assertFalse(combined.showThumbnail)
            assertFalse(combined.showControls)
        } finally {
            AppSettings.setFloatingLyricsEnabled(prevEnabled)
            AppSettings.setFloatingLyricsAutoOnMinimize(prevAuto)
            AppSettings.setFloatingLyricsLocked(prevLocked)
            AppSettings.setFloatingLyricsFontSize(prevFont)
            AppSettings.setFloatingLyricsOpacity(prevOpacity)
            AppSettings.setFloatingLyricsWidthScale(prevWidth)
            AppSettings.setFloatingLyricsCornerDp(prevCorner)
            AppSettings.setFloatingLyricsShowThumbnail(prevThumb)
            AppSettings.setFloatingLyricsShowControls(prevControls)
        }
    }
}
