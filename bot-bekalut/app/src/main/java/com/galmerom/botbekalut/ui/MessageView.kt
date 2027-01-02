package com.galmerom.botbekalut.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.galmerom.botbekalut.ui.theme.GlossaryGreen
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil.compose.AsyncImage
import com.galmerom.botbekalut.data.CrashReporter
import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.BlockDirection
import com.galmerom.botbekalut.domain.DecorativeLine
import com.galmerom.botbekalut.domain.DecorativeLineStyle
import com.galmerom.botbekalut.domain.FeedbackLayoutKind
import com.galmerom.botbekalut.domain.DigestFeedbackItem
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.NewsItem
import com.galmerom.botbekalut.domain.Inline
import com.galmerom.botbekalut.domain.feedbackMapKey
import com.galmerom.botbekalut.domain.imageSetForBlock
import com.galmerom.botbekalut.domain.initiallyOpenDetailsIndexes
import com.galmerom.botbekalut.domain.markdownFeedbackLayout
import com.galmerom.botbekalut.domain.MomArticle
import com.galmerom.botbekalut.domain.SegmentArticleRow
import com.galmerom.botbekalut.domain.SegmentFeedbackRow
import com.galmerom.botbekalut.domain.momPickMapKey
import com.galmerom.botbekalut.domain.blockDirection
import com.galmerom.botbekalut.domain.inlineDirectionSource
import com.galmerom.botbekalut.domain.BIDI_LRI
import com.galmerom.botbekalut.domain.BIDI_PDI
import com.galmerom.botbekalut.domain.blankLinesBeforeEachBlock
import com.galmerom.botbekalut.domain.markdownBlockTopSpacingDp
import com.galmerom.botbekalut.domain.ltrIsolate
import com.galmerom.botbekalut.domain.wrapEmbeddedLtrRuns
import com.galmerom.botbekalut.domain.headingAnchors
import com.galmerom.botbekalut.domain.isLinkOnlyParagraph
import com.galmerom.botbekalut.domain.linksFromParagraph
import com.galmerom.botbekalut.domain.blocksToPlain
import com.galmerom.botbekalut.domain.inlinesToPlain
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.snippetWithLinks
import com.galmerom.botbekalut.domain.newsItemPlainText
import com.galmerom.botbekalut.domain.shouldClearSelectionOnBlockTap
import com.galmerom.botbekalut.domain.splitInlineLines
import com.galmerom.botbekalut.domain.splitNewsItems
import com.galmerom.botbekalut.domain.highlightRangesIn
import com.galmerom.botbekalut.domain.highlightsFor
import com.galmerom.botbekalut.domain.shareCardContent
import kotlin.math.PI
import kotlin.math.sin
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun MarkdownBlocks(
    markdown: String,
    onImage: (images: List<Pair<String, String>>, index: Int) -> Unit,
    onTable: (Block.Table) -> Unit,
    onSaveImage: ((url: String, alt: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    /**
     * When set, a long press on a news item (bold title line or heading, up to the
     * next item) selects the whole item and offers «שמור» / «העתק» / «שיתוף».
     * «שמור» receives the snippet text (links kept) for the saved-snippet path.
     * Null (for example in «שמורים») keeps only manual text selection.
     */
    onSaveSnippet: ((String) -> Unit)? = null,
    messageId: String = "",
    selectedItemStart: Int? = null,
    /**
     * True while any news item (in this or another message) is selected.
     * Taps on blocks outside the selected item then clear the selection on
     * the Initial pointer pass, before SelectionContainer can swallow them.
     */
    selectionActive: Boolean = false,
    onSelectItem: ((Int) -> Unit)? = null,
    onClearItemSelection: (() -> Unit)? = null,
    itemFeedbackEnabled: Boolean = false,
    feedbackRatings: Map<String, String> = emptyMap(),
    onRateItem: ((itemKey: String, text: String, rating: FeedbackRating) -> Unit)? = null,
    /**
     * «לאמא» picks (Gal + `koreh` only, decided by the caller). In a bullet
     * digest each bullet gets its own thumbs + «לאמא» row, replacing the
     * source-section feedback row; in other per-item digests the pill joins
     * the existing item row. Whole-message picks are drawn by the caller
     * next to the whole-message thumbs. Offsets keep `bullet_<n>` /
     * `item_<index>` keys stable across a message's text segments.
     */
    momPickStatuses: Map<String, String> = emptyMap(),
    onToggleMomPick: ((MomArticle, Boolean) -> Unit)? = null,
    /**
     * Per-article rows of this text segment, mapped from the whole-message
     * layout by the caller (see `articleRowsForSegments`), so an article
     * alone in its segment after an image/video marker still gets its row
     * and keys stay continuous. Empty when the caller does not map rows
     * (for example the `extended_body` expansion).
     */
    momRows: List<SegmentArticleRow> = emptyList(),
    /** Per-item feedback rows of this segment, mapped the same way. */
    feedbackRows: List<SegmentFeedbackRow> = emptyList(),
    /**
     * True when [momRows]/[feedbackRows] are the caller's whole-message
     * mapping for this segment (possibly empty for this segment); the
     * segment must then not compute its own article/feedback layout.
     */
    wholeMessageRows: Boolean = false,
    /** «העתק פוסט» (tap) / share (long press) of a per-article row (1.0.22). */
    onCopyArticlePost: ((MomArticle) -> Unit)? = null,
    onShareArticlePost: ((MomArticle) -> Unit)? = null,
    /** Same, for a per-item feedback row without a «לאמא» article. */
    onCopyFeedbackPost: ((DigestFeedbackItem) -> Unit)? = null,
    onShareFeedbackPost: ((DigestFeedbackItem) -> Unit)? = null,
    /** «שתף כתמונה» of a per-article / per-item row (R7-2). */
    onShareArticleImage: ((MomArticle) -> Unit)? = null,
    onShareFeedbackImage: ((DigestFeedbackItem) -> Unit)? = null,
    /**
     * Bot color for the accent bar of an open «הרחבה» (`:::details`) box
     * (1.1.0). Null keeps the theme primary color.
     */
    expansionAccentColor: Color? = null,
) {
    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    val blocks = remember(markdown) {
        runCatching { parseMarkdown(markdown) }.getOrElse { error ->
            CrashReporter.reportNonFatal(context, firestore, "compose_render", error)
            emptyList()
        }
    }
    val blankGaps = remember(markdown) { blankLinesBeforeEachBlock(markdown) }
    val openDetails = remember(markdown) { initiallyOpenDetailsIndexes(markdown) }
    val toc = remember(blocks) { headingAnchors(blocks) }
    val headingRequesters = remember(blocks) {
        toc.associate { (anchor, _) -> anchor to BringIntoViewRequester() }
    }
    val linkColor = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val newsItems = remember(blocks, onSaveSnippet == null) {
        if (onSaveSnippet == null) emptyList() else splitNewsItems(blocks)
    }
    val selectedItem = newsItems.firstOrNull { it.startBlockIndex == selectedItemStart }
    // Rows come from the whole-message layout (mapped by the caller), not
    // from this segment alone: a lone bullet article in a segment is still
    // part of the digest. Only the unmapped callers (extended body) keep
    // the old per-text feedback layout.
    val itemFeedbackLayout = remember(markdown, itemFeedbackEnabled, feedbackRows) {
        if (!itemFeedbackEnabled || wholeMessageRows) {
            null
        } else {
            markdownFeedbackLayout(markdown)
        }
    }
    // Same tap-to-clear-selection guard the feedback rows always had.
    fun actionRowModifier(itemKey: String, startBlockIndex: Int): Modifier =
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .then(
                if (shouldClearSelectionOnBlockTap(
                        selectionActive = selectionActive,
                        selectedItemStart = selectedItemStart,
                        tappedItemStart = startBlockIndex,
                    )
                ) {
                    Modifier.pointerInput(messageId, itemKey, selectionActive, selectedItemStart) {
                        detectSelectionClearTap {
                            onClearItemSelection?.invoke()
                        }
                    }
                } else {
                    Modifier
                },
            )
    @Composable
    fun MomArticleRow(row: SegmentArticleRow) {
        val article = row.article
        ArticleActionRow(
            rating = feedbackRatings[momPickMapKey(messageId, article.itemKey)],
            onRate = onRateItem?.let { rate ->
                { rating: FeedbackRating -> rate(article.itemKey, article.text, rating) }
            },
            momStatus = momPickStatuses[momPickMapKey(messageId, article.itemKey)],
            onToggleMomPick = onToggleMomPick?.let { toggle ->
                { expanded: Boolean -> toggle(article, expanded) }
            },
            modifier = actionRowModifier(article.itemKey, row.startBlockIndex),
            onCopyPost = onCopyArticlePost?.let { copy -> { copy(article) } },
            onSharePost = onShareArticlePost?.let { share -> { share(article) } },
            onShareImage = onShareArticleImage?.let { share -> { share(article) } },
        )
    }
    @Composable
    fun MappedFeedbackRow(row: SegmentFeedbackRow) {
        val momArticle = row.momArticle
        ArticleActionRow(
            rating = feedbackRatings[feedbackMapKey(messageId, row.item.itemKey)],
            onRate = onRateItem?.let { rate ->
                { rating: FeedbackRating -> rate(row.item.itemKey, row.item.text, rating) }
            },
            momStatus = momArticle?.let {
                momPickStatuses[momPickMapKey(messageId, it.itemKey)]
            },
            onToggleMomPick = momArticle?.let { article ->
                onToggleMomPick?.let { toggle ->
                    { expanded: Boolean -> toggle(article, expanded) }
                }
            },
            modifier = actionRowModifier(row.item.itemKey, row.item.startBlockIndex),
            onCopyPost = if (momArticle != null) {
                onCopyArticlePost?.let { copy -> { copy(momArticle) } }
            } else {
                onCopyFeedbackPost?.let { copy -> { copy(row.item) } }
            },
            onSharePost = if (momArticle != null) {
                onShareArticlePost?.let { share -> { share(momArticle) } }
            } else {
                onShareFeedbackPost?.let { share -> { share(row.item) } }
            },
            onShareImage = if (momArticle != null) {
                onShareArticleImage?.let { share -> { share(momArticle) } }
            } else {
                onShareFeedbackImage?.let { share -> { share(row.item) } }
            },
        )
    }
    // Generous spacing between title, body, media and action rows (v2 card).
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (toc.size >= 4) {
            MessageTableOfContents(toc, headingRequesters)
        }
        var detailsCounter = 0
        blocks.forEachIndexed { index, block ->
            val topSpacing = markdownBlockTopSpacingDp(index, blankGaps)
            val topModifier = if (topSpacing > 0) {
                Modifier.padding(top = topSpacing.dp)
            } else {
                Modifier
            }
            val item = newsItems.firstOrNull { index in it }
            val itemSelected = item != null && item.startBlockIndex == selectedItemStart
            // Long press selects the whole news item. The handler is not installed on
            // the already-selected item, so a second long press there falls through to
            // the SelectionContainer and starts manual selection with handles (the
            // existing «העתק הכל» / «שמור» / «שלח לבוט» menu). Media and table blocks
            // keep their own tap/long-press behavior, and blocks outside any item
            // (preamble, messages without items) keep manual selection as before.
            val selectableBlock = block !is Block.Image && block !is Block.ImageCarousel &&
                block !is Block.Table && block !is Block.Code && block !is Block.Rule
            val blockModifier = topModifier
                .then(
                    if (itemSelected) {
                        Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (shouldClearSelectionOnBlockTap(
                            selectionActive = selectionActive,
                            selectedItemStart = selectedItemStart,
                            tappedItemStart = item?.startBlockIndex,
                        )
                    ) {
                        Modifier.pointerInput(
                            markdown,
                            index,
                            selectionActive,
                            selectedItemStart,
                            item?.startBlockIndex,
                        ) {
                            detectSelectionClearTap {
                                onClearItemSelection?.invoke()
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (item != null && !itemSelected && selectableBlock) {
                        Modifier.pointerInput(markdown, index, item.startBlockIndex, messageId) {
                            detectNewsItemSelectPress {
                                onSelectItem?.invoke(item.startBlockIndex)
                            }
                        }
                    } else {
                        Modifier
                    },
                )
            Box(blockModifier) {
            SafeMarkdownBlock(
                block = block,
                context = context,
                firestore = firestore,
                mutedColor = muted,
            ) {
            when (block) {
                is Block.Paragraph -> {
                    // A trailing source link («לכתבה» / «מקור») is not shown
                    // inline: with a following «הרחבה» it moves inside the
                    // opened expansion, otherwise it sits subtly below the
                    // text as «מקור הכתבה ↗» (1.1.0, approved option 1).
                    val nextIsDetails = blocks.getOrNull(index + 1) is Block.Details
                    val strippedSource = stripTrailingSourceLink(block.inlines)
                    val linkOnly = isLinkOnlyParagraph(block.inlines)
                    val singleLink = linksFromParagraph(block.inlines).singleOrNull()
                    when {
                        linkOnly && singleLink != null &&
                            (isSourceLinkLabel(singleLink) || index == blocks.lastIndex) -> {
                            if (!nextIsDetails) {
                                SourceLinkText(singleLink.url)
                            }
                        }
                        linkOnly ->
                            LinkChipsRow(linksFromParagraph(block.inlines))
                        block.inlines.singleOrNull() is Inline.ProgressInline -> {
                            val bar = block.inlines.single() as Inline.ProgressInline
                            ProgressBarInline(bar.fraction, bar.label)
                        }
                        block.inlines.singleOrNull() is Inline.RatingInline -> {
                            val rating = block.inlines.single() as Inline.RatingInline
                            RatingBadge(rating.score, rating.outOf)
                        }
                        block.inlines.singleOrNull() is Inline.CopyInline -> {
                            val copy = block.inlines.single() as Inline.CopyInline
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(copy.text, Modifier.weight(1f))
                                CopyCodeButton(copy.text)
                            }
                        }
                        else -> Column(Modifier.fillMaxWidth()) {
                            // A fully bold first paragraph is the card title:
                            // bold, on its own line, slightly larger (v2).
                            val isTitle = index == 0 && isFullyBoldTitle(
                                strippedSource?.first ?: block.inlines,
                            )
                            DirectedLines(
                                strippedSource?.first ?: block.inlines,
                                if (isTitle) {
                                    MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                    )
                                } else {
                                    MaterialTheme.typography.bodyLarge
                                },
                                linkColor,
                                context,
                                mutedColor = muted,
                                messageId = messageId,
                            )
                            if (strippedSource != null && !nextIsDetails) {
                                SourceLinkText(strippedSource.second)
                            }
                        }
                    }
                }
                is Block.Heading -> {
                    val headingModifier = if (block.level == 2) {
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 6.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .then(
                                headingRequesters[block.anchor]?.let {
                                    Modifier.bringIntoViewRequester(it)
                                } ?: Modifier,
                            )
                    } else {
                        headingRequesters[block.anchor]?.let {
                            Modifier.bringIntoViewRequester(it)
                        } ?: Modifier
                    }
                    Column(Modifier.fillMaxWidth()) {
                        Box(headingModifier) {
                            DirectedLines(
                                block.inlines,
                                when (block.level) {
                                    1 -> MaterialTheme.typography.headlineSmall
                                    2 -> MaterialTheme.typography.titleLarge
                                    else -> MaterialTheme.typography.titleMedium
                                }.copy(fontWeight = FontWeight.Bold),
                                linkColor,
                                context,
                                mutedColor = muted,
                                messageId = messageId,
                            )
                        }
                        block.decorativeLine?.let { line ->
                            DecorativeHeadingLine(line)
                        }
                    }
                }
                is Block.Quote -> Column {
                    splitInlineLines(block.inlines).forEach { line ->
                        DirectedRow(blockDirection(inlineDirectionSource(line))) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                            ) {
                                Box(
                                    Modifier
                                        .padding(end = 10.dp)
                                        .width(4.dp)
                                        .fillMaxHeight()
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                                InlineText(
                                    line,
                                    MaterialTheme.typography.bodyLarge,
                                    linkColor,
                                    context,
                                    Modifier.weight(1f),
                                    mutedColor = muted,
                                    messageId = messageId,
                                )
                            }
                        }
                    }
                }
                is Block.BulletList -> Column {
                    block.items.forEachIndexed { itemIndex, item ->
                        // Trailing «לכתבה» source link moves below the item,
                        // or inside the following «הרחבה» when this is the
                        // last item before it (1.1.0).
                        val itemSource = stripTrailingSourceLink(item.inlines)
                        val sourceIntoDetails = itemSource != null &&
                            itemIndex == block.items.lastIndex &&
                            blocks.getOrNull(index + 1) is Block.Details
                        DirectedRow(blockDirection(inlineDirectionSource(item.inlines))) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .padding(start = (item.level * 14).dp),
                            ) {
                                val bullet = when {
                                    item.level > 0 -> "◦"
                                    block.ordered -> "${itemIndex + 1}."
                                    else -> "•"
                                }
                                Text(
                                    bullet,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                                InlineText(
                                    itemSource?.first ?: item.inlines,
                                    MaterialTheme.typography.bodyLarge,
                                    linkColor,
                                    context,
                                    Modifier.weight(1f),
                                    mutedColor = muted,
                                    messageId = messageId,
                                )
                            }
                        }
                        if (itemSource != null && !sourceIntoDetails) {
                            SourceLinkText(
                                itemSource.second,
                                modifier = Modifier.padding(start = (item.level * 14).dp),
                            )
                        }
                        // Anchor at the article's last list item (its last
                        // sub-bullet), never right after its opening line.
                        // With a trailing link or :::details expansion the
                        // row is anchored below that expansion instead.
                        if (onToggleMomPick != null) {
                            momRows.filter {
                                it.anchorBlockIndex == index &&
                                    it.anchorBulletItemIndex == itemIndex
                            }.forEach { row -> MomArticleRow(row) }
                        }
                    }
                }
                is Block.Callout -> CalloutCard(kind = block.kind) {
                    DirectedLines(block.inlines, MaterialTheme.typography.bodyLarge, linkColor, context, mutedColor = muted, messageId = messageId)
                }
                is Block.Details -> {
                    val detailsId = detailsCounter++
                    DetailsSection(
                        id = detailsId,
                        title = block.title,
                        body = block,
                        linkColor = linkColor,
                        mutedColor = muted,
                        onImage = onImage,
                        onTable = onTable,
                        onSaveImage = onSaveImage,
                        accentColor = expansionAccentColor
                            ?: MaterialTheme.colorScheme.primary,
                        sourceUrl = trailingSourceUrlOf(blocks.getOrNull(index - 1)),
                        messageId = messageId,
                        initiallyOpen = detailsId in openDetails,
                    )
                }
                is Block.Metrics -> MetricsRow(block.cells)
                is Block.KeyValue -> KeyValueCard(block.pairs)
                is Block.MutedCaption -> DirectedLines(
                    block.inlines,
                    MaterialTheme.typography.labelMedium,
                    linkColor,
                    context,
                    mutedColor = muted,
                    forceSmallMuted = true,
                    messageId = messageId,
                )
                is Block.ImageCarousel -> ImageCarouselRow(
                    images = block.images,
                    onImage = { _, page ->
                        // Fullscreen set is the article's images, opening
                        // on the tapped carousel page (R161-5).
                        val (set, start) = imageSetForBlock(blocks, index)
                        onImage(set, start + page)
                    },
                    onSaveImage = onSaveImage,
                )
                is Block.Code -> DirectedRow(blockDirection(block.text)) {
                    val textDirection = LocalTextDirection.current
                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)) {
                        SelectionContainer(Modifier.weight(1f)) {
                            Text(
                                block.text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    textDirection = textDirection,
                                    textAlign = TextAlign.Start,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp),
                            )
                        }
                        if (block.copyable) {
                            CopyCodeButton(block.text)
                        }
                    }
                }
                is Block.Table -> MarkdownTable(
                    table = block,
                    onOpen = { onTable(block) },
                    messageId = messageId,
                )
                is Block.Image -> ChatImage(
                    url = block.url,
                    alt = block.alt,
                    onClick = {
                        val (set, start) = imageSetForBlock(blocks, index)
                        onImage(set, start)
                    },
                    onSave = onSaveImage?.let { save -> { save(block.url, block.alt) } },
                )
                Block.Rule -> Box(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.outlineVariant)
                        .padding(vertical = 0.5.dp),
                )
            }
            }
            }
            if (selectedItem != null && onSaveSnippet != null &&
                index == selectedItem.endBlockIndex - 1
            ) {
                NewsItemActionBar(
                    item = selectedItem,
                    markdown = markdown,
                    onSaveSnippet = onSaveSnippet,
                    onClose = { onClearItemSelection?.invoke() },
                )
            }
            val bulletRowsHere = momRows.filter {
                it.anchorBlockIndex == index && it.anchorBulletItemIndex == null
            }
            if (bulletRowsHere.isNotEmpty() && onToggleMomPick != null) {
                // Per-bullet rows replace the source-section feedback row, so
                // each article has exactly one thumbs row.
                bulletRowsHere.forEach { row -> MomArticleRow(row) }
            } else if (wholeMessageRows) {
                if (onRateItem != null) {
                    feedbackRows.filter { it.anchorBlockIndex == index }
                        .forEach { row -> MappedFeedbackRow(row) }
                }
            } else {
                val feedbackItem = itemFeedbackLayout
                    ?.takeIf { it.kind == FeedbackLayoutKind.PerItem }
                    ?.items
                    ?.firstOrNull { index == it.endBlockIndex - 1 }
                if (feedbackItem != null && onRateItem != null) {
                    ArticleActionRow(
                        rating = feedbackRatings[
                            feedbackMapKey(messageId, feedbackItem.itemKey),
                        ],
                        onRate = { rating ->
                            onRateItem(feedbackItem.itemKey, feedbackItem.text, rating)
                        },
                        momStatus = null,
                        onToggleMomPick = null,
                        modifier = actionRowModifier(
                            feedbackItem.itemKey,
                            feedbackItem.startBlockIndex,
                        ),
                        onCopyPost = onCopyFeedbackPost?.let { copy ->
                            { copy(feedbackItem) }
                        },
                        onSharePost = onShareFeedbackPost?.let { share ->
                            { share(feedbackItem) }
                        },
                        onShareImage = onShareFeedbackImage?.let { share ->
                            { share(feedbackItem) }
                        },
                    )
                }
            }
        }
        // Rows whose article could not be mapped to a block of this segment
        // still get exactly one row, at the end of the segment.
        val fallbackMomRows = momRows.filter { it.anchorBlockIndex == -1 }
        if (fallbackMomRows.isNotEmpty() && onToggleMomPick != null) {
            fallbackMomRows.forEach { row -> MomArticleRow(row) }
        } else if (wholeMessageRows && onRateItem != null) {
            feedbackRows.filter { it.anchorBlockIndex == -1 }
                .forEach { row -> MappedFeedbackRow(row) }
        }
    }
}

