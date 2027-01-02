package com.music.openchord.desktop.audio

import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.SoundOctave
import com.music.bitchord.playback.SoundRoom
import com.music.bitchord.playback.SoundStyle
import com.music.bitchord.playback.audiolab.AudioLabState
import com.music.bitchord.playback.audiolab.BusFocus
import com.music.bitchord.playback.audiolab.FilterType
import com.music.bitchord.playback.audiolab.LabEqDesigner
import com.music.bitchord.playback.audiolab.MixSlot
import com.music.bitchord.playback.audiolab.SpatialMode
import com.music.bitchord.playback.audiolab.StageWalls
import com.music.bitchord.playback.audiolab.VolumeCurveSettings
import com.music.bitchord.playback.clampSoundSpeed
import com.music.bitchord.playback.soundPitchFactor
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Complete `mpv` playback & DSP plan synthesized from Mochy [AudioLabState].
 */
data class MpvAudioLabPlan(
    val af: String,
    val speed: Double,
    val audioPitchCorrection: Boolean,
    val pitch: Double,
    val volumeCurve: VolumeCurveSettings,
)

/**
 * Translates [AudioLabState] into an ordered `mpv` `lavfi=[...]` filter graph plus
 * `speed`, `audio-pitch-correction`, `pitch`, and nonlinear [VolumeCurveSettings].
 *
 * Filter execution order matches Android's `DspChain`:
 * `Parametric EQ / AutoEQ (or legacy 7-band EQ) -> Mixer -> 3D Stage -> Spatial/Mono -> Reverb -> 8D -> Loudness/Limiter`.
 *
 * Returns an empty `af` (`""`) when all shaping modules are idle so `mpv` bypasses `lavfi` completely.
 */
object MpvAudioLabFilterGraph {

    private const val MIN_ACTIVE_DB = 0.05

