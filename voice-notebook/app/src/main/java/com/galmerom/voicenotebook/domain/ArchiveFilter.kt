package com.galmerom.voicenotebook.domain

data class IdeaSummary(
    val id: String,
    val title: String,
    val transcript: String,
    val status: IdeaStatus,
    val createdAt: Long,
)

fun filterIdeas(
    ideas: List<IdeaSummary>,
    query: String,
    archive: Boolean,
): List<IdeaSummary> {
    val pool = ideas.filter { idea ->
        if (archive) idea.status == IdeaStatus.DONE else idea.status != IdeaStatus.DONE
    }
    val needle = query.trim()
    if (needle.isEmpty()) return pool
    return pool.filter { idea ->
        idea.title.contains(needle, ignoreCase = true) ||
            idea.transcript.contains(needle, ignoreCase = true)
    }
}
