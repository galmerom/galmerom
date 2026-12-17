package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.AppSettings
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.DISPLAY_WINDOW_MS
import com.galmerom.botbekalut.domain.applyPullUnreadFromDatabase
import com.galmerom.botbekalut.domain.displayAt
import com.galmerom.botbekalut.domain.mergeRetainedPulledMessages
import com.galmerom.botbekalut.domain.prepareMessages
import com.galmerom.botbekalut.domain.visibleMessages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PullFeedTest {
    private val now = 1_700_000_000_000L

    @Test
    fun pullExcludesLocallyDeletedAndLowersCursors() {
        val hidden = msg("old", "ilan", now - 5_000)
        val fresh = msg("new", "ilan", now - 2_000)
        val deleted = msg("gone", "ilan", now - 3_000)
        val settings = AppSettings(
            readCursors = mapOf("ilan" to now - 10_000),
            clearedBefore = mapOf("ilan" to now - 4_000),
            locallyDeletedMessageIds = setOf("gone"),
        )
        val result = applyPullUnreadFromDatabase(
            existingMessages = listOf(fresh),
            fetched = listOf(hidden, fresh, deleted),
            settings = settings,
            now = now,
        )
        assertEquals(1, result.pulledCount)
        val visibleAfter = visibleMessages(
            result.mergedMessages,
            result.clearedBefore,
            now,
            settings.pulledBefore,
            locallyDeletedIds = settings.locallyDeletedMessageIds,
        )
        assertTrue(visibleAfter.any { it.id == "new" })
        assertTrue(visibleAfter.any { it.id == "old" })
        assertTrue(result.clearedBefore["ilan"]!! < hidden.displayAt())
        assertTrue((result.readCursors["ilan"] ?: 0L) <= (settings.readCursors["ilan"] ?: 0L))
    }

    @Test
    fun pullNeverRaisesCursors() {
        val alreadyLow = now - 50_000
        val older = msg("a", "ilan", now - 10_000)
        val settings = AppSettings(
            readCursors = mapOf("ilan" to alreadyLow),
            clearedBefore = mapOf("ilan" to alreadyLow),
        )
        val result = applyPullUnreadFromDatabase(
            existingMessages = emptyList(),
            fetched = listOf(older),
            settings = settings,
            now = now,
        )
        assertEquals(alreadyLow, result.readCursors["ilan"])
        assertEquals(alreadyLow, result.clearedBefore["ilan"])
    }

    @Test
    fun pullAcrossMultipleBots() {
        val m1 = msg("a", "ilan", now - 5_000)
        val m2 = msg("b", "groki", now - 6_000)
        val settings = AppSettings(
            readCursors = mapOf("ilan" to now - 10_000, "groki" to now - 10_000),
            clearedBefore = mapOf("ilan" to now - 1_000, "groki" to now - 1_000),
        )
        val result = applyPullUnreadFromDatabase(emptyList(), listOf(m1, m2), settings, now)
        assertEquals(2, result.pulledCount)
        assertTrue(result.clearedBefore["ilan"]!! < m1.displayAt())
        assertTrue(result.clearedBefore["groki"]!! < m2.displayAt())
    }

    @Test
    fun refreshRetainsThirtyHourUnreadPulledMessage() {
        val recent = msg("recent", "ilan", now - 2_000)
        val pulledOld = msg("old-unread", "ilan", now - 30L * 60 * 60 * 1000)
        val settings = AppSettings(
            readCursors = mapOf("ilan" to now - 40L * 60 * 60 * 1000),
            clearedBefore = mapOf("ilan" to (pulledOld.displayAt() - 1)),
        )
        val afterPull = applyPullUnreadFromDatabase(listOf(recent), listOf(recent, pulledOld), settings, now)
        val refreshedOnly24h = prepareMessages(listOf(recent), now)
        val afterRefresh = mergeRetainedPulledMessages(
            refreshedOnly24h,
            afterPull.mergedMessages,
            settings.copy(
                clearedBefore = afterPull.clearedBefore,
                readCursors = afterPull.readCursors,
            ),
            now,
        )
        assertTrue(afterRefresh.any { it.id == "old-unread" })
        val visible = visibleMessages(
            afterRefresh,
            afterPull.clearedBefore,
            now,
            settings.pulledBefore,
            locallyDeletedIds = settings.locallyDeletedMessageIds,
        )
        assertTrue(visible.any { it.id == "old-unread" })
        val readSettings = settings.copy(
            clearedBefore = afterPull.clearedBefore,
            readCursors = mapOf("ilan" to now),
        )
        val afterRead = mergeRetainedPulledMessages(refreshedOnly24h, afterPull.mergedMessages, readSettings, now)
        assertTrue(afterRead.none { it.id == "old-unread" })
        assertTrue(pulledOld.publishedAt <= now - DISPLAY_WINDOW_MS)
    }

    @Test
    fun alreadyVisibleReadMessagesDoNotIncreasePullCount() {
        val visible = msg("v", "ilan", now - 1_000)
        val settings = AppSettings(
            readCursors = mapOf("ilan" to now - 2_000),
            clearedBefore = emptyMap(),
        )
        val existing = listOf(visible)
        val result = applyPullUnreadFromDatabase(existing, listOf(visible), settings, now)
        assertEquals(0, result.pulledCount)
    }

    private fun msg(id: String, botId: String, publishedAt: Long) = ChatMessage(
        id = id,
        botId = botId,
        botName = botId,
        publishedAt = publishedAt,
        content = "x",
    )
}