package com.galmerom.karmielnow.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.CATEGORY_LABELS
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.Review

@Composable
fun ReviewEditor(
    place: Place,
    presetDish: String,
    authorUid: String,
    authorName: String,
    onDismiss: () -> Unit,
    onSave: (Review, List<ByteArray>) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var target by remember { mutableStateOf(if (presetDish.isBlank()) "place" else "dish") }
    var dish by remember { mutableStateOf(presetDish) }
    var stars by remember { mutableIntStateOf(0) }
    var cats by remember { mutableStateOf(mapOf<String, Int>()) }
    var text by remember { mutableStateOf("") }
    var photos by remember { mutableStateOf(listOf<Uri>()) }
    val shoot = rememberCameraShot("rev") { uri -> photos = photos + uri }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) photos = photos + uris
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ביקורת") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row {
                    TextButton(onClick = { target = "place" }) { Text(if (target == "place") "✓ על המסעדה" else "על המסעדה") }
                    TextButton(onClick = { target = "dish" }) { Text(if (target == "dish") "✓ על מנה" else "על מנה") }
                }
                if (target == "dish") {
                    OutlinedTextField(dish, { dish = it }, label = { Text("שם המנה") }, modifier = Modifier.fillMaxWidth())
                    place.menuItems.take(12).forEach { item ->
                        TextButton(onClick = { dish = item.name }) { Text(item.name) }
                    }
                }
                StarBlock("כללי", stars) { stars = it }
                CATEGORY_LABELS.forEach { (key, label) ->
                    StarBlock(label, cats[key] ?: 0) { picked ->
                        cats = if (cats[key] == picked) cats - key else cats + (key to picked)
                    }
                }
                TextButton(onClick = shoot) { Text("צילום") }
                TextButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text("מהגלריה")
                }
                photos.forEach { uri ->
                    TextButton(onClick = { photos = photos - uri }) { Text("✕ ${uri.lastPathSegment}") }
                }
                OutlinedTextField(
                    text,
                    { text = it },
                    label = { Text("מילים") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (stars !in 1..5) return@Button
                if (target == "dish" && dish.isBlank()) return@Button
                val bytes = photos.mapNotNull { uri -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                onSave(
                    Review(
                        id = "",
                        target = target,
                        placeId = place.id,
                        placeName = place.name,
                        dishName = if (target == "dish") dish else "",
                        stars = stars,
                        catStars = cats,
                        text = text.ifBlank { null },
                        authorUid = authorUid,
                        authorName = authorName,
                    ),
                    bytes,
                )
            }) { Text("שמירה") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
    )
}

@Composable
private fun StarBlock(label: String, value: Int, onPick: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth()) {
        (1..5).forEach { star ->
            val selected = value >= star
            Box(
                Modifier
                    .weight(1f)
                    .clickable { onPick(star) }
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (selected) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = star.toString(),
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
    }
}
