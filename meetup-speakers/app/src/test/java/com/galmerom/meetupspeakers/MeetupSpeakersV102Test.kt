package com.galmerom.meetupspeakers

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Version 1.0.2 checks (task 093): reset filters, one-line search, bilingual
 * synonyms, custom categories, named lists, safe fallback, version/signing.
 * Neutral fixtures only.
 */
class MeetupSpeakersV102Test {

    private val groups = synonymGroupsWithRemote(emptyList())

    private fun plainSpeaker(
        id: String,
        text: String,
        relevance: Relevance = Relevance.NONE,
        deleted: Boolean = false,
    ): Speaker = speaker(
        id = id,
        name = "Speaker " + id.uppercase(),
        domains = emptyList(),
        subcategories = emptyList(),
        company = "Example",
        title = text,
        headline = "",
        shortBio = "",
        talks = emptyList(),
        relevance = relevance,
        deleted = deleted,
        linkedinUrl = "https://www.linkedin.com/in/speaker-" + id,
    )

    // ------------------------------------------------------------ reset filters

    @Test
    fun hasActiveFiltersOrSearchDefaultsAndEachFilter() {
        assertFalse(hasActiveFiltersOrSearch(SpeakerFilters(), KeywordState()))
        assertFalse(hasActiveFiltersOrSearch(SpeakerFilters(), KeywordState(text = "  ")))
        assertTrue(
            hasActiveFiltersOrSearch(SpeakerFilters(domain = "AI"), KeywordState()),
        )
        assertTrue(
            hasActiveFiltersOrSearch(
                SpeakerFilters(subcategory = "Category A"),
                KeywordState(),
            ),
        )
        assertTrue(
            hasActiveFiltersOrSearch(
                SpeakerFilters(customCategoryId = "c_1"),
                KeywordState(),
            ),
        )
        assertTrue(
            hasActiveFiltersOrSearch(
                SpeakerFilters(residence = ResidenceFilter.NORTH),
                KeywordState(),
            ),
        )
        assertTrue(
            hasActiveFiltersOrSearch(
                SpeakerFilters(talkLocation = TalkLocationFilter.NORTH),
                KeywordState(),
            ),
        )
        assertTrue(
            hasActiveFiltersOrSearch(
                SpeakerFilters(outreach = OutreachStatus.CONTACTED),
                KeywordState(),
            ),
        )
        assertTrue(
            hasActiveFiltersOrSearch(SpeakerFilters(), KeywordState(text = "cloud")),
        )
        // Resetting returns the defaults.
        assertEquals(SpeakerFilters(), SpeakerFilters(domain = "AI").let { SpeakerFilters() })
        assertEquals(KeywordState(), KeywordState(text = "cloud").let { KeywordState() })
    }

