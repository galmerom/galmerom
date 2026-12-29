package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.DealBenefit
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.NewsItem
import com.galmerom.karmielnow.domain.Outing
import com.galmerom.karmielnow.domain.buildNewsSearchIndex
import com.galmerom.karmielnow.domain.eventMatchesQuickDate
import com.galmerom.karmielnow.domain.filterDealChains
import com.galmerom.karmielnow.domain.filterNewsBySearch
import com.galmerom.karmielnow.domain.filterOutings
import com.galmerom.karmielnow.domain.millisOnLocalDay
import com.galmerom.karmielnow.domain.quickDateRange
import com.galmerom.karmielnow.domain.screeningDayGroups
import com.galmerom.karmielnow.domain.Screening
import com.galmerom.karmielnow.domain.sortedDealBenefits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths
import java.time.LocalDate
import kotlin.io.path.readText

/** Task 107 / version 1.1.0 part 1: design rounds 1-4 acceptance tests. */
class Kn110Part1Test {
    private fun mainSource(relative: String): String {
        val roots = listOf(Paths.get("src/main/java"), Paths.get("app/src/main/java"))
        val root = roots.first { Files.isDirectory(it) }
        return root.resolve("com/galmerom/karmielnow/$relative").readText()
    }

    private fun buildGradle(): String {
        val candidates = listOf(Paths.get("app/build.gradle.kts"), Paths.get("build.gradle.kts"))
        return candidates.first { Files.isRegularFile(it) }.readText()
    }

    private fun day(year: Int, month: Int, dayOfMonth: Int): Long =
        millisOnLocalDay(LocalDate.of(year, month, dayOfMonth))

    // 2026-12-29 is a Tuesday; the coming weekend is Fri 2027-01-01 + Sat 2027-01-02.
    private val tuesdayNoon = day(2026, 12, 29) + 12L * 60 * 60 * 1000

    @Test
    fun r1_1_eventCardHasSingleExpandControl() {
        val events = mainSource("ui/EventsScreen.kt")
        val card = events.substringAfter("private fun EventCard")
        assertTrue(card.contains("\"עוד\""))
        assertTrue(card.contains("\"פחות\""))
        assertFalse(card.contains("הרחבה"))
        assertTrue(card.contains("\"הסתר\""))
    }

    @Test
    fun r1_2_filterToggleIsChip() {
        val bits = mainSource("ui/FeedBits.kt")
        val chip = bits.substringAfter("fun FilterChipToggle").substringBefore("@Composable\nfun EmptyNote")
        assertTrue(chip.contains("RoundedCornerShape(50)"))
        assertTrue(chip.contains(".border("))
        assertTrue(chip.contains("colorScheme.primary"))
        assertTrue(chip.contains("onPrimary"))
        assertFalse(chip.contains("TextButton"))
        assertTrue(chip.contains("maxLines = 1"))
        assertTrue(chip.contains("softWrap = false"))
    }

    @Test
    fun r1_3_placeDetailHeaderAndActionRow() {
        val detail = mainSource("ui/PlaceDetail.kt")
        assertTrue(detail.contains("\"חזרה ›\""))
        val nameRow = detail.substringAfter("Text(place.name").substringBefore("kindLabel(place.kind)")
        assertTrue(nameRow.contains("חזרה ›"))
        // R109-1/R109-14: shared pills, phone number must not clip.
        assertTrue(detail.contains("ActionPillRow"))
        assertTrue(detail.contains("place.phone"))
        assertTrue(detail.contains("\"מפה\""))
        assertTrue(detail.contains("WebsitePill("))
        assertTrue(detail.contains("ACTION_DIAL"))
        assertTrue(detail.contains("contentPadding"))
    }

    @Test
    fun r1_4_restaurantRowCompactInfoAndReviewRow() {
        val food = mainSource("ui/FoodScreen.kt")
        val row = food.substringAfter("fun PlaceRow")
        val info = row.substringAfter("One muted info line").substringBefore("openStatusText")
        assertTrue(info.contains("place.town"))
        assertTrue(info.contains("kindLabel(place.kind)"))
        assertTrue(info.contains("place.cuisine"))
        assertTrue(info.contains("onSurfaceVariant"))
        assertTrue(info.contains("MenuSourceMark"))
        val actions = row.substringAfter("«כתיבת ביקורת» and the hide action")
        assertTrue(actions.contains("Row("))
        assertTrue(actions.contains("\"כתיבת ביקורת\""))
        assertTrue(actions.contains("\"הסתר\""))
    }

