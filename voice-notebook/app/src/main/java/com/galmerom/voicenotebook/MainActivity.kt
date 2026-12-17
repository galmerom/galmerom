package com.galmerom.voicenotebook

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.galmerom.voicenotebook.ui.NotebookApp

class MainActivity : ComponentActivity() {
    private val pendingIdea = mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(VoiceNotebookApp.hebrew(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingIdea.value = intent?.getStringExtra(EXTRA_IDEA_ID)
        setContent {
            NotebookApp(pendingIdeaId = pendingIdea.value) {
                pendingIdea.value = null
                intent?.removeExtra(EXTRA_IDEA_ID)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIdea.value = intent.getStringExtra(EXTRA_IDEA_ID)
    }

    companion object {
        const val EXTRA_IDEA_ID = "ideaId"
    }
}
