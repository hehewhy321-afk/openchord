package com.music.bitchord.playback.audiolab

import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.FloatAudioProcessor
import com.music.bitchord.playback.audiolab.ReverbSettings
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Float32 Freeverb room simulator matching Mochy's ReverbAudioProcessor:
 * 8 damped comb filters into 4 allpass diffusers per channel (right channel detuned by
 * [STEREO_SPREAD] samples for stereo width), preceded by a mono pre-delay line and 1-pole
 * high-pass low-cut filter so sub-bass stays tight and dry.
 *
 * Self-bypasses without touching a single sample when disabled and settled dry.
 */
class ReverbFloatProcessor : FloatAudioProcessor {

    @Volatile
    var settings: ReverbSettings = ReverbSettings()

    private var sampleRate = 0
    private var channelCount = 0

    private var combsL: Array<Comb> = emptyArray()
    private var combsR: Array<Comb> = emptyArray()
    private var allpassL: Array<Allpass> = emptyArray()
    private var allpassR: Array<Allpass> = emptyArray()
    private var preDelay = FloatArray(1)
    private var preDelayIndex = 0
    private var lowCutState = 0f
    private var lowCutInput = 0f

    private var amount = 0f
    private var wet1 = 0f
    private var wet2 = 0f
    private var dryGain = 1f
    private var mix = 0f
    private var roomEmpty = true

