package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.fullMessageBookmarkText
import com.galmerom.botbekalut.domain.isMessageAlreadySaved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedMessagesTest {
    @Test
    fun fullMessageStripsInternalVideoMarkers() {
        val message = ChatMessage(
            id = "m",
            botId = "ilan",
            botName = "אילן",
            publishedAt = 1L,
            content = "טקסט\n<!--VIDEO:0-->\n| a | b |\n|---|---|\n| 1 | 2 |",
        )
        assertFalse(fullMessageBookmarkText(message).contains("VIDEO"))
        assertTrue(fullMessageBookmarkText(message).contains("| a |"))
    }

    @Test
    fun deduplicatesByMessageId() {
        val saved = listOf(
            SavedSnippet(
                id = "1",
                snippet = "x",
                botId = "ilan",
                botName = "אילן",
                savedAt = 1L,
                publishedAt = 1L,
                messageId = "msg-1",
            ),
        )
        assertTrue(isMessageAlreadySaved(saved, "msg-1"))
        assertFalse(isMessageAlreadySaved(saved, "msg-2"))
        assertTrue(isMessageAlreadySaved(setOf("msg-1"), "msg-1"))
    }
}