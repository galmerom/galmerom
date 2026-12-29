package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Version 1.0.8 checks: the match-mode dropdown is removed from the search
 * row (only the wide search field and «חפש» stay), comma-separated words
 * default to OR, and a long press on the field opens the comma explanation
 * together with a radio choice between OR and AND.
 */
class MeetupSpeakersV108Test {

    // ------------------------------------------------------------ search row

    @Test
    fun searchRowHasOnlyFieldAndSearchButton() {
        val list = mainSource("SpeakerListScreen.kt")
        val row = list.substringAfter("// 2) One search row (1.0.8)")
            .substringBefore("// Ambiguous-term chips (E2)")
        assertTrue(row.contains("OutlinedTextField("))
        assertTrue(row.contains(".weight(1f)"))
        assertTrue(row.contains("SplitSearchButton(")) // 1.2.0 split «חפש | ▾»
        assertTrue(row.contains("searchLongPressTip { showSearchTip = true }"))
        // No dropdown / mode pill in the row any more.
        assertFalse(row.contains("DropdownMenu"))
        assertFalse(row.contains("OutlinedButton"))
        assertFalse(row.contains("modeMenuExpanded"))
        assertFalse(row.contains(" ▾"))
        assertFalse(list.contains("keywordState.mode.hebrew + \" ▾\""))
        // 1.2.0 (R106-2): the only dropdown is the split-search menu.
        assertTrue(list.contains("DropdownMenu("))
        assertTrue(list.contains("חיפוש רגיל"))
        // Exactly two children in the search row: the field and the button.
        assertEquals(1, row.split("OutlinedTextField(").size - 1)
        // «חפש» once (the × clear is an IconButton inside the field).
        assertEquals(1, row.split("Button(").size - 1 - (row.split("IconButton(").size - 1))
    }

    // ------------------------------------------------------------ default OR

    @Test
    fun defaultModeIsOr() {
        assertEquals(KeywordMode.ANY, KeywordState().mode)
        assertEquals(KeywordMode.ANY, KeywordState(text = "ענן, דאטה").mode)
        // Clearing the text keeps the chosen mode; a full reset returns to OR.
        assertEquals(KeywordMode.ALL, KeywordState(text = "a", mode = KeywordMode.ALL).clear().mode)
    }

    @Test
    fun commaSeparatedWordsMatchAnyByDefault() {
        fun plain(id: String, word: String) = speaker(
            id = id,
            name = word,
            domains = emptyList(),
            subcategories = emptyList(),
            company = "",
            title = "",
            headline = "",
            shortBio = "",
            talks = emptyList(),
        )
        val speakers = listOf(
            plain("cloud-only", "Cloud"),
            plain("data-only", "Data"),
            plain("both", "Cloud Data"),
        )
        val state = KeywordState(text = "cloud, data")
        assertEquals(listOf("cloud", "data"), state.keywords)
        val ids = searchSpeakers(
            speakers, state.keywords, state.mode, emptyList(),
        ).map { it.speaker.id }.toSet()
        assertEquals(setOf("cloud-only", "data-only", "both"), ids)
        val all = searchSpeakers(
            speakers, state.keywords, KeywordMode.ALL, emptyList(),
        ).map { it.speaker.id }.toSet()
        assertEquals(setOf("both"), all)
    }

    // ------------------------------------------------------------ long-press dialog

    @Test
    fun longPressDialogExplainsCommasAndOffersModeChoice() {
        assertEquals(
            "ניתן להכניס מילים מרובות מופרדות בפסיק כדי לחפש מספר מונחים ביחד.",
            SEARCH_COMMA_TIP,
        )
        assertEquals("לפחות אחת (OR)", SEARCH_MODE_ANY_LABEL)
        assertEquals("כל המילים (AND)", SEARCH_MODE_ALL_LABEL)
        val list = mainSource("SpeakerListScreen.kt")
        val dialog = list.substringAfter("if (showSearchTip) {")
            .substringBefore("/** One radio option")
        assertTrue(dialog.contains("Text(SEARCH_COMMA_TIP)"))
        assertTrue(dialog.contains("selectableGroup()"))
        assertTrue(dialog.contains("label = SEARCH_MODE_ANY_LABEL"))
        assertTrue(dialog.contains("label = SEARCH_MODE_ALL_LABEL"))
        assertTrue(dialog.contains("selected = keywordState.mode == KeywordMode.ANY"))
        assertTrue(dialog.contains("selected = keywordState.mode == KeywordMode.ALL"))
        // Choosing an option updates the mode at once; the mode change is
        // observed by the existing LaunchedEffect that re-applies the search.
        assertTrue(dialog.contains("listState.keywordState.copy(mode = KeywordMode.ANY)"))
        assertTrue(dialog.contains("listState.keywordState.copy(mode = KeywordMode.ALL)"))
        assertTrue(list.contains("LaunchedEffect(filters, listState.sort, keywordState.mode)"))
        assertTrue(dialog.contains("dismissText = \"סגור\""))
        // Radio buttons, whole row clickable.
        assertTrue(list.contains("RadioButton(selected = selected, onClick = null)"))
        assertTrue(list.contains("role = Role.RadioButton"))
    }

    @Test
    fun longPressDetectionUnchanged() {
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("changedToUpIgnoreConsumed()"))
        assertFalse(list.contains("changedToUpOrCanceled"))
        assertTrue(list.contains("PointerEventPass.Initial"))
        assertFalse(list.contains(".consume()"))
    }

    // ------------------------------------------------------------ version/signing

    @Test
    fun versionAndSigningSource() {
        val gradle = projectFile("app/build.gradle.kts", "build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.2.0\""))
        assertFalse(gradle.contains("versionName = \"1.0.7\""))
        val versionCodeLine = gradle.lines().first { it.contains("versionCode") }
        assertTrue(versionCodeLine.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.2.0"))
    }

    // ------------------------------------------------------------ helpers

    private fun mainSource(fileName: String): String {
        val root = listOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory }
        assertTrue("src/main/java not found (cwd=" + File(".").absolutePath + ")", root != null)
        val file = root!!.walkTopDown()
            .firstOrNull { it.isFile && it.name == fileName }
        assertTrue(fileName + " not found under " + root.path, file != null)
        return file!!.readText(Charsets.UTF_8)
    }

    private fun projectFile(vararg paths: String): String {
        val file = paths.map { File(it) }.firstOrNull { it.isFile }
        assertTrue("none of " + paths.toList() + " found (cwd=" + File(".").absolutePath + ")", file != null)
        return file!!.readText(Charsets.UTF_8)
    }
}
