package com.galmerom.botbekalut.domain

/**
 * «לאמא» article picks (1.0.14): Gal marks single articles in `koreh` (קורא)
 * digests for later batch delivery. Picks live in Firestore `bb_mom_picks`;
 * a delivery CLI later flips `pending` to `sent` (and stamps `sent_at`).
 * Everything here is pure so segmentation, visibility, toggle and field
 * mapping are unit-testable without Compose or Firestore.
 */
const val MOM_PICKS_COLLECTION = "bb_mom_picks"

/** The `botId` published for קורא. Note the spelling with `h`. */
const val KOREH_BOT_ID = "koreh"

const val MOM_PICK_STATUS_PENDING = "pending"
const val MOM_PICK_STATUS_SENT = "sent"

/** Item key of a whole single-article message, same as the feedback key. */
const val MOM_PICK_ITEM_KEY_MESSAGE = FEEDBACK_ITEM_KEY_MESSAGE

fun momBulletItemKey(bulletIndex: Int): String = "bullet_$bulletIndex"

/**
 * Strict Gal check for «לאמא» (1.0.15): only the signed-in email that
 * explicitly equals Gal's [ALLOWED_EMAIL] counts (trimmed, case-insensitive,
 * like [isAllowedSignInEmail]). `null`, blank and unrecognized emails never
 * count as Gal — unlike [ownerKeyForEmail], which maps every email that is
 * not Rina's or Shahar's to [GAL_OWNER_KEY] and must not decide this.
 */
fun isGalEmail(email: String?): Boolean {
    val normalized = email?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    return normalized.equals(ALLOWED_EMAIL, ignoreCase = true)
}

/** The «לאמא» button exists only for Gal's exact email and only on `koreh`. */
fun momButtonVisibleForEmail(email: String?, botId: String?): Boolean =
    isGalEmail(email) && botId == KOREH_BOT_ID

enum class MomPickStatus(val wire: String) {
    Pending(MOM_PICK_STATUS_PENDING),
    Sent(MOM_PICK_STATUS_SENT),
    ;

    companion object {
        fun fromWire(raw: String?): MomPickStatus? = when (raw?.trim()?.lowercase()) {
            MOM_PICK_STATUS_PENDING -> Pending
            MOM_PICK_STATUS_SENT -> Sent
            else -> null
        }
    }
}

/**
 * UI state values for a pick. The Firestore `status` stays
 * `pending`/`sent`; a «לאמא, פתוח» pick (1.1.6) adds the separate
 * boolean field `expanded: true`, mirrored in the UI state by the
 * `+expanded` suffix so the existing status map keeps one string.
 */
const val MOM_PICK_EXPANDED_SUFFIX = "+expanded"

fun momPickStateWire(status: MomPickStatus, expanded: Boolean): String =
    status.wire + if (expanded) MOM_PICK_EXPANDED_SUFFIX else ""

fun momPickStatusFromState(state: String?): MomPickStatus? =
    MomPickStatus.fromWire(state?.removeSuffix(MOM_PICK_EXPANDED_SUFFIX))

fun momPickExpandedFromState(state: String?): Boolean =
    state?.trim()?.lowercase()?.endsWith(MOM_PICK_EXPANDED_SUFFIX) == true

sealed interface MomPickMutation {
    /** Create/overwrite the document as pending, with the expanded flag. */
    data class WritePending(val expanded: Boolean = false) : MomPickMutation

    /** Selected and still pending: delete the document. */
    data object Delete : MomPickMutation

    /** Already sent: show as selected but inactive; never delete or rewrite. */
    data object AlreadySent : MomPickMutation
}

/**
 * Tap ([expanded] = false) toggles as before, for both marks. A
 * two-second hold ([expanded] = true, R161-20/R161-21) marks
 * «לאמא, פתוח»: from unselected it creates an expanded pick, and on an
 * existing pending pick it only upgrades it to `expanded: true`
 * without cancelling. A sent pick stays inactive either way.
 */
fun momPickMutation(currentStatus: String?, expanded: Boolean = false): MomPickMutation =
    when (momPickStatusFromState(currentStatus)) {
        null -> MomPickMutation.WritePending(expanded)
        MomPickStatus.Pending ->
            if (expanded) MomPickMutation.WritePending(expanded = true)
            else MomPickMutation.Delete
        MomPickStatus.Sent -> MomPickMutation.AlreadySent
    }

/** UI status after a tap/hold, before the Firestore write lands. */
fun nextMomPickStatus(currentStatus: String?, expanded: Boolean = false): String? =
    when (val mutation = momPickMutation(currentStatus, expanded)) {
        is MomPickMutation.WritePending ->
            momPickStateWire(MomPickStatus.Pending, mutation.expanded)
        MomPickMutation.Delete -> null
        MomPickMutation.AlreadySent ->
            momPickStateWire(MomPickStatus.Sent, momPickExpandedFromState(currentStatus))
    }

/** Deterministic document id, same pattern as [feedbackDocId]. */
fun momPickDocId(owner: String, messageId: String, itemKey: String): String =
    "${owner}_${messageId}_${itemKey}"

