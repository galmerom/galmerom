package com.galmerom.botbekalut.data

import android.content.Context
import com.galmerom.botbekalut.domain.UiConfig
import com.galmerom.botbekalut.domain.decodeUiConfigCache
import com.galmerom.botbekalut.domain.encodeUiConfigCache

/**
 * Local cache of the last successfully loaded remote UI config
 * (`config/ui`, 1.0.21). Thin SharedPreferences wrapper around the pure
 * encode/decode in `domain/UiConfig.kt`; reads and writes never throw into
 * the UI, and a corrupt cache falls back to the built-in defaults.
 */
class UiConfigStore(context: Context) {
    private val prefs = runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }.getOrNull()

    fun load(): UiConfig = runCatching {
        decodeUiConfigCache(prefs?.getString(KEY, null))
    }.getOrElse { UiConfig() }

    fun save(config: UiConfig) {
        runCatching {
            prefs?.edit()?.putString(KEY, encodeUiConfigCache(config))?.apply()
        }
    }

    private companion object {
        const val PREFS = "bot_bekalut_ui_config"
        const val KEY = "ui_config"
    }
}
