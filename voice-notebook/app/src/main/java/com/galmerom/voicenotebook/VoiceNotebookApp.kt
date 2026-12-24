package com.galmerom.voicenotebook

import android.app.Application
import android.content.res.Configuration
import com.galmerom.voicenotebook.data.CrashReporter
import com.galmerom.voicenotebook.data.DeviceRegistration
import com.galmerom.voicenotebook.data.DriveBackup
import com.galmerom.voicenotebook.data.GeminiTranscriber
import com.galmerom.voicenotebook.data.NotebookRepository
import com.galmerom.voicenotebook.data.SettingsStore
import com.galmerom.voicenotebook.data.db.NotebookDatabase
import com.galmerom.voicenotebook.record.AppNotifications
import com.galmerom.voicenotebook.remind.ReminderScheduler
import com.galmerom.voicenotebook.work.BackupScheduler
import com.galmerom.voicenotebook.work.TranscribeScheduler
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class VoiceNotebookApp : Application() {
    lateinit var repository: NotebookRepository
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var transcriber: GeminiTranscriber
        private set
    lateinit var drive: DriveBackup
        private set
    lateinit var reminders: ReminderScheduler
        private set
    lateinit var deviceRegistration: DeviceRegistration
        private set
    var debugAppCheckToken: String? = null
        private set

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(hebrew(base))
    }

    override fun onCreate() {
        super.onCreate()
        // Crash handler first, so even an early startup crash is captured to
        // pending_crash.json (APP_RULES 18).
        CrashReporter.install(this)
        CrashReporter.setStage("app_create")
        debugAppCheckToken = AppCheckInstaller.install(this)
        // Upload a crash from the previous run now that App Check is ready.
        CrashReporter.flushPending(this)
        val database = NotebookDatabase.create(this)
        settings = SettingsStore(this)
        deviceRegistration = DeviceRegistration(settings)
        repository = NotebookRepository(database.dao(), this)
        reminders = ReminderScheduler(this, repository, settings)
        transcriber = GeminiTranscriber(this, repository)
        drive = DriveBackup(this, repository, settings)
        AppNotifications.ensure(this)
        CrashReporter.setStage("ready")
        scope.launch {
            debugAppCheckToken?.let { token -> deviceRegistration.upload(token, force = false) }
            repository.ensureDefaults()
            reminders.rescheduleAll()
            BackupScheduler.ensurePeriodic(this@VoiceNotebookApp)
            repository.untranscribed().forEach { clip ->
                TranscribeScheduler.cancel(this@VoiceNotebookApp, clip.id)
            }
            repository.failInterruptedTranscriptions()
        }
    }

    companion object {
        fun hebrew(base: android.content.Context): android.content.Context {
            val locale = Locale.forLanguageTag("he-IL")
            Locale.setDefault(locale)
            val config = Configuration(base.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            val night = Configuration.UI_MODE_NIGHT_NO
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            return base.createConfigurationContext(config)
        }
    }
}
