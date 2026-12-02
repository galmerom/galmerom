package com.galmerom.voicenotebook.logic

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class BotTarget(val id: String, val label: String)

/**
 * Builds the grokbot prompt link. The opened text is the title, then the body,
 * cut to 1000 characters. The caller tries [promptUrl], then [agentUrl], then
 * the Grok bot package, then the clipboard.
 */
object BotLinkBuilder {
    const val MAX_CHARS = 1000
    const val GROK_PACKAGE = "ai.x.grok.bot"

    val bots: List<BotTarget> = listOf(
        BotTarget("848d97c5-e5af-4449-bdac-60ec08e26b99", "קודי"),
        BotTarget("1c853414-5785-4baf-a66c-f1526d0f507f", "גרוקי"),
        BotTarget("79cd6dde-e947-4c0f-8487-9e969061519e", "עוזר אישי"),
        BotTarget("3568d790-5b51-4b70-8982-d76d59d0fac1", "ד״ר קניות"),
    )

    fun promptText(title: String, body: String): String {
        val trimmedTitle = title.trim()
        val trimmedBody = body.trim()
        val combined = when {
            trimmedTitle.isEmpty() -> trimmedBody
            trimmedBody.isEmpty() -> trimmedTitle
            else -> "$trimmedTitle\n$trimmedBody"
        }
        return takeChars(combined, MAX_CHARS)
    }

    fun promptUrl(botId: String, text: String): String {
        val encoded = URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20")
        return "grokbot://app/v1/prompt?id=$botId&text=$encoded"
    }

    fun agentUrl(botId: String): String = "grokbot://app/v1/agent?id=$botId"

    private fun takeChars(value: String, max: Int): String {
        if (value.length <= max) return value
        var end = max
        if (end > 0 && value[end - 1].isHighSurrogate()) end -= 1
        return value.substring(0, end)
    }
}
