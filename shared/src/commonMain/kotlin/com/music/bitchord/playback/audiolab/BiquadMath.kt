package com.music.bitchord.playback.audiolab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * RBJ cookbook biquads shared by the DSP engine and UI response graphs so the
 * rendered curve matches what plays. Normalized coefficients (`a0 = 1`) packed
 * as `[b0, b1, b2, a1, a2]`.
 */
object Biquad {

    const val Stride = 5
    const val MaxGainDb = 12.0

    fun coefficients(band: ParametricEqBand, sampleRate: Int, out: DoubleArray, offset: Int = 0) =
        coefficients(band.filterType, band.frequency, band.gain, band.q, sampleRate, out, offset)

    fun coefficients(
        type: FilterType,
        frequency: Double,
        gainDb: Double,
        quality: Double,
        sampleRate: Int,
        out: DoubleArray,
        offset: Int = 0,
    ) {
        val nyquistSafe = frequency.coerceIn(10.0, sampleRate * 0.49)
        val omega = 2.0 * PI * nyquistSafe / sampleRate
        val sinW = sin(omega)
        val cosW = cos(omega)
        val q = quality.coerceIn(0.05, 30.0)
        val alpha = sinW / (2.0 * q)
        val a = 10.0.pow(gainDb / 40.0)

        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double
        when (type) {
            FilterType.PK -> {
                b0 = 1.0 + alpha * a
                b1 = -2.0 * cosW
                b2 = 1.0 - alpha * a
                a0 = 1.0 + alpha / a
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha / a
            }
            FilterType.LSC -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1) - (a - 1) * cosW + twoSqrtAAlpha)
                b1 = 2.0 * a * ((a - 1) - (a + 1) * cosW)
                b2 = a * ((a + 1) - (a - 1) * cosW - twoSqrtAAlpha)
                a0 = (a + 1) + (a - 1) * cosW + twoSqrtAAlpha
                a1 = -2.0 * ((a - 1) + (a + 1) * cosW)
                a2 = (a + 1) + (a - 1) * cosW - twoSqrtAAlpha
            }
            FilterType.HSC -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1) + (a - 1) * cosW + twoSqrtAAlpha)
                b1 = -2.0 * a * ((a - 1) + (a + 1) * cosW)
                b2 = a * ((a + 1) + (a - 1) * cosW - twoSqrtAAlpha)
                a0 = (a + 1) - (a - 1) * cosW + twoSqrtAAlpha
                a1 = 2.0 * ((a - 1) - (a + 1) * cosW)
                a2 = (a + 1) - (a - 1) * cosW - twoSqrtAAlpha
            }
            FilterType.LPQ -> {
                b0 = (1.0 - cosW) / 2.0
                b1 = 1.0 - cosW
                b2 = (1.0 - cosW) / 2.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha
            }
            FilterType.HPQ -> {
                b0 = (1.0 + cosW) / 2.0
                b1 = -(1.0 + cosW)
                b2 = (1.0 + cosW) / 2.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha
            }
        }
        out[offset] = b0 / a0
        out[offset + 1] = b1 / a0
        out[offset + 2] = b2 / a0
        out[offset + 3] = a1 / a0
        out[offset + 4] = a2 / a0
    }

    fun magnitudeDb(c: DoubleArray, offset: Int, frequency: Double, sampleRate: Int): Double {
        val w = 2.0 * PI * frequency / sampleRate
        val cos1 = cos(w)
        val cos2 = cos(2.0 * w)
        return magnitudeDb(c, offset, cos1, cos2)
    }

    fun magnitudeDb(c: DoubleArray, offset: Int, cos1: Double, cos2: Double): Double {
        val b0 = c[offset]
        val b1 = c[offset + 1]
        val b2 = c[offset + 2]
        val a1 = c[offset + 3]
        val a2 = c[offset + 4]
        val num = b0 * b0 + b1 * b1 + b2 * b2 + 2.0 * (b0 * b1 + b1 * b2) * cos1 + 2.0 * b0 * b2 * cos2
        val den = 1.0 + a1 * a1 + a2 * a2 + 2.0 * (a1 + a1 * a2) * cos1 + 2.0 * a2 * cos2
        return 10.0 * log10(max(num, 1e-20) / max(den, 1e-20))
    }

    fun isAudible(band: ParametricEqBand): Boolean = band.enabled && when (band.filterType) {
        FilterType.LPQ, FilterType.HPQ -> true
        else -> abs(band.gain) >= 0.05
    }
}

