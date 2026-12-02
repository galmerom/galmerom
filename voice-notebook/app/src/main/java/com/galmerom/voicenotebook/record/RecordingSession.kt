package com.galmerom.voicenotebook.record

import kotlinx.coroutines.flow.MutableStateFlow

object RecordingSession {
    data class Ui(
        val active: Boolean = false,
        val ideaId: String? = null,
        val startedAt: Long = 0L,
    )

    val state = MutableStateFlow(Ui())
}
