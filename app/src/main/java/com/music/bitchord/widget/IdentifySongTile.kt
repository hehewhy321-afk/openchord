// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.widget

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.music.bitchord.recognition.IdentifyDeepLink

/**
 * Quick Settings panel tile that jumps straight into Listen & Identify from anywhere
 * without hunting for the OpenChord icon first.
 */
class IdentifySongTile : TileService() {

    override fun onStartListening() {
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "Listen anywhere"
        }
        tile.updateTile()
    }

    override fun onClick() {
        val intent = IdentifyDeepLink.launchIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                REQ_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        private const val REQ_CODE = 7401
    }
}
