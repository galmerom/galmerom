package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.Outing
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.filterOutings
import com.galmerom.karmielnow.domain.outingCardDescription
import com.galmerom.karmielnow.domain.outingLocalityOrAddress
import com.galmerom.karmielnow.domain.outingWazeUrl
import com.galmerom.karmielnow.domain.parsePlace
import com.galmerom.karmielnow.domain.sortPlacesDefault
import com.galmerom.karmielnow.domain.weightedGoogleRating
import com.galmerom.karmielnow.ui.activeFilterCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.io.path.readText

/** Task 109 / version 1.1.1 part 1: shared UI foundation and photo feeds. */
class Kn111Part1Test {
    private fun mainSource(relative: String): String {
        val roots = listOf(Paths.get("src/main/java"), Paths.get("app/src/main/java"))
        val root = roots.first { Files.isDirectory(it) }
        return root.resolve("com/galmerom/karmielnow/$relative").readText()
    }

    @Test
    fun r109_1_sharedActionPills() {
        val pills = mainSource("ui/ActionPills.kt")
        assertTrue(pills.contains("fun ActionPillRow"))
        assertTrue(pills.contains("FlowRow"))
        assertTrue(pills.contains("primaryContainer"))
        listOf("חיוג", "שיתוף", "לאתר", "ליומן", "כרטיסים").forEach {
            assertTrue(pills.contains("\"$it\""))
        }
        listOf(
            "ui/EventsScreen.kt", "ui/OutingsScreen.kt", "ui/ShabbatScreen.kt",
            "ui/TruckDetail.kt", "ui/FoodScreen.kt",
        ).forEach { file ->
            val source = mainSource(file)
            assertTrue(file, source.contains("ActionPill") || source.contains("Pill("))
        }
        // Waze keeps its logic but renders as the shared pill.
        assertTrue(mainSource("ui/WazeButton.kt").contains("ActionPill("))
    }

    @Test
    fun r109_2_unifiedFilterButton() {
        val sheet = mainSource("ui/UnifiedFilter.kt")
        assertTrue(sheet.contains("ModalBottomSheet"))
        assertTrue(sheet.contains("\"סינון ומיון\""))
        assertTrue(sheet.contains("\"איפוס\""))
        assertTrue(sheet.contains("fun UnifiedFilterButton"))
        assertTrue(sheet.contains("fun ActiveFilterChips"))
        listOf(
            "ui/EventsScreen.kt", "ui/FoodScreen.kt", "ui/NewsScreen.kt",
            "ui/OutingsScreen.kt", "ui/LeisureScreen.kt", "ui/TrucksScreen.kt",
            "ui/CoursesScreen.kt", "ui/DealsScreen.kt", "ui/ShabbatScreen.kt",
            "ui/InfoScreen.kt",
        ).forEach { file ->
            val source = mainSource(file)
            assertTrue(file, source.contains("UnifiedFilterButton("))
            assertTrue(file, source.contains("UnifiedFilterSheet("))
        }
    }

    @Test
    fun r109_2_activeFilterCount() {
        assertEquals(0, activeFilterCount(emptyList()))
        assertEquals(0, activeFilterCount(listOf(false, false)))
        assertEquals(2, activeFilterCount(listOf(true, false, true)))
        val sheet = mainSource("ui/UnifiedFilter.kt")
        assertTrue(sheet.contains("\"סינון (\$activeCount)\""))
    }

    @Test
    fun r109_2_reset() {
        // Every sheet wires a reset that restores defaults.
        listOf(
            "ui/EventsScreen.kt", "ui/FoodScreen.kt", "ui/NewsScreen.kt",
            "ui/OutingsScreen.kt", "ui/CoursesScreen.kt", "ui/DealsScreen.kt",
        ).forEach { file ->
            assertTrue(file, mainSource(file).contains("onReset"))
        }
    }

    @Test
    fun r109_3_fullWidthCards() {
        val zoom = mainSource("ui/ZoomImageScreen.kt")
        assertTrue(zoom.contains("fun FullWidthPhoto"))
        listOf(
            "ui/NewsScreen.kt", "ui/EventsScreen.kt", "ui/OutingsScreen.kt",
            "ui/TruckDetail.kt", "ui/FoodScreen.kt",
        ).forEach { file ->
            val source = mainSource(file)
            assertTrue(file, source.contains("FullWidthPhoto(") || source.contains("FitPoster("))
        }
    }

