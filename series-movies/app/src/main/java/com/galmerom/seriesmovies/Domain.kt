package com.galmerom.seriesmovies

import java.net.URLEncoder
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure domain logic for «סדרות וסרטים» (SPEC sections 2ה, 4, 5, 6, 7.1).
 * No Android or Firebase types here, so every rule is unit-testable on the JVM.
 */

// ---------------------------------------------------------------- types

enum class TitleType(val firestoreValue: String, val hebrew: String) {
    SERIES("series", "סדרה"),
    MOVIE("movie", "סרט"),
    MOVIE_COLLECTION("movie_collection", "סדרת סרטים");

    companion object {
        fun fromFirestore(value: String?): TitleType =
            entries.firstOrNull { it.firestoreValue == value } ?: SERIES
    }
}

enum class WatchStatus(val firestoreValue: String, val hebrew: String) {
    WATCHING("watching", "צופה עכשיו"),
    WAITING_NEW_SEASON("waiting_new_season", "ממתין לעונה חדשה"),
    WATCHED("watched", "צפיתי"),
    DROPPED("dropped", "פרשתי"),
    WANT("want", "רוצה לראות"),
    NOT_FOR_ME("not_for_me", "לא בשבילי");

    companion object {
        fun fromFirestore(value: String?): WatchStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: WANT

        /** Hebrew label (as typed/spoken by the user) -> status, or null. */
        fun fromHebrew(label: String): WatchStatus? =
            entries.firstOrNull { it.hebrew == label.trim() }
    }
}

/** Statuses offered for a title type (SPEC 4.2). Movies have no "watching"/"waiting". */
fun statusesFor(type: TitleType): List<WatchStatus> = when (type) {
    TitleType.SERIES -> listOf(
        WatchStatus.WATCHING, WatchStatus.WAITING_NEW_SEASON, WatchStatus.WATCHED,
        WatchStatus.DROPPED, WatchStatus.WANT, WatchStatus.NOT_FOR_ME,
    )
    TitleType.MOVIE, TitleType.MOVIE_COLLECTION -> listOf(
        WatchStatus.WATCHED, WatchStatus.DROPPED, WatchStatus.WANT, WatchStatus.NOT_FOR_ME,
    )
}

/**
 * Which tab a title belongs to (075 part C): movie collections
 * (`movie_collection`, tagged «סדרת סרטים») live in the movies tab together
 * with plain movies, and count in the movies count.
 */
object TitleLists {
    fun belongsToTab(itemType: TitleType, tabType: TitleType): Boolean = when (tabType) {
        TitleType.MOVIE ->
            itemType == TitleType.MOVIE || itemType == TitleType.MOVIE_COLLECTION
        else -> itemType == tabType
    }

    /** Count label above a list, e.g. «97 סדרות» / «23 סרטים» (mockup 01). */
    fun countLabel(count: Int, tabType: TitleType): String = when (tabType) {
        TitleType.SERIES -> "$count סדרות"
        else -> "$count סרטים"
    }
}

enum class SortMode(
    val firestoreValue: String,
    val hebrew: String,
    /** Short label for the one-line sort dropdown (mockup 01, task 075). */
    val shortHebrew: String,
) {
    /** Final decision 25.12.2026: later of watch date and updatedAt, newest first. */
    RECENT("recent", "נצפה או עודכן לאחרונה", "הכי חדש למעלה"),
    RATING("rating", "לפי ציון", "לפי ציון"),
    ALPHABETICAL("alphabetical", "א־ב", "א־ב");

    companion object {
        fun fromFirestore(value: String?): SortMode =
            entries.firstOrNull { it.firestoreValue == value } ?: RECENT
    }
}

// ---------------------------------------------------------------- appearance

/** Five light themes (SPEC 3 / 12.2). Colors are ARGB longs to stay Android-free. */
enum class AppThemeId(
    val firestoreValue: String,
    val hebrew: String,
    val accentArgb: Long,
    val backgroundArgb: Long,
    val surfaceTintArgb: Long,
) {
    BLUE("blue", "כחול", 0xFF1565C0, 0xFFF2F6FC, 0xFFE3EDF9),
    OCEAN("ocean", "אוקיינוס", 0xFF00838F, 0xFFEFF8F8, 0xFFD9EFEF),
    SAGE("sage", "מרווה", 0xFF558B2F, 0xFFF4F8EF, 0xFFE4EEDB),
    LILAC("lilac", "לילך", 0xFF7B1FA2, 0xFFF8F2FC, 0xFFEDDFF5),
    WARM("warm", "חמים", 0xFFD84315, 0xFFFCF4EE, 0xFFF7E3D6);

    companion object {
        val DEFAULT = BLUE
        fun fromStored(value: String?): AppThemeId =
            entries.firstOrNull { it.firestoreValue == value } ?: DEFAULT
    }
}

