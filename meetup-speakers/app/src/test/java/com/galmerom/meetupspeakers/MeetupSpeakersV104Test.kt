package com.galmerom.meetupspeakers

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Version 1.0.4 checks (task 095): numeric rating badge, LinkedIn card
 * button, «שיוך לרשימות» dialog logic, hidden custom lists (metadata item
 * in custom_categories, never a field on list documents), list management,
 * detail screen cleanup, UI source text and version. Neutral fixtures only.
 */
class MeetupSpeakersV104Test {

    private fun categoryItem(id: String, name: String): Map<String, Any?> =
        linkedMapOf<String, Any?>("id" to id, "name" to name, "createdAt" to 1000L)

    private fun hiddenDomainsItem(hidden: List<String>): Map<String, Any?> =
        linkedMapOf(
            "id" to HIDDEN_BUILTIN_METADATA_ID,
            "name" to "",
            "hiddenBuiltInDomains" to hidden,
        )

    private fun hiddenListsItem(ids: List<Any?>): Map<String, Any?> =
        linkedMapOf(
            "id" to HIDDEN_SPEAKER_LISTS_METADATA_ID,
            "name" to "",
            "hiddenSpeakerListIds" to ids,
        )

    private fun document(items: List<Map<String, Any?>>): Map<String, Any?> =
        linkedMapOf("categories" to items, "updatedAt" to 2000L)

    // ------------------------------------------------------------ rating badge

    @Test
    fun ratingBadgeText() {
        for (rating in 1..5) {
            assertEquals(rating.toString(), sharonRatingBadgeText(rating))
        }
        assertEquals("—", sharonRatingBadgeText(null))
        // Out-of-range stored values read as unrated, never rescaled.
        assertEquals("—", sharonRatingBadgeText(0))
        assertEquals("—", sharonRatingBadgeText(9))
    }

    // ------------------------------------------------------------ talks cap

    @Test
    fun atMostFiveTalksNewestFirst() {
        val talks = (1..8).map { day ->
            Talk(eventId = "e" + day, date = "2026-01-0" + day, talkTitle = "Talk " + day)
        }
        val many = speaker(talks = talks.shuffled())
        assertEquals(
            listOf("2026-01-08", "2026-01-07", "2026-01-06", "2026-01-05", "2026-01-04"),
            talksNewestFirst(many).take(5).map { it.date },
        )
        val few = speaker(talks = talks.take(3))
        assertEquals(3, talksNewestFirst(few).take(5).size)
        val none = speaker(talks = emptyList())
        assertTrue(talksNewestFirst(none).take(5).isEmpty())
    }

    // ------------------------------------------------------------ hidden lists parsing

    @Test
    fun hiddenListsParsingMissingAndEmpty() {
        assertTrue(hiddenSpeakerListIdsFromMap(null).isEmpty())
        assertTrue(hiddenSpeakerListIdsFromMap(document(emptyList())).isEmpty())
        assertTrue(
            hiddenSpeakerListIdsFromMap(
                document(listOf(categoryItem("c_1", "Category A"))),
            ).isEmpty(),
        )
        assertTrue(
            hiddenSpeakerListIdsFromMap(
                document(listOf(hiddenListsItem(emptyList()))),
            ).isEmpty(),
        )
        // Item without the field at all.
        val noField = linkedMapOf<String, Any?>(
            "id" to HIDDEN_SPEAKER_LISTS_METADATA_ID,
            "name" to "",
        )
        assertTrue(hiddenSpeakerListIdsFromMap(document(listOf(noField))).isEmpty())
    }

    @Test
    fun hiddenListsParsingDuplicatesAndNonStrings() {
        val parsed = parseCustomCategoriesDocument(
            document(
                listOf(
                    categoryItem("c_1", "Category A"),
                    hiddenListsItem(listOf("list-1", " list-1 ", 42, null, "", "list-2")),
                    hiddenDomainsItem(listOf("סייבר")),
                ),
            ),
        )
        assertEquals(listOf("list-1", "list-2"), parsed.hiddenSpeakerListIds)
        assertEquals(listOf("סייבר"), parsed.hiddenBuiltInDomains)
        // Neither metadata item is ever a category.
        assertEquals(listOf("c_1"), parsed.categories.map { it.id })
        assertEquals(
            listOf("c_1"),
            customCategoriesFromMap(
                document(
                    listOf(
                        hiddenListsItem(listOf("list-1")),
                        categoryItem("c_1", "Category A"),
                    ),
                ),
            ).map { it.id },
        )
    }

