package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.clampRainPct
import com.galmerom.botbekalut.domain.formatHour
import com.galmerom.botbekalut.domain.parseWeather
import com.galmerom.botbekalut.domain.weatherGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
}
