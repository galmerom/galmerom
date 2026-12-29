package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.DealBenefit
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.TimeRange
import com.galmerom.karmielnow.domain.Truck
import com.galmerom.karmielnow.domain.WeatherHour
import com.galmerom.karmielnow.domain.dealCategories
import com.galmerom.karmielnow.domain.dealCategoryLabel
import com.galmerom.karmielnow.domain.dealChainBenefitCount
import com.galmerom.karmielnow.domain.dealChainTopDiscount
import com.galmerom.karmielnow.domain.filterDealChains
import com.galmerom.karmielnow.domain.formatDiscountPct
import com.galmerom.karmielnow.domain.parseDealsChunk
import com.galmerom.karmielnow.domain.report106Text
import com.galmerom.karmielnow.domain.truckShabbatShareText
import com.galmerom.karmielnow.domain.upcomingWeatherHours
import com.galmerom.karmielnow.ui.screenTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.io.path.readText

/** Task 110 / version 1.1.1 part 2: weather, deals, Shabbat, doctor, city report. */
class Kn111Part2Test {
    private fun mainSource(relative: String): String {
        val roots = listOf(Paths.get("src/main/java"), Paths.get("app/src/main/java"))
        val root = roots.first { Files.isDirectory(it) }
        return root.resolve("com/galmerom/karmielnow/$relative").readText()
    }

    @Test
    fun r110_1_weatherSeparateCards() {
        val source = mainSource("ui/WeatherCardView.kt")
        assertTrue(source.contains("fun WeatherSectionCard"))
        assertTrue(source.split("WeatherSectionCard {").size >= 4)
        assertTrue(source.contains("color = MaterialTheme.colorScheme.surface"))
        assertTrue(source.contains("Arrangement.spacedBy(12.dp)"))
    }

    @Test
    fun r110_2_noDuplicateWeatherTitle() {
        assertFalse(mainSource("ui/NowScreen.kt").contains("Text(\"מזג אוויר\""))
        assertEquals("מזג אוויר", screenTitle("weather"))
    }

    @Test
    fun r110_3_equalStatBoxesAndShareButton() {
        val source = mainSource("ui/WeatherCardView.kt")
        assertTrue(source.contains("height(IntrinsicSize.Max)"))
        assertEquals(3, source.split("Modifier.weight(1f).fillMaxHeight()").size - 1)
        assertTrue(source.contains("label = \"שיתוף התחזית\""))
        assertTrue(source.contains("Icons.Outlined.Share"))
        assertTrue(source.contains("Text(\"מרגיש כמו"))
    }

    @Test
    fun r110_4_hourlyStartsNow() {
        val hours = (7..15).map { WeatherHour(h = it) }
        // Fixed "now" 12:06: past hours are gone, 12:00 is first.
        val upcoming = upcomingWeatherHours(hours, currentHour = 12)
        assertEquals(12, upcoming.first().h)
        assertTrue(upcoming.none { it.h in 7..10 })
        val source = mainSource("ui/WeatherCardView.kt")
        assertTrue(source.contains("upcomingWeatherHours(card.hours"))
        assertTrue(source.contains("softWrap = false"))
    }

    @Test
    fun r110_5_howToUse() {
        val chains = parseDealsChunk(
            mapOf(
                "chains" to listOf(
                    mapOf(
                        "name_he" to "רשת בדיקה",
                        "benefits" to listOf(mapOf("club_he" to "מועדון", "how_to_use" to "מציגים כרטיס בקופה")),
                    ),
                ),
            ),
        )
        assertEquals("מציגים כרטיס בקופה", chains.single().benefits.single().howToUse)
        val box = mainSource("ui/DealBenefitsDialog.kt")
        assertTrue(box.contains("benefit.howToUse"))
        assertTrue(box.contains("\"עוד תנאים\""))
        assertTrue(mainSource("ui/DealsScreen.kt").contains("DealBenefitBox(benefit)"))
    }

