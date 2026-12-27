package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Version 1.0.6 checks (task 097): fast speaker search with an in-memory
 * index, a 250 ms typing debounce and background execution. Results,
 * order and matched terms must be identical to the previous search.
 */
class MeetupSpeakersV106Test {

    private val categories = listOf(
        CustomCategory(id = "cat-cloud", name = "מומחי ענן"),
        CustomCategory(id = "cat-data", name = "אנשי דאטה"),
    )

    private fun fixtureSpeakers(): List<Speaker> = listOf(
        speaker(
            id = "cloud-he",
            name = "Dana Levi",
            talkCount = 5,
            sharonRating = 4,
        ).copy(
            nameHe = "דנה לוי",
            customCategoryIds = listOf("cat-cloud"),
        ),
        speaker(
            id = "data-en",
            name = "Noam Cohen",
            domains = listOf("דאטה"),
            subcategories = listOf("Data Science"),
            title = "Data Platform Lead",
            headline = "Big Data and Analytics",
            company = "DataWorks",
            shortBio = "Builds data pipelines.",
            talkCount = 9,
            sharonRating = 5,
            talks = listOf(
                Talk(
                    eventId = "event-data",
                    date = "2026-02-01",
                    eventTitle = "Galilee Data Evening",
                    talkTitle = "Streaming Analytics",
                    summary = "Real time data processing.",
                    locationBucket = "north",
                ),
            ),
            lastTalkDate = "2026-02-01",
        ).copy(
            nameHe = "נועם כהן",
            customCategoryIds = listOf("cat-data"),
        ),
        speaker(
            id = "irrelevant-cloud",
            name = "Irrelevant Cloud",
            relevance = Relevance.IRRELEVANT,
            talkCount = 20,
            sharonRating = 5,
        ),
        speaker(
            id = "deleted-cloud",
            name = "Deleted Cloud",
            deleted = true,
            talkCount = 30,
            sharonRating = 5,
        ),
        speaker(
            id = "blocked-cloud",
            name = "Blocked Cloud",
            linkedinUrl = "https://www.linkedin.com/in/blocked-cloud",
            talkCount = 40,
            sharonRating = 5,
        ),
        speaker(
            id = "plain",
            name = "Plain Speaker",
            domains = listOf("מוצר"),
            subcategories = emptyList(),
            title = "Product Manager",
            headline = "Product Strategy",
            company = "ProductCo",
            shortBio = "Leads product teams.",
            talks = emptyList(),
            talkCount = 1,
            lastTalkDate = "",
        ),
    )

    private val blocklist = Blocklist(
        linkedinUrls = setOf("https://www.linkedin.com/in/blocked-cloud"),
    )

    private fun resultSignature(results: List<SpeakerSearchResult>): List<String> =
        results.map { result ->
            result.speaker.id + "|" + result.matches.joinToString(",") {
                it.keyword + "=" + it.matchedTerm
            }
        }

    // ------------------------------------------------------------ parity

