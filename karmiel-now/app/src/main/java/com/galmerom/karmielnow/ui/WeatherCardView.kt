package com.galmerom.karmielnow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.WeatherCard
import com.galmerom.karmielnow.domain.WeatherDayForecast
import com.galmerom.karmielnow.domain.WeatherHour
import com.galmerom.karmielnow.domain.forecastDayLabel
import com.galmerom.karmielnow.domain.JERUSALEM
import com.galmerom.karmielnow.domain.rainHourRangeLines
import com.galmerom.karmielnow.domain.upcomingWeatherHours
import com.galmerom.karmielnow.domain.formatHour
import com.galmerom.karmielnow.domain.tempRangeFractions
import com.galmerom.karmielnow.domain.weatherGlyph
import com.galmerom.karmielnow.domain.weatherShareText
import java.time.LocalTime
import java.util.Locale
import kotlin.math.roundToInt

private const val MAX_FORECAST_DAYS = 5

@Composable
fun WeatherCardView(card: WeatherCard, modifier: Modifier = Modifier) {
    val now = weatherGlyph(card.now.code)
    val context = LocalContext.current
    var expandedDay by remember { mutableIntStateOf(-1) }
    // R110-1: separate clean white rounded cards, not one dense green block.
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WeatherSectionCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(tempText(card.now.temp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(now.emoji, style = MaterialTheme.typography.headlineMedium)
                    }
                    // R110-3: wrap between parts, never inside a value.
                    Text(now.label, style = MaterialTheme.typography.bodyLarge)
                    Text("מרגיש כמו ${tempText(card.now.feels)}", style = MaterialTheme.typography.bodyLarge)
                }
                // R110-3: clear rounded pill share button with an icon.
                ActionPill(
                    label = "שיתוף התחזית",
                    onClick = { shareText(context, weatherShareText(card)) },
                    icon = Icons.Outlined.Share,
                )
            }
            // R110-3: equal-width, equal-height stat boxes in one row.
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatCell(
                    label = "לחות",
                    value = card.now.humidity?.let { "$it%" } ?: "—",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                StatCell(
                    label = "רוח",
                    value = "${numberText(card.now.windKmh)} קמ\"ש",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                StatCell(
                    label = "היום" + (card.day.rainPct?.let { " · גשם $it%" } ?: ""),
                    value = "${tempText(card.day.max)} / ${tempText(card.day.min)}",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
            rainHourRangeLines(card).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        // R110-4: hourly forecast starts from the current hour onward.
        val upcomingHours = upcomingWeatherHours(card.hours, LocalTime.now(JERUSALEM).hour)
        if (upcomingHours.isNotEmpty()) {
            WeatherSectionCard {
                Text("השעות הקרובות", style = MaterialTheme.typography.titleMedium)
                HourlyRow(upcomingHours)
                Text(
                    "■ סיכוי לגשם (%) · שורה תחתונה: כמות גשם (מ״מ)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val days = card.days.take(MAX_FORECAST_DAYS)
        if (days.isNotEmpty()) {
            WeatherSectionCard {
                Text("התחזית ל־5 ימים", style = MaterialTheme.typography.titleMedium)
                val overallMin = days.mapNotNull { it.min }.minOrNull()
                val overallMax = days.mapNotNull { it.max }.maxOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEachIndexed { index, day ->
                        val expandable = day.hours.isNotEmpty()
                        val expanded = expandable && expandedDay == index
                        DayRow(
                            day = day,
                            overallMin = overallMin,
                            overallMax = overallMax,
                            expanded = expanded,
                            onClick = if (expandable) {
                                { expandedDay = if (expandedDay == index) -1 else index }
                            } else {
                                null
                            },
                        )
                        if (expanded) {
                            HourlyRow(day.hours.sortedBy { it.h })
                        }
                    }
                }
            }
        }
    }
}

/** R110-1: one clean white rounded weather card. */
@Composable
private fun WeatherSectionCard(content: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HourlyRow(hours: List<WeatherHour>) {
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
        hours.forEach { hour -> HourChip(hour) }
        Box(Modifier.width(12.dp))
    }
}

/** R5-2: every hourly chip shows temperature, a rain-chance bar with the percent, and mm. */
@Composable
private fun HourChip(hour: WeatherHour) {
    val glyph = weatherGlyph(hour.code)
    val rainPct = hour.rainPct?.coerceIn(0, 100)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            Modifier.widthIn(min = 70.dp).padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(formatHour(hour.h), style = MaterialTheme.typography.labelLarge)
            Text(glyph.emoji, style = MaterialTheme.typography.titleLarge)
            Text(tempText(hour.temp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            // Rain-chance bar: filled height is proportional to the percent.
            Box(
                Modifier
                    .width(28.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val fraction = (rainPct ?: 0) / 100f
                if (fraction > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((36f * fraction).coerceAtLeast(3f).dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            Text(
                rainPct?.let { "$it%" } ?: "—",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            // R110-4: rain amount fully visible, never cut at the edge.
            Text(
                hour.mm?.let { rainMmText(it) } ?: "— מ״מ",
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** R5-3: temperature-range bar positioned against the 5-day min/max, rain chance and chevron. */
@Composable
private fun DayRow(
    day: WeatherDayForecast,
    overallMin: Double?,
    overallMax: Double?,
    expanded: Boolean,
    onClick: (() -> Unit)?,
) {
    val label = forecastDayLabel(day.date) ?: return
    val glyph = weatherGlyph(day.code)
    val (startFraction, endFraction) = tempRangeFractions(day.min, day.max, overallMin, overallMax)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (expanded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1.1f))
        Text(glyph.emoji, style = MaterialTheme.typography.titleMedium)
        Text(
            day.rainPct?.let { "$it%" } ?: "—",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(tempText(day.min), style = MaterialTheme.typography.bodyLarge)
        // Range track; in RTL the start side is the cold (min) side, as in the mockup.
        Box(
            Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                if (startFraction > 0f) Spacer(Modifier.weight(startFraction))
                Box(
                    Modifier
                        .weight((endFraction - startFraction).coerceAtLeast(0.02f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.tertiary,
                                    MaterialTheme.colorScheme.primary,
                                ),
                            ),
                        ),
                )
                if (endFraction < 1f) Spacer(Modifier.weight(1f - endFraction))
            }
        }
        Text(tempText(day.max), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        if (onClick != null) {
            Text(
                if (expanded) "▴" else "▾",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Box(Modifier.width(14.dp))
        }
    }
}

private fun tempText(value: Double?): String = value?.let { "${it.roundToInt()}°" } ?: "—"

private fun rainMmText(mm: Double): String = String.format(Locale.US, "%.1f מ״מ", mm)

private fun numberText(value: Double?): String = value?.let { it.roundToInt().toString() } ?: "—"
