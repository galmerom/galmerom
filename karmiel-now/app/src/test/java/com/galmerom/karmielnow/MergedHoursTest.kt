package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.TimeRange
import com.galmerom.karmielnow.domain.mergedHoursLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MergedHoursTest {
    @Test
    fun sameHoursAllWeek() {
        val hours = mapOf(
            "sun" to listOf(TimeRange("09:00", "22:00")),
            "mon" to listOf(TimeRange("09:00", "22:00")),
            "tue" to listOf(TimeRange("09:00", "22:00")),
            "wed" to listOf(TimeRange("09:00", "22:00")),
            "thu" to listOf(TimeRange("09:00", "22:00")),
            "fri" to listOf(TimeRange("09:00", "22:00")),
            "sat" to listOf(TimeRange("09:00", "22:00")),
        )
        val place = Place(id = "p", name = "X", kind = "restaurant", hours = hours)
        val lines = mergedHoursLines(place)
        assertEquals(1, lines.size)
        assertTrue(lines.first().contains("כל השבוע"))
    }

    @Test
    fun weekdayAndSaturdaySplit() {
        val hours = mapOf(
            "sun" to listOf(TimeRange("10:00", "23:00")),
            "mon" to listOf(TimeRange("10:00", "23:00")),
            "tue" to listOf(TimeRange("10:00", "23:00")),
            "wed" to listOf(TimeRange("10:00", "23:00")),
            "thu" to listOf(TimeRange("10:00", "23:00")),
            "fri" to listOf(TimeRange("10:00", "23:00")),
            "sat" to listOf(TimeRange("11:00", "18:00")),
        )
        val place = Place(id = "p", name = "Y", kind = "cafe", hours = hours)
        val lines = mergedHoursLines(place)
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("ימים א-ו"))
        assertTrue(lines[1].contains("שבת"))
    }

    @Test
    fun closedSaturdayNote() {
        val hours = mapOf(
            "sun" to listOf(TimeRange("09:00", "17:00")),
            "mon" to listOf(TimeRange("09:00", "17:00")),
            "tue" to listOf(TimeRange("09:00", "17:00")),
            "wed" to listOf(TimeRange("09:00", "17:00")),
            "thu" to listOf(TimeRange("09:00", "17:00")),
            "fri" to listOf(TimeRange("09:00", "14:00")),
        )
        val place = Place(id = "p", name = "Z", kind = "restaurant", hours = hours)
        val lines = mergedHoursLines(place)
        assertTrue(lines.any { it.contains("לא פתוח בשבת") })
    }
}