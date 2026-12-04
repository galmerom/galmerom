package com.galmerom.voicenotebook.ui

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.data.BackupOutcome
import com.galmerom.voicenotebook.data.DriveAuth
import com.galmerom.voicenotebook.domain.IdeaStatus
import com.galmerom.voicenotebook.record.RecordingService
import com.galmerom.voicenotebook.record.RecordingSession
import com.galmerom.voicenotebook.domain.CategoryInbox
import com.galmerom.voicenotebook.work.BackupScheduler
import com.galmerom.voicenotebook.work.TranscribeScheduler
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PermissionHints(
    val mic: Boolean = false,
    val notifications: Boolean = false,
    val exactAlarm: Boolean = true,
)

class NotebookViewModel(app: Application) : AndroidViewModel(app) {
    private val voice = app as VoiceNotebookApp
    private val repository = voice.repository

    val categories = repository.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val ideas = repository.ideas.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val clips = repository.clips.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings = voice.settings.flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.galmerom.voicenotebook.data.SettingsSnapshot())
    val reminders = repository.reminders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val recording = RecordingSession.state

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private val _permissions = MutableStateFlow(PermissionHints())
    val permissions = _permissions.asStateFlow()

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        val notifications = if (Build.VERSION.SDK_INT >= 33) {
            granted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        val exact = if (Build.VERSION.SDK_INT >= 31) {
            getApplication<Application>().getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        } else {
            true
        }
        _permissions.value = PermissionHints(
            mic = granted(Manifest.permission.RECORD_AUDIO),
            notifications = notifications,
            exactAlarm = exact,
        )
    }

    fun toggleRecording(appendToIdeaId: String?) {
        val active = recording.value
        val app = getApplication<Application>()
        if (active.active) {
            if (appendToIdeaId != null && active.ideaId != appendToIdeaId) {
                message("הקלטה אחרת כבר פעילה")
                return
            }
            app.startService(Intent(app, RecordingService::class.java).setAction(RecordingService.ACTION_STOP))
            return
        }
        val intent = Intent(app, RecordingService::class.java).setAction(RecordingService.ACTION_START)
        if (appendToIdeaId != null) intent.putExtra(RecordingService.EXTRA_IDEA_ID, appendToIdeaId)
        ContextCompat.startForegroundService(app, intent)
    }

    fun saveText(id: String, title: String, transcript: String) {
        viewModelScope.launch {
            repository.updateText(id, title, transcript)
            BackupScheduler.enqueueSoon(voice)
        }
    }

    fun setCategory(id: String, categoryId: String) {
        viewModelScope.launch {
            repository.setCategory(id, categoryId)
            BackupScheduler.enqueueSoon(voice)
        }
    }

    fun setStatus(id: String, status: IdeaStatus) {
        viewModelScope.launch {
            if (status == IdeaStatus.DONE) voice.reminders.cancelIdea(id)
            repository.setStatus(id, status)
            if (status != IdeaStatus.DONE) voice.reminders.rescheduleIdea(id)
            BackupScheduler.enqueueSoon(voice)
        }
    }

    fun setReminder(id: String, at: Long?) {
        viewModelScope.launch {
            repository.setReminder(id, at)
            voice.reminders.rescheduleIdea(id)
            BackupScheduler.enqueueSoon(voice)
        }
    }

    fun addReminder(ideaId: String, at: Long, kind: String, recurrence: String?) {
        viewModelScope.launch {
            val row = repository.addReminder(ideaId, at, kind, recurrence) ?: return@launch
            val idea = repository.idea(ideaId) ?: return@launch
            voice.reminders.schedule(row, idea)
            val manager = getApplication<Application>().getSystemService(android.app.NotificationManager::class.java)
            com.galmerom.voicenotebook.record.AppNotifications.ensure(getApplication())
            manager.notify(
                row.id.hashCode(),
                com.galmerom.voicenotebook.record.AppNotifications.reminderSet(
                    getApplication(),
                    row.id,
                    com.galmerom.voicenotebook.domain.Times.format(java.time.Instant.ofEpochMilli(at)),
                ),
            )
            BackupScheduler.enqueueSoon(voice)
        }
    }

    fun cancelReminder(id: String, series: Boolean) {
        viewModelScope.launch {
            voice.reminders.cancel(id)
            val kept = repository.cancelReminder(id, series)
            if (kept != null) {
                val idea = repository.idea(kept.ideaId)
                if (idea != null) voice.reminders.schedule(kept, idea)
            }
            BackupScheduler.enqueueSoon(voice)
        }
    }

    fun confirmSuggestion(id: String) {
        viewModelScope.launch {
            repository.confirmSuggestion(id)
            voice.reminders.rescheduleIdea(id)
            BackupScheduler.enqueueSoon(voice)
        }
    }

    fun dismissSuggestion(id: String) {
        viewModelScope.launch { repository.dismissSuggestion(id) }
    }

    fun addCategory(name: String) {
        viewModelScope.launch {
            if (!repository.addCategory(name)) message("אי אפשר להוסיף את הקטגוריה")
        }
    }

    fun renameCategory(id: String, name: String) {
        viewModelScope.launch {
            if (!repository.renameCategory(id, name)) message("אי אפשר לשנות את השם")
        }
    }

    fun createCategoryFor(ideaId: String, name: String) {
        viewModelScope.launch {
            val created = repository.createCategory(name) ?: run {
                message("אי אפשר להוסיף את הקטגוריה")
                return@launch
            }
            repository.setCategory(ideaId, created)
            BackupScheduler.enqueueSoon(voice)
        }
    }

    fun deleteIdea(id: String) {
        viewModelScope.launch {
            clips.value.filter { it.ideaId == id }.forEach { clip ->
                TranscribeScheduler.cancel(getApplication(), clip.id)
            }
            voice.reminders.cancelIdea(id)
            repository.deleteIdea(id)
            BackupScheduler.enqueueSoon(voice)
        }
    }

    fun deleteCategory(id: String) {
        viewModelScope.launch {
            val category = categories.value.firstOrNull { it.id == id } ?: return@launch
            if (category.name == CategoryInbox.NAME) {
                message("אי אפשר למחוק את «לא מסווג»")
                return@launch
            }
            if (!repository.deleteCategory(id)) {
                message("אי אפשר למחוק את הקטגוריה")
            } else {
                BackupScheduler.enqueueSoon(voice)
            }
        }
    }

    fun setTheme(id: String) {
        viewModelScope.launch { voice.settings.setTheme(id) }
    }

    fun setNotifyAfterTranscription(enabled: Boolean) {
        viewModelScope.launch { voice.settings.setNotifyAfterTranscription(enabled) }
    }

    fun setQuietHours(start: String, end: String) {
        viewModelScope.launch { voice.settings.setQuietHours(start, end) }
    }

    fun setRingtone(uri: String?) {
        viewModelScope.launch { voice.settings.setRingtone(uri) }
    }

    fun resendDeviceToken() {
        val token = voice.debugAppCheckToken ?: return
        viewModelScope.launch { voice.deviceRegistration.upload(token, force = true) }
    }

    fun retryTranscription(ideaId: String) {
        viewModelScope.launch {
            repository.prepareRetry(ideaId)
            clips.value.filter { it.ideaId == ideaId && !it.transcribed }.forEach { clip ->
                TranscribeScheduler.enqueue(getApplication(), ideaId, clip.id, replace = true)
            }
        }
    }

    fun requestDriveConsent(onResolution: (PendingIntent) -> Unit) {
        viewModelScope.launch {
            when (val auth = voice.drive.authorize()) {
                is DriveAuth.Ready -> {
                    voice.settings.setConnected(true)
                    val outcome = voice.drive.backup()
                    if (outcome != BackupOutcome.Success) message("הגיבוי לא הושלם")
                }
                is DriveAuth.Resolution -> onResolution(auth.pending)
                is DriveAuth.Failed -> {
                    voice.settings.setError(auth.message)
                    message(auth.message)
                }
            }
        }
    }

    fun onDriveConsent(data: Intent) {
        viewModelScope.launch {
            try {
                val result = Identity.getAuthorizationClient(getApplication()).getAuthorizationResultFromIntent(data)
                if (result.accessToken.isNullOrBlank()) {
                    message("החיבור בוטל")
                    return@launch
                }
                voice.settings.setConnected(true)
                voice.drive.backup()
            } catch (_: Exception) {
                message("החיבור ל-Google Drive נכשל")
            }
        }
    }

    fun restore() {
        viewModelScope.launch {
            val text = voice.drive.restore()
            voice.reminders.rescheduleAll()
            message(text)
        }
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(getApplication(), permission) == PackageManager.PERMISSION_GRANTED

    private fun message(text: String) {
        _messages.tryEmit(text)
    }
}