/** In-memory state key, same shape as the feedback map key. */
fun momPickMapKey(messageId: String, itemKey: String): String =
    feedbackMapKey(messageId, itemKey)

/**
 * One stored media item of a pick (also reused as the media item of a
 * copied/shared post). [alt] is the image alt text; the video-only fields
 * ([thumbUrl], [name], [pageUrl], [driveId]) are stored as `thumb_url`,
 * `name`, `page_url` and `drive_id` (see [momPickWriteFields]). All fields
 * after [url] are optional, so existing callers keep compiling.
 */
data class MomMedia(
    /** `image` or `video`. */
    val type: String,
    val url: String,
    val alt: String = "",
    val thumbUrl: String = "",
    val name: String = "",
    val pageUrl: String = "",
    val driveId: String = "",
)

/**
 * One article that can be marked «לאמא». [startBlockIndex]/[endBlockIndex]
 * (exclusive) locate it in the parsed markdown blocks of its text segment, so
 * the action row can be drawn directly below it (below its `:::details`
 * expansion when it has one). [bulletItemIndex] is set only when the article
 * is one item inside a [Block.BulletList] block; [endBulletItemIndex] is the
 * last list item that belongs to the article (its last sub-bullet, or the
 * article item itself when it has none), so the row anchors at the very end
 * of the article and never right after its opening line.
 */
data class MomArticle(
    val itemKey: String,
    val title: String,
    val text: String,
    val links: List<String>,
    val source: String,
    val startBlockIndex: Int,
    val endBlockIndex: Int,
    val bulletItemIndex: Int? = null,
    val endBulletItemIndex: Int? = null,
    val media: List<MomMedia> = emptyList(),
)

enum class MomArticleLayoutKind {
    /** Per-bullet articles (`bullet_<n>`); replaces the source-section thumbs. */
    BulletDigest,

    /** Bold-title / `:::details` items (`item_<index>`), as in feedback. */
    PerItem,

    /** No recognizable articles: one button for the whole message (`msg`). */
    WholeMessage,
}

data class MomArticleLayout(
    val kind: MomArticleLayoutKind,
    val articles: List<MomArticle>,
)

/**
 * Segments one markdown text into «לאמא» articles.
 *
 * A digest of top-level bullets (`•` lines, or level-0 list items) is split
 * per bullet: the bold source line above a run of bullets is the section
 * label, not an article, and a `:::details` block directly after a bullet
 * belongs to that bullet. A lone bullet with no source line is not treated
 * as a digest. Without bullets, the existing feedback items (bold-title or
 * `:::details` items) are the articles; with neither, the whole text is one
 * article. [bulletOffset]/[itemOffset] keep keys stable across the text
 * segments of a message split by video markers.
 */
fun momArticleLayout(
    markdown: String,
    wholeMessageText: String = markdown,
    bulletOffset: Int = 0,
    itemOffset: Int = 0,
): MomArticleLayout {
    val blocks = runCatching { parseMarkdown(markdown) }.getOrDefault(emptyList())
    val bullets = korehBulletArticles(blocks, bulletOffset)
    if (bullets.size >= 2 || (bullets.size == 1 && bullets.single().source.isNotBlank())) {
        return MomArticleLayout(MomArticleLayoutKind.BulletDigest, bullets)
    }
    val feedback = markdownFeedbackLayout(markdown, wholeMessageText)
    if (feedback.kind == FeedbackLayoutKind.PerItem) {
        return MomArticleLayout(
            kind = MomArticleLayoutKind.PerItem,
            articles = feedback.items.map { item ->
                val itemBlocks = blocks.subList(
                    item.startBlockIndex.coerceIn(0, blocks.size),
                    item.endBlockIndex.coerceIn(0, blocks.size),
                )
                MomArticle(
                    itemKey = feedbackItemKey(itemOffset + item.index),
                    title = articleTitleForBlocks(itemBlocks),
                    text = item.text,
                    links = extractArticleLinks(item.text),
                    source = "",
                    startBlockIndex = item.startBlockIndex,
                    endBlockIndex = item.endBlockIndex,
                    media = mediaInBlocks(itemBlocks),
                )
            },
        )
    }
    val text = feedback.wholeMessageText.trim()
    return MomArticleLayout(
        kind = MomArticleLayoutKind.WholeMessage,
        articles = listOf(
            MomArticle(
                itemKey = MOM_PICK_ITEM_KEY_MESSAGE,
                title = articleTitleForBlocks(blocks),
                text = text,
                links = extractArticleLinks(text),
                source = "",
                startBlockIndex = 0,
                endBlockIndex = blocks.size,
                media = mediaInBlocks(blocks),
            ),
        ),
    )
}

/** Article layout of a whole message, with the same whole-text as feedback. */
fun momArticleLayoutForMessage(message: ChatMessage): MomArticleLayout {
    val visible = stripVideoMarkers(message.content)
    val feedback = messageFeedbackLayout(message)
    return momArticleLayout(visible, wholeMessageText = feedback.wholeMessageText)
}