/**
 * Font size (SPEC 3 / 12.2): בינוני / גדול (default) / גדול מאוד / ענק.
 * The scale can only enlarge: the smallest level is exactly the regular size (1.0),
 * and any stored value below that is clamped back up.
 */
enum class FontSizeLevel(val firestoreValue: String, val hebrew: String, val scale: Float) {
    NORMAL("normal", "בינוני", 1.0f),
    LARGE("large", "גדול", 1.15f),
    VERY_LARGE("very_large", "גדול מאוד", 1.32f),
    HUGE("huge", "ענק", 1.52f);

    companion object {
        val DEFAULT = LARGE
        fun fromStored(value: String?): FontSizeLevel =
            entries.firstOrNull { it.firestoreValue == value } ?: DEFAULT

        /** A raw stored scale can never shrink text below the regular size. */
        fun clampScale(raw: Float): Float = if (raw.isNaN() || raw < 1.0f) 1.0f else raw
    }
}

// ---------------------------------------------------------------- ratings

object Ratings {
    const val MIN = 1.0
    const val MAX = 10.0
    const val STEP = 0.5

    /** All selectable values: 1, 1.5, ... 10 (SPEC 2ד decision 2). */
    val VALUES: List<Double> = (2..20).map { it / 2.0 }

    fun isValid(rating: Double?): Boolean =
        rating != null && rating in MIN..MAX && (rating * 2) == (rating * 2).roundToInt().toDouble()

    /** Snap any input to the nearest half point inside 1..10; null stays null. */
    fun snap(rating: Double?): Double? {
        if (rating == null || rating.isNaN()) return null
        val snapped = (rating * 2).roundToInt() / 2.0
        return snapped.coerceIn(MIN, MAX)
    }

    fun format(rating: Double?): String = when {
        rating == null -> "—"
        rating == rating.roundToInt().toDouble() -> rating.roundToInt().toString()
        else -> rating.toString()
    }

    /** Season ratings are optional per season; invalid entries are dropped, never invented. */
    fun cleanSeasonRatings(raw: Map<Int, Double?>): Map<Int, Double> =
        raw.entries.mapNotNull { (season, rating) ->
            val snapped = snap(rating)
            if (season > 0 && snapped != null) season to snapped else null
        }.toMap().toSortedMap()

    /**
     * One stepper move of the compact rating control (075): from no rating,
     * +0.5 starts at the middle (5) and -0.5 stays unrated; moves clamp to
     * 1..10 and always land on a half point.
     */
    fun step(current: Double?, delta: Double): Double? = when {
        current == null && delta > 0 -> 5.0
        current == null -> null
        else -> snap((current + delta).coerceIn(MIN, MAX))
    }

    fun seasonAverage(seasonRatings: Map<Int, Double>): Double? =
        if (seasonRatings.isEmpty()) null else seasonRatings.values.average()
}

// ---------------------------------------------------------------- data model (SPEC 7.1)

data class CastMember(
    val id: Long = 0,
    val nameHe: String = "",
    val nameEn: String = "",
    val profilePath: String? = null,
    val characterHe: String = "",
    val characterEn: String = "",
    val roleHe: String = "",
) {
    val displayName: String get() = nameHe.ifBlank { nameEn }
}

data class ProvidersIl(
    val flatrate: List<String> = emptyList(),
    val rent: List<String> = emptyList(),
    val buy: List<String> = emptyList(),
    val checkedAt: Long? = null,
) {
    val allNames: List<String> get() = (flatrate + rent + buy).distinct()
    val isEmpty: Boolean get() = allNames.isEmpty()
}

data class NewSeasonInfo(val season: Int = 0, val detectedAt: Long = 0, val seen: Boolean = false)

