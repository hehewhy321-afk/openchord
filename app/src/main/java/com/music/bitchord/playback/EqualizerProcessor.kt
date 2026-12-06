package com.music.bitchord.playback

import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.FloatAudioProcessor
import com.music.bitchord.playback.audio.PcmBoundary
import com.music.bitchord.playback.audiolab.Biquad
import com.music.bitchord.playback.audiolab.ParametricEq
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * 10-band parametric equaliser, tone controls, pre-amp and left/right balance.
 *
 * ## The layout
 *
 * [EqLayout] fixes the layout of sections. Bands 0 and 9 are shelves (cornered
 * at 60 Hz and 14 kHz); the eight between them are peaking bells. The tone
 * controls (Bass / Treble) share the two shelf sections rather than sitting in
 * series with them, so a curve that touches both adds the two gains together.
 *
 * Balance is an output trim rather than an extra section, and does not run at
 * all for mono files — see [onConfigure].
 *
 * ## State-variable filters
 *
 * Implemented as two-integrator state-variable sections using the bilinear
 * transform with frequency pre-warping (the standard trapezoidal SVF). Chosen
 * because SVFs decouple frequency from Q — changing gain or bandwidth does not
 * shift the centre — and because their internal states stay bounded under
 * parameter modulation, which lets the user drag a band smoothly without
 * generating transients.
 *
 * ## Gliding
 *
 * Every slider change is a target, not a step. The processor updates its
 * coefficients once per [GLIDE_FRAMES] frames, chasing the target curve
 * smoothly. This turns an abrupt preset switch into a short, inaudible glide
 * instead of a transient that would clip or click.
 *
 * ## Overs
 *
 * The make-up only takes back half of a boost ([EqCurve.preampDb]), so the
 * odd peak can land past full scale. On the float path that is left alone
 * here — a later stage may well turn it back down — and caught at the end of
 * the chain by [LoudnessProcessor]'s limiter, which [isShaping] keeps engaged.
 * The 16-bit path has nowhere to keep it, so it runs its own [PeakLimiter].
 */
@UnstableApi
class EqualizerProcessor : BaseAudioProcessor() {

    /** What the processor is aiming at. Swapped whole, never mutated in place. */
    private class Tuning(val curve: EqCurve, val balance: Float) {
        companion object {
            val OFF = Tuning(EqCurve.FLAT, 0f)
        }
    }

    @Volatile
    private var target: Tuning = Tuning.OFF

    @Volatile
    private var parametricTarget: ParametricEq? = null

    @Volatile
    private var parametricBalance: Float = 0f

    private var activeParametric: ParametricEq? = null
    private var activeParametricRate: Int = 0
    private var activeBiquadCount: Int = 0
    private var activeBiquadCoefs: DoubleArray = DoubleArray(0)
    private var biquadState: DoubleArray = DoubleArray(0)
    private var parametricFade: Float = 1f
    private var previousBiquadCount: Int = 0
    private var previousBiquadCoefs: DoubleArray = DoubleArray(0)
    private var previousParametricPreamp: Double = 1.0
    private var previousBiquadState: DoubleArray = DoubleArray(0)

    private var channelCount = 0
    private var sampleRate = 0

    private val currentGainDb = FloatArray(EqLayout.SLOTS)
    private val currentQ = FloatArray(EqLayout.SLOTS) { 0.707f }
    private var currentPreampDb = 0f
    private var currentBalance = 0f

    private val coeffA1 = FloatArray(EqLayout.SLOTS)
    private val coeffA2 = FloatArray(EqLayout.SLOTS)
    private val coeffA3 = FloatArray(EqLayout.SLOTS)
    private val mixInput = FloatArray(EqLayout.SLOTS)
    private val mixBand = FloatArray(EqLayout.SLOTS)
    private val mixLow = FloatArray(EqLayout.SLOTS)

    /** Which sections are worth running this sub-block, and how many. */
    private val activeSlots = IntArray(EqLayout.SLOTS)
    private val running = BooleanArray(EqLayout.SLOTS)

    /** Two integrator states per section, per channel. */
    private var state = FloatArray(0)

    /** Output trim per channel: make-up attenuation, and balance where stereo. */
    private var channelGain = FloatArray(0)

    /** One frame held back on the 16-bit path, so the limiter can see every channel of it. */
    private var frame = FloatArray(0)

