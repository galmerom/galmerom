package com.galmerom.botbekalut

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.galmerom.botbekalut.ui.glossaryLinkAnnotation
import com.galmerom.botbekalut.ui.glossarySpanStyle
import com.galmerom.botbekalut.ui.glossaryTermRanges
import com.galmerom.botbekalut.ui.pushGlossaryTermAnnotation
import com.galmerom.botbekalut.ui.theme.GlossaryGreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/**
 * Glossary style from 1.0.18 (task 087), kept true in 1.0.18 (task 089):
 * deep green `#1B7A43` term text with no straight underline, in messages
 * and in table cells; the underline itself is now light green round dots
 * (see BotBekalutV1018GlossaryDottedTest). Regular links keep the theme
 * color and the straight underline; tapping a term still opens the
 * definition popup.
 */
class BotBekalutV1017GlossaryStyleTest {

    // ---- Glossary ranges in the annotated string ----

    @Test
    fun glossaryRangesMarkExactlyTheTerms() {
        val annotated = buildAnnotatedString {
            append("המונח ")
            val first = pushGlossaryTermAnnotation()
            append("TTS")
            pop(first)
            append(" והמונח ")
            val second = pushGlossaryTermAnnotation()
            append("in-context learning")
            pop(second)
            append(" בתוך טקסט עברי")
        }
        val ranges = annotated.glossaryTermRanges()
        assertEquals(2, ranges.size)
        assertEquals("TTS", annotated.text.substring(ranges[0]))
        assertEquals("in-context learning", annotated.text.substring(ranges[1]))
    }

    @Test
    fun noGlossaryTermsMarkNothing() {
        val annotated = buildAnnotatedString { append("טקסט רגיל בלי מונחים") }
        assertTrue(annotated.glossaryTermRanges().isEmpty())
    }

    // ---- Style: green, no straight underline; links unchanged ----

    @Test
    fun glossaryStyleIsDeepGreenWithoutUnderline() {
        assertEquals(Color(0xFF1B7A43), GlossaryGreen)
        val style = glossarySpanStyle()
        assertEquals(Color(0xFF1B7A43), style.color)
        assertEquals(TextDecoration.None, style.textDecoration)

        // The clickable annotation keeps its tag and tap behavior.
        var tapped = false
        val annotation = glossaryLinkAnnotation { tapped = true }
        assertEquals("glossary", annotation.tag)
        assertEquals(Color(0xFF1B7A43), annotation.styles?.style?.color)
        assertEquals(TextDecoration.None, annotation.styles?.style?.textDecoration)
        annotation.linkInteractionListener?.onClick(annotation)
        assertTrue(tapped)
    }

    @Test
    fun bothViewsUseSharedHelperAndLinksKeepStraightUnderline() {
        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        val tableView = mainSource("com/galmerom/botbekalut/ui/TableView.kt")
        listOf(messageView, tableView).forEach { source ->
            // Glossary terms go through the shared helper, ranges marked.
            assertTrue(source.contains("glossaryLinkAnnotation"))
            assertTrue(source.contains("pushGlossaryTermAnnotation()"))
            // The dotted underline is drawn from the text layout.
            assertTrue(source.contains("glossaryDottedUnderline(annotated, textLayout)"))
            assertTrue(source.contains("onTextLayout = { textLayout = it }"))
            // Exactly one straight underline remains: the regular link,
            // still in the theme primary color.
            assertEquals(1, source.split("TextDecoration.Underline").size - 1)
            assertTrue(source.contains("color = linkColor"))
        }

        val helper = mainSource("com/galmerom/botbekalut/ui/GlossaryUnderline.kt")
        assertTrue(helper.contains("drawBehind"))
        assertTrue(helper.contains("drawCircle"))
        assertTrue(helper.contains("GlossaryUnderlineGreen"))
        // Default style is dots; the wave is only a remote-config option.
        assertTrue(helper.contains("\"wavy\" ->"))
        assertTrue(helper.contains("getBoundingBox"))
        assertTrue(helper.contains("getLineBaseline"))
        assertTrue(helper.contains("GlossaryGreen"))

        val color = mainSource("com/galmerom/botbekalut/ui/theme/Color.kt")
        assertTrue(color.contains("val GlossaryGreen = Color(0xFF1B7A43)"))
        assertTrue(color.contains("val GlossaryUnderlineGreen = Color(0xFF7EC89A)"))
    }

    @Test
    fun versionIs1018AndSigningStillReadsKeystoreProperties() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 22"))
        assertTrue(gradle.contains("versionName = \"1.0.21\""))
        assertTrue(gradle.contains("keystore.properties"))
    }

    private fun mainSource(relative: String): String {
        val candidates = listOf(
            Paths.get("src/main/java", relative),
            Paths.get("app/src/main/java", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }

    private fun repoFile(relative: String): String {
        val candidates = listOf(
            Paths.get(relative),
            Paths.get("..", relative),
            Paths.get("bot-bekalut", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }
}
