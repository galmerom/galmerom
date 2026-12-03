package com.galmerom.karmielnow.domain

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate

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

private fun asItemList(value: Any?): List<*> = when (value) {
    is List<*> -> value
    is Map<*, *> -> value.entries
        .sortedBy { it.key.toString().toIntOrNull() ?: Int.MAX_VALUE }
        .map { it.value }
    else -> emptyList<Any?>()
}
