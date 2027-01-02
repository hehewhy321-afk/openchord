// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognitionUxPromptsTest {

    @Test
    fun promptsProgressSmoothlyWithoutRawCountdownNumbers() {
        val seen = mutableSetOf<String>()
        for (sec in 0..12) {
            val (headline, detail) = recognitionListeningPrompt(sec)
            assertTrue("Headline should not be blank at ${sec}s", headline.isNotBlank())
            assertTrue("Detail should not be blank at ${sec}s", detail.isNotBlank())
            assertFalse("Avoid raw countdown like '${sec}s' in '$headline'", headline.contains("${sec}s"))
            assertFalse("Avoid raw countdown like '${sec}s' in '$detail'", detail.contains("${sec}s"))
            seen += headline
        }
        assertTrue("Expected at least 4 distinct prompt phases, got $seen", seen.size >= 4)
    }
}