/** Evaluates summed frequency response across log-spaced frequencies. */
class ResponseCurve(val frequencies: DoubleArray, private val sampleRate: Int = 48_000) {
    private val cos1 = DoubleArray(frequencies.size) { cos(2.0 * PI * frequencies[it] / sampleRate) }
    private val cos2 = DoubleArray(frequencies.size) { cos(4.0 * PI * frequencies[it] / sampleRate) }
    private val scratch = DoubleArray(Biquad.Stride)

    fun accumulate(band: ParametricEqBand, into: DoubleArray) {
        if (!Biquad.isAudible(band)) return
        Biquad.coefficients(band, sampleRate, scratch)
        for (i in frequencies.indices) into[i] += Biquad.magnitudeDb(scratch, 0, cos1[i], cos2[i])
    }

    fun response(bands: List<ParametricEqBand>, into: DoubleArray = DoubleArray(frequencies.size)): DoubleArray {
        into.fill(0.0)
        bands.forEach { accumulate(it, into) }
        return into
    }

    companion object {
        fun logSpaced(count: Int, from: Double = 20.0, to: Double = 20_000.0): DoubleArray {
            val lo = log10(from)
            val hi = log10(to)
            return DoubleArray(count) { 10.0.pow(lo + (hi - lo) * it / (count - 1)) }
        }
    }
}

/** Computes Mochy-faithful auto-preamp headroom and effective [ParametricEq] design. */
object LabEqDesigner {
    private const val BoostRoomDb = 4.0
    private val headroomCurve = ResponseCurve(ResponseCurve.logSpaced(160))
    private val boostRoom = DoubleArray(headroomCurve.frequencies.size) { i ->
        boostRoomDb(headroomCurve.frequencies[i])
    }

    fun boostRoomDb(frequency: Double): Double =
        BoostRoomDb + 3.0 * max(0.0, log2(frequency / 1000.0))

    fun audibleBands(settings: LabEqSettings): List<ParametricEqBand> {
        val own = settings.nodes.filter(Biquad::isAudible)
        val correction = if (settings.correctionEnabled) {
            settings.correction?.filters.orEmpty().filter(Biquad::isAudible)
        } else {
            emptyList()
        }
        return own + correction
    }

    fun autoHeadroom(settings: LabEqSettings): Double {
        val bands = audibleBands(settings)
        if (bands.isEmpty()) return 0.0
        val response = headroomCurve.response(bands)
        var over = 0.0
        for (i in response.indices) over = max(over, response[i] - boostRoom[i])
        return -over
    }

    /** Returns effective [ParametricEq] to play, or `null` when straight-wire bypassed. */
    fun design(settings: LabEqSettings): ParametricEq? {
        if (!settings.enabled) return null
        val bands = audibleBands(settings)
        val corr = settings.correction
        val correctionOn = settings.correctionEnabled && corr != null
        val headroom = when {
            settings.autoPreamp -> autoHeadroom(settings)
            correctionOn -> corr.preamp
            else -> 0.0
        }
        val preamp = settings.preamp + headroom
        if (bands.isEmpty() && abs(preamp) < 0.01) return null
        return ParametricEq(preamp = preamp, bands = bands)
    }
}

/** Parses and formats EqualizerAPO ParametricEQ text profiles. */
object ParametricEqParser {
    private val preampRegex = Regex("""Preamp:\s*([-+]?\d+\.?\d*)\s*dB""", RegexOption.IGNORE_CASE)

