package com.galmerom.meetupspeakers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** APP_RULES 11: 100% opaque, high-contrast light surface, always above every screen layer and scrim. */
val OpaqueSurface = Color(0xFFFFFFFF)
val OpaqueOnSurface = Color(0xFF1B1B1F)

@Composable
fun OpaqueAppDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String = "אישור",
    dismissText: String = "ביטול",
    onConfirm: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(24.dp).fillMaxWidth().alpha(1f),
            shape = RoundedCornerShape(24.dp),
            color = OpaqueSurface,
            contentColor = OpaqueOnSurface,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = OpaqueOnSurface)
                content()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onConfirm != null) TextButton(onClick = onConfirm) { Text(confirmText) }
                    TextButton(onClick = onDismiss) { Text(dismissText) }
                }
            }
        }
    }
}
