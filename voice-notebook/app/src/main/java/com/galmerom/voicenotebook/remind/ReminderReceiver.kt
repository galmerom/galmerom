package com.galmerom.voicenotebook.remind

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.galmerom.voicenotebook.record.AppNotifications

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ideaId = intent.getStringExtra(ReminderScheduler.EXTRA_IDEA_ID) ?: return
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE).orEmpty()
        val body = intent.getStringExtra(ReminderScheduler.EXTRA_BODY).orEmpty()
        AppNotifications.ensure(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(ideaId.hashCode(), AppNotifications.reminder(context, ideaId, title, body))
    }
}
