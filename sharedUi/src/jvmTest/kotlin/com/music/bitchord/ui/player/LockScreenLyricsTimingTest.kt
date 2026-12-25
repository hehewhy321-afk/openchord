package com.music.bitchord.ui.player

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LockScreenLyricsTimingTest {

    @Test
    fun `preserves real word-synced lines untouched`() {
        val original = LyricLine(
            timeMs = 1000L,
            text = "Hello world",
            words = listOf(
                LyricWord(1000L, 1400L, "Hello"),
                LyricWord(1450L, 2100L, "world"),
            ),
        )
        val result = listOf(original).withWordTimingsForLockScreen(durationMs = 10_000L)
        assertSame(original, result.first())
    }

    @Test
    fun `generates monotonic proportional word timings for line-synced lyrics`() {
        val lines = listOf(
            LyricLine(timeMs = 1000L, text = "We found love tonight"),
            LyricLine(timeMs = 5000L, text = "In a hopeless place"),
            LyricLine(timeMs = 9000L, text = ""),
        )
        val result = lines.withWordTimingsForLockScreen(durationMs = 15_000L)
        assertEquals(3, result.size)

        val first = result[0]
        assertTrue(first.isWordSynced)
        assertEquals(listOf("We", "found", "love", "tonight"), first.words.map { it.text })
        assertEquals(1000L, first.words.first().startMs)
        assertTrue(first.words.last().endMs <= 5000L)
        for (i in 0 until first.words.lastIndex) {
            assertTrue(first.words[i].startMs < first.words[i].endMs)
            assertTrue(first.words[i].endMs <= first.words[i + 1].startMs)
        }
        // Gap line untouched
        assertTrue(result[2].isGap)
        assertTrue(result[2].words.isEmpty())
    }

    @Test
    fun `leaves unsynced lyrics untouched`() {
        val lines = listOf(
            LyricLine(timeMs = 0L, text = "Plain line one"),
            LyricLine(timeMs = 0L, text = "Plain line two"),
        )
        val result = lines.withWordTimingsForLockScreen()
        assertSame(lines, result)
    }
}
