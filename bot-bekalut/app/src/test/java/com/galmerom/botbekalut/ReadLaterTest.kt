package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatImage
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.ChatVideo
import com.galmerom.botbekalut.domain.ReadLaterState
import com.galmerom.botbekalut.domain.clearReadLater
import com.galmerom.botbekalut.domain.decodeReadLaterState
import com.galmerom.botbekalut.domain.encodeReadLaterState
import com.galmerom.botbekalut.domain.isReadLaterMarked
import com.galmerom.botbekalut.domain.readLaterMessages
import com.galmerom.botbekalut.domain.removeReadLater
import com.galmerom.botbekalut.domain.toggleReadLater
import com.galmerom.botbekalut.domain.withReadLaterAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadLaterTest {
    private val now = 1_700_000_000_000L

    @Test
    fun markAndUnmarkToggle() {
        val message = msg("a", "ilan", now)
        val marked = toggleReadLater(ReadLaterState(), message, now)
        assertTrue(marked.isReadLaterMarked("a"))
        assertEquals(listOf("a"), readLaterMessages(marked).map { it.id })
        val unmarked = toggleReadLater(marked, message, now + 1)
        assertFalse(unmarked.isReadLaterMarked("a"))
        assertTrue(readLaterMessages(unmarked).isEmpty())
    }

    @Test
    fun combinedFeedFromSeveralBotsIsChronological() {
        var state = ReadLaterState()
        state = toggleReadLater(state, msg("c", "groki", now + 2_000), now)
        state = toggleReadLater(state, msg("a", "ilan", now), now)
        state = toggleReadLater(state, msg("b", "analyst", now + 1_000), now)
        assertEquals(listOf("a", "b", "c"), readLaterMessages(state).map { it.id })
        assertEquals(
            listOf("ilan", "analyst", "groki"),
            readLaterMessages(state).map { it.botId },
        )
    }

    @Test
    fun deleteOneAndClearAll() {
        var state = ReadLaterState()
        state = toggleReadLater(state, msg("a", "ilan", now), now)
        state = toggleReadLater(state, msg("b", "analyst", now + 1_000), now)
        state = toggleReadLater(state, msg("c", "groki", now + 2_000), now)
        val afterDelete = removeReadLater(state, "b")
        assertEquals(listOf("a", "c"), readLaterMessages(afterDelete).map { it.id })
        // Removing an unknown id changes nothing; a removed entry does not return.
        assertEquals(afterDelete, removeReadLater(afterDelete, "b"))
        assertTrue(readLaterMessages(clearReadLater()).isEmpty())
        assertFalse(clearReadLater().isReadLaterMarked("a"))
    }

    @Test
    fun persistenceRoundTripKeepsSnapshotAndAnchor() {
        val message = msg("a", "ilan", now).copy(
            content = "תוכן עם [קישור](https://example.com)",
            images = listOf(ChatImage(url = "https://example.com/p.png", alt = "תמונה")),
            videos = listOf(ChatVideo(url = "https://example.com/v.mp4")),
            extendedBody = "הרחבה",
        )
        var state = toggleReadLater(ReadLaterState(), message, now)
        state = toggleReadLater(state, msg("b", "groki", now + 1_000), now)
        state = withReadLaterAnchor(state, "b", 120)
        val decoded = decodeReadLaterState(encodeReadLaterState(state))
        assertEquals(state, decoded)
        assertEquals("תמונה", decoded.entries[0].message.images[0].alt)
        assertEquals("b", decoded.anchorMessageId)
        assertEquals(120, decoded.anchorOffset)
    }

    @Test
    fun decodeBlankOrGarbageIsEmptyState() {
        assertEquals(ReadLaterState(), decodeReadLaterState(null))
        assertEquals(ReadLaterState(), decodeReadLaterState(""))
        assertEquals(ReadLaterState(), decodeReadLaterState("not json"))
    }

    @Test
    fun removingAnchoredMessageClearsAnchor() {
        var state = toggleReadLater(ReadLaterState(), msg("a", "ilan", now), now)
        state = withReadLaterAnchor(state, "a", 300)
        val removed = removeReadLater(state, "a")
        assertEquals("", removed.anchorMessageId)
        assertEquals(0, removed.anchorOffset)
    }

    @Test
    fun broadcastHeaderIsStrippedInCombinedFeed() {
        val message = msg("a", "ilan", now).copy(
            content = "━━━━━━━━━━━━\n🕐 21:05\nהתוכן עצמו",
        )
        val state = toggleReadLater(ReadLaterState(), message, now)
        assertEquals("התוכן עצמו", readLaterMessages(state).single().content)
    }

    private fun msg(id: String, botId: String, publishedAt: Long) = ChatMessage(
        id = id,
        botId = botId,
        botName = botId,
        routineId = "routine-$botId",
        routineName = "שגרה",
        publishedAt = publishedAt,
        content = "הודעה $id",
    )
}