    @Test
    fun r110_6_hebrewCategories() {
        val fashion = DealChain(nameHe = "א", category = "fashion", categoryHe = "אופנה")
        val food = DealChain(nameHe = "ב", category = "food")
        assertEquals("אופנה", dealCategoryLabel(fashion))
        assertEquals("food", dealCategoryLabel(food))
        assertEquals(
            listOf("fashion" to "אופנה", "food" to "food"),
            dealCategories(listOf(fashion, food)).sortedBy { it.first },
        )
        // Filtering still uses the raw category id.
        assertEquals(
            listOf("א"),
            filterDealChains(listOf(fashion, food), false, "", "fashion").map { it.nameHe },
        )
        val parsed = parseDealsChunk(
            mapOf("chains" to listOf(mapOf("name_he" to "רשת", "category" to "grocery", "category_he" to "מזון"))),
        )
        assertEquals("מזון", parsed.single().categoryHe)
    }

    @Test
    fun r110_7_restoreSearchOnBack() {
        val deals = mainSource("ui/DealsScreen.kt")
        assertTrue(deals.contains("queryBeforeChain = query"))
        assertTrue(deals.contains("query = queryBeforeChain"))
        assertTrue(deals.contains("BackHandler(enabled = chosen != null)"))
        assertTrue(deals.contains("backToList()"))
        // Top bar back dispatches the system back handler.
        assertTrue(mainSource("ui/KarmielNowApp.kt").contains("onBackPressed()"))
    }

    @Test
    fun r110_8_clubPreservedAndStatsByClub() {
        val chain = DealChain(
            nameHe = "רשת",
            benefits = listOf(
                DealBenefit(clubHe = "מועדון א", discountPct = 10.0),
                DealBenefit(clubHe = "מועדון ב", discountPct = 50.0),
                DealBenefit(clubHe = "מועדון א", discountPct = 20.0),
            ),
        )
        assertEquals(20.0, dealChainTopDiscount(chain, "מועדון א"))
        assertEquals(2, dealChainBenefitCount(chain, "מועדון א"))
        assertEquals(50.0, dealChainTopDiscount(chain))
        val deals = mainSource("ui/DealsScreen.kt")
        assertTrue(deals.contains("benefitClub = clubFilter"))
        assertFalse(deals.contains("benefitClub = \"\" }) { Text(\"חזרה לרשימה\")"))
        assertTrue(deals.contains("dealChainTopDiscount(item, clubFilter)"))
        assertTrue(deals.contains("dealChainBenefitCount(item, clubFilter)"))
    }

    @Test
    fun r110_9_dealsCards() {
        val deals = mainSource("ui/DealsScreen.kt")
        assertTrue(deals.contains("dealChainDisplayName(item)"))
        assertTrue(deals.contains("\"מקומי בכרמיאל\""))
        assertTrue(deals.contains("dealCategoryLabel(item)"))
        val box = mainSource("ui/DealBenefitsDialog.kt")
        assertTrue(box.contains("fun DealBenefitBox"))
        assertTrue(box.contains("Button(onClick = { onOpenUrl(url) }"))
        assertTrue(box.contains("\"להטבה\""))
    }

    @Test
    fun r110_9_discountDecimal() {
        assertEquals("14.4", formatDiscountPct(14.4))
        assertEquals("14", formatDiscountPct(14.0))
        assertEquals("7.5", formatDiscountPct(7.5))
    }

    @Test
    fun r110_10_shabbatTitles() {
        assertEquals("פתוח בשבת", screenTitle("shabbat-supermarket"))
        assertEquals("פתוח בשבת", screenTitle("shabbat-pharmacy"))
    }

