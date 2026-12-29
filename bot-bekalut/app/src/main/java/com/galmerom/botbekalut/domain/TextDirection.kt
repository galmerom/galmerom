package com.galmerom.botbekalut.domain

enum class BlockDirection {
    Rtl,
    Ltr,
}

const val BIDI_LRI = "\u2066"
const val BIDI_PDI = "\u2069"

/** Wraps inline code and URLs so they stay left-to-right inside either paragraph direction. */
fun ltrIsolate(value: String): String {
    if (value.isEmpty()) return value
    if (value.startsWith(BIDI_LRI) && value.endsWith(BIDI_PDI)) return value
    return BIDI_LRI + value + BIDI_PDI
}

private val EMBEDDED_CURRENCY = Regex("""(?:\$[\d,]+(?:\.\d+)?)|(?:₪[\d,]+(?:\.\d+)?)""")
private val EMBEDDED_SIGNED = Regex("""[+−][\d,]+(?:\.\d+)?%?""")
private val EMBEDDED_ASCII_MINUS = Regex("""-[\d,]+(?:\.\d+)?%?""")

private fun isLetterOrDigit(ch: Char): Boolean = ch.isLetter() || ch.isDigit()

private fun wrapSegmentEmbeddedLtr(segment: String): String {
    val out = StringBuilder()
    var index = 0
    while (index < segment.length) {
        val tail = segment.substring(index)
        val currency = EMBEDDED_CURRENCY.matchAt(tail, 0)
        if (currency != null) {
            out.append(ltrIsolate(currency.value))
            index += currency.value.length
            continue
        }
        val signed = EMBEDDED_SIGNED.matchAt(tail, 0)
        if (signed != null) {
            out.append(ltrIsolate(signed.value))
            index += signed.value.length
            continue
        }
        val asciiMinus = EMBEDDED_ASCII_MINUS.matchAt(tail, 0)
        if (asciiMinus != null) {
            val prev = segment.getOrNull(index - 1)
            if (prev != null && isLetterOrDigit(prev)) {
                out.append(segment[index])
                index++
            } else {
                out.append(ltrIsolate(asciiMinus.value))
                index += asciiMinus.value.length
            }
            continue
        }
        out.append(segment[index])
        index++
    }
    return out.toString()
}

/**
 * Wraps embedded LTR numeric fragments (e.g. `+3.7%`, `$16.5`) in isolates.
 * Skips spans that already use LRI/PDI from the bot (e.g. `⁦+1.3%⁩`).
 */
fun wrapEmbeddedLtrRuns(text: String): String {
    if (text.isEmpty()) return text
    val out = StringBuilder()
    var cursor = 0
    while (cursor < text.length) {
        if (text.startsWith(BIDI_LRI, cursor)) {
            val close = text.indexOf(BIDI_PDI, cursor + 1)
            if (close >= 0) {
                out.append(text, cursor, close + BIDI_PDI.length)
                cursor = close + BIDI_PDI.length
                continue
            }
        }
        val nextIsolate = text.indexOf(BIDI_LRI, cursor).let { if (it < 0) text.length else it }
        val segment = text.substring(cursor, nextIsolate)
        out.append(wrapSegmentEmbeddedLtr(segment))
        cursor = nextIsolate
    }
    return out.toString()
}

/** Applies [wrapEmbeddedLtrRuns] to text nodes when the block is RTL. */
fun inlinesForRtlBidi(inlines: List<Inline>): List<Inline> =
    inlines.map { inline ->
        when (inline) {
            is Inline.Text -> Inline.Text(wrapEmbeddedLtrRuns(inline.value))
            is Inline.Style -> inline.copy(children = inlinesForRtlBidi(inline.children))
            is Inline.Link -> inline.copy(children = inlinesForRtlBidi(inline.children))
            is Inline.Glossary -> inline.copy(term = inlinesForRtlBidi(inline.term))
            is Inline.EnglishTerm -> inline.copy(term = inlinesForRtlBidi(inline.term))
            else -> inline
        }
    }

/** Counts consecutive LRI + PDI pairs; used to ensure bot isolates are not re-wrapped. */
fun countBidiIsolatePairs(text: String): Int {
    var count = 0
    var index = 0
    while (index < text.length) {
        if (!text.startsWith(BIDI_LRI, index)) {
            index++
            continue
        }
        val close = text.indexOf(BIDI_PDI, index + 1)
        if (close < 0) break
        count++
        index = close + BIDI_PDI.length
    }
    return count
}

