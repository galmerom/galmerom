package com.galmerom.botbekalut.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.galmerom.botbekalut.ui.theme.GlossaryGreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.BlockDirection
import com.galmerom.botbekalut.domain.Inline
import com.galmerom.botbekalut.domain.blockDirection
import com.galmerom.botbekalut.domain.inlineDirectionSource
import com.galmerom.botbekalut.domain.BIDI_LRI
import com.galmerom.botbekalut.domain.BIDI_PDI
import com.galmerom.botbekalut.domain.ltrIsolate
import com.galmerom.botbekalut.domain.wrapEmbeddedLtrRuns
import com.galmerom.botbekalut.domain.inlinesToPlain
import com.galmerom.botbekalut.domain.parseInlines
import com.galmerom.botbekalut.domain.tableColumnNumeric
import com.galmerom.botbekalut.domain.tableColumnWidth
import com.galmerom.botbekalut.domain.tableIsRtl
import com.galmerom.botbekalut.domain.highlightRangesIn
import com.galmerom.botbekalut.domain.highlightsFor

@Composable
fun MarkdownTable(
    table: Block.Table,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    maxFirstColumn: Dp = 260.dp,
    maxOtherColumn: Dp = 320.dp,
    /** Scroll hint under a too-wide table; off in the fullscreen view. */
    showScrollHint: Boolean = true,
    messageId: String = "",
) {
    val scroll = rememberScrollState()
    val style = MaterialTheme.typography.bodyMedium.copy(
        fontSize = MaterialTheme.typography.bodyLarge.fontSize * 0.9f,
        lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 0.9f,
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // One width per column, shared by every row. Long text wraps inside that width.
    val widths = remember(table, style, density, maxFirstColumn, maxOtherColumn) {
        val columns = table.rows.maxOfOrNull { it.size } ?: 0
        List(columns) { column ->
            var widest = 0
            table.rows.forEachIndexed { rowIndex, row ->
                val plain = inlineDirectionSource(parseInlines(row.getOrNull(column).orEmpty())).replace('\n', ' ')
                val measured = measurer.measure(
                    text = plain,
                    style = style.copy(fontWeight = if (rowIndex == 0) FontWeight.SemiBold else FontWeight.Normal),
                    softWrap = false,
                    maxLines = 1,
                ).size.width
                if (measured > widest) widest = measured
            }
            val contentDp = with(density) { widest.toDp() }.value
            val maxDp = if (column == 0) maxFirstColumn.value else maxOtherColumn.value
            tableColumnWidth(contentDp, maxDp).dp
        }
    }
    val numericColumns = remember(table) {
        val cols = table.rows.maxOfOrNull { it.size } ?: 0
        List(cols) { col -> tableColumnNumeric(table.rows, col) }
    }
    val layout = if (remember(table) { tableIsRtl(table.rows) }) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides layout) {
        BoxWithConstraints(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            // Wider than the screen: the sticky first column stays and the
            // rest scrolls, with the next column peeking in from the edge.
            val scrollable = widths.fold(0f) { sum, width -> sum + width.value } >
                maxWidth.value + 1f
            Column(Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        .clickable(onClick = onOpen),
                ) {
                    table.rows.forEachIndexed { index, row ->
                        MeasuredTableRow(
                            row = row,
                            header = index == 0,
                            zebra = index % 2 == 1,
                            widths = widths,
                            numericColumns = numericColumns,
                            scroll = scroll,
                            style = style,
                            messageId = messageId,
                        )
                    }
                }
                if (scrollable && showScrollHint) {
                    Text(
                        "↔ להחלקה הצידה · לחיצה פותחת במסך מלא",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/**
 * One table row shared by the bubble and the full-screen view.
 * Cells are measured at their real column width with unbounded height, then placed in a row
 * of that height, so wrapped text is not clipped back down to a single line.
 */
@Composable
private fun MeasuredTableRow(
    row: List<String>,
    header: Boolean,
    zebra: Boolean,
    widths: List<Dp>,
    numericColumns: List<Boolean>,
    scroll: ScrollState,
    style: androidx.compose.ui.text.TextStyle,
    messageId: String = "",
) {
    val background = when {
        header -> MaterialTheme.colorScheme.primaryContainer
        zebra -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surface
    }
    SubcomposeLayout(Modifier.fillMaxWidth().background(background)) { constraints ->
        val cellConstraints = List(row.size) { column ->
            val widthPx = widths.getOrElse(column) { 96.dp }.roundToPx().coerceAtLeast(1)
            Constraints(minWidth = widthPx, maxWidth = widthPx, maxHeight = Constraints.Infinity)
        }
        val measured = subcompose("measure") {
            row.forEachIndexed { column, text ->
                TableCell(
                    text = text,
                    header = header,
                    width = widths.getOrElse(column) { 96.dp },
                    style = style,
                    numeric = numericColumns.getOrElse(column) { false },
                    messageId = messageId,
                )
            }
        }.mapIndexed { column, measurable ->
            measurable.measure(cellConstraints[column])
        }
        val rowHeight = (measured.maxOfOrNull { it.height } ?: 0) + 2
        val rowHeightDp = rowHeight.toDp()
        val widthBound = when {
            constraints.hasBoundedWidth -> constraints.maxWidth
            else -> widths.sumOf { it.roundToPx() }.coerceAtLeast(1)
        }
        val rowPlaceable = subcompose("place") {
            Row(Modifier.fillMaxWidth().height(rowHeightDp)) {
                TableCell(
                    text = row.firstOrNull().orEmpty(),
                    header = header,
                    width = widths.getOrElse(0) { 96.dp },
                    modifier = Modifier.fillMaxHeight(),
                    style = style,
                    numeric = numericColumns.getOrElse(0) { false },
                    messageId = messageId,
                )
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(scroll)
                        .fillMaxHeight(),
                ) {
                    row.drop(1).forEachIndexed { offset, cell ->
                        TableCell(
                            text = cell,
                            header = header,
                            width = widths.getOrElse(offset + 1) { 96.dp },
                            modifier = Modifier.fillMaxHeight(),
                            style = style,
                            numeric = numericColumns.getOrElse(offset + 1) { false },
                            messageId = messageId,
                        )
                    }
                }
            }
        }.first().measure(
            Constraints(
                minWidth = 0,
                maxWidth = widthBound,
                minHeight = rowHeight,
                maxHeight = rowHeight,
            ),
        )
        layout(rowPlaceable.width, rowPlaceable.height) {
            rowPlaceable.place(0, 0)
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    header: Boolean,
    width: Dp,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    messageId: String = "",
) {
    val context = LocalContext.current
    val videoLauncher = rememberFullscreenVideoLauncher()
    val highlights = LocalAnnotations.current.state.highlightsFor(messageId)
    val linkColor = MaterialTheme.colorScheme.primary
    val inlines = remember(text) { parseInlines(text) }
    val direction = blockDirection(inlineDirectionSource(inlines).ifBlank { text })
    val isolateEmbeddedLtr = direction == BlockDirection.Rtl
    var glossary by remember(text) { mutableStateOf<Inline.Glossary?>(null) }
    var englishTerm by remember(text) { mutableStateOf<Inline.EnglishTerm?>(null) }
    val glossaryTextColor = uiConfigColor(
        LocalUiConfig.current.glossaryTextColorHex,
        GlossaryGreen,
    )
    val annotated = remember(inlines, linkColor, isolateEmbeddedLtr, glossaryTextColor, highlights) {
        val base = buildAnnotatedString {
            pushStyle(SpanStyle(fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal))
            appendInlinesForTable(
                inlines,
                linkColor,
                context,
                isolateEmbeddedLtr,
                glossaryTextColor = glossaryTextColor,
                onGlossary = { glossary = it },
                onEnglishTerm = { englishTerm = it },
                openLink = { url -> videoLauncher.launch(url) },
            )
            pop()
        }
        val ranges = highlightRangesIn(base.text, highlights)
        if (ranges.isEmpty()) {
            base
        } else {
            AnnotatedString.Builder(base).apply {
                ranges.forEach { range ->
                    addStyle(
                        SpanStyle(background = Color(0xFFFFF59D)),
                        range.first,
                        range.last + 1,
                    )
                }
            }.toAnnotatedString()
        }
    }
    val layout = if (direction == BlockDirection.Ltr) LayoutDirection.Ltr else LayoutDirection.Rtl
    val textDirection = if (direction == BlockDirection.Ltr) TextDirection.Ltr else TextDirection.Rtl
    CompositionLocalProvider(LocalLayoutDirection provides layout) {
        Box(
            modifier
                .width(width)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.TopStart,
        ) {
            var textLayout by remember(annotated) {
                mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null)
            }
            Text(
                annotated,
                modifier = Modifier.fillMaxWidth()
                    .glossaryDottedUnderline(annotated, textLayout)
                    .englishTermDottedUnderline(annotated, textLayout),
                onTextLayout = { textLayout = it },
                style = style.copy(
                    textDirection = textDirection,
                    textAlign = if (numeric && !header) TextAlign.End else TextAlign.Start,
                ),
                softWrap = true,
                overflow = TextOverflow.Visible,
                maxLines = Int.MAX_VALUE,
            )
        }
    }
    glossary?.let { term ->
        GlossaryDialog(
            term = inlinesToPlain(term.term),
            definition = term.definition,
            onDismiss = { glossary = null },
        )
    }
    englishTerm?.let { term ->
        EnglishTermDialog(
            english = term.english,
            onDismiss = { englishTerm = null },
        )
    }
    videoLauncher.Content()
}

private fun AnnotatedString.Builder.appendInlinesForTable(
    inlines: List<Inline>,
    linkColor: Color,
    context: android.content.Context,
    isolateEmbeddedLtr: Boolean,
    glossaryTextColor: Color = GlossaryGreen,
    onGlossary: (Inline.Glossary) -> Unit = {},
    onEnglishTerm: (Inline.EnglishTerm) -> Unit = {},
    openLink: (String) -> Unit = { url -> openChatLink(context, url) },
) {
    inlines.forEach { inline ->
        when (inline) {
            is Inline.Text -> append(if (isolateEmbeddedLtr) wrapEmbeddedLtrRuns(inline.value) else inline.value)
            Inline.LineBreak -> append("\n")
            is Inline.Code -> append(ltrIsolate(inline.value))
            is Inline.Style -> {
                pushStyle(
                    SpanStyle(
                        fontWeight = if (inline.bold) FontWeight.Bold else null,
                        fontStyle = if (inline.italic) FontStyle.Italic else null,
                        color = inline.color?.let { Color(it.argb) } ?: Color.Unspecified,
                    ),
                )
                appendInlinesForTable(inline.children, linkColor, context, isolateEmbeddedLtr, glossaryTextColor, onGlossary, onEnglishTerm, openLink)
                pop()
            }
            is Inline.Link -> {
                withLink(
                    LinkAnnotation.Clickable(
                        tag = inline.url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                        linkInteractionListener = { openLink(inline.url) },
                    ),
                ) {
                    append(BIDI_LRI)
                    appendInlinesForTable(inline.children, linkColor, context, isolateEmbeddedLtr, glossaryTextColor, onGlossary, onEnglishTerm, openLink)
                    append(BIDI_PDI)
                }
            }
            is Inline.Badge -> appendInlinesForTable(inline.children, linkColor, context, isolateEmbeddedLtr, glossaryTextColor, onGlossary, onEnglishTerm, openLink)
            is Inline.Glossary -> {
                // Deep green with a light green round dotted underline
                // (ui/GlossaryUnderline.kt), like in messages; tapping
                // still opens the definition popup.
                withLink(glossaryLinkAnnotation(color = glossaryTextColor) { onGlossary(inline) }) {
                    val mark = pushGlossaryTermAnnotation()
                    appendInlinesForTable(inline.term, linkColor, context, isolateEmbeddedLtr, glossaryTextColor, onGlossary, onEnglishTerm, openLink)
                    pop(mark)
                }
            }
            is Inline.EnglishTerm -> {
                // Blue with a blue dotted underline, like in messages;
                // tapping opens the original English term popup.
                withLink(englishTermLinkAnnotation { onEnglishTerm(inline) }) {
                    val mark = pushEnglishTermAnnotation()
                    appendInlinesForTable(inline.term, linkColor, context, isolateEmbeddedLtr, glossaryTextColor, onGlossary, onEnglishTerm, openLink)
                    pop(mark)
                }
            }
            is Inline.ProgressInline -> append(inline.label)
            is Inline.RatingInline -> append("${inline.score}/${inline.outOf}")
            is Inline.CopyInline -> append(inline.text)
        }
    }
}

@Composable
fun FullscreenTable(table: Block.Table, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(12.dp),
        ) {
            TextButton(onClick = onDismiss) {
                Text("סגירה", style = MaterialTheme.typography.titleMedium)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier
                        .width(maxWidth)
                        .verticalScroll(rememberScrollState()),
                ) {
                    MarkdownTable(
                        table = table,
                        onOpen = {},
                        maxFirstColumn = 360.dp,
                        maxOtherColumn = 480.dp,
                        showScrollHint = false,
                    )
                }
            }
        }
    }
}
