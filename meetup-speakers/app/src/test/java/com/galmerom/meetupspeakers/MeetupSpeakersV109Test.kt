package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Version 1.0.9 checks: redesigned «ניהול רשימות» and «ניהול קטגוריות»
 * dialogs (cards, action pills, circular close button, sticky add button),
 * the «איפוס רלוונטיות» button removed, and the installed version shown at
 * the bottom of the side menu.
 */
class MeetupSpeakersV109Test {

    // ------------------------------------------------------------ management dialogs

    @Test
    fun managementDialogsRedesignedSource() {
        val dialogs = mainSource("CategoriesListsUi.kt")
        assertTrue(dialogs.contains("קטגוריות מובנות"))
        assertTrue(dialogs.contains("קטגוריות שהוספת"))
        assertTrue(dialogs.contains("RoundedCornerShape(16.dp)"))
        assertTrue(dialogs.contains("RoundedCornerShape(24.dp)"))
        // Circular close button replaces the bottom «סגירה» text button.
        assertTrue(dialogs.contains("IconButton("))
        assertTrue(dialogs.contains("contentDescription = \"סגירה\""))
        assertTrue(dialogs.contains("CircleShape"))
        assertFalse(dialogs.contains("dismissText = \"סגירה\""))
        // Sticky full-width primary footer buttons.
        assertTrue(dialogs.contains("footerText = \"+ רשימה חדשה\""))
        assertTrue(dialogs.contains("footerText = \"+ הוסף קטגוריה\""))
        assertTrue(dialogs.contains("ButtonDefaults.buttonColors("))
        // Vector icons, never emoji.
        assertTrue(dialogs.contains("R.drawable.ic_close"))
        assertTrue(dialogs.contains("R.drawable.ic_visibility"))
        assertTrue(dialogs.contains("R.drawable.ic_visibility_off"))
        assertTrue(dialogs.contains("R.drawable.ic_edit"))
        assertTrue(dialogs.contains("R.drawable.ic_delete"))
        // Delete pill: red on the soft red tint from the mockup.
        assertTrue(dialogs.contains("Color(0xFFFDECEC)"))
    }

    @Test
    fun managementBehaviorKeptSource() {
        val dialogs = mainSource("CategoriesListsUi.kt")
        assertTrue(dialogs.contains("הסתר"))
        assertTrue(dialogs.contains("החזר"))
        assertTrue(dialogs.contains("מוסתרת"))
        assertTrue(dialogs.contains("שינוי שם"))
        assertTrue(dialogs.contains("מחיקה"))
        assertTrue(dialogs.contains("אין רשימות מותאמות."))
        assertTrue(dialogs.contains("למחוק את הרשימה? המרצים עצמם לא יימחקו."))
        assertTrue(dialogs.contains("למחוק את הקטגוריה? המרצים עצמם לא יימחקו."))
        // Every callback from 1.0.8 stays.
        for (callback in listOf(
            "onHide", "onRestore", "onRename", "onDelete", "onAdd",
            "onHideBuiltIn", "onRestoreBuiltIn", "onRenameCustom",
            "onDeleteCustom", "onAddCustom", "onDismiss",
        )) {
            assertTrue(callback, dialogs.contains(callback))
        }
        // The assignment dialog is untouched.
        assertTrue(dialogs.contains("שיוך לרשימות"))
        assertTrue(dialogs.contains("ScrollableCheckboxColumn"))
    }

    // ------------------------------------------------------------ reset relevance removed

    @Test
    fun resetRelevanceButtonRemovedSource() {
        val list = mainSource("SpeakerListScreen.kt")
        val communities = mainSource("CommunitiesScreen.kt")
        val shell = mainSource("AppShell.kt")
        assertFalse(list.contains("איפוס רלוונטיות"))
        assertFalse(communities.contains("איפוס רלוונטיות"))
        assertFalse(shell.contains("איפוס רלוונטיות"))
        assertFalse(list.contains("showResetDialog"))
        assertFalse(list.contains("onResetRelevance"))
        assertFalse(shell.contains("onResetRelevance"))
        // The compact filters «איפוס» in the results row stays.
        assertTrue(list.contains("Text(\"איפוס\", maxLines = 1"))
        assertTrue(list.contains("hasActiveFiltersOrSearch(filters, keywordState)"))
        // Data-layer reset stays.
        assertTrue(mainSource("Domain.kt").contains("fun resetRelevance("))
        assertTrue(mainSource("AppState.kt").contains("fun resetAllRelevance("))
    }

    @Test
    fun resetRelevanceStillClearsRelevance() {
        val speakers = listOf(
            speaker(id = "a", relevance = Relevance.INTERESTING),
            speaker(id = "b", relevance = Relevance.IRRELEVANT),
            speaker(id = "c", relevance = Relevance.NONE),
        )
        val reset = resetRelevance(speakers)
        assertEquals(
            listOf(Relevance.NONE, Relevance.NONE, Relevance.NONE),
            reset.map { it.relevance },
        )
        assertEquals(speakers.map { it.id }, reset.map { it.id })
    }

    // ------------------------------------------------------------ version in side menu

    @Test
    fun versionInSideMenuSource() {
        val shell = mainSource("AppShell.kt")
        val versionInfo = mainSource("AppVersionInfo.kt")
        assertTrue(shell.contains("AppVersionFooter()"))
        // Pinned below the scrollable menu, inside the drawer insets.
        assertTrue(shell.contains("Column(modifier = Modifier.fillMaxHeight())"))
        assertTrue(shell.contains("modifier = Modifier.weight(1f)"))
        assertTrue(shell.contains("statusBarsPadding()"))
        assertTrue(shell.contains("navigationBarsPadding()"))
        // «גרסה» + installed version name, subtle color, not hard-coded.
        assertTrue(versionInfo.contains("\"גרסה \" + BuildConfig.VERSION_NAME"))
        assertTrue(versionInfo.contains("onSurfaceVariant"))
        assertFalse(versionInfo.contains("1.0.9"))
    }

    // ------------------------------------------------------------ version/signing

    @Test
    fun versionAndSigningSource() {
        val gradle = projectFile("app/build.gradle.kts", "build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.1.0\""))
        assertFalse(gradle.contains("versionName = \"1.0.8\""))
        val versionCodeLine = gradle.lines().first { it.contains("versionCode") }
        assertTrue(versionCodeLine.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.1.0"))
        assertTrue(readme.contains("ניהול רשימות"))
        assertTrue(readme.contains("ניהול קטגוריות"))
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
