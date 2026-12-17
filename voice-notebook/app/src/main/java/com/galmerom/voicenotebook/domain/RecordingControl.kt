package com.galmerom.voicenotebook.domain

/**
 * Widget taps resolve here, not in the launcher. The widget only asks to toggle;
 * the service applies [next] against its own active flag.
 */
object RecordingToggle {
    const val START = "start"
    const val STOP = "stop"

    fun next(active: Boolean): String = if (active) STOP else START

    fun apply(active: Boolean): Boolean = !active
}

object RecordingFile {
    const val MIN_BYTES = 8_192L
    const val MIN_DURATION_MS = 500L
    const val EMPTY_MESSAGE = "ההקלטה ריקה — נסה להקליט שוב"

    fun isEmpty(bytes: Long, durationMs: Long): Boolean {
        if (bytes < MIN_BYTES) return true
        if (durationMs in 1 until MIN_DURATION_MS) return true
        return false
    }
}

/** Reported to vn_errors as exception_class "EmptyRecording". */
class EmptyRecording : Exception("empty recording")

/** One Gemini call per user tap. WorkManager must not reschedule transcription. */
object TranscriptionRun {
    const val TIMEOUT_MS = 60_000L
    const val reschedules = false
    const val TIMED_OUT = "התמלול נעצר. נסה שוב"
    const val INTERRUPTED = "התמלול נקטע. נסה שוב"

    fun isTranscribing(pending: Boolean, error: String?): Boolean =
        pending && error.isNullOrBlank()
}
