package com.galmerom.karmielnow.domain

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

@Serializable
data class WeatherGlyph(val emoji: String, val label: String)

private val FORECAST_DATE = Regex("""\d{4}-\d{2}-\d{2}""")
private val HEBREW_WEEKDAY = mapOf(
    DayOfWeek.SUNDAY to "יום ראשון",
    DayOfWeek.MONDAY to "יום שני",
    DayOfWeek.TUESDAY to "יום שלישי",
    DayOfWeek.WEDNESDAY to "יום רביעי",
    DayOfWeek.THURSDAY to "יום חמישי",
    DayOfWeek.FRIDAY to "יום שישי",
    DayOfWeek.SATURDAY to "שבת",
)

enum class HomeWeatherIcon { Default, Rain, Hot, Cold }

/** Rain wins, then a hot day, then cold or snow, otherwise the plain icon. */
fun homeWeatherIcon(code: Int?, rainPct: Int?, maxC: Double?, minC: Double?): HomeWeatherIcon {
    val rainy = code != null && (code in 51..67 || code in 80..82 || code in 95..99)
    if (rainy || (rainPct ?: 0) >= 60) return HomeWeatherIcon.Rain
    if ((maxC ?: 0.0) >= 30.0) return HomeWeatherIcon.Hot
    if (code != null && code in 71..77 || (minC ?: 99.0) <= 7.0) return HomeWeatherIcon.Cold
    return HomeWeatherIcon.Default
}

/** WMO weather code to a glyph. Unknown codes stay neutral and never throw. */
fun weatherGlyph(code: Int?): WeatherGlyph = when (code) {
    0 -> WeatherGlyph("☀️", "בהיר")
    in 1..2 -> WeatherGlyph("⛅", "מעונן חלקית")
    3 -> WeatherGlyph("☁️", "מעונן")
    45, 48 -> WeatherGlyph("🌫️", "ערפל")
    in 51..57 -> WeatherGlyph("🌦️", "טפטוף")
    in 61..67 -> WeatherGlyph("🌧️", "גשם")
    in 71..77 -> WeatherGlyph("❄️", "שלג")
    in 80..82 -> WeatherGlyph("🌧️", "ממטרים")
    in 95..99 -> WeatherGlyph("⛈️", "סופת רעמים")
    else -> WeatherGlyph("🌡️", "מזג אוויר")
}

/** Clock hour as `HH:00`. Values outside 0–23 are shown as the raw number. */
fun formatHour(h: Int): String = if (h in 0..23) "%02d:00".format(h) else h.toString()

fun clampRainPct(value: Int): Int = value.coerceIn(0, 100)

/** R110-4: hourly forecast from the current hour onward, in hour order. */
fun upcomingWeatherHours(hours: List<WeatherHour>, currentHour: Int): List<WeatherHour> =
    hours.filter { it.h >= currentHour }.sortedBy { it.h }

/** «היום» / «מחר» in Asia/Jerusalem, otherwise the Hebrew weekday. Null when [date] is not YYYY-MM-DD. */
fun forecastDayLabel(
    date: String,
    today: LocalDate = LocalDate.now(JERUSALEM),
): String? {
    val parsed = if (FORECAST_DATE.matches(date)) runCatching { LocalDate.parse(date) }.getOrNull() else null
    parsed ?: return null
    return when (parsed) {
        today -> "היום"
        today.plusDays(1) -> "מחר"
        else -> HEBREW_WEEKDAY[parsed.dayOfWeek]
    }
}

@Serializable
data class WeatherNow(
    val temp: Double? = null,
    val feels: Double? = null,
    val humidity: Int? = null,
    val windKmh: Double? = null,
    val code: Int? = null,
)

@Serializable
data class WeatherDay(
    val max: Double? = null,
    val min: Double? = null,
    val rainPct: Int? = null,
)

@Serializable
data class WeatherHour(
    val h: Int = 0,
    val code: Int? = null,
    val temp: Double? = null,
    val rainPct: Int? = null,
    val mm: Double? = null,
)

@Serializable
data class WeatherDayForecast(
    val date: String = "",
    val code: Int? = null,
    val max: Double? = null,
    val min: Double? = null,
    val rainPct: Int? = null,
    val hours: List<WeatherHour> = emptyList(),
)

