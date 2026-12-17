package com.galmerom.botbekalut.domain

fun fullMessageBookmarkText(message: ChatMessage): String =
    stripVideoMarkers(message.content).trim()

fun isMessageAlreadySaved(saved: List<SavedSnippet>, messageId: String): Boolean =
    messageId.isNotBlank() && saved.any { it.messageId == messageId }

fun isMessageAlreadySaved(savedMessageIds: Set<String>, messageId: String): Boolean =
    messageId.isNotBlank() && messageId in savedMessageIds