package com.galmerom.meetupspeakers

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private val sharedLink = mutableStateOf<SharedLinkRequest?>(null)
    private var sharedNonce = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReporter.flushPending(this) // upload the crash saved by the previous run (needs Firebase)
        enableEdgeToEdge()
        // Light background: status-bar icons must be dark and readable.
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        val store = DisplayPrefsStore(this)
        val appState = AppState(FirestoreSpeakersRepository(this))
        appState.start()
        handleSharedIntent(intent)
        setContent {
            val prefs by store.preferences.collectAsState()
            // Hebrew RTL everywhere.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppTheme(theme = prefs.theme, fontSize = prefs.fontSize) {
                    AppShell(
                        prefs = prefs,
                        onTheme = store::setTheme,
                        onFontSize = store::setFontSize,
                        appState = appState,
                        sharedLink = sharedLink.value,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSharedIntent(intent)
    }

    /** Quick add: a LinkedIn link shared into the app opens the quick-add screen. */
    private fun handleSharedIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) {
                CrashReporter.setStage("shared_link_received")
                sharedNonce += 1
                sharedLink.value = SharedLinkRequest(text = text, nonce = sharedNonce)
            }
        }
    }
}
