package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.Course
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.Outing
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.NEWS_TTL_MS
import com.galmerom.karmielnow.domain.NewsItem
import com.galmerom.karmielnow.domain.coursesForScreen
import com.galmerom.karmielnow.domain.eventAnchor
import com.galmerom.karmielnow.domain.filterFarmScreen
import com.galmerom.karmielnow.domain.filterOutings
import com.galmerom.karmielnow.domain.mergeAstronomy
import com.galmerom.karmielnow.domain.newsForHome
import com.galmerom.karmielnow.domain.parseAstronomy
import com.galmerom.karmielnow.domain.sortRecommendedThenDistance
import com.galmerom.karmielnow.domain.visibleOutings
import com.galmerom.karmielnow.domain.eventBadgeCount
import com.galmerom.karmielnow.domain.eventDateRange
import com.galmerom.karmielnow.domain.eventDayTitle
import com.galmerom.karmielnow.domain.eventsForFeed
import com.galmerom.karmielnow.domain.matchChain
import com.galmerom.karmielnow.domain.newsBadgeCount
import com.galmerom.karmielnow.domain.noBenefitMessage
import com.galmerom.karmielnow.domain.splitNew
import com.galmerom.karmielnow.domain.suggestChains
import com.galmerom.karmielnow.domain.toggleEventTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class KnBuildDay1Test {
    @Test
    fun matchChainFindsEnglishNameAndAlias() {
        val chain = DealChain(
            chainId = "goffre",
            nameHe = "לה גופרה כרמיאל",
            nameEn = "LA GOFFRE",
            aliases = listOf("לה גופרה", "גלידה גופרה"),
        )
        val other = DealChain(chainId = "other", nameHe = "אחר", nameEn = "OTHER", keys = listOf("אחר"))
        val chains = listOf(other, chain)
        assertEquals("goffre", matchChain("LA GOFFRE Gelateria & Waffle House", chains)?.chainId)
        assertEquals("goffre", matchChain("סניף גלידה גופרה בכרמיאל", chains)?.chainId)
        assertEquals(listOf("goffre"), suggestChains("la goffre", chains).map { it.chainId })
        assertEquals(listOf("goffre"), suggestChains("גופרה", chains).map { it.chainId })
        assertEquals("אין לנו הטבות על CANDID", noBenefitMessage("CANDID"))
    }

    @Test
    fun regionSetKeepsAtLeastOneAndSortsByStart() {
        val now = 50L
        val karmiel = EventItem(id = "a", title = "כרמיאל", startAt = 300, tier = 1)
        val area = EventItem(id = "c", title = "אזור", startAt = 200, tier = 2)
        val krayot = EventItem(id = "b", title = "קריות", startAt = 100, tier = 3)
        assertEquals(
            listOf("b", "a"),
            eventsForFeed(listOf(karmiel, area, krayot), now, showHidden = false, tiers = setOf(1, 3)).map { it.id },
        )
        assertEquals(setOf(1), toggleEventTier(setOf(1), 1))
        assertEquals(setOf(1, 3), toggleEventTier(setOf(1), 3))
        assertEquals(setOf(1), toggleEventTier(setOf(1, 3), 3))
    }

    @Test
    fun expiredEventIsHiddenAndMultiDayGroupsUnderToday() {
        val viewed = LocalDateTime.of(2026, 12, 8, 15, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        val start = LocalDateTime.of(2026, 12, 3, 10, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        val end = LocalDateTime.of(2026, 12, 11, 22, 0).atZone(JERUSALEM).toInstant().toEpochMilli()
        val hanukka = EventItem(id = "h", title = "חנוכה בכרמיאל 2026", startAt = start, endAt = end, tier = 1)
        val expired = EventItem(
            id = "x",
            title = "השירים הכי גדולים מכל הזמנים",
            startAt = start,
            endAt = start,
            expireAt = viewed - 1,
            tier = 1,
        )
        assertTrue(eventsForFeed(listOf(expired), viewed, showHidden = false, tiers = setOf(1)).isEmpty())
        val anchor = eventAnchor(hanukka, viewed)
        assertEquals(LocalDate.of(2026, 12, 8), Instant.ofEpochMilli(anchor).atZone(JERUSALEM).toLocalDate())
        assertEquals("היום", eventDayTitle(anchor, viewed))
        assertEquals("3.12–11.12", eventDateRange(start, end))
        assertNull(eventDateRange(start, start))
    }

    @Test
    fun splitNewAndBadgesCountOnlyWhatTheScreenShows() {
        val now = 1_700_000_000_000L
        val floor = now - 5_000
        val visible = NewsItem(
            id = "hkn",
            title = "כתב האישום",
            publishedAt = now - 9L * 24 * 60 * 60 * 1000,
            firstSeenAt = now - 1_000,
        )
        val stale = NewsItem(
            id = "old",
            title = "ישן",
            publishedAt = now - NEWS_TTL_MS - 1,
            firstSeenAt = now - 100,
        )
        assertEquals(1, newsBadgeCount(listOf(stale, visible), openedAt = floor, installTime = 0L, now = now))
        assertEquals(0, newsBadgeCount(listOf(visible), openedAt = now, installTime = 0L, now = now))
        val (fresh, rest) = splitNew(listOf(visible, stale.copy(publishedAt = now)), { it.firstSeenAt }, floor)
        assertEquals(listOf("hkn", "old"), fresh.map { it.id })
        assertTrue(rest.isEmpty())
        val local = EventItem(id = "k", title = "כאן", startAt = now + 3_600_000, tier = 1, firstSeenAt = now)
        val krayot = EventItem(id = "q", title = "שם", startAt = now + 3_600_000, tier = 3, firstSeenAt = now)
        assertEquals(2, eventBadgeCount(listOf(local, krayot), openedAt = floor, installTime = 0L, now = now))
    }

    @Test
    fun outingsSortFilterAndHide() {
        val far = Outing(id = "far", name = "רחוק", category = "park", roadKm = 30.0)
        val near = Outing(id = "near", name = "קרוב", category = "park", roadKm = 2.0)
        val rec = Outing(id = "rec", name = "מומלץ", category = "park", roadKm = 40.0, recommendedNow = true, recommendedScore = 90)
        assertEquals(listOf("rec", "near", "far"), sortRecommendedThenDistance(listOf(far, near, rec)).map { it.id })
        val farm = Outing(id = "f", name = "משק", category = "farm")
        val wine = Outing(id = "w", name = "יקב", category = "winery")
        assertEquals(listOf("w"), filterFarmScreen(listOf(farm, wine), "winery").map { it.id })
        assertEquals(listOf("f", "w"), filterFarmScreen(listOf(farm, wine), "").map { it.id })
        assertEquals(listOf("f"), visibleOutings(listOf(farm, wine), setOf("w"), hiddenOnly = false).map { it.id })
        assertEquals(listOf("w"), visibleOutings(listOf(farm, wine), setOf("w"), hiddenOnly = true).map { it.id })
        val megiddo = Outing(id = "m", name = "תל מגידו", category = "museum")
        assertEquals(listOf("m"), filterOutings(listOf(megiddo), "", "", "", "", "מגידו", 0L).map { it.id })
    }

    @Test
    fun courseFilterCombinesCategoryDayTimeAndCity() {
        val hit = Course(id = "a", name = "יוגה", category = "גוף-נפש", city = "כרמיאל", weekdays = listOf("sun"), timeOfDay = "evening")
        val other = Course(id = "b", name = "ציור", category = "אמנות ויצירה", city = "משגב", weekdays = listOf("mon"), timeOfDay = "morning")
        val mixed = hit.copy(id = "c", name = "יוגה נוער", mixed = true)
        assertEquals(listOf("a"), coursesForScreen(listOf(hit, other, mixed), "גוף-נפש", "sun", "evening", "כרמיאל", "", false, 0L).map { it.id })
        assertTrue(coursesForScreen(listOf(other), "גוף-נפש", "sun", "evening", "כרמיאל", "", true, 0L).isEmpty())
    }

    @Test
    fun astronomyOutsideTheWindowIsHiddenAndInsideShowsOnce() {
        val now = 1_700_000_000_000L
        val future = parseAstronomy(
            "future",
            mapOf(
                "title_he" to "ליקוי",
                "show_from" to now + 86_400_000L,
                "expire_at" to now + 10 * 86_400_000L,
                "event_at" to now + 8 * 86_400_000L,
                "text_he" to "יהיה ליקוי",
            ),
        )
        val live = parseAstronomy(
            "live",
            mapOf(
                "title_he" to "מטר",
                "show_from" to now - 86_400_000L,
                "expire_at" to now + 86_400_000L,
                "event_at" to now,
                "text_he" to "מטר מטאורים",
            ),
        )
        val merged = mergeAstronomy(emptyList(), listOfNotNull(future, live, live))
        assertEquals(listOf("live"), newsForHome(merged, now).map { it.id })
    }
}
