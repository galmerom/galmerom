package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.UiState
import com.galmerom.karmielnow.domain.AlertItem
import com.galmerom.karmielnow.domain.FEED_ALERTS
import com.galmerom.karmielnow.domain.FEED_RAIL
import com.galmerom.karmielnow.domain.NewsItem
import com.galmerom.karmielnow.domain.OPEN_METEO_ATTRIBUTION
import com.galmerom.karmielnow.domain.alertKindLabel
import com.galmerom.karmielnow.domain.alertsForFeed
import com.galmerom.karmielnow.domain.firstUnreadIndex
import com.galmerom.karmielnow.domain.formatFeedStamp
import com.galmerom.karmielnow.domain.freshnessLabel
import com.galmerom.karmielnow.domain.freshnessMillis
import com.galmerom.karmielnow.domain.feedStaleBanner
import com.galmerom.karmielnow.domain.railForFeed

private const val WEATHER_ID = "weather"
private const val RAIL_HEADER_ID = "rail-header"

private sealed interface NowRow {
    data object Weather : NowRow
    data class Alert(val item: AlertItem) : NowRow
    data object RailHeader : NowRow
    data class Rail(val item: NewsItem) : NowRow
}

@Composable
fun NowScreen(
    state: UiState,
    now: Long,
    onRefreshWeather: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        WeatherBlock(state, now, onRefreshWeather)
    }
}

@Composable
private fun WeatherBlock(state: UiState, now: Long, onRefreshWeather: () -> Unit) {
    val shown = state.liveWeather ?: state.weather
    val updated = when {
        state.liveWeather != null -> "עודכן עכשיו מהטלפון"
        else -> freshnessLabel(freshnessMillis(state.meta, "weather", listOfNotNull(state.weather?.updatedAt)), now)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // R110-2: no inner heading; the top bar already says the screen name.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefreshWeather, enabled = !state.weatherRefreshing) {
                Text(if (state.weatherRefreshing) "מרענן…" else "רענון")
            }
        }
        MetaLine(updated)
        feedStaleBanner(state.meta, "weather", "חלק ממקורות המזג לא התעדכנו זמנית")?.let { MetaLine(it) }
        if (shown == null) {
            EmptyNote("אין תחזית עדיין. רענון מביא את Open-Meteo ישירות.")
        } else {
            WeatherCardView(shown.card)
            shown.warnings.forEach { warning ->
                Text(warning, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
            }
        }
        AirQualityRow(state.air, now)
        Text(
            OPEN_METEO_ATTRIBUTION,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun AlertCard(item: AlertItem, highlighted: Boolean, onClick: () -> Unit) {
    FeedCard(highlighted, if (item.url.isNullOrBlank()) null else onClick) {
        Text(alertKindLabel(item.kind), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        DirectedText(item.text, MaterialTheme.typography.bodyLarge)
        val place = item.area?.let { " · $it" }.orEmpty()
        MetaLine("${item.source}$place · ${formatFeedStamp(item.postedAt)}")
        item.until?.let { MetaLine("עד ${formatFeedStamp(it)}") }
    }
}

@Composable
fun RailCard(item: NewsItem, highlighted: Boolean, onClick: () -> Unit) {
    FeedCard(highlighted, if (item.url.isBlank()) null else onClick) {
        DirectedText(item.title, MaterialTheme.typography.titleMedium)
        item.summary?.let { DirectedText(it, MaterialTheme.typography.bodyMedium) }
        MetaLine("${item.source} · ${formatFeedStamp(item.publishedAt)}")
        Text(
            "ממקור לא מאומת",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
