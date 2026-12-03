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

object AppNotifications {
    const val RECORDING_ID = 41
    const val RECORDING_CHANNEL = "recording"
    const val REMINDER_CHANNEL = "reminders"

    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val recording = NotificationChannel(
            RECORDING_CHANNEL,
            context.getString(R.string.recording_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        val reminders = NotificationChannel(
            REMINDER_CHANNEL,
            context.getString(R.string.reminder_channel),
            NotificationManager.IMPORTANCE_HIGH,
        )
        manager.createNotificationChannel(recording)
        manager.createNotificationChannel(reminders)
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

    fun reminder(context: Context, ideaId: String, title: String, body: String): Notification =
        base(context, REMINDER_CHANNEL, title.ifBlank { context.getString(R.string.app_name) }, body)
            .setContentIntent(openApp(context, ideaId))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

    private fun base(context: Context, channel: String, title: String, text: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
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
