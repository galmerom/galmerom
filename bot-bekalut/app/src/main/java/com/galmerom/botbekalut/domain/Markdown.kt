package com.galmerom.botbekalut.domain

/** Readable on the light backgrounds of every theme. There is no dark mode. */
enum class MarkerColor(val argb: Long) {
    Red(0xFFC62828),
    Green(0xFF2E7D32),
    Blue(0xFF1565C0),
    Pink(0xFFAD1457),
}

enum class BadgeColor { Green, Red, Blue, Yellow, Gray }

sealed interface Inline {
    data class Text(val value: String) : Inline
    data class Code(val value: String) : Inline
    data class Style(
        val bold: Boolean,
        val italic: Boolean,
        val children: List<Inline>,
        val color: MarkerColor? = null,
        val muted: Boolean = false,
        val small: Boolean = false,
        val strike: Boolean = false,
        val highlight: Boolean = false,
    ) : Inline
    data class Link(val children: List<Inline>, val url: String, val compactLabel: String? = null) : Inline
    data class Badge(val color: BadgeColor, val children: List<Inline>) : Inline
    data class ProgressInline(val fraction: Float, val label: String) : Inline
    data class RatingInline(val score: Float, val outOf: Float) : Inline
    data class CopyInline(val text: String) : Inline
    /** `[[term|short definition]]`: only the term is shown; tapping it opens the definition. */
    data class Glossary(val term: List<Inline>, val definition: String) : Inline
    /** `{{term|Original English}}`: only the Hebrew term is shown; tapping it opens the English term. */
    data class EnglishTerm(val term: List<Inline>, val english: String) : Inline
    data object LineBreak : Inline
}

data class BulletItem(
    val level: Int = 0,
    val ordered: Boolean = false,
    val marker: String = "",
    val inlines: List<Inline> = emptyList(),
    /** Leading spaces before the marker; [level] is this divided by two. */
    val indent: Int = 0,
)

enum class CalloutKind { Tip, Warning, Info, Urgent }

data class MetricCell(val label: String, val value: String, val delta: String? = null)

sealed interface Block {
    data class Paragraph(val inlines: List<Inline>) : Block
    data class Heading(
        val level: Int,
        val inlines: List<Inline>,
        val anchor: String = "",
        /** Decorative line from a `{קו...}` / `{line...}` marker on the line right after the heading. */
        val decorativeLine: DecorativeLine? = null,
    ) : Block
    data class BulletList(val ordered: Boolean, val items: List<BulletItem>) : Block
    data class Quote(val inlines: List<Inline>) : Block
    data class Callout(val kind: CalloutKind, val inlines: List<Inline>) : Block
    data class Details(val title: List<Inline>, val bodyMarkdown: String) : Block
    data class Code(val text: String, val copyable: Boolean = true) : Block
    data class Table(val rows: List<List<String>>) : Block
    data class Image(val alt: String, val url: String) : Block
    data class ImageCarousel(val images: List<Pair<String, String>>) : Block
    data class Metrics(val cells: List<MetricCell>) : Block
    data class KeyValue(val pairs: List<Pair<String, String>>) : Block
    data class MutedCaption(val inlines: List<Inline>) : Block
    data object Rule : Block
}

fun parseMarkdown(source: String): List<Block> = finalizeMarkdownBlocks(parseMarkdownRaw(source))

private val urlPattern = Regex("""https?://[^\s<>]+""")

fun messagePlainText(message: ChatMessage): String {
    val blocks = parseMarkdown(message.content)
    val body = blocksToPlain(blocks).trim()
    val extras = message.images.map { it.url }.filter { url ->
        url.isNotBlank() && url !in message.content && url !in body
    }
    return (listOf(body) + extras).filter { it.isNotBlank() }.joinToString("\n")
}

