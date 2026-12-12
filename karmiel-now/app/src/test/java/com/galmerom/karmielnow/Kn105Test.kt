package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.CATEGORY_LABELS
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.FilmCard
import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.MenuItem
import com.galmerom.karmielnow.domain.Outing
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.Protocol
import com.galmerom.karmielnow.domain.Review
import com.galmerom.karmielnow.domain.categoryAverages
import com.galmerom.karmielnow.domain.chainsForPlace
import com.galmerom.karmielnow.domain.eventInDateRange
import com.galmerom.karmielnow.domain.eventIsStandup
import com.galmerom.karmielnow.domain.filmsForScreen
import com.galmerom.karmielnow.domain.filterMenuDishes
import com.galmerom.karmielnow.domain.isPureMotorizedAttraction
import com.galmerom.karmielnow.domain.newsLinks
import com.galmerom.karmielnow.domain.parseEvent
import com.galmerom.karmielnow.domain.parseNews
import com.galmerom.karmielnow.domain.parseProtocol
import com.galmerom.karmielnow.domain.protocolLinks
import com.galmerom.karmielnow.domain.protocolsForScreen
import com.galmerom.karmielnow.domain.reviewValidationMessage
import com.galmerom.karmielnow.domain.splitEventFeed
import com.galmerom.karmielnow.domain.toursForScreen
import com.galmerom.karmielnow.domain.visibleCatStars
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Kn105Test {
    @Test
    fun protocolsAreOneListSortedByMeetingAndExposeBothFiles() {
        val now = 1_700_000_000_000L
        val items = listOf(
            Protocol(id = "old", title = "ישן", meetingAt = 100, firstSeenAt = 9_000),
            Protocol(id = "newer", title = "חדש יותר", meetingAt = 50, firstSeenAt = 1),
            Protocol(id = "latest", title = "אחרון", meetingAt = 200, firstSeenAt = 2),
        )
        assertEquals(listOf("latest", "old", "newer"), protocolsForScreen(items, "", "", now).map { it.id })
        val both = parseProtocol(
            "p",
            mapOf(
                "title_line1" to "ישיבה",
                "summary_file" to "https://files/short.pdf",
                "transcript_url" to "https://files/full.pdf",
                "meeting_at" to 200,
            ),
        )!!
        assertEquals(
            listOf("לפרוטוקול הקצר" to "https://files/short.pdf", "לתמלול המלא" to "https://files/full.pdf"),
            protocolLinks(both),
        )
        val onlyShort = Protocol(id = "18693", title = "29.11.2026", fileUrl = "https://files/18693.pdf")
        assertEquals(listOf("לפרוטוקול הקצר"), protocolLinks(onlyShort).map { it.first })
    }

    @Test
    fun reviewCategoriesDropCleanlinessAndValueEvenOnOldRows() {
        assertEquals(listOf("service", "food", "atmosphere"), CATEGORY_LABELS.keys.toList())
        val review = Review(
            id = "r",
            target = "place",
            placeId = "p",
            stars = 4,
            catStars = mapOf("food" to 5, "cleanliness" to 1, "value" to 2, "service" to 3),
        )
        val cats = categoryAverages("p", listOf(review))
        assertEquals(5.0, cats["food"])
        assertEquals(3.0, cats["service"])
        assertNull(cats["cleanliness"])
        assertNull(cats["value"])
        assertEquals(setOf("food", "service"), visibleCatStars(review.catStars).keys)
    }

    @Test
    fun dishReviewValidationAndMenuSearchUseTheWholeMenu() {
        assertEquals("בחרו דירוג בין כוכב אחד לחמישה.", reviewValidationMessage("place", 0, ""))
        assertEquals("כתבו את שם המנה כדי לשמור.", reviewValidationMessage("dish", 4, "  "))
        assertNull(reviewValidationMessage("dish", 4, "מרק"))
        assertNull(reviewValidationMessage("place", 3, ""))
        val menu = (1..20).map { MenuItem(name = "מנה $it") } + MenuItem(name = "שקשוקה")
        assertEquals(21, filterMenuDishes(menu, "").size)
        assertEquals(listOf("שקשוקה"), filterMenuDishes(menu, "שקש").map { it.name })
    }

    @Test
    fun standupFlagAndTitleFallback() {
        assertTrue(parseEvent("e", mapOf("title" to "הופעה", "is_standup" to true))!!.standup)
        assertTrue(eventIsStandup(EventItem(title = "ערב סטנדאפ")))
        assertTrue(eventIsStandup(EventItem(title = "סטנד-אפ עם אורח")))
        assertTrue(eventIsStandup(EventItem(title = "Standup night")))
        assertTrue(eventIsStandup(EventItem(title = "הופעה", labels = listOf("standup"))))
        assertFalse(eventIsStandup(EventItem(title = "קונצרט רוק")))
    }

    @Test
    fun pureMotorizedAttractionsAreHiddenAndMixedOnesStay() {
        assertTrue(isPureMotorizedAttraction("ג'יפים"))
        assertTrue(isPureMotorizedAttraction("רייזרים"))
        assertTrue(isPureMotorizedAttraction("טרקטורונים"))
        assertFalse(isPureMotorizedAttraction("טרקטורון מעופף"))
        assertFalse(isPureMotorizedAttraction("פראמוטור"))
        assertFalse(isPureMotorizedAttraction("רייזרים + קארטינג"))
        assertFalse(isPureMotorizedAttraction("רייזרים / פיינטבול"))
        assertFalse(isPureMotorizedAttraction("רייזרים ואטרקציות נוספות"))
        assertFalse(isPureMotorizedAttraction("קארטינג"))
    }

    @Test
    fun fullToursAreHiddenOnlyWhenTheChipIsOn() {
        val now = LocalDateTime.of(2026, 12, 12, 9, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        val start = now + 86_400_000
        val full = Outing(id = "full", name = "מלא", category = "tour", startAt = start, full = true)
        val open = Outing(id = "open", name = "פנוי", category = "tour", startAt = start, full = false)
        assertEquals(listOf("open"), toursForScreen(listOf(full, open), "", "", now, hideFull = true).map { it.id })
        assertEquals(listOf("full", "open"), toursForScreen(listOf(full, open), "", "", now, hideFull = false).map { it.id })
    }

    @Test
    fun newEventsFromOtherTiersRemainOnTheSecondVisit() {
        val now = LocalDateTime.of(2026, 12, 12, 12, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        val soon = now + 2 * 86_400_000
        val seenAt = now - 60_000
        fun event(id: String, tier: Int, firstSeen: Long) = EventItem(
            id = id,
            title = id,
            startAt = soon,
            tier = tier,
            firstSeenAt = firstSeen,
        )
        val items = listOf(
            event("t1-old", 1, seenAt - 86_400_000),
            event("t1-new", 1, seenAt),
            event("t2-new", 2, seenAt),
            event("t3-new", 3, seenAt),
            event("t3-old", 3, seenAt - 86_400_000),
        )
        val first = splitEventFeed(
            items = items,
            now = now,
            dotFloor = seenAt - 10_000,
            tiers = setOf(1),
            showHidden = false,
            previouslySeenNew = emptySet(),
        )
        assertEquals(setOf("t1-new", "t2-new", "t3-new"), first.fresh.map { it.id }.toSet())
        assertEquals(listOf("t1-old"), first.main.map { it.id })
        assertFalse(first.main.any { it.id == "t2-new" || it.id == "t3-new" || it.id == "t3-old" })

        val second = splitEventFeed(
            items = items,
            now = now,
            dotFloor = now,
            tiers = setOf(1),
            showHidden = false,
            previouslySeenNew = first.seenNewIds,
        )
        assertTrue(second.fresh.isEmpty())
        assertEquals(setOf("t1-old", "t1-new", "t2-new", "t3-new"), second.main.map { it.id }.toSet())
        assertFalse(second.main.any { it.id == "t3-old" })
    }

    @Test
    fun kidsFilmsStayHiddenUntilTheChipIsOn() {
        val kid = FilmCard(filmKey = "kid", title = "ילדים", synopsis = null, age = null, minutes = null, posterUrl = null, special = false, cinemas = emptyList(), kids = true)
        val grown = FilmCard(filmKey = "grown", title = "מבוגרים", synopsis = null, age = null, minutes = null, posterUrl = null, special = false, cinemas = emptyList(), kids = false)
        assertEquals(listOf("grown"), filmsForScreen(listOf(kid, grown), showKids = false).map { it.filmKey })
        assertEquals(listOf("kid", "grown"), filmsForScreen(listOf(kid, grown), showKids = true).map { it.filmKey })
    }

    @Test
    fun newsKeepsLongSummariesAndEverySource() {
        val summary = "ש".repeat(800)
        val item = parseNews(
            "n",
            mapOf(
                "title" to "תקציב",
                "category" to "muni",
                "summary" to summary,
                "url" to "https://city.example/a",
                "sources" to listOf(
                    mapOf("name" to "עיריית כרמיאל", "url" to "https://city.example/a"),
                    mapOf("name" to "זהר.נט", "url" to "https://zahar.example/b"),
                ),
            ),
        )!!
        assertEquals(800, item.summary?.length)
        assertEquals(1500, parseNews("long", mapOf("title" to "ארוך", "summary" to "א".repeat(2000)))?.summary?.length)
        assertEquals(listOf("עיריית כרמיאל", "זהר.נט"), newsLinks(item).map { it.name })
        assertEquals(listOf("https://city.example/a", "https://zahar.example/b"), newsLinks(item).map { it.url })
    }

    @Test
    fun foodDealsPreferChainIdsAndOtherwiseMatchOnlyFoodChains() {
        val food = DealChain(chainId = "mc", nameHe = "מקדונלדס", keys = listOf("מקדונלדס"), category = "food")
        val shop = DealChain(chainId = "shop", nameHe = "מקדונלדס מרקט", keys = listOf("מקדונלדס"), category = "shop")
        val place = Place(id = "p", name = "מקדונלדס כרמיאל", kind = "restaurant")
        assertEquals(listOf("mc"), chainsForPlace(place, listOf(shop, food)).map { it.chainId })
        assertEquals(listOf("shop"), chainsForPlace(place.copy(dealChainIds = listOf("shop")), listOf(shop, food)).map { it.chainId })
        val day = LocalDateTime.of(2026, 12, 20, 20, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        val outside = LocalDateTime.of(2026, 12, 1, 20, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        val from = LocalDateTime.of(2026, 12, 10, 0, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        val to = LocalDateTime.of(2026, 12, 31, 0, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        assertTrue(eventInDateRange(EventItem(title = "בטווח", startAt = day), from, to))
        assertFalse(eventInDateRange(EventItem(title = "בחוץ", startAt = outside), from, to))
    }
}
