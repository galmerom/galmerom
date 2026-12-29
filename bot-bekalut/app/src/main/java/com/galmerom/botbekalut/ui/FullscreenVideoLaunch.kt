package com.galmerom.botbekalut.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.galmerom.botbekalut.domain.VideoLaunch
import com.galmerom.botbekalut.domain.videoEmbedBaseUrl
import com.galmerom.botbekalut.domain.videoEmbedHtml
import com.galmerom.botbekalut.domain.videoEmbedUrl
import com.galmerom.botbekalut.domain.videoLaunchFor
import com.galmerom.botbekalut.domain.vimeoVideoId
import com.galmerom.botbekalut.domain.youtubeVideoId

/**
 * The one shared fullscreen video launch helper (1.1.1, V1-1/V1-2). Every
 * video tap, thumbnail and play control — direct MP4/WebM, X/Twitter,
 * YouTube, Vimeo, embedded video cards and any future format — routes
 * through [launch], which opens the video automatically in fullscreen and
 * starts playing, with no second tap and no inline playback. Future video
 * players/formats must use this same helper.
 *
 * Direct files are handed to [onDirectVideo] (the caller owns the ExoPlayer
 * and shows [FullscreenVideo]); YouTube/Vimeo embeds open in a fullscreen
 * WebView dialog here; a video page with no embeddable player (X and future
 * formats) opens in the external app/browser, which plays it fullscreen.
 * A link that is not a video at all keeps opening as before (V1-4).
 * Closing fullscreen returns to the screen the video was opened from, at
 * the same scroll position, because the underlying screen never moves.
 */
class FullscreenVideoLauncher internal constructor(
    private val context: Context,
    onDirectVideo: ((String) -> Unit)?,
) {
    internal var directCallback: ((String) -> Unit)? = onDirectVideo
    internal var embedUrl by mutableStateOf<String?>(null)
        private set

    /**
     * Opens [url] as a video in fullscreen. [knownVideoCard] is true when
     * the tapped card is known to be a video even if its format is unknown,
     * so a future format still opens fullscreen instead of as a plain link.
     */
    fun launch(url: String, knownVideoCard: Boolean = false) {
        when (videoLaunchFor(url, knownVideoCard)) {
            VideoLaunch.FullscreenDirect -> {
                val direct = directCallback
                if (direct != null) direct(url) else openChatLink(context, url)
            }
            VideoLaunch.FullscreenEmbed -> embedUrl = url
            VideoLaunch.FullscreenExternal -> openChatLink(context, url)
            VideoLaunch.NotVideo -> openChatLink(context, url)
        }
    }

    internal fun dismissEmbed() {
        embedUrl = null
    }

    /** Renders the fullscreen embed dialog while an embed video is open. */
    @Composable
    fun Content() {
        val url = embedUrl ?: return
        FullscreenEmbedVideo(
            url = url,
            onDismiss = { dismissEmbed() },
            onOpenExternal = { openChatLink(context, url) },
        )
    }
}

/**
 * Remembers a [FullscreenVideoLauncher]. Call [FullscreenVideoLauncher.Content]
 * in the same composition so the fullscreen embed dialog can show.
 */
@Composable
fun rememberFullscreenVideoLauncher(
    onDirectVideo: ((String) -> Unit)? = null,
): FullscreenVideoLauncher {
    val context = LocalContext.current
    val launcher = remember(context) {
        FullscreenVideoLauncher(context, onDirectVideo)
    }
    // Keep the latest direct-video callback without recreating the launcher
    // (and losing an open embed) on every recomposition.
    launcher.directCallback = onDirectVideo
    return launcher
}

/**
 * Fullscreen YouTube/Vimeo embed: a full-screen dialog hosting the embed
 * WebView, autoplaying on open (never inline). «פתח ביוטיוב» / «פתח ב־Vimeo»
 * stays as a fallback (V1-4); closing destroys the WebView, so playback
 * stops/releases, and returns to the screen underneath unchanged (V1-3).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FullscreenEmbedVideo(
    url: String,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    val embedUrl = videoEmbedUrl(url)
    if (embedUrl == null) {
        // Not embeddable after all: hand it out instead of showing nothing.
        DisposableEffect(url) {
            onOpenExternal()
            onDismiss()
            onDispose {}
        }
        return
    }
    val activity = LocalContext.current.findActivityForVideo()
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val previous = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        onDispose { activity.requestedOrientation = previous }
    }
    var webView by remember(url) { mutableStateOf<WebView?>(null) }
    var customView by remember(url) { mutableStateOf<View?>(null) }
    var customCallback by remember(url) {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }
    fun exitCustomView() {
        val callback = customCallback
        customView = null
        customCallback = null
        callback?.onCustomViewHidden()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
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
                                customView = view
                                customCallback = callback
                            }

                            override fun onHideCustomView() {
                                exitCustomView()
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url?.toString().orEmpty()
                                if (request?.isForMainFrame == true &&
                                    target.isNotBlank() &&
                                    !target.contains("/embed/") &&
                                    !target.contains("player.vimeo.com")
                                ) {
                                    onOpenExternal()
                                    return true
                                }
                                return false
                            }
                        }
                        loadDataWithBaseURL(
                            videoEmbedBaseUrl(url),
                            videoEmbedHtml(embedUrl),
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
            val fallbackLabel = when {
                youtubeVideoId(url) != null -> "פתח ביוטיוב"
                vimeoVideoId(url) != null -> "פתח ב־Vimeo"
                else -> "פתח בקישור המקורי"
            }
            TextButton(
                onClick = onOpenExternal,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50)),
            ) {
                Text(fallbackLabel, color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50)),
            ) {
                Text("סגירה", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            // Share the YouTube/Vimeo link as text (1.1.2), under the fallback button.
            VideoShareButton(
                url = url,
                overlay = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 56.dp, end = 8.dp),
            )
        }
    }
    val shownCustomView = customView
    if (shownCustomView != null) {
        Dialog(
            onDismissRequest = { exitCustomView() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = {
                        (shownCustomView.parent as? android.view.ViewGroup)
                            ?.removeView(shownCustomView)
                        shownCustomView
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

private fun Context.findActivityForVideo(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
