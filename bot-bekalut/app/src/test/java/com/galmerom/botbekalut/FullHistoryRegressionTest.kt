package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.AppSettings
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.displayAt
import com.galmerom.botbekalut.domain.messagesForBotFeed
import com.galmerom.botbekalut.domain.visibleMessages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression for אילן: 12 DB docs, cleared + local deletes + future parts hid the full-history view. */
class FullHistoryRegressionTest {
    private val now = 1_700_000_100_000L

    @Test
    fun ilanFullHistoryShowsAllDbMessagesDespiteClearAndDeletes() {
        val messages = ilanTwelveMessageFixture()
        val latest = messages.maxBy { it.displayAt() }
        val deletedIds = messages.take(9).map { it.id }.toSet()
        val settings = AppSettings(
            clearedBefore = mapOf("ilan" to latest.displayAt()),
            locallyDeletedMessageIds = deletedIds,
            readCursors = mapOf("ilan" to latest.displayAt()),
        )
        val normal = visibleMessages(
            messages = messages,
            clearedBefore = settings.clearedBefore,
            now = now,
            pulledBefore = settings.pulledBefore,
            locallyDeletedIds = settings.locallyDeletedMessageIds,
        ).filter { it.botId == "ilan" }
        assertTrue(normal.size <= 1)

        val history = messagesForBotFeed(
            botId = "ilan",
            allMessages = messages,
            settings = settings,
            databaseHistoryBotId = "ilan",
            sessionDeletedIds = emptySet(),
            now = now,
        )
        assertEquals(12, history.size)
        assertEquals(messages.sortedBy { it.displayAt() }.map { it.id }, history.map { it.id })

        val sessionGone = history.first().id
        val afterSessionDelete = messagesForBotFeed(
            botId = "ilan",
            allMessages = messages,
            settings = settings,
            databaseHistoryBotId = "ilan",
            sessionDeletedIds = setOf(sessionGone),
            now = now,
        )
        assertEquals(11, afterSessionDelete.size)
        assertTrue(afterSessionDelete.none { it.id == sessionGone })

        val analystOnly = messagesForBotFeed(
            botId = "analyst",
            allMessages = messages + analystMessage(),
            settings = settings,
            databaseHistoryBotId = "ilan",
            sessionDeletedIds = emptySet(),
            now = now,
        )
        assertEquals(0, analystOnly.size)
    }

    private fun analystMessage() = ChatMessage(
        id = "a1",
        botId = "analyst",
        botName = "האנליסט",
        publishedAt = now - 2_000,
        content = "other",
    )

    private fun ilanTwelveMessageFixture(): List<ChatMessage> {
        val base = now - 86_400_000
        val times = (0 until 12).map { base + it * 3_600_000L }
        val ids = (1..12).map { "ilan-$it" }
        val futureAt = now + 3600_000
        return ids.mapIndexed { index, id ->
            ChatMessage(
                id = id,
                botId = "ilan",
                botName = "אילן",
                publishedAt = times[index],
                publishAt = when (index) {
                    10, 11 -> futureAt + index
                    else -> null
                },
                content = "הודעה $id",
            )
        }
    }
}