package com.galmerom.karmielnow.domain

data class Course(
    val id: String = "",
    val name: String = "",
    val category: String = "",
    val city: String = "",
    val venue: String = "",
    val schedule: String = "",
    val weekdays: List<String> = emptyList(),
    val timeOfDay: String = "",
    val price: String = "",
    val age: String = "",
    val mixed: Boolean = false,
    val sourceUrl: String = "",
    val expireAt: Long? = null,
    val firstSeenAt: Long? = null,
)

fun parseCourse(id: String, raw: Map<String, Any?>): Course? {
    val name = asString(raw["name"]) ?: return null
    return Course(
        id = id,
        name = name,
        category = asString(raw["category_he"]).orEmpty(),
        city = asString(raw["city"]).orEmpty(),
        venue = asString(raw["venue"]).orEmpty(),
        schedule = asString(raw["schedule_he"]).orEmpty(),
        weekdays = asStringList(raw["weekdays"]),
        timeOfDay = asString(raw["time_of_day"]).orEmpty(),
        price = asString(raw["price"]).orEmpty(),
        age = asString(raw["age_he"]).orEmpty(),
        mixed = asBool(raw["mixed"]) == true,
        sourceUrl = asString(raw["source_url"]).orEmpty(),
        expireAt = epochMillis(raw["expire_at"]),
        firstSeenAt = epochMillis(raw["first_seen_at"]),
    )
}

fun coursesForScreen(
    items: List<Course>,
    category: String,
    day: String,
    timeOfDay: String,
    city: String,
    query: String,
    showMixed: Boolean,
    now: Long,
): List<Course> {
    val needle = query.trim()
    return items.filter { course ->
        stillCurrent(course.expireAt, now) &&
            (showMixed || !course.mixed) &&
            (category.isEmpty() || course.category == category) &&
            (day.isEmpty() || day in course.weekdays) &&
            (timeOfDay.isEmpty() || course.timeOfDay == timeOfDay) &&
            (city.isEmpty() || course.city == city) &&
            (needle.isEmpty() || course.name.contains(needle, ignoreCase = true))
    }
}
