package com.galmerom.botbekalut.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.galmerom.botbekalut.domain.WeatherCard
import com.galmerom.botbekalut.domain.WeatherHour
import com.galmerom.botbekalut.domain.formatHour
import com.galmerom.botbekalut.domain.weatherGlyph
import kotlin.math.roundToInt

@Composable
fun WeatherCardView(card: WeatherCard, modifier: Modifier = Modifier) {
    val now = weatherGlyph(card.now.code)
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (card.place.isNotBlank()) {
                Text(card.place, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tempText(card.now.temp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(now.emoji, style = MaterialTheme.typography.headlineMedium)
                Text(now.label, style = MaterialTheme.typography.titleMedium)
            }
            Text("מרגיש כמו ${tempText(card.now.feels)}", style = MaterialTheme.typography.bodyLarge)
            Text(
                "לחות ${card.now.humidity?.let { "$it%" } ?: "—"} · רוח ${numberText(card.now.windKmh)} קמ\"ש",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "היום ${tempText(card.day.max)} / ${tempText(card.day.min)} · גשם ${card.day.rainPct?.let { "$it%" } ?: "—"}",
                style = MaterialTheme.typography.bodyLarge,
            )
            if (card.hours.isNotEmpty()) {
                LazyRow(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(card.hours) { hour -> HourChip(hour) }
                }
            }
        }
    }
}

@Composable
private fun HourChip(hour: WeatherHour) {
    val glyph = weatherGlyph(hour.code)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(formatHour(hour.h), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(glyph.emoji, style = MaterialTheme.typography.titleLarge)
        Text(tempText(hour.temp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Text(
            hour.rainPct?.let { "$it%" } ?: "—",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

private fun tempText(value: Double?): String = value?.let { "${it.roundToInt()}°" } ?: "—"

private fun numberText(value: Double?): String = value?.let { it.roundToInt().toString() } ?: "—"
