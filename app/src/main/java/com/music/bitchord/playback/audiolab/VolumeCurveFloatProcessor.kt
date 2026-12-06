package com.music.bitchord.playback.audiolab

import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.FloatAudioProcessor
import kotlin.math.abs
import kotlin.math.exp

/**
 * Float32 nonlinear Volume Curve stage matching Mochy's [VolumeCurveSettings].
 *
 * When enabled and [systemVolumeFraction] is known (> 0), scales audio by
 * `curve.gain(v) / v` so the combined hardware × software loudness follows
 * `limit * v^exponent`. When disabled and settled at unity, self-bypasses
 * without touching a single sample.
 */
class VolumeCurveFloatProcessor : FloatAudioProcessor {

    @Volatile
    var settings: VolumeCurveSettings = VolumeCurveSettings()

    @Volatile
    var systemVolumeFraction: Float = 1f

    private var sampleRate = 0
    private var currentGain = 1f
    private var glideCoef = 1f

    val isShaping: Boolean
        get() = settings.enabled || abs(currentGain - 1f) >= SETTLED

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        glideCoef = if (sampleRate > 0) (1.0 - exp(-1.0 / (GLIDE_SECONDS * sampleRate))).toFloat() else 1f
        currentGain = targetGain()
    }

    override fun process(block: AudioBlock) {
        val frames = block.frameCount
        val channels = block.channelCount
        if (frames == 0 || channels < 1 || sampleRate <= 0) return

        val target = targetGain()
        if (abs(target - 1f) < SETTLED && abs(currentGain - 1f) < SETTLED) {
            currentGain = 1f
            return
        }

        val samples = block.samples
        var g = currentGain
        val c = glideCoef
        var idx = 0
        for (f in 0 until frames) {
            g += (target - g) * c
            for (ch in 0 until channels) {
                samples[idx + ch] *= g
            }
            idx += channels
        }
        currentGain = g
    }

    @Deprecated("Deprecated in Java")
    override fun flush() {
        currentGain = targetGain()
    }

    override fun reset() {
        sampleRate = 0
        currentGain = 1f
    }

    private fun targetGain(): Float {
        val cfg = settings
        if (!cfg.enabled) return 1f
        val v = systemVolumeFraction.coerceIn(0f, 1f)
        if (v <= 1e-4f) return 0f
        return (cfg.gain(v) / v).coerceIn(0f, 1f)
    }

    private companion object {
        const val GLIDE_SECONDS = 0.025
        const val SETTLED = 1e-4f
    }
}
