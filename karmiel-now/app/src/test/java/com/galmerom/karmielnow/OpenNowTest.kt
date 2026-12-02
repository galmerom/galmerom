package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.TimeRange
import com.galmerom.karmielnow.domain.isOpenAt
import com.galmerom.karmielnow.domain.parseWeeklyHours
import com.galmerom.karmielnow.domain.parsePlace
import com.galmerom.karmielnow.domain.placeVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class OpenNowTest {
    @Test
    fun sameDayRangeAndOvernightSpill() {
        val place = Place(
            id = "p",
            name = "מקום",
            kind = "bar",
            hours = mapOf(
                "wed" to listOf(TimeRange("20:00", "02:00"), TimeRange("12:00", "15:00")),
            ),
        )
        assertTrue(isOpenAt(place, Instant.parse("2026-12-02T19:30:00Z")))
        assertTrue(isOpenAt(place, Instant.parse("2026-12-02T10:30:00Z")))
        assertFalse(isOpenAt(place, Instant.parse("2026-12-02T14:30:00Z")))
        assertTrue(isOpenAt(place, Instant.parse("2026-12-02T23:30:00Z")))
        assertFalse(isOpenAt(place, Instant.parse("2026-12-03T01:00:00Z")))
        assertFalse(isOpenAt(place, Instant.parse("2026-12-03T00:00:00Z")))
    }

    @Test
    fun missingHoursAreClosed() {
        val place = Place(id = "p", name = "סגור", kind = "cafe")
        assertFalse(isOpenAt(place, Instant.parse("2026-12-02T10:00:00Z")))
    }

    @Test
    fun parsesHoursAndExpiry() {
        val place = parsePlace(
            "abc",
            mapOf(
                "name" to "קפה",
                "kind" to "cafe",
                "price_level" to 2,
                "open_shabbat" to true,
                "hours" to mapOf("fri" to listOf(listOf("08:00", "14:00"))),
                "last_seen" to Instant.parse("2026-12-01T00:00:00Z").toEpochMilli(),
                "expire_at" to "2026-12-31T00:00:00Z",
            ),
        )
        assertEquals("cafe", place?.kind)
        assertEquals(listOf(TimeRange("08:00", "14:00")), place?.hours?.get("fri"))
        assertTrue(place?.openShabbat == true)
        assertTrue(placeVisible(place!!, Instant.parse("2026-12-02T00:00:00Z").toEpochMilli()))
        assertFalse(placeVisible(place, Instant.parse("2027-01-01T00:00:00Z").toEpochMilli()))
        assertEquals(emptyMap<String, List<TimeRange>>(), parseWeeklyHours(mapOf("monday" to listOf(listOf("09:00", "10:00")))))
    }
}
