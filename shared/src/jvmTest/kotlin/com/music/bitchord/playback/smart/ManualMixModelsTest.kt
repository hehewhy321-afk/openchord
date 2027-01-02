// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.playback.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualMixModelsTest {

    @Test
    fun allSixPresetsProduceVisibleNonGaplessTransitions() {
        for (preset in ManualMixPreset.entries) {
            val recipe = recipeForPreset("out1", "in1", preset, bars = 4)
            val plan = applyManualRecipe(
                base = TransitionPlan(transitionStyle = TransitionStyle.GAPLESS),
                recipe = recipe,
                outDurationSec = 200.0,
                outBpm = 120.0,
            )
            assertTrue("Preset $preset must show marker", plan.markerVisible)
            assertTrue("Preset $preset must have positive fade", plan.fadeSeconds >= 1.5)
            assertTrue("Preset $preset must end near track end", plan.transitionEnd <= 200.0)
            assertTrue("Preset $preset must start before end", plan.transitionStart < plan.transitionEnd)
            assertEquals("manual_${preset.name.lowercase()}", plan.mixStyle)
        }
    }

    @Test
    fun barDurationAndEffectsMapAccurately() {
        val drop = recipeForPreset("a", "b", ManualMixPreset.DROP, bars = 2)
        val dropPlan = applyManualRecipe(TransitionPlan(), drop, outDurationSec = 180.0, outBpm = 120.0)
        assertTrue("Echo out sets echoSeconds > 0", dropPlan.echoSeconds > 0.0)
        assertTrue("Drop enables bass swap", dropPlan.bassSwap)
        assertEquals(TransitionStyle.DJ_FILTER, dropPlan.transitionStyle)

        val blend = recipeForPreset("a", "b", ManualMixPreset.BLEND, bars = 8)
        val blendPlan = applyManualRecipe(TransitionPlan(), blend, outDurationSec = 180.0, outBpm = 128.0)
        assertTrue("Blend fade (${blendPlan.fadeSeconds}) should be much longer than drop (${dropPlan.fadeSeconds})", blendPlan.fadeSeconds > dropPlan.fadeSeconds * 3.0)
    }
}
