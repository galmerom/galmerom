package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.ReportMapSource
import com.galmerom.karmielnow.domain.TimeRange
import com.galmerom.karmielnow.domain.Truck
import com.galmerom.karmielnow.domain.WeatherCard
import com.galmerom.karmielnow.domain.WeatherDay
import com.galmerom.karmielnow.domain.WeatherDayForecast
import com.galmerom.karmielnow.domain.WeatherNow
import com.galmerom.karmielnow.domain.YardNeighborhood
import com.galmerom.karmielnow.domain.YardWaste
import com.galmerom.karmielnow.domain.chooseMapSource
import com.galmerom.karmielnow.domain.filterShabbatPlaces
import com.galmerom.karmielnow.domain.filterShabbatTrucks
import com.galmerom.karmielnow.domain.findStreet
import com.galmerom.karmielnow.domain.hebrewStreetAddress
import com.galmerom.karmielnow.domain.isMapImageResponse
import com.galmerom.karmielnow.domain.nextYardPutOut
import com.galmerom.karmielnow.domain.shabbatHoursText
import com.galmerom.karmielnow.domain.tempRangeFractions
import com.galmerom.karmielnow.domain.truckShareText
import com.galmerom.karmielnow.domain.weatherShareText
import com.galmerom.karmielnow.domain.yardPickupDate
import com.galmerom.karmielnow.domain.yardWeeklyRrule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths
import java.time.LocalDate
import kotlin.io.path.readText

/** Task 108 / version 1.1.0 part 2: design rounds 5-7 acceptance tests. */
class Kn110Part2Test {
    private fun mainSource(relative: String): String {
        val roots = listOf(Paths.get("src/main/java"), Paths.get("app/src/main/java"))
        val root = roots.first { Files.isDirectory(it) }
        return root.resolve("com/galmerom/karmielnow/$relative").readText()
    }

    private fun buildGradle(): String {
        val candidates = listOf(Paths.get("app/build.gradle.kts"), Paths.get("build.gradle.kts"))
        return candidates.first { Files.isRegularFile(it) }.readText()
    }

    @Test
    fun r5_1_weatherCompactSummaryAndShare() {
        assertTrue(mainSource("ui/WeatherCardView.kt").contains("שיתוף התחזית"))
        val card = WeatherCard(
            place = "כרמיאל",
            now = WeatherNow(temp = 18.4, feels = 17.6, humidity = 62, windKmh = 11.0, code = 61),
            day = WeatherDay(max = 21.0, min = 12.0, rainPct = 80),
            days = listOf(WeatherDayForecast(date = "2026-12-30", code = 3, max = 20.0, min = 11.0, rainPct = 10)),
        )
        val text = weatherShareText(card, 1798531200000L)
        assertTrue(text.contains("כרמיאל"))
        assertTrue(text.contains("18°"))
        assertTrue(text.contains("לחות 62%"))
        assertTrue(text.contains("21° / 12°"))
    }

    @Test
    fun r5_2_hourlyRainBarAndMm() {
        val source = mainSource("ui/WeatherCardView.kt")
        val chip = source.substringAfter("private fun HourChip")
        assertTrue(chip.contains("rainPct"))
        assertTrue(chip.contains("hour.mm"))
        assertTrue(chip.contains("מ״מ"))
    }

    @Test
    fun r5_3_fiveDayRangeBarsAndAirBottom() {
        val (start, end) = tempRangeFractions(10.0, 20.0, 5.0, 25.0)
        assertEquals(0.25f, start, 0.001f)
        assertEquals(0.75f, end, 0.001f)
        assertEquals(0f to 1f, tempRangeFractions(null, 20.0, 5.0, 25.0))
        val now = mainSource("ui/NowScreen.kt")
        assertTrue(now.indexOf("AirQualityRow") > now.indexOf("WeatherCardView"))
        assertTrue(mainSource("ui/WeatherCardView.kt").contains("tempRangeFractions"))
    }

