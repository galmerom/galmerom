package com.galmerom.botbekalut

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.galmerom.botbekalut.ui.GLOSSARY_WAVY_AMPLITUDE_DP
import com.galmerom.botbekalut.ui.GLOSSARY_WAVY_STROKE_DP
import com.galmerom.botbekalut.ui.GLOSSARY_WAVY_WAVELENGTH_DP
import com.galmerom.botbekalut.ui.GlossaryLineSpan
import com.galmerom.botbekalut.ui.glossaryLinkAnnotation
import com.galmerom.botbekalut.ui.glossarySpanStyle
import com.galmerom.botbekalut.ui.glossaryTermRanges
import com.galmerom.botbekalut.ui.pushGlossaryTermAnnotation
import com.galmerom.botbekalut.ui.theme.GlossaryGreen
import com.galmerom.botbekalut.ui.wavyUnderlineCurves
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/**
 * 1.0.17 glossary style (task 087): deep green `#1B7A43` with a smooth
 * rounded wavy underline instead of the link-style straight underline, in
 * messages and in table cells. Regular links keep the theme color and the
 * straight underline; tapping a term still opens the definition popup.
 */
class BotBekalutV1017GlossaryStyleTest {

    // ---- Wavy curve computation (pure logic) ----

    @Test
    fun wavyCurveIsSmoothAlternatingAndStaysInSpan() {
        val curves = wavyUnderlineCurves(
            spans = listOf(GlossaryLineSpan(left = 10f, right = 80f, centerY = 100f)),
            wavelengthPx = 14f,
            amplitudePx = 3.5f,
        )
        assertEquals(1, curves.size)
        val curve = curves.single()
        assertEquals(10f, curve.startX, 0.001f)
        assertEquals(100f, curve.startY, 0.001f)
        // 70px at a 7px half wave: ten quadratic half waves, no zigzag.
        assertEquals(10, curve.quads.size)
        curve.quads.forEachIndexed { index, quad ->
            // Every half wave ends back on the center line, inside the span.
            assertEquals(100f, quad.endY, 0.001f)
            assertTrue(quad.endX in 10f..80f)
            assertTrue(quad.controlX in 10f..80f)
            // Control points alternate below/above at twice the amplitude,
            // so the curve itself peaks at the amplitude.
            val expectedControlY = if (index % 2 == 0) 107f else 93f
            assertEquals(expectedControlY, quad.controlY, 0.001f)
            if (index > 0) {
                assertTrue(quad.endX > curve.quads[index - 1].endX)
            }
        }
        assertEquals(80f, curve.quads.last().endX, 0.001f)
    }

    @Test
    fun wavyCurveUsesSpecifiedWavelengthAndAmplitude() {
        // One full wavelength is two half waves: down, then up.
        val curve = wavyUnderlineCurves(
            spans = listOf(GlossaryLineSpan(left = 0f, right = 28f, centerY = 50f)),
            wavelengthPx = 28f,
            amplitudePx = 7f,
        ).single()
        assertEquals(2, curve.quads.size)
        assertEquals(14f, curve.quads[0].endX, 0.001f)
        assertEquals(64f, curve.quads[0].controlY, 0.001f)
        assertEquals(28f, curve.quads[1].endX, 0.001f)
        assertEquals(36f, curve.quads[1].controlY, 0.001f)

        // The shipped geometry stays inside the owner's mockup ranges.
        assertTrue(GLOSSARY_WAVY_STROKE_DP in 1.5f..1.6f)
        assertTrue(GLOSSARY_WAVY_AMPLITUDE_DP in 1.5f..2f)
        assertTrue(GLOSSARY_WAVY_WAVELENGTH_DP in 6f..8f)
    }

    @Test
    fun termSplitOverTwoLinesGivesTwoSegments() {
        val curves = wavyUnderlineCurves(
            spans = listOf(
                GlossaryLineSpan(left = 200f, right = 260f, centerY = 40f),
                GlossaryLineSpan(left = 20f, right = 90f, centerY = 64f),
            ),
            wavelengthPx = 14f,
            amplitudePx = 3.5f,
        )
        assertEquals(2, curves.size)
        assertEquals(200f, curves[0].startX, 0.001f)
        assertEquals(260f, curves[0].quads.last().endX, 0.001f)
        assertEquals(20f, curves[1].startX, 0.001f)
        assertEquals(90f, curves[1].quads.last().endX, 0.001f)
    }

    @Test
    fun emptyOrZeroWidthSpanGivesNothing() {
        assertTrue(
            wavyUnderlineCurves(
                spans = listOf(GlossaryLineSpan(left = 30f, right = 30f, centerY = 10f)),
                wavelengthPx = 14f,
                amplitudePx = 3.5f,
            ).isEmpty(),
        )
        assertTrue(wavyUnderlineCurves(emptyList(), 14f, 3.5f).isEmpty())
        assertTrue(
            wavyUnderlineCurves(
                spans = listOf(GlossaryLineSpan(left = 0f, right = 50f, centerY = 10f)),
                wavelengthPx = 0f,
                amplitudePx = 3.5f,
            ).isEmpty(),
        )
    }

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
            // The wavy underline is drawn from the text layout.
            assertTrue(source.contains("glossaryWavyUnderline(annotated, textLayout)"))
            assertTrue(source.contains("onTextLayout = { textLayout = it }"))
            // Exactly one straight underline remains: the regular link,
            // still in the theme primary color.
            assertEquals(1, source.split("TextDecoration.Underline").size - 1)
            assertTrue(source.contains("color = linkColor"))
        }

        val helper = mainSource("com/galmerom/botbekalut/ui/GlossaryUnderline.kt")
        assertTrue(helper.contains("drawBehind"))
        assertTrue(helper.contains("quadraticBezierTo"))
        assertTrue(helper.contains("StrokeCap.Round"))
        assertTrue(helper.contains("StrokeJoin.Round"))
        assertTrue(helper.contains("getBoundingBox"))
        assertTrue(helper.contains("getLineBaseline"))
        assertTrue(helper.contains("GlossaryGreen"))

        val color = mainSource("com/galmerom/botbekalut/ui/theme/Color.kt")
        assertTrue(color.contains("val GlossaryGreen = Color(0xFF1B7A43)"))
    }

    @Test
    fun versionIs1017AndSigningStillReadsKeystoreProperties() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 18"))
        assertTrue(gradle.contains("versionName = \"1.0.17\""))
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
