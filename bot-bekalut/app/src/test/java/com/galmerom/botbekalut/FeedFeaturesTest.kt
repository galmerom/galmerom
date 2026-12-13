package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.FontSizeId
import com.galmerom.botbekalut.domain.displayAt
import com.galmerom.botbekalut.domain.isPublishAtInFuture
import com.galmerom.botbekalut.domain.releasedClearCursor
import com.galmerom.botbekalut.domain.visibleBots
import com.galmerom.botbekalut.domain.fullHistoryMessages
import com.galmerom.botbekalut.domain.visibleMessages
import com.galmerom.botbekalut.domain.youtubeVideoId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFeaturesTest {
    private val now = 1_700_000_000_000L

    @Test
    fun futurePartsStayHiddenUntilReleasedOrOverridden() {
        val ready = message(publishedAt = now - 1_000, publishAt = now - 1)
        val waiting = message(id = "later", publishedAt = now - 1_000, publishAt = now + 60_000)
        val immediate = message(id = "now", publishedAt = now - 2_000, publishAt = null)
        val shown = visibleMessages(listOf(waiting, ready, immediate), clearedBefore = emptyMap(), now = now)
        assertEquals(listOf("now", "m"), shown.map { it.id })
        val pulled = visibleMessages(
            listOf(waiting, ready),
            clearedBefore = emptyMap(),
            now = now,
            pulledBefore = now,
        )
        assertEquals(listOf("m", "later"), pulled.map { it.id })
    }

    @Test
    fun clearAfterPartOneStillShowsPartTwoWhenItIsReleased() {
        val created = now - 10_000
        val part1 = message(id = "p1", publishedAt = created, publishAt = null)
        val part2 = message(id = "p2", publishedAt = created, publishAt = now + 60_000)
        val cursor = releasedClearCursor(listOf(part1, part2), "ilan", now)
        assertEquals(part1.displayAt(), cursor)
        val cleared = mapOf("ilan" to cursor!!)
        assertTrue(visibleMessages(listOf(part1, part2), cleared, now = now).isEmpty())
        val pulled = visibleMessages(listOf(part1, part2), cleared, now = now, pulledBefore = now)
        assertEquals(listOf("p2"), pulled.map { it.id })
        val later = part2.publishAt!!
        val shown = visibleMessages(listOf(part1, part2), cleared, now = later)
        assertEquals(listOf("p2"), shown.map { it.id })
        assertTrue(shown.single().displayAt() > cursor)
        val buttons = visibleBots(
            messages = shown,
            order = listOf("ilan"),
            readCursors = mapOf("ilan" to cursor),
            now = later,
            applyWindow = false,
        )
        assertTrue(buttons.single().hasUnread)
    }

    @Test
    fun pulledBeforeReleasesAnExistingFuturePart() {
        val waiting = message(id = "later", publishedAt = now - 5_000, publishAt = now + 60_000)
        val shown = visibleMessages(
            listOf(waiting),
            clearedBefore = emptyMap(),
            now = now,
            pulledBefore = now,
        )
        assertEquals(listOf("later"), shown.map { it.id })
        assertEquals(waiting.displayAt(), releasedClearCursor(listOf(waiting), "ilan", now, pulledBefore = now))
    }

    @Test
    fun partCreatedAfterPullStaysHiddenUntilItsPublishAt() {
        val pulledBefore = now
        val createdLater = message(id = "new", publishedAt = now + 1_000, publishAt = now + 120_000)
        val hidden = visibleMessages(
            listOf(createdLater),
            clearedBefore = emptyMap(),
            now = now + 1_000,
            pulledBefore = pulledBefore,
        )
        assertTrue(hidden.isEmpty())
        val released = visibleMessages(
            listOf(createdLater),
            clearedBefore = emptyMap(),
            now = createdLater.publishAt!!,
            pulledBefore = pulledBefore,
        )
        assertEquals(listOf("new"), released.map { it.id })
    }

    @Test
    fun clearedMessagesStayHidden() {
        val old = message(id = "old", publishedAt = now - 5_000)
        val fresh = message(id = "fresh", publishedAt = now - 100)
        val shown = visibleMessages(listOf(old, fresh), clearedBefore = mapOf("ilan" to now - 1_000), now = now)
        assertEquals(listOf("fresh"), shown.map { it.id })
    }

    @Test
    fun youtubeIdsAndNonYoutubeLinks() {
        assertEquals("abc_12", youtubeVideoId("https://www.youtube.com/watch?v=abc_12"))
        assertEquals("xyz", youtubeVideoId("https://youtu.be/xyz"))
        assertEquals("short1", youtubeVideoId("https://www.youtube.com/shorts/short1"))
        assertNull(youtubeVideoId("https://x.com/i/status/1"))
    }

    @Test
    fun futurePublishDataSkipsNotification() {
        assertTrue(isPublishAtInFuture((now + 5_000).toString(), now))
        assertFalse(isPublishAtInFuture((now - 5_000).toString(), now))
        assertFalse(isPublishAtInFuture(null, now))
    }

    @Test
    fun locallyDeletedHiddenInNormalFeedButNotInFullHistory() {
        val deleted = message(id = "gone", publishedAt = now - 1_000)
        val kept = message(id = "stay", publishedAt = now - 500)
        val normal = visibleMessages(
            listOf(deleted, kept),
            clearedBefore = emptyMap(),
            now = now,
            locallyDeletedIds = setOf("gone"),
        )
        assertEquals(listOf("stay"), normal.map { it.id })
        val all = fullHistoryMessages(listOf(deleted, kept))
        assertEquals(listOf("gone", "stay"), all.map { it.id })
        val historyAfterSessionDelete = fullHistoryMessages(listOf(deleted, kept), excludeIds = setOf("gone"))
        assertEquals(listOf("stay"), historyAfterSessionDelete.map { it.id })
    }

    @Test
    fun removedSmallFontMapsToMedium() {
        assertEquals(FontSizeId.Medium, FontSizeId.fromId("small"))
        assertEquals(FontSizeId.Huge, FontSizeId.fromId("huge"))
    }

    private fun message(id: String = "m", publishedAt: Long, publishAt: Long? = null) = ChatMessage(
        id = id,
        botId = "ilan",
        botName = "אילן",
        publishedAt = publishedAt,
        publishAt = publishAt,
        content = "שלום",
    )
}