/**
 * Per-bullet articles of a `koreh` digest. In the published format the bold
 * source line and the first bullet share one paragraph (no blank line
 * between them), later bullets are their own paragraphs, and a
 * `:::details` expansion directly follows its bullet.
 *
 * Everything that belongs to a top-level bullet stays part of its article
 * (1.0.15): indented sub-bullets (deeper indentation than the article's own
 * bullet, including an indented list after a top-level `•` paragraph line),
 * indented or wrapped continuation lines, a trailing link-only line or
 * paragraph (for example `[לפוסט](...)`) directly after the article, and a
 * `:::details` block. The article anchor ([MomArticle.endBlockIndex] /
 * [MomArticle.endBulletItemIndex]) therefore sits at the very end of the
 * full article, and sub-bullets never become articles or consume a
 * `bullet_<n>` key. A following top-level bullet, bold source line, heading
 * or other block ends the article.
 */
fun korehBulletArticles(blocks: List<Block>, bulletOffset: Int = 0): List<MomArticle> {
    val articles = mutableListOf<MomArticle>()
    var source = ""
    var bulletIndex = bulletOffset
    // True while the last article may still collect trailing parts.
    var open = false
    // Indentation of the open article's own bullet; deeper items are its
    // sub-bullets. A `•` paragraph bullet sits at indentation 0.
    var openBaseIndent = 0

    fun addArticle(
        title: String,
        text: String,
        blockIndex: Int,
        bulletItemIndex: Int? = null,
        baseIndent: Int = 0,
    ) {
        val cleanText = text.trim()
        articles += MomArticle(
            itemKey = momBulletItemKey(bulletIndex++),
            title = title,
            text = cleanText,
            links = extractArticleLinks(cleanText),
            source = source,
            startBlockIndex = blockIndex,
            endBlockIndex = blockIndex + 1,
            bulletItemIndex = bulletItemIndex,
            endBulletItemIndex = bulletItemIndex,
        )
        open = true
        openBaseIndent = baseIndent
    }

    fun appendToLastArticle(
        extra: String,
        endBlockIndex: Int,
        endBulletItemIndex: Int? = null,
    ) {
        val last = articles.lastOrNull() ?: return
        val text = listOf(last.text, extra.trim())
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        articles[articles.lastIndex] = last.copy(
            text = text,
            links = extractArticleLinks(text),
            endBlockIndex = endBlockIndex,
            endBulletItemIndex = endBulletItemIndex ?: last.endBulletItemIndex,
        )
    }

    // The last article is open and touches this block: it ends right before
    // it, or it already extends into it (same paragraph / same list).
    fun canAppend(blockIndex: Int): Boolean {
        val last = articles.lastOrNull() ?: return false
        return open &&
            (last.endBlockIndex == blockIndex || last.endBlockIndex == blockIndex + 1)
    }

    blocks.forEachIndexed { blockIndex, block ->
        when (block) {
            is Block.Paragraph -> {
                val lines = splitInlineLines(block.inlines)
                lines.forEachIndexed { lineIndex, line ->
                    val plain = inlinesToPlain(line)
                    when {
                        // A `•` line that is only a link is the trailing
                        // link of the article above it, not a new article.
                        isBulletLine(line) && isLinkOnlyLine(line) &&
                            canAppend(blockIndex) ->
                            appendToLastArticle(bulletLinePlainText(line), blockIndex + 1)
                        isBulletLine(line) -> addArticle(
                            title = bulletTitle(line),
                            text = bulletLinePlainText(line),
                            blockIndex = blockIndex,
                        )
                        // A bold title line that introduces bullets (later
                        // in this paragraph or in the next block) is the
                        // source label, and it ends the article above it.
                        isBoldTitleLine(line) &&
                            (lines.drop(lineIndex + 1).any { isBulletLine(it) } ||
                                nextBlockHasBullets(blocks, blockIndex)) -> {
                            source = plain.trim()
                            open = false
                        }
                        // Trailing link-only line/paragraph of the article.
                        isLinkOnlyLine(line) && canAppend(blockIndex) ->
                            appendToLastArticle(plain, blockIndex + 1)
                        // Wrapped continuation in the article's paragraph,
                        // or an indented continuation paragraph after it.
                        canAppend(blockIndex) &&
                            isArticleContinuationLine(
                                plain,
                                articles.last(),
                                blockIndex,
                                lineIndex,
                            ) ->
                            appendToLastArticle(plain, blockIndex + 1)
                        else -> open = false
                    }
                }
            }
            is Block.BulletList -> {
                block.items.forEachIndexed { itemIndex, item ->
                    val plain = inlinesToPlain(item.inlines).trim()
                    when {
                        // Sub-bullet: indented deeper than the article's
                        // own bullet. This covers level >= 1 items in the
                        // article's list and an indented list (even a
                        // one-space indent, level 0) after a `•` article.
                        canAppend(blockIndex) && item.indent > openBaseIndent ->
                            appendToLastArticle(
                                "◦ $plain",
                                blockIndex + 1,
                                endBulletItemIndex = itemIndex,
                            )
                        // A top-level item that is only a link is the
                        // trailing link of the article above it.
                        canAppend(blockIndex) && isLinkOnlyParagraph(item.inlines) ->
                            appendToLastArticle(
                                plain,
                                blockIndex + 1,
                                endBulletItemIndex = itemIndex,
                            )
                        item.level == 0 -> addArticle(
                            title = bulletTitle(item.inlines),
                            text = plain,
                            blockIndex = blockIndex,
                            bulletItemIndex = itemIndex,
                            baseIndent = item.indent,
                        )
                        // Orphan sub-bullet with no article above it: never
                        // an article of its own, and it consumes no key.
                        else -> open = false
                    }
                }
            }
            is Block.Details -> {
                val last = articles.lastOrNull()
                if (open && last != null && last.endBlockIndex == blockIndex) {
                    val title = inlinesToPlain(block.title).trim()
                    val body = detailsBodyPlainText(block.bodyMarkdown)
                    appendToLastArticle(
                        listOf(title, body).filter { it.isNotBlank() }.joinToString("\n"),
                        blockIndex + 1,
                    )
                } else {
                    open = false
                }
            }
            is Block.Heading -> {
                if (nextBlockHasBullets(blocks, blockIndex)) {
                    source = inlinesToPlain(block.inlines).trim()
                }
                open = false
            }
            else -> open = false
        }
    }
    return articles
}

