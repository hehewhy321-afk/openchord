package com.music.bitchord.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.FloatAudioProcessor
import com.music.bitchord.playback.audio.PcmBoundary
import com.music.bitchord.playback.audiolab.SpatialMode
import com.music.bitchord.playback.audiolab.SpatialSettings
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Cheap stand-in for "spatial audio": widens the mid/side image and mixes in
 * a short, low-passed cross-feed between channels — the same trick most
 * consumer virtual-surround plugins use. O(1) per sample, no FFT or
 * convolution, so it costs nothing worth measuring on a phone CPU.
 *
 * Exists because the platform [android.media.audiofx.Virtualizer] produced no
 * audible difference on the reference device — likely swallowed by the OEM's
 * own audio effect chain — so this runs inside ExoPlayer's own audio
 * processor pipeline instead, where nothing else can intercept it.
 */
@UnstableApi
class SpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    @Volatile
    private var labSettings: SpatialSettings? = null

    @Volatile
    private var labStageActive: Boolean = false

    fun setLabSettings(settings: SpatialSettings?, stageActive: Boolean = false) {
        labSettings = settings
        labStageActive = stageActive
    }

    val isShaping: Boolean
        get() {
            val lab = labSettings
            if (lab != null) {
                val target = if (lab.enabled && !labStageActive) lab.amount.coerceIn(0f, 1f) else 0f
                return target > 0f || labAmount > 0f || lab.mono || labMonoAmount > 0f
            }
            return enabled
        }

    private var labAmount = 0f
    private var labMonoAmount = 0f
    private var labCrossfeed: Bs2bCrossfeed? = null
    private var labHead: SphericalHead? = null
    private var labHeadAngle = Float.NaN
    private var labFrame = FloatArray(2)

    /** How much wider the stereo image gets. 1.0 = untouched. */
    private val widthGain = 2.5f

    /** Makeup attenuation after widening, so the wider side energy doesn't clip. */
    private val outputGain = 0.82f

    /** How much of the delayed, low-passed opposite channel gets mixed back in. */
    private val crossfeedGain = 0.2f

    /** One-pole lowpass factor applied to the cross-fed signal — dulls it, like a far ear would. */
    private val lowpassCoeff = 0.3f

    private var sampleRate: Int = 0
    private var channelCount: Int = 0

    private var delayLeft = FloatArray(0)
    private var delayRight = FloatArray(0)
    private var delayIndex = 0
    private var lowpassLeft = 0f
    private var lowpassRight = 0f
    private val limiter = PeakLimiter()

    /**
     * Configures the Float32 DSP engine for [sampleRate] and [channelCount].
     */
    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        limiter.configure(sampleRate)
        if (channelCount != 2 || sampleRate <= 0) {
            delayLeft = FloatArray(0)
            delayRight = FloatArray(0)
            delayIndex = 0
            lowpassLeft = 0f
            lowpassRight = 0f
            return
        }
        val delaySamples = (sampleRate * DELAY_MS / 1000f)
            .roundToInt()
            .coerceAtLeast(1)
        if (delayLeft.size != delaySamples) {
            delayLeft = FloatArray(delaySamples)
            delayRight = FloatArray(delaySamples)
        }
        onFlush()
    }

    /**
     * Processes interleaved Float32 audio samples in [block] in-place.
     * Preserves dynamic headroom without clamping to [-1.0f, +1.0f].
     */
    fun process(block: AudioBlock) {
        val lab = labSettings
        if (lab != null) {
            processLab(block, lab)
            return
        }
        if (!enabled || block.frameCount == 0) return
        if (block.channelCount != 2) return // Spatial widening only applies to stereo

        val delaySize = delayLeft.size
        if (delaySize == 0) return

        val totalSamples = block.frameCount * 2
        var idx = 0
        var dIdx = delayIndex
        var lpL = lowpassLeft
        var lpR = lowpassRight

        while (idx < totalSamples) {
            val left = block.samples[idx]
            val right = block.samples[idx + 1]

            val mid = (left + right) * 0.5f
            val side = (left - right) * 0.5f * widthGain
            var widenedLeft = mid + side
            var widenedRight = mid - side

            val delayedRight = delayRight[dIdx]
            val delayedLeft = delayLeft[dIdx]
            lpL += lowpassCoeff * (delayedRight - lpL)
            lpR += lowpassCoeff * (delayedLeft - lpR)
            widenedLeft += lpL * crossfeedGain
            widenedRight += lpR * crossfeedGain

            delayLeft[dIdx] = left
            delayRight[dIdx] = right
            dIdx = (dIdx + 1) % delaySize

            // Headroom is preserved: no clamping to [-1.0f, +1.0f]
            block.samples[idx] = widenedLeft * outputGain
            block.samples[idx + 1] = widenedRight * outputGain
            idx += 2
        }

        delayIndex = dIdx
        lowpassLeft = lpL
        lowpassRight = lpR
    }

    /**
     * Stereo 16-bit only: the widening is written in terms of a left and a
     * right sample, and there is no mid/side of a mono voice note or of a 5.1
     * mix to widen.
     *
     * Bowing out with [AudioProcessor.AudioFormat.NOT_SET] rather than an
     * [AudioProcessor.UnhandledAudioFormatException] is what keeps those
     * tracks playable at all.
     * [DefaultAudioSink][androidx.media3.exoplayer.audio.DefaultAudioSink]
     * configures every processor in its chain whether or not the effect is
     * switched on, and a throw from any
     * of them fails the whole sink — the renderer dies with
     * "MediaCodecAudioRenderer error" before a sample is written. NOT_SET
     * means "inactive for this format" and the chain routes around this
     * processor instead.
     *
     * Nothing from YouTube is anything but stereo, so this only ever showed
     * itself on files from the device: every mono or multichannel track in the
     * local library failed to play while downloads were fine.
     */
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        configure(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        return inputAudioFormat
    }

    override fun onFlush() {
        delayLeft.fill(0f)
        delayRight.fill(0f)
        delayIndex = 0
        lowpassLeft = 0f
        lowpassRight = 0f
        labCrossfeed?.clear()
        labHead?.clear()
        val lab = labSettings
        labAmount = if (lab != null && lab.enabled && !labStageActive) lab.amount.coerceIn(0f, 1f) else 0f
        labMonoAmount = if (lab != null && lab.mono) 1f else 0f
        limiter.reset()
    }

    override fun onReset() {
        delayLeft = FloatArray(0)
        delayRight = FloatArray(0)
        delayIndex = 0
        lowpassLeft = 0f
        lowpassRight = 0f
        labCrossfeed = null
        labHead = null
        labHeadAngle = Float.NaN
        labAmount = 0f
        labMonoAmount = 0f
        channelCount = 0
        sampleRate = 0
        limiter.reset()
    }

    private fun processLab(block: AudioBlock, params: SpatialSettings) {
        val frames = block.frameCount
        if (frames == 0 || sampleRate <= 0 || block.channelCount != 2) return
        val target = if (params.enabled && !labStageActive) params.amount.coerceIn(0f, 1f) else 0f
        val monoTarget = if (params.mono) 1f else 0f
        if (target == 0f && labAmount == 0f && monoTarget == 0f && labMonoAmount == 0f) return

        val step = 1f / (sampleRate * LAB_TOGGLE_SECONDS)
        val samples = block.samples
        var idx = 0

        when (params.mode) {
            SpatialMode.Crossfeed -> {
                val cf = labCrossfeed?.takeIf { it.matches(sampleRate, params.cutoffHz, params.feedDb) }
                    ?: Bs2bCrossfeed(sampleRate, params.cutoffHz, params.feedDb, labCrossfeed).also { labCrossfeed = it }
                for (f in 0 until frames) {
                    var l = samples[idx]
                    var r = samples[idx + 1]
                    labMonoAmount = glide(labMonoAmount, monoTarget, step)
                    if (labMonoAmount > 0f) {
                        val m = (l + r) * 0.5f
                        l += (m - l) * labMonoAmount
                        r += (m - r) * labMonoAmount
                    }
                    labAmount = glide(labAmount, target, step)
                    cf.process(l, r)
                    samples[idx] = l + (cf.left - l) * labAmount
                    samples[idx + 1] = r + (cf.right - r) * labAmount
                    idx += 2
                }
            }
            SpatialMode.Speakers -> {
                val angle = params.speakerAngle.coerceIn(5f, 90f)
                val renderer = labHead?.takeIf { it.sampleRate == sampleRate && labHeadAngle == angle }
                    ?: SphericalHead(sampleRate, floatArrayOf(-angle, angle)).also {
                        labHead = it
                        labHeadAngle = angle
                    }
                for (f in 0 until frames) {
                    var l = samples[idx]
                    var r = samples[idx + 1]
                    labMonoAmount = glide(labMonoAmount, monoTarget, step)
                    if (labMonoAmount > 0f) {
                        val m = (l + r) * 0.5f
                        l += (m - l) * labMonoAmount
                        r += (m - r) * labMonoAmount
                    }
                    labAmount = glide(labAmount, target, step)
                    labFrame[0] = l
                    labFrame[1] = r
                    renderer.render(labFrame)
                    samples[idx] = l + (renderer.left * SPEAKER_GAIN - l) * labAmount
                    samples[idx + 1] = r + (renderer.right * SPEAKER_GAIN - r) * labAmount
                    idx += 2
                }
            }
        }
    }

    private fun glide(value: Float, target: Float, step: Float): Float =
        if (target > value) minOf(target, value + step) else maxOf(target, value - step)

    private class Bs2bCrossfeed(
        private val rate: Int,
        private val cutoff: Float,
        private val feed: Float,
        previous: Bs2bCrossfeed?,
    ) {
        private val a0Lo: Float
        private val b1Lo: Float
        private val a0Hi: Float
        private val a1Hi: Float
        private val b1Hi: Float
        private val gain: Float
        private var loL: Float = previous?.loL ?: 0f
        private var loR: Float = previous?.loR ?: 0f
        private var hiL: Float = previous?.hiL ?: 0f
        private var hiR: Float = previous?.hiR ?: 0f
        private var asisL: Float = previous?.asisL ?: 0f
        private var asisR: Float = previous?.asisR ?: 0f
        var left = 0f
            private set
        var right = 0f
            private set

        init {
            val fc = cutoff.coerceIn(300f, 2000f).toDouble()
            val fd = feed.coerceIn(1f, 15f).toDouble()
            val gbLo = fd * -5.0 / 6.0 - 3.0
            val gbHi = fd / 6.0 - 3.0
            val gLo = 10.0.pow(gbLo / 20.0)
            val gHi = 1.0 - 10.0.pow(gbHi / 20.0)
            val fcHi = fc * 2.0.pow((gbLo - 20.0 * log10(gHi)) / 12.0)
            val xLo = exp(-2.0 * PI * fc / rate)
            b1Lo = xLo.toFloat()
            a0Lo = (gLo * (1.0 - xLo)).toFloat()
            val xHi = exp(-2.0 * PI * fcHi / rate)
            b1Hi = xHi.toFloat()
            a0Hi = (1.0 - gHi * (1.0 - xHi)).toFloat()
            a1Hi = (-xHi).toFloat()
            gain = (1.0 / (1.0 - gHi + gLo)).toFloat()
        }

        fun matches(sampleRate: Int, cutoff: Float, feed: Float) =
            this.rate == sampleRate && this.cutoff == cutoff && this.feed == feed

        fun process(l: Float, r: Float) {
            loL = a0Lo * l + b1Lo * loL
            loR = a0Lo * r + b1Lo * loR
            hiL = a0Hi * l + a1Hi * asisL + b1Hi * hiL
            hiR = a0Hi * r + a1Hi * asisR + b1Hi * hiR
            asisL = l
            asisR = r
            left = (hiL + loR) * gain
            right = (hiR + loL) * gain
        }

        fun clear() {
            loL = 0f; loR = 0f; hiL = 0f; hiR = 0f; asisL = 0f; asisR = 0f
        }
    }

    private class SphericalHead(val sampleRate: Int, private val azimuths: FloatArray) {
        private val n = azimuths.size
        private val line = Array(n) { FloatArray(DELAY_SIZE) }
        private var write = 0
        private val delay = FloatArray(n * 2)
        private val b0 = FloatArray(n * 2)
        private val b1 = FloatArray(n * 2)
        private val a1 = FloatArray(n * 2)
        private val x1 = FloatArray(n * 2)
        private val y1 = FloatArray(n * 2)
        var left = 0f
            private set
        var right = 0f
            private set

        init {
            val w0 = SPEED_OF_SOUND / HEAD_RADIUS
            val k = 2.0 * sampleRate
            val raw = DoubleArray(n * 2)
            for (s in 0 until n) {
                val az = azimuths[s]
                for (ear in 0..1) {
                    val i = s * 2 + ear
                    val earAz = if (ear == 0) -90.0 else 90.0
                    val theta = Math.toRadians(abs(wrap(az - earAz)))
                    val alpha = (1.0 + ALPHA_MIN / 2.0) + (1.0 - ALPHA_MIN / 2.0) * cos(theta / THETA_MIN * PI)
                    val norm = 2.0 * w0 + k
                    b0[i] = ((2.0 * w0 + alpha * k) / norm).toFloat()
                    b1[i] = ((2.0 * w0 - alpha * k) / norm).toFloat()
                    a1[i] = ((2.0 * w0 - k) / norm).toFloat()
                    raw[i] = if (theta < PI / 2.0) -HEAD_RADIUS / SPEED_OF_SOUND * cos(theta)
                    else HEAD_RADIUS / SPEED_OF_SOUND * (theta - PI / 2.0)
                }
            }
            val earliest = raw.minOrNull() ?: 0.0
            for (i in 0 until n * 2) {
                delay[i] = ((raw[i] - earliest) * sampleRate).toFloat().coerceIn(0f, (DELAY_SIZE - 2).toFloat())
            }
        }

        fun render(frame: FloatArray) {
            var l = 0f
            var r = 0f
            for (s in 0 until n) {
                line[s][write] = frame[s]
                for (ear in 0..1) {
                    val i = s * 2 + ear
                    val d = delay[i]
                    val whole = d.toInt()
                    val frac = d - whole
                    var p0 = write - whole
                    if (p0 < 0) p0 += DELAY_SIZE
                    val p1 = if (p0 == 0) DELAY_SIZE - 1 else p0 - 1
                    val x = line[s][p0] + (line[s][p1] - line[s][p0]) * frac
                    val y = b0[i] * x + b1[i] * x1[i] - a1[i] * y1[i]
                    x1[i] = x
                    y1[i] = y
                    if (ear == 0) l += y else r += y
                }
            }
            write = if (write + 1 == DELAY_SIZE) 0 else write + 1
            left = l
            right = r
        }

        fun clear() {
            line.forEach { it.fill(0f) }
            x1.fill(0f)
            y1.fill(0f)
        }

        private fun wrap(deg: Double): Double {
            var d = deg % 360.0
            if (d > 180.0) d -= 360.0
            if (d < -180.0) d += 360.0
            return d
        }

        companion object {
            private const val DELAY_SIZE = 256
            private const val HEAD_RADIUS = 0.0875
            private const val SPEED_OF_SOUND = 343.0
            private const val ALPHA_MIN = 0.1
            private const val THETA_MIN = 150.0 * PI / 180.0
        }
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val frameCount = inputBuffer.remaining() / BYTES_PER_FRAME
        if (frameCount == 0) return
        val outputBuffer = replaceOutputBuffer(frameCount * BYTES_PER_FRAME)

        if (!enabled) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        outputBuffer.order(ByteOrder.nativeOrder())

        val delaySize = delayLeft.size
        if (delaySize == 0) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        var dIdx = delayIndex
        var lpL = lowpassLeft
        var lpR = lowpassRight
        val invScale = 1.0f / 32768.0f

        repeat(frameCount) {
            val left = inputBuffer.short.toFloat() * invScale
            val right = inputBuffer.short.toFloat() * invScale

            val mid = (left + right) * 0.5f
            val side = (left - right) * 0.5f * widthGain
            var widenedLeft = mid + side
            var widenedRight = mid - side

            val delayedRight = delayRight[dIdx]
            val delayedLeft = delayLeft[dIdx]
            lpL += lowpassCoeff * (delayedRight - lpL)
            lpR += lowpassCoeff * (delayedLeft - lpR)
            widenedLeft += lpL * crossfeedGain
            widenedRight += lpR * crossfeedGain

            delayLeft[dIdx] = left
            delayRight[dIdx] = right
            dIdx = (dIdx + 1) % delaySize

            val scaledLeft = widenedLeft * outputGain
            val scaledRight = widenedRight * outputGain
            val peak = maxOf(abs(scaledLeft), abs(scaledRight))
            val limiterGain = limiter.gainFor(peak)

            outputBuffer.putShort(PcmBoundary.clamp16FromFloat(scaledLeft * limiterGain))
            outputBuffer.putShort(PcmBoundary.clamp16FromFloat(scaledRight * limiterGain))
        }
        delayIndex = dIdx
        lowpassLeft = lpL
        lowpassRight = lpR

        outputBuffer.flip()
    }

    private companion object {
        const val BYTES_PER_FRAME = 4 // stereo, 16-bit
        const val DELAY_MS = 15
        const val LAB_TOGGLE_SECONDS = 0.15f
        const val SPEAKER_GAIN = 0.6f
    }
}
