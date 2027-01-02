package com.galmerom.botbekalut.domain

private val imageLine = Regex("""^!\[([^\]]*)\]\(([^)\s]+)(?:\s+"[^"]*")?\)\s*$""")
private val headingLine = Regex("""^(#{1,6})\s+(.*)$""")
private val hrLine = Regex("""^(\*\s*){3,}|(-\s*){3,}|(_\s*){3,}$""")
private val separatorCell = Regex(""":?-{3,}:?""")
private val inlineImage = Regex("""!\[([^\]]*)\]\(([^)\s]+)(?:\s+"[^"]*")?\)""")
private val listMarker = Regex("""^(\s*)(?:(\d+)[.)]|([-+*]))\s+(.*)$""")
private val mutedLine = Regex("""^-#\s+(.*)$""")
private val detailsStart = Regex("""^:::details\s+(.*)$""", RegexOption.IGNORE_CASE)
private val detailsEnd = Regex("""^:::\s*$""")
private val calloutLine = Regex("""^\[!([^\]]+)\]\s*(.*)$""", RegexOption.IGNORE_CASE)
private val copyTag = Regex("""^\{(?:copy|העתק):([^\}]*)\}""", RegexOption.IGNORE_CASE)
private val barTag = Regex("""^\{(?:bar|בר):([^\}]*)\}""", RegexOption.IGNORE_CASE)
private val ratingTag = Regex("""^\{(?:rating|דירוג):([^\}]*)\}""", RegexOption.IGNORE_CASE)

private val MUTED_TAGS = setOf("אפור", "gray")
private val SMALL_TAGS = setOf("קטן", "small")

private val BADGE_TAGS = mapOf(
    "תג-ירוק" to BadgeColor.Green,
    "badge-green" to BadgeColor.Green,
    "תג-אדום" to BadgeColor.Red,
    "badge-red" to BadgeColor.Red,
    "תג-כחול" to BadgeColor.Blue,
    "badge-blue" to BadgeColor.Blue,
    "תג-צהוב" to BadgeColor.Yellow,
    "badge-yellow" to BadgeColor.Yellow,
    "תג-אפור" to BadgeColor.Gray,
    "badge-gray" to BadgeColor.Gray,
)

fun compactUrlLabel(url: String): String {
    val trimmed = url.trim()
    return runCatching {
        val host = java.net.URI(trimmed).host.orEmpty().removePrefix("www.")
        if (host.isNotBlank()) host else trimmed.take(40)
    }.getOrDefault(trimmed.take(40))
}

internal fun takeTaggedInline(input: String, index: Int): Pair<Inline, Int>? {
    if (input.getOrNull(index) != '{') return null
    val slice = input.substring(index)
    copyTag.find(slice)?.let { match ->
        return Inline.CopyInline(match.groupValues[1]) to (index + match.range.last + 1)
    }
    barTag.find(slice)?.let { match ->
        parseBarSpec(match.groupValues[1])?.let { (fraction, label) ->
            return Inline.ProgressInline(fraction, label) to (index + match.range.last + 1)
        }
    }
    ratingTag.find(slice)?.let { match ->
        parseRatingSpec(match.groupValues[1])?.let { (score, outOf) ->
            return Inline.RatingInline(score, outOf) to (index + match.range.last + 1)
        }
    }
  takeNamedSpan(input, index)?.let { return it }
    return null
}

private fun takeNamedSpan(input: String, index: Int): Pair<Inline, Int>? {
    val nameEnd = input.indexOf('}', index + 1)
    if (nameEnd < 0) return null
    val name = input.substring(index + 1, nameEnd).trim()
    if (name.isEmpty() || name.startsWith("/")) return null
    val badgeColor = BADGE_TAGS[name] ?: BADGE_TAGS[name.lowercase()]
    val muted = name in MUTED_TAGS || name.lowercase() in MUTED_TAGS
    val small = name in SMALL_TAGS || name.lowercase() in SMALL_TAGS
    if (badgeColor == null && !muted && !small) return null
    val closerKey = if (badgeColor != null) name else name
    val closer = findNamedCloser(input, nameEnd + 1, closerKey) ?: return null
    val body = parseInlines(input.substring(nameEnd + 1, closer.first))
    if (body.isEmpty()) return null
    val inline: Inline = when {
        badgeColor != null -> Inline.Badge(badgeColor, body)
        muted -> Inline.Style(muted = true, bold = false, italic = false, children = body)
        else -> Inline.Style(small = true, muted = true, bold = false, italic = false, children = body)
    }
    return inline to closer.second
}

