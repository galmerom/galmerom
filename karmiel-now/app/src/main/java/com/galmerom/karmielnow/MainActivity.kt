package com.galmerom.karmielnow

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import com.galmerom.karmielnow.ui.KarmielNowApp
import com.galmerom.karmielnow.ui.DocInbox
import com.galmerom.karmielnow.ui.MedInbox
import com.galmerom.karmielnow.ui.WatchInbox
import com.galmerom.karmielnow.ui.YnetInbox
import com.galmerom.karmielnow.ui.theme.BlueBackground
import com.galmerom.karmielnow.ui.theme.BlueSurface
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(hebrew(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        YnetInbox.offer(intent)
        MedInbox.offer(intent)
        DocInbox.offer(intent)
        WatchInbox.offer(intent)
        val background = BlueBackground.toArgb()
        val surface = BlueSurface.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(background, background),
            navigationBarStyle = SystemBarStyle.light(surface, surface),
        )
        setContent { KarmielNowApp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        YnetInbox.offer(intent)
        MedInbox.offer(intent)
        DocInbox.offer(intent)
        WatchInbox.offer(intent)
    }
}

private fun hebrew(base: Context): Context {
    val locale = Locale.forLanguageTag("he")
    Locale.setDefault(locale)
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    config.setLayoutDirection(locale)
    return base.createConfigurationContext(config)
}
