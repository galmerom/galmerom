package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.*
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.1.5: messages moved to «קריאה מאוחרת» never return to the bot feed. */
class BotBekalutV115ReadLaterStatusTest {
    private val hour = 60L * 60 * 1000
    private val now = 1_700_000_000_000L
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun msg(id: String, bot: String = "koreh", age: Long = hour) = ChatMessage(
        id = id,
        botId = bot,
        botName = bot,
        publishedAt = now - age,
        content = "תוכן " + id,
    )

    /** Mirrors BotBekalutViewModel.toggleReadLater: marking records the moved status. */
    private fun moveToReadLater(
        settings: AppSettings,
        later: ReadLaterState,
        message: ChatMessage,
    ): Pair<AppSettings, ReadLaterState> {
        val marked = !later.isReadLaterMarked(message.id)
        val nextLater = toggleReadLater(later, message, now)
        val nextSettings = if (marked) {
            settings.copy(movedToReadLaterMessageIds = settings.movedToReadLaterMessageIds + message.id)
        } else {
            settings
        }
        return nextSettings to nextLater
    }

    private fun feed(messages: List<ChatMessage>, settings: AppSettings, later: ReadLaterState) =
        displayedFeedMessages(messages, settings, later.readLaterIds(), now)

    private fun unread(messages: List<ChatMessage>, settings: AppSettings, later: ReadLaterState): Int {
        val buttons = displayedBotButtons(
            displayed = feed(messages, settings, later),
            allMessages = messages,
            settings = settings,
            databaseHistoryBotId = null,
            sessionDeletedIds = emptySet(),
            now = now,
        )
        return buttons.first { it.id == "koreh" }.unreadCount
    }

    @Test
    fun movingToReadLaterHidesFromFeedAndBadge() {
        val messages = listOf(msg("a"), msg("b"), msg("c"))
        val (settings, later) = moveToReadLater(AppSettings(), ReadLaterState(), messages[0])
        assertEquals(listOf("b", "c"), feed(messages, settings, later).map { it.id })
        assertEquals(2, unread(messages, settings, later))
        assertTrue("a" in settings.movedToReadLaterMessageIds)
        assertTrue(settings.locallyDeletedMessageIds.isEmpty())
    }

    @Test
    fun newMessageFromSameBotDoesNotBringMovedMessagesBack() {
        val before = listOf(msg("a"), msg("b"))
        var (settings, later) = moveToReadLater(AppSettings(), ReadLaterState(), before[0])
        // Still in read later, and after it was removed from read later.
        val afterNew = before + msg("new", age = 0)
        assertEquals(listOf("b", "new"), feed(afterNew, settings, later).map { it.id })
        later = removeReadLater(later, "a")
        val refreshed = afterNew + msg("newer", age = 0)
        assertEquals(listOf("b", "new", "newer"), feed(refreshed, settings, later).map { it.id })
        assertEquals(3, unread(refreshed, settings, later))
        assertFalse(feed(refreshed, settings, later).any { it.id == "a" })
    }

    @Test
    fun removingFromReadLaterDoesNotReturnToFeed() {
        val messages = listOf(msg("a"), msg("b"))
        val (settings, marked) = moveToReadLater(AppSettings(), ReadLaterState(), messages[0])
        val later = removeReadLater(marked, "a")
        assertTrue(later.entries.isEmpty())
        assertEquals(listOf("b"), feed(messages, settings, later).map { it.id })
        assertEquals(1, unread(messages, settings, later))
        assertFalse("a" in settings.locallyDeletedMessageIds)
    }

    @Test
    fun unmarkToggleInsideReadLaterDoesNotReturnToFeed() {
        val messages = listOf(msg("a"), msg("b"))
        val (settings, marked) = moveToReadLater(AppSettings(), ReadLaterState(), messages[0])
        val (afterSettings, later) = moveToReadLater(settings, marked, messages[0])
        assertTrue(later.entries.isEmpty())
        assertEquals(listOf("b"), feed(messages, afterSettings, later).map { it.id })
    }

    @Test
    fun clearingReadLaterDoesNotReturnToFeed() {
        val messages = listOf(msg("a"), msg("b"), msg("c", bot = "groki"))
        var settings = AppSettings()
        var later = ReadLaterState()
        moveToReadLater(settings, later, messages[0]).also { settings = it.first; later = it.second }
        moveToReadLater(settings, later, messages[2]).also { settings = it.first; later = it.second }
        // clearReadLaterFeed records every queued id before clearing.
        settings = settings.copy(movedToReadLaterMessageIds = settings.movedToReadLaterMessageIds + later.readLaterIds())
        later = clearReadLater()
        assertEquals(listOf("b"), feed(messages, settings, later).map { it.id })
        assertTrue(settings.locallyDeletedMessageIds.isEmpty())
    }

    @Test
    fun expiredReadLaterEntryStaysOutOfFeed() {
        val messages = listOf(msg("a"), msg("b"))
        val settings = AppSettings(movedToReadLaterMessageIds = setOf("a"))
        val later = pruneExpiredReadLater(
            ReadLaterState(entries = listOf(ReadLaterEntry(messages[0], markedAt = now - READ_LATER_EXPIRY_MS - 1))),
            now,
        )
        assertTrue(later.entries.isEmpty())
        assertEquals(listOf("b"), feed(messages, settings, later).map { it.id })
    }

    @Test
    fun persistenceReloadKeepsMovedStatusSeparateFromDeleted() {
        val settings = AppSettings(
            locallyDeletedMessageIds = setOf("deleted"),
            movedToReadLaterMessageIds = setOf("moved"),
        )
        val restored = json.decodeFromString<AppSettings>(json.encodeToString(settings)).sanitized()
        assertEquals(setOf("deleted"), restored.locallyDeletedMessageIds)
        assertEquals(setOf("moved"), restored.movedToReadLaterMessageIds)

        // Settings saved before 1.1.5 have no moved set: it loads empty.
        val legacy = json.decodeFromString<AppSettings>("""{"locallyDeletedMessageIds":["deleted"]}""").sanitized()
        assertEquals(setOf("deleted"), legacy.locallyDeletedMessageIds)
        assertTrue(legacy.movedToReadLaterMessageIds.isEmpty())

        val messages = listOf(msg("deleted"), msg("moved"), msg("kept"))
        assertEquals(listOf("kept"), feed(messages, restored, ReadLaterState()).map { it.id })
    }

    @Test
    fun movedMessagesAreNotCountedForBotSwitching() {
        val messages = listOf(msg("a"), msg("g", bot = "groki"))
        val settings = AppSettings(
            botOrder = listOf("koreh", "groki"),
            movedToReadLaterMessageIds = setOf("a"),
        )
        val resolved = resolveDisplayedBot(
            currentBotId = "koreh",
            messages = messages,
            settings = settings,
            readLaterIds = emptySet(),
            now = now,
        )
        assertEquals("groki", resolved)
    }
}
