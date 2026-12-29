package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.BotButton
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.ChatRow
import com.galmerom.botbekalut.domain.READ_LATER_EXPIRY_MS
import com.galmerom.botbekalut.domain.ReadLaterEntry
import com.galmerom.botbekalut.domain.ReadLaterState
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SearchSource
import com.galmerom.botbekalut.domain.buildChatRows
import com.galmerom.botbekalut.domain.buildSearchDocuments
import com.galmerom.botbekalut.domain.chatBotButtons
import com.galmerom.botbekalut.domain.dayDividerLabel
import com.galmerom.botbekalut.domain.formatDay
import com.galmerom.botbekalut.domain.hideReadLaterFromFeed
import com.galmerom.botbekalut.domain.isReadLaterExpired
import com.galmerom.botbekalut.domain.isReadLaterLastDay
import com.galmerom.botbekalut.domain.notificationsOn
import com.galmerom.botbekalut.domain.pruneExpiredReadLater
import com.galmerom.botbekalut.domain.readLaterRemainingDays
import com.galmerom.botbekalut.domain.readLaterRemainingLabel
import com.galmerom.botbekalut.domain.savedBotCounts
import com.galmerom.botbekalut.domain.savedForBot
import com.galmerom.botbekalut.domain.searchAll
import com.galmerom.botbekalut.domain.searchDocuments
import com.galmerom.botbekalut.domain.searchHighlightRanges
import com.galmerom.botbekalut.domain.unreadCountFor
import com.galmerom.botbekalut.domain.visibleBots
import com.galmerom.botbekalut.domain.withNotificationsOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.io.path.readText

/**
 * 1.1.0 part 1 (task 104), domain logic: 7-day «קריאה מאוחרת» expiry and
 * remaining-days labels, hiding marked messages from the feed, unread counts
 * in bot buttons, the day-divider label, search highlight ranges and bot
 * filter, «שמורים» filter counts, and the «התראות» switch mapping.
 */
class BotBekalutV110Part1Test {
    private val dayMs = 24L * 60 * 60 * 1000
    private val now = 1_700_000_000_000L

    // ---- Read later: 7-day expiry ----

    @Test
    fun readLaterExpiryIsSevenDays() {
        assertEquals(7L * dayMs, READ_LATER_EXPIRY_MS)
        val markedAt = now
        assertFalse(isReadLaterExpired(markedAt, markedAt + 7 * dayMs - 1))
        assertTrue(isReadLaterExpired(markedAt, markedAt + 7 * dayMs))
        assertTrue(isReadLaterExpired(markedAt, markedAt + 7 * dayMs + 1))
        // A future mark time (clock skew) is not expired.
        assertFalse(isReadLaterExpired(markedAt + dayMs, markedAt))
    }

    @Test
    fun pruneExpiredReadLaterKeepsJustUnderSevenDaysAndDropsAtSeven() {
        val fresh = ReadLaterEntry(msg("fresh", "ilan", now), markedAt = now - 7 * dayMs + 1)
        val atBoundary = ReadLaterEntry(msg("edge", "ilan", now), markedAt = now - 7 * dayMs)
        val old = ReadLaterEntry(msg("old", "analyst", now), markedAt = now - 30 * dayMs)
        val state = ReadLaterState(entries = listOf(old, fresh, atBoundary))
        val pruned = pruneExpiredReadLater(state, now)
        assertEquals(listOf("fresh"), pruned.entries.map { it.message.id })
        // Nothing expired: the state comes back unchanged.
        assertEquals(pruned, pruneExpiredReadLater(pruned, now))
        assertEquals(ReadLaterState(), pruneExpiredReadLater(ReadLaterState(), now))
    }

    @Test
    fun pruneExpiredReadLaterKeepsLegacyZeroMarkedAtAndClearsExpiredAnchor() {
        val legacy = ReadLaterEntry(msg("legacy", "ilan", now), markedAt = 0L)
        val expired = ReadLaterEntry(msg("gone", "ilan", now), markedAt = now - 8 * dayMs)
        val state = ReadLaterState(
            entries = listOf(legacy, expired),
            anchorMessageId = "gone",
            anchorOffset = 240,
        )
        val pruned = pruneExpiredReadLater(state, now)
        // Legacy entries (markedAt == 0) never expire.
        assertEquals(listOf("legacy"), pruned.entries.map { it.message.id })
        assertFalse(isReadLaterExpired(0L, now))
        // The anchor pointed at the expired entry, so it is cleared.
        assertEquals("", pruned.anchorMessageId)
        assertEquals(0, pruned.anchorOffset)
        // An anchor on a surviving entry is kept.
        val anchored = pruneExpiredReadLater(state.copy(anchorMessageId = "legacy"), now)
        assertEquals("legacy", anchored.anchorMessageId)
        assertEquals(240, anchored.anchorOffset)
    }

