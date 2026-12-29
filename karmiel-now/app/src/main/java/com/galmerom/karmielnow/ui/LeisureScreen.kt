package com.galmerom.karmielnow.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galmerom.karmielnow.domain.applyHeartsOnly
import com.galmerom.karmielnow.domain.applyHiddenFeed
import com.galmerom.karmielnow.domain.leisureServicesAll

@Composable
fun LeisureFeedScreen(now: Long, model: InfoViewModel = viewModel()) {
    val state by model.state.collectAsState()
    val hearts = rememberFeedHearts("out-leisure")
    val hidden = rememberFeedHidden("out-leisure")
    var query by remember { mutableStateOf("") }
    var heartsOnly by remember { mutableStateOf(false) }
    var hiddenOnly by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf<String?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { model.load() }
    val needle = query.trim()
    val home = state.pharmacies.home
    val source = leisureServicesAll(state.services, home.lat, home.lng).filter {
        needle.isBlank() || it.name.contains(needle, ignoreCase = true) || it.town.contains(needle, ignoreCase = true)
    }
    val shown = applyHiddenFeed(applyHeartsOnly(source, heartsOnly, hearts.ids) { it.id }, hidden.ids, hiddenOnly) { it.id }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        // One «סינון» button and sheet for the existing filter (R109-2);
        // cards show the photo full width with pill actions (R109-3/R109-1).
        FeedSearchBar(
            query, { query = it }, "חיפוש", heartsOnly, { heartsOnly = !heartsOnly },
            Modifier.padding(top = 8.dp),
            trailing = {
                UnifiedFilterButton(activeFilterCount(listOf(hiddenOnly))) { showFilterSheet = true }
            },
        )
        ActiveFilterChips(
            if (hiddenOnly) listOf(ActiveFilter("מוסתרים") { hiddenOnly = false }) else emptyList(),
        )
        if (showFilterSheet) {
            UnifiedFilterSheet(
                resultLabel = "הצג ${shown.size} מקומות",
                onReset = { hiddenOnly = false },
                onDismiss = { showFilterSheet = false },
            ) {
                FilterSection("הצגה", Icons.Outlined.Visibility) {
                    FilterChipGroup {
                        FilterOptionChip("מוסתרים", hiddenOnly) { hiddenOnly = !hiddenOnly }
                    }
                }
            }
        }
        hearts.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        hidden.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (shown.isEmpty()) {
            EmptyNote(
                when {
                    hiddenOnly -> "אין פריטים מוסתרים."
                    heartsOnly -> "אין לבבות בסינון הזה."
                    needle.isNotBlank() -> "לא נמצאו תוצאות"
                    else -> "אין מקומות בילוי להצגה."
                },
            )
        }
        ScrollableFeed(Modifier.weight(1f)) {
            items(shown, key = { it.id }) { service ->
                ServiceFeedCard(
                    service,
                    now,
                    shabbat = false,
                    hearted = service.id in hearts.ids,
                    onHeart = { hearts.toggle(service.id) },
                    hiddenOnly = hiddenOnly,
                    onHide = { hidden.toggle(service.id, !hiddenOnly) },
                    homeLat = home.lat,
                    homeLng = home.lng,
                ) { zoom = it }
            }
        }
    }
    zoom?.let { ZoomImageScreen(url = it) { zoom = null } }
}