package com.galmerom.karmielnow.domain

fun asString(value: Any?): String? = when (value) {
    is String -> value.trim().ifBlank { null }
    else -> null
}

fun asInt(value: Any?): Int? = when (val raw = unwrapNumber(value)) {
    is Number -> raw.toInt()
    is String -> raw.toIntOrNull()
    else -> null
}

fun asDouble(value: Any?): Double? = when (val raw = unwrapNumber(value)) {
    is Number -> raw.toDouble()
    is String -> raw.toDoubleOrNull()
    else -> null
}

fun asBool(value: Any?): Boolean? = when (value) {
    is Boolean -> value
    is String -> when (value.trim().lowercase()) {
        "true", "1", "yes" -> true
        "false", "0", "no" -> false
        else -> null
    }
    is Number -> value.toInt() != 0
    else -> null
}

fun asStringList(value: Any?): List<String> = when (value) {
    is List<*> -> value.mapNotNull { asString(it) }
    is String -> listOfNotNull(asString(value))
    else -> emptyList()
}

fun asMapList(value: Any?): List<Map<String, Any?>> = when (value) {
    is List<*> -> value.mapNotNull { item ->
        (item as? Map<*, *>)?.entries?.associate { (key, entry) -> key.toString() to entry }
    }
    is Map<*, *> -> value.entries
        .sortedBy { it.key.toString().toIntOrNull() ?: Int.MAX_VALUE }
        .mapNotNull { entry ->
            (entry.value as? Map<*, *>)?.entries?.associate { (key, item) -> key.toString() to item }
        }
    else -> emptyList()
}

fun asPrice(value: Any?): String? = when (val raw = unwrapNumber(value)) {
    null -> null
    is Number -> {
        val number = raw.toDouble()
        if (number % 1.0 == 0.0) number.toLong().toString() else number.toString()
    }
    is String -> raw.trim().ifBlank { null }
    else -> null
}

private val CYRILLIC = Regex("\\p{IsCyrillic}")

fun containsCyrillic(text: String): Boolean = CYRILLIC.containsMatchIn(text)

private fun unwrapNumber(value: Any?): Any? {
    val map = value as? Map<*, *> ?: return value
    return when {
        map.containsKey("integerValue") -> map["integerValue"]
        map.containsKey("doubleValue") -> map["doubleValue"]
        else -> value
    }
}
