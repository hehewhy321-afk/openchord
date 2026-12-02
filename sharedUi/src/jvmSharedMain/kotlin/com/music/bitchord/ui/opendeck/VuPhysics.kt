// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Analog VU meter ballistics, dBFS-to-VU conversion, and spring physics
 * ported directly from OpenDeck `lib/core/motion/vu_physics.dart`.
 */
internal object VuConstants {
    const val ZERO_VU_DBFS = -14.0
    const val MIN_VU = -20.0
    const val MAX_VU = 3.0
    const val NATURAL_OMEGA = 10.5
    const val DAMPING_RATIO = 0.88

    val MAJOR_TICKS_VU: List<Double> = listOf(-20.0, -10.0, -7.0, -5.0, -3.0, -1.0, 0.0, 1.0, 3.0)

    const val MIN_ANGLE_RAD = -48.0 * PI / 180.0
    const val MAX_ANGLE_RAD = 48.0 * PI / 180.0

    private val minLinear = 10.0.pow(MIN_VU / 20.0)
    private val maxLinear = 10.0.pow(MAX_VU / 20.0)

    fun rmsToDbfs(rms: Double): Double {
        if (rms <= 1e-6) return -60.0
        return (20.0 * ln(rms.coerceIn(1e-6, 1.0)) / ln(10.0)).coerceIn(-60.0, 0.0)
    }

    fun rmsToVu(rms: Double): Double =
        (rmsToDbfs(rms) - ZERO_VU_DBFS).coerceIn(MIN_VU, MAX_VU)

    fun vuToNormalized(vu: Double): Double {
        val clamped = vu.coerceIn(MIN_VU, MAX_VU)
        val linear = 10.0.pow(clamped / 20.0)
        return ((linear - minLinear) / (maxLinear - minLinear)).coerceIn(0.0, 1.0)
    }

    fun vuToAngleRad(vu: Double): Double {
        val t = vuToNormalized(vu)
        return MIN_ANGLE_RAD + (MAX_ANGLE_RAD - MIN_ANGLE_RAD) * t
    }

    fun normalizedToAngleRad(t: Double): Double {
        val clamped = t.coerceIn(0.0, 1.0)
        return MIN_ANGLE_RAD + (MAX_ANGLE_RAD - MIN_ANGLE_RAD) * clamped
    }
}

/** Second-order damped spring state for one analog VU needle. */
internal class VuSpring(
    var position: Double = 0.0,
    var velocity: Double = 0.0,
    private val omega: Double = VuConstants.NATURAL_OMEGA,
    private val damping: Double = VuConstants.DAMPING_RATIO,
) {
    private val maxSubStep = 1.0 / 120.0

    fun step(targetNormalized: Double, dtSeconds: Double) {
        if (dtSeconds <= 0.0) return
        var remaining = dtSeconds.coerceIn(0.0, 0.1)
        val target = targetNormalized.coerceIn(0.0, 1.05)

        while (remaining > 1e-6) {
            val dt = min(remaining, maxSubStep)
            val accel = omega * omega * (target - position) - 2.0 * damping * omega * velocity
            velocity += accel * dt
            position += velocity * dt
            if (position < -0.02) {
                position = -0.02
                if (velocity < 0.0) velocity *= -0.25
            } else if (position > 1.06) {
                position = 1.06
                if (velocity > 0.0) velocity *= -0.25
            }
            remaining -= dt
        }
    }

    fun isSettledAt(targetNormalized: Double, epsilon: Double = 0.002): Boolean =
        abs(position - targetNormalized) < epsilon && abs(velocity) < epsilon * 5.0

    fun snapTo(normalized: Double) {
        position = normalized.coerceIn(0.0, 1.0)
        velocity = 0.0
    }
}

/**
 * Deterministic simulated stereo level generator seeded by track title & artist.
 * Never touches microphone permissions or the native audio engine.
 */
internal class SimulatedLevelEngine {
    private var phase = 0.0

    fun sample(
        title: String,
        artist: String,
        dtSeconds: Double,
        isPlaying: Boolean,
    ): Pair<Double, Double> {
        if (!isPlaying) return 0.0 to 0.0
        val seed = title.hashCode() xor artist.hashCode()
        val tempo = 1.5 + ((seed and 0xF) / 15.0) * 1.2
        phase += dtSeconds * tempo * 2.0 * PI

        val phrase = 0.35 + 0.65 * (0.5 + 0.5 * sin(phase * 0.14 + 0.4))
        val beat = (0.5 + 0.5 * sin(phase)).pow(2.5)
        val harmonic = 0.5 + 0.5 * sin(phase * 2.1 + 0.8)
        val flutterL = 0.5 + 0.5 * cos(phase * 3.7 + (seed % 7))
        val flutterR = 0.5 + 0.5 * sin(phase * 3.4 + (seed % 11))

        val leftRms = (0.025 + phrase * (0.075 * beat + 0.045 * harmonic) + 0.035 * flutterL)
            .coerceIn(0.015, 0.245)
        val rightRms = (0.025 + phrase * (0.070 * beat + 0.048 * harmonic) + 0.035 * flutterR)
            .coerceIn(0.015, 0.245)

        return VuConstants.vuToNormalized(VuConstants.rmsToVu(leftRms)) to
            VuConstants.vuToNormalized(VuConstants.rmsToVu(rightRms))
    }
}
