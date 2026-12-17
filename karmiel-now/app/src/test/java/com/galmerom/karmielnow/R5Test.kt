package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.CityService
import com.galmerom.karmielnow.domain.DoctorField
import com.galmerom.karmielnow.domain.Film
import com.galmerom.karmielnow.domain.NewsItem
import com.galmerom.karmielnow.domain.Screening
import com.galmerom.karmielnow.domain.checkCardPassword
import com.galmerom.karmielnow.domain.filterFields
import com.galmerom.karmielnow.domain.filterNewsCategory
import com.galmerom.karmielnow.domain.groupFilms
import com.galmerom.karmielnow.domain.motzashServices
import com.galmerom.karmielnow.domain.parseEvent
import com.galmerom.karmielnow.domain.sha256Hex
import com.galmerom.karmielnow.domain.splitFilmSections
import com.galmerom.karmielnow.domain.untilFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class R5Test {
    @Test
    fun filterFieldsPutsPrefixFirstAndKeepsEveryMatch() {
        val fields = listOf(
            DoctorField("late", "כירורגיה אורתופדית"),
            DoctorField("first", "אורתופדיה"),
            DoctorField("other", "עיניים"),
        )
        assertEquals(listOf("first", "late"), filterFields("אורתופד", fields).map { it.k })
        assertEquals(listOf("late", "first", "other"), filterFields("  ", fields).map { it.k })
    }

    @Test
    fun untilForWeekAndMonth() {
        val today = LocalDate.of(2026, 12, 3)
        assertEquals("2026-12-10", untilFor("week", today))
        assertEquals("2027-01-03", untilFor("month", today))
    }

    @Test
    fun cardPasswordMatchesAnyHashOrTheLegacyOne() {
        assertTrue(checkCardPassword("abc 1 ", listOf(sha256Hex("kn|x"), sha256Hex("kn|abc 1")), ""))
        assertTrue(checkCardPassword("abc 1", emptyList(), sha256Hex("kn|abc 1")))
        assertFalse(checkCardPassword("nope", listOf(sha256Hex("kn|abc 1")), ""))
        assertFalse(checkCardPassword("abc 1", emptyList(), ""))
    }

    @Test
    fun kidsFilmsLeaveTheRegularAndSpecialLists() {
        val now = Instant.parse("2026-12-03T10:00:00Z").toEpochMilli()
        val start = now + 3_600_000L
        fun film(id: String, kids: Boolean = false, special: Boolean = false) = Film(
            id = id,
            title = id,
            filmKey = id,
            kids = kids,
            special = special,
            inKarmiel = true,
            screenings = listOf(Screening(start)),
        )
        val cards = groupFilms(listOf(film("kid", kids = true), film("plain"), film("show", special = true)), now, false, true)
        val (regular, special, kids) = splitFilmSections(cards)
        assertEquals(listOf("plain"), regular.map { it.filmKey })
        assertEquals(listOf("show"), special.map { it.filmKey })
        assertEquals(listOf("kid"), kids.map { it.filmKey })
        assertTrue(regular.none { it.kids } && special.none { it.kids })
    }

    @Test
    fun motzashAndEventFields() {
        val open = CityService(id = "a", name = "א", kind = "supermarket", hoursKnown = true, openMotzash = true)
        val closed = CityService(id = "b", name = "ב", kind = "supermarket", hoursKnown = false, openMotzash = true)
        val other = CityService(id = "c", name = "ג", kind = "pharmacy", hoursKnown = true, openMotzash = true)
        assertEquals(listOf("a"), motzashServices(listOf(open, closed, other), "supermarket").map { it.id })
        val event = parseEvent(
            "e",
            mapOf(
                "title" to "הופעה",
                "dates" to listOf(1_700_000_000_000L),
                "sources" to listOf(mapOf("name" to "גל", "url" to "https://example")),
                "town" to "משגב",
                "url_kind" to "schedule",
            ),
        )
        assertEquals(listOf(1_700_000_000_000L), event?.dates)
        assertEquals("גל", event?.sources?.single()?.name)
        assertEquals("משגב", event?.town)
        assertEquals("schedule", event?.urlKind)
    }

    @Test
    fun alertsCategoryFilter() {
        val items = listOf(
            NewsItem(id = "a", title = "התרעה", category = "alerts"),
            NewsItem(id = "b", title = "חדשות", category = "muni"),
        )
        assertEquals(listOf("a"), filterNewsCategory(items, "alerts").map { it.id })
    }
}
