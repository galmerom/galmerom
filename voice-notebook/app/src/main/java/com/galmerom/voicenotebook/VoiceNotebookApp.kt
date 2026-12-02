package com.galmerom.voicenotebook

import android.app.Application
import com.galmerom.voicenotebook.backup.DriveBackupWorker
import com.galmerom.voicenotebook.data.IdeaDatabase
import com.galmerom.voicenotebook.data.IdeaRepository
import com.galmerom.voicenotebook.data.SettingsStore
import com.galmerom.voicenotebook.record.AppNotifications
import com.galmerom.voicenotebook.reminder.ReminderScheduler
import com.galmerom.voicenotebook.transcribe.GeminiTranscriber
import androidx.glance.appwidget.updateAll
import com.galmerom.voicenotebook.widget.RecordWidget
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class AppGraph(context: Application) {
    val repository = IdeaRepository(context, IdeaDatabase.get(context))
    val settings = SettingsStore(context)
    val transcriber = GeminiTranscriber(context)
}

class VoiceNotebookApp : Application() {
    lateinit var graph: AppGraph
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        if (resources.getIdentifier("google_app_id", "string", packageName) != 0) {
            FirebaseApp.initializeApp(this)
        }
        AppNotifications.create(this)
        runBlocking(Dispatchers.IO) {
            graph.repository.ensureDefaultCategories()
        }
        scope.launch {
            ReminderScheduler.rescheduleAll(this@VoiceNotebookApp)
            if (graph.settings.current().driveConsented) {
                DriveBackupWorker.ensurePeriodic(this@VoiceNotebookApp)
            }
            RecordWidget().updateAll(this@VoiceNotebookApp)
        }
    }
}
