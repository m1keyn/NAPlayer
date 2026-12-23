package com.noagenda.archive.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.noagenda.archive.playback.NoAgendaPlaybackService

class NoAgendaWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_PLAY_PAUSE = "com.noagenda.archive.widget.ACTION_PLAY_PAUSE"
        const val ACTION_SKIP_BACK = "com.noagenda.archive.widget.ACTION_SKIP_BACK"
        const val ACTION_SKIP_FORWARD = "com.noagenda.archive.widget.ACTION_SKIP_FORWARD"
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        NoAgendaWidgetUpdater.refreshFromStorage(context, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        NoAgendaWidgetUpdater.refreshFromStorage(context, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val serviceAction = when (intent.action) {
            ACTION_PLAY_PAUSE -> NoAgendaPlaybackService.ACTION_WIDGET_PLAY_PAUSE
            ACTION_SKIP_BACK -> NoAgendaPlaybackService.ACTION_WIDGET_SKIP_BACK
            ACTION_SKIP_FORWARD -> NoAgendaPlaybackService.ACTION_WIDGET_SKIP_FORWARD
            else -> null
        }
        if (serviceAction != null) {
            val serviceIntent = Intent(context, NoAgendaPlaybackService::class.java).apply {
                action = serviceAction
            }
            runCatching {
                ContextCompat.startForegroundService(context, serviceIntent)
            }.onFailure {
                context.startService(serviceIntent)
            }
        }
    }
}
