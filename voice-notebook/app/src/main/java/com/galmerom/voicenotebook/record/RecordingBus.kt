package com.galmerom.voicenotebook.record

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class RecordingUi(
    val active: Boolean = false,
    val ideaId: Long? = null,
    val startedAt: Long = 0L,
)

object RecordingBus {
    private val _state = MutableStateFlow(RecordingUi())
    val state: StateFlow<RecordingUi> = _state

    fun started(ideaId: Long?) {
        _state.value = RecordingUi(active = true, ideaId = ideaId, startedAt = System.currentTimeMillis())
    }

    fun idle() {
        _state.value = RecordingUi()
    }
}
