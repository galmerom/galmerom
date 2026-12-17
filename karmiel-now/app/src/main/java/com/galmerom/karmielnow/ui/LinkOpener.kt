package com.galmerom.karmielnow.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

fun openHttp(context: Context, url: String) {
    if (!url.startsWith("http://") && !url.startsWith("https://")) return
    val uri = Uri.parse(url)
    val tabs = CustomTabsIntent.Builder().setShowTitle(true).build()
    tabs.intent.setPackage("com.android.chrome")
    try {
        tabs.launchUrl(context, uri)
    } catch (_: ActivityNotFoundException) {
        openExternal(context, uri)
    } catch (_: Exception) {
        openExternal(context, uri)
    }
}

fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    val whatsapp = Intent(send).setPackage("com.whatsapp")
    try {
        context.startActivity(whatsapp)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent.createChooser(send, "שיתוף"))
        } catch (_: ActivityNotFoundException) {
            // No handler installed.
        }
    }
}

fun openWaze(context: Context, lat: Double?, lng: Double?, wazeUrl: String? = null) {
    val uri = when {
        !wazeUrl.isNullOrBlank() && wazeUrl.startsWith("waze://") -> Uri.parse(wazeUrl)
        lat != null && lng != null -> Uri.parse("waze://?ll=$lat,$lng&navigate=yes")
        !wazeUrl.isNullOrBlank() -> Uri.parse(wazeUrl)
        else -> return
    }
    val app = Intent(Intent.ACTION_VIEW, uri).setPackage("com.waze")
    try {
        context.startActivity(app)
    } catch (_: ActivityNotFoundException) {
        val fallback = when {
            lat != null && lng != null -> "https://waze.com/ul?ll=$lat,$lng&navigate=yes"
            !wazeUrl.isNullOrBlank() -> wazeUrl
            else -> return
        }
        openHttp(context, fallback)
    }
}

private fun openExternal(context: Context, uri: Uri) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        // No handler installed.
    }
}
