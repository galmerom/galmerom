package com.galmerom.karmielnow.data

import android.content.Context
import android.util.Log
import com.galmerom.karmielnow.CrashReporter
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.epochMillis
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

private const val TAG = "ArtistsRepository"

/** The artist every user starts with (item 14.2). */
const val DEFAULT_ARTIST_NAME = "שחר חסון"

data class FavoriteArtist(
    val id: String = "",
    val nameHe: String = "",
    val addedAt: Long? = null,
)

data class ArtistShow(
    val id: String = "",
    val artistId: String = "",
    val artistHe: String = "",
    val title: String = "",
    val startAt: Long = 0L,
    val venue: String = "",
    val north: Boolean = false,
    val soldOut: Boolean = false,
    val price: String = "",
    val url: String = "",
    val wazeUrl: String = "",
    val firstSeenAt: Long? = null,
    val artistOrigin: String = "",
)

/** Trimmed, whitespace-collapsed, case-insensitive comparison key for artist names. */
internal fun normalizeArtistName(name: String): String =
    name.trim().replace(Regex("\\s+"), " ").lowercase()

/** A name may be added when it is non-blank and not already a favorite. Pure, for tests. */
internal fun canAddArtist(name: String, existing: List<FavoriteArtist>): Boolean {
    val key = normalizeArtistName(name)
    return key.isNotEmpty() && existing.none { normalizeArtistName(it.nameHe) == key }
}

internal fun isFavoriteShow(show: ArtistShow, artists: List<FavoriteArtist>): Boolean =
    artists.any { artist ->
        (artist.id.isNotBlank() && artist.id == show.artistId) ||
            normalizeArtistName(artist.nameHe) == normalizeArtistName(show.artistHe)
    }

/**
 * Upcoming north shows of the user's favorite artists, soonest first, with
 * no 31-day horizon (item 14.3). Pure, for tests.
 */
internal fun filterFavoriteNorthShows(
    shows: List<ArtistShow>,
    artists: List<FavoriteArtist>,
    now: Long,
): List<ArtistShow> = shows
    .filter { it.north && it.startAt >= now && isFavoriteShow(it, artists) }
    .sortedBy { it.startAt }

/** A show counts as new when first seen after the user last saw artist shows. Pure, for tests. */
internal fun isNewArtistShow(show: ArtistShow, lastSeenAt: Long): Boolean =
    lastSeenAt > 0L && (show.firstSeenAt ?: 0L) > lastSeenAt

/** Convert a favorite-artist show to an Events feed item (item 14.4). Pure, for tests. */
internal fun artistShowToEventItem(show: ArtistShow): EventItem = EventItem(
    id = "artist-show:${show.id}",
    title = show.title.ifBlank { show.artistHe },
    startAt = show.startAt,
    venue = show.venue,
    // North shows always appear in Events (area rule is north == true), so
    // they are not hidden by the «רק כרמיאל» tier filter.
    tier = 1,
    type = "concert",
    labels = listOf("אמן מועדף"),
    price = if (show.soldOut) "אזלו הכרטיסים" else show.price.ifBlank { null },
    url = show.url,
    cast = listOf(show.artistHe).filter { it.isNotBlank() },
    firstSeenAt = show.firstSeenAt,
)

/**
 * Events plus favorite-artist shows, skipping a show that is already in the
 * events feed (same ticket url, or same title at the same time). Pure, for tests.
 */
internal fun mergeArtistShowsIntoEvents(
    events: List<EventItem>,
    shows: List<ArtistShow>,
): List<EventItem> {
    val existingUrls = events.map { it.url }.filter { it.isNotBlank() }.toSet()
    val existingKeys = events.map { normalizeArtistName(it.title) to it.startAt }.toSet()
    val extra = shows
        .filter { show ->
            (show.url.isBlank() || show.url !in existingUrls) &&
                (normalizeArtistName(show.title.ifBlank { show.artistHe }) to show.startAt) !in existingKeys
        }
        .map { artistShowToEventItem(it) }
    return events + extra
}

class ArtistsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val prefs by lazy {
        appContext.getSharedPreferences("kn_artists", Context.MODE_PRIVATE)
    }

    fun listenArtists(uid: String): Flow<List<FavoriteArtist>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        var registration: ListenerRegistration? = null
        registration = db.collection("users").document(uid).collection("kn_artists")
            .addSnapshotListener { snaps, error ->
                if (error != null) {
                    Log.w(TAG, "artists listener failed", error)
                    CrashReporter.reportNonFatal("artists_listener", error)
                    return@addSnapshotListener
                }
                val list = snaps?.documents.orEmpty().mapNotNull { doc ->
                    val name = doc.data?.get("name_he") as? String ?: return@mapNotNull null
                    if (name.isBlank()) return@mapNotNull null
                    FavoriteArtist(
                        id = doc.id,
                        nameHe = name,
                        addedAt = epochMillis(doc.data?.get("added_at")),
                    )
                }.sortedBy { it.addedAt ?: Long.MAX_VALUE }
                trySend(list)
            }
        awaitClose { registration?.remove() }
    }

    /** All upcoming north shows; favorite filtering happens on the client. */
    fun listenNorthShows(): Flow<List<ArtistShow>> = callbackFlow {
        var registration: ListenerRegistration? = null
        registration = db.collection("kn_artist_shows")
            .whereEqualTo("north", true)
            .addSnapshotListener { snaps, error ->
                if (error != null) {
                    Log.w(TAG, "artist shows listener failed", error)
                    CrashReporter.reportNonFatal("artist_shows_listener", error)
                    return@addSnapshotListener
                }
                trySend(snaps?.documents.orEmpty().mapNotNull { parseShow(it.id, it.data) })
            }
        awaitClose { registration?.remove() }
    }

    /**
     * Create «שחר חסון» once for a user who has no favorite artists yet.
     * A per-user local flag stops it coming back after the user deletes
     * every artist on purpose. The emptiness check reads from the server so
     * an empty offline cache cannot trigger a duplicate seed.
     */
    suspend fun ensureSeeded(uid: String) {
        if (uid.isBlank() || prefs.getBoolean(seededKey(uid), false)) return
        val existing = runCatching {
            db.collection("users").document(uid).collection("kn_artists")
                .get(Source.SERVER).await()
        }.getOrNull() ?: return
        if (existing.isEmpty) {
            runCatching { addArtist(uid, DEFAULT_ARTIST_NAME) }
                .onFailure {
                    Log.w(TAG, "seeding default artist failed", it)
                    CrashReporter.reportNonFatal("artists_seed", it)
                    return
                }
        }
        prefs.edit().putBoolean(seededKey(uid), true).apply()
    }

    suspend fun addArtist(uid: String, name: String) {
        db.collection("users").document(uid).collection("kn_artists").add(
            mapOf(
                "name_he" to name.trim(),
                "added_at" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    suspend fun removeArtist(uid: String, artistId: String) {
        db.collection("users").document(uid).collection("kn_artists")
            .document(artistId).delete().await()
    }

    /** When the user last saw the artist-shows list (for the «חדש» mark). */
    fun lastSeenShowsAt(uid: String): Long = prefs.getLong(lastSeenKey(uid), 0L)

    fun markShowsSeen(uid: String, at: Long = System.currentTimeMillis()) {
        if (uid.isBlank()) return
        prefs.edit().putLong(lastSeenKey(uid), at).apply()
    }

    private fun seededKey(uid: String) = "seeded_$uid"
    private fun lastSeenKey(uid: String) = "last_seen_shows_$uid"

    private fun parseShow(id: String, raw: Map<String, Any>?): ArtistShow? {
        if (raw == null) return null
        val startAt = epochMillis(raw["start_at"]) ?: return null
        return ArtistShow(
            id = id,
            artistId = raw["artist_id"] as? String ?: "",
            artistHe = raw["artist_he"] as? String ?: "",
            title = raw["title"] as? String ?: "",
            startAt = startAt,
            venue = raw["venue"] as? String ?: "",
            north = raw["north"] as? Boolean ?: false,
            soldOut = raw["sold_out"] as? Boolean ?: false,
            price = priceText(raw["price"]),
            url = raw["url"] as? String ?: "",
            wazeUrl = raw["waze_url"] as? String ?: "",
            firstSeenAt = epochMillis(raw["first_seen_at"]),
            artistOrigin = raw["artist_origin"] as? String ?: "",
        )
    }

    private fun priceText(value: Any?): String = when (value) {
        is String -> value
        is Number -> {
            val amount = value.toDouble()
            if (amount <= 0.0) "" else if (amount == amount.toLong().toDouble()) {
                "₪${amount.toLong()}"
            } else {
                "₪$amount"
            }
        }
        else -> ""
    }
}
