package com.music.bitchord.playback

import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audiolab.LoudnessSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/**
 * Loudness normalization, applied inside one player's own DSP chain, plus the
 * peak limiter that keeps the result — and a crossfade built on it — from
 * clipping.
 *
 * ## Why per player, not a session effect
 *
 * This used to be a single platform `LoudnessEnhancer` on the audio session
 * both players share. One effect means one gain, so at every crossfade the
 * outgoing track was re-levelled to the *incoming* track's figure the moment
 * the blend began: a quiet-mastered song leaving was suddenly boosted, a loud
 * one suddenly ducked, for the whole length of the overlap. Here each player
 * carries its own track's gain, so the two sides of a blend are each levelled
 * for the song they are actually playing.
 *
 * ## Which track
 *
 * The gain is read lazily through [gainFor] on the audio thread rather than
 * pushed in as a number. A YouTube figure often resolves a few seconds after
 * the track starts (the substitute lookup wins the race), and a pushed value
 * needed a retry timer to pick it up; a lazy read picks it up on the next
 * block, glided rather than stepped.
 *
 * [mediaId] is the track this chain is processing. At a gapless boundary the
 * sink calls [onStreamBoundary], which promotes [nextMediaId] at the exact
 * sample the new track begins — the service's own track-change callback
 * fires when the track becomes *audible*, which is an AudioTrack buffer too
 * late for a chain that runs ahead of the speaker.
 *
 * ## The limiter
 *
 * Only engages when a positive normalization gain could push a track past
 * full scale, or while [holdLimiter] says an earlier stage — the equaliser,
 * whose make-up only takes back half of a boost — could have. Instant attack,
 * a smooth release, no lookahead — a peak catcher for the odd over, not a
 * mastering limiter, and never asked to do more than that.
 *
 * It is here rather than in the equaliser because this is the last stage:
 * an EQ boost that normalization then turns down was never an over, and
 * limiting it on the way through would have squashed it for nothing.
 *
 * ## Blend trim
 *
 * [setBlendTrim] is what the crossfade drives, and it is a plain gain, not a
 * lower limiter ceiling. Two tracks faded equal-power sum to more than either
 * alone — up to 1.41 at the midpoint — so a little headroom is taken off both
 * while they overlap. It was first done by limiting each side's peaks to
 * `1 / (inGain + outGain)`, which on modern masters (peaking near 0 dBFS
 * almost continuously) meant limiting both songs by 3 dB for the whole blend:
 * audible pumping and grit, heard as the two songs clashing. A smooth trim of
 * `1 / sqrt(inGain + outGain)` costs at most 1.5 dB at the midpoint, keeps
 * the sum's peaks within 1.19 — rare enough to leave to the mixer — and
 * changes no waveform's shape.
 */
class LoudnessProcessor {

    /** Linear gain for a media id: 1 when unknown or normalization is off. Must be thread-safe. */
    @Volatile
    var gainFor: (String) -> Float = { 1f }

    /** The track this chain is currently processing. */
    @Volatile
    var mediaId: String? = null

    /** The track that follows [mediaId] gaplessly on this player, if any. */
    @Volatile
    var nextMediaId: String? = null

    @Volatile
    private var trimTarget = 1f

    /**
     * Keeps the limiter running even with no gain of this stage's own to
     * apply. Set by [com.music.bitchord.playback.audio.DspChain] before every
     * block, on the audio thread, from whether the equaliser is shaping it.
     */
    /** Audio Lab stereo-linked loudness boost + compressor settings. */
    @Volatile
    var labLoudness: LoudnessSettings = LoudnessSettings()

    /** Latest combined compressor + limiter gain reduction in dB (negative) for Audio Lab meters. */
    @Volatile
    var reductionDb: Float = 0f
        private set

    var holdLimiter = false

    private var sampleRate = 0
    private var channelCount = 0
    private var currentGain = 1f
    private var currentTrim = 1f
    private var reduction = 1f
    private var glideCoef = 1f
    private var releaseCoef = 1f

