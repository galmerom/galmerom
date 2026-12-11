package com.galmerom.readar

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import java.util.UUID

object AppCheckInstaller {
    private const val PREFS_TEMPLATE = "com.google.firebase.appcheck.debug.store.%s"
    private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

    fun install(context: Context) {
        val prefsName = PREFS_TEMPLATE.format(FirebaseApp.getInstance().persistenceKey)
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val existing = prefs.getString(DEBUG_SECRET_KEY, null)
        val token = if (existing != null && existing.length in 30..64) existing else UUID.randomUUID().toString()
        if (existing != token) prefs.edit().putString(DEBUG_SECRET_KEY, token).commit()
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    }
}
