package com.galmerom.readar.record

import kotlinx.coroutines.flow.MutableStateFlow

object RecordingSession {
    val active = MutableStateFlow(false)
}
