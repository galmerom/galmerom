package com.galmerom.voicenotebook.remind

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.galmerom.voicenotebook.MainActivity
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.data.NotebookRepository
import com.galmerom.voicenotebook.data.SettingsStore
import com.galmerom.voicenotebook.data.db.IdeaEntity
import com.galmerom.voicenotebook.data.db.ReminderEntity
import com.galmerom.voicenotebook.domain.ReminderParsing
import com.galmerom.voicenotebook.domain.Times
import com.galmerom.voicenotebook.record.AppNotifications
import java.time.Instant
import java.time.LocalTime

/** How a reminder alarm was actually scheduled with the system. */
enum class ScheduleOutcome {
    /** Exact alarm (or an alarm-clock ring, which is always exact). */
    EXACT,

    /** Exact alarms are not allowed; scheduled inexactly and may be delayed a little. */
    INEXACT,
}

/**
 * Reminder permission state and the settings screens that grant it.
 *
 * `POST_NOTIFICATIONS` itself can only be requested from an Activity, so the
 * UI layer asks for it (on launch, and from the permission banner); this
 * object only reports the state. Exact alarms are offered through
 * [Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM], both from the UI banner and
 * from the action on the "reminder set" confirmation when the inexact
 * fallback had to be used.
 */
object ReminderPermissions {
    fun notificationsGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager?.areNotificationsEnabled() != false
    }

    fun exactAlarmsAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return false
        return alarm.canScheduleExactAlarms()
    }

    fun exactAlarmSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}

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
                // A reminder that came due while the app/device was off.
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

    /**
     * Schedules [row]; returns whether the alarm is exact. When exact alarms
     * are not allowed the reminder is still scheduled (inexact fallback) and
     * the caller tells the user via [notifyReminderSet].
     */
    suspend fun schedule(row: ReminderEntity, idea: IdeaEntity): ScheduleOutcome {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val whenAt = row.fireAt
        val pending = pending(row, idea, snooze = false)
        val ring = row.kind == "ring" && !quietAt(whenAt)
        return try {
            when {
                ring -> {
                    val show = PendingIntent.getActivity(
                        context,
                        row.id.hashCode() xor 0x4100,
                        alarmIntent(row, idea),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    alarm.setAlarmClock(AlarmManager.AlarmClockInfo(whenAt, show), pending)
                    ScheduleOutcome.EXACT
                }
                ReminderPermissions.exactAlarmsAllowed(context) -> {
                    alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
                    ScheduleOutcome.EXACT
                }
                else -> {
                    alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
                    ScheduleOutcome.INEXACT
                }
            }
        } catch (error: SecurityException) {
            Log.w(TAG, "Exact alarm refused, falling back to inexact", error)
            runCatching { alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending) }
                .onFailure { Log.w(TAG, "Inexact alarm fallback also failed", it) }
            ScheduleOutcome.INEXACT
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

    fun snooze(rowId: String, idea: IdeaEntity, minutes: Int): ScheduleOutcome {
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
        return try {
            if (ReminderPermissions.exactAlarmsAllowed(context)) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                ScheduleOutcome.EXACT
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                ScheduleOutcome.INEXACT
            }
        } catch (error: SecurityException) {
            Log.w(TAG, "Exact snooze refused, falling back to inexact", error)
            runCatching { alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending) }
                .onFailure { Log.w(TAG, "Inexact snooze fallback also failed", it) }
            ScheduleOutcome.INEXACT
        }
    }

    suspend fun present(row: ReminderEntity, idea: IdeaEntity) {
        AppNotifications.ensure(context)
        val quiet = quietAt(System.currentTimeMillis())
        val manager = context.getSystemService(NotificationManager::class.java)
        when {
            row.kind == "ring" && !quiet -> {
                context.startActivity(alarmIntent(row, idea).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                manager.notify(row.id.hashCode() xor 0x2200, AppNotifications.alarm(context, row.id, idea))
            }
            quiet -> {
                // Quiet hours: ring and regular reminders alike arrive silently.
                manager.notify(
                    row.id.hashCode() xor 0x3300,
                    AppNotifications.silentReminder(context, idea.id, idea.title, idea.transcript.take(180)),
                )
            }
            else -> {
                // Regular reminder outside quiet hours: a standard, visible
                // notification at normal importance, not the silent channel.
                manager.notify(
                    row.id.hashCode() xor 0x3300,
                    AppNotifications.reminder(context, idea.id, idea.title, idea.transcript.take(180)),
                )
            }
        }
    }

    /**
     * «נקבעה תזכורת להיום/למחר HH:mm» (or the date), with a cancel action.
     * When the alarm had to be scheduled inexactly, the body says so in
     * Hebrew and an action opens the exact-alarm settings screen.
     */
    fun notifyReminderSet(row: ReminderEntity, idea: IdeaEntity, outcome: ScheduleOutcome) {
        AppNotifications.ensure(context)
        if (!ReminderPermissions.notificationsGranted(context)) {
            Log.w(TAG, "Reminder set but notifications are not granted")
        }
        val inexact = outcome == ScheduleOutcome.INEXACT
        val body = if (inexact) {
            context.getString(R.string.reminder_exact_unavailable)
        } else {
            idea.title
        }
        val builder = NotificationCompat.Builder(context, AppNotifications.REMINDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(
                ReminderParsing.confirmationText(
                    Instant.ofEpochMilli(row.fireAt),
                    Instant.ofEpochMilli(System.currentTimeMillis()),
                ),
            )
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openIdea(idea.id))
            .setAutoCancel(true)
            .addAction(
                R.drawable.ic_stat_mic,
                context.getString(R.string.cancel_reminder),
                cancelReminderIntent(row),
            )
        if (inexact && Build.VERSION.SDK_INT >= 31) {
            val settingsIntent = PendingIntent.getActivity(
                context,
                row.id.hashCode() xor 0x7300,
                ReminderPermissions.exactAlarmSettingsIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                R.drawable.ic_stat_mic,
                context.getString(R.string.reminder_exact_allow_action),
                settingsIntent,
            )
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(row.id.hashCode(), builder.build())
    }

    /** «לא הצלחתי לקבוע תזכורת» for a requested reminder whose time was not understood. */
    fun notifyReminderFailed(idea: IdeaEntity, failedCount: Int) {
        if (failedCount <= 0) return
        AppNotifications.ensure(context)
        if (!ReminderPermissions.notificationsGranted(context)) {
            Log.w(TAG, "Reminder failed but notifications are not granted")
        }
        val body = context.getString(
            R.string.reminder_failed_body,
            idea.title.ifBlank { context.getString(R.string.app_name) },
        )
        val notification = NotificationCompat.Builder(context, AppNotifications.REMINDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(context.getString(R.string.reminder_failed))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openIdea(idea.id))
            .setAutoCancel(true)
            .build()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(idea.id.hashCode() xor 0x7400, notification)
    }

    private suspend fun quietAt(millis: Long): Boolean {
        val snapshot = settings.current()
        val time = Instant.ofEpochMilli(millis).atZone(Times.zone).toLocalTime()
        val start = ReminderParsing.parseClockTime(snapshot.quietStart) ?: LocalTime.of(22, 0)
        val end = ReminderParsing.parseClockTime(snapshot.quietEnd) ?: LocalTime.of(8, 0)
        return ReminderParsing.inQuietHours(time, start, end)
    }

    private fun openIdea(ideaId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_IDEA_ID, ideaId)
        }
        return PendingIntent.getActivity(
            context,
            ideaId.hashCode() xor 0x7500,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelReminderIntent(row: ReminderEntity): PendingIntent {
        val intent = Intent(context, CancelReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, row.id)
            putExtra(EXTRA_IDEA_ID, row.ideaId)
            putExtra(CancelReminderReceiver.EXTRA_SERIES, true)
        }
        return PendingIntent.getBroadcast(
            context,
            row.id.hashCode() xor 0x7200,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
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

        private const val TAG = "VoiceNotebook"
    }
}
