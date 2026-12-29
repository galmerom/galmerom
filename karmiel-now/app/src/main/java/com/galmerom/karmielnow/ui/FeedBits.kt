package com.galmerom.karmielnow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.galmerom.karmielnow.domain.BlockDirection
import com.galmerom.karmielnow.domain.blockDirection
import com.galmerom.karmielnow.ui.theme.Highlight

@Composable
fun DirectedText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    maxLines: Int = Int.MAX_VALUE,
) {
    val direction = if (blockDirection(text) == BlockDirection.Rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Text(text, style = style, color = color, modifier = modifier, maxLines = maxLines)
    }
}

@Composable
fun FeedCard(
    highlighted: Boolean,
    onClick: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlighted) Highlight else MaterialTheme.colorScheme.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
    ) {
        content()
    }
}

@Composable
fun MetaLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
fun NewSectionHeader() {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text("חדש", style = MaterialTheme.typography.titleLarge)
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

@Composable
fun NewSectionEnd() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
}

private val ChipPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)

/** One horizontal row of small filter chips. Scrolls when the row is wider than the screen. */
@Composable
fun FilterBar(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun FilterMenu(label: String, selected: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    if (options.size <= 1) return
    var open by remember(label) { mutableStateOf(false) }
    val shown = options.firstOrNull { it.first == selected }?.second ?: options.first().second
    Box {
        TextButton(onClick = { open = true }, contentPadding = ChipPadding) {
            Text("$label: $shown", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (id, text) ->
                DropdownMenuItem(
                    text = { Text(text, maxLines = 1, softWrap = false) },
                    onClick = {
                        onPick(id)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
fun FilterChipToggle(label: String, on: Boolean, onClick: () -> Unit) {
    // A real chip (R1-2): pill outline in the theme color when inactive,
    // solid primary fill with a contrasting label and ✓ when active.
    val shape = RoundedCornerShape(50)
    Text(
        if (on) "$label ✓" else label,
        maxLines = 1,
        softWrap = false,
        style = MaterialTheme.typography.labelLarge,
        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(horizontal = 3.dp, vertical = 4.dp)
            .clip(shape)
            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

@Composable
fun EmptyNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 24.dp),
    )
}
