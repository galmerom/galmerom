package com.galmerom.botbekalut.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * Long-press menu over media: «שמור בשמורים» when [onSave] is set and
 * «העתק תמונה» when [onCopy] is set (images, 1.0.22). The menu opens on long
 * press when either action exists.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaWithSaveMenu(
    onClick: () -> Unit,
    onSave: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onCopy: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(
        modifier = modifier.then(
            if (onSave != null || onCopy != null) {
                Modifier.combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuOpen = true },
                )
            } else {
                Modifier.combinedClickable(onClick = onClick)
            },
        ),
    ) {
        // Wrap the content instead of fillMaxSize, so inside a Column (image caption
        // below the image) this is measured to the media height, not the column height.
        // Callers that need a fixed box (video 16:9) size it through [modifier], and
        // their content still fills that box.
        Box {
            content()
        }
        if (onSave != null || onCopy != null) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                if (onSave != null) {
                    DropdownMenuItem(
                        text = { Text("שמור בשמורים") },
                        onClick = {
                            menuOpen = false
                            onSave()
                        },
                    )
                }
                if (onCopy != null) {
                    DropdownMenuItem(
                        text = { Text("העתק תמונה") },
                        onClick = {
                            menuOpen = false
                            onCopy()
                        },
                    )
                }
            }
        }
    }
}