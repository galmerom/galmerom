package com.galmerom.readar.data

import android.content.Context
import android.net.Uri
import com.galmerom.readar.data.db.BookEntity
import com.galmerom.readar.data.db.PendingAudioEntity
import com.galmerom.readar.data.db.PersonEntity
import com.galmerom.readar.data.db.ReadarDao
import com.galmerom.readar.data.db.RecommendationEntity
import com.galmerom.readar.data.db.TombstoneEntity
import com.galmerom.readar.domain.CONFIRM_DEFAULT_ICONS
import com.galmerom.readar.domain.Book
import com.galmerom.readar.domain.DraftRecommendation
import com.galmerom.readar.domain.OTHER_ID
import com.galmerom.readar.domain.OTHER_NAME
import com.galmerom.readar.domain.ParsedRecommendation
import com.galmerom.readar.domain.Person
import com.galmerom.readar.domain.Recommendation
import com.galmerom.readar.domain.SELF_ID
import com.galmerom.readar.domain.SELF_NAME
import com.galmerom.readar.domain.Weights
import com.galmerom.readar.domain.alreadyReadLabel
import com.galmerom.readar.domain.buildGroups
import com.galmerom.readar.domain.canDeletePerson
import com.galmerom.readar.domain.displayTitle
import com.galmerom.readar.domain.draftsFromParse
import com.galmerom.readar.domain.findMergeTarget
import com.galmerom.readar.domain.formatScore
import com.galmerom.readar.domain.normalizeTitle
import com.galmerom.readar.domain.radarGroups
import com.galmerom.readar.domain.unionNames
import com.galmerom.readar.record.AppNotifications
import com.galmerom.readar.widget.WidgetStore
import com.galmerom.readar.widget.Widgets
import com.galmerom.readar.work.SyncKick
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import com.google.firebase.storage.storage
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

