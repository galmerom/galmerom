package com.galmerom.karmielnow.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.galmerom.karmielnow.domain.CATEGORY_LABELS
import com.galmerom.karmielnow.domain.visibleCatStars
import com.galmerom.karmielnow.domain.FamilyRating
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.Review
import com.galmerom.karmielnow.domain.categoryAverages
import com.galmerom.karmielnow.domain.familyAverage
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewsSheet(
    place: Place,
    reviews: List<Review>,
    legacy: List<FamilyRating>,
    uid: String,
    image: suspend (String, Int) -> ByteArray?,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onDelete: (Review) -> Unit,
) {
    var filter by remember { mutableStateOf("all") }
    var confirm by remember { mutableStateOf<Review?>(null) }
    var zoom by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val average = familyAverage(place.id, reviews, legacy)
    val cats = categoryAverages(place.id, reviews)
    val shown = reviews.filter {
        when (filter) {
            "place" -> it.target != "dish"
            "dish" -> it.target == "dish"
            else -> true
        }
    }.sortedByDescending { it.createdAt ?: 0L }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(place.name, style = MaterialTheme.typography.headlineSmall)
            Text(
                average?.let { "★ ${String.format(java.util.Locale.US, "%.1f", it)}" } ?: "אין עדיין ביקורת שלנו",
                style = MaterialTheme.typography.titleMedium,
            )
            cats.forEach { (key, value) ->
                Text("${CATEGORY_LABELS[key] ?: key} ${String.format(java.util.Locale.US, "%.1f", value)}")
            }
            androidx.compose.foundation.layout.Row {
                listOf("all" to "הכל", "place" to "על המסעדה", "dish" to "על מנות").forEach { (id, label) ->
                    TextButton(onClick = { filter = id }) { Text(if (filter == id) "✓ $label" else label) }
                }
            }
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("הוספת ביקורת") }
            legacy.forEach { rating ->
                Text("${rating.displayName.ifBlank { "בן משפחה" }} · ${rating.stars}★", style = MaterialTheme.typography.titleMedium)
                rating.text?.let { Text(it) }
            }
            shown.forEach { review ->
                val whenText = review.createdAt?.let {
                    val z = Instant.ofEpochMilli(it).atZone(ZoneId.of("Asia/Jerusalem"))
                    "${z.dayOfMonth}.${z.monthValue}.${z.year}"
                }.orEmpty()
                Text("${review.authorName} · $whenText · ${review.stars}★", style = MaterialTheme.typography.titleMedium)
                if (review.dishName.isNotBlank()) Text(review.dishName, color = MaterialTheme.colorScheme.primary)
                visibleCatStars(review.catStars).forEach { (key, stars) ->
                    Text("${CATEGORY_LABELS[key] ?: key} $stars★")
                }
                review.text?.let { Text(it) }
                repeat(review.photoCount) { index ->
                    ReviewThumb(review.id, index, image) { zoom = it }
                }
                if (review.authorUid == uid) {
                    TextButton(onClick = { confirm = review }) { Text("מחיקה") }
                }
            }
        }
    }
    confirm?.let { review ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = Color.White,
            title = { Text("למחוק את הביקורת?") },
            confirmButton = { TextButton(onClick = { onDelete(review); confirm = null }) { Text("מחיקה") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("ביטול") } },
        )
    }
    zoom?.let { ZoomImageScreen(bytes = it) { zoom = null } }
}

@Composable
private fun ReviewThumb(
    reviewId: String,
    index: Int,
    image: suspend (String, Int) -> ByteArray?,
    onOpen: (androidx.compose.ui.graphics.ImageBitmap) -> Unit,
) {
    var bitmap by remember(reviewId, index) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(reviewId, index) {
        val bytes = image(reviewId, index) ?: return@LaunchedEffect
        bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
    bitmap?.let {
        Image(
            it,
            contentDescription = "תמונת ביקורת",
            modifier = Modifier.fillMaxWidth().height(140.dp).clickable { onOpen(it) },
        )
    }
}
