// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.settings

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSignInBannerSettingsTest {

    @After
    fun resetFlag() {
        AppSettings.homeSignInBannerSeen.value = false
    }

    @Test
    fun `home sign in banner defaults unseen and stays hidden once marked seen`() {
        AppSettings.homeSignInBannerSeen.value = false
        assertFalse(AppSettings.homeSignInBannerSeen.value)

        AppSettings.markHomeSignInBannerSeen()
        assertTrue(AppSettings.homeSignInBannerSeen.value)
    }
}
