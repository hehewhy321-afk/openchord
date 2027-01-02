// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LyricMotionStyleTest {
    @Test
    fun allEighteenStylesProduceFiniteSamples() {
        assertEquals(18, LyricMotionStyle.entries.size)
        for (style in LyricMotionStyle.entries) {
            for (pos in listOf(0f, 150f, 350f, 600f, 950f, 1500f)) {
                val sample = sampleLyricMotion(
                    style = style,
                    wordIndex = 1,
                    wordStartMs = 200L,
                    wordEndMs = 800L,
                    lineStartMs = 0L,
                    lineEndMs = 1_500L,
                    positionMs = pos,
                    wordCharCount = 5,
                )
                assertTrue(sample.dxEm.isFinite(), "$style dxEm finite at $pos")
                assertTrue(sample.dyEm.isFinite(), "$style dyEm finite at $pos")
                assertTrue(sample.scaleX.isFinite(), "$style scaleX finite at $pos")
                assertTrue(sample.scaleY.isFinite(), "$style scaleY finite at $pos")
                assertTrue(sample.rotationDeg.isFinite(), "$style rotationDeg finite at $pos")
                assertTrue(sample.alpha.isFinite(), "$style alpha finite at $pos")
            }
        }
    }

    @Test
    fun fromNameFallsBackToKaraokeSweep() {
        assertEquals(LyricMotionStyle.KaraokeSweep, LyricMotionStyle.fromName(null))
        assertEquals(LyricMotionStyle.KaraokeSweep, LyricMotionStyle.fromName("unknown"))
        assertEquals(LyricMotionStyle.CodeEditor, LyricMotionStyle.fromName("CodeEditor"))
        assertEquals(LyricMotionStyle.BeatShake, LyricMotionStyle.fromName("beatshake"))
    }

    @Test
    fun syntheticWordsCoverLineRange() {
        val end = syntheticLyricLineEndMs("hello world", 1_000L, null)
        val words = syntheticLyricWords("hello world", 1_000L, end)
        assertEquals(2, words.size)
        assertEquals(1_000L, words.first().startMs)
        assertEquals(end, words.last().endMs)
    }

    @Test
    fun rustTokensClassifyKeywordsAndFunctions() {
        val tokens = rustTokens("fn openchord() { sing!(); }")
        assertTrue(tokens.any { it.kind == RustTokenKind.Keyword })
        assertTrue(tokens.any { it.kind == RustTokenKind.Function })
        assertTrue(tokens.any { it.kind == RustTokenKind.Macro })
    }

    @Test
    fun particlesAreBoundedAndDeterministic() {
        val a = lyricMotionParticles(seed = 42, positionMs = 300f)
        val b = lyricMotionParticles(seed = 42, positionMs = 300f)
        assertEquals(LYRIC_MOTION_MAX_PARTICLES, a.size)
        assertEquals(a, b)
    }
}
