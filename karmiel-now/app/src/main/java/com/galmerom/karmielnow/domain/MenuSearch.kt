package com.galmerom.karmielnow.domain

/** Dish text matches `menu_text` or a `menu_items` name. The place name matches the same query. */
fun matchesQuery(place: Place, query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    if (place.name.contains(needle, ignoreCase = true)) return true
    if (place.menuText?.contains(needle, ignoreCase = true) == true) return true
    return place.menuItems.any { it.name.contains(needle, ignoreCase = true) }
}