    // ------------------------------------------------------------ hidden lists writing

    @Test
    fun hideAndRestorePreserveEverythingElse() {
        // Future metadata sentinel: empty name, same contract as 1.0.3, so it is
        // stored and preserved but never parsed as a custom category.
        val unknown = linkedMapOf<String, Any?>(
            "id" to "future_item",
            "name" to "",
            "extra" to "keep",
        )
        val items = listOf(
            categoryItem("c_1", "Category A"),
            hiddenDomainsItem(listOf("סייבר")),
            unknown,
        )
        val hidden = withHiddenSpeakerListIds(items, listOf("list-1", "list-2", "list-1"))
        assertEquals(items.size + 1, hidden.size)
        val parsed = parseCustomCategoriesDocument(document(hidden))
        assertEquals(listOf("list-1", "list-2"), parsed.hiddenSpeakerListIds)
        assertEquals(listOf("סייבר"), parsed.hiddenBuiltInDomains)
        assertEquals(listOf("c_1"), parsed.categories.map { it.id })
        assertTrue(hidden.contains(unknown))
        assertEquals("keep", hidden.first { it["id"] == "future_item" }["extra"])

        val restored = withHiddenSpeakerListIds(hidden, listOf("list-2"))
        assertEquals(
            listOf("list-2"),
            parseCustomCategoriesDocument(document(restored)).hiddenSpeakerListIds,
        )
        assertEquals(
            listOf("סייבר"),
            parseCustomCategoriesDocument(document(restored)).hiddenBuiltInDomains,
        )
        // Restoring the last one keeps the item with an empty list, at most one.
        val cleared = withHiddenSpeakerListIds(restored, emptyList())
        assertEquals(
            1,
            cleared.count { it["id"] == HIDDEN_SPEAKER_LISTS_METADATA_ID },
        )
        assertTrue(
            parseCustomCategoriesDocument(document(cleared))
                .hiddenSpeakerListIds.isEmpty(),
        )
        assertTrue(unknown in restored)
        assertTrue(unknown in cleared)
        assertEquals(
            listOf("c_1"),
            parseCustomCategoriesDocument(document(cleared)).categories.map { it.id },
        )
        // No item is created for an empty list.
        assertEquals(items, withHiddenSpeakerListIds(items, emptyList()))
        // Duplicate metadata items collapse into one.
        val duplicated = withHiddenSpeakerListIds(
            listOf(hiddenListsItem(listOf("a")), hiddenListsItem(listOf("b"))),
            listOf("c"),
        )
        assertEquals(1, duplicated.size)
        assertEquals(listOf("c"), duplicated[0]["hiddenSpeakerListIds"])
    }

    @Test
    fun categoryWritesPreserveHiddenListsItem() {
        val items = listOf(
            categoryItem("c_1", "Category A"),
            hiddenListsItem(listOf("list-1")),
        )
        val added = addCategoryItem(items, categoryItem("c_2", "Category B"))
        assertEquals(
            listOf("list-1"),
            parseCustomCategoriesDocument(document(added)).hiddenSpeakerListIds,
        )
        val renamed = renameCategoryItem(items, "c_1", "Category Z")
        assertEquals(
            listOf("list-1"),
            parseCustomCategoriesDocument(document(renamed)).hiddenSpeakerListIds,
        )
        val deleted = deleteCategoryItem(items, "c_1")
        assertEquals(
            listOf("list-1"),
            parseCustomCategoriesDocument(document(deleted)).hiddenSpeakerListIds,
        )
        // Metadata items cannot be renamed or deleted as categories.
        assertEquals(
            items,
            renameCategoryItem(items, HIDDEN_SPEAKER_LISTS_METADATA_ID, "Nope"),
        )
        assertEquals(
            items,
            deleteCategoryItem(items, HIDDEN_SPEAKER_LISTS_METADATA_ID),
        )
        val domainsHidden = withHiddenBuiltInDomains(items, listOf("מוצר"))
        val parsed = parseCustomCategoriesDocument(document(domainsHidden))
        assertEquals(listOf("list-1"), parsed.hiddenSpeakerListIds)
        assertEquals(listOf("מוצר"), parsed.hiddenBuiltInDomains)
        // The written document has only categories and updatedAt.
        assertEquals(
            setOf("categories", "updatedAt"),
            customCategoriesDocumentMap(domainsHidden, 3000L).keys,
        )
    }

