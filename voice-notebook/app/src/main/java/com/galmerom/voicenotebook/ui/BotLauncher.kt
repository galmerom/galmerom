package com.galmerom.voicenotebook.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.galmerom.voicenotebook.domain.Bots

object BotLauncher {
    fun open(context: Context, botId: String, text: String): Boolean {
        val prompt = viewIntent(promptUri(botId, text))
        val agent = viewIntent(Uri.parse("grokbot://app/v1/agent?id=$botId"))
        val manager = context.packageManager
        if (resolves(manager, prompt)) {
            context.startActivity(prompt)
            return true
        }
        if (resolves(manager, agent)) {
            context.startActivity(agent)
            return true
        }
        val launch = manager.getLaunchIntentForPackage(Bots.PACKAGE_NAME) ?: return false
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    private fun promptUri(id: String, text: String): Uri =
        Uri.Builder()
            .scheme("grokbot")
            .authority("app")
            .appendPath("v1")
            .appendPath("prompt")
            .appendQueryParameter("id", id)
            .appendQueryParameter("text", text)
            .build()

    private fun viewIntent(uri: Uri): Intent =
        Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun resolves(manager: PackageManager, intent: Intent): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            manager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            ) != null
        } else {
            @Suppress("DEPRECATION")
            manager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
        }
}
