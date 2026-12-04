package com.galmerom.botbekalut.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

data class WeatherGlyph(val emoji: String, val label: String)

private val FORECAST_DATE = Regex("""\d{4}-\d{2}-\d{2}""")
private val JERUSALEM: ZoneId = ZoneId.of("Asia/Jerusalem")
private val HEBREW_WEEKDAY = mapOf(
    DayOfWeek.SUNDAY to "יום ראשון",
    DayOfWeek.MONDAY to "יום שני",
    DayOfWeek.TUESDAY to "יום שלישי",
    DayOfWeek.WEDNESDAY to "יום רביעי",
    DayOfWeek.THURSDAY to "יום חמישי",
    DayOfWeek.FRIDAY to "יום שישי",
    DayOfWeek.SATURDAY to "שבת",
)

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

private fun unwrapFirestoreNumber(value: Any?): Any? {
    val map = value as? Map<*, *> ?: return value
    return when {
        map.containsKey("integerValue") -> map["integerValue"]
        map.containsKey("doubleValue") -> map["doubleValue"]
        else -> value
    }
}

private fun asDouble(value: Any?): Double? = when (val raw = unwrapFirestoreNumber(value)) {
    is Number -> raw.toDouble()
    is String -> raw.toDoubleOrNull()
    else -> null
}

private fun asInt(value: Any?): Int? = when (val raw = unwrapFirestoreNumber(value)) {
    is Number -> raw.toInt()
    is String -> raw.toIntOrNull()
    else -> null
}