    @Test
    fun r5_4_truckCompactCards() {
        val source = mainSource("ui/TruckDetail.kt")
        val card = source.substringAfter("fun TruckCard").substringBefore("fun TruckDetail")
        assertTrue(card.contains("Row("))
        assertTrue(card.contains("פתוח בשבת"))
        assertTrue(card.contains("googleRating"))
        assertTrue(card.contains("foodType"))
    }

    @Test
    fun r5_5_truckActionRowAndShare() {
        val source = mainSource("ui/TruckDetail.kt")
        val card = source.substringAfter("fun TruckCard").substringBefore("fun TruckDetail")
        assertTrue(card.contains("Waze"))
        assertTrue(card.contains("phone"))
        val truck = Truck(
            id = "t1", name = "טראק בדיקה", kind = "foodtruck", foodType = "המבורגרים",
            address = "החרושת 1, כרמיאל", phone = "050-1234567", wazeUrl = "https://waze.com/ul?ll=1,2",
            hours = mapOf("tue" to listOf(TimeRange("10:00", "22:00"))), openShabbat = true,
        )
        val text = truckShareText(truck, 1798531200000L)
        assertTrue(text.contains("טראק בדיקה"))
        assertTrue(text.contains("החרושת 1"))
        assertTrue(text.contains("10:00"))
        assertTrue(text.contains("https://waze.com/ul?ll=1,2"))
    }

    @Test
    fun r6_1_shabbatTabs() {
        val shabbat = mainSource("ui/ShabbatScreen.kt")
        assertTrue(shabbat.contains("\"בשבת\""))
        assertTrue(shabbat.contains("\"במוצאי שבת\""))
        val info = mainSource("ui/InfoScreen.kt")
        val service = info.substringAfter("fun ShabbatServicePage").substringBefore("private fun ServiceCard")
        assertTrue(service.contains("ShabbatTabs"))
    }

    @Test
    fun r6_2_shabbatTypeAndLocalityFilters() {
        val places = listOf(
            Place(id = "1", name = "מסעדה", kind = "restaurant", city = "כרמיאל"),
            Place(id = "2", name = "קפה", kind = "cafe", city = "כרמיאל"),
            Place(id = "3", name = "בר", kind = "bar", city = "משגב"),
        )
        assertEquals(listOf("1"), filterShabbatPlaces(places, "restaurant", "").map { it.id })
        assertEquals(listOf("3"), filterShabbatPlaces(places, "", "משגב").map { it.id })
        assertEquals(3, filterShabbatPlaces(places, "", "").size)
        val trucks = listOf(Truck(id = "t", name = "טראק", kind = "foodtruck", settlement = "כרמיאל"))
        assertEquals(1, filterShabbatTrucks(trucks, "truck", "כרמיאל").size)
        assertEquals(0, filterShabbatTrucks(trucks, "cafe", "").size)
    }

    @Test
    fun r6_3_shabbatHoursAndActions() {
        val hours = mapOf("sat" to listOf(TimeRange("09:00", "23:00")))
        assertTrue(shabbatHoursText(hours, motzash = false).contains("09:00"))
        assertTrue(shabbatHoursText(hours, motzash = true).contains("מוצאי שבת"))
        val shabbat = mainSource("ui/ShabbatScreen.kt")
        assertTrue(shabbat.contains("ShabbatActionRow"))
        assertTrue(shabbat.contains("shabbatHoursText"))
    }

    @Test
    fun r6_4_doctorSearchSummaryNoTypeFilter() {
        val source = mainSource("ui/DoctorSearchScreen.kt")
        assertTrue(source.contains("שינוי החיפוש"))
        assertFalse(source.contains("כל התורים"))
    }

    @Test
    fun r6_5_doctorResultCard() {
        val source = mainSource("ui/DoctorSearchScreen.kt")
        val card = source.substringAfter("private fun DocResultCard")
        assertTrue(card.contains("FeedCard"))
        assertTrue(card.contains("התור הקרוב"))
        assertTrue(card.contains("כרטיס הרופא במכבי"))
        assertTrue(card.contains("result.address.isNotBlank()"))
        assertTrue(card.contains("ic_waze"))
    }

