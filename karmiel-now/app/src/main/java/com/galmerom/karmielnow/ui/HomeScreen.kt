package com.galmerom.karmielnow.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.R
import com.galmerom.karmielnow.domain.HomeWeatherIcon
import com.galmerom.karmielnow.ui.theme.BadgeRed

data class HomeIcon(
    val label: String,
    val icon: Int,
    val badge: String? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
fun HomeScreen(rows: List<List<HomeIcon>>, medEnabled: Boolean, onMedLocked: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
    ) {
        rows.forEach { row ->
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = if (row.size < 3) {
                    androidx.compose.foundation.layout.Arrangement.Center
                } else {
                    androidx.compose.foundation.layout.Arrangement.SpaceEvenly
                },
            ) {
                row.forEach { icon ->
                    HomeCell(icon, medEnabled, onMedLocked, Modifier.weight(1f))
                }
                if (row.size == 2) {
                    // weight already centers the two cells when the row is centered
                }
            }
        }
    }
}

@Composable
private fun HomeCell(icon: HomeIcon, medEnabled: Boolean, onMedLocked: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val locked = !icon.enabled && !medEnabled
    Column(
        modifier
            .padding(4.dp)
            .then(Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Image(
                painterResource(icon.icon),
                contentDescription = icon.label,
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .then(
                        if (locked) {
                            Modifier
                        } else {
                            Modifier
                        },
                    )
                    .clickable {
                        if (locked) {
                            Toast.makeText(context, "הכלי הזה זמין רק לגל", Toast.LENGTH_SHORT).show()
                            onMedLocked()
                        } else {
                            icon.onClick()
                        }
                    },
                contentScale = ContentScale.Crop,
                colorFilter = if (locked) {
                    ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
                } else {
                    null
                },
                alpha = if (locked) 0.5f else 1f,
            )
            val badge = icon.badge
            if (!badge.isNullOrBlank() && !locked) {
                Box(
                    Modifier
                        .offset(x = 4.dp, y = (-4).dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(BadgeRed),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(badge, color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text(
            icon.label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

fun weatherHomeIcon(variant: HomeWeatherIcon): Int = when (variant) {
    HomeWeatherIcon.Rain -> R.drawable.kn_home_weather_rain
    HomeWeatherIcon.Hot -> R.drawable.kn_home_weather_hot
    HomeWeatherIcon.Cold -> R.drawable.kn_home_weather_cold
    HomeWeatherIcon.Default -> R.drawable.kn_home_weather
}
