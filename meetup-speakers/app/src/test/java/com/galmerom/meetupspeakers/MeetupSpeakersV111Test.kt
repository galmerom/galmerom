package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Version 1.1.1: construction searches must not pull in software speakers. */
class MeetupSpeakersV111Test {

    private fun sub(id: String, subcategory: String, domain: String = ""): Speaker =
        speaker(
            id = id, name = id, title = "", headline = "", shortBio = "",
            domains = if (domain.isEmpty()) emptyList() else listOf(domain),
            subcategories = listOf(subcategory), talks = emptyList(),
        )

    private val software = sub("software", "פיתוח תוכנה וארכיטקטורה", "הייטק")
    private val softwareEnglish = sub("softwareEnglish", "Software Architecture", "הייטק")
    private val cloud = sub("cloud", "תשתיות וענן", "הייטק")
    private val cloudEnglish = sub("cloudEnglish", "Cloud Infrastructure", "הייטק")

    // Same shape as the live Firestore group that used to merge into construction.
    private val remote = listOf(
        listOf("ארכיטקטורה", "Architecture", "System Design"),
        listOf("ענן", "Cloud", "AWS", "GCP", "Azure"),
    )

    private fun regular(query: String, speakers: List<Speaker>, groups: List<List<String>>): Set<String> =
        applySpeakerQuery(
            speakers, Blocklist(), SpeakerFilters(),
            KeywordState(text = query), groups,
        ).map { it.speaker.id }.toSet()

    private fun smart(speakers: List<Speaker>): SmartSearchOutcome =
        smartSearch(
            buildSpeakerSearchIndex(speakers, Blocklist()),
            SpeakerFilters(),
            KeywordState(text = "construction"),
            SpeakerSort.NAME,
        )

    @Test
    fun regularConstructionExcludesSoftwareArchitecture() {
        val speakers = listOf(
            software, softwareEnglish, cloud,
            sub("construction", "Construction"),
            sub("hebrew", "בנייה"),
            sub("hebrewShort", "בניה"),
            sub("architect", "אדריכלות"),
            sub("proptech", "PropTech"),
            sub("realEstate", "נדל\"ן"),
        )
        val expected = setOf(
            "construction", "hebrew", "hebrewShort", "architect", "proptech", "realEstate",
        )
        for (groups in listOf(DEFAULT_SYNONYM_GROUPS, synonymGroupsWithRemote(remote))) {
            assertEquals(expected, regular("construction", speakers, groups))
        }
    }

    @Test
    fun remoteArchitectureGroupStillWorksOnItsOwn() {
        val groups = synonymGroupsWithRemote(remote)
        val speakers = listOf(software, softwareEnglish, sub("builder", "בנייה"))
        assertEquals(
            setOf("software", "softwareEnglish"),
            regular("architecture", speakers, groups),
        )
    }

    @Test
    fun smartConstructionExcludesSoftwareAndCloudInfrastructure() {
        val speakers = listOf(
            software, softwareEnglish, cloud, cloudEnglish,
            sub("construction", "Construction"),
            sub("contech", "ConTech"),
            sub("proptech", "PropTech"),
            sub("architect", "אדריכלות"),
        )
        val outcome = smart(speakers)
        assertFalse(outcome.expandedUsed)
        assertEquals(
            setOf("construction", "contech", "proptech", "architect"),
            outcome.results.map { it.speaker.id }.toSet(),
        )
    }

    @Test
    fun smartConstructionFallbackAlsoExcludesSoftwareAndCloud() {
        val outcome = smart(
            listOf(software, softwareEnglish, cloud, cloudEnglish, sub("architect", "אדריכלות")),
        )
        assertTrue(outcome.expandedUsed)
        assertEquals(listOf("architect"), outcome.results.map { it.speaker.id })
    }

    @Test
    fun constructionDictionariesKeepBuildingTermsOnly() {
        val forbidden = setOf("architecture", "ארכיטקטורה", "תשתיות", "infrastructure")
        val groups = listOf(
            equivalentsFor("construction", DEFAULT_SYNONYM_GROUPS),
            SMART_SEARCH_SYNONYM_GROUPS.first { "construction" in it },
        )
        for (group in groups) {
            assertTrue(group.none { it.lowercase() in forbidden })
            assertTrue(group.containsAll(listOf("construction", "בנייה", "אדריכלות", "proptech")))
        }
    }
}
