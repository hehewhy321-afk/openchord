package com.music.bitchord.playback.audiolab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Real-time audio levels supplied by an external decoder such as Desktop `mpv` `astats`. */
data class ExternalAudioLevels(
    val leftRms: Float,
    val rightRms: Float,
    val leftPeak: Float,
    val rightPeak: Float,
    val zcr: Float,
    val crestDb: Float,
    val timestampNanos: Long,
)

/**
 * Lock-free mono audio tap for Audio Lab visualizers (`LabBars`, `EqGraphEditor`,
 * `LoudnessPicture`, `ReverbPicture`, etc.) and live stereo level metering.
 * Only records while at least one page is actively listening so steady-state
 * playback pays zero overhead.
 */
object AudioTap {

    private const val RingSize = 1 shl 15
    private const val Mask = RingSize - 1
    private const val PlaybackLagSeconds = 0.2
    private const val ExternalStaleNanos = 500_000_000L

    private val ring = FloatArray(RingSize)

    @Volatile private var writeIndex = 0L
    @Volatile var sampleRate = 44_100
        private set
    @Volatile private var owner = 0
    @Volatile private var lastWriteNanos = 0L

    @Volatile var leftRms: Float = 0f
        private set
    @Volatile var rightRms: Float = 0f
        private set
    @Volatile var leftPeak: Float = 0f
        private set
    @Volatile var rightPeak: Float = 0f
        private set

    @Volatile private var externalLevels: ExternalAudioLevels? = null

    @Volatile var listeners = 0
        private set

    fun listen() {
        synchronized(this) { listeners++ }
    }

    fun stopListening() {
        synchronized(this) { listeners = max(0, listeners - 1) }
    }

    val wanted: Boolean get() = listeners > 0

    val isLive: Boolean get() = System.nanoTime() - lastWriteNanos < 400_000_000L

    /** Pushes real stereo RMS/peak/spectral-tilt values from an external meter (e.g. Desktop mpv). */
    fun pushExternalLevels(
        leftRms: Float,
        rightRms: Float,
        leftPeak: Float,
        rightPeak: Float,
        zcr: Float,
        crestDb: Float,
    ) {
        val clampedLr = leftRms.coerceIn(0f, 1f)
        val clampedRr = rightRms.coerceIn(0f, 1f)
        val clampedLp = leftPeak.coerceIn(0f, 1f)
        val clampedRp = rightPeak.coerceIn(0f, 1f)
        externalLevels = ExternalAudioLevels(
            leftRms = clampedLr,
            rightRms = clampedRr,
            leftPeak = clampedLp,
            rightPeak = clampedRp,
            zcr = zcr.coerceIn(0f, 1f),
            crestDb = crestDb.coerceIn(0f, 40f),
            timestampNanos = System.nanoTime(),
        )
    }

    /** Returns the latest external levels if received within the last 500 ms, else null. */
    fun currentExternalLevels(nowNanos: Long = System.nanoTime()): ExternalAudioLevels? {
        val snap = externalLevels ?: return null
        return if (nowNanos - snap.timestampNanos in 0L..ExternalStaleNanos) snap else null
    }

    /** Clears external level state (primarily for tests or playback stop). */
    fun clearExternalLevels() {
        externalLevels = null
    }

    fun writeFloat(writer: Int, samples: FloatArray, frames: Int, channels: Int, rate: Int) {
        if (frames <= 0 || channels <= 0 || rate <= 0) return
        val now = System.nanoTime()
        if (owner != writer) {
            if (now - lastWriteNanos < 300_000_000L) return
            owner = writer
        }
        lastWriteNanos = now
        sampleRate = rate
        var w = writeIndex
        var i = 0
        val inv = 1f / channels
        var lSq = 0.0
        var rSq = 0.0
        var lPk = 0f
        var rPk = 0f
        repeat(frames) {
            val l = samples[i]
            val r = if (channels > 1) samples[i + 1] else l
            lSq += l * l
            rSq += r * r
            val al = abs(l)
            val ar = abs(r)
            if (al > lPk) lPk = al
            if (ar > rPk) rPk = ar
            var sum = 0f
            for (c in 0 until channels) sum += samples[i + c]
            ring[(w and Mask.toLong()).toInt()] = sum * inv
            w++
            i += channels
        }
        val invFrames = 1.0 / frames
        leftRms = sqrt(lSq * invFrames).toFloat().coerceIn(0f, 1f)
        rightRms = sqrt(rSq * invFrames).toFloat().coerceIn(0f, 1f)
        leftPeak = lPk.coerceIn(0f, 1f)
        rightPeak = rPk.coerceIn(0f, 1f)
        writeIndex = w
    }

