package com.galmerom.botbekalut.ui

import androidx.compose.runtime.compositionLocalOf
import com.galmerom.botbekalut.domain.LocalAnnotationsState

/**
 * Personal notes/tags/highlights (1.1.1) plus their edit actions, provided
 * once near the root in `BotBekalutApp` from the ViewModel. Defaults are
 * empty/no-op, so any composable outside the provider still renders (with
 * no notes, tags or highlights) instead of crashing.
 */
data class LocalAnnotationsUi(
    val state: LocalAnnotationsState = LocalAnnotationsState(),
    val onSetNote: (savedId: String, note: String) -> Unit = { _, _ -> },
    val onCreateTag: (tag: String) -> Unit = {},
    val onToggleSavedTag: (savedId: String, tag: String) -> Unit = { _, _ -> },
    val onRenameTag: (oldTag: String, newTag: String) -> Unit = { _, _ -> },
    val onDeleteTag: (tag: String) -> Unit = {},
    val onToggleHighlight: (messageId: String, text: String) -> Unit = { _, _ -> },
)

val LocalAnnotations = compositionLocalOf { LocalAnnotationsUi() }
