package com.galmerom.voicenotebook.remind

import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.galmerom.voicenotebook.MainActivity
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.data.db.IdeaEntity
import kotlinx.coroutines.runBlocking

class AlarmActivity : ComponentActivity() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var closed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val ideaId = intent.getStringExtra(ReminderScheduler.EXTRA_IDEA_ID).orEmpty()
        val reminderId = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_ID).orEmpty()
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE).orEmpty().ifBlank { "תזכורת" }
        val body = intent.getStringExtra(ReminderScheduler.EXTRA_BODY).orEmpty()
        startRing()
        handler.postDelayed({ if (!closed) snooze(reminderId, ideaId, title, body, 5) }, 30_000)
        setContent {
            MaterialTheme {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.headlineMedium)
                    if (body.isNotBlank()) Text(body, style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { dismiss(ideaId) }, modifier = Modifier.fillMaxWidth()) { Text("כיבוי") }
                    OutlinedButton(
                        onClick = { snooze(reminderId, ideaId, title, body, 10) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("נודניק") }
                }
            }
        }
    }

    private fun startRing() {
        val app = application as VoiceNotebookApp
        val stored = runBlocking { app.settings.current().ringtoneUri }
        val uri = stored?.let { Uri.parse(it) } ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val player = MediaPlayer()
        this.player = player
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        player.isLooping = true
        runCatching {
            player.setDataSource(this, uri)
            player.prepare()
            player.start()
        }
    }

    private fun dismiss(ideaId: String) {
        if (closed) return
        closed = true
        handler.removeCallbacksAndMessages(null)
        stopRing()
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_IDEA_ID, ideaId)
            },
        )
        finish()
    }

    private fun snooze(reminderId: String, ideaId: String, title: String, body: String, minutes: Int) {
        if (closed) return
        closed = true
        handler.removeCallbacksAndMessages(null)
        stopRing()
        val app = application as VoiceNotebookApp
        app.reminders.snooze(
            reminderId,
            IdeaEntity(
                id = ideaId,
                title = title,
                transcript = body,
                categoryId = "",
                status = "NEW",
                createdAt = 0L,
                updatedAt = 0L,
                reminderAt = null,
                suggestedReminderAt = null,
                pendingTranscription = false,
                transcriptionError = null,
                categoryTouched = false,
            ),
            minutes,
        )
        finish()
    }

    private fun stopRing() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    override fun onDestroy() {
        stopRing()
        super.onDestroy()
    }
}
