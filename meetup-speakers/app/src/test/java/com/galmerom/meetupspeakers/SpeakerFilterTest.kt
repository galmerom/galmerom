package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerFilterTest {

    private val cyberNorth = speaker(id = "a", name = "Speaker A")
    private val productCenter = speaker(
        id = "b",
        name = "Speaker B",
        domains = listOf("מוצר"),
        subcategories = listOf("אסטרטגיית מוצר"),
        city = "תל אביב",
        residenceRegion = "rest",
        livesInNorth = false,
        spokeInNorth = true,
        outreachStatus = OutreachStatus.CONTACTED,
        linkedinUrl = "https://www.linkedin.com/in/speaker-b",
        talks = listOf(
            Talk(date = "2026-02-01", eventTitle = "Product North", locationBucket = "north", city = "כרמיאל"),
        ),
    )
    private val abroad = speaker(
        id = "c",
        name = "Speaker C",
        city = "",
        residenceRegion = "abroad",
        livesInNorth = false,
        linkedinUrl = "https://www.linkedin.com/in/speaker-c",
        talks = emptyList(),
        physicalTalksInIsrael = 0,
    )
    private val unknown = speaker(
        id = "d",
        name = "Speaker D",
        city = "",
        residenceRegion = "unknown",
        livesInNorth = false,
        linkedinUrl = "https://www.linkedin.com/in/speaker-d",
        talks = emptyList(),
        physicalTalksInIsrael = 0,
    )
    private val all = listOf(cyberNorth, productCenter, abroad, unknown)

    private fun ids(filters: SpeakerFilters): List<String> =
        all.filter { matchesFilters(it, filters) }.map { it.id }

    @Test
    fun domainFilter() {
        assertEquals(listOf("a", "d"), ids(SpeakerFilters(domain = "סייבר")))
        assertEquals(listOf("b"), ids(SpeakerFilters(domain = "מוצר")))
        assertEquals(3, ids(SpeakerFilters(domain = null)).size)
    }

    @Test
    fun subcategoryFilter() {
        assertEquals(listOf("b"), ids(SpeakerFilters(subcategory = "אסטרטגיית מוצר")))
        assertEquals(listOf("a", "d"), ids(SpeakerFilters(subcategory = "אבטחת ענן")))
    }

    @Test
    fun subcategoryOptionsDependOnDomainFromTaxonomy() {
        val taxonomy = Taxonomy(
            subcategoriesByDomain = mapOf(
                "סייבר" to listOf("אבטחת ענן", "AppSec"),
                "מוצר" to listOf("אסטרטגיית מוצר"),
            ),
        )
        assertEquals(
            listOf("אבטחת ענן", "AppSec"),
            subcategoryOptions(taxonomy, "סייבר", all),
        )
        assertEquals(
            listOf("אבטחת ענן", "AppSec", "אסטרטגיית מוצר"),
            subcategoryOptions(taxonomy, null, all),
        )
    }

    @Test
    fun subcategoryOptionsFallBackToSpeakerValues() {
        val options = subcategoryOptions(Taxonomy(), "מוצר", all)
        assertEquals(listOf("אסטרטגיית מוצר"), options)
    }

    @Test
    fun changingDomainResetsForeignSubcategory() {
        val taxonomy = Taxonomy(
            subcategoriesByDomain = mapOf(
                "סייבר" to listOf("אבטחת ענן"),
                "מוצר" to listOf("אסטרטגיית מוצר"),
            ),
        )
        val filters = SpeakerFilters(domain = "סייבר", subcategory = "אבטחת ענן")
        val changed = filters.withDomain("מוצר", taxonomy, all)
        assertEquals("מוצר", changed.domain)
        assertNull(changed.subcategory)
        val kept = filters.withDomain(null, taxonomy, all)
        assertEquals("אבטחת ענן", kept.subcategory)
    }

    @Test
    fun residenceDefaultAllCountryIsIsraelPlusUnknown() {
        // Default «כל הארץ» excludes abroad but keeps unknown.
        assertEquals(
            listOf("a", "b", "d"),
            ids(SpeakerFilters(residence = ResidenceFilter.ALL_COUNTRY)),
        )
    }

    @Test
    fun residenceFilters() {
        assertEquals(listOf("a"), ids(SpeakerFilters(residence = ResidenceFilter.NORTH)))
        assertEquals(listOf("b"), ids(SpeakerFilters(residence = ResidenceFilter.REST)))
        assertEquals(listOf("c"), ids(SpeakerFilters(residence = ResidenceFilter.ABROAD)))
        assertEquals(listOf("d"), ids(SpeakerFilters(residence = ResidenceFilter.UNKNOWN)))
    }

    @Test
    fun talkLocationFilters() {
        assertEquals(3, ids(SpeakerFilters(talkLocation = TalkLocationFilter.ALL_COUNTRY)).size)
        // Krayot line and north only: the Haifa talk does not count as north.
        assertEquals(listOf("b"), ids(SpeakerFilters(talkLocation = TalkLocationFilter.NORTH)))
        // Rest of the country includes a Haifa talk.
        assertEquals(listOf("a"), ids(SpeakerFilters(talkLocation = TalkLocationFilter.REST)))
    }

    @Test
    fun outreachFilter() {
        assertEquals(
            listOf("b"),
            ids(SpeakerFilters(outreach = OutreachStatus.CONTACTED)),
        )
        assertEquals(
            listOf("a", "d"),
            ids(SpeakerFilters(outreach = OutreachStatus.NOT_CONTACTED)),
        )
    }

    @Test
    fun filtersCombineWithAnd() {
        val filters = SpeakerFilters(
            domain = "מוצר",
            residence = ResidenceFilter.REST,
            talkLocation = TalkLocationFilter.NORTH,
            outreach = OutreachStatus.CONTACTED,
        )
        assertEquals(listOf("b"), ids(filters))
        assertTrue(ids(filters.copy(domain = "סייבר")).isEmpty())
    }

    @Test
    fun fiveDomains() {
        assertEquals(listOf("הייטק", "AI", "מוצר", "יזמות", "סייבר"), Domains.ALL)
        assertFalse(Domains.ALL.isEmpty())
    }
}
