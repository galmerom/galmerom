package com.galmerom.meetupspeakers

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Version 1.0.3 checks (task 094): category management in the right-side
 * drawer — add, rename, delete, hide/restore built-in categories, the
 * custom_categories document format with its metadata item, automatic
 * clearing of a hidden/deleted active filter, UI source text and version.
 * Neutral fixtures only.
 */
class MeetupSpeakersV103Test {

    private fun categoryItem(
        id: String,
        name: String,
        extra: Map<String, Any?> = emptyMap(),
    ): Map<String, Any?> = linkedMapOf<String, Any?>(
        "id" to id,
        "name" to name,
        "createdAt" to 1000L,
    ) + extra

    private fun metadataItem(hidden: List<String>): Map<String, Any?> =
        linkedMapOf(
            "id" to HIDDEN_BUILTIN_METADATA_ID,
            "name" to "",
            "hiddenBuiltInDomains" to hidden,
        )

    // ------------------------------------------------------------ add / rename / delete (fake)

    @Test
    fun addKeepsHiddenBuiltInStateAndValidation() = runBlocking {
        val repo = InMemorySpeakersRepository(
            initialHiddenBuiltInDomains = listOf("סייבר"),
        )
        val added = repo.addCustomCategory("Category A")
        assertEquals(listOf(added), repo.customCategories.value)
        assertEquals(listOf("סייבר"), repo.hiddenBuiltInDomains.value)
        assertTrue(repo.customCategoriesLoaded.value)

        val existing = Domains.ALL + repo.customCategories.value.map { it.name }
        assertEquals(
            CategoryNameCheck.BLANK,
            validateNewCategoryName("  ", existing),
        )
        assertEquals(
            CategoryNameCheck.DUPLICATE,
            validateNewCategoryName(" category  a ", existing),
        )
        assertEquals(
            CategoryNameCheck.DUPLICATE,
            validateNewCategoryName("סייבר", existing),
        )
        assertEquals(
            CategoryNameCheck.VALID,
            validateNewCategoryName("Category B", existing),
        )
    }

    @Test
    fun renameKeepsIdAndSpeakerAssignments() = runBlocking {
        val category = CustomCategory("c_1", "Category A", 1000L)
        val repo = InMemorySpeakersRepository(
            initialSpeakers = listOf(
                speaker(id = "a").copy(customCategoryIds = listOf("c_1")),
            ),
            initialCustomCategories = listOf(category),
            initialHiddenBuiltInDomains = listOf("מוצר"),
        )
        repo.renameCustomCategory("c_1", "Category B")
        assertEquals(
            listOf(CustomCategory("c_1", "Category B", 1000L)),
            repo.customCategories.value,
        )
        assertEquals(listOf("c_1"), repo.speakers.value[0].customCategoryIds)
        assertEquals(
            listOf("Category B"),
            customCategoryNamesFor(repo.speakers.value[0], repo.customCategories.value),
        )
        assertEquals(listOf("מוצר"), repo.hiddenBuiltInDomains.value)
    }

    @Test
    fun renameValidation() {
        val existing = Domains.ALL + listOf("Category A", "Category B")
        assertEquals(
            CategoryNameCheck.BLANK,
            validateRenameCategoryName(" ", existing, "Category A"),
        )
        assertEquals(
            CategoryNameCheck.DUPLICATE,
            validateRenameCategoryName("category  b", existing, "Category A"),
        )
        assertEquals(
            CategoryNameCheck.DUPLICATE,
            validateRenameCategoryName("AI", existing, "Category A"),
        )
        assertEquals(
            CategoryNameCheck.TOO_LONG,
            validateRenameCategoryName("x".repeat(41), existing, "Category A"),
        )
        // Keeping the same name (case/spacing aside) is allowed.
        assertEquals(
            CategoryNameCheck.VALID,
            validateRenameCategoryName("Category A", existing, "Category A"),
        )
        assertEquals(
            CategoryNameCheck.VALID,
            validateRenameCategoryName(" category  a ", existing, "Category A"),
        )
        assertEquals(
            CategoryNameCheck.VALID,
            validateRenameCategoryName("Category C", existing, "Category A"),
        )
    }

    @Test
    fun deleteLeavesSpeakerIdIgnoredWithoutCrash() = runBlocking {
        val repo = InMemorySpeakersRepository(
            initialSpeakers = listOf(
                speaker(id = "a").copy(customCategoryIds = listOf("c_1")),
            ),
            initialCustomCategories = listOf(CustomCategory("c_1", "Category A")),
        )
        repo.deleteCustomCategory("c_1")
        assertTrue(repo.customCategories.value.isEmpty())
        // The speaker keeps the id; it is ignored everywhere, without crashing.
        assertEquals(listOf("c_1"), repo.speakers.value[0].customCategoryIds)
        assertEquals(
            emptyList<String>(),
            customCategoryNamesFor(repo.speakers.value[0], repo.customCategories.value),
        )
        val filtered = applySpeakerQuery(
            speakers = repo.speakers.value,
            blocklist = Blocklist(),
            filters = SpeakerFilters(customCategoryId = "c_1"),
            keywordState = KeywordState(),
            synonymGroups = synonymGroupsWithRemote(emptyList()),
            customCategories = repo.customCategories.value,
        )
        assertTrue(filtered.isEmpty() || filtered.size == 1)
    }

