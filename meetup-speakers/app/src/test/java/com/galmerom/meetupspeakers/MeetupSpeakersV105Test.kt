package com.galmerom.meetupspeakers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Version 1.0.5 checks (task 096): the app font size is detached from the
 * Android system font scale, the meetup-count circle keeps 3 digits on one
 * line, the top-bar title wraps only between words, and the version moved
 * to 1.0.5 with signing untouched.
 */
class MeetupSpeakersV105Test {

    // ------------------------------------------------------------ font scale

    @Test
    fun effectiveFontScaleReturnsExactScalePerLevel() {
        assertEquals(1.0f, effectiveFontScale(FontSizeLevel.NORMAL), 0.0f)
        assertEquals(1.15f, effectiveFontScale(FontSizeLevel.LARGE), 0.0f)
        assertEquals(1.32f, effectiveFontScale(FontSizeLevel.VERY_LARGE), 0.0f)
        assertEquals(1.52f, effectiveFontScale(FontSizeLevel.HUGE), 0.0f)
        // The helper takes only the in-app level, so no system font scale
        // can influence it: same level, same scale, on every phone.
        for (level in FontSizeLevel.entries) {
            assertEquals(level.scale, effectiveFontScale(level), 0.0f)
        }
    }

    @Test
    fun fontSizeLevelsAndDefaultUnchanged() {
        assertEquals(4, FontSizeLevel.entries.size)
        assertEquals(FontSizeLevel.LARGE, FontSizeLevel.DEFAULT)
        assertEquals("בינוני", FontSizeLevel.NORMAL.hebrew)
        assertEquals("גדול", FontSizeLevel.LARGE.hebrew)
        assertEquals("גדול מאוד", FontSizeLevel.VERY_LARGE.hebrew)
        assertEquals("ענק", FontSizeLevel.HUGE.hebrew)
    }

    @Test
    fun appThemeIgnoresSystemFontScaleSource() {
        val source = mainSource("AppTheme.kt")
        assertTrue(source.contains("fontScale = effectiveFontScale(fontSize)"))
        assertTrue(source.contains("density = baseDensity.density"))
        assertFalse(source.contains("baseDensity.fontScale"))
        assertEquals(1, source.split("fun effectiveFontScale").size - 1)
    }

    @Test
    fun noMainSourceReadsSystemFontScale() {
        val root = listOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory }
        assertTrue("src/main/java not found", root != null)
        val offenders = root!!.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .filter { it.readText().contains(".fontScale") && !it.readText().contains("fontScale = effectiveFontScale(fontSize)") }
            .map { it.name }
            .toList()
        assertTrue("system fontScale read in: " + offenders, offenders.isEmpty())
    }

    // ------------------------------------------------------------ count circle

    @Test
    fun meetupCountFontSizeShrinksFrom100() {
        assertEquals(18f, meetupCountFontSizeSp(0), 0.0f)
        assertEquals(18f, meetupCountFontSizeSp(9), 0.0f)
        assertEquals(18f, meetupCountFontSizeSp(99), 0.0f)
        assertEquals(14f, meetupCountFontSizeSp(100), 0.0f)
        assertEquals(14f, meetupCountFontSizeSp(165), 0.0f)
        assertTrue(meetupCountFontSizeSp(165) < meetupCountFontSizeSp(99))
    }

    @Test
    fun meetupCountCircleSingleLineSource() {
        val source = mainSource("UiCommon.kt")
        val circle = source.substringAfter("fun MeetupCountCircle")
            .substringBefore("fun SpeakerPhoto")
        assertTrue(circle.contains("maxLines = 1"))
        assertTrue(circle.contains("softWrap = false"))
        assertTrue(circle.contains("meetupCountFontSizeSp(count).sp"))
        assertEquals(1, source.split("fun meetupCountFontSizeSp").size - 1)
    }

    // ------------------------------------------------------------ top bar

    @Test
    fun topBarTitleFontSizeShrinksOnlyWhenWordTooWide() {
        // Word fits: base size unchanged.
        assertEquals(22f, topBarTitleFontSizeSp(22f, 100, 200), 0.0f)
        assertEquals(22f, topBarTitleFontSizeSp(22f, 200, 200), 0.0f)
        // Word twice the available width: half size.
        assertEquals(11f.coerceAtLeast(12f), topBarTitleFontSizeSp(22f, 400, 200), 0.0f)
        // Slightly too wide: proportional shrink, still above the floor.
        assertEquals(19.8f, topBarTitleFontSizeSp(22f, 200, 180), 0.001f)
        // Degenerate measurements keep the base size.
        assertEquals(22f, topBarTitleFontSizeSp(22f, 0, 200), 0.0f)
        assertEquals(22f, topBarTitleFontSizeSp(22f, 100, 0), 0.0f)
    }

    @Test
    fun appTopBarWrapsBetweenWordsSource() {
        val source = mainSource("UiCommon.kt")
        val topBar = source.substringAfter("fun AppTopBar")
            .substringBefore("fun topBarTitleFontSizeSp")
        assertTrue(topBar.contains("maxLines = 2"))
        assertTrue(topBar.contains("statusBarsPadding()"))
        assertTrue(topBar.contains("topBarTitleFontSizeSp("))
        assertEquals(1, source.split("fun topBarTitleFontSizeSp").size - 1)
        assertEquals(1, source.split("fun AppTopBar").size - 1)
        assertEquals(1, source.split("fun MeetupCountCircle").size - 1)
    }

    // ------------------------------------------------------------ version/signing

    @Test
    fun versionAndSigningSource() {
        val gradle = projectFile("app/build.gradle.kts", "build.gradle.kts")
        assertTrue(gradle.contains("versionName = \"1.0.5\""))
        assertFalse(gradle.contains("versionName = \"1.0.4\""))
        val versionCodeLine = gradle.lines().first { it.contains("versionCode") }
        assertTrue(versionCodeLine.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("signingConfigs"))
        val readme = projectFile("README.md", "../README.md")
        assertTrue(readme.contains("1.0.5"))
        assertTrue(readme.contains("Android system font scale is ignored"))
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