    val isShaping: Boolean
        get() = settings.enabled || amount > 0f

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        if (sampleRate > 0 && channelCount in 1..2) {
            build(sampleRate)
        } else {
            combsL = emptyArray()
            combsR = emptyArray()
            allpassL = emptyArray()
            allpassR = emptyArray()
            preDelay = FloatArray(1)
            roomEmpty = true
        }
        snapGains()
    }

    override fun process(block: AudioBlock) {
        val frames = block.frameCount
        if (frames == 0 || sampleRate <= 0 || block.channelCount !in 1..2 || combsL.isEmpty()) return

        val params = settings
        val target = if (params.enabled) 1f else 0f
        if (target == 0f && amount == 0f) {
            if (!roomEmpty) clearRoom()
            return
        }

        roomEmpty = false
        val channels = block.channelCount
        val samples = block.samples

        val feedback = params.roomSize.coerceIn(0f, 1f) * SCALE_ROOM + OFFSET_ROOM
        val damp = params.damping.coerceIn(0f, 1f) * SCALE_DAMP
        for (c in combsL) c.set(feedback, damp)
        for (c in combsR) c.set(feedback, damp)

        val delayFrames = (params.preDelayMs.coerceIn(0f, MAX_PRE_DELAY_MS) / 1000f * sampleRate)
            .roundToInt()
            .coerceIn(0, preDelay.size - 1)
        val lowCut = exp(-2.0 * PI * params.lowCutHz.coerceIn(10f, 2000f) / sampleRate).toFloat()

        val width = params.width.coerceIn(0f, 1f)
        val wetLevel = params.wet.coerceIn(0f, 1f) * SCALE_WET
        val targetWet1 = wetLevel * (width * 0.5f + 0.5f)
        val targetWet2 = wetLevel * ((1f - width) * 0.5f)
        val targetDry = params.dry.coerceIn(0f, 1f)
        val targetMix = params.mix.coerceIn(0f, 1f)

        val step = 1f / frames
        val toggleStep = 1f / (sampleRate * TOGGLE_SECONDS)
        val dWet1 = (targetWet1 - wet1) * step
        val dWet2 = (targetWet2 - wet2) * step
        val dDry = (targetDry - dryGain) * step
        val dMix = (targetMix - mix) * step

        var idx = 0
        for (f in 0 until frames) {
            val inL = samples[idx]
            val inR = if (channels == 2) samples[idx + 1] else inL

            amount = if (target > amount) minOf(target, amount + toggleStep) else maxOf(target, amount - toggleStep)
            wet1 += dWet1
            wet2 += dWet2
            dryGain += dDry
            mix += dMix

            val send = (inL + inR) * FIXED_GAIN
            preDelay[preDelayIndex] = send
            var read = preDelayIndex - delayFrames
            if (read < 0) read += preDelay.size
            preDelayIndex = if (preDelayIndex + 1 == preDelay.size) 0 else preDelayIndex + 1
            val delayed = preDelay[read]
            lowCutState = lowCut * (lowCutState + delayed - lowCutInput)
            lowCutInput = delayed
            val input = lowCutState + ANTI_DENORMAL

            var accL = 0f
            var accR = 0f
            for (c in combsL) accL += c.process(input)
            for (a in allpassL) accL = a.process(accL)
            if (channels == 2) {
                for (c in combsR) accR += c.process(input)
                for (a in allpassR) accR = a.process(accR)
            }

            val g = amount * mix
            if (channels == 2) {
                val roomL = accL * wet1 + accR * wet2 + inL * dryGain
                val roomR = accR * wet1 + accL * wet2 + inR * dryGain
                samples[idx] = inL + (roomL - inL) * g
                samples[idx + 1] = inR + (roomR - inR) * g
                idx += 2
            } else {
                val room = accL * (wet1 + wet2) + inL * dryGain
                samples[idx] = inL + (room - inL) * g
                idx++
            }
        }
        wet1 = targetWet1
        wet2 = targetWet2
        dryGain = targetDry
        mix = targetMix
    }

    @Deprecated("Deprecated in Java")
    override fun flush() {
        clearRoom()
        snapGains()
    }

    override fun reset() {
        clearRoom()
        sampleRate = 0
        channelCount = 0
        amount = 0f
    }

    private fun snapGains() {
        val params = settings
        amount = if (params.enabled) 1f else 0f
        val width = params.width.coerceIn(0f, 1f)
        val wetLevel = params.wet.coerceIn(0f, 1f) * SCALE_WET
        wet1 = wetLevel * (width * 0.5f + 0.5f)
        wet2 = wetLevel * ((1f - width) * 0.5f)
        dryGain = params.dry.coerceIn(0f, 1f)
        mix = params.mix.coerceIn(0f, 1f)
    }

    private fun clearRoom() {
        combsL.forEach { it.clear() }
        combsR.forEach { it.clear() }
        allpassL.forEach { it.clear() }
        allpassR.forEach { it.clear() }
        preDelay.fill(0f)
        preDelayIndex = 0
        lowCutState = 0f
        lowCutInput = 0f
        roomEmpty = true
    }

    private fun build(rate: Int) {
        val k = rate / 44_100f
        combsL = Array(COMB_TUNING.size) { Comb((COMB_TUNING[it] * k).roundToInt()) }
        combsR = Array(COMB_TUNING.size) { Comb(((COMB_TUNING[it] + STEREO_SPREAD) * k).roundToInt()) }
        allpassL = Array(ALLPASS_TUNING.size) { Allpass((ALLPASS_TUNING[it] * k).roundToInt()) }
        allpassR = Array(ALLPASS_TUNING.size) { Allpass(((ALLPASS_TUNING[it] + STEREO_SPREAD) * k).roundToInt()) }
        preDelay = FloatArray((rate * MAX_PRE_DELAY_MS / 1000f).roundToInt() + 2)
        preDelayIndex = 0
        roomEmpty = false
        clearRoom()
    }

    private class Comb(size: Int) {
        private val line = FloatArray(size.coerceAtLeast(1))
        private var index = 0
        private var store = 0f
        private var feedback = 0.84f
        private var damp1 = 0.2f
        private var damp2 = 0.8f

        fun set(feedback: Float, damp: Float) {
            this.feedback = feedback
            damp1 = damp
            damp2 = 1f - damp
        }

        fun process(input: Float): Float {
            val output = line[index]
            store = output * damp2 + store * damp1
            line[index] = input + store * feedback
            index = if (index + 1 == line.size) 0 else index + 1
            return output
        }

        fun clear() {
            line.fill(0f)
            store = 0f
            index = 0
        }
    }

    private class Allpass(size: Int) {
        private val line = FloatArray(size.coerceAtLeast(1))
        private var index = 0

        fun process(input: Float): Float {
            val buffered = line[index]
            line[index] = input + buffered * 0.5f
            index = if (index + 1 == line.size) 0 else index + 1
            return buffered - input
        }

        fun clear() {
            line.fill(0f)
            index = 0
        }
    }

    companion object {
        private val COMB_TUNING = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        private val ALLPASS_TUNING = intArrayOf(556, 441, 341, 225)
        private const val STEREO_SPREAD = 23
        private const val FIXED_GAIN = 0.015f
        private const val SCALE_WET = 3f
        private const val SCALE_DAMP = 0.4f
        private const val SCALE_ROOM = 0.28f
        private const val OFFSET_ROOM = 0.7f
        private const val MAX_PRE_DELAY_MS = 150f
        private const val TOGGLE_SECONDS = 0.15f
        private const val ANTI_DENORMAL = 1e-18f
    }
}