    // ------------------------------------------------------------ hide / restore (fake)

    @Test
    fun hideAndRestoreBuiltInCategory() = runBlocking {
        val repo = InMemorySpeakersRepository(
            initialSpeakers = listOf(speaker(id = "a", domains = listOf("סייבר"))),
        )
        repo.hideBuiltInCategory("סייבר")
        assertEquals(listOf("סייבר"), repo.hiddenBuiltInDomains.value)
        assertEquals(
            Domains.ALL - "סייבר",
            visibleBuiltInDomains(Domains.ALL, repo.hiddenBuiltInDomains.value),
        )
        // Hiding never changes any speaker.
        assertEquals(listOf("סייבר"), repo.speakers.value[0].domains)
        // Hiding twice does not duplicate.
        repo.hideBuiltInCategory("סייבר")
        assertEquals(listOf("סייבר"), repo.hiddenBuiltInDomains.value)

        repo.restoreBuiltInCategory("סייבר")
        assertTrue(repo.hiddenBuiltInDomains.value.isEmpty())
        assertEquals(
            Domains.ALL,
            visibleBuiltInDomains(Domains.ALL, repo.hiddenBuiltInDomains.value),
        )
    }

    // ------------------------------------------------------------ document format

    @Test
    fun parse102DocumentHasNoHiddenBuiltIns() {
        val doc = mapOf<String, Any?>(
            "categories" to listOf(
                categoryItem("c_1", "Category A"),
                categoryItem("c_2", "Category B"),
            ),
            "updatedAt" to 2000L,
        )
        val parsed = parseCustomCategoriesDocument(doc)
        assertEquals(listOf("c_1", "c_2"), parsed.categories.map { it.id })
        assertEquals(listOf("Category A", "Category B"), parsed.categories.map { it.name })
        assertTrue(parsed.hiddenBuiltInDomains.isEmpty())
        assertEquals(parsed.categories, customCategoriesFromMap(doc))
        assertTrue(hiddenBuiltInDomainsFromMap(doc).isEmpty())
        assertEquals(CustomCategoriesDocument(), parseCustomCategoriesDocument(null))
    }

    @Test
    fun parseMetadataItemReturnsHiddenAndIsNotACategory() {
        val doc = mapOf<String, Any?>(
            "categories" to listOf(
                categoryItem("c_1", "Category A"),
                metadataItem(listOf("סייבר", "מוצר", "Not A Domain", "סייבר")),
            ),
            "updatedAt" to 2000L,
        )
        val parsed = parseCustomCategoriesDocument(doc)
        assertEquals(listOf("c_1"), parsed.categories.map { it.id })
        // Only built-in names are kept, without duplicates.
        assertEquals(listOf("סייבר", "מוצר"), parsed.hiddenBuiltInDomains)
        // The 1.0.2-style parser behavior (skip empty name) still holds.
        assertEquals(listOf("c_1"), customCategoriesFromMap(doc).map { it.id })
    }

    @Test
    fun metadataItemWithNameIsStillNotACategory() {
        val doc = mapOf<String, Any?>(
            "categories" to listOf(
                linkedMapOf<String, Any?>(
                    "id" to HIDDEN_BUILTIN_METADATA_ID,
                    "name" to "Category A",
                    "hiddenBuiltInDomains" to listOf("AI"),
                ),
            ),
        )
        val parsed = parseCustomCategoriesDocument(doc)
        assertTrue(parsed.categories.isEmpty())
        assertEquals(listOf("AI"), parsed.hiddenBuiltInDomains)
    }

