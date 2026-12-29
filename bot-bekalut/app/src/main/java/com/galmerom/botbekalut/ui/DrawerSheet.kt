package com.galmerom.botbekalut.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galmerom.botbekalut.BuildConfig
import com.galmerom.botbekalut.domain.AppSettings
import com.galmerom.botbekalut.domain.FontSizeId
import com.galmerom.botbekalut.domain.LineSpacingId
import com.galmerom.botbekalut.domain.ThemeId
import com.galmerom.botbekalut.domain.orderedCatalog
import com.galmerom.botbekalut.domain.parseHexColor
import com.galmerom.botbekalut.ui.theme.BlueBackground
import com.galmerom.botbekalut.ui.theme.LilacBackground
import com.galmerom.botbekalut.ui.theme.OceanBackground
import com.galmerom.botbekalut.ui.theme.SageBackground
import com.galmerom.botbekalut.ui.theme.WarmBackground
import com.galmerom.botbekalut.ui.theme.rgbColor
import com.galmerom.botbekalut.ui.theme.themeSwatch

/**
 * Side drawer, grouped into labeled sections (1.1.0): «תוכן שמור», «דפים»,
 * «בוטים» (order + notifications) and «תצוגה» (colors + font size), with
 * sign-out last in the error color and the version footer pinned below.
 * Every pre-1.1.0 drawer action stays reachable from its section.
 */
