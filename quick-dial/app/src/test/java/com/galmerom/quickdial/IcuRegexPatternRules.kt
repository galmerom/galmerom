package com.galmerom.quickdial

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

/**
 * Static checks mirroring Android ICU regex restrictions (APP_RULES rule 17).
 *
 * The Android ICU regex engine is stricter than the desktop JVM: an
 * unescaped `}` outside a `{m,n}` quantifier or `\p{...}`, an unescaped
 * `]` outside a character class, `[^]]`, or `}` inside `[^}]` pass unit
 * tests on the computer but crash the app on a real phone with
 * `PatternSyntaxException` / `ExceptionInInitializerError`. Always escape
 * `\]`, `\}`, `[^\]]`, `[^\}]` in app regexes.
 *
 * Adapted from Bot Bekalut's checker, extended for Quick Dial: the
 * reference only scanned raw-string literals, but this app writes its
 * patterns as regular strings, so the scanner also reads regular string
 * literals (decoding Kotlin escapes), `Pattern.compile(...)`, and
 * `"...".toRegex()`.
 *
 * Known limits: a pattern passed through a variable or built by string
 * concatenation is not seen (only the literal at the call site is), a
 * `${...}` template inside a pattern literal is replaced by `x`, and a
 * call written inside a comment is scanned as if it were code.
 */
object IcuRegexPatternRules {
    private val quantifierBody = Regex("""^\d+(?:,\d*)?$""")

    fun findViolations(pattern: String, sourceHint: String = pattern): List<String> {
        val issues = mutableListOf<String>()
        var index = 0
        var classDepth = 0
        // Index of the first content character of the outermost class,
        // i.e. just after `[` or `[^`. A `]` there is a literal `]` in
        // Java (`[^]]`) but is not ICU-safe; it must be written `[^\]]`.
        var classContentStart = -1
        while (index < pattern.length) {
            when (val ch = pattern[index]) {
                '\\' -> {
                    if (index + 1 >= pattern.length) {
                        issues += "$sourceHint: trailing backslash at $index"
                        index++
                    } else if ((pattern[index + 1] == 'p' || pattern[index + 1] == 'P') &&
                        index + 2 < pattern.length && pattern[index + 2] == '{'
                    ) {
                        val close = pattern.indexOf('}', index + 3)
                        if (close < 0) {
                            issues += "$sourceHint: unclosed \\p{ at $index"
                            break
                        }
                        index = close + 1
                    } else {
                        index += 2
                    }
                }
                '[' -> {
                    // A `[` as the first class character is a literal, not nesting.
                    val literalFirstChar = classDepth > 0 && index == classContentStart
                    if (!literalFirstChar) {
                        if (classDepth == 0) {
                            classContentStart = index + 1 +
                                if (index + 1 < pattern.length && pattern[index + 1] == '^') 1 else 0
                        }
                        classDepth++
                    }
                    index++
                }
                ']' -> {
                    when {
                        classDepth == 0 ->
                            issues += "$sourceHint: unescaped ] outside a character class at $index, use \\]"
                        classDepth == 1 && index == classContentStart ->
                            issues += "$sourceHint: unescaped ] as first character of a class at $index, use [^\\]]"
                        else -> classDepth--
                    }
                    index++
                }
                '{' -> {
                    if (classDepth > 0) {
                        index++
                    } else {
                        val close = pattern.indexOf('}', startIndex = index + 1)
                        if (close < 0) {
                            issues += "$sourceHint: unclosed { at $index"
                            break
                        }
                        val body = pattern.substring(index + 1, close)
                        if (quantifierBody.matches(body)) {
                            index = close + 1
                        } else {
                            // Literal `{`: its closing `}` must still be escaped.
                            index++
                        }
                    }
                }
                '}' -> {
                    issues += "$sourceHint: unescaped } at $index, use \\}"
                    index++
                }
                else -> index++
            }
        }
        if (classDepth > 0) {
            issues += "$sourceHint: unclosed character class ["
        }
        return issues
    }

    /** Every regex literal under [root], as relative file path to pattern. */
    fun patternsFromMainSources(root: Path): List<Pair<String, String>> {
        if (!Files.isDirectory(root)) return emptyList()
        val files = mutableListOf<Path>()
        Files.walk(root).use { stream ->
            stream.filter { it.toString().endsWith(".kt") }.sorted().forEach { files.add(it) }
        }
        return files.flatMap { file ->
            patternsFromSource(file.readText(), root.relativize(file).toString())
        }
    }

    /** Every regex literal in one Kotlin source text, as [fileName] to pattern. */
    fun patternsFromSource(text: String, fileName: String): List<Pair<String, String>> {
        val found = mutableListOf<Pair<Int, String>>()
        collectCallPatterns(text, "Regex(", found)
        collectCallPatterns(text, "Pattern.compile(", found)
        collectToRegexPatterns(text, found)
        return found.sortedBy { it.first }.map { fileName to it.second }
    }