    @Test
    fun rewritesPreserveMetadataUnknownItemsAndExtraFields() {
        val unknown = linkedMapOf<String, Any?>(
            "id" to "future_item",
            "name" to "",
            "futureField" to "keep me",
        )
        val items = listOf(
            categoryItem("c_1", "Category A", mapOf("color" to "blue")),
            unknown,
            metadataItem(listOf("סייבר")),
        )

        val added = addCategoryItem(items, categoryItem("c_2", "Category B"))
        assertEquals(4, added.size)
        assertTrue(unknown in added)
        assertTrue(metadataItem(listOf("סייבר")) in added)

        val renamed = renameCategoryItem(items, "c_1", "Category C")
        assertEquals("Category C", renamed[0]["name"])
        assertEquals("c_1", renamed[0]["id"])
        assertEquals("blue", renamed[0]["color"])
        assertTrue(unknown in renamed)
        assertTrue(metadataItem(listOf("סייבר")) in renamed)

        val deleted = deleteCategoryItem(items, "c_1")
        assertEquals(listOf(unknown, metadataItem(listOf("סייבר"))), deleted)

        val hidden = withHiddenBuiltInDomains(items, listOf("סייבר", "AI"))
        assertEquals(3, hidden.size)
        assertEquals(
            listOf("סייבר", "AI"),
            hidden.first { it["id"] == HIDDEN_BUILTIN_METADATA_ID }["hiddenBuiltInDomains"],
        )
        assertTrue(unknown in hidden)

        val restored = withHiddenBuiltInDomains(hidden, emptyList())
        assertEquals(
            emptyList<String>(),
            restored.first { it["id"] == HIDDEN_BUILTIN_METADATA_ID }["hiddenBuiltInDomains"],
        )
        assertTrue(unknown in restored)
    }

    @Test
    fun hideCreatesMetadataItemAndCollapsesDuplicates() {
        val created = withHiddenBuiltInDomains(
            listOf(categoryItem("c_1", "Category A")),
            listOf("מוצר"),
        )
        assertEquals(2, created.size)
        assertEquals(metadataItem(listOf("מוצר")), created[1])

        val duplicated = listOf(
            metadataItem(listOf("AI")),
            categoryItem("c_1", "Category A"),
            metadataItem(listOf("סייבר")),
        )
        val collapsed = withHiddenBuiltInDomains(duplicated, listOf("AI", "סייבר"))
        assertEquals(
            1,
            collapsed.count { it["id"] == HIDDEN_BUILTIN_METADATA_ID },
        )
        assertEquals(2, collapsed.size)
    }

    @Test
    fun writtenDocumentHasOnlyCategoriesAndUpdatedAt() {
        val items = listOf(
            categoryItem("c_1", "Category A"),
            metadataItem(listOf("סייבר")),
        )
        val written = customCategoriesDocumentMap(items, updatedAt = 3000L)
        assertEquals(setOf("categories", "updatedAt"), written.keys)
        assertEquals(items, written["categories"])
        assertEquals(3000L, written["updatedAt"])
    }

    @Test
    fun categoryArrayNeverExceeds100Items() {
        val full = (1..MAX_CATEGORY_ITEMS).map {
            categoryItem("c_" + it, "Category " + it)
        }
        try {
            addCategoryItem(full, categoryItem("c_new", "Category New"))
            fail("adding beyond 100 items must fail")
        } catch (expected: IllegalStateException) {
            assertEquals("too many categories", expected.message)
        }
        try {
            withHiddenBuiltInDomains(full, listOf("סייבר"))
            fail("creating the metadata item beyond 100 items must fail")
        } catch (expected: IllegalStateException) {
            assertEquals("too many categories", expected.message)
        }
        try {
            customCategoriesDocumentMap(full + categoryItem("c_x", "Category X"), 1L)
            fail("writing more than 100 items must fail")
        } catch (expected: IllegalStateException) {
            assertEquals("too many categories", expected.message)
        }
        // Exactly 100 items, metadata included, is allowed.
        val withMetadata = withHiddenBuiltInDomains(full.drop(1), listOf("סייבר"))
        assertEquals(MAX_CATEGORY_ITEMS, withMetadata.size)
    }

    @Test
    fun addThroughFakeRespectsLimitIncludingMetadata() = runBlocking {
        val many = (1 until MAX_CATEGORY_ITEMS).map {
            CustomCategory("c_" + it, "Category " + it)
        }
        val repo = InMemorySpeakersRepository(
            initialCustomCategories = many,
            initialHiddenBuiltInDomains = listOf("סייבר"),
        )
        try {
            repo.addCustomCategory("Category New")
            fail("99 categories plus the metadata item must block adding")
        } catch (expected: IllegalStateException) {
            assertEquals("too many categories", expected.message)
        }
        assertEquals(many, repo.customCategories.value)
    }

    // ------------------------------------------------------------ active filter

    @Test
    fun filtersAfterCategoryChangeClearsHiddenBuiltIn() {
        val filters = SpeakerFilters(
            domain = "סייבר",
            subcategory = "אבטחת ענן",
            residence = ResidenceFilter.NORTH,
        )
        val corrected = filtersAfterCategoryChange(
            filters = filters,
            visibleBuiltInDomains = Domains.ALL - "סייבר",
            existingCustomCategoryIds = setOf("c_1"),
        )
        assertNull(corrected.domain)
        assertNull(corrected.subcategory)
        assertEquals(ResidenceFilter.NORTH, corrected.residence)
    }

