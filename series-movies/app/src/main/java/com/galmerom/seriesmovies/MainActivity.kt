package com.galmerom.seriesmovies

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReporter.setStage("main_activity")
        // Android 15+ edge-to-edge: every screen applies system-bar insets (see AppShell).
        // All themes are light (079 section 3): force dark status/navigation
        // bar icons instead of following the system dark mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        setContent {
            val prefsStore = remember { PrefsStore(applicationContext) }
            val preferences by prefsStore.preferences.collectAsState(initial = AppPreferences())
            // Hebrew RTL everywhere.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppTheme(theme = preferences.theme, fontSize = preferences.fontSize) {
                    AppShell(preferences = preferences, prefsStore = prefsStore)
                }
            }
        }
    }
}
