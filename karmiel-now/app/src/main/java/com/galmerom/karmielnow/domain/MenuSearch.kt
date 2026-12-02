package com.galmerom.karmielnow.domain

fun matchingDishes(place: Place, query: String): List<MenuItem> {
    val needle = normKey(query)
    if (needle.isEmpty()) return emptyList()
    if (place.menuItems.isNotEmpty()) {
        return place.menuItems.filter { item ->
            normKey(item.name).contains(needle) || normKey(item.section.orEmpty()).contains(needle)
        }
    }
    val text = place.menuText ?: return emptyList()
    return text.lineSequence().map { it.trim() }.filter { line ->
        line.isNotEmpty() && normKey(line).contains(needle)
    }.map { line -> MenuItem(name = line.take(80)) }.toList()
}

fun placeHasAnyMenu(place: Place): Boolean =
    place.menuItems.isNotEmpty() || !place.menuText.isNullOrBlank()

/** Dish text matches `menu_text` or a `menu_items` name. The place name matches the same query. */
fun matchesQuery(place: Place, query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    if (place.name.contains(needle, ignoreCase = true)) return true
    if (place.menuText?.contains(needle, ignoreCase = true) == true) return true
    return place.menuItems.any { it.name.contains(needle, ignoreCase = true) }
}
