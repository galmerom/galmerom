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
    now: Long,
): List<Course> {
    val needle = query.trim()
    return items.filter { course ->
        stillCurrent(course.expireAt, now) &&
            (category.isEmpty() || course.category == category) &&
            (day.isEmpty() || day in course.weekdays) &&
            (timeOfDay.isEmpty() || course.timeOfDay == timeOfDay) &&
            (city.isEmpty() || course.city.trim() == city.trim()) &&
            (needle.isEmpty() || course.name.contains(needle, ignoreCase = true))
    }
}

const val COURSE_CITY_KARMIEL = "כרמיאל"
const val COURSE_CITY_MISGAV = "משגב"

/**
 * A course belongs to the «רחוק יותר» section (item 13) when its city is
 * known and is neither Karmiel nor Misgav (e.g. Akko, Nahariya, the Krayot,
 * Haifa). A blank city stays with the near courses, as today.
 */
fun isFarCourse(course: Course): Boolean {
    val city = course.city.trim()
    return city.isNotEmpty() && city != COURSE_CITY_KARMIEL && city != COURSE_CITY_MISGAV
}

/** Near (Karmiel/Misgav/unknown city) and far courses, order preserved. */
data class CourseSections(
    val near: List<Course>,
    val far: List<Course>,
)

fun splitCourseSections(courses: List<Course>): CourseSections =
    CourseSections(
        near = courses.filter { !isFarCourse(it) },
        far = courses.filter { isFarCourse(it) },
    )

/**
 * «מקום» filter options (item 13): «הכל», «כרמיאל», «משגב», then every far
 * city that exists in [courses] (the unfiltered data), each once, sorted.
 */
fun courseCityFilterOptions(courses: List<Course>): List<Pair<String, String>> {
    val farCities = courses
        .filter { isFarCourse(it) }
        .map { it.city.trim() }
        .distinct()
        .sorted()
    return listOf("" to "הכל", COURSE_CITY_KARMIEL to COURSE_CITY_KARMIEL, COURSE_CITY_MISGAV to COURSE_CITY_MISGAV) +
        farCities.map { it to it }
}
