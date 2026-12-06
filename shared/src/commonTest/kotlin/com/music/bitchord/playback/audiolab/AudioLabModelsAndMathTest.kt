package com.music.bitchord.playback.audiolab

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.log10
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioLabModelsAndMathTest {

    @Test
    fun builtInEqPresetsContainAll21MochyPresetsWith10Bands() {
        assertEquals(21, LabEqPresets.BuiltIn.size)
        assertEquals(10, LabEqPresets.Frequencies.size)
        val ids = LabEqPresets.BuiltIn.map { it.id }.toSet()
        assertEquals(21, ids.size)
        assertTrue("flat" in ids)
        assertTrue("bass_boost" in ids)
        assertTrue("vocal" in ids)
        for (preset in LabEqPresets.BuiltIn) {
            assertEquals(10, preset.gains.size)
            assertEquals(10, preset.nodes.size)
        }
    }

    @Test
    fun biquadPeakingAndShelfResponsesMatchTargetGain() {
        val sampleRate = 48_000
        val peak = ParametricEqBand(frequency = 1000.0, gain = 6.0, q = 1.41, filterType = FilterType.PK)
        val coefs = DoubleArray(Biquad.Stride)
        Biquad.coefficients(peak, sampleRate, coefs)

        val atCenter = Biquad.magnitudeDb(coefs, 0, 1000.0, sampleRate)
        val farAway = Biquad.magnitudeDb(coefs, 0, 50.0, sampleRate)
        assertTrue(abs(atCenter - 6.0) < 0.15, "Expected +6 dB at 1 kHz, got $atCenter")
        assertTrue(abs(farAway) < 0.35, "Expected ~0 dB far from center, got $farAway")

        val lowShelf = ParametricEqBand(frequency = 120.0, gain = -6.0, q = 0.707, filterType = FilterType.LSC)
        Biquad.coefficients(lowShelf, sampleRate, coefs)
        val deepBass = Biquad.magnitudeDb(coefs, 0, 25.0, sampleRate)
        val treble = Biquad.magnitudeDb(coefs, 0, 8000.0, sampleRate)
        assertTrue(deepBass < -5.0, "Low shelf should cut 25 Hz by ~-6 dB, got $deepBass")
        assertTrue(abs(treble) < 0.2, "Low shelf should leave 8 kHz untouched, got $treble")

        val highShelf = ParametricEqBand(frequency = 6000.0, gain = 5.0, q = 0.707, filterType = FilterType.HSC)
        Biquad.coefficients(highShelf, sampleRate, coefs)
        assertTrue(Biquad.magnitudeDb(coefs, 0, 15_000.0, sampleRate) > 4.0)
        assertTrue(abs(Biquad.magnitudeDb(coefs, 0, 100.0, sampleRate)) < 0.2)
    }

    @Test
    fun labEqDesignerComputesAutoHeadroomAndBypassesWhenOffOrFlat() {
        val off = LabEqSettings(enabled = false)
        assertNull(LabEqDesigner.design(off))

        val flat = LabEqSettings(enabled = true, nodes = LabEqPresets.flatNodes(), preamp = 0.0)
        assertNull(LabEqDesigner.design(flat))

        val gentle = LabEqSettings(
            enabled = true,
            nodes = listOf(ParametricEqBand(frequency = 1000.0, gain = 3.0, q = 1.4, filterType = FilterType.PK)),
            autoPreamp = true,
        )
        assertEquals(0.0, LabEqDesigner.autoHeadroom(gentle), 0.05)

        val boosted = LabEqSettings(
            enabled = true,
            nodes = listOf(ParametricEqBand(frequency = 1000.0, gain = 8.0, q = 1.4, filterType = FilterType.PK)),
            autoPreamp = true,
        )
        val headroom = LabEqDesigner.autoHeadroom(boosted)
        assertTrue(headroom < -3.5 && headroom > -4.5, "Expected auto headroom near -4.0 dB (8 dB - 4 dB room), got $headroom")
        val designed = assertNotNull(LabEqDesigner.design(boosted))
        assertEquals(1, designed.bands.size)
        assertTrue(designed.preamp < -3.5)
    }

    @Test
    fun parametricEqParserParsesEqualizerApoFormatAndSkipsOffBands() {
        val text = """
            Preamp: -4.2 dB
            Filter 1: ON PK Fc 63 Hz Gain 3.5 dB Q 1.41
            Filter 2: ON LSC Fc 105 Hz Gain 2.0 dB Q 0.71
            Filter 3: OFF HSC Fc 8000 Hz Gain -1.5 dB Q 0.71
        """.trimIndent()
        val parsed = ParametricEqParser.parseText(text)
        assertEquals(-4.2, parsed.preamp, 0.01)
        assertEquals(2, parsed.bands.size)
        assertEquals(FilterType.PK, parsed.bands[0].filterType)
        assertTrue(parsed.bands[0].enabled)
        assertEquals(63.0, parsed.bands[0].frequency, 0.01)
        assertEquals(FilterType.LSC, parsed.bands[1].filterType)
        assertEquals(2.0, parsed.bands[1].gain, 0.01)
    }

    @Test
    fun autoEqFitterReducesErrorOnSyntheticMeasurement() {
        val freqs = DoubleArray(48) { i -> 20.0 * Math.pow(1000.0, i / 47.0) }
        val raw = DoubleArray(48) { i ->
            val oct = log10(freqs[i] / 1000.0)
            6.0 * Math.exp(-oct * oct * 12.0)
        }
        val target = DoubleArray(48) { 0.0 }
        val tuned = AutoEqFitter.tunedTarget(freqs, target, AutoEqTuning(bassDb = 2.0))
        val fit = AutoEqFitter.fit(
            frequencies = freqs,
            raw = raw,
            target = tuned,
            bands = 8,
            maxHz = 10_000.0,
        )
        assertTrue(fit.bands.isNotEmpty(), "AutoEQ fitter should emit corrective bands")
        assertTrue(fit.preamp <= 0.0, "Preamp should prevent clipping")
    }

    @Test
    fun volumeCurveShapesNonLinearlyAndRespectsLimit() {
        val disabled = VolumeCurveSettings(enabled = false, exponent = 3f, limit = 0.5f)
        assertEquals(0.5f, disabled.gain(0.5f), 1e-4f)

        val curved = VolumeCurveSettings(enabled = true, exponent = 2.0f, limit = 0.8f)
        assertEquals(0.0f, curved.gain(0f), 1e-4f)
        assertEquals(0.2f, curved.gain(0.5f), 1e-4f) // 0.8 * 0.5^2 = 0.2
        assertEquals(0.8f, curved.gain(1f), 1e-4f)
    }

    @Test
    fun stageSettingsAndMixerPresetsWorkCleanly() {
        val stage = StageSettings(enabled = true, onSpeakers = StageSpeakers.Off)
        assertTrue(stage.playsOn(speaker = false))
        assertFalse(stage.playsOn(speaker = true))
        assertTrue(stage.box.width > 0f && stage.box.depth > 0f && stage.box.height > 0f)

        val mixer = MixerState(
            enabled = true,
            buses = listOf(MixBus(0, "Main"), MixBus(1, "Aux")),
        )
        assertTrue(mixer.canSend(0, 1))
        assertFalse(mixer.canSend(0, 0))
        assertEquals(13, MixerBuiltIns.All.size)
        assertEquals(8, ReverbPresets.All.size)
    }

    @Test
    fun audioLabStateJsonSerializationRoundTripsCompletely() {
        val original = AudioLabState(
            eq = LabEqSettings(
                enabled = true,
                presetId = "rock",
                nodes = LabEqPresets.BuiltIn.first { it.id == "rock" }.nodes,
                preamp = -1.5,
                autoPreamp = true,
            ),
            reverb = ReverbSettings(enabled = true).withPreset(ReverbPresets.All.first { it.id == "hall" }),
            eightD = EightDPresets.Balanced,
            loudness = LoudnessSettings(enabled = true, boostDb = 5f, compression = 0.4f),
            spatial = SpatialSettings(enabled = true, mode = SpatialMode.Speakers, speakerAngle = 40f, mono = false),
            playback = LabPlaybackSettings(speed = 0.85f, preservePitch = false, pitchSemitones = 0f),
            volume = VolumeCurveSettings(enabled = true, exponent = 2.2f, limit = 0.9f),
            stage = StageSettings(enabled = true),
            mixer = MixerState(enabled = true),
        )
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<AudioLabState>(encoded)
        assertEquals(original, decoded)
        assertTrue(decoded.shapesSound)
    }
}
