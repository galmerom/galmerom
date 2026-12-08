package com.galmerom.karmielnow.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.time.LocalDateTime

const val KARMIEL_LAT = 32.919
const val KARMIEL_LON = 35.296
const val KARMIEL_PLACE = "כרמיאל"
const val OPEN_METEO_TIMEZONE = "Asia/Jerusalem"
const val OPEN_METEO_ATTRIBUTION = "Weather data by Open-Meteo.com"

private val json = Json { ignoreUnknownKeys = true }

fun openMeteoUrl(
    lat: Double = KARMIEL_LAT,
    lon: Double = KARMIEL_LON,
    timezone: String = OPEN_METEO_TIMEZONE,
): String = buildString {
    append("https://api.open-meteo.com/v1/forecast")
    append("?latitude=").append(lat)
    append("&longitude=").append(lon)
    append("&timezone=").append(timezone.replace("/", "%2F"))
    append("&forecast_days=5")
    append("&wind_speed_unit=kmh")
    append("&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code")
    append("&hourly=temperature_2m,precipitation_probability,precipitation,weather_code")
    append("&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max")
}

/** Builds the bot-bekalut weather map from an Open-Meteo forecast body, then parses it. */
fun weatherCardFromOpenMeteo(body: String, place: String = KARMIEL_PLACE): WeatherCard? {
    val root = json.parseToJsonElement(body).jsonObject
    return parseWeather(openMeteoToWeatherMap(root, place))
}

internal fun openMeteoToWeatherMap(root: JsonObject, place: String): Map<String, Any?> {
    val current = root["current"]?.jsonObject
    val hourly = root["hourly"]?.jsonObject
    val daily = root["daily"]?.jsonObject
    val times = hourly.strings("time")
    val temps = hourly.doubles("temperature_2m")
    val rains = hourly.ints("precipitation_probability")
    val mm = hourly.doubles("precipitation")
    val codes = hourly.ints("weather_code")
    val byDate = linkedMapOf<String, MutableList<Map<String, Any?>>>()
    times.forEachIndexed { index, stamp ->
        val date = stamp.take(10)
        val hour = runCatching { LocalDateTime.parse(stamp).hour }.getOrDefault(index % 24)
        val row = mapOf(
            "h" to hour,
            "code" to codes.getOrNull(index),
            "temp" to temps.getOrNull(index),
            "rain_pct" to rains.getOrNull(index),
            "mm" to mm.getOrNull(index),
        )
        byDate.getOrPut(date) { mutableListOf() }.add(row)
    }
    val dayDates = daily.strings("time")
    val dayCodes = daily.ints("weather_code")
    val dayMax = daily.doubles("temperature_2m_max")
    val dayMin = daily.doubles("temperature_2m_min")
    val dayRain = daily.ints("precipitation_probability_max")
    val days = dayDates.mapIndexed { index, date ->
        mapOf(
            "date" to date,
            "code" to dayCodes.getOrNull(index),
            "max" to dayMax.getOrNull(index),
            "min" to dayMin.getOrNull(index),
            "rain_pct" to dayRain.getOrNull(index),
            "hours" to (byDate[date] ?: emptyList()),
        )
    }
    val today = dayDates.firstOrNull()
    val todaySummary = days.firstOrNull()
    return mapOf(
        "place" to place,
        "now" to mapOf(
            "temp" to current.double("temperature_2m"),
            "feels" to current.double("apparent_temperature"),
            "humidity" to current.int("relative_humidity_2m"),
            "wind_kmh" to current.double("wind_speed_10m"),
            "code" to current.int("weather_code"),
        ),
        "day" to mapOf(
            "max" to todaySummary?.get("max"),
            "min" to todaySummary?.get("min"),
            "rain_pct" to todaySummary?.get("rain_pct"),
        ),
        "hours" to (today?.let { byDate[it] } ?: byDate.values.firstOrNull() ?: emptyList()),
        "days" to days,
    )
}

private fun JsonElement?.primitive(): JsonPrimitive? = this as? JsonPrimitive

private fun JsonPrimitive?.numberOrNull(): Double? {
    if (this == null || this is JsonNull) return null
    return doubleOrNull
}

private fun JsonObject?.double(key: String): Double? = this?.get(key).primitive().numberOrNull()

private fun JsonObject?.int(key: String): Int? = this?.get(key).primitive().numberOrNull()?.toInt()

private fun JsonObject?.strings(key: String): List<String> {
    val array = this?.get(key) as? JsonArray ?: return emptyList()
    return array.mapNotNull { element ->
        val primitive = element as? JsonPrimitive ?: return@mapNotNull null
        if (primitive is JsonNull) null else primitive.content
    }
}

private fun JsonObject?.doubles(key: String): List<Double?> = this.numbers(key)

private fun JsonObject?.ints(key: String): List<Int?> = this.numbers(key).map { it?.toInt() }

private fun JsonObject?.numbers(key: String): List<Double?> {
    val array = this?.get(key) as? JsonArray ?: return emptyList()
    return array.map { it.primitive().numberOrNull() }
}
