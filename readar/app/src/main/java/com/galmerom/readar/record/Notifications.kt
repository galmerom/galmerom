package com.galmerom.readar.record

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.galmerom.readar.MainActivity
import com.galmerom.readar.R
import com.galmerom.readar.widget.RecordTrampolineActivity

object AppNotifications {
    const val CHANNEL = "readar-recording"
    const val RECORDING_ID = 41

    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL, "הקלטה", NotificationManager.IMPORTANCE_LOW).apply {
            description = "הקלטה פעילה של המלצת ספר"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun recording(context: Context): Notification {
        val stop = PendingIntent.getActivity(
            context,
            51,
            Intent(context, RecordTrampolineActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("מקליטה המלצה")
            .setContentText("לחצי כדי לעצור")
            .setOngoing(true)
            .setContentIntent(stop)
            .addAction(0, "עצירה", stop)
            .build()
    }

    fun micNeeded(context: Context): Notification {
        val open = PendingIntent.getActivity(
            context,
            52,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_NEED_MIC, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("צריך אישור מיקרופון")
            .setContentText("פתחי את Readar ואשרי הקלטה")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
    }

    fun choice(context: Context, title: String, body: String) {
        ensure(context)
        val open = PendingIntent.getActivity(
            context,
            53,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(title.hashCode(), notification)
    }
}
