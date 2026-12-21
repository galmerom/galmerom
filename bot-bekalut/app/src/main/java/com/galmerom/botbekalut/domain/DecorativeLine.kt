package com.galmerom.botbekalut.domain

enum class DecorativeLineStyle {
    Thin,
    Thick,
    Wave,
    Arc,
    Gradient,
}

/** Readable on the light backgrounds of every theme, like the inline marker colors. */
enum class DecorativeLineColor(val argb: Long) {
    Red(0xFFC62828),
    Green(0xFF2E7D32),
    Blue(0xFF1565C0),
    Yellow(0xFFF9A825),
    Gray(0xFF546E7A),
}

/**
 * A decorative line drawn directly under a heading. A null [color] means the accent
 * color of the current color theme.
 */
data class DecorativeLine(
    val style: DecorativeLineStyle = DecorativeLineStyle.Thin,
    val color: DecorativeLineColor? = null,
)

private val DECORATIVE_STYLES = mapOf(
    "עבה" to DecorativeLineStyle.Thick,
    "thick" to DecorativeLineStyle.Thick,
    "גל" to DecorativeLineStyle.Wave,
    "wave" to DecorativeLineStyle.Wave,
    "קשת" to DecorativeLineStyle.Arc,
    "arc" to DecorativeLineStyle.Arc,
    "גרדיאנט" to DecorativeLineStyle.Gradient,
    "gradient" to DecorativeLineStyle.Gradient,
    "דק" to DecorativeLineStyle.Thin,
    "thin" to DecorativeLineStyle.Thin,
)

private val DECORATIVE_COLORS = mapOf(
    "אדום" to DecorativeLineColor.Red,
    "red" to DecorativeLineColor.Red,
    "ירוק" to DecorativeLineColor.Green,
    "green" to DecorativeLineColor.Green,
    "כחול" to DecorativeLineColor.Blue,
    "blue" to DecorativeLineColor.Blue,
    "צהוב" to DecorativeLineColor.Yellow,
    "yellow" to DecorativeLineColor.Yellow,
    "אפור" to DecorativeLineColor.Gray,
    "gray" to DecorativeLineColor.Gray,
    "grey" to DecorativeLineColor.Gray,
)

/**
 * Parses a whole-line decorative-line marker: `{קו}`, `{קו:עבה}`, `{קו:גל}`,
 * `{קו:קשת}`, `{קו:גרדיאנט}`, with an optional color (`{קו:כחול}`, `{קו:גל-ירוק}`,
 * `{קו:גרדיאנט-אדום}`), and the English aliases `{line}`, `{line:thick}`,
 * `{line:wave}`, `{line:arc}`, `{line:gradient}`. Returns null for anything else,
 * so an unknown or malformed marker stays as plain text. No regex, so there is
 * nothing here that can fail on Android ICU.
 */
fun parseDecorativeLineMarker(line: String): DecorativeLine? {
    val trimmed = line.trim()
    if (trimmed.length < 3 || !trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
    val inner = trimmed.substring(1, trimmed.length - 1).trim()
    val colon = inner.indexOf(':')
    val head = (if (colon < 0) inner else inner.substring(0, colon)).trim()
    if (head != "קו" && head.lowercase() != "line") return null
    if (colon < 0) return DecorativeLine()
    val spec = inner.substring(colon + 1).trim()
    if (spec.isEmpty()) return null
    val tokens = spec.split('-', ' ', '\t').map { it.trim() }.filter { it.isNotEmpty() }
    if (tokens.isEmpty() || tokens.size > 2) return null
    var style: DecorativeLineStyle? = null
    var color: DecorativeLineColor? = null
    for (token in tokens) {
        val key = token.lowercase()
        val tokenStyle = DECORATIVE_STYLES[token] ?: DECORATIVE_STYLES[key]
        val tokenColor = DECORATIVE_COLORS[token] ?: DECORATIVE_COLORS[key]
        when {
            tokenStyle != null -> {
                if (style != null) return null
                style = tokenStyle
            }
            tokenColor != null -> {
                if (color != null) return null
                color = tokenColor
            }
            else -> return null
        }
    }
    return DecorativeLine(
        style = style ?: DecorativeLineStyle.Thin,
        color = color,
    )
}
