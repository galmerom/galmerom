package com.galmerom.botbekalut

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_BASELINE_OFFSET_DP
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_DIAMETER_DP
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_SPACING_DP
import com.galmerom.botbekalut.ui.GlossaryLineSpan
import com.galmerom.botbekalut.ui.glossaryDots
import com.galmerom.botbekalut.ui.glossaryLinkAnnotation
import com.galmerom.botbekalut.ui.glossarySpanStyle
import com.galmerom.botbekalut.ui.glossaryTermRanges
import com.galmerom.botbekalut.ui.pushGlossaryTermAnnotation
import com.galmerom.botbekalut.ui.theme.GlossaryGreen
import com.galmerom.botbekalut.ui.theme.GlossaryUnderlineGreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/**
 * 1.0.18 glossary underline (task 089): term text stays deep green
 * `#1B7A43`, and the underline is a row of small round light green
 * `#7EC89A` dots with no waves, in messages and in table cells. Regular
 * links keep the theme color and the straight underline; tapping a term
 * still opens the definition popup.
 */
class BotBekalutV1018GlossaryDottedTest {

    // ---- Dot placement (pure logic) ----

    @Test
    fun dotsAreRoundEvenlySpacedAndStayInSpan() {
        // 70px span, 11px center spacing (5.5dp at density 2), radius 1.15px.
        val dots = glossaryDots(
            spans = listOf(GlossaryLineSpan(left = 10f, right = 80f, centerY = 100f)),
            spacingPx = 11f,
            radiusPx = 1.15f,
        )
        assertEquals(7, dots.size)
        dots.forEachIndexed { index, dot ->
            // One horizontal line, no up/down alternation.
            assertEquals(100f, dot.centerY, 0.001f)
            assertEquals(1.15f, dot.radius, 0.001f)
            // The whole dot stays inside the span.
            assertTrue(dot.centerX - dot.radius >= 10f)
            assertTrue(dot.centerX + dot.radius <= 80f)
            if (index > 0) {
                assertEquals(11f, dot.centerX - dots[index - 1].centerX, 0.001f)
            }
        }
        assertEquals(11.15f, dots.first().centerX, 0.001f)
        assertEquals(77.15f, dots.last().centerX, 0.001f)
    }

    @Test
    fun shippedDotGeometryMatchesMockup() {
        // 1.0.21 (task 092): dots doubled again, diameter 4.6dp (radius
        // 2.3dp); centers 10.5dp apart, centers 3.6dp below the baseline.
        assertEquals(4.6f, GLOSSARY_DOT_DIAMETER_DP, 0.001f)
        assertEquals(2.3f, GLOSSARY_DOT_DIAMETER_DP / 2f, 0.001f)
        assertEquals(10.5f, GLOSSARY_DOT_SPACING_DP, 0.001f)
        assertEquals(3.6f, GLOSSARY_DOT_BASELINE_OFFSET_DP, 0.001f)
        // Clearly separated dots: about 5.9dp of clear space between them.
        assertTrue(GLOSSARY_DOT_SPACING_DP > GLOSSARY_DOT_DIAMETER_DP)
        assertEquals(
            5.9f,
            GLOSSARY_DOT_SPACING_DP - GLOSSARY_DOT_DIAMETER_DP,
            0.001f,
        )
    }

    @Test
    fun termSplitOverTwoLinesGivesTwoDottedSegments() {
        val dots = glossaryDots(
            spans = listOf(
                GlossaryLineSpan(left = 200f, right = 260f, centerY = 40f),
                GlossaryLineSpan(left = 20f, right = 90f, centerY = 64f),
            ),
            spacingPx = 11f,
            radiusPx = 1.15f,
        )
        val firstLine = dots.filter { it.centerY == 40f }
        val secondLine = dots.filter { it.centerY == 64f }
        assertTrue(firstLine.isNotEmpty())
        assertTrue(secondLine.isNotEmpty())
        assertEquals(dots.size, firstLine.size + secondLine.size)
        firstLine.forEach { assertTrue(it.centerX in 200f..260f) }
        secondLine.forEach { assertTrue(it.centerX in 20f..90f) }
    }

