package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.AppSettings
import com.galmerom.karmielnow.domain.Course
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.NEWS_SUMMARY_COLLAPSE_LINES
import com.galmerom.karmielnow.domain.Screening
import com.galmerom.karmielnow.domain.courseCityFilterOptions
import com.galmerom.karmielnow.domain.coursesForScreen
import com.galmerom.karmielnow.domain.dealChainDisplayName
import com.galmerom.karmielnow.domain.isFarCourse
import com.galmerom.karmielnow.domain.newsSummaryHasControl
import com.galmerom.karmielnow.domain.newsSummaryMaxLines
import com.galmerom.karmielnow.domain.screeningDayGroups
import com.galmerom.karmielnow.domain.splitCourseSections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Task 038 items 3, 8, 10, 11, 13 (feeds). */
class Kn108FeedsTest {

    // ---- Item 3: news summary collapses by rendered lines ----

    @Test
    fun newsSummaryCollapsedLimitIsFiveRenderedLines() {
        assertEquals(5, NEWS_SUMMARY_COLLAPSE_LINES)
        assertEquals(5, newsSummaryMaxLines(expanded = false))
        assertEquals(Int.MAX_VALUE, newsSummaryMaxLines(expanded = true))
    }

    @Test
    fun longSingleParagraphSummaryGetsExpandControl() {
        // About 580 characters, no '\n': the old line-count helper called
        // this 1 line. Rendered at 5 lines it overflows, so «קרא עוד» shows.
        val summary = "מילה ".repeat(116).trim()
        assertTrue(summary.length in 570..590)
        assertFalse(summary.contains('\n'))
        assertTrue(newsSummaryHasControl(summary, layoutOverflows = true, expanded = false))
        // Once expanded the control stays (as «הסתר טקסט») even though the
        // expanded layout itself no longer overflows.
        assertTrue(newsSummaryHasControl(summary, layoutOverflows = false, expanded = true))
    }

    @Test
    fun shortOrMissingSummaryGetsNoExpandControl() {
        assertFalse(newsSummaryHasControl("תקציר קצר", layoutOverflows = false, expanded = false))
        assertFalse(newsSummaryHasControl(null, layoutOverflows = true, expanded = false))
        assertFalse(newsSummaryHasControl("", layoutOverflows = true, expanded = true))
        assertFalse(newsSummaryHasControl("   ", layoutOverflows = true, expanded = false))
    }

    // ---- Item 8: news push switch, default on ----

    @Test
    fun ynetAlertsDefaultOn() {
        assertTrue(AppSettings().ynetAlerts)
    }

    // ---- Item 10: cinema screenings grouped by date ----

    private fun at(day: LocalDate, hour: Int, minute: Int): Long =
        day.atTime(hour, minute).atZone(JERUSALEM).toInstant().toEpochMilli()

    @Test
    fun screeningsGroupedByDateWithSortedTimeChips() {
        val thursday = LocalDate.of(2026, 12, 17)
        val friday = LocalDate.of(2026, 12, 18)
        val now = at(thursday, 9, 0)
        val groups = screeningDayGroups(
            listOf(
                Screening(start = at(friday, 21, 0)),
                Screening(start = at(thursday, 14, 50)),
                Screening(start = at(thursday, 13, 45)),
                Screening(start = at(thursday, 14, 10)),
            ),
            todayOnly = false,
            now = now,
        )
        assertEquals(2, groups.size)
        assertEquals("יום חמישי, 17.12", groups[0].dateLabel)
        assertEquals(listOf("13:45", "14:10", "14:50"), groups[0].times.map { it.timeLabel })
        assertEquals("יום שישי, 18.12", groups[1].dateLabel)
        assertEquals(listOf("21:00"), groups[1].times.map { it.timeLabel })
    }

    @Test
    fun screeningDateLabelZeroPadsDayAndMonth() {
        val day = LocalDate.of(2027, 1, 5)
        val groups = screeningDayGroups(
            listOf(Screening(start = at(day, 20, 0))),
            todayOnly = false,
            now = at(day, 9, 0),
        )
        assertEquals("יום שלישי, 05.01", groups.single().dateLabel)
    }

    @Test
    fun todayViewKeepsOnlyTodaysScreenings() {
        val thursday = LocalDate.of(2026, 12, 17)
        val friday = LocalDate.of(2026, 12, 18)
        val groups = screeningDayGroups(
            listOf(
                Screening(start = at(friday, 21, 0)),
                Screening(start = at(thursday, 13, 45)),
                Screening(start = at(thursday, 19, 30)),
            ),
            todayOnly = true,
            now = at(thursday, 9, 0),
        )
        assertEquals(1, groups.size)
        assertEquals(thursday, groups.single().date)
        assertEquals(listOf("13:45", "19:30"), groups.single().times.map { it.timeLabel })
    }

    @Test
    fun uniformFlagsShownOncePerDateGroup() {
        val day = LocalDate.of(2026, 12, 17)
        val groups = screeningDayGroups(
            listOf(
                Screening(start = at(day, 13, 45), lang = "אנגלית", dubbed = true),
                Screening(start = at(day, 16, 0), lang = "אנגלית", dubbed = true),
            ),
            todayOnly = false,
            now = at(day, 9, 0),
        )
        val group = groups.single()
        assertEquals("אנגלית · מדובב", group.commonFlags)
        assertTrue(group.times.all { it.flags.isEmpty() })
    }

