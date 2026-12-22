package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.data.CrashReporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReporterTest {
    @Test
    fun rootCauseBlockIsAtTheTop() {
        val root = IllegalStateException("root boom")
        val middle = RuntimeException("middle", root)
        val outer = RuntimeException("outer", middle)

        val trace = CrashReporter.formatStackTrace(outer, CrashReporter.MAX_STACK_CHARS)

        assertTrue(trace.startsWith(CrashReporter.ROOT_CAUSE_HEADER))
        val rootLine = trace.lineSequence().elementAt(1)
        assertEquals("java.lang.IllegalStateException: root boom", rootLine)
        // The full chain still follows the root-cause block.
        assertTrue(trace.contains("Caused by: java.lang.RuntimeException: middle"))
        assertTrue(trace.contains("java.lang.RuntimeException: outer"))
    }

    @Test
    fun rootCauseSurvivesTruncationOfALongTrace() {
        val root = IllegalArgumentException("deep cause")
        var outer: Throwable = root
        repeat(200) { index ->
            outer = RuntimeException("wrapper $index " + "x".repeat(200), outer)
        }

        val trace = CrashReporter.formatStackTrace(outer, maxChars = 2_000)

        assertTrue(trace.length <= 2_000)
        assertTrue(trace.startsWith(CrashReporter.ROOT_CAUSE_HEADER))
        assertTrue(trace.contains("java.lang.IllegalArgumentException: deep cause"))
    }

    @Test
    fun rootCauseBlockShowsAtMostTwentyFrames() {
        val root = deepStack(depth = 40)
        val outer = RuntimeException("outer", root)

        val trace = CrashReporter.formatStackTrace(outer, CrashReporter.MAX_STACK_CHARS)
        val rootBlock = trace.substringBefore("\n\n")
        val frameLines = rootBlock.lineSequence().count { it.trimStart().startsWith("at ") }

        assertTrue("expected at most 20 root frames, got $frameLines", frameLines <= 20)
    }

    @Test
    fun singleExceptionWithoutCauseIsItsOwnRoot() {
        val trace = CrashReporter.formatStackTrace(
            NullPointerException(),
            CrashReporter.MAX_STACK_CHARS,
        )

        assertTrue(trace.startsWith(CrashReporter.ROOT_CAUSE_HEADER))
        assertTrue(trace.lineSequence().elementAt(1).startsWith("java.lang.NullPointerException"))
    }

    private fun deepStack(depth: Int): Throwable =
        if (depth == 0) IllegalStateException("bottom") else deepStack(depth - 1)
}
