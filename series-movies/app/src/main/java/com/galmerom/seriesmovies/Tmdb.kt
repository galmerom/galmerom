package com.galmerom.seriesmovies

/**
 * TMDB access (SPEC 6.3, 12.4). The TMDB key never lives in the APK: production
 * calls go to a small server-side function that holds the key. Until that
 * function exists, the production client fails with a clear Hebrew message
 * and never crashes.
 */

data class TmdbSearchResult(
    val tmdbId: Long,
    val type: TitleType,
    val titleHe: String = "",
    val titleEn: String = "",
    val originalTitle: String = "",
    val year: Int? = null,
    val posterPath: String? = null,
    val overviewHe: String = "",
    val tmdbRating: Double? = null,
    val genres: List<String> = emptyList(),
    /** Character played in this title (personCredits, 099 section 2); empty when unknown. */
    val characterHe: String = "",
    val characterEn: String = "",
) {
    val displayCharacter: String get() = characterHe.ifBlank { characterEn }
    val tmdbKey: String get() = tmdbKeyFor(type, tmdbId)
    val displayTitle: String get() = titleHe.ifBlank { titleEn.ifBlank { originalTitle } }

    fun toTitleItem(status: WatchStatus, nowMillis: Long): TitleItem = TitleItem(
        tmdbKey = tmdbKey,
        type = type,
        tmdbId = tmdbId,
        titleHe = titleHe,
        titleEn = titleEn,
        originalTitle = originalTitle,
        year = year,
        posterPath = posterPath,
        overviewHe = overviewHe,
        status = status,
        genres = genres,
        source = "app",
        createdAt = nowMillis,
        updatedAt = nowMillis,
    )
}

data class TmdbDetails(
    val tmdbId: Long,
    val type: TitleType,
    val titleHe: String = "",
    val titleEn: String = "",
    val originalTitle: String = "",
    val year: Int? = null,
    val yearEnd: Int? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val overviewHe: String = "",
    val genres: List<String> = emptyList(),
    val tmdbStatus: String? = null,
    val seriesType: String? = null,
    val seasonsCount: Int? = null,
    val episodesCount: Int? = null,
    val episodeRuntime: Int? = null,
    val movieRuntime: Int? = null,
    val tmdbRating: Double? = null,
    val creators: List<CastMember> = emptyList(),
    val nextSeasonNumber: Int? = null,
    val nextSeasonAirDate: String? = null,
)

data class TmdbSeasonDate(val season: Int, val firstAirDate: String?)

class TmdbUnavailableException(message: String) : Exception(message)

interface TmdbClient {
    /** Live search, Hebrew first; implementations may fall back to English. */
    suspend fun search(query: String, language: String = "he-IL"): List<TmdbSearchResult>
    suspend fun details(type: TitleType, tmdbId: Long): TmdbDetails
    suspend fun credits(type: TitleType, tmdbId: Long): List<CastMember>
    suspend fun watchProvidersIl(type: TitleType, tmdbId: Long): ProvidersIl
    /** YouTube trailer key, Hebrew official first, else English; null when none. */
    suspend fun trailerKey(type: TitleType, tmdbId: Long): String?
    suspend fun seasonDates(tmdbId: Long): List<TmdbSeasonDate>
    /** «עוד דברים שלו» for the actor/director screen, best rated first. */
    suspend fun personCredits(personId: Long): List<TmdbSearchResult>
}

/** Server-side parsing of voice dictation (Gemini behind a Cloud Function, no key in the APK). */
interface VoiceParseClient {
    suspend fun parse(text: String): VoiceParseResult
}

object ServerFunctionConfig {
    /**
     * Base URL of the server function that proxies TMDB / Gemini.
     * Empty until the function is deployed (out of scope for task 068);
     * integration fills this in. It is a URL, not a secret.
     */
    const val BASE_URL = "https://europe-west1-series-movies-gal.cloudfunctions.net/seriesMoviesApi"

    const val UNAVAILABLE_MESSAGE_HE =
        "החיפוש עדיין לא מחובר לשרת. אפשר להוסיף כותר ידנית, והחיפוש יעבוד כשהחיבור יופעל."
    const val OFFLINE_MESSAGE_HE = "צריך חיבור לאינטרנט כדי לחפש"
}

/** Deterministic fake for unit tests and previews. No network, no keys. */
class FakeTmdbClient(
    private val catalog: List<TmdbSearchResult> = DEFAULT_CATALOG,
    private val castByKey: Map<String, List<CastMember>> = emptyMap(),
    private val providersByKey: Map<String, ProvidersIl> = emptyMap(),
    private val trailerByKey: Map<String, String?> = emptyMap(),
    private val seasonsById: Map<Long, List<TmdbSeasonDate>> = emptyMap(),
    private val personCreditsById: Map<Long, List<TmdbSearchResult>> = emptyMap(),
) : TmdbClient {

    override suspend fun search(query: String, language: String): List<TmdbSearchResult> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        return catalog.filter {
            it.titleHe.contains(q, ignoreCase = true) ||
                it.titleEn.contains(q, ignoreCase = true) ||
                it.originalTitle.contains(q, ignoreCase = true)
        }
    }

    override suspend fun details(type: TitleType, tmdbId: Long): TmdbDetails {
        val found = catalog.firstOrNull { it.type == type && it.tmdbId == tmdbId }
            ?: throw TmdbUnavailableException(ServerFunctionConfig.UNAVAILABLE_MESSAGE_HE)
        return TmdbDetails(
            tmdbId = found.tmdbId,
            type = found.type,
            titleHe = found.titleHe,
            titleEn = found.titleEn,
            originalTitle = found.originalTitle,
            year = found.year,
            posterPath = found.posterPath,
            overviewHe = found.overviewHe,
            genres = found.genres,
            tmdbRating = found.tmdbRating,
        )
    }

    override suspend fun credits(type: TitleType, tmdbId: Long): List<CastMember> =
        castByKey[tmdbKeyFor(type, tmdbId)] ?: emptyList()

    override suspend fun watchProvidersIl(type: TitleType, tmdbId: Long): ProvidersIl =
        providersByKey[tmdbKeyFor(type, tmdbId)] ?: ProvidersIl()

    override suspend fun trailerKey(type: TitleType, tmdbId: Long): String? =
        trailerByKey[tmdbKeyFor(type, tmdbId)]

    override suspend fun seasonDates(tmdbId: Long): List<TmdbSeasonDate> =
        seasonsById[tmdbId] ?: emptyList()

    override suspend fun personCredits(personId: Long): List<TmdbSearchResult> =
        (personCreditsById[personId] ?: emptyList())
            .sortedByDescending { it.tmdbRating ?: 0.0 }

    companion object {
        val DEFAULT_CATALOG = listOf(
            TmdbSearchResult(
                tmdbId = 60735, type = TitleType.SERIES,
                titleHe = "מנהל הלילה", titleEn = "The Night Manager",
                originalTitle = "The Night Manager", year = 2016,
                overviewHe = "סוכן שחודר לרשת של סוחר נשק בינלאומי.",
                tmdbRating = 8.0, genres = listOf("מתח", "דרמה"),
            ),
            TmdbSearchResult(
                tmdbId = 1408, type = TitleType.SERIES,
                titleHe = "האוס", titleEn = "House", originalTitle = "House",
                year = 2004, tmdbRating = 8.6, genres = listOf("דרמה"),
            ),
        )
    }
}

class FakeVoiceParseClient(private val result: VoiceParseResult) : VoiceParseClient {
    override suspend fun parse(text: String): VoiceParseResult = result
}
