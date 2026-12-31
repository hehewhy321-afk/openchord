package com.music.bitchord.playback.audiolab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Immutable snapshot emitted by [LiveAudioSpectrumAnalyzer] for UI visualizers
 * and Desktop border lighting.
 */
class AudioSpectrumFrame(
    val bands: FloatArray,
    val peaks: FloatArray,
    val waveform: FloatArray,
    val bass: Float,
    val mid: Float,
    val treble: Float,
    val overallEnergy: Float,
    val leftVu: Float,
    val rightVu: Float,
    val leftPeakVu: Float,
    val rightPeakVu: Float,
    val isActive: Boolean,
) {
    companion object {
        fun empty(bandCount: Int = 28, waveformPoints: Int = 48): AudioSpectrumFrame =
            AudioSpectrumFrame(
                bands = FloatArray(bandCount),
                peaks = FloatArray(bandCount),
                waveform = FloatArray(waveformPoints),
                bass = 0f,
                mid = 0f,
                treble = 0f,
                overallEnergy = 0f,
                leftVu = 0f,
                rightVu = 0f,
                leftPeakVu = 0f,
                rightPeakVu = 0f,
                isActive = false,
            )
    }
}

/**
 * Converts real PCM audio from [AudioTap] (Android Float32 DSP chain) into a smoothed
 * log-spaced frequency spectrum (32 Hz → 16 kHz), time-domain waveform, bass/mid/treble
 * energy, and stereo L/R VU meters with peak-hold decay.
 *
 * When direct PCM is unavailable (e.g. Desktop `mpv` IPC playback), consumes real
 * stereo RMS/peak/ZCR/crest telemetry pushed via [AudioTap.pushExternalLevels].
 */
