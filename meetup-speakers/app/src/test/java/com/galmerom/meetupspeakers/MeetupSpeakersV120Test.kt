package com.galmerom.meetupspeakers

import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Version 1.2.0 (task 106): R106-1 through R106-7. */
class MeetupSpeakersV120Test {

    @Test
    fun r106_1_addButtonIsInTopLeftHeader() {
        val shell = mainSource("AppShell.kt")
        assertFalse(shell.contains("floatingActionButton"))
        assertFalse(shell.contains("ExtendedFloatingActionButton"))
        assertFalse(allMainSources().contains("+ הוספה מקישור"))
        assertTrue(shell.contains("onAddFromLink = { overlay = Overlay.QuickAdd(\"\") }"))
        assertTrue(shell.contains("onOpenMenu = openMenu"))
        val list = mainSource("SpeakerListScreen.kt")
        val topBar = list.substringAfter("AppTopBar(").substringBefore("if (uiState.status")
        assertTrue(topBar.contains("action = {"))
        assertTrue(topBar.contains("\"+ הוספה\""))
        assertTrue(topBar.contains("onClick = onAddFromLink"))
        assertTrue(topBar.contains("maxLines = 1"))
        assertTrue(topBar.contains("softWrap = false"))
        assertTrue(list.contains("item { Spacer(Modifier.height(16.dp)) }"))
    }

    @Test
    fun r106_2_splitSearchButtonAndMenu() {
        val list = mainSource("SpeakerListScreen.kt")
        assertTrue(list.contains("SplitSearchButton("))
        assertTrue(list.contains("\"חפש\""))
        assertBefore(list, "\"חיפוש רגיל\"", "\"✨ חיפוש חכם\"")
        assertTrue(list.contains("\"התאמה ישירה ומילים נרדפות\""))
        assertTrue(list.contains("\"הרחבה דו־לשונית ותחומי קשר\""))
        assertFalse(list.contains("Text(\"חיפוש חכם\""))
        assertFalse(list.contains("חזרה לחיפוש רגיל"))
        assertBefore(list, "SplitSearchButton(", "\"נמצאו \"")
        assertTrue(list.contains("smartPending"))
        assertTrue(list.contains("requestSmartSearch(scrollToTop = true)"))
        assertTrue(list.contains("searchFocusRequester.requestFocus()"))
        assertTrue(list.contains("אפשרויות חיפוש"))
        // Pure decisions and chip label.
        assertEquals("✨ construction ×", smartSearchChipLabel("construction"))
        assertFalse(shouldStartSmartSearch(""))
        assertFalse(shouldStartSmartSearch("   "))
        assertTrue(shouldStartSmartSearch("construction"))
        // Clearing the chip clears query + smart state, not the filters.
        val chip = list.substringAfter("active smart search is one chip").substringBefore("מחפש…")
        assertTrue(chip.contains("keywordState.clear()"))
        assertTrue(chip.contains("disambiguationChoice = null"))
        assertTrue(chip.contains("returnToRegularSearch()"))
        assertFalse(chip.contains("listState.filters ="))
    }

    @Test
    fun r106_3_speakerCardTagsUseMutedPalette() {
        val theme = mainSource("AppTheme.kt")
        assertTrue(theme.contains("0xFFEEF2F7"))
        assertTrue(theme.contains("0xFF475569"))
        val card = mainSource("SpeakerCard.kt")
        val tags = card.substringAfter("fun SpeakerTags")
            .substringBefore("northBadges(speaker)")
        assertEquals(3, occurrences(tags, "SpeakerTagColors.background"))
        assertEquals(3, occurrences(tags, "SpeakerTagColors.content"))
        assertEquals(3, occurrences(tags, "highlightTerms = highlightTerms"))
        assertFalse(tags.contains("primaryContainer"))
        assertFalse(tags.contains("0xFFE0F2F1"))
        assertFalse(tags.contains("0xFF00695C"))
        assertFalse(tags.contains("0xFFFFF3E0"))
        assertFalse(tags.contains("0xFFE65100"))
        assertTrue(card.contains("חדש השבוע"))
        assertTrue(contrastRatio(0xEEF2F7, 0x475569) >= 4.5)
    }

    @Test
    fun r106_4_roleAndCompanyOnSeparateLines() {
        for (file in listOf("SpeakerCard.kt", "SpeakerDetailScreen.kt")) {
            val source = mainSource(file)
            assertFalse(file, source.contains("speaker.companyTitle"))
            assertTrue(source.contains("if (speaker.company.isNotBlank())"))
            assertTrue(source.contains("if (speaker.title.isNotBlank())"))
            assertBefore(source, "bidi(speaker.name)", "speaker.company.isNotBlank()")
            assertBefore(source, "speaker.company.isNotBlank()", "speaker.title.isNotBlank()")
            assertBefore(source, "speaker.title.isNotBlank()", "speaker.displayCity")
        }
    }

    @Test
    fun r106_5_activeBottomTabHasVisibleIndicator() {
        val theme = mainSource("AppTheme.kt")
        assertTrue(theme.contains("0xFFF2F6FC"))
        assertTrue(theme.contains("0xFFB8DAF8"))
        assertTrue(theme.contains("0xFF0D47A1"))
        assertTrue(theme.contains("0xFF45556C"))
        val shell = mainSource("AppShell.kt")
        assertTrue(shell.contains("containerColor = BottomNavColors.container"))
        assertTrue(shell.contains("NavigationBarItemDefaults.colors("))
        assertTrue(shell.contains("indicatorColor = BottomNavColors.indicator"))
        assertTrue(contrastRatio(0xB8DAF8, 0x0D47A1) >= 4.5)
        assertTrue(contrastRatio(0xF2F6FC, 0x45556C) >= 4.5)
    }