    @Test
    fun r1_5b_eventsHeaderCompact() {
        val events = mainSource("ui/EventsScreen.kt")
        assertTrue(events.contains("Modifier.padding(horizontal = 12.dp, vertical = 2.dp)"))
        assertFalse(events.contains("vertical = 8.dp"))
        val home = mainSource("ui/HomeScreen.kt")
        assertTrue(home.contains("MenuEntry(\"shabbat\", \"פתוח בשבת\")"))
    }

    @Test
    fun r1_ver_drawerShowsVersion() {
        val drawer = mainSource("ui/DrawerSheet.kt")
        assertTrue(drawer.contains("BuildConfig.VERSION_NAME"))
        assertTrue(drawer.contains("גרסה "))
        assertTrue(drawer.contains("onSurfaceVariant"))
        assertTrue(drawer.indexOf("גרסה ") > drawer.indexOf("\"יציאה\""))
    }

    @Test
    fun r2_1_quickDateFilters() {
        val today = EventItem(id = "t", title = "היום", startAt = day(2026, 12, 29) + 3_600_000)
        val tomorrow = EventItem(id = "m", title = "מחר", startAt = day(2026, 12, 30) + 3_600_000)
        val friday = EventItem(id = "f", title = "שישי", startAt = day(2027, 1, 1) + 3_600_000)
        val saturday = EventItem(id = "s", title = "שבת", startAt = day(2027, 1, 2) + 3_600_000)
        val sunday = EventItem(id = "u", title = "ראשון", startAt = day(2027, 1, 3) + 3_600_000)
        val spanning = EventItem(
            id = "span", title = "מתמשך",
            startAt = day(2026, 12, 30), endAt = day(2027, 1, 3),
        )
        assertTrue(eventMatchesQuickDate(today, "today", tuesdayNoon))
        assertFalse(eventMatchesQuickDate(tomorrow, "today", tuesdayNoon))
        assertTrue(eventMatchesQuickDate(tomorrow, "tomorrow", tuesdayNoon))
        assertTrue(eventMatchesQuickDate(spanning, "tomorrow", tuesdayNoon))
        assertTrue(eventMatchesQuickDate(friday, "weekend", tuesdayNoon))
        assertTrue(eventMatchesQuickDate(saturday, "weekend", tuesdayNoon))
        assertTrue(eventMatchesQuickDate(spanning, "weekend", tuesdayNoon))
        assertFalse(eventMatchesQuickDate(sunday, "weekend", tuesdayNoon))
        assertFalse(eventMatchesQuickDate(today, "weekend", tuesdayNoon))
        assertEquals(day(2027, 1, 1) to day(2027, 1, 2), quickDateRange("weekend", tuesdayNoon))
        val events = mainSource("ui/EventsScreen.kt")
        listOf("\"היום\"", "\"מחר\"", "\"סוף שבוע\"").forEach { assertTrue(events.contains(it)) }
        assertTrue(mainSource("ui/DateRangeBar.kt").contains("\"תאריכים\""))
        assertFalse(events.contains("DateRangeControls("))
    }

    @Test
    fun r2_2_eventsCompactCardsNoToggle() {
        // Updated by task 109 (R109-3/R109-4): full-width poster by default,
        // compact card behind the shared view switcher.
        val events = mainSource("ui/EventsScreen.kt")
        val card = events.substringAfter("private fun EventCard")
        assertTrue(card.contains("FullWidthPhoto("))
        assertTrue(card.contains("SideThumbnail("))
        assertTrue(events.contains("ViewSwitcher("))
        assertFalse(events.contains("פוסטרים"))
    }

    @Test
    fun r2_3_eventCalendarAndWaze() {
        val events = mainSource("ui/EventsScreen.kt")
        assertTrue(events.contains("CalendarPill("))
        assertTrue(events.contains("Intent.ACTION_INSERT"))
        assertTrue(events.contains("CalendarContract.Events.CONTENT_URI"))
        assertTrue(events.contains("EXTRA_EVENT_BEGIN_TIME"))
        assertTrue(events.contains("WazeButton("))
        assertTrue(events.contains("waze.com/ul?q="))
    }

    @Test
    fun r2_4_cinemaTimesFullWidth() {
        val cinema = mainSource("ui/CinemaScreen.kt")
        val posterRow = cinema.indexOf("Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top)")
        val times = cinema.indexOf("card.cinemas.forEach")
        assertTrue(posterRow >= 0 && times > posterRow)
        assertTrue(cinema.contains("full card width"))
        // The cinemas block is composed after the poster Row closes.
        val between = cinema.substring(posterRow, times)
        assertTrue(between.contains("card.trailerUrl"))
    }