    @Test
    fun hiddenListsItemRespectsItemLimit() {
        val full = (1..MAX_CATEGORY_ITEMS).map { categoryItem("c_" + it, "Cat " + it) }
        try {
            withHiddenSpeakerListIds(full, listOf("list-1"))
            fail("expected the 100-item limit to reject a new metadata item")
        } catch (expected: IllegalStateException) {
            // expected
        }
        // Updating an existing item at the limit still works.
        val atLimit = full.dropLast(1) + hiddenListsItem(listOf("list-1"))
        assertEquals(
            MAX_CATEGORY_ITEMS,
            withHiddenSpeakerListIds(atLimit, listOf("list-2")).size,
        )
    }

    // ------------------------------------------------------------ filtering / saving

    @Test
    fun visibleListsFilteringIgnoresDeletedIds() {
        val lists = listOf(
            NamedSpeakerList("list-1", "List A", listOf("a")),
            NamedSpeakerList("list-2", "List B", listOf("a")),
            NamedSpeakerList("list-3", "List C", emptyList()),
        )
        assertEquals(
            listOf("list-1", "list-3"),
            visibleSpeakerLists(lists, setOf("list-2", "deleted-id")).map { it.id },
        )
        assertEquals(lists, visibleSpeakerLists(lists, emptySet()))
    }

    @Test
    fun savingDialogNeverChangesHiddenMembership() {
        val lists = listOf(
            NamedSpeakerList("active-1", "Active A", listOf("a")),
            NamedSpeakerList("active-2", "Active B", emptyList()),
            NamedSpeakerList("hidden-1", "Hidden A", listOf("a")),
            NamedSpeakerList("hidden-2", "Hidden B", emptyList()),
        )
        // Speaker a is in active-1 and hidden-1; the dialog shows only the
        // active lists and the user selects active-2 only.
        val changes = speakerListMembershipChanges(
            speakerId = "a",
            lists = lists,
            selectedListIds = setOf("active-2"),
            hiddenListIds = setOf("hidden-1", "hidden-2"),
        )
        assertEquals(
            listOf("active-1" to false, "active-2" to true),
            changes,
        )
        // Selecting nothing removes only from active lists.
        assertEquals(
            listOf("active-1" to false),
            speakerListMembershipChanges(
                "a",
                lists,
                emptySet(),
                setOf("hidden-1", "hidden-2"),
            ),
        )
    }

    @Test
    fun interestingActiveRule() {
        val active = NamedSpeakerList("active-1", "Active A", listOf("a"))
        val hidden = NamedSpeakerList("hidden-1", "Hidden A", listOf("a"))
        val lists = listOf(active, hidden)
        val hiddenIds = setOf("hidden-1")
        assertTrue(
            isInterestingActive(
                speaker(id = "b", relevance = Relevance.INTERESTING),
                lists,
                hiddenIds,
            ),
        )
        assertTrue(isInterestingActive(speaker(id = "a"), lists, hiddenIds))
        // Membership only in a hidden list does not make it active.
        assertFalse(
            isInterestingActive(
                speaker(id = "a"),
                listOf(hidden),
                hiddenIds,
            ),
        )
        assertFalse(isInterestingActive(speaker(id = "b"), lists, hiddenIds))
        assertFalse(
            isInterestingActive(
                speaker(id = "b", relevance = Relevance.IRRELEVANT),
                lists,
                hiddenIds,
            ),
        )
    }

    // ------------------------------------------------------------ repository fake