@Serializable
data class WeatherCard(
    val place: String = "",
    val now: WeatherNow = WeatherNow(),
    val day: WeatherDay = WeatherDay(),
    val hours: List<WeatherHour> = emptyList(),
    val days: List<WeatherDayForecast> = emptyList(),
)

@Serializable
data class WeatherSnapshot(
    val card: WeatherCard = WeatherCard(),
    val warnings: List<String> = emptyList(),
    val updatedAt: Long? = null,
    val fromPhone: Boolean = false,
)

/**
 * Reads a Firestore `weather` map. Numbers may be Long or Double.
 * A missing or non-map value is null. Missing keys inside the map stay null on the card.
 */
fun parseWeather(raw: Any?): WeatherCard? {
    val map = raw as? Map<*, *> ?: return null
    if (map.isEmpty()) return null
    val now = map["now"] as? Map<*, *>
    val day = map["day"] as? Map<*, *>
    val hours = parseHours(map["hours"])
    val days = asItemList(map["days"]).mapNotNull { item ->
        val entry = item as? Map<*, *> ?: return@mapNotNull null
        val date = (entry["date"] as? String)?.trim().orEmpty()
        if (!FORECAST_DATE.matches(date) || runCatching { LocalDate.parse(date) }.isFailure) return@mapNotNull null
        WeatherDayForecast(
            date = date,
            code = asInt(entry["code"]),
            max = asDouble(entry["max"]),
            min = asDouble(entry["min"]),
            rainPct = asInt(entry["rain_pct"])?.let(::clampRainPct),
            hours = parseHours(entry["hours"]),
        )
    }
    return WeatherCard(
        place = map["place"] as? String ?: "",
        now = WeatherNow(
            temp = asDouble(now?.get("temp")),
            feels = asDouble(now?.get("feels")),
            humidity = asInt(now?.get("humidity")),
            windKmh = asDouble(now?.get("wind_kmh")),
            code = asInt(now?.get("code")),
        ),
        day = WeatherDay(
            max = asDouble(day?.get("max")),
            min = asDouble(day?.get("min")),
            rainPct = asInt(day?.get("rain_pct"))?.let(::clampRainPct),
        ),
        hours = hours,
        days = days,
    )
}

fun parseWeatherSnapshot(raw: Map<String, Any?>?): WeatherSnapshot? {
    val card = parseWeather(raw) ?: return null
    return WeatherSnapshot(
        card = card,
        warnings = parseWarnings(raw?.get("ims_warnings")),
        updatedAt = epochMillis(raw?.get("updated_at")),
        fromPhone = false,
    )
}

fun parseWarnings(raw: Any?): List<String> = when (raw) {
    is List<*> -> raw.mapNotNull { warningText(it) }
    else -> listOfNotNull(warningText(raw))
}

private fun warningText(value: Any?): String? = when (value) {
    is String -> value.trim().ifBlank { null }
    is Map<*, *> -> asString(value["text"]) ?: asString(value["title"]) ?: asString(value["message"])
    else -> null
}

private fun parseHours(raw: Any?): List<WeatherHour> =
    asItemList(raw).mapNotNull { item ->
        val hour = item as? Map<*, *> ?: return@mapNotNull null
        WeatherHour(
            h = asInt(hour["h"]) ?: 0,
            code = asInt(hour["code"]),
            temp = asDouble(hour["temp"]),
            rainPct = asInt(hour["rain_pct"])?.let(::clampRainPct),
            mm = asDouble(hour["mm"]),
        )
    }

private val RAIN_CODES = 51..67
private val SHOWER_CODES = 80..82
private val STORM_CODES = 95..99

fun hourExpectsRain(hour: WeatherHour, minPct: Int = 25): Boolean {
    val code = hour.code
    if (code != null && (code in RAIN_CODES || code in SHOWER_CODES || code in STORM_CODES)) return true
    if ((hour.rainPct ?: 0) >= minPct) return true
    return (hour.mm ?: 0.0) >= 0.2
}

private data class RainSpan(val startH: Int, val endH: Int)

private fun mergeRainHours(hours: List<WeatherHour>): List<RainSpan> {
    val rainy = hours.filter(::hourExpectsRain).map { it.h }.distinct().sorted()
    if (rainy.isEmpty()) return emptyList()
    val spans = mutableListOf<RainSpan>()
    var start = rainy.first()
    var prev = start
    for (h in rainy.drop(1)) {
        if (h <= prev + 1) {
            prev = h
        } else {
            spans += RainSpan(start, prev)
            start = h
            prev = h
        }
    }
    spans += RainSpan(start, prev)
    return spans
}

