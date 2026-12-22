package com.galmerom.karmielnow.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.R
import com.galmerom.karmielnow.domain.HomeWeatherIcon
import com.galmerom.karmielnow.domain.UserRole
import com.galmerom.karmielnow.ui.theme.BadgeRed

data class MenuEntry(val screen: String, val label: String)

/**
 * Home grid. First label of each row is the start (right) side in RTL.
 *
 * The base grid is the FAMILY layout: «רפואה» sits in the old «חיפוש רופא»
 * slot and «פרוטוקולים» in the old «תרופות» slot, so the bottom row keeps
 * only «פתוח בשבת». For RELATIVE, «פרוטוקולים» takes the «מבצעים» slot in
 * row 2, «פתוח בשבת» moves up into the row-4 middle slot, and the bottom
 * row disappears. No tile appears twice in either layout.
 */
fun homeIconRows(role: UserRole = UserRole.FAMILY): List<List<MenuEntry>> {
    val rows = homeIconRowsBase()
    if (role != UserRole.RELATIVE) return rows
    return rows.mapIndexed { index, row ->
        row.mapNotNull { entry ->
            when {
                index == 1 && entry.screen == "deals" -> MenuEntry("info-protocols", "פרוטוקולים")
                index == 3 && entry.screen == "info-protocols" -> MenuEntry("shabbat", "פתוח בשבת")
                index == rows.lastIndex && entry.screen == "shabbat" -> null
                else -> entry
            }
        }
    }.filter { it.isNotEmpty() }
}

private fun homeIconRowsBase(): List<List<MenuEntry>> = listOf(
    listOf(
        MenuEntry("weather", "מזג אוויר"),
        MenuEntry("food", "מסעדות"),
        MenuEntry("news", "חדשות"),
    ),
    listOf(
        MenuEntry("events", "אירועים"),
        MenuEntry("deals", "מבצעים"),
        MenuEntry("getaway", "לאן יוצאים"),
    ),
    listOf(
        MenuEntry("cinema", "קולנוע"),
        MenuEntry("trucks", "פודטראקים"),
        MenuEntry("report", "דיווח לעירייה"),
    ),
    listOf(
        MenuEntry("info", "מידע"),
        MenuEntry("info-protocols", "פרוטוקולים"),
        MenuEntry("health", "רפואה"),
    ),
    listOf(
        MenuEntry("shabbat", "פתוח בשבת"),
    ),
)

/** «רפואה» sub-menu: doctor search first (right in RTL), then medicine search. */
fun healthMenu(): List<MenuEntry> = listOf(
    MenuEntry("doctors", "חיפוש רופא"),
    MenuEntry("medicines", "חיפוש תרופות"),
)

@Composable
fun HealthMenu(onPick: (String) -> Unit) {
    SubMenuScreen(
        healthMenu().map { entry ->
            RoundIcon(
                entry.label,
                if (entry.screen == "doctors") R.drawable.kn_home_doctors else R.drawable.kn_home_medicines,
            ) { onPick(entry.screen) }
        },
    )
}

/** «לאן יוצאים». חוגים is only here, as the seventh icon. */
fun getawayMenu(): List<MenuEntry> = listOf(
    MenuEntry("out-nature", "טיולים ושבילים"),
    MenuEntry("out-park", "שמורות וגנים לאומיים"),
    MenuEntry("out-attraction", "אטרקציות"),
    MenuEntry("out-museum", "מוזיאונים ומורשת"),
    MenuEntry("out-farm", "משקים ויקבים"),
    MenuEntry("out-leisure", "בילוי"),
    MenuEntry("out-tour", "סיורים מודרכים"),
    MenuEntry("courses", "חוגים"),
)

data class HomeIcon(
    val label: String,
    val icon: Int,
    val badge: String? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
fun HomeScreen(rows: List<List<HomeIcon>>) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Start,
            ) {
                row.forEach { icon ->
                    HomeCell(icon, Modifier.weight(1f))
                }
                repeat((3 - row.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeCell(icon: HomeIcon, modifier: Modifier) {
    Column(
        modifier
            .padding(2.dp)
            .then(Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(contentAlignment = Alignment.TopEnd) {
            val iconSize = minOf(124.dp, maxWidth - 8.dp)
            Image(
                painterResource(icon.icon),
                contentDescription = icon.label,
                modifier = Modifier
                    .size(iconSize)
                    .clip(CircleShape)
                    .clickable { icon.onClick() },
                contentScale = ContentScale.Crop,
            )
            val badge = icon.badge
            if (!badge.isNullOrBlank()) {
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
            modifier = Modifier.padding(top = 4.dp),
            maxLines = 2,
            softWrap = true,
        )
    }
}

fun weatherHomeIcon(variant: HomeWeatherIcon): Int = when (variant) {
    HomeWeatherIcon.Rain -> R.drawable.kn_home_weather_rain
    HomeWeatherIcon.Hot -> R.drawable.kn_home_weather_hot
    HomeWeatherIcon.Cold -> R.drawable.kn_home_weather_cold
    HomeWeatherIcon.Default -> R.drawable.kn_home_weather
}
