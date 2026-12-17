package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.mergeDuplicateTours
import com.galmerom.karmielnow.domain.parseTour
import com.galmerom.karmielnow.domain.parseTrail
import com.galmerom.karmielnow.domain.tourSlots
import com.galmerom.karmielnow.domain.tourWhenLabel
import com.galmerom.karmielnow.domain.toursForScreen
import com.galmerom.karmielnow.ui.DEFAULT_TRUCK_RADIUS_KM
import com.galmerom.karmielnow.ui.getawayMenu
import com.galmerom.karmielnow.ui.homeIconRows
import com.galmerom.karmielnow.ui.toggleExpanded
import com.galmerom.karmielnow.ui.sanitizeTruckRadius
import com.galmerom.karmielnow.ui.truckRadiusKm
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Kn104Test {
    @Test
    fun homeOrderAndHugimOnlyInsideGetaway() {
        assertEquals(
            listOf(
                listOf("מזג אוויר", "מסעדות", "חדשות"),
                listOf("אירועים", "מבצעים", "לאן יוצאים"),
                listOf("קולנוע", "פודטראקים", "דיווח לעירייה"),
                listOf("מידע", "תרופות", "חיפוש רופא"),
                listOf("פתוח בשבת", "פרוטוקולים"),
            ),
            homeIconRows().map { row -> row.map { it.label } },
        )
        assertTrue(homeIconRows().flatten().none { it.screen == "courses" || it.label == "חוגים" })
        assertEquals("courses", getawayMenu().last().screen)
        assertEquals("חוגים", getawayMenu().last().label)
        assertEquals(8, getawayMenu().size)
        assertEquals("out-leisure", getawayMenu()[5].screen)
        assertEquals("בילוי", getawayMenu()[5].label)
    }

    @Test
    fun expandToggleAddsThenRemoves() {
        assertEquals(setOf("a"), toggleExpanded(emptySet(), "a"))
        assertEquals(emptySet<String>(), toggleExpanded(setOf("a"), "a"))
        assertEquals(setOf("a", "b"), toggleExpanded(setOf("a"), "b"))
    }

    @Test
    fun tourAndTrailReadImageUrl() {
        val tour = parseTour("tu", mapOf("title" to "סיור", "image_url" to "https://img.example/tour.jpg"))
        val trail = parseTrail("tr", mapOf("name" to "נחל", "image_url" to "https://img.example/trail.jpg"))
        assertEquals("https://img.example/tour.jpg", tour?.imageUrl)
        assertEquals("https://img.example/trail.jpg", trail?.imageUrl)
        assertEquals("", parseTour("plain", mapOf("title" to "בלי תמונה"))?.imageUrl)
    }

    @Test
    fun tourDatesParseSortAndFallBackToSingleStart() {
        val parsed = parseTour(
            "d",
            mapOf(
                "title" to "סיור",
                "dates" to listOf(
                    mapOf("date" to "2026-12-13", "time" to "09:30"),
                    mapOf("date" to "2026-12-11"),
                ),
            ),
        )!!
        assertEquals(
            listOf(LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 13)),
            parsed.dates.map { java.time.Instant.ofEpochMilli(it.at).atZone(JERUSALEM).toLocalDate() },
        )
        assertEquals("", parsed.dates[0].time)
        assertEquals("09:30", parsed.dates[1].time)

        val start = LocalDateTime.of(2026, 12, 20, 18, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        val single = parseTour("o", mapOf("title" to "אחד", "start_at" to start))!!
        assertTrue(single.dates.isEmpty())
        assertEquals("18:00", tourSlots(single).single().time)
        val noTime = parseTour("n", mapOf("title" to "בלי שעה", "start_at" to start, "time_known" to false))!!
        assertEquals("", tourSlots(noTime).single().time)
    }

    @Test
    fun threeTourDocsWithTheSameTitleAndVenueBecomeOneCard() {
        fun doc(id: String, date: String) = parseTour(
            id,
            mapOf(
                "title" to "סיור בכרם",
                "venue" to "יקב",
                "dates" to listOf(mapOf("date" to date, "time" to "10:00")),
            ),
        )!!
        val merged = mergeDuplicateTours(
            listOf(doc("a", "2026-12-13"), doc("b", "2026-12-11"), doc("c", "2026-12-12")),
        )
        assertEquals(1, merged.size)
        assertEquals(3, merged[0].dates.size)
        assertEquals("11–13 בדצמבר", tourWhenLabel(merged[0]))

        val otherVenue = parseTour(
            "z",
            mapOf(
                "title" to "סיור בכרם",
                "venue" to "אחר",
                "dates" to listOf(mapOf("date" to "2026-12-11", "time" to "10:00")),
            ),
        )!!
        assertEquals(2, mergeDuplicateTours(merged + otherVenue).size)

        val now = LocalDate.of(2026, 12, 8).atStartOfDay(JERUSALEM).toInstant().toEpochMilli()
        val past = parseTour(
            "old",
            mapOf(
                "title" to "סיור שעבר",
                "venue" to "יקב",
                "dates" to listOf(mapOf("date" to "2026-12-01", "time" to "10:00")),
            ),
        )!!
        val soon = doc("soon", "2026-12-11")
        val later = parseTour(
            "later",
            mapOf(
                "title" to "סיור אחר",
                "venue" to "מוזיאון",
                "dates" to listOf(mapOf("date" to "2026-12-20", "time" to "10:00")),
            ),
        )!!
        val shown = toursForScreen(listOf(later, past, soon), "", "", now)
        assertEquals(listOf("soon", "later"), shown.map { it.id })
        assertTrue(shown.first().dates.none { java.time.Instant.ofEpochMilli(it.at).atZone(JERUSALEM).toLocalDate().dayOfMonth == 1 })
    }

    @Test
    fun truckRadiusDefaultsToTenKilometres() {
        assertEquals(10, DEFAULT_TRUCK_RADIUS_KM)
        assertEquals(10, truckRadiusKm(10).toInt())
        assertEquals(25, truckRadiusKm(25).toInt())
        assertEquals(40, truckRadiusKm(40).toInt())
        assertEquals(10, truckRadiusKm(0).toInt())
        assertEquals(10, sanitizeTruckRadius(7))
    }
}
