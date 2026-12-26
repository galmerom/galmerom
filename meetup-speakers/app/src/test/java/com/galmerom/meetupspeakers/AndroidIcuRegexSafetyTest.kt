package com.galmerom.meetupspeakers

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * APP_RULES.md section 17: Android's ICU regex engine is stricter than the desktop JVM.
 * An unescaped `}` outside a `{m,n}` quantifier or `\p{...}`, or `[^]]` / `[^}]`, passes JVM unit tests but throws
 * PatternSyntaxException / ExceptionInInitializerError on a real phone as soon as the class is initialised.
 *
 * This test scans every Regex(...) / .toRegex() / Pattern.compile(...) literal under app/src/main/java and fails on
 * ICU-unsafe patterns. Patterns built from variables cannot be checked statically.
 */
class AndroidIcuRegexSafetyTest {

    @Test
    fun mainSourceRegexLiteralsAreIcuSafe() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.isDirectory }
        assertTrue("src/main/java not found (cwd=" + File(".").absolutePath + ")", root != null)
        val patterns = IcuRegexPatternRules.patternsFromMainSources(root!!)
        val violations = patterns.flatMap { (where, pattern) -> IcuRegexPatternRules.findViolations(pattern, where) }
        assertTrue(
            "ICU-unsafe regex patterns (escape \\} and \\] , use [^\\]] / [^\\}]):\n" + violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun rulesCatchKnownUnsafePatterns() {
        assertTrue(IcuRegexPatternRules.findViolations("\\{copy:([^}]+)\\}").isNotEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("[^]]+").isNotEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("a{2,3}\\p{L}+[}][^\\]]").isEmpty())
    }
}

/** Static checks mirroring Android ICU regex restrictions. */
object IcuRegexPatternRules {
    private val quantifierBody = Regex("""^\d+(?:,\d*)?$""")
    private val callStart = Regex("""(?:\bRegex\s*\(|\.toRegex\s*\(|\bPattern\s*\.\s*compile\s*\(|\btoPattern\s*\(|\bRegex\s*\.\s*fromLiteral\s*\()""")

    /** pattern = the regex as the engine receives it (Kotlin string escapes already resolved). */
    fun findViolations(pattern: String, sourceHint: String = pattern): List<String> {
        val issues = mutableListOf<String>()
        if (pattern.contains("[^]]")) issues += "$sourceHint: use [^\\]] instead of [^]]"
        if (pattern.contains("[^}]")) issues += "$sourceHint: use [^\\}] instead of [^}]"
        var i = 0
        var inClass = false
        while (i < pattern.length) {
            val ch = pattern[i]
            when {
                ch == '\\' -> {
                    if (i + 2 < pattern.length && (pattern[i + 1] == 'p' || pattern[i + 1] == 'P') && pattern[i + 2] == '{') {
                        val close = pattern.indexOf('}', i + 3)
                        if (close >= 0) {
                            i = close + 1
                            continue
                        }
                    }
                    i += 2
                }
                ch == '[' && !inClass -> {
                    inClass = true
                    i++
                    if (i < pattern.length && pattern[i] == '^') i++
                    if (i < pattern.length && pattern[i] == ']') i++ // a ] right after [ or [^ is a literal
                }
                ch == ']' && inClass -> {
                    inClass = false
                    i++
                }
                ch == '{' && !inClass -> {
                    val close = pattern.indexOf('}', i + 1)
                    val body = if (close >= 0) pattern.substring(i + 1, close) else ""
                    if (close >= 0 && quantifierBody.matches(body)) i = close + 1 else i++
                }
                ch == '}' && !inClass -> {
                    issues += "$sourceHint: unescaped } at $i"
                    i++
                }
                else -> i++
            }
        }
        return issues
    }

    /** Returns (file:line, pattern) for regex literals in .kt/.java files under root. */
    fun patternsFromMainSources(root: File): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.forEach { file ->
            val text = file.readText()
            for (m in callStart.findAll(text)) {
                if (m.value.contains("fromLiteral")) continue // Regex.fromLiteral is literal text, not a pattern
                var j = m.range.last + 1
                while (j < text.length && text[j].isWhitespace()) j++
                val lit = readLiteral(text, j) ?: continue
                val line = text.substring(0, m.range.first).count { it == '\n' } + 1
                out += (file.name + ":" + line + ": " + lit.first.replace("\n", " ")) to lit.first
            }
        }
        return out
    }

    /** Reads a Kotlin/Java string literal starting at index j. Returns (engine pattern, end index) or null. */
    private fun readLiteral(text: String, j: Int): Pair<String, Int>? {
        if (j >= text.length || text[j] != '"') return null
        if (text.startsWith("\"\"\"", j)) {
            val end = text.indexOf("\"\"\"", j + 3)
            if (end < 0) return null
            return text.substring(j + 3, end) to end + 3 // raw string: backslashes are literal
        }
        val sb = StringBuilder()
        var i = j + 1
        while (i < text.length && text[i] != '"') {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                val n = text[i + 1]
                when (n) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    'r' -> sb.append('\r')
                    'u' -> {
                        sb.append(text.substring(i + 2, minOf(i + 6, text.length)).toInt(16).toChar())
                        i += 4
                    }
                    '\\' -> sb.append('\\')
                    '"' -> sb.append('"')
                    '$' -> sb.append('$')
                    '\'' -> sb.append('\'')
                    'b' -> sb.append('\b')
                    else -> sb.append('\\').append(n)
                }
                i += 2
            } else {
                if (c == '\n') return null
                sb.append(c)
                i++
            }
        }
        return sb.toString() to i + 1
    }
}
