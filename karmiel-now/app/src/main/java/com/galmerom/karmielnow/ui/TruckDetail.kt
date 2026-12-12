package com.galmerom.karmielnow.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.Truck
import com.galmerom.karmielnow.domain.asPlace
import com.galmerom.karmielnow.domain.distanceLabel
import com.galmerom.karmielnow.domain.hoursLines
import com.galmerom.karmielnow.domain.truckKindLabel
import com.galmerom.karmielnow.domain.truckStatusLabel
import com.galmerom.karmielnow.domain.truckPlaceLine
import com.galmerom.karmielnow.domain.truckStatusLine
import com.galmerom.karmielnow.domain.truckWideFallback
import com.galmerom.karmielnow.domain.truckWazeUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

@Composable
fun TruckCard(
    truck: Truck,
    now: Long,
    isNew: Boolean,
    processing: Boolean,
    email: String,
    uploadProgress: String?,
    photos: MenuPhotoStore,
    hearted: Boolean = false,
    onHeart: () -> Unit = {},
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    FeedCard(highlighted = false, onClick = onClick) {
        HeartToggle(hearted, onHeart)
        WidePicture(truck.photoUrl, truckWideFallback(truck.kind), truck.name)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(truck.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (isNew) {
                Text("חדש", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(truckStatusLine(truck, now), style = MaterialTheme.typography.bodyMedium)
        val where = truckPlaceLine(truck)
        if (where.isNotBlank()) Text(where, style = MaterialTheme.typography.bodyMedium)
        if (processing) {
            Text("התפריט בעיבוד", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val waze = truckWazeUrl(truck)
            if (waze.isNotBlank()) {
                TextButton(onClick = { openHttp(context, waze) }) { Text("Waze") }
            }
            if (truck.phone.isNotBlank()) {
                Button(onClick = {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${truck.phone}")))
                }) { Text(if (truck.hours == null) "התקשר" else "חיוג") }
            } else if (truck.mapsUrl.isNotBlank()) {
                TextButton(onClick = { openHttp(context, truck.mapsUrl) }) { Text("מפה") }
            }
        }
    }
}

@Composable
fun TruckDetail(
    truck: Truck,
    now: Long,
    isNew: Boolean,
    email: String,
    pendingPlaces: Set<String>,
    uploadProgress: String?,
    photos: MenuPhotoStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val place = truck.asPlace()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onBack) { Text("חזרה") }
        WidePicture(truck.photoUrl, truckWideFallback(truck.kind), truck.name)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(truck.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            if (isNew) {
                Text("חדש", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(truckSummary(truck, now), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        Text(truckStatusLabel(truck, now), style = MaterialTheme.typography.titleMedium)
        if (truck.openShabbat) Text("פתוח בשבת", style = MaterialTheme.typography.bodyLarge)
        truck.googleRating?.let { rating ->
            val count = truck.googleCount?.let { " ($it)" }.orEmpty()
            Text("Google $rating$count", style = MaterialTheme.typography.bodyMedium)
        }
        if (truck.address.isNotBlank()) Text(truck.address, style = MaterialTheme.typography.bodyLarge)
        Text("שעות", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        if (truck.hours == null) {
            Text("שעות לא ידועות", style = MaterialTheme.typography.bodyLarge)
        } else {
            Text(
                "שעות חג עלולות להיות לא מדויקות.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            hoursLines(place).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (truck.phone.isNotBlank()) {
            Button(
                onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${truck.phone}"))) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(truck.phone) }
        }
        val waze = truckWazeUrl(truck)
        if (waze.isNotBlank()) {
            Button(onClick = { openHttp(context, waze) }, modifier = Modifier.fillMaxWidth()) { Text("Waze") }
        }
        if (truck.mapsUrl.isNotBlank()) {
            TextButton(onClick = { openHttp(context, truck.mapsUrl) }, modifier = Modifier.fillMaxWidth()) { Text("מפה") }
        }
        if (truck.website.isNotBlank()) {
            TextButton(onClick = { openHttp(context, truck.website) }, modifier = Modifier.fillMaxWidth()) { Text("אתר") }
        }
        if (truck.sources.isNotEmpty()) {
            Text("מקורות", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            truck.sources.forEach { source ->
                TextButton(onClick = { openHttp(context, source.url) }, modifier = Modifier.fillMaxWidth()) {
                    Text(source.name.ifBlank { "קישור" })
                }
            }
        }
        if (truck.events.isNotEmpty()) {
            Text("אירועים", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            truck.events.forEach { event ->
                val label = listOfNotNull(event.title, event.whenLabel).joinToString(" · ").ifBlank { "קישור" }
                TextButton(onClick = { openHttp(context, event.url) }, modifier = Modifier.fillMaxWidth()) { Text(label) }
            }
        }
        PlaceMenuSection(
            place,
            email,
            pendingPlaces,
            uploadProgress,
            photos,
        )
    }
}

@Composable
private fun TruckPhoto(url: String?, modifier: Modifier) {
    if (url.isNullOrBlank()) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text("אין תמונה", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) { bitmap = loadRemoteBitmap(url) }
    val image = bitmap
    if (image == null) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    } else {
        Image(image, contentDescription = "תמונה", modifier = modifier, contentScale = ContentScale.Crop)
    }
}

private fun truckSummary(truck: Truck, now: Long): String = listOfNotNull(
    truck.foodType.ifBlank { null },
    truckKindLabel(truck.kind).ifBlank { null },
    truck.city.ifBlank { null },
    truck.distanceKm?.let { distanceLabel(it) },
    truckStatusLabel(truck, now),
).joinToString(" · ")

private suspend fun loadRemoteBitmap(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = URL(url).openConnection()
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.getInputStream().use { stream ->
            BitmapFactory.decodeStream(stream)?.asImageBitmap()
        }
    }.getOrNull()
}
