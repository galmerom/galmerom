package com.galmerom.voicenotebook.remind

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.galmerom.voicenotebook.data.NotebookRepository
import com.galmerom.voicenotebook.data.SettingsStore
import com.galmerom.voicenotebook.data.db.IdeaEntity
import com.galmerom.voicenotebook.data.db.ReminderEntity
import com.galmerom.voicenotebook.domain.ReminderParsing
import com.galmerom.voicenotebook.record.AppNotifications
import java.time.Instant
import java.time.LocalTime

class ReminderScheduler(
    private val context: Context,
    private val repository: NotebookRepository,
    private val settings: SettingsStore,
) {
    suspend fun rescheduleAll() {
        AppNotifications.ensure(context)
        for (row in repository.activeReminders()) {
            val idea = repository.idea(row.ideaId) ?: continue
            if (row.fireAt <= System.currentTimeMillis()) {
                deliverNow(row, idea)
            } else {
                schedule(row, idea)
            }
        }
    }

    suspend fun rescheduleIdea(ideaId: String) {
        cancelIdea(ideaId)
        val idea = repository.idea(ideaId) ?: return
        if (idea.status == "DONE") return
        repository.remindersFor(ideaId).forEach { schedule(it, idea) }
    }

    suspend fun schedule(row: ReminderEntity, idea: IdeaEntity) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val whenAt = row.fireAt
        val pending = pending(row, idea, snooze = false)
        val ring = row.kind == "ring" && !quietAt(whenAt)
        try {
            if (ring) {
                val show = PendingIntent.getActivity(
                    context,
                    row.id.hashCode() xor 0x4100,
                    alarmIntent(row, idea),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                alarm.setAlarmClock(AlarmManager.AlarmClockInfo(whenAt, show), pending)
            } else if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
            }
        } catch (_: SecurityException) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
        }
    }

    fun cancel(reminderId: String) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        alarm.cancel(bare(reminderId, snooze = false))
        alarm.cancel(bare(reminderId, snooze = true))
    }

    suspend fun cancelIdea(ideaId: String) {
        repository.remindersFor(ideaId).forEach { cancel(it.id) }
    }

    suspend fun deliverNow(row: ReminderEntity, idea: IdeaEntity) {
        present(row, idea)
        val kept = repository.cancelReminder(row.id, series = ReminderParsing.decode(row.recurrence) == null)
        if (kept != null) schedule(kept, idea) else cancel(row.id)
    }

    fun snooze(rowId: String, idea: IdeaEntity, minutes: Int) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + minutes * 60_000L
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, rowId)
            putExtra(EXTRA_IDEA_ID, idea.id)
            putExtra(EXTRA_TITLE, idea.title)
            putExtra(EXTRA_BODY, idea.transcript.take(180))
            putExtra(EXTRA_KIND, "ring")
            putExtra(EXTRA_SNOOZE, true)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            rowId.hashCode() xor 0x5100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        } catch (_: SecurityException) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    suspend fun present(row: ReminderEntity, idea: IdeaEntity) {
        AppNotifications.ensure(context)
        val quiet = quietAt(System.currentTimeMillis())
        if (row.kind == "ring" && !quiet) {
            context.startActivity(alarmIntent(row, idea).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val manager = context.getSystemService(android.app.NotificationManager::class.java)
            manager.notify(row.id.hashCode() xor 0x2200, AppNotifications.alarm(context, row.id, idea))
        } else {
            val manager = context.getSystemService(android.app.NotificationManager::class.java)
            manager.notify(
                row.id.hashCode() xor 0x3300,
                AppNotifications.silentReminder(context, idea.id, idea.title, idea.transcript.take(180)),
            )
        }
    }

    private suspend fun quietAt(millis: Long): Boolean {
        val snapshot = settings.current()
        val time = Instant.ofEpochMilli(millis).atZone(com.galmerom.voicenotebook.domain.Times.zone).toLocalTime()
        val start = runCatching { LocalTime.parse(snapshot.quietStart) }.getOrDefault(LocalTime.of(22, 0))
        val end = runCatching { LocalTime.parse(snapshot.quietEnd) }.getOrDefault(LocalTime.of(8, 0))
        return ReminderParsing.inQuietHours(time, start, end)
    }

    private fun alarmIntent(row: ReminderEntity, idea: IdeaEntity): Intent =
        Intent(context, AlarmActivity::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, row.id)
            putExtra(EXTRA_IDEA_ID, idea.id)
            putExtra(EXTRA_TITLE, idea.title)
            putExtra(EXTRA_BODY, idea.transcript.take(180))
        }

    private fun pending(row: ReminderEntity, idea: IdeaEntity, snooze: Boolean): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, row.id)
            putExtra(EXTRA_IDEA_ID, idea.id)
            putExtra(EXTRA_TITLE, idea.title)
            putExtra(EXTRA_BODY, idea.transcript.take(180))
            putExtra(EXTRA_KIND, row.kind)
            putExtra(EXTRA_SNOOZE, snooze)
        }
        return PendingIntent.getBroadcast(
            context,
            if (snooze) row.id.hashCode() xor 0x5100 else row.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun bare(reminderId: String, snooze: Boolean): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_SNOOZE, snooze)
        }
        return PendingIntent.getBroadcast(
            context,
            if (snooze) reminderId.hashCode() xor 0x5100 else reminderId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val EXTRA_REMINDER_ID = "reminderId"
        const val EXTRA_IDEA_ID = "ideaId"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_KIND = "kind"
        const val EXTRA_SNOOZE = "snooze"
    }
}