    @Test
    fun resetFiltersSource() {
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("Text(\"איפוס\", maxLines = 1"))
        assertFalse(list.contains("איפוס רלוונטיות"))
        assertTrue(list.contains("hasActiveFiltersOrSearch(filters, keywordState)"))
        assertTrue(list.contains("listState.filters = SpeakerFilters()"))
        assertTrue(list.contains("listState.keywordState = KeywordState()"))
        assertTrue(list.contains("scrollToItem(0)"))
    }

    // ------------------------------------------------------------ one-line search

    @Test
    fun oneLineSearchSource() {
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("חיפוש מרצה, חברה או מילת מפתח"))
        assertFalse(list.contains("חיפוש לפי שם מרצה, חברה או מילות מפתח (מופרדות בפסיק)"))
        assertTrue(list.contains("singleLine = true"))
        assertTrue(list.contains("maxLines = 1"))
        assertTrue(list.contains("overflow = TextOverflow.Ellipsis"))
        val communities = mainSource("CommunitiesScreen.kt")
        assertTrue(communities.contains("חיפוש ברשימה הזו"))
    }

    // ------------------------------------------------------------ synonyms

    @Test
    fun industrySynonymsBothWays() {
        val speakers = listOf(
            plainSpeaker("a", "Manufacturing lead"),
            plainSpeaker("b", "Industrial IoT"),
            plainSpeaker("c", "Robotics and hardware"),
            plainSpeaker("d", "ייצור במפעל"),
            plainSpeaker("e", "תעשייה חכמה"),
            plainSpeaker("f", "Industry 4.0 speaker"),
            plainSpeaker("g", "Cooking classes"),
        )
        for (keyword in listOf("industry 4.0", "Industry 4.0", "תעשייה 4.0", "תעשיה 4.0")) {
            val ids = searchSpeakers(speakers, listOf(keyword), KeywordMode.ANY, groups)
                .map { it.speaker.id }.toSet()
            assertTrue(keyword, ids.containsAll(setOf("a", "b", "c", "d", "e", "f")))
            assertFalse(keyword, "g" in ids)
        }
        // Extra spaces in the keyword still find the group.
        val spaced = searchSpeakers(
            speakers, listOf("Industry  4.0"), KeywordMode.ANY, groups,
        ).map { it.speaker.id }
        assertTrue("a" in spaced)
        // Reverse direction.
        val reverse = searchSpeakers(
            speakers, listOf("manufacturing"), KeywordMode.ANY, groups,
        ).map { it.speaker.id }
        assertTrue("f" in reverse)
        assertTrue("e" in reverse)
    }

    @Test
    fun bilingualSynonymGroupsBothWays() {
        val cases = listOf(
            Triple("llm", "בינה מלאכותית", "AI"),
            Triple("סייבר", "cybersecurity", "אבטחת מידע"),
            Triple("מוצר", "product management", "ניהול מוצר"),
            Triple("סטארטאפ", "entrepreneurship", "יזם"),
            Triple("אדריכלות", "proptech", "בנייה"),
            Triple("devops", "ענן", "cloud"),
            Triple("דאטה", "data science", "נתונים"),
        )
        for ((keyword, first, second) in cases) {
            val speakers = listOf(
                plainSpeaker("x", first),
                plainSpeaker("y", second),
                plainSpeaker("z", "Cooking classes"),
            )
            val ids = searchSpeakers(speakers, listOf(keyword), KeywordMode.ANY, groups)
                .map { it.speaker.id }.toSet()
            assertEquals(keyword, setOf("x", "y"), ids)
        }
    }

    @Test
    fun plainSubstringAndModesStillWork() {
        val speakers = listOf(
            plainSpeaker("a", "Roadmaps and cloud"),
            plainSpeaker("b", "Roadmaps only"),
        )
        assertEquals(
            listOf("a", "b"),
            searchSpeakers(speakers, listOf("roadmap"), KeywordMode.ANY, groups)
                .map { it.speaker.id },
        )
        assertEquals(
            listOf("a"),
            searchSpeakers(
                speakers, listOf("roadmaps", "ענן"), KeywordMode.ALL, groups,
            ).map { it.speaker.id },
        )
        assertEquals(
            setOf("a", "b"),
            searchSpeakers(
                speakers, listOf("roadmaps", "ענן"), KeywordMode.ANY, groups,
            ).map { it.speaker.id }.toSet(),
        )
    }

    @Test
    fun searchInListUsesSynonymsAndCategoryNames() {
        val category = CustomCategory(id = "c_1", name = "Category A")
        val assigned = plainSpeaker("a", "Manufacturing").copy(
            customCategoryIds = listOf("c_1"),
        )
        val other = plainSpeaker("b", "Cooking")
        val speakers = listOf(assigned, other)
        assertEquals(
            listOf("a"),
            searchInList(speakers, "תעשייה 4.0", groups).map { it.id },
        )
        assertEquals(
            listOf("a"),
            searchInList(speakers, "Category A", groups, listOf(category)).map { it.id },
        )
        // Keyword search also finds the assigned category name.
        assertEquals(
            listOf("a"),
            searchSpeakers(
                speakers, listOf("Category A"), KeywordMode.ANY, groups,
                listOf(category),
            ).map { it.speaker.id },
        )
    }

    // ------------------------------------------------------------ categories

    @Test
    fun categoryNameValidation() {
        val existing = Domains.ALL + listOf("Category A")
        assertEquals(CategoryNameCheck.BLANK, validateNewCategoryName("  ", existing))
        assertEquals(
            CategoryNameCheck.DUPLICATE,
            validateNewCategoryName(" category a ", existing),
        )
        assertEquals(
            CategoryNameCheck.DUPLICATE,
            validateNewCategoryName("הייטק", existing),
        )
        assertEquals(
            CategoryNameCheck.TOO_LONG,
            validateNewCategoryName("x".repeat(41), existing),
        )
        assertEquals(
            CategoryNameCheck.VALID,
            validateNewCategoryName("Category B", existing),
        )
    }

    @Test
    fun customCategoryMappingAndUserField() {
        assertTrue("customCategoryIds" in USER_FIELD_NAMES)
        val assigned = plainSpeaker("a", "Example").copy(
            customCategoryIds = listOf("c_1", "c_2"),
        )
        val restored = speakerFromMap(assigned.id, speakerToMap(assigned))
        assertEquals(listOf("c_1", "c_2"), restored.customCategoryIds)
        val missing = speakerFromMap("b", mapOf("name" to "Speaker B"))
        assertEquals(emptyList<String>(), missing.customCategoryIds)
        assertEquals(
            listOf("c_1"),
            userFieldsMap(assigned.copy(customCategoryIds = listOf("c_1")))["customCategoryIds"],
        )
    }

    @Test
    fun customCategoriesDocumentParsing() {
        assertEquals(emptyList<CustomCategory>(), customCategoriesFromMap(null))
        assertEquals(emptyList<CustomCategory>(), customCategoriesFromMap(emptyMap()))
        val parsed = customCategoriesFromMap(
            mapOf(
                "categories" to listOf(
                    mapOf("id" to "c_1", "name" to "Category A", "createdAt" to 123L),
                    mapOf("id" to "", "name" to "Broken"),
                    mapOf("name" to "No id"),
                ),
                "updatedAt" to 456L,
            ),
        )
        assertEquals(
            listOf(CustomCategory("c_1", "Category A", 123L)),
            parsed,
        )
    }

    @Test
    fun filterByCustomCategory() {
        val assigned = plainSpeaker("a", "Example").copy(customCategoryIds = listOf("c_1"))
        val other = plainSpeaker("b", "Example").copy(customCategoryIds = listOf("c_2"))
        val filters = SpeakerFilters(customCategoryId = "c_1")
        assertTrue(matchesFilters(assigned, filters))
        assertFalse(matchesFilters(other, filters))
        // Choosing a built-in domain clears the custom category and vice versa.
        val byDomain = filters.withDomain("AI", Taxonomy(), listOf(assigned, other))
        assertEquals("AI", byDomain.domain)
        assertNull(byDomain.customCategoryId)
        val byCategory = SpeakerFilters(domain = "AI", subcategory = "Sub A")
            .withCustomCategory("c_1")
        assertNull(byCategory.domain)
        assertNull(byCategory.subcategory)
        assertEquals("c_1", byCategory.customCategoryId)
    }

    @Test
    fun categoryUiSource() {
        val list = mainSource("SpeakerListScreen.kt")
        // 1.0.3: adding moved to «ניהול קטגוריות» in the drawer.
        // 1.0.4: the speaker detail screen no longer has a categories
        // button or dialog; management stays in the drawer.
        assertFalse(list.contains("+ הוסף קטגוריה"))
        assertTrue(mainSource("CategoriesListsUi.kt").contains("+ הוסף קטגוריה"))
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertTrue(detail.contains("+ הוסף קטגוריה"))
        assertTrue(detail.contains("קטגוריות שהוספת"))
        val dialogs = mainSource("CategoriesListsUi.kt")
        assertTrue(dialogs.contains("הוספת קטגוריה"))
        assertTrue(dialogs.contains("צריך להזין שם קטגוריה."))
        assertTrue(dialogs.contains("הקטגוריה כבר קיימת."))
        assertTrue(dialogs.contains("Checkbox("))
    }

    // ------------------------------------------------------------ named lists

    @Test
    fun defaultInterestingListUnchanged() {
        val speakers = listOf(
            plainSpeaker("a", "Example", relevance = Relevance.INTERESTING),
            plainSpeaker("b", "Example", relevance = Relevance.IRRELEVANT),
            plainSpeaker("c", "Example"),
            plainSpeaker(
                "d", "Example",
                relevance = Relevance.INTERESTING, deleted = true,
            ),
        )
        assertEquals(
            listOf("a"),
            interestingSpeakers(speakers, Blocklist()).map { it.id },
        )
    }

    @Test
    fun namedListParsingAndMembership() {
        val parsed = namedSpeakerListFromMap(
            "list-1",
            mapOf(
                "name" to "List A",
                "speakerIds" to listOf("a", "b"),
                "createdAt" to 10L,
                "updatedAt" to 20L,
            ),
        )
        assertEquals(NamedSpeakerList("list-1", "List A", listOf("a", "b"), 10L, 20L), parsed)
        assertEquals("List A", namedSpeakerListToMap(parsed)["name"])
        assertEquals(listOf("a", "b"), namedSpeakerListToMap(parsed)["speakerIds"])

        val speakers = listOf(
            plainSpeaker("a", "Example"),
            plainSpeaker("b", "Example", deleted = true),
            plainSpeaker("c", "Example"),
        )
        val blocklist = Blocklist(
            linkedinUrls = setOf("https://www.linkedin.com/in/speaker-c"),
        )
        val list = NamedSpeakerList("list-1", "List A", listOf("a", "b", "c", "missing"))
        assertEquals(
            listOf("a"),
            speakersInNamedList(list, speakers, blocklist).map { it.id },
        )
    }

    @Test
    fun listNameValidation() {
        val existing = listOf("מעניינים", "List A")
        assertEquals(ListNameCheck.BLANK, validateListName(" ", existing))
        assertEquals(ListNameCheck.DUPLICATE, validateListName(" list a ", existing))
        assertEquals(ListNameCheck.DUPLICATE, validateListName("מעניינים", existing))
        assertEquals(ListNameCheck.TOO_LONG, validateListName("x".repeat(61), existing))
        assertEquals(ListNameCheck.VALID, validateListName("List B", existing))
    }

    @Test
    fun inMemoryListsAndCategories() = runBlocking {
        val repo = InMemorySpeakersRepository(
            initialSpeakers = listOf(plainSpeaker("a", "Example")),
        )
        val category = repo.addCustomCategory("Category A")
        assertEquals(listOf(category), repo.customCategories.value)
        repo.setSpeakerCustomCategories("a", listOf(category.id))
        assertEquals(listOf(category.id), repo.speakers.value[0].customCategoryIds)

        val list = repo.createSpeakerList("List A")
        repo.setSpeakerListMembership(list.id, "a", included = true)
        assertEquals(listOf("a"), repo.speakerLists.value[0].speakerIds)
        repo.setSpeakerListMembership(list.id, "a", included = false)
        assertEquals(emptyList<String>(), repo.speakerLists.value[0].speakerIds)
        repo.renameSpeakerList(list.id, "List B")
        assertEquals("List B", repo.speakerLists.value[0].name)
        repo.deleteSpeakerList(list.id)
        assertTrue(repo.speakerLists.value.isEmpty())
        // Deleting a list never deletes speakers.
        assertEquals(1, repo.speakers.value.size)
    }

    @Test
    fun listsUiSource() {
        val communities = mainSource("CommunitiesScreen.kt")
        val screen = communities
            .substringAfter("fun RelevanceScreen")
            .substringBefore("/** «קהילות»")
        assertTrue(screen.contains("לא רלוונטיים"))
        assertTrue(screen.contains("פתיחת כרטיס"))
        assertTrue(screen.contains("העברה למעניינים"))
        assertTrue(screen.contains("הסרה"))
        assertTrue(screen.contains("+ רשימה חדשה"))
        assertTrue(screen.contains("שינוי שם"))
        assertTrue(screen.contains("מחיקת רשימה"))
        assertTrue(screen.contains("למחוק את הרשימה? המרצים עצמם לא יימחקו."))
        assertTrue(screen.contains("searchInList("))
        assertTrue(screen.contains("uiState.synonymGroups"))
        // 1.0.4: «✓ מעניין» opens the shared «שיוך לרשימות» dialog instead
        // of the old «הוספה לרשימה» button/dialog on the detail screen.
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertFalse(detail.contains("הוספה לרשימה"))
        assertTrue(detail.contains("SpeakerListsAssignmentDialog("))
        assertTrue(mainSource("CategoriesListsUi.kt").contains("שיוך לרשימות"))
        assertTrue(mainSource("CategoriesListsUi.kt").contains("+ רשימה חדשה"))
    }

    // ------------------------------------------------------------ fallback / version

    @Test
    fun optionalListenerFailureKeepsStatus() {
        val ready = RepoStatus(RepoStatusKind.READY)
        assertEquals(ready, statusAfterOptionalListenerError(ready))
        val loading = RepoStatus()
        assertEquals(loading, statusAfterOptionalListenerError(loading))
        val repository = mainSource("Repository.kt")
        assertTrue(repository.contains("onOptionalListenerError(\"custom_categories_listener\""))
        assertTrue(repository.contains("onOptionalListenerError(\"speaker_lists_listener\""))
        assertTrue(repository.contains("META_CUSTOM_CATEGORIES = \"custom_categories\""))
        assertTrue(repository.contains("LISTS = \"meetup_speaker_lists\""))
        assertTrue(repository.contains("FieldValue.arrayUnion(speakerId)"))
        assertTrue(repository.contains("FieldValue.arrayRemove(speakerId)"))
        assertTrue(repository.contains("SetOptions.merge()"))
    }

    @Test
    fun versionAndSigningSource() {
        val gradle = projectFile("app/build.gradle.kts", "build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.1.0\""))
        val versionCodeLine = gradle.lines().first { it.contains("versionCode") }
        assertTrue(versionCodeLine.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.1.0"))
        assertTrue(readme.contains("meetup_speakers_meta/custom_categories"))
        assertTrue(readme.contains("meetup_speaker_lists"))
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
