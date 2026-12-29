package com.galmerom.botbekalut.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.galmerom.botbekalut.domain.BIDI_LRI
import com.galmerom.botbekalut.domain.BIDI_PDI
import com.galmerom.botbekalut.ui.theme.GlossaryGreen
import com.galmerom.botbekalut.ui.theme.GlossaryUnderlineGreen
import kotlin.math.max
import kotlin.math.min

/**
 * Glossary terms (`[[term|definition]]`) in deep green with a light green
 * round dotted underline, so they no longer look like regular links and the
 * mark stays gentle in paragraphs with several terms (1.0.18, task 089;
 * dot size matched to the approved mockup in 1.0.19, task 090; dots doubled
 * again in 1.0.21, task 092, with sizing, colors and style controllable from
 * the Firestore document `config/ui` through [LocalUiConfig]).
 * Shared by MessageView and TableView:
 * the span style, the range marking in the annotated string, and the dotted
 * drawing all live here.
 */

/** String-annotation tag marking the character range of a glossary term. */
const val GLOSSARY_TERM_ANNOTATION_TAG = "glossary-term"

/**
 * Built-in dotted underline geometry, in dp (converted to px at draw time):
 * the 1.0.21 defaults, used until a remote `config/ui` value replaces them.
 * Each dot has radius 2.3dp, i.e. diameter 4.6dp (doubled from 1.0.19/1.0.20);
 * centers are 10.5dp apart, leaving about 5.9dp of clear space between
 * neighboring dots.
 */
const val GLOSSARY_DOT_DIAMETER_DP = 4.6f
const val GLOSSARY_DOT_SPACING_DP = 10.5f

/** Distance from the text baseline to the center of the dots, in dp. */
const val GLOSSARY_DOT_BASELINE_OFFSET_DP = 3.6f

/** Deep green, no straight underline: the dots below carry the mark. */
fun glossarySpanStyle(color: Color = GlossaryGreen): SpanStyle = SpanStyle(
    color = color,
    textDecoration = TextDecoration.None,
)

/**
 * The clickable annotation for a glossary term: same tag and tap behavior as
 * before (opens the definition popup), only the look changed.
 */
fun glossaryLinkAnnotation(
    color: Color = GlossaryGreen,
    onClick: () -> Unit,
): LinkAnnotation.Clickable =
    LinkAnnotation.Clickable(
        tag = "glossary",
        styles = TextLinkStyles(style = glossarySpanStyle(color)),
        linkInteractionListener = { onClick() },
    )

/**
 * Marks the glossary term appended after this call, so its character range
 * can be read back with [glossaryTermRanges] for the dotted underline. Pair
 * with `pop(index)` using the returned index.
 */
fun AnnotatedString.Builder.pushGlossaryTermAnnotation(): Int =
    pushStringAnnotation(GLOSSARY_TERM_ANNOTATION_TAG, "glossary")

/** Character ranges of the glossary terms marked in this string, in order. */
fun AnnotatedString.glossaryTermRanges(): List<IntRange> =
    getStringAnnotations(GLOSSARY_TERM_ANNOTATION_TAG, 0, length)
        .filter { it.end > it.start }
        .map { it.start until it.end }

/** One visual span of a term on one line: horizontal extent and dot center. */
data class GlossaryLineSpan(
    val left: Float,
    val right: Float,
    val centerY: Float,
)

/** One round dot of the dotted underline. */
data class GlossaryDot(
    val centerX: Float,
    val centerY: Float,
    val radius: Float,
)

/**
 * Places the round dots for each line span: one horizontal row per span,
 * centers [spacingPx] apart starting one radius in from the span start, so
 * every dot stays inside the span and clearly separated from its neighbors
 * (no wave, no up/down alternation). A span narrower than one dot still
 * gets a single centered dot. Empty or zero-width spans (and non-positive
 * geometry) produce no dots. A term split over two lines is two spans and
 * yields two dotted segments.
 */
