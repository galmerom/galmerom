package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Version 1.1.0: design rounds 1-4, smart search, ambiguous-term chips. */
class MeetupSpeakersV110Test {

    private fun mainSource(fileName: String): String {
        val root = listOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory }
        assertTrue("src/main/java not found", root != null)
        val file = root!!.walkTopDown().firstOrNull { it.isFile && it.name == fileName }
        assertTrue(fileName + " not found", file != null)
        return file!!.readText(Charsets.UTF_8)
    }

    private fun projectFile(vararg paths: String): String {
        val file = paths.map { File(it) }.firstOrNull { it.isFile }
        assertTrue("none of " + paths.toList(), file != null)
        return file!!.readText(Charsets.UTF_8)
    }

    private fun smartSpeakers(): List<Speaker> = listOf(
        speaker(id = "exact", name = "Exact", title = "Construction Lead", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        speaker(id = "hebrew", name = "Hebrew", title = "מנהל בנייה", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        speaker(id = "contech", name = "Contech", title = "ConTech founder", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        speaker(id = "proptech", name = "Proptech", title = "PropTech", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        speaker(id = "infra", name = "Infra", title = "תשתיות", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        speaker(id = "bim", name = "Bim", title = "BIM manager", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        speaker(id = "arch", name = "Arch", title = "אדריכלות", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        speaker(id = "other", name = "Other", title = "Chef", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
    )

    private fun smart(query: String, speakers: List<Speaker>): SmartSearchOutcome =
        smartSearch(
            buildSpeakerSearchIndex(speakers, Blocklist()),
            SpeakerFilters(),
            KeywordState(text = query),
            SpeakerSort.NAME,
        )

    // ------------------------------------------------------------ A
    @Test
    fun bottomNavVectorIconsSource() {
        val shell = mainSource("AppShell.kt")
        assertTrue(shell.contains("R.drawable.ic_nav_people"))
        assertTrue(shell.contains("R.drawable.ic_nav_communities"))
        assertTrue(shell.contains("R.drawable.ic_nav_star"))
        assertFalse(shell.contains("👥"))
        assertFalse(shell.contains("⬡"))
        assertFalse(shell.contains("\"★\""))
    }

    @Test
    fun drawerSectionsThemeCardsFontPreviewSource() {
        val shell = mainSource("AppShell.kt")
        assertTrue(shell.contains("\"ניהול\""))
        assertTrue(shell.contains("\"תצוגה\""))
        assertTrue(shell.contains("\"צבעים\""))
        assertTrue(shell.contains("\"גודל גופן\""))
        assertTrue(shell.contains("\"✓\""))
        assertTrue(shell.contains("כך ייראה הטקסט באפליקציה"))
        assertTrue(shell.contains("AppVersionFooter()"))
        assertTrue(shell.contains("theme.backgroundArgb"))
        assertTrue(shell.contains("theme.accentArgb"))
    }

    @Test
    fun emptyTalksCompactLineSource() {
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertTrue(detail.contains("אין הרצאות קודמות במאגר"))
        assertFalse(detail.contains("אין הרצאות קודמות במאגר."))
    }

    @Test
    fun communityCardsCalmTagsPillSource() {
        val communities = mainSource("CommunitiesScreen.kt")
        assertTrue(communities.contains("0xFFEEF2F7"))
        assertTrue(communities.contains("0xFF546E7A"))
        assertTrue(communities.contains("אירועים"))
    }

    // ------------------------------------------------------------ B
    @Test
    fun communityDetailAndEventCardsSource() {
        val communities = mainSource("CommunitiesScreen.kt")
        assertTrue(communities.contains("דף הקהילה"))
        assertTrue(communities.contains("אירועים בשנתיים האחרונות"))
        assertTrue(communities.contains("דף האירוע"))
        assertTrue(communities.contains("contentDescription = \"חזרה\""))
        assertFalse(communities.contains("חזרה ›"))
    }

    @Test
    fun speakerCardContactAndOutreachRowSource() {
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertTrue(detail.contains("פרטי קשר"))
        assertTrue(detail.contains("סטטוס פנייה"))
        assertFalse(detail.contains("label = \"פנייה\""))
    }

    // ------------------------------------------------------------ C
    @Test
    fun quickAddPasteAndCategoriesSource() {
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertTrue(detail.contains("הדבקה"))
        assertTrue(detail.contains("לוח ההעתקה ריק."))
        assertTrue(detail.contains("קטגוריות שהוספת"))
        assertTrue(detail.contains("+ שיוך לקטגוריה"))
    }

    @Test
    fun contactLinkNativePickerNoPermissionSource() {
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertTrue(detail.contains("Intent.ACTION_PICK"))
        assertTrue(detail.contains("ContactsContract.Contacts.CONTENT_URI"))
        assertTrue(detail.contains("חבר לאיש קשר"))
        assertTrue(detail.contains("פתח באנשי הקשר"))
        assertFalse(detail.contains("ACTION_INSERT"))
        val manifest = projectFile(
            "src/main/AndroidManifest.xml",
            "app/src/main/AndroidManifest.xml",
        )
        assertFalse(manifest.contains("READ_CONTACTS"))
        val stores = mainSource("LocalStores.kt")
        assertTrue(stores.contains("meetup_speakers_contact_links"))
    }

    @Test
    fun pendingCategoriesUnionAppliedOnce() {
        assertEquals(
            listOf("a", "b", "c"),
            pendingCategoriesUnion(listOf("a", "b"), listOf("b", "c")),
        )
        val existing = speaker(id = "s1").copy(customCategoryIds = listOf("a"))
        val pending = mapOf(existing.linkedinUrl to listOf("b"))
        val applications = pendingCategoryApplications(pending, listOf(existing))
        assertEquals(1, applications.size)
        assertEquals(listOf("a", "b"), applications[0].categoryIds)
        assertTrue(remainingPendingCategories(pending, listOf(existing)).isEmpty())
        val deleted = existing.copy(deleted = true)
        assertTrue(pendingCategoryApplications(pending, listOf(deleted)).isEmpty())
        assertEquals("אין מרצים", speakerCountBadgeText(0))
        assertEquals("14 מרצים", speakerCountBadgeText(14))
    }

    @Test
    fun managementCountBadgesSource() {
        val dialogs = mainSource("CategoriesListsUi.kt")
        assertTrue(dialogs.contains("speakerCounts"))
        assertTrue(dialogs.contains("customCounts"))
        assertTrue(dialogs.contains("builtInCounts"))
        assertTrue(dialogs.contains("speakerCountBadgeText"))
    }

    // ------------------------------------------------------------ D
    @Test
    fun listShareTextFormat() {
        val one = speaker(
            id = "1", name = "Dana Levi", title = "CTO", company = "Example",
            city = "חיפה", linkedinUrl = "https://www.linkedin.com/in/dana",
        )
        val two = speaker(
            id = "2", name = "No Fields", title = "", company = "",
            city = "", linkedinUrl = "",
        )
        val text = listShareText("מיטאפ במרכז לתעשייה", listOf(one, two))
        val lines = text.lines()
        assertEquals("מיטאפ במרכז לתעשייה (2)", lines[0])
        assertTrue(text.contains("1. Dana Levi"))
        assertTrue(text.contains(one.companyTitle))
        assertTrue(text.contains("חיפה"))
        assertTrue(text.contains("https://www.linkedin.com/in/dana"))
        assertTrue(text.contains("2. No Fields"))
        assertTrue(text.contains("\n\n2."))
    }

    @Test
    fun prevNextPositionAndBoundariesSource() {
        assertEquals("3 מתוך 8", prevNextPositionText(2, 8))
        assertEquals("1 מתוך 8", prevNextPositionText(0, 8))
        assertEquals("8 מתוך 8", prevNextPositionText(7, 8))
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertTrue(detail.contains("הקודם"))
        assertTrue(detail.contains("הבא"))
        assertTrue(detail.contains("prevNextPositionText"))
        assertTrue(detail.contains("שמירת הערות"))
    }

    @Test
    fun notApprovedAbsentSource() {
        val communities = mainSource("CommunitiesScreen.kt")
        val detail = mainSource("SpeakerDetailScreen.kt")
        assertFalse(communities.contains("Snackbar"))
        assertFalse(detail.contains("Snackbar"))
        assertTrue(communities.contains("שיתוף"))
        assertTrue(communities.contains("Intent.ACTION_SEND"))
        assertTrue(communities.contains("createChooser"))
    }

    // ------------------------------------------------------------ E smart
    @Test
    fun smartSearchConstructionStep1() {
        val outcome = smart("construction", smartSpeakers())
        val ids = outcome.results.map { it.speaker.id }
        assertTrue(ids.containsAll(listOf("exact", "hebrew", "contech", "proptech", "bim", "arch")))
        assertFalse(ids.contains("other"))
        assertFalse(ids.contains("infra"))
        assertEquals("exact", ids.first())
        assertFalse(outcome.expandedUsed)
    }

    @Test
    fun smartSearchHebrewFindsEnglish() {
        val outcome = smart("סייבר", listOf(
            speaker(id = "en", title = "Cybersecurity Lead", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "he", title = "אבטחת מידע", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "no", title = "Chef", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "x1", title = "סייבר", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "x2", title = "Cyber", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        ))
        val ids = outcome.results.map { it.speaker.id }
        assertTrue(ids.containsAll(listOf("en", "he", "x1", "x2")))
        assertFalse(ids.contains("no"))
    }

    @Test
    fun smartSearchStep2OnlyWhenFew() {
        val speakers = listOf(
            speaker(id = "exact", title = "Construction", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "related", title = "קבלן בטון", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "no", title = "Chef", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        )
        val outcome = smart("construction", speakers)
        assertTrue(outcome.expandedUsed)
        val ids = outcome.results.map { it.speaker.id }
        assertEquals(ids.distinct(), ids)
        assertTrue(ids.contains("related"))
        assertTrue(outcome.expandedIds.contains("related"))
        assertEquals("exact", ids.first())
    }

    @Test
    fun smartSearchShortTermsWholeWord() {
        val speakers = listOf(
            speaker(id = "ai", title = "AI Lead", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "said", title = "Said the manager", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "he", title = "בינה מלאכותית", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "x1", title = "Artificial Intelligence", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
            speaker(id = "x2", title = "AI", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList()),
        )
        val ids = smart("ai", speakers).results.map { it.speaker.id }
        assertTrue(ids.containsAll(listOf("ai", "he", "x1", "x2")))
        assertFalse(ids.contains("said"))
    }

    @Test
    fun regularSearchUnchangedBySmartGroups() {
        val speakers = smartSpeakers()
        val regular = applySpeakerQuery(
            speakers, Blocklist(), SpeakerFilters(),
            KeywordState(text = "construction"), DEFAULT_SYNONYM_GROUPS,
        ).map { it.speaker.id }
        // Regular search uses only the default groups (בנייה/construction/proptech...),
        // never the smart-only terms such as contech/BIM/תשתיות.
        assertFalse(regular.contains("contech"))
        assertFalse(regular.contains("bim"))
        assertFalse(regular.contains("infra"))
    }

    @Test
    fun smartSearchPerformance5000() {
        val speakers = (1..5000).map { i ->
            speaker(
                id = "s" + i, name = "Speaker " + i,
                title = if (i % 100 == 0) "בנייה" else "Manager " + i,
                headline = "", shortBio = "", domains = emptyList(),
                subcategories = emptyList(), talks = emptyList(),
            )
        }
        val index = buildSpeakerSearchIndex(speakers, Blocklist())
        val start = System.nanoTime()
        val outcome = smartSearch(
            index, SpeakerFilters(), KeywordState(text = "construction"), SpeakerSort.NAME,
        )
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(50, outcome.results.size)
        assertTrue("smart search took " + elapsedMs + "ms", elapsedMs < 1000)
    }

    // ------------------------------------------------------------ E chips
    @Test
    fun ambiguousKindDetection() {
        assertEquals(AmbiguousKind.ARCHITECT, ambiguousKindFor("ארכיטקט"))
        assertEquals(AmbiguousKind.ARCHITECT, ambiguousKindFor("architect"))
        assertEquals(AmbiguousKind.DESIGNER, ambiguousKindFor("מעצבת"))
        assertEquals(AmbiguousKind.DESIGNER, ambiguousKindFor("designer"))
        assertEquals(null, ambiguousKindFor("בנייה"))
    }

    @Test
    fun architectDisambiguation() {
        val tech = speaker(id = "tech", title = "Cloud Architect", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList())
        val software = speaker(id = "sw", title = "ארכיטקט תוכנה", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList())
        val builder = speaker(id = "builder", title = "אדריכלית", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList())
        val pool = listOf(tech, software, builder).map { SpeakerSearchResult(it) }
        val results = listOf(tech, software).map { SpeakerSearchResult(it) }
        val building = applyDisambiguation(results, DisambiguationChoice.BUILDING, pool)
            .map { it.speaker.id }
        assertEquals(listOf("builder"), building)
        val techOnly = applyDisambiguation(results, DisambiguationChoice.TECH, pool)
            .map { it.speaker.id }
        assertEquals(listOf("tech", "sw"), techOnly)
        val cleared = applyDisambiguation(results, null, pool).map { it.speaker.id }
        assertEquals(listOf("tech", "sw"), cleared)
    }

    @Test
    fun designerDisambiguation() {
        val product = speaker(id = "product", title = "Product Designer UX", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList())
        val interior = speaker(id = "interior", title = "מעצבת פנים", headline = "", shortBio = "", domains = emptyList(), subcategories = emptyList(), talks = emptyList())
        val results = listOf(product, interior).map { SpeakerSearchResult(it) }
        assertEquals(
            listOf("product"),
            applyDisambiguation(results, DisambiguationChoice.PRODUCT_UX, results)
                .map { it.speaker.id },
        )
        assertEquals(
            listOf("interior"),
            applyDisambiguation(results, DisambiguationChoice.INTERIOR_INDUSTRIAL, results)
                .map { it.speaker.id },
        )
    }

    @Test
    fun smartSearchUiSource() {
        val list = mainSource("SpeakerListScreen.kt")
        // 1.2.0 (R106-2): smart search lives in the split-button menu
        // with an active chip, not in a separate row.
        assertTrue(list.contains("✨ חיפוש חכם"))
        assertTrue(list.contains("smartSearchChipLabel"))
        assertTrue(list.contains("אדריכלות ובנייה"))
        assertTrue(list.contains("תוכנה והייטק"))
        assertTrue(list.contains("עיצוב מוצר ו־UX/UI"))
        assertTrue(list.contains("אדריכלות, פנים ותעשייתי"))
    }

    // ------------------------------------------------------------ version
    @Test
    fun version110() {
        val gradle = projectFile("build.gradle.kts", "app/build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.2.0\""))
        assertTrue(gradle.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.2.0"))
    }
}