    @Test
    fun emptyOrZeroWidthSpanGivesNoDots() {
        assertTrue(
            glossaryDots(
                spans = listOf(GlossaryLineSpan(left = 30f, right = 30f, centerY = 10f)),
                spacingPx = 11f,
                radiusPx = 1.15f,
            ).isEmpty(),
        )
        assertTrue(glossaryDots(emptyList(), 11f, 1.15f).isEmpty())
        assertTrue(
            glossaryDots(
                spans = listOf(GlossaryLineSpan(left = 0f, right = 50f, centerY = 10f)),
                spacingPx = 0f,
                radiusPx = 1.15f,
            ).isEmpty(),
        )
        assertTrue(
            glossaryDots(
                spans = listOf(GlossaryLineSpan(left = 0f, right = 50f, centerY = 10f)),
                spacingPx = 11f,
                radiusPx = 0f,
            ).isEmpty(),
        )
    }

    @Test
    fun narrowSpanGetsOneCenteredDot() {
        val dots = glossaryDots(
            spans = listOf(GlossaryLineSpan(left = 10f, right = 11f, centerY = 20f)),
            spacingPx = 11f,
            radiusPx = 1.15f,
        )
        assertEquals(1, dots.size)
        assertEquals(10.5f, dots.single().centerX, 0.001f)
        assertEquals(20f, dots.single().centerY, 0.001f)
    }

    // ---- Colors and style ----

    @Test
    fun termTextStaysDeepGreenAndUnderlineIsLightGreen() {
        assertEquals(Color(0xFF1B7A43), GlossaryGreen)
        assertEquals(Color(0xFF7EC89A), GlossaryUnderlineGreen)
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
    fun severalTermsEachMarkTheirOwnRange() {
        val annotated = buildAnnotatedString {
            append("אחד ")
            val first = pushGlossaryTermAnnotation()
            append("TTS")
            pop(first)
            append(" שני ")
            val second = pushGlossaryTermAnnotation()
            append("LLM")
            pop(second)
            append(" שלישי ")
            val third = pushGlossaryTermAnnotation()
            append("RAG")
            pop(third)
        }
        val ranges = annotated.glossaryTermRanges()
        assertEquals(3, ranges.size)
        assertEquals("TTS", annotated.text.substring(ranges[0]))
        assertEquals("LLM", annotated.text.substring(ranges[1]))
        assertEquals("RAG", annotated.text.substring(ranges[2]))
    }

    // ---- Source checks: both views, dots drawn, no wave left ----

    @Test
    fun bothViewsUseSharedDottedHelperAndLinksKeepStraightUnderline() {
        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        val tableView = mainSource("com/galmerom/botbekalut/ui/TableView.kt")
        listOf(messageView, tableView).forEach { source ->
            assertTrue(source.contains("glossaryLinkAnnotation"))
            assertTrue(source.contains("pushGlossaryTermAnnotation()"))
            assertTrue(source.contains("glossaryDottedUnderline(annotated, textLayout)"))
            assertTrue(source.contains("onTextLayout = { textLayout = it }"))
            assertFalse(source.contains("glossaryWavyUnderline"))
            // Exactly one straight underline remains: the regular link,
            // still in the theme primary color.
            assertEquals(1, source.split("TextDecoration.Underline").size - 1)
            assertTrue(source.contains("color = linkColor"))
        }

        val helper = mainSource("com/galmerom/botbekalut/ui/GlossaryUnderline.kt")
        assertTrue(helper.contains("drawBehind"))
        assertTrue(helper.contains("drawCircle"))
        assertTrue(helper.contains("uiConfigColor(config.glossaryDotColorHex, GlossaryUnderlineGreen)"))
        assertTrue(helper.contains("GLOSSARY_DOT_DIAMETER_DP"))
        assertTrue(helper.contains("GLOSSARY_DOT_SPACING_DP"))
        assertTrue(helper.contains("GLOSSARY_DOT_BASELINE_OFFSET_DP"))
        assertTrue(helper.contains("getBoundingBox"))
        assertTrue(helper.contains("getLineBaseline"))
        // Default style is dots; the wave is only a remote-config option.
        assertTrue(helper.contains("drawCircle"))
        assertTrue(helper.contains("\"wavy\" ->"))
        assertFalse(helper.contains("WAVY"))

        val color = mainSource("com/galmerom/botbekalut/ui/theme/Color.kt")
        assertTrue(color.contains("val GlossaryGreen = Color(0xFF1B7A43)"))
        assertTrue(color.contains("val GlossaryUnderlineGreen = Color(0xFF7EC89A)"))
    }

    @Test
    fun versionIs1021AndSigningStillReadsKeystoreProperties() {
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
