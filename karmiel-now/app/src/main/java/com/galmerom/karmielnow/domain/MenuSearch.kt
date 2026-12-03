package com.galmerom.karmielnow.domain

fun matchingDishes(place: Place, query: String): List<MenuItem> {
    if (normKey(query).isEmpty()) return emptyList()
    if (place.menuItems.isNotEmpty()) {
        return place.menuItems.filter { item ->
            menuFieldMatches(item.name, query) || menuFieldMatches(item.section.orEmpty(), query)
        }
    }
    val text = place.menuText ?: return emptyList()
    return text.lineSequence().map { it.trim() }.filter { line ->
        line.isNotEmpty() && menuFieldMatches(line, query)
    }.map { line -> MenuItem(name = line.take(80)) }.toList()
}

fun placeHasAnyMenu(place: Place): Boolean =
    place.menuItems.isNotEmpty() || !place.menuText.isNullOrBlank()

/** Menu items or menu-text lines match. The place name never does. */
fun matchesQuery(place: Place, query: String): Boolean {
    if (normKey(query).isEmpty()) return true
    return matchingDishes(place, query).isNotEmpty()
}

/**
 * At most one place, and only when the query resembles a restaurant name.
 * «מרק» does not match «שרונה מרקט».
 */
fun bestPlaceNameMatch(places: List<Place>, query: String): Place? {
    val needle = normKey(query)
    if (needle.isEmpty()) return null
    val hits = places.mapNotNull { place -> nameHit(place, needle) }
    return hits.sortedWith(
        compareBy<NameHit> { it.rank }
            .thenByDescending { it.overlap }
            .thenByDescending { it.place.googleRating ?: -1.0 },
    ).firstOrNull()?.place
}

private data class NameHit(val place: Place, val rank: Int, val overlap: Int)

private fun nameHit(place: Place, needle: String): NameHit? {
    val name = normKey(place.name)
    if (name.isEmpty()) return null
    val tokens = name.split(" ").filter { it.isNotEmpty() }
    val lead = tokens.firstOrNull()
    return when {
        name == needle -> NameHit(place, 0, name.length)
        tokens.any { tokenMatches(it, needle) } -> NameHit(place, 1, needle.length)
        name.startsWith(needle) -> NameHit(place, 2, needle.length)
        lead != null && lead.length >= 2 && (needle == lead || needle.startsWith("$lead ")) ->
            NameHit(place, 3, lead.length)
        else -> null
    }
}

private fun menuFieldMatches(text: String, query: String): Boolean {
    val needle = normKey(query)
    if (needle.isEmpty()) return false
    val normalized = normKey(text)
    if (normalized.isEmpty()) return false
    if (normalized == needle) return true
    return normalized.split(" ").any { token -> token.isNotEmpty() && tokenMatches(token, needle) }
}

private fun tokenMatches(token: String, needle: String): Boolean {
    if (token == needle) return true
    if (!token.startsWith(needle) || token.length == needle.length) return false
    val suffix = token.substring(needle.length)
    // After normKey, final mem/nun/etc. are already the regular letter.
    return suffix == "\u05D9\u05DE" || suffix == "\u05D5\u05EA" || suffix == "\u05D4"
}
