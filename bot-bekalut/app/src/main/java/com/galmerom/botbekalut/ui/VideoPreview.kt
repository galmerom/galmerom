package com.galmerom.botbekalut.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.galmerom.botbekalut.domain.canSaveVideoUrlToSaved
import com.galmerom.botbekalut.domain.resolveVideoPreviewThumbUrl
import com.galmerom.botbekalut.domain.shouldPlayYoutubeInline
import com.galmerom.botbekalut.domain.youtubeEmbedHtml
import com.galmerom.botbekalut.domain.youtubeVideoId
import java.util.UUID

/**
 * The one YouTube player that may play at a time, across every preview card
 * in the feed. Starting another preview (or a direct inline video, through
 * [VideoPreview]'s playback key) stops the previous one back to its card.
 */
private object YoutubePlayerCoordinator {
    var activeKey: String? by mutableStateOf(null)
}

/**
 * Preview card of a non-direct video link. A YouTube link plays inside the
 * app (1.0.22): tapping the card replaces it, in the same 16:9 frame, with a
 * WebView hosting the YouTube embed; other external links (X posts) keep
 * opening outside as before. Long-press «שמור בשמורים» on the card is
 * unchanged (only when [canSaveVideoUrlToSaved]).
 *
 * [playbackKey]/[activePlaybackKey]/[onActivatePlayback] tie the player into
 * the chat screen's single-playback coordination with direct inline videos.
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
    val context = LocalContext.current
    val previewThumbUrl = remember(url, thumbUrl) { resolveVideoPreviewThumbUrl(url, thumbUrl) }
    var failed by remember(url, thumbUrl) { mutableStateOf(false) }
    val videoId = remember(url) { youtubeVideoId(url) }
    val myKey = remember(playbackKey, url) { playbackKey ?: "youtube:${UUID.randomUUID()}" }
    var playing by remember(url) { mutableStateOf(false) }

    // Only one player at a time: another YouTube preview or a direct inline
    // video starting returns this card to its preview.
    LaunchedEffect(YoutubePlayerCoordinator.activeKey, activePlaybackKey) {
        val youtubeActive = YoutubePlayerCoordinator.activeKey
        if (playing && youtubeActive != null && youtubeActive != myKey) playing = false
        if (playing && activePlaybackKey != null && activePlaybackKey != myKey) {
            playing = false
        }
    }
    DisposableEffect(myKey) {
        onDispose {
            if (YoutubePlayerCoordinator.activeKey == myKey) {
                YoutubePlayerCoordinator.activeKey = null
            }
        }
    }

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

    if (playing && videoId != null) {
        YoutubeInlinePlayer(
            videoId = videoId,
            modifier = shellModifier,
            onOpenExternal = openLink,
            onClose = {
                playing = false
                if (YoutubePlayerCoordinator.activeKey == myKey) {
                    YoutubePlayerCoordinator.activeKey = null
                }
            },
        )
        return
    }

    MediaWithSaveMenu(
        onClick = {
            if (shouldPlayYoutubeInline(url)) {
                YoutubePlayerCoordinator.activeKey = myKey
                onActivatePlayback?.invoke(myKey)
                playing = true
            } else {
                openLink()
            }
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
            Icon(Icons.Filled.PlayArrow, contentDescription = "ניגון", tint = Color.White, modifier = Modifier.size(36.dp))
        }
    }
    }
}

/**
 * The inline YouTube player itself: a plain WebView (no new dependency, no
 * API key) loading the embed iframe with a youtube.com base URL/referrer,
 * JavaScript and DOM storage on, media playback without a user gesture.
 * Full screen goes through [WebChromeClient.onShowCustomView] into a
 * full-screen dialog; Back exits full screen first, then closes the player
 * back to the preview card. Leaving the screen or scrolling the row away
 * destroys the WebView. «פתח ביוטיוב» is always offered as the fallback
 * (for example when embedding is disabled for the video).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YoutubeInlinePlayer(
    videoId: String,
    modifier: Modifier = Modifier,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
) {
    var webView by remember(videoId) { mutableStateOf<WebView?>(null) }
    var fullscreenView by remember(videoId) { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember(videoId) {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }

    fun exitFullscreen() {
        val callback = fullscreenCallback
        fullscreenView = null
        fullscreenCallback = null
        callback?.onCustomViewHidden()
    }

    // Back exits full screen first (the dialog also dismisses on Back, which
    // lands in exitFullscreen), then closes the player to the preview card.
    BackHandler {
        if (fullscreenView != null) exitFullscreen() else onClose()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { webView?.onPause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { webView?.onResume() }
    DisposableEffect(videoId) {
        onDispose {
            fullscreenView = null
            fullscreenCallback = null
        }
    }

    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { viewContext ->
                WebView(viewContext).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    webChromeClient = object : WebChromeClient() {
                        override fun onShowCustomView(
                            view: View?,
                            callback: CustomViewCallback?,
                        ) {
                            if (view == null) {
                                callback?.onCustomViewHidden()
                                return
                            }
                            fullscreenView = view
                            fullscreenCallback = callback
                        }

                        override fun onHideCustomView() {
                            exitFullscreen()
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val target = request?.url?.toString().orEmpty()
                            // The embed itself (and its subresources) stays;
                            // a main-frame navigation away from it (tapping
                            // the title/logo) opens the original link.
                            if (request?.isForMainFrame == true &&
                                target.isNotBlank() &&
                                !target.contains("/embed/")
                            ) {
                                onOpenExternal()
                                return true
                            }
                            return false
                        }
                    }
                    loadDataWithBaseURL(
                        "https://www.youtube.com/",
                        youtubeEmbedHtml(videoId),
                        "text/html",
                        "UTF-8",
                        null,
                    )
                    webView = this
                }
            },
            onRelease = { view ->
                view.stopLoading()
                view.webChromeClient = null
                view.webViewClient = WebViewClient()
                view.destroy()
                if (webView === view) webView = null
            },
            modifier = Modifier.fillMaxSize(),
        )
        // Fallback + close, small and out of the player's own controls.
        TextButton(
            onClick = onOpenExternal,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50)),
        ) {
            Text("פתח ביוטיוב", color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
        TextButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50)),
        ) {
            Text("סגור", color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }

    val customView = fullscreenView
    if (customView != null) {
        Dialog(
            onDismissRequest = { exitFullscreen() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                AndroidView(
                    factory = {
                        (customView.parent as? android.view.ViewGroup)
                            ?.removeView(customView)
                        customView
                    },
                    onRelease = { view ->
                        (view.parent as? android.view.ViewGroup)?.removeView(view)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
