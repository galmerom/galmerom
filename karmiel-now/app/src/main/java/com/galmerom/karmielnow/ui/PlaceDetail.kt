package com.galmerom.karmielnow.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.FamilyRating
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.hoursLines
import com.galmerom.karmielnow.domain.isOpenNow
import com.galmerom.karmielnow.domain.kindLabel
import com.galmerom.karmielnow.domain.priceLabel

@Composable
fun PlaceDetail(
    place: Place,
    ratings: List<FamilyRating>,
    mine: FamilyRating?,
    now: Long,
    onBack: () -> Unit,
    onRate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
        Text(
            if (isOpenNow(place, now)) "פתוח עכשיו" else "סגור עכשיו",
            style = MaterialTheme.typography.titleMedium,
        )
        if (place.openShabbat) Text("פתוח בשבת", style = MaterialTheme.typography.bodyLarge)
        priceLabel(place.priceLevel)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (place.delivery == true) Text("יש משלוחים", style = MaterialTheme.typography.bodyLarge)
        place.googleRating?.let { rating ->
            val count = place.googleCount?.let { " ($it)" }.orEmpty()
            Text("Google $rating$count", style = MaterialTheme.typography.bodyMedium)
        }
        if (place.address.isNotBlank()) Text(place.address, style = MaterialTheme.typography.bodyLarge)
        Text("שעות", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Text(
            "שעות חג עלולות להיות לא מדויקות.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        hoursLines(place).forEach { line ->
            Text(line, style = MaterialTheme.typography.bodyLarge)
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
        if (!place.menuUrl.isNullOrBlank()) {
            TextButton(onClick = { openHttp(context, place.menuUrl) }, modifier = Modifier.fillMaxWidth()) {
                Text("תפריט")
            }
        }
        Button(onClick = onRate, modifier = Modifier.fillMaxWidth()) {
            Text(if (mine == null) "הדירוג שלי" else "עריכת הדירוג שלי · ${mine.stars}★")
        }
        Text("דירוגי המשפחה", style = MaterialTheme.typography.titleMedium)
        if (ratings.isEmpty()) {
            Text("עדיין אין דירוג.", style = MaterialTheme.typography.bodyLarge)
        }
        ratings.forEach { rating ->
            val who = rating.displayName.ifBlank { rating.email.ifBlank { "בן משפחה" } }
            Text("$who · ${rating.stars}★", style = MaterialTheme.typography.titleMedium)
            rating.text?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            val extra = listOfNotNull(
                rating.price?.let { "מחיר $it" },
                rating.withWhom?.let { "עם $it" },
                if (rating.reorder == true) "שווה לחזור" else null,
            )
            if (extra.isNotEmpty()) {
                Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
