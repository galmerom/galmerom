package com.galmerom.karmielnow.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.ui.theme.BadgeRed

data class RoundIcon(val label: String, val icon: Int, val badge: String? = null, val onClick: () -> Unit)

@Composable
fun SubMenuScreen(items: List<RoundIcon>) {
    val rows = items.chunked(3)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        rows.forEach { row ->
            if (row.size == 3) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { IconCell(it, Modifier.weight(1f)) }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    row.forEach { IconCell(it, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun IconCell(item: RoundIcon, modifier: Modifier) {
    Column(
        modifier.clickable(onClick = item.onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Image(
                painterResource(item.icon),
                contentDescription = item.label,
                modifier = Modifier.size(96.dp).clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
            val badge = item.badge
            if (!badge.isNullOrBlank()) {
                Box(
                    Modifier
                        .offset(x = 4.dp, y = (-4).dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(BadgeRed),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(badge, color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text(
            item.label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
