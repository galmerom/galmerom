package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Version 1.1.2: two-option location filters, lists open on the first custom list, empty custom category hint. */
class MeetupSpeakersV112Test {

    private val north = speaker(id = "a", name = "A")
    private val center = speaker(
        id = "b", name = "B", city = "תל אביב", residenceRegion = "rest",
        livesInNorth = false, spokeInNorth = true,
    )
    private val abroad = speaker(
        id = "c", name = "C", city = "", residenceRegion = "abroad",
        livesInNorth = false, talks = emptyList(), physicalTalksInIsrael = 0,
    )
    private val unknown = speaker(
        id = "d", name = "D", city = "", residenceRegion = "unknown",
        livesInNorth = false, talks = emptyList(), physicalTalksInIsrael = 0,
    )
    private val all = listOf(north, center, abroad, unknown)

    private fun ids(filters: SpeakerFilters): List<String> =
        all.filter { matchesFilters(it, filters) }.map { it.id }

    @Test
    fun residenceFilterHasExactlyTwoOptions() {
        assertEquals(listOf("הכל", "צפון הארץ"), ResidenceFilter.entries.map { it.hebrew })
    }

    @Test
    fun talkLocationFilterHasExactlyTwoOptions() {
        assertEquals(listOf("הכל", "צפון הארץ"), TalkLocationFilter.entries.map { it.hebrew })
    }

    @Test
    fun residenceAllHidesAbroadAndKeepsUnknown() {
        assertEquals(listOf("a", "b", "d"), ids(SpeakerFilters(residence = ResidenceFilter.ALL_COUNTRY)))
        assertFalse("c" in ids(SpeakerFilters()))
        assertEquals(listOf("a"), ids(SpeakerFilters(residence = ResidenceFilter.NORTH)))
    }

    @Test
    fun talkLocationAllShowsEveryoneInIsraelView() {
        assertEquals(listOf("a", "b", "d"), ids(SpeakerFilters(talkLocation = TalkLocationFilter.ALL_COUNTRY)))
        assertEquals(listOf("b"), ids(SpeakerFilters(talkLocation = TalkLocationFilter.NORTH)))
    }

    @Test
    fun listsScreenOpensOnFirstCustomListWhenCustomListsExist() {
        val lists = listOf(
            NamedSpeakerList(id = "l1", name = "דיפנס וביטחון"),
            NamedSpeakerList(id = "l2", name = "פינטק"),
        )
        assertEquals("l1", initialListsScreenListId(lists))
    }

    @Test
    fun listsScreenFallsBackToDefaultInterestingWhenNoCustomLists() {
        assertNull(initialListsScreenListId(emptyList()))
        val hiddenOnly = visibleSpeakerLists(
            listOf(NamedSpeakerList(id = "h1", name = "מוסתרת")),
            setOf("h1"),
        )
        assertNull(initialListsScreenListId(hiddenOnly))
    }

    @Test
    fun emptyCustomCategoryShowsAssignmentHint() {
        assertEquals(
            "עדיין לא שויכו מרצים לקטגוריה הזו — אפשר לשייך מרצים מתוך הכרטיס שלהם",
            EMPTY_CUSTOM_CATEGORY_HINT,
        )
        assertEquals(
            EMPTY_CUSTOM_CATEGORY_HINT,
            speakersEmptyMessage(hasKeywords = false, customCategoryId = "c_x", customCategoryMemberCount = 0),
        )
        assertEquals(
            "אין מרצים שמתאימים לסינון",
            speakersEmptyMessage(hasKeywords = false, customCategoryId = "c_x", customCategoryMemberCount = 5),
        )
        assertEquals(
            "אין מרצים שמתאימים לסינון",
            speakersEmptyMessage(hasKeywords = false, customCategoryId = null, customCategoryMemberCount = 0),
        )
        assertEquals(
            "לא נמצאו מרצים שמתאימים למילות המפתח",
            speakersEmptyMessage(hasKeywords = true, customCategoryId = null, customCategoryMemberCount = 0),
        )
        assertTrue(EMPTY_CUSTOM_CATEGORY_HINT.contains("הכרטיס"))
    }
}
