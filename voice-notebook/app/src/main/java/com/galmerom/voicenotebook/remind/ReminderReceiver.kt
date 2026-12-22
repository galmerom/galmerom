package com.galmerom.voicenotebook.remind

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.data.db.ReminderEntity
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as VoiceNotebookApp
        val reminderId = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_ID)
        val snooze = intent.getBooleanExtra(ReminderScheduler.EXTRA_SNOOZE, false)
        app.scope.launch {
            try {
                if (snooze) {
                    val ideaId = intent.getStringExtra(ReminderScheduler.EXTRA_IDEA_ID) ?: return@launch
                    val idea = app.repository.idea(ideaId) ?: return@launch
                    val row = reminderId?.let { app.repository.reminder(it) }
                        ?: ReminderEntity(reminderId ?: ideaId, ideaId, System.currentTimeMillis(), "ring", null)
                    app.reminders.present(row, idea)
                } else if (reminderId != null) {
                    val row = app.repository.reminder(reminderId) ?: return@launch
                    val idea = app.repository.idea(row.ideaId) ?: return@launch
                    app.reminders.deliverNow(row, idea)
                }
            } catch (error: Throwable) {
                // Keep the row: rescheduleAll on the next start delivers it.
                Log.w(TAG, "Reminder delivery failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "VoiceNotebook"
    }
}

class CancelReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as VoiceNotebookApp
        val reminderId = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_ID) ?: run {
            pending.finish()
            return
        }
        val series = intent.getBooleanExtra(EXTRA_SERIES, true)
        app.scope.launch {
            try {
                app.reminders.cancel(reminderId)
                val kept = app.repository.cancelReminder(reminderId, series = series)
                val ideaId = intent.getStringExtra(ReminderScheduler.EXTRA_IDEA_ID)
                if (kept != null && ideaId != null) {
                    val idea = app.repository.idea(ideaId)
                    if (idea != null) app.reminders.schedule(kept, idea)
                }
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.cancel(reminderId.hashCode())
                manager.cancel(reminderId.hashCode() xor 0x2200)
                manager.cancel(reminderId.hashCode() xor 0x3300)
            } catch (error: Throwable) {
                Log.w(TAG, "Reminder cancel failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_SERIES = "series"

        private const val TAG = "VoiceNotebook"
    }
}