    private val limiter = PeakLimiter()

    /**
     * Whether the last float block came out altered. Read by [DspChain] on the
     * audio thread to keep the end-of-chain limiter engaged for as long as
     * this can be pushing peaks past full scale.
     */
    var isShaping: Boolean = false
        private set

    /**
     * Aims the equaliser. Called from whoever owns the settings, not from the
     * audio thread; nothing here is read until the next sub-block boundary.
     *
     * `enabled = false` is a flat curve and a centred balance rather than a
     * bypass flag, so switching the equaliser off glides down to nothing like
     * every other change instead of cutting the current curve out from under a
     * playing track.
     */
    fun setTuning(enabled: Boolean, curve: EqCurve, balance: Float) {
        target = if (enabled) Tuning(curve, balance.coerceIn(-1f, 1f)) else Tuning.OFF
    }

    /**
     * Drives the equalizer with an arbitrary Mochy [ParametricEq] cascade (parametric nodes +
     * AutoEQ correction + preamp). Passing `null` returns control to [setTuning].
     */
    fun setParametric(eq: ParametricEq?, balance: Float = 0f) {
        parametricTarget = eq
        parametricBalance = balance.coerceIn(-1f, 1f)
    }

    val isEnabled: Boolean
        get() = parametricTarget != null || target !== Tuning.OFF

