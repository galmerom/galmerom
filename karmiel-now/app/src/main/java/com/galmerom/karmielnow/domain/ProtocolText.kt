package com.galmerom.karmielnow.domain

/** Split `**bold**` markers into plain segments (true = bold). */
fun protocolBoldSegments(text: String): List<Pair<Boolean, String>> {
  if (!text.contains("**")) return autoBoldTopicSegments(text)
    val out = mutableListOf<Pair<Boolean, String>>()
    var i = 0
    var bold = false
    val buf = StringBuilder()
    while (i < text.length) {
        if (text.startsWith("**", i)) {
            if (buf.isNotEmpty()) {
                out += bold to buf.toString()
                buf.clear()
            }
            bold = !bold
            i += 2
            continue
        }
        buf.append(text[i])
        i++
    }
    if (buf.isNotEmpty()) out += bold to buf.toString()
    return out.ifEmpty { autoBoldTopicSegments(text) }
}

/** Bold the topic phrase before `:` or before the first clause on plain bullets. */
private fun autoBoldTopicSegments(text: String): List<Pair<Boolean, String>> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return emptyList()
    val colon = trimmed.indexOf(':')
    if (colon in 1 until trimmed.length - 1) {
        return listOf(true to trimmed.substring(0, colon + 1), false to trimmed.substring(colon + 1))
    }
    val dash = trimmed.indexOf('–').takeIf { it > 0 } ?: trimmed.indexOf('-').takeIf { it > 0 }
    if (dash != null && dash < trimmed.length - 1) {
        return listOf(true to trimmed.substring(0, dash + 1), false to trimmed.substring(dash + 1))
    }
    return listOf(false to trimmed)
}

enum class ProtocolLineKind { HEADING, BULLET }

/** One displayed protocol line: a section heading (level 0), a bullet (1) or a sub-bullet (2). */
data class ProtocolLine(
    val kind: ProtocolLineKind,
    val level: Int,
    val text: String,
)

/** Marker the app itself adds: headings get none, sub-bullets a hollow one, never «• •». */
fun protocolLineMarker(line: ProtocolLine): String = when {
    line.kind == ProtocolLineKind.HEADING -> ""
    line.level >= 2 -> "◦ "
    else -> "• "
}

private val PROTOCOL_BULLET_CHARS = setOf('•', '◦', '○', '●', '▪')

/**
 * Strip leading bullet markers the data may still carry (`•`, `◦`, `○`, `●`,
 * `▪`, `-`, `*`, repeated markers and surrounding spaces), so the app's own
 * single marker can never double up. `**bold**` is not a bullet and stays.
 */
fun stripProtocolBulletMarkers(text: String): String {
    var rest = text.trim()
    while (rest.isNotEmpty()) {
        if (rest.startsWith("**")) break
        val first = rest.first()
        val marker = first in PROTOCOL_BULLET_CHARS ||
            ((first == '-' || first == '*') &&
                (rest.length == 1 || rest[1].isWhitespace() || rest[1] in PROTOCOL_BULLET_CHARS))
        if (!marker) break
        rest = rest.substring(1).trim()
    }
    return rest
}

/**
 * Collapse a doubled heading number: «[1] 1. אישור» and «[1] .1 אישור» both
 * become «[1] אישור»; a plain «1. 1. אישור» becomes «1. אישור».
 */
fun collapseDoubledHeadingNumber(text: String): String {
    val trimmed = text.trim()
    if (trimmed.startsWith("**") && trimmed.length > 2) {
        return "**" + collapseDoubledHeadingNumber(trimmed.substring(2))
    }
    if (trimmed.startsWith("[")) {
        val close = trimmed.indexOf(']')
        if (close > 1) {
            val number = trimmed.substring(1, close).trim().toIntOrNull()
            if (number != null) {
                val rest = dropRepeatedNumber(trimmed.substring(close + 1), number)
                if (rest != null) return trimmed.substring(0, close + 1) + " " + rest
            }
        }
        return trimmed
    }
    val digits = trimmed.takeWhile { it.isDigit() }
    if (digits.isNotEmpty() && trimmed.getOrNull(digits.length) == '.') {
        val rest = dropRepeatedNumber(trimmed.substring(digits.length + 1), digits.toInt())
        if (rest != null) return "$digits. $rest"
    }
    return trimmed
}

/** After a heading number, drop a repeated «.1», «1.» or «1» of the same value; null when absent. */
private fun dropRepeatedNumber(after: String, number: Int): String? {
    var rest = after.trimStart()
    if (rest.startsWith(".")) rest = rest.substring(1).trimStart()
    val digits = rest.takeWhile { it.isDigit() }
    if (digits.isEmpty() || digits.toIntOrNull() != number) return null
    val tail = rest.substring(digits.length)
    if (tail.isNotEmpty() && !tail.first().isWhitespace() && tail.first() != '.') return null
    return tail.removePrefix(".").trimStart()
}

/** Clean one protocol line for display: no data bullet markers, no doubled heading number. */
fun cleanProtocolLineText(text: String): String =
    collapseDoubledHeadingNumber(stripProtocolBulletMarkers(text))

/**
 * Parse `summary_expanded_outline`: a list of maps
 * `{"kind": "heading" | "bullet", "level": 0 | 1 | 2, "text": "..."}`.
 * Unknown kinds fall back to the level; blank lines are dropped.
 */
fun parseProtocolOutline(raw: Any?): List<ProtocolLine> = asMapList(raw).mapNotNull { row ->
    val text = asString(row["text"])?.let { cleanProtocolLineText(it) }?.takeIf { it.isNotBlank() }
        ?: return@mapNotNull null
    val level = asInt(row["level"])
    val heading = asString(row["kind"])?.lowercase() == "heading" || level == 0
    if (heading) {
        ProtocolLine(ProtocolLineKind.HEADING, 0, text)
    } else {
        ProtocolLine(ProtocolLineKind.BULLET, if ((level ?: 1) >= 2) 2 else 1, text)
    }
}

/**
 * Lines to display for a protocol. The outline wins when present; otherwise
 * `summary_bullets` are used, where a line fully wrapped in `**...**` is a
 * heading and a leading `◦`/`○` marks a sub-bullet.
 */
fun protocolDisplayLines(item: Protocol): List<ProtocolLine> {
    if (item.outline.isNotEmpty()) {
        return item.outline.map { line -> line.copy(text = cleanProtocolLineText(line.text)) }
            .filter { it.text.isNotBlank() }
    }
    return item.bullets.mapNotNull { bullet ->
        val trimmed = bullet.trim()
        if (trimmed.isEmpty()) return@mapNotNull null
        if (trimmed.startsWith("**") && trimmed.endsWith("**") && trimmed.length > 4) {
            val text = cleanProtocolLineText(trimmed.substring(2, trimmed.length - 2))
            if (text.isBlank()) null else ProtocolLine(ProtocolLineKind.HEADING, 0, text)
        } else {
            val subBullet = trimmed.first() == '◦' || trimmed.first() == '○'
            val text = cleanProtocolLineText(trimmed)
            if (text.isBlank()) null else ProtocolLine(ProtocolLineKind.BULLET, if (subBullet) 2 else 1, text)
        }
    }
}
