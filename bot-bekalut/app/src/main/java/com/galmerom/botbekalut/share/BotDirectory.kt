package com.galmerom.botbekalut.share

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class GrokBotTarget(
    val agentId: String,
    val botIds: Set<String>,
    val names: Set<String>,
)

const val PROMPT_TEXT_LIMIT = 1000
const val GROK_BOT_PACKAGE = "ai.x.grok.bot"

private val TARGETS = listOf(
    GrokBotTarget("1c853414-5785-4baf-a66c-f1526d0f507f", setOf("groki"), setOf("גרוקי")),
    GrokBotTarget("22677a17-be98-49f2-989c-dbecfdf9ba94", setOf("ilan"), setOf("אילן")),
    GrokBotTarget("2e102558-4546-4ebd-bdcc-5ef0963d60a0", setOf("sharon"), setOf("שרון")),
    GrokBotTarget("36ef7f2b-52a5-4259-b204-95df6cb3faf5", setOf("koreh"), setOf("קורא")),
    GrokBotTarget("530a0374-78e9-4ccd-8973-ad180388a065", setOf("analyst"), setOf("האנליסט")),
    GrokBotTarget("59ced064-5397-4c97-af57-771f66af8028", setOf("ayelet"), setOf("איילת")),
    GrokBotTarget("79cd6dde-e947-4c0f-8487-9e969061519e", emptySet(), setOf("עוזר אישי")),
    GrokBotTarget(
        "3568d790-5b51-4b70-8982-d76d59d0fac1",
        emptySet(),
        setOf("ד\"ר קניות", "ד״ר קניות"),
    ),
)

fun lookupGrokBot(botId: String, botName: String): GrokBotTarget? {
    val id = botId.trim().lowercase()
    if (id.isNotEmpty()) {
        TARGETS.firstOrNull { id in it.botIds }?.let { return it }
    }
    val name = normalizeBotName(botName)
    if (name.isEmpty()) return null
    return TARGETS.firstOrNull { target -> target.names.any { normalizeBotName(it) == name } }
}

/** Prompt link. Text longer than [PROMPT_TEXT_LIMIT] is omitted so the caller can paste it. */
fun buildPromptUri(agentId: String, text: String?): String {
    val base = "grokbot://app/v1/prompt?id=${encodeQuery(agentId)}"
    if (text.isNullOrEmpty() || text.length > PROMPT_TEXT_LIMIT) return base
    return "$base&text=${encodeQuery(text)}"
}

fun buildAgentUri(agentId: String): String = "grokbot://app/v1/agent?id=${encodeQuery(agentId)}"

internal fun encodeQuery(value: String): String =
    URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20")

private fun normalizeBotName(value: String): String =
    value.trim().replace('״', '"').replace('׳', '\'')