    @Test
    fun indexedQueryParityAcrossModesSortsAndFilters() {
        val speakers = fixtureSpeakers()
        val index = buildSpeakerSearchIndex(speakers, blocklist, categories)
        val keywordStates = listOf(
            KeywordState(text = "ענן", mode = KeywordMode.ANY),
            KeywordState(text = "ענן, דאטה", mode = KeywordMode.ANY),
            KeywordState(text = "ענן, סייבר", mode = KeywordMode.ALL),
            KeywordState(text = "Cloud, data", mode = KeywordMode.ALL),
            KeywordState(text = "מומחי ענן", mode = KeywordMode.ANY),
            KeywordState(text = "Streaming", mode = KeywordMode.ANY),
            KeywordState(text = "", mode = KeywordMode.ANY),
        )
        val filterSets = listOf(
            SpeakerFilters(),
            SpeakerFilters(domain = "סייבר"),
            SpeakerFilters(customCategoryId = "cat-cloud"),
            SpeakerFilters(residence = ResidenceFilter.NORTH),
            SpeakerFilters(talkLocation = TalkLocationFilter.NORTH),
        )
        for (keywordState in keywordStates) {
            for (filters in filterSets) {
                for (sort in SpeakerSort.entries) {
                    for (includeIrrelevant in listOf(false, true)) {
                        val expected = applySpeakerQuery(
                            speakers = speakers,
                            blocklist = blocklist,
                            filters = filters,
                            keywordState = keywordState,
                            synonymGroups = DEFAULT_SYNONYM_GROUPS,
                            sort = sort,
                            includeIrrelevant = includeIrrelevant,
                            customCategories = categories,
                        )
                        val actual = applySpeakerQuery(
                            index = index,
                            filters = filters,
                            keywordState = keywordState,
                            synonymGroups = DEFAULT_SYNONYM_GROUPS,
                            sort = sort,
                            includeIrrelevant = includeIrrelevant,
                        )
                        assertEquals(
                            "keyword=" + keywordState + " filters=" + filters +
                                " sort=" + sort + " includeIrrelevant=" +
                                includeIrrelevant,
                            resultSignature(expected),
                            resultSignature(actual),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun indexedSearchKeepsMatchedTermPriority() {
        val speakers = fixtureSpeakers()
        val index = buildSpeakerSearchIndex(speakers, blocklist, categories)
        // Typed keyword first: «ענן» matches the custom category name, so
        // the label stays «ענן», not «ענן (Cloud)».
        val hebrew = searchSpeakers(
            index, listOf("ענן"), KeywordMode.ANY, DEFAULT_SYNONYM_GROUPS,
        )
        val dana = hebrew.first { it.speaker.id == "cloud-he" }
        assertEquals("ענן", dana.matches.first().matchedTerm)
        // English typed keyword matches the English fields directly.
        val english = searchSpeakers(
            index, listOf("Cloud"), KeywordMode.ANY, DEFAULT_SYNONYM_GROUPS,
        )
        assertEquals(
            "Cloud",
            english.first { it.speaker.id == "cloud-he" }.matches.first().matchedTerm,
        )
        // Hidden speakers never enter the index.
        assertTrue(index.entries.none { it.speaker.id == "deleted-cloud" })
        assertTrue(index.entries.none { it.speaker.id == "blocked-cloud" })
        // Non-indexed search over the visible pool agrees exactly.
        val visible = visibleSpeakers(speakers, blocklist)
        assertEquals(
            resultSignature(
                searchSpeakers(
                    visible, listOf("ענן", "דאטה"), KeywordMode.ANY,
                    DEFAULT_SYNONYM_GROUPS, categories,
                ),
            ),
            resultSignature(
                searchSpeakers(
                    index, listOf("ענן", "דאטה"), KeywordMode.ANY,
                    DEFAULT_SYNONYM_GROUPS,
                ),
            ),
        )
    }

    @Test
    fun noCrossFieldFalseMatch() {
        val boundary = speaker(
            id = "boundary",
            name = "AlphaCloud",
            domains = emptyList(),
            subcategories = emptyList(),
            title = "",
            headline = "",
            company = "SecurityWorks",
            shortBio = "",
            talks = emptyList(),
        )
        val index = buildSpeakerSearchIndex(listOf(boundary), Blocklist())
        // «CloudSecurity» would only match across the name/company boundary.
        assertTrue(
            searchSpeakers(
                index, listOf("CloudSecurity"), KeywordMode.ANY,
                DEFAULT_SYNONYM_GROUPS,
            ).isEmpty(),
        )
        assertEquals(
            1,
            searchSpeakers(
                index, listOf("AlphaCloud"), KeywordMode.ANY,
                DEFAULT_SYNONYM_GROUPS,
            ).size,
        )
        assertEquals(
            1,
            searchSpeakers(
                index, listOf("SecurityWorks"), KeywordMode.ANY,
                DEFAULT_SYNONYM_GROUPS,
            ).size,
        )
    }

    @Test
    fun searchInListParityIncludingDisplayCity() {
        val speakers = fixtureSpeakers() + speaker(
            id = "city-only",
            name = "City Only",
            city = "נהריה",
            domains = emptyList(),
            subcategories = emptyList(),
            title = "Speaker",
            headline = "Talks",
            company = "Example",
            shortBio = "Bio.",
            talks = emptyList(),
        )
        val index = buildSpeakerSearchIndex(speakers, blocklist, categories)
        val pool = visibleSpeakers(speakers, blocklist)
        for (query in listOf("ענן", "Cloud", "נהריה", "דאטה", "", "  ")) {
            assertEquals(
                "query=" + query,
                searchInList(pool, query, DEFAULT_SYNONYM_GROUPS, categories)
                    .map { it.id },
                searchInList(index, pool, query, DEFAULT_SYNONYM_GROUPS, categories)
                    .map { it.id },
            )
        }
        // The display city is found only through searchInList.
        assertEquals(
            listOf("city-only"),
            searchInList(index, pool, "נהריה", DEFAULT_SYNONYM_GROUPS, categories)
                .map { it.id },
        )
    }

    @Test
    fun indexRebuiltWhenCustomCategoryRenamed() {
        val speakers = fixtureSpeakers()
        val before = buildSpeakerSearchIndex(speakers, blocklist, categories)
        assertTrue(
            searchSpeakers(
                before, listOf("מומחי ענן"), KeywordMode.ANY,
                DEFAULT_SYNONYM_GROUPS,
            ).isNotEmpty(),
        )
        val renamed = categories.map {
            if (it.id == "cat-cloud") it.copy(name = "ארכיטקטי תשתית") else it
        }
        val after = buildSpeakerSearchIndex(speakers, blocklist, renamed)
        assertEquals(
            listOf("cloud-he"),
            searchSpeakers(
                after, listOf("ארכיטקטי תשתית"), KeywordMode.ANY,
                DEFAULT_SYNONYM_GROUPS,
            ).map { it.speaker.id },
        )
    }

    // ------------------------------------------------------------ performance

    @Test
    fun syntheticPerformance6000Speakers() {
        val speakers = (1..6000).map { i ->
            speaker(
                id = "speaker-" + i,
                name = "Speaker Number " + i,
                title = if (i % 3 == 0) "Cloud Architect" else "Software Engineer",
                headline = if (i % 5 == 0) "Cyber Security" else "Product Engineering",
                shortBio = "Bio of speaker " + i + " about data, cloud and security.",
                talkCount = i % 50,
                sharonRating = if (i % 7 == 0) null else (i % 5) + 1,
            )
        }
        // Warm up class loading on a small index, then measure the real one.
        buildSpeakerSearchIndex(speakers.take(50), Blocklist(), categories)
        val started = System.nanoTime()
        val index = buildSpeakerSearchIndex(speakers, Blocklist(), categories)
        val results = applySpeakerQuery(
            index = index,
            filters = SpeakerFilters(),
            keywordState = KeywordState(
                text = "ענן, סייבר, דאטה",
                mode = KeywordMode.ANY,
            ),
            synonymGroups = DEFAULT_SYNONYM_GROUPS,
        )
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        println(
            "V106 performance: index build + 3-keyword search over 6000 " +
                "speakers took " + elapsedMs + " ms, results=" + results.size,
        )
        assertTrue(results.isNotEmpty())
        assertTrue(
            "index build + search took " + elapsedMs + " ms",
            elapsedMs < 1500,
        )
    }

    // ------------------------------------------------------------ source checks

    @Test
    fun speakerListDebounceAndBackgroundSource() {
        val source = mainSource("SpeakerListScreen.kt")
        assertTrue(source.contains("delay(250)"))
        assertTrue(source.contains("Dispatchers.Default"))
        assertTrue(source.contains("value = keywordState.text"))
        assertTrue(source.contains("buildSpeakerSearchIndex("))
        assertEquals(1, source.split("fun SpeakerListScreen").size - 1)
    }

    @Test
    fun relevanceListDebounceAndBackgroundSource() {
        val source = mainSource("CommunitiesScreen.kt")
        assertTrue(source.contains("delay(250)"))
        assertTrue(source.contains("Dispatchers.Default"))
        assertTrue(source.contains("value = search"))
        assertEquals(1, source.split("fun RelevanceScreen").size - 1)
    }

    @Test
    fun domainHasNoRegexAndSingleIndexDefinitions() {
        val source = mainSource("Domain.kt")
        assertFalse(source.contains("Regex("))
        assertFalse(source.contains(".toRegex()"))
        assertEquals(1, source.split("class SpeakerSearchIndex").size - 1)
        assertEquals(1, source.split("data class SpeakerSearchEntry").size - 1)
        assertEquals(1, source.split("fun buildSpeakerSearchIndex").size - 1)
    }

    // ------------------------------------------------------------ version/signing

    @Test
    fun versionAndSigningSource() {
        val gradle = projectFile("app/build.gradle.kts", "build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.0.6\""))
        assertFalse(gradle.contains("versionName = \"1.0.5\""))
        val versionCodeLine = gradle.lines().first { it.contains("versionCode") }
        assertTrue(versionCodeLine.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.0.6"))
        assertTrue(readme.contains("in-memory index"))
        assertTrue(readme.contains("250 ms"))
    }

    // ------------------------------------------------------------ helpers

    private fun mainSource(fileName: String): String {
        val root = listOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory }
        assertTrue("src/main/java not found (cwd=" + File(".").absolutePath + ")", root != null)
        val file = root!!.walkTopDown()
            .firstOrNull { it.isFile && it.name == fileName }
        assertTrue(fileName + " not found under " + root.path, file != null)
        return file!!.readText()
    }

    private fun projectFile(vararg candidates: String): String {
        val file = candidates.map { File(it) }.firstOrNull { it.isFile }
        assertTrue(
            "none of " + candidates.joinToString() + " found (cwd=" +
                File(".").absolutePath + ")",
            file != null,
        )
        return file!!.readText()
    }
}