private fun findNamedCloser(input: String, from: Int, tagName: String): Pair<Int, Int>? {
    val closeToken = "{/$tagName}"
    val index = input.indexOf(closeToken, from, ignoreCase = true)
    if (index < 0) return null
    return index to (index + closeToken.length)
}

private fun parseBarSpec(raw: String): Pair<Float, String>? {
    val value = raw.trim()
    if (value.isEmpty()) return null
    val slash = value.indexOf('/')
    if (slash > 0) {
        val left = value.substring(0, slash).toFloatOrNull() ?: return null
        val right = value.substring(slash + 1).toFloatOrNull() ?: return null
        if (right <= 0f) return null
        return (left / right).coerceIn(0f, 1f) to value
    }
    val pct = value.removeSuffix("%").toFloatOrNull() ?: return null
    return (pct / 100f).coerceIn(0f, 1f) to "${pct.toInt()}%"
}

private fun parseRatingSpec(raw: String): Pair<Float, Float>? {
    val parts = raw.trim().split('/')
    if (parts.size != 2) return null
    val score = parts[0].toFloatOrNull() ?: return null
    val outOf = parts[1].toFloatOrNull() ?: return null
  if (outOf <= 0f) return null
    return score to outOf
}

internal fun parseMarkdownRaw(source: String): List<Block> {
    val normalized = inlineImage.replace(source.replace("\r\n", "\n").replace('\r', '\n')) { match ->
        "\n\n![${match.groupValues[1]}](${match.groupValues[2]})\n\n"
    }
    val lines = normalized.split('\n')
    val blocks = mutableListOf<Block>()
    var index = 0
    while (index < lines.size) {
        if (lines[index].isBlank()) {
            index++
            continue
        }
        // «לאמא, פתוח» delivery marker: never rendered (R161-22).
        if (lines[index].trim() == EXPANDED_OPEN_MARKER) {
            index++
            continue
        }
        if (lines[index].trimStart().startsWith("```")) {
            val fence = lines[index].trimStart().removePrefix("```").trim()
            val body = StringBuilder()
            index++
            while (index < lines.size && !lines[index].trimStart().startsWith("```")) {
                if (body.isNotEmpty()) body.append('\n')
                body.append(lines[index])
                index++
            }
            if (index < lines.size) index++
            val text = body.toString()
            when (fence.lowercase()) {
                "metrics" -> blocks += parseMetricsBlock(text)
                "kv" -> blocks += parseKeyValueBlock(text)
                else -> blocks += Block.Code(text)
            }
            continue
        }
        if (isTableStart(lines, index)) {
            val header = splitRow(lines[index])
            index += 2
            val rows = mutableListOf(header)
            while (index < lines.size && lines[index].contains('|') && lines[index].isNotBlank()) {
                rows += splitRow(lines[index])
                index++
            }
            blocks += Block.Table(normalizeTable(rows))
            continue
        }
        val imageMatch = imageLine.matchEntire(lines[index].trim())
        if (imageMatch != null) {
            blocks += Block.Image(imageMatch.groupValues[1], imageMatch.groupValues[2])
            index++
            continue
        }
        if (isHr(lines[index])) {
            blocks += Block.Rule
            index++
            continue
        }
        mutedLine.matchEntire(lines[index].trim())?.let { match ->
            blocks += Block.MutedCaption(parseInlines(match.groupValues[1]))
            index++
            continue
        }
        detailsStart.matchEntire(lines[index].trim())?.let { match ->
            val title = parseInlines(match.groupValues[1])
            index++
            val bodyLines = mutableListOf<String>()
            while (index < lines.size && !detailsEnd.matches(lines[index].trim())) {
                bodyLines += lines[index]
                index++
            }
            if (index < lines.size) index++
            blocks += Block.Details(title, bodyLines.joinToString("\n"))
            continue
        }
        val headingMatch = headingLine.matchEntire(lines[index].trim())
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length
            val text = headingMatch.groupValues[2]
            // A {קו...} / {line...} marker on the line right after the heading draws a
            // decorative line under it and is not rendered as text. The same marker
            // anywhere else stays a plain paragraph, unchanged.
            val decorative = lines.getOrNull(index + 1)?.let { parseDecorativeLineMarker(it) }
            blocks += Block.Heading(
                level,
                parseInlines(text),
                anchor = headingAnchor(stripGlossarySyntax(text)),
                decorativeLine = decorative,
            )
            index += if (decorative != null) 2 else 1
            continue
        }
        if (lines[index].trimStart().startsWith(">")) {
            val parts = mutableListOf<String>()
            while (index < lines.size && lines[index].trimStart().startsWith(">")) {
                parts += lines[index].trimStart().removePrefix(">").trimStart()
                index++
            }
            val joined = parts.joinToString("\n")
            val callout = parseCallout(joined)
            if (callout != null) {
                blocks += callout
            } else {
                blocks += Block.Quote(parseInlines(joined))
            }
            continue
        }
        if (isListStart(lines[index])) {
            val parsed = parseListBlock(lines, index)
            blocks += parsed.block
            index = parsed.nextIndex
            continue
        }
        val paragraph = mutableListOf<String>()
        while (index < lines.size && lines[index].isNotBlank() && !startsBlock(lines, index)) {
            paragraph += lines[index].trimEnd()
            index++
        }
        if (paragraph.isEmpty() && index < lines.size) {
            paragraph += lines[index].trimEnd()
            index++
        }
        if (paragraph.isNotEmpty()) {
            blocks += Block.Paragraph(parseInlines(paragraph.joinToString("\n")))
        }
    }
    return blocks
}

