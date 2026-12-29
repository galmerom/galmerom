package com.galmerom.botbekalut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.galmerom.botbekalut.domain.WeatherCard
import com.galmerom.botbekalut.domain.WeatherDayForecast
import com.galmerom.botbekalut.domain.WeatherHour
import com.galmerom.botbekalut.domain.forecastDayLabel
import com.galmerom.botbekalut.domain.formatHour
import com.galmerom.botbekalut.domain.weatherGlyph
import java.util.Locale
import kotlin.math.roundToInt

private const val MAX_FORECAST_DAYS = 5

@Composable
fun WeatherCardView(card: WeatherCard, modifier: Modifier = Modifier) {
    val now = weatherGlyph(card.now.code)
    var expandedDay by remember { mutableIntStateOf(-1) }
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                HourlyRow(card.hours.sortedBy { it.h })
            }
            val days = card.days.take(MAX_FORECAST_DAYS)
            if (days.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEachIndexed { index, day ->
                        val expandable = day.hours.isNotEmpty()
                        val expanded = expandable && expandedDay == index
                        DayRow(
                            day = day,
                            expanded = expanded,
                            onClick = if (expandable) {
                                { expandedDay = if (expandedDay == index) -1 else index }
                            } else {
                                null
                            },
                        )
                        if (expanded) {
                            HourlyRow(day.hours.sortedBy { it.h }, detailed = true)
                        }
                    }
                }
                Text(
                    "לחצו על יום כדי לראות את השעות שלו",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HourlyRow(hours: List<WeatherHour>, detailed: Boolean = false) {
    val scroll = rememberScrollState()
    val fade = 28.dp
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fadePx = fade.toPx()
                val moreAtEnd = scroll.maxValue > 0 && scroll.value < scroll.maxValue
                val moreAtStart = scroll.value > 0
                if (moreAtEnd) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, Color.Black),
                            startX = 0f,
                            endX = fadePx,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (moreAtStart) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Black, Color.Transparent),
                            startX = size.width - fadePx,
                            endX = size.width,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
            .horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        hours.forEach { hour -> HourChip(hour, detailed) }
        Box(Modifier.width(4.dp))
    }
}

@Composable
private fun HourChip(hour: WeatherHour, detailed: Boolean) {
    val glyph = weatherGlyph(hour.code)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(formatHour(hour.h), style = MaterialTheme.typography.labelLarge)
            Text(glyph.emoji, style = MaterialTheme.typography.titleLarge)
            Text(tempText(hour.temp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            if (detailed) {
                Text(
                    hour.rainPct?.let { "$it%" } ?: "—",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                hour.mm?.let { mm ->
                    Text(rainMmText(mm), style = MaterialTheme.typography.labelLarge)
                }
            } else {
                val rain = hour.rainPct
                if (rain != null && rain > 0) {
                    Text("$rain%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun DayRow(day: WeatherDayForecast, expanded: Boolean, onClick: (() -> Unit)?) {
    val label = forecastDayLabel(day.date) ?: return
    val glyph = weatherGlyph(day.code)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (expanded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(glyph.emoji, style = MaterialTheme.typography.titleMedium)
        Text(
            "${tempText(day.max)} / ${tempText(day.min)}",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            day.rainPct?.let { "$it%" } ?: "—",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        // Blue expand arrow on every day row, pointing up while open (1.1.0).
        Text(
            if (expanded) "⌃" else "⌄",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

private fun tempText(value: Double?): String = value?.let { "${it.roundToInt()}°" } ?: "—"

private fun rainMmText(mm: Double): String = String.format(Locale.US, "%.1f מ״מ", mm)

private fun numberText(value: Double?): String = value?.let { it.roundToInt().toString() } ?: "—"
