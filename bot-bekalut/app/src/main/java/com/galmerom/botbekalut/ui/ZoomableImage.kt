package com.galmerom.botbekalut.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * Bottom actions (1.1.0): «שמירה» / «העתקה» / «שיתוף», acting on the
 * image currently shown.
 *
 * With more than one image (1.1.6, R161-1…R161-3) the viewer is a
 * [HorizontalPager] over [images] (alt to URL), opening on
 * [initialIndex] with a «2/3» counter. Swiping changes image only
 * while the current image is not zoomed in; while zoomed in a drag
 * pans as before, and moving to another page starts that page
 * unzoomed. A single image behaves exactly as before, with no counter.
 *
 * [onSave] saves the shown image to «שמורים»; it needs the caller's
 * message context, so without it the button is shown disabled.
 * [onCopy] and [onShare] override the built-in defaults: copy the
 * image itself to the clipboard and share the image file through
 * `ACTION_SEND`.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ZoomableImageDialog(
    url: String,
    alt: String,
    onDismiss: () -> Unit,
    onSave: ((url: String, alt: String) -> Unit)? = null,
    onCopy: ((url: String, alt: String) -> Unit)? = null,
    onShare: ((url: String, alt: String) -> Unit)? = null,
    images: List<Pair<String, String>> = listOf(alt to url),
    initialIndex: Int = 0,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages = images.ifEmpty { listOf(alt to url) }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, pages.lastIndex),
        pageCount = { pages.size },
    )
    var currentScale by remember { mutableStateOf(MIN_ZOOM_SCALE) }
    val current = pages[pagerState.currentPage.coerceIn(0, pages.lastIndex)]
    LaunchedEffect(pagerState.currentPage) { currentScale = MIN_ZOOM_SCALE }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                // Swipe changes image only while not zoomed in (R161-3).
                userScrollEnabled = pages.size > 1 && currentScale <= MIN_ZOOM_SCALE,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val (pageAlt, pageUrl) = pages[page]
                // Arriving on a page starts it unzoomed (R161-3).
                key(page, page == pagerState.currentPage) {
                ZoomablePage(
                    url = pageUrl,
                    alt = pageAlt,
                    onScaleChange = { scale ->
                        if (page == pagerState.currentPage) currentScale = scale
                    },
                )
                }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            ) {
                Text("סגירה", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            if (pages.size > 1) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 16.dp),
                ) {
                    Text(
                        "${pagerState.currentPage + 1}/${pages.size}",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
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
                FlowRow(
                    horizontalArrangement = Arrangement.Center,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    TextButton(
                        onClick = { onSave?.invoke(current.second, current.first) },
                        enabled = onSave != null,
                    ) {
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
                                onCopy(current.second, current.first)
                            } else {
                                copyImageToClipboard(context, current.second, scope)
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
                                onShare(current.second, current.first)
                            } else {
                                copyOrSharePost(
                                    context = context,
                                    plan = PostCopyPlan(
                                        text = current.first,
                                        fileMedia = listOf(
                                            MomMedia(
                                                type = "image",
                                                url = current.second,
                                                alt = current.first,
                                            ),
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

/** One pager page: pinch zoom, pan and double-tap zoom for one image. */
@Composable
private fun ZoomablePage(
    url: String,
    alt: String,
    onScaleChange: (Float) -> Unit,
) {
    var transform by remember(url) { mutableStateOf(ZoomTransform(MIN_ZOOM_SCALE, ZoomOffset.Zero)) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var intrinsic by remember(url) { mutableStateOf(Size.Unspecified) }
    val viewportSize = ZoomSize(viewport.width.toFloat(), viewport.height.toFloat())
    val contentSize = fittedZoomContentSize(
        viewport = viewportSize,
        intrinsic = ZoomSize(intrinsic.width, intrinsic.height),
    )
    fun update(next: ZoomTransform) {
        transform = next
        onScaleChange(next.scale)
    }
    val gestureState = rememberTransformableState { _, zoomChange, panChange, _ ->
        update(
            applyZoomGesture(
                current = transform,
                zoomChange = zoomChange,
                panChange = ZoomOffset(panChange.x, panChange.y),
                viewport = viewportSize,
                content = contentSize,
            ),
        )
    }
    Box(
        Modifier
            .fillMaxSize()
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
                            update(
                                if (transform.scale > MIN_ZOOM_SCALE) {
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
                                },
                            )
                        },
                    )
                }
                .transformable(gestureState, canPan = { transform.scale > MIN_ZOOM_SCALE }),
        )
    }
}
