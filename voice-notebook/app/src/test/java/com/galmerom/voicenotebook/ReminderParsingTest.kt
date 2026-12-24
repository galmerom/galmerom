package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.domain.DayPart
import com.galmerom.voicenotebook.domain.Recurrence
import com.galmerom.voicenotebook.domain.RelativeUnit
import com.galmerom.voicenotebook.domain.ReminderKind
import com.galmerom.voicenotebook.domain.ReminderParsing
import com.galmerom.voicenotebook.domain.ResolvedReminder
import com.galmerom.voicenotebook.domain.SpokenWhen
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderParsingTest {
    private val morning = OffsetDateTime.parse("2026-12-02T10:15:00+02:00").toInstant()

    @Test
    fun timeWithoutADayUsesTheNextOccurrence() {
        val later = resolved(SpokenWhen(time = LocalTime.of(20, 0)), morning)
        assertEquals(instant("2026-12-02T20:00:00+02:00"), later.fireAt)
        assertFalse(later.immediate)
        val earlier = resolved(SpokenWhen(time = LocalTime.of(8, 0)), morning)
        assertEquals(instant("2026-12-03T08:00:00+02:00"), earlier.fireAt)
    }

    @Test
    fun ambiguousHourPicksTheNearestFuture() {
        val afternoon = resolved(SpokenWhen(ambiguousHour = 8), morning)
        assertEquals(instant("2026-12-02T20:00:00+02:00"), afternoon.fireAt)
        val night = OffsetDateTime.parse("2026-12-02T21:00:00+02:00").toInstant()
        val nextMorning = resolved(SpokenWhen(ambiguousHour = 8), night)
        assertEquals(instant("2026-12-03T08:00:00+02:00"), nextMorning.fireAt)
    }

    @Test
    fun relativeAndDayParts() {
        val relative = resolved(
            SpokenWhen(relativeAmount = 90, relativeUnit = RelativeUnit.MINUTES),
            morning,
        )
        assertEquals(instant("2026-12-02T11:45:00+02:00"), relative.fireAt)
        val evening = resolved(SpokenWhen(dayPart = DayPart.EVENING), morning)
        assertEquals(instant("2026-12-02T20:00:00+02:00"), evening.fireAt)
        val passedMorning = resolved(SpokenWhen(dayPart = DayPart.MORNING), morning)
        assertEquals(instant("2026-12-03T08:00:00+02:00"), passedMorning.fireAt)
    }

    @Test
    fun todayAlreadyPassedFiresImmediately() {
        val resolved = resolved(
            SpokenWhen(time = LocalTime.of(8, 0), saidToday = true, kind = ReminderKind.RING),
            morning,
        )
        assertTrue(resolved.immediate)
        assertEquals(morning, resolved.fireAt)
    }

    @Test
    fun recurrenceAndQuietHours() {
        val daily = ReminderParsing.nextAfter(instant("2026-12-02T20:00:00+02:00"), Recurrence("daily"))
        assertEquals(instant("2026-12-03T20:00:00+02:00"), daily)
        val weekly = ReminderParsing.nextAfter(
            instant("2026-12-02T20:00:00+02:00"),
            Recurrence("weekly", days = listOf(1)),
        )
        assertEquals(instant("2026-12-07T20:00:00+02:00"), weekly)
        assertTrue(ReminderParsing.inQuietHours(LocalTime.of(23, 0), LocalTime.of(22, 0), LocalTime.of(8, 0)))
        assertTrue(ReminderParsing.inQuietHours(LocalTime.of(7, 0), LocalTime.of(22, 0), LocalTime.of(8, 0)))
        assertFalse(ReminderParsing.inQuietHours(LocalTime.of(8, 0), LocalTime.of(22, 0), LocalTime.of(8, 0)))
        assertFalse(ReminderParsing.inQuietHours(LocalTime.of(21, 0), LocalTime.of(22, 0), LocalTime.of(8, 0)))
    }

    @Test
    fun parseClockTimeAcceptsTolerantForms() {
        val cases = mapOf(
            "4:00" to LocalTime.of(4, 0),
            "16:00" to LocalTime.of(16, 0),
            "9:30" to LocalTime.of(9, 30),
            "04:00" to LocalTime.of(4, 0),
            "4:00:30" to LocalTime.of(4, 0, 30),
            "16:00:05" to LocalTime.of(16, 0, 5),
            "  16:00  " to LocalTime.of(16, 0),
            "ב16:00" to LocalTime.of(16, 0),
            "ב-9:30" to LocalTime.of(9, 30),
            "ב־4:00" to LocalTime.of(4, 0),
            "בשעה 16:00" to LocalTime.of(16, 0),
            "בשעה16:00" to LocalTime.of(16, 0),
            "ל־4:00" to LocalTime.of(4, 0),
            "16.00" to LocalTime.of(16, 0),
            "9.30" to LocalTime.of(9, 30),
            "4:00 בערב" to LocalTime.of(16, 0),
            "4:00 בבוקר" to LocalTime.of(4, 0),
        )
        for ((raw, expected) in cases) {
            assertEquals(raw, expected, ReminderParsing.parseClockTime(raw))
        }
    }

    @Test
    fun parseClockTimeRejectsImpossibleAndGarbage() {
        for (raw in listOf("25:00", "4:75", "4:00:75", "24:00", "abc", "", "   ", "16.5", "16", "16:", ":00", "16:00x")) {
            assertNull(raw, ReminderParsing.parseClockTime(raw))
        }
        assertNull(ReminderParsing.parseClockTime(null))
    }

    @Test
    fun singleDigitHourSchedulesInTheFutureNotImmediately() {
        // 4:00 and 9:30 already passed at 10:15, so they land tomorrow;
        // 16:00 is still ahead today. None of them may fire immediately.
        val four = resolvedFromJson("""[{"time":"4:00"}]""", morning)
        assertEquals(instant("2026-12-03T04:00:00+02:00"), four.fireAt)
        assertFalse(four.immediate)
        assertTrue(four.fireAt.isAfter(morning))

        val sixteen = resolvedFromJson("""[{"time":"16:00"}]""", morning)
        assertEquals(instant("2026-12-02T16:00:00+02:00"), sixteen.fireAt)
        assertFalse(sixteen.immediate)
        assertTrue(sixteen.fireAt.isAfter(morning))

        val nineThirty = resolvedFromJson("""[{"time":"9:30"}]""", morning)
        assertEquals(instant("2026-12-03T09:30:00+02:00"), nineThirty.fireAt)
        assertFalse(nineThirty.immediate)
        assertTrue(nineThirty.fireAt.isAfter(morning))

        val early = OffsetDateTime.parse("2026-12-02T03:00:00+02:00").toInstant()
        val fourToday = resolvedFromJson("""[{"time":"4:00"}]""", early)
        assertEquals(instant("2026-12-02T04:00:00+02:00"), fourToday.fireAt)
        assertFalse(fourToday.immediate)
    }

    @Test
    fun hebrewPrefixAndDotSeparatorScheduleInTheFuture() {
        val prefixed = resolvedFromJson("""[{"time":"ב16:00"}]""", morning)
        assertEquals(instant("2026-12-02T16:00:00+02:00"), prefixed.fireAt)
        assertFalse(prefixed.immediate)

        val dotted = resolvedFromJson("""[{"time":"16.00"}]""", morning)
        assertEquals(instant("2026-12-02T16:00:00+02:00"), dotted.fireAt)
        assertFalse(dotted.immediate)
    }

    @Test
    fun unparseableTimeIsAFailureNeverImmediate() {
        // Every one of these must produce the «לא הצלחתי לקבוע תזכורת» outcome
        // (resolve returns null), never an immediate reminder.
        val payloads = listOf(
            """[{"time":"abc"}]""",
            """[{"time":"25:00"}]""",
            """[{"time":"4:75"}]""",
            """[{"time":""}]""",
            """[{}]""",
            """[{"date":"2026-12-03"}]""",
            """[{"said_today":"yes"}]""",
            """[{"kind":"ring","recurrence_type":"daily"}]""",
            """[{"at_iso_local":"2026-12-02T25:00"}]""",
            """[{"at_iso_local":"2026-12-03"}]""",
            """[{"date":"2026-13-01","time":"16:00"}]""",
            """[{"date":"2026-12-01","time":"16:00"}]""",
            """[{"relative_amount":10,"relative_unit":"none"}]""",
        )
        for (payload in payloads) {
            val spoken = ReminderParsing.parseList(Json.parseToJsonElement(payload).jsonArray)
            assertEquals(payload, 1, spoken.size)
            assertNull(payload, ReminderParsing.resolve(spoken.single(), morning))
        }
        assertNull(ReminderParsing.resolve(SpokenWhen(), morning))
        assertNull(ReminderParsing.resolve(SpokenWhen(unparseable = true), morning))
        assertNull(
            ReminderParsing.resolve(
                SpokenWhen(date = LocalDate.of(2026, 12, 1), time = LocalTime.of(16, 0)),
                morning,
            ),
        )
    }

    @Test
    fun explicitNowIsTheOnlyNoClockImmediateCase() {
        val hebrewNow = resolvedFromJson("""[{"time":"עכשיו"}]""", morning)
        assertTrue(hebrewNow.immediate)
        assertEquals(morning, hebrewNow.fireAt)

        val direct = resolved(SpokenWhen(explicitNow = true), morning)
        assertTrue(direct.immediate)
        assertEquals(morning, direct.fireAt)
    }

    @Test
    fun atIsoLocalUsesTolerantParsing() {
        val naive = resolvedFromJson("""[{"at_iso_local":"2026-12-02T16:00"}]""", morning)
        assertEquals(instant("2026-12-02T16:00:00+02:00"), naive.fireAt)
        assertFalse(naive.immediate)

        val singleDigit = resolvedFromJson("""[{"at_iso_local":"2026-12-03T4:00"}]""", morning)
        assertEquals(instant("2026-12-03T04:00:00+02:00"), singleDigit.fireAt)
        assertFalse(singleDigit.immediate)

        val spaced = resolvedFromJson("""[{"at_iso_local":"2026-12-03 9:30"}]""", morning)
        assertEquals(instant("2026-12-03T09:30:00+02:00"), spaced.fireAt)
        assertFalse(spaced.immediate)

        val offset = resolvedFromJson("""[{"at_iso_local":"2026-12-02T16:00:00+02:00"}]""", morning)
        assertEquals(instant("2026-12-02T16:00:00+02:00"), offset.fireAt)
        assertFalse(offset.immediate)

        val offsetSingleDigit = resolvedFromJson("""[{"at_iso_local":"2026-12-03T4:00+02:00"}]""", morning)
        assertEquals(instant("2026-12-03T04:00:00+02:00"), offsetSingleDigit.fireAt)
        assertFalse(offsetSingleDigit.immediate)
    }

    @Test
    fun confirmationTextSaysTodayTomorrowOrDate() {
        assertEquals(
            "נקבעה תזכורת להיום 16:00",
            ReminderParsing.confirmationText(instant("2026-12-02T16:00:00+02:00"), morning),
        )
        assertEquals(
            "נקבעה תזכורת למחר 04:00",
            ReminderParsing.confirmationText(instant("2026-12-03T04:00:00+02:00"), morning),
        )
        assertEquals(
            "נקבעה תזכורת ל-5.12.2026 16:00",
            ReminderParsing.confirmationText(instant("2026-12-05T16:00:00+02:00"), morning),
        )
    }

    private fun resolved(spoken: SpokenWhen, now: Instant): ResolvedReminder {
        val result = ReminderParsing.resolve(spoken, now)
        assertNotNull(result)
        return result!!
    }

    private fun resolvedFromJson(payload: String, now: Instant): ResolvedReminder {
        val spoken = ReminderParsing.parseList(Json.parseToJsonElement(payload).jsonArray)
        assertEquals(payload, 1, spoken.size)
        return resolved(spoken.single(), now)
    }

    private fun instant(text: String): Instant = OffsetDateTime.parse(text).toInstant()
}