    @Test
    fun filtersAfterCategoryChangeClearsDeletedCustom() {
        val filters = SpeakerFilters(
            customCategoryId = "c_deleted",
            outreach = OutreachStatus.CONTACTED,
        )
        val corrected = filtersAfterCategoryChange(
            filters = filters,
            visibleBuiltInDomains = Domains.ALL,
            existingCustomCategoryIds = setOf("c_1"),
        )
        assertNull(corrected.customCategoryId)
        assertEquals(OutreachStatus.CONTACTED, corrected.outreach)
    }

    @Test
    fun filtersAfterCategoryChangeLeavesUnrelatedFilter() {
        val byDomain = SpeakerFilters(domain = "AI", subcategory = "Category A")
        assertEquals(
            byDomain,
            filtersAfterCategoryChange(
                filters = byDomain,
                visibleBuiltInDomains = Domains.ALL - "סייבר",
                existingCustomCategoryIds = emptySet(),
            ),
        )
        val byCustom = SpeakerFilters(customCategoryId = "c_1")
        assertEquals(
            byCustom,
            filtersAfterCategoryChange(
                filters = byCustom,
                visibleBuiltInDomains = emptyList(),
                existingCustomCategoryIds = setOf("c_1"),
            ),
        )
        assertEquals(
            SpeakerFilters(),
            filtersAfterCategoryChange(
                filters = SpeakerFilters(),
                visibleBuiltInDomains = emptyList(),
                existingCustomCategoryIds = emptySet(),
            ),
        )
    }

    @Test
    fun filtersAfterCategoryChangeWaitsForLoad() {
        val filters = SpeakerFilters(domain = "סייבר", customCategoryId = "c_1")
        assertEquals(
            filters,
            filtersAfterCategoryChange(
                filters = filters,
                visibleBuiltInDomains = emptyList(),
                existingCustomCategoryIds = emptySet(),
                categoriesLoaded = false,
            ),
        )
    }

    // ------------------------------------------------------------ UI source / version

    @Test
    fun categoryManagementUiSource() {
        val shell = mainSource("AppShell.kt")
        assertTrue(shell.contains("ניהול קטגוריות"))
        assertTrue(shell.contains("CategoryManagementDialog("))
        assertTrue(shell.contains("drawerState.close()"))
        // The drawer keeps its insets and the themes/font sizes stay.
        assertTrue(shell.contains("statusBarsPadding()"))
        assertTrue(shell.contains("navigationBarsPadding()"))
        assertTrue(shell.contains("AppThemeId.entries"))
        assertTrue(shell.contains("FontSizeLevel.entries"))
        assertEquals(5, AppThemeId.entries.size)
        assertEquals(4, FontSizeLevel.entries.size)

        val list = mainSource("SpeakerListScreen.kt")
        assertFalse(list.contains("+ הוסף קטגוריה"))
        assertTrue(list.contains("visibleBuiltInDomains("))
        assertTrue(list.contains("filtersAfterCategoryChange("))
        assertTrue(list.contains("customCategoriesLoaded"))

        val dialogs = mainSource("CategoriesListsUi.kt")
        assertTrue(dialogs.contains("ניהול קטגוריות"))
        assertTrue(dialogs.contains("\"הסתר\""))
        assertTrue(dialogs.contains("\"החזר\""))
        assertTrue(dialogs.contains("מוסתרת"))
        assertTrue(dialogs.contains("שינוי שם"))
        assertTrue(dialogs.contains("מחיקה"))
        assertTrue(dialogs.contains("למחוק את הקטגוריה? המרצים עצמם לא יימחקו."))
        assertTrue(dialogs.contains("+ הוסף קטגוריה"))
        assertTrue(dialogs.contains("\"סגירה\""))
        assertTrue(dialogs.contains("ScrollableCheckboxColumn"))
    }

    @Test
    fun repositorySourceKeepsDocumentShape() {
        val repository = mainSource("Repository.kt")
        assertTrue(repository.contains("runTransaction"))
        assertTrue(repository.contains("SetOptions.merge()"))
        assertTrue(repository.contains("FieldValue.serverTimestamp()"))
        assertTrue(repository.contains("customCategoriesDocumentMap("))
        assertTrue(repository.contains("onOptionalListenerError(\"custom_categories_listener\""))
        val mapping = mainSource("FirestoreMapping.kt")
        assertTrue(mapping.contains("__hidden_builtin_domains__"))
        assertTrue(mapping.contains("hiddenBuiltInDomains"))
    }

    @Test
    fun versionAndSigningSource() {
        val gradle = projectFile("app/build.gradle.kts", "build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.0.3\""))
        val versionCodeLine = gradle.lines().first { it.contains("versionCode") }
        assertTrue(versionCodeLine.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.0.3"))
        assertTrue(readme.contains("ניהול קטגוריות"))
        assertTrue(readme.contains("__hidden_builtin_domains__"))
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
