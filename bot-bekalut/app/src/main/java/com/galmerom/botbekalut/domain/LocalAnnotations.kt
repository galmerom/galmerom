package com.galmerom.botbekalut.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Local-only personal annotations (1.1.1): a note and tags per saved item,
 * and yellow marker highlights per message. Firestore `saved/{id}` documents
 * are non-updatable (`allow update: if false`) and this task must not change
 * `firestore.rules`, so all of this lives on the device only (see
 * data/LocalAnnotationsStore.kt), keyed by the saved item id for notes/tags
 * and by message id + highlighted text for highlights. Nothing here is ever
 * written to Firestore.
 */
@Serializable
data class SavedAnnotation(
    val note: String = "",
    val tags: List<String> = emptyList(),
)

@Serializable
data class HighlightSpan(
    val messageId: String = "",
    val text: String = "",
    /**
     * Which occurrence of [text] in the message is marked, 0-based, or -1
     * for every occurrence. The text-selection menu only reports the
     * selected text, not its offset, so highlights created from a selection
     * use -1; a stored non-negative occurrence still matches only that one.
     */
    val occurrence: Int = -1,
)

@Serializable
data class LocalAnnotationsState(
    /** saved item id -> note + tags for that item. */
    val saved: Map<String, SavedAnnotation> = emptyMap(),
    /** Every tag the user created (suggested defaults are offered, not stored). */
    val allTags: List<String> = emptyList(),
    val highlights: List<HighlightSpan> = emptyList(),
) {
    fun sanitized(): LocalAnnotationsState = copy(
        saved = saved
            .filterKeys { it.isNotBlank() }
            .mapValues { (_, annotation) ->
                SavedAnnotation(
                    note = annotation.note.trim(),
                    tags = annotation.tags.map { it.trim() }
                        .filter { it.isNotEmpty() }.distinct(),
                )
            }
            .filterValues { it.note.isNotEmpty() || it.tags.isNotEmpty() },
        allTags = allTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        highlights = highlights
            .filter { it.messageId.isNotBlank() && it.text.isNotBlank() }
            .map { it.copy(text = it.text.trim()) }
            .distinct(),
    )
}

/** Suggested default tags offered in «שמורים» before the user creates any. */
val SUGGESTED_TAGS: List<String> = listOf("מעניין", "לקנות", "השקעות", "לטיול")

fun LocalAnnotationsState.noteFor(savedId: String): String =
    saved[savedId]?.note.orEmpty()

fun LocalAnnotationsState.tagsFor(savedId: String): List<String> =
    saved[savedId]?.tags.orEmpty()

/** Tags shown in the tag row: created tags first, then unused suggestions. */
fun LocalAnnotationsState.displayTags(): List<String> =
    (allTags + SUGGESTED_TAGS).distinct()

/** Sets (or, when blank, removes) the personal note of one saved item. */
fun withSavedNote(
    state: LocalAnnotationsState,
    savedId: String,
    note: String,
): LocalAnnotationsState {
    if (savedId.isBlank()) return state
    val current = state.saved[savedId] ?: SavedAnnotation()
    val next = current.copy(note = note.trim())
    return state.copy(
        saved = if (next.note.isEmpty() && next.tags.isEmpty()) {
            state.saved - savedId
        } else {
            state.saved + (savedId to next)
        },
    ).sanitized()
}

/** Creates a tag (no-op for blank/duplicate); returns the new state. */
fun withCreatedTag(state: LocalAnnotationsState, tag: String): LocalAnnotationsState {
    val clean = tag.trim()
    if (clean.isEmpty() || clean in state.allTags) return state
    return state.copy(allTags = state.allTags + clean).sanitized()
}

/** Adds or removes [tag] on one saved item; creating the tag if needed. */
fun withSavedTagToggled(
    state: LocalAnnotationsState,
    savedId: String,
    tag: String,
): LocalAnnotationsState {
    val clean = tag.trim()
    if (savedId.isBlank() || clean.isEmpty()) return state
    val current = state.saved[savedId] ?: SavedAnnotation()
    val nextTags = if (clean in current.tags) current.tags - clean else current.tags + clean
    val next = current.copy(tags = nextTags)
    return state.copy(
        saved = if (next.note.isEmpty() && next.tags.isEmpty()) {
            state.saved - savedId
        } else {
            state.saved + (savedId to next)
        },
        allTags = if (clean in state.allTags) state.allTags else state.allTags + clean,
    ).sanitized()
}

/** Renames a tag everywhere; blank or colliding names are a no-op. */
fun withTagRenamed(
    state: LocalAnnotationsState,
    oldTag: String,
    newTag: String,
): LocalAnnotationsState {
    val old = oldTag.trim()
    val clean = newTag.trim()
    if (old.isEmpty() || clean.isEmpty() || old == clean) return state
    if (clean in state.allTags) return state
    return state.copy(
        allTags = state.allTags.map { if (it == old) clean else it },
        saved = state.saved.mapValues { (_, annotation) ->
            annotation.copy(tags = annotation.tags.map { if (it == old) clean else it })
        },
    ).sanitized()
}

/** Deletes a tag from the tag row and from every saved item. */
fun withTagDeleted(state: LocalAnnotationsState, tag: String): LocalAnnotationsState {
    val clean = tag.trim()
    if (clean.isEmpty()) return state
    return state.copy(
        allTags = state.allTags - clean,
        saved = state.saved.mapValues { (_, annotation) ->
            annotation.copy(tags = annotation.tags - clean)
        },
    ).sanitized()
}