    /**
     * Configures the Float32 DSP engine for [sampleRate] and [channelCount].
     */
    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        val requiredSize = channelCount * EqLayout.SLOTS * 2
        if (state.size != requiredSize) {
            state = FloatArray(requiredSize)
        }
        if (channelGain.size != channelCount) {
            channelGain = FloatArray(channelCount) { 1f }
        }
        if (frame.size != channelCount) {
            frame = FloatArray(channelCount)
        }
        running.fill(false)
        limiter.configure(sampleRate)
        snapToTarget()
    }

    /**
     * Processes interleaved Float32 audio samples in [block] in-place.
     * Preserves dynamic headroom without clamping to [-1.0f, +1.0f].
     */
    fun process(block: AudioBlock) {
        val frameCount = block.frameCount
        if (frameCount == 0 || channelCount < 1 || sampleRate <= 0) return

        val paramEq = parametricTarget
        if (paramEq != null) {
            processParametric(block, paramEq)
            return
        } else if (activeParametric != null) {
            activeParametric = null
            activeBiquadCount = 0
            activeBiquadCoefs = DoubleArray(0)
            previousBiquadCount = 0
            previousBiquadCoefs = DoubleArray(0)
            biquadState = DoubleArray(0)
            previousBiquadState = DoubleArray(0)
            parametricFade = 1f
        }

        val tuning = target
        if (isFlat(tuning) && isSettled(tuning)) {
            isShaping = false
            return
        }
        isShaping = true

        var remaining = frameCount
        var frameOffset = 0
        while (remaining > 0) {
            val subBlock = min(remaining, GLIDE_FRAMES)
            glideTowards(tuning)
            val active = prepareSections()
            prepareChannelGains()

            for (f in 0 until subBlock) {
                val baseIdx = (frameOffset + f) * channelCount
                for (channel in 0 until channelCount) {
                    var sample = block.samples[baseIdx + channel]
                    for (index in 0 until active) {
                        sample = section(activeSlots[index], channel, sample)
                    }
                    // Headroom is preserved: sample is stored directly as Float
                    block.samples[baseIdx + channel] = sample * channelGain[channel]
                }
            }
            flushDenormals(active)
            frameOffset += subBlock
            remaining -= subBlock
        }
    }

    /**
     * 16-bit PCM, any channel count.
     */
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount < 1) {
            Log.w(
                TAG,
                "Equaliser inactive: encoding=${inputAudioFormat.encoding} " +
                    "channels=${inputAudioFormat.channelCount} is not 16-bit PCM",
            )
            return AudioProcessor.AudioFormat.NOT_SET
        }
        configure(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        return inputAudioFormat
    }

    override fun onFlush() {
        state.fill(0f)
        biquadState.fill(0.0)
        previousBiquadState.fill(0.0)
        parametricFade = 1f
        running.fill(false)
        limiter.reset()
        snapToTarget()
    }

    override fun onReset() {
        state = FloatArray(0)
        biquadState = DoubleArray(0)
        previousBiquadState = DoubleArray(0)
        activeParametric = null
        activeBiquadCount = 0
        activeBiquadCoefs = DoubleArray(0)
        previousBiquadCount = 0
        previousBiquadCoefs = DoubleArray(0)
        parametricFade = 1f
        channelGain = FloatArray(0)
        frame = FloatArray(0)
        running.fill(false)
        limiter.reset()
        isShaping = false
        channelCount = 0
        sampleRate = 0
    }

    private fun processParametric(block: AudioBlock, eq: ParametricEq) {
        if (activeParametric != eq || activeParametricRate != sampleRate) {
            if (activeBiquadCount > 0 && activeParametricRate == sampleRate) {
                previousBiquadCount = activeBiquadCount
                previousBiquadCoefs = activeBiquadCoefs.copyOf()
                previousParametricPreamp = 10.0.pow((activeParametric?.preamp ?: 0.0) / 20.0)
                previousBiquadState = biquadState.copyOf()
                parametricFade = 0f
            } else {
                previousBiquadCount = 0
                previousBiquadCoefs = DoubleArray(0)
                parametricFade = 1f
            }
            activeParametric = eq
            activeParametricRate = sampleRate
            val enabledBands = eq.bands.filter { it.enabled }
            activeBiquadCount = enabledBands.size
            activeBiquadCoefs = DoubleArray(activeBiquadCount * Biquad.Stride)
            for (i in enabledBands.indices) {
                Biquad.coefficients(enabledBands[i], sampleRate, activeBiquadCoefs, i * Biquad.Stride)
            }
            val needed = activeBiquadCount * channelCount * 2
            biquadState = DoubleArray(needed)
        }

        val preampLin = 10.0.pow(eq.preamp / 20.0)
        val bal = parametricBalance
        val balL = if (channelCount == 2 && bal > 0f) (1f - bal).toDouble() else 1.0
        val balR = if (channelCount == 2 && bal < 0f) (1f + bal).toDouble() else 1.0

        if (activeBiquadCount == 0 && abs(eq.preamp) < 0.01 && abs(bal) < SETTLED_BALANCE && parametricFade >= 1f) {
            isShaping = false
            return
        }
        isShaping = true

        val samples = block.samples
        val frames = block.frameCount
        val fadeStep = 1f / (sampleRate * 0.015f).coerceAtLeast(1f)
        val newCount = activeBiquadCount
        val newCoefs = activeBiquadCoefs
        val oldCount = previousBiquadCount
        val oldCoefs = previousBiquadCoefs

        for (f in 0 until frames) {
            val base = f * channelCount
            val fading = parametricFade < 1f && oldCount > 0
            val mix = if (fading) {
                parametricFade = min(1f, parametricFade + fadeStep)
                parametricFade.toDouble()
            } else {
                1.0
            }
            for (ch in 0 until channelCount) {
                val input = samples[base + ch].toDouble()
                var yNew = input * preampLin
                for (b in 0 until newCount) {
                    val c = b * Biquad.Stride
                    val b0 = newCoefs[c]
                    val b1 = newCoefs[c + 1]
                    val b2 = newCoefs[c + 2]
                    val a1 = newCoefs[c + 3]
                    val a2 = newCoefs[c + 4]
                    val sIdx = (b * channelCount + ch) * 2
                    val z1 = biquadState[sIdx]
                    val z2 = biquadState[sIdx + 1]
                    val y = b0 * yNew + z1
                    biquadState[sIdx] = b1 * yNew - a1 * y + z2
                    biquadState[sIdx + 1] = b2 * yNew - a2 * y
                    yNew = y
                }
                val finalOut = if (fading) {
                    var yOld = input * previousParametricPreamp
                    for (b in 0 until oldCount) {
                        val c = b * Biquad.Stride
                        val b0 = oldCoefs[c]
                        val b1 = oldCoefs[c + 1]
                        val b2 = oldCoefs[c + 2]
                        val a1 = oldCoefs[c + 3]
                        val a2 = oldCoefs[c + 4]
                        val sIdx = (b * channelCount + ch) * 2
                        val z1 = previousBiquadState[sIdx]
                        val z2 = previousBiquadState[sIdx + 1]
                        val y = b0 * yOld + z1
                        previousBiquadState[sIdx] = b1 * yOld - a1 * y + z2
                        previousBiquadState[sIdx + 1] = b2 * yOld - a2 * y
                        yOld = y
                    }
                    yOld + (yNew - yOld) * mix
                } else {
                    yNew
                }
                val chBal = when {
                    channelCount != 2 -> 1.0
                    ch == 0 -> balL
                    else -> balR
                }
                samples[base + ch] = (finalOut * chBal).toFloat()
            }
        }
        if (parametricFade >= 1f && previousBiquadCount > 0) {
            previousBiquadCount = 0
            previousBiquadCoefs = DoubleArray(0)
            previousBiquadState = DoubleArray(0)
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerFrame = BYTES_PER_SAMPLE * channelCount
        if (bytesPerFrame == 0) return
        val frameCount = inputBuffer.remaining() / bytesPerFrame
        if (frameCount == 0) return
        val outputBuffer = replaceOutputBuffer(frameCount * bytesPerFrame)

        val tuning = target
        if (isFlat(tuning) && isSettled(tuning)) {
            limiter.reset()
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        outputBuffer.order(ByteOrder.nativeOrder())

        val invScale = 1.0f / 32768.0f
        var remaining = frameCount
        while (remaining > 0) {
            val block = min(remaining, GLIDE_FRAMES)
            glideTowards(tuning)
            val active = prepareSections()
            prepareChannelGains()

            repeat(block) {
                var peak = 0f
                for (channel in 0 until channelCount) {
                    var sample = inputBuffer.short.toFloat() * invScale
                    for (index in 0 until active) {
                        sample = section(activeSlots[index], channel, sample)
                    }
                    sample *= channelGain[channel]
                    frame[channel] = sample
                    if (abs(sample) > peak) peak = abs(sample)
                }
                val gain = limiter.gainFor(peak)
                for (channel in 0 until channelCount) {
                    outputBuffer.putShort(PcmBoundary.clamp16FromFloat(frame[channel] * gain))
                }
            }
            flushDenormals(active)
            remaining -= block
        }
        outputBuffer.flip()
    }

    // ---- Gliding -----------------------------------------------------------

    private fun snapToTarget() {
        val tuning = target
        tuning.curve.gainsDb.copyInto(currentGainDb)
        tuning.curve.qs.copyInto(currentQ)
        currentPreampDb = tuning.curve.preampDb
        currentBalance = tuning.balance
    }

    private fun glideTowards(tuning: Tuning) {
        for (slot in 0 until EqLayout.SLOTS) {
            currentGainDb[slot] = linearGlide(currentGainDb[slot], tuning.curve.gainsDb[slot])
            currentQ[slot] = geometricGlide(currentQ[slot], tuning.curve.qs[slot])
        }
        currentPreampDb = linearGlide(currentPreampDb, tuning.curve.preampDb)
        currentBalance = linearGlide(currentBalance, tuning.balance)
    }

    private fun linearGlide(current: Float, target: Float): Float =
        current + (target - current) * GLIDE_RATE

    private fun geometricGlide(current: Float, target: Float): Float {
        val from = ln(current.coerceAtLeast(MIN_Q))
        val to = ln(target.coerceAtLeast(MIN_Q))
        return exp(from + (to - from) * GLIDE_RATE)
    }

    private fun isFlat(tuning: Tuning): Boolean =
        abs(tuning.balance) < SETTLED_BALANCE &&
            abs(tuning.curve.preampDb) < SETTLED_DB &&
            tuning.curve.gainsDb.all { abs(it) < SETTLED_DB }

    private fun isSettled(tuning: Tuning): Boolean {
        if (abs(currentBalance - tuning.balance) >= SETTLED_BALANCE) return false
        if (abs(currentPreampDb - tuning.curve.preampDb) >= SETTLED_DB) return false
        for (slot in 0 until EqLayout.SLOTS) {
            if (abs(currentGainDb[slot] - tuning.curve.gainsDb[slot]) >= SETTLED_DB) return false
        }
        return true
    }

    // ---- Coefficients ------------------------------------------------------

    private fun prepareSections(): Int {
        var active = 0
        for (slot in 0 until EqLayout.SLOTS) {
            if (abs(currentGainDb[slot]) >= SETTLED_DB) {
                updateCoefficients(slot)
                activeSlots[active++] = slot
                running[slot] = true
            } else if (running[slot]) {
                clearState(slot)
                running[slot] = false
            }
        }
        return active
    }

    private fun updateCoefficients(slot: Int) {
        if (sampleRate <= 0) return
        val spec = EqLayout.slots[slot]
        val a = 10f.pow(currentGainDb[slot] / 40f)
        val q = currentQ[slot].coerceAtLeast(MIN_Q)
        val base = tan(Math.PI * usableFrequency(spec.frequencyHz) / sampleRate).toFloat()
        val g: Float
        val k: Float
        when (spec.kind) {
            FilterKind.BELL -> {
                g = base
                k = 1f / (q * a)
                mixInput[slot] = 1f
                mixBand[slot] = k * (a * a - 1f)
                mixLow[slot] = 0f
            }
            FilterKind.LOW_SHELF -> {
                g = base / sqrt(a)
                k = 1f / q
                mixInput[slot] = 1f
                mixBand[slot] = k * (a - 1f)
                mixLow[slot] = a * a - 1f
            }
            FilterKind.HIGH_SHELF -> {
                g = base * sqrt(a)
                k = 1f / q
                mixInput[slot] = a * a
                mixBand[slot] = k * (1f - a) * a
                mixLow[slot] = 1f - a * a
            }
        }
        val d = 1f / (1f + g * (g + k))
        coeffA1[slot] = d
        coeffA2[slot] = g * d
        coeffA3[slot] = g * (g * d)
    }

    private fun usableFrequency(hz: Float): Float =
        hz.coerceIn(MIN_HZ, sampleRate * MAX_FREQUENCY_FRACTION)

    private fun prepareChannelGains() {
        val preamp = 10f.pow(currentPreampDb / 20f)
        if (channelCount == 2) {
            channelGain[0] = preamp * min(1f, 1f - currentBalance)
            channelGain[1] = preamp * min(1f, 1f + currentBalance)
        } else {
            channelGain.fill(preamp)
        }
    }

    // ---- Filter ------------------------------------------------------------

    private fun section(slot: Int, channel: Int, input: Float): Float {
        val i = (channel * EqLayout.SLOTS + slot) * 2
        val ic1 = state[i]
        val ic2 = state[i + 1]
        val v3 = input - ic2
        val v1 = coeffA1[slot] * ic1 + coeffA2[slot] * v3
        val v2 = ic2 + coeffA2[slot] * ic1 + coeffA3[slot] * v3
        state[i] = 2f * v1 - ic1
        state[i + 1] = 2f * v2 - ic2
        return mixInput[slot] * input + mixBand[slot] * v1 + mixLow[slot] * v2
    }

    private fun clearState(slot: Int) {
        for (channel in 0 until channelCount) {
            val i = (channel * EqLayout.SLOTS + slot) * 2
            state[i] = 0f
            state[i + 1] = 0f
        }
    }

    private fun flushDenormals(active: Int) {
        for (index in 0 until active) {
            val slot = activeSlots[index]
            for (channel in 0 until channelCount) {
                val i = (channel * EqLayout.SLOTS + slot) * 2
                if (abs(state[i]) < DENORMAL_FLOOR) state[i] = 0f
                if (abs(state[i + 1]) < DENORMAL_FLOOR) state[i + 1] = 0f
            }
        }
    }

    companion object {
        private const val TAG = "BitChordEqualizer"

        private const val BYTES_PER_SAMPLE = 2

        /** Frames between coefficient updates. ~1.5 ms at 44.1 kHz. */
        private const val GLIDE_FRAMES = 64

        /** Per-sub-block glide fraction. ~18 ms time constant — a fast drag still tracks. */
        private const val GLIDE_RATE = 0.08f

        /** Below this a band is doing nothing anyone can hear, so it counts as flat. */
        private const val SETTLED_DB = 0.01f

        /** Same idea for the balance trim, where the scale is -1 to 1. */
        private const val SETTLED_BALANCE = 0.0005f

        private const val MIN_Q = 0.05f
        private const val MIN_HZ = 10f

        /** Keeps `tan` away from its pole at Nyquist. */
        private const val MAX_FREQUENCY_FRACTION = 0.45f

        /** Safe noise floor threshold to prevent floating point denormals. */
        private const val DENORMAL_FLOOR = 1e-12f
    }
}
