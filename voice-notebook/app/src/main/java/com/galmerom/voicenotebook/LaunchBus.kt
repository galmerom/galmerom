package com.galmerom.voicenotebook

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

sealed interface LaunchCommand {
    data class OpenIdea(val id: Long) : LaunchCommand
    data object AskRecord : LaunchCommand
}

/** Events from notifications and the widget, buffered until the UI collects them. */
object LaunchBus {
    private val events = Channel<LaunchCommand>(capacity = 8)
    val commands = events.receiveAsFlow()

    fun openIdea(id: Long) {
        events.trySend(LaunchCommand.OpenIdea(id))
    }

    fun askRecord() {
        events.trySend(LaunchCommand.AskRecord)
    }
}
