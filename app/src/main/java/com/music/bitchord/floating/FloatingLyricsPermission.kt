// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.floating

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.core.net.toUri
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings

/**
 * Overlay permission helpers for Android's `SYSTEM_ALERT_WINDOW` gate.
 */
object FloatingLyricsPermission {
    @Volatile
    var awaitingPermissionGrant: Boolean = false
        private set

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun requestOverlayPermission(context: Context, pendingEnable: Boolean = true): Boolean {
        awaitingPermissionGrant = pendingEnable
        Toast.makeText(context, R.string.floating_lyrics_permission, Toast.LENGTH_LONG).show()
        val overlayIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            "package:${context.packageName}".toUri(),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return runCatching { context.startActivity(overlayIntent) }.recoverCatching {
            val detailsIntent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:${context.packageName}".toUri(),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(detailsIntent)
        }.isSuccess
    }

    /**
     * Completes a pending enable if the user just returned from system settings after granting
     * `SYSTEM_ALERT_WINDOW`.
     */
    fun onHostResumed(context: Context) {
        if (!awaitingPermissionGrant) return
        awaitingPermissionGrant = false
        if (canDrawOverlays(context)) {
            AppSettings.setFloatingLyricsEnabled(true)
        }
    }

    /**
     * Toggles floating lyrics safely: turns off directly, or turns on if overlay permission is
     * already granted; otherwise opens the system overlay permission screen.
     */
    fun setEnabledWithPermissionCheck(context: Context, enable: Boolean) {
        if (!enable) {
            awaitingPermissionGrant = false
            AppSettings.setFloatingLyricsEnabled(false)
            return
        }
        if (canDrawOverlays(context)) {
            awaitingPermissionGrant = false
            AppSettings.setFloatingLyricsEnabled(true)
        } else {
            requestOverlayPermission(context, pendingEnable = true)
        }
    }
}
