package com.galmerom.botbekalut.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.galmerom.botbekalut.domain.canSaveVideoUrlToSaved
import com.galmerom.botbekalut.domain.resolveVideoPreviewThumbUrl

@Composable
fun VideoPreview(
    url: String,
    modifier: Modifier = Modifier,
    onSave: (() -> Unit)? = null,
    thumbUrl: String = "",
) {
    if (url.isBlank()) return
    val context = LocalContext.current
    val previewThumbUrl = remember(url, thumbUrl) { resolveVideoPreviewThumbUrl(url, thumbUrl) }
    var failed by remember(url, thumbUrl) { mutableStateOf(false) }
    val openLink = {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No handler for this link.
        }
    }
    val saveAction = if (canSaveVideoUrlToSaved(url)) onSave else null
    val shellModifier = modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .aspectRatio(16f / 9f)
    MediaWithSaveMenu(
        onClick = openLink,
        onSave = saveAction,
        modifier = shellModifier,
    ) {
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        if (previewThumbUrl != null && !failed) {
            AsyncImage(
                model = previewThumbUrl,
                contentDescription = "סרטון",
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                onError = { failed = true },
            )
        }
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "ניגון", tint = Color.White, modifier = Modifier.size(36.dp))
        }
    }
    }
}