    // Mochy stereo-linked compressor state
    private var labAmount = 0f
    private var labEnvelope = 0f
    private var labCompGain = 1f
    private var labAttackCoef = 1f
    private var labReleaseCoef = 1f

    /** Set by anything that breaks continuity, so the next block jumps rather than glides. */
    @Volatile
    private var snap = true

    /** Points this chain at a track, and the one after it. Called from the app thread. */
    fun track(mediaId: String?, nextMediaId: String?) {
        this.mediaId = mediaId
        this.nextMediaId = nextMediaId
    }

    /**
     * Headroom taken off this track while it overlaps another: 1 between
     * transitions, a little lower during one. Glided on the audio thread.
     */
    fun setBlendTrim(value: Float) {
        trimTarget = value.coerceIn(MIN_TRIM, 1f)
    }

    fun onStreamBoundary() {
        nextMediaId?.let { mediaId = it }
        snap = true
    }

    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        glideCoef = coefficient(GLIDE_SECONDS, sampleRate)
        releaseCoef = coefficient(RELEASE_SECONDS, sampleRate)
        labAttackCoef = coefficient(0.008, sampleRate)
        labReleaseCoef = coefficient(0.180, sampleRate)
        labAmount = if (labLoudness.enabled) 1f else 0f
        labEnvelope = 0f
        labCompGain = 1f
        snap = true
    }

    fun flush() {
        reduction = 1f
        labEnvelope = 0f
        labCompGain = 1f
        labAmount = if (labLoudness.enabled) 1f else 0f
        reductionDb = 0f
        snap = true
    }

    fun reset() {
        sampleRate = 0
        channelCount = 0
        reduction = 1f
        labEnvelope = 0f
        labCompGain = 1f
        labAmount = 0f
        reductionDb = 0f
        snap = true
    }

    fun process(block: AudioBlock) {
        val frames = block.frameCount
        val channels = channelCount
        if (frames == 0 || channels < 1 || sampleRate <= 0) return

        val targetGain = targetGain()
        val targetTrim = trimTarget
        if (snap) {
            currentGain = targetGain
            currentTrim = targetTrim
            snap = false
        }
        // Parked: nothing to scale and nothing that could clip. Returning before
        // touching a sample keeps the chain bit-exact while normalization is off
        // or the track happens to need no correction.
        //
        // The limiter only has to have *mostly* let go, not all the way: a
        // master that itself peaks a hair past the ceiling would otherwise hold
        // it a fraction under unity for the rest of the track, and the chain
        // would never be bit-exact again after the EQ or normalization was
        // switched off.
        val lab = labLoudness
        val labTarget = if (lab.enabled) 1f else 0f
        if (labTarget > 0f || labAmount > 0f) {
            processWithLabLoudness(block, targetGain, targetTrim, lab, labTarget)
            return
        }
        if (reductionDb != 0f) reductionDb = 0f

        if (!holdLimiter && targetGain == 1f && targetTrim >= 1f &&
            abs(currentGain - 1f) < SETTLED && currentTrim >= 1f - SETTLED && reduction >= PARK_REDUCTION
        ) {
            currentGain = 1f
            currentTrim = 1f
            reduction = 1f
            return
        }

        val samples = block.samples
        var gain = currentGain
        var trim = currentTrim
        var gr = reduction
        var index = 0
        for (frame in 0 until frames) {
            gain += (targetGain - gain) * glideCoef
            trim += (targetTrim - trim) * glideCoef
            val scale = gain * trim
            var peak = 0f
            for (channel in 0 until channels) {
                val magnitude = abs(samples[index + channel])
                if (magnitude > peak) peak = magnitude
            }
            peak *= scale
            val wanted = if (peak > LIMIT) LIMIT / peak else 1f
            gr = if (wanted < gr) wanted else gr + (wanted - gr) * releaseCoef
            val applied = scale * gr
            for (channel in 0 until channels) {
                samples[index + channel] *= applied
            }
            index += channels
        }
        currentGain = gain
        currentTrim = trim
        reduction = gr
    }

    private fun processWithLabLoudness(
        block: AudioBlock,
        targetGain: Float,
        targetTrim: Float,
        params: LoudnessSettings,
        labTarget: Float,
    ) {
        val frames = block.frameCount
        val channels = channelCount
        val samples = block.samples
        val compression = params.compression.coerceIn(0f, 1f)
        val threshold = -10f - 24f * compression
        val slope = 1f - 1f / (1f + 3f * compression)
        val makeup = -threshold * slope * 0.5f * (if (compression > 0f) 1f else 0f)
        val boost = params.boostDb.coerceIn(0f, 12f)
        val toggleStep = 1f / (sampleRate * 0.15f).coerceAtLeast(1f)

        var gain = currentGain
        var trim = currentTrim
        var gr = reduction
        var env = labEnvelope
        var compG = labCompGain
        var amt = labAmount
        var deepest = 1f
        var mostReduction = 0f

        var f = 0
        var idx = 0
        while (f < frames) {
            val sub = minOf(32, frames - f)
            val levelDb = 20f * log10(max(env, 1e-6f))
            val compRed = if (compression > 0f && levelDb > threshold) (threshold - levelDb) * slope else 0f
            if (compRed < mostReduction) mostReduction = compRed
            val targetCompGain = 10f.pow((boost + makeup + compRed) / 20f)
            val compStep = (targetCompGain - compG) / sub

            for (b in 0 until sub) {
                gain += (targetGain - gain) * glideCoef
                trim += (targetTrim - trim) * glideCoef
                compG += compStep
                amt = if (labTarget > amt) minOf(labTarget, amt + toggleStep) else maxOf(labTarget, amt - toggleStep)

                val baseScale = gain * trim
                var peakIn = 0f
                for (ch in 0 until channels) {
                    val m = abs(samples[idx + ch] * baseScale)
                    if (m > peakIn) peakIn = m
                }
                env += (peakIn - env) * (if (peakIn > env) labAttackCoef else labReleaseCoef)

                val effectiveComp = 1f + (compG - 1f) * amt
                val peakOut = peakIn * effectiveComp
                val wanted = if (peakOut > LIMIT) LIMIT / peakOut else 1f
                gr = if (wanted < gr) wanted else gr + (wanted - gr) * releaseCoef
                if (gr < deepest) deepest = gr

                val applied = baseScale * effectiveComp * gr
                for (ch in 0 until channels) {
                    samples[idx + ch] *= applied
                }
                idx += channels
            }
            f += sub
        }

        currentGain = gain
        currentTrim = trim
        reduction = gr
        labEnvelope = env
        labCompGain = compG
        labAmount = amt
        reductionDb = (mostReduction + 20f * log10(max(deepest, 1e-6f))) * amt
    }

    private fun targetGain(): Float = mediaId?.let { runCatching { gainFor(it) }.getOrNull() } ?: 1f

    private fun coefficient(seconds: Double, rate: Int): Float =
        if (rate <= 0) 1f else (1.0 - exp(-1.0 / (seconds * rate))).toFloat()

    companion object {
        /** Just under full scale, so float and 16-bit outputs round the same way. */
        private const val LIMIT = 0.985f

        /** Never let a trim request take more than 6 dB off a track. */
        private const val MIN_TRIM = 0.5f

        /** Time constant for gain and trim changes: long enough not to zipper. */
        private const val GLIDE_SECONDS = 0.04

        /** How quickly the limiter lets go after a peak. */
        private const val RELEASE_SECONDS = 0.08

        private const val SETTLED = 1e-4f

        /** Little enough reduction left (about 0.25 dB) to drop it outright when parking. */
        private const val PARK_REDUCTION = 0.97f
    }
}
