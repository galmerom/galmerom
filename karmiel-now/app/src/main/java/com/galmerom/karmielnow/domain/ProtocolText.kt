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