package com.galmerom.botbekalut

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

/** Static checks mirroring Android ICU regex restrictions (unescaped `}` / `[^]]`). */
object IcuRegexPatternRules {
    private val quantifierBody = Regex("""^\d+(?:,\d*)?$""")
    private const val TRIPLE_OPEN = "Regex(\"\"\""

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

    fun patternsFromMainSources(root: Path): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        if (!Files.isDirectory(root)) return out
        Files.walk(root).use { stream ->
            stream.filter { it.toString().endsWith(".kt") }.forEach { file ->
                val text = file.readText()
                var index = 0
                while (true) {
                    val start = text.indexOf(TRIPLE_OPEN, index)
                    if (start < 0) break
                    val contentStart = start + TRIPLE_OPEN.length
                    val end = text.indexOf("\"\"\"", contentStart)
                    if (end < 0) break
                    out += file.fileName.toString() to text.substring(contentStart, end)
                    index = end + 3
                }
            }
        }
        return out
    }
}