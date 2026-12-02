package com.galmerom.voicenotebook.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderTimesTest {
    private val zone: ZoneId = ZoneId.of("Asia/Jerusalem")

    @Test
    fun shortcutsUseLocalClock() {
        val evening = ZonedDateTime.of(2026, 1, 15, 19, 30, 0, 0, zone)
        assertEquals(local(2026, 1, 15, 20, 30), ReminderTimes.inOneHour(evening))
        assertEquals(local(2026, 1, 15, 20, 0), ReminderTimes.tonightAt20(evening))
        assertEquals(local(2026, 1, 16, 9, 0), ReminderTimes.tomorrowAt9(evening))
        assertEquals(local(2026, 1, 22, 19, 30), ReminderTimes.inOneWeek(evening))
    }

    @Test
    fun tonightRollsToTomorrowOnce20HasPassedIncludingExactly20() {
        val at20 = ZonedDateTime.of(2026, 1, 15, 20, 0, 0, 0, zone)
        val after = ZonedDateTime.of(2026, 1, 15, 21, 5, 0, 0, zone)
        assertEquals(local(2026, 1, 16, 20, 0), ReminderTimes.tonightAt20(at20))
        assertEquals(local(2026, 1, 16, 20, 0), ReminderTimes.tonightAt20(after))
    }

    @Test
    fun tomorrowIsTheNextCalendarMorningEvenAfterMidnight() {
        val early = ZonedDateTime.of(2026, 1, 15, 1, 15, 0, 0, zone)
        assertEquals(local(2026, 1, 16, 9, 0), ReminderTimes.tomorrowAt9(early))
    }

    @Test
    fun parsesOffsetAndLocalIso() {
        val offset = ReminderTimes.parseIso("2026-12-03T09:00:00+02:00", zone)
        assertEquals(Instant.parse("2026-12-03T07:00:00Z"), offset)
        val local = ReminderTimes.parseIso("2026-12-03T09:00:00", zone)
        assertEquals(
            ZonedDateTime.of(2026, 12, 3, 9, 0, 0, 0, zone).toInstant(),
            local,
        )
        assertNull(ReminderTimes.parseIso(null, zone))
        assertNull(ReminderTimes.parseIso("null", zone))
        assertNull(ReminderTimes.parseIso("מחר", zone))
    }

    private fun local(year: Int, month: Int, day: Int, hour: Int, minute: Int): ZonedDateTime =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone)
}
