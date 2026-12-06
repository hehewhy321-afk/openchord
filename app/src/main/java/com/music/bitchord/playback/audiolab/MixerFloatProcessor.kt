package com.music.bitchord.playback.audiolab

import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.FloatAudioProcessor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Float32 multi-bus Mixer DSP engine supporting all 13 Mochy [MixerBuiltIns] FX slots
 * (`space`, `progenitor`, `eq`, `filter`, `compressor`, `limiter`, `gate`, `transient`,
 * `saturation`, `delay`, `chorus`, `stereo`, `utility`), per-bus [BusFocus] splitting
 * (`All`, `Mid`, `Side`, `Left`, `Right`), gain/pan/mute/solo, and master bus summation.
 *
 * Self-bypasses byte-identically when disabled and faded out.
 */
class MixerFloatProcessor : FloatAudioProcessor {

    @Volatile
    var settings: MixerState = MixerState()

    private val levelsL = FloatArray(8) { -60f }
    private val levelsR = FloatArray(8) { -60f }

    fun snapshotLevelsL(): FloatArray = levelsL.copyOf()
    fun snapshotLevelsR(): FloatArray = levelsR.copyOf()

    private var sampleRate = 0
    private var amount = 0f
    private val slotStates = HashMap<Long, SlotDspState>()