    @Test
    fun r2_5_screeningTimeOpensTickets() {
        val start = day(2026, 12, 29) + 20L * 60 * 60 * 1000
        val groups = screeningDayGroups(
            listOf(
                Screening(start = start, url = "https://tickets.example/1"),
                Screening(start = start + 3_600_000, url = ""),
            ),
            todayOnly = true,
            now = tuesdayNoon,
        )
        val chips = groups.single().times
        assertEquals("https://tickets.example/1", chips[0].url)
        assertEquals("", chips[1].url)
        val cinema = mainSource("ui/CinemaScreen.kt")
        assertTrue(cinema.contains("Modifier.clickable { openHttp(context, chip.url) }"))
        assertTrue(mainSource("domain/Cinema.kt").contains("url = screening.url"))
    }

    @Test
    fun r3_4_newsCompactCards() {
        val news = mainSource("ui/NewsScreen.kt")
        val card = news.substringAfter("private fun NewsCard").substringBefore("private fun NewsThumb")
        // Updated by task 109 (R109-5): full-width image in the full card.
        assertTrue(card.contains("FullWidthPhoto("))
        assertTrue(card.contains("NewsThumb("))
        assertTrue(card.contains("\"קרא עוד\""))
        assertTrue(card.contains("\"לכתבה המלאה ›\""))
        assertTrue(card.contains("playMark = true"))
    }

    @Test
    fun r3_5_newsSearchFast() {
        val items = (1..5_000).map { n ->
            NewsItem(
                id = "n$n",
                title = "ידיעה מספר $n על העיר",
                summaryLine = "תקציר $n",
                summary = "גוף הידיעה $n עם פרטים",
                source = "מקור $n",
            )
        } + NewsItem(
            id = "hit",
            title = "פרויקט חדש בכרמיאל",
            summaryLine = "הושק היום",
            summary = "פרטים על הפרויקט",
            source = "עיריית כרמיאל",
        )
        val index = buildNewsSearchIndex(items)
        assertEquals(listOf("hit"), filterNewsBySearch(items, index, "פרויקט").map { it.id })
        assertEquals(listOf("hit"), filterNewsBySearch(items, index, "הושק").map { it.id })
        assertEquals(listOf("hit"), filterNewsBySearch(items, index, "עיריית").map { it.id })
        val start = System.nanoTime()
        repeat(100) { filterNewsBySearch(items, index, "ידיעה עיר") }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertTrue("100 indexed searches over 5,001 news items took ${elapsedMs}ms", elapsedMs < 2_000)
        val news = mainSource("ui/NewsScreen.kt")
        assertTrue(news.contains("delay(250)"))
        assertTrue(news.contains("Dispatchers.Default"))
        assertTrue(news.contains("\"חיפוש בחדשות\""))
        assertTrue(news.contains("\"לא נמצאו חדשות בחיפוש\""))
    }

    @Test
    fun r4_1_outingsShabbatAndIndoorFilters() {
        val museum = Outing(
            id = "museum", name = "מוזיאון", category = "museum",
            openSaturday = true, indoorOutdoor = "indoor",
        )
        val heritage = Outing(
            id = "heritage", name = "אתר מורשת", category = "heritage",
            openSaturday = false, indoorOutdoor = "both",
        )
        val park = Outing(
            id = "park", name = "פארק", category = "park",
            openSaturday = true, indoorOutdoor = "outdoor",
        )
        val all = listOf(museum, heritage, park)
        assertEquals(
            listOf("museum", "park"),
            filterOutings(all, "", "", "", "yes", "", 0L).map { it.id },
        )
        assertEquals(
            listOf("museum", "heritage"),
            filterOutings(all, "", "", "indoor", "", "", 0L).map { it.id },
        )
        val screen = mainSource("ui/OutingsScreen.kt")
        assertTrue(screen.contains("\"פתוח בשבת\""))
        assertTrue(screen.contains("\"מקורה\""))
        assertFalse(screen.contains("kind == \"attraction\" && source.any { it.indoorOutdoor"))
        assertFalse(screen.contains("kind == \"attraction\" && source.any { it.openSaturday"))
    }