    @Test
    fun readLaterRemainingDaysRoundsUp() {
        val markedAt = now
        assertEquals(7, readLaterRemainingDays(markedAt, markedAt))
        assertEquals(7, readLaterRemainingDays(markedAt, markedAt + 1))
        assertEquals(6, readLaterRemainingDays(markedAt, markedAt + dayMs))
        // Just past 5 days elapsed: a little under 2 days left, rounded up to 2.
        assertEquals(2, readLaterRemainingDays(markedAt, markedAt + 5 * dayMs + 1))
        assertEquals(1, readLaterRemainingDays(markedAt, markedAt + 6 * dayMs))
        assertEquals(1, readLaterRemainingDays(markedAt, markedAt + 7 * dayMs - 1))
        assertEquals(0, readLaterRemainingDays(markedAt, markedAt + 7 * dayMs))
        assertEquals(0, readLaterRemainingDays(markedAt, markedAt + 30 * dayMs))
        // Legacy and future marks report the full window.
        assertEquals(7, readLaterRemainingDays(0L, now))
        assertEquals(7, readLaterRemainingDays(markedAt + 3 * dayMs, markedAt))
        // The entry overload agrees.
        val entry = ReadLaterEntry(msg("a", "ilan", now), markedAt = markedAt)
        assertEquals(1, readLaterRemainingDays(entry, markedAt + 6 * dayMs))
    }

    @Test
    fun readLaterRemainingLabelIncludingLastDay() {
        val markedAt = now
        assertEquals("נותרו 7 ימים", readLaterRemainingLabel(markedAt, markedAt))
        assertEquals("נותרו 3 ימים", readLaterRemainingLabel(markedAt, markedAt + 4 * dayMs))
        assertEquals("נותר יום אחד", readLaterRemainingLabel(markedAt, markedAt + 6 * dayMs))
        assertEquals("נותר יום אחד", readLaterRemainingLabel(markedAt, markedAt + 7 * dayMs - 1))
        assertEquals("נותרו 0 ימים", readLaterRemainingLabel(markedAt, markedAt + 7 * dayMs))
        assertTrue(isReadLaterLastDay(markedAt, markedAt + 6 * dayMs))
        assertTrue(isReadLaterLastDay(markedAt, markedAt + 7 * dayMs - 1))
        assertFalse(isReadLaterLastDay(markedAt, markedAt + 5 * dayMs))
        assertFalse(isReadLaterLastDay(markedAt, markedAt + 7 * dayMs))
        val entry = ReadLaterEntry(msg("a", "ilan", now), markedAt = markedAt)
        assertEquals("נותר יום אחד", readLaterRemainingLabel(entry, markedAt + 6 * dayMs))
        assertTrue(isReadLaterLastDay(entry, markedAt + 6 * dayMs))
    }

    @Test
    fun hideReadLaterFromFeedHidesOnlyMarkedMessages() {
        val feed = listOf(
            msg("a", "ilan", now),
            msg("b", "ilan", now + 1),
            msg("", "ilan", now + 2),
            msg("c", "analyst", now + 3),
        )
        val state = ReadLaterState(
            entries = listOf(
                ReadLaterEntry(feed[1], markedAt = now),
                ReadLaterEntry(msg("elsewhere", "groki", now), markedAt = now),
            ),
        )
        // Only the marked card leaves the feed; order is kept and a blank id
        // is never hidden.
        assertEquals(listOf("a", "", "c"), hideReadLaterFromFeed(feed, state).map { it.id })
        assertEquals(feed, hideReadLaterFromFeed(feed, ReadLaterState()))
        assertTrue(hideReadLaterFromFeed(emptyList(), state).isEmpty())
    }

    @Test
    fun expiredReadLaterEntryNoLongerHidesItsMessageAfterPrune() {
        val message = msg("a", "ilan", now)
        val state = ReadLaterState(
            entries = listOf(ReadLaterEntry(message, markedAt = now - 7 * dayMs)),
        )
        assertTrue(hideReadLaterFromFeed(listOf(message), state).isEmpty())
        val pruned = pruneExpiredReadLater(state, now)
        assertEquals(listOf("a"), hideReadLaterFromFeed(listOf(message), pruned).map { it.id })
    }

