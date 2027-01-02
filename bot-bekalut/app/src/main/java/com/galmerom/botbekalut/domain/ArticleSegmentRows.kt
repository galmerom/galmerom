package com.galmerom.botbekalut.domain

/**
 * Per-article action rows for a message split into text/media segments by
 * `<!--IMG:n-->` / `<!--VIDEO:n-->` markers (1.0.16 fix).
 *
 * The article layout is decided once on the whole message (marker lines
 * removed), never per text segment: a segment holding a single `•` article
 * whose source line was in an earlier segment is still part of the digest,
 * so every article gets its row and `bullet_<n>` / `item_<index>` keys stay
 * continuous over the whole message with no duplicates. Each whole-message
 * article is then mapped to the text segment and block where its row is
 * drawn: at the very end of the article (1.1.6, R161-15), after all of
 * its content including the image/video media segments that follow its
 * text and its `:::details` expansion, and before the next article.
 * Messages without media markers map one-to-one, so their rows and keys
 * are exactly as before.
 */

/** Where a whole-message block is drawn: a text segment and a block in it. */
data class SegmentBlockAnchor(
    val segmentIndex: Int,
    /** Block index inside the segment; -1 means after the segment's blocks. */
    val blockIndex: Int,
    /** Set when the anchor is a list item inside the block at [blockIndex]. */
    val bulletItemIndex: Int? = null,
)

/** One «לאמא»/thumbs row to draw, anchored in one text segment. */
data class SegmentArticleRow(
    val segmentIndex: Int,
    val article: MomArticle,
    /** Block in the segment after which the row is drawn (-1: at its end). */
    val anchorBlockIndex: Int,
    /**
     * When set, the row is drawn inside the bullet list at
     * [anchorBlockIndex], directly after this list item (the article's last
     * sub-bullet), instead of after the whole block.
     */
    val anchorBulletItemIndex: Int? = null,
    /** Block in the segment where the article starts (selection handling). */
    val startBlockIndex: Int,
)

/** One per-item feedback row to draw, anchored in one text segment. */
data class SegmentFeedbackRow(
    val segmentIndex: Int,
    val item: DigestFeedbackItem,
    /** Block in the segment after which the row is drawn (-1: at its end). */
    val anchorBlockIndex: Int,
    /** The «לאמא» article of the same item, when the layout is PerItem. */
    val momArticle: MomArticle? = null,
)

/**
 * Rows for every article of a [MomArticleLayoutKind.BulletDigest] [layout]
 * (the whole-message layout), in reading order. PerItem articles ride on
 * their feedback rows (see [feedbackRowsForSegments]), and a
 * [MomArticleLayoutKind.WholeMessage] layout has no per-article rows; its
 * single row is drawn by the caller at the message bottom.
 */
/**
 * The anchor a row is really drawn at (R161-15): when media segments
 * (images/videos, separated only by blank text) follow the article's
 * last text block before the next article's text, the row moves after
 * that media — `segmentIndex` becomes the last media segment and
 * `blockIndex` -1 (drawn after the segment by the caller). Otherwise
 * the anchor is unchanged, so articles without trailing media keep
 * their row exactly where it was.
 */
private fun afterTrailingMedia(
    segments: List<VideoSegment>,
    anchor: SegmentBlockAnchor,
): SegmentBlockAnchor {
    // Local fix (task 161): media in later segments belongs to this
    // article only if no later block of the anchor's own text segment
    // follows the anchor. Otherwise that later block (for example the
    // next article) comes first, and the later media is not trailing.
    val anchorSegment = segments.getOrNull(anchor.segmentIndex)
    if (anchorSegment is VideoSegment.Text && anchor.blockIndex >= 0) {
        val anchorBlocks = runCatching { parseMarkdown(anchorSegment.markdown) }
            .getOrDefault(emptyList())
        if (anchor.blockIndex < anchorBlocks.lastIndex) return anchor
    }
    var lastMedia = -1
    var index = anchor.segmentIndex + 1
    while (index < segments.size) {
        when (val segment = segments[index]) {
            is VideoSegment.Image, is VideoSegment.Video -> lastMedia = index
            is VideoSegment.Text -> if (segment.markdown.isNotBlank()) break
        }
        index++
    }
    if (lastMedia < 0) return anchor
    return SegmentBlockAnchor(segmentIndex = lastMedia, blockIndex = -1)
}