    fun build(
        state: AudioLabState,
        legacyEqEnabled: Boolean = false,
        legacyEqBands: List<Float> = emptyList(),
        soundStyle: SoundStyle = SoundStyle.ORIGINAL,
        soundPitchSemitones: Int = 0,
        soundOctave: SoundOctave = SoundOctave.ORIGINAL,
        soundRoom: SoundRoom = SoundRoom.QUIET,
        basePlaybackSpeed: Float = 1f,
    ): MpvAudioLabPlan {
        val filters = mutableListOf<String>()
        var needsLimiter = false

        // 1. Parametric EQ + AutoEQ (or legacy 7-band EQ fallback when Audio Lab EQ is off)
        val designedEq = LabEqDesigner.design(state.eq)
        if (designedEq != null) {
            for (band in designedEq.bands) {
                if (!band.enabled) continue
                val f = band.frequency.coerceIn(15.0, 20_000.0)
                val q = band.q.coerceIn(0.1, 20.0)
                val g = band.gain.coerceIn(-24.0, 24.0)
                when (band.filterType) {
                    FilterType.PK -> if (abs(g) >= MIN_ACTIVE_DB) {
                        filters += "equalizer=f=${fmt(f)}:width_type=q:width=${fmt(q)}:g=${fmt(g)}"
                        if (g > 0.5) needsLimiter = true
                    }
                    FilterType.LSC -> if (abs(g) >= MIN_ACTIVE_DB) {
                        filters += "lowshelf=f=${fmt(f)}:width_type=q:width=${fmt(q)}:g=${fmt(g)}"
                        if (g > 0.5) needsLimiter = true
                    }
                    FilterType.HSC -> if (abs(g) >= MIN_ACTIVE_DB) {
                        filters += "highshelf=f=${fmt(f)}:width_type=q:width=${fmt(q)}:g=${fmt(g)}"
                        if (g > 0.5) needsLimiter = true
                    }
                    FilterType.LPQ -> {
                        filters += "lowpass=f=${fmt(f)}:width_type=q:width=${fmt(q)}"
                    }
                    FilterType.HPQ -> {
                        filters += "highpass=f=${fmt(f)}:width_type=q:width=${fmt(q)}"
                    }
                }
            }
            if (abs(designedEq.preamp) >= MIN_ACTIVE_DB) {
                filters += "volume=volume=${fmt(designedEq.preamp)}dB"
                if (designedEq.preamp > 0.5) needsLimiter = true
            }
        } else if (legacyEqEnabled || soundStyle != SoundStyle.ORIGINAL) {
            val combinedBands = List(EqLayout.MANUAL_COUNT) { idx ->
                val eq = if (legacyEqEnabled) legacyEqBands.getOrElse(idx) { 0f } else 0f
                val styleDb = if (soundStyle != SoundStyle.ORIGINAL) soundStyle.bandsDb.getOrElse(idx) { 0f } else 0f
                (eq + styleDb).coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
            }
            val legacyChain = MpvEqualizer.buildFilterChain(true, combinedBands)
            if (legacyChain.startsWith("lavfi=[") && legacyChain.endsWith("]")) {
                val inner = legacyChain.removePrefix("lavfi=[").removeSuffix("]")
                if (inner.isNotEmpty()) {
                    filters += inner
                    if (combinedBands.any { it > 0.5f }) needsLimiter = true
                }
            }
        }

        // 2. Mixer (bus focus, gain/pan, and active built-in FX slots across buses & master)
        val mixer = state.mixer
        if (mixer.enabled) {
            val soloing = mixer.buses.any { it.solo }
            val activeBuses = mixer.buses.filter { !it.mute && (!soloing || it.solo) }
            val primaryBus = activeBuses.firstOrNull()
            if (primaryBus != null) {
                when (primaryBus.focus) {
                    BusFocus.Mid -> filters += "pan=stereo|c0=0.5*c0+0.5*c1|c1=0.5*c0+0.5*c1"
                    BusFocus.Side -> filters += "pan=stereo|c0=0.5*c0-0.5*c1|c1=0.5*c1-0.5*c0"
                    BusFocus.Left -> filters += "pan=stereo|c0=c0|c1=0*c1"
                    BusFocus.Right -> filters += "pan=stereo|c0=0*c0|c1=c1"
                    else -> Unit
                }
            }
            for (bus in activeBuses) {
                for (slot in bus.slots) {
                    if (!slot.bypass) appendMixerSlot(slot, filters).also { if (it) needsLimiter = true }
                }
            }
            for (slot in mixer.master.slots) {
                if (!slot.bypass) appendMixerSlot(slot, filters).also { if (it) needsLimiter = true }
            }
            val totalGainDb = (primaryBus?.gainDb ?: 0f) + mixer.master.gainDb
            if (abs(totalGainDb) >= MIN_ACTIVE_DB) {
                filters += "volume=volume=${fmt(totalGainDb.toDouble())}dB"
                if (totalGainDb > 0.5f) needsLimiter = true
            }
            val totalPan = ((primaryBus?.pan ?: 0f) + mixer.master.pan).coerceIn(-1f, 1f)
            if (abs(totalPan) >= 0.02f) {
                filters += "stereotools=balance_out=${fmt(totalPan.toDouble())}"
            }
        }

        // 3. 3D Stage / Room simulation
        val stage = state.stage
        if (stage.enabled) {
            val box = stage.box
            val widthSpread = (1.0 + (box.width - 5.0) * 0.04).coerceIn(0.85, 1.85)
            filters += "extrastereo=m=${fmt(widthSpread)}"
            val roomAmt = stage.roomAmount.coerceIn(0f, 1f)
            if (roomAmt > 0.02f) {
                val baseDelayMs = ((box.width * 2.5f + box.depth * 1.6f) / 343f * 1000f).coerceIn(8f, 95f)
                val secondDelayMs = (baseDelayMs * 1.65f).coerceIn(14f, 160f)
                val reflect = when (stage.walls) {
                    StageWalls.Soft -> 0.24f
                    StageWalls.Wood -> 0.38f
                    StageWalls.Concrete -> 0.54f
                } * roomAmt
                val decay1 = reflect.coerceIn(0.05f, 0.75f)
                val decay2 = (reflect * 0.55f).coerceIn(0.03f, 0.55f)
                filters += "aecho=in_gain=0.88:out_gain=0.92:delays=${baseDelayMs.roundToInt()}|${secondDelayMs.roundToInt()}:decays=${fmt(decay1.toDouble())}|${fmt(decay2.toDouble())}"
            }
            if (abs(stage.levelDb) >= MIN_ACTIVE_DB) {
                filters += "volume=volume=${fmt(stage.levelDb.toDouble())}dB"
            }
            needsLimiter = true
        }

        // 4. Spatial Audio (Crossfeed / Virtual Speakers) + Mono fold-down
        val spatial = state.spatial
        if (spatial.mono) {
            filters += "pan=stereo|c0=0.5*c0+0.5*c1|c1=0.5*c0+0.5*c1"
        }
        if (spatial.enabled && !stage.enabled && spatial.amount > 0.01f) {
            val amt = spatial.amount.coerceIn(0f, 1f)
            when (spatial.mode) {
                SpatialMode.Crossfeed -> {
                    val strength = ((16f - spatial.feedDb.coerceIn(1f, 15f)) / 15f * amt).coerceIn(0.05f, 1f)
                    val range = ((spatial.cutoffHz.coerceIn(300f, 1500f) - 300f) / 1200f).coerceIn(0.1f, 1f)
                    filters += "crossfeed=strength=${fmt(strength.toDouble())}:range=${fmt(range.toDouble())}:slope=0.5:level_in=0.9:level_out=1.0"
                }
                SpatialMode.Speakers -> {
                    val angleFactor = (spatial.speakerAngle.coerceIn(10f, 90f) / 45f)
                    val width = (1.0 + 0.45 * angleFactor * amt).coerceIn(1.0, 2.2)
                    val cfStrength = (0.25 * amt).coerceIn(0.05, 0.6)
                    filters += "extrastereo=m=${fmt(width)}"
                    filters += "crossfeed=strength=${fmt(cfStrength)}:range=0.45:slope=0.5:level_in=0.9:level_out=1.0"
                    needsLimiter = true
                }
            }
        }

        // 5. Reverb (Audio Lab reverb takes precedence; otherwise apply Sound & Lyric Offset room preset)
        val reverb = state.reverb
        if (reverb.enabled && reverb.mix > 0.01f) {
            val pre = reverb.preDelayMs.coerceIn(0f, 120f)
            val room = reverb.roomSize.coerceIn(0f, 1f)
            val damp = reverb.damping.coerceIn(0f, 1f)
            val wet = (reverb.wet * reverb.mix).coerceIn(0.05f, 0.95f)
            val dry = (1f - (1f - reverb.dry) * reverb.mix).coerceIn(0.2f, 1f)
            val d1 = (pre + 22f + room * 48f).roundToInt().coerceIn(8, 280)
            val d2 = (pre + 51f + room * 94f).roundToInt().coerceIn(d1 + 10, 480)
            val d3 = (pre + 89f + room * 155f).roundToInt().coerceIn(d2 + 12, 760)
            val baseDecay = (0.20f + room * 0.62f) * (1f - damp * 0.38f)
            val k1 = (baseDecay * wet).coerceIn(0.05f, 0.85f)
            val k2 = (baseDecay * wet * 0.68f).coerceIn(0.04f, 0.72f)
            val k3 = (baseDecay * wet * 0.42f).coerceIn(0.03f, 0.58f)
            filters += "aecho=in_gain=${fmt(dry.toDouble())}:out_gain=${fmt((0.75 + wet * 0.25))}:delays=$d1|$d2|$d3:decays=${fmt(k1.toDouble())}|${fmt(k2.toDouble())}|${fmt(k3.toDouble())}"
            if (reverb.width < 0.95f) {
                filters += "extrastereo=m=${fmt(reverb.width.coerceIn(0.1f, 1f).toDouble())}"
            }
            needsLimiter = true
        } else if (soundRoom != SoundRoom.QUIET) {
            val wet = soundRoom.wet.coerceIn(0.05f, 0.65f)
            val fb = soundRoom.feedback.coerceIn(0.2f, 0.92f)
            val damp = soundRoom.damping.coerceIn(0f, 1f)
            val sizeScale = 1f + (wet - 0.10f) * 3.2f
            val d1 = (24f * sizeScale).roundToInt().coerceIn(14, 180)
            val d2 = (56f * sizeScale).roundToInt().coerceIn(d1 + 12, 320)
            val d3 = (96f * sizeScale).roundToInt().coerceIn(d2 + 14, 520)
            val decayBase = (fb * (1f - damp * 0.35f)).coerceIn(0.10f, 0.85f)
            val k1 = (decayBase * (0.45f + wet)).coerceIn(0.06f, 0.82f)
            val k2 = (k1 * 0.68f).coerceIn(0.04f, 0.70f)
            val k3 = (k1 * 0.42f).coerceIn(0.03f, 0.55f)
            val dry = (1f - wet * 0.35f).coerceIn(0.65f, 1f)
            filters += "aecho=in_gain=${fmt(dry.toDouble())}:out_gain=${fmt((0.80 + wet * 0.20).toDouble())}:delays=$d1|$d2|$d3:decays=${fmt(k1.toDouble())}|${fmt(k2.toDouble())}|${fmt(k3.toDouble())}"
            needsLimiter = true
        }

        // 6. 8D Audio (LFO stereo orbit panner + optional room halo)
        val eightD = state.eightD
        if (eightD.enabled) {
            val hz = eightD.rotationSpeedHz.coerceIn(0.05f, 0.5f)
            val depth = eightD.depth.coerceIn(0.05f, 1f)
            filters += "apulsator=mode=sine:hz=${fmt(hz.toDouble())}:amount=${fmt(depth.toDouble())}:width=1:timing=hz"
            if (eightD.reverbLevel > 0.05f) {
                val halo = (eightD.reverbLevel * 0.42f).coerceIn(0.05f, 0.55f)
                filters += "aecho=in_gain=0.9:out_gain=0.92:delays=34|67:decays=${fmt(halo.toDouble())}|${fmt((halo * 0.55f).toDouble())}"
            }
            needsLimiter = true
        }

        // 7. Loudness (stereo-linked compressor + boost + safety limiter)
        val loudness = state.loudness
        if (loudness.enabled) {
            val comp = loudness.compression.coerceIn(0f, 1f)
            val thresholdDb = -10.0 - 24.0 * comp
            val ratio = (1.0 + 3.0 * comp).coerceIn(1.0, 20.0)
            val slope = 1.0 - 1.0 / ratio
            val makeupDb = if (comp > 0f) -thresholdDb * slope * 0.5 else 0.0
            val totalMakeupDb = (makeupDb + loudness.boostDb.coerceIn(0f, 12f)).coerceIn(0.0, 24.0)
            if (comp > 0.01f) {
                filters += "acompressor=threshold=${fmt(thresholdDb)}dB:ratio=${fmt(ratio)}:attack=8:release=180:makeup=${fmt(totalMakeupDb)}dB"
            } else if (loudness.boostDb >= MIN_ACTIVE_DB) {
                filters += "volume=volume=${fmt(loudness.boostDb.toDouble())}dB"
            }
            filters += "alimiter=limit=0.95:attack=1:release=80"
        } else if (needsLimiter) {
            filters += "alimiter=limit=0.96:attack=1:release=80"
        }

        val af = if (filters.isEmpty()) "" else "lavfi=[${filters.joinToString(",")}]"
        val playback = state.playback.normalized()
        val sheetPitch = soundPitchFactor(soundPitchSemitones, soundOctave).toDouble()
        val combinedPitch = ((if (playback.preservePitch) playback.pitch.toDouble() else 1.0) * sheetPitch)
            .coerceIn(0.25, 4.0)
        val combinedSpeed = (clampSoundSpeed(basePlaybackSpeed).toDouble() * playback.speed.toDouble())
            .coerceIn(0.25, 4.0)
        val hasSheetPitch = abs(sheetPitch - 1.0) > 1e-4
        val preservePitch = playback.preservePitch || hasSheetPitch
        return MpvAudioLabPlan(
            af = af,
            speed = combinedSpeed,
            audioPitchCorrection = preservePitch,
            pitch = if (preservePitch) combinedPitch else 1.0,
            volumeCurve = state.volume,
        )
    }

