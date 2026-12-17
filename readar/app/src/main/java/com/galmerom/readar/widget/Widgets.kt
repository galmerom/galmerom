package com.galmerom.readar.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.galmerom.readar.MainActivity
import com.galmerom.readar.R
import com.galmerom.readar.record.RecordingService

object WidgetStore {
    private const val PREFS = "readar_widget"
    private const val BOOKS = "books"
    private const val RECORDING = "recording"

    fun writeBooks(context: Context, lines: List<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(BOOKS, lines.joinToString("\n"))
            .apply()
    }

    fun readBooks(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(BOOKS, "").orEmpty()
        return raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(3).toList()
    }

    fun setRecording(context: Context, active: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(RECORDING, active)
            .commit()
    }

    fun isRecording(context: Context): Boolean {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(RECORDING, false)
        return saved && RecordingService.active
    }
}

object Widgets {
    fun push(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val compact = ComponentName(context, CompactWidgetReceiver::class.java)
        val wide = ComponentName(context, WideWidgetReceiver::class.java)
        val compactIds = manager.getAppWidgetIds(compact)
        val wideIds = manager.getAppWidgetIds(wide)
        if (compactIds.isNotEmpty()) manager.updateAppWidget(compactIds, compactViews(context))
        if (wideIds.isNotEmpty()) manager.updateAppWidget(wideIds, wideViews(context))
    }

    fun compactViews(context: Context): RemoteViews {
        val recording = WidgetStore.isRecording(context)
        val views = RemoteViews(context.packageName, R.layout.widget_compact)
        views.setImageViewResource(
            R.id.widget_icon,
            if (recording) R.drawable.widget_mic_recording else R.drawable.widget_mic,
        )
        views.setInt(R.id.widget_root, "setBackgroundColor", if (recording) 0xFFC4491D.toInt() else 0xFF182F3D.toInt())
        views.setOnClickPendingIntent(R.id.widget_root, recordIntent(context, 31))
        return views
    }

    fun wideViews(context: Context): RemoteViews {
        val recording = WidgetStore.isRecording(context)
        val views = RemoteViews(context.packageName, R.layout.widget_wide)
        views.setInt(R.id.widget_root, "setBackgroundColor", 0xFFF6F0E6.toInt())
        val books = WidgetStore.readBooks(context)
        val ids = intArrayOf(R.id.book_1, R.id.book_2, R.id.book_3)
        ids.forEachIndexed { index, id ->
            val line = books.getOrNull(index)
            if (line == null) {
                views.setViewVisibility(id, if (index == 0 && books.isEmpty()) View.VISIBLE else View.GONE)
                if (index == 0 && books.isEmpty()) {
                    views.setTextViewText(id, context.getString(R.string.widget_empty))
                }
            } else {
                views.setViewVisibility(id, View.VISIBLE)
                views.setTextViewText(id, line)
            }
        }
        views.setImageViewResource(
            R.id.widget_icon,
            if (recording) R.drawable.widget_mic_recording else R.drawable.widget_mic,
        )
        views.setOnClickPendingIntent(R.id.widget_icon, recordIntent(context, 32))
        val open = PendingIntent.getActivity(
            context,
            33,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.book_column, open)
        return views
    }

    private fun recordIntent(context: Context, request: Int): PendingIntent {
        val intent = Intent(context, RecordTrampolineActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
        }
        return PendingIntent.getActivity(
            context,
            request,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class CompactWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!RecordingService.active) WidgetStore.setRecording(context, false)
        appWidgetManager.updateAppWidget(appWidgetIds, Widgets.compactViews(context))
    }
}

class WideWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!RecordingService.active) WidgetStore.setRecording(context, false)
        appWidgetManager.updateAppWidget(appWidgetIds, Widgets.wideViews(context))
    }
}