    val isShaping: Boolean
        get() = settings.enabled || amount > 0f

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        slotStates.clear()
        amount = if (settings.enabled) 1f else 0f
    }

    override fun process(block: AudioBlock) {
        val frames = block.frameCount
        if (frames == 0 || sampleRate <= 0 || block.channelCount != 2) return

        val state = settings
        val target = if (state.enabled) 1f else 0f
        if (target == 0f && amount == 0f) {
            if (slotStates.isNotEmpty()) slotStates.clear()
            return
        }

        val samples = block.samples
        val toggleStep = 1f / (sampleRate * TOGGLE_SECONDS)
        val buses = state.buses
        val soloing = buses.any { it.solo }

        // Track peaks per bus index (0..6) and master (7)
        val peakL = FloatArray(8)
        val peakR = FloatArray(8)

        // Precompute bus linear gains & pans
        val busGainsL = FloatArray(buses.size)
        val busGainsR = FloatArray(buses.size)
        val busActive = BooleanArray(buses.size)
        for (i in buses.indices) {
            val b = buses[i]
            busActive[i] = !b.mute && (!soloing || b.solo)
            val lin = 10f.pow(b.gainDb / 20f)
            val p = (b.pan.coerceIn(-1f, 1f) + 1f) * (PI.toFloat() * 0.25f)
            busGainsL[i] = lin * cos(p) * 1.4142135f
            busGainsR[i] = lin * sin(p) * 1.4142135f
        }
        val master = state.master
        val masterLin = if (master.mute) 0f else 10f.pow(master.gainDb / 20f)
        val masterPan = (master.pan.coerceIn(-1f, 1f) + 1f) * (PI.toFloat() * 0.25f)
        val masterGainL = masterLin * cos(masterPan) * 1.4142135f
        val masterGainR = masterLin * sin(masterPan) * 1.4142135f

        val pair = FloatArray(2)
        var idx = 0
        for (f in 0 until frames) {
            amount = if (target > amount) min(target, amount + toggleStep) else max(target, amount - toggleStep)

            val inL = samples[idx]
            val inR = samples[idx + 1]
            val mid = (inL + inR) * 0.5f
            val side = (inL - inR) * 0.5f

            var sumL = 0f
            var sumR = 0f

            for (i in buses.indices) {
                if (!busActive[i]) continue
                val bus = buses[i]
                var bL: Float
                var bR: Float
                when (bus.focus) {
                    BusFocus.All -> { bL = inL; bR = inR }
                    BusFocus.Mid -> { bL = mid; bR = mid }
                    BusFocus.Side -> { bL = side; bR = -side }
                    BusFocus.Left -> { bL = inL; bR = 0f }
                    BusFocus.Right -> { bL = 0f; bR = inR }
                    else -> { bL = inL; bR = inR }
                }
                pair[0] = bL
                pair[1] = bR
                for (slot in bus.slots) {
                    if (!slot.bypass) processSlot(slot, pair)
                }
                bL = pair[0] * busGainsL[i]
                bR = pair[1] * busGainsR[i]

                val bIdx = bus.id.coerceIn(0, 6)
                if (abs(bL) > peakL[bIdx]) peakL[bIdx] = abs(bL)
                if (abs(bR) > peakR[bIdx]) peakR[bIdx] = abs(bR)

                sumL += bL
                sumR += bR
            }

            pair[0] = sumL
            pair[1] = sumR
            for (slot in master.slots) {
                if (!slot.bypass) processSlot(slot, pair)
            }
            val outL = pair[0] * masterGainL
            val outR = pair[1] * masterGainR
            if (abs(outL) > peakL[7]) peakL[7] = abs(outL)
            if (abs(outR) > peakR[7]) peakR[7] = abs(outR)

            samples[idx] = inL + (outL - inL) * amount
            samples[idx + 1] = inR + (outR - inR) * amount
            idx += 2
        }

        for (i in 0 until 8) {
            val dbL = if (peakL[i] > 1e-4f) (20f * log10(peakL[i])).coerceIn(-60f, 6f) else -60f
            val dbR = if (peakR[i] > 1e-4f) (20f * log10(peakR[i])).coerceIn(-60f, 6f) else -60f
            levelsL[i] = levelsL[i] * 0.55f + dbL * 0.45f
            levelsR[i] = levelsR[i] * 0.55f + dbR * 0.45f
        }
    }

    private fun processSlot(slot: MixSlot, pair: FloatArray) {
        val v = slot.values
        val st = slotStates.getOrPut(slot.uid) { SlotDspState(sampleRate) }
        var l = pair[0]
        var r = pair[1]

        when (slot.kind) {
            "utility" -> {
                val gain = 10f.pow(v.getOrElse(0) { 0f } / 20f)
                val pan = v.getOrElse(1) { 0f }.coerceIn(-1f, 1f)
                val invertL = v.getOrElse(2) { 0f } > 0.5f
                val invertR = v.getOrElse(3) { 0f } > 0.5f
                val swap = v.getOrElse(4) { 0f } > 0.5f
                if (swap) { val tmp = l; l = r; r = tmp }
                if (invertL) l = -l
                if (invertR) r = -r
                val gL = gain * (if (pan > 0f) 1f - pan else 1f)
                val gR = gain * (if (pan < 0f) 1f + pan else 1f)
                l *= gL
                r *= gR
            }
            "stereo" -> {
                val width = v.getOrElse(0) { 1f }.coerceIn(0f, 2f)
                val bal = v.getOrElse(1) { 0f }.coerceIn(-1f, 1f)
                val mid = (l + r) * 0.5f
                val side = (l - r) * 0.5f * width
                l = (mid + side) * (if (bal > 0f) 1f - bal else 1f)
                r = (mid - side) * (if (bal < 0f) 1f + bal else 1f)
            }
            "saturation" -> {
                val driveDb = v.getOrElse(0) { 6f }.coerceIn(0f, 36f)
                val mix = v.getOrElse(1) { 0.5f }.coerceIn(0f, 1f)
                val outDb = v.getOrElse(2) { 0f }
                val drive = 10f.pow(driveDb / 20f)
                val outG = 10f.pow(outDb / 20f)
                val norm = 1f / tanh(drive).coerceAtLeast(1e-3f)
                val sL = tanh(l * drive) * norm
                val sR = tanh(r * drive) * norm
                l = (l + (sL - l) * mix) * outG
                r = (r + (sR - r) * mix) * outG
            }
            "filter" -> {
                val type = v.getOrElse(0) { 0f }.roundToInt()
                val freq = v.getOrElse(1) { 1000f }.coerceIn(20f, sampleRate * 0.45f)
                val c = (1.0 - exp(-2.0 * PI * freq / sampleRate)).toFloat()
                st.lpL += c * (l - st.lpL)
                st.lpR += c * (r - st.lpR)
                when (type) {
                    0 -> { l = st.lpL; r = st.lpR } // LP
                    1 -> { l -= st.lpL; r -= st.lpR } // HP
                    else -> {
                        val hpL = l - st.lpL
                        val hpR = r - st.lpR
                        st.lp2L += c * (hpL - st.lp2L)
                        st.lp2R += c * (hpR - st.lp2R)
                        l = st.lp2L
                        r = st.lp2R
                    }
                }
            }
            "eq" -> {
                // 3-band tone shaper (Low <250 Hz, Mid, High >3500 Hz)
                val lowGain = 10f.pow(v.getOrElse(0) { 0f } / 20f)
                val midGain = 10f.pow(v.getOrElse(1) { 0f } / 20f)
                val highGain = 10f.pow(v.getOrElse(2) { 0f } / 20f)
                val cLo = (1.0 - exp(-2.0 * PI * 250.0 / sampleRate)).toFloat()
                val cHi = (1.0 - exp(-2.0 * PI * 3500.0 / sampleRate)).toFloat()
                st.lpL += cLo * (l - st.lpL)
                st.lpR += cLo * (r - st.lpR)
                st.lp2L += cHi * (l - st.lp2L)
                st.lp2R += cHi * (r - st.lp2R)
                val loL = st.lpL; val loR = st.lpR
                val hiL = l - st.lp2L; val hiR = r - st.lp2R
                val midL = l - loL - hiL; val midR = r - loR - hiR
                l = loL * lowGain + midL * midGain + hiL * highGain
                r = loR * lowGain + midR * midGain + hiR * highGain
            }
            "compressor" -> {
                val threshDb = v.getOrElse(0) { -18f }
                val ratio = v.getOrElse(1) { 4f }.coerceAtLeast(1f)
                val atkMs = v.getOrElse(2) { 10f }.coerceAtLeast(0.5f)
                val relMs = v.getOrElse(3) { 120f }.coerceAtLeast(5f)
                val makeup = 10f.pow(v.getOrElse(4) { 0f } / 20f)
                val peak = max(abs(l), abs(r))
                val cAtk = 1f - exp(-1f / (atkMs * 0.001f * sampleRate))
                val cRel = 1f - exp(-1f / (relMs * 0.001f * sampleRate))
                st.env += (peak - st.env) * (if (peak > st.env) cAtk else cRel)
                val db = 20f * log10(max(st.env, 1e-6f))
                val redDb = if (db > threshDb) (threshDb - db) * (1f - 1f / ratio) else 0f
                val g = 10f.pow(redDb / 20f) * makeup
                l *= g
                r *= g
            }
            "limiter" -> {
                val ceil = 10f.pow(v.getOrElse(0) { -0.5f } / 20f).coerceIn(0.05f, 1f)
                val relMs = v.getOrElse(1) { 60f }.coerceAtLeast(5f)
                val peak = max(abs(l), abs(r))
                val cRel = 1f - exp(-1f / (relMs * 0.001f * sampleRate))
                val targetG = if (peak > ceil) ceil / peak else 1f
                st.limGain = if (targetG < st.limGain) targetG else st.limGain + (targetG - st.limGain) * cRel
                l *= st.limGain
                r *= st.limGain
            }
            "gate" -> {
                val threshDb = v.getOrElse(0) { -45f }
                val rangeDb = v.getOrElse(1) { -40f }
                val peak = max(abs(l), abs(r))
                st.env += (peak - st.env) * (if (peak > st.env) 0.05f else 0.002f)
                val db = 20f * log10(max(st.env, 1e-6f))
                val g = if (db < threshDb) 10f.pow(rangeDb / 20f) else 1f
                st.limGain += (g - st.limGain) * 0.01f
                l *= st.limGain
                r *= st.limGain
            }
            "transient" -> {
                val attackAmt = v.getOrElse(0) { 0f }.coerceIn(-1f, 1f)
                val sustainAmt = v.getOrElse(1) { 0f }.coerceIn(-1f, 1f)
                val peak = max(abs(l), abs(r))
                st.env += (peak - st.env) * 0.02f // fast
                st.envSlow += (peak - st.envSlow) * 0.001f // slow
                val diff = st.env - st.envSlow
                val g = (1f + diff * attackAmt * 2.5f + st.envSlow * sustainAmt * 1.2f).coerceIn(0.25f, 2.5f)
                l *= g
                r *= g
            }
            "delay" -> {
                val timeMs = v.getOrElse(0) { 260f }.coerceIn(5f, 950f)
                val feedback = v.getOrElse(1) { 0.35f }.coerceIn(0f, 0.9f)
                val mix = v.getOrElse(2) { 0.25f }.coerceIn(0f, 1f)
                val pingPong = v.getOrElse(3) { 0f } > 0.5f
                val dSamples = (timeMs * 0.001f * sampleRate).roundToInt().coerceIn(1, st.delayL.size - 1)
                val rIdx = (st.delayIdx - dSamples + st.delayL.size) % st.delayL.size
                val tapL = st.delayL[rIdx]
                val tapR = st.delayR[rIdx]
                st.delayL[st.delayIdx] = l + (if (pingPong) tapR else tapL) * feedback + ANTI_DENORMAL
                st.delayR[st.delayIdx] = r + (if (pingPong) tapL else tapR) * feedback + ANTI_DENORMAL
                st.delayIdx = (st.delayIdx + 1) % st.delayL.size
                l += (tapL - l) * mix
                r += (tapR - r) * mix
            }
            "chorus" -> {
                val rate = v.getOrElse(0) { 0.8f }.coerceIn(0.1f, 6f)
                val depthMs = v.getOrElse(1) { 4f }.coerceIn(0.5f, 15f)
                val mix = v.getOrElse(2) { 0.35f }.coerceIn(0f, 1f)
                st.lfoPhase = (st.lfoPhase + 2.0 * PI * rate / sampleRate) % (2.0 * PI)
                val modL = ((sin(st.lfoPhase) * 0.5 + 0.5) * depthMs + 5.0) * 0.001 * sampleRate
                val modR = ((cos(st.lfoPhase) * 0.5 + 0.5) * depthMs + 5.0) * 0.001 * sampleRate
                val dL = modL.roundToInt().coerceIn(1, st.delayL.size - 1)
                val dR = modR.roundToInt().coerceIn(1, st.delayR.size - 1)
                val tapL = st.delayL[(st.delayIdx - dL + st.delayL.size) % st.delayL.size]
                val tapR = st.delayR[(st.delayIdx - dR + st.delayR.size) % st.delayR.size]
                st.delayL[st.delayIdx] = l
                st.delayR[st.delayIdx] = r
                st.delayIdx = (st.delayIdx + 1) % st.delayL.size
                l += (tapL - l) * mix
                r += (tapR - r) * mix
            }
            "space", "progenitor" -> {
                val mix = v.getOrElse(0) { 0.35f }.coerceIn(0f, 1f)
                val decay = v.getOrElse(1) { 0.65f }.coerceIn(0.1f, 0.92f)
                val d1 = (sampleRate * 0.031f).roundToInt().coerceIn(1, st.delayL.size - 1)
                val d2 = (sampleRate * 0.047f).roundToInt().coerceIn(1, st.delayR.size - 1)
                val tapL = st.delayL[(st.delayIdx - d1 + st.delayL.size) % st.delayL.size]
                val tapR = st.delayR[(st.delayIdx - d2 + st.delayR.size) % st.delayR.size]
                st.lpL += 0.45f * (tapL - st.lpL)
                st.lpR += 0.45f * (tapR - st.lpR)
                st.delayL[st.delayIdx] = l + st.lpR * decay + ANTI_DENORMAL
                st.delayR[st.delayIdx] = r + st.lpL * decay + ANTI_DENORMAL
                st.delayIdx = (st.delayIdx + 1) % st.delayL.size
                l += (st.lpL - l) * mix
                r += (st.lpR - r) * mix
            }
        }
        pair[0] = l
        pair[1] = r
    }

    @Deprecated("Deprecated in Java")
    override fun flush() {
        slotStates.clear()
        levelsL.fill(-60f)
        levelsR.fill(-60f)
        amount = if (settings.enabled) 1f else 0f
    }

    override fun reset() {
        slotStates.clear()
        levelsL.fill(-60f)
        levelsR.fill(-60f)
        sampleRate = 0
        amount = 0f
    }

    private class SlotDspState(sampleRate: Int) {
        var lpL = 0f
        var lpR = 0f
        var lp2L = 0f
        var lp2R = 0f
        var env = 0f
        var envSlow = 0f
        var limGain = 1f
        var lfoPhase = 0.0
        val delayL = FloatArray(sampleRate.coerceAtLeast(4096))
        val delayR = FloatArray(sampleRate.coerceAtLeast(4096))
        var delayIdx = 0
    }

    private companion object {
        const val TOGGLE_SECONDS = 0.1f
        const val ANTI_DENORMAL = 1e-18f
    }
}
