package com.galmerom.quickdial.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** APP_RULES rule 18: root-cause block first, before the 12,000-char cut. */
class CrashReportFormatTest {
    @Test
    fun rootCauseBlockIsFirstAndNamesDeepestCause() {
        val root = IllegalStateException("root boom")
        val mid = RuntimeException("mid wrapper", root)
        val outer = Exception("outer wrapper", mid)

        assertSame(root, CrashReportFormat.rootCause(outer))

        val formatted = CrashReportFormat.formatStackTrace(outer)
        assertTrue(formatted.startsWith("=== ROOT CAUSE ===\n"))
        val headerBlock = formatted.substringBefore("\n\n")
        assertTrue(headerBlock.contains("java.lang.IllegalStateException: root boom"))
        assertTrue(
            "root cause must appear before the outer trace",
            formatted.indexOf("root boom") < formatted.indexOf("outer wrapper"),
        )
        assertTrue(formatted.contains("Caused by:"))
    }

    @Test
    fun throwableWithoutCauseIsItsOwnRoot() {
        val only = IllegalArgumentException("only boom")
        assertSame(only, CrashReportFormat.rootCause(only))
        val formatted = CrashReportFormat.formatStackTrace(only)
        assertTrue(formatted.startsWith("=== ROOT CAUSE ===\n"))
        assertTrue(
            formatted.substringBefore("\n\n")
                .contains("java.lang.IllegalArgumentException: only boom"),
        )
    }

    @Test
    fun longTraceIsTruncatedButRootCauseSurvives() {
        val root = IllegalStateException("the real reason")
        val outer = RuntimeException("huge compose stack", root)
        outer.stackTrace = Array(3_000) { index ->
            StackTraceElement(
                "com.example.VeryLongClassName$index",
                "someMethodName",
                "SomeFile.kt",
                index,
            )
        }

        val formatted = CrashReportFormat.formatStackTrace(outer)
        assertEquals(CrashReportFormat.MAX_STACK_CHARS, formatted.length)
        assertTrue(formatted.startsWith("=== ROOT CAUSE ===\n"))
        assertTrue(
            "root cause must stay near the top after truncation",
            formatted.indexOf("the real reason") in 0 until 500,
        )
        assertFalse(formatted.contains("VeryLongClassName2999"))
    }

    @Test
    fun rootCauseBlockKeepsAtMostTwentyFrames() {
        val root = IllegalStateException("many frames")
        root.stackTrace = Array(100) { index ->
            StackTraceElement("com.example.Frame$index", "method", "Frame.kt", index)
        }
        val headerBlock = CrashReportFormat.formatStackTrace(root).substringBefore("\n\n")
        // Header line + "class: message" line + 20 frame lines.
        assertEquals(2 + CrashReportFormat.ROOT_CAUSE_FRAME_LIMIT, headerBlock.lines().size)
        assertTrue(headerBlock.contains("Frame19"))
        assertFalse(headerBlock.contains("Frame20"))
    }

    @Test
    fun smallLimitStillStartsWithRootCauseHeader() {
        val formatted = CrashReportFormat.formatStackTrace(RuntimeException("boom"), maxChars = 50)
        assertEquals(50, formatted.length)
        assertTrue(formatted.startsWith("=== ROOT CAUSE ==="))
        assertEquals("", CrashReportFormat.formatStackTrace(RuntimeException("boom"), maxChars = 0))
    }

    @Test
    fun causeCycleTerminates() {
        val first = Exception("first")
        val second = Exception("second")
        first.initCause(second)
        second.initCause(first)
        val root = CrashReportFormat.rootCause(first)
        assertTrue(root === first || root === second)
        assertTrue(
            CrashReportFormat.formatStackTrace(first).startsWith("=== ROOT CAUSE ===\n"),
        )
    }
}
