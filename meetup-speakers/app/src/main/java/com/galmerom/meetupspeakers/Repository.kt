package com.galmerom.meetupspeakers

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

object Collections {
    const val SPEAKERS = "meetup_speakers"
    const val COMMUNITIES = "meetup_communities"
    const val EVENTS = "events"
    const val META = "meetup_speakers_meta"
    const val PENDING = "meetup_speakers_pending"
    const val ERRORS = "meetup_speakers_errors"
    const val META_STATE = "state"
    const val META_TAXONOMY = "taxonomy"
    const val META_SYNONYMS = "keyword_synonyms"
    const val META_BLOCKLIST = "blocklist"
    const val META_CUSTOM_CATEGORIES = "custom_categories"
    const val LISTS = "meetup_speaker_lists"
}

enum class RepoStatusKind { LOADING, READY, NOT_CONFIGURED, PERMISSION_DENIED, ERROR }

data class RepoStatus(
    val kind: RepoStatusKind = RepoStatusKind.LOADING,
    val message: String = "",
) {
    val isReady: Boolean get() = kind == RepoStatusKind.READY
}

const val REPO_CONNECTION_ERROR_MESSAGE: String =
    "לא הצלחנו להתחבר למסד הנתונים. בדקו את החיבור לאינטרנט ונסו שוב."

const val REPO_PERMISSION_DENIED_MESSAGE: String =
    "המכשיר הזה אינו מורשה לגשת למאגר המרצים. " +
        "אם זה הטלפון הנכון, צריך לאשר אותו במסד הנתונים."

/**
 * Status after a snapshot of the speakers collection was delivered (a cached
 * snapshot counts). Loading finishes only here — never right after the
 * listeners are attached — and an error status is never overwritten by READY.
 */
fun statusAfterSpeakersSnapshot(current: RepoStatus): RepoStatus = when (current.kind) {
    RepoStatusKind.LOADING, RepoStatusKind.READY -> RepoStatus(RepoStatusKind.READY)
    RepoStatusKind.NOT_CONFIGURED,
    RepoStatusKind.PERMISSION_DENIED,
    RepoStatusKind.ERROR -> current
}

/**
 * Status after the speakers listener failed. A permission failure always
 * shows PERMISSION_DENIED (as before). Any other failure before the first
 * snapshot ends the loading state with ERROR instead of leaving the app
 * stuck in LOADING; after the first snapshot the current status is kept.
 * An existing error or NOT_CONFIGURED status is never downgraded.
 */
fun statusAfterSpeakersListenerError(
    current: RepoStatus,
    permissionDenied: Boolean,
    firstSnapshotArrived: Boolean,
): RepoStatus = when {
    current.kind == RepoStatusKind.NOT_CONFIGURED -> current
    permissionDenied -> RepoStatus(
        RepoStatusKind.PERMISSION_DENIED,
        REPO_PERMISSION_DENIED_MESSAGE,
    )
    firstSnapshotArrived -> current
    current.kind == RepoStatusKind.LOADING -> RepoStatus(
        RepoStatusKind.ERROR,
        REPO_CONNECTION_ERROR_MESSAGE,
    )
    else -> current
}

/**
 * Status after an optional listener (custom categories / named lists) failed.
 * The new features degrade quietly: the global status never changes, so the
 * speaker list stays visible exactly as in 1.0.1.
 */
fun statusAfterOptionalListenerError(current: RepoStatus): RepoStatus = current

/**
 * Data access behind an interface, with an in-memory fake for unit tests.
 * The app writes only the user fields plus new pending documents.
 */
interface SpeakersRepository {
    val speakers: StateFlow<List<Speaker>>
    val communities: StateFlow<List<Community>>
    val metaState: StateFlow<MetaState>
    val taxonomy: StateFlow<Taxonomy>
    val synonymGroups: StateFlow<List<List<String>>> // built-in merged with Firestore
    val blocklist: StateFlow<Blocklist>
    val customCategories: StateFlow<List<CustomCategory>>

    /** Built-in domains hidden from the filter (1.0.3 category management). */
    val hiddenBuiltInDomains: StateFlow<List<String>>

    /** Custom-list ids hidden from dialogs/dropdown (1.0.4 list management). */
    val hiddenSpeakerListIds: StateFlow<List<String>>