data class TitleItem(
    /** Firestore document id: "tv_12345" / "movie_678" (SPEC 7.1). */
    val tmdbKey: String,
    val type: TitleType = TitleType.SERIES,
    val tmdbId: Long = 0,
    val titleHe: String = "",
    val titleEn: String = "",
    val originalTitle: String = "",
    val year: Int? = null,
    val yearEnd: Int? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val overviewHe: String = "",
    val status: WatchStatus = WatchStatus.WANT,
    val rating: Double? = null,
    val seasonRatings: Map<Int, Double> = emptyMap(),
    val season: Int? = null,
    val episode: Int? = null,
    val seasonCompleted: Boolean = false,
    val watchedWithSharon: Boolean = false,
    val sharonOpinion: String? = null,
    val newSeasonAvailable: NewSeasonInfo? = null,
    val watchedMonth: Int? = null,
    val watchedYear: Int? = null,
    val tmdbStatus: String? = null,
    val seriesType: String? = null,
    val seasonsCount: Int? = null,
    val episodesCount: Int? = null,
    val episodeRuntime: Int? = null,
    val movieRuntime: Int? = null,
    val nextSeasonNumber: Int? = null,
    val nextSeasonAirDate: String? = null,
    val tarbutiUnread: Boolean = false,
    val notes: String = "",
    val dropReason: String? = null,
    val recommendedBy: String? = null,
    val genres: List<String> = emptyList(),
    val lengthCategory: String? = null,
    val companyFit: String? = null,
    val droppedAt: Long? = null,
    val tags: List<String> = emptyList(),
    val providersIL: ProvidersIl = ProvidersIl(),
    val cast: List<CastMember> = emptyList(),
    val creators: List<CastMember> = emptyList(),
    val trailerKey: String? = null,
    val availableOnMoridim: Boolean? = null,
    val moridimUrl: String? = null,
    val moridimCheckedAt: Long? = null,
    val tarbutiReason: String? = null,
    val source: String = "app",
    val deleted: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    val displayTitle: String get() = titleHe.ifBlank { titleEn.ifBlank { originalTitle } }
    val searchName: String get() = originalTitle.ifBlank { titleEn.ifBlank { titleHe } }
    val hasNewSeasonTag: Boolean
        get() = newSeasonAvailable?.seen == false && status != WatchStatus.DROPPED
}

fun tmdbKeyFor(type: TitleType, tmdbId: Long): String =
    (if (type == TitleType.MOVIE) "movie_" else "tv_") + tmdbId

data class Recommendation(
    val id: String = "",
    val requestId: String = "",
    val tmdbId: Long = 0,
    val type: TitleType = TitleType.SERIES,
    val titleHe: String = "",
    val titleEn: String = "",
    val posterPath: String? = null,
    val reasonHe: String = "",
    val providersIL: ProvidersIl = ProvidersIl(),
    val trailerKey: String? = null,
    val availableOnMoridim: Boolean? = null,
    val moridimUrl: String? = null,
    val status: String = "pending",
    val source: String = "tarbuti",
    val tmdbRating: Double? = null,
    val year: Int? = null,
    val isNew: Boolean = false,
    val createdAt: Long = 0,
    val decidedAt: Long? = null,
) {
    val displayTitle: String get() = titleHe.ifBlank { titleEn }
    val tmdbKey: String get() = tmdbKeyFor(type, tmdbId)
}

data class RecommendationRequest(
    val id: String = "",
    val mode: String = "recommend", // recommend | check_title
    val type: TitleType? = null,
    val mood: String? = null,
    val length: String? = null,
    val genres: List<String> = emptyList(),
    val excludeHorror: Boolean = false,
    val company: String? = null, // alone | with_sharon
    val freeText: String? = null,
    val titleToCheckKey: String? = null,
    val titleToCheckHe: String? = null,
    val titleToCheckEn: String? = null,
    val previousRecIds: List<String> = emptyList(),
    val feedback: List<String> = emptyList(),
    val status: String = "requested",
    val origin: String = "app",
    val createdAt: Long = 0,
    val answeredAt: Long? = null,
)

data class ActorTitleRating(
    val tmdbKey: String = "",
    val titleHe: String = "",
    val characterHe: String = "",
    val characterEn: String = "",
    val roleHe: String = "",
    val rating: Double? = null,
    val note: String = "",
    val isSupporting: Boolean = false,
    val updatedAt: Long = 0,
)

data class ActorRating(
    val personId: Long = 0,
    val nameHe: String = "",
    val nameEn: String = "",
    val profilePath: String? = null,
    val rating: Double? = null,
    val titles: List<ActorTitleRating> = emptyList(),
    val updatedAt: Long = 0,
) {
    val displayName: String get() = nameHe.ifBlank { nameEn }
}

data class TarbutiThread(
    val id: String = "",
    val tmdbKey: String = "",
    val kind: String = "question", // recap | second_chance | question
    val season: Int? = null,
    val question: String = "",
    val answerHe: String = "",
    val status: String = "requested", // requested | answered
    val read: Boolean = false,
    val createdAt: Long = 0,
    val answeredAt: Long? = null,
)

data class SyncEvent(
    val entity: String,
    val entityId: String,
    val op: String, // upsert | delete | decision
    val changedFields: List<String> = emptyList(),
    val origin: String = "app",
    val payload: Map<String, Any?> = emptyMap(),
    val createdAt: Long = 0,
)

// ---------------------------------------------------------------- delete (decision 1)

object DeleteFlow {
    /** Confirmation dialog text (SPEC 2ה decision 1). */
    fun confirmationText(title: String): String = "למחוק את $title מהרשימה?"