    @Test
    fun r106_6_detailHeaderIconsAndConfirmation() {
        val detail = detailFunction()
        assertFalse(detail.contains("חזרה ›"))
        assertTrue(detail.contains("contentDescription = \"חזרה\""))
        assertTrue(detail.contains("onClick = onBack"))
        assertTrue(detail.contains("Icons.Outlined.Delete"))
        assertTrue(detail.contains("contentDescription = \"מחיקה\""))
        assertTrue(detail.contains("showDeleteDialog = true"))
        val full = mainSource("SpeakerDetailScreen.kt")
        assertEquals(1, occurrences(full, "appState.softDelete"))
        assertBefore(full, "confirmText = \"מחיקה\"", "appState.softDelete")
    }

    @Test
    fun r106_6_ratingAndNotesDirectlyUnderHeader() {
        val detail = detailFunction()
        val order = listOf(
            "0xFFEEF4FC",
            "דירוג והערות",
            "label = \"ציון\"",
            "הערות של שרון",
            "הערות חופשיות",
            "שמירת הערות",
            "SpeakerTags(",
            "קטגוריות שהוספת",
            "speaker.headline",
            "תקציר",
        )
        for (i in 0 until order.lastIndex) {
            assertBefore(detail, order[i], order[i + 1])
        }
        assertEquals(1, occurrences(detail, "label = \"ציון\""))
        assertEquals(1, occurrences(detail, "הערות חופשיות"))
        assertEquals(1, occurrences(detail, "SectionCard(title = \"דירוג והערות\")"))
    }

    @Test
    fun r106_7_sharedListIncludesOnlyExistingRatings() {
        val rated = speaker(
            id = "1", name = "Dana Levi", title = "CTO", company = "Example",
            city = "חיפה", linkedinUrl = "https://www.linkedin.com/in/dana",
            sharonRating = 4,
        )
        val unrated = speaker(
            id = "2", name = "No Rating", title = "", company = "",
            city = "חיפה", linkedinUrl = "", sharonRating = null,
        )
        val text = listShareText("מיטאפ בצפון", listOf(rated, unrated))
        val blocks = text.split("\n\n")
        assertEquals("מיטאפ בצפון (2)", blocks[0])
        assertEquals(
            listOf(
                "1. Dana Levi", "Example · CTO", "חיפה",
                "ציון של שרון: 4★", "https://www.linkedin.com/in/dana",
            ),
            blocks[1].lines(),
        )
        assertFalse(blocks[2].contains("ציון"))
        assertFalse(blocks[2].contains("★"))
        assertEquals(listOf("2. No Rating", "חיפה"), blocks[2].lines())
        // Boundaries: 1 and 5 shown, 0 and 6 hidden.
        for ((rating, shown) in listOf(1 to true, 5 to true, 0 to false, 6 to false)) {
            val shared = listShareText(
                "רשימה",
                listOf(speaker(id = "r", name = "Rated", sharonRating = rating)),
            )
            assertEquals("rating $rating", shown, shared.contains("ציון של שרון: $rating★"))
        }
        // Rated with no other fields: exactly name + rating lines.
        val bare = listShareText(
            "רשימה",
            listOf(
                speaker(
                    id = "b", name = "Bare", title = "", company = "",
                    city = "", linkedinUrl = "", sharonRating = 3,
                ),
            ),
        )
        assertEquals(listOf("1. Bare", "ציון של שרון: 3★"), bare.split("\n\n")[1].lines())
    }

    @Test
    fun r106_version120() {
        val gradle = projectFile("build.gradle.kts", "app/build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.2.0\""))
        assertTrue(gradle.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.2.0"))
    }

    // ------------------------------------------------------------ helpers

    private fun detailFunction(): String =
        mainSource("SpeakerDetailScreen.kt")
            .substringAfter("fun SpeakerDetailScreen(")
            .substringBefore("private fun OutreachStatusRow")

    private fun contrastRatio(firstRgb: Int, secondRgb: Int): Double {
        fun luminance(rgb: Int): Double {
            fun channel(value: Int): Double {
                val srgb = value / 255.0
                return if (srgb <= 0.03928) srgb / 12.92
                else ((srgb + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * channel((rgb shr 16) and 0xFF) +
                0.7152 * channel((rgb shr 8) and 0xFF) +
                0.0722 * channel(rgb and 0xFF)
        }
        val first = luminance(firstRgb)
        val second = luminance(secondRgb)
        return (max(first, second) + 0.05) / (min(first, second) + 0.05)
    }

    private fun assertBefore(source: String, first: String, second: String) {
        val firstIndex = source.indexOf(first)
        val secondIndex = source.indexOf(second)
        assertTrue("missing: " + first, firstIndex >= 0)
        assertTrue("missing: " + second, secondIndex >= 0)
        assertTrue(first + " must come before " + second, firstIndex < secondIndex)
    }

    private fun occurrences(source: String, needle: String): Int =
        source.split(needle).size - 1

    private fun mainRoot(): File {
        val root = listOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory }
        assertTrue("src/main/java not found (cwd=" + File(".").absolutePath + ")", root != null)
        return root!!
    }

    private fun mainSource(fileName: String): String {
        val file = mainRoot().walkTopDown()
            .firstOrNull { it.isFile && it.name == fileName }
        assertTrue(fileName + " not found", file != null)
        return file!!.readText()
    }

    private fun allMainSources(): String =
        mainRoot().walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .joinToString("\n") { it.readText() }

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
