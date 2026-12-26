package com.galmerom.botbekalut

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_BASELINE_OFFSET_DP
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_DIAMETER_DP
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_SPACING_DP
import com.galmerom.botbekalut.ui.GlossaryLineSpan
import com.galmerom.botbekalut.ui.glossaryDots
import com.galmerom.botbekalut.ui.glossaryLinkAnnotation
import com.galmerom.botbekalut.ui.glossarySpanStyle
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
 * 1.0.19 glossary dot size (task 090): the shipped dots were half the
 * approved mockup size because the mockup radius (r="1.15") was used as
 * the diameter. Now each dot has radius 1.15dp (diameter 2.3dp), centers
 * 6.5dp apart and 2.8dp below the baseline, still light green `#7EC89A`
 * under deep green `#1B7A43` term text, with no waves. Regular links and
 * the tap-to-open-definition behavior are unchanged.
 */
class BotBekalutV1019GlossaryDotSizeTest {

    // ---- Shipped geometry ----

    @Test
    fun shippedGeometryMatchesMockupRadius() {
        // 1.0.21: diameter 4.6dp, i.e. radius 2.3dp (doubled again).
        assertEquals(4.6f, GLOSSARY_DOT_DIAMETER_DP, 0.001f)
        assertEquals(2.3f, GLOSSARY_DOT_DIAMETER_DP / 2f, 0.001f)
        // Twice the 1.0.19 diameter, not the radius-as-diameter mistake.
        assertEquals(2f * 2.3f, GLOSSARY_DOT_DIAMETER_DP, 0.001f)
        assertEquals(10.5f, GLOSSARY_DOT_SPACING_DP, 0.001f)
        assertEquals(3.6f, GLOSSARY_DOT_BASELINE_OFFSET_DP, 0.001f)
        // Dots clearly separated: about 5.9dp of clear space between them.
        assertTrue(GLOSSARY_DOT_SPACING_DP > GLOSSARY_DOT_DIAMETER_DP)
        assertEquals(
            5.9f,
            GLOSSARY_DOT_SPACING_DP - GLOSSARY_DOT_DIAMETER_DP,
            0.001f,
        )
    }

    // ---- Placement with the new size (pure logic) ----

    @Test
    fun dotsAtNewSizeAreRoundEvenlySpacedAndStayInSpan() {
        // Density 2: spacing 10.5dp = 21px, radius 2.3dp = 4.6px.
        val spacingPx = GLOSSARY_DOT_SPACING_DP * 2f
        val radiusPx = GLOSSARY_DOT_DIAMETER_DP / 2f * 2f
        val dots = glossaryDots(
            spans = listOf(GlossaryLineSpan(left = 10f, right = 80f, centerY = 100f)),
            spacingPx = spacingPx,
            radiusPx = radiusPx,
        )
        assertEquals(3, dots.size)
        dots.forEachIndexed { index, dot ->
            // One horizontal line, no up/down alternation.
            assertEquals(100f, dot.centerY, 0.001f)
            assertEquals(4.6f, dot.radius, 0.001f)
            // The whole dot stays inside the span.
            assertTrue(dot.centerX - dot.radius >= 10f)
            assertTrue(dot.centerX + dot.radius <= 80f)
            if (index > 0) {
                assertEquals(spacingPx, dot.centerX - dots[index - 1].centerX, 0.001f)
                // Clear gap between neighboring dots.
                assertTrue(
                    dot.centerX - dots[index - 1].centerX - 2f * dot.radius > 0f,
                )
            }
        }
        assertEquals(14.6f, dots.first().centerX, 0.001f)
        assertEquals(56.6f, dots.last().centerX, 0.001f)
    }