fun finalizeMarkdownBlocks(blocks: List<Block>): List<Block> = groupImageCarousels(blocks)

fun groupImageCarousels(blocks: List<Block>): List<Block> {
    val out = mutableListOf<Block>()
    var index = 0
    while (index < blocks.size) {
        val block = blocks[index]
        if (block is Block.Image) {
            val images = mutableListOf(block.alt to block.url)
            var next = index + 1
            while (next < blocks.size && blocks[next] is Block.Image) {
                val image = blocks[next] as Block.Image
                images += image.alt to image.url
                next++
            }
            if (images.size >= 2) {
                out += Block.ImageCarousel(images)
                index = next
                continue
            }
        }
        out += block
        index++
    }
    return out
}

fun headingAnchors(blocks: List<Block>): List<Pair<String, String>> {
    val headings = blocks.filterIsInstance<Block.Heading>().filter { it.level == 2 }
    return headings.map { it.anchor to inlinesToPlainHeading(it.inlines) }
}

private fun inlinesToPlainHeading(inlines: List<Inline>): String = buildString {
    inlines.forEach { inline ->
        when (inline) {
            is Inline.Text -> append(inline.value)
            is Inline.Code -> append(inline.value)
            Inline.LineBreak -> append(' ')
            is Inline.Style -> append(inlinesToPlainHeading(inline.children))
            is Inline.Glossary -> append(inlinesToPlainHeading(inline.term))
            is Inline.EnglishTerm -> append(inlinesToPlainHeading(inline.term))
            is Inline.Link -> append(inline.children.joinToString("") { if (it is Inline.Text) it.value else "" })
            else -> Unit
        }
    }
}.trim()

fun headingAnchor(title: String): String =
    title.trim()
        .lowercase()
        .replace(Regex("""\s+"""), "-")
        .replace(Regex("""[^\p{L}\p{N}-]"""), "")
        .ifBlank { "section" }

