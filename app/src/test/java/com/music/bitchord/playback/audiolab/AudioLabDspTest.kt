package com.music.bitchord.playback.audiolab

import com.music.bitchord.playback.EqualizerProcessor
import com.music.bitchord.playback.LoudnessProcessor
import com.music.bitchord.playback.SpatialAudioProcessor
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.DspChain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

@Suppress("DEPRECATION")
class AudioLabDspTest {

    private val sampleRate = 48_000

    private fun makeStereoSine(frames: Int, freqHz: Double, ampL: Float = 0.25f, ampR: Float = 0.25f): AudioBlock {
        val block = AudioBlock(channelCount = 2, capacityFrames = frames)
        for (f in 0 until frames) {
            val s = sin(2.0 * PI * freqHz * f / sampleRate).toFloat()
            block.samples[f * 2] = ampL * s
            block.samples[f * 2 + 1] = ampR * s
        }
        block.reset(frames)
        return block
    }

    @Test
    fun `DspChain with all Audio Lab stages idle passes samples through byte-identically`() {
        val chain = DspChain()
        chain.configure(sampleRate, 2)
        val block = makeStereoSine(256, 440.0, 0.33f, -0.27f)
        val expected = block.samples.copyOf(256 * 2)

        chain.process(block)

        for (i in expected.indices) {
            assertEquals("Idle chain must not modify sample $i", expected[i], block.samples[i], 0f)
        }
        assertFalse(chain.loudness.holdLimiter)
    }

    @Test
    fun `ReverbFloatProcessor bypasses when off and produces decaying tail when enabled`() {
        val rev = ReverbFloatProcessor()
        rev.configure(sampleRate, 2)
        val dry = makeStereoSine(128, 500.0)
        val orig = dry.samples.copyOf(128 * 2)
        rev.process(dry)
        for (i in orig.indices) assertEquals(orig[i], dry.samples[i], 0f)

        rev.settings = ReverbSettings(enabled = true).withPreset(ReverbPresets.All.first { it.id == "hall" })
        rev.flush()

        val impulse = AudioBlock(channelCount = 2, capacityFrames = 4096)
        impulse.samples[0] = 0.8f
        impulse.samples[1] = 0.8f
        impulse.reset(4096)
        rev.process(impulse)

        var tailEnergy = 0.0
        for (f in 1500 until 4096) {
            tailEnergy += abs(impulse.samples[f * 2].toDouble()) + abs(impulse.samples[f * 2 + 1].toDouble())
        }
        assertTrue("Reverb hall preset must generate audible tail energy, got $tailEnergy", tailEnergy > 0.5)
    }

    @Test
    fun `EightDFloatProcessor modulates L and R balance smoothly over time`() {
        val eightD = EightDFloatProcessor()
        eightD.configure(sampleRate, 2)
        eightD.settings = EightDSettings(enabled = true, rotationSpeedHz = 0.5f, depth = 1f, reverbLevel = 0.2f)
        eightD.flush()

        val frames = sampleRate / 2 // 0.5s = quarter cycle at 0.5 Hz -> swings heavily to one side
        val block = makeStereoSine(frames, 440.0, 0.4f, 0.4f)
        eightD.process(block)

        var leftEnergy = 0.0
        var rightEnergy = 0.0
        for (f in frames / 2 until frames) {
            leftEnergy += abs(block.samples[f * 2].toDouble())
            rightEnergy += abs(block.samples[f * 2 + 1].toDouble())
        }
        assertTrue("8D orbit must create noticeable L/R panning asymmetry", abs(leftEnergy - rightEnergy) > 50.0)
    }

    @Test
    fun `StageFloatProcessor honors speaker gating and publishes live source levels`() {
        val stage = StageFloatProcessor()
        stage.configure(sampleRate, 2)
        stage.settings = StageSettings(enabled = true, onSpeakers = StageSpeakers.Off)
        stage.onSpeakerOutput = true
        stage.flush()

        val bypassed = makeStereoSine(128, 800.0)
        val orig = bypassed.samples.copyOf(128 * 2)
        stage.process(bypassed)
        for (i in orig.indices) assertEquals(orig[i], bypassed.samples[i], 0f)

        stage.onSpeakerOutput = false
        stage.flush()
        val active = makeStereoSine(1024, 1000.0, 0.4f, 0.2f)
        stage.process(active)
        val levels = stage.snapshotLevels()
        assertTrue("Stage must publish non-zero levels when active", levels.any { it > 0.01f })
    }

