package com.galmerom.botbekalut

import android.app.Application
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.galmerom.botbekalut.data.CrashReporter
import com.galmerom.botbekalut.data.FirestoreRepository
import com.galmerom.botbekalut.data.MessageCache
import com.galmerom.botbekalut.data.MomPickWriteResult
import com.galmerom.botbekalut.data.RefreshOutcome
import com.galmerom.botbekalut.data.LocalAnnotationsStore
import com.galmerom.botbekalut.data.ReadLaterStore
import com.galmerom.botbekalut.data.SettingsStore
import com.galmerom.botbekalut.data.UiConfigStore
import com.galmerom.botbekalut.domain.UiConfig
import com.galmerom.botbekalut.domain.chooseUiConfig
import com.galmerom.botbekalut.domain.ALLOWED_EMAIL
import com.galmerom.botbekalut.domain.filterMessagesForOwner
import com.galmerom.botbekalut.domain.filterPagesForOwner
import com.galmerom.botbekalut.domain.isAllowedSignInEmail
import com.galmerom.botbekalut.domain.ownerKeyForEmail
import com.galmerom.botbekalut.domain.AppSettings
import com.galmerom.botbekalut.domain.ReadLaterState
import com.galmerom.botbekalut.domain.LocalAnnotationsState
import com.galmerom.botbekalut.domain.withCreatedTag
import com.galmerom.botbekalut.domain.withHighlightToggled
import com.galmerom.botbekalut.domain.withSavedAnnotationsDeleted
import com.galmerom.botbekalut.domain.withSavedNote
import com.galmerom.botbekalut.domain.withSavedTagToggled
import com.galmerom.botbekalut.domain.withTagDeleted
import com.galmerom.botbekalut.domain.withTagRenamed
import com.galmerom.botbekalut.domain.clearReadLater
import com.galmerom.botbekalut.domain.pruneExpiredReadLater
import com.galmerom.botbekalut.domain.isReadLaterMarked
import com.galmerom.botbekalut.domain.removeReadLater
import com.galmerom.botbekalut.domain.toggleReadLater
import com.galmerom.botbekalut.domain.withReadLaterAnchor
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.FeedbackMutation
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.GAL_OWNER_KEY
import com.galmerom.botbekalut.domain.MOM_PICK_STATUS_SENT
import com.galmerom.botbekalut.domain.MomArticle
import com.galmerom.botbekalut.domain.MomPickMutation
import com.galmerom.botbekalut.domain.momButtonVisibleForEmail
import com.galmerom.botbekalut.domain.momPickMapKey
import com.galmerom.botbekalut.domain.momPickMutation
import com.galmerom.botbekalut.domain.nextMomPickStatus
import com.galmerom.botbekalut.domain.NewsItemSelection
import com.galmerom.botbekalut.domain.PageEntry
import com.galmerom.botbekalut.domain.ScrollResyncTrigger
import com.galmerom.botbekalut.domain.feedbackMapKey
import com.galmerom.botbekalut.domain.feedbackMutation
import com.galmerom.botbekalut.domain.newsItemSelection
import com.galmerom.botbekalut.domain.nextScrollResyncNonce
import com.galmerom.botbekalut.domain.selectionAfterMessageTap
import com.galmerom.botbekalut.domain.shouldTriggerScrollResync
import com.galmerom.botbekalut.domain.ScrollAnchor
import com.galmerom.botbekalut.domain.WEB_CLIENT_ID
import com.galmerom.botbekalut.domain.mergeKnownBots
import com.galmerom.botbekalut.domain.orderedCatalog
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SavedType
import com.galmerom.botbekalut.domain.MESSAGE_RETENTION_MS
import com.galmerom.botbekalut.domain.generateSavedMediaFileName
import com.galmerom.botbekalut.domain.inDisplayWindow
import com.galmerom.botbekalut.domain.mimeForSavedMedia
import com.galmerom.botbekalut.data.SavedMediaStorage
import android.widget.Toast
import com.galmerom.botbekalut.domain.displayAt
import com.galmerom.botbekalut.domain.isReleased
import com.galmerom.botbekalut.domain.releasedClearCursor
import com.galmerom.botbekalut.domain.fullMessageBookmarkText
import com.galmerom.botbekalut.domain.isMessageAlreadySaved
import com.galmerom.botbekalut.domain.snippetWithLinks
import com.galmerom.botbekalut.domain.targetMessageIdAfterDelete
import com.galmerom.botbekalut.domain.topicFor
import com.galmerom.botbekalut.domain.applyPullUnreadFromDatabase
import com.galmerom.botbekalut.domain.mergeRetainedPulledMessages
import com.galmerom.botbekalut.domain.displayedBotButtons
import com.galmerom.botbekalut.domain.displayedBotMessages
import com.galmerom.botbekalut.domain.displayedFeedMessages
import com.galmerom.botbekalut.domain.feedBotOrder
import com.galmerom.botbekalut.domain.readLaterIds
import com.galmerom.botbekalut.domain.resolveDisplayedBot
import com.galmerom.botbekalut.fcm.ChatEvents
import com.galmerom.botbekalut.fcm.NotificationCenter
import com.galmerom.botbekalut.fcm.TokenStore
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

data class ScrollCommand(
    val botId: String,
    val messageId: String?,
    val highlight: Boolean,
    val offset: Int,
    val nonce: Long,
)

sealed interface Gate {
    data object Loading : Gate
    data object SignedOut : Gate
    data class Denied(val email: String?) : Gate
    data class Ready(val uid: String, val email: String) : Gate
}

data class UiState(
    val gate: Gate = Gate.Loading,
    val messages: List<ChatMessage> = emptyList(),
    val pages: List<PageEntry> = emptyList(),
    val hiddenPageIds: Set<String> = emptySet(),
    val settings: AppSettings = AppSettings(),
    val refreshing: Boolean = false,
    val signingIn: Boolean = false,
    val authError: String? = null,
    val activeBotId: String? = null,
    /** When set, [activeBotId] shows every DB message for this bot in the normal chat list. */
    val databaseHistoryBotId: String? = null,
    val databaseHistoryLoading: Boolean = false,
    /** Local deletes while [databaseHistoryBotId] is active (hidden in that view until exit). */
    val databaseHistorySessionDeletedIds: Set<String> = emptySet(),
    /** Local-only «קריאה מאוחרת» queue; never synced to Firestore. */
    val readLater: ReadLaterState = ReadLaterState(),
    /** Local-only notes/tags/highlights (1.1.1); never synced to Firestore. */
    val localAnnotations: LocalAnnotationsState = LocalAnnotationsState(),
    val newsItemSelection: NewsItemSelection? = null,
    /** messageId|itemKey → "up" / "down" */
    val feedbackRatings: Map<String, String> = emptyMap(),
    /** «לאמא» picks: messageId|itemKey → "pending" / "sent" (Gal + koreh only). */
    val momPickStatuses: Map<String, String> = emptyMap(),
    val scrollResyncNonce: Long = 0L,
    val feedNow: Long = System.currentTimeMillis(),
    val pulledOlderMessageIds: Set<String> = emptySet(),
)

fun UiState.displayedFeed(): List<ChatMessage> = displayedFeedMessages(
    messages = messages,
    settings = settings,
    readLaterIds = readLater.readLaterIds(),
    now = feedNow,
    pulledOlderIds = pulledOlderMessageIds,
)

