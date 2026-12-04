package com.galmerom.voicenotebook.domain

data class BotTarget(val name: String, val id: String)

object Bots {
    const val PACKAGE_NAME = "ai.x.grok.bot"
    const val TEXT_LIMIT = 1000

    val all: List<BotTarget> = listOf(
        BotTarget("קודי", "848d97c5-e5af-4449-bdac-60ec08e26b99"),
        BotTarget("גרוקי", "1c853414-5785-4baf-a66c-f1526d0f507f"),
        BotTarget("עוזר אישי", "79cd6dde-e947-4c0f-8487-9e969061519e"),
        BotTarget("ד״ר קניות", "3568d790-5b51-4b70-8982-d76d59d0fac1"),
    )

    fun payload(title: String, transcript: String): String {
        val body = buildString {
            val cleanTitle = title.trim()
            val cleanTranscript = transcript.trim()
            if (cleanTitle.isNotEmpty() && cleanTitle != CategoryParsing.PENDING_TITLE) {
                append(cleanTitle)
            }
            if (cleanTranscript.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(cleanTranscript)
            }
        }
        return body.take(TEXT_LIMIT)
    }
}
