package com.galmerom.seriesmovies

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Production clients. They call the server function (which holds the TMDB and
 * Gemini keys) — never TMDB or Gemini directly, and no key is in the APK
 * (SPEC 12.4). The server function itself is out of scope for task 068; while
 * [ServerFunctionConfig.BASE_URL] is empty every call fails fast with a clear
 * Hebrew message instead of crashing.
 *
 * Expected server contract (POST JSON to BASE_URL):
 *   {"action":"search","query":"...","language":"he-IL"}      -> {"results":[...]}
 *   {"action":"details","type":"series","tmdbId":123}         -> details object
 *   {"action":"credits",...}                                  -> {"cast":[...]}
 *   {"action":"watchProvidersIl",...}                         -> {"flatrate":[],"rent":[],"buy":[]}
 *   {"action":"videos",...}                                   -> {"results":[...]} (TMDB videos shape)
 *   {"action":"seasonDates","tmdbId":123}                     -> {"seasons":[{"season":1,"firstAirDate":"..."}]}
 *   {"action":"personCredits","personId":123}                 -> {"results":[...]}
 *   {"action":"parseVoice","text":"..."}                      -> structured voice fields
 * Result/detail objects may use either this app's field names (titleHe, ...)
 * or raw TMDB field names (name/title, first_air_date, ...); both are read.
 */
