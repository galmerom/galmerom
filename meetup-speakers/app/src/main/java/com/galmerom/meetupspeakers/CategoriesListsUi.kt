package com.galmerom.meetupspeakers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Compact dialogs for custom categories and named lists (1.0.2).
 * Choices are always a scrollable checkbox list, never a wall of buttons.
 */

@Composable
fun AddCategoryDialog(
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    OpaqueAppDialog(
        title = "הוספת קטגוריה",
        onDismiss = onDismiss,
        confirmText = "הוספה",
        dismissText = "ביטול",
        onConfirm = {
            when (validateNewCategoryName(name, existingNames)) {
                CategoryNameCheck.BLANK -> error = "צריך להזין שם קטגוריה."
                CategoryNameCheck.DUPLICATE -> error = "הקטגוריה כבר קיימת."
                CategoryNameCheck.TOO_LONG ->
                    error = "שם הקטגוריה ארוך מדי. עד 40 תווים."
                CategoryNameCheck.VALID -> onAdd(name.trim())
            }
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            placeholder = { Text("שם הקטגוריה", maxLines = 1) },
            singleLine = true,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = StatusColors.irrelevant) }
    }
}

@Composable
fun ListNameDialog(
    title: String,
    initialName: String,
    existingNames: List<String>,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirmName: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<String?>(null) }
    OpaqueAppDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = confirmText,
        dismissText = "ביטול",
        onConfirm = {
            when (validateListName(name, existingNames)) {
                ListNameCheck.BLANK -> error = "צריך להזין שם רשימה."
                ListNameCheck.DUPLICATE -> error = "הרשימה כבר קיימת."
                ListNameCheck.TOO_LONG -> error = "שם הרשימה ארוך מדי. עד 60 תווים."
                ListNameCheck.VALID -> onConfirmName(name.trim())
            }
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            placeholder = { Text("שם הרשימה", maxLines = 1) },
            singleLine = true,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = StatusColors.irrelevant) }
    }
}

/** One checkbox row inside a scrollable dialog list. */
@Composable
fun CheckboxRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Scrollable column for dialog checkbox lists (bounded height). */
@Composable
fun ScrollableCheckboxColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        content()
    }
}

/** Compact «+ …» text action used inside dialogs and filter rows. */
@Composable
fun AddActionButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