    /**
     * Soft delete: the item stays in Firestore with deleted=true and a sync_events
     * event (op=delete, origin=app) so the deletion also reaches Tarbuti.
     */
    fun softDelete(item: TitleItem, nowMillis: Long): Pair<TitleItem, SyncEvent> {
        val deleted = item.copy(deleted = true, updatedAt = nowMillis)
        val event = SyncEvent(
            entity = "item",
            entityId = item.tmdbKey,
            op = "delete",
            changedFields = listOf("deleted"),
            origin = "app",
            payload = mapOf(
                "tmdbKey" to item.tmdbKey,
                "titleHe" to item.titleHe,
                "titleEn" to item.titleEn,
                "deleted" to true,
            ),
            createdAt = nowMillis,
        )
        return deleted to event
    }

    /**
     * After deleting the item at [deletedIndex] from a list of [sizeBefore] items,
     * the list should settle on the next item (same index), or the previous one
     * when the last item was deleted, without jumping (QA-30). -1 when empty.
     */
    fun indexAfterDelete(deletedIndex: Int, sizeBefore: Int): Int {
        val sizeAfter = sizeBefore - 1
        if (sizeAfter <= 0) return -1
        return deletedIndex.coerceIn(0, sizeAfter - 1)
    }
}

// ---------------------------------------------------------------- sorting (decision 2)

object TitleSorting {
    /** Start-of-month epoch millis for a watch month/year, or null when unset/invalid. */
    fun watchedAtMillis(watchedMonth: Int?, watchedYear: Int?): Long? {
        if (watchedMonth == null || watchedYear == null) return null
        if (watchedMonth !in 1..12 || watchedYear !in 1900..2200) return null
        return YearMonth.of(watchedYear, watchedMonth).atDay(1).toEpochDay() * 86_400_000L
    }

    /**
     * Default sort key: the later of the watch date (watchedMonth/watchedYear)
     * and updatedAt. With no watch date, updatedAt decides (SPEC 2ה decision 2).
     */
    fun defaultSortKey(item: TitleItem): Long =
        max(watchedAtMillis(item.watchedMonth, item.watchedYear) ?: Long.MIN_VALUE, item.updatedAt)

    fun sort(items: List<TitleItem>, mode: SortMode): List<TitleItem> = when (mode) {
        SortMode.RECENT -> items.sortedWith(
            compareByDescending<TitleItem> { defaultSortKey(it) }
                .thenByDescending { it.updatedAt }
                .thenBy { it.displayTitle },
        )
        SortMode.RATING -> items.sortedWith(
            compareByDescending<TitleItem> { it.rating ?: -1.0 }
                .thenByDescending { defaultSortKey(it) }
                .thenBy { it.displayTitle },
        )
        SortMode.ALPHABETICAL -> items.sortedWith(
            compareBy<TitleItem> { it.displayTitle.lowercase() }.thenBy { it.titleEn.lowercase() },
        )
    }
}

// ---------------------------------------------------------------- want-to-watch (decision 3)

object WantFlow {
    data class MarkWatchedResult(val item: TitleItem, val openQuickRating: Boolean)

    /**
     * Marking «צפיתי» from «רוצה לראות» immediately opens the quick rating sheet.
     * Closing it without a rating leaves the item watched (SPEC 2ה decision 3).
     */
    fun markWatched(item: TitleItem, now: LocalDate, nowMillis: Long): MarkWatchedResult {
        val watched = item.copy(
            status = WatchStatus.WATCHED,
            watchedMonth = item.watchedMonth ?: now.monthValue,
            watchedYear = item.watchedYear ?: now.year,
            updatedAt = nowMillis,
        )
        return MarkWatchedResult(watched, openQuickRating = true)
    }

    /** Apply the quick sheet; a null rating (closed without rating) keeps «צפיתי» as-is. */
    fun applyQuickRating(item: TitleItem, rating: Double?, note: String, nowMillis: Long): TitleItem {
        val snapped = Ratings.snap(rating)
        return item.copy(
            status = WatchStatus.WATCHED,
            rating = snapped ?: item.rating,
            notes = if (note.isBlank()) item.notes else note.trim(),
            updatedAt = nowMillis,
        )
    }

    /** «התחלתי לצפות» for a series from the want list. */
    fun markStarted(item: TitleItem, nowMillis: Long): TitleItem =
        item.copy(status = WatchStatus.WATCHING, updatedAt = nowMillis)
}

// ---------------------------------------------------------------- recommendations

object RecommendationOrdering {
    /** «חדש» recommendations first, then newest first (QA-27 / QA-29). */
    fun sort(recommendations: List<Recommendation>): List<Recommendation> =
        recommendations.sortedWith(
            compareByDescending<Recommendation> { it.isNew }
                .thenByDescending { it.createdAt }
                .thenBy { it.displayTitle },
        )