class ServerTmdbClient(
    private val baseUrl: String = ServerFunctionConfig.BASE_URL,
) : TmdbClient {

    override suspend fun search(query: String, language: String): List<TmdbSearchResult> {
        requireServerConfigured(baseUrl)
        val json = post(
            JSONObject()
                .put("action", "search")
                .put("query", query)
                .put("language", language),
        )
        return parseResults(json.optJSONArray("results"))
    }

    override suspend fun details(type: TitleType, tmdbId: Long): TmdbDetails {
        requireServerConfigured(baseUrl)
        val json = post(baseRequest("details", type, tmdbId))
        return parseDetails(json, type, tmdbId)
    }

    override suspend fun credits(type: TitleType, tmdbId: Long): List<CastMember> {
        requireServerConfigured(baseUrl)
        val json = post(baseRequest("credits", type, tmdbId))
        val cast = json.optJSONArray("cast") ?: JSONArray()
        return (0 until cast.length()).mapNotNull { i ->
            val o = cast.optJSONObject(i) ?: return@mapNotNull null
            val roles = o.optJSONArray("roles")?.optJSONObject(0)
            // Server sends the character in `character` / roles[0].character;
            // Latin goes to characterEn, Hebrew to characterHe (079 section 7).
            val (characterHe, characterEn) = ActorLogic.characterFields(
                characterHe = o.optString("characterHe"),
                characterEn = o.optString("characterEn"),
                character = o.optString("character"),
                roleCharacter = roles?.optString("character") ?: "",
            )
            CastMember(
                id = o.optLong("id"),
                nameHe = o.optString("nameHe").ifBlank { o.optString("name") },
                nameEn = o.optString("nameEn").ifBlank { o.optString("original_name") },
                profilePath = o.optString("profilePath").ifBlank { o.optString("profile_path") }
                    .ifBlank { null },
                characterHe = characterHe,
                characterEn = characterEn,
                roleHe = o.optString("roleHe"),
            )
        }
    }

    override suspend fun watchProvidersIl(type: TitleType, tmdbId: Long): ProvidersIl {
        requireServerConfigured(baseUrl)
        val json = post(baseRequest("watchProvidersIl", type, tmdbId))
        val il = json.optJSONObject("results")?.optJSONObject("IL") ?: json
        fun names(key: String): List<String> {
            val arr = il.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val entry = arr.opt(i)
                when (entry) {
                    is JSONObject -> entry.optString("provider_name").ifBlank { null }
                    is String -> entry.ifBlank { null }
                    else -> null
                }
            }
        }
        return ProvidersIl(
            flatrate = names("flatrate"),
            rent = names("rent"),
            buy = names("buy"),
            checkedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun trailerKey(type: TitleType, tmdbId: Long): String? {
        requireServerConfigured(baseUrl)
        val json = post(baseRequest("videos", type, tmdbId))
        val results = json.optJSONArray("results") ?: return null
        val videos = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
            .filter { it.optString("site").equals("YouTube", true) && it.optString("key").isNotBlank() }
        val chosen = videos.firstOrNull {
            it.optString("type").equals("Trailer", true) &&
                it.optString("iso_639_1").equals("he", true)
        } ?: videos.firstOrNull { it.optString("type").equals("Trailer", true) }
            ?: videos.firstOrNull()
        return chosen?.optString("key")?.ifBlank { null }
    }

    override suspend fun seasonDates(tmdbId: Long): List<TmdbSeasonDate> {
        requireServerConfigured(baseUrl)
        val json = post(
            JSONObject().put("action", "seasonDates").put("tmdbId", tmdbId),
        )
        val seasons = json.optJSONArray("seasons") ?: JSONArray()
        return (0 until seasons.length()).mapNotNull { i ->
            val o = seasons.optJSONObject(i) ?: return@mapNotNull null
            val season = o.optInt("season", o.optInt("season_number", -1))
            if (season < 0) return@mapNotNull null
            TmdbSeasonDate(
                season = season,
                firstAirDate = o.optString("firstAirDate")
                    .ifBlank { o.optString("air_date") }.ifBlank { null },
            )
        }
    }

    override suspend fun personCredits(personId: Long): List<TmdbSearchResult> {
        requireServerConfigured(baseUrl)
        val json = post(
            JSONObject().put("action", "personCredits").put("personId", personId),
        )
        return parseResults(json.optJSONArray("results") ?: json.optJSONArray("cast"))
            .sortedByDescending { it.tmdbRating ?: 0.0 }
    }

    private fun baseRequest(action: String, type: TitleType, tmdbId: Long): JSONObject =
        JSONObject()
            .put("action", action)
            .put("type", type.firestoreValue)
            .put("tmdbId", tmdbId)

    private fun parseResults(results: JSONArray?): List<TmdbSearchResult> {
        if (results == null) return emptyList()
        return (0 until results.length()).mapNotNull { i ->
            val o = results.optJSONObject(i) ?: return@mapNotNull null
            val mediaType = o.optString("media_type")
            if (mediaType == "person") return@mapNotNull null
            val type = when {
                o.optString("type") == "movie" || mediaType == "movie" -> TitleType.MOVIE
                o.has("title") && !o.has("name") -> TitleType.MOVIE
                else -> TitleType.SERIES
            }
            val date = o.optString("first_air_date").ifBlank { o.optString("release_date") }
            // personCredits entries carry the character (099 section 2);
            // plain search results simply leave it blank.
            val roles = o.optJSONArray("roles")?.optJSONObject(0)
            val (characterHe, characterEn) = ActorLogic.characterFields(
                characterHe = o.optString("characterHe"),
                characterEn = o.optString("characterEn"),
                character = o.optString("character"),
                roleCharacter = roles?.optString("character") ?: "",
            )
            TmdbSearchResult(
                tmdbId = o.optLong("tmdbId", o.optLong("id")),
                type = type,
                titleHe = o.optString("titleHe")
                    .ifBlank { o.optString("name") }.ifBlank { o.optString("title") },
                titleEn = o.optString("titleEn"),
                originalTitle = o.optString("originalTitle")
                    .ifBlank { o.optString("original_name") }
                    .ifBlank { o.optString("original_title") },
                year = o.optInt("year", 0).takeIf { it > 0 }
                    ?: date.take(4).toIntOrNull(),
                posterPath = o.optString("posterPath")
                    .ifBlank { o.optString("poster_path") }.ifBlank { null },
                overviewHe = o.optString("overviewHe").ifBlank { o.optString("overview") },
                tmdbRating = o.optDouble("tmdbRating", o.optDouble("vote_average", Double.NaN))
                    .takeIf { !it.isNaN() && it > 0 },
                genres = parseGenres(o),
                characterHe = characterHe,
                characterEn = characterEn,
            )
        }.filter { it.tmdbId > 0 }
    }

    private fun parseDetails(json: JSONObject, type: TitleType, tmdbId: Long): TmdbDetails {
        val date = json.optString("first_air_date").ifBlank { json.optString("release_date") }
        val lastDate = json.optString("last_air_date")
        val runtimes = json.optJSONArray("episode_run_time")
        val creators = json.optJSONArray("created_by")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                CastMember(
                    id = o.optLong("id"),
                    nameHe = o.optString("name"),
                    profilePath = o.optString("profile_path").ifBlank { null },
                    roleHe = "יוצר",
                )
            }
        } ?: emptyList()
        val nextEpisode = json.optJSONObject("next_episode_to_air")
        return TmdbDetails(
            tmdbId = tmdbId,
            type = type,
            titleHe = json.optString("titleHe")
                .ifBlank { json.optString("name") }.ifBlank { json.optString("title") },
            titleEn = json.optString("titleEn"),
            originalTitle = json.optString("originalTitle")
                .ifBlank { json.optString("original_name") }
                .ifBlank { json.optString("original_title") },
            year = json.optInt("year", 0).takeIf { it > 0 } ?: date.take(4).toIntOrNull(),
            yearEnd = lastDate.take(4).toIntOrNull(),
            posterPath = json.optString("posterPath")
                .ifBlank { json.optString("poster_path") }.ifBlank { null },
            backdropPath = json.optString("backdropPath")
                .ifBlank { json.optString("backdrop_path") }.ifBlank { null },
            overviewHe = json.optString("overviewHe").ifBlank { json.optString("overview") },
            genres = parseGenres(json),
            tmdbStatus = json.optString("tmdbStatus").ifBlank { json.optString("status") }
                .ifBlank { null },
            seriesType = json.optString("seriesType").ifBlank { json.optString("type") }
                .ifBlank { null },
            seasonsCount = json.optInt("seasonsCount", json.optInt("number_of_seasons", -1))
                .takeIf { it >= 0 },
            episodesCount = json.optInt("episodesCount", json.optInt("number_of_episodes", -1))
                .takeIf { it >= 0 },
            episodeRuntime = json.optInt("episodeRuntime", runtimes?.optInt(0, -1) ?: -1)
                .takeIf { it > 0 },
            movieRuntime = json.optInt("movieRuntime", json.optInt("runtime", -1))
                .takeIf { it > 0 },
            tmdbRating = json.optDouble("vote_average", Double.NaN)
                .takeIf { !it.isNaN() && it > 0 },
            creators = creators,
            nextSeasonNumber = nextEpisode?.optInt("season_number", -1)?.takeIf { it > 0 },
            nextSeasonAirDate = nextEpisode?.optString("air_date")?.ifBlank { null },
        )
    }

    private fun parseGenres(o: JSONObject): List<String> {
        val arr = o.optJSONArray("genres") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val entry = arr.opt(i)
            when (entry) {
                is JSONObject -> entry.optString("name").ifBlank { null }
                is String -> entry.ifBlank { null }
                else -> null
            }
        }
    }

    private suspend fun post(body: JSONObject): JSONObject = serverPost(baseUrl, body)
}

