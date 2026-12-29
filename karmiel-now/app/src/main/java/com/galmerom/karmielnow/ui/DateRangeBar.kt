package com.galmerom.karmielnow.ui

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.pickerDayMillis
import java.time.Instant

@Composable
fun DateRangeControls(
    from: Long?,
    to: Long?,
    onFrom: (Long?) -> Unit,
    onTo: (Long?) -> Unit,
) {
    var picking by remember { mutableStateOf<String?>(null) }
    FilterChipToggle(from?.let { "מתאריך ${formatFilterDay(it)}" } ?: "מתאריך", from != null) { picking = "from" }
    FilterChipToggle(to?.let { "עד תאריך ${formatFilterDay(it)}" } ?: "עד תאריך", to != null) { picking = "to" }
    if (from != null || to != null) {
        TextButton(onClick = { onFrom(null); onTo(null) }) { Text("ניקוי") }
    }
    val which = picking
    if (which != null) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = if (which == "from") from else to)
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { millis ->
                        val day = pickerDayMillis(millis)
                        if (which == "from") onFrom(day) else onTo(day)
                    }
                    picking = null
                }) { Text("אישור") }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("ביטול") } },
        ) { DatePicker(picker) }
    }
}

/**
 * One «תאריכים» control for a custom range (R2-1): tapping it opens the
 * from-date picker and then the to-date picker; «ניקוי» clears the range.
 * The separate «מתאריך» / «עד תאריך» chips stay only in [DateRangeControls]
 * for the screens that still use them.
 */
@Composable
fun CustomDateRangeButton(
    from: Long?,
    to: Long?,
    onFrom: (Long?) -> Unit,
    onTo: (Long?) -> Unit,
) {
    var picking by remember { mutableStateOf<String?>(null) }
    val label = when {
        from != null && to != null -> "תאריכים ${formatFilterDay(from)}–${formatFilterDay(to)}"
        from != null -> "תאריכים מ־${formatFilterDay(from)}"
        to != null -> "תאריכים עד ${formatFilterDay(to)}"
        else -> "תאריכים"
    }
    FilterChipToggle(label, from != null || to != null) { picking = "from" }
    if (from != null || to != null) {
        TextButton(onClick = { onFrom(null); onTo(null) }) { Text("ניקוי") }
    }
    val which = picking
    if (which != null) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = if (which == "from") from else to)
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { millis ->
                        val day = pickerDayMillis(millis)
                        if (which == "from") onFrom(day) else onTo(day)
                    }
                    picking = if (which == "from") "to" else null
                }) { Text("אישור") }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("ביטול") } },
        ) { DatePicker(picker) }
    }
}

private fun formatFilterDay(millis: Long): String {
    val day = Instant.ofEpochMilli(millis).atZone(JERUSALEM).toLocalDate()
    return "${day.dayOfMonth}.${day.monthValue}.${day.year}"
}
