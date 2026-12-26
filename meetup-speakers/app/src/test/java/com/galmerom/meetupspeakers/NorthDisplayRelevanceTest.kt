package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NorthDisplayRelevanceTest {

    @Test
    fun northDefinitionsAreIndependent() {
        // Lives in Haifa (residence north) but only spoke in Haifa (not talk north).
        val haifa = speaker(livesInNorth = true, spokeInNorth = false)
        assertEquals(listOf("גר בצפון"), northBadges(haifa))
        // Lives in the center but spoke in the Krayot-and-north area.
        val spokeNorth = speaker(livesInNorth = false, spokeInNorth = true)
        assertEquals(listOf("הרצה בצפון"), northBadges(spokeNorth))
        val both = speaker(livesInNorth = true, spokeInNorth = true)
        assertEquals(listOf("גר בצפון", "הרצה בצפון"), northBadges(both))
        val neither = speaker(livesInNorth = false, spokeInNorth = false)
        assertTrue(northBadges(neither).isEmpty())
    }

    @Test
    fun unknownCityShowsNothing() {
        assertNull(speaker(city = "").displayCity)
        assertNull(speaker(city = "  ").displayCity)
        assertEquals("חיפה", speaker(city = "חיפה").displayCity)
        // Manual correction wins over the collected city.
        assertEquals(
            "כרמיאל",
            speaker(city = "חיפה").copy(cityManual = "כרמיאל").displayCity,
        )
        assertEquals(
            "חיפה",
            speaker(city = "חיפה").copy(cityManual = " ").displayCity,
        )
    }

    @Test
    fun newThisWeekByAddedAt() {
        val now = 1_800_000_000_000L
        assertTrue(isNewThisWeek(now, now))
        assertTrue(isNewThisWeek(now - NEW_THIS_WEEK_MILLIS, now))
        assertFalse(isNewThisWeek(now - NEW_THIS_WEEK_MILLIS - 1, now))
        assertFalse(isNewThisWeek(null, now))
        assertFalse(isNewThisWeek(now + 60_000, now))
    }

    @Test
    fun greenCircleUsesTalkCount() {
        assertEquals(7, greenCircleCount(speaker(talkCount = 7)))
        assertEquals(0, greenCircleCount(speaker(talkCount = 0)))
        assertEquals(0, greenCircleCount(speaker(talkCount = -3)))
        assertEquals("מספר מיטאפים בשנתיים האחרונות", MEETUP_COUNT_TOOLTIP)
    }

    @Test
    fun irrelevantHiddenFromMainList() {
        val speakers = listOf(
            speaker(id = "a", name = "Speaker A", relevance = Relevance.INTERESTING),
            speaker(
                id = "b", name = "Speaker B", relevance = Relevance.IRRELEVANT,
                linkedinUrl = "https://www.linkedin.com/in/speaker-b",
            ),
            speaker(
                id = "c", name = "Speaker C", relevance = Relevance.NONE,
                linkedinUrl = "https://www.linkedin.com/in/speaker-c",
            ),
        )
        val results = applySpeakerQuery(
            speakers, Blocklist(), SpeakerFilters(), KeywordState(),
            synonymGroupsWithRemote(emptyList()),
        )
        assertEquals(setOf("a", "c"), results.map { it.speaker.id }.toSet())
    }

    @Test
    fun resetClearsBothMarksWithoutTouchingAnythingElse() {
        val speakers = listOf(
            speaker(
                id = "a", relevance = Relevance.INTERESTING, sharonRating = 5,
                notes = "note", contactNotes = "contact",
                outreachStatus = OutreachStatus.AGREED,
            ),
            speaker(
                id = "b", relevance = Relevance.IRRELEVANT, sharonRating = 2,
                linkedinUrl = "https://www.linkedin.com/in/speaker-b",
                deleted = true,
            ),
        )
        val reset = resetRelevance(speakers)
        assertTrue(reset.all { it.relevance == Relevance.NONE })
        assertEquals(5, reset[0].sharonRating)
        assertEquals("note", reset[0].notes)
        assertEquals("contact", reset[0].contactNotes)
        assertEquals(OutreachStatus.AGREED, reset[0].outreachStatus)
        assertEquals(2, reset[1].sharonRating)
        assertTrue(reset[1].deleted)
    }

    @Test
    fun defaultSortRatingThenTalkCountThenAutomaticOrdering() {
        val unratedManyTalks = speaker(
            id = "u", name = "Speaker U", talkCount = 20, spokeInNorth = true,
            recentlyActive = true, linkedinUrl = "https://www.linkedin.com/in/speaker-u",
        )
        val ratedFive = speaker(
            id = "r5", name = "Speaker R", sharonRating = 5, talkCount = 1,
            linkedinUrl = "https://www.linkedin.com/in/speaker-r",
        )
        val ratedFourNorth = speaker(
            id = "r4n", name = "Speaker N", sharonRating = 4, talkCount = 1,
            spokeInNorth = true, linkedinUrl = "https://www.linkedin.com/in/speaker-n",
        )
        val ratedFourActive = speaker(
            id = "r4a", name = "Speaker A", sharonRating = 4, talkCount = 9,
            recentlyActive = true, linkedinUrl = "https://www.linkedin.com/in/speaker-a",
        )
        val ratedFourPlain = speaker(
            id = "r4p", name = "Speaker P", sharonRating = 4, talkCount = 3,
            linkedinUrl = "https://www.linkedin.com/in/speaker-p",
        )
        val sorted = sortSpeakers(
            listOf(unratedManyTalks, ratedFourPlain, ratedFourActive, ratedFive, ratedFourNorth),
            SpeakerSort.SHARON_RATING,
        )
        assertEquals(
            listOf("r5", "r4a", "r4p", "r4n", "u"),
            sorted.map { it.id },
        )
    }

    @Test
    fun optionalSorts() {
        val a = speaker(
            id = "a", name = "Speaker B", talkCount = 1, lastTalkDate = "2026-03-01",
        )
        val b = speaker(
            id = "b", name = "Speaker A", talkCount = 9, lastTalkDate = "2025-01-01",
            linkedinUrl = "https://www.linkedin.com/in/speaker-b",
        )
        assertEquals(
            listOf("b", "a"),
            sortSpeakers(listOf(a, b), SpeakerSort.TALK_COUNT).map { it.id },
        )
        assertEquals(
            listOf("b", "a"),
            sortSpeakers(listOf(a, b), SpeakerSort.NAME).map { it.id },
        )
        assertEquals(
            listOf("a", "b"),
            sortSpeakers(listOf(a, b), SpeakerSort.RECENT_TALK).map { it.id },
        )
    }

    @Test
    fun ratingToggle() {
        assertEquals(4, toggledRating(null, 4))
        assertNull(toggledRating(4, 4))
        assertEquals(2, toggledRating(4, 2))
        assertEquals(5, toggledRating(null, 9))
    }

    @Test
    fun initialsAndDateDisplay() {
        assertEquals("SO", initials("Speaker One"))
        assertEquals("S", initials("Speaker"))
        assertEquals("?", initials("  "))
        assertEquals("15.01.2026", formatDateDisplay("2026-01-15"))
        assertEquals("", formatDateDisplay(""))
    }

    @Test
    fun talksNewestFirst() {
        val s = speaker(
            talks = listOf(
                Talk(date = "2025-05-01", eventTitle = "Old"),
                Talk(date = "2026-05-01", eventTitle = "New"),
            ),
        )
        assertEquals(listOf("New", "Old"), talksNewestFirst(s).map { it.eventTitle })
        assertEquals("New", s.recentTalk?.eventTitle)
    }
}
