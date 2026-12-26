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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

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
}

/** In-memory fake for unit tests and previews. Applies the same field rules. */
class InMemorySpeakersRepository(
    initialSpeakers: List<Speaker> = emptyList(),
    initialCommunities: List<Community> = emptyList(),
    private val eventsByCommunity: Map<String, List<CommunityEvent>> = emptyMap(),
    initialBlocklist: Blocklist = Blocklist(),
    initialTaxonomy: Taxonomy = Taxonomy(),
    remoteSynonymGroups: List<List<String>> = emptyList(),
) : SpeakersRepository {
    override val speakers = MutableStateFlow(initialSpeakers)
    override val communities = MutableStateFlow(initialCommunities)
    override val metaState = MutableStateFlow(MetaState())
    override val taxonomy = MutableStateFlow(initialTaxonomy)
    override val synonymGroups = MutableStateFlow(synonymGroupsWithRemote(remoteSynonymGroups))
    override val blocklist = MutableStateFlow(initialBlocklist)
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

    /** Converts Timestamp values to epoch millis for the pure mapping layer. */
    private fun plainMap(data: Map<String, Any?>?): Map<String, Any?> =
        data.orEmpty().mapValues { (_, value) ->
            if (value is Timestamp) value.toDate().time else value
        }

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
}
