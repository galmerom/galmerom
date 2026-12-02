package com.galmerom.voicenotebook.remind

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.galmerom.voicenotebook.data.NotebookRepository
import com.galmerom.voicenotebook.data.db.IdeaEntity
import com.galmerom.voicenotebook.record.AppNotifications

class ReminderScheduler(
    private val context: Context,
    private val repository: NotebookRepository,
) {
    suspend fun rescheduleAll() {
        AppNotifications.ensure(context)
        repository.ideasWithReminders().forEach { schedule(it) }
    }

    fun schedule(idea: IdeaEntity) {
        val at = idea.reminderAt ?: return
        val alarm = context.getSystemService(AlarmManager::class.java)
        val pending = pending(idea.id, idea.title, idea.transcript)
        val exact = Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()
        try {
            if (exact) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        } catch (_: SecurityException) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    fun cancel(ideaId: String) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        alarm.cancel(pending(ideaId, "", ""))
    }

    private fun pending(ideaId: String, title: String, transcript: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_IDEA_ID, ideaId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, transcript.take(140))
        }
        return PendingIntent.getBroadcast(
            context,
            ideaId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val EXTRA_IDEA_ID = "ideaId"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
    }
}
