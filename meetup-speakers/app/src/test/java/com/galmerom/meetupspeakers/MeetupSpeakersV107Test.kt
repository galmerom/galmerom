package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Version 1.0.7 checks (task 098): compact search row and header as in the
 * approved mockup, plus the long-press comma tip. Search results, filters
 * and sorting stay exactly as in 1.0.6.
 */
class MeetupSpeakersV107Test {

    // ------------------------------------------------------------ search row

    @Test
    fun searchRowSource() {
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("Text(\"חפש\""))
        // × clear icon inside the field, only when there is text.
        assertTrue(list.contains("trailingIcon = if (keywordState.text.isNotEmpty())"))
        assertTrue(list.contains("Text(\"×\""))
        assertTrue(list.contains("listState.keywordState = keywordState.clear()"))
        // 1.0.8: the match-mode dropdown was removed from the row; the mode
        // is chosen in the long-press dialog (see MeetupSpeakersV108Test).
        assertFalse(list.contains("keywordState.mode.hebrew + \" ▾\""))
        assertTrue(list.contains("listState.keywordState.copy(mode = KeywordMode.ANY)"))
        assertTrue(list.contains("listState.keywordState.copy(mode = KeywordMode.ALL)"))
        assertFalse(list.contains("התאמה: לפחות אחת"))
    }

    @Test
    fun searchButtonAppliesImmediatelySource() {
        val list = mainSource("SpeakerListScreen.kt")
        val button = list.substringAfter("Text(\"חפש\"")
        // 1.2.0 (R106-2): the split button's main part is the handler;
        // it returns to regular search (or runs a pending smart search).
        val handler = list.substringAfter("SplitSearchButton(")
            .substringBefore("onSelectRegular")
        assertTrue(handler.contains("returnToRegularSearch()"))
        assertTrue(handler.contains("smartPending"))
        val applyNow = list.substringAfter("fun returnToRegularSearch()")
            .substringBefore("fun onSearchTextChanged")
        assertTrue(applyNow.contains("appliedKeywordState = listState.keywordState"))
        assertTrue(applyNow.contains("queryGeneration++"))
        assertTrue(handler.contains("keyboardController?.hide()"))
        assertTrue(handler.contains("focusManager.clearFocus()"))
        assertTrue(button.isNotEmpty())
    }

    @Test
    fun keywordModeAnyAllBehaviorUnchanged() {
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
        val any = searchSpeakers(
            speakers, listOf("cloud", "data"), KeywordMode.ANY, emptyList(),
        ).map { it.speaker.id }.toSet()
        assertEquals(setOf("cloud-only", "data-only", "both"), any)
        val all = searchSpeakers(
            speakers, listOf("cloud", "data"), KeywordMode.ALL, emptyList(),
        ).map { it.speaker.id }.toSet()
        assertEquals(setOf("both"), all)
    }

    // ------------------------------------------------------------ long-press tip

    @Test
    fun longPressCommaTipSource() {
        assertEquals(
            "ניתן להכניס מילים מרובות מופרדות בפסיק כדי לחפש מספר מונחים ביחד.",
            SEARCH_COMMA_TIP,
        )
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("const val SEARCH_COMMA_TIP"))
        assertTrue(list.contains("searchLongPressTip { showSearchTip = true }"))
        // Observation only in the Initial pass: no event is consumed, so
        // tap, typing, selection and paste keep working on the field.
        assertTrue(list.contains("PointerEventPass.Initial"))
        assertFalse(list.contains(".consume()"))
        assertTrue(list.contains("OpaqueAppDialog("))
        assertTrue(list.contains("dismissText = \"סגור\""))
    }

    @Test
    fun commaSeparationStillWorks() {
        assertEquals(listOf("ענן", "cloud"), parseKeywords("ענן, cloud"))
    }

    // ------------------------------------------------------------ declutter

    @Test
    fun declutteredHeaderSource() {
        val list = mainSource("SpeakerListScreen.kt")
        assertFalse(list.contains("התאמה:"))
        assertFalse(list.contains("נקה"))
        assertFalse(list.contains("מרצים שמתאימים לפחות לאחת ממילות המפתח"))
        assertFalse(list.contains("מרצים שמתאימים לכל מילות המפתח"))
        // Keyword chips stay, removable, «× <term>».
        assertTrue(list.contains("\"× \" + keyword"))
        assertTrue(list.contains("keywordState.remove(keyword)"))
        // The card keeps its own «התאמה:» label.
        assertTrue(mainSource("SpeakerCard.kt").contains("התאמה:"))
    }

    @Test
    fun resultsCountNeverTruncatedSource() {
        val list = mainSource("SpeakerListScreen.kt")
        val count = list.substringAfter("text = \"נמצאו \"")
            .substringBefore("Spacer(Modifier.weight(1f))")
        assertTrue(count.contains("fontWeight = FontWeight.Bold"))
        assertTrue(count.contains("softWrap = false"))
        assertFalse(count.contains("TextOverflow.Ellipsis"))
        assertFalse(count.contains("Modifier.weight"))
        // Compact «איפוס» resets filters and keywords, as before.
        assertTrue(list.contains("Text(\"איפוס\", maxLines = 1"))
        assertTrue(list.contains("hasActiveFiltersOrSearch(filters, keywordState)"))
        assertTrue(list.contains("listState.filters = SpeakerFilters()"))
        assertTrue(list.contains("listState.keywordState = KeywordState()"))
        // Compact sort pill, same options.
        assertTrue(list.contains("displayText = \"↕ \" + listState.sort.hebrew + \" ▾\""))
        assertTrue(list.contains("options = SpeakerSort.entries.map { it.hebrew }"))
    }

    @Test
    fun topBarSingleLineTitleSource() {
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("titleMaxLines = 1"))
        assertFalse(list.contains("Text(\"איפוס רלוונטיות\""))
        val uiCommon = mainSource("UiCommon.kt")
        // Default stays two lines for the other screens.
        assertTrue(uiCommon.contains("titleMaxLines: Int = 2"))
        assertTrue(uiCommon.contains("maxLines = 2"))
        assertTrue(uiCommon.contains("statusBarsPadding()"))
        assertEquals(1, uiCommon.split("fun AppTopBar").size - 1)
    }

    // ------------------------------------------------------------ fast search kept

    @Test
    fun fastSearchPreservedSource() {
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("delay(250)"))
        assertTrue(list.contains("Dispatchers.Default"))
        assertTrue(list.contains("buildSpeakerSearchIndex("))
        assertTrue(list.contains("value = keywordState.text"))
        assertEquals(1, list.split("fun SpeakerListScreen").size - 1)
        assertFalse(mainSource("Domain.kt").contains("Regex("))
    }

    // ------------------------------------------------------------ version/signing

    @Test
    fun versionAndSigningSource() {
        val gradle = projectFile("app/build.gradle.kts", "build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.2.0\""))
        assertFalse(gradle.contains("versionName = \"1.0.6\""))
        val versionCodeLine = gradle.lines().first { it.contains("versionCode") }
        assertTrue(versionCodeLine.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.2.0"))
        assertTrue(readme.contains("in-memory index"))
        assertTrue(readme.contains("250 ms"))
        assertTrue(readme.contains("חפש"))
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
