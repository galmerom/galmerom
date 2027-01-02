package com.galmerom.botbekalut.domain

const val FEEDBACK_COLLECTION = "bb_feedback"
const val FEEDBACK_ITEM_KEY_MESSAGE = "msg"
const val FEEDBACK_RATING_UP = "up"
const val FEEDBACK_RATING_DOWN = "down"
const val FEEDBACK_RATING_SUPER_UP = "super_up"

enum class FeedbackRating(val wire: String) {
    Up(FEEDBACK_RATING_UP),
    Down(FEEDBACK_RATING_DOWN),
    SuperUp(FEEDBACK_RATING_SUPER_UP),
    ;

    companion object {
        fun fromWire(raw: String?): FeedbackRating? = when (raw?.trim()?.lowercase()) {
            FEEDBACK_RATING_UP -> Up
            FEEDBACK_RATING_DOWN -> Down
            FEEDBACK_RATING_SUPER_UP -> SuperUp
            else -> null
        }
    }
}

enum class FeedbackLayoutKind {
    WholeMessage,
    PerItem,
}

data class DigestFeedbackItem(
    val index: Int,
    val itemKey: String,
    val text: String,
    val startBlockIndex: Int,
    val endBlockIndex: Int,
)

data class MessageFeedbackLayout(
    val kind: FeedbackLayoutKind,
    val items: List<DigestFeedbackItem>,
    val wholeMessageText: String,
)

sealed interface FeedbackMutation {
    data class Write(val rating: FeedbackRating) : FeedbackMutation
    data object Delete : FeedbackMutation
}

fun feedbackItemKey(index: Int): String = "item_$index"

fun feedbackDocId(owner: String, messageId: String, itemKey: String): String =
    "${owner}_${messageId}_${itemKey}"

fun feedbackMapKey(messageId: String, itemKey: String): String = "$messageId|$itemKey"

fun parseFeedbackMapKey(key: String): Pair<String, String>? {
    val split = key.lastIndexOf('|')
    if (split <= 0 || split == key.lastIndex) return null
    return key.substring(0, split) to key.substring(split + 1)
}

/**
 * Tapping the already-selected thumb clears the rating. Tapping the other thumb
 * (or a first rating) writes the new value.
 */
fun feedbackMutation(currentRating: String?, tapped: FeedbackRating): FeedbackMutation {
    val current = FeedbackRating.fromWire(currentRating)
    return when {
        // A completed two-second hold always (re)writes the excellent
        // rating; it never toggles it off (R161-7/R161-8).
        tapped == FeedbackRating.SuperUp -> FeedbackMutation.Write(tapped)
        // A normal tap on the dark-green excellent thumb clears (R161-9),
        // exactly like a repeated tap on a yellow thumb.
        current == FeedbackRating.SuperUp && tapped == FeedbackRating.Up ->
            FeedbackMutation.Delete
        current == tapped -> FeedbackMutation.Delete
        else -> FeedbackMutation.Write(tapped)
    }
}

fun nextFeedbackRating(currentRating: String?, tapped: FeedbackRating): String? =
    when (val mutation = feedbackMutation(currentRating, tapped)) {
        is FeedbackMutation.Write -> mutation.rating.wire
        FeedbackMutation.Delete -> null
    }

/**
 * Which of the two flat outline thumbs is highlighted for a stored rating.
 * Unknown or missing ratings highlight neither thumb; the two are never both
 * highlighted. Pure so the button appearance is unit-testable without Compose.
 */
/** How the 👍 thumb is shown: plain, yellow (good) or dark green (excellent). */
enum class FeedbackUpState {
    Unselected,
    Good,
    Excellent,
}

data class FeedbackButtonStates(
    val upSelected: Boolean,
    val downSelected: Boolean,
    val upState: FeedbackUpState = FeedbackUpState.Unselected,
)

fun feedbackButtonStates(rating: String?): FeedbackButtonStates =
    when (FeedbackRating.fromWire(rating)) {
        FeedbackRating.Up -> FeedbackButtonStates(
            upSelected = true,
            downSelected = false,
            upState = FeedbackUpState.Good,
        )
        FeedbackRating.SuperUp -> FeedbackButtonStates(
            upSelected = true,
            downSelected = false,
            upState = FeedbackUpState.Excellent,
        )
        FeedbackRating.Down -> FeedbackButtonStates(upSelected = false, downSelected = true)
        null -> FeedbackButtonStates(upSelected = false, downSelected = false)
    }

