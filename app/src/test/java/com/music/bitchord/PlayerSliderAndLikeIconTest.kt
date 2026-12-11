package com.music.bitchord

import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.icons.OpenChordLikeFilled
import com.music.bitchord.ui.icons.OpenChordLikeOutlined
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSliderAndLikeIconTest {

    @After
    fun resetSliderStyle() {
        AppSettings.setPlayerSliderStyle(PlayerSliderStyle.CLASSIC)
    }

    @Test
    fun `AppSettings updates and exposes all PlayerSliderStyle presets`() {
        for (style in PlayerSliderStyle.entries) {
            AppSettings.setPlayerSliderStyle(style)
            assertEquals(style, AppSettings.playerSliderStyle.value)
        }
        assertEquals(8, PlayerSliderStyle.entries.size)
        assertEquals(PlayerSliderStyle.CLASSIC, PlayerSliderStyle.fromWireName("invalid_style"))
    }

    @Test
    fun `OpenChord Like vector icons remain distinct and non-empty on Android`() {
        assertNotEquals(OpenChordLikeFilled, OpenChordLikeOutlined)
        assertEquals("openchord_like_filled", OpenChordLikeFilled.name)
        assertEquals("openchord_like_outlined", OpenChordLikeOutlined.name)
        assertTrue(OpenChordLikeFilled.root.size >= 1)
        assertTrue(OpenChordLikeOutlined.root.size >= 2)
    }
}
