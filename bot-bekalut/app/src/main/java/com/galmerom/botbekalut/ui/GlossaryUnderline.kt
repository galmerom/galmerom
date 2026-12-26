package com.galmerom.botbekalut.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import kotlin.math.max
import kotlin.math.min

/**
 * Glossary terms (`[[term|definition]]`) in deep green with a smooth rounded
 * wavy underline, so they no longer look like regular links (1.0.17, task
 * 087). Shared by MessageView and TableView: the span style, the range
 * marking in the annotated string, and the wavy drawing all live here.
 */

/** String-annotation tag marking the character range of a glossary term. */
const val GLOSSARY_TERM_ANNOTATION_TAG = "glossary-term"

/** Wavy underline geometry, in dp (converted to px at draw time). */
const val GLOSSARY_WAVY_STROKE_DP = 1.55f
const val GLOSSARY_WAVY_AMPLITUDE_DP = 1.75f
const val GLOSSARY_WAVY_WAVELENGTH_DP = 7f

/** Distance from the text baseline to the center of the wavy line, in dp. */
const val GLOSSARY_WAVY_BASELINE_OFFSET_DP = 2.2f

/** Deep green, no straight underline: the wave below carries the mark. */
fun glossarySpanStyle(): SpanStyle = SpanStyle(
    color = GlossaryGreen,
    textDecoration = TextDecoration.None,
)

/**
 * The clickable annotation for a glossary term: same tag and tap behavior as
 * before (opens the definition popup), only the look changed.
 */
fun glossaryLinkAnnotation(onClick: () -> Unit): LinkAnnotation.Clickable =
    LinkAnnotation.Clickable(
        tag = "glossary",
        styles = TextLinkStyles(style = glossarySpanStyle()),
        linkInteractionListener = { onClick() },
    )

/**
 * Marks the glossary term appended after this call, so its character range
 * can be read back with [glossaryTermRanges] for the wavy underline. Pair
 * with `pop(index)` using the returned index.
 */
fun AnnotatedString.Builder.pushGlossaryTermAnnotation(): Int =
    pushStringAnnotation(GLOSSARY_TERM_ANNOTATION_TAG, "glossary")

/** Character ranges of the glossary terms marked in this string, in order. */
fun AnnotatedString.glossaryTermRanges(): List<IntRange> =
    getStringAnnotations(GLOSSARY_TERM_ANNOTATION_TAG, 0, length)
        .filter { it.end > it.start }
        .map { it.start until it.end }

/** One visual span of a term on one line: horizontal extent and wave center. */
data class GlossaryLineSpan(
    val left: Float,
    val right: Float,
    val centerY: Float,
)

/** One quadratic half wave of the wavy underline. */
data class WavyQuad(
    val controlX: Float,
    val controlY: Float,
    val endX: Float,
    val endY: Float,
)

/** A complete wavy curve for one line span, as quadratic segments. */
data class WavyCurve(
    val startX: Float,
    val startY: Float,
    val quads: List<WavyQuad>,
)

/**
 * Builds the smooth rounded wavy curve for each line span. Half waves of
 * [wavelengthPx] / 2 alternate up and down around the span center; each is a
 * quadratic segment whose control point sits twice the amplitude away, so
 * the curve itself peaks at [amplitudePx]. Empty or zero-width spans (and
 * non-positive geometry) produce no curve. A term split over two lines is
 * two spans and yields two curves.
 */
fun wavyUnderlineCurves(
    spans: List<GlossaryLineSpan>,
    wavelengthPx: Float,
    amplitudePx: Float,
): List<WavyCurve> {
    if (wavelengthPx <= 0f || amplitudePx < 0f) return emptyList()
    val halfWave = wavelengthPx / 2f
    return spans.mapNotNull { span ->
        val left = min(span.left, span.right)
        val right = max(span.left, span.right)
        if (right - left <= 0f) return@mapNotNull null
        val quads = mutableListOf<WavyQuad>()
        var x = left
        var direction = 1f
        while (x < right) {
            val endX = min(x + halfWave, right)
            quads += WavyQuad(
                controlX = (x + endX) / 2f,
                controlY = span.centerY + direction * 2f * amplitudePx,
                endX = endX,
                endY = span.centerY,
            )
            x = endX
            direction = -direction
        }
        if (quads.isEmpty()) null else WavyCurve(left, span.centerY, quads)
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
 * Draws the green wavy underline under every glossary term marked in
 * [annotated], using the [layout] reported by `onTextLayout`. Text without
 * glossary terms (or before the first layout) is left untouched.
 */
fun Modifier.glossaryWavyUnderline(
    annotated: AnnotatedString,
    layout: TextLayoutResult?,
): Modifier {
    val ranges = annotated.glossaryTermRanges()
    if (ranges.isEmpty() || layout == null) return this
    return drawBehind {
        val spans = ranges.flatMap { range ->
            glossaryLineSpans(
                layout = layout,
                text = annotated.text,
                range = range,
                baselineOffsetPx = GLOSSARY_WAVY_BASELINE_OFFSET_DP.dp.toPx(),
            )
        }
        val curves = wavyUnderlineCurves(
            spans = spans,
            wavelengthPx = GLOSSARY_WAVY_WAVELENGTH_DP.dp.toPx(),
            amplitudePx = GLOSSARY_WAVY_AMPLITUDE_DP.dp.toPx(),
        )
        val stroke = Stroke(
            width = GLOSSARY_WAVY_STROKE_DP.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        curves.forEach { curve ->
            val path = Path().apply {
                moveTo(curve.startX, curve.startY)
                curve.quads.forEach { quad ->
                    quadraticBezierTo(quad.controlX, quad.controlY, quad.endX, quad.endY)
                }
            }
            drawPath(path = path, color = GlossaryGreen, style = stroke)
        }
    }
}
