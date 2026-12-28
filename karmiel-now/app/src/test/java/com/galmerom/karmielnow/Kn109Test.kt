package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.EventItem
import com.galmerom.karmielnow.domain.FamilyRating
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.Protocol
import com.galmerom.karmielnow.domain.ProtocolLineKind
import com.galmerom.karmielnow.domain.Review
import com.galmerom.karmielnow.domain.buildEventSearchIndex
import com.galmerom.karmielnow.domain.chainsForPlace
import com.galmerom.karmielnow.domain.cleanProtocolLineText
import com.galmerom.karmielnow.domain.collapseDoubledHeadingNumber
import com.galmerom.karmielnow.domain.collapseRepeatedReviewText
import com.galmerom.karmielnow.domain.filterEventsBySearch
import com.galmerom.karmielnow.domain.ourReviewEntries
import com.galmerom.karmielnow.domain.parsePlace
import com.galmerom.karmielnow.domain.parseProtocol
import com.galmerom.karmielnow.domain.protocolDisplayLines
import com.galmerom.karmielnow.domain.protocolLineMarker
import com.galmerom.karmielnow.domain.protocolsForScreen
import com.galmerom.karmielnow.domain.stripProtocolBulletMarkers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.io.path.readText

/** Task 100 / version 1.0.9: five UI fixes. Source checks mirror the existing tests. */
class Kn109Test {
    private fun mainSource(relative: String): String {
        val roots = listOf(Paths.get("src/main/java"), Paths.get("app/src/main/java"))
        val root = roots.first { Files.isDirectory(it) }
        return root.resolve("com/galmerom/karmielnow/$relative").readText()
    }

    private fun buildGradle(): String {
        val candidates = listOf(Paths.get("app/build.gradle.kts"), Paths.get("build.gradle.kts"))
        return candidates.first { Files.isRegularFile(it) }.readText()
    }

    // Section 1: «הביקורת שלנו» card and duplicate removal.

    @Test
    fun legacyRatingRepeatingAReviewIsDropped() {
        val reviews = listOf(
            Review(id = "r1", target = "place", placeId = "p", stars = 4, text = "לקחנו לזניה, ציון 4 מתוך 5"),
        )
        val mine = FamilyRating(placeId = "p", uid = "u", stars = 4, text = "  לקחנו   לזניה, ציון 4 מתוך 5 ")
        val entries = ourReviewEntries(reviews, mine)
        assertNull(entries.legacy)
        assertEquals(1, entries.count)
        assertEquals(4, entries.latestStars)
    }

    @Test
    fun repeatedLineInsideLegacyTextCollapsesAndLegacyStaysWithoutReviews() {
        val mine = FamilyRating(
            placeId = "p",
            uid = "u",
            stars = 4,
            text = "לקחנו לזניה, ציון 4 מתוך 5\nלקחנו לזניה, ציון 4 מתוך 5",
        )
        val entries = ourReviewEntries(emptyList(), mine)
        assertEquals("לקחנו לזניה, ציון 4 מתוך 5", entries.legacy?.text)
        assertEquals(1, entries.count)
        assertEquals("טעים מאוד.", collapseRepeatedReviewText("טעים מאוד. טעים מאוד. טעים מאוד."))
        assertEquals(
            "לקחנו לזניה, ציון 4 מתוך 5",
            collapseRepeatedReviewText("לקחנו לזניה, ציון 4 מתוך 5 לקחנו לזניה, ציון 4 מתוך 5"),
        )
    }

    @Test
    fun blankLegacyTextWithSameStarsIsDroppedButDifferentStarsStay() {
        val reviews = listOf(Review(id = "r1", target = "place", placeId = "p", stars = 5, text = "מעולה"))
        assertNull(ourReviewEntries(reviews, FamilyRating(placeId = "p", uid = "u", stars = 5)).legacy)
        assertEquals(
            3,
            ourReviewEntries(reviews, FamilyRating(placeId = "p", uid = "u", stars = 3)).legacy?.stars,
        )
        assertEquals(0, ourReviewEntries(emptyList(), null).count)
    }

    @Test
    fun reviewCardIsDistinctAndCollapsedByDefaultPerPlace() {
        val source = mainSource("ui/PlaceDetail.kt")
        assertTrue(source.contains("MaterialTheme.colorScheme.secondaryContainer"))
        assertTrue(source.contains("RoundedCornerShape(12.dp)"))
        assertTrue(source.contains("rememberSaveable(placeId) { mutableStateOf(false) }"))
        assertTrue(source.contains("הביקורת שלנו"))
        assertTrue(source.contains("▾"))
        assertTrue(source.contains("TextOverflow.Ellipsis"))
    }

    // Section 2: deals badge and the W.B.B mismatch.