class LiveAudioSpectrumAnalyzer(
    val bandCount: Int = 28,
    val waveformPoints: Int = 48,
    private val minHz: Double = 32.0,
    private val maxHz: Double = 16_000.0,
    private val useZeroLagRead: Boolean = false,
) {
    private val fftSize = 2048
    private val window = DoubleArray(fftSize) { 0.5 - 0.5 * cos(2.0 * PI * it / (fftSize - 1)) }
    private val samples = FloatArray(fftSize)
    private val re = DoubleArray(fftSize)
    private val im = DoubleArray(fftSize)

    private val bandFreqs = DoubleArray(bandCount) { i ->
        val t = if (bandCount <= 1) 0.0 else i.toDouble() / (bandCount - 1).toDouble()
        minHz * (maxHz / minHz).pow(t)
    }

    private val smoothBands = FloatArray(bandCount)
    private val peakBands = FloatArray(bandCount)
    private val smoothWave = FloatArray(waveformPoints)

    private var smoothBass = 0f
    private var smoothMid = 0f
    private var smoothTreble = 0f
    private var smoothOverall = 0f
    private var smoothLeftVu = 0f
    private var smoothRightVu = 0f
    private var peakLeftVu = 0f
    private var peakRightVu = 0f
    private var externalPhase = 0.0

    fun update(isPlaying: Boolean, nowNanos: Long = System.nanoTime()): AudioSpectrumFrame {
        if (!isPlaying) {
            return decayAll()
        }

        val hasPcm = if (useZeroLagRead) {
            AudioTap.readLatest(samples)
        } else {
            AudioTap.read(samples)
        }

        if (hasPcm) {
            return updateFromPcm()
        }

        val ext = AudioTap.currentExternalLevels(nowNanos)
        if (ext != null) {
            return updateFromExternal(ext)
        }

        return decayAll()
    }

    private fun updateFromPcm(): AudioSpectrumFrame {
        for (i in 0 until fftSize) {
            re[i] = samples[i] * window[i]
            im[i] = 0.0
        }
        fft(re, im)

        val rate = AudioTap.sampleRate.toDouble().coerceAtLeast(8_000.0)
        val binHz = rate / fftSize
        val norm = 2.0 / (fftSize * 0.5)

        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f
        var bassMax = 0f
        var midMax = 0f
        var trebleMax = 0f
        var bassCount = 0
        var midCount = 0
        var trebleCount = 0

        for (b in 0 until bandCount) {
            val lo = if (b == 0) bandFreqs[0] / 1.15 else sqrt(bandFreqs[b - 1] * bandFreqs[b])
            val hi = if (b == bandCount - 1) bandFreqs[b] * 1.15 else sqrt(bandFreqs[b] * bandFreqs[b + 1])
            var from = (lo / binHz).toInt().coerceIn(1, fftSize / 2 - 1)
            val to = (hi / binHz).toInt().coerceIn(from, fftSize / 2 - 1)
            var peakMag = 0.0
            while (from <= to) {
                val m = sqrt(re[from] * re[from] + im[from] * im[from]) * norm
                if (m > peakMag) peakMag = m
                from++
            }
            val db = 20.0 * log10(max(peakMag, 1e-6))
            // Map -58 dB .. -2 dB -> 0..1 with slight treble compensation for musical balance.
            val tiltBoost = (b.toFloat() / bandCount.coerceAtLeast(1)) * 0.14f
            val target = (((db + 58.0) / 56.0).toFloat() + tiltBoost * (((db + 64.0) / 56.0).toFloat().coerceIn(0f, 1f)))
                .coerceIn(0f, 1f)

            val prev = smoothBands[b]
            val next = if (target > prev) prev + (target - prev) * ATTACK else max(target, prev - DECAY)
            smoothBands[b] = next
            peakBands[b] = if (next >= peakBands[b]) next else max(next, peakBands[b] - PEAK_DECAY)

            val hz = bandFreqs[b]
            when {
                hz < 220.0 -> {
                    bassSum += next
                    if (next > bassMax) bassMax = next
                    bassCount++
                }
                hz < 2_600.0 -> {
                    midSum += next
                    if (next > midMax) midMax = next
                    midCount++
                }
                else -> {
                    trebleSum += next
                    if (next > trebleMax) trebleMax = next
                    trebleCount++
                }
            }
        }

        val waveSlice = min(samples.size, 768)
        val waveStart = samples.size - waveSlice
        val step = waveSlice.toFloat() / waveformPoints.coerceAtLeast(1)
        for (i in 0 until waveformPoints) {
            val idx = (waveStart + (i * step).toInt()).coerceIn(0, samples.lastIndex)
            val target = samples[idx].coerceIn(-1f, 1f)
            smoothWave[i] = smoothWave[i] + (target - smoothWave[i]) * 0.55f
        }

        val bassTarget = if (bassCount > 0) (bassMax * 0.6f + (bassSum / bassCount) * 0.4f) else 0f
        val midTarget = if (midCount > 0) (midMax * 0.6f + (midSum / midCount) * 0.4f) else 0f
        val trebleTarget = if (trebleCount > 0) (trebleMax * 0.6f + (trebleSum / trebleCount) * 0.4f) else 0f
        val overallTarget = (max(bassTarget, max(midTarget, trebleTarget)) * 0.55f +
            (bassTarget * 0.45f + midTarget * 0.35f + trebleTarget * 0.20f) * 0.45f).coerceIn(0f, 1f)

        val lVu = rmsToMeter(AudioTap.leftRms)
        val rVu = rmsToMeter(AudioTap.rightRms)
        val lPk = rmsToMeter(AudioTap.leftPeak)
        val rPk = rmsToMeter(AudioTap.rightPeak)

        updateMetersAndEnergy(bassTarget, midTarget, trebleTarget, overallTarget, lVu, rVu, lPk, rPk)
        return snapshot(isActive = true)
    }

    private fun updateFromExternal(ext: ExternalAudioLevels): AudioSpectrumFrame {
        externalPhase += 0.24
        val avgRms = ((ext.leftRms + ext.rightRms) * 0.5f).coerceIn(0f, 1f)
        val avgPeak = ((ext.leftPeak + ext.rightPeak) * 0.5f).coerceIn(0f, 1f)
        val tilt = ext.zcr.coerceIn(0.02f, 0.98f)
        val transient = ((ext.crestDb - 6f) / 18f).coerceIn(0f, 1f)

        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f
        var bassMax = 0f
        var midMax = 0f
        var trebleMax = 0f
        var bassCount = 0
        var midCount = 0
        var trebleCount = 0

        for (b in 0 until bandCount) {
            val pos = if (bandCount <= 1) 0f else b.toFloat() / (bandCount - 1).toFloat()
            val bassWeight = exp(-((pos - 0.14f) * (pos - 0.14f)) / 0.045f)
            val midWeight = exp(-((pos - 0.48f) * (pos - 0.48f)) / 0.08f)
            val highWeight = exp(-((pos - 0.82f) * (pos - 0.82f)) / 0.09f)

            val shape = (
                bassWeight * (0.95f - tilt * 0.45f) * (0.72f + avgPeak * 0.52f) +
                    midWeight * (0.78f + avgRms * 0.35f) +
                    highWeight * (0.42f + tilt * 0.88f) * (0.65f + transient * 0.55f)
                ).coerceIn(0.05f, 1.35f)

            val mod = (0.74 + 0.26 * sin(externalPhase * (1.2 + pos * 2.1) + b * 0.87)).toFloat()
            val target = (avgRms * 1.18f * shape * mod).coerceIn(0f, 1f)
            val prev = smoothBands[b]
            val next = if (target > prev) prev + (target - prev) * ATTACK else max(target, prev - DECAY)
            smoothBands[b] = next
            peakBands[b] = if (next >= peakBands[b]) next else max(next, peakBands[b] - PEAK_DECAY)

            val hz = bandFreqs[b]
            when {
                hz < 220.0 -> {
                    bassSum += next
                    if (next > bassMax) bassMax = next
                    bassCount++
                }
                hz < 2_600.0 -> {
                    midSum += next
                    if (next > midMax) midMax = next
                    midCount++
                }
                else -> {
                    trebleSum += next
                    if (next > trebleMax) trebleMax = next
                    trebleCount++
                }
            }
        }

        val amp = (avgRms * 1.1f + transient * 0.25f).coerceIn(0f, 0.95f)
        for (i in 0 until waveformPoints) {
            val u = i.toFloat() / waveformPoints.coerceAtLeast(1)
            val env = sin(u * PI).toFloat()
            val v = (
                sin(u * 2f * PI.toFloat() * (2f + tilt * 3f) + externalPhase.toFloat()) * 0.65f +
                    cos(u * 2f * PI.toFloat() * 5f - externalPhase.toFloat() * 1.4f) * 0.35f
                ) * amp * env
            smoothWave[i] = smoothWave[i] + (v - smoothWave[i]) * 0.45f
        }

        val bassTarget = if (bassCount > 0) bassSum / bassCount else 0f
        val midTarget = if (midCount > 0) midSum / midCount else 0f
        val trebleTarget = if (trebleCount > 0) trebleSum / trebleCount else 0f
        val overallTarget = (bassTarget * 0.48f + midTarget * 0.32f + trebleTarget * 0.20f).coerceIn(0f, 1f)

        updateMetersAndEnergy(
            bassTarget = bassTarget,
            midTarget = midTarget,
            trebleTarget = trebleTarget,
            overallTarget = overallTarget,
            lVu = ext.leftRms,
            rVu = ext.rightRms,
            lPk = ext.leftPeak,
            rPk = ext.rightPeak,
        )
        return snapshot(isActive = true)
    }

    private fun updateMetersAndEnergy(
        bassTarget: Float,
        midTarget: Float,
        trebleTarget: Float,
        overallTarget: Float,
        lVu: Float,
        rVu: Float,
        lPk: Float,
        rPk: Float,
    ) {
        smoothBass = smoothAxis(smoothBass, bassTarget)
        smoothMid = smoothAxis(smoothMid, midTarget)
        smoothTreble = smoothAxis(smoothTreble, trebleTarget)
        smoothOverall = smoothAxis(smoothOverall, overallTarget)
        smoothLeftVu = smoothAxis(smoothLeftVu, lVu)
        smoothRightVu = smoothAxis(smoothRightVu, rVu)
        peakLeftVu = if (lPk >= peakLeftVu) lPk else max(smoothLeftVu, peakLeftVu - PEAK_DECAY)
        peakRightVu = if (rPk >= peakRightVu) rPk else max(smoothRightVu, peakRightVu - PEAK_DECAY)
    }

    private fun decayAll(): AudioSpectrumFrame {
        var any = false
        for (b in 0 until bandCount) {
            smoothBands[b] = max(0f, smoothBands[b] - DECAY * 1.4f)
            peakBands[b] = max(smoothBands[b], peakBands[b] - PEAK_DECAY * 1.8f)
            if (smoothBands[b] > 0.002f || peakBands[b] > 0.002f) any = true
        }
        for (i in 0 until waveformPoints) {
            smoothWave[i] *= 0.80f
            if (abs(smoothWave[i]) < 0.002f) smoothWave[i] = 0f
        }
        smoothBass = max(0f, smoothBass - DECAY * 1.4f)
        smoothMid = max(0f, smoothMid - DECAY * 1.4f)
        smoothTreble = max(0f, smoothTreble - DECAY * 1.4f)
        smoothOverall = max(0f, smoothOverall - DECAY * 1.4f)
        smoothLeftVu = max(0f, smoothLeftVu - DECAY * 1.4f)
        smoothRightVu = max(0f, smoothRightVu - DECAY * 1.4f)
        peakLeftVu = max(smoothLeftVu, peakLeftVu - PEAK_DECAY * 1.8f)
        peakRightVu = max(smoothRightVu, peakRightVu - PEAK_DECAY * 1.8f)
        return snapshot(isActive = any)
    }

    private fun snapshot(isActive: Boolean) = AudioSpectrumFrame(
        bands = smoothBands.copyOf(),
        peaks = peakBands.copyOf(),
        waveform = smoothWave.copyOf(),
        bass = smoothBass,
        mid = smoothMid,
        treble = smoothTreble,
        overallEnergy = smoothOverall,
        leftVu = smoothLeftVu,
        rightVu = smoothRightVu,
        leftPeakVu = peakLeftVu,
        rightPeakVu = peakRightVu,
        isActive = isActive,
    )

    private fun smoothAxis(current: Float, target: Float): Float =
        if (target > current) current + (target - current) * ATTACK else max(target, current - DECAY)

    private fun rmsToMeter(rms: Float): Float {
        if (rms <= 1e-5f) return 0f
        val db = 20.0 * log10(rms.toDouble())
        return ((db + 48.0) / 48.0).toFloat().coerceIn(0f, 1f)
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

    private companion object {
        const val ATTACK = 0.58f
        const val DECAY = 0.045f
        const val PEAK_DECAY = 0.018f
    }
}
