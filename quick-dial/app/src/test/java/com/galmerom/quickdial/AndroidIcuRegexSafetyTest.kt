package com.galmerom.quickdial

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * APP_RULES rule 17: every regex literal in the app must be safe for the
 * Android ICU engine, which rejects unescaped `}` / `]` forms that the
 * desktop JVM accepts. Scans `app/src/main/java/` (the test working
 * directory is the `app` module when run through Gradle).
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
        // Quick Dial currently has 5 regex literals; a lower count means
        // the scanner stopped seeing them, not that the app got safer.
        assertTrue(
            "expected Regex literals under src/main/java, found ${patterns.size}: $patterns",
            patterns.size >= 5,
        )
        val violations = patterns.flatMap { (file, pattern) ->
            IcuRegexPatternRules.findViolations(pattern, "$file: $pattern")
        }
        assertTrue(
            "ICU-unsafe Regex patterns:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun scannerReadsRegularRawCompileAndToRegexLiterals() {
        val sample = listOf(
            "val a = Regex(\"\\\\s+\")",
            "val b = \"[^A-Za-z0-9._-]\".toRegex()",
            "val c = Pattern.compile(\"\\\\p{L}+\")",
            "val d = Regex(" + "\"\"\"" + "[^\\]]" + "\"\"\"" + ")",
            "val e = Regex(someVariable)",
        ).joinToString("\n")
        val patterns = IcuRegexPatternRules.patternsFromSource(sample, "Sample.kt")
        assertEquals(
            listOf("\\s+", "[^A-Za-z0-9._-]", "\\p{L}+", "[^\\]]"),
            patterns.map { it.second },
        )
    }

    @Test
    fun unsafePatternsAreFlagged() {
        val unsafe = listOf(
            "[^]]",
            "[^}]",
            "a}b",
            "a]b",
            "{abc}",
            "a{",
            "[abc",
            "\\p{L",
        )
        for (pattern in unsafe) {
            assertTrue(
                "expected violation for: $pattern",
                IcuRegexPatternRules.findViolations(pattern).isNotEmpty(),
            )
        }
    }

    @Test
    fun safePatternsPass() {
        val safe = listOf(
            "[^\\]]",
            "[^\\}]",
            "\\p{L}",
            "\\p{L}{2,3}",
            "a{2,}",
            "a{2}",
            "[^A-Za-z0-9._-]",
            "[^\\p{L}\\p{N}]+",
            "\\s+",
            "[{]",
            "\\{x\\}",
            "a\\]b",
        )
        for (pattern in safe) {
            assertEquals(
                "expected no violation for: $pattern",
                emptyList<String>(),
                IcuRegexPatternRules.findViolations(pattern),
            )
        }
    }
}
