package com.galmerom.seriesmovies

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Firestore data layer (SPEC 7.1). Everything lives under users/{uid} so the
 * model is multi-user ready; v1 uid is "gal" and there is no login screen —
 * the device signs in anonymously in the background and the security rules
 * map that auth uid to "gal" via allowed_devices (SPEC 7.4).
 *
 * Offline persistence is enabled, so the app opens with cached data and
 * writes queue until the connection returns (QA-24).
 */
class FirestoreRepository(
    private val context: Context,
    val uid: String = V1_UID,
) {
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val userDoc get() = db.collection("users").document(uid)

    companion object {
        const val V1_UID = "gal"

        /**
         * Process-wide single-flight guard (075 part D): AppShell and
         * NewSeasonWorker use different repository instances, so the mutex
         * must live here, not on an instance.
         */
        private val signInGuard = SingleFlightSignInGuard()
        @Volatile private var persistenceEnabled = false

        fun enableOfflinePersistence() {
            if (persistenceEnabled) return
            synchronized(this) {
                if (persistenceEnabled) return
                FirebaseFirestore.getInstance().firestoreSettings =
                    FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(
                            PersistentCacheSettings.newBuilder()
                                .setSizeBytes(100L * 1024 * 1024)
                                .build(),
                        )
                        .build()
                persistenceEnabled = true
            }
        }
    }

    /**
     * Silent anonymous sign-in; no login screen in v1. Guarded by the shared
     * [signInGuard] so concurrent first-launch callers (AppShell +
     * NewSeasonWorker) create exactly one anonymous user; a persisted user
     * restored by Firebase is never replaced.
     */
    suspend fun ensureSignedIn(): Result<Unit> = runCatching {
        val auth = FirebaseAuth.getInstance()
        signInGuard.ensure(
            currentUser = { auth.currentUser },
            signIn = { auth.signInAnonymously().await().user },
        )
        Unit
    }.onFailure { ErrorReporter.report(context, it, "anonymous_auth") }

    data class SyncState(val fromCache: Boolean, val hasPendingWrites: Boolean)

    // ------------------------------------------------------------ streams

    fun itemsFlow(onSync: (SyncState) -> Unit = {}): Flow<List<TitleItem>> =
        collectionFlow("items", onSync) { it.toTitleItem() }

    fun recommendationsFlow(): Flow<List<Recommendation>> =
        collectionFlow("recommendations") { it.toRecommendation() }

    fun requestsFlow(): Flow<List<RecommendationRequest>> =
        collectionFlow("recommendation_requests") { it.toRequest() }

    fun actorRatingsFlow(): Flow<List<ActorRating>> =
        collectionFlow("actor_ratings") { it.toActorRating() }

    fun tarbutiThreadsFlow(): Flow<List<TarbutiThread>> =
        collectionFlow("tarbuti_threads") { it.toTarbutiThread() }

    private fun <T> collectionFlow(
        name: String,
        onSync: (SyncState) -> Unit = {},
        map: (DocumentSnapshot) -> T,
    ): Flow<List<T>> = callbackFlow {
        val registration = userDoc.collection(name).addSnapshotListener { snapshot, error ->
            if (error != null) {
                ErrorReporter.report(context, error, "firestore_listen_$name")
                return@addSnapshotListener
            }
            if (snapshot != null) {
                onSync(
                    SyncState(
                        fromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    ),
                )
                trySend(snapshot.documents.map(map))
            }
        }
        awaitClose { registration.remove() }
    }

    // ------------------------------------------------------------ writes

    /** Upsert an item and record a sync_events upsert for Tarbuti (SPEC 8). */
    suspend fun saveItem(item: TitleItem, changedFields: List<String> = listOf("upsert")) {
        val now = System.currentTimeMillis()
        val toSave = item.copy(
            rating = Ratings.snap(item.rating),
            seasonRatings = Ratings.cleanSeasonRatings(item.seasonRatings),
            lengthCategory = item.lengthCategory ?: LengthCategories.derive(item),
            updatedAt = if (item.updatedAt > 0) item.updatedAt else now,
            createdAt = if (item.createdAt > 0) item.createdAt else now,
        )
        writeItem(toSave)
        writeSyncEvent(
            SyncEvent(
                entity = "item",
                entityId = toSave.tmdbKey,
                op = "upsert",
                changedFields = changedFields,
                origin = "app",
                payload = mapOf(
                    "tmdbKey" to toSave.tmdbKey,
                    "titleHe" to toSave.titleHe,
                    "titleEn" to toSave.titleEn,
                    "status" to toSave.status.firestoreValue,
                    "rating" to toSave.rating,
                ),
                createdAt = now,
            ),
        )
    }

    /** Soft delete (decision 1): deleted=true + sync_events op=delete origin=app. */
    suspend fun softDeleteItem(item: TitleItem) {
        val (deleted, event) = DeleteFlow.softDelete(item, System.currentTimeMillis())
        writeItem(deleted)
        writeSyncEvent(event)
    }

    private suspend fun writeItem(item: TitleItem) {
        runCatching {
            userDoc.collection("items").document(item.tmdbKey)
                .set(item.toMap(), SetOptions.merge()).await()
        }.onFailure {
            ErrorReporter.report(context, it, "firestore_save_item")
            throw it
        }
    }

    suspend fun writeSyncEvent(event: SyncEvent) {
        runCatching {
            userDoc.collection("sync_events").add(
                mapOf(
                    "entity" to event.entity,
                    "entityId" to event.entityId,
                    "op" to event.op,
                    "changedFields" to event.changedFields,
                    "origin" to event.origin,
                    "payload" to event.payload,
                    "createdAt" to Date(event.createdAt),
                    "processedAt" to null,
                ),
            ).await()
        }.onFailure { ErrorReporter.report(context, it, "firestore_sync_event") }
    }

    suspend fun createRecommendationRequest(request: RecommendationRequest): String {
        val doc = userDoc.collection("recommendation_requests").document()
        val withId = request.copy(id = doc.id)
        runCatching { doc.set(withId.toMap()).await() }
            .onFailure {
                ErrorReporter.report(context, it, "firestore_create_request")
                throw it
            }
        writeSyncEvent(
            SyncEvent(
                entity = "recommendation_request",
                entityId = doc.id,
                op = "upsert",
                changedFields = listOf("mode", "status"),
                origin = "app",
                payload = mapOf("mode" to request.mode),
                createdAt = System.currentTimeMillis(),
            ),
        )
        return doc.id
    }

    suspend fun decideRecommendation(recommendation: Recommendation, status: String) {
        val now = System.currentTimeMillis()
        runCatching {
            userDoc.collection("recommendations").document(recommendation.id)
                .set(
                    mapOf(
                        "status" to status,
                        "decidedAt" to Date(now),
                        "isNew" to false,
                    ),
                    SetOptions.merge(),
                ).await()
        }.onFailure { ErrorReporter.report(context, it, "firestore_decide_recommendation") }
        writeSyncEvent(
            SyncEvent(
                entity = "recommendation",
                entityId = recommendation.id,
                op = "decision",
                changedFields = listOf("status"),
                origin = "app",
                payload = mapOf("status" to status, "tmdbKey" to recommendation.tmdbKey),
                createdAt = now,
            ),
        )
    }

    suspend fun markRecommendationSeen(recommendationId: String) {
        runCatching {
            userDoc.collection("recommendations").document(recommendationId)
                .set(mapOf("isNew" to false), SetOptions.merge()).await()
        }.onFailure { ErrorReporter.report(context, it, "firestore_mark_seen") }
    }

    suspend fun saveActorRating(rating: ActorRating) {
        val toSave = rating.copy(
            rating = Ratings.snap(rating.rating),
            updatedAt = System.currentTimeMillis(),
        )
        runCatching {
            userDoc.collection("actor_ratings").document(rating.personId.toString())
                .set(toSave.toMap(), SetOptions.merge()).await()
        }.onFailure {
            ErrorReporter.report(context, it, "firestore_save_actor_rating")
            throw it
        }
    }

    suspend fun createTarbutiThread(thread: TarbutiThread): String {
        val doc = userDoc.collection("tarbuti_threads").document()
        runCatching { doc.set(thread.copy(id = doc.id).toMap()).await() }
            .onFailure {
                ErrorReporter.report(context, it, "firestore_create_thread")
                throw it
            }
        return doc.id
    }

    suspend fun markThreadRead(threadId: String) {
        runCatching {
            userDoc.collection("tarbuti_threads").document(threadId)
                .set(mapOf("read" to true), SetOptions.merge()).await()
        }.onFailure { ErrorReporter.report(context, it, "firestore_thread_read") }
    }

    suspend fun savePreferences(preferences: AppPreferences) {
        runCatching {
            userDoc.set(
                mapOf(
                    "displayName" to "גל",
                    "recommendationProvider" to "tarbuti",
                    "preferences" to mapOf(
                        "theme" to preferences.theme.firestoreValue,
                        "fontSize" to preferences.fontSize.firestoreValue,
                        "sortMode" to preferences.sortMode.firestoreValue,
                    ),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
        }.onFailure { ErrorReporter.report(context, it, "firestore_save_preferences") }
    }

    /** «סנכרן עכשיו»: make sure the network is on and touch the server once. */
    suspend fun syncNow(): Result<Long> = runCatching {
        ensureSignedIn().getOrThrow()
        db.enableNetwork().await()
        userDoc.collection("items").limit(1).get(
            com.google.firebase.firestore.Source.SERVER,
        ).await()
        System.currentTimeMillis()
    }.onFailure { ErrorReporter.report(context, it, "firestore_sync_now") }
}

// ------------------------------------------------------------ mapping (SPEC 7.1)

private fun DocumentSnapshot.longOrNull(field: String): Long? =
    (get(field) as? Number)?.toLong()

private fun DocumentSnapshot.intOrNull(field: String): Int? =
    (get(field) as? Number)?.toInt()

private fun DocumentSnapshot.doubleOrNull(field: String): Double? =
    (get(field) as? Number)?.toDouble()

private fun DocumentSnapshot.millisOrNull(field: String): Long? = when (val v = get(field)) {
    is com.google.firebase.Timestamp -> v.toDate().time
    is Number -> v.toLong()
    is Date -> v.time
    else -> null
}

@Suppress("UNCHECKED_CAST")
private fun DocumentSnapshot.stringList(field: String): List<String> =
    (get(field) as? List<*>)?.filterIsInstance<String>() ?: emptyList()

@Suppress("UNCHECKED_CAST")
private fun parseProviders(raw: Any?): ProvidersIl {
    val map = raw as? Map<String, Any?> ?: return ProvidersIl()
    fun names(key: String): List<String> =
        (map[key] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
    return ProvidersIl(
        flatrate = names("flatrate"),
        rent = names("rent"),
        buy = names("buy"),
        checkedAt = (map["checkedAt"] as? Number)?.toLong()
            ?: (map["checkedAt"] as? com.google.firebase.Timestamp)?.toDate()?.time,
    )
}

@Suppress("UNCHECKED_CAST")
private fun parseCast(raw: Any?): List<CastMember> {
    val list = raw as? List<*> ?: return emptyList()
    return list.filterIsInstance<Map<String, Any?>>().map { m ->
        CastMember(
            id = (m["id"] as? Number)?.toLong() ?: 0,
            nameHe = m["nameHe"] as? String ?: "",
            nameEn = m["nameEn"] as? String ?: "",
            profilePath = m["profilePath"] as? String,
            characterHe = m["characterHe"] as? String ?: "",
            characterEn = m["characterEn"] as? String ?: "",
            roleHe = m["roleHe"] as? String ?: "",
        )
    }
}

private fun DocumentSnapshot.toTitleItem(): TitleItem {
    @Suppress("UNCHECKED_CAST")
    val seasonRatingsRaw = get("seasonRatings") as? Map<String, Any?> ?: emptyMap()
    val seasonRatings = seasonRatingsRaw.entries.mapNotNull { (k, v) ->
        val season = k.toIntOrNull() ?: return@mapNotNull null
        val rating = (v as? Number)?.toDouble() ?: return@mapNotNull null
        season to rating
    }.toMap()

    @Suppress("UNCHECKED_CAST")
    val newSeasonRaw = get("newSeasonAvailable") as? Map<String, Any?>
    return TitleItem(
        tmdbKey = id,
        type = TitleType.fromFirestore(getString("type")),
        tmdbId = longOrNull("tmdbId") ?: 0,
        titleHe = getString("titleHe") ?: "",
        titleEn = getString("titleEn") ?: "",
        originalTitle = getString("originalTitle") ?: "",
        year = intOrNull("year"),
        yearEnd = intOrNull("yearEnd"),
        posterPath = getString("posterPath"),
        backdropPath = getString("backdropPath"),
        overviewHe = getString("overviewHe") ?: "",
        status = WatchStatus.fromFirestore(getString("status")),
        rating = doubleOrNull("rating"),
        seasonRatings = Ratings.cleanSeasonRatings(seasonRatings),
        season = intOrNull("season"),
        episode = intOrNull("episode"),
        seasonCompleted = getBoolean("seasonCompleted") ?: false,
        watchedWithSharon = getBoolean("watchedWithSharon") ?: false,
        sharonOpinion = getString("sharonOpinion"),
        newSeasonAvailable = newSeasonRaw?.let {
            NewSeasonInfo(
                season = (it["season"] as? Number)?.toInt() ?: 0,
                detectedAt = (it["detectedAt"] as? Number)?.toLong() ?: 0,
                seen = it["seen"] as? Boolean ?: false,
            )
        },
        watchedMonth = intOrNull("watchedMonth"),
        watchedYear = intOrNull("watchedYear"),
        tmdbStatus = getString("tmdbStatus"),
        seriesType = getString("seriesType"),
        seasonsCount = intOrNull("seasonsCount"),
        episodesCount = intOrNull("episodesCount"),
        episodeRuntime = intOrNull("episodeRuntime"),
        movieRuntime = intOrNull("movieRuntime"),
        nextSeasonNumber = intOrNull("nextSeasonNumber"),
        nextSeasonAirDate = getString("nextSeasonAirDate"),
        tarbutiUnread = getBoolean("tarbutiUnread") ?: false,
        notes = getString("notes") ?: "",
        dropReason = getString("dropReason"),
        recommendedBy = getString("recommendedBy"),
        genres = stringList("genres"),
        lengthCategory = getString("lengthCategory"),
        companyFit = getString("companyFit"),
        droppedAt = millisOrNull("droppedAt"),
        tags = stringList("tags"),
        providersIL = parseProviders(get("providersIL")),
        cast = parseCast(get("cast")),
        creators = parseCast(get("creators")),
        trailerKey = getString("trailerKey"),
        availableOnMoridim = getBoolean("availableOnMoridim"),
        moridimUrl = getString("moridimUrl"),
        moridimCheckedAt = millisOrNull("moridimCheckedAt"),
        tarbutiReason = getString("tarbutiReason"),
        source = getString("source") ?: "app",
        deleted = getBoolean("deleted") ?: false,
        createdAt = millisOrNull("createdAt") ?: 0,
        updatedAt = millisOrNull("updatedAt") ?: 0,
    )
}

private fun TitleItem.toMap(): Map<String, Any?> = mapOf(
    "type" to type.firestoreValue,
    "tmdbId" to tmdbId,
    "titleHe" to titleHe,
    "titleEn" to titleEn,
    "originalTitle" to originalTitle,
    "year" to year,
    "yearEnd" to yearEnd,
    "posterPath" to posterPath,
    "backdropPath" to backdropPath,
    "overviewHe" to overviewHe,
    "status" to status.firestoreValue,
    "rating" to rating,
    "seasonRatings" to seasonRatings.mapKeys { it.key.toString() },
    "season" to season,
    "episode" to episode,
    "seasonCompleted" to seasonCompleted,
    "watchedWithSharon" to watchedWithSharon,
    "sharonOpinion" to sharonOpinion,
    "newSeasonAvailable" to newSeasonAvailable?.let {
        mapOf("season" to it.season, "detectedAt" to it.detectedAt, "seen" to it.seen)
    },
    "watchedMonth" to watchedMonth,
    "watchedYear" to watchedYear,
    "tmdbStatus" to tmdbStatus,
    "seriesType" to seriesType,
    "seasonsCount" to seasonsCount,
    "episodesCount" to episodesCount,
    "episodeRuntime" to episodeRuntime,
    "movieRuntime" to movieRuntime,
    "nextSeasonNumber" to nextSeasonNumber,
    "nextSeasonAirDate" to nextSeasonAirDate,
    "tarbutiUnread" to tarbutiUnread,
    "notes" to notes,
    "dropReason" to dropReason,
    "recommendedBy" to recommendedBy,
    "genres" to genres,
    "lengthCategory" to lengthCategory,
    "companyFit" to companyFit,
    "droppedAt" to droppedAt?.let { Date(it) },
    "tags" to tags,
    "providersIL" to providersIL.toMap(),
    "cast" to cast.map { it.toMap() },
    "creators" to creators.map { it.toMap() },
    "trailerKey" to trailerKey,
    "availableOnMoridim" to availableOnMoridim,
    "moridimUrl" to moridimUrl,
    "moridimCheckedAt" to moridimCheckedAt?.let { Date(it) },
    "tarbutiReason" to tarbutiReason,
    "source" to source,
    "deleted" to deleted,
    "createdAt" to Date(createdAt),
    "updatedAt" to Date(updatedAt),
)

private fun ProvidersIl.toMap(): Map<String, Any?> = mapOf(
    "flatrate" to flatrate,
    "rent" to rent,
    "buy" to buy,
    "checkedAt" to checkedAt,
)

private fun CastMember.toMap(): Map<String, Any?> = mapOf(
    "id" to id,
    "nameHe" to nameHe,
    "nameEn" to nameEn,
    "profilePath" to profilePath,
    "characterHe" to characterHe,
    "characterEn" to characterEn,
    "roleHe" to roleHe,
)

private fun DocumentSnapshot.toRecommendation(): Recommendation = Recommendation(
    id = id,
    requestId = getString("requestId") ?: "",
    tmdbId = longOrNull("tmdbId") ?: 0,
    type = TitleType.fromFirestore(getString("type")),
    titleHe = getString("titleHe") ?: "",
    titleEn = getString("titleEn") ?: "",
    posterPath = getString("posterPath"),
    reasonHe = getString("reasonHe") ?: "",
    providersIL = parseProviders(get("providersIL")),
    trailerKey = getString("trailerKey"),
    availableOnMoridim = getBoolean("availableOnMoridim"),
    moridimUrl = getString("moridimUrl"),
    status = getString("status") ?: "pending",
    source = getString("source") ?: "tarbuti",
    tmdbRating = doubleOrNull("tmdbRating"),
    year = intOrNull("year"),
    isNew = getBoolean("isNew") ?: false,
    createdAt = millisOrNull("createdAt") ?: 0,
    decidedAt = millisOrNull("decidedAt"),
)

private fun RecommendationRequest.toMap(): Map<String, Any?> = mapOf(
    "mode" to mode,
    "type" to type?.firestoreValue,
    "mood" to mood,
    "length" to length,
    "genres" to genres,
    "excludeHorror" to excludeHorror,
    "company" to company,
    "freeText" to freeText,
    "titleToCheck" to titleToCheckKey?.let {
        mapOf(
            "tmdbKey" to it,
            "titleHe" to titleToCheckHe,
            "titleEn" to titleToCheckEn,
        )
    },
    "previousRecIds" to previousRecIds,
    "feedback" to feedback,
    "status" to status,
    "origin" to origin,
    "createdAt" to Date(createdAt),
    "answeredAt" to answeredAt?.let { Date(it) },
)

private fun DocumentSnapshot.toRequest(): RecommendationRequest {
    @Suppress("UNCHECKED_CAST")
    val titleToCheck = get("titleToCheck") as? Map<String, Any?>
    return RecommendationRequest(
        id = id,
        mode = getString("mode") ?: "recommend",
        type = getString("type")?.let { TitleType.fromFirestore(it) },
        mood = getString("mood"),
        length = getString("length"),
        genres = stringList("genres"),
        excludeHorror = getBoolean("excludeHorror") ?: false,
        company = getString("company"),
        freeText = getString("freeText"),
        titleToCheckKey = titleToCheck?.get("tmdbKey") as? String,
        titleToCheckHe = titleToCheck?.get("titleHe") as? String,
        titleToCheckEn = titleToCheck?.get("titleEn") as? String,
        previousRecIds = stringList("previousRecIds"),
        feedback = stringList("feedback"),
        status = getString("status") ?: "requested",
        origin = getString("origin") ?: "app",
        createdAt = millisOrNull("createdAt") ?: 0,
        answeredAt = millisOrNull("answeredAt"),
    )
}

private fun ActorRating.toMap(): Map<String, Any?> = mapOf(
    "personId" to personId,
    "nameHe" to nameHe,
    "nameEn" to nameEn,
    "profilePath" to profilePath,
    "rating" to rating,
    "note" to note,
    "titles" to titles.map {
        mapOf(
            "tmdbKey" to it.tmdbKey,
            "titleHe" to it.titleHe,
            "characterHe" to it.characterHe,
            "characterEn" to it.characterEn,
            "roleHe" to it.roleHe,
            "rating" to it.rating,
            "note" to it.note,
            "isSupporting" to it.isSupporting,
            "updatedAt" to it.updatedAt,
        )
    },
    "updatedAt" to Date(updatedAt),
)

private fun DocumentSnapshot.toActorRating(): ActorRating {
    @Suppress("UNCHECKED_CAST")
    val titlesRaw = (get("titles") as? List<*>)?.filterIsInstance<Map<String, Any?>>() ?: emptyList()
    return ActorRating(
        personId = longOrNull("personId") ?: id.toLongOrNull() ?: 0,
        nameHe = getString("nameHe") ?: "",
        nameEn = getString("nameEn") ?: "",
        profilePath = getString("profilePath"),
        rating = doubleOrNull("rating"),
        note = getString("note") ?: "",
        titles = titlesRaw.map { m ->
            ActorTitleRating(
                tmdbKey = m["tmdbKey"] as? String ?: "",
                titleHe = m["titleHe"] as? String ?: "",
                characterHe = m["characterHe"] as? String ?: "",
                characterEn = m["characterEn"] as? String ?: "",
                roleHe = m["roleHe"] as? String ?: "",
                rating = (m["rating"] as? Number)?.toDouble(),
                note = m["note"] as? String ?: "",
                isSupporting = m["isSupporting"] as? Boolean ?: false,
                updatedAt = (m["updatedAt"] as? Number)?.toLong() ?: 0,
            )
        },
        updatedAt = millisOrNull("updatedAt") ?: 0,
    )
}

private fun TarbutiThread.toMap(): Map<String, Any?> = mapOf(
    "tmdbKey" to tmdbKey,
    "kind" to kind,
    "season" to season,
    "question" to question,
    "answerHe" to answerHe,
    "status" to status,
    "read" to read,
    "createdAt" to Date(createdAt),
    "answeredAt" to answeredAt?.let { Date(it) },
)

private fun DocumentSnapshot.toTarbutiThread(): TarbutiThread = TarbutiThread(
    id = id,
    tmdbKey = getString("tmdbKey") ?: "",
    kind = getString("kind") ?: "question",
    season = intOrNull("season"),
    question = getString("question") ?: "",
    answerHe = getString("answerHe") ?: "",
    status = getString("status") ?: "requested",
    read = getBoolean("read") ?: false,
    createdAt = millisOrNull("createdAt") ?: 0,
    answeredAt = millisOrNull("answeredAt"),
)