@Composable
fun SideMenu(
    settings: AppSettings,
    notificationsGranted: Boolean,
    onTheme: (String) -> Unit,
    onFont: (String) -> Unit,
    onLineSpacing: (String) -> Unit = {},
    onMute: (String, Boolean) -> Unit,
    onMove: (String, Int) -> Unit,
    onPages: () -> Unit,
    onSaved: () -> Unit,
    onReadLater: () -> Unit,
    readLaterCount: Int = 0,
    onPullScheduled: () -> Unit,
    onBotFullHistory: (String, String) -> Unit,
    onSignOut: () -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var pickBotForHistory by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val bots = orderedCatalog(settings)
    // Outer column fills the drawer height: the menu scrolls in the weighted
    // inner column and the version line stays pinned at the bottom, below
    // the sign-out entry, reachable however long the menu is (1.0.22).
    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("בוט בקלות", style = MaterialTheme.typography.headlineSmall)

        DrawerSectionTitle("תוכן שמור")
        DrawerMenuItem("שמורים", onSaved)
        TextButton(onClick = onReadLater, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("קריאה מאוחרת", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (readLaterCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Text(
                            readLaterCount.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        DrawerSectionTitle("דפים")
        DrawerMenuItem("עמודים", onPages)
        DrawerMenuItem("כל ההודעות של בוט") { pickBotForHistory = true }

        DrawerSectionTitle("בוטים")
        Text(
            "סדר והתראות בוטים",
            style = MaterialTheme.typography.titleMedium,
        )
        if (!notificationsGranted) {
            TextButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    context.startActivity(intent)
                },
            ) {
                Text("התראות כבויות במכשיר")
            }
        }
        bots.forEach { bot ->
            val muted = bot.id in settings.mutedBotIds
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                val color = parseHexColor(bot.colorHex)?.let { rgbColor(it) } ?: MaterialTheme.colorScheme.primary
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(color),
                )
                Text(bot.name.ifBlank { bot.id }, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text("התראות", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
                // Checked means notifications are ON; storage stays mutedBotIds.
                Switch(checked = !muted, onCheckedChange = { onMute(bot.id, !it) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("מצב עריכה", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked = editing, onCheckedChange = { editing = it })
        }
        Text(
            "סידור כפתורי הבוטים",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (editing) {
            bots.forEachIndexed { index, bot ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(bot.name.ifBlank { bot.id }, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { onMove(bot.id, -1) }, enabled = index > 0) { Text("למעלה") }
                    TextButton(onClick = { onMove(bot.id, 1) }, enabled = index < bots.lastIndex) { Text("למטה") }
                }
            }
        }
        DrawerMenuItem("שחרר הודעות עתידיות", onPullScheduled)

        DrawerSectionTitle("תצוגה")
        Text("צבעים", style = MaterialTheme.typography.titleMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ThemeId.entries.forEach { theme ->
                ThemeMiniCard(
                    theme = theme,
                    selected = settings.themeId == theme.id,
                    onClick = { onTheme(theme.id) },
                )
            }
        }
        Text("גודל גופן", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        val currentFont = FontSizeId.fromId(settings.fontScale)
        FontSizeId.entries.forEach { size ->
            val selected = settings.fontScale == size.id
            // Each option is rendered in its own size: the app-wide density
            // already applies the current multiplier, so scale relative to it.
            val relative = size.multiplier / currentFont.multiplier
            TextButton(onClick = { onFont(size.id) }) {
                Text(
                    if (selected) "✓  ${size.label}" else size.label,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 20.sp * relative,
                        lineHeight = 28.sp * relative,
                    ),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
        // Live preview: one short sample in the currently selected size
        // (the selected size is the one the app density already applies).
        Text(
            "תצוגה מקדימה",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 4.dp),
        )
        // «ריווח בין השורות» (R5-5, 1.1.1), under «גודל גופן»: three options,
        // «רגיל» is the current spacing and the default, with one short live
        // sample sentence below in the chosen spacing (bodyLarge carries the
        // line-spacing multiplier through the theme typography).
        Text("ריווח בין השורות", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LineSpacingId.entries.forEach { spacing ->
                val selected = LineSpacingId.fromId(settings.lineSpacing) == spacing
                TextButton(onClick = { onLineSpacing(spacing.id) }) {
                    Text(
                        if (selected) "✓  ${spacing.label}" else spacing.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        Text(
            "זוהי דוגמה קצרה לריווח בין השורות בהודעות, כדי לראות איך הטקסט נראה לפני שבוחרים.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 4.dp),
        )

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        TextButton(onClick = { confirmSignOut = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                "יציאה",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    Text(
        text = "גרסה ${BuildConfig.VERSION_NAME}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    )
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("לצאת מהחשבון?") },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("יציאה") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("ביטול") }
            },
        )
    }
    if (pickBotForHistory) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { pickBotForHistory = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.extraLarge)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("בחר בוט", style = MaterialTheme.typography.headlineSmall)
                bots.forEach { bot ->
                    TextButton(
                        onClick = {
                            pickBotForHistory = false
                            onBotFullHistory(bot.id, bot.name.ifBlank { bot.id })
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            bot.name.ifBlank { bot.id },
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                TextButton(onClick = { pickBotForHistory = false }, modifier = Modifier.align(Alignment.End)) {
                    Text("ביטול")
                }
            }
        }
    }
}

@Composable
private fun DrawerSectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp),
    )
}

@Composable
private fun DrawerMenuItem(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth())
    }
}

/** Background tint of a theme, for its mini-card background bar. */
private fun themeBackground(theme: ThemeId): Color = when (theme) {
    ThemeId.Blue -> BlueBackground
    ThemeId.Ocean -> OceanBackground
    ThemeId.Sage -> SageBackground
    ThemeId.Lilac -> LilacBackground
    ThemeId.Warm -> WarmBackground
}

/**
 * One color theme as a mini-card (1.1.0): a background-tint bar and an
 * accent bar, the theme name below, dark outline and «✓» when selected.
 * The card wraps to the next line at huge font sizes instead of clipping.
 */
@Composable
private fun ThemeMiniCard(theme: ThemeId, selected: Boolean, onClick: () -> Unit) {
    val backgroundBar = themeBackground(theme)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 76.dp, max = 110.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.outline
                },
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(backgroundBar)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(themeSwatch(theme)),
        )
        Text(
            if (selected) "✓ ${theme.label}" else theme.label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}