class ReadarRepository(
    private val context: Context,
    private val dao: ReadarDao,
    private val settings: SettingsStore,
    private val gemini: GeminiGateway,
    private val lookup: BookLookup,
    private val scope: CoroutineScope,
) {
    private val auth = FirebaseAuth.getInstance()
    private val gate = Mutex()
    private var booksReg: ListenerRegistration? = null
    private var recsReg: ListenerRegistration? = null
    private var peopleReg: ListenerRegistration? = null
    private val messagesBus = MutableSharedFlow<String>(extraBufferCapacity = 8)
    private val coverAttempts = mutableSetOf<String>()
    private var coverJob: kotlinx.coroutines.Job? = null
    val messages = messagesBus.asSharedFlow()

    val books = dao.books().map { rows -> rows.map { it.toDomain() } }
    val recommendations = dao.recommendations().map { rows -> rows.map { it.toDomain() } }
    val people = dao.people().map { rows -> rows.map { it.toDomain() } }
    val pending = dao.pending().map { rows -> rows.map { it.toDomain() } }

    init {
        scope.launch {
            if (dao.peopleCount() == 0) seedPeople()
            publishWidgets()
        }
        scope.launch {
            combine(dao.books(), dao.recommendations(), settings.flow) { _, _, _ -> Unit }
                .collect { publishWidgets() }
        }
    }

    fun uid(): String? = auth.currentUser?.uid

    suspend fun onSignedIn(uid: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previous = prefs.getString(KEY_UID, null)
        if (previous != null && previous != uid) {
            dao.clearBooks()
            dao.clearRecommendations()
            dao.clearPeople()
            dao.clearPending()
            dao.clearTombstones()
            seedPeople()
        }
        prefs.edit().putString(KEY_UID, uid).apply()
        if (dao.peopleCount() == 0) seedPeople()
        startSync(uid)
        SyncKick.kick(context)
        scope.launch { runCatching { flushPending() } }
        backfillCovers(force = false)
    }

    fun onSignedOut() {
        stopSync()
    }

    suspend fun enqueueRecording(path: String, transcript: String?, bookIcons: Int = CONFIRM_DEFAULT_ICONS) {
        dao.upsertPending(
            PendingAudioEntity(
                id = UUID.randomUUID().toString(),
                path = path,
                transcript = transcript?.trim()?.ifBlank { null },
                createdAt = System.currentTimeMillis(),
                attempts = 0,
                error = null,
                bookIcons = bookIcons.coerceIn(1, 5),
            ),
        )
        SyncKick.kick(context)
        scope.launch { runCatching { flushPending() } }
    }

    suspend fun retryPending(id: String) {
        val row = dao.pendingOnce().find { it.id == id } ?: return
        dao.upsertPending(row.copy(error = null, attempts = 0))
        SyncKick.kick(context)
        scope.launch { runCatching { flushPending() } }
    }

    suspend fun discardPending(id: String) {
        val row = dao.pendingOnce().find { it.id == id } ?: return
        File(row.path).delete()
        dao.deletePending(id)
    }

    suspend fun flushPending() = gate.withLock {
        if (!context.isOnline()) return@withLock
        val uid = uid() ?: return@withLock
        for (row in dao.pendingOnce()) {
            var working = row
            try {
                working = processPending(uid, working)
                dao.deletePending(working.id)
            } catch (error: Exception) {
                val latest = dao.pendingOnce().find { it.id == row.id } ?: working
                dao.upsertPending(
                    latest.copy(
                        attempts = latest.attempts + 1,
                        error = hebrewError(error, "התמלול נכשל. ננסה שוב כשיהיה חיבור."),
                    ),
                )
            }
        }
        pushDirty(uid)
        backfillCovers(force = false)
    }

    suspend fun refreshNow(announce: Boolean) {
        val uid = uid() ?: run {
            if (announce) tell("צריך להתחבר לחשבון Google כדי לרענן מהענן.")
            return
        }
        if (!context.isOnline()) {
            if (announce) tell("אין אינטרנט. מוצגים הספרים שנשמרו בטלפון.")
            return
        }
        val root = Firebase.firestore.collection("users").document(uid)
        val books = root.collection("books").get(Source.SERVER).await()
        applyRemoteBooks(books.documents, fromCache = false)
        val recs = root.collection("recommendations").get(Source.SERVER).await()
        applyRemoteRecommendations(recs.documents, fromCache = false)
        val people = root.collection("people").get(Source.SERVER).await()
        applyRemotePeople(people.documents, fromCache = false)
        backfillCovers(force = true)
        if (announce) tell("הפיד עודכן.")
    }

    fun backfillCovers(force: Boolean) {
        if (force) coverAttempts.clear()
        if (coverJob?.isActive == true && !force) return
        coverJob?.cancel()
        coverJob = scope.launch(Dispatchers.IO) {
            val missing = dao.booksOnce().map { it.toDomain() }
                .filter { it.coverUrl.isNullOrBlank() && it.localCover.isNullOrBlank() }
            for (book in missing) {
                if (!force && book.id in coverAttempts) continue
                coverAttempts += book.id
                val title = book.displayTitle()
                if (title.isBlank() || title == "ספר בלי שם") continue
                val url = runCatching { lookup.findCover(title) }.getOrNull()
                if (!url.isNullOrBlank()) {
                    saveBook(book.copy(coverUrl = url, updatedAt = System.currentTimeMillis()))
                }
                delay(800)
            }
        }
    }

    suspend fun addManual(
        titles: List<String>,
        authors: List<String>,
        genre: String,
        coverUrl: String?,
        volumeKey: String?,
        bookIcons: Int,
        fromWhom: String,
        link: String?,
        recipientId: String,
        note: String,
    ) {
        val parsed = ParsedRecommendation(
            titles = titles.filter { it.isNotBlank() },
            authors = authors.filter { it.isNotBlank() },
            genre = genre,
            bookIcons = bookIcons.coerceIn(1, 5),
            fromWhom = fromWhom.trim(),
            recipientName = "",
            link = link?.trim()?.ifBlank { null },
            confident = titles.any { it.isNotBlank() },
        )
        val draft = DraftRecommendation(parsed, note.trim(), audioPath = "")
        saveDraft(draft, audioRemote = null, recipientOverride = recipientId, knownCover = coverUrl, knownVolume = volumeKey)
    }

    suspend fun updateBook(book: Book) = saveBook(book.copy(updatedAt = System.currentTimeMillis()))

    suspend fun updateRecommendation(recommendation: Recommendation) = saveRecommendation(recommendation)

    suspend fun archive(bookId: String, rating: Int, review: String) {
        val book = book(bookId) ?: return
        val now = System.currentTimeMillis()
        saveBook(
            book.copy(
                archived = true,
                rating = rating.coerceIn(1, 5),
                review = review.trim().ifBlank { null },
                archivedAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun restore(bookId: String) {
        val book = book(bookId) ?: return
        saveBook(book.copy(archived = false, archivedAt = null, updatedAt = System.currentTimeMillis()))
    }

    suspend fun resolveArchiveChoice(recommendationId: String, returnToFeed: Boolean) {
        val recommendation = recommendation(recommendationId) ?: return
        val book = recommendation.bookId?.let { book(it) }
        if (returnToFeed && book != null) {
            saveBook(book.copy(archived = false, archivedAt = null, updatedAt = System.currentTimeMillis()))
        }
        saveRecommendation(recommendation.copy(needsArchiveChoice = false))
    }

    suspend fun deleteBook(bookId: String) {
        val recs = dao.recommendationsOnce().filter { it.bookId == bookId }
        dao.deleteRecommendationsForBook(bookId)
        dao.deleteBook(bookId)
        rememberTombstone("books", bookId)
        recs.forEach { rememberTombstone("recommendations", it.id) }
        scope.launch { runCatching { flushPending() } }
    }

    suspend fun deleteRecommendation(id: String) {
        dao.deleteRecommendation(id)
        rememberTombstone("recommendations", id)
        scope.launch { runCatching { flushPending() } }
    }

    suspend fun moveRecommendation(id: String, targetBookId: String) {
        val recommendation = recommendation(id) ?: return
        val target = book(targetBookId) ?: return
        saveRecommendation(
            recommendation.copy(
                bookId = target.id,
                uncertain = false,
                recipientId = target.recipientId,
                needsArchiveChoice = target.archived && target.recipientId == SELF_ID,
            ),
        )
    }

    suspend fun reassignRecommendation(id: String, personId: String) {
        val recommendation = recommendation(id) ?: return
        val source = recommendation.bookId?.let { book(it) }
        if (source == null || source.recipientId == personId) {
            saveRecommendation(recommendation.copy(recipientId = personId))
            return
        }
        val siblings = dao.recommendationsOnce().count { it.bookId == source.id && it.id != id && !it.uncertain }
        if (siblings == 0) {
            saveBook(source.copy(recipientId = personId, updatedAt = System.currentTimeMillis()))
            saveRecommendation(recommendation.copy(recipientId = personId))
            return
        }
        val existing = findMergeTarget(dao.booksOnce().map { it.toDomain() }, source.titles, source.authors, source.volumeKey, personId)
        val target = existing ?: source.copy(
            id = UUID.randomUUID().toString(),
            recipientId = personId,
            archived = false,
            rating = null,
            review = null,
            archivedAt = null,
            updatedAt = System.currentTimeMillis(),
        ).also { saveBook(it) }
        saveRecommendation(
            recommendation.copy(
                bookId = target.id,
                recipientId = personId,
                uncertain = false,
                needsArchiveChoice = target.archived && personId == SELF_ID,
            ),
        )
    }

    suspend fun mergeBooks(keepId: String, dropId: String) {
        if (keepId == dropId) return
        val keep = book(keepId) ?: return
        val drop = book(dropId) ?: return
        val now = System.currentTimeMillis()
        saveBook(
            keep.copy(
                titles = unionNames(keep.titles, drop.titles),
                authors = unionNames(keep.authors, drop.authors),
                genre = keep.genre.ifBlank { drop.genre },
                coverUrl = keep.coverUrl ?: drop.coverUrl,
                localCover = keep.localCover ?: drop.localCover,
                volumeKey = keep.volumeKey ?: drop.volumeKey,
                updatedAt = now,
            ),
        )
        dao.recommendationsOnce().filter { it.bookId == dropId }.forEach { row ->
            saveRecommendation(row.toDomain().copy(bookId = keepId, recipientId = keep.recipientId))
        }
        dao.deleteBook(dropId)
        rememberTombstone("books", dropId)
        scope.launch { runCatching { flushPending() } }
    }

    suspend fun assignToBook(recommendationId: String, bookId: String) {
        moveRecommendation(recommendationId, bookId)
    }

    suspend fun assignToNewBook(recommendationId: String, title: String, author: String, recipientId: String) {
        val recommendation = recommendation(recommendationId) ?: return
        val now = System.currentTimeMillis()
        val created = Book(
            id = UUID.randomUUID().toString(),
            titles = listOf(title.trim()).filter { it.isNotBlank() },
            authors = listOf(author.trim()).filter { it.isNotBlank() },
            genre = "",
            coverUrl = null,
            localCover = null,
            coverStoragePath = null,
            recipientId = recipientId,
            archived = false,
            rating = null,
            review = null,
            archivedAt = null,
            updatedAt = now,
            volumeKey = null,
        )
        if (created.titles.isEmpty()) {
            tell("צריך שם ספר כדי לשייך את ההמלצה.")
            return
        }
        saveBook(created)
        saveRecommendation(
            recommendation.copy(
                bookId = created.id,
                uncertain = false,
                recipientId = recipientId,
                needsArchiveChoice = false,
            ),
        )
        scope.launch {
            val hit = runCatching { lookup.enrich(created.displayTitle(), created.authors.firstOrNull().orEmpty(), "") }.getOrNull()
            if (hit != null) {
                saveBook(
                    created.copy(
                        titles = unionNames(listOf(hit.title) + hit.extraTitles, created.titles),
                        authors = unionNames(listOf(hit.author), created.authors),
                        genre = hit.genre.ifBlank { created.genre },
                        coverUrl = hit.coverUrl,
                        volumeKey = hit.volumeKey,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    suspend fun addPerson(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val existing = dao.peopleOnce().any { normalizeTitle(it.name) == normalizeTitle(clean) }
        if (existing) {
            tell("השם הזה כבר ברשימה.")
            return
        }
        val person = Person(UUID.randomUUID().toString(), clean, self = false, locked = false)
        dao.upsertPerson(person.toEntity(10, pendingSync = true))
        scope.launch { runCatching { flushPending() } }
    }

    suspend fun renamePerson(id: String, name: String) {
        val row = dao.peopleOnce().find { it.id == id } ?: return
        if (row.self) return
        val clean = name.trim()
        if (clean.isBlank()) return
        dao.upsertPerson(row.copy(name = clean, pendingSync = true))
        scope.launch { runCatching { flushPending() } }
    }

    suspend fun deletePerson(id: String) {
        val row = dao.peopleOnce().find { it.id == id } ?: return
        if (!canDeletePerson(row.toDomain())) {
            tell("אי אפשר למחוק את ${row.name}.")
            return
        }
        val now = System.currentTimeMillis()
        dao.reassignBooks(id, OTHER_ID, now)
        dao.reassignRecommendations(id, OTHER_ID)
        dao.deletePerson(id)
        rememberTombstone("people", id)
        scope.launch { runCatching { flushPending() } }
    }

    suspend fun setLocalCover(bookId: String, path: String) {
        val book = book(bookId) ?: return
        saveBook(book.copy(localCover = path, updatedAt = System.currentTimeMillis()))
        val uid = uid() ?: return
        scope.launch {
            runCatching {
                val remote = uploadCover(uid, bookId, File(path))
                val fresh = book(bookId) ?: return@runCatching
                saveBook(fresh.copy(coverUrl = remote, coverStoragePath = "users/$uid/covers/$bookId.jpg"))
            }.onFailure { tell(hebrewError(it, "העלאת הכריכה נכשלה. היא נשמרה בטלפון.")) }
        }
    }

    suspend fun searchBooks(query: String): List<BookHit> = lookup.search(query)

    suspend fun pageTitle(url: String): String? = lookup.pageTitle(url)

    private suspend fun processPending(uid: String, row: PendingAudioEntity): PendingAudioEntity {
        var current = row
        val file = File(current.path)
        var transcript = current.transcript?.trim().orEmpty()
        val analysis = if (transcript.isBlank()) {
            if (!file.isFile) error("קובץ ההקלטה לא נמצא")
            gemini.analyzeAudio(file)
        } else {
            gemini.analyzeText(transcript)
        }
        if (transcript.isBlank()) {
            transcript = analysis.transcript.ifBlank { "לא זוהה דיבור בהקלטה." }
        }
        current = current.copy(transcript = transcript)
        dao.upsertPending(current)
        val outcome = analysis.books
        val chosenIcons = current.bookIcons.coerceIn(1, 5)
        val drafts = draftsFromParse(outcome, transcript, current.path).map { draft ->
            draft.copy(parsed = draft.parsed.copy(bookIcons = chosenIcons))
        }
        val remote = if (file.isFile) runCatching { uploadAudio(uid, current.id, file) }.getOrNull() else null
        drafts.forEach { draft -> saveDraft(draft, remote, recipientOverride = null, knownCover = null, knownVolume = null) }
        return current
    }

    private suspend fun saveDraft(
        draft: DraftRecommendation,
        audioRemote: String?,
        recipientOverride: String?,
        knownCover: String?,
        knownVolume: String?,
    ) {
        val people = dao.peopleOnce().map { it.toDomain() }
        val recipientId = recipientOverride ?: resolveRecipient(draft.parsed.recipientName, people)
        var titles = draft.parsed.titles
        var authors = draft.parsed.authors
        var genre = draft.parsed.genre
        var cover = knownCover
        var volume = knownVolume
        if (draft.parsed.confident && titles.isNotEmpty() && cover == null) {
            val hit = runCatching { lookup.enrich(titles.first(), authors.firstOrNull().orEmpty(), genre) }.getOrNull()
            if (hit != null) {
                titles = unionNames(listOf(hit.title) + hit.extraTitles, titles)
                authors = unionNames(listOfNotNull(hit.author.ifBlank { null }), authors)
                genre = hit.genre.ifBlank { genre }
                cover = hit.coverUrl
                volume = hit.volumeKey ?: volume
            }
        }
        val now = System.currentTimeMillis()
        if (!draft.parsed.confident || titles.isEmpty()) {
            insertRecommendation(
                bookId = null,
                uncertain = true,
                recipientId = recipientId,
                draft = draft,
                audioRemote = audioRemote,
                now = now,
                needsChoice = false,
            )
            tell("יש המלצה שממתינה לשיוך בראש הפיד.")
            return
        }
        val target = findMergeTarget(dao.booksOnce().map { it.toDomain() }, titles, authors, volume, recipientId)
        val bookId: String
        if (target != null) {
            bookId = target.id
            saveBook(
                target.copy(
                    titles = unionNames(target.titles, titles),
                    authors = unionNames(target.authors, authors),
                    genre = target.genre.ifBlank { genre },
                    coverUrl = target.coverUrl ?: cover,
                    volumeKey = target.volumeKey ?: volume,
                    updatedAt = now,
                ),
            )
        } else {
            bookId = UUID.randomUUID().toString()
            saveBook(
                Book(
                    id = bookId,
                    titles = titles,
                    authors = authors,
                    genre = genre,
                    coverUrl = cover,
                    localCover = null,
                    coverStoragePath = null,
                    recipientId = recipientId,
                    archived = false,
                    rating = null,
                    review = null,
                    archivedAt = null,
                    updatedAt = now,
                    volumeKey = volume,
                ),
            )
        }
        val saved = book(bookId)
        val needsChoice = saved?.archived == true && saved.recipientId == SELF_ID
        insertRecommendation(bookId, false, recipientId, draft, audioRemote, now, needsChoice)
        if (needsChoice && saved != null) {
            val label = alreadyReadLabel(saved.rating)
            val body = "${saved.displayTitle()} — $label"
            tell(body)
            AppNotifications.choice(context, label, saved.displayTitle())
        }
    }

    private suspend fun insertRecommendation(
        bookId: String?,
        uncertain: Boolean,
        recipientId: String,
        draft: DraftRecommendation,
        audioRemote: String?,
        now: Long,
        needsChoice: Boolean,
    ) {
        val recommendation = Recommendation(
            id = UUID.randomUUID().toString(),
            bookId = bookId,
            transcript = draft.transcript,
            bookIcons = draft.parsed.bookIcons.coerceIn(1, 5),
            fromWhom = draft.parsed.fromWhom,
            link = draft.parsed.link,
            createdAt = now,
            uncertain = uncertain,
            recipientId = recipientId,
            needsArchiveChoice = needsChoice,
            audioLocal = draft.audioPath.ifBlank { null },
            audioRemote = audioRemote,
            firstSeenAt = now,
        )
        saveRecommendation(recommendation)
    }

    private suspend fun resolveRecipient(name: String, people: List<Person>): String {
        val clean = name.trim()
        val key = normalizeTitle(clean)
        if (clean.isBlank() || key == normalizeTitle(SELF_NAME) || clean.equals("ayelet", true)) return SELF_ID
        if (key == normalizeTitle(OTHER_NAME)) return OTHER_ID
        people.firstOrNull { normalizeTitle(it.name) == key }?.let { return it.id }
        val created = Person(UUID.randomUUID().toString(), clean, self = false, locked = false)
        dao.upsertPerson(created.toEntity(10, pendingSync = true))
        return created.id
    }

    private suspend fun saveBook(book: Book) {
        dao.upsertBook(book.toEntity(pendingSync = true))
        scope.launch { runCatching { flushPending() } }
    }

    private suspend fun saveRecommendation(recommendation: Recommendation) {
        dao.upsertRecommendation(recommendation.toEntity(pendingSync = true))
        scope.launch { runCatching { flushPending() } }
    }

    private suspend fun rememberTombstone(collection: String, id: String) {
        dao.upsertTombstone(TombstoneEntity("$collection/$id", collection, id))
    }

    private suspend fun seedPeople() {
        dao.upsertPerson(Person(SELF_ID, SELF_NAME, self = true, locked = true).toEntity(0, pendingSync = true))
        dao.upsertPerson(Person(OTHER_ID, OTHER_NAME, self = false, locked = true).toEntity(1, pendingSync = true))
    }

    private fun startSync(uid: String) {
        stopSync()
        val root = Firebase.firestore.collection("users").document(uid)
        booksReg = root.collection("books").addSnapshotListener { snap, error ->
            if (error != null) {
                tell(hebrewError(error, "הטעינה מהענן נכשלה. מוצגים הספרים שנשמרו בטלפון."))
                return@addSnapshotListener
            }
            scope.launch { applyRemoteBooks(snap?.documents.orEmpty(), snap?.metadata?.isFromCache == true) }
        }
        recsReg = root.collection("recommendations").addSnapshotListener { snap, error ->
            if (error != null) {
                tell(hebrewError(error, "הטעינה מהענן נכשלה. מוצגות ההמלצות שנשמרו בטלפון."))
                return@addSnapshotListener
            }
            scope.launch { applyRemoteRecommendations(snap?.documents.orEmpty(), snap?.metadata?.isFromCache == true) }
        }
        peopleReg = root.collection("people").addSnapshotListener { snap, error ->
            if (error != null) return@addSnapshotListener
            scope.launch { applyRemotePeople(snap?.documents.orEmpty(), snap?.metadata?.isFromCache == true) }
        }
        scope.launch { runCatching { pullSettings(uid) } }
    }

    private fun stopSync() {
        booksReg?.remove()
        recsReg?.remove()
        peopleReg?.remove()
        booksReg = null
        recsReg = null
        peopleReg = null
    }

    private suspend fun applyRemoteBooks(docs: List<DocumentSnapshot>, fromCache: Boolean) {
        val remote = docs.mapNotNull { it.toBook() }
        val local = dao.booksOnce().associateBy { it.id }
        for (book in remote) {
            val existing = local[book.id]
            if (existing != null && existing.pendingSync && existing.updatedAt > book.updatedAt) continue
            dao.upsertBook(book.toEntity(pendingSync = false).copy(localCover = existing?.localCover))
        }
        if (!fromCache) {
            val ids = remote.map { it.id }.toSet()
            val now = System.currentTimeMillis()
            local.values.filter {
                !it.pendingSync && it.id !in ids && now - it.updatedAt > 120_000
            }.forEach { dao.deleteBook(it.id) }
        }
    }

    private suspend fun applyRemoteRecommendations(docs: List<DocumentSnapshot>, fromCache: Boolean) {
        val remote = docs.mapNotNull { it.toRecommendation() }
        val local = dao.recommendationsOnce().associateBy { it.id }
        for (recommendation in remote) {
            val existing = local[recommendation.id]
            if (existing != null && existing.pendingSync) continue
            dao.upsertRecommendation(
                recommendation.toEntity(pendingSync = false).copy(audioLocal = existing?.audioLocal ?: recommendation.audioLocal),
            )
        }
        if (!fromCache) {
            val ids = remote.map { it.id }.toSet()
            local.values.filter { !it.pendingSync && it.id !in ids }.forEach { dao.deleteRecommendation(it.id) }
        }
    }

    private suspend fun applyRemotePeople(docs: List<DocumentSnapshot>, fromCache: Boolean) {
        val remote = docs.mapNotNull { it.toPerson() }
        for (person in remote) {
            val existing = dao.peopleOnce().find { it.id == person.id }
            if (existing != null && existing.pendingSync) continue
            dao.upsertPerson(person)
        }
        if (!fromCache && remote.isNotEmpty()) {
            val ids = remote.map { it.id }.toSet()
            dao.peopleOnce().filter { !it.pendingSync && it.id !in ids && !it.self }.forEach { dao.deletePerson(it.id) }
        }
        if (dao.peopleCount() == 0) seedPeople()
    }

    private suspend fun pullSettings(uid: String) {
        val snap = Firebase.firestore.collection("users").document(uid).collection("settings").document("app").get().await()
        if (!snap.exists()) return
        val remoteUpdated = snap.getLong("updatedAt") ?: 0L
        val local = settings.current()
        if (remoteUpdated < local.updatedAt) return
        val weights = Weights(
            listOf(
                snap.getDouble("w1") ?: 0.6,
                snap.getDouble("w2") ?: 0.8,
                snap.getDouble("w3") ?: 1.0,
                snap.getDouble("w4") ?: 1.2,
                snap.getDouble("w5") ?: 1.4,
            ),
        )
        settings.replaceFromCloud(
            local.copy(
                themeId = snap.getString("themeId") ?: local.themeId,
                fontScale = snap.getDouble("fontScale")?.toFloat() ?: local.fontScale,
                weights = weights,
                updatedAt = remoteUpdated,
            ),
        )
    }

    private suspend fun pushDirty(uid: String) {
        dao.booksOnce().filter { it.pendingSync }.forEach { row ->
            runCatching { writeBook(uid, row) }
        }
        dao.recommendationsOnce().filter { it.pendingSync }.forEach { row ->
            runCatching { writeRecommendation(uid, row) }
        }
        dao.peopleOnce().filter { it.pendingSync }.forEach { row ->
            runCatching { writePerson(uid, row) }
        }
        dao.tombstones().forEach { tomb ->
            runCatching {
                Firebase.firestore.collection("users").document(uid).collection(tomb.collection).document(tomb.docId).delete().await()
                dao.deleteTombstone(tomb.key)
            }
        }
        val current = settings.current()
        runCatching {
            Firebase.firestore.collection("users").document(uid).collection("settings").document("app")
                .set(
                    mapOf(
                        "themeId" to current.themeId,
                        "fontScale" to current.fontScale.toDouble(),
                        "w1" to current.weights.values[0],
                        "w2" to current.weights.values[1],
                        "w3" to current.weights.values[2],
                        "w4" to current.weights.values[3],
                        "w5" to current.weights.values[4],
                        "updatedAt" to current.updatedAt,
                    ),
                    SetOptions.merge(),
                ).await()
        }
    }

    private suspend fun writeBook(uid: String, row: BookEntity) {
        Firebase.firestore.collection("users").document(uid).collection("books").document(row.id)
            .set(row.toDomain().toCloudMap(), SetOptions.merge()).await()
        dao.upsertBook(row.copy(pendingSync = false))
    }

    private suspend fun writeRecommendation(uid: String, row: RecommendationEntity) {
        Firebase.firestore.collection("users").document(uid).collection("recommendations").document(row.id)
            .set(row.toDomain().toCloudMap(), SetOptions.merge()).await()
        dao.upsertRecommendation(row.copy(pendingSync = false))
    }

    private suspend fun writePerson(uid: String, row: PersonEntity) {
        Firebase.firestore.collection("users").document(uid).collection("people").document(row.id)
            .set(
                mapOf(
                    "name" to row.name,
                    "self" to row.self,
                    "locked" to row.locked,
                    "sortOrder" to row.sortOrder,
                ),
                SetOptions.merge(),
            ).await()
        dao.upsertPerson(row.copy(pendingSync = false))
    }

    private suspend fun uploadAudio(uid: String, id: String, file: File): String {
        val ref = Firebase.storage.reference.child("users/$uid/audio/$id.m4a")
        ref.putFile(Uri.fromFile(file)).await()
        return ref.downloadUrl.await().toString()
    }

    private suspend fun uploadCover(uid: String, bookId: String, file: File): String {
        val ref = Firebase.storage.reference.child("users/$uid/covers/$bookId.jpg")
        ref.putFile(Uri.fromFile(file)).await()
        return ref.downloadUrl.await().toString()
    }

    private suspend fun publishWidgets() {
        val current = settings.current()
        val groups = radarGroups(
            buildGroups(
                dao.booksOnce().map { it.toDomain() },
                dao.recommendationsOnce().map { it.toDomain() },
                current.weights,
            ),
        )
        WidgetStore.writeBooks(context, groups.take(3).map { "${it.book.displayTitle()} · ${formatScore(it.score)}" })
        Widgets.push(context)
    }

    private suspend fun book(id: String) = dao.booksOnce().find { it.id == id }?.toDomain()

    private suspend fun recommendation(id: String) = dao.recommendationsOnce().find { it.id == id }?.toDomain()

    private fun tell(message: String) {
        messagesBus.tryEmit(message)
    }

    private companion object {
        const val PREFS = "readar_user"
        const val KEY_UID = "uid"
    }
}

private fun Book.toCloudMap(): Map<String, Any?> = mapOf(
    "titles" to titles,
    "authors" to authors,
    "genre" to genre,
    "coverUrl" to coverUrl,
    "coverStoragePath" to coverStoragePath,
    "recipientId" to recipientId,
    "archived" to archived,
    "rating" to rating,
    "review" to review,
    "archivedAt" to archivedAt,
    "updatedAt" to updatedAt,
    "volumeKey" to volumeKey,
)

private fun Recommendation.toCloudMap(): Map<String, Any?> = mapOf(
    "bookId" to bookId,
    "transcript" to transcript,
    "bookIcons" to bookIcons,
    "fromWhom" to fromWhom,
    "link" to link,
    "createdAt" to createdAt,
    "uncertain" to uncertain,
    "recipientId" to recipientId,
    "needsArchiveChoice" to needsArchiveChoice,
    "audioRemote" to audioRemote,
    "firstSeenAt" to firstSeenAt,
)

private fun DocumentSnapshot.toBook(): Book? {
    if (!exists()) return null
    return Book(
        id = id,
        titles = strings("titles"),
        authors = strings("authors"),
        genre = getString("genre").orEmpty(),
        coverUrl = getString("coverUrl"),
        localCover = null,
        coverStoragePath = getString("coverStoragePath"),
        recipientId = getString("recipientId") ?: SELF_ID,
        archived = getBoolean("archived") ?: false,
        rating = getLong("rating")?.toInt(),
        review = getString("review"),
        archivedAt = getLong("archivedAt"),
        updatedAt = getLong("updatedAt") ?: 0L,
        volumeKey = getString("volumeKey"),
    )
}

private fun DocumentSnapshot.toRecommendation(): Recommendation? {
    if (!exists()) return null
    return Recommendation(
        id = id,
        bookId = getString("bookId"),
        transcript = getString("transcript").orEmpty(),
        bookIcons = getLong("bookIcons")?.toInt() ?: 3,
        fromWhom = getString("fromWhom").orEmpty(),
        link = getString("link"),
        createdAt = getLong("createdAt") ?: 0L,
        uncertain = getBoolean("uncertain") ?: false,
        recipientId = getString("recipientId") ?: SELF_ID,
        needsArchiveChoice = getBoolean("needsArchiveChoice") ?: false,
        audioLocal = null,
        audioRemote = getString("audioRemote"),
        firstSeenAt = getLong("firstSeenAt") ?: getLong("createdAt") ?: 0L,
    )
}

private fun DocumentSnapshot.toPerson(): PersonEntity? {
    if (!exists()) return null
    val name = getString("name")?.trim().orEmpty()
    if (name.isBlank()) return null
    return PersonEntity(
        id = id,
        name = name,
        self = getBoolean("self") ?: (id == SELF_ID),
        locked = getBoolean("locked") ?: (id == SELF_ID || id == OTHER_ID),
        sortOrder = getLong("sortOrder")?.toInt() ?: 10,
        pendingSync = false,
    )
}

private fun DocumentSnapshot.strings(name: String): List<String> =
    (get(name) as? List<*>)?.mapNotNull { it?.toString()?.trim()?.ifBlank { null } } ?: emptyList()