fun articleRowsForSegments(
    content: String,
    segments: List<VideoSegment>,
    layout: MomArticleLayout,
): List<SegmentArticleRow> {
    if (layout.kind != MomArticleLayoutKind.BulletDigest) return emptyList()
    val map = wholeBlockMap(content, segments)
    return layout.articles.map { article ->
        val endWholeBlock = (article.endBlockIndex - 1).coerceAtLeast(0)
        val insideList = article.bulletItemIndex != null &&
            article.endBlockIndex == article.startBlockIndex + 1
        val anchor = if (insideList) {
            val itemIndex = article.endBulletItemIndex ?: article.bulletItemIndex
            map.bulletItemAnchors[endWholeBlock to itemIndex]
                ?: map.anchors.getOrNull(endWholeBlock)
        } else {
            map.anchors.getOrNull(endWholeBlock)
        } ?: map.fallbackAnchor
        val start = map.anchors.getOrNull(article.startBlockIndex)
        val drawn = afterTrailingMedia(segments, anchor)
        SegmentArticleRow(
            segmentIndex = drawn.segmentIndex,
            article = article,
            anchorBlockIndex = drawn.blockIndex,
            anchorBulletItemIndex = if (insideList && drawn == anchor) {
                anchor.bulletItemIndex
            } else {
                null
            },
            startBlockIndex = start
                ?.takeIf { it.segmentIndex == drawn.segmentIndex }
                ?.blockIndex
                ?: drawn.blockIndex,
        )
    }
}

/**
 * Rows for every item of a whole-message PerItem [feedbackLayout], in
 * reading order, with the matching «לאמא» article attached when [momLayout]
 * is PerItem. Empty for a WholeMessage feedback layout.
 */
fun feedbackRowsForSegments(
    content: String,
    segments: List<VideoSegment>,
    feedbackLayout: MessageFeedbackLayout,
    momLayout: MomArticleLayout? = null,
): List<SegmentFeedbackRow> {
    if (feedbackLayout.kind != FeedbackLayoutKind.PerItem) return emptyList()
    val map = wholeBlockMap(content, segments)
    val momByStart = momLayout
        ?.takeIf { it.kind == MomArticleLayoutKind.PerItem }
        ?.articles
        ?.associateBy { it.startBlockIndex }
        .orEmpty()
    return feedbackLayout.items.map { item ->
        val anchor = map.anchors.getOrNull((item.endBlockIndex - 1).coerceAtLeast(0))
            ?: map.fallbackAnchor
        val drawn = afterTrailingMedia(segments, anchor)
        SegmentFeedbackRow(
            segmentIndex = drawn.segmentIndex,
            item = item,
            anchorBlockIndex = drawn.blockIndex,
            momArticle = momByStart[item.startBlockIndex],
        )
    }
}

private class WholeBlockMap(
    /** Per whole-message block: where it is drawn, or null when unmapped. */
    val anchors: List<SegmentBlockAnchor?>,
    /** Per (whole block index, list item index): where that item is drawn. */
    val bulletItemAnchors: Map<Pair<Int, Int>, SegmentBlockAnchor>,
    /** End of the last text segment; every article keeps exactly one row. */
    val fallbackAnchor: SegmentBlockAnchor,
)

private data class FlatBlock(val segmentIndex: Int, val blockIndex: Int, val block: Block)

/**
 * Aligns the blocks of the whole message (markers removed) with the blocks
 * of its text segments, in order. Most blocks are identical on both sides.
 * A paragraph or bullet list that a media marker split in two is one block
 * in the whole message and two (or more) in the segments; it maps to the
 * last part, which is where its article row belongs, and its list items map
 * one by one. Anything that still does not line up is paired in order as a
 * best effort, so anchors never move backwards.
 */
