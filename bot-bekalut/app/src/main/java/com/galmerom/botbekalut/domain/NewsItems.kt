package com.galmerom.botbekalut.domain

/**
 * One news item inside a message: the blocks from its title block up to (but not
 * including) the next item title, a `---` separator, or the end of the message.
 * [endBlockIndex] is exclusive. Blocks before the first item (message title, date)
 * and blocks after a `---` separator that have no title of their own belong to no item.
 */
data class NewsItem(
    val startBlockIndex: Int,
    val endBlockIndex: Int,
    val blocks: List<Block>,
) {
    operator fun contains(blockIndex: Int): Boolean = blockIndex in startBlockIndex until endBlockIndex
}

/**
 * Splits parsed markdown [blocks] into news items. An item starts at a heading block
 * (`#` to `######`) or at a paragraph whose first line is a bold title, optionally
 * followed by a badge such as `{תג-כחול}...{/תג-כחול}`. A `---` rule closes the
 * current item and is not part of either item. A message with no item starts
 * returns an empty list, so a long press there keeps manual text selection.
 */
fun splitNewsItems(blocks: List<Block>): List<NewsItem> {
    val items = mutableListOf<NewsItem>()
    var start: Int? = null
    fun close(endExclusive: Int) {
        val from = start ?: return
        if (endExclusive > from) {
            items += NewsItem(from, endExclusive, blocks.subList(from, endExclusive).toList())
        }
        start = null
    }
    blocks.forEachIndexed { index, block ->
        when {
            block is Block.Rule -> close(index)
            isNewsItemStart(block) -> {
                close(index)
                start = index
            }
            else -> Unit
        }
    }
    close(blocks.size)
    return items
}

fun isNewsItemStart(block: Block): Boolean = when (block) {
    is Block.Heading -> true
    is Block.Paragraph -> isBoldTitleLine(block.inlines)
    else -> false
}

/**
 * True when the first line of [inlines] is a bold title line: a bold span, optionally
 * preceded/followed by badges and punctuation only. A paragraph that merely starts
 * with a bold phrase and continues with regular text on the same line is not a title.
 */
fun isBoldTitleLine(inlines: List<Inline>): Boolean {
    val firstLine = inlines.takeWhile { it !is Inline.LineBreak }
    val meaningful = firstLine.filterNot { it is Inline.Text && it.value.isBlank() }
    val afterLeadingBadges = meaningful.dropWhile { it is Inline.Badge }
    val title = afterLeadingBadges.firstOrNull() ?: return false
    if (!isBoldInline(title) || inlinesPlainText(listOf(title), includeLinkUrls = false).isBlank()) {
        return false
    }
    return afterLeadingBadges.drop(1).all { inline ->
        when (inline) {
            is Inline.Badge -> true
            is Inline.Style -> isBoldInline(inline)
            is Inline.Text -> inline.value.all { char ->
                char.isWhitespace() || char in ":：-–—·|()[]\"'״׳"
            }
            else -> false
        }
    }
}

private fun isBoldInline(inline: Inline): Boolean {
    if (inline !is Inline.Style) return false
    if (inline.bold) return true
    // A color/muted wrapper around a single bold span, e.g. {כחול}**כותרת**{/כחול}.
    val meaningful = inline.children.filterNot { it is Inline.Text && it.value.isBlank() }
    return meaningful.size == 1 && isBoldInline(meaningful.single())
}

/**
 * Plain text of a news item, for «העתק» and «שיתוף» ([includeLinkUrls] keeps each link
 * as `label (url)`) and as the input to `selectionSnippet` for «שמור»
 * ([includeLinkUrls] = false keeps only the labels, so the snippet path can rewrite
 * each link as `[label](url)`).
 */
fun newsItemPlainText(blocks: List<Block>, includeLinkUrls: Boolean): String =
    blocks.mapNotNull { block ->
        blockPlainText(block, includeLinkUrls).takeIf { it.isNotBlank() }
    }.joinToString("\n\n").trim()

private fun blockPlainText(block: Block, includeLinkUrls: Boolean): String = when (block) {
    is Block.Paragraph -> inlinesPlainText(block.inlines, includeLinkUrls)
    is Block.Heading -> inlinesPlainText(block.inlines, includeLinkUrls)
    is Block.Quote -> inlinesPlainText(block.inlines, includeLinkUrls)
    is Block.Callout -> inlinesPlainText(block.inlines, includeLinkUrls)
    is Block.MutedCaption -> inlinesPlainText(block.inlines, includeLinkUrls)
    is Block.BulletList -> block.items.mapIndexed { index, item ->
        val marker = item.marker.ifBlank {
            if (item.ordered) "${index + 1}. " else if (item.level > 0) "◦ " else "• "
        }
        marker + inlinesPlainText(item.inlines, includeLinkUrls)
    }.joinToString("\n")
    is Block.Details -> listOf(
        inlinesPlainText(block.title, includeLinkUrls),
        stripGlossarySyntax(block.bodyMarkdown),
    ).filter { it.isNotBlank() }.joinToString("\n")
    is Block.Code -> block.text
    is Block.Table -> block.rows.joinToString("\n") { row -> row.joinToString("\t") { stripGlossarySyntax(it) } }
    is Block.Image -> when {
        block.alt.isBlank() -> block.url
        includeLinkUrls && block.url.isNotBlank() -> "${block.alt} (${block.url})"
        else -> block.alt
    }
    is Block.ImageCarousel -> block.images.joinToString("\n") { (alt, url) ->
        when {
            alt.isBlank() -> url
            includeLinkUrls && url.isNotBlank() -> "$alt ($url)"
            else -> alt
        }
    }
    is Block.Metrics -> block.cells.joinToString("\n") { cell ->
        listOf(cell.label, cell.value, cell.delta).filterNotNull()
            .filter { it.isNotBlank() }.joinToString(" | ")
    }
    is Block.KeyValue -> block.pairs.joinToString("\n") { (key, value) -> "$key: $value" }
    Block.Rule -> "---"
}

private fun inlinesPlainText(inlines: List<Inline>, includeLinkUrls: Boolean): String =
    buildString {
        inlines.forEach { inline ->
            when (inline) {
                is Inline.Text -> append(inline.value)
                is Inline.Code -> append(inline.value)
                Inline.LineBreak -> append('\n')
                is Inline.Style -> append(inlinesPlainText(inline.children, includeLinkUrls))
                is Inline.Badge -> append(inlinesPlainText(inline.children, includeLinkUrls))
                is Inline.Link -> {
                    val label = inlinesPlainText(inline.children, includeLinkUrls)
                    append(label)
                    if (includeLinkUrls && inline.url.isNotBlank() && inline.url != label) {
                        append(" (")
                        append(inline.url)
                        append(')')
                    }
                }
                is Inline.ProgressInline -> append(inline.label)
                is Inline.RatingInline -> append("${inline.score}/${inline.outOf}")
                is Inline.CopyInline -> append(inline.text)
                is Inline.Glossary -> append(inlinesPlainText(inline.term, includeLinkUrls))
                is Inline.EnglishTerm -> append(inlinesPlainText(inline.term, includeLinkUrls))
            }
        }
    }