fun isLinkOnlyParagraph(inlines: List<Inline>): Boolean {
    val meaningful = inlines.filter { it !is Inline.LineBreak }
    if (meaningful.isEmpty()) return false
    var onlyLinks = true
    for (inline in meaningful) {
        when (inline) {
            is Inline.Link -> Unit
            is Inline.Text -> {
                val t = inline.value.trim()
                if (t.isEmpty()) continue
                if (!t.all { it in "·|, " }) onlyLinks = false
            }
            else -> onlyLinks = false
        }
    }
    return onlyLinks && meaningful.any { it is Inline.Link }
}

fun linksFromParagraph(inlines: List<Inline>): List<Inline.Link> =
    inlines.filterIsInstance<Inline.Link>()

private fun parseMetricsBlock(text: String): Block.Metrics {
    val cells = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { line ->
            val parts = line.split('|').map { it.trim() }
            MetricCell(
                label = parts.getOrElse(0) { "" },
                value = parts.getOrElse(1) { "" },
                delta = parts.getOrNull(2)?.takeIf { it.isNotBlank() },
            )
        }
        .take(3)
        .toList()
    return Block.Metrics(cells)
}

private fun parseKeyValueBlock(text: String): Block.KeyValue {
    val pairs = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && ':' in it }
        .map { line ->
            val split = line.indexOf(':')
            line.substring(0, split).trim() to line.substring(split + 1).trim()
        }
        .toList()
    return Block.KeyValue(pairs)
}

private fun parseCallout(joined: String): Block.Callout? {
    val firstLine = joined.lineSequence().firstOrNull()?.trim().orEmpty()
    val match = calloutLine.matchEntire(firstLine) ?: return null
    val kind = when (match.groupValues[1].lowercase()) {
        "tip", "טיפ" -> CalloutKind.Tip
        "warning", "אזהרה" -> CalloutKind.Warning
        "info", "מידע" -> CalloutKind.Info
        "urgent", "דחוף" -> CalloutKind.Urgent
        else -> return null
    }
    val rest = buildList {
        val tail = match.groupValues[2].trim()
        if (tail.isNotEmpty()) add(tail)
        joined.lineSequence().drop(1).forEach { add(it) }
    }.joinToString("\n")
    return Block.Callout(kind, parseInlines(rest.trim()))
}

private data class ListParse(val block: Block.BulletList, val nextIndex: Int)

private fun parseListBlock(lines: List<String>, start: Int): ListParse {
    val first = lines[start]
    val firstMatch = listMarker.matchEntire(first) ?: return ListParse(
        Block.BulletList(false, emptyList()),
        start + 1,
    )
    val ordered = firstMatch.groupValues[2].isNotEmpty()
    val items = mutableListOf<BulletItem>()
    var index = start
    while (index < lines.size) {
        val line = lines[index]
        if (line.isBlank()) {
            val peek = index + 1
            if (peek < lines.size && isListContinuation(lines[peek], items.lastOrNull()?.level ?: 0)) {
                index++
                continue
            }
            break
        }
        val markerMatch = listMarker.matchEntire(line)
        if (markerMatch != null) {
            val level = (markerMatch.groupValues[1].length / 2).coerceAtLeast(0)
            val itemOrdered = markerMatch.groupValues[2].isNotEmpty()
            if (items.isNotEmpty() && itemOrdered != ordered) break
            val content = markerMatch.groupValues[4]
            val buffer = StringBuilder(content)
            index++
            while (index < lines.size) {
                val next = lines[index]
                if (next.isBlank()) {
                    val after = index + 1
                    if (after < lines.size && isListContinuation(lines[after], level)) {
                        index++
                        continue
                    }
                    break
                }
                if (listMarker.matchEntire(next) != null) break
                if (isListContinuation(next, level)) {
                    if (buffer.isNotEmpty()) buffer.append('\n')
                    buffer.append(next.trimStart().removePrefix("  ").removePrefix(" "))
                    index++
                } else {
                    break
                }
            }
            items += BulletItem(
                level = level,
                ordered = itemOrdered,
                marker = "",
                inlines = parseInlines(buffer.toString()),
                indent = markerMatch.groupValues[1].length,
            )
            continue
        }
        break
    }
    return ListParse(Block.BulletList(ordered, items), index)
}