    @Test
    fun storedEmptyDealChainIdsBlockNameMatchButMissingFieldFallsBack() {
        val burgers = DealChain(
            chainId = "burgers",
            nameHe = "בורגרים",
            keys = listOf("בורגרים", "burger"),
            category = "food",
        )
        val storedEmpty = Place(
            id = "wbb",
            name = "W.B.B burger bar",
            kind = "restaurant",
            dealChainIds = emptyList(),
            dealChainIdsPresent = true,
        )
        assertTrue(chainsForPlace(storedEmpty, listOf(burgers)).isEmpty())
        val missingField = storedEmpty.copy(dealChainIdsPresent = false)
        assertEquals(listOf("burgers"), chainsForPlace(missingField, listOf(burgers)).map { it.chainId })
        val stored = storedEmpty.copy(dealChainIds = listOf("burgers"))
        assertEquals(listOf("burgers"), chainsForPlace(stored, listOf(burgers)).map { it.chainId })
    }

    @Test
    fun parsePlaceRecordsWhetherDealChainIdsWereStored() {
        val storedEmpty = parsePlace(
            "wbb",
            mapOf("name" to "W.B.B burger bar", "kind" to "restaurant", "deal_chain_ids" to emptyList<String>()),
        )
        assertEquals(true, storedEmpty?.dealChainIdsPresent)
        assertEquals(emptyList<String>(), storedEmpty?.dealChainIds)
        val missing = parsePlace("x", mapOf("name" to "מקום", "kind" to "restaurant"))
        assertEquals(false, missing?.dealChainIdsPresent)
    }

    @Test
    fun dealsBadgeLabelsAndLoadingGateExistInDetailAndList() {
        val detail = mainSource("ui/PlaceDetail.kt")
        val food = mainSource("ui/FoodScreen.kt")
        val shabbat = mainSource("ui/ShabbatScreen.kt")
        for (source in listOf(detail, food)) {
            assertTrue(source.contains("יש מבצעים"))
            assertTrue(source.contains("אין מבצעים"))
            assertTrue(source.contains("showDeals && dealsLoaded"))
        }
        assertTrue(food.contains("dealsLoaded = it.dealsLoaded || deals != null"))
        assertTrue(shabbat.contains("dealsLoaded = state.dealsLoaded"))
        assertFalse(detail.contains("Text(\"הטבות\")"))
        assertFalse(food.contains("Text(\"הטבות\")"))
    }

    // Section 3: news hide button on the article row.

    @Test
    fun newsHideSitsOnArticleRowAndOtherFeedsKeepCardFeedActions() {
        val news = mainSource("ui/NewsScreen.kt")
        assertTrue(news.contains("Arrangement.SpaceBetween"))
        assertTrue(news.contains("לכתבה המלאה ›"))
        assertTrue(news.contains("בטל הסתרה"))
        assertFalse(news.contains("CardFeedActions("))
        for (feed in listOf("ui/EventsScreen.kt", "ui/OutingsScreen.kt", "ui/InfoScreen.kt", "ui/FoodScreen.kt")) {
            assertTrue(feed, mainSource(feed).contains("CardFeedActions("))
        }
    }

    // Section 4: events fast search.

    private fun event(id: String, title: String, venue: String = "", synopsis: String? = null) =
        EventItem(id = id, title = title, venue = venue, city = "כרמיאל", town = "משגב", synopsis = synopsis)

    @Test
    fun eventsSearchMatchesTitleVenueAndSynopsisCaseInsensitively() {
        val items = listOf(
            event("a", "Jazz Night", venue = "היכל התרבות"),
            event("b", "הצגה", venue = "אולם", synopsis = "סיפור על JAZZ וים"),
            event("c", "הרצאה", venue = "ספרייה", synopsis = "היסטוריה"),
        )
        val index = buildEventSearchIndex(items)
        assertEquals(listOf("a", "b"), filterEventsBySearch(items, index, "jazz").map { it.id })
        assertEquals(listOf("a"), filterEventsBySearch(items, index, "היכל").map { it.id })
        assertEquals(listOf("c"), filterEventsBySearch(items, index, "משגב היסטוריה").map { it.id })
        assertEquals(items, filterEventsBySearch(items, index, "  "))
    }

    @Test
    fun eventsSearchCombinesWithExistingFilters() {
        val items = listOf(
            event("a", "ג׳אז בערב").copy(type = "concert"),
            event("b", "ג׳אז בתיאטרון").copy(type = "theater"),
        )
        val index = buildEventSearchIndex(items)
        val concertsOnly = items.filter { it.type == "concert" }
        assertEquals(listOf("a"), filterEventsBySearch(concertsOnly, index, "ג׳אז").map { it.id })
        val source = mainSource("ui/EventsScreen.kt")
        assertEquals(2, source.split(".filter { searchIds == null || it.id in searchIds }").size - 1)
    }

    @Test
    fun eventsSearchIsDebouncedAndRunsInBackground() {
        val source = mainSource("ui/EventsScreen.kt")
        assertTrue(source.contains("FeedSearchBar("))
        assertTrue(source.contains("חיפוש אירוע"))
        assertTrue(source.contains("delay(250)"))
        assertTrue(source.contains("Dispatchers.Default"))
        assertTrue(source.contains("snapshotFlow { query }"))
        assertTrue(source.contains("buildEventSearchIndex"))
        assertTrue(source.contains("לא נמצאו אירועים בחיפוש"))
        assertFalse(source.contains("HeartFilterToggle("))
    }

