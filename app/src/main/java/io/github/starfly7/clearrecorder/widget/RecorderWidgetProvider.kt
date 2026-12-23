package io.github.starfly7.clearrecorder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import io.github.starfly7.clearrecorder.MainActivity
import io.github.starfly7.clearrecorder.R
import io.github.starfly7.clearrecorder.service.RecorderService

/**
 * Home-screen widget with two buttons: Record and Stop.
 * Both commands go to [RecorderService], which drives the shared
 * RecorderEngine, so the widget and the app never fight over the microphone.
 */
class RecorderWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
    }

    private fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_layout)

        views.setOnClickPendingIntent(R.id.widget_title, openAppIntent(context))

        val startIntent = Intent(context, RecorderService::class.java)
            .setAction(RecorderService.ACTION_START)
        views.setOnClickPendingIntent(
            R.id.widget_record,
            serviceIntent(context, startIntent, requestCode = 10, foreground = true)
        )

        val stopIntent = Intent(context, RecorderService::class.java)
            .setAction(RecorderService.ACTION_STOP)
        views.setOnClickPendingIntent(
            R.id.widget_stop,
            serviceIntent(context, stopIntent, requestCode = 11, foreground = false)
        )
        return views
    }

    private fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun serviceIntent(
        context: Context,
        intent: Intent,
        requestCode: Int,
        foreground: Boolean
    ): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (foreground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(context, requestCode, intent, flags)
        } else {
            PendingIntent.getService(context, requestCode, intent, flags)
        }
    }
}