fun blocksToPlain(blocks: List<Block>): String = buildString {
    blocks.forEach { block ->
        if (isNotEmpty()) append("\n\n")
        when (block) {
            is Block.Paragraph -> append(inlinesToPlain(block.inlines))
            is Block.Heading -> append(inlinesToPlain(block.inlines))
            is Block.Quote -> append(inlinesToPlain(block.inlines))
            is Block.Code -> append(block.text)
            is Block.BulletList -> block.items.forEachIndexed { index, item ->
                if (index > 0) append('\n')
                append(
                    item.marker.ifBlank {
                        if (item.ordered) "${index + 1}. " else if (item.level > 0) "◦ " else "• "
                    },
                )
                append(inlinesToPlain(item.inlines))
            }
            is Block.Callout -> append(inlinesToPlain(block.inlines))
            is Block.Details -> {
                append(inlinesToPlain(block.title))
                append('\n')
                append(stripGlossarySyntax(block.bodyMarkdown))
            }
            is Block.Metrics -> block.cells.forEachIndexed { index, cell ->
                if (index > 0) append('\n')
                append(cell.label)
                append(" | ")
                append(cell.value)
                cell.delta?.let { append(" | $it") }
            }
            is Block.KeyValue -> block.pairs.forEach { (k, v) ->
                append(k)
                append(": ")
                append(v)
                append('\n')
            }
            is Block.MutedCaption -> append(inlinesToPlain(block.inlines))
            is Block.ImageCarousel -> block.images.forEach { (alt, url) ->
                append(alt.ifBlank { url })
                append('\n')
            }
            is Block.Table -> block.rows.forEachIndexed { index, row ->
                if (index > 0) append('\n')
                append(row.joinToString("\t") { stripGlossarySyntax(it) })
            }
            is Block.Image -> append(block.alt.ifBlank { block.url })
            Block.Rule -> append("---")
        }
    }
}

