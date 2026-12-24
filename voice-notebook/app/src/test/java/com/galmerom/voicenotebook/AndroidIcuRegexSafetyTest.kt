package com.galmerom.voicenotebook

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * APP_RULES 17: every regex literal under `app/src/main/java/` must be safe
 * for Android's ICU regex engine, which is stricter than the desktop JVM.
 */
class AndroidIcuRegexSafetyTest {
    private fun mainKotlinSources(): Path {
        val candidates = listOf(
            Paths.get("src/main/java"),
            Paths.get("app/src/main/java"),
            Paths.get("voice-notebook/app/src/main/java"),
        )
        return candidates.firstOrNull { Files.isDirectory(it) }
            ?: throw AssertionError("main Kotlin sources not found from ${Paths.get("").toAbsolutePath()}")
    }

    @Test
    fun mainSourceRegexLiteralsAreIcuSafe() {
        val root = mainKotlinSources()
        val patterns = IcuRegexPatternRules.patternsFromMainSources(root)
        assertTrue("expected Regex literals under app/src/main/java", patterns.isNotEmpty())
        val violations = patterns.flatMap { (file, pattern) ->
            IcuRegexPatternRules.findViolations(pattern, "$file: $pattern")
        }
        assertTrue("ICU-unsafe Regex patterns:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun rulesFlagIcuUnsafePatterns() {
        assertTrue(IcuRegexPatternRules.findViolations("a}b").isNotEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("[^]]+").isNotEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("[^}]+").isNotEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("{abc}").isNotEmpty())
    }

    @Test
    fun rulesAcceptIcuSafePatterns() {
        assertTrue(IcuRegexPatternRules.findViolations("a\\}b").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("[^\\]]+").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("[^\\}]+").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("\\p{L}+").isEmpty())
        assertTrue(IcuRegexPatternRules.findViolations("a{2,3}b{4,}c{5}").isEmpty())
    }
}