    fun parseText(content: String): ParametricEq {
        var preamp = 0.0
        val bands = mutableListOf<ParametricEqBand>()
        val metadata = mutableMapOf<String, String>()

        for (line in content.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            when {
                trimmed.startsWith("Preamp:", ignoreCase = true) -> {
                    preamp = preampRegex.find(trimmed)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                }
                trimmed.startsWith("Filter", ignoreCase = true) -> {
                    parseFilterLine(trimmed)?.let(bands::add)
                }
                else -> {
                    val parts = trimmed.split(":", limit = 2)
                    if (parts.size == 2) metadata[parts[0].trim()] = parts[1].trim()
                }
            }
        }
        return ParametricEq(preamp = preamp, bands = bands, metadata = metadata)
    }

    private fun parseFilterLine(line: String): ParametricEqBand? {
        if (!line.contains("ON", ignoreCase = true)) return null
        val filterType = when {
            line.contains("LSC", ignoreCase = true) -> FilterType.LSC
            line.contains("HSC", ignoreCase = true) -> FilterType.HSC
            line.contains("PK", ignoreCase = true) -> FilterType.PK
            line.contains("LPQ", ignoreCase = true) -> FilterType.LPQ
            line.contains("HPQ", ignoreCase = true) -> FilterType.HPQ
            else -> return null
        }
        val frequency = parseValue(line, "Fc", "Hz") ?: return null
        val gain = parseValue(line, "Gain", "dB") ?: 0.0
        val q = parseValue(line, "Q", null) ?: 0.71
        return ParametricEqBand(
            frequency = frequency,
            gain = gain,
            q = q,
            filterType = filterType,
        )
    }

    private fun parseValue(line: String, keyword: String, unit: String?): Double? {
        val unitPattern = if (unit != null) "\\s*$unit" else ""
        val regex = Regex("""$keyword\s+([-+]?\d+\.?\d*)$unitPattern""", RegexOption.IGNORE_CASE)
        return regex.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
    }
}

/** Fits parametric filters that bend a headphone's measured response onto its target curve. */
object AutoEqFitter {
    private const val SampleRate = 48_000
    private const val MaxBoostDb = 8.0
    private const val MaxCutDb = 12.0

    fun tunedTarget(frequencies: DoubleArray, target: DoubleArray, tuning: AutoEqTuning): DoubleArray {
        val out = target.copyOf()
        if (tuning.bassDb != 0.0) {
            val c = DoubleArray(Biquad.Stride)
            Biquad.coefficients(FilterType.LSC, 105.0, tuning.bassDb, 0.7, SampleRate, c)
            for (i in frequencies.indices) out[i] += Biquad.magnitudeDb(c, 0, frequencies[i], SampleRate)
        }
        if (tuning.tiltDbPerOctave != 0.0) {
            for (i in frequencies.indices) out[i] += tuning.tiltDbPerOctave * log2(frequencies[i] / 1000.0)
        }
        return out
    }

