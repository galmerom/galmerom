package com.galmerom.karmielnow.domain

import kotlinx.serialization.Serializable

const val CINEMA_MOVIELAND = "movieland"
const val CINEMA_HOT = "hot_karmiel"
const val CINEMA_KIRYON = "hot_kiryon"
const val CINEMA_CINEMALL = "planet_cinemall"

private const val SCREENING_GRACE_MS = 30L * 60 * 1000

@Serializable
data class Screening(
    val start: Long = 0L,
    val lang: String = "",
    val dubbed: Boolean = false,
    val threeD: Boolean = false,
    val vip: Boolean = false,
    val url: String = "",
)

@Serializable
data class Film(
    val id: String = "",
    val cinema: String = "",
    val defaultVisible: Boolean = false,
    val title: String = "",
    val synopsis: String? = null,
    val age: String? = null,
    val minutes: Int? = null,
    val genres: List<String> = emptyList(),
    val special: Boolean = false,
    val screenings: List<Screening> = emptyList(),
    val expireAt: Long? = null,
    val filmKey: String? = null,
    val city: String? = null,
    val inKarmiel: Boolean? = null,
    val posterUrl: String? = null,
    val firstSeenAt: Long? = null,
    val kids: Boolean = false,
    val ageLabel: String? = null,
    val trailerUrl: String? = null,
    val trailerIsSearch: Boolean = false,
)

data class CinemaLists(
    val regular: List<Film> = emptyList(),
    val special: List<Film> = emptyList(),
)