    @Test
    fun r109_4_viewSwitcher() {
        val sheet = mainSource("ui/UnifiedFilter.kt")
        assertTrue(sheet.contains("ViewAgenda"))
        assertTrue(sheet.contains("ViewList"))
        assertTrue(sheet.contains("\"תצוגה מלאה\""))
        assertTrue(sheet.contains("\"תצוגה מצומצמת\""))
        listOf(
            "ui/CinemaScreen.kt", "ui/EventsScreen.kt", "ui/NewsScreen.kt", "ui/OutingsScreen.kt",
        ).forEach { file ->
            assertTrue(file, mainSource(file).contains("ViewSwitcher("))
        }
    }

    @Test
    fun r109_4_defaultFull() {
        val sheet = mainSource("ui/UnifiedFilter.kt")
        // Default compact = false (full card), saved per screen key.
        assertTrue(sheet.contains("prefs.getBoolean(screen, false)"))
        assertTrue(sheet.contains("putBoolean(screen, compact)"))
    }

    @Test
    fun r109_5_newsFullWidthImage() {
        val news = mainSource("ui/NewsScreen.kt")
        assertTrue(news.contains("FullWidthPhoto("))
    }

    @Test
    fun r109_6_newsSummarySevenLines() {
        val news = mainSource("ui/NewsScreen.kt")
        assertTrue(news.contains("maxLines = 7") || news.contains("else 7"))
        assertTrue(news.contains("\"קרא עוד\""))
        assertTrue(news.contains("\"הסתר טקסט\""))
    }

    @Test
    fun r109_7_newsOneBottomRow() {
        val news = mainSource("ui/NewsScreen.kt")
        assertTrue(news.contains("\"לכתבה המלאה ›\""))
        assertTrue(news.contains("\"הסתר\""))
        assertTrue(news.contains("\"בטל הסתרה\""))
    }

    @Test
    fun r109_9_eventFullCard() {
        val events = mainSource("ui/EventsScreen.kt")
        assertTrue(events.contains("FullWidthPhoto(") || events.contains("FitPoster("))
        assertTrue(events.contains("TicketsPill(") || events.contains("\"כרטיסים\""))
        assertTrue(events.contains("CalendarPill(") || events.contains("\"ליומן\""))
        assertTrue(events.contains("WazeButton("))
    }

    @Test
    fun r109_9_eventCompactCard() {
        val events = mainSource("ui/EventsScreen.kt")
        assertTrue(events.contains("rememberCompactView(\"events\")"))
        assertTrue(events.contains("compact"))
    }

    @Test
    fun r109_11_compactSearchField() {
        val favorites = mainSource("ui/Favorites.kt")
        val bar = favorites.substringAfter("fun FeedSearchBar")
        assertTrue(bar.contains("RoundedCornerShape(50)"))
        assertTrue(bar.contains("heightIn(min = 48.dp)"))
    }

    @Test
    fun r109_12_cinemaSynopsisFullView() {
        val cinema = mainSource("ui/CinemaScreen.kt")
        assertTrue(cinema.contains("synopsis"))
        assertTrue(cinema.contains("isNotBlank()"))
        assertTrue(cinema.contains("maxLines = 3") || cinema.contains("else 3"))
        assertTrue(cinema.contains("\"קרא עוד\""))
    }

    @Test
    fun r109_13_cinemaActiveTabSolidGreen() {
        val cinema = mainSource("ui/CinemaScreen.kt")
        assertTrue(cinema.contains("colorScheme.primary"))
        assertTrue(cinema.contains("colorScheme.onPrimary"))
        listOf("היום", "לפי סרט", "סרטים מחוץ לכרמיאל").forEach {
            assertTrue(cinema.contains(it))
        }
    }

    @Test
    fun r109_14_phoneButtonNoClip() {
        val detail = mainSource("ui/PlaceDetail.kt")
        assertTrue(detail.contains("contentPadding"))
    }

    @Test
    fun r109_15_shortMenuSourceInList() {
        val food = mainSource("ui/FoodScreen.kt")
        assertTrue(
            food.contains("מגוגל מפות") || food.contains("shortMenuSource") ||
                mainSource("ui/PlaceDetail.kt").contains("short"),
        )
    }

    @Test
    fun r109_16_menuUploadSubtleInList() {
        val menu = mainSource("ui/MenuPhotos.kt")
        assertTrue(menu.contains("subtle") || menu.contains("OutlinedButton"))
    }

