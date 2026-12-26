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

sealed interface MomPickMutation {
    /** Unselected tap: create/overwrite the document with `status = pending`. */
    data object WritePending : MomPickMutation

    /** Selected and still pending: delete the document. */
    data object Delete : MomPickMutation

    /** Already sent: show as selected but inactive; never delete or rewrite. */
    data object AlreadySent : MomPickMutation
}

fun momPickMutation(currentStatus: String?): MomPickMutation =
    when (MomPickStatus.fromWire(currentStatus)) {
        null -> MomPickMutation.WritePending
        MomPickStatus.Pending -> MomPickMutation.Delete
        MomPickStatus.Sent -> MomPickMutation.AlreadySent
    }

/** UI status after a tap, before the Firestore write lands. */
fun nextMomPickStatus(currentStatus: String?): String? =
    when (momPickMutation(currentStatus)) {
        MomPickMutation.WritePending -> MOM_PICK_STATUS_PENDING
        MomPickMutation.Delete -> null
        MomPickMutation.AlreadySent -> MOM_PICK_STATUS_SENT
    }

/** Deterministic document id, same pattern as [feedbackDocId]. */
fun momPickDocId(owner: String, messageId: String, itemKey: String): String =
    "${owner}_${messageId}_${itemKey}"

/** In-memory state key, same shape as the feedback map key. */
fun momPickMapKey(messageId: String, itemKey: String): String =
    feedbackMapKey(messageId, itemKey)

data class MomMedia(
    /** `image` or `video`. */
    val type: String,
    val url: String,
    val alt: String = "",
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
    else -> false
}

private fun isLinkOnlyInline(inline: Inline): Boolean = when (inline) {
    is Inline.Link -> true
    is Inline.Style -> inline.children.all { isLinkOnlyInline(it) }
    is Inline.Glossary -> false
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
 * Media stored with a pick: media inline in the article, plus — for a whole
 * single-article message — the message's attached images and videos.
 * Per-bullet/per-item picks do not repeat message-level media.
 */
fun momMediaForArticle(message: ChatMessage, article: MomArticle): List<MomMedia> {
    val media = article.media.toMutableList()
    if (article.itemKey == MOM_PICK_ITEM_KEY_MESSAGE) {
        message.images.forEach { image ->
            if (image.url.isNotBlank()) {
                media += MomMedia(type = "image", url = image.url, alt = image.alt)
            }
        }
        message.videos.forEach { video ->
            val url = video.url.ifBlank { video.pageUrl }
            if (url.isNotBlank()) {
                media += MomMedia(type = "video", url = url, alt = video.name)
            }
        }
        message.videoUrl?.takeIf { it.isNotBlank() }?.let { url ->
            media += MomMedia(type = "video", url = url)
        }
    }
    return media.distinctBy { it.type to it.url }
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
    "media" to media.map { item ->
        if (item.alt.isBlank()) {
            linkedMapOf("type" to item.type, "url" to item.url)
        } else {
            linkedMapOf("type" to item.type, "url" to item.url, "alt" to item.alt)
        }
    },
    "source" to article.source,
    "published_at" to publishedAtMillis,
    "status" to MOM_PICK_STATUS_PENDING,
)

/** One loaded `bb_mom_picks` document, reduced to what the UI state needs. */
data class MomPickDoc(
    val messageId: String?,
    val itemKey: String?,
    val status: String?,
)

/** Loaded documents → UI state (`messageId|itemKey` → `pending`/`sent`). */
fun momPickStatusesFromDocs(docs: List<MomPickDoc>): Map<String, String> =
    docs.mapNotNull { doc ->
        val messageId = doc.messageId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val itemKey = doc.itemKey?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val status = MomPickStatus.fromWire(doc.status) ?: return@mapNotNull null
        momPickMapKey(messageId, itemKey) to status.wire
    }.toMap()