    private fun appendMixerSlot(slot: MixSlot, out: MutableList<String>): Boolean {
        val v = slot.values
        return when (slot.kind) {
            "utility" -> {
                val gainDb = v.getOrElse(0) { 0f }
                val pan = v.getOrElse(1) { 0f }.coerceIn(-1f, 1f)
                if (abs(gainDb) >= MIN_ACTIVE_DB) out += "volume=volume=${fmt(gainDb.toDouble())}dB"
                if (abs(pan) >= 0.02f) out += "stereotools=balance_out=${fmt(pan.toDouble())}"
                gainDb > 0.5f
            }
            "stereo" -> {
                val width = v.getOrElse(0) { 1f }.coerceIn(0f, 2f)
                val bal = v.getOrElse(1) { 0f }.coerceIn(-1f, 1f)
                if (abs(width - 1f) >= 0.02f) out += "extrastereo=m=${fmt(width.toDouble())}"
                if (abs(bal) >= 0.02f) out += "stereotools=balance_out=${fmt(bal.toDouble())}"
                width > 1.05f
            }
            "filter" -> {
                val type = v.getOrElse(0) { 0f }.roundToInt()
                val freq = v.getOrElse(1) { 1000f }.coerceIn(25f, 18_000f)
                val q = v.getOrElse(2) { 0.707f }.coerceIn(0.2f, 10f)
                out += when (type) {
                    1 -> "highpass=f=${fmt(freq.toDouble())}:width_type=q:width=${fmt(q.toDouble())}"
                    else -> "lowpass=f=${fmt(freq.toDouble())}:width_type=q:width=${fmt(q.toDouble())}"
                }
                false
            }
            "eq" -> {
                val lo = v.getOrElse(0) { 0f }
                val mid = v.getOrElse(1) { 0f }
                val hi = v.getOrElse(2) { 0f }
                if (abs(lo) >= MIN_ACTIVE_DB) out += "lowshelf=f=220:width_type=q:width=0.7:g=${fmt(lo.toDouble())}"
                if (abs(mid) >= MIN_ACTIVE_DB) out += "equalizer=f=1000:width_type=q:width=1.0:g=${fmt(mid.toDouble())}"
                if (abs(hi) >= MIN_ACTIVE_DB) out += "highshelf=f=4000:width_type=q:width=0.7:g=${fmt(hi.toDouble())}"
                lo > 0.5f || mid > 0.5f || hi > 0.5f
            }
            "compressor" -> {
                val thresh = v.getOrElse(0) { -18f }.coerceIn(-50f, -1f)
                val ratio = v.getOrElse(1) { 4f }.coerceIn(1f, 20f)
                val atk = v.getOrElse(2) { 10f }.coerceIn(1f, 200f)
                val rel = v.getOrElse(3) { 120f }.coerceIn(10f, 2000f)
                val makeup = v.getOrElse(4) { 0f }.coerceIn(0f, 18f)
                out += "acompressor=threshold=${fmt(thresh.toDouble())}dB:ratio=${fmt(ratio.toDouble())}:attack=${fmt(atk.toDouble())}:release=${fmt(rel.toDouble())}:makeup=${fmt(makeup.toDouble())}dB"
                makeup > 0.5f
            }
            "limiter" -> {
                val ceilDb = v.getOrElse(0) { -0.5f }.coerceIn(-12f, 0f)
                val limit = Math.pow(10.0, ceilDb / 20.0).coerceIn(0.1, 1.0)
                val rel = v.getOrElse(1) { 60f }.coerceIn(5f, 500f)
                out += "alimiter=limit=${fmt(limit)}:attack=1:release=${fmt(rel.toDouble())}"
                false
            }
            "gate" -> {
                val thresh = v.getOrElse(0) { -45f }.coerceIn(-80f, -5f)
                out += "agate=threshold=${fmt(thresh.toDouble())}dB:ratio=4:attack=5:release=120"
                false
            }
            "saturation" -> {
                val drive = v.getOrElse(0) { 6f }.coerceIn(0f, 24f)
                val mix = v.getOrElse(1) { 0.5f }.coerceIn(0f, 1f)
                val boost = (drive * mix * 0.25f).coerceIn(0f, 6f)
                if (boost >= MIN_ACTIVE_DB) {
                    out += "acompressor=threshold=-14dB:ratio=2.5:attack=2:release=40:makeup=${fmt(boost.toDouble())}dB"
                    true
                } else false
            }
            "delay" -> {
                val timeMs = v.getOrElse(0) { 260f }.roundToInt().coerceIn(10, 900)
                val fb = v.getOrElse(1) { 0.35f }.coerceIn(0.05f, 0.85f)
                val mix = v.getOrElse(2) { 0.25f }.coerceIn(0.05f, 1f)
                out += "aecho=in_gain=0.9:out_gain=0.9:delays=$timeMs:decays=${fmt((fb * mix).toDouble())}"
                true
            }
            "chorus" -> {
                val mix = v.getOrElse(2) { 0.35f }.coerceIn(0.05f, 1f)
                out += "chorus=0.7:0.9:40|55:0.4|0.32:0.25|0.4:${fmt((1.5 * mix).toDouble())}|${fmt((2.0 * mix).toDouble())}"
                true
            }
            "space", "progenitor" -> {
                val mix = v.getOrElse(0) { 0.35f }.coerceIn(0.05f, 1f)
                val decay = v.getOrElse(1) { 0.65f }.coerceIn(0.1f, 0.85f)
                val d1 = (decay * mix).coerceIn(0.05f, 0.75f)
                out += "aecho=in_gain=0.88:out_gain=0.9:delays=32|68:decays=${fmt(d1.toDouble())}|${fmt((d1 * 0.6).toDouble())}"
                true
            }
            "transient" -> {
                val atk = v.getOrElse(0) { 0f }.coerceIn(-1f, 1f)
                if (abs(atk) >= 0.05f) {
                    val ratio = if (atk > 0f) 1.5 + atk * 1.5 else 3.0
                    val makeup = if (atk > 0f) atk * 3.0 else 0.0
                    out += "acompressor=threshold=-16dB:ratio=${fmt(ratio)}:attack=15:release=90:makeup=${fmt(makeup)}dB"
                    makeup > 0.5
                } else false
            }
            else -> false
        }
    }

    private fun fmt(v: Double): String = String.format(Locale.ROOT, "%.2f", v)
}