    /** True after the first custom_categories snapshot (cache or server). */
    val customCategoriesLoaded: StateFlow<Boolean>
    val speakerLists: StateFlow<List<NamedSpeakerList>>
    val status: StateFlow<RepoStatus>

    fun start()

    suspend fun loadEvents(communityId: String): List<CommunityEvent>

    /** Writes user fields only; unknown fields are dropped by [sanitizeUserFields]. */
    suspend fun updateUserFields(speakerId: String, fields: Map<String, Any?>)

    suspend fun resetAllRelevance()
    suspend fun createPending(pending: PendingSpeaker): String

    suspend fun setRelevance(speakerId: String, relevance: Relevance) =
        updateUserFields(speakerId, mapOf("relevance" to relevance.stored))

    suspend fun setRating(speakerId: String, rating: Int?) =
        updateUserFields(speakerId, mapOf("sharonRating" to validRating(rating)))

    suspend fun setOutreach(speakerId: String, outreach: OutreachStatus) =
        updateUserFields(speakerId, mapOf("outreachStatus" to outreach.stored))

    suspend fun saveContactNotes(speakerId: String, text: String) =
        updateUserFields(speakerId, mapOf("contactNotes" to text))

    suspend fun saveNotes(speakerId: String, text: String) =
        updateUserFields(speakerId, mapOf("notes" to text))

    suspend fun softDelete(speakerId: String)

    suspend fun addCustomCategory(name: String): CustomCategory

    /** Renames a custom category, keeping its id (speakers stay assigned). */
    suspend fun renameCustomCategory(categoryId: String, name: String)

    /** Deletes a custom category; speakers keep the now-unknown id, ignored. */
    suspend fun deleteCustomCategory(categoryId: String)

    /** Hides a built-in category from the filter options only. */
    suspend fun hideBuiltInCategory(domain: String)

    /** Restores a hidden built-in category to the filter options. */
    suspend fun restoreBuiltInCategory(domain: String)

    suspend fun setSpeakerCustomCategories(speakerId: String, categoryIds: List<String>) =
        updateUserFields(speakerId, mapOf("customCategoryIds" to categoryIds))

    suspend fun createSpeakerList(name: String): NamedSpeakerList

    suspend fun renameSpeakerList(listId: String, name: String)

    suspend fun deleteSpeakerList(listId: String)

    suspend fun setSpeakerListMembership(
        listId: String,
        speakerId: String,
        included: Boolean,
    )

    /** Hides a custom list; its speakers and membership stay untouched. */
    suspend fun hideSpeakerList(listId: String)

    /** Restores a hidden custom list with every speaker intact. */
    suspend fun restoreSpeakerList(listId: String)
}

