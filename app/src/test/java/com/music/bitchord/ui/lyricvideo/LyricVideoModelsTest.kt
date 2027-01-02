// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.lyricvideo

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricVideoModelsTest {

    private val song = Song(
        videoId = "test123",
        title = "Night Drive",
        artist = "OpenChord Artist",
        thumbnailUrl = null,
    )

    @Test
    fun `unsynced lyrics distribute across song duration instead of stalling at 4s`() {
        val raw = (1..10).map { LyricLine(timeMs = 0L, text = "Line number $it of the chorus") }
        val normalized = normalizeLyricLinesForVideo(raw, songDurationMs = 180_000L)

        assertEquals(10, normalized.size)
        for (i in 1 until normalized.size) {
            assertTrue("Expected line $i strictly after ${i - 1}", normalized[i].timeMs > normalized[i - 1].timeMs)
        }

        val fourLineState = LyricVideoState(
            song = song,
            allLines = normalized,
            selectedIndices = setOf(0, 1, 2, 3),
            songDurationMs = 180_000L,
        )
        val fullState = LyricVideoState(
            song = song,
            allLines = normalized,
            selectedIndices = normalized.indices.toSet(),
            songDurationMs = 180_000L,
        )

        assertTrue("4 unsynced lines should exceed 4s (got ${fourLineState.clipDurationMs})", fourLineState.clipDurationMs > 30_000L)
        assertTrue("All 10 lines should be longer than 4 lines", fullState.clipDurationMs > fourLineState.clipDurationMs * 2L)
        assertTrue("Full clip should stay within song duration", fullState.clipDurationMs <= 180_000L)
    }

    @Test
    fun `synced lyrics scale dynamically for 4 lines, 8 lines, single line, and final line`() {
        val raw = listOf(
            LyricLine(timeMs = 10_000L, text = "First line"),
            LyricLine(timeMs = 14_500L, text = "Second line"),
            LyricLine(timeMs = 19_000L, text = "Third line"),
            LyricLine(timeMs = 24_000L, text = "Fourth line"),
            LyricLine(timeMs = 30_000L, text = "Fifth line"),
            LyricLine(timeMs = 36_000L, text = "Sixth line"),
            LyricLine(timeMs = 42_000L, text = "Seventh line"),
            LyricLine(timeMs = 48_000L, text = "Final outro line"),
        )
        val normalized = normalizeLyricLinesForVideo(raw, songDurationMs = 54_000L)

        val single = LyricVideoState(song, normalized, setOf(0), songDurationMs = 54_000L)
        val four = LyricVideoState(song, normalized, setOf(0, 1, 2, 3), songDurationMs = 54_000L)
        val all = LyricVideoState(song, normalized, normalized.indices.toSet(), songDurationMs = 54_000L)
        val finalLine = LyricVideoState(song, normalized, setOf(7), songDurationMs = 54_000L)

        assertEquals(4_500L, single.clipDurationMs)
        assertEquals(20_000L, four.clipDurationMs)
        assertTrue("All 8 lines should be >= 40s (got ${all.clipDurationMs})", all.clipDurationMs >= 40_000L)
        assertTrue("All 8 lines should fit in song length", all.clipEndMs <= 54_000L)
        assertTrue("Final line should have realistic > 2s duration", finalLine.clipDurationMs >= 2_400L)
    }

    @Test
    fun `raw unsynced line timestamps of 0 never collapse clipEndMs to 4s fallback`() {
        val raw = listOf(
            LyricLine(timeMs = 0L, text = "A"),
            LyricLine(timeMs = 0L, text = "B"),
            LyricLine(timeMs = 0L, text = "C"),
            LyricLine(timeMs = 0L, text = "D"),
        )
        val normalized = normalizeLyricLinesForVideo(raw, songDurationMs = 0L)
        val state = LyricVideoState(song, normalized, setOf(0, 1, 2, 3), songDurationMs = 0L)
        assertTrue("Normalized unsynced lyrics should span >= 9s even with unknown song length (got ${state.clipDurationMs})", state.clipDurationMs >= 9_000L)
    }
}
