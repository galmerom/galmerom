package com.galmerom.karmielnow.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeliveryDining
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.FamilyRating
import com.galmerom.karmielnow.domain.Review
import com.galmerom.karmielnow.domain.visibleCatStars
import com.galmerom.karmielnow.domain.OrderLink
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.hoursLines
import com.galmerom.karmielnow.domain.ilsPrice
import com.galmerom.karmielnow.domain.orderProviderLabel
import com.galmerom.karmielnow.domain.googleStarsLine
import com.galmerom.karmielnow.domain.kindLabel
import com.galmerom.karmielnow.domain.mergedHoursLines
import com.galmerom.karmielnow.domain.menuGroups
import com.galmerom.karmielnow.domain.menuIsProcessing
import com.galmerom.karmielnow.domain.menuUpdatedLabel
import com.galmerom.karmielnow.domain.menuSourceLabel

@Composable
fun PlaceDetail(
    place: Place,
    ratings: List<FamilyRating>,
    mine: FamilyRating?,
    now: Long,
    onBack: () -> Unit,
    onRate: () -> Unit,
    email: String,
    pendingPlaces: Set<String>,
    uploadProgress: String?,
    viewModel: MenuPhotoStore,
    reviews: List<Review> = emptyList(),
    onDish: (String) -> Unit = {},
    onReviews: () -> Unit = {},
    saving: Boolean = false,
    dealChains: List<DealChain> = emptyList(),
    onDeals: () -> Unit = {},
    myUid: String = "",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scroll = rememberScrollState()
    Box(modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onBack) { Text("חזרה") }
        Text(place.name, style = MaterialTheme.typography.headlineSmall)
        Text(
            listOf(kindLabel(place.kind), place.cuisine, place.city).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        if (place.delivery == true) Text("יש משלוחים", style = MaterialTheme.typography.bodyLarge)
        googleStarsLine(place.googleRating, place.googleCount)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (place.address.isNotBlank()) Text(place.address, style = MaterialTheme.typography.bodyLarge)
        Text("שעות", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Text(
            "שעות חג עלולות להיות לא מדויקות.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        mergedHoursLines(place).forEach { line ->
            Text(line, style = MaterialTheme.typography.bodyLarge)
        }
        val myReviews = reviews.filter { it.authorUid == myUid && myUid.isNotBlank() }
            .sortedByDescending { it.createdAt ?: 0L }
        if (myReviews.isNotEmpty() || mine != null) {
            Text("הביקורת שלנו", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            myReviews.forEach { review -> ReviewLine(review) }
            mine?.let { rating ->
                Text(
                    "${rating.displayName.ifBlank { "אנחנו" }} · ${rating.stars}★",
                    style = MaterialTheme.typography.titleMedium,
                )
                rating.text?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
        }
        if (place.phone.isNotBlank()) {
            Button(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${place.phone}")))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(place.phone) }
        }
        if (place.mapsUrl.isNotBlank()) {
            TextButton(onClick = { openHttp(context, place.mapsUrl) }, modifier = Modifier.fillMaxWidth()) {
                Text("מפה")
            }
        }
        if (place.website.isNotBlank()) {
            TextButton(onClick = { openHttp(context, place.website) }, modifier = Modifier.fillMaxWidth()) {
                Text("אתר")
            }
        }
        if (dealChains.isNotEmpty()) {
            Button(onClick = onDeals, modifier = Modifier.fillMaxWidth()) { Text("הטבות") }
        }
        Button(onClick = onRate, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
            Text(
                when {
                    saving -> "שומר את הביקורת…"
                    mine == null -> "הדירוג שלי"
                    else -> "עריכת הדירוג שלי · ${mine.stars}★"
                },
            )
        }
        PlaceMenuSection(place, email, pendingPlaces, uploadProgress, viewModel, reviews, onDish, now)
        Button(onClick = onReviews, modifier = Modifier.fillMaxWidth()) { Text("כל הביקורות") }
    }
    FeedScrollbar(scroll)
    }
}

@Composable
private fun ReviewLine(review: Review) {
    val dish = review.dishName.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    val who = review.authorName.ifBlank { "אנחנו" }
    Text("$who · ${review.stars}★$dish", style = MaterialTheme.typography.titleMedium)
    visibleCatStars(review.catStars).forEach { (key, stars) ->
        val label = com.galmerom.karmielnow.domain.CATEGORY_LABELS[key] ?: return@forEach
        Text("$label $stars★", style = MaterialTheme.typography.bodyMedium)
    }
    review.text?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
}

@Composable
fun PlaceMenuSection(
    place: Place,
    email: String,
    pendingPlaces: Set<String>,
    uploadProgress: String?,
    photos: MenuPhotoStore,
    reviews: List<com.galmerom.karmielnow.domain.Review> = emptyList(),
    onDish: (String) -> Unit = {},
    now: Long = System.currentTimeMillis(),
) {
    val context = LocalContext.current
    if (menuIsProcessing(place, pendingPlaces)) {
        Text("התפריט בעיבוד", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
    MenuUploadButton(place, email, uploadProgress, photos)
    if (place.menuSource == "photo") {
        MenuHeading(place, now)
        if (place.menuPhotos.isNotEmpty()) MenuPhotoSection(place.menuPhotos, photos)
        MenuItemBlock(place.menuItems, place.id, reviews, onDish)
    } else {
        if (place.menuItems.isNotEmpty() || place.menuSource != null) {
            MenuHeading(place, now)
            MenuItemBlock(place.menuItems, place.id, reviews, onDish)
        }
        if (place.menuPhotos.isNotEmpty() || place.photoMenuItems.isNotEmpty() || !place.photoMenuText.isNullOrBlank()) {
            Text("תמונות תפריט", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            if (place.menuPhotos.isNotEmpty()) MenuPhotoSection(place.menuPhotos, photos)
            place.photoMenuText?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            MenuItemBlock(place.photoMenuItems)
        }
    }
    if (!place.menuUrl.isNullOrBlank()) {
        TextButton(onClick = { openHttp(context, place.menuUrl) }, modifier = Modifier.fillMaxWidth()) {
            Text("קישור לתפריט")
        }
    }
    place.orderLinks.forEach { link ->
        Button(onClick = { openOrder(context, link) }, modifier = Modifier.fillMaxWidth()) {
            Text(orderProviderLabel(link.provider))
        }
    }
}

@Composable
fun MenuSourceMark(
    source: String?,
    showLabel: Boolean,
    modifier: Modifier = Modifier,
    provider: String? = null,
) {
    val spec = menuSourceSpec(source, provider) ?: return
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            spec.icon,
            contentDescription = spec.label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(if (showLabel) 36.dp else 32.dp),
        )
        if (showLabel) {
            Text(
                spec.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class MenuSourceSpec(val icon: ImageVector, val label: String)

private fun menuSourceSpec(source: String?, provider: String?): MenuSourceSpec? {
    val label = menuSourceLabel(source, provider) ?: return null
    val icon = when (source?.trim()?.lowercase()) {
        "site" -> Icons.Outlined.Language
        "gmaps" -> Icons.Outlined.Map
        "social" -> Icons.Outlined.Groups
        "photo" -> Icons.Outlined.PhotoCamera
        else -> Icons.Outlined.DeliveryDining
    }
    return MenuSourceSpec(icon, label)
}

@Composable
private fun MenuHeading(place: Place, now: Long) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("תפריט", style = MaterialTheme.typography.titleMedium)
            MenuSourceMark(place.menuSource, showLabel = true, provider = place.menuProvider, modifier = Modifier.weight(1f))
        }
        menuUpdatedLabel(place.menuCheckedAt, now)?.let {
            Text(it, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun MenuItemBlock(
    items: List<com.galmerom.karmielnow.domain.MenuItem>,
    placeId: String = "",
    reviews: List<com.galmerom.karmielnow.domain.Review> = emptyList(),
    onDish: (String) -> Unit = {},
) {
    menuGroups(items).forEach { (section, rows) ->
        if (section != null) {
            Text(section, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        rows.forEach { item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                item.price?.let { Text(ilsPrice(it), style = MaterialTheme.typography.bodyLarge) }
            }
            item.desc?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val dish = com.galmerom.karmielnow.domain.dishReviews(placeId, item.name, reviews)
            if (dish.isNotEmpty()) {
                val avg = dish.map { it.stars }.average()
                Text("★ ${String.format(java.util.Locale.US, "%.1f", avg)} (${dish.size})", style = MaterialTheme.typography.labelLarge)
            }
            if (placeId.isNotBlank()) {
                TextButton(onClick = { onDish(item.name) }) { Text("ביקורת על המנה") }
            }
        }
    }
}

private fun openOrder(context: android.content.Context, link: OrderLink) {
    val uri = Uri.parse(link.url)
    val view = Intent(Intent.ACTION_VIEW, uri)
    if (orderProviderLabel(link.provider) == "הזמנה") {
        view.setPackage("com.android.chrome")
        try {
            context.startActivity(view)
            return
        } catch (_: ActivityNotFoundException) {
            view.setPackage(null)
        }
    }
    try {
        context.startActivity(view)
    } catch (_: ActivityNotFoundException) {
        // No handler installed.
    }
}
