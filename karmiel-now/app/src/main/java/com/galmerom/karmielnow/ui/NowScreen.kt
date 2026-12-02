package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import com.galmerom.karmielnow.domain.metaError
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
    onAnchor: (String, Int) -> Unit,
    onMarkRead: (String, Long, String) -> Unit,
    onTrucks: () -> Unit,
) {
    val context = LocalContext.current
    val alerts = remember(state.alerts, now) { alertsForFeed(state.alerts, now) }
    val rail = remember(state.news, now) { railForFeed(state.news, now) }
    val rows = remember(alerts, rail) {
        buildList {
            add(NowRow.Weather)
            alerts.forEach { add(NowRow.Alert(it)) }
            add(NowRow.RailHeader)
            rail.forEach { add(NowRow.Rail(it)) }
        }
    }
    val ids = remember(rows) {
        rows.map { row ->
            when (row) {
                NowRow.Weather -> WEATHER_ID
                is NowRow.Alert -> "alert:${row.item.id}"
                NowRow.RailHeader -> RAIL_HEADER_ID
                is NowRow.Rail -> "rail:${row.item.id}"
            }
        }
    }
    val alertCursor = state.cursors[FEED_ALERTS] ?: 0L
    val railCursor = state.cursors[FEED_RAIL] ?: 0L
    val unreadId = remember(alerts, rail, alertCursor, railCursor, ids) {
        val alertIndex = firstUnreadIndex(alerts.map { it.postedAt }, alertCursor)
        if (alertIndex != null) {
            "alert:${alerts[alertIndex].id}"
        } else {
            val railIndex = firstUnreadIndex(rail.map { it.publishedAt }, railCursor)
            if (railIndex != null) "rail:${rail[railIndex].id}" else null
        }
    }
    Column(Modifier.fillMaxSize()) {
        Button(
            onClick = onTrucks,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) { Text("פודטראקים") }
        UnreadColumn(
            ids = ids,
            unreadId = unreadId,
            anchor = state.settings.anchors["now"],
            onAnchor = onAnchor,
            modifier = Modifier.weight(1f),
            onReachedEnd = {
                alerts.maxByOrNull { it.postedAt }?.let { onMarkRead(FEED_ALERTS, it.postedAt, it.id) }
                rail.maxByOrNull { it.publishedAt }?.let { onMarkRead(FEED_RAIL, it.publishedAt, it.id) }
            },
        ) { index, highlighted ->
            when (val row = rows[index]) {
                NowRow.Weather -> WeatherBlock(state, now, alerts.isEmpty(), onRefreshWeather)
                is NowRow.Alert -> AlertCard(row.item, highlighted) {
                    row.item.url?.let { openHttp(context, it) }
                }
                NowRow.RailHeader -> Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                    Text("רכבת", style = MaterialTheme.typography.titleLarge)
                    if (rail.isEmpty()) EmptyNote("אין עדכוני רכבת.")
                }
                is NowRow.Rail -> RailCard(row.item, highlighted) {
                    if (row.item.url.isNotBlank()) openHttp(context, row.item.url)
                }
            }
        }
    }
}

@Composable
private fun WeatherBlock(state: UiState, now: Long, alertsEmpty: Boolean, onRefreshWeather: () -> Unit) {
    val shown = state.liveWeather ?: state.weather
    val updated = when {
        state.liveWeather != null -> "עודכן עכשיו מהטלפון"
        else -> freshnessLabel(freshnessMillis(state.meta, "weather", listOfNotNull(state.weather?.updatedAt)), now)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("מזג אוויר", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onRefreshWeather, enabled = !state.weatherRefreshing) {
                Text(if (state.weatherRefreshing) "מרענן…" else "רענון")
            }
        }
        MetaLine(updated)
        metaError(state.meta, "weather")?.let { MetaLine("בעיה בעדכון: $it") }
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
        Text(
            "התראות",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (alertsEmpty) {
            EmptyNote("אין התראות פעילות.")
        }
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
