package com.galmerom.readar.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.galmerom.readar.R
import com.galmerom.readar.ReadarApp
import com.galmerom.readar.data.AppSettings
import com.galmerom.readar.data.hebrewError
import com.galmerom.readar.domain.Book
import com.galmerom.readar.domain.FontScale
import com.galmerom.readar.domain.PendingAudio
import com.galmerom.readar.domain.Person
import com.galmerom.readar.domain.Recommendation
import com.galmerom.readar.domain.SELF_ID
import com.galmerom.readar.domain.Weights
import com.galmerom.readar.domain.buildGroups
import com.galmerom.readar.domain.exportJsonText
import com.galmerom.readar.domain.exportPlainText
import com.galmerom.readar.domain.shareText
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class Screen { Home, Archive, People, Stats, Weights, Font, Export, Themes, Genres, Account }

sealed interface Popup {
    data class Manual(val link: String = "", val title: String = "") : Popup
    data class Share(val raw: String) : Popup
    data class EditBook(val bookId: String) : Popup
    data class EditRec(val recId: String) : Popup
    data class DeleteBook(val bookId: String) : Popup
    data class DeleteRec(val recId: String) : Popup
    data class Read(val bookId: String) : Popup
    data class ArchiveChoice(val recId: String) : Popup
    data class Zoom(val title: String, val model: Any) : Popup
    data class Assign(val recId: String) : Popup
    data class Merge(val bookId: String) : Popup
    data class Move(val recId: String) : Popup
    data class Reassign(val recId: String) : Popup
    data class PersonName(val personId: String?) : Popup
    data class DeletePerson(val personId: String) : Popup
    data class Review(val bookId: String) : Popup
}

sealed interface Gate {
    data object Loading : Gate
    data object SignedOut : Gate
    data class Ready(val email: String?) : Gate
}

data class HomeState(
    val gate: Gate = Gate.Loading,
    val settings: AppSettings = AppSettings(),
    val books: List<Book> = emptyList(),
    val recs: List<Recommendation> = emptyList(),
    val people: List<Person> = emptyList(),
    val pending: List<PendingAudio> = emptyList(),
    val banner: String? = null,
    val search: String = "",
    val genre: String? = null,
    val personFilter: String? = null,
    val newFirst: Boolean = false,
    val radarOpen: Boolean = true,
    val expandedBookId: String? = null,
    val screen: Screen = Screen.Home,
    val popup: Popup? = null,
    val feedMark: Long = 0L,
    val archiveMark: Long = 0L,
    val signingIn: Boolean = false,
    val authError: String? = null,
    val scrollToBookId: String? = null,
)

class ReadarViewModel(app: Application) : AndroidViewModel(app) {
    private val readar = app as ReadarApp
    private val repository = readar.repository
    private val settings = readar.settings
    private val auth = FirebaseAuth.getInstance()
    private val dismissedChoices = mutableSetOf<String>()
    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()

    init {
        auth.addAuthStateListener { firebaseAuth ->
            val signedIn = firebaseAuth.currentUser
            viewModelScope.launch {
                if (signedIn == null) {
                    repository.onSignedOut()
                    _state.update { it.copy(gate = Gate.SignedOut, signingIn = false) }
                } else {
                    _state.update { it.copy(gate = Gate.Ready(signedIn.email), signingIn = false, authError = null) }
                    repository.onSignedIn(signedIn.uid)
                }
            }
        }
        viewModelScope.launch { repository.books.collect { rows -> _state.update { it.copy(books = rows) } } }
        viewModelScope.launch { repository.recommendations.collect { rows -> onRecs(rows) } }
        viewModelScope.launch { repository.people.collect { rows -> _state.update { it.copy(people = rows) } } }
        viewModelScope.launch { repository.pending.collect { rows -> _state.update { it.copy(pending = rows) } } }
        viewModelScope.launch { settings.flow.collect { value -> _state.update { it.copy(settings = value) } } }
        viewModelScope.launch { repository.messages.collect { message -> _state.update { it.copy(banner = message) } } }
    }

    private fun onRecs(rows: List<Recommendation>) {
        _state.update { current ->
            val choice = rows.firstOrNull { it.needsArchiveChoice && it.id !in dismissedChoices }
            val popup = when {
                current.popup != null -> current.popup
                choice != null -> Popup.ArchiveChoice(choice.id)
                else -> null
            }
            current.copy(recs = rows, popup = popup)
        }
    }

