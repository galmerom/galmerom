package com.galmerom.voicenotebook.record

import kotlinx.coroutines.flow.MutableStateFlow

object RecordingSession {
    data class Ui(
        val active: Boolean = false,
        val ideaId: String? = null,
        val startedAt: Long = 0L,
    )

    val state = MutableStateFlow(Ui())

    fun formatElapsed(startedAt: Long, now: Long): String {
        val seconds = ((now - startedAt) / 1000).coerceAtLeast(0)
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }
}