/**
 * A plain line that continues the open article: a wrapped line inside the
 * article's own paragraph, or an indented line in the paragraph directly
 * after the article. A plain paragraph of its own does not continue it.
 */
private fun isArticleContinuationLine(
    plain: String,
    article: MomArticle,
    blockIndex: Int,
    lineIndex: Int,
): Boolean = when (article.endBlockIndex) {
    blockIndex -> plain.startsWith("  ") || plain.startsWith("\t")
    blockIndex + 1 -> lineIndex > 0
    else -> false
}

/** True when [line] is only links plus separators (a trailing link line). */
private fun isLinkOnlyLine(line: List<Inline>): Boolean {
    val meaningful = line.filter { it !is Inline.LineBreak }
    if (meaningful.none { containsLink(it) }) return false
    return meaningful.all { isLinkOnlyInline(it) }
}

private fun containsLink(inline: Inline): Boolean = when (inline) {
    is Inline.Link -> true
    is Inline.Style -> inline.children.any { containsLink(it) }
    is Inline.Glossary -> inline.term.any { containsLink(it) }
    is Inline.EnglishTerm -> inline.term.any { containsLink(it) }
    else -> false
}

private fun isLinkOnlyInline(inline: Inline): Boolean = when (inline) {
    is Inline.Link -> true
    is Inline.Style -> inline.children.all { isLinkOnlyInline(it) }
    is Inline.Glossary -> false
    is Inline.EnglishTerm -> false
    is Inline.Text -> inline.value.all { char ->
        char.isWhitespace() || char in "·|,•◦-–—"
    }
    else -> false
}

private fun nextBlockHasBullets(blocks: List<Block>, blockIndex: Int): Boolean =
    when (val next = blocks.getOrNull(blockIndex + 1)) {
        is Block.Paragraph -> splitInlineLines(next.inlines).any { isBulletLine(it) }
        is Block.BulletList -> next.items.any { it.level == 0 }
        else -> false
    }

private fun isBulletLine(line: List<Inline>): Boolean =
    inlinesToPlain(line).trimStart().startsWith("•")

private fun bulletLinePlainText(line: List<Inline>): String =
    inlinesToPlain(line).trim().removePrefix("•").trim()

/** The bold lead of a bullet (`**חניה לגמלאים:** ...`), without the colon. */
private fun bulletTitle(inlines: List<Inline>): String {
    val bold = inlines.firstOrNull { it is Inline.Style && it.bold }
        ?: inlines.firstOrNull { it is Inline.Style }
        ?: return ""
    return inlinesToPlain(listOf(bold)).trim()
        .removePrefix("•").trim()
        .removeSuffix(":").removeSuffix("：").trim()
}

/** Heading / bold-title / details title of an item, or empty when it has none. */
private fun articleTitleForBlocks(blocks: List<Block>): String {
    for (block in blocks) {
        when (block) {
            is Block.Heading -> return inlinesToPlain(block.inlines).trim()
            is Block.Paragraph -> if (isBoldTitleLine(block.inlines)) {
                val firstLine = splitInlineLines(block.inlines).firstOrNull().orEmpty()
                return inlinesToPlain(firstLine).trim()
                    .removeSuffix(":").removeSuffix("：").trim()
            }
            is Block.Details -> return inlinesToPlain(block.title).trim()
            else -> Unit
        }
    }
    return ""
}