/** Saved items carrying [tag]; a null/blank tag means no tag filter. */
fun savedWithTag(
    snippets: List<SavedSnippet>,
    state: LocalAnnotationsState,
    tag: String?,
): List<SavedSnippet> {
    val filter = tag?.trim()?.takeIf { it.isNotEmpty() } ?: return snippets
    return snippets.filter { filter in state.tagsFor(it.id) }
}

fun LocalAnnotationsState.highlightsFor(messageId: String): List<HighlightSpan> =
    if (messageId.isBlank()) emptyList() else highlights.filter { it.messageId == messageId }

fun LocalAnnotationsState.isHighlighted(messageId: String, text: String): Boolean {
    val clean = text.trim()
    return clean.isNotEmpty() &&
        highlights.any { it.messageId == messageId && it.text == clean }
}

/** Adds a yellow marker highlight (no-op for blank/duplicate). */
fun withHighlightAdded(
    state: LocalAnnotationsState,
    messageId: String,
    text: String,
    occurrence: Int = -1,
): LocalAnnotationsState {
    val clean = text.trim()
    if (messageId.isBlank() || clean.isEmpty()) return state
    if (state.isHighlighted(messageId, clean)) return state
    return state.copy(
        highlights = state.highlights + HighlightSpan(messageId, clean, occurrence),
    ).sanitized()
}

/** Removes every highlight of [text] in [messageId] («הסר מרקר»). */
fun withHighlightRemoved(
    state: LocalAnnotationsState,
    messageId: String,
    text: String,
): LocalAnnotationsState {
    val clean = text.trim()
    if (messageId.isBlank() || clean.isEmpty()) return state
    return state.copy(
        highlights = state.highlights.filterNot {
            it.messageId == messageId && it.text == clean
        },
    ).sanitized()
}

/** Toggles a highlight: adds it, or removes it when already marked. */
fun withHighlightToggled(
    state: LocalAnnotationsState,
    messageId: String,
    text: String,
): LocalAnnotationsState =
    if (state.isHighlighted(messageId, text)) {
        withHighlightRemoved(state, messageId, text)
    } else {
        withHighlightAdded(state, messageId, text)
    }

/**
 * Character ranges of [span] inside [text]: the [HighlightSpan.occurrence]
 * occurrence only, or every occurrence when it is negative. Ranges are
 * non-overlapping and left to right; empty when the text is not found.
 */
fun highlightRangesIn(text: String, span: HighlightSpan): List<IntRange> {
    val needle = span.text.trim()
    if (needle.isEmpty() || text.isEmpty()) return emptyList()
    val all = mutableListOf<IntRange>()
    var from = 0
    while (from <= text.length - needle.length) {
        val index = text.indexOf(needle, startIndex = from)
        if (index < 0) break
        all += index until index + needle.length
        from = index + needle.length
    }
    return if (span.occurrence < 0) {
        all
    } else {
        listOfNotNull(all.getOrNull(span.occurrence))
    }
}

/** All highlight ranges of [spans] inside [text], merged and sorted. */
fun highlightRangesIn(text: String, spans: List<HighlightSpan>): List<IntRange> =
    spans.flatMap { highlightRangesIn(text, it) }
        .distinct()
        .sortedBy { it.first }

/**
 * Deleting a saved item deletes its note, tags and highlights: the note/tags
 * keyed by [savedId] and the highlights of its origin [messageId].
 */
fun withSavedAnnotationsDeleted(
    state: LocalAnnotationsState,
    savedId: String,
    messageId: String,
): LocalAnnotationsState = state.copy(
    saved = state.saved - savedId,
    highlights = if (messageId.isBlank()) {
        state.highlights
    } else {
        state.highlights.filterNot { it.messageId == messageId }
    },
).sanitized()

/**
 * «רק הדגשות והערות» takeaway for one saved item: its highlighted sentences
 * (from the origin message), personal note and tags. Null when the item has
 * neither a highlight nor a note, so it is hidden in that mode.
 */
data class SavedTakeaway(
    val snippet: SavedSnippet,
    val highlights: List<String>,
    val note: String,
    val tags: List<String>,
)

fun savedTakeaway(
    snippet: SavedSnippet,
    state: LocalAnnotationsState,
): SavedTakeaway? {
    val highlights = state.highlightsFor(snippet.messageId).map { it.text }
    val note = state.noteFor(snippet.id)
    if (highlights.isEmpty() && note.isBlank()) return null
    return SavedTakeaway(
        snippet = snippet,
        highlights = highlights,
        note = note,
        tags = state.tagsFor(snippet.id),
    )
}

/** Takeaways for [snippets], in list order, skipping items with none. */
fun savedTakeaways(
    snippets: List<SavedSnippet>,
    state: LocalAnnotationsState,
): List<SavedTakeaway> = snippets.mapNotNull { savedTakeaway(it, state) }

private val localAnnotationsJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = true
}

fun encodeLocalAnnotations(state: LocalAnnotationsState): String =
    localAnnotationsJson.encodeToString(
        LocalAnnotationsState.serializer(),
        state.sanitized(),
    )

fun decodeLocalAnnotations(raw: String?): LocalAnnotationsState {
    if (raw.isNullOrBlank()) return LocalAnnotationsState()
    return runCatching {
        localAnnotationsJson.decodeFromString(LocalAnnotationsState.serializer(), raw)
            .sanitized()
    }.getOrDefault(LocalAnnotationsState())
}
