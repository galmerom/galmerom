package com.galmerom.karmielnow.domain

fun badgeFloor(openedAt: Long, installTime: Long): Long = maxOf(openedAt, installTime)

fun countNewer(times: List<Long?>, floor: Long): Int = times.count { it != null && it > floor }

fun badgeLabel(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}

fun cinemaBadgeCount(films: List<Film>, openedAt: Long, installTime: Long): Int {
    val floor = badgeFloor(openedAt, installTime)
    return films.filter { (it.firstSeenAt ?: 0L) > floor }
        .map { it.filmKey?.ifBlank { null } ?: it.title }
        .distinct()
        .size
}

fun medAnswerText(answer: String?, answerHe: String?): String? =
    answer?.takeIf { it.isNotBlank() } ?: answerHe?.takeIf { it.isNotBlank() }

const val MED_BOT_ID = "79cd6dde-e947-4c0f-8487-9e969061519e"

fun medPrompt(name: String, requestId: String): String {
    val shown = name.ifBlank { "בתמונה" }
    return "חפש לי את התרופה הזאת: $shown — איפה יש במלאי בכרמיאל ועד מתי פתוח. " +
        "בסוף החיפוש החזר את התשובה לאפליקציה כרמיאל עכשיו עם: " +
        "python3 /home/box/agent-data/karmiel-now/kn_med.py answer --id $requestId --text \"<התשובה>\""
}

fun eventBadgeCount(events: List<EventItem>, openedAt: Long, installTime: Long, now: Long): Int {
    val floor = badgeFloor(openedAt, installTime)
    return events.count { event ->
        eventVisible(event, now, showHidden = false, tier = null) &&
            (event.firstSeenAt ?: 0L) > floor
    }
}

fun newsBadgeCount(items: List<NewsItem>, openedAt: Long, installTime: Long, now: Long): Int {
    val floor = badgeFloor(openedAt, installTime)
    return newsForHome(items, now).count { (it.firstSeenAt ?: 0L) > floor }
}

fun <T> applyOnlyNew(items: List<T>, onlyNew: Boolean, firstSeen: (T) -> Long?, dotFloor: Long): List<T> =
    if (!onlyNew) items else items.filter { (firstSeen(it) ?: 0L) > dotFloor }

fun <T> applyHiddenFeed(
    items: List<T>,
    hiddenIds: Set<String>,
    hiddenOnly: Boolean,
    idOf: (T) -> String,
): List<T> =
    if (hiddenOnly) items.filter { idOf(it) in hiddenIds } else items.filter { idOf(it) !in hiddenIds }

fun <T> applyHeartsOnly(items: List<T>, onlyHearts: Boolean, ids: Set<String>, idOf: (T) -> String): List<T> =
    if (!onlyHearts) items else items.filter { idOf(it) in ids }

/** Items whose first-seen time is after [dotFloor], then the rest, original order kept inside each side. */
fun <T> splitNew(items: List<T>, firstSeen: (T) -> Long?, dotFloor: Long): Pair<List<T>, List<T>> {
    val fresh = ArrayList<T>()
    val rest = ArrayList<T>()
    items.forEach { item ->
        if ((firstSeen(item) ?: 0L) > dotFloor) fresh.add(item) else rest.add(item)
    }
    return fresh to rest
}
