package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.TimeRange
import com.galmerom.karmielnow.domain.isOpenAt
import com.galmerom.karmielnow.domain.parseWeeklyHours
import com.galmerom.karmielnow.domain.parsePlace
import com.galmerom.karmielnow.domain.menuSourceLabel
import com.galmerom.karmielnow.domain.orderProviderLabel
import com.galmerom.karmielnow.domain.parseTruck
import com.galmerom.karmielnow.domain.placeVisible
import com.galmerom.karmielnow.domain.truckIsNew
import com.galmerom.karmielnow.domain.truckStatusLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun parsesMenuFieldsAndLeavesOldPlacesUntouched() {
        val place = parsePlace(
            "m",
            mapOf(
                "name" to "מסעדה",
                "menu_source" to "gmaps",
                "menu_text" to "מרק",
                "menu_url" to "https://example.com/menu",
                "menu_items" to listOf(
                    mapOf("section" to "ראשונות", "name" to "מרק עדשים", "price" to 32, "desc" to "חם"),
                    mapOf("name" to "סלט", "price" to 28.5),
                    mapOf("section" to "בלי שם"),
                ),
                "order_links" to listOf(
                    mapOf("provider" to "wolt", "url" to "https://wolt.com/he/isr/karmiel/x"),
                    mapOf("provider" to "10bis", "url" to "https://www.10bis.co.il/next/restaurants/menu/1"),
                    mapOf("provider" to "other", "url" to "https://example.com"),
                ),
            ),
        )
        assertEquals("gmaps", place?.menuSource)
        assertEquals("מרק", place?.menuText)
        assertEquals(2, place?.menuItems?.size)
        assertEquals("ראשונות", place?.menuItems?.first()?.section)
        assertEquals(32.0, place?.menuItems?.first()?.price)
        assertNull(place?.menuItems?.get(1)?.section)
        assertEquals(28.5, place?.menuItems?.get(1)?.price)
        assertEquals(listOf("wolt", "10bis", "other"), place?.orderLinks?.map { it.provider })
        val old = parsePlace("old", mapOf("name" to "ישן"))
        assertNull(old?.menuSource)
        assertEquals(emptyList<Any>(), old?.menuItems)
        assertEquals(emptyList<Any>(), old?.orderLinks)
        val delivery = parsePlace(
            "d",
            mapOf("name" to "משלוח", "menu_source" to "delivery", "menu_provider" to "mishlohim"),
        )
        assertEquals("delivery", delivery?.menuSource)
        assertEquals("mishlohim", delivery?.menuProvider)
        assertEquals("social", parsePlace("s", mapOf("name" to "רשת", "menu_source" to "social"))?.menuSource)
    }

    @Test
    fun orderProviderLabels() {
        assertEquals("Wolt", orderProviderLabel("wolt"))
        assertEquals("Wolt", orderProviderLabel("Wolt"))
        assertEquals("משלוחים", orderProviderLabel("mishlohim"))
        assertEquals("הזמנה", orderProviderLabel("plweb"))
        assertEquals("הזמנה", orderProviderLabel("hopa"))
        assertEquals("הזמנה", orderProviderLabel("shopix"))
        assertEquals("הזמנה", orderProviderLabel("herokuapp"))
        assertEquals("הזמנה", orderProviderLabel("something-else"))
        assertEquals("הזמנה", orderProviderLabel(""))
        assertEquals("תן ביס", orderProviderLabel("10bis"))
        assertEquals("הזמנה אונליין", orderProviderLabel("uppsale"))
        assertEquals("תמונה", menuSourceLabel("photo"))
    }

    @Test
    fun truckHoursAndNewMarker() {
        val open = Instant.parse("2026-12-02T19:30:00Z")
        val closed = Instant.parse("2026-12-02T14:30:00Z")
        val hours = mapOf("wed" to listOf(TimeRange("20:00", "02:00")))
        assertEquals("שעות לא ידועות", truckStatusLabel(null, open))
        assertEquals("פתוח", truckStatusLabel(hours, open))
        assertEquals("סגור", truckStatusLabel(hours, closed))
        assertEquals("סגור", truckStatusLabel(emptyMap<String, List<TimeRange>>(), open))
        assertTrue(truckIsNew(200L, 100L))
        assertFalse(truckIsNew(100L, 100L))
        assertFalse(truckIsNew(50L, 100L))
        assertFalse(truckIsNew(null, 0L))
        assertNull(parseTruck("t", mapOf("name" to "עגלה"))?.hours)
        val known = parseTruck(
            "t",
            mapOf("name" to "עגלה", "hours" to mapOf("sat" to listOf(listOf("10:00", "14:00")))),
        )
        assertEquals("10:00", known?.hours?.get("sat")?.single()?.open)
    }
}
