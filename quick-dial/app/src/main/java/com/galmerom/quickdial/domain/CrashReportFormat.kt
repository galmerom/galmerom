package com.galmerom.quickdial.domain

import java.io.PrintWriter
import java.io.StringWriter
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Pure (no Android) formatting for crash reports, so it can be unit-tested
 * on the JVM. Implements APP_RULES rule 18: the `=== ROOT CAUSE ===` block
 * (deepest cause + its first frames) always sits at the top of the
 * `stack_trace`, before any truncation, so a long Compose stack can never
 * cut away the real reason for the crash.
 */
object CrashReportFormat {
    const val ROOT_CAUSE_HEADER = "=== ROOT CAUSE ==="
    const val MAX_STACK_CHARS = 12_000
    const val ROOT_CAUSE_FRAME_LIMIT = 20

    /** Deepest cause in the chain. Cycle-safe: a cause loop stops at the repeat. */
    fun rootCause(throwable: Throwable): Throwable {
        val seen: MutableSet<Throwable> =
            Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        var current = throwable
        while (true) {
            if (!seen.add(current)) return current
            current = current.cause ?: return current
        }
    }

    /**
     * Root-cause block first, then the full trace (which already carries the
     * `Caused by:` chain). When the result is longer than [maxChars], the
     * tail of the full trace is cut; the root-cause block is kept whole
     * unless [maxChars] is smaller than the block itself.
     */
    fun formatStackTrace(throwable: Throwable, maxChars: Int = MAX_STACK_CHARS): String {
        val limit = maxChars.coerceAtLeast(0)
        if (limit == 0) return ""
        val rootHeader = rootCauseBlock(rootCause(throwable))
        val trace = traceText(throwable)
        val combined = rootHeader + trace
        if (combined.length <= limit) return combined
        val tailBudget = (limit - rootHeader.length).coerceAtLeast(0)
        return (rootHeader + trace.take(tailBudget)).take(limit)
    }

    private fun rootCauseBlock(root: Throwable): String = buildString {
        appendLine(ROOT_CAUSE_HEADER)
        appendLine("${root.javaClass.name}: ${root.message.orEmpty()}")
        // First lines of the root's own trace, after its "class: message" line.
        traceText(root).lineSequence().drop(1).take(ROOT_CAUSE_FRAME_LIMIT).forEach { line ->
            appendLine(line)
        }
        appendLine()
    }

    private fun traceText(throwable: Throwable): String {
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        return writer.toString()
    }
}
