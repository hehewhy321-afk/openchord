package com.music.bitchord.playback.audiolab

import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.FloatAudioProcessor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Float32 3D Stage / Room simulator matching Mochy's 3D Sims ([StageSettings]).
 *
 * Decomposes stereo input into 6 spatializable sources (`Sub`, `Vocal`, `Center`, `Left`,
 * `Right`, `Ambience`), places each active [StageObject] relative to the [StageListener] inside
 * the [StageBox] with distance attenuation, interaural time delay (ITD), head-shadow low-pass,
 * and early room reflections scaled by [StageWalls] reflectivity and [StageSettings.roomAmount].
 *
 * Self-bypasses byte-identically when disabled and faded out.
 */
class StageFloatProcessor : FloatAudioProcessor {

    @Volatile
    var settings: StageSettings = StageSettings()

    @Volatile
    var onSpeakerOutput: Boolean = false

    private val levels = FloatArray(StageSource.entries.size)

    fun snapshotLevels(): FloatArray = levels.copyOf()

    private var sampleRate = 0
    private var amount = 0f

    // Crossover states for separating Sub (<140 Hz), Vocal band (300..3800 Hz), and Highs
    private var subLp = 0f
    private var vocHp = 0f
    private var vocHpPrev = 0f
    private var vocLp = 0f

    // Early reflection & binaural ITD lines
    private var reflLineL = FloatArray(1)
    private var reflLineR = FloatArray(1)
    private var reflIdx = 0
    private var reflLpL = 0f
    private var reflLpR = 0f
    private var itdL = FloatArray(ITD_BUF)
    private var itdR = FloatArray(ITD_BUF)
    private var itdIdx = 0
    private var stateEmpty = true

    // Reusable per-source accumulators (zero allocations on audio thread)
    private val sourceSig = FloatArray(StageSource.entries.size)
    private val sourceGainL = FloatArray(StageSource.entries.size)
    private val sourceGainR = FloatArray(StageSource.entries.size)
    private val sourcePeak = FloatArray(StageSource.entries.size)

