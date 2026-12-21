package com.galmerom.botbekalut.domain

/**
 * Blank lines between consecutive markdown blocks (from [parseMarkdown]).
 * Index 0 is always 0 (leading blanks do not add space). Index i is the blank-line run before block i.
 */
fun blankLinesBeforeEachBlock(source: String): List<Int> {
    val normalized = source
        .replace("\r\n", "\n")
        .replace('\r', '\n')
    val lines = normalized.split('\n')
    val gaps = mutableListOf<Int>()
    var index = 0
    while (index < lines.size) {
        if (gaps.isEmpty()) {
            while (index < lines.size && lines[index].isBlank()) index++
            gaps += 0
        } else {
            var blanks = 0
            while (index < lines.size && lines[index].isBlank()) {
                blanks++
                index++
            }
            if (index >= lines.size) break
            gaps += blanks
        }
        if (index >= lines.size) break
        index = indexAfterBlock(lines, index)
    }
    return gaps
}

/** Top padding in dp before block [blockIndex]; first block has no extra top padding from blanks. */
fun markdownBlockTopSpacingDp(blockIndex: Int, blankLinesBeforeEach: List<Int>): Int {
    if (blockIndex <= 0) return 0
    val blankRun = blankLinesBeforeEach.getOrElse(blockIndex) { if (blockIndex > 0) 1 else 0 }
    return markdownGapSpacingDp(blankRun)
}

fun markdownGapSpacingDp(blankLinesBetween: Int): Int {
    val effectiveLines = when {
        blankLinesBetween <= 0 -> 1
        else -> blankLinesBetween.coerceAtMost(4)
    }
    return effectiveLines * MARKDOWN_BLOCK_SPACING_DP
}

private fun indexAfterBlock(lines: List<String>, start: Int): Int {
    var index = start
    if (lines[index].trimStart().startsWith("```")) {
        index++
        while (index < lines.size && !lines[index].trimStart().startsWith("```")) index++
        if (index < lines.size) index++
        return index
    }
    if (isTableStartForSpacing(lines, index)) {
        index += 2
        while (index < lines.size && lines[index].contains('|') && lines[index].isNotBlank()) index++
        return index
    }
    val imageLine = Regex("""^!\[([^\]]*)\]\(([^)\s]+)(?:\s+"[^"]*")?\)\s*$""")
    if (imageLine.matchEntire(lines[index].trim()) != null) return index + 1
    val hrLine = Regex("""^(\*\s*){3,}|(-\s*){3,}|(_\s*){3,}$""")
    if (hrLine.matches(lines[index].trim())) return index + 1
    val headingLine = Regex("""^(#{1,6})\s+(.*)$""")
    if (headingLine.matchEntire(lines[index].trim()) != null) {
        // A decorative-line marker right after the heading belongs to the heading
        // block, so it must not shift the blank-line gaps of the following blocks.
        val marker = lines.getOrNull(index + 1)?.let { parseDecorativeLineMarker(it) }
        return index + if (marker != null) 2 else 1
    }
    if (lines[index].trimStart().startsWith(">")) {
        while (index < lines.size && lines[index].trimStart().startsWith(">")) index++
        return index
    }
    val listLine = Regex("""^\s*(?:[-*]|\d+[.)])\s+\S.*$""")
    if (listLine.matches(lines[index])) {
        while (index < lines.size && listLine.matches(lines[index])) index++
        return index
    }
    while (index < lines.size && lines[index].isNotBlank() && !startsBlockForSpacing(lines, index)) {
        index++
    }
    if (index < lines.size && lines[index].isNotBlank() && !startsBlockForSpacing(lines, index)) {
        return index + 1
    }
    return index
}

private fun isTableStartForSpacing(lines: List<String>, index: Int): Boolean {
    if (index + 1 >= lines.size) return false
    if (!lines[index].contains('|')) return false
    val sep = lines[index + 1].trim()
    return sep.contains('|') && Regex(""":?-{3,}:?""").containsMatchIn(sep)
}

private fun startsBlockForSpacing(lines: List<String>, index: Int): Boolean {
    if (index >= lines.size) return false
    if (lines[index].trimStart().startsWith("```")) return true
    if (isTableStartForSpacing(lines, index)) return true
    val line = lines[index].trim()
    if (Regex("""^!\[([^\]]*)\]\(([^)\s]+)""").containsMatchIn(line)) return true
    if (Regex("""^(\*\s*){3,}|(-\s*){3,}|(_\s*){3,}$""").matches(line)) return true
    if (Regex("""^(#{1,6})\s+""").containsMatchIn(line)) return true
    if (line.startsWith(">")) return true
    if (Regex("""^\s*(?:[-*]|\d+[.)])\s+\S""").containsMatchIn(lines[index])) return true
    return false
}