package com.galmerom.botbekalut

import com.galmerom.botbekalut.data.CacheFile
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.WeatherCard
import com.galmerom.botbekalut.domain.WeatherDayForecast
import com.galmerom.botbekalut.domain.WeatherHour
import com.galmerom.botbekalut.domain.clampRainPct
import com.galmerom.botbekalut.domain.forecastDayLabel
import com.galmerom.botbekalut.domain.formatHour
import com.galmerom.botbekalut.domain.parseWeather
import com.galmerom.botbekalut.domain.weatherGlyph
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeatherTest {
    @Test
    fun wmoCodesMapAtBoundaries() {
        assertEquals("בהיר", weatherGlyph(0).label)
        assertEquals("מעונן חלקית", weatherGlyph(1).label)
        assertEquals("מעונן חלקית", weatherGlyph(2).label)
        assertEquals("מעונן", weatherGlyph(3).label)
        assertEquals("ערפל", weatherGlyph(45).label)
        assertEquals("ערפל", weatherGlyph(48).label)
        assertEquals("טפטוף", weatherGlyph(51).label)
        assertEquals("טפטוף", weatherGlyph(57).label)
        assertEquals("גשם", weatherGlyph(61).label)
        assertEquals("גשם", weatherGlyph(67).label)
        assertEquals("שלג", weatherGlyph(71).label)
        assertEquals("שלג", weatherGlyph(77).label)
        assertEquals("ממטרים", weatherGlyph(80).label)
        assertEquals("ממטרים", weatherGlyph(82).label)
        assertEquals("סופת רעמים", weatherGlyph(95).label)
        assertEquals("סופת רעמים", weatherGlyph(99).label)
        assertEquals("מזג אוויר", weatherGlyph(4).label)
        assertEquals("🌡️", weatherGlyph(null).emoji)
        assertEquals("מזג אוויר", weatherGlyph(100).label)
    }

    @Test
    fun hourAndRainFormatting() {
        assertEquals("00:00", formatHour(0))
        assertEquals("09:00", formatHour(9))
        assertEquals("23:00", formatHour(23))
        assertEquals("24", formatHour(24))
        assertEquals(0, clampRainPct(-4))
        assertEquals(100, clampRainPct(140))
        assertEquals(37, clampRainPct(37))
    }

    @Test
    fun missingFieldsStayNull() {
        assertNull(parseWeather(null))
        assertNull(parseWeather("לא מפה"))
        assertNull(parseWeather(emptyMap<String, Any>()))
        val partial = parseWeather(
            mapOf(
                "place" to "תל אביב",
                "now" to mapOf("temp" to 21L, "code" to 0),
            ),
        )
        assertEquals("תל אביב", partial?.place)
        assertEquals(21.0, partial?.now?.temp)
        assertNull(partial?.now?.feels)
        assertNull(partial?.now?.humidity)
        assertNull(partial?.day?.max)
        assertEquals("בהיר", weatherGlyph(partial?.now?.code).label)
    }

    @Test
    fun numbersArriveAsLongOrDouble() {
        val card = parseWeather(
            mapOf(
                "place" to "ירושלים",
                "now" to mapOf(
                    "temp" to 18.4,
                    "feels" to 17L,
                    "humidity" to 60L,
                    "wind_kmh" to 12.0,
                    "code" to 61,
                ),
                "day" to mapOf("max" to 22L, "min" to 14.2, "rain_pct" to 150),
                "hours" to listOf(mapOf("h" to 8, "code" to 2L, "temp" to 15.0, "rain_pct" to -3)),
            ),
        )
        assertEquals(18.4, card?.now?.temp)
        assertEquals(17.0, card?.now?.feels)
        assertEquals(60, card?.now?.humidity)
        assertEquals(12.0, card?.now?.windKmh)
        assertEquals(22.0, card?.day?.max)
        assertEquals(14.2, card?.day?.min)
        assertEquals(100, card?.day?.rainPct)
        assertEquals(8, card?.hours?.single()?.h)
        assertEquals(0, card?.hours?.single()?.rainPct)
        assertEquals("גשם", weatherGlyph(card?.now?.code).label)
    }

    @Test
    fun firestoreValueWrappersAndDayList() {
        val card = parseWeather(
            mapOf(
                "place" to "חיפה",
                "hours" to listOf(
                    mapOf(
                        "h" to mapOf("integerValue" to "8"),
                        "code" to mapOf("integerValue" to "1"),
                        "temp" to mapOf("doubleValue" to 19.5),
                        "rain_pct" to mapOf("integerValue" to "12"),
                    ),
                ),
                "days" to listOf(
                    mapOf("date" to "2026-12-02", "code" to 3, "max" to 22, "min" to 14, "rain_pct" to 5),
                    mapOf("date" to "not-a-date", "code" to 0, "max" to 1, "min" to 0),
                ),
            ),
        )
        assertEquals(8, card?.hours?.single()?.h)
        assertEquals(19.5, card?.hours?.single()?.temp)
        assertEquals(12, card?.hours?.single()?.rainPct)
        assertEquals(listOf("2026-12-02"), card?.days?.map { it.date })
        val today = LocalDate.of(2026, 12, 2)
        assertEquals("היום", forecastDayLabel("2026-12-02", today))
        assertEquals("מחר", forecastDayLabel("2026-12-03", today))
        assertEquals("יום שישי", forecastDayLabel("2026-12-04", today))
        assertNull(forecastDayLabel("02-12-2026", today))
    }

    @Test
    fun cacheRoundTripKeepsHoursAndDays() {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        val payload = CacheFile(
            savedAt = 1L,
            messages = listOf(
                ChatMessage(
                    id = "6udfTwZpyAdhcyBispcH",
                    botId = "groki",
                    publishedAt = 1L,
                    weather = WeatherCard(
                        place = "תל אביב",
                        hours = (8..23).map { hour ->
                            WeatherHour(h = hour, code = 2, temp = 18.0 + hour, rainPct = if (hour == 9) 20 else 0)
                        },
                        days = listOf(
                            WeatherDayForecast(date = "2026-12-03", code = 61, max = 21.0, min = 13.0, rainPct = 40),
                        ),
                    ),
                ),
            ),
        )
        val restored = json.decodeFromString<CacheFile>(json.encodeToString(payload))
        val weather = restored.messages.single().weather
        assertEquals((8..23).toList(), weather?.hours?.map { it.h })
        assertEquals(20, weather?.hours?.first { it.h == 9 }?.rainPct)
        assertEquals("2026-12-03", weather?.days?.single()?.date)
        assertEquals(61, weather?.days?.single()?.code)
        assertTrue(weather?.days?.single()?.max == 21.0)
        assertTrue(weather?.days?.single()?.hours?.isEmpty() == true)
        assertNull(weather?.hours?.first()?.mm)
    }

    @Test
    fun dayHoursCarryRainMillimetres() {
        val card = parseWeather(
            mapOf(
                "place" to "תל אביב",
                "hours" to listOf(
                    mapOf("h" to 8, "code" to 61, "temp" to 16.0, "rain_pct" to 30, "mm" to 1L),
                ),
                "days" to listOf(
                    mapOf(
                        "date" to "2026-12-02",
                        "code" to 61,
                        "max" to 20,
                        "min" to 12,
                        "rain_pct" to 40,
                        "hours" to (0..23).map { hour ->
                            mapOf(
                                "h" to hour,
                                "code" to 61,
                                "temp" to 12.0 + hour,
                                "rain_pct" to 10,
                                "mm" to if (hour == 3) 1.0 else 0.4,
                            )
                        },
                    ),
                ),
            ),
        )
        assertEquals(1.0, card?.hours?.single()?.mm)
        val day = card?.days?.single()
        assertEquals((0..23).toList(), day?.hours?.map { it.h })
        assertEquals(1.0, day?.hours?.first { it.h == 3 }?.mm)
        assertEquals(0.4, day?.hours?.first { it.h == 4 }?.mm)
        assertEquals(10, day?.hours?.first()?.rainPct)
    }

    @Test
    fun oldPayloadOmitsDayHoursAndMillimetres() {
        val card = parseWeather(
            mapOf(
                "place" to "חיפה",
                "hours" to listOf(mapOf("h" to 9, "code" to 1, "temp" to 16, "rain_pct" to 0)),
                "days" to listOf(
                    mapOf("date" to "2026-12-03", "code" to 3, "max" to 19, "min" to 11, "rain_pct" to 8),
                ),
            ),
        )
        assertNull(card?.hours?.single()?.mm)
        assertEquals(emptyList<WeatherHour>(), card?.days?.single()?.hours)
        assertEquals(19.0, card?.days?.single()?.max)
        assertEquals(8, card?.days?.single()?.rainPct)
    }
}
