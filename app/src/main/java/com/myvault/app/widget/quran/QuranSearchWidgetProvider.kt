package com.myvault.app.widget.quran

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.myvault.app.MainActivity
import com.myvault.app.R

class QuranSearchWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { widgetId ->
            val intent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_SEARCH_QURAN
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val launchSearch = PendingIntent.getActivity(
                context,
                widgetId,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val views = RemoteViews(context.packageName, R.layout.widget_quran_search_compact)
            views.setOnClickPendingIntent(R.id.quran_search_widget_root, launchSearch)
            manager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        const val ACTION_SEARCH_QURAN = "com.myvault.app.action.SEARCH_QURAN"
    }
}
