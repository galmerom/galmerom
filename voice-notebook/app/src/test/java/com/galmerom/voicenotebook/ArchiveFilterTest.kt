package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.domain.IdeaStatus
import com.galmerom.voicenotebook.domain.IdeaSummary
import com.galmerom.voicenotebook.domain.filterIdeas
import org.junit.Assert.assertEquals
import org.junit.Test

class ArchiveFilterTest {
    private val ideas = listOf(
        IdeaSummary("1", "סקריפט חדש", "לבדוק את ה-deploy", IdeaStatus.NEW, 3),
        IdeaSummary("2", "שיחה עם אמא", "לקנות מתנה", IdeaStatus.IN_PROGRESS, 2),
        IdeaSummary("3", "סיימתי קניות", "חלב ולחם", IdeaStatus.DONE, 1),
        IdeaSummary("4", "Done note", "archive me", IdeaStatus.DONE, 4),
    )

    @Test
    fun mainHidesDoneAndArchiveShowsOnlyDone() {
        assertEquals(listOf("1", "2"), filterIdeas(ideas, "", archive = false).map { it.id })
        assertEquals(listOf("3", "4"), filterIdeas(ideas, "", archive = true).map { it.id })
    }

    @Test
    fun searchMatchesTitleOrTranscriptOfTheCurrentScreenOnly() {
        assertEquals(listOf("1"), filterIdeas(ideas, "deploy", archive = false).map { it.id })
        assertEquals(listOf("2"), filterIdeas(ideas, "אמא", archive = false).map { it.id })
        assertEquals(emptyList<String>(), filterIdeas(ideas, "חלב", archive = false).map { it.id })
        assertEquals(listOf("3"), filterIdeas(ideas, "לחם", archive = true).map { it.id })
        assertEquals(emptyList<String>(), filterIdeas(ideas, "סקריפט", archive = true).map { it.id })
    }

    @Test
    fun blankQueryKeepsTheWholeScreen() {
        assertEquals(2, filterIdeas(ideas, "   ", archive = false).size)
        assertEquals(2, filterIdeas(ideas, "   ", archive = true).size)
    }

    @Test
    fun searchIsCaseInsensitiveForEnglish() {
        assertEquals(listOf("4"), filterIdeas(ideas, "ARCHIVE", archive = true).map { it.id })
    }
}