    // ---- Unread counts in bot buttons ----

    @Test
    fun unreadCountForUsesDisplayAtAgainstCursor() {
        val messages = listOf(
            msg("a", "ilan", 100L).copy(publishAt = 500L),
            msg("b", "ilan", 900L).copy(publishAt = 200L),
            msg("c", "ilan", 300L),
        )
        assertEquals(1, unreadCountFor(messages, cursor = 400L))
        // Exactly at the cursor is read, not unread.
        assertEquals(0, unreadCountFor(messages, cursor = 500L))
        assertEquals(3, unreadCountFor(messages, cursor = 0L))
        assertEquals(0, unreadCountFor(emptyList(), cursor = 0L))
    }

    @Test
    fun visibleBotsFillUnreadCountAndKeepHasUnread() {
        val messages = listOf(
            msg("i1", "ilan", now - 3_000),
            msg("i2", "ilan", now - 2_000),
            msg("a1", "analyst", now - 1_000),
            msg("a2", "analyst", now - 500),
            msg("g1", "groki", now - 400),
        )
        val bots = visibleBots(
            messages,
            listOf("ilan", "analyst", "groki"),
            readCursors = mapOf("ilan" to now - 2_500, "groki" to now),
            now = now,
        )
        assertEquals(1, bots.first { it.id == "ilan" }.unreadCount)
        assertTrue(bots.first { it.id == "ilan" }.hasUnread)
        assertEquals(2, bots.first { it.id == "analyst" }.unreadCount)
        assertTrue(bots.first { it.id == "analyst" }.hasUnread)
        assertEquals(0, bots.first { it.id == "groki" }.unreadCount)
        assertFalse(bots.first { it.id == "groki" }.hasUnread)
        // The count defaults to 0 for buttons built without one (no badge).
        assertEquals(0, BotButton("x", "x", 0, hasUnread = false).unreadCount)
    }

    @Test
    fun chatBotButtonsFillUnreadCountForHistoryBotToo() {
        val feed = listOf(msg("i1", "ilan", now - 1_000))
        val all = feed + listOf(
            msg("k1", "koreh", now - 900, botName = "קורא"),
            msg("k2", "koreh", now - 800, botName = "קורא"),
            msg("k3", "koreh", now - 700, botName = "קורא"),
        )
        val buttons = chatBotButtons(
            feedMessages = feed,
            allMessages = all,
            order = listOf("ilan", "koreh"),
            readCursors = mapOf("koreh" to now - 850),
            databaseHistoryBotId = "koreh",
            now = now,
        )
        assertEquals(1, buttons.first { it.id == "ilan" }.unreadCount)
        val history = buttons.first { it.id == "koreh" }
        assertEquals(2, history.unreadCount)
        assertTrue(history.hasUnread)
    }

    // ---- Day divider label ----

    @Test
    fun dayDividerLabelForToday() {
        val morning = epochUtc(2026, 12, 28, hour = 10)
        val evening = epochUtc(2026, 12, 28, hour = 21)
        assertEquals("היום · 28.12", dayDividerLabel(morning, evening, ZoneOffset.UTC))
        // Day and month are zero-padded (dd.MM).
        val january = epochUtc(2027, 1, 5, hour = 9)
        assertEquals("היום · 05.01", dayDividerLabel(january, january, ZoneOffset.UTC))
    }

    @Test
    fun dayDividerLabelForOtherDaysKeepsExistingDayLabel() {
        val yesterday = epochUtc(2026, 12, 27, hour = 10)
        val today = epochUtc(2026, 12, 28, hour = 10)
        assertEquals(
            formatDay(yesterday, ZoneOffset.UTC) + " · 27.12",
            dayDividerLabel(yesterday, today, ZoneOffset.UTC),
        )
        assertFalse(dayDividerLabel(yesterday, today, ZoneOffset.UTC).startsWith("היום"))
        // A future day is not «היום» either.
        val tomorrow = epochUtc(2026, 12, 29, hour = 10)
        assertEquals(
            formatDay(tomorrow, ZoneOffset.UTC) + " · 29.12",
            dayDividerLabel(tomorrow, today, ZoneOffset.UTC),
        )
    }