fun UiState.displayedButtons(): List<com.galmerom.botbekalut.domain.BotButton> = displayedBotButtons(
    displayed = displayedFeed(),
    allMessages = messages,
    settings = settings,
    databaseHistoryBotId = databaseHistoryBotId,
    sessionDeletedIds = databaseHistorySessionDeletedIds,
    now = feedNow,
)

class BotBekalutViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val readLaterStore = ReadLaterStore(app)
    private val readLaterMutex = Mutex()
    private val localAnnotationsStore = LocalAnnotationsStore(app)
    private val localAnnotationsMutex = Mutex()
    private val cache = MessageCache(app)
    private val repo = FirestoreRepository()
    private val uiConfigStore = UiConfigStore(app)
    private val auth = FirebaseAuth.getInstance()
    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private val settingsMutex = Mutex()
    private val settingsReady = CompletableDeferred<Unit>()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts = _toasts.asSharedFlow()

    /** One-shot undo offers (delete / «נקה», 1.1.0): message + «ביטול» action. */
    data class UndoEvent(val message: String, val nonce: Long)

    private val _undoEvents = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    val undoEvents = _undoEvents.asSharedFlow()
    private var pendingUndo: (() -> Unit)? = null

    fun performUndo() {
        val undo = pendingUndo ?: return
        pendingUndo = null
        undo()
    }

    private fun offerUndo(message: String, undo: () -> Unit) {
        pendingUndo = undo
        viewModelScope.launch { _undoEvents.emit(UndoEvent(message, System.nanoTime())) }
    }

    private val _scroll = MutableStateFlow<ScrollCommand?>(null)
    val scroll: StateFlow<ScrollCommand?> = _scroll.asStateFlow()

    private val _saved = MutableStateFlow<List<SavedSnippet>>(emptyList())
    val saved: StateFlow<List<SavedSnippet>> = _saved.asStateFlow()

    /**
     * Remote UI config (`config/ui`, 1.0.21): starts from the local cache
     * (or built-in defaults) without waiting for the network, then refreshes
     * in the background on startup, on foreground and after sign-in. A
     * failed or missing remote document keeps the current value silently.
     */
    private val _uiConfig = MutableStateFlow(uiConfigStore.load())
    val uiConfig: StateFlow<UiConfig> = _uiConfig.asStateFlow()

    /** Bots showing full DB history in the normal chat list (session only). */
    private val databaseHistoryBots = mutableSetOf<String>()

    private var activeUid: String? = null
    private var appliedTopics: Set<String>? = null
    private val positioned = mutableSetOf<String>()
    private var remoteWrite: Job? = null
    private var consumedLaunch: String? = null
    private var pendingLaunch: PendingLaunch? = null
    private var manualEmptyBotId: String? = null

    private class RemovalUndo(val botId: String) {
        var switched: Boolean = false
    }
    private var removalUndo: RemovalUndo? = null

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        viewModelScope.launch { onAuth(firebaseAuth.currentUser) }
    }

    init {
        viewModelScope.launch {
            var first = true
            store.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
                if (first) {
                    first = false
                    settingsReady.complete(Unit)
                }
                syncTopics(settings)
            }
        }
        viewModelScope.launch {
            readLaterStore.state.collect { readLater ->
                // 7-day expiry (1.1.0): expired entries leave «קריאה מאוחרת» on
                // load and no longer hide their message from the main feed.
                val pruned = pruneExpiredReadLater(readLater, System.currentTimeMillis())
                _state.update { it.copy(readLater = pruned) }
                // Messages already in «קריאה מאוחרת» before 1.1.5 get the moved
                // status too, so removing them later does not bring them back.
                rememberMovedToReadLater(pruned.readLaterIds())
                if (pruned != readLater) {
                    updateReadLater { pruneExpiredReadLater(it, System.currentTimeMillis()) }
                }
            }
        }
        viewModelScope.launch {
            localAnnotationsStore.state.collect { annotations ->
                _state.update { it.copy(localAnnotations = annotations) }
            }
        }
        viewModelScope.launch {
            ChatEvents.refreshes.collect { refresh(userInitiated = false) }
        }
        viewModelScope.launch {
            ChatEvents.tokens.collect { token ->
                val uid = (_state.value.gate as? Gate.Ready)?.uid ?: return@collect
                runCatching { repo.saveToken(uid, token) }
            }
        }
        viewModelScope.launch {
            _state.collect { reconcileDisplayedBot() }
        }
        viewModelScope.launch {
            while (true) {
                val current = _state.value
                val now = System.currentTimeMillis()
                var nextBoundary = Long.MAX_VALUE
                for (message in current.messages) {
                    for (boundary in longArrayOf(
                        message.publishedAt + com.galmerom.botbekalut.domain.DISPLAY_WINDOW_MS,
                        message.publishedAt + MESSAGE_RETENTION_MS,
                        message.publishAt ?: Long.MAX_VALUE,
                    )) {
                        if (boundary > current.feedNow && boundary < nextBoundary) nextBoundary = boundary
                    }
                }
                if (nextBoundary <= now) {
                    _state.update { it.copy(feedNow = now) }
                } else {
                    val wait = if (nextBoundary == Long.MAX_VALUE) 30_000L else (nextBoundary - now).coerceIn(1L, 30_000L)
                    delay(wait)
                }
            }
        }
        auth.addAuthStateListener(authListener)
        refreshUiConfig()
    }

    fun signIn(context: Context) {
        if (_state.value.signingIn) return
        viewModelScope.launch {
            _state.update { it.copy(signingIn = true, authError = null) }
            try {
                val credentialManager = CredentialManager.create(context)
                val option = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val result = credentialManager.getCredential(context, request)
                val credential = result.credential
                if (
                    credential !is CustomCredential ||
                    credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    _state.update { it.copy(signingIn = false, authError = "הכניסה נכשלה. נסה שוב.") }
                    return@launch
                }
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
                auth.signInWithCredential(firebaseCredential).await()
                _state.update { it.copy(signingIn = false, authError = null) }
            } catch (_: GetCredentialCancellationException) {
                _state.update { it.copy(signingIn = false, authError = "הכניסה בוטלה.") }
            } catch (_: Exception) {
                _state.update { it.copy(signingIn = false, authError = "הכניסה נכשלה. נסה שוב.") }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            val gate = _state.value.gate as? Gate.Ready
            val token = TokenStore.read(getApplication())
            if (gate != null && token != null) {
                runCatching { repo.deleteToken(gate.uid, token) }
            }
            appliedTopics.orEmpty().forEach { topic ->
                FirebaseMessaging.getInstance().unsubscribeFromTopic(topic)
            }
            appliedTopics = null
            NotificationCenter.clearAll(getApplication())
            cache.clear()
            runCatching {
                CredentialManager.create(getApplication()).clearCredentialState(ClearCredentialStateRequest())
            }
            activeUid = null
            positioned.clear()
            pendingLaunch = null
            updateReadLater { clearReadLater() }
            auth.signOut()
            _state.update {
                it.copy(
                    gate = Gate.SignedOut,
                    messages = emptyList(),
                    pages = emptyList(),
                    hiddenPageIds = emptySet(),
                    refreshing = false,
                    signingIn = false,
                    activeBotId = null,
                    newsItemSelection = null,
                    feedbackRatings = emptyMap(),
                    momPickStatuses = emptyMap(),
                    scrollResyncNonce = 0L,
                )
            }
        }
    }

    /** Background `config/ui` fetch; never blocks or errors into the UI. */
    fun refreshUiConfig() {
        viewModelScope.launch {
            val remote = repo.fetchUiConfig()
            val chosen = chooseUiConfig(remote, _uiConfig.value)
            if (remote != null) {
                _uiConfig.value = chosen
                uiConfigStore.save(chosen)
            }
        }
    }

    fun refresh(userInitiated: Boolean) {
        val gate = _state.value.gate as? Gate.Ready ?: return
        manualEmptyBotId = null
        _state.update { it.copy(feedNow = System.currentTimeMillis()) }
        reconcileDisplayedBot()
        if (_state.value.refreshing && !userInitiated) return
        viewModelScope.launch { refreshNow(gate.uid, userInitiated) }
    }

    fun onBotSettled(botId: String) = settleBot(botId, manual = false)

    fun selectBotManually(botId: String) = settleBot(botId, manual = true)

    private fun settleBot(botId: String, manual: Boolean) {
        if (botId.isBlank()) return
        if (manual) {
            manualEmptyBotId = botId.takeIf {
                _state.value.displayedFeed().none { it.botId == botId }
            }
        } else if (_state.value.activeBotId != botId) {
            val displayed = _state.value.displayedFeed()
            val active = _state.value.activeBotId
            // Ignore a stale pager callback while an automatic switch is in progress.
            if (displayed.none { it.botId == botId } &&
                displayed.any { it.botId == active } &&
                _state.value.databaseHistoryBotId != botId
            ) {
                return
            }
            manualEmptyBotId = null
        }
        if (_state.value.activeBotId != botId) {
            CrashReporter.activeBotId = botId
            _state.update { it.copy(activeBotId = botId) }
        }
        if (_state.value.settings.lastBotId != botId) {
            updateSettings { it.copy(lastBotId = botId) }
        }
        if (botId !in positioned && messagesFor(botId).isNotEmpty()) {
            positioned += botId
            emitScroll(botId)
        }
    }

    fun revealUnread(botId: String) {
        if (messagesFor(botId).isEmpty()) return
        emitScroll(botId)
    }

    fun consumeLaunch(botId: String?, openUnread: Boolean, issuedAt: Long) {
        val key = "${botId.orEmpty()}|$openUnread|$issuedAt"
        if (key == consumedLaunch) return
        consumedLaunch = key
        if (botId.isNullOrBlank() && !openUnread) return
        pendingLaunch = PendingLaunch(botId, openUnread)
        applyPendingLaunch()
    }

    fun saveAnchor(botId: String, messageId: String, offset: Int) {
        val current = _state.value.settings.scrollAnchors[botId]
        if (current?.messageId == messageId && current.offset == offset) return
        updateSettings { it.copy(scrollAnchors = it.scrollAnchors + (botId to ScrollAnchor(messageId, offset))) }
    }

    fun markReadToEnd(botId: String) {
        val latest = messagesFor(botId).maxOfOrNull { it.displayAt() } ?: return
        val current = _state.value.settings.readCursors[botId] ?: 0L
        if (latest <= current) return
        updateSettings { it.copy(readCursors = it.readCursors + (botId to latest)) }
        NotificationCenter.clearBot(getApplication(), botId)
        reconcileNotificationsForUnread()
    }

    fun pullAllUnreadFromDatabase() {
        if (_state.value.gate !is Gate.Ready) return
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            val now = System.currentTimeMillis()
            val settings = _state.value.settings
            val botIds = (
                orderedCatalog(settings).map { it.id } +
                    _state.value.messages.map { it.botId } +
                    settings.knownBots.map { it.id }
                )
                .filter { it.isNotBlank() }
                .distinct()
            val fetched = buildList {
                for (botId in botIds) {
                    val batch = runCatching {
                        repo.fetchBotRetention(botId, signedInEmail(), now)
                    }.getOrDefault(emptyList())
                    addAll(batch)
                }
            }
            val result = applyPullUnreadFromDatabase(_state.value.messages, fetched, settings, now)
            val pulledOlder = (
                _state.value.pulledOlderMessageIds +
                    fetched.filter { message ->
                        !inDisplayWindow(message.publishedAt, now) &&
                            message.publishedAt > now - MESSAGE_RETENTION_MS &&
                            message.id !in settings.locallyDeletedMessageIds &&
                            message.displayAt() > (settings.readCursors[message.botId] ?: 0L)
                    }.map { it.id }
                ).intersect(result.mergedMessages.map { it.id }.toSet())
            val updatedSettings = _state.value.settings.copy(
                clearedBefore = result.clearedBefore,
                readCursors = result.readCursors,
            )
            updateSettings {
                it.copy(
                    clearedBefore = result.clearedBefore,
                    readCursors = result.readCursors,
                )
            }
            _state.update {
                it.copy(
                    refreshing = false,
                    messages = result.mergedMessages,
                    feedNow = now,
                    pulledOlderMessageIds = pulledOlder,
                )
            }
            cache.save(
                result.mergedMessages,
                _state.value.pages,
                _state.value.hiddenPageIds,
                now,
                updatedSettings,
                pulledOlder,
            )
            _toasts.emit(
                if (result.pulledCount > 0) {
                    "נמשכו ${result.pulledCount} הודעות"
                } else {
                    "אין הודעות חדשות במסד"
                },
            )
            reconcileNotificationsForUnread()
        }
    }

    /**
     * One shot: release every message that already exists with a future `publish_at`, on every bot.
     * Parts created after this press follow their own `publish_at` until the next press.
     */
    fun pullScheduledNow() {
        val now = System.currentTimeMillis()
        val settings = _state.value.settings
        val upcoming = _state.value.messages.count { message ->
            message.displayAt() > (settings.clearedBefore[message.botId] ?: 0L) &&
                !message.isReleased(now) &&
                message.publishedAt > settings.pulledBefore
        }
        updateSettings { it.copy(pulledBefore = now) }
        viewModelScope.launch {
            _toasts.emit(if (upcoming > 0) "הוצגו ההודעות העתידיות" else "אין הודעות עתידיות")
        }
    }

    fun saveSnippet(message: ChatMessage, snippet: String) {
        val text = snippetWithLinks(message.content, snippet).trim()
        if (text.isEmpty() || _state.value.gate !is Gate.Ready) return
        viewModelScope.launch {
            val ok = runCatching {
                repo.saveSnippet(
                    snippet = text,
                    botId = message.botId,
                    botName = message.botName,
                    publishedAt = message.publishedAt,
                    messageId = message.id,
                    ownerKey = ownerKeyForEmail(signedInEmail()),
                )
            }.isSuccess
            if (ok) {
                _toasts.emit("נשמר")
                reloadSaved()
            } else {
                _toasts.emit("לא הצלחתי לשמור")
            }
        }
    }

    fun saveFullMessage(message: ChatMessage) {
        val text = fullMessageBookmarkText(message)
        if (text.isEmpty() || _state.value.gate !is Gate.Ready) return
        if (isMessageAlreadySaved(_saved.value, message.id)) return
        viewModelScope.launch {
            val ok = runCatching {
                repo.saveSnippet(
                    snippet = text,
                    botId = message.botId,
                    botName = message.botName,
                    publishedAt = message.publishedAt,
                    messageId = message.id,
                    ownerKey = ownerKeyForEmail(signedInEmail()),
                )
            }.isSuccess
            if (ok) {
                _toasts.emit("נשמר לשמורים")
                reloadSaved()
            } else {
                _toasts.emit("לא הצלחתי לשמור")
            }
        }
    }

    fun deleteSaved(snippet: SavedSnippet) {
        if (snippet.id.isBlank() || _state.value.gate !is Gate.Ready) return
        viewModelScope.launch {
            val ok = runCatching { repo.deleteSaved(snippet.id) }.isSuccess
            if (ok) {
                // Deleting a saved item deletes its local note/tags/highlights.
                updateLocalAnnotations {
                    withSavedAnnotationsDeleted(it, snippet.id, snippet.messageId)
                }
                SavedMediaStorage.deleteLocal(getApplication(), snippet.localFileName)
                _toasts.emit("נמחק")
                reloadSaved()
            } else {
                _toasts.emit("לא הצלחתי למחוק")
            }
        }
    }

    fun saveImageToSaved(message: ChatMessage, url: String, alt: String) {
        if (url.isBlank() || _state.value.gate !is Gate.Ready) return
        viewModelScope.launch {
            persistSavedMedia(
                message = message,
                url = url,
                type = SavedType.IMAGE,
                snippet = alt.trim().ifBlank { "תמונה" },
                showProgress = false,
            )
        }
    }

    fun saveVideoToSaved(message: ChatMessage, url: String) {
        if (url.isBlank() || _state.value.gate !is Gate.Ready) return
        viewModelScope.launch {
            persistSavedMedia(
                message = message,
                url = url,
                type = SavedType.VIDEO,
                snippet = "סרטון",
                showProgress = true,
            )
        }
    }

    private suspend fun persistSavedMedia(
        message: ChatMessage,
        url: String,
        type: SavedType,
        snippet: String,
        showProgress: Boolean,
    ) {
        val app = getApplication<Application>()
        if (showProgress) {
            Toast.makeText(app, "שומר…", Toast.LENGTH_SHORT).show()
        }
        val fileName = generateSavedMediaFileName(type, message.id, url)
        val mime = mimeForSavedMedia(type, url)
        val downloaded = SavedMediaStorage.download(app, url, fileName)
        if (!downloaded) {
            SavedMediaStorage.deleteLocal(app, fileName)
            Toast.makeText(app, "השמירה נכשלה", Toast.LENGTH_LONG).show()
            return
        }
        val ok = runCatching {
            repo.saveSnippet(
                snippet = snippet,
                botId = message.botId,
                botName = message.botName,
                publishedAt = message.publishedAt,
                messageId = message.id,
                type = type,
                mediaUrl = url,
                localFileName = fileName,
                mime = mime,
                ownerKey = ownerKeyForEmail(signedInEmail()),
            )
        }.isSuccess
        if (ok) {
            Toast.makeText(app, "נשמר בשמורים", Toast.LENGTH_SHORT).show()
            reloadSaved()
        } else {
            SavedMediaStorage.deleteLocal(app, fileName)
            Toast.makeText(app, "השמירה נכשלה", Toast.LENGTH_LONG).show()
        }
    }

    fun reloadSaved() {
        if (_state.value.gate !is Gate.Ready) return
        viewModelScope.launch {
            val loaded = runCatching { repo.loadSaved(signedInEmail()) }.getOrNull() ?: return@launch
            _saved.value = loaded
        }
    }

    fun clearFeed(botId: String) {
        val previousCleared = _state.value.settings.clearedBefore[botId]
        val previousCursor = _state.value.settings.readCursors[botId]
        val now = System.currentTimeMillis()
        val latest = releasedClearCursor(
            _state.value.messages,
            botId,
            now,
            _state.value.settings.pulledBefore,
        ) ?: return
        beginRemoval(botId)
        applyFeedSettings {
            it.copy(
                clearedBefore = it.clearedBefore + (botId to maxOf(latest, it.clearedBefore[botId] ?: 0L)),
                readCursors = it.readCursors + (botId to maxOf(latest, it.readCursors[botId] ?: 0L)),
            )
        }
        reconcileDisplayedBot()
        val removal = removalUndo
        NotificationCenter.clearBot(getApplication(), botId)
        reconcileNotificationsForUnread()
        offerUndo("ההודעות נוקו — ביטול") {
            restoreFeedSettings(removal) { settings ->
                settings.copy(
                    clearedBefore = if (previousCleared == null) {
                        settings.clearedBefore - botId
                    } else {
                        settings.clearedBefore + (botId to previousCleared)
                    },
                    readCursors = if (previousCursor == null) {
                        settings.readCursors - botId
                    } else {
                        settings.readCursors + (botId to previousCursor)
                    },
                )
            }
        }
    }

    fun setTheme(themeId: String) = updateSettings { it.copy(themeId = themeId) }

    fun setFont(fontId: String) = updateSettings { it.copy(fontScale = fontId) }

    /** «ריווח בין השורות» (R5-5): persisted like font size, in AppSettings. */
    fun setLineSpacing(lineSpacingId: String) =
        updateSettings { it.copy(lineSpacing = lineSpacingId) }

    // ---- Local annotations (1.1.1): notes, tags, highlights, device only ----

    fun setSavedNote(savedId: String, note: String) =
        updateLocalAnnotations { withSavedNote(it, savedId, note) }

    fun createTag(tag: String) =
        updateLocalAnnotations { withCreatedTag(it, tag) }

    fun toggleSavedTag(savedId: String, tag: String) =
        updateLocalAnnotations { withSavedTagToggled(it, savedId, tag) }

    fun renameTag(oldTag: String, newTag: String) =
        updateLocalAnnotations { withTagRenamed(it, oldTag, newTag) }

    fun deleteTag(tag: String) =
        updateLocalAnnotations { withTagDeleted(it, tag) }

    fun toggleHighlight(messageId: String, text: String) =
        updateLocalAnnotations { withHighlightToggled(it, messageId, text) }

    private fun updateLocalAnnotations(
        block: (LocalAnnotationsState) -> LocalAnnotationsState,
    ) {
        viewModelScope.launch {
            localAnnotationsMutex.withLock { localAnnotationsStore.update(block) }
        }
    }

    fun setMuted(botId: String, muted: Boolean) {
        updateSettings { settings ->
            val next = if (muted) settings.mutedBotIds + botId else settings.mutedBotIds - botId
            settings.copy(mutedBotIds = next.distinct())
        }
    }

    fun moveBot(botId: String, delta: Int) {
        val ids = orderedCatalog(_state.value.settings).map { it.id }.toMutableList()
        val index = ids.indexOf(botId)
        val target = index + delta
        if (index < 0 || target !in ids.indices) return
        val item = ids.removeAt(index)
        ids.add(target, item)
        updateSettings { it.copy(botOrder = ids) }
    }

    fun setPageHidden(canvasId: String, hidden: Boolean) {
        val gate = _state.value.gate as? Gate.Ready ?: return
        val before = _state.value.hiddenPageIds
        val after = if (hidden) before + canvasId else before - canvasId
        _state.update { it.copy(hiddenPageIds = after) }
        viewModelScope.launch {
            val ok = runCatching {
                if (hidden) repo.hidePage(gate.uid, canvasId) else repo.unhidePage(gate.uid, canvasId)
            }.isSuccess
            if (!ok) {
                _state.update { it.copy(hiddenPageIds = before) }
                _toasts.emit("לא הצלחתי לעדכן")
            } else {
                cache.saveHidden(after, System.currentTimeMillis())
            }
        }
    }

    fun markNotificationAsked() = updateSettings { it.copy(askedNotificationPermission = true) }

    fun deleteMessageLocally(messageId: String) {
        if (messageId.isBlank()) return
        val message = _state.value.messages.find { it.id == messageId }
        val botId = message?.botId.orEmpty()
        val messagesBefore = if (botId.isNotBlank()) messagesFor(botId) else emptyList()
        val anchorMessageId = targetMessageIdAfterDelete(messagesBefore, messageId)
        val inDatabaseHistory = _state.value.databaseHistoryBotId == botId
        val previousAnchor = if (botId.isNotBlank()) {
            _state.value.settings.scrollAnchors[botId]
        } else {
            null
        }
        val removedReadLaterEntry = _state.value.readLater.entries
            .firstOrNull { it.message.id == messageId }
        beginRemoval(botId)
        applyFeedSettings { settings ->
            var next = settings.copy(locallyDeletedMessageIds = settings.locallyDeletedMessageIds + messageId)
            if (anchorMessageId != null && botId.isNotBlank()) {
                next = next.copy(scrollAnchors = next.scrollAnchors + (botId to ScrollAnchor(anchorMessageId, 0)))
            }
            next
        }
        if (inDatabaseHistory) {
            _state.update {
                it.copy(databaseHistorySessionDeletedIds = it.databaseHistorySessionDeletedIds + messageId)
            }
        }
        // Deleting a message from its bot feed also removes its «קריאה מאוחרת»
        // entry permanently, so it cannot resurface there. (Deleting from the
        // read-later feed itself does the opposite: entry only, bot feed untouched.)
        updateReadLater { removeReadLater(it, messageId) }
        // No ScrollCommand here: it raced the UI post-delete reset (applied on the
        // stale list, then blocked by its applied-nonce guard after the removal
        // landed). BotMessageList owns the reset once the deletion is visible, and
        // the saved anchor above already points at the next message with offset 0.
        if (_state.value.newsItemSelection?.messageId == messageId) {
            _state.update { it.copy(newsItemSelection = null) }
        }
        reconcileDisplayedBot()
        val removal = removalUndo
        reconcileNotificationsForUnread()
        offerUndo("ההודעה נמחקה — ביטול") {
            restoreFeedSettings(removal) { settings ->
                var next = settings.copy(
                    locallyDeletedMessageIds = settings.locallyDeletedMessageIds - messageId,
                )
                if (botId.isNotBlank()) {
                    next = next.copy(
                        scrollAnchors = if (previousAnchor == null) {
                            next.scrollAnchors - botId
                        } else {
                            next.scrollAnchors + (botId to previousAnchor)
                        },
                    )
                }
                next
            }
            if (inDatabaseHistory) {
                _state.update {
                    it.copy(databaseHistorySessionDeletedIds = it.databaseHistorySessionDeletedIds - messageId)
                }
            }
            if (removedReadLaterEntry != null) {
                updateReadLater { current ->
                    if (current.entries.any { it.message.id == messageId }) {
                        current
                    } else {
                        current.copy(entries = current.entries + removedReadLaterEntry)
                    }
                }
            }
        }
    }

    fun selectNewsItem(messageId: String, startBlockIndex: Int) {
        _state.update { it.copy(newsItemSelection = newsItemSelection(messageId, startBlockIndex)) }
    }

    fun onMessageTapped(messageId: String) {
        _state.update { state ->
            state.copy(newsItemSelection = selectionAfterMessageTap(state.newsItemSelection, messageId))
        }
    }

    fun clearNewsItemSelection() {
        _state.update { it.copy(newsItemSelection = null) }
    }

    /**
     * Navigates from a search result to that message in its bot feed,
     * highlighted. A message hidden by «נקה» or a not-yet-released part is
     * revealed first (the user explicitly searched for it), by lowering the
     * clear cursor / raising the pull cursor just enough, like «משוך הכל».
     * Settings are applied to state synchronously so the bot chip and the
     * message row exist before the scroll command lands; persistence follows
     * through the normal settings path.
     */
    fun openFeedMessage(botId: String, messageId: String) {
        if (botId.isBlank() || messageId.isBlank()) return
        val message = _state.value.messages.firstOrNull {
            it.id == messageId && it.botId == botId
        } ?: return
        val historyBotId = _state.value.databaseHistoryBotId
        if (historyBotId != null && historyBotId != botId) {
            exitBotDatabaseHistory()
        }
        val settings = _state.value.settings
        var nextSettings = settings.copy(lastBotId = botId)
        if (_state.value.databaseHistoryBotId != botId) {
            val cleared = settings.clearedBefore[botId] ?: 0L
            if (message.displayAt() <= cleared) {
                nextSettings = nextSettings.copy(
                    clearedBefore = nextSettings.clearedBefore +
                        (botId to (message.displayAt() - 1L)),
                )
            }
            if (!message.isReleased(System.currentTimeMillis()) &&
                message.publishedAt > nextSettings.pulledBefore
            ) {
                nextSettings = nextSettings.copy(pulledBefore = message.publishedAt)
            }
        }
        if (nextSettings != settings) {
            _state.update { it.copy(settings = nextSettings) }
            val revealClearedBefore = nextSettings.clearedBefore[botId]
            val revealPulledBefore = nextSettings.pulledBefore
            updateSettings { current ->
                var updated = current.copy(lastBotId = botId)
                if (revealClearedBefore != null &&
                    revealClearedBefore < (updated.clearedBefore[botId] ?: 0L)
                ) {
                    updated = updated.copy(
                        clearedBefore = updated.clearedBefore + (botId to revealClearedBefore),
                    )
                }
                if (revealPulledBefore > updated.pulledBefore) {
                    updated = updated.copy(pulledBefore = revealPulledBefore)
                }
                updated
            }
        }
        // The search scroll must win over the first-positioning scroll.
        positioned += botId
        manualEmptyBotId = null
        _state.update {
            val searchNow = System.currentTimeMillis()
            it.copy(
                activeBotId = botId,
                newsItemSelection = null,
                feedNow = searchNow,
                pulledOlderMessageIds = if (
                    !inDisplayWindow(message.publishedAt, searchNow) &&
                    message.publishedAt > searchNow - MESSAGE_RETENTION_MS
                ) {
                    it.pulledOlderMessageIds + message.id
                } else {
                    it.pulledOlderMessageIds
                },
            )
        }
        _scroll.value = ScrollCommand(
            botId = botId,
            messageId = messageId,
            highlight = true,
            offset = 0,
            nonce = System.nanoTime(),
        )
    }

    fun requestScrollResync(trigger: ScrollResyncTrigger) {
        if (!shouldTriggerScrollResync(trigger)) return
        _state.update { it.copy(scrollResyncNonce = nextScrollResyncNonce(it.scrollResyncNonce)) }
    }

    fun rateFeedback(message: ChatMessage, itemKey: String, text: String, tapped: FeedbackRating) {
        val gate = _state.value.gate as? Gate.Ready ?: return
        if (message.id.isBlank() || itemKey.isBlank()) return
        val key = feedbackMapKey(message.id, itemKey)
        val current = _state.value.feedbackRatings[key]
        val mutation = feedbackMutation(current, tapped)
        val owner = ownerKeyForEmail(gate.email)
        _state.update { state ->
            val next = state.feedbackRatings.toMutableMap()
            when (mutation) {
                is FeedbackMutation.Write -> next[key] = mutation.rating.wire
                FeedbackMutation.Delete -> next.remove(key)
            }
            state.copy(feedbackRatings = next)
        }
        viewModelScope.launch {
            val ok = runCatching {
                when (mutation) {
                    is FeedbackMutation.Write -> repo.saveFeedback(
                        owner = owner,
                        email = gate.email,
                        botId = message.botId,
                        botName = message.botName,
                        messageId = message.id,
                        itemKey = itemKey,
                        rating = mutation.rating,
                        text = text,
                    )
                    FeedbackMutation.Delete -> repo.deleteFeedback(owner, message.id, itemKey)
                }
            }.isSuccess
            if (!ok) {
                _state.update { state ->
                    val reverted = state.feedbackRatings.toMutableMap()
                    if (current == null) reverted.remove(key) else reverted[key] = current
                    state.copy(feedbackRatings = reverted)
                }
                _toasts.emit("לא הצלחתי לשמור דירוג")
            }
        }
    }

    fun reloadFeedback() {
        val gate = _state.value.gate as? Gate.Ready ?: return
        viewModelScope.launch {
            val loaded = runCatching {
                repo.loadFeedback(ownerKeyForEmail(gate.email))
            }.getOrNull() ?: return@launch
            _state.update { it.copy(feedbackRatings = loaded) }
        }
    }

    /**
     * Toggles one article's «לאמא» pick, with the same optimistic update and
     * rollback as [rateFeedback]. A sent pick is selected but inactive:
     * tapping it only explains «כבר נשלח» and never deletes or rewrites it.
     */
    fun toggleMomPick(message: ChatMessage, article: MomArticle, expanded: Boolean = false) {
        val gate = _state.value.gate as? Gate.Ready ?: return
        if (message.id.isBlank() || article.itemKey.isBlank()) return
        if (!momButtonVisibleForEmail(gate.email, message.botId)) return
        val key = momPickMapKey(message.id, article.itemKey)
        val current = _state.value.momPickStatuses[key]
        val mutation = momPickMutation(current, expanded)
        if (mutation == MomPickMutation.AlreadySent) {
            viewModelScope.launch { _toasts.emit("כבר נשלח") }
            return
        }
        _state.update { state ->
            val next = state.momPickStatuses.toMutableMap()
            val nextStatus = nextMomPickStatus(current, expanded)
            if (nextStatus == null) next.remove(key) else next[key] = nextStatus
            state.copy(momPickStatuses = next)
        }
        viewModelScope.launch {
            val result = runCatching {
                when (mutation) {
                    is MomPickMutation.WritePending ->
                        repo.saveMomPick(gate.email, message, article, mutation.expanded)
                    MomPickMutation.Delete ->
                        repo.deleteMomPick(message.id, article.itemKey)
                    MomPickMutation.AlreadySent -> MomPickWriteResult.AlreadySent
                }
            }.getOrNull()
            when (result) {
                MomPickWriteResult.Done -> Unit
                MomPickWriteResult.AlreadySent -> {
                    // Sent after our state loaded: show it as sent, keep the doc.
                    _state.update { state ->
                        state.copy(
                            momPickStatuses = state.momPickStatuses +
                                (key to MOM_PICK_STATUS_SENT),
                        )
                    }
                    _toasts.emit("כבר נשלח")
                }
                null -> {
                    _state.update { state ->
                        val reverted = state.momPickStatuses.toMutableMap()
                        if (current == null) reverted.remove(key) else reverted[key] = current
                        state.copy(momPickStatuses = reverted)
                    }
                    _toasts.emit("לא הצלחתי לשמור סימון לאמא")
                }
            }
        }
    }

    /**
     * Restores «לאמא» selections. Only Gal has picks; a failed load (for
     * example before the `bb_mom_picks` rules are deployed) leaves the feed
     * working with an empty state.
     */
    fun reloadMomPicks() {
        val gate = _state.value.gate as? Gate.Ready ?: return
        if (ownerKeyForEmail(gate.email) != GAL_OWNER_KEY) {
            _state.update { it.copy(momPickStatuses = emptyMap()) }
            return
        }
        viewModelScope.launch {
            val loaded = runCatching { repo.loadMomPicks() }.getOrDefault(emptyMap())
            _state.update { it.copy(momPickStatuses = loaded) }
        }
    }

    /**
     * Marks/unmarks a message for «קריאה מאוחרת». Local storage only.
     * Marking also records the id in [AppSettings.movedToReadLaterMessageIds], a
     * status separate from the local delete, so the message stays out of the bot
     * feed even after it leaves «קריאה מאוחרת». Unmarking keeps that status.
     */
    fun toggleReadLater(message: ChatMessage) {
        if (message.id.isBlank()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            var marked = false
            readLaterMutex.withLock {
                readLaterStore.update { current ->
                    marked = !current.isReadLaterMarked(message.id)
                    toggleReadLater(current, message, now)
                }
            }
            if (marked) rememberMovedToReadLater(setOf(message.id))
        }
    }

    /**
     * Removes one message from «קריאה מאוחרת» only. The id stays in
     * `movedToReadLaterMessageIds`, so the message does not return to the bot feed.
     */
    fun removeFromReadLater(messageId: String) {
        if (messageId.isBlank()) return
        rememberMovedToReadLater(setOf(messageId))
        updateReadLater { removeReadLater(it, messageId) }
    }

    /** Clears «קריאה מאוחרת»; the cleared messages stay out of the bot feeds. */
    fun clearReadLaterFeed() {
        rememberMovedToReadLater(_state.value.readLater.readLaterIds())
        updateReadLater { clearReadLater() }
    }

    /** Adds [ids] to the persisted moved-to-read-later status (never to the deleted set). */
    private fun rememberMovedToReadLater(ids: Set<String>) {
        val clean = ids.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (clean.isEmpty()) return
        if (_state.value.settings.movedToReadLaterMessageIds.containsAll(clean)) return
        updateSettings { it.copy(movedToReadLaterMessageIds = it.movedToReadLaterMessageIds + clean) }
    }

    fun saveReadLaterAnchor(messageId: String, offset: Int) {
        val current = _state.value.readLater
        if (current.anchorMessageId == messageId && current.anchorOffset == offset) return
        updateReadLater { withReadLaterAnchor(it, messageId, offset) }
    }

    private fun updateReadLater(block: (ReadLaterState) -> ReadLaterState) {
        viewModelScope.launch {
            readLaterMutex.withLock { readLaterStore.update(block) }
        }
    }

    fun loadAllBotMessages(botId: String, @Suppress("UNUSED_PARAMETER") botName: String) {
        if (_state.value.gate !is Gate.Ready || botId.isBlank()) return
        databaseHistoryBots += botId
        _state.update {
            it.copy(
                databaseHistoryBotId = botId,
                databaseHistoryLoading = true,
                activeBotId = botId,
                databaseHistorySessionDeletedIds = emptySet(),
            )
        }
        viewModelScope.launch {
            val loaded = runCatching { repo.fetchAllBotMessages(botId, signedInEmail()) }
            if (loaded.isFailure) {
                databaseHistoryBots -= botId
                _state.update {
                    it.copy(databaseHistoryBotId = null, databaseHistoryLoading = false)
                }
                _toasts.emit("לא הצלחתי לטעון מהמסד")
                return@launch
            }
            val now = System.currentTimeMillis()
            val retentionCutoff = now - MESSAGE_RETENTION_MS
            val messages = loaded.getOrDefault(emptyList())
                .filter { it.publishedAt > retentionCutoff }
                .let { filterMessagesForOwner(it, ownerKeyForEmail(signedInEmail())) }
            _state.update { state ->
                val others = state.messages.filter { it.botId != botId }
                state.copy(
                    messages = (others + messages).sortedBy { it.displayAt() },
                    databaseHistoryLoading = false,
                    activeBotId = botId,
                )
            }
            if (messages.isEmpty()) {
                _toasts.emit("אין הודעות במסד לבוט הזה")
            }
            positioned -= botId
            positioned += botId
            emitScroll(botId)
            reconcileNotificationsForUnread()
        }
    }

    fun exitBotDatabaseHistory() {
        val botId = _state.value.databaseHistoryBotId ?: return
        databaseHistoryBots -= botId
        val now = System.currentTimeMillis()
        _state.update { state ->
            val trimmed = state.messages.filter { msg ->
                msg.botId != botId || inDisplayWindow(msg.publishedAt, now)
            }
            state.copy(
                messages = trimmed,
                databaseHistoryBotId = null,
                databaseHistorySessionDeletedIds = emptySet(),
            )
        }
        positioned -= botId
        positioned += botId
        emitScroll(botId)
    }

    override fun onCleared() {
        auth.removeAuthStateListener(authListener)
    }

    private suspend fun onAuth(user: FirebaseUser?) {
        settingsReady.await()
        if (user == null) {
            if (_state.value.gate !is Gate.SignedOut) {
                activeUid = null
                _state.update { it.copy(gate = Gate.SignedOut, refreshing = false, signingIn = false) }
            }
            return
        }
        if (user.uid == activeUid && _state.value.gate is Gate.Ready) return
        runCatching { user.reload().await() }
        val fresh = auth.currentUser ?: user
        val email = fresh.email
        if (!isAllowedSignInEmail(email) || !fresh.isEmailVerified) {
            activeUid = null
            _state.update { it.copy(gate = Gate.Denied(email), signingIn = false, refreshing = false) }
            return
        }
        activeUid = fresh.uid
        val now = System.currentTimeMillis()
        val ownerKey = ownerKeyForEmail(email)
        val cachedRaw = cache.load(now, _state.value.settings)
        val cached = cachedRaw.copy(
            messages = filterMessagesForOwner(cachedRaw.messages, ownerKey),
            pages = filterPagesForOwner(cachedRaw.pages, ownerKey),
        )
        val settings = _state.value.settings
        manualEmptyBotId = null
        removalUndo = null
        val active = pickBot(cached.messages, settings, cached.pulledOlderMessageIds)
        CrashReporter.setStage("signed_in")
        CrashReporter.activeBotId = active
        CrashReporter.flushPending(getApplication(), firestore)
        _state.update {
            it.copy(
                gate = Gate.Ready(fresh.uid, email ?: ALLOWED_EMAIL),
                messages = cached.messages,
                feedNow = now,
                pulledOlderMessageIds = cached.pulledOlderMessageIds,
                pages = cached.pages,
                hiddenPageIds = cached.hiddenPageIds.toSet(),
                signingIn = false,
                authError = null,
                activeBotId = active,
            )
        }
        rememberBots(cached.messages)
        refreshUiConfig()
        syncTopics(_state.value.settings)
        uploadToken(fresh.uid)
        pullRemoteSettings(fresh.uid)
        reloadSaved()
        reloadFeedback()
        reloadMomPicks()
        positionIfNeeded()
        refreshNow(fresh.uid, userInitiated = false)
        reconcileNotificationsForUnread()
    }

    private suspend fun refreshNow(uid: String, userInitiated: Boolean) {
        val before = _state.value.messages.map { it.id }.toSet()
        CrashReporter.setStage("refresh_start")
        _state.update { it.copy(refreshing = true) }
        val now = System.currentTimeMillis()
        when (val outcome = repo.refresh(uid, signedInEmail(), now)) {
            RefreshOutcome.Denied -> {
                _state.update { it.copy(gate = Gate.Denied((it.gate as? Gate.Ready)?.email), refreshing = false) }
            }
            RefreshOutcome.Failed -> {
                _state.update { it.copy(refreshing = false) }
                if (userInitiated) _toasts.emit("לא הצלחתי לרענן")
            }
            is RefreshOutcome.Success -> {
                val settings = _state.value.settings
                val previous = _state.value.messages
                val merged = mergeRetainedPulledMessages(outcome.messages, previous, settings, now)
                val shown = mergeDatabaseHistory(merged, now)
                cache.save(
                    shown,
                    outcome.pages,
                    outcome.hiddenPageIds,
                    now,
                    settings,
                    _state.value.pulledOlderMessageIds,
                )
                val added = shown.map { it.id }.toSet() - before
                manualEmptyBotId = null
                _state.update {
                    it.copy(messages = shown, feedNow = System.currentTimeMillis())
                }
                val beforeRefreshBot = _state.value.activeBotId
                val nextBot = resolvedBot(beforeRefreshBot ?: pickBot(shown, _state.value.settings))
                if (nextBot != null && nextBot != beforeRefreshBot) {
                    removalUndo?.let { if (it.botId == beforeRefreshBot) it.switched = true }
                }
                CrashReporter.setStage("refresh_ok")
                CrashReporter.activeBotId = nextBot
                _state.update {
                    it.copy(
                        refreshing = false,
                        messages = shown,
                        pages = outcome.pages,
                        hiddenPageIds = outcome.hiddenPageIds,
                        activeBotId = nextBot,
                    )
                }
                rememberBots(outcome.messages)
                syncTopics(_state.value.settings)
                reloadFeedback()
                reloadMomPicks()
                if (userInitiated && added.isEmpty()) _toasts.emit("אין עדכונים חדשים")
                positionIfNeeded()
                applyPendingLaunch()
                reconcileNotificationsForUnread()
            }
        }
    }

    private fun rememberBots(messages: List<ChatMessage>) {
        val merged = mergeKnownBots(_state.value.settings.knownBots, messages)
        if (merged != _state.value.settings.knownBots) {
            updateSettings { it.copy(knownBots = merged) }
        }
    }

    private suspend fun pullRemoteSettings(uid: String) {
        val remote = repo.loadSettings(uid) ?: return
        if (remote.updatedAt > _state.value.settings.updatedAt) {
            settingsMutex.withLock { store.update { remote.sanitized() } }
        }
    }

    @Suppress("DEPRECATION")
    private fun uploadToken(uid: String) {
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            TokenStore.save(getApplication(), token)
            viewModelScope.launch { runCatching { repo.saveToken(uid, token) } }
        }
    }

    private fun beginRemoval(botId: String) {
        manualEmptyBotId = null
        removalUndo = if (botId.isNotBlank() && _state.value.activeBotId == botId) RemovalUndo(botId) else null
        _state.update { it.copy(feedNow = System.currentTimeMillis()) }
    }

    private fun applyFeedSettings(block: (AppSettings) -> AppSettings) {
        _state.update { it.copy(settings = block(it.settings)) }
        updateSettings(block)
    }

    private fun restoreFeedSettings(removal: RemovalUndo?, block: (AppSettings) -> AppSettings) {
        applyFeedSettings(block)
        if (removal != null && removal.switched) {
            manualEmptyBotId = null
            removalUndo = null
            val botId = removal.botId
            _state.update {
                it.copy(activeBotId = botId, newsItemSelection = null, feedNow = System.currentTimeMillis())
            }
            updateSettings { it.copy(lastBotId = botId) }
            positioned += botId
            emitScroll(botId)
        }
    }

    private fun resolvedBot(currentBotId: String?): String? {
        val s = _state.value
        return resolveDisplayedBot(
            currentBotId = currentBotId,
            messages = s.messages,
            settings = s.settings,
            readLaterIds = s.readLater.readLaterIds(),
            now = s.feedNow,
            databaseHistoryBotId = s.databaseHistoryBotId,
            sessionDeletedIds = s.databaseHistorySessionDeletedIds,
            pulledOlderIds = s.pulledOlderMessageIds,
            allowEmptyCurrent = currentBotId != null && currentBotId == manualEmptyBotId,
        )
    }

    private fun nextBotWithMessages(currentBotId: String?): String? {
        val s = _state.value
        val buttons = displayedBotButtons(
            displayed = s.displayedFeed(),
            allMessages = s.messages,
            settings = s.settings,
            databaseHistoryBotId = null,
            sessionDeletedIds = s.databaseHistorySessionDeletedIds,
            now = s.feedNow,
        )
        return com.galmerom.botbekalut.domain.nextBotWithVisibleMessages(
            currentBotId,
            feedBotOrder(s.messages, s.settings),
            buttons,
        )
    }

    private fun reconcileDisplayedBot() {
        val s = _state.value
        if (s.gate !is Gate.Ready) return
        val current = s.activeBotId
        if (current != null && current == s.databaseHistoryBotId) return
        val displayed = s.displayedFeed()
        if (displayed.any { it.botId == current }) {
            if (manualEmptyBotId == current) manualEmptyBotId = null
            return
        }
        if (current != null && manualEmptyBotId == current) return
        val next = nextBotWithMessages(current) ?: return
        if (next == current) return
        removalUndo?.let { if (it.botId == current) it.switched = true }
        manualEmptyBotId = null
        _state.update { it.copy(activeBotId = next, newsItemSelection = null) }
        updateSettings { it.copy(lastBotId = next) }
        positioned += next
        emitScroll(next)
    }

    private fun positionIfNeeded() {
        _state.update { it.copy(feedNow = System.currentTimeMillis()) }
        reconcileDisplayedBot()
        val buttons = currentButtons()
        if (buttons.isEmpty()) return
        val preferred = _state.value.activeBotId ?: _state.value.settings.lastBotId
        val target = buttons.firstOrNull { it.id == preferred }?.id ?: buttons.first().id
        if (_state.value.activeBotId != target) {
            _state.update { it.copy(activeBotId = target) }
        }
        if (messagesFor(target).isEmpty()) return
        if (target !in positioned) {
            positioned += target
            emitScroll(target)
        }
        applyPendingLaunch()
    }

    private fun applyPendingLaunch() {
        val pending = pendingLaunch ?: return
        val buttons = currentButtons()
        if (buttons.isEmpty()) return
        val requested = when {
            !pending.botId.isNullOrBlank() && buttons.any { it.id == pending.botId } -> pending.botId
            !pending.botId.isNullOrBlank() && _state.value.messages.any { it.botId == pending.botId } -> pending.botId
            pending.openUnread -> buttons.firstOrNull { it.hasUnread }?.id ?: buttons.first().id
            else -> buttons.firstOrNull { it.hasUnread }?.id ?: buttons.first().id
        }
        manualEmptyBotId = null
        val resolved = resolvedBot(requested) ?: buttons.first().id
        pendingLaunch = null
        _state.update { it.copy(activeBotId = resolved) }
        updateSettings { it.copy(lastBotId = resolved) }
        positioned += resolved
        emitScroll(resolved)
    }

    private fun emitScroll(botId: String) {
        val messages = messagesFor(botId)
        if (messages.isEmpty()) return
        val cursor = _state.value.settings.readCursors[botId] ?: 0L
        val firstUnread = messages.firstOrNull { it.displayAt() > cursor }
        val anchor = _state.value.settings.scrollAnchors[botId]
        _scroll.value = when {
            firstUnread != null -> ScrollCommand(botId, firstUnread.id, highlight = true, offset = 0, nonce = System.nanoTime())
            !anchor?.messageId.isNullOrBlank() -> ScrollCommand(
                botId,
                anchor.messageId,
                highlight = false,
                offset = anchor.offset,
                nonce = System.nanoTime(),
            )
            else -> ScrollCommand(botId, messageId = null, highlight = false, offset = 0, nonce = System.nanoTime())
        }
    }

    private fun pickBot(
        messages: List<ChatMessage>,
        settings: AppSettings,
        pulledOlderIds: Set<String> = _state.value.pulledOlderMessageIds,
    ): String? =
        resolveDisplayedBot(
            currentBotId = settings.lastBotId.takeIf { it.isNotBlank() },
            messages = messages,
            settings = settings,
            readLaterIds = _state.value.readLater.readLaterIds(),
            now = System.currentTimeMillis(),
            pulledOlderIds = pulledOlderIds,
        )

    private fun currentButtons(): List<com.galmerom.botbekalut.domain.BotButton> =
        _state.value.displayedButtons()

    private suspend fun mergeDatabaseHistory(base: List<ChatMessage>, now: Long): List<ChatMessage> {
        if (databaseHistoryBots.isEmpty()) return base
        var merged = base
        val cutoff = now - MESSAGE_RETENTION_MS
        for (botId in databaseHistoryBots.toList()) {
            val extra = runCatching { repo.fetchAllBotMessages(botId, signedInEmail()) }.getOrNull() ?: continue
            val kept = filterMessagesForOwner(
                extra.filter { it.publishedAt > cutoff },
                ownerKeyForEmail(signedInEmail()),
            )
            val others = merged.filter { it.botId != botId }
            merged = (others + kept).sortedBy { it.displayAt() }
        }
        return merged
    }

    private fun reconcileNotificationsForUnread() {
        val unreadBots = currentButtons().count { it.hasUnread }
        NotificationCenter.clearAllWhenFullyRead(getApplication(), unreadBots)
    }

    private fun messagesFor(botId: String): List<ChatMessage> {
        val state = _state.value
        if (botId.isBlank()) return emptyList()
        return displayedBotMessages(
            botId = botId,
            displayed = state.displayedFeed(),
            allMessages = state.messages,
            databaseHistoryBotId = state.databaseHistoryBotId,
            sessionDeletedIds = state.databaseHistorySessionDeletedIds,
        )
    }

    private fun syncTopics(settings: AppSettings) {
        if (_state.value.gate !is Gate.Ready) return
        val known = (settings.botOrder + settings.knownBots.map { it.id }).toSet()
        val ownerKey = ownerKeyForEmail((_state.value.gate as? Gate.Ready)?.email)
        val desired = known.mapNotNull { id ->
            if (id in settings.mutedBotIds) null else topicFor(id, ownerKey)
        }.toSet()
        if (desired == appliedTopics) return
        val messaging = FirebaseMessaging.getInstance()
        val previous = appliedTopics
        val removed = previous.orEmpty() - desired
        val added = if (previous == null) desired else desired - previous
        added.forEach { messaging.subscribeToTopic(it) }
        removed.forEach { messaging.unsubscribeFromTopic(it) }
        appliedTopics = desired
    }

    private fun updateSettings(block: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsMutex.withLock {
                store.update { current -> block(current).copy(updatedAt = System.currentTimeMillis()).sanitized() }
            }
            scheduleRemoteWrite()
            reconcileNotificationsForUnread()
        }
    }

    private fun scheduleRemoteWrite() {
        val uid = (_state.value.gate as? Gate.Ready)?.uid ?: return
        remoteWrite?.cancel()
        remoteWrite = viewModelScope.launch {
            delay(1_500)
            val latest = _state.value.settings
            runCatching { repo.saveSettings(uid, latest) }
        }
    }

    private fun signedInEmail(): String? = (_state.value.gate as? Gate.Ready)?.email

    private data class PendingLaunch(val botId: String?, val openUnread: Boolean)
}
