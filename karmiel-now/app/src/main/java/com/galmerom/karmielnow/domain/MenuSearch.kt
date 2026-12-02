package com.galmerom.karmielnow.domain

/** Dish text is a substring of `menu_text`. The place name matches the same query. */
fun matchesQuery(place: Place, query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    if (place.name.contains(needle, ignoreCase = true)) return true
    return place.menuText?.contains(needle, ignoreCase = true) == true
}
