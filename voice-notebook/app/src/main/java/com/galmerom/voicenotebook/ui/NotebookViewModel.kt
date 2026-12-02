package com.galmerom.voicenotebook.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.galmerom.voicenotebook.VoiceNotebookApp
import com.galmerom.voicenotebook.backup.DriveBackupWorker
import com.galmerom.voicenotebook.data.ClipEntity
import com.galmerom.voicenotebook.data.IdeaEntity
import com.galmerom.voicenotebook.data.IdeaStatus
import com.galmerom.voicenotebook.data.NotebookSettings
import com.galmerom.voicenotebook.reminder.ReminderScheduler
import com.galmerom.voicenotebook.transcribe.TranscribeWorker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object Categories : Screen
    data class Idea(val id: Long) : Screen
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class NotebookViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as VoiceNotebookApp).graph
    private val repository = graph.repository

    val settings = graph.settings.state.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        NotebookSettings(),
    )
    val categories = repository.observeCategories().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )
    val home = repository.observeHome().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    var searchQuery by mutableStateOf("")
    var includeArchive by mutableStateOf(false)

    val searchResults = snapshotFlow { searchQuery to includeArchive }
        .debounce(200)
        .flatMapLatest { (query, archive) ->
            if (query.isBlank()) flowOf(emptyList()) else repository.search(query, archive)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun openHome() {
        screen = Screen.Home
    }

    fun openSearch() {
        screen = Screen.Search
    }

    fun openCategories() {
        screen = Screen.Categories
    }

    fun openIdea(id: Long) {
        screen = Screen.Idea(id)
        viewModelScope.launch { repository.markSeen(id) }
    }

    fun back() {
        screen = Screen.Home
    }

    fun setTheme(id: String) {
        viewModelScope.launch { graph.settings.setTheme(id) }
    }

    fun observeIdea(id: Long) = repository.observeIdea(id)

    fun observeClips(id: Long) = repository.observeClips(id)

    fun audioFile(name: String): File = repository.audioFile(name)

    fun saveTitle(id: Long, title: String) = viewModelScope.launch {
        repository.updateTitle(id, title)
        refreshReminder(id)
        backupSoon()
    }

    fun saveText(id: Long, text: String) = viewModelScope.launch {
        repository.updateText(id, text)
        backupSoon()
    }

    fun saveCategory(id: Long, categoryId: Long) = viewModelScope.launch {
        repository.updateCategory(id, categoryId)
        backupSoon()
    }

    fun saveStatus(id: Long, status: IdeaStatus) = viewModelScope.launch {
        repository.updateStatus(id, status)
        backupSoon()
    }

    fun setReminder(id: Long, at: Long?) {
        viewModelScope.launch {
            if (at != null && at <= System.currentTimeMillis()) {
                _messages.emit("הזמן כבר עבר")
                return@launch
            }
            repository.setReminder(id, at)
            val idea = repository.getIdea(id)
            if (at == null || idea == null) {
                ReminderScheduler.cancel(getApplication(), id)
            } else {
                ReminderScheduler.schedule(getApplication(), id, at, idea.title.ifBlank { "רעיון" })
            }
            backupSoon()
        }
    }

    fun retryTranscription(idea: IdeaEntity, clips: List<ClipEntity>) {
        val clip = clips.lastOrNull { it.failed } ?: clips.lastOrNull() ?: return
        viewModelScope.launch {
            repository.retryTranscription(idea.id, clip.id)
            TranscribeWorker.enqueue(getApplication(), idea.id, clip.id)
        }
    }

    fun addCategory(name: String) = viewModelScope.launch {
        if (!repository.addCategory(name)) _messages.emit("אי אפשר להוסיף את הקטגוריה")
    }

    fun renameCategory(id: Long, name: String) = viewModelScope.launch {
        if (!repository.renameCategory(id, name)) _messages.emit("אי אפשר לשנות את השם")
    }

    fun deleteCategory(id: Long) = viewModelScope.launch {
        if (!repository.deleteCategory(id)) _messages.emit("חייבת להישאר לפחות קטגוריה אחת")
    }

    fun onDriveReady(email: String?) = viewModelScope.launch {
        graph.settings.setDriveConsented(true)
        graph.settings.setDriveEmail(email)
        graph.settings.setBackupMessage(null)
        DriveBackupWorker.ensurePeriodic(getApplication())
        DriveBackupWorker.enqueue(getApplication(), immediate = true)
    }

    fun onDriveFailed(message: String) = viewModelScope.launch {
        graph.settings.setBackupMessage(message)
    }

    fun backupNow() {
        viewModelScope.launch {
            if (!graph.settings.current().driveConsented) {
                _messages.emit("קודם מתחברים ל-Google Drive")
                return@launch
            }
            DriveBackupWorker.enqueue(getApplication(), immediate = true)
            _messages.emit("הגיבוי התחיל")
        }
    }

    private suspend fun refreshReminder(id: Long) {
        val idea = repository.getIdea(id) ?: return
        val at = idea.reminderAt ?: return
        ReminderScheduler.schedule(getApplication(), id, at, idea.title.ifBlank { "רעיון" })
    }

    private fun backupSoon() {
        DriveBackupWorker.enqueue(getApplication(), immediate = false)
    }
}
