package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.compactHebrewDateRanges
import com.galmerom.karmielnow.domain.compactHebrewDateRangesFromMillis
import com.galmerom.karmielnow.domain.JERUSALEM
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HebrewDateRangesTest {
  private val zone: ZoneId = JERUSALEM

    @Test
    fun mergesConsecutiveDaysSameMonth() {
        val dates = listOf(
            LocalDate.of(2026, 12, 14),
            LocalDate.of(2026, 12, 15),
            LocalDate.of(2026, 12, 16),
            LocalDate.of(2026, 12, 21),
        )
        assertEquals("14–16 בדצמבר, 21 בדצמבר", compactHebrewDateRanges(dates))
    }

    @Test
    fun singleDay() {
        val at = LocalDate.of(2026, 3, 5).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals("5 במרץ", compactHebrewDateRangesFromMillis(listOf(at)))
    }

    @Test
    fun emptyMoments() {
        assertEquals("", compactHebrewDateRangesFromMillis(emptyList()))
    }
}