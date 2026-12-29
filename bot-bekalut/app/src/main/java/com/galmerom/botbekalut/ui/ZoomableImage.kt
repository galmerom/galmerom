package com.galmerom.botbekalut.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.galmerom.botbekalut.domain.MAX_ZOOM_SCALE
import com.galmerom.botbekalut.domain.MIN_ZOOM_SCALE
import com.galmerom.botbekalut.domain.MomMedia
import com.galmerom.botbekalut.domain.PostCopyPlan
import com.galmerom.botbekalut.domain.ZoomOffset
import com.galmerom.botbekalut.domain.ZoomSize
import com.galmerom.botbekalut.domain.ZoomTransform
import com.galmerom.botbekalut.domain.applyZoomGesture
import com.galmerom.botbekalut.domain.clampZoomOffset
import com.galmerom.botbekalut.domain.fittedZoomContentSize

/**
 * Fullscreen image viewer with pinch zoom, pan and double-tap zoom.
 * Bottom actions (1.1.0): «שמירה» / «העתקה» / «שיתוף».
 *
 * [onSave] saves the image to «שמורים»; it needs the caller's message
 * context, so without it the button is shown disabled. [onCopy] and
 * [onShare] override the built-in defaults: copy the image itself to the
 * clipboard (the existing «העתק תמונה») and share the image file through
 * `ACTION_SEND` (the existing post-share machinery, image only).
 */
@Composable
fun ZoomableImageDialog(
    url: String,
    alt: String,
    onDismiss: () -> Unit,
    onSave: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.55f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                // FlowRow: at huge font sizes whole buttons wrap to a second
                // line instead of clipping their labels.
                FlowRow(
                    horizontalArrangement = Arrangement.Center,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    TextButton(onClick = { onSave?.invoke() }, enabled = onSave != null) {
                        Text(
                            "שמירה",
                            color = if (onSave != null) Color.White else Color.White.copy(alpha = 0.45f),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    TextButton(
                        onClick = {
                            if (onCopy != null) {
                                onCopy()
                            } else {
                                copyImageToClipboard(context, url, scope)
                            }
                        },
                    ) {
                        Text(
                            "העתקה",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    TextButton(
                        onClick = {
                            if (onShare != null) {
                                onShare()
                            } else {
                                copyOrSharePost(
                                    context = context,
                                    plan = PostCopyPlan(
                                        text = alt,
                                        fileMedia = listOf(
                                            MomMedia(type = "image", url = url, alt = alt),
                                        ),
                                        linkUrls = emptyList(),
                                    ),
                                    scope = scope,
                                    share = true,
                                )
                            }
                        },
                    ) {
                        Text(
                            "שיתוף",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