    @Test
    fun dayDividerLabelUsesTheGivenZone() {
        // 23:30 UTC on the 28th is already the 29th in Israel; «now» an hour
        // later is the 29th in both zones.
        val lateUtc = epochUtc(2026, 12, 28, hour = 23) + 30 * 60 * 1000L
        val afterMidnightUtc = epochUtc(2026, 12, 29, hour = 0) + 30 * 60 * 1000L
        val israel = ZoneId.of("Asia/Jerusalem")
        assertEquals("היום · 29.12", dayDividerLabel(lateUtc, afterMidnightUtc, israel))
        assertFalse(dayDividerLabel(lateUtc, afterMidnightUtc, ZoneOffset.UTC).startsWith("היום"))
    }

    @Test
    fun buildChatRowsDayLabelIsTheDividerPillText() {
        val yesterday = epochUtc(2026, 12, 27, hour = 10)
        val today = epochUtc(2026, 12, 28, hour = 10)
        val rows = buildChatRows(
            listOf(msg("a", "ilan", yesterday), msg("b", "ilan", today)),
            ZoneOffset.UTC,
            includeRoutineHeaders = false,
            now = epochUtc(2026, 12, 28, hour = 12),
        )
        assertEquals(
            listOf(formatDay(yesterday, ZoneOffset.UTC) + " · 27.12", "היום · 28.12"),
            rows.filterIsInstance<ChatRow.Day>().map { it.label },
        )
    }

    // ---- Search highlight ranges and bot filter ----

    @Test
    fun searchHighlightRangesFindsEveryCaseInsensitiveMatch() {
        val text = "Nvidia nvidia NVIDIA"
        val ranges = searchHighlightRanges(text, "nvidia")
        assertEquals(listOf(0..5, 7..12, 14..19), ranges)
        assertEquals(
            listOf("Nvidia", "nvidia", "NVIDIA"),
            ranges.map { text.substring(it) },
        )
        val hebrew = "שלום עולם, שלום שוב"
        assertEquals(listOf(0..3, 11..14), searchHighlightRanges(hebrew, "שלום"))
    }

    @Test
    fun searchHighlightRangesEdgeCases() {
        assertTrue(searchHighlightRanges("טקסט", "").isEmpty())
        assertTrue(searchHighlightRanges("טקסט", "   ").isEmpty())
        assertTrue(searchHighlightRanges("", "מילה").isEmpty())
        assertTrue(searchHighlightRanges("טקסט", "לא קיים").isEmpty())
        // The query is trimmed, like the search itself.
        assertEquals(listOf(0..3), searchHighlightRanges("שלום עולם", "  שלום "))
        // Adjacent matches are all found; overlapping ones are not double-counted.
        assertEquals(listOf(0..1, 2..3), searchHighlightRanges("abab", "ab"))
        assertEquals(listOf(0..1), searchHighlightRanges("aaa", "aa"))
    }

    @Test
    fun searchBotIdFilterRestrictsToOneBotAcrossSources() {
        val feed = listOf(
            msg("m1", "ilan", 100L, content = "מילה משותפת בפיד"),
            msg("m2", "analyst", 200L, content = "מילה משותפת בפיד"),
        )
        val saved = listOf(savedSnippet("s1", "analyst", snippet = "מילה משותפת בשמורים"))
        val readLater = ReadLaterState(
            entries = listOf(
                ReadLaterEntry(msg("m3", "ilan", 150L, content = "מילה משותפת מאוחר"), markedAt = 1L),
            ),
        )
        // No filter (the default) is the old behavior: every source, every bot.
        assertEquals(4, searchAll("משותפת", feed, saved, readLater).size)
        val ilanOnly = searchAll("משותפת", feed, saved, readLater, botIdFilter = "ilan")
        assertEquals(2, ilanOnly.size)
        assertTrue(ilanOnly.all { it.botId == "ilan" })
        assertEquals(
            setOf(SearchSource.Feed, SearchSource.ReadLater),
            ilanOnly.map { it.source }.toSet(),
        )
        // Bot and source filters combine.
        assertEquals(
            1,
            searchAll(
                "משותפת", feed, saved, readLater,
                sourceFilter = SearchSource.Saved, botIdFilter = "analyst",
            ).size,
        )
        assertTrue(
            searchAll(
                "משותפת", feed, saved, readLater,
                sourceFilter = SearchSource.Saved, botIdFilter = "ilan",
            ).isEmpty(),
        )
        // Blank means every bot; an unknown bot matches nothing.
        assertEquals(4, searchAll("משותפת", feed, saved, readLater, botIdFilter = "  ").size)
        assertTrue(searchAll("משותפת", feed, saved, readLater, botIdFilter = "groki").isEmpty())
        // searchDocuments takes the same filter.
        val documents = buildSearchDocuments(feed, saved, readLater)
        assertEquals(2, searchDocuments(documents, "משותפת", botIdFilter = "analyst").size)
        assertEquals(4, searchDocuments(documents, "משותפת").size)
    }

