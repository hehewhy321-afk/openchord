// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.ui.unit.dp
import com.music.bitchord.data.appearance.LyricsWordAnimation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsWordAnimationEffectsTest {

    @Test
    fun wordScaleIsIdentityWhenIdleOrReducedMotion() {
        for (mode in LyricsWordAnimation.entries) {
            assertEquals(
                "reducedMotion must disable word scale for $mode",
                1f,
                LyricsWordAnimationEffects.wordScale(
                    mode = mode,
                    wordLift = 0.8f,
                    wordIndex = 2,
                    positionMs = 1_500L,
                    reducedMotion = true,
                ),
                0.0001f,
            )
            assertEquals(
                "zero lift must keep word scale at 1f for $mode",
                1f,
                LyricsWordAnimationEffects.wordScale(
                    mode = mode,
                    wordLift = 0f,
                    wordIndex = 1,
                    positionMs = 1_500L,
                    reducedMotion = false,
                ),
                0.0001f,
            )
        }
    }

    @Test
    fun expressiveModesScaleUpActiveWords() {
        for (mode in LyricsWordAnimation.entries) {
            val scale = LyricsWordAnimationEffects.wordScale(
                mode = mode,
                wordLift = 0.7f,
                wordIndex = 0,
                positionMs = 2_000L,
                reducedMotion = false,
            )
            if (mode == LyricsWordAnimation.DEFAULT) {
                assertEquals(1f, scale, 0.0001f)
            } else {
                assertTrue("expected $mode word scale > 1f, got $scale", scale > 1f)
            }
        }
    }

    @Test
    fun springBumpPeaksHigherThanGlassFloatOnActiveWordAndLine() {
        val springWord = LyricsWordAnimationEffects.wordScale(
            mode = LyricsWordAnimation.SPRING_BUMP,
            wordLift = 0.5f,
            wordIndex = 0,
            positionMs = 1_000L,
            reducedMotion = false,
        )
        val glassWord = LyricsWordAnimationEffects.wordScale(
            mode = LyricsWordAnimation.GLASS_FLOAT,
            wordLift = 0.5f,
            wordIndex = 0,
            positionMs = 1_000L,
            reducedMotion = false,
        )
        assertTrue("SPRING_BUMP ($springWord) should pop stronger than GLASS_FLOAT ($glassWord)", springWord > glassWord)

        val springLine = LyricsWordAnimationEffects.lineScale(
            mode = LyricsWordAnimation.SPRING_BUMP,
            isActive = true,
            pressed = false,
            pressedScale = 0.97f,
            inactiveScale = 0.96f,
            reducedMotion = false,
        )
        val defaultLine = LyricsWordAnimationEffects.lineScale(
            mode = LyricsWordAnimation.DEFAULT,
            isActive = true,
            pressed = false,
            pressedScale = 0.97f,
            inactiveScale = 0.96f,
            reducedMotion = false,
        )
        assertTrue(springLine > defaultLine)
    }

    @Test
    fun glassFloatDeepensInactiveBlurAndFeathersSweep() {
        val base = 2.dp
        val glassBlur = LyricsWordAnimationEffects.inactiveBlurDp(
            mode = LyricsWordAnimation.GLASS_FLOAT,
            baseBlurDp = base,
            reducedMotion = false,
        )
        assertTrue("GLASS_FLOAT blur ($glassBlur) should exceed base ($base)", glassBlur > base)
        assertEquals(
            base,
            LyricsWordAnimationEffects.inactiveBlurDp(
                mode = LyricsWordAnimation.GLASS_FLOAT,
                baseBlurDp = base,
                reducedMotion = true,
            ),
        )
        assertTrue(LyricsWordAnimationEffects.featherFor(LyricsWordAnimation.GLASS_FLOAT, baseFeather = false))
        assertFalse(LyricsWordAnimationEffects.featherFor(LyricsWordAnimation.KARAOKE_POP, baseFeather = true))
    }

    @Test
    fun wireNameRoundTripsAllPresetsWithSafeFallback() {
        for (mode in LyricsWordAnimation.entries) {
            assertEquals(mode, LyricsWordAnimation.fromWireName(mode.wireName))
            assertEquals(mode, LyricsWordAnimation.fromWireName(mode.name.lowercase()))
        }
        assertEquals(LyricsWordAnimation.DEFAULT, LyricsWordAnimation.fromWireName("nonexistent"))
        assertEquals(LyricsWordAnimation.DEFAULT, LyricsWordAnimation.fromWireName(null))
    }
}
