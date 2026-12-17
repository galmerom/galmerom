package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.WeatherCard
import com.galmerom.karmielnow.domain.WeatherDayForecast
import com.galmerom.karmielnow.domain.WeatherHour
import com.galmerom.karmielnow.domain.rainHourRangeLines
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RainHourRangesTest {
    @Test
    fun todayRainSpanInLines() {
        val zone = JERUSALEM
        val today = LocalDate.of(2026, 6, 10)
        val now = today.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val tomorrow = today.plusDays(1).toString()
        val card = WeatherCard(
            hours = listOf(
                WeatherHour(h = 14, rainPct = 80),
                WeatherHour(h = 15, rainPct = 70),
            ),
            days = listOf(
                WeatherDayForecast(
                    date = tomorrow,
                    hours = listOf(WeatherHour(h = 10, code = 61)),
                ),
            ),
        )
        val lines = rainHourRangeLines(card, now)
        assertTrue(lines.any { it.startsWith("היום:") && it.contains("14:00") })
        assertTrue(lines.any { it.startsWith("מחר:") })
    }

    @Test
    fun noRainReturnsEmpty() {
        val zone = JERUSALEM
        val now = LocalDate.of(2026, 1, 1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val card = WeatherCard(hours = listOf(WeatherHour(h = 13, rainPct = 0)))
        assertTrue(rainHourRangeLines(card, now).isEmpty())
    }
}