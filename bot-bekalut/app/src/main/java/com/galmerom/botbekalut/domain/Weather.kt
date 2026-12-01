package com.galmerom.botbekalut.domain

data class WeatherGlyph(val emoji: String, val label: String)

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

/**
 * Reads a Firestore `weather` map. Numbers may be Long or Double.
 * A missing or non-map value is null. Missing keys inside the map stay null on the card.
 */
fun parseWeather(raw: Any?): WeatherCard? {
    val map = raw as? Map<*, *> ?: return null
    if (map.isEmpty()) return null
    val now = map["now"] as? Map<*, *>
    val day = map["day"] as? Map<*, *>
    val hours = (map["hours"] as? List<*>).orEmpty().mapNotNull { item ->
        val hour = item as? Map<*, *> ?: return@mapNotNull null
        WeatherHour(
            h = asInt(hour["h"]) ?: 0,
            code = asInt(hour["code"]),
            temp = asDouble(hour["temp"]),
            rainPct = asInt(hour["rain_pct"])?.let(::clampRainPct),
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
    )
}

private fun asDouble(value: Any?): Double? = when (value) {
    is Number -> value.toDouble()
    is String -> value.toDoubleOrNull()
    else -> null
}

private fun asInt(value: Any?): Int? = when (value) {
    is Number -> value.toInt()
    is String -> value.toIntOrNull()
    else -> null
}
