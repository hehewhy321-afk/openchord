// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingLyricsModelTest {

    @Test
    fun `shouldShowFloatingLyrics gates on enabled, song, dismiss, permission, screen, and minimize trigger`() {
        // Minimized with autoShowOnMinimize = true -> visible
        assertTrue(
            shouldShowFloatingLyrics(
                enabled = true,
                autoShowOnMinimize = true,
                isAppMinimizedOrBackgrounded = true,
                hasSong = true,
            ),
        )
        // Foreground with autoShowOnMinimize = true -> hidden
        assertFalse(
            shouldShowFloatingLyrics(
                enabled = true,
                autoShowOnMinimize = true,
                isAppMinimizedOrBackgrounded = false,
                hasSong = true,
            ),
        )
        // Foreground with autoShowOnMinimize = false -> visible
        assertTrue(
            shouldShowFloatingLyrics(
                enabled = true,
                autoShowOnMinimize = false,
                isAppMinimizedOrBackgrounded = false,
                hasSong = true,
            ),
        )
        // Disabled -> hidden
        assertFalse(
            shouldShowFloatingLyrics(
                enabled = false,
                autoShowOnMinimize = false,
                isAppMinimizedOrBackgrounded = true,
                hasSong = true,
            ),
        )
        // No active song -> hidden
        assertFalse(
            shouldShowFloatingLyrics(
                enabled = true,
                autoShowOnMinimize = false,
                isAppMinimizedOrBackgrounded = true,
                hasSong = false,
            ),
        )
        // Dismissed -> hidden
        assertFalse(
            shouldShowFloatingLyrics(
                enabled = true,
                autoShowOnMinimize = true,
                isAppMinimizedOrBackgrounded = true,
                hasSong = true,
                dismissed = true,
            ),
        )
        // Missing overlay permission -> hidden
        assertFalse(
            shouldShowFloatingLyrics(
                enabled = true,
                autoShowOnMinimize = true,
                isAppMinimizedOrBackgrounded = true,
                hasSong = true,
                canDrawOverlay = false,
            ),
        )
        // Screen off -> hidden
        assertFalse(
            shouldShowFloatingLyrics(
                enabled = true,
                autoShowOnMinimize = true,
                isAppMinimizedOrBackgrounded = true,
                hasSong = true,
                screenOn = false,
            ),
        )
    }

    @Test
    fun `FloatingLyricsPreferences clamps out-of-range and non-finite values`() {
        val low = FloatingLyricsPreferences(
            fontSizeSp = 4f,
            opacity = 0.1f,
            widthScale = 0.2f,
            cornerDp = -10,
        ).clamped()
        assertEquals(FloatingLyricsPreferences.MIN_FONT_SIZE_SP, low.fontSizeSp, 0.001f)
        assertEquals(FloatingLyricsPreferences.MIN_OPACITY, low.opacity, 0.001f)
        assertEquals(FloatingLyricsPreferences.MIN_WIDTH_SCALE, low.widthScale, 0.001f)
        assertEquals(FloatingLyricsPreferences.MIN_CORNER_DP, low.cornerDp)

        val high = FloatingLyricsPreferences(
            fontSizeSp = 42f,
            opacity = 2.5f,
            widthScale = 3.0f,
            cornerDp = 99,
        ).clamped()
        assertEquals(FloatingLyricsPreferences.MAX_FONT_SIZE_SP, high.fontSizeSp, 0.001f)
        assertEquals(FloatingLyricsPreferences.MAX_OPACITY, high.opacity, 0.001f)
        assertEquals(FloatingLyricsPreferences.MAX_WIDTH_SCALE, high.widthScale, 0.001f)
        assertEquals(FloatingLyricsPreferences.MAX_CORNER_DP, high.cornerDp)

        val nonFinite = FloatingLyricsPreferences(
            fontSizeSp = Float.NaN,
            opacity = Float.POSITIVE_INFINITY,
            widthScale = Float.NEGATIVE_INFINITY,
        ).clamped()
        assertEquals(FloatingLyricsPreferences.DEFAULT_FONT_SIZE_SP, nonFinite.fontSizeSp, 0.001f)
        assertEquals(FloatingLyricsPreferences.DEFAULT_OPACITY, nonFinite.opacity, 0.001f)
        assertEquals(FloatingLyricsPreferences.DEFAULT_WIDTH_SCALE, nonFinite.widthScale, 0.001f)
    }

    @Test
    fun `FloatingLyricsPreferences round-trips via kotlinx serialization`() {
        val original = FloatingLyricsPreferences(
            enabled = true,
            autoShowOnMinimize = false,
            locked = true,
            fontSizeSp = 17.5f,
            opacity = 0.82f,
            widthScale = 1.2f,
            cornerDp = 24,
            showThumbnail = false,
            showControls = true,
        )
        val encoded = Json.encodeToString(original)
        val decoded = Json.decodeFromString<FloatingLyricsPreferences>(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `resolveFloatingLyricsDisplay falls back to song title and artist when lyrics absent or unsynced`() {
        val noLyrics = resolveFloatingLyricsDisplay(
            lines = null,
            positionMs = 5_000L,
            offsetMs = 0,
            songTitle = "Starlight",
            songArtist = "Muse",
        )
        assertTrue(noLyrics.isInfoFallback)
        assertEquals("Starlight", noLyrics.primaryText)
        assertEquals("Muse", noLyrics.secondaryText)

        val unsynced = resolveFloatingLyricsDisplay(
            lines = listOf(LyricLine(0L, "Line A"), LyricLine(0L, "Line B")),
            positionMs = 5_000L,
            offsetMs = 0,
            songTitle = "Starlight",
            songArtist = "Muse",
        )
        assertTrue(unsynced.isInfoFallback)
        assertEquals("Starlight", unsynced.primaryText)
    }

    @Test
    fun `resolveFloatingLyricsDisplay handles intro dots, word sweep, translation companion, and interlude`() {
        val lines = listOf(
            LyricLine(
                timeMs = 6_000L,
                text = "Hello world",
                words = listOf(
                    LyricWord(6_000L, 7_000L, "Hello"),
                    LyricWord(7_000L, 8_000L, "world"),
                ),
            ),
            LyricLine(
                timeMs = 15_000L,
                text = "Second line",
                sungUntilMs = 17_000L,
            ),
        )
        val translated = listOf(
            LyricLine(timeMs = 6_000L, text = "Hola mundo"),
            LyricLine(timeMs = 15_000L, text = "Segunda linea"),
        )

        // Intro before first line (>= 4s gap) -> interlude dots
        val intro = resolveFloatingLyricsDisplay(lines, positionMs = 2_500L, offsetMs = 0, songTitle = "T", songArtist = "A")
        assertTrue(intro.dotsLit in 1..FLOATING_INTERLUDE_DOTS)
        assertEquals("Hello world", intro.secondaryText)

        // Mid-word sweep with translation companion
        val midWord = resolveFloatingLyricsDisplay(
            lines = lines,
            positionMs = 6_500L,
            offsetMs = 0,
            songTitle = "T",
            songArtist = "A",
            secondaryLines = translated,
        )
        assertFalse(midWord.isInfoFallback)
        assertEquals("Hello world", midWord.primaryText)
        assertEquals("Hola mundo", midWord.secondaryText)
        assertEquals(2.5f, midWord.revealedChars, 0.05f)
        assertEquals(-1, midWord.dotsLit)

        // Interlude between 8s end and 15s next line (7s gap)
        val interlude = resolveFloatingLyricsDisplay(lines, positionMs = 11_500L, offsetMs = 0, songTitle = "T", songArtist = "A")
        assertTrue(interlude.dotsLit in 1..FLOATING_INTERLUDE_DOTS)
        assertEquals("Second line", interlude.secondaryText)

        // Outro hold past 17s + 1.5s -> title & artist
        val outro = resolveFloatingLyricsDisplay(lines, positionMs = 20_000L, offsetMs = 0, songTitle = "T", songArtist = "A")
        assertTrue(outro.isInfoFallback)
        assertEquals("T", outro.primaryText)
        assertEquals("A", outro.secondaryText)
    }

    @Test
    fun `FloatingPillColors guarantees WCAG AA contrast across light, dark, and mid-tone accents`() {
        val accents = listOf(
            null,
            Color(0xFF000000),
            Color(0xFFFFFFFF),
            Color(0xFF777777),
            Color(0xFF1DB954),
            Color(0xFFE5484D),
            Color(0xFFFFD60A),
            Color(0xFF3A86FF),
        )
        accents.forEach { accent ->
            val colors = FloatingPillColors.from(accent)
            val ratio = FloatingPillColors.contrastRatio(colors.ink.toArgb(), colors.bubble.toArgb())
            assertTrue("Expected contrast >= 4.5 for $accent, got $ratio", ratio >= 4.5)
        }
    }
}
