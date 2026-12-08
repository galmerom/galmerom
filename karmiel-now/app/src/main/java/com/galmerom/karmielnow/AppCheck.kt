package com.galmerom.karmielnow

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import java.io.File

private const val APP_CHECK_TAG = "KN_APPCHECK"

/** Debug provider for debug and sideload builds. Play Integrity when the installer is Play. */
fun installKnAppCheck(context: Context) {
    val appCheck = FirebaseAppCheck.getInstance()
    if (useDebugAppCheck(context) && installDebugProvider(appCheck)) {
        appCheck.getAppCheckToken(false).addOnCompleteListener {
            exportDebugSecret(context)
        }
        return
    }
    appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
}

private fun useDebugAppCheck(context: Context): Boolean {
    val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    if (debuggable) return true
    val installer = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(context.packageName)
        }
    }.getOrNull()
    return installer != "com.android.vending"
}

private fun installDebugProvider(appCheck: FirebaseAppCheck): Boolean = runCatching {
    val clazz = Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
    val factory = clazz.getMethod("getInstance").invoke(null) as AppCheckProviderFactory
    appCheck.installAppCheckProviderFactory(factory)
    true
}.getOrDefault(false)

/**
 * Copies the debug secret the SDK already printed (tag DebugAppCheckProvider, CLI
 * `firebase appcheck:debugtokens:create`) into an app-private file. The secret is not logged again.
 */
private fun exportDebugSecret(context: Context) {
    val key = FirebaseApp.getInstance().persistenceKey
    val prefs = context.getSharedPreferences(
        "com.google.firebase.appcheck.debug.store.$key",
        Context.MODE_PRIVATE,
    )
    val secret = prefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null) ?: return
    val file = File(context.filesDir, "kn-appcheck-debug-token.txt")
    if (!file.exists() || file.readText() != secret) file.writeText(secret)
    Log.i(APP_CHECK_TAG, "debug token file ready")
}
