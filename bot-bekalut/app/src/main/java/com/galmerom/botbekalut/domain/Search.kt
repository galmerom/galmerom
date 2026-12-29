package com.galmerom.botbekalut.domain

/**
 * Full-text search across every loaded/cached bot message, plus «שמורים» and
 * «קריאה מאוחרת». Pure domain logic (no Compose, no regex) so it is unit
 * testable: documents are built once when search opens, then each query is a
 * case-insensitive substring match (Hebrew and English) over message text,
 * item titles and bodies (they are part of the plain text), routine/source
 * labels, bot names, image captions, and the extended body.
 */

enum class SearchSource(val label: String) {
    Feed("פיד"),
    Saved("שמורים"),
    ReadLater("לקריאה מאוחרת"),
}

/** One source filter chip in search; a null [source] means «הכל» (all). */
data class SearchSourceChip(val label: String, val source: SearchSource?)

/**
 * The four source chips, in order (A104-4, 1.1.1): הכל / פיד / שמורים /
 * קריאה מאוחרת. «הכל» searches all sources; each other chip shows only
 * matching items from its source.
 */
val SEARCH_SOURCE_CHIPS: List<SearchSourceChip> = listOf(
    SearchSourceChip("הכל", null),
    SearchSourceChip("פיד", SearchSource.Feed),
    SearchSourceChip("שמורים", SearchSource.Saved),
    SearchSourceChip("קריאה מאוחרת", SearchSource.ReadLater),
)

/** One searchable message/snippet, with its plain-text fields precomputed. */
data class SearchDocument(
    val source: SearchSource,
    /** Feed/read-later message id; for saved rows, the origin message id. */
    val messageId: String,
    /** Saved row id when [source] is [SearchSource.Saved], else null. */
    val savedId: String?,
    val botId: String,
    val botName: String,
    val timestamp: Long,
    /** First meaningful line of the text, for the result row. */
    val title: String,
    /** Searchable fields in priority order: body first, then labels. */
    val fields: List<String>,
)

/** One result row: a document plus a snippet with the match highlighted. */
data class SearchHit(
    val source: SearchSource,
    val messageId: String,
    val savedId: String?,
    val botId: String,
    val botName: String,
    val timestamp: Long,
    val title: String,
    val snippet: String,
    /** Start of the matched query inside [snippet]. */
    val matchStart: Int,
    val matchLength: Int,
) {
    val sourceLabel: String get() = source.label
}

const val SEARCH_RESULT_LIMIT = 200
private const val SNIPPET_BEFORE = 42
private const val SNIPPET_AFTER = 72
private const val TITLE_MAX_LENGTH = 90

/**
 * Builds the search corpus. Feed messages the user deleted locally never
 * resurface; cleared («נקה») and not-yet-released messages are still loaded
 * on the phone, so they are searchable and navigation reveals them. The same
 * message may appear once per source (feed + read-later + saved), each with
 * its own badge; duplicates inside one source collapse by id.
 */
fun buildSearchDocuments(
    feedMessages: List<ChatMessage>,
    saved: List<SavedSnippet>,
    readLater: ReadLaterState,
    locallyDeletedIds: Set<String> = emptySet(),
): List<SearchDocument> {
    val documents = mutableListOf<SearchDocument>()
    val seenFeed = mutableSetOf<String>()
    for (message in feedMessages) {
        if (message.id.isBlank() || message.botId.isBlank()) continue
        if (message.id in locallyDeletedIds) continue
        if (!seenFeed.add(message.id)) continue
        documents += messageDocument(SearchSource.Feed, message)
    }
    val seenSaved = mutableSetOf<String>()
    for (snippet in saved) {
        if (snippet.id.isBlank() || !seenSaved.add(snippet.id)) continue
        documents += savedDocument(snippet)
    }
    val seenReadLater = mutableSetOf<String>()
    for (entry in readLater.entries) {
        val message = entry.message
        if (message.id.isBlank() || !seenReadLater.add(message.id)) continue
        documents += messageDocument(SearchSource.ReadLater, message)
    }
    return documents
}

/**
 * Every match of [query] inside [text], as inclusive ranges for highlighting,
 * left to right and non-overlapping («aa» in «aaa» matches once, at 0..1).
 * Case-insensitive, like the search itself; the query is trimmed first, so a
 * blank query (or empty text) matches nothing.
 */
