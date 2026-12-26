package com.galmerom.botbekalut.domain

/**
 * Remote UI sizing/colors (1.0.21, task 092), read from the Firestore
 * document `config/ui` so small tweaks do not need a new APK. Every field
 * has a built-in default equal to the 1.0.21 look (glossary dots doubled
 * again) and the 1.0.20 scroll bubble placement, so a missing, corrupt or
 * unreachable document simply keeps the current look. All parsing here is
 * pure (plain JVM, no Android framework calls) and unit-testable.
 */
data class UiConfig(
    val glossaryDotDiameterDp: Float = 4.6f,
    val glossaryDotSpacingDp: Float = 10.5f,
    val glossaryDotOffsetDp: Float = 3.6f,
    val glossaryDotColorHex: String = "#7EC89A",
    val glossaryTextColorHex: String = "#1B7A43",
    val glossaryUnderlineStyle: String = "dots",
    val scrollBubbleOffsetXDp: Float = 2f,
    val scrollBubbleGapDp: Float = 4f,
)

/** Field names in the Firestore document `config/ui`, in declaration order. */
val UI_CONFIG_FIELDS: List<String> = listOf(
    "glossaryDotDiameterDp",
    "glossaryDotSpacingDp",
    "glossaryDotOffsetDp",
    "glossaryDotColorHex",
    "glossaryTextColorHex",
    "glossaryUnderlineStyle",
    "scrollBubbleOffsetXDp",
    "scrollBubbleGapDp",
)

/**
 * Builds a [UiConfig] from a plain field map (the Firestore layer converts
 * the document snapshot to such a map). A null or empty map, or a missing
 * field, uses the built-in default for that field. Numbers accept any
 * [Number] and numeric strings; NaN, infinities and non-numeric values fall
 * back to the default. Valid numbers are clamped to their allowed range.
 * One bad field never discards the other valid fields, and unknown extra
 * fields are ignored.
 */
fun parseUiConfig(fields: Map<String, Any?>?): UiConfig {
    val defaults = UiConfig()
    if (fields.isNullOrEmpty()) return defaults
    return UiConfig(
        glossaryDotDiameterDp = parseUiNumber(
            fields["glossaryDotDiameterDp"], defaults.glossaryDotDiameterDp, 1.0f, 12.0f,
        ),
        glossaryDotSpacingDp = parseUiNumber(
            fields["glossaryDotSpacingDp"], defaults.glossaryDotSpacingDp, 2.0f, 24.0f,
        ),
        glossaryDotOffsetDp = parseUiNumber(
            fields["glossaryDotOffsetDp"], defaults.glossaryDotOffsetDp, 0.0f, 12.0f,
        ),
        glossaryDotColorHex = parseUiColor(
            fields["glossaryDotColorHex"], defaults.glossaryDotColorHex,
        ),
        glossaryTextColorHex = parseUiColor(
            fields["glossaryTextColorHex"], defaults.glossaryTextColorHex,
        ),
        glossaryUnderlineStyle = parseUiStyle(fields["glossaryUnderlineStyle"]),
        scrollBubbleOffsetXDp = parseUiNumber(
            fields["scrollBubbleOffsetXDp"], defaults.scrollBubbleOffsetXDp, 0.0f, 40.0f,
        ),
        scrollBubbleGapDp = parseUiNumber(
            fields["scrollBubbleGapDp"], defaults.scrollBubbleGapDp, 0.0f, 40.0f,
        ),
    )
}

private fun parseUiNumber(value: Any?, default: Float, min: Float, max: Float): Float {
    val parsed = when (value) {
        is Number -> value.toDouble()
        is String -> value.trim().toDoubleOrNull() ?: return default
        else -> return default
    }
    if (parsed.isNaN() || parsed.isInfinite()) return default
    return parsed.toFloat().coerceIn(min, max)
}

private fun parseUiColor(value: Any?, default: String): String {
    val hex = value as? String ?: return default
    return normalizeHexColor(hex) ?: default
}

private fun parseUiStyle(value: Any?): String {
    val style = (value as? String)?.trim()?.lowercase() ?: return "dots"
    return when (style) {
        "dots", "dotted" -> "dots"
        "solid" -> "solid"
        "wavy" -> "wavy"
        else -> "dots"
    }
}

/**
 * Normalizes `#RRGGBB` or `#AARRGGBB` (case-insensitive, surrounding
 * whitespace trimmed) to upper case with the leading `#`, or returns null
 * for anything else. Simple string checks only, no regular expressions.
 */
fun normalizeHexColor(hex: String): String? {
    val trimmed = hex.trim()
    if (!trimmed.startsWith("#")) return null
    val digits = trimmed.substring(1)
    if (digits.length != 6 && digits.length != 8) return null
    if (!digits.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return "#" + digits.uppercase()
}

/**
 * Parses `#RRGGBB` or `#AARRGGBB` to an ARGB value, or null when invalid.
 * A six-digit color gets a fully opaque alpha. Pure: the UI layer turns the
 * value into a Compose `Color`.
 */
fun parseHexColorOrNull(hex: String): Long? {
    val normalized = normalizeHexColor(hex) ?: return null
    val digits = normalized.substring(1)
    val value = digits.toLongOrNull(16) ?: return null
    return if (digits.length == 6) 0xFF000000L or value else value
}

/**
 * Cache encoding for the last successfully loaded config: one
 * `field=value` pair per line, in [UI_CONFIG_FIELDS] order. Pure, so the
 * SharedPreferences wrapper stays thin and this logic is unit-testable.
 */
fun encodeUiConfigCache(config: UiConfig): String = listOf(
    "glossaryDotDiameterDp=${config.glossaryDotDiameterDp}",
    "glossaryDotSpacingDp=${config.glossaryDotSpacingDp}",
    "glossaryDotOffsetDp=${config.glossaryDotOffsetDp}",
    "glossaryDotColorHex=${config.glossaryDotColorHex}",
    "glossaryTextColorHex=${config.glossaryTextColorHex}",
    "glossaryUnderlineStyle=${config.glossaryUnderlineStyle}",
    "scrollBubbleOffsetXDp=${config.scrollBubbleOffsetXDp}",
    "scrollBubbleGapDp=${config.scrollBubbleGapDp}",
).joinToString("\n")

/**
 * Decodes a cached config. A null, blank, corrupt or partial value falls
 * back to the built-in defaults (per field, through [parseUiConfig]).
 */
fun decodeUiConfigCache(cached: String?): UiConfig {
    if (cached.isNullOrBlank()) return UiConfig()
    val fields = mutableMapOf<String, Any?>()
    for (line in cached.lines()) {
        val separator = line.indexOf('=')
        if (separator <= 0) continue
        val key = line.substring(0, separator).trim()
        if (key in UI_CONFIG_FIELDS) {
            fields[key] = line.substring(separator + 1).trim()
        }
    }
    return parseUiConfig(fields)
}

/**
 * Which config to show: a successfully loaded remote config wins; a failed
 * or missing remote document (null) keeps the cached config; with no cache
 * either, the built-in defaults.
 */
fun chooseUiConfig(remote: UiConfig?, cached: UiConfig?): UiConfig =
    remote ?: cached ?: UiConfig()
