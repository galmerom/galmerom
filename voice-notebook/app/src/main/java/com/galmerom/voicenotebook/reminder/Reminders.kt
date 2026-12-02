package com.galmerom.voicenotebook.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.galmerom.voicenotebook.LaunchBus
import com.galmerom.voicenotebook.MainActivity
import com.galmerom.voicenotebook.R
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.record.AppNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ReminderScheduler {
    fun canSchedule(context: Context): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
    }

    fun schedule(context: Context, ideaId: Long, triggerAt: Long, title: String) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context, ideaId, title)
        if (triggerAt <= System.currentTimeMillis()) {
            alarmManager.cancel(pending)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            return
        }
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
    }

    fun cancel(context: Context, ideaId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(pendingIntent(context, ideaId, ""))
    }

    suspend fun rescheduleAll(context: Context) {
        val repository = (context.applicationContext as VoiceNotebookApp).graph.repository
        val now = System.currentTimeMillis()
        repository.ideasWithReminders().forEach { idea ->
            val at = idea.reminderAt ?: return@forEach
            if (at > now) {
                schedule(context, idea.id, at, idea.title.ifBlank { "רעיון" })
            }
        }
    }

    private fun pendingIntent(context: Context, ideaId: Long, title: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra(EXTRA_IDEA_ID, ideaId)
            .putExtra(EXTRA_TITLE, title)
        return PendingIntent.getBroadcast(
            context,
            ideaId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private const val EXTRA_IDEA_ID = "idea_id"
    private const val EXTRA_TITLE = "title"
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ideaId = intent.getLongExtra("idea_id", -1L)
        if (ideaId < 0) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        AppNotifications.create(context)
        val title = intent.getStringExtra("title").orEmpty().ifBlank { "רעיון" }
        val open = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_IDEA_ID, ideaId)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val content = PendingIntent.getActivity(
            context,
            ideaId.toInt(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, AppNotifications.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(title)
            .setContentText("תזכורת מפנקס הרעיונות")
            .setContentIntent(content)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(context).notify((ideaId % 100_000L).toInt() + 1_000, notification)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderScheduler.rescheduleAll(context)
            } finally {
                pending.finish()
            }
        }
    }
}
