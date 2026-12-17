package com.galmerom.voicenotebook.domain

object CategoryInbox {
    const val NAME = "לא מסווג"
    const val SORT = -1_000

    data class Placement(val id: String, val categoryId: String)

    fun afterDelete(ideas: List<Placement>, deletedCategoryId: String, inboxId: String): List<Placement> =
        ideas.map { idea ->
            if (idea.categoryId == deletedCategoryId) idea.copy(categoryId = inboxId) else idea
        }
}