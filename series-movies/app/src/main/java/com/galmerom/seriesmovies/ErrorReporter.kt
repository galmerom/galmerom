package com.galmerom.seriesmovies

import android.content.Context

/**
 * Non-fatal error reporting (SPEC 12.4, QA-40).
 *
 * The scaffold shipped two independent reporters, each installing its own
 * uncaught-exception handler and writing different field sets to the same
 * collection. That is consolidated here: [CrashReporter] is the single
 * reporter (installed in Application.onCreate, pending_crash.json,
 * series_movies_errors, === ROOT CAUSE ===, all required fields, de-duplicated
 * non-fatals), and this object is a thin facade kept for call-site clarity.
 */
object ErrorReporter {
    const val COLLECTION = CrashReporter.COLLECTION

    /** Kept for compatibility; installation happens once in Application.onCreate. */
    fun install(context: Context) {
        CrashReporter.install(context)
        CrashReporter.flushPending(context)
    }

    /** Report a caught error (Firestore / TMDB / sync / voice / external intents). */
    fun report(context: Context, error: Throwable, screen: String? = null) {
        CrashReporter.reportNonFatal(context, screen ?: "non_fatal", error)
    }

    fun flush(context: Context) {
        CrashReporter.flushPending(context)
    }
}