    fun firstNewIndex(recommendations: List<Recommendation>): Int =
        sort(recommendations).indexOfFirst { it.isNew }
}

// ---------------------------------------------------------------- TMDB status tags / duration (6.12)

object TmdbTags {
    fun statusTag(item: TitleItem): String? = when {
        item.seriesType.equals("Miniseries", ignoreCase = true) -> "מיני־סדרה"
        item.tmdbStatus.equals("Ended", ignoreCase = true) -> "הסתיימה"
        item.tmdbStatus.equals("Returning Series", ignoreCase = true) -> "רצה"
        item.tmdbStatus.equals("Canceled", ignoreCase = true) -> "בוטלה בלי סוף"
        item.type == TitleType.MOVIE_COLLECTION -> "סדרת סרטים"
        else -> null
    }

    fun durationText(item: TitleItem): String? {
        if (item.type == TitleType.SERIES) {
            val parts = mutableListOf<String>()
            item.seasonsCount?.let { parts += if (it == 1) "עונה אחת" else "$it עונות" }
            item.episodesCount?.let { parts += "$it פרקים" }
            item.episodeRuntime?.let { parts += "~$it דק׳ לפרק" }
            return parts.joinToString(" · ").ifBlank { null }
        }
        val minutes = item.movieRuntime ?: return null
        return movieDurationText(minutes)
    }

    fun movieDurationText(minutes: Int): String {
        if (minutes <= 0) return ""
        val hours = minutes / 60
        val rest = minutes % 60
        val hourText = when (hours) {
            0 -> ""
            1 -> "שעה"
            2 -> "שעתיים"
            else -> "$hours שעות"
        }
        val minuteText = if (rest == 0) "" else "$rest דק׳"
        return listOf(hourText, minuteText).filter { it.isNotBlank() }.joinToString(" ו־")
            .ifBlank { "$minutes דק׳" }
    }
}

// ---------------------------------------------------------------- Moridim / YouTube / WhatsApp

object ExternalLinks {
    /** SPEC 6.4: search URL on moridimtv.com, original (English) name first. */
    fun moridimSearchUrl(item: TitleItem): String = moridimSearchUrl(item.searchName, item.type)

    fun moridimSearchUrl(searchName: String, type: TitleType): String {
        val table = if (type == TitleType.MOVIE) "movies" else "series"
        val query = URLEncoder.encode(searchName.trim(), "UTF-8")
        return "https://moridimtv.com/search?q=$query&table=$table"
    }

    fun youtubeTrailerUrl(item: TitleItem): String =
        if (!item.trailerKey.isNullOrBlank()) {
            "https://www.youtube.com/watch?v=" + item.trailerKey
        } else {
            youtubeSearchUrl(item)
        }

    fun youtubeSearchUrl(item: TitleItem): String =
        "https://www.youtube.com/results?search_query=" +
            URLEncoder.encode(item.searchName + " טריילר", "UTF-8")

    fun hasTrailer(item: TitleItem): Boolean = !item.trailerKey.isNullOrBlank()
}