internal fun inlinesToPlain(inlines: List<Inline>): String = buildString {
    fun walk(list: List<Inline>) {
        list.forEach { inline ->
            when (inline) {
                is Inline.Text -> append(inline.value)
                is Inline.Code -> append(inline.value)
                Inline.LineBreak -> append('\n')
                is Inline.Style -> walk(inline.children)
                is Inline.Link -> {
                    val shown = inlinesToPlain(inline.children)
                    append(shown)
                    if (inline.url.isNotBlank() && inline.url != shown) {
                        append(" (")
                        append(inline.url)
                        append(')')
                    }
                }
                is Inline.Badge -> append(inlinesToPlain(inline.children))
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

private val COLOR_MARKERS = mapOf(
    "אדום" to MarkerColor.Red,
    "red" to MarkerColor.Red,
    "ירוק" to MarkerColor.Green,
    "green" to MarkerColor.Green,
    "כחול" to MarkerColor.Blue,
    "blue" to MarkerColor.Blue,
    "ורוד" to MarkerColor.Pink,
    "pink" to MarkerColor.Pink,
)

private fun markerColor(raw: String): MarkerColor? {
    val name = raw.trim()
    if (name.isEmpty()) return null
    return COLOR_MARKERS[name] ?: COLOR_MARKERS[name.lowercase()]
}

private class ColorSpan(val color: MarkerColor, val bodyStart: Int, val bodyEnd: Int, val resume: Int)

/** A closed `{red}` / `{אדום}` span. Unknown or unclosed markers return null so they stay as text. */
private fun takeColorSpan(input: String, index: Int): ColorSpan? {
    if (input.getOrNull(index) != '{') return null
    val nameEnd = input.indexOf('}', index + 1)
    if (nameEnd < 0) return null
    val name = input.substring(index + 1, nameEnd).trim()
    if (name.isEmpty() || name.startsWith("/")) return null
    val color = markerColor(name) ?: return null
    val closer = findColorCloser(input, nameEnd + 1, color) ?: return null
    return ColorSpan(color, nameEnd + 1, closer.first, closer.second)
}

/** Index of the matching closer and the index just after it. Nested markers of the same color count. */
private fun findColorCloser(input: String, from: Int, color: MarkerColor): Pair<Int, Int>? {
    var index = from
    var depth = 1
    while (index < input.length) {
        if (input[index] == '\\' && index + 1 < input.length) {
            index += 2
            continue
        }
        if (input[index] == '{') {
            val end = input.indexOf('}', index + 1)
            if (end > index) {
                val token = input.substring(index + 1, end).trim()
                val closing = token.startsWith("/")
                val named = markerColor(if (closing) token.substring(1) else token)
                if (named == color) {
                    if (closing) {
                        depth--
                        if (depth == 0) return index to (end + 1)
                    } else {
                        depth++
                    }
                    index = end + 1
                    continue
                }
            }
        }
        index++
    }
    return null
}

internal fun parseInlines(input: String): List<Inline> {
    val out = mutableListOf<Inline>()
    val buffer = StringBuilder()
    fun flush() {
        if (buffer.isNotEmpty()) {
            appendText(out, buffer.toString())
            buffer.clear()
        }
    }
    var index = 0
    while (index < input.length) {
        val char = input[index]
        if (char == '\\' && index + 1 < input.length) {
            buffer.append(input[index + 1])
            index += 2
            continue
        }
        if (char == '\n') {
            flush()
            out += Inline.LineBreak
            index++
            continue
        }
        if (char == '`') {
            val end = input.indexOf('`', index + 1)
            if (end > index) {
                flush()
                out += Inline.Code(input.substring(index + 1, end))
                index = end + 1
                continue
            }
        }
        if ((input.startsWith("**", index) || input.startsWith("__", index)) && canOpenEmphasis(input, index)) {
            val marker = input.substring(index, index + 2)
            val end = input.indexOf(marker, index + 2)
            if (end > index) {
                flush()
                val children = parseInlines(input.substring(index + 2, end))
                if (children.isNotEmpty()) out += Inline.Style(bold = true, italic = false, children = children)
                index = end + 2
                continue
            }
        }
        if ((char == '*' || char == '_') && input.getOrNull(index + 1) != char && canOpenEmphasis(input, index)) {
            val end = findSingle(input, index + 1, char)
            if (end > index) {
                flush()
                val children = parseInlines(input.substring(index + 1, end))
                if (children.isNotEmpty()) out += Inline.Style(bold = false, italic = true, children = children)
                index = end + 1
                continue
            }
        }
        if (char == '[') {
            val glossary = parseGlossary(input, index)
            if (glossary != null) {
                flush()
                out += glossary.first
                index = glossary.second
                continue
            }
            val link = parseLink(input, index)
            if (link != null) {
                flush()
                out += link.first
                index = link.second
                continue
            }
        }
        if (input.startsWith("==", index)) {
            val end = input.indexOf("==", index + 2)
            if (end > index) {
                flush()
                val children = parseInlines(input.substring(index + 2, end))
                if (children.isNotEmpty()) {
                    out += Inline.Style(
                        bold = false,
                        italic = false,
                        highlight = true,
                        children = children,
                    )
                }
                index = end + 2
                continue
            }
        }
        if (input.startsWith("~~", index)) {
            val end = input.indexOf("~~", index + 2)
            if (end > index) {
                flush()
                val children = parseInlines(input.substring(index + 2, end))
                if (children.isNotEmpty()) {
                    out += Inline.Style(
                        bold = false,
                        italic = false,
                        strike = true,
                        children = children,
                    )
                }
                index = end + 2
                continue
            }
        }
        if (char == '{') {
            val englishTerm = parseEnglishTerm(input, index)
            if (englishTerm != null) {
                flush()
                out += englishTerm.first
                index = englishTerm.second
                continue
            }
            val tagged = takeTaggedInline(input, index)
            if (tagged != null) {
                flush()
                out += tagged.first
                index = tagged.second
                continue
            }
            val span = takeColorSpan(input, index)
            if (span != null) {
                flush()
                val children = parseInlines(input.substring(span.bodyStart, span.bodyEnd))
                if (children.isNotEmpty()) {
                    out += Inline.Style(
                        bold = false,
                        italic = false,
                        children = children,
                        color = span.color,
                    )
                }
                index = span.resume
                continue
            }
        }
        buffer.append(char)
        index++
    }
    flush()
    return out
}

private fun appendText(out: MutableList<Inline>, text: String) {
    var last = 0
    urlPattern.findAll(text).forEach { match ->
        if (match.range.first > last) out += Inline.Text(text.substring(last, match.range.first))
        var url = match.value
        var trailing = ""
        while (url.isNotEmpty() && url.last() in ".,);:]") {
            trailing = url.last() + trailing
            url = url.dropLast(1)
        }
        if (url.isNotEmpty()) {
            if (url.length > 40) {
                val label = compactUrlLabel(url)
                out += Inline.Link(listOf(Inline.Text(label)), url, compactLabel = label)
            } else {
                out += Inline.Link(listOf(Inline.Text(url)), url)
            }
        }
        if (trailing.isNotEmpty()) out += Inline.Text(trailing)
        last = match.range.last + 1
    }
    if (last < text.length) out += Inline.Text(text.substring(last))
}

private fun parseLink(input: String, start: Int): Pair<Inline.Link, Int>? {
    val labelEnd = input.indexOf(']', start + 1)
    if (labelEnd < 0 || input.getOrNull(labelEnd + 1) != '(') return null
    val urlEnd = input.indexOf(')', labelEnd + 2)
    if (urlEnd < 0) return null
    val url = input.substring(labelEnd + 2, urlEnd).trim().substringBefore(" ").trim()
    if (url.isEmpty()) return null
    val label = input.substring(start + 1, labelEnd)
    return Inline.Link(parseInlines(label), url) to (urlEnd + 1)
}

private fun canOpenEmphasis(input: String, index: Int): Boolean {
    if (index == 0) return true
    val previous = input[index - 1]
    return previous.isWhitespace() || previous in "([{\""
}

private fun findSingle(input: String, from: Int, marker: Char): Int {
    var index = from
    while (index < input.length) {
        if (input[index] == '\\') {
            index += 2
            continue
        }
        if (input[index] == marker && input.getOrNull(index + 1) != marker) return index
        index++
    }
    return -1
}


/**
 * `[[term|short definition]]` starting at [start], or null when it is not a valid
 * glossary term (no `|`, unclosed, empty term or empty definition), in which case
 * the text stays literal exactly as written. The definition is everything after the
 * first `|` up to the closing `]]`, so parentheses, commas, further `|` characters
 * and single `]` characters inside it do not break parsing.
 */
/** End index (exclusive) of a valid glossary term at [start], or null. */
internal fun glossaryEndAt(input: String, start: Int): Int? =
    parseGlossary(input, start)?.second

private fun parseGlossary(input: String, start: Int): Pair<Inline.Glossary, Int>? {
    if (!input.startsWith("[[", start)) return null
    val close = input.indexOf("]]", start + 2)
    if (close < 0) return null
    val inside = input.substring(start + 2, close)
    val pipe = inside.indexOf('|')
    if (pipe < 0) return null
    val termRaw = inside.substring(0, pipe).trim()
    val definition = inside.substring(pipe + 1).trim()
    if (termRaw.isEmpty() || definition.isEmpty()) return null
    val term = parseInlines(termRaw)
    if (term.isEmpty()) return null
    return Inline.Glossary(term, definition) to (close + 2)
}

/**
 * Plain-text form of raw markdown that is kept unparsed elsewhere (a `:::details`
 * body, a table cell): every valid `[[term|definition]]` becomes just its term,
 * everything else is left byte-for-byte as it was. Escaped `\[\[` and `[[` inside
 * inline code stay literal.
 */
internal fun stripGlossarySyntax(text: String): String {
    if ("[[" !in text && "{{" !in text) return text
    val out = StringBuilder(text.length)
    var index = 0
    while (index < text.length) {
        val char = text[index]
        if (char == '\\' && index + 1 < text.length) {
            out.append(text, index, index + 2)
            index += 2
            continue
        }
        if (char == '`') {
            val end = text.indexOf('`', index + 1)
            if (end > index) {
                out.append(text, index, end + 1)
                index = end + 1
                continue
            }
        }
        if (char == '[') {
            val glossary = parseGlossary(text, index)
            if (glossary != null) {
                out.append(inlinesToPlain(glossary.first.term))
                index = glossary.second
                continue
            }
        }
        if (char == '{') {
            val englishTerm = parseEnglishTerm(text, index)
            if (englishTerm != null) {
                out.append(inlinesToPlain(englishTerm.first.term))
                index = englishTerm.second
                continue
            }
        }
        out.append(char)
        index++
    }
    return out.toString()
}

/**
 * `{{term|Original English}}` starting at [start], or null when it is not a
 * valid English term (no `|`, unclosed, empty Hebrew term or empty English
 * term), in which case the text stays literal exactly as written. The
 * English term is everything after the first `|` up to the closing `}}`.
 * Escaped `\{\{` never reaches here (the backslash escape in [parseInlines]
 * and [stripGlossarySyntax] consumes it first) and `{{...}}` inside inline
 * code is consumed as code before this is tried.
 */
/** End index (exclusive) of a valid English term at [start], or null. */
internal fun englishTermEndAt(input: String, start: Int): Int? =
    parseEnglishTerm(input, start)?.second

internal fun parseEnglishTerm(input: String, start: Int): Pair<Inline.EnglishTerm, Int>? {
    if (!input.startsWith("{{", start)) return null
    val close = input.indexOf("}}", start + 2)
    if (close < 0) return null
    val inside = input.substring(start + 2, close)
    if ('\n' in inside) return null
    val pipe = inside.indexOf('|')
    if (pipe < 0) return null
    val termRaw = inside.substring(0, pipe).trim()
    val english = inside.substring(pipe + 1).trim()
    if (termRaw.isEmpty() || english.isEmpty()) return null
    val term = parseInlines(termRaw)
    if (term.isEmpty()) return null
    return Inline.EnglishTerm(term, english) to (close + 2)
}