fun glossaryDots(
    spans: List<GlossaryLineSpan>,
    spacingPx: Float,
    radiusPx: Float,
): List<GlossaryDot> {
    if (spacingPx <= 0f || radiusPx <= 0f) return emptyList()
    return spans.flatMap { span ->
        val left = min(span.left, span.right)
        val right = max(span.left, span.right)
        if (right - left <= 0f) return@flatMap emptyList()
        if (right - left < 2f * radiusPx) {
            return@flatMap listOf(
                GlossaryDot(centerX = (left + right) / 2f, centerY = span.centerY, radius = radiusPx),
            )
        }
        val dots = mutableListOf<GlossaryDot>()
        var centerX = left + radiusPx
        while (centerX <= right - radiusPx) {
            dots += GlossaryDot(centerX = centerX, centerY = span.centerY, radius = radiusPx)
            centerX += spacingPx
        }
        dots
    }
}

/**
 * Visual line spans of one glossary range in the laid-out text: one span per
 * line the term touches, covering the visual extent of the term on that line
 * (per-character bounding boxes, so RTL and mixed RTL/Latin terms come out
 * right, and zero-width bidi isolates are ignored).
 */
fun glossaryLineSpans(
    layout: TextLayoutResult,
    text: String,
    range: IntRange,
    baselineOffsetPx: Float,
): List<GlossaryLineSpan> {
    val start = range.first.coerceIn(0, text.length)
    val endExclusive = (range.last + 1).coerceIn(start, text.length)
    if (endExclusive <= start) return emptyList()
    val firstLine = layout.getLineForOffset(start)
    val lastLine = layout.getLineForOffset(endExclusive - 1)
    val spans = mutableListOf<GlossaryLineSpan>()
    for (line in firstLine..lastLine) {
        val lineStart = max(start, layout.getLineStart(line))
        val lineEnd = min(endExclusive, layout.getLineEnd(line, visibleEnd = true))
        var left = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        for (offset in lineStart until lineEnd) {
            val ch = text[offset]
            if (ch == '\n' || BIDI_LRI.startsWith(ch) || BIDI_PDI.startsWith(ch)) continue
            val box = layout.getBoundingBox(offset)
            if (box.width <= 0f) continue
            left = min(left, box.left)
            right = max(right, box.right)
        }
        if (right > left) {
            spans += GlossaryLineSpan(
                left = left,
                right = right,
                centerY = layout.getLineBaseline(line) + baselineOffsetPx,
            )
        }
    }
    return spans
}

/**
 * Draws the glossary underline under every glossary term marked in
 * [annotated], using the [layout] reported by `onTextLayout` and the remote
 * UI config from [LocalUiConfig]: diameter, spacing, baseline offset, dot
 * color and style (`"dots"` round dots by default, `"solid"` one straight
 * line, `"wavy"` a smooth wavy line). Text without glossary terms (or
 * before the first layout) is left untouched.
 */