    fun fit(
        frequencies: DoubleArray,
        raw: DoubleArray,
        target: DoubleArray,
        bands: Int,
        maxHz: Double,
    ): ParametricEq {
        val n = frequencies.size
        if (n < 8) return ParametricEq(0.0, emptyList())
        val octave = DoubleArray(n) { log2(frequencies[it]) }
        val cos1 = DoubleArray(n) { cos(2.0 * PI * frequencies[it] / SampleRate) }
        val cos2 = DoubleArray(n) { cos(4.0 * PI * frequencies[it] / SampleRate) }

        val wanted = DoubleArray(n) { target[it] - raw[it] }
        val midMean = frequencies.indices.filter { frequencies[it] in 250.0..2500.0 }
            .map { wanted[it] }.average().takeIf { !it.isNaN() } ?: 0.0
        for (i in 0 until n) wanted[i] -= midMean
        val e = smooth(wanted, octave) { f -> if (f < 6000.0) 1.0 / 24 else 1.0 / 6 }
        for (i in 0 until n) e[i] = e[i].coerceIn(-MaxCutDb, MaxBoostDb)

        val weight = DoubleArray(n) {
            val over = log2(frequencies[it] / maxHz)
            when {
                over <= 0.0 -> 1.0
                over >= 0.25 -> 0.0
                else -> 0.5 + 0.5 * cos(PI * over / 0.25)
            }
        }

        val filters = ArrayList<Filter>()
        filters += Filter(FilterType.LSC, 105.0, meanOver(e, frequencies, 20.0, 90.0), 0.7)
        if (maxHz >= 12_000) filters += Filter(FilterType.HSC, 10_000.0, meanOver(e, frequencies, 10_000.0, maxHz), 0.7)
        filters.forEach { it.gain = it.gain.coerceIn(-MaxCutDb, MaxBoostDb) }

        val total = DoubleArray(n)
        val scratch = DoubleArray(Biquad.Stride)
        fun responseOf(type: FilterType, f: Double, g: Double, q: Double, into: DoubleArray) {
            Biquad.coefficients(type, f, g, q, SampleRate, scratch)
            for (i in 0 until n) into[i] = Biquad.magnitudeDb(scratch, 0, cos1[i], cos2[i])
        }
        filters.forEach { responseOf(it.type, it.frequency, it.gain, it.q, it.response(n)) }
        total.fill(0.0)
        filters.forEach { flt -> for (i in 0 until n) total[i] += flt.response(n)[i] }

        val residual = DoubleArray(n)
        val peaks = (bands - filters.size).coerceAtLeast(0)
        repeat(peaks) {
            for (i in 0 until n) residual[i] = e[i] - total[i]
            val r = smooth(residual, octave) { 1.0 / 6 }
            var best = -1
            var bestValue = 0.0
            for (i in 0 until n) {
                val f = frequencies[i]
                if (f < 20.0 || f > maxHz) continue
                val v = abs(r[i]) * weight[i]
                if (v > bestValue) {
                    bestValue = v
                    best = i
                }
            }
            if (best < 0 || bestValue < 0.2) return@repeat
            val gain = r[best].coerceIn(-MaxCutDb, MaxBoostDb)
            var lo = best
            var hi = best
            while (lo > 0 && r[lo - 1] * gain > 0 && abs(r[lo - 1]) > abs(gain) / 2) lo--
            while (hi < n - 1 && r[hi + 1] * gain > 0 && abs(r[hi + 1]) > abs(gain) / 2) hi++
            val bw = (octave[hi] - octave[lo]).coerceIn(0.15, 4.0)
            val q = (sqrt(2.0.pow(bw)) / (2.0.pow(bw) - 1.0)).coerceIn(0.3, 6.0)
            val flt = Filter(FilterType.PK, frequencies[best], gain, q)
            responseOf(flt.type, flt.frequency, flt.gain, flt.q, flt.response(n))
            filters += flt
            for (i in 0 until n) total[i] += flt.response(n)[i]
        }

        optimize(filters, total, e, weight, n, frequencies, ::responseOf)

        val maxBoost = (0 until n).maxOf { total[it] }
        val bandsOut = filters.map {
            ParametricEqBand(
                frequency = round(it.frequency),
                gain = round(it.gain * 10) / 10,
                q = round(it.q * 100) / 100,
                filterType = it.type,
            )
        }
        return ParametricEq(preamp = round(-max(0.0, maxBoost) * 10) / 10, bands = bandsOut)
    }