object WhatsappShare {
    /** Formatted recommendation text (SPEC 6.9). Optional lines appear only when known. */
    fun text(item: TitleItem, personalLine: String = ""): String {
        val lines = mutableListOf<String>()
        val english = item.titleEn.ifBlank { item.originalTitle }
        val heading = buildString {
            append("🎬 *").append(item.displayTitle).append("*")
            if (english.isNotBlank() && english != item.displayTitle) append(" (").append(english).append(")")
        }
        lines += heading
        val meta = mutableListOf<String>()
        if (item.genres.isNotEmpty()) meta += item.genres.joinToString(", ")
        item.year?.let { y ->
            meta += if (item.yearEnd != null && item.yearEnd != y) "$y–${item.yearEnd}" else y.toString()
        }
        if (meta.isNotEmpty()) lines += meta.joinToString(" · ")
        lines += ""
        item.rating?.let { lines += "⭐ הציון שלי: " + Ratings.format(it) + "/10" }
        val quote = personalLine.ifBlank { item.notes }.trim()
        if (quote.isNotBlank()) lines += "💬 «" + quote + "»"
        if (item.overviewHe.isNotBlank()) lines += "📝 " + item.overviewHe.trim()
        lines += ""
        if (!item.providersIL.isEmpty) {
            lines += "📺 איפה לצפות בישראל: " + item.providersIL.allNames.joinToString(", ")
        }
        if (item.availableOnMoridim == true) lines += "⬇️ זמין גם באתר מורידים"
        lines += "— נשלח מהאפליקציה «סדרות וסרטים»"
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    fun topText(items: List<TitleItem>): String {
        val lines = mutableListOf("🏆 *הטופ שלי — סדרות וסרטים*", "")
        items.forEachIndexed { index, item ->
            val english = item.titleEn.ifBlank { item.originalTitle }
            val name = if (english.isNotBlank() && english != item.displayTitle) {
                item.displayTitle + " (" + english + ")"
            } else {
                item.displayTitle
            }
            lines += (index + 1).toString() + ". " + name + " — ⭐ " + Ratings.format(item.rating) + "/10"
        }
        lines += ""
        lines += "— נשלח מהאפליקציה «סדרות וסרטים»"
        return lines.joinToString("\n")
    }
}

// ---------------------------------------------------------------- filters (5.3)

data class WantFilters(
    val genre: String? = null,
    val excludeHorror: Boolean = false,
    val lengthCategory: String? = null,
    val companyFit: String? = null,
) {
    val activeCount: Int
        get() = listOf(genre != null, excludeHorror, lengthCategory != null, companyFit != null)
            .count { it }

    fun matches(item: TitleItem): Boolean {
        if (genre != null && item.genres.none { it.contains(genre, ignoreCase = true) }) return false
        if (excludeHorror && item.genres.any { it.contains("אימה") || it.equals("Horror", true) }) return false
        if (lengthCategory != null && item.lengthCategory != lengthCategory) return false
        if (companyFit != null && item.companyFit != null && item.companyFit != "both" &&
            item.companyFit != companyFit
        ) return false
        return true
    }
}

object LengthCategories {
    const val SHORT_MOVIE = "short_movie"
    const val MINISERIES = "miniseries"
    const val LONG_SERIES = "long_series"
    val OPTIONS = listOf(
        SHORT_MOVIE to "סרט קצר",
        MINISERIES to "מיני־סדרה",
        LONG_SERIES to "סדרה ארוכה",
    )

    fun derive(item: TitleItem): String? = when {
        item.seriesType.equals("Miniseries", true) -> MINISERIES
        item.type == TitleType.MOVIE && (item.movieRuntime ?: 999) <= 100 -> SHORT_MOVIE
        item.type == TitleType.SERIES && (item.seasonsCount ?: 0) >= 3 -> LONG_SERIES
        item.type == TitleType.SERIES && item.seasonsCount == 1 -> MINISERIES
        else -> null
    }
}

// ---------------------------------------------------------------- statistics (6.13) / returning (6.14)

object Statistics {
    fun top(items: List<TitleItem>, count: Int): List<TitleItem> =
        items.filter { !it.deleted && it.rating != null }
            .sortedWith(
                compareByDescending<TitleItem> { it.rating }
                    .thenByDescending { TitleSorting.defaultSortKey(it) },
            )
            .take(count.coerceAtLeast(0))

    fun watchedInYear(items: List<TitleItem>, year: Int): Pair<Int, Int> {
        val inYear = items.filter { !it.deleted && it.watchedYear == year }
        val series = inYear.count { it.type == TitleType.SERIES }
        val movies = inYear.count { it.type != TitleType.SERIES }
        return series to movies
    }

    data class RecommenderStats(val name: String, val count: Int, val averageRating: Double?)

    /** «אמינות ממליצים»: per recommender, how many titles and Gal's average rating. */
    fun recommenderReliability(items: List<TitleItem>): List<RecommenderStats> =
        items.filter { !it.deleted && !it.recommendedBy.isNullOrBlank() }
            .groupBy { it.recommendedBy!!.trim() }
            .map { (name, titles) ->
                val rated = titles.mapNotNull { it.rating }
                RecommenderStats(
                    name = name,
                    count = titles.size,
                    averageRating = if (rated.isEmpty()) null else rated.average(),
                )
            }
            .sortedWith(compareByDescending<RecommenderStats> { it.count }.thenBy { it.name })

    fun dropped(items: List<TitleItem>): List<TitleItem> =
        items.filter { !it.deleted && it.status == WatchStatus.DROPPED }
            .sortedByDescending { it.droppedAt ?: it.updatedAt }
}

object ReturningSoon {
    /** Series still running with a planned next-season date, soonest first (SPEC 6.14). */
    fun list(items: List<TitleItem>, todayIso: String): List<TitleItem> =
        items.filter {
            !it.deleted && it.type == TitleType.SERIES &&
                it.status != WatchStatus.DROPPED && it.status != WatchStatus.NOT_FOR_ME &&
                !it.nextSeasonAirDate.isNullOrBlank() && it.nextSeasonAirDate >= todayIso
        }.sortedBy { it.nextSeasonAirDate }

