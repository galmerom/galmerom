package com.galmerom.readar.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

fun Context.isOnline(): Boolean {
    val manager = getSystemService(ConnectivityManager::class.java) ?: return false
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

fun hebrewError(error: Throwable?, fallback: String): String {
    generateSequence(error) { it.cause }.forEach { cause ->
        if (cause is TranscriptionException) return cause.message ?: fallback
    }
    val message = generateSequence(error) { it.cause }.joinToString(" ") { it.message.orEmpty() }
    return when {
        message.contains("PERMISSION_DENIED", ignoreCase = true) ->
            "אין הרשאה בענן. צריך להתחבר עם חשבון Google של איילת."
        message.contains("UNAVAILABLE", ignoreCase = true) ||
            message.contains("Unable to resolve host", ignoreCase = true) ||
            message.contains("timeout", ignoreCase = true) ||
            message.contains("Failed to connect", ignoreCase = true) ->
            "אין חיבור יציב לאינטרנט. מה שנשמר בטלפון יסונכרן כשהחיבור יחזור."
        message.contains("DEVELOPER_ERROR", ignoreCase = true) || message.contains("10:") ->
            "הכניסה עם Google נכשלה. צריך לרשום את חתימת האפליקציה ב-Firebase."
        else -> fallback
    }
}