fun parseFilm(id: String, raw: Map<String, Any?>): Film? {
    val title = asString(raw["title"]) ?: return null
    val cinema = asString(raw["cinema"]).orEmpty()
    val screenings = asMapList(raw["screenings"]).mapNotNull { row ->
        val start = epochMillis(row["start"]) ?: return@mapNotNull null
        Screening(
            start = start,
            lang = asString(row["lang"]).orEmpty(),
            dubbed = asBool(row["dubbed"]) == true,
            threeD = asBool(row["3d"]) == true,
            vip = asBool(row["vip"]) == true,
            url = asString(row["url"]).orEmpty(),
        )
    }.sortedBy { it.start }
    return Film(
        id = id,
        cinema = cinema,
        defaultVisible = asBool(raw["default_visible"]) ?: (cinema == CINEMA_MOVIELAND || cinema == CINEMA_HOT),
        title = title,
        synopsis = asString(raw["synopsis"]),
        age = asString(raw["age"]),
        minutes = asInt(raw["minutes"]),
        genres = asStringList(raw["genres"]),
        special = asBool(raw["special"]) == true,
        screenings = screenings,
        expireAt = epochMillis(raw["expire_at"]),
        filmKey = asString(raw["film_key"]),
        city = asString(raw["city"]),
        inKarmiel = asBool(raw["in_karmiel"]),
        posterUrl = asString(raw["poster_url"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
        kids = asBool(raw["kids"]) == true,
        ageLabel = asString(raw["age_label"]),
        trailerUrl = asString(raw["trailer_url"]),
        trailerIsSearch = asBool(raw["trailer_is_search"]) == true,
    )
}

data class CinemaBlock(
    val cinema: String,
    val city: String,
    val screenings: List<Screening>,
)

data class FilmCard(
    val filmKey: String,
    val title: String,
    val synopsis: String?,
    val age: String?,
    val minutes: Int?,
    val posterUrl: String?,
    val special: Boolean,
    val cinemas: List<CinemaBlock>,
    val kids: Boolean = false,
    val ageLabel: String? = null,
    val trailerUrl: String? = null,
    val trailerIsSearch: Boolean = false,
)

/** Kids films stay hidden until the «סרטי ילדים» chip is on. */
fun filmsForScreen(cards: List<FilmCard>, showKids: Boolean): List<FilmCard> =
    if (showKids) cards else cards.filter { !it.kids }

fun splitFilmSections(cards: List<FilmCard>): Triple<List<FilmCard>, List<FilmCard>, List<FilmCard>> {
    val kids = cards.filter { it.kids }
    val special = cards.filter { it.special && !it.kids }
    val regular = cards.filter { !it.special && !it.kids }
    return Triple(regular, special, kids)
}

fun filmIsInKarmiel(film: Film): Boolean = film.inKarmiel ?: film.defaultVisible

fun groupFilms(
    films: List<Film>,
    now: Long,
    todayOnly: Boolean,
    includeOutside: Boolean,
    zone: java.time.ZoneId = JERUSALEM,
): List<FilmCard> {
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val grouped = linkedMapOf<String, MutableList<Film>>()
    films.forEach { film ->
        if (containsCyrillic(film.title)) return@forEach
        if (!includeOutside && !filmIsInKarmiel(film)) return@forEach
        val upcoming = film.screenings.filter { screening ->
            if (screening.start < now - SCREENING_GRACE_MS) return@filter false
            if (!todayOnly) return@filter true
            java.time.Instant.ofEpochMilli(screening.start).atZone(zone).toLocalDate() == today
        }
        if (upcoming.isEmpty()) return@forEach
        val key = film.filmKey?.ifBlank { null } ?: film.title
        grouped.getOrPut(key) { mutableListOf() }.add(film.copy(screenings = upcoming))
    }
    return grouped.map { (key, rows) ->
        val first = rows.first()
        FilmCard(
            filmKey = key,
            title = first.title,
            synopsis = rows.firstNotNullOfOrNull { it.synopsis },
            age = rows.firstNotNullOfOrNull { it.age },
            minutes = rows.firstNotNullOfOrNull { it.minutes },
            posterUrl = rows.firstNotNullOfOrNull { it.posterUrl },
            special = rows.all { it.special },
            kids = rows.any { it.kids },
            ageLabel = rows.firstNotNullOfOrNull { it.ageLabel },
            trailerUrl = (rows.firstOrNull { !it.trailerUrl.isNullOrBlank() && !it.trailerIsSearch } ?: rows.firstOrNull { !it.trailerUrl.isNullOrBlank() })?.trailerUrl,
            trailerIsSearch = (rows.firstOrNull { !it.trailerUrl.isNullOrBlank() && !it.trailerIsSearch } ?: rows.firstOrNull { !it.trailerUrl.isNullOrBlank() })?.trailerIsSearch == true,
            cinemas = rows.map { row ->
                CinemaBlock(row.cinema, row.city.orEmpty(), row.screenings.sortedBy { it.start })
            },
        )
    }.sortedBy { card -> card.cinemas.minOf { block -> block.screenings.minOf { it.start } } }
}

fun cinemaAllowed(film: Film, showKiryon: Boolean, showCinemall: Boolean): Boolean = when (film.cinema) {
    CINEMA_KIRYON -> showKiryon
    CINEMA_CINEMALL -> showCinemall
    else -> film.defaultVisible
}

fun filmForShow(film: Film, now: Long): Film? {
    if (containsCyrillic(film.title)) return null
    if (film.expireAt != null && film.expireAt < now && film.screenings.all { it.start < now }) return null
    val upcoming = film.screenings.filter { it.start >= now - SCREENING_GRACE_MS }
    if (upcoming.isEmpty()) return null
    return film.copy(screenings = upcoming)
}

fun cinemaLists(
    films: List<Film>,
    now: Long,
    showKiryon: Boolean,
    showCinemall: Boolean,
): CinemaLists {
    val visible = films.mapNotNull { film ->
        if (!cinemaAllowed(film, showKiryon, showCinemall)) null else filmForShow(film, now)
    }
    val regular = visible.filter { !it.special }.sortedWith(compareBy({ it.screenings.first().start }, { it.title }))
    val special = visible.filter { it.special }.sortedWith(compareBy({ it.screenings.first().start }, { it.title }))
    return CinemaLists(regular, special)
}

fun cinemaLabel(cinema: String): String = when (cinema) {
    CINEMA_MOVIELAND -> "מובילנד"
    CINEMA_HOT -> "הוט סינמה כרמיאל"
    CINEMA_KIRYON -> "קריון"
    CINEMA_CINEMALL -> "סינמול"
    else -> cinema
}

/** One screening time chip inside a [ScreeningDayGroup]. [flags] is only set
 * when the flags differ between times of the same date; uniform flags live
 * once on the group ([ScreeningDayGroup.commonFlags]). */
data class ScreeningTimeChip(
    val start: Long,
    val timeLabel: String,
    val flags: String = "",
    /** Ticket purchase link of this screening; blank when none is stored. */
    val url: String = "",
)

/** All screenings of one cinema on one calendar date (Asia/Jerusalem). */
data class ScreeningDayGroup(
    val date: java.time.LocalDate,
    /** e.g. «יום חמישי, 17.12» — weekday plus zero-padded `dd.MM`. */
    val dateLabel: String,
    /** Flags shared by every time that date, shown once; blank if they differ or there are none. */
    val commonFlags: String,
    val times: List<ScreeningTimeChip>,
)

/**
 * Groups [screenings] by date for display (item 10), dates and times ascending.
 *
 * When [todayOnly] is true only today's screenings (in [zone], relative to
 * [now]) are kept, so the «היום» view can show time chips with no date text
 * even if it is handed a whole week. Flags that are identical for every time
 * of a date are reported once in [ScreeningDayGroup.commonFlags]; when they
 * differ, each chip carries its own flags so nothing is lost.
 */
fun screeningDayGroups(
    screenings: List<Screening>,
    todayOnly: Boolean,
    now: Long,
    zone: java.time.ZoneId = JERUSALEM,
): List<ScreeningDayGroup> {
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return screenings
        .groupBy { java.time.Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() }
        .entries
        .filter { (day, _) -> !todayOnly || day == today }
        .sortedBy { it.key }
        .map { (day, rows) ->
            val sorted = rows.sortedBy { it.start }
            val flagSets = sorted.map { screeningFlags(it) }.distinct()
            val commonFlags = if (flagSets.size == 1) flagSets.single() else ""
            ScreeningDayGroup(
                date = day,
                dateLabel = "%s, %02d.%02d".format(java.util.Locale.US, hebrewWeekday(day), day.dayOfMonth, day.monthValue),
                commonFlags = commonFlags,
                times = sorted.map { screening ->
                    ScreeningTimeChip(
                        start = screening.start,
                        timeLabel = formatClock(screening.start, zone),
                        url = screening.url,
                        flags = if (commonFlags.isNotEmpty() || flagSets.size == 1) "" else screeningFlags(screening),
                    )
                },
            )
        }
}

/**
 * Legacy one-line-per-day text. The cinema screen no longer uses it (item 10
 * shows grouped date headers with time chips); kept for existing callers/tests.
 */
fun compactScreeningsByDay(
    screenings: List<Screening>,
    zone: java.time.ZoneId = JERUSALEM,
): String = screenings.groupBy { screening ->
    java.time.Instant.ofEpochMilli(screening.start).atZone(zone).toLocalDate()
}.entries.sortedBy { it.key }.joinToString("\n") { (day, rows) ->
    val dayLabel = formatEventWhen(rows.minOf { it.start }).substringBefore(' ')
    val times = rows.sortedBy { it.start }.joinToString(", ") { formatEventWhen(it.start).substringAfter(' ') }
    "$dayLabel $times"
}

fun screeningFlags(screening: Screening): String {
    val parts = mutableListOf<String>()
    if (screening.lang.isNotBlank()) parts += screening.lang
    if (screening.dubbed) parts += "מדובב"
    if (screening.threeD) parts += "3D"
    if (screening.vip) parts += "VIP"
    return parts.joinToString(" · ")
}

/** Time used for the cinema unread cursor: the next screening. */
fun filmTime(film: Film): Long = film.screenings.minOfOrNull { it.start } ?: 0L
