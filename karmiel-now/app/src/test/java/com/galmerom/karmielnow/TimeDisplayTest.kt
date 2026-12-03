package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.MENU_FRESH_MS
import com.galmerom.karmielnow.domain.formatClock
import com.galmerom.karmielnow.domain.formatDate
import com.galmerom.karmielnow.domain.formatEventWhen
import com.galmerom.karmielnow.domain.formatFeedStamp
import com.galmerom.karmielnow.domain.freshnessLabel
import com.galmerom.karmielnow.domain.hebrewWeekday
import com.galmerom.karmielnow.domain.menuUpdatedLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TimeDisplayTest {
    @Test
    fun jerusalemWallClockNotUtc() {
        val winter = Instant.parse("2026-12-02T10:00:00Z").toEpochMilli()
        val summer = Instant.parse("2026-07-02T10:00:00Z").toEpochMilli()
        assertEquals("12:00", formatClock(winter, JERUSALEM))
        assertEquals("13:00", formatClock(summer, JERUSALEM))
        assertEquals("12:00", formatFeedStamp(winter, now = winter))
        val yesterday = Instant.parse("2026-12-01T10:00:00Z").toEpochMilli()
        assertEquals("12:00  ·  1.12", formatFeedStamp(yesterday, now = winter))
    }

    @Test
    fun eventStampUsesHebrewWeekdayAndJerusalemTime() {
        val winter = Instant.parse("2026-12-02T18:30:00Z").toEpochMilli()
        assertEquals("יום רביעי", hebrewWeekday(LocalDate.of(2026, 12, 2)))
        assertEquals("יום רביעי, 2.12 · 20:30", formatEventWhen(winter))
        val summer = Instant.parse("2026-07-02T18:30:00Z").toEpochMilli()
        assertEquals("יום חמישי, 2.7 · 21:30", formatEventWhen(summer))
    }

    @Test
    fun freshnessPhrases() {
        val now = Instant.parse("2026-12-02T10:00:00Z").toEpochMilli()
        assertEquals("אין עדכון", freshnessLabel(null, now))
        assertEquals("עודכן עכשיו", freshnessLabel(now - 10_000, now))
        assertEquals("עודכן לפני דקה", freshnessLabel(now - 60_000, now))
        assertEquals("עודכן לפני 5 דקות", freshnessLabel(now - 5 * 60_000, now))
        assertEquals("עודכן לפני שעה", freshnessLabel(now - 3_600_000, now))
        assertEquals("עודכן לפני 3 שעות", freshnessLabel(now - 3 * 3_600_000, now))
    }

    @Test
    fun menuUpdatedLabelIsJerusalemDateWithoutAClock() {
        val checked = Instant.parse("2026-12-02T10:00:00Z").toEpochMilli()
        assertEquals("02.12.2026", formatDate(checked))
        assertEquals("תפריט עודכן 02.12.2026", menuUpdatedLabel(checked, checked + 3_600_000))
        assertNull(menuUpdatedLabel(null, checked))
        assertNull(menuUpdatedLabel(checked, checked + MENU_FRESH_MS + 1))
    }
}