@Composable
private fun NewsItemActionBar(
    item: NewsItem,
    markdown: String,
    onSaveSnippet: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            "לחיצה ארוכה נוספת על הפריט לבחירה ידנית",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(
                onClick = {
                    val plain = newsItemPlainText(item.blocks, includeLinkUrls = false)
                    val snippet = selectionSnippet(markdown, listOf(plain)).ifBlank { plain }
                    if (snippet.isNotBlank()) onSaveSnippet(snippet)
                    onClose()
                },
            ) {
                Text("שמור", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
            }
            TextButton(
                onClick = {
                    copyPlainText(context, newsItemPlainText(item.blocks, includeLinkUrls = true))
                    Toast.makeText(context, "הועתק", Toast.LENGTH_SHORT).show()
                    onClose()
                },
            ) {
                Text("העתק", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
            }
            TextButton(
                onClick = {
                    val text = newsItemPlainText(item.blocks, includeLinkUrls = true)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(intent, "שיתוף"))
                },
            ) {
                Text("שיתוף", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
            }
            TextButton(
                onClick = {
                    val text = newsItemPlainText(item.blocks, includeLinkUrls = false)
                    shareCardAsImage(
                        context,
                        shareCardContent(
                            botName = "",
                            botColorHex = null,
                            title = "",
                            bodyText = text,
                            highlights = emptyList(),
                            dateLabel = "",
                        ),
                        scope,
                    )
                },
            ) {
                Text("שתף כתמונה", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
            }
            TextButton(onClick = onClose) {
                Text("ביטול", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun SafeMarkdownBlock(
    block: Block,
    context: Context,
    firestore: FirebaseFirestore,
    mutedColor: Color,
    content: @Composable () -> Unit,
) {
    val fallback = remember(block) { blocksToPlain(listOf(block)).trim() }
    val validationError = remember(block) {
        runCatching { validateMarkdownBlock(block) }.exceptionOrNull()
    }
    LaunchedEffect(block, validationError) {
        validationError?.let { error ->
            CrashReporter.reportNonFatal(context, firestore, "compose_render", error)
        }
    }
    if (validationError != null) {
        if (fallback.isNotBlank()) {
            Text(
                fallback,
                style = MaterialTheme.typography.bodyLarge,
                color = mutedColor,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }
    content()
}

private fun validateMarkdownBlock(block: Block) {
    when (block) {
        is Block.Paragraph -> validateInlines(block.inlines)
        is Block.Heading -> validateInlines(block.inlines)
        is Block.Quote -> validateInlines(block.inlines)
        is Block.Callout -> validateInlines(block.inlines)
        is Block.MutedCaption -> validateInlines(block.inlines)
        is Block.Details -> validateInlines(block.title)
        is Block.BulletList -> block.items.forEach { validateInlines(it.inlines) }
        is Block.ImageCarousel -> require(block.images.isNotEmpty()) { "empty image carousel" }
        else -> Unit
    }
}

private fun validateInlines(inlines: List<Inline>) {
    buildAnnotatedString {
        appendInlines(
            inlines = inlines,
            linkColor = Color.Black,
            isolateEmbeddedLtr = false,
            mutedColor = Color.Gray,
            context = null,
            open = {},
        )
    }
}

@Composable
private fun DirectedLines(
    inlines: List<Inline>,
    style: androidx.compose.ui.text.TextStyle,
    linkColor: Color,
    context: Context,
    mutedColor: Color,
    forceSmallMuted: Boolean = false,
    messageId: String = "",
) {
    val lines = remember(inlines) { splitInlineLines(inlines) }
    val effectiveStyle = if (forceSmallMuted) {
        style.copy(
            fontSize = style.fontSize * 0.9f,
            color = mutedColor,
        )
    } else {
        style
    }
    Column(Modifier.fillMaxWidth()) {
        lines.forEach { line ->
            DirectedRow(blockDirection(inlineDirectionSource(line))) {
                InlineText(
                    line,
                    effectiveStyle,
                    linkColor,
                    context,
                    Modifier.fillMaxWidth(),
                    mutedColor = mutedColor,
                    messageId = messageId,
                )
            }
        }
    }
}

@Composable
private fun DirectedRow(direction: BlockDirection, content: @Composable () -> Unit) {
    val layout = if (direction == BlockDirection.Ltr) LayoutDirection.Ltr else LayoutDirection.Rtl
    val textDirection = if (direction == BlockDirection.Ltr) TextDirection.Ltr else TextDirection.Rtl
    CompositionLocalProvider(
        LocalLayoutDirection provides layout,
        LocalTextDirection provides textDirection,
    ) {
        content()
    }
}

private val LocalTextDirection = androidx.compose.runtime.staticCompositionLocalOf { TextDirection.Content }

@Composable
private fun InlineText(
    inlines: List<Inline>,
    style: androidx.compose.ui.text.TextStyle,
    linkColor: Color,
    context: Context,
    modifier: Modifier = Modifier,
    mutedColor: Color = Color.Unspecified,
    messageId: String = "",
) {
    val textDirection = LocalTextDirection.current
    val isolateEmbeddedLtr = textDirection == TextDirection.Rtl
    var glossary by remember(inlines) { mutableStateOf<Inline.Glossary?>(null) }
    var englishTerm by remember(inlines) { mutableStateOf<Inline.EnglishTerm?>(null) }
    // Yellow marker highlights of this message (1.1.1), local-only.
    val highlights = LocalAnnotations.current.state.highlightsFor(messageId)
    // Every link tap routes through the shared fullscreen video helper:
    // video links open fullscreen, other links open as before (V1-1/V1-4).
    val videoLauncher = rememberFullscreenVideoLauncher()
    val glossaryTextColor = uiConfigColor(
        LocalUiConfig.current.glossaryTextColorHex,
        GlossaryGreen,
    )
    val annotated = remember(
        inlines, linkColor, isolateEmbeddedLtr, mutedColor, glossaryTextColor, highlights,
    ) {
        runCatching {
            val base = buildAnnotatedString {
                appendInlines(
                    inlines,
                    linkColor,
                    isolateEmbeddedLtr,
                    mutedColor,
                    context,
                    glossaryTextColor = glossaryTextColor,
                    open = { url -> videoLauncher.launch(url) },
                    onGlossary = { glossary = it },
                    onEnglishTerm = { englishTerm = it },
                )
            }
            // Soft yellow marker background; applied as span styles over the
            // finished string so glossary/English-term/link annotations and
            // search highlighting are untouched.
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
        }.getOrElse { AnnotatedString(inlinesToPlain(inlines)) }
    }
    var textLayout by remember(annotated) {
        mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null)
    }
    Text(
        annotated,
        style = style.copy(textDirection = textDirection, textAlign = TextAlign.Start),
        modifier = modifier
            .glossaryDottedUnderline(annotated, textLayout)
            .englishTermDottedUnderline(annotated, textLayout),
        onTextLayout = { textLayout = it },
    )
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

private fun inlinesToPlainBadge(inlines: List<Inline>): String = buildString {
    inlines.forEach { child ->
        when (child) {
            is Inline.Text -> append(child.value)
            is Inline.Code -> append(child.value)
            is Inline.Style -> append(inlinesToPlainBadge(child.children))
            is Inline.Glossary -> append(inlinesToPlainBadge(child.term))
            is Inline.EnglishTerm -> append(inlinesToPlainBadge(child.term))
            else -> Unit
        }
    }
}

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<Inline>,
    linkColor: Color,
    isolateEmbeddedLtr: Boolean,
    mutedColor: Color,
    context: Context?,
    open: (String) -> Unit,
    onGlossary: (Inline.Glossary) -> Unit = {},
    glossaryTextColor: Color = GlossaryGreen,
    onEnglishTerm: (Inline.EnglishTerm) -> Unit = {},
) {
    inlines.forEach { inline ->
        when (inline) {
            is Inline.Text -> {
                val value = if (isolateEmbeddedLtr) wrapEmbeddedLtrRuns(inline.value) else inline.value
                append(value)
            }
            Inline.LineBreak -> append("\n")
            is Inline.Code -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = Color(0xFFE8EEF5),
                    ),
                )
                append(ltrIsolate(inline.value))
                pop()
            }
            is Inline.Style -> {
                if (inline.children.isEmpty()) return@forEach
                pushStyle(
                    SpanStyle(
                        fontWeight = if (inline.bold) FontWeight.Bold else null,
                        fontStyle = if (inline.italic) FontStyle.Italic else null,
                        color = when {
                            inline.color != null -> Color(inline.color.argb)
                            inline.muted || inline.small -> mutedColor
                            else -> Color.Unspecified
                        },
                        textDecoration = if (inline.strike) TextDecoration.LineThrough else null,
                        background = if (inline.highlight) Color(0xFFFFF59D) else Color.Unspecified,
                    ),
                )
                appendInlines(inline.children, linkColor, isolateEmbeddedLtr, mutedColor, context, open, onGlossary, glossaryTextColor, onEnglishTerm)
                pop()
            }
            is Inline.Badge -> {
                val badgeText = inlinesToPlainBadge(inline.children)
                if (badgeText.isEmpty()) return@forEach
                val (bg, fg) = when (inline.color) {
                    com.galmerom.botbekalut.domain.BadgeColor.Green -> Color(0xFFE8F5E9) to Color(0xFF2E7D32)
                    com.galmerom.botbekalut.domain.BadgeColor.Red -> Color(0xFFFFEBEE) to Color(0xFFC62828)
                    com.galmerom.botbekalut.domain.BadgeColor.Blue -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
                    com.galmerom.botbekalut.domain.BadgeColor.Yellow -> Color(0xFFFFF8E1) to Color(0xFFF9A825)
                    com.galmerom.botbekalut.domain.BadgeColor.Gray -> Color(0xFFECEFF1) to Color(0xFF546E7A)
                }
                pushStyle(SpanStyle(background = bg, color = fg))
                append(' ')
                append(badgeText)
                append(' ')
                pop()
            }
            is Inline.ProgressInline -> append(inline.label)
            is Inline.RatingInline -> append("${inline.score}/${inline.outOf}")
            is Inline.CopyInline -> append(inline.text)
            is Inline.Glossary -> {
                // Only the term is shown, in deep green with a light green
                // round dotted underline drawn by glossaryDottedUnderline
                // (ui/GlossaryUnderline.kt), so it does not look like a
                // link; tapping opens the definition popup and nothing
                // else (no link, no item selection). The string annotation
                // marks the term range for the dots.
                withLink(glossaryLinkAnnotation(color = glossaryTextColor) { onGlossary(inline) }) {
                    val mark = pushGlossaryTermAnnotation()
                    appendInlines(inline.term, linkColor, isolateEmbeddedLtr, mutedColor, context, open, onGlossary, glossaryTextColor, onEnglishTerm)
                    pop(mark)
                }
            }
            is Inline.EnglishTerm -> {
                // Only the Hebrew term is shown, in blue with a blue dotted
                // underline (ui/GlossaryUnderline.kt), clearly different
                // from the green glossary mark; tapping opens the original
                // English term popup.
                withLink(englishTermLinkAnnotation { onEnglishTerm(inline) }) {
                    val mark = pushEnglishTermAnnotation()
                    appendInlines(inline.term, linkColor, isolateEmbeddedLtr, mutedColor, context, open, onGlossary, glossaryTextColor, onEnglishTerm)
                    pop(mark)
                }
            }
            is Inline.Link -> {
                // A source link that stays inline (not moved below the text
                // or into an expansion) is still subtle grey, never a
                // prominent colored link (1.1.0).
                val sourceLink = isSourceLinkLabel(inline)
                withLink(
                    LinkAnnotation.Clickable(
                        tag = inline.url,
                        styles = TextLinkStyles(
                            style = if (sourceLink) {
                                SpanStyle(
                                    color = if (mutedColor == Color.Unspecified) {
                                        Color.Gray
                                    } else {
                                        mutedColor
                                    },
                                    fontSize = 0.9.em,
                                )
                            } else {
                                SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline,
                                )
                            },
                        ),
                        linkInteractionListener = { open(inline.url) },
                    ),
                ) {
                    if (sourceLink) {
                        append("מקור הכתבה ↗")
                    } else {
                        append(BIDI_LRI)
                        appendInlines(inline.children, linkColor, isolateEmbeddedLtr, mutedColor, context, open, onGlossary, glossaryTextColor, onEnglishTerm)
                        append(BIDI_PDI)
                    }
                }
            }
        }
    }
}

/** Labels bots use for an article source link, e.g. `[לכתבה](url)`. */
private val sourceLinkLabels = setOf(
    "לכתבה",
    "מקור",
    "למקור",
    "מקור הכתבה",
    "קישור לכתבה",
    "לכתבה המלאה",
    // BOT_PUBLISHING_GUIDE.md wordings (A104-3, 1.1.1).
    "לפוסט",
    "לקריאת הכתבה",
)

internal fun isSourceLinkLabel(link: Inline.Link): Boolean =
    inlinesToPlainBadge(link.children).trim() in sourceLinkLabels

/**
 * If [inlines] end with a source link, returns the inlines without it (and
 * without the blank text before it) plus the link URL; otherwise null.
 */
internal fun stripTrailingSourceLink(inlines: List<Inline>): Pair<List<Inline>, String>? {
    var end = inlines.size
    while (end > 0) {
        val last = inlines[end - 1]
        if (last is Inline.LineBreak ||
            (last is Inline.Text && last.value.isBlank())
        ) {
            end--
        } else {
            break
        }
    }
    val link = inlines.getOrNull(end - 1) as? Inline.Link ?: return null
    if (!isSourceLinkLabel(link) || link.url.isBlank()) return null
    var keptEnd = end - 1
    while (keptEnd > 0) {
        val last = inlines[keptEnd - 1]
        if (last is Inline.Text && last.value.isBlank()) keptEnd-- else break
    }
    if (keptEnd == 0) return null
    return inlines.subList(0, keptEnd) to link.url
}

/** Source URL a block hands to a following «הרחבה», if it ends with one. */
private fun trailingSourceUrlOf(block: Block?): String? = when (block) {
    is Block.Paragraph -> {
        val single = linksFromParagraph(block.inlines).singleOrNull()
        when {
            single != null && isLinkOnlyParagraph(block.inlines) &&
                isSourceLinkLabel(single) -> single.url
            else -> stripTrailingSourceLink(block.inlines)?.second
        }
    }
    is Block.BulletList -> block.items.lastOrNull()
        ?.let { stripTrailingSourceLink(it.inlines)?.second }
    else -> null
}

/** True when every meaningful inline is bold, e.g. a `**title**` paragraph. */
private fun isFullyBoldTitle(inlines: List<Inline>): Boolean {
    val meaningful = inlines.filter {
        it !is Inline.LineBreak && !(it is Inline.Text && it.value.isBlank())
    }
    return meaningful.isNotEmpty() &&
        meaningful.all { it is Inline.Style && it.bold }
}

/**
 * Subtle grey source link «מקור הכתבה ↗». With no expansion button it sits
 * consistently in the physical left corner (the End side in RTL, A104-3);
 * inside an opened expansion it keeps its existing placement at the bottom
 * of the box. Never a button or a colored link (1.1.0).
 */
@Composable
internal fun SourceLinkText(
    url: String,
    modifier: Modifier = Modifier,
    insideExpansion: Boolean = false,
) {
    val videoLauncher = rememberFullscreenVideoLauncher()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Row(
            modifier.fillMaxWidth(),
            horizontalArrangement = if (insideExpansion) {
                Arrangement.Start
            } else {
                Arrangement.End
            },
        ) {
            Text(
                "מקור הכתבה ↗",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clickable { videoLauncher.launch(url) }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
    videoLauncher.Content()
}

/** Centered light-blue «⌄ הצג הרחבה» / «⌃ הסתר הרחבה» pill (v2 card). */
@Composable
internal fun ExpansionPill(open: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFE3F0FB),
                contentColor = Color(0xFF1565C0),
            ),
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(
                horizontal = 22.dp,
                vertical = 8.dp,
            ),
        ) {
            Text(
                if (open) "⌃ הסתר הרחבה" else "⌄ הצג הרחבה",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Open «הרחבה» content: a lightly tinted rounded box with a vertical accent
 * bar on its right (Start in RTL) in the bot's color.
 */
@Composable
internal fun ExpansionBox(
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Box, not a Row with IntrinsicSize: a table inside the expansion is a
    // SubcomposeLayout, which does not support intrinsic measurements.
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accentColor.copy(alpha = 0.07f))
            .drawBehind {
                val barWidth = 4.dp.toPx()
                val barX = if (layoutDirection == LayoutDirection.Rtl) {
                    size.width - barWidth
                } else {
                    0f
                }
                drawRect(
                    color = accentColor,
                    topLeft = Offset(barX, 0f),
                    size = Size(barWidth, size.height),
                )
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun DetailsSection(
    id: Int,
    title: List<Inline>,
    body: Block.Details,
    linkColor: Color,
    mutedColor: Color,
    onImage: (List<Pair<String, String>>, Int) -> Unit,
    onTable: (Block.Table) -> Unit,
    onSaveImage: ((String, String) -> Unit)?,
    accentColor: Color,
    sourceUrl: String? = null,
    messageId: String = "",
    initiallyOpen: Boolean = false,
) {
    // «לאמא, פתוח» delivery opens the expansion; the pill still closes
    // it, and a reload shows it open again (R161-22).
    var open by remember(messageId, id, initiallyOpen) {
        mutableStateOf(initiallyOpen)
    }
    val context = LocalContext.current
    // A plain «הרחבה» title becomes the centered v2 pill; a custom title
    // keeps its own row. Either way the open body is the tinted box.
    val plainExpansion = inlinesToPlainBadge(title).trim() == "הרחבה"
    // If the body itself ends with a link-only paragraph, MarkdownBlocks
    // already renders it as the subtle source link at the bottom of the box.
    val bodyHasTrailingSource = remember(body.bodyMarkdown) {
        val last = runCatching { parseMarkdown(body.bodyMarkdown) }
            .getOrNull()?.lastOrNull() as? Block.Paragraph
        last != null && isLinkOnlyParagraph(last.inlines) &&
            linksFromParagraph(last.inlines).size == 1
    }
    Column(Modifier.fillMaxWidth()) {
        if (!plainExpansion) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { open = !open }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (open) "▾" else "▸", style = MaterialTheme.typography.titleMedium)
                InlineText(
                    title,
                    MaterialTheme.typography.titleMedium,
                    linkColor,
                    context,
                    Modifier.padding(start = 6.dp),
                    mutedColor = mutedColor,
                    messageId = messageId,
                )
            }
        }
        if (open && body.bodyMarkdown.isNotBlank()) {
            ExpansionBox(
                accentColor = accentColor,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                MarkdownBlocks(
                    markdown = body.bodyMarkdown,
                    onImage = onImage,
                    onTable = onTable,
                    onSaveImage = onSaveImage,
                    expansionAccentColor = accentColor,
                    messageId = messageId,
                )
                if (sourceUrl != null && !bodyHasTrailingSource) {
                    SourceLinkText(sourceUrl, insideExpansion = true)
                }
            }
        }
        if (plainExpansion) {
            ExpansionPill(open = open, onClick = { open = !open })
        }
    }
}

/** Selected labels plus each link rewritten as `[text](url)`, so «שמור» does not drop the URL. */
fun selectionSnippet(content: String, selectedTexts: List<String>): String =
    snippetWithLinks(content, selectedTexts.joinToString("\n"))

fun copyPlainText(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("message", text))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatImage(
    url: String,
    alt: String,
    onClick: () -> Unit,
    onSave: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember(url) { mutableStateOf(false) }
    if (url.isBlank() || failed) {
        if (alt.isNotBlank()) {
            DirectedRow(blockDirection(alt)) {
                Text(
                    alt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }
    // Column, not Box: in a Box the caption child overlapped the top of the image.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
    ) {
        MediaWithSaveMenu(
            onClick = onClick,
            onSave = onSave,
            modifier = Modifier.fillMaxWidth(),
            onCopy = { copyImageToClipboard(context, url, scope) },
        ) {
            AsyncImage(
                model = url,
                contentDescription = alt.ifBlank { "תמונה" },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp, max = 360.dp),
                contentScale = ContentScale.FillWidth,
                onError = { failed = true },
            )
        }
        if (alt.isNotBlank()) {
            DirectedRow(blockDirection(alt)) {
                Text(
                    alt,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                )
            }
        }
    }
}

/**
 * Decorative line under a heading, from a `{קו...}` / `{line...}` marker. Spans the
 * heading width, follows the layout direction for the gradient fade, and scales
 * with the font-size setting (LocalDensity fontScale includes the app multiplier).
 */
@Composable
private fun DecorativeHeadingLine(line: DecorativeLine) {
    val accent = MaterialTheme.colorScheme.primary
    val color = line.color?.let { Color(it.argb) } ?: accent
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scale = LocalDensity.current.fontScale.coerceIn(0.8f, 2f)
    val heightDp = when (line.style) {
        DecorativeLineStyle.Thin -> 6f
        DecorativeLineStyle.Thick -> 10f
        DecorativeLineStyle.Wave -> 14f
        DecorativeLineStyle.Arc -> 14f
        DecorativeLineStyle.Gradient -> 8f
    } * scale
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .padding(top = 2.dp, bottom = 4.dp),
    ) {
        val strokeWidth = when (line.style) {
            DecorativeLineStyle.Thin -> 2f
            DecorativeLineStyle.Thick -> 5f
            DecorativeLineStyle.Wave -> 2.5f
            DecorativeLineStyle.Arc -> 2.5f
            DecorativeLineStyle.Gradient -> 3.5f
        } * scale * density
        val midY = size.height / 2f
        when (line.style) {
            DecorativeLineStyle.Thin, DecorativeLineStyle.Thick -> {
                drawLine(
                    color = color,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
            DecorativeLineStyle.Gradient -> {
                val startX = if (rtl) size.width else 0f
                val endX = if (rtl) 0f else size.width
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(color, color.copy(alpha = 0.12f)),
                        startX = startX,
                        endX = endX,
                    ),
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
            DecorativeLineStyle.Wave -> {
                val amplitude = size.height * 0.32f
                val wavelength = 28f * scale * density
                val path = Path()
                var x = 0f
                path.moveTo(0f, midY)
                while (x <= size.width) {
                    val y = midY + amplitude * sin(2f * PI.toFloat() * x / wavelength)
                    path.lineTo(x, y)
                    x += 4f
                }
                drawPath(path, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
            }
            DecorativeLineStyle.Arc -> {
                // Sampled parabola: ends low, peak in the middle.
                val path = Path()
                val steps = 48
                for (step in 0..steps) {
                    val fraction = step.toFloat() / steps
                    val x = size.width * fraction
                    val lift = 1f - (2f * fraction - 1f) * (2f * fraction - 1f)
                    val y = size.height * (0.85f - 0.7f * lift)
                    if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
            }
        }
    }
}