@Composable
fun Modifier.glossaryDottedUnderline(
    annotated: AnnotatedString,
    layout: TextLayoutResult?,
): Modifier {
    val config = LocalUiConfig.current
    val ranges = annotated.glossaryTermRanges()
    if (ranges.isEmpty() || layout == null) return this
    val dotColor = uiConfigColor(config.glossaryDotColorHex, GlossaryUnderlineGreen)
    return drawBehind {
        val spans = ranges.flatMap { range ->
            glossaryLineSpans(
                layout = layout,
                text = annotated.text,
                range = range,
                baselineOffsetPx = config.glossaryDotOffsetDp.dp.toPx(),
            )
        }
        when (config.glossaryUnderlineStyle) {
            "solid" -> {
                val strokePx = max(1.dp.toPx(), config.glossaryDotDiameterDp.dp.toPx() / 3f)
                spans.forEach { span ->
                    drawLine(
                        color = dotColor,
                        start = Offset(min(span.left, span.right), span.centerY),
                        end = Offset(max(span.left, span.right), span.centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                }
            }
            "wavy" -> {
                val strokePx = 1.55.dp.toPx()
                val amplitudePx = 1.75.dp.toPx()
                val wavelengthPx = 7.dp.toPx()
                spans.forEach { span ->
                    val left = min(span.left, span.right)
                    val right = max(span.left, span.right)
                    if (right - left <= 0f) return@forEach
                    val path = Path().apply {
                        moveTo(left, span.centerY)
                        var x = left
                        var up = true
                        while (x < right) {
                            val nextX = min(x + wavelengthPx / 2f, right)
                            val controlY = span.centerY +
                                if (up) -amplitudePx else amplitudePx
                            quadraticBezierTo(
                                (x + nextX) / 2f,
                                controlY,
                                nextX,
                                span.centerY,
                            )
                            x = nextX
                            up = !up
                        }
                    }
                    drawPath(
                        path = path,
                        color = dotColor,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
            else -> {
                val dots = glossaryDots(
                    spans = spans,
                    spacingPx = config.glossaryDotSpacingDp.dp.toPx(),
                    radiusPx = config.glossaryDotDiameterDp.dp.toPx() / 2f,
                )
                dots.forEach { dot ->
                    drawCircle(
                        color = dotColor,
                        radius = dot.radius,
                        center = Offset(dot.centerX, dot.centerY),
                    )
                }
            }
        }
    }
}

/**
 * English-term marks (`{{term|Original English}}`, 1.1.1): the same dotted
 * underline drawing as glossary terms, in blue, clearly different from the
 * green glossary mark. The glossary parameters and the remote `config/ui`
 * glossary settings are untouched; English terms always use these fixed
 * colors and the built-in dot geometry.
 */
val EnglishTermBlue = Color(0xFF1E5BB8)
val EnglishTermUnderlineBlue = Color(0xFF7FA8DC)

/** String-annotation tag marking the character range of an English term. */
const val ENGLISH_TERM_ANNOTATION_TAG = "english-term"

/** Blue, no straight underline: the blue dots below carry the mark. */
fun englishTermSpanStyle(color: Color = EnglishTermBlue): SpanStyle = SpanStyle(
    color = color,
    textDecoration = TextDecoration.None,
)

/** The clickable annotation for an English term (opens the English popup). */
fun englishTermLinkAnnotation(
    color: Color = EnglishTermBlue,
    onClick: () -> Unit,
): LinkAnnotation.Clickable =
    LinkAnnotation.Clickable(
        tag = "english-term",
        styles = TextLinkStyles(style = englishTermSpanStyle(color)),
        linkInteractionListener = { onClick() },
    )

/**
 * Marks the English term appended after this call, so its character range
 * can be read back with [englishTermRanges] for the blue dotted underline.
 * Pair with `pop(index)` using the returned index.
 */
fun AnnotatedString.Builder.pushEnglishTermAnnotation(): Int =
    pushStringAnnotation(ENGLISH_TERM_ANNOTATION_TAG, "english-term")

/** Character ranges of the English terms marked in this string, in order. */
fun AnnotatedString.englishTermRanges(): List<IntRange> =
    getStringAnnotations(ENGLISH_TERM_ANNOTATION_TAG, 0, length)
        .filter { it.end > it.start }
        .map { it.start until it.end }

/**
 * Draws the blue dotted underline under every English term marked in
 * [annotated], reusing [glossaryLineSpans]/[glossaryDots] with the built-in
 * geometry. Text without English terms (or before the first layout) is
 * left untouched.
 */
@Composable
fun Modifier.englishTermDottedUnderline(
    annotated: AnnotatedString,
    layout: TextLayoutResult?,
): Modifier {
    val ranges = annotated.englishTermRanges()
    if (ranges.isEmpty() || layout == null) return this
    return drawBehind {
        val spans = ranges.flatMap { range ->
            glossaryLineSpans(
                layout = layout,
                text = annotated.text,
                range = range,
                baselineOffsetPx = GLOSSARY_DOT_BASELINE_OFFSET_DP.dp.toPx(),
            )
        }
        val dots = glossaryDots(
            spans = spans,
            spacingPx = GLOSSARY_DOT_SPACING_DP.dp.toPx(),
            radiusPx = GLOSSARY_DOT_DIAMETER_DP.dp.toPx() / 2f,
        )
        dots.forEach { dot ->
            drawCircle(
                color = EnglishTermUnderlineBlue,
                radius = dot.radius,
                center = Offset(dot.centerX, dot.centerY),
            )
        }
    }
}
