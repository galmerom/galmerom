package com.galmerom.karmielnow.ui

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object WatchInbox {
    private val id = MutableStateFlow<String?>(null)
    private val kind = MutableStateFlow<String?>(null)
    val watchId: StateFlow<String?> = id.asStateFlow()
    val watchKind: StateFlow<String?> = kind.asStateFlow()

    fun offer(intent: Intent?) {
        if (intent?.getStringExtra("kind") != "kn_watch") return
        id.value = intent.getStringExtra("watch_id")
        kind.value = intent.getStringExtra("watch_kind")
    }
}