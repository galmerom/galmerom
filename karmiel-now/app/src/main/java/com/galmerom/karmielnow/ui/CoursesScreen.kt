package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.galmerom.karmielnow.domain.coursesForScreen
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
private val CITIES = listOf("" to "הכל", "כרמיאל" to "כרמיאל", "משגב" to "משגב")

@Composable
fun CoursesScreen(items: List<Course>?, refreshing: Boolean, dotFloor: Long) {
    val context = LocalContext.current
    var category by remember { mutableStateOf("") }
    var day by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var mixed by remember { mutableStateOf(false) }
    var onlyNew by remember { mutableStateOf(false) }
    var heartsOnly by remember { mutableStateOf(false) }
    var hiddenOnly by remember { mutableStateOf(false) }
    val hearts = rememberFeedHearts("courses")
    val hidden = rememberFeedHidden("courses")
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val source = items
        if (source == null) {
            EmptyNote(if (refreshing) "טוען…" else "אין מידע כרגע")
            return@Column
        }
        FeedSearchBar(query, { query = it }, "חיפוש לפי שם", heartsOnly, { heartsOnly = !heartsOnly }, Modifier.padding(top = 8.dp))
        val categories = listOf("" to "הכל") + source.map { it.category }.filter { it.isNotBlank() }.distinct().sorted().map { it to it }
        FilterBar {
            FilterMenu("סוג חוג", category, categories) { category = it }
            FilterMenu("יום", day, DAYS) { day = it }
            FilterMenu("בוקר או ערב", time, TIMES) { time = it }
            FilterMenu("מקום", city, CITIES) { city = it }
            FilterChipToggle("הצג גם קבוצות מעורבות עם נוער", mixed) { mixed = !mixed }
            FilterChipToggle("חדשים", onlyNew) { onlyNew = !onlyNew }
            FilterChipToggle("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
        }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        hidden.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val now = System.currentTimeMillis()
        val shown = applyHiddenFeed(
            applyHeartsOnly(
                applyOnlyNew(coursesForScreen(source, category, day, time, city, query, mixed, now), onlyNew, { it.firstSeenAt }, dotFloor),
                heartsOnly,
                hearts.ids,
            ) { it.id },
            hidden.ids,
            hiddenOnly,
        ) { it.id }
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
        val (freshRaw, rest) = splitNew(shown, { it.firstSeenAt }, dotFloor)
        val fresh = freshRaw.sortedByDescending { it.firstSeenAt ?: 0L }
        ScrollableFeed(Modifier.weight(1f)) {
            if (fresh.isNotEmpty()) {
                item(key = "new-header") { NewSectionHeader() }
                items(fresh, key = { "new-${it.id}" }) { course ->
                    CourseCard(course, true, course.id in hearts.ids, { hearts.toggle(course.id) }) { openHttp(context, course.sourceUrl) }
                }
                item(key = "new-end") { NewSectionEnd() }
            }
            items(rest, key = { it.id }) { course ->
                CourseCard(course, false, course.id in hearts.ids, { hearts.toggle(course.id) }) { openHttp(context, course.sourceUrl) }
            }
        }
    }
}

@Composable
private fun CourseCard(course: Course, isNew: Boolean, hearted: Boolean, onHeart: () -> Unit, onRegister: () -> Unit) {
    FeedCard(false, null) {
        HeartToggle(hearted, onHeart)
        if (isNew) Text("חדש", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Text(course.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
        if (course.schedule.isNotBlank()) Text(course.schedule, style = MaterialTheme.typography.bodyLarge)
        if (course.venue.isNotBlank()) Text(course.venue, style = MaterialTheme.typography.bodyMedium)
        if (course.price.isNotBlank()) Text(course.price, style = MaterialTheme.typography.bodyMedium)
        if (course.age.isNotBlank()) Text(course.age, style = MaterialTheme.typography.bodyMedium)
        if (course.sourceUrl.isNotBlank()) TextButton(onClick = onRegister) { Text("הרשמה") }
    }
}
