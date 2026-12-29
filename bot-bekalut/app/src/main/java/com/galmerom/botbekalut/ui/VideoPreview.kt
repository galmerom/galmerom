package com.galmerom.botbekalut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.galmerom.botbekalut.domain.canSaveVideoUrlToSaved
import com.galmerom.botbekalut.domain.resolveVideoPreviewThumbUrl
import java.util.UUID

/**
 * Preview card of a non-direct video link (YouTube, Vimeo, X, embedded
 * cards). Since 1.1.1 (V1-1) tapping the card opens the video automatically
 * in fullscreen through the shared [FullscreenVideoLauncher] and starts
 * playing — no inline playback and no second tap, for every format.
 * Long-press «שמור בשמורים» on the card is unchanged (only when
 * [canSaveVideoUrlToSaved]). Closing fullscreen returns to this card at the
 * same scroll position (V1-3); «פתח ביוטיוב» remains as a fallback inside
 * the fullscreen player (V1-4).
 *
 * [playbackKey]/[onActivatePlayback] tie the tap into the chat screen's
 * single-playback coordination, so opening this video stops a direct
 * player that was playing.
 */
@Composable
fun VideoPreview(
    url: String,
    modifier: Modifier = Modifier,
    onSave: (() -> Unit)? = null,
    thumbUrl: String = "",
    playbackKey: String? = null,
    activePlaybackKey: String? = null,
    onActivatePlayback: ((String) -> Unit)? = null,
) {
    if (url.isBlank()) return
    val previewThumbUrl = remember(url, thumbUrl) { resolveVideoPreviewThumbUrl(url, thumbUrl) }
    var failed by remember(url, thumbUrl) { mutableStateOf(false) }
    val myKey = remember(playbackKey, url) { playbackKey ?: "video:${UUID.randomUUID()}" }
    val videoLauncher = rememberFullscreenVideoLauncher()
    val saveAction = if (canSaveVideoUrlToSaved(url)) onSave else null
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
    val shellModifier = Modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .aspectRatio(16f / 9f)

    MediaWithSaveMenu(
        onClick = {
            onActivatePlayback?.invoke(myKey)
            // Known video card: every format opens fullscreen (V1-1/V1-2).
            videoLauncher.launch(url, knownVideoCard = true)
        },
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
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "ניגון במסך מלא",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
    }
    // Share (1.1.2): a YouTube/Vimeo/X link is shared as text.
    Row(verticalAlignment = Alignment.CenterVertically) {
        VideoShareButton(url = url)
    }
    }
    videoLauncher.Content()
}
