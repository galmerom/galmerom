package com.galmerom.botbekalut.domain

/**
 * «העתק פוסט» / «שתף את כל הפוסט» (1.0.22): the pure content of a copied or
 * shared post — its visible text with links kept as `[text](url)` and marker
 * lines removed, plus the media that belongs to it. The Android side
 * (`ui/PostCopyActions.kt`) turns a [PostCopyPlan] into a multi-item
 * `ClipData` or a share intent; everything here is unit-testable.
 */

/**
 * What to copy/share: [text] (non-file video links already appended),
 * [fileMedia] to attach as `content://` files in order, and [linkUrls], the
 * video links that went into the text instead of a file.
 */
data class PostCopyPlan(
    val text: String,
    val fileMedia: List<MomMedia>,
    val linkUrls: List<String>,
)

/**
 * True when [media] can be attached as a file: any image, or a direct video
 * file. A `.m3u8` playlist is direct for the player but is not a video file
 * worth attaching, so it travels as a link like a YouTube/X page.
 */
fun isPostMediaFile(media: MomMedia): Boolean = when (media.type) {
    "image" -> media.url.isNotBlank()
    "video" -> isDirectVideo(media.url) &&
        !media.url.substringBefore('?').substringBefore('#')
            .lowercase().endsWith(".m3u8")
    else -> false
}

/** Link a non-file video contributes to the text (page link wins). */
fun postMediaLinkUrl(media: MomMedia): String =
    media.pageUrl.ifBlank { media.url }.trim()

fun postMediaMimeType(media: MomMedia): String = mimeForSavedMedia(
    if (media.type == "video") SavedType.VIDEO else SavedType.IMAGE,
    media.url,
)

fun postMediaFileExtension(media: MomMedia): String = extensionForSavedMedia(
    if (media.type == "video") SavedType.VIDEO else SavedType.IMAGE,
    media.url,
)

/**
 * Splits [media] into files and text links. A video that cannot be provided
 * as a file (YouTube, X, a playlist, a page-only link) keeps its link in the
 * text, appended once at the end when the text does not already carry it.
 */
fun postCopyPlan(text: String, media: List<MomMedia>): PostCopyPlan {
    val fileMedia = media.filter { isPostMediaFile(it) }
    val linkUrls = media
        .filter { it.type == "video" && !isPostMediaFile(it) }
        .map { postMediaLinkUrl(it) }
        .filter { it.isNotBlank() }
        .distinct()
    val missingLinks = linkUrls.filter { it !in text }
    val fullText = (listOf(text.trim()) + missingLinks)
        .filter { it.isNotBlank() }
        .joinToString("\n")
    return PostCopyPlan(text = fullText, fileMedia = fileMedia, linkUrls = linkUrls)
}

/** Media of one per-article row: the same assignment as a «לאמא» pick. */
fun postCopyMediaForArticle(message: ChatMessage, article: MomArticle): List<MomMedia> =
    momMediaForArticle(message, article)

/** Media of one per-item feedback row without a «לאמא» article. */
fun postCopyMediaForFeedbackItem(
    message: ChatMessage,
    item: DigestFeedbackItem,
    allItems: List<DigestFeedbackItem>,
): List<MomMedia> {
    val spans = allItems.map {
        ArticleMediaSpan(it.itemKey, it.startBlockIndex, it.endBlockIndex)
    }
    return mediaForSpans(message, spans)[item.itemKey].orEmpty()
}

/** Media of the whole-message row: all message media. */
fun postCopyMediaForWholeMessage(message: ChatMessage): List<MomMedia> =
    wholeMessageMedia(message)

/**
 * Visible text of a markdown post for copy/share: marker lines removed,
 * links kept as `[text](url)` (like «שמור», see `snippetWithLinks`), inline
 * images left to the attached media files.
 */
fun postCopyText(markdown: String): String {
    val blocks = runCatching { parseMarkdown(stripVideoMarkers(markdown)) }
        .getOrDefault(emptyList())
    return blocks.mapNotNull { blockCopyText(it) }
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
        .trim()
}

/** Copy text of one article: its visible text with `[text](url)` links. */
fun postCopyArticleText(message: ChatMessage, article: MomArticle): String =
    articleTextWithMarkdownLinks(message.content, article.text)
        .ifBlank { article.title }

/** Copy text of one feedback item: its visible text with `[text](url)` links. */
fun postCopyFeedbackText(message: ChatMessage, item: DigestFeedbackItem): String =
    articleTextWithMarkdownLinks(message.content, item.text)

/** Copy text of a whole message, including its extended body when present. */
fun postCopyWholeMessageText(message: ChatMessage): String {
    val body = postCopyText(message.content)
    val extra = message.extendedBody?.takeIf { it.isNotBlank() }
        ?.let { postCopyText(it) }
        .orEmpty()
    return listOf(body, extra).filter { it.isNotBlank() }.joinToString("\n\n")
}