fun markdownFeedbackLayout(markdown: String, wholeMessageText: String = markdown): MessageFeedbackLayout {
    val blocks = runCatching { parseMarkdown(markdown) }.getOrDefault(emptyList())
    val newsItems = splitNewsItems(blocks)
    if (newsItems.size >= 2) {
        // Consecutive headings with no content between them (a `#` title
        // followed by a `##` section heading, for example) each start a
        // news item made only of heading blocks; such an item has nothing
        // to rate, so it gets no thumbs row. The PerItem decision itself
        // still uses the unfiltered count, and a kept item keeps its index
        // in the unfiltered list, so its `item_<index>` key (and any saved
        // rating) stays exactly as before. Only when no item with content
        // is left does the layout fall through to the rules below.
        // `splitNewsItems` itself is unchanged, so long-press selection
        // still selects the same blocks as before.
        val contentItems = newsItems.withIndex().filter { (_, item) ->
            item.blocks.any { block ->
                block !is Block.Heading &&
                    !(
                        block is Block.Paragraph &&
                            block.inlines.none { it is Inline.LineBreak } &&
                            isBoldTitleLine(block.inlines)
                        )
            }
        }
        if (contentItems.isNotEmpty()) {
            return MessageFeedbackLayout(
                kind = FeedbackLayoutKind.PerItem,
                items = contentItems.map { (index, item) ->
                    DigestFeedbackItem(
                        index = index,
                        itemKey = feedbackItemKey(index),
                        text = newsItemPlainText(item.blocks, includeLinkUrls = true),
                        startBlockIndex = item.startBlockIndex,
                        endBlockIndex = item.endBlockIndex,
                    )
                },
                wholeMessageText = wholeMessageText,
            )
        }
    }
    val details = blocks.mapIndexedNotNull { index, block ->
        val detailsBlock = block as? Block.Details ?: return@mapIndexedNotNull null
        index to detailsBlock
    }
    if (details.size >= 2) {
        return MessageFeedbackLayout(
            kind = FeedbackLayoutKind.PerItem,
            items = details.mapIndexed { itemIndex, (blockIndex, detailsBlock) ->
                val title = inlinesToPlain(detailsBlock.title).trim()
                val body = stripGlossarySyntax(detailsBlock.bodyMarkdown).trim()
                DigestFeedbackItem(
                    index = itemIndex,
                    itemKey = feedbackItemKey(itemIndex),
                    text = listOf(title, body).filter { it.isNotBlank() }.joinToString("\n"),
                    startBlockIndex = blockIndex,
                    endBlockIndex = blockIndex + 1,
                )
            },
            wholeMessageText = wholeMessageText,
        )
    }
    return MessageFeedbackLayout(
        kind = FeedbackLayoutKind.WholeMessage,
        items = emptyList(),
        wholeMessageText = wholeMessageText,
    )
}

fun messageFeedbackLayout(message: ChatMessage): MessageFeedbackLayout {
    val visible = stripVideoMarkers(message.content)
    val whole = buildString {
        append(messagePlainText(message.copy(content = visible)).ifBlank { visible }.trim())
        val extra = message.extendedBody?.trim().orEmpty()
        if (extra.isNotBlank()) {
            if (isNotEmpty()) append("\n\n")
            append(extra)
        }
    }
    return markdownFeedbackLayout(visible, wholeMessageText = whole.ifBlank { message.content })
}

fun feedbackWriteFields(
    owner: String,
    email: String,
    botId: String,
    botName: String,
    messageId: String,
    itemKey: String,
    rating: FeedbackRating,
    text: String,
): Map<String, String> = linkedMapOf(
    "owner" to owner,
    "email" to email,
    "bot_id" to botId,
    "bot_name" to botName,
    "message_id" to messageId,
    "item_key" to itemKey,
    "rating" to rating.wire,
    "text" to text,
)
