package com.galmerom.karmielnow.domain

import kotlinx.serialization.Serializable

@Serializable
data class ScrollAnchor(
    val itemId: String = "",
    val offset: Int = 0,
)

@Serializable
data class AppSettings(
    val themeId: String = ThemeId.Green.id,
    val fontScale: String = FontSizeId.Large.id,
    val anchors: Map<String, ScrollAnchor> = emptyMap(),
    val homeArea: String = "",
    val updatedAt: Long = 0L,
    val ynetAlerts: Boolean = true,
    val trucksOpenedAt: Long = 0L,
    val truckRadiusKm: Int = 10,
    val themeMigrated: Boolean = false,
    val installTime: Long = 0L,
    val openedAt: Map<String, Long> = emptyMap(),
    val yardNeighborhood: String = "",
    val yardStreet: String = "",
    val medRequestId: String = "",
    val docRequestId: String = "",
    val seenNewEventIds: List<String> = emptyList(),
    /** Cached `UserRole` wire (`family` / `relative`) for offline cold start. */
    val cachedUserRole: String = "",
) {
    fun sanitized(): AppSettings = copy(
        themeId = ThemeId.fromId(themeId).id,
        fontScale = FontSizeId.fromId(fontScale).id,
        anchors = anchors.filterKeys { it.isNotBlank() }.filterValues { it.itemId.isNotBlank() },
    )
}

enum class ThemeId(val id: String, val label: String) {
    Green("green", "ירוק כרמיאל"),
    Red("red", "אדום כרמיאל"),
    Blue("blue", "כחול"),
    Ocean("ocean", "אוקיינוס"),
    Sage("sage", "מרווה"),
    Lilac("lilac", "לילך"),
    Warm("warm", "חמים"),
    ;

    companion object {
        fun fromId(id: String): ThemeId = entries.firstOrNull { it.id == id } ?: Green
    }
}

/** Stored blue becomes the new green default once. Later picks of blue stay. */
fun migrateTheme(settings: AppSettings): AppSettings {
    if (settings.themeMigrated) return settings
    val theme = if (settings.themeId == "blue") ThemeId.Green.id else ThemeId.fromId(settings.themeId).id
    return settings.copy(themeId = theme, themeMigrated = true)
}

/** Sizes only grow from בינוני. There is no smaller step. */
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
