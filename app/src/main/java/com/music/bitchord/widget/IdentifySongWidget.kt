// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.music.bitchord.R
import com.music.bitchord.recognition.IdentifyDeepLink

/**
 * Compact home-screen widget providing one-tap access to Listen & Identify from anywhere.
 */
class IdentifySongWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pi = PendingIntent.getActivity(
            context,
            REQ_CODE,
            IdentifyDeepLink.launchIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_identify_song).apply {
                setOnClickPendingIntent(R.id.identify_widget_root, pi)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    companion object {
        private const val REQ_CODE = 7402
    }
}