    @Test
    fun termSplitOverTwoLinesGivesTwoDottedSegmentsAtNewSize() {
        val dots = glossaryDots(
            spans = listOf(
                GlossaryLineSpan(left = 200f, right = 260f, centerY = 40f),
                GlossaryLineSpan(left = 20f, right = 90f, centerY = 64f),
            ),
            spacingPx = GLOSSARY_DOT_SPACING_DP * 2f,
            radiusPx = GLOSSARY_DOT_DIAMETER_DP / 2f * 2f,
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
    fun emptyOrZeroWidthSpanGivesNoDotsAtNewSize() {
        val spacingPx = GLOSSARY_DOT_SPACING_DP * 2f
        val radiusPx = GLOSSARY_DOT_DIAMETER_DP / 2f * 2f
        assertTrue(
            glossaryDots(
                spans = listOf(GlossaryLineSpan(left = 30f, right = 30f, centerY = 10f)),
                spacingPx = spacingPx,
                radiusPx = radiusPx,
            ).isEmpty(),
        )
        assertTrue(glossaryDots(emptyList(), spacingPx, radiusPx).isEmpty())
        assertTrue(
            glossaryDots(
                spans = listOf(GlossaryLineSpan(left = 0f, right = 50f, centerY = 10f)),
                spacingPx = 0f,
                radiusPx = radiusPx,
            ).isEmpty(),
        )
        assertTrue(
            glossaryDots(
                spans = listOf(GlossaryLineSpan(left = 0f, right = 50f, centerY = 10f)),
                spacingPx = spacingPx,
                radiusPx = 0f,
            ).isEmpty(),
        )
    }

    // ---- Colors, tap, regular links unchanged ----

    @Test
    fun colorsTapAndStyleUnchanged() {
        assertEquals(Color(0xFF1B7A43), GlossaryGreen)
        assertEquals(Color(0xFF7EC89A), GlossaryUnderlineGreen)
        val style = glossarySpanStyle()
        assertEquals(Color(0xFF1B7A43), style.color)
        assertEquals(TextDecoration.None, style.textDecoration)

        var tapped = false
        val annotation = glossaryLinkAnnotation { tapped = true }
        assertEquals("glossary", annotation.tag)
        assertEquals(Color(0xFF1B7A43), annotation.styles?.style?.color)
        assertEquals(TextDecoration.None, annotation.styles?.style?.textDecoration)
        annotation.linkInteractionListener?.onClick(annotation)
        assertTrue(tapped)
    }

    // ---- Source checks ----

    @Test
    fun helperDrawsCirclesAtHalfDiameterAndBothViewsUseIt() {
        val helper = mainSource("com/galmerom/botbekalut/ui/GlossaryUnderline.kt")
        assertTrue(helper.contains("const val GLOSSARY_DOT_DIAMETER_DP = 4.6f"))
        assertTrue(helper.contains("const val GLOSSARY_DOT_SPACING_DP = 10.5f"))
        assertTrue(helper.contains("const val GLOSSARY_DOT_BASELINE_OFFSET_DP = 3.6f"))
        assertTrue(helper.contains("drawCircle"))
        assertTrue(helper.contains("uiConfigColor(config.glossaryDotColorHex, GlossaryUnderlineGreen)"))
        // The radius handed to the drawing is half the configured diameter.
        assertTrue(helper.contains("radiusPx = config.glossaryDotDiameterDp.dp.toPx() / 2f"))
        assertTrue(helper.contains("spacingPx = config.glossaryDotSpacingDp.dp.toPx()"))
        assertTrue(
            helper.contains("baselineOffsetPx = config.glossaryDotOffsetDp.dp.toPx()"),
        )
        // Default style draws dots; wavy exists only as a remote option.
        assertTrue(helper.contains("else -> {"))
        assertTrue(helper.contains("drawCircle"))

        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        val tableView = mainSource("com/galmerom/botbekalut/ui/TableView.kt")
        listOf(messageView, tableView).forEach { source ->
            assertTrue(source.contains("glossaryDottedUnderline(annotated, textLayout)"))
            // Exactly one straight underline remains: the regular link.
            assertEquals(1, source.split("TextDecoration.Underline").size - 1)
            assertTrue(source.contains("color = linkColor"))
        }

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