    @Test
    fun r7_1_yardStreetSearchAndDropdown() {
        val waste = YardWaste(
            neighborhoods = listOf(
                YardNeighborhood("מגדים", "יום ג׳", "06:00–24:00", listOf("רמים", "הזית")),
                YardNeighborhood("רבין", "יום ה׳", "06:00–24:00", listOf("החרושת")),
            ),
        )
        assertEquals("מגדים", findStreet(waste, "רמים")?.neighborhood?.name)
        val info = mainSource("ui/InfoScreen.kt")
        val yard = info.substringAfter("fun YardWastePage").substringBefore("fun TeremPage")
        assertTrue(yard.contains("findStreet"))
        assertTrue(yard.contains("DropdownMenu"))
        assertFalse(yard.contains("neighborhoods.forEach { area ->\n                        TextButton"))
    }

    @Test
    fun r7_2_yardDatesAndWeeklyReminder() {
        // 2026-12-29 is a Tuesday; next Tuesday put-out is that same day.
        val putOut = nextYardPutOut("יום ג׳", LocalDate.of(2026, 12, 29))
        assertEquals(LocalDate.of(2026, 12, 29), putOut)
        assertEquals(LocalDate.of(2026, 12, 30), yardPickupDate(putOut!!))
        assertEquals("FREQ=WEEKLY;BYDAY=TU", yardWeeklyRrule("יום ג׳"))
        val info = mainSource("ui/InfoScreen.kt")
        val yard = info.substringAfter("fun YardWastePage").substringBefore("fun TeremPage")
        assertTrue(yard.contains("הוספת תזכורת שבועית ליומן"))
        assertTrue(yard.contains("CalendarContract.Events.RRULE"))
        assertTrue(yard.contains("ACTION_INSERT"))
    }

    @Test
    fun r7_3_yardSiteRemovedRulesCollapsed() {
        val info = mainSource("ui/InfoScreen.kt")
        val yard = info.substringAfter("fun YardWastePage").substringBefore("fun TeremPage")
        assertFalse(yard.contains("yard.site"))
        assertTrue(yard.contains("הנחיות פינוי גזם"))
        assertFalse(yard.contains("הצגת כל ההנחיות"))
        assertTrue(yard.contains("if (rulesOpen) \"⌃\" else \"⌄\""))
    }

    @Test
    fun r7_4_reportThumbnails() {
        val source = mainSource("ui/Report106Screen.kt")
        val row = source.substringAfter("«צלם» and «מהגלריה» in one row").substringBefore("attached photos")
        assertTrue(row.contains("Row"))
        assertTrue(source.contains("AsyncImage"))
        assertTrue(source.contains("✕"))
    }

    @Test
    fun r7_5_reportLocationAddressAndMap() {
        assertEquals("החרושת 12", hebrewStreetAddress("החרושת", "12", "כתובת אחרת"))
        assertEquals("שורת כתובת", hebrewStreetAddress(null, null, "שורת כתובת"))
        assertEquals(null, hebrewStreetAddress(" ", null, ""))
        assertEquals(ReportMapSource.GOOGLE, chooseMapSource(keyPresent = true, googleOk = null))
        assertEquals(ReportMapSource.OPEN_STREET_MAP, chooseMapSource(keyPresent = true, googleOk = false))
        assertEquals(ReportMapSource.OPEN_STREET_MAP, chooseMapSource(keyPresent = false, googleOk = null))
        assertTrue(isMapImageResponse(200, "image/png"))
        assertFalse(isMapImageResponse(403, "application/json"))
        val screen = mainSource("ui/Report106Screen.kt")
        assertTrue(screen.contains("המיקום שלי"))
        assertTrue(screen.contains("BuildConfig.PLACES_API_KEY"))
        val domain = mainSource("domain/Report106.kt")
        assertTrue(domain.contains("maps.googleapis.com/maps/api/staticmap"))
        assertTrue(domain.contains("staticmap.openstreetmap.de"))
    }

    @Test
    fun version110Part2() {
        val gradle = buildGradle()
        assertTrue(gradle.contains("versionName = \"1.1.1\""))
        assertTrue(gradle.contains("versionCode = 13"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("PLACES_API_KEY"))
        assertTrue(gradle.contains("KN_PLACES_API_KEY"))
    }
}
