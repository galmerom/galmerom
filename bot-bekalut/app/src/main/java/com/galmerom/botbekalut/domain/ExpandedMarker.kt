package com.galmerom.botbekalut.domain

/**
 * Delivery marker for a «לאמא, פתוח» pick (1.1.6, R161-22/R161-23).
 *
 * The delivery tools write this HTML comment on its own line immediately
 * before the article's `:::details` expansion, or at the start of the
 * article when its expansion is the message-level `extended_body`. The
 * app strips the marker from rendering and opens that expansion; the
 * reader can still close it with the usual «הסתר הרחבה» pill. The
 * marker is per article, so one delivered message can mix open and
 * closed expansions.
 */
const val EXPANDED_OPEN_MARKER = "<!--BB-EXPANDED-OPEN-->"

/** True when [markdown] carries the open-expansion marker on its own line. */
fun hasExpandedOpenMarker(markdown: String): Boolean =
    markdown.lineSequence().any { it.trim() == EXPANDED_OPEN_MARKER }

/** The markdown with marker lines removed, for rendering and plain text. */
fun stripExpandedOpenMarkers(markdown: String): String =
    markdown.lineSequence()
        .filterNot { it.trim() == EXPANDED_OPEN_MARKER }
        .joinToString("\n")

/**
 * Indexes (0-based, in reading order) of the `:::details` blocks in
 * [markdown] that a marker opens: a marker opens the next details block
 * after it. A marker with no following details block opens nothing here
 * (it is the `extended_body` form, see [extendedBodyStartsOpen]).
 */
fun initiallyOpenDetailsIndexes(markdown: String): Set<Int> {
    val open = mutableSetOf<Int>()
    var detailsIndex = -1
    var markerPending = false
    var insideDetails = false
    for (rawLine in markdown.lineSequence()) {
        val line = rawLine.trim()
        when {
            line == EXPANDED_OPEN_MARKER && !insideDetails -> markerPending = true
            line.startsWith(":::details", ignoreCase = true) -> {
                detailsIndex++
                insideDetails = true
                if (markerPending) {
                    open += detailsIndex
                    markerPending = false
                }
            }
            line == ":::" -> insideDetails = false
        }
    }
    return open
}

/**
 * True when the message-level `extended_body` expansion starts open: the
 * marker is at the start of [extendedBody], or in [content] with no
 * `:::details` block after it for it to open.
 */
fun extendedBodyStartsOpen(content: String, extendedBody: String?): Boolean {
    if (extendedBody.isNullOrBlank()) return false
    if (hasExpandedOpenMarker(extendedBody)) return true
    if (!hasExpandedOpenMarker(content)) return false
    // A marker that already opens a details block is not the extended_body one.
    val markerCount = content.lineSequence().count { it.trim() == EXPANDED_OPEN_MARKER }
    return markerCount > initiallyOpenDetailsIndexes(content).size
}
