package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
        Column(Modifier.padding(14.dp)) {
            Text("איכות אוויר", style = MaterialTheme.typography.titleMedium, color = tone)
            if (air == null || (air.aqi == null && air.category.isBlank())) {
                Text("אין נתון אוויר.", style = MaterialTheme.typography.bodyLarge)
            } else {
                val aqi = air.aqi?.toString() ?: "—"
                val category = air.category.ifBlank { level.ifBlank { "" } }
                Text(
                    "מדד $aqi${if (category.isBlank()) "" else " · $category"}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (warn) tone else MaterialTheme.colorScheme.onSurface,
                )
                if (air.dominant.isNotBlank()) {
                    Text("מזהם עיקרי ${air.dominant}", style = MaterialTheme.typography.bodyMedium)
                }
                if (air.healthRec.isNotBlank()) {
                    Text(
                        air.healthRec,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (warn) tone else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    freshnessLabel(air.updatedAt, now),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
