package com.galmerom.karmielnow

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

/**
 * Static checks mirroring Android ICU regex restrictions: an unescaped `}`
 * outside a `{m,n}` quantifier or `\p{...}` / `\P{...}`, and an unescaped
 * `[^]]`, crash on Android's ICU regex engine even though they compile and
 * run on the JVM. Adapted from the bot-bekalut reference; extraction covers
 * both `Regex("...")` / `Pattern.compile("...")` regular strings and
 * triple-quoted raw strings.
 */
object IcuRegexPatternRules {
    private val quantifierBody = Regex("""^\d+(?:,\d*)?$""")
    private val literalStarts = listOf("Regex(", "Pattern.compile(")

    fun findViolations(pattern: String, sourceHint: String = pattern): List<String> {
        val issues = mutableListOf<String>()
        if (pattern.contains("[^]]")) {
            issues += "$sourceHint: use [^\\]] instead of [^]]"
        }
        var index = 0
        while (index < pattern.length) {
            when (val ch = pattern[index]) {
                '\\' -> {
                    if (index + 2 < pattern.length &&
                        (pattern[index + 1] == 'p' || pattern[index + 1] == 'P') &&
                        pattern[index + 2] == '{'
                    ) {
                        val close = pattern.indexOf('}', index + 3)
                        if (close >= 0) {
                            index = close + 1
                            continue
                        }
                    }
                    index += 2
                }
                '{' -> {
                    val close = pattern.indexOf('}', startIndex = index + 1)
                    if (close < 0) {
                        issues += "$sourceHint: unclosed { at $index"
                        break
                    }
                    val body = pattern.substring(index + 1, close)
                    if (quantifierBody.matches(body)) {
                        index = close + 1
                    } else {
                        index++
                    }
                }
                '}' -> {
                    issues += "$sourceHint: unescaped } at $index"
                    index++
                }
                else -> index++
            }
        }
        return issues
    }

    /** Every string-literal pattern passed to Regex(...) / Pattern.compile(...) under [root]. */
    fun patternsFromMainSources(root: Path): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        if (!Files.isDirectory(root)) return out
        Files.walk(root).use { stream ->
            stream.filter { it.toString().endsWith(".kt") }.forEach { file ->
                val text = file.readText()
                var index = 0
                while (index < text.length) {
                    val start = literalStarts
                        .map { text.indexOf(it, index) }
                        .filter { it >= 0 }
                        .minOrNull() ?: break
                    val openParen = text.indexOf('(', start)
                    var cursor = openParen + 1
                    while (cursor < text.length && text[cursor].isWhitespace()) cursor++
                    when {
                        text.startsWith("\"\"\"", cursor) -> {
                            val contentStart = cursor + 3
                            val end = text.indexOf("\"\"\"", contentStart)
                            if (end < 0) break
                            out += file.fileName.toString() to text.substring(contentStart, end)
                            index = end + 3
                        }
                        cursor < text.length && text[cursor] == '"' -> {
                            val (value, end) = readRegularString(text, cursor)
                            if (value != null) out += file.fileName.toString() to value
                            index = end
                        }
                        else -> index = openParen + 1
                    }
                }
            }
        }
        return out
    }

    /** Read a Kotlin regular string literal at [start] (the opening quote), unescaping it. */
    private fun readRegularString(text: String, start: Int): Pair<String?, Int> {
        val value = StringBuilder()
        var index = start + 1
        while (index < text.length) {
            when (val ch = text[index]) {
                '"' -> return value.toString() to index + 1
                '\n' -> return null to index
                '\\' -> {
                    if (index + 1 >= text.length) return null to text.length
                    when (val esc = text[index + 1]) {
                        'n' -> { value.append('\n'); index += 2 }
                        't' -> { value.append('\t'); index += 2 }
                        'r' -> { value.append('\r'); index += 2 }
                        'b' -> { value.append('\b'); index += 2 }
                        'u' -> {
                            val hex = text.substring(index + 2, minOf(index + 6, text.length))
                            val code = hex.toIntOrNull(16)
                            if (code == null) return null to index + 2
                            value.append(code.toChar())
                            index += 6
                        }
                        else -> { value.append(esc); index += 2 }
                    }
                }
                else -> { value.append(ch); index++ }
            }
        }
        return null to text.length
    }
}
