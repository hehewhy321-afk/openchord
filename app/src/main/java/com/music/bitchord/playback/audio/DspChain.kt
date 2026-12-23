package com.music.bitchord.playback.audio

import android.util.Log
import com.music.bitchord.BuildConfig
import com.music.bitchord.playback.EqualizerProcessor
import com.music.bitchord.playback.KaraokeProcessor
import com.music.bitchord.playback.LoudnessProcessor
import com.music.bitchord.playback.SpatialAudioProcessor
import com.music.bitchord.playback.TransitionFilterProcessor
import com.music.bitchord.playback.audiolab.AudioTap
import com.music.bitchord.playback.audiolab.EightDFloatProcessor
import com.music.bitchord.playback.audiolab.MixerFloatProcessor
import com.music.bitchord.playback.audiolab.ReverbFloatProcessor
import com.music.bitchord.playback.audiolab.StageFloatProcessor
import com.music.bitchord.playback.audiolab.VolumeCurveFloatProcessor

/**
 * Composite DSP chain executing BitChord's custom audio processors in their canonical sequence:
 *
 * AudioBlock(Float32) -> SpatialAudioProcessor -> EqualizerProcessor
 *   -> TransitionFilterProcessor -> LoudnessProcessor -> AudioBlock(Float32)
 *
 * Operates purely on in-place Float32 audio blocks without intermediate fixed-point quantization,
 * preserving full dynamic range and headroom.
 *
 * Loudness normalization is the last stage, and per sink on purpose: each
 * player levels the track *it* is playing, so the two sides of a crossfade are
 * each levelled for their own song — see [LoudnessProcessor]. Last because its
 * limiter has to see the signal every other stage has finished shaping.
 * That limiter is also the equaliser's: [EqualizerProcessor] only takes back
 * half of a boost, and while it is shaping the signal the limiter stays on.
 *
 * ## Staying out of the way
 *
 * Every stage here self-bypasses when its own setting is off, returning before
 * it reads a single sample rather than multiplying through by unity. With all
 * three idle the block leaves this class byte-identical to how it arrived,
 * which is what lets [PcmBoundary]'s power-of-two scaling round-trip 16- and
 * 24-bit integers unchanged — see `PrecisionAudioSink.publishOutputExactness`.
 */
class DspChain(
    val spatial: SpatialAudioProcessor = SpatialAudioProcessor(),
    val equalizer: EqualizerProcessor = EqualizerProcessor(),
    val transition: TransitionFilterProcessor = TransitionFilterProcessor(),
    val loudness: LoudnessProcessor = LoudnessProcessor(),
    val mixer: MixerFloatProcessor = MixerFloatProcessor(),
    val stage: StageFloatProcessor = StageFloatProcessor(),
    val reverb: ReverbFloatProcessor = ReverbFloatProcessor(),
    val eightD: EightDFloatProcessor = EightDFloatProcessor(),
    val volumeCurve: VolumeCurveFloatProcessor = VolumeCurveFloatProcessor(),
    /** First: the vocal mask was computed from the track as decoded, before any shaping. */
    val karaoke: KaraokeProcessor = KaraokeProcessor(),
) : FloatAudioProcessor {

    private var currentSampleRate: Int = 0
    private var processCounter: Long = 0L

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.currentSampleRate = sampleRate
        karaoke.configure(sampleRate, channelCount)
        spatial.configure(sampleRate, channelCount)
        equalizer.configure(sampleRate, channelCount)
        mixer.configure(sampleRate, channelCount)
        stage.configure(sampleRate, channelCount)
        reverb.configure(sampleRate, channelCount)
        eightD.configure(sampleRate, channelCount)
        transition.configure(sampleRate, channelCount)
        loudness.configure(sampleRate, channelCount)
        volumeCurve.configure(sampleRate, channelCount)
    }

    /** A new track has begun gaplessly on this sink; see [LoudnessProcessor.onStreamBoundary]. */
    fun onStreamBoundary() {
        karaoke.onStreamBoundary()
        loudness.onStreamBoundary()
    }

    override fun process(block: AudioBlock) {
        if (block.frameCount == 0) return

        if (BuildConfig.DEBUG) {
            processCounter++
            if (processCounter == 1L || processCounter % 500L == 0L) {
                try {
                    val count = processCounter
                    val frames = block.frameCount
                    val sr = currentSampleRate
                    val spatialOn = spatial.enabled
                    val eqOn = equalizer.isEnabled
                    val transitionOn = transition.isFiltering
                    Log.d(
                        TAG,
                        "process() #$count frames=$frames sr=$sr " +
                            "spatial=$spatialOn eq=$eqOn transition=$transitionOn",
                    )
                } catch (_: Throwable) {
                }
            }
        }

        karaoke.process(block)
        spatial.process(block)
        equalizer.process(block)
        mixer.process(block)
        stage.process(block)
        reverb.process(block)
        eightD.process(block)
        transition.process(block)
        // The equaliser leaves its overs in place for the stages after it to
        // see; the loudness stage's limiter is what catches whatever survives.
        // Spatial width, Audio Lab FX, transition filtering and echo can all push
        // the mix past full scale; keep the end-of-chain limiter engaged for them too.
        loudness.holdLimiter = dspNeedsLimiter(
            equalizerShaping = equalizer.isShaping,
            spatialEnabled = spatial.isShaping,
            transitionFiltering = transition.isFiltering,
            echoEngaged = transition.isEchoing,
            extraShaping = mixer.isShaping || stage.isShaping || reverb.isShaping || eightD.isShaping,
        )

        loudness.process(block)
        volumeCurve.process(block)

        if (AudioTap.wanted && currentSampleRate > 0) {
            AudioTap.writeFloat(
                writer = System.identityHashCode(this),
                samples = block.samples,
                frames = block.frameCount,
                channels = block.channelCount,
                rate = currentSampleRate,
            )
        }
    }

    @Suppress("DEPRECATION")
    override fun flush() {
        karaoke.flush()
        spatial.flush()
        equalizer.flush()
        mixer.flush()
        stage.flush()
        reverb.flush()
        eightD.flush()
        transition.flush()
        loudness.flush()
        volumeCurve.flush()
    }

    override fun reset() {
        processCounter = 0L
        karaoke.reset()
        spatial.reset()
        equalizer.reset()
        mixer.reset()
        stage.reset()
        reverb.reset()
        eightD.reset()
        transition.reset()
        loudness.reset()
        volumeCurve.reset()
    }

    companion object {
        private const val TAG = "DspChain"
    }
}

/** Whether any stage can lift the mix past full scale and needs the limiter. */
internal fun dspNeedsLimiter(
    equalizerShaping: Boolean,
    spatialEnabled: Boolean,
    transitionFiltering: Boolean,
    echoEngaged: Boolean,
    extraShaping: Boolean = false,
): Boolean = equalizerShaping || spatialEnabled || transitionFiltering || echoEngaged || extraShaping
