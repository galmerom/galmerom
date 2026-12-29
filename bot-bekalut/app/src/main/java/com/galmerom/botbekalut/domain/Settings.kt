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
    val lineSpacing: String = LineSpacingId.Regular.id,
    val botOrder: List<String> = DEFAULT_BOT_ORDER,
    val lastBotId: String = "",
    val mutedBotIds: List<String> = emptyList(),
    val scrollAnchors: Map<String, ScrollAnchor> = emptyMap(),
    val readCursors: Map<String, Long> = emptyMap(),
    val clearedBefore: Map<String, Long> = emptyMap(),
    /** Creation time (`publishedAt`) at or before which «שחרר הודעות עתידיות» released future parts. */
    val pulledBefore: Long = 0L,
    val knownBots: List<KnownBot> = emptyList(),
    val askedNotificationPermission: Boolean = false,
    /** Message document ids hidden on this phone only; Firestore is never touched. */
    val locallyDeletedMessageIds: Set<String> = emptySet(),
    /**
     * Message ids that were moved to «קריאה מאוחרת» (1.1.5). Separate from
     * [locallyDeletedMessageIds]: the id stays here after the message is removed
     * from «קריאה מאוחרת», cleared, or expires, so it never returns to the bot feed.
     */
    val movedToReadLaterMessageIds: Set<String> = emptySet(),
    val updatedAt: Long = 0L,
) {
    fun sanitized(): AppSettings = copy(
        themeId = ThemeId.fromId(themeId).id,
        fontScale = FontSizeId.fromId(fontScale).id,
        lineSpacing = LineSpacingId.fromId(lineSpacing).id,
        botOrder = botOrder.map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { DEFAULT_BOT_ORDER },
        mutedBotIds = mutedBotIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        knownBots = knownBots.filter { it.id.isNotBlank() }.distinctBy { it.id },
        locallyDeletedMessageIds = locallyDeletedMessageIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
        movedToReadLaterMessageIds = movedToReadLaterMessageIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
    )
}

/**
 * The «התראות» switch for one bot: checked means notifications are **on**, the
 * inverse of the stored [AppSettings.mutedBotIds]. Stored data and notification
 * behavior are unchanged; only the switch wording/mapping is new.
 */
fun notificationsOn(mutedIds: Collection<String>, botId: String): Boolean =
    botId.trim() !in mutedIds.map { it.trim() }

/**
 * The new stored muted list after flipping the «התראות» switch for [botId]:
 * turning notifications on removes the bot from the muted list, turning them
 * off adds it (once, at the end). Order of the other ids is kept; blanks and
 * duplicates are dropped, like [AppSettings.sanitized]. A blank [botId]
 * changes nothing beyond that cleanup.
 */
fun withNotificationsOn(mutedIds: List<String>, botId: String, on: Boolean): List<String> {
    val cleaned = mutedIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val id = botId.trim()
    if (id.isEmpty()) return cleaned
    return if (on) cleaned - id else if (id in cleaned) cleaned else cleaned + id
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

/** «ריווח בין השורות» (1.1.1): Regular is the pre-1.1.1 spacing and the default. */
enum class LineSpacingId(val id: String, val label: String, val multiplier: Float) {
    Compact("compact", "צפוף", 0.85f),
    Regular("regular", "רגיל", 1f),
    Spacious("spacious", "מרווח", 1.25f),
    ;

    /** Line height for a body style whose regular line height is [baseSp]. */
    fun lineHeightSp(baseSp: Float): Float = baseSp * multiplier

    companion object {
        fun fromId(id: String): LineSpacingId =
            entries.firstOrNull { it.id == id } ?: Regular
    }
}
