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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.galmerom.karmielnow.domain.CATEGORY_LABELS
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.Review
import com.galmerom.karmielnow.domain.filterMenuDishes
import com.galmerom.karmielnow.domain.reviewValidationMessage

@Composable
fun ReviewEditor(
    place: Place,
    presetDish: String,
    authorUid: String,
    authorName: String,
    saving: Boolean = false,
    externalError: String? = null,
    onDismiss: () -> Unit,
    onSave: (Review, List<ByteArray>) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var target by remember { mutableStateOf(if (presetDish.isBlank()) "place" else "dish") }
    var dish by remember { mutableStateOf(presetDish) }
    var dishQuery by remember { mutableStateOf("") }
    var stars by remember { mutableIntStateOf(0) }
    var cats by remember { mutableStateOf(mapOf<String, Int>()) }
    var text by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    var photos by remember { mutableStateOf(listOf<Uri>()) }
    val shoot = rememberCameraShot("rev") { uri -> photos = photos + uri }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) photos = photos + uris
    }
    val message = formError ?: externalError
    val scroll = rememberScrollState()
    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(min = 360.dp, max = 560.dp)
                .imePadding(),
            color = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("ביקורת", style = MaterialTheme.typography.titleLarge)
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(scroll),
                ) {
                    Row {
                        TextButton(onClick = { target = "place"; formError = null }) { Text(if (target == "place") "✓ על המסעדה" else "על המסעדה") }
                        TextButton(onClick = { target = "dish"; formError = null }) { Text(if (target == "dish") "✓ על מנה" else "על מנה") }
                    }
                    if (target == "dish") {
                        OutlinedTextField(
                            dishQuery,
                            { dishQuery = it },
                            label = { Text("חיפוש מנה") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        filterMenuDishes(place.menuItems, dishQuery).forEach { item ->
                            TextButton(onClick = { dish = item.name; formError = null }) {
                                Text(if (dish == item.name) "✓ ${item.name}" else item.name)
                            }
                        }
                        OutlinedTextField(dish, { dish = it; formError = null }, label = { Text("שם המנה") }, modifier = Modifier.fillMaxWidth())
                    }
                    StarBlock("כללי", stars) { stars = it; formError = null }
                    if (target != "dish") {
                        CATEGORY_LABELS.forEach { (key, label) ->
                            StarBlock(label, cats[key] ?: 0) { picked ->
                                cats = if (cats[key] == picked) cats - key else cats + (key to picked)
                            }
                        }
                    }
                    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (saving) Text("שומר את הביקורת…", color = MaterialTheme.colorScheme.primary)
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
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("ביטול") }
                    Button(
                        enabled = !saving,
                        modifier = Modifier.padding(start = 8.dp),
                        onClick = {
                            val problem = reviewValidationMessage(target, stars, dish.trim())
                            if (problem != null) {
                                formError = problem
                                return@Button
                            }
                            formError = null
                            val bytes = photos.mapNotNull { uri -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                            onSave(
                                Review(
                                    id = "",
                                    target = target,
                                    placeId = place.id,
                                    placeName = place.name,
                                    dishName = if (target == "dish") dish.trim() else "",
                                    stars = stars,
                                    catStars = if (target == "dish") emptyMap() else cats,
                                    text = text.ifBlank { null },
                                    authorUid = authorUid,
                                    authorName = authorName,
                                ),
                                bytes,
                            )
                        },
                    ) { Text(if (saving) "שומר…" else "שמירה") }
                }
            }
        }
    }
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