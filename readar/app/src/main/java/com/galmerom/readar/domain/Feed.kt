package com.galmerom.readar.domain

fun pendingRecommendations(recommendations: List<Recommendation>): List<Recommendation> =
    recommendations
        .filter { it.uncertain || it.bookId == null }
        .sortedByDescending { it.createdAt }

fun radarGroups(groups: List<BookGroup>): List<BookGroup> =
    sortGroups(groups.filter { !it.book.archived && it.book.recipientId == SELF_ID })

fun activeGroups(groups: List<BookGroup>): List<BookGroup> =
    groups.filter { !it.book.archived }

fun archiveGroups(groups: List<BookGroup>): List<BookGroup> =
    sortGroups(groups.filter { it.book.archived && it.book.recipientId == SELF_ID })

fun mineAndOthers(
    groups: List<BookGroup>,
    personFilter: String?,
): Pair<List<BookGroup>, List<BookGroup>> {
    val active = activeGroups(groups)
    val mine = sortGroups(active.filter { it.book.recipientId == SELF_ID })
    val others = sortGroups(
        active.filter { it.book.recipientId != SELF_ID }
            .filter { personFilter == null || it.book.recipientId == personFilter },
    )
    return mine to others
}

fun matchesQuery(group: BookGroup, query: String, genre: String?): Boolean {
    if (!genre.isNullOrBlank() && !group.book.genre.equals(genre, ignoreCase = true)) return false
    if (query.isBlank()) return true
    val needle = normalizeTitle(query)
    if (needle.isBlank()) return true
    val hay = buildList {
        addAll(group.book.titles)
        addAll(group.book.authors)
        add(group.book.genre)
        group.recommendations.forEach { rec ->
            add(rec.transcript)
            add(rec.fromWhom)
            add(rec.link.orEmpty())
        }
    }.joinToString(" ")
    return normalizeTitle(hay).contains(needle)
}

fun matchesPending(recommendation: Recommendation, query: String): Boolean {
    if (query.isBlank()) return true
    val needle = normalizeTitle(query)
    return normalizeTitle(recommendation.transcript).contains(needle) ||
        normalizeTitle(recommendation.fromWhom).contains(needle)
}

data class LibraryEdit(
    val people: List<Person>,
    val books: List<Book>,
    val recommendations: List<Recommendation>,
)

fun canDeletePerson(person: Person): Boolean = !person.self && !person.locked

fun deletePerson(library: LibraryEdit, personId: String): LibraryEdit {
    val person = library.people.firstOrNull { it.id == personId } ?: return library
    if (!canDeletePerson(person)) return library
    return library.copy(
        people = library.people.filter { it.id != personId },
        books = library.books.map { book ->
            if (book.recipientId == personId) book.copy(recipientId = OTHER_ID) else book
        },
        recommendations = library.recommendations.map { rec ->
            if (rec.recipientId == personId) rec.copy(recipientId = OTHER_ID) else rec
        },
    )
}

fun titleHintFromLink(url: String): String? {
    val trimmed = url.trim()
    if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
    val path = trimmed.substringAfter("://").substringAfter("/").substringBefore("?").substringBefore("#")
    val last = path.substringAfterLast("/").trim()
    if (last.length < 3) return null
    if (last.all { it.isDigit() || it == '-' || it == '_' }) return null
    val decoded = try {
        java.net.URLDecoder.decode(last, "UTF-8")
    } catch (_: Exception) {
        last
    }
    val words = decoded.replace('-', ' ').replace('_', ' ').replace(Regex("\\s+"), " ").trim()
    return words.takeIf { it.any { ch -> ch.isLetter() } && it.length >= 3 }
}

fun shareText(group: BookGroup, recipient: String): String = buildString {
    append(group.book.displayTitle())
    val author = group.book.displayAuthor()
    if (author.isNotBlank()) {
        append(" — ")
        append(author)
    }
    append('\n')
    if (group.book.recipientId != SELF_ID) {
        append("ל")
        append(recipient)
        append('\n')
    }
    group.recommendations.forEach { rec ->
        val bits = listOfNotNull(
            rec.fromWhom.ifBlank { null }?.let { "ממי: $it" },
            rec.transcript.lineSequence().firstOrNull()?.trim()?.take(180)?.ifBlank { null },
            rec.link?.ifBlank { null },
        )
        if (bits.isNotEmpty()) {
            append("• ")
            append(bits.joinToString(" · "))
            append('\n')
        }
    }
}.trim()