    @Test
    fun eventsSearchIndexHandlesFiveThousandEventsFast() {
        val items = (1..5_000).map { n ->
            event(
                id = "e$n",
                title = "אירוע מספר $n",
                venue = if (n % 100 == 0) "היכל מיוחד" else "אולם $n",
                synopsis = "תיאור של אירוע $n עם מוזיקה וריקוד",
            )
        }
        val index = buildEventSearchIndex(items)
        assertEquals(50, filterEventsBySearch(items, index, "היכל מיוחד").size)
        assertEquals(listOf("e4999"), filterEventsBySearch(items, index, "אירוע מספר 4999").map { it.id })
        val start = System.nanoTime()
        repeat(100) {
            assertEquals(50, filterEventsBySearch(items, index, "היכל מיוחד").size)
        }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertTrue("100 indexed searches over 5,000 events took ${elapsedMs}ms", elapsedMs < 2_000)
    }

    // Section 5: protocol bullet levels.

    @Test
    fun protocolOutlineParsesHeadingBulletAndSubBullet() {
        val protocol = parseProtocol(
            "p1",
            mapOf(
                "title_line1" to "ישיבה 3.26",
                "summary_bullets" to listOf("ישן"),
                "summary_expanded_outline" to listOf(
                    mapOf("kind" to "heading", "level" to 0, "text" to "• [1] .1 אישור תב״רים ע״פ רשימה"),
                    mapOf("kind" to "bullet", "level" to 1, "text" to "• אושרה הרשימה"),
                    mapOf("kind" to "bullet", "level" to 2, "text" to "◦ • פרט קטן"),
                ),
            ),
        )!!
        val lines = protocolDisplayLines(protocol)
        assertEquals(3, lines.size)
        assertEquals(ProtocolLineKind.HEADING, lines[0].kind)
        assertEquals(0, lines[0].level)
        assertEquals("[1] אישור תב״רים ע״פ רשימה", lines[0].text)
        assertEquals("", protocolLineMarker(lines[0]))
        assertEquals(1, lines[1].level)
        assertEquals("• ", protocolLineMarker(lines[1]))
        assertEquals("אושרה הרשימה", lines[1].text)
        assertEquals(2, lines[2].level)
        assertEquals("◦ ", protocolLineMarker(lines[2]))
        assertEquals("פרט קטן", lines[2].text)
    }

    @Test
    fun leadingBulletMarkersAreStrippedButBoldStays() {
        assertEquals("טקסט", stripProtocolBulletMarkers("◦ טקסט"))
        assertEquals("טקסט", stripProtocolBulletMarkers("• • טקסט"))
        assertEquals("טקסט", stripProtocolBulletMarkers("  -  טקסט"))
        assertEquals("טקסט", stripProtocolBulletMarkers("* טקסט"))
        assertEquals("**מודגש** טקסט", stripProtocolBulletMarkers("**מודגש** טקסט"))
        assertEquals("**מודגש**", cleanProtocolLineText("• **מודגש**"))
    }

    @Test
    fun doubledHeadingNumberCollapses() {
        assertEquals("[1] אישור", collapseDoubledHeadingNumber("[1] 1. אישור"))
        assertEquals("[1] אישור", collapseDoubledHeadingNumber("[1] .1 אישור"))
        assertEquals("[2] אישור", collapseDoubledHeadingNumber("[2] אישור"))
        assertEquals("[2] 1. אישור", collapseDoubledHeadingNumber("[2] 1. אישור"))
    }

    @Test
    fun protocolFallbackTreatsWrappedBoldAsHeading() {
        val protocol = Protocol(
            id = "p2",
            title = "ישיבה",
            bullets = listOf("**[3] תקציב**", "• סעיף רגיל", "◦ סעיף משנה"),
        )
        val lines = protocolDisplayLines(protocol)
        assertEquals(ProtocolLineKind.HEADING, lines[0].kind)
        assertEquals("[3] תקציב", lines[0].text)
        assertEquals("", protocolLineMarker(lines[0]))
        assertEquals(1, lines[1].level)
        assertEquals(2, lines[2].level)
    }

    @Test
    fun protocolSearchIncludesOutlineText() {
        val protocol = parseProtocol(
            "p3",
            mapOf(
                "title_line1" to "ישיבה",
                "summary_bullets" to listOf("כללי"),
                "summary_expanded_outline" to listOf(
                    mapOf("kind" to "bullet", "level" to 1, "text" to "מילתמפתחנדירה"),
                ),
            ),
        )!!
        val found = protocolsForScreen(listOf(protocol), "", "מילתמפתחנדירה", System.currentTimeMillis())
        assertEquals(listOf("p3"), found.map { it.id })
    }

    // Version and signing.

    @Test
    fun versionIs109AndSigningBlockStays() {
        val gradle = buildGradle()
        assertTrue(gradle.contains("versionName = \"1.0.9\""))
        assertTrue(gradle.contains("versionCode = 10"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))
    }
}
