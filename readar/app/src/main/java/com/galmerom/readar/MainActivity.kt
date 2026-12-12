package com.galmerom.readar

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.galmerom.readar.ui.ReadarRoot
import com.galmerom.readar.ui.ReadarViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm: ReadarViewModel by viewModels { ReadarViewModel.factory(application as ReadarApp) }

    override fun attachBaseContext(newBase: Context) {
        val locale = Locale.forLanguageTag("he")
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (intent.getBooleanExtra(EXTRA_NEED_MIC, false)) {
            vm.setBanner("כדי להקליט מהווידג׳ט צריך לאשר את המיקרופון.")
        }
        vm.consumeShare(intent)
        setContent { ReadarRoot(vm, askMic = intent.getBooleanExtra(EXTRA_NEED_MIC, false)) }
    }

    override fun onResume() {
        super.onResume()
        vm.refresh(announce = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        vm.consumeShare(intent)
    }

    companion object {
        const val EXTRA_NEED_MIC = "need_mic"
    }
}
