package com.galmerom.voicenotebook

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

/**
 * Static checks mirroring Android ICU regex restrictions (APP_RULES 17):
 * an unescaped `}` outside a `{m,n}` quantifier (or `\p{...}`), and an
 * unescaped `[^]]`, pass on the desktop JVM but crash on a real device with
 * `PatternSyntaxException` when the class initializes.
 *
 * Adapted from the bot-bekalut reference, extended to also extract regular
 * `Regex("...")` literals, `Pattern.compile("...")` and `"...".toRegex()`,
 * not only triple-quoted `Regex("""...""")`. Patterns built from string
 * templates are dynamic and cannot be checked statically, so they are skipped.
 */
object IcuRegexPatternRules {
    private val quantifierBody = Regex("""^\d+(?:,\d*)?$""")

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

    /** All statically-known regex literals under [root], as file name to pattern. */
    fun patternsFromMainSources(root: Path): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        if (!Files.isDirectory(root)) return out
        Files.walk(root).use { stream ->
            stream.filter { it.toString().endsWith(".kt") }.forEach { file ->
                val text = file.readText()
                stringLiterals(text).forEach { literal ->
                    val pattern = literal.pattern ?: return@forEach
                    val before = text.substring(0, literal.start).trimEnd()
                    val after = text.substring(literal.end).trimStart()
                    val isRegexArgument =
                        before.endsWith("Regex(") || before.endsWith("Pattern.compile(")
                    val isToRegexReceiver = after.startsWith(".toRegex(")
                    if (isRegexArgument || isToRegexReceiver) {
                        out += file.fileName.toString() to pattern
                    }
                }
            }
        }
        return out
    }

    private class Literal(val start: Int, val end: Int, val pattern: String?)

    /**
     * Heuristic Kotlin string-literal scanner: skips line/block comments and
     * char literals. [Literal.pattern] is the decoded value, or null when the
     * literal contains a string template (dynamic pattern).
     */
    private fun stringLiterals(text: String): List<Literal> {
        val out = mutableListOf<Literal>()
        var index = 0
        while (index < text.length) {
            when {
                text.startsWith("//", index) -> {
                    val newline = text.indexOf('\n', index)
                    index = if (newline < 0) text.length else newline + 1
                }
                text.startsWith("/*", index) -> {
                    val close = text.indexOf("*/", index + 2)
                    index = if (close < 0) text.length else close + 2
                }
                text[index] == '\'' -> {
                    index++
                    while (index < text.length && text[index] != '\n') {
                        if (text[index] == '\\') index++
                        if (index < text.length && text[index] == '\'') {
                            index++
                            break
                        }
                        index++
                    }
                }
                text.startsWith("\"\"\"", index) -> {
                    val contentStart = index + 3
                    val close = text.indexOf("\"\"\"", contentStart)
                    if (close < 0) break
                    val raw = text.substring(contentStart, close)
                    out += Literal(index, close + 3, raw.takeUnless { hasTemplate(it) })
                    index = close + 3
                }
                text[index] == '"' -> {
                    val parsed = parseRegularString(text, index)
                    if (parsed == null) {
                        index++
                    } else {
                        out += parsed
                        index = parsed.end
                    }
                }
                else -> index++
            }
        }
        return out
    }

    private fun parseRegularString(text: String, start: Int): Literal? {
        val decoded = StringBuilder()
        var dynamic = false
        var index = start + 1
        while (index < text.length) {
            when (val ch = text[index]) {
                '"' -> return Literal(start, index + 1, if (dynamic) null else decoded.toString())
                '\n' -> return null
                '\\' -> {
                    if (index + 1 >= text.length) return null
                    when (val escaped = text[index + 1]) {
                        'n' -> decoded.append('\n')
                        'r' -> decoded.append('\r')
                        't' -> decoded.append('\t')
                        'b' -> decoded.append('\b')
                        'u' -> {
                            val hex = text.substring(index + 2, minOf(index + 6, text.length))
                            val code = hex.toIntOrNull(16)
                            if (code != null && hex.length == 4) {
                                decoded.append(code.toChar())
                                index += 4
                            } else {
                                decoded.append('u')
                            }
                        }
                        else -> decoded.append(escaped)
                    }
                    index += 2
                }
                '$' -> {
                    val next = text.getOrNull(index + 1)
                    if (next == '{' || next == '_' || (next != null && next.isLetter())) {
                        dynamic = true
                    }
                    decoded.append(ch)
                    index++
                }
                else -> {
                    decoded.append(ch)
                    index++
                }
            }
        }
        return null
    }

    private fun hasTemplate(raw: String): Boolean {
        var index = 0
        while (index < raw.length) {
            if (raw[index] == '$') {
                val next = raw.getOrNull(index + 1)
                if (next == '{' || next == '_' || (next != null && next.isLetter())) return true
            }
            index++
        }
        return false
    }
}
