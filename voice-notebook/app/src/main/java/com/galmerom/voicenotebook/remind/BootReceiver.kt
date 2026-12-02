package com.galmerom.voicenotebook.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.galmerom.voicenotebook.VoiceNotebookApp
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val app = context.applicationContext as VoiceNotebookApp
        app.scope.launch {
            try {
                app.reminders.rescheduleAll()
            } finally {
                pending.finish()
            }
        }
    }
}
