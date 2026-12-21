package com.galmerom.botbekalut.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.galmerom.botbekalut.domain.MAX_ZOOM_SCALE
import com.galmerom.botbekalut.domain.MIN_ZOOM_SCALE
import com.galmerom.botbekalut.domain.ZoomOffset
import com.galmerom.botbekalut.domain.ZoomSize
import com.galmerom.botbekalut.domain.ZoomTransform
import com.galmerom.botbekalut.domain.applyZoomGesture
import com.galmerom.botbekalut.domain.clampZoomOffset
import com.galmerom.botbekalut.domain.fittedZoomContentSize

@Composable
fun ZoomableImageDialog(
    url: String,
    alt: String,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var transform by remember(url) { mutableStateOf(ZoomTransform(MIN_ZOOM_SCALE, ZoomOffset.Zero)) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var intrinsic by remember(url) { mutableStateOf(Size.Unspecified) }
    val viewportSize = ZoomSize(viewport.width.toFloat(), viewport.height.toFloat())
    val contentSize = fittedZoomContentSize(
        viewport = viewportSize,
        intrinsic = ZoomSize(intrinsic.width, intrinsic.height),
    )
    // The gesture detector is inside the scaled graphics layer, so panChange arrives
    // in local (pre-scale) coordinates. applyZoomGesture converts it back to screen
    // pixels (the slow-pan fix) and clamps the offset to the image edges.
    val gestureState = rememberTransformableState { _, zoomChange, panChange, _ ->
        transform = applyZoomGesture(
            current = transform,
            zoomChange = zoomChange,
            panChange = ZoomOffset(panChange.x, panChange.y),
            viewport = viewportSize,
            content = contentSize,
        )
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { viewport = it },
        ) {
            AsyncImage(
                model = url,
                contentDescription = alt.ifBlank { "תמונה" },
                contentScale = ContentScale.Fit,
                onSuccess = { state -> intrinsic = state.painter.intrinsicSize },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = transform.scale
                        scaleY = transform.scale
                        translationX = transform.offset.x
                        translationY = transform.offset.y
                    }
                    .pointerInput(url) {
                        detectTapGestures(
                            onDoubleTap = {
                                transform = if (transform.scale > MIN_ZOOM_SCALE) {
                                    ZoomTransform(MIN_ZOOM_SCALE, ZoomOffset.Zero)
                                } else {
                                    val target = 2.5f.coerceAtMost(MAX_ZOOM_SCALE)
                                    ZoomTransform(
                                        target,
                                        clampZoomOffset(
                                            ZoomOffset.Zero,
                                            target,
                                            viewportSize,
                                            contentSize,
                                        ),
                                    )
                                }
                            },
                        )
                    }
                    .transformable(gestureState),
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            ) {
                Text("סגירה", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
