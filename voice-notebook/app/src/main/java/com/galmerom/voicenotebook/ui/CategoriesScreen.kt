package com.galmerom.voicenotebook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.galmerom.voicenotebook.data.CategoryEntity

@Composable
fun CategoriesScreen(
    categories: List<CategoryEntity>,
    onRename: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onAdd: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<CategoryEntity?>(null) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("אפשר להוסיף, לשנות שם ולמחוק. מחיקה מעבירה את הרעיונות לקטגוריה אחרת.")
        categories.forEach { category ->
            var name by remember(category.id, category.name) { mutableStateOf(category.name) }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state ->
                        if (!state.isFocused && name != category.name) onRename(category.id, name)
                    },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onRename(category.id, name) }),
                trailingIcon = {
                    IconButton(onClick = { pendingDelete = category }) {
                        Icon(Icons.Filled.Delete, contentDescription = "מחיקה")
                    }
                },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                label = { Text("קטגוריה חדשה") },
                singleLine = true,
            )
            Button(onClick = {
                onAdd(draft)
                draft = ""
            }) { Text("הוסף") }
        }
    }
    pendingDelete?.let { category ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("למחוק את ${category.name}?") },
            text = { Text("הרעיונות בקטגוריה יעברו לקטגוריה אחרת.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(category.id)
                    pendingDelete = null
                }) { Text("מחיקה") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("ביטול") }
            },
        )
    }
}
