package com.music.bitchord.playback.audiolab

import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.FloatAudioProcessor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Float32 8D Audio orbit panner + subtle room halo matching Mochy's 8D Audio stage.
 * Smoothly rotates stereo energy around the listener's head at [EightDSettings.rotationSpeedHz]
 * with depth [EightDSettings.depth] and blends a light stereo room halo controlled by
 * [EightDSettings.reverbLevel].
 *
 * Self-bypasses byte-identically when disabled and faded out.
 */
class EightDFloatProcessor : FloatAudioProcessor {

    @Volatile
    var settings: EightDSettings = EightDSettings()

    private var sampleRate = 0
    private var phase = 0.0
    private var smoothedEnabled = 0f
    private var smoothedDepth = 0f

    // Light stereo Schroeder room halo for 8D depth
    private var haloL = FloatArray(1)
    private var haloR = FloatArray(1)
    private var haloIdxL = 0
    private var haloIdxR = 0
    private var haloLpL = 0f
    private var haloLpR = 0f
    private var haloEmpty = true

    val isShaping: Boolean
        get() = settings.enabled || smoothedEnabled > 0f

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        if (sampleRate > 0 && channelCount == 2) {
            val lenL = (sampleRate * 0.037f).roundToInt().coerceAtLeast(16)
            val lenR = (sampleRate * 0.043f).roundToInt().coerceAtLeast(16)
            if (haloL.size != lenL) haloL = FloatArray(lenL)
            if (haloR.size != lenR) haloR = FloatArray(lenR)
        } else {
            haloL = FloatArray(1)
            haloR = FloatArray(1)
        }
        clearHalo()
        smoothedEnabled = if (settings.enabled) 1f else 0f
        smoothedDepth = settings.depth.coerceIn(0f, 1f)
    }

    override fun process(block: AudioBlock) {
        val frames = block.frameCount
        if (frames == 0 || sampleRate <= 0 || block.channelCount != 2) return

        val cfg = settings
        val targetEnabled = if (cfg.enabled) 1f else 0f
        if (targetEnabled == 0f && smoothedEnabled == 0f) {
            if (!haloEmpty) clearHalo()
            return
        }

        haloEmpty = false
        val targetDepth = cfg.depth.coerceIn(0f, 1f)
        val reverbLevel = cfg.reverbLevel.coerceIn(0f, 1f) * 0.28f
        val speed = cfg.rotationSpeedHz.coerceIn(0.05f, 0.5f).toDouble()
        val smoothingStep = 1f / (sampleRate * SMOOTHING_SECONDS).coerceAtLeast(1f)
        val phaseStep = TWO_PI * speed / sampleRate
        val samples = block.samples

        var idx = 0
        var frame = 0
        while (frame < frames) {
            val sub = min(TRIG_BLOCK_FRAMES, frames - frame)
            val pan = sin(phase) * smoothedDepth
            val theta = (pan + 1.0) * PI * 0.25
            val gainL = (cos(theta) * SQRT2_INV_GAIN).toFloat()
            val gainR = (sin(theta) * SQRT2_INV_GAIN).toFloat()

            for (b in 0 until sub) {
                smoothedEnabled = approach(smoothedEnabled, targetEnabled, smoothingStep)
                smoothedDepth = approach(smoothedDepth, targetDepth, smoothingStep)

                val l = samples[idx]
                val r = samples[idx + 1]

                var wetL = l * gainL
                var wetR = r * gainR

                if (reverbLevel > 0.001f && haloL.size > 1) {
                    val tapL = haloL[haloIdxL]
                    val tapR = haloR[haloIdxR]
                    haloLpL += 0.35f * (tapL - haloLpL)
                    haloLpR += 0.35f * (tapR - haloLpR)
                    haloL[haloIdxL] = wetL + haloLpR * 0.42f + ANTI_DENORMAL
                    haloR[haloIdxR] = wetR + haloLpL * 0.42f + ANTI_DENORMAL
                    haloIdxL = if (haloIdxL + 1 == haloL.size) 0 else haloIdxL + 1
                    haloIdxR = if (haloIdxR + 1 == haloR.size) 0 else haloIdxR + 1
                    wetL += haloLpL * reverbLevel
                    wetR += haloLpR * reverbLevel
                }

                samples[idx] = l + (wetL - l) * smoothedEnabled
                samples[idx + 1] = r + (wetR - r) * smoothedEnabled
                idx += 2
            }
            phase = (phase + phaseStep * sub) % TWO_PI
            frame += sub
        }
    }

    @Deprecated("Deprecated in Java")
    override fun flush() {
        phase = 0.0
        clearHalo()
        smoothedEnabled = if (settings.enabled) 1f else 0f
        smoothedDepth = settings.depth.coerceIn(0f, 1f)
    }

    override fun reset() {
        sampleRate = 0
        phase = 0.0
        smoothedEnabled = 0f
        smoothedDepth = 0f
        clearHalo()
    }

    private fun clearHalo() {
        haloL.fill(0f)
        haloR.fill(0f)
        haloIdxL = 0
        haloIdxR = 0
        haloLpL = 0f
        haloLpR = 0f
        haloEmpty = true
    }

    private fun approach(current: Float, target: Float, step: Float): Float = when {
        current < target -> min(target, current + step)
        current > target -> max(target, current - step)
        else -> current
    }

    private companion object {
        const val TRIG_BLOCK_FRAMES = 16
        const val SMOOTHING_SECONDS = 0.015f
        const val TWO_PI = 2.0 * PI
        const val SQRT2_INV_GAIN = 1.41421356237
        const val ANTI_DENORMAL = 1e-18f
    }
}