    @Test
    fun r109_17_restaurantImageUrl() {
        val place = parsePlace(
            "p1",
            mapOf("name" to "מסעדה", "kind" to "restaurant", "image_url" to "https://example.com/a.jpg"),
        )
        assertEquals("https://example.com/a.jpg", place?.imageUrl)
        val blank = parsePlace("p2", mapOf("name" to "בית קפה", "kind" to "cafe"))
        assertEquals("", blank?.imageUrl)
        // Blank image renders no image area.
        val zoom = mainSource("ui/ZoomImageScreen.kt")
        assertTrue(zoom.contains("if (url.isNullOrBlank()) return"))
        assertTrue(zoom.contains("onError"))
    }

    private fun place(id: String, rating: Double?, count: Int?) = Place(
        id = id, name = id, kind = "restaurant", googleRating = rating, googleCount = count,
    )

    @Test
    fun r109_18_personalFourPlusFirst() {
        val places = listOf(
            place("google-best", 4.9, 900),
            place("mine5", 3.5, 10),
            place("mine4", 3.0, 10),
            place("mine3", 4.8, 500),
        )
        val sorted = sortPlacesDefault(
            places,
            mapOf("mine5" to 5.0, "mine4" to 4.0, "mine3" to 3.0),
        )
        assertEquals(listOf("mine5", "mine4"), sorted.take(2).map { it.id })
    }

    @Test
    fun r109_18_weightedGoogleRating() {
        val few = place("few", 5.0, 6)
        val many = place("many", 4.8, 500)
        val filler = place("filler", 4.0, 100)
        val sorted = sortPlacesDefault(listOf(few, many, filler), emptyMap())
        assertTrue(sorted.indexOf(many) < sorted.indexOf(few))
        // Formula spot check: m = 50.
        val mean = (5.0 + 4.8 + 4.0) / 3
        val expected = (6.0 / 56.0) * 5.0 + (50.0 / 56.0) * mean
        assertEquals(expected, weightedGoogleRating(few, mean)!!, 1e-9)
    }

    @Test
    fun r109_18_unratedLast() {
        val places = listOf(
            Place(id = "z-unrated", name = "ת", kind = "cafe"),
            place("rated", 3.0, 5),
            Place(id = "a-unrated", name = "א", kind = "cafe"),
        )
        val sorted = sortPlacesDefault(places, emptyMap())
        assertEquals(listOf("rated", "a-unrated", "z-unrated"), sorted.map { it.id })
        val food = mainSource("ui/FoodScreen.kt")
        assertTrue(food.contains("הדירוג שלי 4+ ואז גוגל"))
        assertTrue(food.contains("ציון Google הגבוה"))
        assertTrue(food.contains("הכי קרוב אליי"))
    }

    @Test
    fun r109_19_longDescFallback() {
        val item = Outing(id = "1", name = "מקום", description = "", longDesc = "תיאור ארוך")
        assertEquals("תיאור ארוך", outingCardDescription(item))
        val withDesc = item.copy(description = "קצר")
        assertEquals("קצר", outingCardDescription(withDesc))
        val screen = mainSource("ui/OutingsScreen.kt")
        assertTrue(screen.contains("hasVisualOverflow"))
    }

    @Test
    fun r109_20_indoorOutdoorValue() {
        val item = Outing(id = "1", name = "מתחם", indoorOutdoor = "indoor_outdoor")
        val shown = filterOutings(listOf(item), "", "", "indoor", "", "", 0L)
        assertEquals(listOf("1"), shown.map { it.id })
    }

    @Test
    fun r109_21_wazeFallback() {
        val reserve = Outing(id = "1", name = "שמורה", town = "", address = "כביש 85", wazeUrl = "")
        val url = outingWazeUrl(reserve)
        assertTrue(url.startsWith("https://waze.com/ul?q="))
        assertEquals("כביש 85", outingLocalityOrAddress(reserve))
        val stored = reserve.copy(wazeUrl = "https://waze.com/ul?ll=1,2")
        assertEquals("https://waze.com/ul?ll=1,2", outingWazeUrl(stored))
        assertFalse(outingWazeUrl(Outing(id = "2")).isNotBlank())
    }

    @Test
    fun r109_22_truckFullWidthCard() {
        val trucks = mainSource("ui/TruckDetail.kt")
        assertTrue(trucks.contains("FullWidthPhoto("))
        val detail = mainSource("ui/TruckDetail.kt")
        assertTrue(detail.contains("ActionPill") || detail.contains("Pill("))
    }
}