private fun formatRainSpan(span: RainSpan): String {
    val start = formatHour(span.startH)
    val end = formatHour(span.endH + 1)
    return if (span.startH == span.endH) "$start גשם" else "$start–$end גשם"
}

/**
 * Rain hour ranges for today (from current hour) and tomorrow. At most 2–3 lines.
 */
fun rainHourRangeLines(card: WeatherCard, nowMillis: Long = System.currentTimeMillis()): List<String> {
    val zone = JERUSALEM
    val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
    val today = now.toLocalDate()
    val tomorrow = today.plusDays(1)
    val currentHour = now.hour
    val lines = mutableListOf<String>()
    val todayHours = card.hours.filter { it.h >= currentHour }
    val todaySpans = mergeRainHours(todayHours)
    if (todaySpans.isNotEmpty()) {
        lines += "היום: " + todaySpans.take(2).joinToString(", ") { formatRainSpan(it) }
    }
    val tomorrowDay = card.days.firstOrNull { it.date == tomorrow.toString() }
    val tomorrowHours = tomorrowDay?.hours.orEmpty()
    val tomorrowSpans = mergeRainHours(tomorrowHours)
    if (tomorrowSpans.isNotEmpty()) {
        lines += "מחר: " + tomorrowSpans.take(2).joinToString(", ") { formatRainSpan(it) }
    }
    return lines.take(3)
}

private fun asItemList(value: Any?): List<*> = when (value) {
    is List<*> -> value
    is Map<*, *> -> value.entries
        .sortedBy { it.key.toString().toIntOrNull() ?: Int.MAX_VALUE }
        .map { it.value }
    else -> emptyList<Any?>()
}

/**
 * Start/end fractions (0f..1f) of one day's temperature range inside the
 * overall range across the forecast days, for the 5-day range bar (R5-3).
 * Missing values or a zero-width overall range give the full bar.
 */
fun tempRangeFractions(
    dayMin: Double?,
    dayMax: Double?,
    overallMin: Double?,
    overallMax: Double?,
): Pair<Float, Float> {
    if (dayMin == null || dayMax == null || overallMin == null || overallMax == null) return 0f to 1f
    val span = overallMax - overallMin
    if (span <= 0.0) return 0f to 1f
    val low = minOf(dayMin, dayMax)
    val high = maxOf(dayMin, dayMax)
    val start = ((low - overallMin) / span).toFloat().coerceIn(0f, 1f)
    val end = ((high - overallMin) / span).toFloat().coerceIn(0f, 1f)
    return start to maxOf(start, end)
}

private fun shareTemp(value: Double?): String = value?.let { "${it.roundToInt()}°" } ?: "—"

/**
 * Hebrew forecast summary for sharing (R5-1): current conditions, today's
 * range, today/tomorrow rain hours and the coming days.
 */
fun weatherShareText(card: WeatherCard, nowMillis: Long = System.currentTimeMillis()): String {
    val today = Instant.ofEpochMilli(nowMillis).atZone(JERUSALEM).toLocalDate()
    val lines = mutableListOf<String>()
    lines += if (card.place.isBlank()) "מזג האוויר" else "מזג האוויר ב${card.place}"
    val glyph = weatherGlyph(card.now.code)
    lines += "עכשיו: ${glyph.label} ${shareTemp(card.now.temp)}, מרגיש כמו ${shareTemp(card.now.feels)}"
    lines += "לחות ${card.now.humidity?.let { "$it%" } ?: "—"} · רוח ${card.now.windKmh?.roundToInt() ?: "—"} קמ\"ש"
    val rainToday = card.day.rainPct?.let { " · גשם $it%" }.orEmpty()
    lines += "היום: ${shareTemp(card.day.max)} / ${shareTemp(card.day.min)}$rainToday"
    lines += rainHourRangeLines(card, nowMillis)
    card.days.take(5).forEach { day ->
        val label = forecastDayLabel(day.date, today) ?: return@forEach
        val rain = day.rainPct?.let { " · גשם $it%" }.orEmpty()
        lines += "$label: ${weatherGlyph(day.code).label} ${shareTemp(day.max)} / ${shareTemp(day.min)}$rain"
    }
    return lines.joinToString("\n")
}