    @Test
    fun r110_11_shabbatSingleCard() {
        val shabbat = mainSource("ui/ShabbatScreen.kt")
        assertFalse(shabbat.contains("Text(\"פתוח בשבת\", style = MaterialTheme.typography.titleLarge)"))
        assertTrue(shabbat.contains("fun ShabbatHoursBox"))
        assertTrue(shabbat.contains("Icons.Outlined.Schedule"))
        assertTrue(shabbat.contains("extraContent = {"))
        // No FeedCard wrapping PlaceRow in the Shabbat list.
        val list = shabbat.substringAfter("items(shown,")
        assertFalse(list.substringBefore("items(shownTrucks").contains("FeedCard("))
    }

    @Test
    fun r110_12_truckShabbatShareUsesTab() {
        val truck = Truck(
            id = "t1", name = "טראק בדיקה", kind = "foodtruck",
            address = "החרושת 1, כרמיאל", openShabbat = true, openMotzash = true,
            hours = mapOf("sat" to listOf(TimeRange("10:00", "14:00"), TimeRange("19:00", "23:00"))),
        )
        val shabbatText = truckShabbatShareText(truck, motzash = false)
        assertTrue(shabbatText.contains("שעות בשבת: 10:00–14:00, 19:00–23:00"))
        val motzashText = truckShabbatShareText(truck, motzash = true)
        assertTrue(motzashText.contains("שעות במוצאי שבת: 19:00–23:00"))
        assertFalse(motzashText.contains("10:00"))
        val shabbat = mainSource("ui/ShabbatScreen.kt")
        assertTrue(shabbat.contains("shareTextOverride = truckShabbatShareText(item, motzashTab)"))
        assertTrue(shabbat.contains("extraContent = { ShabbatHoursBox(shabbatHoursText(item, motzashTab)) }"))
    }

    @Test
    fun r110_13_doctorSummaryCard() {
        val source = mainSource("ui/DoctorSearchScreen.kt")
        val summary = source.substringAfter("R110-13").substringBefore("statusText.isNotBlank()")
        assertTrue(summary.contains("primaryContainer"))
        assertTrue(summary.contains("FontWeight.Bold"))
        assertTrue(summary.contains("\"שינוי החיפוש\""))
        assertTrue(summary.contains("Color.White"))
        assertFalse(source.contains("כל התורים"))
    }

    @Test
    fun r110_14_doctorResultCard() {
        val source = mainSource("ui/DoctorSearchScreen.kt")
        val card = source.substringAfter("private fun DocResultCard")
        assertTrue(card.contains("\"קרוב\""))
        assertTrue(card.contains("\"מחוץ לרשימה\""))
        assertTrue(card.contains("Icons.Outlined.Place"))
        assertTrue(card.contains("\"התור הקרוב\""))
        assertTrue(card.contains("label = \"כרטיס הרופא במכבי\""))
        assertTrue(card.contains("ic_waze"))
        assertFalse(card.contains("TextButton"))
    }

    @Test
    fun r110_15_noMapLinkWhenImageAttached() {
        val withImage = report106Text(
            "בור", "החרושת 12", 32.919, 35.296, 1798531200000L, 2,
            mapImageAttached = true,
        )
        assertFalse(withImage.contains("מפה: https://maps.google.com"))
        assertTrue(withImage.contains("החרושת 12"))
        val withoutImage = report106Text("בור", "החרושת 12", 32.919, 35.296, 1798531200000L, 1)
        assertTrue(withoutImage.contains("מפה: https://maps.google.com/?q=32.9190,35.2960"))
    }

    @Test
    fun r110_16_mapFailureAndLoadingGuards() {
        val screen = mainSource("ui/Report106Screen.kt")
        assertTrue(screen.contains("mapError"))
        assertTrue(screen.contains("\"נסה שוב\""))
        assertTrue(screen.contains("לא התקבל מיקום"))
        assertTrue(screen.contains("enabled = !mapLoading"))
        // Location change clears the previous map before fetching the new one.
        val fetch = screen.substringAfter("fun fetchMap").substringBefore("fun onLocated")
        assertTrue(fetch.indexOf("mapImage = null") in 0 until fetch.indexOf("scope.launch"))
    }
}