private fun detailsBodyPlainText(bodyMarkdown: String): String {
    val blocks = runCatching { parseMarkdown(bodyMarkdown) }.getOrDefault(emptyList())
    return newsItemPlainText(blocks, includeLinkUrls = true)
        .ifBlank { bodyMarkdown.trim() }
}

private fun mediaInBlocks(blocks: List<Block>): List<MomMedia> = buildList {
    blocks.forEach { block ->
        when (block) {
            is Block.Image -> if (block.url.isNotBlank()) {
                add(MomMedia(type = "image", url = block.url, alt = block.alt))
            }
            is Block.ImageCarousel -> block.images.forEach { (alt, url) ->
                if (url.isNotBlank()) add(MomMedia(type = "image", url = url, alt = alt))
            }
            else -> Unit
        }
    }
}

/**
 * Media assignment of a whole message to its articles (1.0.22).
 *
 * Until 1.0.21 a per-article pick was stored with `"media": []`: the layout
 * is built from the marker-stripped content, so the `<!--IMG:n-->` /
 * `<!--VIDEO:n-->` lines that place an article's media in קורא digests were
 * gone before segmentation. The assignment below works on the original
 * [ChatMessage.content] with its marker lines, using the same article
 * boundaries as [momArticleLayoutForMessage] (the articles' block spans in
 * the marker-stripped content), so the media stored with a pick is the media
 * drawn with that article in the feed:
 *
 * - a marker inside an article's span (for example between the bullet text
 *   and its `:::details` expansion, which the feed draws below the image)
 *   belongs to that article;
 * - a marker directly after an article (after its text, sub-bullets,
 *   trailing link line and `:::details` expansion) belongs to that article —
 *   this is the קורא digest format, one marker after each bullet;
 * - a marker before the first article, or directly before an article under
 *   its section/source heading line, belongs to the article that follows it.
 *
 * A marker between two articles is both "after" the first and "before" the
 * second; the digest format puts it after its own article, so the after
 * rule wins there (the before rule applies where it is unambiguous: before
 * the first article and under a section heading). The number in `item_key`
 * is never used: marker numbers are 1-based into [ChatMessage.images] /
 * [ChatMessage.videos] only.
 *
 * A poster image (an `<!--IMG:n-->` just before a `<!--VIDEO:m-->`, merged
 * by `splitByVideoMarkers`) is not a separate image; it becomes the video's
 * `thumb_url` when the video has no `thumbUrl`. Inline markdown images keep
 * belonging to the article whose span holds them. Images and videos with no
 * marker are drawn after the text, so they belong to the last article (only
 * when not already assigned elsewhere; nothing is duplicated across
 * articles). Media is ordered by appearance in the message and deduped by
 * type+url.
 */

/** Block span of one article/feedback item, for media assignment. */
internal data class ArticleMediaSpan(
    val itemKey: String,
    val startBlockIndex: Int,
    val endBlockIndex: Int,
    val bulletItemIndex: Int? = null,
    val endBulletItemIndex: Int? = null,
) {
    /** (block, sub-position) where the article starts. */
    val startPos: Pair<Int, Int> get() = startBlockIndex to (bulletItemIndex ?: 0)

    /** (block, sub-position) just after the article's last part. */
    val endPos: Pair<Int, Int>
        get() = if (bulletItemIndex != null && endBlockIndex == startBlockIndex + 1) {
            startBlockIndex to ((endBulletItemIndex ?: bulletItemIndex) + 1)
        } else {
            endBlockIndex to 0
        }
}

internal fun MomArticle.mediaSpan(): ArticleMediaSpan = ArticleMediaSpan(
    itemKey = itemKey,
    startBlockIndex = startBlockIndex,
    endBlockIndex = endBlockIndex,
    bulletItemIndex = bulletItemIndex,
    endBulletItemIndex = endBulletItemIndex,
)

private data class PositionedMedia(
    val media: MomMedia,
    /** (block, sub-position) in the marker-stripped content; MAX = after the text. */
    val pos: Pair<Int, Int>,
    val seq: Int,
)

private fun comparePos(a: Pair<Int, Int>, b: Pair<Int, Int>): Int =
    if (a.first != b.first) a.first.compareTo(b.first) else a.second.compareTo(b.second)

private val momImageMarker = Regex("""^\s*<!--IMG:(\d+)-->\s*$""")
private val momVideoMarker = Regex("""^\s*<!--VIDEO:(\d+)-->\s*$""")

private fun imageMomMedia(image: ChatImage): MomMedia? =
    image.url.takeIf { it.isNotBlank() }?.let {
        MomMedia(type = "image", url = it, alt = image.alt)
    }

private fun videoMomMedia(video: ChatVideo, poster: ChatImage? = null): MomMedia? {
    val url = video.url.ifBlank { video.pageUrl }
    if (url.isBlank() && video.driveId.isBlank()) return null
    return MomMedia(
        type = "video",
        url = url,
        thumbUrl = video.thumbUrl.ifBlank { poster?.url.orEmpty() },
        name = video.name,
        pageUrl = video.pageUrl,
        driveId = video.driveId,
    )
}