/**
 * Direction of one chat block from its first strong character.
 * Hebrew and Arabic are RTL. Latin is LTR.
 * Leading emoji, digits, punctuation, markdown markers, and http(s) URLs are skipped.
 * When nothing strong remains, the block is LTR (a bare URL, number, or emoji).
 */
fun blockDirection(text: String): BlockDirection {
    var index = 0
    while (index < text.length) {
        if (isUrlAt(text, index)) {
            index = skipUrl(text, index)
            continue
        }
        val codePoint = text.codePointAt(index)
        val width = Character.charCount(codePoint)
        if (!isSkippable(codePoint)) {
            when (Character.getDirectionality(codePoint)) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE,
                -> return BlockDirection.Rtl
                Character.DIRECTIONALITY_LEFT_TO_RIGHT,
                Character.DIRECTIONALITY_LEFT_TO_RIGHT_EMBEDDING,
                Character.DIRECTIONALITY_LEFT_TO_RIGHT_OVERRIDE,
                -> return BlockDirection.Ltr
            }
        }
        index += width
    }
    return BlockDirection.Ltr
}

/** Visible text used to choose direction. Link targets are omitted; labels are kept. */
fun inlineDirectionSource(inlines: List<Inline>): String = buildString {
    fun walk(list: List<Inline>) {
        list.forEach { inline ->
            when (inline) {
                is Inline.Text -> append(inline.value)
                is Inline.Code -> append(inline.value)
                Inline.LineBreak -> append('\n')
                is Inline.Style -> walk(inline.children)
                is Inline.Link -> walk(inline.children)
                is Inline.Badge -> walk(inline.children)
                is Inline.ProgressInline -> append(inline.label)
                is Inline.RatingInline -> append("${inline.score}")
                is Inline.CopyInline -> append(inline.text)
                is Inline.Glossary -> walk(inline.term)
                is Inline.EnglishTerm -> walk(inline.term)
            }
        }
    }
    walk(inlines)
}

/** Splits a block on hard line breaks so each line can choose its own direction. */
fun splitInlineLines(inlines: List<Inline>): List<List<Inline>> {
    val lines = mutableListOf<List<Inline>>()
    val current = mutableListOf<Inline>()
    inlines.forEach { inline ->
        if (inline is Inline.LineBreak) {
            if (current.isNotEmpty()) {
                lines += current.toList()
                current.clear()
            }
        } else {
            current += inline
        }
    }
    if (current.isNotEmpty()) lines += current.toList()
    return lines
}

private fun isUrlAt(text: String, index: Int): Boolean =
    text.startsWith("https://", index) || text.startsWith("http://", index)

private fun skipUrl(text: String, start: Int): Int {
    var index = start
    while (index < text.length) {
        val char = text[index]
        if (char.isWhitespace() || char == ')' || char == '>' || char == '"') break
        index++
    }
    return index
}

private fun isSkippable(codePoint: Int): Boolean {
    if (Character.isWhitespace(codePoint) || Character.isDigit(codePoint)) return true
    return when (Character.getType(codePoint)) {
        Character.DASH_PUNCTUATION.toInt(),
        Character.START_PUNCTUATION.toInt(),
        Character.END_PUNCTUATION.toInt(),
        Character.CONNECTOR_PUNCTUATION.toInt(),
        Character.OTHER_PUNCTUATION.toInt(),
        Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
        Character.FINAL_QUOTE_PUNCTUATION.toInt(),
        Character.MATH_SYMBOL.toInt(),
        Character.CURRENCY_SYMBOL.toInt(),
        Character.MODIFIER_SYMBOL.toInt(),
        Character.OTHER_SYMBOL.toInt(),
        Character.SPACE_SEPARATOR.toInt(),
        Character.LINE_SEPARATOR.toInt(),
        Character.PARAGRAPH_SEPARATOR.toInt(),
        Character.FORMAT.toInt(),
        Character.SURROGATE.toInt(),
        Character.NON_SPACING_MARK.toInt(),
        Character.ENCLOSING_MARK.toInt(),
        Character.COMBINING_SPACING_MARK.toInt(),
        -> true
        else -> false
    }
}
