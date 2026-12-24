package com.galmerom.voicenotebook.record

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.galmerom.voicenotebook.MainActivity
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.data.db.IdeaEntity
import com.galmerom.voicenotebook.remind.AlarmActivity
import com.galmerom.voicenotebook.remind.CancelReminderReceiver
import com.galmerom.voicenotebook.remind.ReminderScheduler

object AppNotifications {
    const val RECORDING_ID = 41

    // New channel IDs (1.1): Android caches the badge setting per channel ID,
    // so setShowBadge(false) only takes effect on fresh IDs. The old IDs
    // ("recording", "reminders", "reminders_silent", "reminders_alarm") are
    // deleted in ensure(), which runs on every app start.
    const val RECORDING_CHANNEL = "recording_no_badge"
    const val REMINDER_CHANNEL = "reminders_no_badge"
    const val SILENT_CHANNEL = "reminders_silent_no_badge"
    const val ALARM_CHANNEL = "reminders_alarm_no_badge"

    private val LEGACY_CHANNELS = listOf(
        "recording",
        "reminders",
        "reminders_silent",
        "reminders_alarm",
    )

    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        LEGACY_CHANNELS.forEach { manager.deleteNotificationChannel(it) }
        val recording = NotificationChannel(
            RECORDING_CHANNEL,
            context.getString(R.string.recording_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { setShowBadge(false) }
        val reminders = NotificationChannel(
            REMINDER_CHANNEL,
            context.getString(R.string.reminder_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { setShowBadge(false) }
        val silent = NotificationChannel(
            SILENT_CHANNEL,
            context.getString(R.string.silent_reminder_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        val alarm = NotificationChannel(
            ALARM_CHANNEL,
            context.getString(R.string.alarm_channel),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            setShowBadge(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(recording)
        manager.createNotificationChannel(reminders)
        manager.createNotificationChannel(silent)
        manager.createNotificationChannel(alarm)
    }

    fun recording(context: Context): Notification =
        base(context, RECORDING_CHANNEL, context.getString(R.string.recording_title), context.getString(R.string.recording_text))
            .setOngoing(true)
            .addAction(R.drawable.ic_stat_mic, context.getString(R.string.stop), stopIntent(context))
            .build()

    fun transcribing(context: Context): Notification =
        base(context, RECORDING_CHANNEL, context.getString(R.string.transcribing_title), context.getString(R.string.transcribing_text))
            .setOngoing(true)
            .build()

    fun micNeeded(context: Context): Notification =
        base(context, RECORDING_CHANNEL, context.getString(R.string.mic_needed_title), context.getString(R.string.mic_needed_text))
            .setContentIntent(openApp(context, null))
            .setAutoCancel(true)
            .build()

    fun transcription(context: Context, ideaId: String, title: String, body: String): Notification =
        base(context, REMINDER_CHANNEL, title, body)
            .setContentIntent(openApp(context, ideaId))
            .setAutoCancel(true)
            .build()

    fun reminderSet(context: Context, reminderId: String, whenText: String): Notification =
        base(context, REMINDER_CHANNEL, context.getString(R.string.reminder_set, whenText), "")
            .addAction(R.drawable.ic_stat_mic, context.getString(R.string.cancel_reminder), cancelReminder(context, reminderId))
            .setAutoCancel(true)
            .build()

    fun silentReminder(context: Context, ideaId: String, title: String, body: String): Notification =
        base(context, SILENT_CHANNEL, title.ifBlank { context.getString(R.string.app_name) }, body)
            .setContentIntent(openApp(context, ideaId))
            .setSilent(true)
            .setAutoCancel(true)
            .build()

    fun alarm(context: Context, reminderId: String, idea: IdeaEntity): Notification {
        val fullScreen = PendingIntent.getActivity(
            context,
            reminderId.hashCode() xor 0x6100,
            Intent(context, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminderId)
                putExtra(ReminderScheduler.EXTRA_IDEA_ID, idea.id)
                putExtra(ReminderScheduler.EXTRA_TITLE, idea.title)
                putExtra(ReminderScheduler.EXTRA_BODY, idea.transcript.take(180))
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return base(context, ALARM_CHANNEL, idea.title.ifBlank { "תזכורת" }, idea.transcript.take(180))
            .setCategory(Notification.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .setOngoing(true)
            .build()
    }

    fun reminder(context: Context, ideaId: String, title: String, body: String): Notification =
        base(context, REMINDER_CHANNEL, title.ifBlank { context.getString(R.string.app_name) }, body)
            .setContentIntent(openApp(context, ideaId))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

    private fun base(context: Context, channel: String, title: String, text: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_NONE)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))

    private fun stopIntent(context: Context): PendingIntent {
        val intent = Intent(context, RecordingService::class.java).setAction(RecordingService.ACTION_STOP)
        return PendingIntent.getService(
            context,
            7,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelReminder(context: Context, reminderId: String): PendingIntent {
        val intent = Intent(context, CancelReminderReceiver::class.java).apply {
            putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminderId)
            putExtra(CancelReminderReceiver.EXTRA_SERIES, true)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.hashCode() xor 0x7200,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openApp(context: Context, ideaId: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (ideaId != null) putExtra(MainActivity.EXTRA_IDEA_ID, ideaId)
        }
        return PendingIntent.getActivity(
            context,
            ideaId?.hashCode() ?: 3,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
