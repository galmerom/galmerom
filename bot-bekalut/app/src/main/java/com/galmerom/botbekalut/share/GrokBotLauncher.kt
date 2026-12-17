package com.galmerom.botbekalut.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

private const val LONG_TEXT = "הטקסט ארוך — הועתק, הדבק בצ׳אט"
private const val NOT_FOUND = "אפליקציית Grok Bot לא נמצאה"

fun sendSelectionToGrokBot(context: Context, botId: String, botName: String, text: String) {
    val selected = text.trim()
    if (selected.isEmpty()) return
    val target = lookupGrokBot(botId, botName)
    if (target == null) {
        copyText(context, selected)
        if (selected.length > PROMPT_TEXT_LIMIT) toast(context, LONG_TEXT)
        if (!launchGrokBotApp(context)) toast(context, NOT_FOUND)
        return
    }
    val short = selected.length <= PROMPT_TEXT_LIMIT
    if (openView(context, buildPromptUri(target.agentId, if (short) selected else null))) {
        if (!short) {
            copyText(context, selected)
            toast(context, LONG_TEXT)
        }
        return
    }
    copyText(context, selected)
    toast(context, LONG_TEXT)
    if (openView(context, buildAgentUri(target.agentId))) return
    if (launchGrokBotApp(context)) return
    toast(context, NOT_FOUND)
}

private fun openView(context: Context, uri: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (intent.resolveActivity(context.packageManager) == null) return false
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private fun launchGrokBotApp(context: Context): Boolean {
    val launch = context.packageManager.getLaunchIntentForPackage(GROK_BOT_PACKAGE) ?: return false
    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(launch)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("message", text))
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}
