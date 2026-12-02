// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VuPhysicsTest {

    @Test
    fun vuSpringSettlesAtTargetAndRespectsBounds() {
        val spring = VuSpring()
        for (i in 0 until 240) {
            spring.step(0.7, 1.0 / 60.0)
        }
        assertTrue(spring.position in 0.65..0.75, "Expected settled near 0.7, got ${spring.position}")

        for (i in 0 until 300) {
            spring.step(0.0, 1.0 / 60.0)
        }
        assertTrue(spring.isSettledAt(0.0), "Expected settled at 0.0, got ${spring.position}")
        assertEquals(0.0, spring.position, 0.01)
    }

    @Test
    fun vuSpringSnapZeroesVelocity() {
        val spring = VuSpring()
        spring.step(1.0, 0.05)
        spring.snapTo(0.25)
        assertEquals(0.25, spring.position, 1e-6)
        assertEquals(0.0, spring.velocity, 1e-6)
    }

    @Test
    fun simulatedLevelEngineProducesBoundedStereoLevels() {
        val engine = SimulatedLevelEngine()
        var sawPositive = false
        for (frame in 0 until 120) {
            val (left, right) = engine.sample(
                title = "Midnight Walk",
                artist = "OpenDeck Ensemble",
                dtSeconds = 1.0 / 60.0,
                isPlaying = true,
            )
            assertTrue(left in 0.0..1.0, "Left out of bounds: $left")
            assertTrue(right in 0.0..1.0, "Right out of bounds: $right")
            if (left > 0.05 && right > 0.05) sawPositive = true
        }
        assertTrue(sawPositive, "Expected active playback to drive VU meter levels above noise floor")

        val (silentL, silentR) = engine.sample(
            title = "Midnight Walk",
            artist = "OpenDeck Ensemble",
            dtSeconds = 0.016,
            isPlaying = false,
        )
        assertEquals(0.0, silentL, 1e-6)
        assertEquals(0.0, silentR, 1e-6)
    }
}