/**
 * Where a marker line sits in the marker-stripped blocks: the (block,
 * sub-position) boundary just before it. A marker that splits a paragraph or
 * a bullet list in two sits inside that block, after the lines/items before
 * it; any other marker sits between two blocks.
 */
private fun markerPosition(
    linesBefore: List<String>,
    wholeBlocks: List<Block>,
): Pair<Int, Int> {
    val visibleBefore = linesBefore.filterNot {
        momImageMarker.matches(it) || momVideoMarker.matches(it)
    }
    val prefixBlocks = runCatching { parseMarkdown(visibleBefore.joinToString("\n")) }
        .getOrDefault(emptyList())
    if (prefixBlocks.isEmpty()) return 0 to 0
    if (prefixBlocks == wholeBlocks.take(prefixBlocks.size)) {
        return prefixBlocks.size to 0
    }
    val partialIndex = prefixBlocks.size - 1
    if (partialIndex in wholeBlocks.indices &&
        prefixBlocks.dropLast(1) == wholeBlocks.take(partialIndex)
    ) {
        val sub = when (val partial = prefixBlocks.last()) {
            is Block.Paragraph -> splitInlineLines(partial.inlines).size
            is Block.BulletList -> partial.items.size
            else -> 1
        }
        return partialIndex to sub
    }
    return prefixBlocks.size.coerceAtMost(wholeBlocks.size) to 0
}

/** True for a heading line or a bold-only section/source label line. */
private fun isSectionHeadingLine(line: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.startsWith("#")) return true
    return trimmed.length > 4 && trimmed.startsWith("**") && trimmed.endsWith("**") &&
        !trimmed.drop(2).dropLast(2).contains("**")
}

/** True for a line that starts an article: a bullet, a heading, a bold title. */
private fun isArticleStartLine(line: String): Boolean {
    val trimmed = line.trimStart()
    return trimmed.startsWith("•") || trimmed.startsWith("#") ||
        trimmed.startsWith("**") || trimmed.startsWith("- **")
}

/**
 * The article a media item at [pos] belongs to. [prevLine]/[nextLine] are
 * the nearest non-blank visible lines around a marker (null for inline or
 * unmarked media, which is assigned by position only).
 */
private fun spanForMediaPosition(
    spans: List<ArticleMediaSpan>,
    pos: Pair<Int, Int>,
    prevLine: String?,
    nextLine: String?,
): ArticleMediaSpan? {
    if (spans.isEmpty()) return null
    if (spans.size == 1) return spans.single()
    // Directly before an article, under its section/source heading: the
    // heading already belongs to the following article, so its media does.
    if (prevLine != null && nextLine != null &&
        isSectionHeadingLine(prevLine) && isArticleStartLine(nextLine)
    ) {
        // The following article can start earlier in the same block than the
        // marker's sub-position (heading and next bullet share a paragraph),
        // so pick the first article that has not already ended before it.
        spans.firstOrNull { comparePos(it.endPos, pos) > 0 }?.let { return it }
    }
    // Inside an article's span (bullet text … marker … :::details).
    // Strictly inside: a marker exactly at an article's start boundary is
    // directly after the previous article, not inside this one.
    val inside = spans.filter {
        comparePos(it.startPos, pos) < 0 && comparePos(pos, it.endPos) < 0
    }
    if (inside.isNotEmpty()) {
        return inside.maxWithOrNull { a, b -> comparePos(a.startPos, b.startPos) }
    }
    // Directly after an article: the last article that ended at or before it.
    val after = spans.filter { comparePos(it.endPos, pos) <= 0 }
    if (after.isNotEmpty()) {
        return after.maxWithOrNull { a, b -> comparePos(a.endPos, b.endPos) }
    }
    // Before the first article.
    return spans.first()
}

/**
 * Every media item of [message] in appearance order, each with the span it
 * belongs to (null span only when [spans] is empty). [wholeMessage] assigns
 * everything to the single span.
 */