class ServerVoiceParseClient(
    private val baseUrl: String = ServerFunctionConfig.BASE_URL,
) : VoiceParseClient {
    override suspend fun parse(text: String): VoiceParseResult {
        requireServerConfigured(baseUrl)
        val json = serverPost(
            baseUrl,
            JSONObject().put("action", "parseVoice").put("text", text),
        )
        return VoiceParseResult(
            titleQuery = json.optString("titleQuery").ifBlank { json.optString("title") },
            status = WatchStatus.fromFirestore(json.optString("status").ifBlank { null })
                .takeIf { json.optString("status").isNotBlank() },
            season = json.optInt("season", -1).takeIf { it > 0 },
            episode = json.optInt("episode", -1).takeIf { it > 0 },
            rating = Ratings.snap(
                json.optDouble("rating", Double.NaN).takeIf { !it.isNaN() },
            ),
            recommendedBy = json.optString("recommendedBy").ifBlank { null },
            dropReason = json.optString("dropReason").ifBlank { null },
            note = json.optString("note"),
            needsServerParse = false,
        )
    }
}

/**
 * Fail fast with the clear Hebrew message when no server is configured,
 * before any org.json object is built (task 069): on the device the behavior
 * is unchanged, and in local unit tests the stubbed org.json classes are
 * never touched.
 */
private fun requireServerConfigured(baseUrl: String) {
    if (baseUrl.isBlank()) {
        throw TmdbUnavailableException(ServerFunctionConfig.UNAVAILABLE_MESSAGE_HE)
    }
}

private suspend fun serverPost(baseUrl: String, body: JSONObject): JSONObject {
    requireServerConfigured(baseUrl)
    return withContext(Dispatchers.IO) {
        val connection = (URL(baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                throw TmdbUnavailableException("השרת החזיר שגיאה ($code). נסה שוב עוד רגע.")
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: TmdbUnavailableException) {
            throw e
        } catch (e: IOException) {
            throw TmdbUnavailableException(ServerFunctionConfig.OFFLINE_MESSAGE_HE)
        } finally {
            connection.disconnect()
        }
    }
}