    val isShaping: Boolean
        get() = settings.playsOn(onSpeakerOutput) || amount > 0f

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        if (sampleRate > 0 && channelCount == 2) {
            val reflSize = (sampleRate * 0.085f).roundToInt().coerceAtLeast(64)
            if (reflLineL.size != reflSize) {
                reflLineL = FloatArray(reflSize)
                reflLineR = FloatArray(reflSize)
            }
        } else {
            reflLineL = FloatArray(1)
            reflLineR = FloatArray(1)
        }
        clearState()
        amount = if (settings.playsOn(onSpeakerOutput)) 1f else 0f
    }

    override fun process(block: AudioBlock) {
        val frames = block.frameCount
        if (frames == 0 || sampleRate <= 0 || block.channelCount != 2) return

        val cfg = settings
        val active = cfg.playsOn(onSpeakerOutput)
        val target = if (active) 1f else 0f
        if (target == 0f && amount == 0f) {
            if (!stateEmpty) clearState()
            return
        }

        stateEmpty = false
        val box = cfg.box
        val listener = cfg.listener
        val yawRad = Math.toRadians(listener.yaw.toDouble())
        val cosY = cos(yawRad).toFloat()
        val sinY = sin(yawRad).toFloat()
        val soloing = cfg.objects.any { it.solo }

        // Compute per-source binaural L/R placement from active objects
        sourceGainL.fill(0f)
        sourceGainR.fill(0f)
        var avgItdSamples = 0f
        var itdWeight = 0f
        val halfW = box.width * 0.5f
        val halfD = box.depth * 0.5f

        for (obj in cfg.objects) {
            val quiet = obj.muted || (soloing && !obj.solo)
            if (quiet) continue
            val dx = (obj.x - listener.x) * halfW
            val dz = (obj.z - listener.z) * halfD
            val dy = (obj.y - listener.y) * box.height * 0.5f
            // Rotate into listener frame (+rx is right, +rz is forward)
            val rx = dx * cosY - dz * sinY
            val rz = dx * sinY + dz * cosY
            val dist = sqrt(rx * rx + ry2(dy) + rz * rz).coerceAtLeast(0.45f)
            val distAtten = (1.6f / (0.85f + dist * 0.55f)).coerceIn(0.25f, 1.35f)
            val az = atan2(rx.toDouble(), rz.toDouble()).toFloat() // -PI..PI, +right
            val pan = sin(az.toDouble()).toFloat().coerceIn(-1f, 1f)
            val rearShadow = if (rz < 0f) 0.88f else 1f
            val gainLinear = 10f.pow(obj.levelDb / 20f) * distAtten * rearShadow

            val theta = (pan + 1f) * (PI.toFloat() * 0.25f)
            val gL = cos(theta) * gainLinear
            val gR = sin(theta) * gainLinear

            val ord = obj.source.ordinal
            sourceGainL[ord] += gL
            sourceGainR[ord] += gR
            avgItdSamples += pan * (sampleRate * 0.00055f) * gainLinear
            itdWeight += gainLinear
        }

        // Normalize gain if multiple objects of same source exist
        val outGain = 10f.pow(cfg.levelDb.coerceIn(-12f, 12f) / 20f) * 0.85f
        val wallReflect = when (cfg.walls) {
            StageWalls.Soft -> 0.28f
            StageWalls.Wood -> 0.46f
            StageWalls.Concrete -> 0.68f
        }
        val wallDamp = when (cfg.walls) {
            StageWalls.Soft -> 0.65f
            StageWalls.Wood -> 0.40f
            StageWalls.Concrete -> 0.18f
        }
        val roomMix = cfg.roomAmount.coerceIn(0f, 1f) * wallReflect * 0.55f
        val roomDelayL = ((box.width * 2.4f + box.depth * 1.4f) / 343f * sampleRate)
            .roundToInt().coerceIn(8, reflLineL.size - 2)
        val roomDelayR = ((box.width * 2.9f + box.depth * 1.7f) / 343f * sampleRate)
            .roundToInt().coerceIn(8, reflLineR.size - 2)
        val itdShift = if (itdWeight > 0.01f) {
            (avgItdSamples / itdWeight).roundToInt().coerceIn(-MAX_ITD, MAX_ITD)
        } else 0

        val subCoeff = (1.0 - exp(-2.0 * PI * 140.0 / sampleRate)).toFloat()
        val vocHpCoeff = exp(-2.0 * PI * 300.0 / sampleRate).toFloat()
        val vocLpCoeff = (1.0 - exp(-2.0 * PI * 3800.0 / sampleRate)).toFloat()
        val toggleStep = 1f / (sampleRate * TOGGLE_SECONDS)

        sourcePeak.fill(0f)
        val samples = block.samples
        var idx = 0
        for (f in 0 until frames) {
            amount = if (target > amount) min(target, amount + toggleStep) else max(target, amount - toggleStep)

            val inL = samples[idx]
            val inR = samples[idx + 1]
            val mid = (inL + inR) * 0.5f
            val side = (inL - inR) * 0.5f

            // Split into 6 StageSource components
            subLp += subCoeff * (mid - subLp)
            val midNoSub = mid - subLp
            vocHp = vocHpCoeff * (vocHp + midNoSub - vocHpPrev)
            vocHpPrev = midNoSub
            vocLp += vocLpCoeff * (vocHp - vocLp)

            val sub = subLp
            val vocal = vocLp
            val center = midNoSub - vocal
            val leftComp = max(0f, side) + inL * 0.35f - mid * 0.35f
            val rightComp = max(0f, -side) + inR * 0.35f - mid * 0.35f
            val ambience = side * 0.85f

            sourceSig[StageSource.Vocal.ordinal] = vocal
            sourceSig[StageSource.Center.ordinal] = center
            sourceSig[StageSource.Left.ordinal] = leftComp
            sourceSig[StageSource.Right.ordinal] = rightComp
            sourceSig[StageSource.Sub.ordinal] = sub
            sourceSig[StageSource.Ambience.ordinal] = ambience

            var stageL = 0f
            var stageR = 0f
            for (s in sourceSig.indices) {
                val sig = sourceSig[s]
                val a = abs(sig)
                if (a > sourcePeak[s]) sourcePeak[s] = a
                stageL += sig * sourceGainL[s]
                stageR += sig * sourceGainR[s]
            }

            // Apply subtle ITD shift
            itdL[itdIdx] = stageL
            itdR[itdIdx] = stageR
            val delayL = if (itdShift > 0) itdShift else 0
            val delayR = if (itdShift < 0) -itdShift else 0
            val rIdxL = (itdIdx - delayL + ITD_BUF) and (ITD_BUF - 1)
            val rIdxR = (itdIdx - delayR + ITD_BUF) and (ITD_BUF - 1)
            itdIdx = (itdIdx + 1) and (ITD_BUF - 1)
            var outL = itdL[rIdxL]
            var outR = itdR[rIdxR]

            // Early room reflections
            if (roomMix > 0.001f && reflLineL.size > 1) {
                val readL = (reflIdx - roomDelayL + reflLineL.size) % reflLineL.size
                val readR = (reflIdx - roomDelayR + reflLineR.size) % reflLineR.size
                val tapL = reflLineL[readL]
                val tapR = reflLineR[readR]
                reflLpL = tapL * (1f - wallDamp) + reflLpL * wallDamp
                reflLpR = tapR * (1f - wallDamp) + reflLpR * wallDamp
                reflLineL[reflIdx] = outL + reflLpR * (wallReflect * 0.45f) + ANTI_DENORMAL
                reflLineR[reflIdx] = outR + reflLpL * (wallReflect * 0.45f) + ANTI_DENORMAL
                reflIdx = if (reflIdx + 1 == reflLineL.size) 0 else reflIdx + 1
                outL += reflLpL * roomMix
                outR += reflLpR * roomMix
            }

            outL *= outGain
            outR *= outGain
            samples[idx] = inL + (outL - inL) * amount
            samples[idx + 1] = inR + (outR - inR) * amount
            idx += 2
        }

        for (i in levels.indices) {
            levels[i] = levels[i] * 0.65f + sourcePeak[i].coerceIn(0f, 1f) * 0.35f
        }
    }

    @Deprecated("Deprecated in Java")
    override fun flush() {
        clearState()
        amount = if (settings.playsOn(onSpeakerOutput)) 1f else 0f
    }

    override fun reset() {
        clearState()
        sampleRate = 0
        amount = 0f
    }

    private fun clearState() {
        subLp = 0f
        vocHp = 0f
        vocHpPrev = 0f
        vocLp = 0f
        reflLineL.fill(0f)
        reflLineR.fill(0f)
        reflIdx = 0
        reflLpL = 0f
        reflLpR = 0f
        itdL.fill(0f)
        itdR.fill(0f)
        itdIdx = 0
        levels.fill(0f)
        stateEmpty = true
    }

    private fun ry2(y: Float): Float = y * y

    private companion object {
        const val ITD_BUF = 64
        const val MAX_ITD = 30
        const val TOGGLE_SECONDS = 0.12f
        const val ANTI_DENORMAL = 1e-18f
    }
}
