package com.galmerom.voicenotebook.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.galmerom.voicenotebook.logic.BotLinkBuilder

fun sendIdeaToBot(context: Context, botId: String, title: String, body: String) {
    val text = BotLinkBuilder.promptText(title, body)
    val packageManager = context.packageManager
    val prompt = viewIntent(BotLinkBuilder.promptUrl(botId, text))
    if (prompt.resolveActivity(packageManager) != null) {
        context.startActivity(prompt)
        return
    }
    val agent = viewIntent(BotLinkBuilder.agentUrl(botId))
    if (agent.resolveActivity(packageManager) != null) {
        context.startActivity(agent)
        return
    }
    val launch = packageManager.getLaunchIntentForPackage(BotLinkBuilder.GROK_PACKAGE)
    if (launch != null) {
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return
    }
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText("idea", text))
    Toast.makeText(context, "הטקסט הועתק. אפליקציית הבוט לא מותקנת.", Toast.LENGTH_LONG).show()
}

private fun viewIntent(url: String): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
