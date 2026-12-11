package com.music.bitchord.ui.player

import androidx.compose.ui.unit.dp
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.OpenChordLikeFilled
import com.music.bitchord.ui.icons.OpenChordLikeOutlined
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PlayerSliderAndLikeIconsTest {

    @Test
    fun `wave amplitude flattens to zero when paused, reduced motion, or disabled`() {
        assertEquals(1f, sliderWaveAmplitudeFactor(isPlaying = true, reduceMotion = false, enabled = true), 0.0001f)
        assertEquals(0f, sliderWaveAmplitudeFactor(isPlaying = false, reduceMotion = false, enabled = true), 0.0001f)
        assertEquals(0f, sliderWaveAmplitudeFactor(isPlaying = true, reduceMotion = true, enabled = true), 0.0001f)
        assertEquals(0f, sliderWaveAmplitudeFactor(isPlaying = true, reduceMotion = false, enabled = false), 0.0001f)
    }

    @Test
    fun `sine wave displacement is bounded by amplitude and zero when flattened`() {
        val amp = 5.5f
        for (i in 0..20) {
            val x = i / 20f
            val yPlaying = sliderWaveY(xFraction = x, phaseRad = 1.25f, amplitudePx = amp)
            assertTrue("Wave point $yPlaying exceeded amplitude $amp", abs(yPlaying) <= amp + 0.001f)
            val yPaused = sliderWaveY(xFraction = x, phaseRad = 1.25f, amplitudePx = 0f)
            assertEquals(0f, yPaused, 0.0001f)
        }
    }

    @Test
    fun `equalizer bar levels stay normalized across playing and paused states`() {
        for (playing in listOf(true, false)) {
            for (i in 0 until 24) {
                val level = sliderEqualizerBarLevel(
                    index = i,
                    count = 24,
                    phaseRad = 2.1f,
                    progressFraction = 0.45f,
                    isPlaying = playing,
                )
                assertTrue("Expected bar $i level in [0.15, 1.0], got $level", level in 0.15f..1.0f)
            }
        }
    }

    @Test
    fun `segmented active index and stepped VU counts clamp properly`() {
        assertEquals(0, sliderSegmentedActiveIndex(-0.5f, 16))
        assertEquals(15, sliderSegmentedActiveIndex(1.5f, 16))
        assertEquals(0, sliderVuLitCount(0f, 20))
        assertEquals(20, sliderVuLitCount(1f, 20))
        assertTrue(sliderVuLitCount(0.5f, 20) in 9..11)
        assertEquals(8, PlayerSliderStyle.entries.size)
    }

    @Test
    fun `openchord like icons have balanced 24dp geometry and BitChordIcons parity`() {
        assertEquals(24.dp, OpenChordLikeOutlined.defaultWidth)
        assertEquals(24.dp, OpenChordLikeOutlined.defaultHeight)
        assertEquals(24f, OpenChordLikeOutlined.viewportWidth, 0.001f)
        assertEquals(24f, OpenChordLikeOutlined.viewportHeight, 0.001f)

        assertEquals(24.dp, OpenChordLikeFilled.defaultWidth)
        assertEquals(24.dp, OpenChordLikeFilled.defaultHeight)
        assertEquals(24f, OpenChordLikeFilled.viewportWidth, 0.001f)
        assertEquals(24f, OpenChordLikeFilled.viewportHeight, 0.001f)

        assertNotEquals(OpenChordLikeOutlined.name, OpenChordLikeFilled.name)
        assertTrue(OpenChordLikeOutlined.root.size >= 2)
        assertTrue(OpenChordLikeFilled.root.size >= 1)
        assertSame(OpenChordLikeOutlined, BitChordIcons.Heart)
        assertSame(OpenChordLikeFilled, BitChordIcons.HeartFilled)
    }
}
