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
        event.tier != 3 &&
            eventVisible(event, now, showHidden = false, tier = null) &&
            (event.firstSeenAt ?: 0L) > floor
    }
}