    /** Patterns from `Regex("...")` / `Pattern.compile("...")` style calls. */
    private fun collectCallPatterns(
        text: String,
        marker: String,
        found: MutableList<Pair<Int, String>>,
    ) {
        var searchFrom = 0
        while (true) {
            val start = text.indexOf(marker, searchFrom)
            if (start < 0) return
            searchFrom = start + marker.length
            if (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] == '_')) continue
            var cursor = skipWhitespace(text, searchFrom)
            // Named argument: Regex(pattern = "...")
            if (text.startsWith("pattern", cursor)) {
                val equals = text.indexOf('=', cursor)
                if (equals >= 0) cursor = skipWhitespace(text, equals + 1)
            }
            val literal = parseStringLiteral(text, cursor) ?: continue
            found += start to literal.first
            searchFrom = literal.second
        }
    }

    /** Patterns from `"...".toRegex()` / `"""...""".toRegex()`. */
    private fun collectToRegexPatterns(text: String, found: MutableList<Pair<Int, String>>) {
        val marker = ".toRegex("
        var searchFrom = 0
        while (true) {
            val start = text.indexOf(marker, searchFrom)
            if (start < 0) return
            searchFrom = start + marker.length
            var end = start - 1
            while (end >= 0 && text[end].isWhitespace()) end--
            if (end < 0 || text[end] != '"') continue
            // Try each possible opening quote, nearest first, and keep the
            // one whose literal ends exactly at the closing quote.
            var candidate = text.lastIndexOf('"', end - 1)
            while (candidate >= 0) {
                val literal = parseStringLiteral(text, candidate)
                if (literal != null && literal.second == end + 1) {
                    found += candidate to literal.first
                    break
                }
                candidate = if (candidate == 0) -1 else text.lastIndexOf('"', candidate - 1)
            }
        }
    }

    /**
     * Parse the Kotlin string literal starting at [start] (raw or regular),
     * returning the decoded value and the index just past the literal, or
     * null when there is no complete literal there.
     */
    private fun parseStringLiteral(text: String, start: Int): Pair<String, Int>? {
        if (start >= text.length || text[start] != '"') return null
        if (text.startsWith("\"\"\"", start)) {
            val close = text.indexOf("\"\"\"", start + 3)
            if (close < 0) return null
            return text.substring(start + 3, close) to close + 3
        }
        val decoded = StringBuilder()
        var index = start + 1
        while (index < text.length) {
            when (val ch = text[index]) {
                '"' -> return decoded.toString() to index + 1
                '\n' -> return null
                '\\' -> {
                    if (index + 1 >= text.length) return null
                    when (val escaped = text[index + 1]) {
                        'n' -> { decoded.append('\n'); index += 2 }
                        'r' -> { decoded.append('\r'); index += 2 }
                        't' -> { decoded.append('\t'); index += 2 }
                        'u' -> {
                            val hex = text.substring(index + 2, minOf(index + 6, text.length))
                            val code = hex.toIntOrNull(16)
                            if (hex.length == 4 && code != null) {
                                decoded.append(code.toChar())
                                index += 6
                            } else {
                                decoded.append('u')
                                index += 2
                            }
                        }
                        else -> { decoded.append(escaped); index += 2 }
                    }
                }
                '$' -> {
                    // String template: the dynamic part is not a pattern;
                    // replace it with a harmless literal and keep checking
                    // the static parts around it.
                    when {
                        index + 1 < text.length && text[index + 1] == '{' -> {
                            var depth = 0
                            var cursor = index + 1
                            while (cursor < text.length) {
                                if (text[cursor] == '{') depth++
                                if (text[cursor] == '}') {
                                    depth--
                                    if (depth == 0) break
                                }
                                cursor++
                            }
                            if (cursor >= text.length) return null
                            decoded.append('x')
                            index = cursor + 1
                        }
                        index + 1 < text.length &&
                            (text[index + 1].isLetter() || text[index + 1] == '_') -> {
                            var cursor = index + 1
                            while (cursor < text.length &&
                                (text[cursor].isLetterOrDigit() || text[cursor] == '_')
                            ) {
                                cursor++
                            }
                            decoded.append('x')
                            index = cursor
                        }
                        else -> { decoded.append(ch); index++ }
                    }
                }
                else -> { decoded.append(ch); index++ }
            }
        }
        return null
    }

    private fun skipWhitespace(text: String, from: Int): Int {
        var index = from
        while (index < text.length && text[index].isWhitespace()) index++
        return index
    }
}
