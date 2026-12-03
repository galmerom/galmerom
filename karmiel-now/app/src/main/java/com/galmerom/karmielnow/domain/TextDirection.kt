package com.galmerom.karmielnow.domain

enum class BlockDirection {
    Rtl,
    Ltr,
}

/**
 * Direction of one text block from its first strong character.
 * Hebrew and Arabic are RTL. Latin is LTR.
 * Leading emoji, digits, punctuation, and http(s) URLs are skipped.
 */
fun blockDirection(text: String): BlockDirection {
    var index = 0
    while (index < text.length) {
        if (text.startsWith("https://", index) || text.startsWith("http://", index)) {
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