private fun assignedMedia(
    message: ChatMessage,
    spans: List<ArticleMediaSpan>,
): List<Pair<ArticleMediaSpan?, MomMedia>> {
    val wholeBlocks = runCatching { parseMarkdown(stripVideoMarkers(message.content)) }
        .getOrDefault(emptyList())
    val lines = message.content.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val positioned = mutableListOf<Pair<ArticleMediaSpan?, PositionedMedia>>()
    var seq = 0
    val usedImageIndexes = mutableSetOf<Int>()
    val usedVideoIndexes = mutableSetOf<Int>()

    fun add(
        media: MomMedia?,
        pos: Pair<Int, Int>,
        prevLine: String? = null,
        nextLine: String? = null,
        forceLast: Boolean = false,
    ) {
        if (media == null) return
        val span = if (forceLast) {
            spans.lastOrNull()
        } else {
            spanForMediaPosition(spans, pos, prevLine, nextLine)
        }
        positioned += span to PositionedMedia(media, pos, seq++)
    }

    fun visibleLineBefore(index: Int): String? =
        (index - 1 downTo 0).firstNotNullOfOrNull { i ->
            lines[i].takeIf {
                it.isNotBlank() && !momImageMarker.matches(it) && !momVideoMarker.matches(it)
            }
        }

    fun visibleLineAfter(index: Int): String? =
        (index + 1 until lines.size).firstNotNullOfOrNull { i ->
            lines[i].takeIf {
                it.isNotBlank() && !momImageMarker.matches(it) && !momVideoMarker.matches(it)
            }
        }

    // Marker media, in content order. An IMG marker whose next non-blank
    // line is a VIDEO marker is that video's poster (splitByVideoMarkers
    // merges the same pair), not a separate image.
    lines.forEachIndexed { lineIndex, line ->
        val imageIndex = momImageMarker.matchEntire(line)?.groupValues?.getOrNull(1)
            ?.toIntOrNull()?.minus(1)
        val videoIndex = momVideoMarker.matchEntire(line)?.groupValues?.getOrNull(1)
            ?.toIntOrNull()?.minus(1)
        when {
            imageIndex != null && imageIndex in message.images.indices -> {
                usedImageIndexes += imageIndex
                val nextMarkerLine = (lineIndex + 1 until lines.size)
                    .firstOrNull { lines[it].isNotBlank() }
                val posterForVideo = nextMarkerLine?.let { lines[it] }
                    ?.let { momVideoMarker.matchEntire(it) }
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()?.minus(1)
                    ?.let { it in message.videos.indices } == true
                if (!posterForVideo) {
                    add(
                        imageMomMedia(message.images[imageIndex]),
                        markerPosition(lines.subList(0, lineIndex), wholeBlocks),
                        prevLine = visibleLineBefore(lineIndex),
                        nextLine = visibleLineAfter(lineIndex),
                    )
                }
            }
            videoIndex != null && videoIndex in message.videos.indices -> {
                usedVideoIndexes += videoIndex
                val prevMarkerLine = (lineIndex - 1 downTo 0)
                    .firstOrNull { lines[it].isNotBlank() }
                val posterIndex = prevMarkerLine?.let { lines[it] }
                    ?.let { momImageMarker.matchEntire(it) }
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()?.minus(1)
                    ?.takeIf { it in message.images.indices }
                add(
                    videoMomMedia(
                        message.videos[videoIndex],
                        poster = posterIndex?.let { message.images[it] },
                    ),
                    markerPosition(lines.subList(0, lineIndex), wholeBlocks),
                    prevLine = visibleLineBefore(lineIndex),
                    nextLine = visibleLineAfter(lineIndex),
                )
            }
            else -> Unit // Out-of-range markers are ignored.
        }
    }

    // Inline markdown images, positioned at their block.
    wholeBlocks.forEachIndexed { blockIndex, block ->
        when (block) {
            is Block.Image -> add(
                if (block.url.isBlank()) {
                    null
                } else {
                    MomMedia(type = "image", url = block.url, alt = block.alt)
                },
                blockIndex to 0,
            )
            is Block.ImageCarousel -> block.images.forEach { (alt, url) ->
                add(
                    if (url.isBlank()) {
                        null
                    } else {
                        MomMedia(type = "image", url = url, alt = alt)
                    },
                    blockIndex to 0,
                )
            }
            else -> Unit
        }
    }

    // Unmarked media is drawn after the text: it belongs to the last
    // article, after everything positioned in the content.
    val afterText = Int.MAX_VALUE to 0
    message.images.forEachIndexed { index, image ->
        if (index !in usedImageIndexes) {
            add(imageMomMedia(image), afterText, forceLast = true)
        }
    }
    message.videos.forEachIndexed { index, video ->
        if (index !in usedVideoIndexes) {
            add(videoMomMedia(video), afterText, forceLast = true)
        }
    }
    message.videoUrl?.takeIf { it.isNotBlank() }?.let { url ->
        add(MomMedia(type = "video", url = url), afterText, forceLast = true)
    }

    // Appearance order; the first assignment of a type+url wins, so media is
    // never duplicated across articles.
    val seen = mutableSetOf<Pair<String, String>>()
    return positioned
        .sortedWith { a, b ->
            val byPos = comparePos(a.second.pos, b.second.pos)
            if (byPos != 0) byPos else a.second.seq.compareTo(b.second.seq)
        }
        .mapNotNull { (span, item) ->
            if (seen.add(item.media.type to item.media.url)) span to item.media else null
        }
}

/** Media of every article of [layout], keyed by `item_key`, in appearance order. */
fun momMediaByArticleKey(
    message: ChatMessage,
    layout: MomArticleLayout = momArticleLayoutForMessage(message),
): Map<String, List<MomMedia>> {
    val spans = layout.articles.map { it.mediaSpan() }
    val byKey = linkedMapOf<String, MutableList<MomMedia>>()
    assignedMedia(message, spans).forEach { (span, media) ->
        val key = span?.itemKey ?: return@forEach
        byKey.getOrPut(key) { mutableListOf() } += media
    }
    return layout.articles.associate { it.itemKey to byKey[it.itemKey].orEmpty() }
}

