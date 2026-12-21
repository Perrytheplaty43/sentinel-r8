package com.sentinelr8.service

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import com.sentinelr8.MainActivity
import com.sentinelr8.R

/** 2x1 home-screen widget: status, the live alert, and a START / STOP button. */
class SentinelWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val view = QuickStatus.of(SentinelServiceController.hudState.value)
        runCatching { manager.updateAppWidget(appWidgetIds, buildViews(context, view)) }
            .onFailure { Log.w(TAG, "Widget update failed", it) }
    }

    companion object {
        private const val TAG = "SentinelWidget"

        /** Redraws every placed widget; a no-op when none is placed. Called only when the text changes. */
        fun refresh(context: Context, view: QuickStatus.View) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, SentinelWidgetProvider::class.java))
                if (ids.isEmpty()) return
                manager.updateAppWidget(ids, buildViews(context, view))
            }.onFailure { Log.w(TAG, "Widget refresh failed", it) }
        }

        private fun buildViews(context: Context, view: QuickStatus.View): RemoteViews {
            val open = PendingIntent.getActivity(
                context, 10,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val button = if (view.level == QuickStatus.Level.OFF) {
                PendingIntent.getActivity(
                    context, 11, ScanTileService.startIntent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                PendingIntent.getBroadcast(
                    context, 12,
                    Intent(context, QuickActionReceiver::class.java).setAction(QuickActionReceiver.ACTION_STOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
            val color = when (view.level) {
                QuickStatus.Level.OFF -> 0xFF9CA3AF.toInt()
                QuickStatus.Level.ARMED -> 0xFF22C55E.toInt()
                QuickStatus.Level.ALERT -> 0xFFFF2A3B.toInt()
            }
            return RemoteViews(context.packageName, R.layout.widget_quick).apply {
                setTextViewText(R.id.widget_headline, view.headline)
                setTextColor(R.id.widget_headline, color)
                setTextViewText(R.id.widget_detail, view.detail)
                setTextViewText(R.id.widget_button, view.action)
                setOnClickPendingIntent(R.id.widget_body, open)
                setOnClickPendingIntent(R.id.widget_button, button)
            }
        }
    }
}

/** Widget actions that need no screen (not exported: only Sentinel's own PendingIntents reach it). */
class QuickActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP -> SentinelServiceController.stopScanning(context.applicationContext)
        }
    }

    companion object {
        const val ACTION_STOP = "com.sentinelr8.action.WIDGET_STOP"
    }
}