    fun monthYearHe(isoDate: String): String {
        val parts = isoDate.split("-")
        if (parts.size < 2) return isoDate
        val month = parts[1].toIntOrNull() ?: return isoDate
        val names = listOf(
            "ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני",
            "יולי", "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר",
        )
        return (names.getOrNull(month - 1) ?: "") + " " + parts[0]
    }
}

// ---------------------------------------------------------------- actors (6.10)

object ActorLogic {
    /** «איפה ראיתי אותו?!»: a previous rating of this person in another title. */
    fun previousRating(
        personId: Long,
        currentTmdbKey: String,
        actorRatings: List<ActorRating>,
    ): ActorTitleRating? =
        actorRatings.firstOrNull { it.personId == personId }
            ?.titles
            ?.filter { it.tmdbKey != currentTmdbKey && it.rating != null }
            ?.maxByOrNull { it.updatedAt }

    fun badgeText(previous: ActorTitleRating): String =
        "דירגת " + Ratings.format(previous.rating) +
            if (previous.titleHe.isNotBlank()) " · " + previous.titleHe else ""

    /** «השחקנים שלי»: every rated actor, highest rating first. */
    fun myActors(actorRatings: List<ActorRating>): List<ActorRating> =
        actorRatings.filter { it.rating != null || it.titles.any { t -> t.rating != null } }
            .sortedWith(
                compareByDescending<ActorRating> { it.rating ?: it.titles.mapNotNull { t -> t.rating }.maxOrNull() ?: -1.0 }
                    .thenBy { it.displayName },
            )

    fun titlesOfPerson(personId: Long, items: List<TitleItem>): List<TitleItem> =
        items.filter { item ->
            !item.deleted &&
                (item.cast.any { it.id == personId } || item.creators.any { it.id == personId })
        }

    /** Find a supporting character by character name inside one title's full cast. */
    fun findByCharacter(cast: List<CastMember>, query: String): List<CastMember> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        return cast.filter {
            it.characterHe.contains(q, ignoreCase = true) ||
                it.characterEn.contains(q, ignoreCase = true) ||
                it.displayName.contains(q, ignoreCase = true)
        }
    }
}

// ---------------------------------------------------------------- voice dictation parsing (6.3)

data class VoiceParseResult(
    val titleQuery: String = "",
    val status: WatchStatus? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val rating: Double? = null,
    val recommendedBy: String? = null,
    val dropReason: String? = null,
    val note: String = "",
    val needsServerParse: Boolean = false,
)

/**
 * Local rule-based parsing of Hebrew dictation. Every literal brace/bracket in a
 * Regex is escaped for Android ICU (SPEC 12.4). When the title is missing or
 * ambiguous, [VoiceParseResult.needsServerParse] asks the server function
 * (Gemini) — no key ever lives in the APK.
 */
object VoiceParser {
    private val ratingRegex = Regex("ציון\\s*(\\d+(?:\\.\\d+)?)")
    private val seasonRegex = Regex("עונה\\s*(\\d+)")
    private val episodeRegex = Regex("פרק\\s*(\\d+)")
    private val recommendedRegex = Regex("המליץ לי\\s+([^,\\.]+)")
    private val dropRegex = Regex("כי\\s+([^,\\.]+)")
    private val bracketRegex = Regex("[\\[\\]\\{\\}]")

    fun parse(raw: String): VoiceParseResult {
        val text = bracketRegex.replace(raw, " ").trim()
        if (text.isBlank()) return VoiceParseResult(needsServerParse = true)

        val status = when {
            text.contains("רוצה לראות") -> WatchStatus.WANT
            text.contains("פרשתי") -> WatchStatus.DROPPED
            text.contains("סיימתי") || text.contains("ראיתי") || text.contains("צפיתי") ->
                WatchStatus.WATCHED
            text.contains("התחלתי") || text.contains("צופה") -> WatchStatus.WATCHING
            text.contains("ממתין לעונה") -> WatchStatus.WAITING_NEW_SEASON
            text.contains("לא בשבילי") -> WatchStatus.NOT_FOR_ME
            else -> null
        }
        val rating = ratingRegex.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
        val season = seasonRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()
        val episode = episodeRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()
        val recommendedBy = recommendedRegex.find(text)?.groupValues?.get(1)?.trim()
        val dropReason = if (text.contains("פרשתי")) {
            dropRegex.find(text)?.groupValues?.get(1)?.trim()
        } else {
            null
        }

        // A trailing comma segment with no structured words is the single note,
        // e.g. "סיימתי עונה 2 של מנהל הלילה, ציון 9.5, שחקנים מעולים".
        var note = ""
        var working = text
        val segments = text.split(",").map { it.trim() }.filter { it.isNotBlank() }
        if (segments.size >= 2) {
            val last = segments.last()
            val structuredWords = listOf(
                "ציון", "עונה", "פרק", "המליץ לי", "פרשתי", "רוצה לראות",
                "סיימתי", "ראיתי", "צפיתי", "התחלתי",
            )
            if (structuredWords.none { last.contains(it) }) {
                note = last
                working = segments.dropLast(1).joinToString(", ")
            }
        }

        // The title is what remains after removing the structured phrases.
        var rest = working
        listOf(
            "רוצה לראות", "פרשתי", "סיימתי", "ראיתי", "צפיתי", "התחלתי לצפות", "התחלתי",
            "ממתין לעונה חדשה", "לא בשבילי", "את הסדרה", "את הסרט", "הסדרה", "הסרט",
        ).forEach { rest = rest.replace(it, " ") }
        rest = ratingRegex.replace(rest, " ")
        rest = seasonRegex.replace(rest, " ")
        rest = episodeRegex.replace(rest, " ")
        rest = recommendedRegex.replace(rest, " ")
        rest = dropRegex.replace(rest, " ")
        rest = rest.replace("של ", " ").replace(",", " ").replace(Regex("\\s+"), " ").trim()

        // A trailing free phrase after the title becomes the single note field.
        val title = rest
        return VoiceParseResult(
            titleQuery = title,
            status = status,
            season = season,
            episode = episode,
            rating = Ratings.snap(rating),
            recommendedBy = recommendedBy,
            dropReason = dropReason,
            note = note,
            needsServerParse = title.isBlank(),
        )
    }
}

