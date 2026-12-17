package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.FamilyRating

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RatingSheet(
    existing: FamilyRating?,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (stars: Int, text: String, price: String, withWhom: String, reorder: Boolean) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var stars by remember(existing?.stars) { mutableIntStateOf(existing?.stars ?: 0) }
    var text by remember(existing?.text) { mutableStateOf(existing?.text.orEmpty()) }
    var price by remember(existing?.price) { mutableStateOf(existing?.price.orEmpty()) }
    var withWhom by remember(existing?.withWhom) { mutableStateOf(existing?.withWhom.orEmpty()) }
    var reorder by remember(existing?.reorder) { mutableStateOf(existing?.reorder == true) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("הדירוג שלי", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { value ->
                    TextButton(onClick = { stars = value }) {
                        Icon(
                            if (value <= stars) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = value.toString(),
                            tint = if (value <= stars) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
            }
            OutlinedTextField(text, { text = it }, label = { Text("מילים") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(price, { price = it }, label = { Text("מחיר") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(withWhom, { withWhom = it }, label = { Text("עם מי") }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("שווה לחזור", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = reorder, onCheckedChange = { reorder = it })
            }
            Button(
                onClick = { onSave(stars, text.trim(), price.trim(), withWhom.trim(), reorder) },
                enabled = stars in 1..5 && !saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (saving) "שומר…" else "שמירה")
            }
            if (onDelete != null) {
                TextButton(onClick = onDelete, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                    Text("מחיקת הדירוג", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
