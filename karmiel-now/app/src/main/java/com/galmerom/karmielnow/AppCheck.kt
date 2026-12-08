package com.galmerom.karmielnow

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File

private const val APP_CHECK_TAG = "KN_APPCHECK"
private const val UPLOAD_PREFS = "kn_appcheck"
private const val UPLOADED_KEY = "debug_token_uploaded"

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
 * Copies the debug secret into an app-private file and, once per install, into `kn_devices`.
 * The secret is never logged.
 */
private fun exportDebugSecret(context: Context) {
    val secret = debugSecret(context) ?: return
    val file = File(context.filesDir, "kn-appcheck-debug-token.txt")
    if (!file.exists() || file.readText() != secret) file.writeText(secret)
    uploadDebugSecret(context, secret)
}

private fun debugSecret(context: Context): String? {
    val key = FirebaseApp.getInstance().persistenceKey
    val prefs = context.getSharedPreferences(
        "com.google.firebase.appcheck.debug.store.$key",
        Context.MODE_PRIVATE,
    )
    val secret = prefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null) ?: return null
    return secret.takeIf { it.length in 30..64 }
}

private fun uploadDebugSecret(context: Context, token: String) {
    val flags = context.getSharedPreferences(UPLOAD_PREFS, Context.MODE_PRIVATE)
    if (flags.getBoolean(UPLOADED_KEY, false)) return
    val version = appVersion(context).take(40)
    val model = (Build.MODEL ?: "").take(80)
    FirebaseFirestore.getInstance().collection("kn_devices").add(
        mapOf(
            "token" to token,
            "app_version" to version,
            "created_at" to FieldValue.serverTimestamp(),
            "device_model" to model,
        ),
    ).addOnSuccessListener {
        flags.edit().putBoolean(UPLOADED_KEY, true).apply()
        Log.i(APP_CHECK_TAG, "token uploaded")
    }
}

private fun appVersion(context: Context): String = runCatching {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.PackageInfoFlags.of(0),
        )
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    info.versionName.orEmpty()
}.getOrDefault("")