    // ---- Saved filter counts ----

    @Test
    fun savedBotCountsPerBotInFirstAppearanceOrder() {
        val snippets = listOf(
            savedSnippet("1", "koreh"),
            savedSnippet("2", "ilan"),
            savedSnippet("3", "koreh"),
            savedSnippet("4", "analyst"),
            savedSnippet("5", "koreh"),
            savedSnippet("6", ""),
        )
        val counts = savedBotCounts(snippets)
        assertEquals(mapOf("koreh" to 3, "ilan" to 1, "analyst" to 1), counts)
        assertEquals(listOf("koreh", "ilan", "analyst"), counts.keys.toList())
        assertTrue(savedBotCounts(emptyList()).isEmpty())
    }

    @Test
    fun savedForBotFiltersOneBotOrAll() {
        val snippets = listOf(
            savedSnippet("1", "koreh"),
            savedSnippet("2", "ilan"),
            savedSnippet("3", "koreh"),
        )
        assertEquals(listOf("1", "3"), savedForBot(snippets, "koreh").map { it.id })
        assertEquals(snippets, savedForBot(snippets, null))
        assertEquals(snippets, savedForBot(snippets, "  "))
        assertTrue(savedForBot(snippets, "groki").isEmpty())
    }

    // ---- Notifications switch mapping ----

    @Test
    fun notificationsOnIsTheInverseOfMuted() {
        assertTrue(notificationsOn(emptyList(), "ilan"))
        assertFalse(notificationsOn(listOf("ilan"), "ilan"))
        assertTrue(notificationsOn(listOf("ilan"), "analyst"))
        assertFalse(notificationsOn(listOf("analyst", "ilan"), "ilan"))
    }

    @Test
    fun withNotificationsOnUpdatesTheStoredMutedList() {
        // Turning notifications off mutes the bot (appended once).
        assertEquals(listOf("ilan"), withNotificationsOn(emptyList(), "ilan", on = false))
        assertEquals(
            listOf("analyst", "ilan"),
            withNotificationsOn(listOf("analyst"), "ilan", on = false),
        )
        assertEquals(
            listOf("ilan"),
            withNotificationsOn(listOf("ilan"), "ilan", on = false),
        )
        // Turning them back on unmutes it, keeping the other ids and their order.
        assertEquals(
            listOf("analyst", "groki"),
            withNotificationsOn(listOf("analyst", "ilan", "groki"), "ilan", on = true),
        )
        assertEquals(emptyList<String>(), withNotificationsOn(listOf("ilan"), "ilan", on = true))
        // Already on: nothing changes. Blank bot id: only cleanup happens.
        assertEquals(listOf("analyst"), withNotificationsOn(listOf("analyst"), "ilan", on = true))
        assertEquals(
            listOf("ilan"),
            withNotificationsOn(listOf(" ilan ", "", "ilan"), "  ", on = false),
        )
        // Round trip through the switch reading.
        val muted = withNotificationsOn(emptyList(), "ilan", on = false)
        assertFalse(notificationsOn(muted, "ilan"))
        assertTrue(notificationsOn(withNotificationsOn(muted, "ilan", on = true), "ilan"))
    }

    // ---- Version ----

    @Test
    fun versionIs110() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 27"))
        assertTrue(gradle.contains("versionName = \"1.1.3\""))
        assertTrue(gradle.contains("keystore.properties"))
    }

    private fun msg(
        id: String,
        botId: String,
        publishedAt: Long,
        content: String = "הודעה $id",
        botName: String = botId,
    ) = ChatMessage(
        id = id,
        botId = botId,
        botName = botName,
        routineId = "routine-$botId",
        routineName = "שגרה",
        publishedAt = publishedAt,
        content = content,
    )

    private fun savedSnippet(id: String, botId: String, snippet: String = "שמור $id") = SavedSnippet(
        id = id,
        snippet = snippet,
        botId = botId,
        botName = botId,
        savedAt = 300L,
        publishedAt = 100L,
        messageId = "msg-$id",
    )

    private fun epochUtc(year: Int, month: Int, day: Int, hour: Int): Long =
        LocalDate.of(year, month, day).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun repoFile(relative: String): String {
        val candidates = listOf(
            Paths.get(relative),
            Paths.get("..", relative),
            Paths.get("bot-bekalut", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }
}