    fun read(into: FloatArray, count: Int = into.size): Boolean {
        return readWithLag(into, count, (sampleRate * PlaybackLagSeconds).toLong())
    }

    /** Reads the latest [count] samples directly from the ring with zero lag (useful for tests/meters). */
    fun readLatest(into: FloatArray, count: Int = into.size): Boolean {
        return readWithLag(into, count, 0L)
    }

    private fun readWithLag(into: FloatArray, count: Int, lag: Long): Boolean {
        if (!isLive) return false
        val end = writeIndex - lag
        if (end < count) return false
        var r = end - count
        for (i in 0 until count) {
            into[i] = ring[(r and Mask.toLong()).toInt()]
            r++
        }
        return true
    }

    /** Resets ring buffer pointers and meter state (for tests). */
    internal fun resetForTest() {
        writeIndex = 0L
        lastWriteNanos = 0L
        owner = 0
        leftRms = 0f
        rightRms = 0f
        leftPeak = 0f
        rightPeak = 0f
        externalLevels = null
    }

    fun level(scratch: FloatArray): Float {
        if (!read(scratch)) return 0f
        var sum = 0.0
        for (v in scratch) sum += v * v
        return sqrt(sum / scratch.size).toFloat().coerceIn(0f, 1f)
    }
}

/** Turns [AudioTap] into a smoothed log-frequency spectrum (dB) on the UI frame clock. */
class SpectrumAnalyzer(private val bands: DoubleArray) {
    private val size = 2048
    private val samples = FloatArray(size)
    private val re = DoubleArray(size)
    private val im = DoubleArray(size)
    private val window = DoubleArray(size) { 0.5 - 0.5 * cos(2.0 * PI * it / (size - 1)) }
    val levels = FloatArray(bands.size) { -90f }

    fun update(): Boolean {
        val live = AudioTap.read(samples)
        if (!live) {
            for (i in levels.indices) levels[i] = max(-90f, levels[i] - 2.5f)
            return false
        }
        for (i in 0 until size) {
            re[i] = samples[i] * window[i]
            im[i] = 0.0
        }
        fft(re, im)
        val rate = AudioTap.sampleRate.toDouble()
        val binHz = rate / size
        val norm = 2.0 / (size * 0.5)
        for (b in bands.indices) {
            val lo = if (b == 0) bands[0] / 1.12 else sqrt(bands[b - 1] * bands[b])
            val hi = if (b == bands.lastIndex) bands[b] * 1.12 else sqrt(bands[b] * bands[b + 1])
            var from = (lo / binHz).toInt().coerceIn(1, size / 2 - 1)
            val to = (hi / binHz).toInt().coerceIn(from, size / 2 - 1)
            var peak = 0.0
            while (from <= to) {
                val m = sqrt(re[from] * re[from] + im[from] * im[from]) * norm
                if (m > peak) peak = m
                from++
            }
            val db = (20.0 * log10(max(peak, 1e-6))).toFloat()
            levels[b] = if (db > levels[b]) levels[b] + (db - levels[b]) * 0.6f else max(db, levels[b] - 1.6f)
        }
        return true
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wr = cos(ang)
            val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0
                var ci = 0.0
                val half = len / 2
                for (k in 0 until half) {
                    val ur = re[i + k]
                    val ui = im[i + k]
                    val vr = re[i + k + half] * cr - im[i + k + half] * ci
                    val vi = re[i + k + half] * ci + im[i + k + half] * cr
                    re[i + k] = ur + vr
                    im[i + k] = ui + vi
                    re[i + k + half] = ur - vr
                    im[i + k + half] = ui - vi
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = nr
                }
                i += len
            }
            len = len shl 1
        }
    }
}
