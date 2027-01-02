// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.recognition

import android.content.Context
import android.content.Intent
import com.music.bitchord.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Relay for external requests (Quick Settings tile, home-screen widget, app shortcut)
 * that open Listen & Identify and automatically begin listening.
 */
object IdentifyDeepLink {

    const val EXTRA_IDENTIFY_SONG = "openchord.identifySong"
    const val ACTION_IDENTIFY_SONG = "com.music.openchord.action.IDENTIFY_SONG"

    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    internal fun matchesRequest(action: String?, hasExtra: Boolean): Boolean =
        action == ACTION_IDENTIFY_SONG || hasExtra

    internal fun triggerForTest() {
        _pending.value = true
    }

    /** Checks [intent] for an identify-song request, clears the one-shot extra, and queues it. */
    fun consume(intent: Intent?): Boolean {
        if (intent == null) return false
        val matchesAction = intent.action == ACTION_IDENTIFY_SONG
        val matchesExtra = intent.getBooleanExtra(EXTRA_IDENTIFY_SONG, false)
        if (!matchesRequest(intent.action, matchesExtra)) return false
        intent.removeExtra(EXTRA_IDENTIFY_SONG)
        if (matchesAction) intent.action = null
        _pending.value = true
        return true
    }

    /** Clears the pending flag once the UI has navigated to Recognition. */
    fun handled() {
        _pending.value = false
    }

    /** Builds a singleTask launch intent targeting [MainActivity] for Listen & Identify. */
    fun launchIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_IDENTIFY_SONG
            putExtra(EXTRA_IDENTIFY_SONG, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
}