/** Media assigned to arbitrary article/feedback [spans] of [message]. */
internal fun mediaForSpans(
    message: ChatMessage,
    spans: List<ArticleMediaSpan>,
): Map<String, List<MomMedia>> {
    val byKey = linkedMapOf<String, MutableList<MomMedia>>()
    assignedMedia(message, spans).forEach { (span, media) ->
        val key = span?.itemKey ?: return@forEach
        byKey.getOrPut(key) { mutableListOf() } += media
    }
    return spans.associate { it.itemKey to byKey[it.itemKey].orEmpty() }
}

/** All media of a whole message, in appearance order (unmarked media last). */
fun wholeMessageMedia(message: ChatMessage): List<MomMedia> {
    val span = ArticleMediaSpan(MOM_PICK_ITEM_KEY_MESSAGE, 0, Int.MAX_VALUE)
    return assignedMedia(message, listOf(span)).map { it.second }
}

/**
 * Media stored with a pick: every image and video that belongs to the
 * article (see the assignment rules above), in appearance order. A whole
 * single-article message (`msg`) gets all message media, including videos
 * without a marker, as before.
 */
fun momMediaForArticle(message: ChatMessage, article: MomArticle): List<MomMedia> {
    if (article.itemKey == MOM_PICK_ITEM_KEY_MESSAGE) {
        return wholeMessageMedia(message)
    }
    val layout = momArticleLayoutForMessage(message)
    if (layout.articles.none { it.itemKey == article.itemKey }) {
        // Article of another message/layout: keep its inline media only.
        return article.media.distinctBy { it.type to it.url }
    }
    return momMediaByArticleKey(message, layout)[article.itemKey].orEmpty()
}

private val articleUrlPattern = Regex("""https?://[^\s<>()\[\]"']+""")

/** URLs in article plain text (markdown links already carry their URL), in order, deduped. */
fun extractArticleLinks(text: String): List<String> =
    articleUrlPattern.findAll(text)
        .map { it.value.trimEnd('.', ',', ';', ':', ')', ']', '״', '"', '\'') }
        .filter { it.isNotBlank() }
        .distinct()
        .toList()

/**
 * One stored `media` map. Images: `type`/`url`/`alt`; videos:
 * `type`/`url`/`thumb_url`/`name` plus `page_url`/`drive_id`. Blank
 * optional keys are omitted. The delivery script reads exactly these names.
 */
fun momMediaWriteMap(item: MomMedia): Map<String, String> {
    val map = linkedMapOf("type" to item.type, "url" to item.url)
    if (item.type == "video") {
        if (item.thumbUrl.isNotBlank()) map["thumb_url"] = item.thumbUrl
        val name = item.name.ifBlank { item.alt }
        if (name.isNotBlank()) map["name"] = name
        if (item.pageUrl.isNotBlank()) map["page_url"] = item.pageUrl
        if (item.driveId.isNotBlank()) map["drive_id"] = item.driveId
    } else if (item.alt.isNotBlank()) {
        map["alt"] = item.alt
    }
    return map
}

/**
 * Fields of a `bb_mom_picks` document as written on selection, except
 * `created_at` (a server timestamp added by the repository) and
 * `published_at`, which is epoch millis here and converted to a Firestore
 * timestamp by the repository.
 */
fun momPickWriteFields(
    owner: String,
    email: String,
    botId: String,
    botName: String,
    messageId: String,
    article: MomArticle,
    media: List<MomMedia>,
    publishedAtMillis: Long,
    expanded: Boolean = false,
): Map<String, Any> = linkedMapOf(
    "owner" to owner,
    "email" to email,
    "bot_id" to botId,
    "bot_name" to botName,
    "message_id" to messageId,
    "item_key" to article.itemKey,
    "title" to article.title,
    "text" to article.text,
    "links" to article.links,
    "media" to media.map { item -> momMediaWriteMap(item) },
    "source" to article.source,
    "published_at" to publishedAtMillis,
    "status" to MOM_PICK_STATUS_PENDING,
    // «לאמא, פתוח» (R161-21): a long-press pick stores expanded=true;
    // a normal tap stores expanded=false, and a missing field (old
    // picks) is treated as not expanded everywhere.
    "expanded" to expanded,
)

/** One loaded `bb_mom_picks` document, reduced to what the UI state needs. */
data class MomPickDoc(
    val messageId: String?,
    val itemKey: String?,
    val status: String?,
    val expanded: Boolean = false,
)

/** Loaded documents → UI state (`messageId|itemKey` → `pending`/`sent`). */
fun momPickStatusesFromDocs(docs: List<MomPickDoc>): Map<String, String> =
    docs.mapNotNull { doc ->
        val messageId = doc.messageId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val itemKey = doc.itemKey?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val status = MomPickStatus.fromWire(doc.status) ?: return@mapNotNull null
        momPickMapKey(messageId, itemKey) to momPickStateWire(status, doc.expanded)
    }.toMap()
