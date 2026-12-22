package com.galmerom.karmielnow

import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Item 12.8: every Regex(...) / Pattern.compile(...) literal in the main
 * sources must be ICU-safe (no unescaped `}` outside `{m,n}` / `\p{...}`,
 * no unescaped `[^]]`), because Android's ICU engine rejects patterns the
 * JVM accepts.
 */
class AndroidIcuRegexSafetyTest {
    private fun mainKotlinSources(): Path {
        val candidates = listOf(
            Paths.get("src/main/java"),
            Paths.get("app/src/main/java"),
        )
        return candidates.first { Files.isDirectory(it) }
    }

    @Test
    fun mainSourceRegexLiteralsAreIcuSafe() {
        val root = mainKotlinSources()
        val patterns = IcuRegexPatternRules.patternsFromMainSources(root)
        assertTrue("expected Regex literals under src/main/java", patterns.size >= 5)
        val violations = patterns.flatMap { (file, pattern) ->
            IcuRegexPatternRules.findViolations(pattern, "$file: $pattern")
        }
        assertTrue("ICU-unsafe Regex patterns:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun quantifiersAndUnicodeClassesAreAllowed() {
        assertTrue(IcuRegexPatternRules.findViolations("""\d{2}:\d{2}""").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("""\d{4}-\d{2}-\d{2}""").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("""[^\p{L}\p{N}]+""").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("""\p{IsCyrillic}""").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("""a{1,3}""").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("""a{2,}""").isEmpty())
    }

    @Test
    fun escapedBracesAndBracketsAreAllowed() {
        assertTrue(IcuRegexPatternRules.findViolations("""\{copy\}""").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("""[^\]]+""").isEmpty())
    }

    @Test
    fun unescapedBraceAndBracketClassAreRejected() {
        assertTrue(IcuRegexPatternRules.findViolations("""{copy:hello}""").isNotEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("""a}b""").isNotEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("""[^]]+""").isNotEmpty())
    }
}
