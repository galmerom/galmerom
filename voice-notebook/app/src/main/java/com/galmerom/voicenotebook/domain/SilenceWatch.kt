package com.galmerom.voicenotebook.domain

object SilenceWatch {
    const val SILENCE_MS = 60_000L
    const val AMPLITUDE_THRESHOLD = 800

    fun nextQuietStart(previousStart: Long, now: Long, amplitude: Int): Long =
        if (amplitude >= AMPLITUDE_THRESHOLD) now else previousStart

    fun shouldStop(quietStart: Long, now: Long): Boolean = now - quietStart >= SILENCE_MS
}

const val SUMMARY_TRANSCRIPT_CHARS = 400
const val SUMMARY_AUDIO_BYTES = 960_000L

fun shouldShowSummary(summary: String?, transcript: String, audioBytes: Long): Boolean {
    if (summary.isNullOrBlank()) return false
    return transcript.length >= SUMMARY_TRANSCRIPT_CHARS || audioBytes >= SUMMARY_AUDIO_BYTES
}
