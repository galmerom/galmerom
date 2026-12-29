package com.galmerom.botbekalut.domain

/**
 * Pure content of the «שתף כתמונה» card (1.1.1, R7-2): a subtle bot header,
 * the title, the message text — or, when the item has yellow highlights, the
 * highlighted quote(s) emphasized instead of the whole body — and a small
 * date / «בוט בקלות» footer. Rendering (Canvas) lives in ui/ShareImage.kt;
 * this builder is unit-tested without Android.
 */
data class ShareCardContent(
    val botName: String,
    val botColorHex: String?,
    val title: String,
    /** Body paragraphs; empty when [quotes] carries the card instead. */
    val body: String,
    /** Highlighted quotes, emphasized on the card; empty when none. */
    val quotes: List<String>,
    val dateLabel: String,
    val footer: String = "בוט בקלות",
)

private const val SHARE_CARD_BODY_MAX_CHARS = 1200
private const val SHARE_CARD_TITLE_MAX_CHARS = 140

/**
 * Builds the card for [title]/[bodyText] (already plain text). When
 * [highlights] is non-empty the quotes replace the body; the title falls
 * back to the first body line (or the first quote) when blank, and the
 * title line is not repeated at the top of the body.
 */
fun shareCardContent(
    botName: String,
    botColorHex: String?,
    title: String,
    bodyText: String,
    highlights: List<String>,
    dateLabel: String,
): ShareCardContent {
    val quotes = highlights.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val cleanBody = bodyText.replace("\r\n", "\n").trim()
    val firstLine = cleanBody.lineSequence().map { it.trim() }
        .firstOrNull { it.isNotEmpty() }.orEmpty()
    val cleanTitle = title.trim().ifBlank { firstLine }
        .ifBlank { quotes.firstOrNull().orEmpty() }
        .let { if (it.length <= SHARE_CARD_TITLE_MAX_CHARS) it else it.take(SHARE_CARD_TITLE_MAX_CHARS).trimEnd() + "…" }
    val bodyWithoutTitle = if (cleanTitle.isNotBlank() && firstLine == cleanTitle) {
        cleanBody.lineSequence().drop(1).joinToString("\n").trim()
    } else {
        cleanBody
    }
    val body = when {
        quotes.isNotEmpty() -> ""
        bodyWithoutTitle.length <= SHARE_CARD_BODY_MAX_CHARS -> bodyWithoutTitle
        else -> bodyWithoutTitle.take(SHARE_CARD_BODY_MAX_CHARS).trimEnd() + "…"
    }
    return ShareCardContent(
        botName = botName.trim(),
        botColorHex = botColorHex?.trim()?.takeIf { it.isNotEmpty() },
        title = cleanTitle,
        body = body,
        quotes = quotes,
        dateLabel = dateLabel.trim(),
    )
}

/** Card for a whole feed/read-later message. */
fun shareCardForMessage(
    message: ChatMessage,
    highlights: List<String>,
    dateLabel: String,
): ShareCardContent {
    val plain = messagePlainText(
        message.copy(content = stripVideoMarkers(message.content), images = emptyList()),
    ).trim()
    val extended = message.extendedBody?.takeIf { it.isNotBlank() }
        ?.let { messagePlainText(ChatMessage(content = it)).trim() }
        .orEmpty()
    val body = listOf(plain, extended).filter { it.isNotBlank() }
        .distinct().joinToString("\n\n")
    return shareCardContent(
        botName = message.botName.ifBlank { fallbackName(message.botId) },
        botColorHex = message.botColor,
        title = "",
        bodyText = body,
        highlights = highlights,
        dateLabel = dateLabel,
    )
}

/** Card for one saved item; highlights are those of its origin message. */
fun shareCardForSaved(
    snippet: SavedSnippet,
    highlights: List<String>,
    dateLabel: String,
): ShareCardContent {
    val plain = messagePlainText(
        ChatMessage(content = stripVideoMarkers(snippet.snippet)),
    ).trim().ifBlank { snippet.snippet.trim() }
    return shareCardContent(
        botName = snippet.botName.ifBlank { fallbackName(snippet.botId) },
        botColorHex = null,
        title = "",
        bodyText = plain,
        highlights = highlights,
        dateLabel = dateLabel,
    )
}
