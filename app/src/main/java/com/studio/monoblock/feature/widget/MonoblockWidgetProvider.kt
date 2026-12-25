package com.studio.monoblock.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.studio.monoblock.MainActivity
import com.studio.monoblock.R
import com.studio.monoblock.core.data.MonoblockDatabase
import com.studio.monoblock.core.engine.GameMode

class MonoblockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val db = MonoblockDatabase(context)
        val summary = db.getWidgetSummary()
        db.close()

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_monoblock)

            val dailyText = if (summary.dailyCompletedToday && summary.dailyBestMs != null) {
                "Diario completado · ${formatMs(summary.dailyBestMs)}"
            } else {
                "Reto diario pendiente · 3.000 pts"
            }
            views.setTextViewText(R.id.widget_title, "MONOBLOCK")
            views.setTextViewText(R.id.widget_rank, "#${summary.estimatedClassicRank} Global")
            views.setTextViewText(R.id.widget_best, "Mejor: ${summary.classicBest} · Top ${summary.globalTopClassic}")
            views.setTextViewText(R.id.widget_daily_status, dailyText)

            val dailyIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_START_MODE, GameMode.DAILY.id)
            }
            val classicIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_START_MODE, GameMode.CLASSIC.id)
            }

            val dailyPi = PendingIntent.getActivity(
                context,
                101,
                dailyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val classicPi = PendingIntent.getActivity(
                context,
                102,
                classicIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_daily, dailyPi)
            views.setOnClickPendingIntent(R.id.widget_btn_classic, classicPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    private fun formatMs(ms: Long): String {
        val totalSec = ms / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        return "%d:%02d".format(min, sec)
    }

    companion object {
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, MonoblockWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, MonoblockWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