// ---------------------------------------------------------------- Tarbuti reason formatting (5.4 option C)

sealed interface ReasonBlock {
    data class Heading(val text: String) : ReasonBlock
    data class Bullet(val boldLead: String?, val text: String) : ReasonBlock
    data class Paragraph(val text: String) : ReasonBlock
}

/** Parse the simple Markdown of reasonHe: bold headings, bullets with a bold lead. */
object ReasonFormatter {
    private val boldRegex = Regex("\\*\\*([^*]+)\\*\\*")

    fun parse(reasonHe: String): List<ReasonBlock> {
        val blocks = mutableListOf<ReasonBlock>()
        for (rawLine in reasonHe.lines()) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            val isBullet = line.startsWith("•") || line.startsWith("- ") || line.startsWith("* ")
            val content = when {
                line.startsWith("•") -> line.removePrefix("•").trim()
                line.startsWith("- ") -> line.removePrefix("- ").trim()
                line.startsWith("* ") -> line.removePrefix("* ").trim()
                line.startsWith("#") -> line.trimStart('#').trim()
                else -> line
            }
            val bold = boldRegex.find(content)
            when {
                line.startsWith("#") ->
                    blocks += ReasonBlock.Heading(stripBold(content))
                isBullet -> {
                    val lead = bold?.takeIf { it.range.first == 0 }?.groupValues?.get(1)
                    val rest = if (lead != null) {
                        content.removePrefix("**" + lead + "**").trim()
                            .removePrefix("–").removePrefix("-").removePrefix(":").trim()
                    } else {
                        stripBold(content)
                    }
                    blocks += ReasonBlock.Bullet(lead, rest)
                }
                bold != null && bold.range.first == 0 && stripBold(content).length <= bold.groupValues[1].length + 2 ->
                    blocks += ReasonBlock.Heading(bold.groupValues[1].trim())
                else -> blocks += ReasonBlock.Paragraph(stripBold(content))
            }
        }
        return blocks
    }

    fun stripBold(text: String): String = boldRegex.replace(text, "$1")
}

// ---------------------------------------------------------------- export / misc

object Exporter {
    fun csv(items: List<TitleItem>): String {
        fun esc(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
        val header = "שם,שם באנגלית,סוג,שנה,סטטוס,ציון,עונה,פרק,חודש צפייה,שנת צפייה,מי המליץ לי,הערות"
        val rows = items.filter { !it.deleted }.map { item ->
            listOf(
                item.displayTitle, item.titleEn, item.type.hebrew,
                item.year?.toString() ?: "", item.status.hebrew,
                item.rating?.let { Ratings.format(it) } ?: "",
                item.season?.toString() ?: "", item.episode?.toString() ?: "",
                item.watchedMonth?.toString() ?: "", item.watchedYear?.toString() ?: "",
                item.recommendedBy ?: "", item.notes,
            ).joinToString(",") { esc(it) }
        }
        return (listOf(header) + rows).joinToString("\n")
    }
}

object HebrewDates {
    val MONTHS = listOf(
        "ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני",
        "יולי", "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר",
    )

    fun monthYear(month: Int?, year: Int?): String? {
        if (month == null || year == null || month !in 1..12) return null
        return MONTHS[month - 1] + " " + year
    }
}