    @Test
    fun r4_2_outingCompactCards() {
        val screen = mainSource("ui/OutingsScreen.kt")
        val card = screen.substringAfter("private fun OutingCard").substringBefore("private fun OutingDetail")
        // Updated by task 109 (R109-3/R109-21): full-width photo, locality-or-address.
        assertTrue(card.contains("FullWidthPhoto("))
        assertTrue(card.contains("SideThumbnail("))
        assertTrue(card.contains("maxLines = if (expanded) Int.MAX_VALUE else 2"))
        assertTrue(card.contains("outingLocalityOrAddress(item)"))
        assertTrue(card.contains("hoursSaturday"))
    }

    @Test
    fun r4_3_outingActionRow() {
        // Updated by task 109 (R109-1/R109-21): shared pills, Waze fallback link.
        val screen = mainSource("ui/OutingsScreen.kt")
        val card = screen.substringAfter("private fun OutingCard").substringBefore("private fun OutingDetail")
        assertTrue(card.contains("ActionPillRow"))
        assertTrue(card.contains("WazeButton("))
        assertTrue(card.contains("outingWazeUrl(item)"))
        assertTrue(card.contains("CallPill("))
        assertTrue(card.contains("item.phone.isNotBlank()"))
        assertTrue(card.contains("link.isNotBlank()"))
    }

    @Test
    fun r4_4_dealsChainListOnEntry() {
        val local = DealChain(
            chainId = "a", nameHe = "מקומית", localKarmiel = true, category = "אוכל",
            benefits = listOf(DealBenefit(clubHe = "מועדון א", discountPct = 20.0)),
        )
        val far = DealChain(
            chainId = "b", nameHe = "רחוקה", localKarmiel = false, category = "ביגוד",
            benefits = listOf(
                DealBenefit(clubHe = "מועדון ב", discountPct = 50.0),
                DealBenefit(clubHe = "מועדון א", discountPct = 10.0),
            ),
        )
        assertEquals(listOf("b", "a"), filterDealChains(listOf(local, far), false, "", "").map { it.chainId })
        assertEquals(listOf("a"), filterDealChains(listOf(local, far), true, "", "").map { it.chainId })
        // R110-8: with a club selected, ordering uses that club's discounts (20 > 10).
        assertEquals(listOf("a", "b"), filterDealChains(listOf(local, far), false, "מועדון א", "").map { it.chainId })
        assertEquals(listOf("b"), filterDealChains(listOf(local, far), false, "", "ביגוד").map { it.chainId })
        val deals = mainSource("ui/DealsScreen.kt")
        assertTrue(deals.contains("\"מקומי בכרמיאל\""))
        assertTrue(deals.contains("dealChainTopDiscount(item, clubFilter)"))
        assertTrue(deals.contains("הטבות"))
        assertTrue(deals.contains("catalog.chains"))
        val photoRow = deals.substringAfter("Sign photo and gallery in one row")
            .substringBefore("if (busy)")
        assertTrue(photoRow.contains("Row("))
        assertTrue(photoRow.contains("\"צילום\""))
        assertTrue(photoRow.contains("\"בחירה מהגלריה\""))
    }

    @Test
    fun r4_5_dealsBenefitsSortedWithLink() {
        val chain = DealChain(
            chainId = "c", nameHe = "רשת",
            benefits = listOf(
                DealBenefit(clubHe = "א", discountPct = 10.0, url = "https://example.com/10"),
                DealBenefit(clubHe = "ב", discountPct = null),
                DealBenefit(clubHe = "א", discountPct = 30.0, url = "https://example.com/30"),
                DealBenefit(clubHe = "ב", discountPct = 20.0),
            ),
        )
        assertEquals(
            listOf(30.0, 20.0, 10.0, null),
            sortedDealBenefits(chain).map { it.discountPct },
        )
        assertEquals(
            listOf(30.0, 10.0),
            sortedDealBenefits(chain, "א").map { it.discountPct },
        )
        val deals = mainSource("ui/DealsScreen.kt")
        // R110-9: the «להטבה» button lives in the shared benefit box.
        assertTrue(deals.contains("DealBenefitBox(benefit)"))
        assertTrue(mainSource("ui/DealBenefitsDialog.kt").contains("\"להטבה\""))
        assertTrue(deals.contains("sortedDealBenefits(chain, benefitClub)"))
    }

    @Test
    fun version110() {
        val gradle = buildGradle()
        assertTrue(gradle.contains("versionName = \"1.1.0\""))
        assertTrue(gradle.contains("versionCode = 12"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("buildConfig = true"))
    }
}
