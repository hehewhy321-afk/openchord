// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.recognition

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdentifyDeepLinkTest {

    @Test
    fun matchesRequestHandlesActionAndExtra() {
        assertTrue(IdentifyDeepLink.matchesRequest(IdentifyDeepLink.ACTION_IDENTIFY_SONG, hasExtra = false))
        assertTrue(IdentifyDeepLink.matchesRequest(null, hasExtra = true))
        assertTrue(IdentifyDeepLink.matchesRequest("android.intent.action.MAIN", hasExtra = true))
        assertFalse(IdentifyDeepLink.matchesRequest("android.intent.action.MAIN", hasExtra = false))
        assertFalse(IdentifyDeepLink.matchesRequest(null, hasExtra = false))
    }

    @Test
    fun consumeNullAndHandledResetPending() {
        IdentifyDeepLink.handled()
        assertFalse(IdentifyDeepLink.pending.value)
        assertFalse(IdentifyDeepLink.consume(null))
        IdentifyDeepLink.triggerForTest()
        assertTrue(IdentifyDeepLink.pending.value)
        IdentifyDeepLink.handled()
        assertFalse(IdentifyDeepLink.pending.value)
    }
}
