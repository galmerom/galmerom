package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.domain.CategoryInbox
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryDeleteTest {
    @Test
    fun deletingACategoryMovesItsIdeasToTheInbox() {
        val ideas = listOf(
            CategoryInbox.Placement("a", "work"),
            CategoryInbox.Placement("b", "work"),
            CategoryInbox.Placement("c", "home"),
        )
        val moved = CategoryInbox.afterDelete(ideas, deletedCategoryId = "work", inboxId = "inbox")
        assertEquals(listOf("inbox", "inbox", "home"), moved.map { it.categoryId })
    }
}