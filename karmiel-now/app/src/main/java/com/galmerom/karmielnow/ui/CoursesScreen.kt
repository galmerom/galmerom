package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.Course
import com.galmerom.karmielnow.domain.applyHeartsOnly
import com.galmerom.karmielnow.domain.applyHiddenFeed
import com.galmerom.karmielnow.domain.applyOnlyNew
import com.galmerom.karmielnow.domain.courseCityFilterOptions
import com.galmerom.karmielnow.domain.coursesForScreen
import com.galmerom.karmielnow.domain.splitCourseSections
import com.galmerom.karmielnow.domain.splitNew

private val DAYS = listOf(
    "" to "הכל",
    "sun" to "ראשון",
    "mon" to "שני",
    "tue" to "שלישי",
    "wed" to "רביעי",
    "thu" to "חמישי",
    "fri" to "שישי",
    "sat" to "שבת",
)
private val TIMES = listOf("" to "הכל", "morning" to "בוקר", "noon" to "צהריים", "evening" to "ערב")

@Composable
fun CoursesScreen(items: List<Course>?, refreshing: Boolean, dotFloor: Long) {
    val context = LocalContext.current
    var category by remember { mutableStateOf("") }
    var day by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var onlyNew by remember { mutableStateOf(false) }
    var heartsOnly by remember { mutableStateOf(false) }
    var hiddenOnly by remember { mutableStateOf(false) }
    val hearts = rememberFeedHearts("courses")
    val hidden = rememberFeedHidden("courses")
    var showFilterSheet by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val source = items
        if (source == null) {
            EmptyNote(if (refreshing) "טוען…" else "אין מידע כרגע")
            return@Column
        }
        val categories = listOf("" to "הכל (כולל נוער)") + source.map { it.category }.filter { it.isNotBlank() }.distinct().sorted().map { it to it }
        val cityOptions = courseCityFilterOptions(source)
        fun resetFilters() {
            category = ""; day = ""; time = ""; city = ""; onlyNew = false; hiddenOnly = false
        }
        val activeFilters = buildList {
            if (category.isNotBlank()) add(ActiveFilter("סוג חוג: $category") { category = "" })
            if (day.isNotBlank()) {
                val label = DAYS.firstOrNull { it.first == day }?.second ?: day
                add(ActiveFilter("יום: $label") { day = "" })
            }
            if (time.isNotBlank()) {
                val label = TIMES.firstOrNull { it.first == time }?.second ?: time
                add(ActiveFilter("זמן: $label") { time = "" })
            }
            if (city.isNotBlank()) {
                val label = cityOptions.firstOrNull { it.first == city }?.second ?: city
                add(ActiveFilter("מקום: $label") { city = "" })
            }
            if (onlyNew) add(ActiveFilter("חדשים") { onlyNew = false })
            if (hiddenOnly) add(ActiveFilter("מוסתרים") { hiddenOnly = false })
        }
        val activeCount = activeFilterCount(
            listOf(
                category.isNotBlank(), day.isNotBlank(), time.isNotBlank(),
                city.isNotBlank(), onlyNew, hiddenOnly,
            ),
        )
        FeedSearchBar(
            query, { query = it }, "חיפוש לפי שם", heartsOnly, { heartsOnly = !heartsOnly },
            Modifier.padding(top = 8.dp),
            trailing = { UnifiedFilterButton(activeCount) { showFilterSheet = true } },
        )
        ActiveFilterChips(activeFilters)
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        hidden.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val now = System.currentTimeMillis()
        val shown = applyHiddenFeed(
            applyHeartsOnly(
                applyOnlyNew(coursesForScreen(source, category, day, time, city, query, now), onlyNew, { it.firstSeenAt }, dotFloor),
                heartsOnly,
                hearts.ids,
            ) { it.id },
            hidden.ids,
            hiddenOnly,
        ) { it.id }
        if (showFilterSheet) {
            UnifiedFilterSheet(
                resultLabel = "הצג ${shown.size} חוגים",
                onReset = { resetFilters() },
                onDismiss = { showFilterSheet = false },
            ) {
                FilterSection("סוג חוג", Icons.Outlined.Category) {
                    FilterChipGroup {
                        categories.forEach { (id, label) ->
                            FilterOptionChip(label, category == id) { category = id }
                        }
                    }
                }
                FilterSection("יום", Icons.Outlined.Event) {
                    FilterChipGroup {
                        DAYS.forEach { (id, label) ->
                            FilterOptionChip(label, day == id) { day = id }
                        }
                    }
                }
                FilterSection("זמן", Icons.Outlined.Schedule) {
                    FilterChipGroup {
                        TIMES.forEach { (id, label) ->
                            FilterOptionChip(label, time == id) { time = id }
                        }
                    }
                }
                FilterSection("מקום", Icons.Outlined.Place) {
                    FilterChipGroup {
                        cityOptions.forEach { (id, label) ->
                            FilterOptionChip(label, city == id) { city = id }
                        }
                    }
                }
                FilterSection("הצגה", Icons.Outlined.Visibility) {
                    FilterChipGroup {
                        FilterOptionChip("חדשים", onlyNew) { onlyNew = !onlyNew }
                        FilterOptionChip("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            EmptyNote(
                when {
                    hiddenOnly -> "אין פריטים מוסתרים."
                    heartsOnly -> "אין לבבות בסינון הזה."
                    onlyNew -> "אין חוגים חדשים."
                    else -> "לא נמצאו תוצאות"
                },
            )
        }
        // «רחוק יותר» (item 13): far-city courses below the Karmiel/Misgav
        // ones. All filters above already applied to both sections; the
        // heading appears only when far courses remain after filtering.
        val sections = splitCourseSections(shown)
        ScrollableFeed(Modifier.weight(1f)) {
            courseSectionItems("near", sections.near, dotFloor, hearts.ids, hearts.toggle, showCity = false) { course ->
                openHttp(context, course.sourceUrl)
            }
            if (sections.far.isNotEmpty()) {
                item(key = "far-header") {
                    Text(
                        "רחוק יותר",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                }
                courseSectionItems("far", sections.far, dotFloor, hearts.ids, hearts.toggle, showCity = true) { course ->
                    openHttp(context, course.sourceUrl)
                }
            }
        }
    }
}

/** One courses section, keeping the existing «חדש» grouping inside it. */
private fun LazyListScope.courseSectionItems(
    sectionKey: String,
    courses: List<Course>,
    dotFloor: Long,
    heartIds: Set<String>,
    onHeart: (String) -> Unit,
    showCity: Boolean,
    onRegister: (Course) -> Unit,
) {
    val (freshRaw, rest) = splitNew(courses, { it.firstSeenAt }, dotFloor)
    val fresh = freshRaw.sortedByDescending { it.firstSeenAt ?: 0L }
    if (fresh.isNotEmpty()) {
        item(key = "$sectionKey-new-header") { NewSectionHeader() }
        items(fresh, key = { "$sectionKey-new-${it.id}" }) { course ->
            CourseCard(course, true, course.id in heartIds, { onHeart(course.id) }, showCity) { onRegister(course) }
        }
        item(key = "$sectionKey-new-end") { NewSectionEnd() }
    }
    items(rest, key = { "$sectionKey-${it.id}" }) { course ->
        CourseCard(course, false, course.id in heartIds, { onHeart(course.id) }, showCity) { onRegister(course) }
    }
}

@Composable
private fun CourseCard(
    course: Course,
    isNew: Boolean,
    hearted: Boolean,
    onHeart: () -> Unit,
    showCity: Boolean,
    onRegister: () -> Unit,
) {
    FeedCard(false, null) {
        if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        FeedTitleRow(course.name, hearted, onHeart)
        if (showCity && course.city.isNotBlank()) {
            Text(course.city.trim(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (course.schedule.isNotBlank()) Text(course.schedule, style = MaterialTheme.typography.bodyLarge)
        if (course.venue.isNotBlank()) Text(course.venue, style = MaterialTheme.typography.bodyMedium)
        if (course.price.isNotBlank()) Text(course.price, style = MaterialTheme.typography.bodyMedium)
        if (course.age.isNotBlank()) Text(course.age, style = MaterialTheme.typography.bodyMedium)
        if (course.sourceUrl.isNotBlank()) TextButton(onClick = onRegister) { Text("הרשמה") }
    }
}
