package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.ChatRow
import com.galmerom.botbekalut.domain.buildChatRows
import com.galmerom.botbekalut.domain.computePostDeleteScrollTarget
import com.galmerom.botbekalut.domain.targetMessageIdAfterDelete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostDeleteScrollTest {
    private val now = 1_700_000_000_000L

    @Test
    fun targetAfterDelete_middleItemScrollsToNext() {
        val a = msg("a", now - 3_000)
        val b = msg("b", now - 2_000)
        val c = msg("c", now - 1_000)
        val before = listOf(a, b, c)
        assertEquals("c", targetMessageIdAfterDelete(before, "b"))
        val after = listOf(a, c)
        val target = computePostDeleteScrollTarget(before, after, "b")!!
        assertEquals("c", target.messageId)
        assertEquals(rowIndexForMessage(after, "c"), target.rowIndex)
    }

    @Test
    fun targetAfterDelete_firstItemScrollsToNext() {
        val a = msg("a", now - 2_000)
        val b = msg("b", now - 1_000)
        val before = listOf(a, b)
        assertEquals("b", targetMessageIdAfterDelete(before, "a"))
        val after = listOf(b)
        val target = computePostDeleteScrollTarget(before, after, "a")!!
        assertEquals("b", target.messageId)
    }

    @Test
    fun targetAfterDelete_lastItemScrollsToPrevious() {
        val a = msg("a", now - 2_000)
        val b = msg("b", now - 1_000)
        val before = listOf(a, b)
        assertEquals("a", targetMessageIdAfterDelete(before, "b"))
        val after = listOf(a)
        val target = computePostDeleteScrollTarget(before, after, "b")!!
        assertEquals("a", target.messageId)
    }

    @Test
    fun targetAfterDelete_onlyItemHasNoAnchor() {
        val a = msg("a", now - 1_000)
        assertNull(targetMessageIdAfterDelete(listOf(a), "a"))
        assertNull(computePostDeleteScrollTarget(listOf(a), emptyList(), "a"))
    }

    private fun rowIndexForMessage(messages: List<ChatMessage>, messageId: String): Int =
        buildChatRows(messages).indexOfFirst { it is ChatRow.Message && it.message.id == messageId }

    private fun msg(id: String, publishedAt: Long) = ChatMessage(
        id = id,
        botId = "ilan",
        botName = "אילן",
        publishedAt = publishedAt,
        content = "שלום",
    )
}