package com.galmerom.karmielnow.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** One active (non-default) filter shown as a removable chip under the control row (R109-2). */
data class ActiveFilter(val label: String, val onClear: () -> Unit)

/** Number of filters that differ from their default (R109-2). */
fun activeFilterCount(flags: List<Boolean>): Int = flags.count { it }

/** The single green rounded «סינון» button; shows «סינון (N)» when filters are active. */
@Composable
fun UnifiedFilterButton(activeCount: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(50),
    ) {
        Icon(Icons.Outlined.FilterList, contentDescription = "סינון", modifier = Modifier.size(19.dp))
        Text(
            if (activeCount > 0) "סינון ($activeCount)" else "סינון",
            modifier = Modifier.padding(start = 5.dp),
            maxLines = 1,
        )
    }
}

/** Small removable chips, one per active filter. Renders nothing when the list is empty. */
@Composable
fun ActiveFilterChips(filters: List<ActiveFilter>, modifier: Modifier = Modifier) {
    if (filters.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        filters.forEach { filter ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(onClick = filter.onClear)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(filter.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "הסרת הסינון ${filter.label}",
                    modifier = Modifier.padding(start = 4.dp).size(15.dp),
                )
            }
        }
    }
}

/**
 * Shared «סינון ומיון» bottom sheet v2 (R109-2): header with «איפוס» and ×,
 * spacious section cards, and a full-width green result button with the live count.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedFilterSheet(
    resultLabel: String,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("סינון ומיון", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onReset) { Text("איפוס") }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "סגירה")
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                content()
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(50),
            ) {
                Text(resultLabel, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** One spacious rounded section card inside the sheet, with a small icon and the group title. */
@Composable
fun FilterSection(
    title: String,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = title, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.size(10.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        content()
    }
}

/** Rounded option chip; selected = solid green, white text and a ✓. */
@Composable
fun FilterOptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        if (selected) "$label ✓" else label,
        maxLines = 1,
        softWrap = false,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surface,
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** A group of option chips that wrap instead of clipping. */
@Composable
fun FilterChipGroup(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

/** One sort radio row; the selected row is tinted light green. One tap picks it. */
@Composable
fun FilterRadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface.copy(alpha = 0f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 6.dp))
    }
}

/**
 * Shared view switcher (R109-4): full card is the default.
 * Compact shown -> ViewAgenda («תצוגה מלאה»); full shown -> ViewList («תצוגה מצומצמת»).
 */
@Composable
fun ViewSwitcher(compact: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            if (compact) Icons.Outlined.ViewAgenda else Icons.AutoMirrored.Outlined.ViewList,
            contentDescription = if (compact) "תצוגה מלאה" else "תצוגה מצומצמת",
        )
    }
}

/**
 * Per-screen compact/full choice, saved in preferences so it survives leaving
 * the screen and restarting the app. Default is the full card (compact = false).
 */
@Composable
fun rememberCompactView(screen: String): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("kn_view_modes", Context.MODE_PRIVATE) }
    var compact by remember(screen) { mutableStateOf(prefs.getBoolean(screen, false)) }
    val toggle: () -> Unit = {
        compact = !compact
        prefs.edit().putBoolean(screen, compact).apply()
    }
    return compact to toggle
}