private fun wholeBlockMap(content: String, segments: List<VideoSegment>): WholeBlockMap {
    val whole = runCatching { parseMarkdown(stripVideoMarkers(content)) }
        .getOrDefault(emptyList())
    val flat = mutableListOf<FlatBlock>()
    var lastTextSegment = -1
    segments.forEachIndexed { segmentIndex, segment ->
        if (segment is VideoSegment.Text) {
            lastTextSegment = segmentIndex
            if (segment.markdown.isNotBlank()) {
                val blocks = runCatching { parseMarkdown(segment.markdown) }
                    .getOrDefault(emptyList())
                blocks.forEachIndexed { blockIndex, block ->
                    flat += FlatBlock(segmentIndex, blockIndex, block)
                }
            }
        }
    }
    val fallback = SegmentBlockAnchor(
        segmentIndex = if (lastTextSegment >= 0) lastTextSegment else 0,
        blockIndex = -1,
    )
    val anchors = MutableList<SegmentBlockAnchor?>(whole.size) { null }
    val bulletItemAnchors = mutableMapOf<Pair<Int, Int>, SegmentBlockAnchor>()

    fun anchorOf(flatBlock: FlatBlock, bulletItemIndex: Int? = null) =
        SegmentBlockAnchor(flatBlock.segmentIndex, flatBlock.blockIndex, bulletItemIndex)

    fun mapListItems(wholeIndex: Int, wholeList: Block.BulletList, parts: List<FlatBlock>) {
        var itemIndex = 0
        parts.forEach { part ->
            val list = part.block as Block.BulletList
            list.items.indices.forEach { localIndex ->
                if (itemIndex < wholeList.items.size) {
                    bulletItemAnchors[wholeIndex to itemIndex] =
                        anchorOf(part, localIndex)
                }
                itemIndex++
            }
        }
    }

    var wholeIndex = 0
    var flatIndex = 0
    while (wholeIndex < whole.size && flatIndex < flat.size) {
        val wholeBlock = whole[wholeIndex]
        val flatBlock = flat[flatIndex]
        val startFlatIndex = flatIndex
        when {
            wholeBlock == flatBlock.block -> {
                anchors[wholeIndex] = anchorOf(flatBlock)
                if (wholeBlock is Block.BulletList) {
                    mapListItems(wholeIndex, wholeBlock, listOf(flatBlock))
                }
                wholeIndex++
                flatIndex++
            }
            // A paragraph split by a media marker: the segment paragraphs
            // are its lines, in order.
            wholeBlock is Block.Paragraph && flatBlock.block is Block.Paragraph &&
                paragraphLines(flatBlock.block) ==
                paragraphLines(wholeBlock).take(paragraphLines(flatBlock.block).size) -> {
                val wholeLines = paragraphLines(wholeBlock)
                var consumed = 0
                var last = flatBlock
                while (flatIndex < flat.size && consumed < wholeLines.size) {
                    val part = flat[flatIndex].block as? Block.Paragraph ?: break
                    val partLines = paragraphLines(part)
                    if (consumed + partLines.size > wholeLines.size ||
                        partLines != wholeLines.subList(consumed, consumed + partLines.size)
                    ) {
                        break
                    }
                    consumed += partLines.size
                    last = flat[flatIndex]
                    flatIndex++
                }
                if (consumed == wholeLines.size) {
                    anchors[wholeIndex] = anchorOf(last)
                    wholeIndex++
                } else {
                    // Not a clean split after all: pair in order.
                    anchors[wholeIndex] = anchorOf(flatBlock)
                    wholeIndex++
                    flatIndex = startFlatIndex + 1
                }
            }
            // A bullet list split by a media marker: the segment lists are
            // its items, in order.
            wholeBlock is Block.BulletList && flatBlock.block is Block.BulletList &&
                flatBlock.block.items ==
                wholeBlock.items.take(flatBlock.block.items.size) -> {
                val parts = mutableListOf<FlatBlock>()
                var consumed = 0
                while (flatIndex < flat.size && consumed < wholeBlock.items.size) {
                    val part = flat[flatIndex].block as? Block.BulletList ?: break
                    if (consumed + part.items.size > wholeBlock.items.size ||
                        part.items !=
                        wholeBlock.items.subList(consumed, consumed + part.items.size)
                    ) {
                        break
                    }
                    parts += flat[flatIndex]
                    consumed += part.items.size
                    flatIndex++
                }
                if (consumed == wholeBlock.items.size && parts.isNotEmpty()) {
                    anchors[wholeIndex] = anchorOf(parts.last())
                    mapListItems(wholeIndex, wholeBlock, parts)
                    wholeIndex++
                } else {
                    anchors[wholeIndex] = anchorOf(flatBlock)
                    mapListItems(wholeIndex, wholeBlock, listOf(flatBlock))
                    wholeIndex++
                    flatIndex = startFlatIndex + 1
                }
            }
            // An extra segment block (for example half of a split details
            // expansion): skip it and keep aligning.
            flat.getOrNull(flatIndex + 1)?.block == wholeBlock -> flatIndex++
            // A whole block with no segment counterpart: leave it unmapped;
            // its article row falls back to the end of the message.
            whole.getOrNull(wholeIndex + 1) == flatBlock.block -> wholeIndex++
            else -> {
                anchors[wholeIndex] = anchorOf(flatBlock)
                wholeIndex++
                flatIndex++
            }
        }
    }
    return WholeBlockMap(anchors, bulletItemAnchors, fallback)
}

private fun paragraphLines(block: Block.Paragraph): List<List<Inline>> =
    splitInlineLines(block.inlines)
