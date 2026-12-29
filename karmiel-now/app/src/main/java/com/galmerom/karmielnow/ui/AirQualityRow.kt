package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.data.AirReading
import com.galmerom.karmielnow.domain.freshnessLabel

private val Good = Color(0xFF2E7D32)
private val Moderate = Color(0xFFF9A825)
private val Poor = Color(0xFFEF6C00)
private val Bad = Color(0xFFC62828)

fun airColor(level: String): Color = when (level) {
    "good" -> Good
    "moderate" -> Moderate
    "poor" -> Poor
    "bad" -> Bad
    else -> Color(0xFF5C6B7A)
}

/** R5-3: short air-quality card shown at the bottom, below the 5-day forecast. */
@Composable
fun AirQualityRow(air: AirReading?, now: Long, modifier: Modifier = Modifier) {
    val level = air?.colorLevel.orEmpty()
    val tone = airColor(level)
    val warn = level == "poor" || level == "bad"
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (warn) tone.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            if (air == null || (air.aqi == null && air.category.isBlank())) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("איכות אוויר", style = MaterialTheme.typography.titleMedium, color = tone, modifier = Modifier.weight(1f))
                    Text("אין נתון אוויר.", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                val aqi = air.aqi?.toString() ?: "—"
                val category = air.category.ifBlank { level.ifBlank { "" } }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("איכות אוויר", style = MaterialTheme.typography.titleMedium, color = tone, modifier = Modifier.weight(1f))
                    Text(
                        "מדד $aqi${if (category.isBlank()) "" else " · $category"}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (warn) tone else MaterialTheme.colorScheme.onSurface,
                    )
                }
                val details = listOfNotNull(
                    air.dominant.takeIf { it.isNotBlank() }?.let { "מזהם עיקרי $it" },
                    freshnessLabel(air.updatedAt, now).takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (details.isNotBlank()) {
                    Text(
                        details,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (air.healthRec.isNotBlank()) {
                    Text(
                        air.healthRec,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (warn) tone else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
