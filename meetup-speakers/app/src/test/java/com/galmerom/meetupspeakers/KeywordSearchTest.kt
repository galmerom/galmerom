package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordSearchTest {

    private val groups = synonymGroupsWithRemote(emptyList())

    private val cloudCyber = speaker(id = "a", name = "Speaker A")
    private val product = speaker(
        id = "b",
        name = "Speaker B",
        domains = listOf("מוצר"),
        subcategories = listOf("אסטרטגיית מוצר"),
        company = "Product Example",
        title = "Product Manager",
        headline = "Product leader",
        shortBio = "Builds product strategy.",
        linkedinUrl = "https://www.linkedin.com/in/speaker-b",
        talks = listOf(
            Talk(date = "2026-02-01", eventTitle = "Product Meetup", talkTitle = "Roadmaps"),
        ),
    )
    private val ciso = speaker(
        id = "c",
        name = "Speaker C",
        title = "Chief Information Security Officer",
        headline = "Security executive",
        company = "Example Bank",
        subcategories = emptyList(),
        shortBio = "",
        linkedinUrl = "https://www.linkedin.com/in/speaker-c",
        talks = emptyList(),
    )
    private val all = listOf(cloudCyber, product, ciso)

    @Test
    fun parseSplitsOnBothCommasTrimsAndDedupes() {
        assertEquals(
            listOf("סייבר", "ענן", "CISO"),
            parseKeywords(" סייבר , ענן , CISO "),
        )
        assertEquals(listOf("סייבר", "ענן"), parseKeywords("סייבר، ענן"))
        assertEquals(listOf("Cloud"), parseKeywords("Cloud, cloud, ,CLOUD"))
        assertEquals(emptyList<String>(), parseKeywords(" , ، "))
        assertEquals(listOf("ענן"), parseKeywords("ענן"))
    }

    @Test
    fun hebrewKeywordMatchesEnglishEquivalent() {
        // Exact Hebrew match (subcategory) wins the label.
        val results = searchSpeakers(all, listOf("ענן"), KeywordMode.ANY, groups)
        assertEquals(listOf("a"), results.map { it.speaker.id })
        assertEquals("ענן", results[0].matches[0].label)
        // Without the Hebrew term, the match comes through the equivalent.
        val englishOnly = cloudCyber.copy(subcategories = emptyList())
        val viaEquivalent = searchSpeakers(
            listOf(englishOnly), listOf("ענן"), KeywordMode.ANY, groups,
        )
        assertEquals("ענן (Cloud)", viaEquivalent[0].matches[0].label)
    }

    @Test
    fun englishKeywordMatchesHebrewEquivalent() {
        val hebrewOnly = speaker(
            id = "h",
            name = "Speaker H",
            domains = listOf("סייבר"),
            subcategories = emptyList(),
            title = "מומחה אבטחה",
            headline = "",
            shortBio = "",
            company = "Example",
            talks = emptyList(),
            linkedinUrl = "https://www.linkedin.com/in/speaker-h",
        )
        val results = searchSpeakers(listOf(hebrewOnly), listOf("cyber"), KeywordMode.ANY, groups)
        assertEquals(listOf("h"), results.map { it.speaker.id })
        assertEquals("cyber (סייבר)", results[0].matches[0].label)
    }

    @Test
    fun cisoMatchesFullTitle() {
        val results = searchSpeakers(all, listOf("CISO"), KeywordMode.ANY, groups)
        assertEquals(listOf("c"), results.map { it.speaker.id })
        assertEquals(
            "CISO (Chief Information Security Officer)",
            results[0].matches[0].label,
        )
    }

    @Test
    fun approvedEquivalentsExist() {
        val pairs = listOf(
            "סייבר" to "Cyber",
            "ענן" to "Cloud",
            "בינה מלאכותית" to "AI",
            "אבטחה" to "Security",
            "מוצר" to "Product",
            "יזמות" to "Startup",
            "נתונים" to "Data",
            "סוכנים" to "Agentic",
        )
        for ((hebrew, english) in pairs) {
            assertTrue(
                hebrew + " -> " + english,
                equivalentsFor(hebrew, groups).any { it.equals(english, ignoreCase = true) },
            )
            assertTrue(
                english + " -> " + hebrew,
                equivalentsFor(english, groups).any { it == hebrew },
            )
        }
    }

    @Test
    fun remoteSynonymsMergeWithBuiltIn() {
        val merged = synonymGroupsWithRemote(listOf(listOf("ענן", "מחשוב ענן")))
        val equivalents = equivalentsFor("cloud", merged)
        assertTrue(equivalents.any { it == "מחשוב ענן" })
        assertTrue(equivalents.any { it == "ענן" })
    }

    @Test
    fun anyVersusAllModes() {
        val keywords = listOf("ענן", "מוצר")
        val any = searchSpeakers(all, keywords, KeywordMode.ANY, groups)
        assertEquals(setOf("a", "b"), any.map { it.speaker.id }.toSet())
        val allMode = searchSpeakers(all, keywords, KeywordMode.ALL, groups)
        assertTrue(allMode.isEmpty())
        val both = searchSpeakers(all, listOf("סייבר", "ענן"), KeywordMode.ALL, groups)
        assertEquals(listOf("a"), both.map { it.speaker.id })
    }

    @Test
    fun searchedFieldsCoverNameCompanyTitleBioTalksAndTags() {
        assertEquals(
            listOf("a"),
            searchSpeakers(all, listOf("Speaker A"), KeywordMode.ANY, groups)
                .map { it.speaker.id },
        )
        assertEquals(
            listOf("b"),
            searchSpeakers(all, listOf("Product Example"), KeywordMode.ANY, groups)
                .map { it.speaker.id },
        )
        assertEquals(
            listOf("b"),
            searchSpeakers(all, listOf("Roadmaps"), KeywordMode.ANY, groups)
                .map { it.speaker.id },
        )
        assertEquals(
            listOf("a"),
            searchSpeakers(all, listOf("אבטחת ענן"), KeywordMode.ANY, groups)
                .map { it.speaker.id },
        )
        // Case-insensitive substring for English.
        assertEquals(
            listOf("a"),
            searchSpeakers(all, listOf("cloud secur"), KeywordMode.ANY, groups)
                .map { it.speaker.id },
        )
    }

    @Test
    fun keywordSearchCombinesWithFilters() {
        val results = applySpeakerQuery(
            speakers = all,
            blocklist = Blocklist(),
            filters = SpeakerFilters(domain = "מוצר"),
            keywordState = KeywordState(text = "ענן, מוצר"),
            synonymGroups = groups,
        )
        assertEquals(listOf("b"), results.map { it.speaker.id })
    }

    @Test
    fun removingOneChipKeepsOthersAndMode() {
        val state = KeywordState(text = "סייבר, ענן, CISO", mode = KeywordMode.ALL)
        val removed = state.remove("ענן")
        assertEquals(listOf("סייבר", "CISO"), removed.keywords)
        assertEquals(KeywordMode.ALL, removed.mode)
    }

    @Test
    fun clearRemovesAllKeywords() {
        val state = KeywordState(text = "סייבר, ענן", mode = KeywordMode.ALL)
        assertEquals(emptyList<String>(), state.clear().keywords)
        assertEquals(KeywordMode.ALL, state.clear().mode)
    }

    @Test
    fun highlightRangesFindAllOccurrences() {
        val ranges = highlightRanges("Cloud and cloud security", listOf("cloud"))
        assertEquals(listOf(0..4, 10..14), ranges)
        assertTrue(highlightRanges("nothing here", listOf("ענן")).isEmpty())
    }

    @Test
    fun emptyKeywordsReturnEveryone() {
        val results = searchSpeakers(all, emptyList(), KeywordMode.ANY, groups)
        assertEquals(3, results.size)
        assertTrue(results.all { it.matches.isEmpty() })
    }
}