private fun isListContinuation(line: String, itemLevel: Int): Boolean {
    val spaces = line.takeWhile { it == ' ' }.length
    return spaces >= 2 && listMarker.matchEntire(line) == null
}

private fun isListStart(line: String): Boolean = listMarker.matchEntire(line) != null

private fun startsBlock(lines: List<String>, index: Int): Boolean {
    val line = lines[index]
    val trimmed = line.trim()
    if (trimmed.startsWith("```")) return true
    if (headingLine.matches(trimmed)) return true
    if (trimmed.startsWith(">")) return true
    if (isListStart(line)) return true
    if (imageLine.matches(trimmed)) return true
    if (isHr(line)) return true
    if (isTableStart(lines, index)) return true
    if (mutedLine.matches(trimmed)) return true
    if (detailsStart.matches(trimmed)) return true
    return false
}

private fun isHr(line: String): Boolean = hrLine.matches(line.trim())

private fun isTableStart(lines: List<String>, index: Int): Boolean {
    val next = lines.getOrNull(index + 1) ?: return false
    if (!lines[index].contains('|')) return false
    return isSeparator(next)
}

private fun isSeparator(line: String): Boolean {
    if (!line.contains('-') || !line.contains('|')) return false
    val cells = splitRow(line)
    return cells.isNotEmpty() && cells.all { separatorCell.matches(it.replace(" ", "")) }
}

/**
 * Splits a table row on cell-boundary pipes. A `|` inside a valid
 * `[[term|definition]]` glossary term or `{{term|English}}` English term
 * (same validity rules as the inline parser, including further pipes inside
 * the definition) is not a cell boundary, so the cell keeps the whole term.
 * A malformed term, an escaped opener and a term inside inline code keep
 * the old splitting, as do escaped pipes, leading/trailing pipes and
 * empty cells.
 */
private fun splitRow(line: String): List<String> {
    var value = line.trim()
    if (value.startsWith("|")) value = value.drop(1)
    if (value.endsWith("|")) value = value.dropLast(1)
    if ("[[" !in value && "{{" !in value) return value.split('|').map { it.trim() }
    val cells = mutableListOf<String>()
    var cellStart = 0
    var index = 0
    var inCode = false
    while (index < value.length) {
        when {
            value.startsWith("\\[\\[", index) -> index += 4
            value.startsWith("\\{\\{", index) -> index += 4
            value[index] == '`' -> {
                inCode = !inCode
                index++
            }
            !inCode && value.startsWith("[[", index) -> {
                val end = glossaryEndAt(value, index)
                index = if (end != null) end else index + 2
            }
            !inCode && value.startsWith("{{", index) -> {
                val end = englishTermEndAt(value, index)
                index = if (end != null) end else index + 2
            }
            value[index] == '|' -> {
                cells += value.substring(cellStart, index).trim()
                index++
                cellStart = index
            }
            else -> index++
        }
    }
    cells += value.substring(cellStart).trim()
    return cells
}

private fun normalizeTable(rows: List<List<String>>): List<List<String>> {
    val width = rows.maxOf { it.size }
    return rows.map { row -> List(width) { index -> row.getOrElse(index) { "" } } }
}

fun tableColumnNumeric(rows: List<List<String>>, column: Int): Boolean {
    if (rows.size <= 1) return false
    return rows.drop(1).all { row ->
        val cell = row.getOrNull(column).orEmpty().trim()
        cell.isEmpty() || cell.matches(Regex("""^[+\-]?[\d,.]+%?$""")) ||
            cell.matches(Regex("""^[$₪][\d,.]+$"""))
    }
}