    fun signIn(context: Context) {
        if (_state.value.signingIn) return
        viewModelScope.launch {
            _state.update { it.copy(signingIn = true, authError = null) }
            try {
                val webClientId = context.getString(R.string.default_web_client_id)
                val credentialManager = CredentialManager.create(context)
                val option = GetSignInWithGoogleOption.Builder(webClientId).build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val result = credentialManager.getCredential(context, request)
                val credential = result.credential
                if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    _state.update { it.copy(signingIn = false, authError = "הכניסה נכשלה. נסי שוב.") }
                    return@launch
                }
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                _state.update { it.copy(signingIn = false, authError = null) }
            } catch (_: GetCredentialCancellationException) {
                _state.update { it.copy(signingIn = false, authError = "הכניסה בוטלה.") }
            } catch (error: Exception) {
                _state.update { it.copy(signingIn = false, authError = hebrewError(error, "הכניסה נכשלה. נסי שוב.")) }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            runCatching { CredentialManager.create(getApplication()).clearCredentialState(ClearCredentialStateRequest()) }
            auth.signOut()
        }
    }

    fun consumeShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (text.isBlank()) return
        intent.action = Intent.ACTION_MAIN
        _state.update { it.copy(popup = Popup.Share(text), screen = Screen.Home, radarOpen = false) }
    }

    fun setBanner(message: String?) = _state.update { it.copy(banner = message) }

    fun go(screen: Screen) = _state.update { it.copy(screen = screen) }

    fun toggleRadar() {
        val openingFeed = _state.value.radarOpen
        if (openingFeed) {
            val mark = _state.value.settings.lastFeedOpen
            _state.update { it.copy(radarOpen = false, feedMark = mark) }
            viewModelScope.launch { settings.setLastFeedOpen(System.currentTimeMillis()) }
        } else {
            _state.update { it.copy(radarOpen = true) }
        }
    }

    fun openArchive() {
        val mark = _state.value.settings.lastArchiveOpen
        _state.update { it.copy(screen = Screen.Archive, archiveMark = mark) }
        viewModelScope.launch { settings.setLastArchiveOpen(System.currentTimeMillis()) }
    }

    fun setSearch(value: String) = _state.update { it.copy(search = value) }

    fun setGenre(value: String?) = _state.update { it.copy(genre = value) }

    fun setPersonFilter(value: String?) = _state.update { it.copy(personFilter = value) }

    fun toggleNewFirst() = _state.update { it.copy(newFirst = !it.newFirst) }

    fun expand(bookId: String?) = _state.update { it.copy(expandedBookId = if (it.expandedBookId == bookId) null else bookId) }

    fun openBook(bookId: String) {
        val mark = _state.value.settings.lastFeedOpen
        _state.update {
            it.copy(
                radarOpen = false,
                screen = Screen.Home,
                expandedBookId = bookId,
                scrollToBookId = bookId,
                feedMark = if (it.radarOpen) mark else it.feedMark,
            )
        }
        if (_state.value.feedMark == mark) {
            viewModelScope.launch { settings.setLastFeedOpen(System.currentTimeMillis()) }
        }
    }

    fun consumeScroll() = _state.update { it.copy(scrollToBookId = null) }

    fun popup(popup: Popup?) = _state.update { it.copy(popup = popup) }

    fun dismissChoice(recId: String) {
        dismissedChoices += recId
        _state.update { it.copy(popup = null) }
    }

    fun manualAdd(
        titles: List<String>,
        authors: List<String>,
        genre: String,
        coverUrl: String?,
        volumeKey: String?,
        icons: Int,
        fromWhom: String,
        link: String?,
        recipientId: String,
        note: String,
    ) {
        viewModelScope.launch {
            runCatching {
                repository.addManual(titles, authors, genre, coverUrl, volumeKey, icons, fromWhom, link, recipientId, note)
            }.onFailure { error ->
                _state.update { it.copy(banner = hebrewError(error, "שמירת ההמלצה נכשלה. נסי שוב.")) }
            }
            _state.update { it.copy(popup = null, radarOpen = false) }
        }
    }

    fun saveBook(book: Book) = launch("שמירת הספר נכשלה.") { repository.updateBook(book) }

    fun saveRec(recommendation: Recommendation) = launch("שמירת ההמלצה נכשלה.") {
        repository.updateRecommendation(recommendation)
    }

    fun readBook(bookId: String, rating: Int, review: String) = launch("העברה לארכיון נכשלה.") {
        repository.archive(bookId, rating, review)
    }

    fun restore(bookId: String) = launch("החזרה לפיד נכשלה.") { repository.restore(bookId) }

    fun chooseArchive(recId: String, returnToFeed: Boolean) = launch("השמירה נכשלה.") {
        repository.resolveArchiveChoice(recId, returnToFeed)
        dismissedChoices += recId
    }

    fun deleteBook(bookId: String) = launch("מחיקת הספר נכשלה.") { repository.deleteBook(bookId) }

    fun deleteRec(id: String) = launch("מחיקת ההמלצה נכשלה.") { repository.deleteRecommendation(id) }

    fun moveRec(id: String, bookId: String) = launch("העברת ההמלצה נכשלה.") { repository.moveRecommendation(id, bookId) }

    fun reassign(id: String, personId: String) = launch("שיוך ההמלצה נכשל.") { repository.reassignRecommendation(id, personId) }

    fun merge(keepId: String, dropId: String) = launch("איחוד הספרים נכשל.") { repository.mergeBooks(keepId, dropId) }

    fun assign(recId: String, bookId: String) = launch("השיוך נכשל.") { repository.assignToBook(recId, bookId) }

    fun assignNew(recId: String, title: String, author: String, recipientId: String) = launch("השיוך נכשל.") {
        repository.assignToNewBook(recId, title, author, recipientId)
    }

    fun addPerson(name: String) = launch("הוספת האדם נכשלה.") { repository.addPerson(name) }

    fun renamePerson(id: String, name: String) = launch("עדכון השם נכשל.") { repository.renamePerson(id, name) }

    fun deletePerson(id: String) = launch("מחיקת האדם נכשלה.") { repository.deletePerson(id) }

    fun retryPending(id: String) = launch("הניסיון החוזר נכשל.") { repository.retryPending(id) }

    fun discardPending(id: String) = launch("מחיקת ההקלטה נכשלה.") { repository.discardPending(id) }

    fun setTheme(id: String) {
        viewModelScope.launch { settings.setTheme(id) }
    }

    fun setFont(scale: Float) {
        viewModelScope.launch { settings.setFont(scale) }
    }

    fun setWeights(weights: Weights) {
        viewModelScope.launch { settings.setWeights(weights) }
    }

    fun setGenreColor(genre: String, color: Long) {
        viewModelScope.launch {
            val next = _state.value.settings.genreColors + (genre.trim() to color)
            settings.setGenreColors(next)
        }
    }

    fun resetGenreColors() {
        viewModelScope.launch { settings.setGenreColors(emptyMap()) }
    }

    fun refresh(announce: Boolean = false) {
        viewModelScope.launch {
            runCatching { repository.refreshNow(announce) }.onFailure { error ->
                if (announce) _state.update { it.copy(banner = hebrewError(error, "הרענון מהענן נכשל.")) }
            }
        }
    }

    suspend fun lookup(query: String) = repository.searchBooks(query)

    suspend fun pageTitle(url: String) = repository.pageTitle(url)

    fun storeCover(bookId: String, bytes: ByteArray) {
        viewModelScope.launch {
            val dir = File(getApplication<Application>().filesDir, "covers").apply { mkdirs() }
            val file = File(dir, "$bookId-${UUID.randomUUID()}.jpg")
            file.writeBytes(bytes)
            repository.setLocalCover(bookId, file.absolutePath)
        }
    }

    fun shareBook(context: Context, bookId: String) {
        val current = _state.value
        val groups = buildGroups(current.books, current.recs, current.settings.weights)
        val group = groups.find { it.book.id == bookId } ?: return
        val person = current.people.find { it.id == group.book.recipientId }?.name ?: ""
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText(group, person))
            setPackage("com.whatsapp")
        }
        try {
            context.startActivity(send)
        } catch (_: Exception) {
            send.setPackage(null)
            context.startActivity(Intent.createChooser(send, "שיתוף"))
        }
    }

    fun export(context: Context, asJson: Boolean) {
        val current = _state.value
        val groups = buildGroups(current.books, current.recs, current.settings.weights)
        val text = if (asJson) exportJsonText(groups, current.people) else exportPlainText(groups, current.people)
        if (text.isBlank()) {
            _state.update { it.copy(banner = "אין עדיין ספרים לייצוא.") }
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = if (asJson) "application/json" else "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, "רשימת הספרים שלי")
        }
        context.startActivity(Intent.createChooser(send, "ייצוא"))
    }

    fun openLink(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        runCatching { context.startActivity(intent) }.onFailure {
            _state.update { state -> state.copy(banner = "לא הצלחתי לפתוח את הקישור.") }
        }
    }

    private fun launch(fallback: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }.onFailure { error ->
                _state.update { it.copy(banner = hebrewError(error, fallback), popup = null) }
            }
            _state.update { if (it.popup != null) it.copy(popup = null) else it }
        }
    }

    companion object {
        fun factory(app: ReadarApp): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return ReadarViewModel(app) as T
            }
        }
    }
}
