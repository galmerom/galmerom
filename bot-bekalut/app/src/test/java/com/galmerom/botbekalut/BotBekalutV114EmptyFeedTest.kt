package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.EmptyFeedAction
import com.galmerom.botbekalut.domain.READ_LATER_EXPIRY_MS
import com.galmerom.botbekalut.domain.ReadLaterEntry
import com.galmerom.botbekalut.domain.ReadLaterState
import com.galmerom.botbekalut.domain.activeReadLaterCount
import com.galmerom.botbekalut.domain.emptyFeedAction
import com.galmerom.botbekalut.domain.removeReadLater
import java.nio.file.Paths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BotBekalutV114EmptyFeedTest {
    private val now = 1_700_000_000_000L

    private fun entry(id: String, markedAt: Long) =
        ReadLaterEntry(ChatMessage(id = id, botId = "bot", content = "Message"), markedAt)

    @Test
    fun activeReadLaterItemsOfferReadLater() {
        val state = ReadLaterState(entries = listOf(entry("a", now), entry("b", now - 1_000)))
        val count = activeReadLaterCount(state, now)
        assertEquals(2, count)
        assertEquals(EmptyFeedAction.OpenReadLater, emptyFeedAction(count))
    }

    @Test
    fun emptyReadLaterOffersPullMessages() {
        val count = activeReadLaterCount(ReadLaterState(), now)
        assertEquals(0, count)
        assertEquals(EmptyFeedAction.PullMessages, emptyFeedAction(count))
    }

    @Test
    fun expiredItemsAreNotCountedAndLegacyItemsRemain() {
        val expired = entry("expired", now - READ_LATER_EXPIRY_MS)
        assertEquals(0, activeReadLaterCount(ReadLaterState(entries = listOf(expired)), now))
        assertEquals(
            EmptyFeedAction.PullMessages,
            emptyFeedAction(activeReadLaterCount(ReadLaterState(entries = listOf(expired)), now)),
        )
        val state = ReadLaterState(
            entries = listOf(
                expired,
                entry("legacy", 0L),
                entry("almost", now - READ_LATER_EXPIRY_MS + 1),
            ),
        )
        assertEquals(2, activeReadLaterCount(state, now))
        assertEquals(1, activeReadLaterCount(state, now + 1))
    }

    @Test
    fun removingLastReadLaterItemReturnsToPullMessages() {
        val state = ReadLaterState(entries = listOf(entry("a", now)))
        val remaining = removeReadLater(state, "a")
        assertEquals(
            EmptyFeedAction.PullMessages,
            emptyFeedAction(activeReadLaterCount(remaining, now)),
        )
    }

    @Test
    fun emptyFeedButtonOpensReadLaterScreen() {
        fun source(name: String): String =
            listOf(
                Paths.get("src/main/java/com/galmerom/botbekalut/ui", name),
                Paths.get("app/src/main/java/com/galmerom/botbekalut/ui", name),
            ).first { it.toFile().isFile }.toFile().readText()

        val chat = source("ChatScreen.kt")
        val empty = chat.substring(chat.indexOf("if (bots.isEmpty())"), chat.indexOf("val initial ="))
        assertTrue(empty.contains("activeReadLaterCount(state.readLater, emptyFeedNow)"))
        assertTrue(empty.contains("onClick = onOpenReadLater"))
        assertTrue(empty.contains("קריאה מאוחרת (\$readLaterCount)"))
        assertTrue(empty.contains("onClick = onPullAllFromDatabase"))
        val app = source("BotBekalutApp.kt")
        val wiring = app.substringAfter("onOpenReadLater = {").substringBefore("},")
        assertTrue(wiring.contains("showReadLater = true"))
        assertTrue(wiring.contains("readLaterFocusId = null"))
    }
}