    @Test
    fun inMemoryHideRestoreAndDeleteLists() = runBlocking {
        val listA = NamedSpeakerList("list-1", "List A", listOf("a"))
        val listB = NamedSpeakerList("list-2", "List B", listOf("a", "b"))
        val repo = InMemorySpeakersRepository(
            initialSpeakers = listOf(speaker(id = "a"), speaker(id = "b")),
            initialSpeakerLists = listOf(listA, listB),
        )
        repo.hideSpeakerList("list-1")
        assertEquals(listOf("list-1"), repo.hiddenSpeakerListIds.value)
        // Speakers and membership are untouched; hiding twice is a no-op.
        repo.hideSpeakerList("list-1")
        assertEquals(listOf("list-1"), repo.hiddenSpeakerListIds.value)
        assertEquals(listOf("a"), repo.speakerLists.value[0].speakerIds)
        assertEquals(2, repo.speakers.value.size)
        repo.restoreSpeakerList("list-1")
        assertTrue(repo.hiddenSpeakerListIds.value.isEmpty())
        assertEquals(listOf("a"), repo.speakerLists.value[0].speakerIds)
        // Deleting a hidden list cleans its hidden id; speakers stay.
        repo.hideSpeakerList("list-2")
        repo.deleteSpeakerList("list-2")
        assertTrue(repo.hiddenSpeakerListIds.value.isEmpty())
        assertEquals(listOf("list-1"), repo.speakerLists.value.map { it.id })
        assertEquals(2, repo.speakers.value.size)
    }

    @Test
    fun listRenameValidationIncludesHiddenAndAllowsSameName() {
        // Existing names include hidden lists and «מעניינים»; the renamed
        // list itself is excluded, so keeping its name is allowed.
        val existing = listOf("מעניינים", "Hidden A", "List B")
        assertEquals(ListNameCheck.DUPLICATE, validateListName("hidden a", existing))
        assertEquals(ListNameCheck.DUPLICATE, validateListName("מעניינים", existing))
        assertEquals(ListNameCheck.VALID, validateListName("List A", existing))
        assertEquals(ListNameCheck.BLANK, validateListName(" ", existing))
        assertEquals(ListNameCheck.TOO_LONG, validateListName("x".repeat(61), existing))
    }

    // ------------------------------------------------------------ UI source

    @Test
    fun speakerCardSource() {
        val card = mainSource("SpeakerCard.kt")
        assertFalse(card.contains("StarsRow"))
        assertTrue(card.contains("0xFF0A66C2"))
        assertTrue(card.contains("0xFFD8E1EC"))
        assertTrue(card.contains("0xFF8A99AA"))
        assertTrue(card.contains("SharonRatingBadge"))
        assertTrue(card.contains("sharonRatingBadgeText"))
        assertTrue(card.contains("LinkedInCardButton"))
        assertTrue(card.contains("Canvas"))
        // The list card hides the outreach pill; the detail may keep it.
        assertTrue(card.contains("showOutreachStatus = false"))
        assertTrue(card.contains("showOutreachStatus: Boolean = true"))
        assertTrue(card.contains("if (showOutreachStatus)"))
        // LinkedIn sits above the green circle in the card column.
        assertBefore(card, "LinkedInCardButton(linkedinUrl", "MeetupCountCircle(")
        // Rating badge sits under the photo.
        assertBefore(card, "SpeakerPhoto(speaker = speaker, size = 64.dp)", "SharonRatingBadge(")
    }

    @Test
    fun listsDialogAndManagementSource() {
        val dialogs = mainSource("CategoriesListsUi.kt")
        assertTrue(dialogs.contains("שיוך לרשימות"))
        assertTrue(dialogs.contains("אפשר לבחור יותר מרשימה אחת"))
        assertTrue(dialogs.contains("+ רשימה חדשה"))
        assertTrue(dialogs.contains("ניהול רשימות"))
        assertTrue(dialogs.contains("מוסתרת"))
        assertTrue(dialogs.contains("הסתר"))
        assertTrue(dialogs.contains("החזר"))
        assertTrue(dialogs.contains("שינוי שם"))
        assertTrue(dialogs.contains("למחוק את הרשימה? המרצים עצמם לא יימחקו."))
        assertTrue(dialogs.contains("ScrollableCheckboxColumn"))
        val shell = mainSource("AppShell.kt")
        assertTrue(shell.contains("ניהול רשימות"))
        assertTrue(shell.contains("ניהול קטגוריות"))
        assertTrue(shell.contains("ListManagementDialog("))
        // Drawer keeps the 5 themes and 4 font-size levels.
        assertTrue(shell.contains("AppThemeId.entries"))
        assertTrue(shell.contains("FontSizeLevel.entries"))
        assertEquals(5, AppThemeId.entries.size)
        assertEquals(4, FontSizeLevel.entries.size)
    }

