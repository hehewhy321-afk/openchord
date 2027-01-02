// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import com.music.bitchord.data.lyrics.LyricMotionStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class LyricMotionStylePickerTest {
    @Test
    fun sessionSelectAndSavePersistsPendingStyle() {
        val initial = LyricMotionStylePickerSession(
            surface = LyricMotionStylePickerSurface.PortraitPlayer,
            selected = LyricMotionStyle.KaraokeSweep,
        )
        val updated = initial.select(LyricMotionStyle.CodeEditor)
        assertEquals(LyricMotionStyle.CodeEditor, updated.pending)
        assertEquals(LyricMotionStyle.KaraokeSweep, updated.selected)

        val (saved, afterSave) = updated.save()
        assertEquals(LyricMotionStyle.CodeEditor, saved)
        assertEquals(LyricMotionStyle.CodeEditor, afterSave.selected)
        assertFalse(afterSave.open)
    }

    @Test
    fun sessionCancelRevertsToOriginalSelection() {
        val initial = LyricMotionStylePickerSession(
            surface = LyricMotionStylePickerSurface.FloatingLyrics,
            selected = LyricMotionStyle.Wave,
        )
        val cancelled = initial.select(LyricMotionStyle.Glitch).cancel()
        assertEquals(LyricMotionStyle.Wave, cancelled.pending)
        assertEquals(LyricMotionStyle.Wave, cancelled.selected)
        assertFalse(cancelled.open)
    }
}