fun searchHighlightRanges(text: String, query: String): List<IntRange> {
    val needle = query.trim()
    if (needle.isEmpty() || text.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var from = 0
    while (from <= text.length - needle.length) {
        val index = text.indexOf(needle, startIndex = from, ignoreCase = true)
        if (index < 0) break
        ranges += index until index + needle.length
        from = index + needle.length
    }
    return ranges
}

/**
 * Case-insensitive substring search. Blank queries match nothing. Results
 * are newest first, optionally restricted to one [sourceFilter] and/or one
 * bot ([botIdFilter]; null or blank means every bot), capped at [limit].
 * The snippet is taken from the first field (body before labels) that
 * contains the query, with the match position kept for highlighting.
 */
fun searchDocuments(
    documents: List<SearchDocument>,
    query: String,
    sourceFilter: SearchSource? = null,
    botIdFilter: String? = null,
    limit: Int = SEARCH_RESULT_LIMIT,
): List<SearchHit> {
    val needle = query.trim()
    if (needle.isEmpty() || limit <= 0) return emptyList()
    val botFilter = botIdFilter?.trim()?.takeIf { it.isNotEmpty() }
    val hits = mutableListOf<SearchHit>()
    for (document in documents) {
        if (sourceFilter != null && document.source != sourceFilter) continue
        if (botFilter != null && document.botId != botFilter) continue
        var hit: SearchHit? = null
        for (field in document.fields) {
            val index = field.indexOf(needle, ignoreCase = true)
            if (index < 0) continue
            val (snippet, matchStart) = searchSnippet(field, index, needle.length)
            hit = SearchHit(
                source = document.source,
                messageId = document.messageId,
                savedId = document.savedId,
                botId = document.botId,
                botName = document.botName,
                timestamp = document.timestamp,
                title = document.title,
                snippet = snippet,
                matchStart = matchStart,
                matchLength = needle.length,
            )
            break
        }
        if (hit != null) hits += hit
    }
    return hits
        .sortedWith(
            compareByDescending<SearchHit> { it.timestamp }
                .thenBy { it.source.ordinal }
                .thenBy { it.botName }
                .thenBy { it.messageId },
        )
        .take(limit)
}

/** Convenience one-shot search over all three sources. */
fun searchAll(
    query: String,
    feedMessages: List<ChatMessage>,
    saved: List<SavedSnippet>,
    readLater: ReadLaterState,
    locallyDeletedIds: Set<String> = emptySet(),
    sourceFilter: SearchSource? = null,
    botIdFilter: String? = null,
    limit: Int = SEARCH_RESULT_LIMIT,
): List<SearchHit> = searchDocuments(
    documents = buildSearchDocuments(feedMessages, saved, readLater, locallyDeletedIds),
    query = query,
    sourceFilter = sourceFilter,
    botIdFilter = botIdFilter,
    limit = limit,
)

/**
 * Window of [field] around the match at [matchIndex], with newlines flattened
 * to spaces (same length, so indices stay valid) and ellipses marking a cut.
 * Returns the snippet and the match start inside it.
 */
fun searchSnippet(field: String, matchIndex: Int, matchLength: Int): Pair<String, Int> {
    if (field.isEmpty() || matchIndex < 0 || matchIndex >= field.length) return "" to 0
    val start = (matchIndex - SNIPPET_BEFORE).coerceAtLeast(0)
    val end = (matchIndex + matchLength + SNIPPET_AFTER).coerceAtMost(field.length)
    var snippet = field.substring(start, end).replace('\n', ' ').replace('\r', ' ')
    var matchStart = matchIndex - start
    val leadingSpaces = snippet.takeWhile { it == ' ' }.length
    if (leadingSpaces > 0) {
        snippet = snippet.drop(leadingSpaces)
        matchStart -= leadingSpaces
    }
    snippet = snippet.trimEnd()
    if (start > 0) {
        snippet = "…" + snippet
        matchStart += 1
    }
    if (end < field.length) snippet += "…"
    return snippet to matchStart.coerceAtLeast(0)
}

private fun messageDocument(source: SearchSource, message: ChatMessage): SearchDocument {
    val visible = stripBroadcastHeader(stripVideoMarkers(message.content))
    val body = messagePlainText(message.copy(content = visible)).trim()
    val extended = message.extendedBody?.trim().orEmpty()
    val extendedPlain = if (extended.isBlank()) {
        ""
    } else {
        messagePlainText(message.copy(content = stripVideoMarkers(extended), images = emptyList()))
            .trim()
            .ifBlank { extended }
    }
    val captions = (message.images.map { it.alt } + message.videos.map { it.name })
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString("\n")
    val fields = listOf(body, extendedPlain, captions, message.routineName, message.botName)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    return SearchDocument(
        source = source,
        messageId = message.id,
        savedId = null,
        botId = message.botId,
        botName = message.botName.ifBlank { fallbackName(message.botId) },
        timestamp = message.displayAt(),
        title = searchTitle(body.ifBlank { extendedPlain }, message.routineName),
        fields = fields,
    )
}

private fun savedDocument(snippet: SavedSnippet): SearchDocument {
    val plain = messagePlainText(
        ChatMessage(content = stripVideoMarkers(snippet.snippet)),
    ).trim().ifBlank { snippet.snippet.trim() }
    val fields = listOf(plain, snippet.botName)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    return SearchDocument(
        source = SearchSource.Saved,
        messageId = snippet.messageId,
        savedId = snippet.id,
        botId = snippet.botId,
        botName = snippet.botName.ifBlank { fallbackName(snippet.botId) },
        timestamp = if (snippet.savedAt > 0L) snippet.savedAt else snippet.publishedAt,
        title = searchTitle(plain, ""),
        fields = fields,
    )
}

private fun searchTitle(body: String, fallback: String): String {
    val firstLine = body.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotBlank() }
        .orEmpty()
    val title = firstLine.ifBlank { fallback.trim() }
    return if (title.length <= TITLE_MAX_LENGTH) {
        title
    } else {
        title.take(TITLE_MAX_LENGTH).trimEnd() + "…"
    }
}