    @Test
    fun detailScreenSource() {
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertFalse(detail.contains("הוספה לרשימה"))
        assertFalse(detail.contains("קטגוריות"))
        assertFalse(detail.contains("לא רלוונטי"))
        assertTrue(detail.contains("LinkedIn"))
        assertTrue(detail.contains("מחיקה"))
        assertTrue(detail.contains("talksNewestFirst(speaker).take(5)"))
        assertTrue(detail.contains("SpeakerListsAssignmentDialog("))
        assertTrue(detail.contains("showIrrelevant = false"))
        // LinkedIn/delete row is above the past-talks section.
        assertBefore(detail, "Text(\"LinkedIn\"", "הרצאות קודמות")
        // Rating and outreach dropdowns stay.
        assertTrue(detail.contains("label = \"ציון\""))
        assertTrue(detail.contains("label = \"פנייה\""))
    }

    @Test
    fun mainListAndListsScreenSource() {
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("SpeakerListsAssignmentDialog("))
        assertTrue(list.contains("isInterestingActive("))
        assertTrue(list.contains("visibleSpeakerLists("))
        val communities = mainSource("CommunitiesScreen.kt")
        val screen = communities
            .substringAfter("fun RelevanceScreen")
            .substringBefore("/** «קהילות»")
        assertTrue(screen.contains("visibleSpeakerLists("))
        assertTrue(screen.contains("פתיחת כרטיס"))
        assertTrue(screen.contains("הסרה"))
        assertTrue(screen.contains("העברה למעניינים"))
        assertFalse(screen.contains("✓ מעניין"))
        val appState = mainSource("AppState.kt")
        assertTrue(appState.contains("speakerListMembershipChanges("))
        assertTrue(appState.contains("hiddenSpeakerListIds"))
    }

    @Test
    fun repositoryAndMappingSource() {
        val mapping = mainSource("FirestoreMapping.kt")
        assertTrue(mapping.contains("__hidden_speaker_lists__"))
        assertTrue(mapping.contains("hiddenSpeakerListIds"))
        assertTrue(mapping.contains("withHiddenSpeakerListIds"))
        val repository = mainSource("Repository.kt")
        assertTrue(repository.contains("hiddenSpeakerListIds"))
        assertTrue(repository.contains("hideSpeakerList"))
        assertTrue(repository.contains("restoreSpeakerList"))
        assertTrue(repository.contains("updateCustomCategoriesDocument(\"hide_speaker_list\""))
        // No new field is written on list documents.
        assertFalse(repository.contains("\"hidden\" to"))
    }

    // ------------------------------------------------------------ version/signing

    @Test
    fun versionAndSigningSource() {
        val gradle = projectFile("app/build.gradle.kts", "build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.0.4\""))
        assertFalse(gradle.contains("versionName = \"1.0.3\""))
        val versionCodeLine = gradle.lines().first { it.contains("versionCode") }
        assertTrue(versionCodeLine.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.0.4"))
        assertTrue(readme.contains("ניהול רשימות"))
        assertTrue(readme.contains("__hidden_speaker_lists__"))
        assertTrue(readme.contains("hiddenSpeakerListIds"))
    }

    // ------------------------------------------------------------ helpers

    private fun assertBefore(source: String, first: String, second: String) {
        val firstIndex = source.indexOf(first)
        val secondIndex = source.indexOf(second)
        assertTrue("missing: " + first, firstIndex >= 0)
        assertTrue("missing: " + second, secondIndex >= 0)
        assertTrue(first + " must come before " + second, firstIndex < secondIndex)
    }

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
