package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.computeWeekElapsedPercent
import com.galmerom.botbekalut.domain.mostRecentThursdayNine
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
class WeekProgressTest {
    private val zone = ZoneId.of("Asia/Jerusalem")

    @Test
    fun thursdayNineIsZeroPercent() {
        val thu = thursdayAt(2024, 6, 13, 9, 0)
        assertEquals(0, computeWeekElapsedPercent(thu))
    }

    @Test
    fun thursdayEightFiftyNineIsOneHundredPercent() {
        val thu = thursdayAt(2024, 6, 13, 8, 59)
        assertEquals(100, computeWeekElapsedPercent(thu))
    }

    @Test
    fun sundayFourteenIsFortySixPercent() {
        // Week starting Thu 2024-06-13 09:00; Sun 2024-06-16 14:00 is 77 hours later
        val sun = ZonedDateTime.of(LocalDate.of(2024, 6, 16), LocalTime.of(14, 0), zone)
        assertEquals(46, computeWeekElapsedPercent(sun))
    }

    @Test
    fun weekCrossingDstStillUsesElapsedTimelineMinutes() {
        val ny = ZoneId.of("America/New_York")
        val weekStart = ZonedDateTime.of(LocalDate.of(2024, 3, 7), LocalTime.of(9, 0), ny)
        val afterSpringForward = weekStart.plusHours(50)
        assertEquals(30, computeWeekElapsedPercent(afterSpringForward))
        val almostNewWeek = ZonedDateTime.of(LocalDate.of(2024, 3, 14), LocalTime.of(8, 59), ny)
        val minutes = ChronoUnit.MINUTES.between(mostRecentThursdayNine(almostNewWeek), almostNewWeek)
        val expectedEnd = (minutes / (168.0 * 60.0) * 100.0).roundToInt().coerceIn(0, 100)
        assertEquals(expectedEnd, computeWeekElapsedPercent(almostNewWeek))
        assertTrue(expectedEnd >= 99)
    }

    private fun thursdayAt(year: Int, month: Int, day: Int, hour: Int, minute: Int): ZonedDateTime {
        var date = LocalDate.of(year, month, day)
        while (date.dayOfWeek != DayOfWeek.THURSDAY) {
            date = date.plusDays(1)
        }
        return ZonedDateTime.of(date, LocalTime.of(hour, minute), zone)
    }
}