package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.UserRole
import com.galmerom.karmielnow.domain.bloodDonationRelativeDay
import com.galmerom.karmielnow.ui.healthMenu
import com.galmerom.karmielnow.ui.homeIconRows
import com.galmerom.karmielnow.ui.infoMenuEntries
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 038 items 1, 2, 4, 9: home layout, «רפואה» menu, blood relative day, «מידע» order. */
class Kn108HomeTest {

    @Test
    fun familyHomeLayout() {
        assertEquals(
            listOf(
                listOf("מזג אוויר", "מסעדות", "חדשות"),
                listOf("אירועים", "מבצעים", "לאן יוצאים"),
                listOf("קולנוע", "פודטראקים", "דיווח לעירייה"),
                listOf("מידע", "פרוטוקולים", "רפואה"),
                listOf("פתוח בשבת"),
            ),
            homeIconRows(UserRole.FAMILY).map { row -> row.map { it.label } },
        )
        assertEquals(
            listOf(
                listOf("weather", "food", "news"),
                listOf("events", "deals", "getaway"),
                listOf("cinema", "trucks", "report"),
                listOf("info", "info-protocols", "health"),
                listOf("shabbat"),
            ),
            homeIconRows(UserRole.FAMILY).map { row -> row.map { it.screen } },
        )
    }

    @Test
    fun relativeHomeLayout() {
        assertEquals(
            listOf(
                listOf("מזג אוויר", "מסעדות", "חדשות"),
                listOf("אירועים", "פרוטוקולים", "לאן יוצאים"),
                listOf("קולנוע", "פודטראקים", "דיווח לעירייה"),
                listOf("מידע", "פתוח בשבת", "רפואה"),
            ),
            homeIconRows(UserRole.RELATIVE).map { row -> row.map { it.label } },
        )
        assertEquals(
            listOf(
                listOf("weather", "food", "news"),
                listOf("events", "info-protocols", "getaway"),
                listOf("cinema", "trucks", "report"),
                listOf("info", "shabbat", "health"),
            ),
            homeIconRows(UserRole.RELATIVE).map { row -> row.map { it.screen } },
        )
    }

    @Test
    fun homeLayoutsHaveNoDuplicateTilesAndNoDirectDoctorOrMedicineTiles() {
        for (role in UserRole.entries) {
            val screens = homeIconRows(role).flatten().map { it.screen }
            assertEquals(screens.size, screens.toSet().size)
            assertTrue("health" in screens)
            assertTrue("doctors" !in screens)
            assertTrue("medicines" !in screens)
            assertEquals(1, screens.count { it == "info-protocols" })
            assertEquals(1, screens.count { it == "shabbat" })
        }
    }

    @Test
    fun healthMenuOpensDoctorThenMedicineSearch() {
        assertEquals(
            listOf("doctors" to "חיפוש רופא", "medicines" to "חיפוש תרופות"),
            healthMenu().map { it.screen to it.label },
        )
    }

    @Test
    fun infoMenuBloodFirstAndYardWasteLast() {
        assertEquals(
            listOf(
                "blood" to "התרמת דם",
                "terem" to "טרם",
                "pharmacies" to "בתי מרקחת",
                "vet" to "וטרינר תורן",
                "shabbat" to "שבת וחג",
                "library" to "ספרייה",
                "yard" to "פינוי גזם",
            ),
            infoMenuEntries().map { it.screen to it.label },
        )
    }

    @Test
    fun bloodRelativeDayTodayTomorrowAndBoundaries() {
        // 2026-12-22 is a Tuesday.
        val today = LocalDate.of(2026, 12, 22)
        assertEquals("היום", bloodDonationRelativeDay("2026-12-22", today))
        assertEquals("מחר", bloodDonationRelativeDay("2026-12-23", today))
        // 2 days: first «הקרוב» (Thursday).
        assertEquals("יום חמישי הקרוב", bloodDonationRelativeDay("2026-12-24", today))
        // 6 days: last «הקרוב» (Monday).
        assertEquals("יום שני הקרוב", bloodDonationRelativeDay("2026-12-28", today))
        // 7 days: first «הבא» (Tuesday).
        assertEquals("יום שלישי הבא", bloodDonationRelativeDay("2026-12-29", today))
        // Spec example: a Monday 7 days ahead.
        assertEquals(
            "יום שני הבא",
            bloodDonationRelativeDay("2026-12-28", LocalDate.of(2026, 12, 21)),
        )
    }

    @Test
    fun bloodRelativeDaySaturdayWording() {
        val today = LocalDate.of(2026, 12, 22)
        assertEquals("שבת הקרובה", bloodDonationRelativeDay("2026-12-26", today))
        assertEquals("שבת הבאה", bloodDonationRelativeDay("2027-01-02", today))
    }

    @Test
    fun bloodRelativeDayInvalidOrPastDateIsNull() {
        val today = LocalDate.of(2026, 12, 22)
        assertNull(bloodDonationRelativeDay("", today))
        assertNull(bloodDonationRelativeDay("not-a-date", today))
        assertNull(bloodDonationRelativeDay("22.12.2026", today))
        assertNull(bloodDonationRelativeDay("2026-2-03", today))
        assertNull(bloodDonationRelativeDay("2026-13-01", today))
        assertNull(bloodDonationRelativeDay("2026-02-30", today))
        assertNull(bloodDonationRelativeDay("2026-12-21", today))
    }
}