    @Test
    fun differingFlagsStayOnTheirTimeChips() {
        val day = LocalDate.of(2026, 12, 17)
        val groups = screeningDayGroups(
            listOf(
                Screening(start = at(day, 13, 45), dubbed = true),
                Screening(start = at(day, 16, 0), threeD = true, vip = true),
                Screening(start = at(day, 19, 0)),
            ),
            todayOnly = false,
            now = at(day, 9, 0),
        )
        val group = groups.single()
        assertEquals("", group.commonFlags)
        assertEquals(listOf("מדובב", "3D · VIP", ""), group.times.map { it.flags })
    }

    @Test
    fun noScreeningsNoGroups() {
        assertTrue(screeningDayGroups(emptyList(), todayOnly = false, now = 0L).isEmpty())
        assertTrue(screeningDayGroups(emptyList(), todayOnly = true, now = 0L).isEmpty())
    }

    // ---- Item 11: bold chain name, Hebrew and English ----

    @Test
    fun chainDisplayNameHebrewAndEnglish() {
        assertEquals("מנגו · Mango", dealChainDisplayName(DealChain(nameHe = "מנגו", nameEn = "Mango")))
        assertEquals("מנגו", dealChainDisplayName(DealChain(nameHe = "מנגו", nameEn = "")))
        assertEquals("Mango", dealChainDisplayName(DealChain(nameHe = "", nameEn = "Mango")))
        assertEquals("Mango", dealChainDisplayName(DealChain(nameHe = "Mango", nameEn = "Mango")))
        assertEquals("Mango", dealChainDisplayName(DealChain(nameHe = " Mango ", nameEn = "mango")))
        assertEquals("", dealChainDisplayName(DealChain(nameHe = " ", nameEn = "")))
    }

    // ---- Item 13: «רחוק יותר» courses ----

    private fun course(id: String, city: String, category: String = "ספורט", day: String = "sun") =
        Course(id = id, name = "חוג $id", category = category, city = city, weekdays = listOf(day))

    @Test
    fun farCourseIsKnownCityOutsideKarmielAndMisgav() {
        assertFalse(isFarCourse(course("a", "כרמיאל")))
        assertFalse(isFarCourse(course("b", "משגב")))
        assertFalse(isFarCourse(course("c", "")))
        assertFalse(isFarCourse(course("d", "  כרמיאל  ")))
        assertTrue(isFarCourse(course("e", "עכו")))
        assertTrue(isFarCourse(course("f", "נהריה")))
        assertTrue(isFarCourse(course("g", "קרית מוצקין")))
        assertTrue(isFarCourse(course("h", "חיפה")))
    }

    @Test
    fun splitCourseSectionsKeepsNearFirstAndOrder() {
        val sections = splitCourseSections(
            listOf(
                course("far1", "עכו"),
                course("near1", "כרמיאל"),
                course("far2", "חיפה"),
                course("near2", "משגב"),
                course("near3", ""),
            ),
        )
        assertEquals(listOf("near1", "near2", "near3"), sections.near.map { it.id })
        assertEquals(listOf("far1", "far2"), sections.far.map { it.id })
    }

    @Test
    fun noFarCoursesMeansEmptyFarSection() {
        val sections = splitCourseSections(listOf(course("a", "כרמיאל"), course("b", "משגב")))
        assertTrue(sections.far.isEmpty())
        assertEquals(2, sections.near.size)
    }

    @Test
    fun cityFilterOptionsAddFarCitiesFromData() {
        val options = courseCityFilterOptions(
            listOf(
                course("a", "כרמיאל"),
                course("b", "חיפה"),
                course("c", "עכו"),
                course("d", "חיפה"),
                course("e", "משגב"),
                course("f", ""),
            ),
        )
        assertEquals(
            listOf("" to "הכל", "כרמיאל" to "כרמיאל", "משגב" to "משגב", "חיפה" to "חיפה", "עכו" to "עכו"),
            options,
        )
    }

    @Test
    fun cityFilterOptionsWithoutFarCitiesStayAsBefore() {
        val options = courseCityFilterOptions(listOf(course("a", "כרמיאל"), course("b", "")))
        assertEquals(listOf("" to "הכל", "כרמיאל" to "כרמיאל", "משגב" to "משגב"), options)
    }

    @Test
    fun filtersApplyToFarCoursesToo() {
        val courses = listOf(
            course("near", "כרמיאל"),
            course("far-hit", "עכו"),
            course("far-wrong-day", "עכו", day = "mon"),
            course("far-wrong-category", "עכו", category = "אומנות"),
        )
        val shown = coursesForScreen(courses, "ספורט", "sun", "", "עכו", "", now = 0L)
        assertEquals(listOf("far-hit"), shown.map { it.id })
        val all = coursesForScreen(courses, "", "", "", "", "", now = 0L)
        assertEquals(listOf("near"), splitCourseSections(all).near.map { it.id })
        assertEquals(3, splitCourseSections(all).far.size)
    }
}
