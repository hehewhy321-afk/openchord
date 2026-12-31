package com.music.bitchord.playback.audiolab

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveAudioSpectrumTest {

    @BeforeTest
    fun setUp() {
        AudioTap.resetForTest()
    }

    @AfterTest
    fun tearDown() {
        AudioTap.resetForTest()
    }

    private fun writeStereoSine(freqHz: Double, leftAmp: Float, rightAmp: Float, sampleRate: Int = 44_100, frames: Int = 4096) {
        val samples = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = sin(2.0 * PI * freqHz * i / sampleRate).toFloat()
            samples[i * 2] = s * leftAmp
            samples[i * 2 + 1] = s * rightAmp
        }
        AudioTap.writeFloat(writer = 42, samples = samples, frames = frames, channels = 2, rate = sampleRate)
    }

    @Test
    fun detectsBassEnergyOverTrebleOn100HzSine() {
        val analyzer = LiveAudioSpectrumAnalyzer(bandCount = 28, useZeroLagRead = true)
        writeStereoSine(freqHz = 100.0, leftAmp = 0.7f, rightAmp = 0.7f)
        val frame = analyzer.update(isPlaying = true)

        assertTrue(frame.isActive)
        assertTrue(frame.bass > frame.treble, "expected bass (${frame.bass}) > treble (${frame.treble})")
        assertTrue(frame.overallEnergy > 0.2f)
    }

    @Test
    fun detectsTrebleEnergyOverBassOn8kHzSine() {
        val analyzer = LiveAudioSpectrumAnalyzer(bandCount = 28, useZeroLagRead = true)
        writeStereoSine(freqHz = 8_000.0, leftAmp = 0.6f, rightAmp = 0.6f)
        val frame = analyzer.update(isPlaying = true)

        assertTrue(frame.isActive)
        assertTrue(frame.treble > frame.bass, "expected treble (${frame.treble}) > bass (${frame.bass})")
    }

    @Test
    fun tracksStereoLeftVsRightVuMeters() {
        val analyzer = LiveAudioSpectrumAnalyzer(bandCount = 28, useZeroLagRead = true)
        writeStereoSine(freqHz = 1_000.0, leftAmp = 0.8f, rightAmp = 0.0f)
        val frame = analyzer.update(isPlaying = true)

        assertTrue(frame.leftVu > 0.5f, "expected leftVu > 0.5, got ${frame.leftVu}")
        assertEquals(0f, frame.rightVu, 0.01f)
        assertTrue(frame.leftPeakVu > frame.rightPeakVu)
    }

    @Test
    fun decaysSmoothlyToZeroWhenPaused() {
        val analyzer = LiveAudioSpectrumAnalyzer(bandCount = 28, useZeroLagRead = true)
        writeStereoSine(freqHz = 440.0, leftAmp = 0.7f, rightAmp = 0.7f)
        val active = analyzer.update(isPlaying = true)
        assertTrue(active.overallEnergy > 0.1f)

        var last = active
        repeat(40) {
            last = analyzer.update(isPlaying = false)
        }
        assertFalse(last.isActive)
        assertEquals(0f, last.overallEnergy, 0.001f)
        assertEquals(0f, last.leftVu, 0.001f)
        assertEquals(0f, last.rightVu, 0.001f)
    }

    @Test
    fun desktopExternalLevelsDriveSpectrumAndMeters() {
        val analyzer = LiveAudioSpectrumAnalyzer(bandCount = 28, useZeroLagRead = true)
        AudioTap.pushExternalLevels(
            leftRms = 0.72f,
            rightRms = 0.35f,
            leftPeak = 0.90f,
            rightPeak = 0.52f,
            zcr = 0.25f,
            crestDb = 12f,
        )
        val frame = analyzer.update(isPlaying = true)
        assertTrue(frame.isActive)
        assertTrue(frame.overallEnergy > 0.15f)
        assertTrue(frame.leftVu > frame.rightVu)
        assertTrue(frame.bands.any { it > 0.2f })
    }
}