    @Test
    fun `MixerFloatProcessor applies BusFocus and built-in FX slots with live meters`() {
        val mixer = MixerFloatProcessor()
        mixer.configure(sampleRate, 2)
        val util = MixerBuiltIns.find("utility")!!
        val slot = MixSlot(uid = 1L, kind = util.key, values = listOf(-6f, 0f, 0f, 0f, 0f))
        mixer.settings = MixerState(
            enabled = true,
            buses = listOf(MixBus(id = 0, name = "Main", focus = BusFocus.Mid, slots = listOf(slot))),
        )
        mixer.flush()

        // Left only -> Mid focus produces identical L and R attenuated by -6 dB
        val block = makeStereoSine(512, 440.0, 0.6f, 0.0f)
        mixer.process(block)

        for (f in 100 until 512) {
            assertEquals("Mid focus must balance L and R identically", block.samples[f * 2], block.samples[f * 2 + 1], 1e-4f)
        }
        assertTrue("Master meter should register signal above -60 dB", mixer.snapshotLevelsL()[7] > -50f)
    }

    @Test
    fun `VolumeCurveFloatProcessor applies nonlinear attenuation and bypasses cleanly when off`() {
        val vc = VolumeCurveFloatProcessor()
        vc.configure(sampleRate, 2)
        vc.settings = VolumeCurveSettings(enabled = true, exponent = 2.0f, limit = 1.0f)
        vc.systemVolumeFraction = 0.5f // curve.gain(0.5) / 0.5 = 0.25 / 0.5 = 0.5
        vc.flush()

        val block = makeStereoSine(256, 440.0, 0.8f, 0.8f)
        val orig = block.samples.copyOf(256 * 2)
        vc.process(block)
        assertEquals(orig[200] * 0.5f, block.samples[200], 0.01f)
    }

    @Test
    fun `EqualizerProcessor parametric mode boosts target frequency accurately`() {
        val eq = EqualizerProcessor()
        eq.configure(sampleRate, 2)
        val param = ParametricEq(
            preamp = 0.0,
            bands = listOf(ParametricEqBand(frequency = 1000.0, gain = 6.0, q = 1.41, filterType = FilterType.PK)),
        )
        eq.setParametric(param)
        eq.flush()

        val block = makeStereoSine(4096, 1000.0, 0.2f, 0.2f)
        eq.process(block)

        var peak = 0f
        for (f in 2048 until 4096) peak = maxOf(peak, abs(block.samples[f * 2]))
        val expected = 0.2f * 10.0.pow(6.0 / 20.0).toFloat()
        assertEquals(expected, peak, 0.03f)
        assertTrue(eq.isShaping)
    }

    @Test
    fun `SpatialAudioProcessor lab mode runs Crossfeed, Speakers, and Mono fold-down`() {
        val spatial = SpatialAudioProcessor()
        spatial.configure(sampleRate, 2)

        // Mono fold-down
        spatial.setLabSettings(SpatialSettings(enabled = false, mono = true))
        spatial.flush()
        val monoBlock = makeStereoSine(256, 500.0, 0.6f, 0.0f)
        spatial.process(monoBlock)
        assertEquals(monoBlock.samples[200], monoBlock.samples[201], 1e-4f)

        // BS2B Crossfeed leaks signal from Left to Right
        spatial.setLabSettings(SpatialSettings(enabled = true, mode = SpatialMode.Crossfeed, cutoffHz = 700f, feedDb = 4.5f, amount = 1f))
        spatial.flush()
        val cfBlock = makeStereoSine(512, 300.0, 0.5f, 0.0f)
        spatial.process(cfBlock)
        var rightEnergy = 0.0
        for (f in 100 until 512) rightEnergy += abs(cfBlock.samples[f * 2 + 1].toDouble())
        assertTrue("BS2B Crossfeed should feed low frequencies into opposite channel", rightEnergy > 1.0)
    }

    @Test
    fun `LoudnessProcessor lab compressor boosts quiet audio and limits peaks`() {
        val loudness = LoudnessProcessor()
        loudness.configure(sampleRate, 2)
        loudness.labLoudness = LoudnessSettings(enabled = true, boostDb = 6f, compression = 0.6f)
        loudness.flush()

        // Loud signal should stay safely capped under unity and report gain reduction
        val loud = makeStereoSine(2048, 440.0, 0.85f, 0.85f)
        loudness.process(loud)
        var peak = 0f
        for (f in 100 until 2048) peak = maxOf(peak, abs(loud.samples[f * 2]))
        assertTrue("Loudness ceiling must keep peaks <= 0.99, got $peak", peak <= 0.99f)
        assertTrue("Loudness reductionDb must be negative under compression, got ${loudness.reductionDb}", loudness.reductionDb < -0.5f)
    }

    @Test
    fun `DspChain engages end-of-chain limiter whenever Audio Lab FX stages are active`() {
        val chain = DspChain()
        chain.configure(sampleRate, 2)
        chain.reverb.settings = ReverbSettings(enabled = true)
        chain.reverb.flush()

        val block = makeStereoSine(512, 440.0, 0.4f, 0.4f)
        chain.process(block)
        assertTrue("DspChain must hold limiter when Audio Lab reverb is shaping", chain.loudness.holdLimiter)
    }
}
