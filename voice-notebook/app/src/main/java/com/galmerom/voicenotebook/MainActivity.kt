package com.galmerom.voicenotebook

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.galmerom.voicenotebook.reminder.ReminderScheduler
import com.galmerom.voicenotebook.ui.NotebookApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent { NotebookApp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            ReminderScheduler.rescheduleAll(this@MainActivity)
        }
    }

    private fun handleIntent(intent: Intent?) {
        val ideaId = intent?.getLongExtra(EXTRA_IDEA_ID, -1L) ?: -1L
        if (ideaId > 0) LaunchBus.openIdea(ideaId)
        if (intent?.getBooleanExtra(EXTRA_ASK_RECORD, false) == true) LaunchBus.askRecord()
        intent?.removeExtra(EXTRA_IDEA_ID)
        intent?.removeExtra(EXTRA_ASK_RECORD)
    }

    companion object {
        const val EXTRA_IDEA_ID = "open_idea_id"
        const val EXTRA_ASK_RECORD = "ask_record"
    }
}