    private fun optimize(
        filters: List<Filter>,
        total: DoubleArray,
        e: DoubleArray,
        w: DoubleArray,
        n: Int,
        frequencies: DoubleArray,
        responseOf: (FilterType, Double, Double, Double, DoubleArray) -> Unit,
    ) {
        val weightSum = w.sum().coerceAtLeast(1e-9)
        val probe = DoubleArray(n)
        fun lossWith(k: Filter, replacement: DoubleArray): Double {
            var sum = 0.0
            val old = k.response(n)
            for (i in 0 until n) {
                if (w[i] == 0.0) continue
                val d = total[i] - old[i] + replacement[i] - e[i]
                sum += w[i] * d * d
            }
            return sum / weightSum
        }

        val params = filters.size * 3
        val m = DoubleArray(params)
        val v = DoubleArray(params)
        val grad = DoubleArray(params)
        val lr = doubleArrayOf(0.03, 0.18, 0.04)
        val step = doubleArrayOf(0.005, 0.02, 0.005)
        val maxF = frequencies.last()
        val iterations = 160
        for (t in 1..iterations) {
            filters.forEachIndexed { k, flt ->
                val tunable = if (flt.type == FilterType.PK) 0..2 else 1..1
                for (j in 0..2) grad[k * 3 + j] = 0.0
                for (j in tunable) {
                    val h = step[j]
                    val plus = flt.nudged(j, h)
                    responseOf(flt.type, plus.frequency, plus.gain, plus.q, probe)
                    val lp = lossWith(flt, probe)
                    val minus = flt.nudged(j, -h)
                    responseOf(flt.type, minus.frequency, minus.gain, minus.q, probe)
                    val lm = lossWith(flt, probe)
                    grad[k * 3 + j] = (lp - lm) / (2 * h) + if (j == 1) 2e-4 * flt.gain else 0.0
                }
            }
            val decay = 1.0 - 0.6 * t / iterations
            filters.forEachIndexed { k, flt ->
                for (j in 0..2) {
                    val i = k * 3 + j
                    if (grad[i] == 0.0) continue
                    m[i] = 0.9 * m[i] + 0.1 * grad[i]
                    v[i] = 0.999 * v[i] + 0.001 * grad[i] * grad[i]
                    val mh = m[i] / (1 - 0.9.pow(t))
                    val vh = v[i] / (1 - 0.999.pow(t))
                    val delta = -lr[j] * decay * mh / (sqrt(vh) + 1e-8)
                    flt.shift(j, delta, maxF)
                }
                responseOf(flt.type, flt.frequency, flt.gain, flt.q, flt.response(n))
            }
            total.fill(0.0)
            filters.forEach { flt -> val r = flt.response(n); for (i in 0 until n) total[i] += r[i] }
        }
    }

    private class Filter(val type: FilterType, var frequency: Double, var gain: Double, var q: Double) {
        private var curve: DoubleArray? = null
        fun response(n: Int): DoubleArray = curve ?: DoubleArray(n).also { curve = it }

        fun nudged(j: Int, h: Double): Filter = when (j) {
            0 -> Filter(type, frequency * 2.0.pow(h), gain, q)
            1 -> Filter(type, frequency, gain + h, q)
            else -> Filter(type, frequency, gain, q * exp(h))
        }

        fun shift(j: Int, delta: Double, maxF: Double) {
            when (j) {
                0 -> frequency = (frequency * 2.0.pow(delta)).coerceIn(20.0, maxF)
                1 -> gain = (gain + delta).coerceIn(-MaxCutDb, MaxBoostDb)
                else -> q = (q * exp(delta)).coerceIn(0.18, 6.0)
            }
        }
    }

    private fun meanOver(values: DoubleArray, f: DoubleArray, from: Double, to: Double): Double {
        var sum = 0.0
        var count = 0
        for (i in f.indices) if (f[i] in from..to) { sum += values[i]; count++ }
        return if (count == 0) 0.0 else sum / count
    }

    private inline fun smooth(values: DoubleArray, octave: DoubleArray, halfWidth: (Double) -> Double): DoubleArray {
        val n = values.size
        val out = DoubleArray(n)
        for (i in 0 until n) {
            val hw = halfWidth(2.0.pow(octave[i]))
            var sum = values[i]
            var count = 1
            var j = i - 1
            while (j >= 0 && octave[i] - octave[j] <= hw) { sum += values[j]; count++; j-- }
            j = i + 1
            while (j < n && octave[j] - octave[i] <= hw) { sum += values[j]; count++; j++ }
            out[i] = sum / count
        }
        return out
    }
}
