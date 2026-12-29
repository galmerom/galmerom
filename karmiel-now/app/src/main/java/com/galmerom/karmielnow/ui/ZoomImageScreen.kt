package com.galmerom.karmielnow.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage

@Composable
fun WidePicture(url: String?, fallback: Int, contentDescription: String, onClick: (() -> Unit)? = null) {
    if (!url.isNullOrBlank()) {
        AsyncImage(
            url,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentScale = ContentScale.Crop,
        )
    } else {
        Image(
            painterResource(fallback),
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            contentScale = ContentScale.Crop,
        )
    }
}

/** Poster at its own aspect ratio. Height is capped at twice the old 16:9 card image. */
@Composable
fun FitPoster(url: String?, fallback: Int, contentDescription: String, onClick: (() -> Unit)?) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxHeight = maxWidth * (9f / 8f)
        if (!url.isNullOrBlank()) {
            AsyncImage(
                url,
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
                contentScale = ContentScale.Fit,
            )
        } else {
            Image(
                painterResource(fallback),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

/** Full thumbnail on the side of a compact card (R2-2/R3-4/R4-2); tap opens it full screen. */
@Composable
fun SideThumbnail(
    url: String?,
    fallback: Int,
    contentDescription: String,
    onClick: (() -> Unit)?,
    width: androidx.compose.ui.unit.Dp = 96.dp,
    height: androidx.compose.ui.unit.Dp = 128.dp,
) {
    val modifier = Modifier
        .width(width)
        .height(height)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    if (!url.isNullOrBlank()) {
        AsyncImage(url, contentDescription = contentDescription, modifier = modifier, contentScale = ContentScale.Fit)
    } else if (fallback != 0) {
        Image(painterResource(fallback), contentDescription = contentDescription, modifier = modifier, contentScale = ContentScale.Fit)
    }
}

@Composable
fun ZoomImageScreen(url: String? = null, bytes: ImageBitmap? = null, onClose: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val layer = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset += pan
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { scale = if (scale > 1.2f) 1f else 2.5f })
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
            if (bytes != null) {
                Image(bytes, contentDescription = "תמונה", modifier = layer, contentScale = ContentScale.Fit)
            } else if (!url.isNullOrBlank()) {
                AsyncImage(url, contentDescription = "תמונה", modifier = layer, contentScale = ContentScale.Fit)
            }
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                Text("✕", color = Color.White)
            }
        }
    }
}

/**
 * Full-width photo at the top of a white rounded card (R109-3).
 * Blank url renders nothing; a load failure hides the image area (R109-17).
 */
@Composable
fun FullWidthPhoto(url: String?, contentDescription: String, onClick: (() -> Unit)? = null) {
    if (url.isNullOrBlank()) return
    var failed by remember(url) { mutableStateOf(false) }
    if (failed) return
    AsyncImage(
        url,
        contentDescription = contentDescription,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentScale = ContentScale.Crop,
        onError = { failed = true },
    )
}
