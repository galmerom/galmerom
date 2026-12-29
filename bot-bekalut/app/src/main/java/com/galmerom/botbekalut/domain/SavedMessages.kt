package com.galmerom.botbekalut.domain

fun fullMessageBookmarkText(message: ChatMessage): String =
    stripVideoMarkers(message.content).trim()

fun isMessageAlreadySaved(saved: List<SavedSnippet>, messageId: String): Boolean =
    messageId.isNotBlank() && saved.any { it.messageId == messageId }

fun isMessageAlreadySaved(savedMessageIds: Set<String>, messageId: String): Boolean =
    messageId.isNotBlank() && messageId in savedMessageIds

/**
 * Saved-item counts per bot for the «שמורים» filter pills («קורא N», …), keyed
 * by bot id in first-appearance order in [snippets]. Snippets with a blank bot
 * id get no pill and are not counted here; the «הכל N» total is `snippets.size`.
 */
fun savedBotCounts(snippets: List<SavedSnippet>): Map<String, Int> {
    val counts = LinkedHashMap<String, Int>()
    for (snippet in snippets) {
        val botId = snippet.botId.trim()
        if (botId.isEmpty()) continue
        counts[botId] = (counts[botId] ?: 0) + 1
    }
    return counts
}

/** Saved items for one bot pill; a null or blank [botId] means «הכל» (all of them). */
fun savedForBot(snippets: List<SavedSnippet>, botId: String?): List<SavedSnippet> {
    val filter = botId?.trim()?.takeIf { it.isNotEmpty() } ?: return snippets
    return snippets.filter { it.botId.trim() == filter }
}
