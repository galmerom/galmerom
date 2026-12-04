package com.galmerom.voicenotebook.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.record.RecordingService

/** Color and timer visibility for one widget rebuild. Idle is never red. */
object WidgetFace {
    const val IDLE_COLOR = 0xFF0B1F4B.toInt()
    const val RECORDING_COLOR = 0xFFC62828.toInt()

    fun color(active: Boolean): Int = if (active) RECORDING_COLOR else IDLE_COLOR

    fun showTimer(active: Boolean): Boolean = active
}

/**
 * The launcher keeps the last RemoteViews until a full update arrives.
 * Every onUpdate and every service publish rebuilds them from the saved state.
 */
object RecordWidgets {
    private const val PREFS = "voice_notebook_widget"
    private const val ACTIVE = "active"
    private const val STARTED = "started"

    fun save(context: Context, active: Boolean, startedAt: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(ACTIVE, active)
            .putLong(STARTED, if (active) startedAt else 0L)
            .commit()
    }

    fun read(context: Context): Pair<Boolean, Long> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(ACTIVE, false) && RecordingService.active
        return active to prefs.getLong(STARTED, 0L)
    }

    fun views(context: Context): RemoteViews {
        val (active, startedAt) = read(context)
        val views = RemoteViews(context.packageName, R.layout.widget_recording)
        views.setInt(R.id.widget_root, "setBackgroundColor", WidgetFace.color(active))
        val open = Intent(context, RecordTrampolineActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
        }
        val pending = PendingIntent.getActivity(
            context,
            17,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_root, pending)
        if (WidgetFace.showTimer(active) && startedAt > 0L) {
            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
            views.setChronometer(R.id.widget_timer, SystemClock.elapsedRealtime() - elapsed, null, true)
            views.setViewVisibility(R.id.widget_timer, View.VISIBLE)
            views.setViewVisibility(R.id.widget_label, View.GONE)
        } else {
            views.setChronometer(R.id.widget_timer, SystemClock.elapsedRealtime(), null, false)
            views.setViewVisibility(R.id.widget_timer, View.GONE)
            views.setViewVisibility(R.id.widget_label, View.VISIBLE)
            views.setTextViewText(R.id.widget_label, context.getString(R.string.widget_idle))
        }
        return views
    }

    /** Full replace for every id. Not a partial update. */
    fun push(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, RecordWidgetReceiver::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return
        manager.updateAppWidget(ids, views(context))
    }
}

class RecordWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (!RecordingService.active) {
            RecordWidgets.save(context, active = false, startedAt = 0L)
        }
        val fresh = RecordWidgets.views(context)
        appWidgetManager.updateAppWidget(appWidgetIds, fresh)
    }
}