/** In-memory fake for unit tests and previews. Applies the same field rules. */
class InMemorySpeakersRepository(
    initialSpeakers: List<Speaker> = emptyList(),
    initialCommunities: List<Community> = emptyList(),
    private val eventsByCommunity: Map<String, List<CommunityEvent>> = emptyMap(),
    initialBlocklist: Blocklist = Blocklist(),
    initialTaxonomy: Taxonomy = Taxonomy(),
    remoteSynonymGroups: List<List<String>> = emptyList(),
    initialCustomCategories: List<CustomCategory> = emptyList(),
    initialHiddenBuiltInDomains: List<String> = emptyList(),
    initialSpeakerLists: List<NamedSpeakerList> = emptyList(),
    initialHiddenSpeakerListIds: List<String> = emptyList(),
) : SpeakersRepository {
    override val speakers = MutableStateFlow(initialSpeakers)
    override val communities = MutableStateFlow(initialCommunities)
    override val metaState = MutableStateFlow(MetaState())
    override val taxonomy = MutableStateFlow(initialTaxonomy)
    override val synonymGroups = MutableStateFlow(synonymGroupsWithRemote(remoteSynonymGroups))
    override val blocklist = MutableStateFlow(initialBlocklist)
    override val customCategories = MutableStateFlow(initialCustomCategories)
    override val hiddenBuiltInDomains =
        MutableStateFlow(initialHiddenBuiltInDomains.distinct())
    override val hiddenSpeakerListIds =
        MutableStateFlow(initialHiddenSpeakerListIds.distinct())
    override val customCategoriesLoaded = MutableStateFlow(true)
    override val speakerLists = MutableStateFlow(initialSpeakerLists)
    override val status = MutableStateFlow(RepoStatus(RepoStatusKind.READY))

    val pendingCreated = mutableListOf<PendingSpeaker>()

    override fun start() = Unit

    override suspend fun loadEvents(communityId: String): List<CommunityEvent> =
        eventsNewestFirst(eventsByCommunity[communityId].orEmpty())

    override suspend fun updateUserFields(speakerId: String, fields: Map<String, Any?>) {
        val clean = sanitizeUserFields(fields)
        speakers.value = speakers.value.map { speaker ->
            if (speaker.id != speakerId) {
                speaker
            } else {
                val merged = speakerToMap(speaker).toMutableMap()
                merged.putAll(clean)
                speakerFromMap(speaker.id, merged)
            }
        }
    }

    override suspend fun resetAllRelevance() {
        speakers.value = resetRelevance(speakers.value)
    }

    override suspend fun createPending(pending: PendingSpeaker): String {
        pendingCreated += pending
        return "pending-" + pendingCreated.size
    }

    override suspend fun softDelete(speakerId: String) {
        updateUserFields(
            speakerId,
            mapOf("deleted" to true, "deletedAt" to System.currentTimeMillis()),
        )
    }

    override suspend fun addCustomCategory(name: String): CustomCategory {
        // The array limit includes both reserved metadata items.
        val itemCount = customCategories.value.size +
            (if (hiddenBuiltInDomains.value.isEmpty()) 0 else 1) +
            (if (hiddenSpeakerListIds.value.isEmpty()) 0 else 1)
        check(itemCount < MAX_CATEGORY_ITEMS) { "too many categories" }
        val category = CustomCategory(
            id = "c_" + UUID.randomUUID().toString().replace("-", ""),
            name = name.trim(),
            createdAtMillis = System.currentTimeMillis(),
        )
        customCategories.value = customCategories.value + category
        return category
    }

    override suspend fun renameCustomCategory(categoryId: String, name: String) {
        customCategories.value = customCategories.value.map {
            if (it.id == categoryId) it.copy(name = name.trim()) else it
        }
    }

    override suspend fun deleteCustomCategory(categoryId: String) {
        customCategories.value =
            customCategories.value.filterNot { it.id == categoryId }
    }

    override suspend fun hideBuiltInCategory(domain: String) {
        if (domain.isBlank() || domain in hiddenBuiltInDomains.value) return
        // Creating the metadata item must keep the array within the limit.
        if (hiddenBuiltInDomains.value.isEmpty()) {
            check(customCategories.value.size < MAX_CATEGORY_ITEMS) {
                "too many categories"
            }
        }
        hiddenBuiltInDomains.value = hiddenBuiltInDomains.value + domain
    }

    override suspend fun restoreBuiltInCategory(domain: String) {
        hiddenBuiltInDomains.value =
            hiddenBuiltInDomains.value.filterNot { it == domain }
    }

    override suspend fun createSpeakerList(name: String): NamedSpeakerList {
        val now = System.currentTimeMillis()
        val list = NamedSpeakerList(
            id = "list-" + UUID.randomUUID().toString().replace("-", ""),
            name = name.trim(),
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        speakerLists.value = speakerLists.value + list
        return list
    }

    override suspend fun renameSpeakerList(listId: String, name: String) {
        speakerLists.value = speakerLists.value.map {
            if (it.id == listId) {
                it.copy(name = name.trim(), updatedAtMillis = System.currentTimeMillis())
            } else {
                it
            }
        }
    }

    override suspend fun deleteSpeakerList(listId: String) {
        speakerLists.value = speakerLists.value.filterNot { it.id == listId }
        hiddenSpeakerListIds.value =
            hiddenSpeakerListIds.value.filterNot { it == listId }
    }

    override suspend fun hideSpeakerList(listId: String) {
        if (listId.isBlank() || listId in hiddenSpeakerListIds.value) return
        if (hiddenSpeakerListIds.value.isEmpty()) {
            check(customCategories.value.size < MAX_CATEGORY_ITEMS) {
                "too many categories"
            }
        }
        hiddenSpeakerListIds.value = hiddenSpeakerListIds.value + listId
    }

    override suspend fun restoreSpeakerList(listId: String) {
        hiddenSpeakerListIds.value =
            hiddenSpeakerListIds.value.filterNot { it == listId }
    }

    override suspend fun setSpeakerListMembership(
        listId: String,
        speakerId: String,
        included: Boolean,
    ) {
        speakerLists.value = speakerLists.value.map { list ->
            if (list.id != listId) {
                list
            } else {
                val ids = if (included) {
                    (list.speakerIds + speakerId).distinct()
                } else {
                    list.speakerIds.filterNot { it == speakerId }
                }
                list.copy(
                    speakerIds = ids,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            }
        }
    }
}

/**
 * Firestore implementation. Offline persistence is enabled, so without
 * internet the app shows cached data and pending writes sync later.
 * Sign-in is anonymous (allowed only for mapped devices by the rules);
 * there is no login screen in 1.0.0. Without google-services.json the app
 * still opens and shows a clear Hebrew message instead of crashing.
 */
class FirestoreSpeakersRepository(context: Context) : SpeakersRepository {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false

    /** True once the first speakers snapshot (cache or server) was delivered. */
    @Volatile
    private var firstSpeakersSnapshotArrived = false

    override val speakers = MutableStateFlow<List<Speaker>>(emptyList())
    override val communities = MutableStateFlow<List<Community>>(emptyList())
    override val metaState = MutableStateFlow(MetaState())
    override val taxonomy = MutableStateFlow(Taxonomy())
    override val synonymGroups =
        MutableStateFlow(synonymGroupsWithRemote(emptyList()))
    override val blocklist = MutableStateFlow(Blocklist())
    override val customCategories = MutableStateFlow<List<CustomCategory>>(emptyList())
    override val hiddenBuiltInDomains = MutableStateFlow<List<String>>(emptyList())
    override val hiddenSpeakerListIds = MutableStateFlow<List<String>>(emptyList())
    override val customCategoriesLoaded = MutableStateFlow(false)
    override val speakerLists = MutableStateFlow<List<NamedSpeakerList>>(emptyList())
    override val status = MutableStateFlow(RepoStatus())

    private fun db(): FirebaseFirestore = FirebaseFirestore.getInstance()

    override fun start() {
        if (started) return
        started = true
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            status.value = RepoStatus(
                RepoStatusKind.NOT_CONFIGURED,
                "האפליקציה עדיין לא מחוברת למסד הנתונים. " +
                    "חסר קובץ ההגדרות של Firebase, ולכן אי אפשר להציג מרצים כרגע.",
            )
            return
        }
        scope.launch {
            try {
                val firestore = db()
                // Offline persistence: cached reads, queued writes.
                runCatching {
                    firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                        .build()
                }
                signInAnonymously()
                attachListeners(firestore)
                // Stay LOADING until the first speakers snapshot arrives; the
                // speakers listener switches to READY (see attachListeners).
            } catch (e: Exception) {
                report("firestore_start", e)
                if (status.value.kind == RepoStatusKind.LOADING) {
                    status.value = RepoStatus(
                        RepoStatusKind.ERROR,
                        REPO_CONNECTION_ERROR_MESSAGE,
                    )
                }
            }
        }
    }

    private suspend fun signInAnonymously() {
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) {
            auth.signInAnonymously().await()
        }
    }

    private fun report(stage: String, error: Throwable) {
        // Deduplicated inside CrashReporter; also buffered locally by ErrorReporter.
        CrashReporter.reportNonFatal(appContext, stage, error)
        ErrorReporter.report(appContext, error, screen = stage)
    }

    private fun onListenerError(
        stage: String,
        error: FirebaseFirestoreException?,
        speakersListener: Boolean = false,
    ) {
        if (error == null) return
        report(stage, error)
        val permissionDenied =
            error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        if (speakersListener) {
            status.value = statusAfterSpeakersListenerError(
                current = status.value,
                permissionDenied = permissionDenied,
                firstSnapshotArrived = firstSpeakersSnapshotArrived,
            )
        } else if (permissionDenied &&
            status.value.kind != RepoStatusKind.NOT_CONFIGURED
        ) {
            status.value = RepoStatus(
                RepoStatusKind.PERMISSION_DENIED,
                REPO_PERMISSION_DENIED_MESSAGE,
            )
        }
    }

    /**
     * Optional listeners (custom categories, named lists) must never break
     * the app: report once, keep the last known values, keep the status.
     */
    private fun onOptionalListenerError(
        stage: String,
        error: FirebaseFirestoreException?,
    ) {
        if (error == null) return
        report(stage, error)
        status.value = statusAfterOptionalListenerError(status.value)
    }

    /** Converts Timestamp values to epoch millis for the pure mapping layer. */
    private fun plainValue(value: Any?): Any? = when (value) {
        is Timestamp -> value.toDate().time
        is Map<*, *> -> value.entries.associate { (k, v) -> k.toString() to plainValue(v) }
        is List<*> -> value.map { plainValue(it) }
        else -> value
    }

    private fun plainMap(data: Map<String, Any?>?): Map<String, Any?> =
        data.orEmpty().mapValues { (_, value) -> plainValue(value) }

    private fun attachListeners(firestore: FirebaseFirestore) {
        firestore.collection(Collections.SPEAKERS)
            .addSnapshotListener { snapshot, error ->
                onListenerError("speakers_listener", error, speakersListener = true)
                if (snapshot != null) {
                    speakers.value = snapshot.documents.map { doc ->
                        speakerFromMap(doc.id, plainMap(doc.data))
                    }
                    firstSpeakersSnapshotArrived = true
                    status.value = statusAfterSpeakersSnapshot(status.value)
                }
            }
        firestore.collection(Collections.COMMUNITIES)
            .addSnapshotListener { snapshot, error ->
                onListenerError("communities_listener", error)
                if (snapshot != null) {
                    communities.value = snapshot.documents.map { doc ->
                        communityFromMap(doc.id, plainMap(doc.data))
                    }
                }
            }
        val meta = firestore.collection(Collections.META)
        meta.document(Collections.META_STATE).addSnapshotListener { doc, error ->
            onListenerError("meta_state_listener", error)
            if (doc != null) metaState.value = metaStateFromMap(plainMap(doc.data))
        }
        meta.document(Collections.META_TAXONOMY).addSnapshotListener { doc, error ->
            onListenerError("meta_taxonomy_listener", error)
            if (doc != null) taxonomy.value = taxonomyFromMap(plainMap(doc.data))
        }
        meta.document(Collections.META_SYNONYMS).addSnapshotListener { doc, error ->
            onListenerError("meta_synonyms_listener", error)
            if (doc != null) {
                synonymGroups.value =
                    synonymGroupsWithRemote(synonymGroupsFromMap(plainMap(doc.data)))
            }
        }
        meta.document(Collections.META_BLOCKLIST).addSnapshotListener { doc, error ->
            onListenerError("meta_blocklist_listener", error)
            if (doc != null) blocklist.value = blocklistFromMap(plainMap(doc.data))
        }
        meta.document(Collections.META_CUSTOM_CATEGORIES)
            .addSnapshotListener { doc, error ->
                onOptionalListenerError("custom_categories_listener", error)
                if (doc != null && error == null) {
                    // A missing document is a loaded, empty state. On error
                    // the last known categories and hidden domains stay.
                    val parsed = parseCustomCategoriesDocument(
                        if (doc.exists()) plainMap(doc.data) else null,
                        builtInDomains = (Domains.ALL + taxonomy.value.domains)
                            .distinct(),
                    )
                    customCategories.value = parsed.categories
                    hiddenBuiltInDomains.value = parsed.hiddenBuiltInDomains
                    hiddenSpeakerListIds.value = parsed.hiddenSpeakerListIds
                    customCategoriesLoaded.value = true
                }
            }
        firestore.collection(Collections.LISTS)
            .addSnapshotListener { snapshot, error ->
                onOptionalListenerError("speaker_lists_listener", error)
                if (snapshot != null) {
                    speakerLists.value = snapshot.documents.map { doc ->
                        namedSpeakerListFromMap(doc.id, plainMap(doc.data))
                    }.sortedBy { it.name.lowercase() }
                }
            }
    }

    override suspend fun loadEvents(communityId: String): List<CommunityEvent> {
        if (FirebaseApp.getApps(appContext).isEmpty()) return emptyList()
        return try {
            val snapshot = db().collection(Collections.COMMUNITIES)
                .document(communityId)
                .collection(Collections.EVENTS)
                .get()
                .await()
            eventsNewestFirst(
                snapshot.documents.map { doc ->
                    communityEventFromMap(doc.id, plainMap(doc.data))
                },
            )
        } catch (e: Exception) {
            report("load_events", e)
            emptyList()
        }
    }

    override suspend fun updateUserFields(speakerId: String, fields: Map<String, Any?>) {
        val clean = sanitizeUserFields(fields).toMutableMap()
        if (clean.isEmpty()) return
        clean["userUpdatedAt"] = FieldValue.serverTimestamp()
        try {
            db().collection(Collections.SPEAKERS).document(speakerId).update(clean).await()
        } catch (e: Exception) {
            // Offline writes are queued by Firestore; a real failure is reported once.
            report("update_user_fields", e)
            throw e
        }
    }

    override suspend fun resetAllRelevance() {
        val ids = speakers.value.map { it.id }
        try {
            for (chunk in ids.chunked(450)) {
                val batch = db().batch()
                for (id in chunk) {
                    batch.update(
                        db().collection(Collections.SPEAKERS).document(id),
                        mapOf(
                            "relevance" to Relevance.NONE.stored,
                            "userUpdatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                batch.commit().await()
            }
        } catch (e: Exception) {
            report("reset_relevance", e)
            throw e
        }
    }

    override suspend fun createPending(pending: PendingSpeaker): String {
        val data = pendingToMap(pending).toMutableMap()
        data["createdAt"] = FieldValue.serverTimestamp()
        return try {
            val ref = db().collection(Collections.PENDING).document()
            ref.set(data).await()
            ref.id
        } catch (e: Exception) {
            report("create_pending", e)
            throw e
        }
    }

    override suspend fun softDelete(speakerId: String) {
        val fields = mapOf<String, Any?>(
            "deleted" to true,
            "deletedAt" to FieldValue.serverTimestamp(),
        )
        // deletedAt as a server timestamp bypasses sanitizeUserFields typing on purpose:
        // it is an allowed user field, written through the same guarded path.
        val clean = sanitizeUserFields(fields).toMutableMap()
        clean["userUpdatedAt"] = FieldValue.serverTimestamp()
        try {
            db().collection(Collections.SPEAKERS).document(speakerId).update(clean).await()
        } catch (e: Exception) {
            report("soft_delete", e)
            throw e
        }
    }

    /** Hidden list ids exactly as stored, unfiltered, so a write never drops one. */
    private fun rawHiddenSpeakerListIds(
        items: List<Map<String, Any?>>,
    ): List<String> {
        val metadata = items.firstOrNull {
            (it["id"] as? String) == HIDDEN_SPEAKER_LISTS_METADATA_ID
        }
        return (metadata?.get("hiddenSpeakerListIds") as? List<*>)
            .orEmpty()
            .mapNotNull { (it as? String)?.trim()?.takeIf { id -> id.isNotEmpty() } }
            .distinct()
    }

    /** Hidden domains exactly as stored, unfiltered, so a write never drops one. */
    private fun rawHiddenBuiltInDomains(
        items: List<Map<String, Any?>>,
    ): List<String> {
        val metadata = items.firstOrNull {
            (it["id"] as? String) == HIDDEN_BUILTIN_METADATA_ID
        }
        return (metadata?.get("hiddenBuiltInDomains") as? List<*>)
            .orEmpty()
            .mapNotNull { (it as? String)?.trim()?.takeIf { name -> name.isNotEmpty() } }
            .distinct()
    }

    /**
     * One transactional write of the custom_categories document. The raw
     * item list is transformed as stored, so the hidden-built-ins metadata
     * item, unknown items and extra fields survive every write. The written
     * document contains only `categories` and `updatedAt`.
     */
    private suspend fun <T> updateCustomCategoriesDocument(
        stage: String,
        transform: (List<Map<String, Any?>>) -> Pair<List<Map<String, Any?>>, T>,
    ): T {
        val ref = db().collection(Collections.META)
            .document(Collections.META_CUSTOM_CATEGORIES)
        return try {
            db().runTransaction(
                object : Transaction.Function<T> {
                    override fun apply(transaction: Transaction): T {
                        val snapshot = transaction.get(ref)
                        @Suppress("UNCHECKED_CAST")
                        val currentItems = if (snapshot.exists()) {
                            (snapshot.data?.get("categories") as? List<*>)
                                .orEmpty()
                                .mapNotNull { it as? Map<String, Any?> }
                        } else {
                            emptyList()
                        }
                        val (items, result) = transform(currentItems)
                        transaction.set(
                            ref,
                            customCategoriesDocumentMap(
                                items,
                                FieldValue.serverTimestamp(),
                            ),
                            SetOptions.merge(),
                        )
                        return result
                    }
                },
            ).await()
        } catch (e: Exception) {
            report(stage, e)
            throw e
        }
    }

    override suspend fun addCustomCategory(name: String): CustomCategory {
        val trimmed = name.trim()
        val now = System.currentTimeMillis()
        val category = CustomCategory(
            id = "c_" + UUID.randomUUID().toString().replace("-", ""),
            name = trimmed,
            createdAtMillis = now,
        )
        return updateCustomCategoriesDocument("add_custom_category") { items ->
            val item = mapOf<String, Any?>(
                "id" to category.id,
                "name" to category.name,
                "createdAt" to Timestamp(
                    now / 1000,
                    ((now % 1000) * 1000000).toInt(),
                ),
            )
            addCategoryItem(items, item) to category
        }
    }

    override suspend fun renameCustomCategory(categoryId: String, name: String) {
        updateCustomCategoriesDocument("rename_custom_category") { items ->
            check(items.any { (it["id"] as? String) == categoryId }) {
                "category not found"
            }
            renameCategoryItem(items, categoryId, name) to Unit
        }
    }

    override suspend fun deleteCustomCategory(categoryId: String) {
        updateCustomCategoriesDocument("delete_custom_category") { items ->
            deleteCategoryItem(items, categoryId) to Unit
        }
    }

    override suspend fun hideBuiltInCategory(domain: String) {
        updateCustomCategoriesDocument("hide_builtin_category") { items ->
            withHiddenBuiltInDomains(items, rawHiddenBuiltInDomains(items) + domain) to Unit
        }
    }

    override suspend fun restoreBuiltInCategory(domain: String) {
        updateCustomCategoriesDocument("restore_builtin_category") { items ->
            withHiddenBuiltInDomains(
                items,
                rawHiddenBuiltInDomains(items).filterNot { it == domain },
            ) to Unit
        }
    }

    override suspend fun createSpeakerList(name: String): NamedSpeakerList {
        val trimmed = name.trim()
        return try {
            val ref = db().collection(Collections.LISTS).document()
            ref.set(
                mapOf<String, Any?>(
                    "name" to trimmed,
                    "speakerIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            NamedSpeakerList(id = ref.id, name = trimmed)
        } catch (e: Exception) {
            report("create_speaker_list", e)
            throw e
        }
    }

    override suspend fun renameSpeakerList(listId: String, name: String) {
        try {
            db().collection(Collections.LISTS).document(listId).update(
                mapOf<String, Any?>(
                    "name" to name.trim(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        } catch (e: Exception) {
            report("rename_speaker_list", e)
            throw e
        }
    }

    override suspend fun deleteSpeakerList(listId: String) {
        try {
            db().collection(Collections.LISTS).document(listId).delete().await()
        } catch (e: Exception) {
            report("delete_speaker_list", e)
            throw e
        }
        // Optional clean-up of the hidden-ids metadata; a stale id is ignored
        // when filtering, so a failure here must not fail the deletion.
        runCatching {
            updateCustomCategoriesDocument("delete_speaker_list_cleanup") { items ->
                withHiddenSpeakerListIds(
                    items,
                    rawHiddenSpeakerListIds(items).filterNot { it == listId },
                ) to Unit
            }
        }
    }

    override suspend fun hideSpeakerList(listId: String) {
        updateCustomCategoriesDocument("hide_speaker_list") { items ->
            withHiddenSpeakerListIds(items, rawHiddenSpeakerListIds(items) + listId) to Unit
        }
    }

    override suspend fun restoreSpeakerList(listId: String) {
        updateCustomCategoriesDocument("restore_speaker_list") { items ->
            withHiddenSpeakerListIds(
                items,
                rawHiddenSpeakerListIds(items).filterNot { it == listId },
            ) to Unit
        }
    }

    override suspend fun setSpeakerListMembership(
        listId: String,
        speakerId: String,
        included: Boolean,
    ) {
        try {
            db().collection(Collections.LISTS).document(listId).update(
                mapOf<String, Any?>(
                    "speakerIds" to if (included) {
                        FieldValue.arrayUnion(speakerId)
                    } else {
                        FieldValue.arrayRemove(speakerId)
                    },
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        } catch (e: Exception) {
            report("speaker_list_membership", e)
            throw e
        }
    }
}
