package com.galmerom.botbekalut.domain

import kotlinx.serialization.Serializable

@Serializable
data class ScrollAnchor(
    val messageId: String = "",
    val offset: Int = 0,
)

@Serializable
data class KnownBot(
    val id: String = "",
    val name: String = "",
    val colorHex: String = "",
)

@Serializable
data class AppSettings(
    val themeId: String = ThemeId.Blue.id,
    val fontScale: String = FontSizeId.Large.id,
    val botOrder: List<String> = DEFAULT_BOT_ORDER,
    val lastBotId: String = "",
    val mutedBotIds: List<String> = emptyList(),
    val scrollAnchors: Map<String, ScrollAnchor> = emptyMap(),
    val readCursors: Map<String, Long> = emptyMap(),
    val clearedBefore: Map<String, Long> = emptyMap(),
    /** Creation time (`publishedAt`) at or before which a press of «משוך הכל עכשיו» released future parts. */
    val pulledBefore: Long = 0L,
    val knownBots: List<KnownBot> = emptyList(),
    val askedNotificationPermission: Boolean = false,
    /** Message document ids hidden on this phone only; Firestore is never touched. */
    val locallyDeletedMessageIds: Set<String> = emptySet(),
    val updatedAt: Long = 0L,
) {
    fun sanitized(): AppSettings = copy(
        themeId = ThemeId.fromId(themeId).id,
        fontScale = FontSizeId.fromId(fontScale).id,
        botOrder = botOrder.map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { DEFAULT_BOT_ORDER },
        mutedBotIds = mutedBotIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        knownBots = knownBots.filter { it.id.isNotBlank() }.distinctBy { it.id },
        locallyDeletedMessageIds = locallyDeletedMessageIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
    )
}

enum class ThemeId(val id: String, val label: String) {
    Blue("blue", "כחול"),
    Ocean("ocean", "אוקיינוס"),
    Sage("sage", "מרווה"),
    Lilac("lilac", "לילך"),
    Warm("warm", "חמים"),
    ;

    companion object {
        fun fromId(id: String): ThemeId = entries.firstOrNull { it.id == id } ?: Blue
    }
}

enum class FontSizeId(val id: String, val label: String, val multiplier: Float) {
    Medium("medium", "בינוני", 1f),
    Large("large", "גדול", 1.14f),
    Extra("xlarge", "גדול מאוד", 1.3f),
    Huge("huge", "ענק", 1.5f),
    ;

    companion object {
        fun fromId(id: String): FontSizeId = when (id) {
            "small" -> Medium
            else -> entries.firstOrNull { it.id == id } ?: Large
        }
    }
}