/**
 * Article plain text carries links as `label (url)`; rewrite each known
 * label+url pair of the message back to `[label](url)`.
 */
private fun articleTextWithMarkdownLinks(content: String, plainText: String): String {
    var result = stripVideoMarkers(plainText).trim()
    linkLabelPairs(content).forEach { (label, url) ->
        result = result.replace("$label ($url)", "[$label]($url)")
    }
    return result
}

/** Every (label, url) link pair in [markdown], in appearance order. */
private fun linkLabelPairs(markdown: String): List<Pair<String, String>> {
    val pairs = mutableListOf<Pair<String, String>>()
    fun walkInlines(inlines: List<Inline>) {
        inlines.forEach { inline ->
            when (inline) {
                is Inline.Link -> {
                    val label = inlinesToPlain(inline.children).trim()
                    if (label.isNotBlank() && inline.url.isNotBlank() && inline.url != label) {
                        pairs += label to inline.url
                    }
                    walkInlines(inline.children)
                }
                is Inline.Style -> walkInlines(inline.children)
                is Inline.Badge -> walkInlines(inline.children)
                is Inline.Glossary -> walkInlines(inline.term)
                is Inline.EnglishTerm -> walkInlines(inline.term)
                else -> Unit
            }
        }
    }
    fun walkBlocks(blocks: List<Block>) {
        blocks.forEach { block ->
            when (block) {
                is Block.Paragraph -> walkInlines(block.inlines)
                is Block.Heading -> walkInlines(block.inlines)
                is Block.Quote -> walkInlines(block.inlines)
                is Block.Callout -> walkInlines(block.inlines)
                is Block.MutedCaption -> walkInlines(block.inlines)
                is Block.BulletList -> block.items.forEach { walkInlines(it.inlines) }
                is Block.Details -> {
                    walkInlines(block.title)
                    walkBlocks(
                        runCatching { parseMarkdown(block.bodyMarkdown) }
                            .getOrDefault(emptyList()),
                    )
                }
                else -> Unit
            }
        }
    }
    walkBlocks(
        runCatching { parseMarkdown(stripVideoMarkers(markdown)) }
            .getOrDefault(emptyList()),
    )
    return pairs.distinct()
}

private fun blockCopyText(block: Block): String? = when (block) {
    is Block.Paragraph -> inlinesCopyText(block.inlines)
    is Block.Heading -> inlinesCopyText(block.inlines)
    is Block.Quote -> inlinesCopyText(block.inlines)
    is Block.Callout -> inlinesCopyText(block.inlines)
    is Block.MutedCaption -> inlinesCopyText(block.inlines)
    is Block.BulletList -> block.items.mapIndexed { index, item ->
        val marker = item.marker.ifBlank {
            when {
                item.ordered -> "${index + 1}. "
                item.level > 0 -> "◦ "
                else -> "• "
            }
        }
        marker + inlinesCopyText(item.inlines)
    }.joinToString("\n")
    is Block.Details -> listOf(
        inlinesCopyText(block.title),
        postCopyText(block.bodyMarkdown),
    ).filter { it.isNotBlank() }.joinToString("\n")
    is Block.Code -> block.text
    is Block.Table -> block.rows.joinToString("\n") { row ->
        row.joinToString(" | ") { stripGlossarySyntax(it) }
    }
    is Block.Metrics -> block.cells.joinToString("\n") { cell ->
        listOfNotNull(cell.label, cell.value, cell.delta).joinToString(" | ")
    }
    is Block.KeyValue -> block.pairs.joinToString("\n") { (key, value) -> "$key: $value" }
    // Inline images travel as attached media files, not as text.
    is Block.Image, is Block.ImageCarousel, Block.Rule -> null
}

private fun inlinesCopyText(inlines: List<Inline>): String = buildString {
    fun walk(list: List<Inline>) {
        list.forEach { inline ->
            when (inline) {
                is Inline.Text -> append(inline.value)
                is Inline.Code -> append(inline.value)
                Inline.LineBreak -> append('\n')
                is Inline.Style -> walk(inline.children)
                is Inline.Link -> {
                    val label = inlinesCopyText(inline.children).trim()
                    when {
                        label.isBlank() -> append(inline.url)
                        inline.url.isBlank() || inline.url == label -> append(label)
                        else -> append('[').append(label).append("](")
                            .append(inline.url).append(')')
                    }
                }
                is Inline.Badge -> walk(inline.children)
                is Inline.ProgressInline -> append(inline.label)
                is Inline.RatingInline -> append("${inline.score}/${inline.outOf}")
                is Inline.CopyInline -> append(inline.text)
                is Inline.Glossary -> walk(inline.term)
                is Inline.EnglishTerm -> walk(inline.term)
            }
        }
    }
    walk(inlines)
}
