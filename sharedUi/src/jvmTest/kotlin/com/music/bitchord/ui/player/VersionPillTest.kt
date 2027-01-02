// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VersionPillTest {
    @Test
    fun pendingTargetOverridesSelectedOption() {
        assertEquals(
            VersionPillOptionState.Pending,
            versionPillOptionState(optionIsVideo = true, selectedIsVideo = false, pending = true, pendingIsVideo = true),
        )
        assertEquals(
            VersionPillOptionState.Selected,
            versionPillOptionState(optionIsVideo = false, selectedIsVideo = false, pending = true, pendingIsVideo = true),
        )
        assertEquals(
            VersionPillOptionState.Unselected,
            versionPillOptionState(optionIsVideo = true, selectedIsVideo = false, pending = false, pendingIsVideo = null),
        )
    }

    @Test
    fun visibilityAndAutoHideRulesMatchSpec() {
        assertTrue(versionPillVisible(videoMode = false, controlsShown = false, pending = true))
        assertFalse(versionPillVisible(videoMode = true, controlsShown = false, pending = false))
        assertTrue(versionPillTapShown(controlsShown = true, pending = true, panelOpen = false))
        assertFalse(versionPillAutoHides(videoMode = false, controlsShown = true, pending = true, panelOpen = false))
        assertTrue(versionPillAutoHides(videoMode = false, controlsShown = true, pending = false, panelOpen = false))
    }
}
