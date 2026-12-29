package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotBekalutV113FeedAndFeedbackTest {
    private val hour = 60L * 60 * 1000
    private val now = 1_700_000_000_000L
    private val settings = AppSettings(botOrder = listOf("ilan", "analyst", "ayelet", "groki"))

    private fun msg(id: String, bot: String, age: Long = hour) = ChatMessage(
        id = id,
        botId = bot,
        botName = bot,
        publishedAt = now - age,
        content = "תוכן",
    )

    private fun state(
        messages: List<ChatMessage>,
        settings: AppSettings = this.settings,
        later: Set<String> = emptySet(),
        time: Long = now,
    ) = UiState(
        messages = messages,
        settings = settings,
        readLater = ReadLaterState(
            entries = messages.filter { it.id in later }.map { ReadLaterEntry(it, now) },
        ),
        feedNow = time,
    )

    private fun resolve(s: UiState, current: String?, manual: Boolean = false): String? =
        resolveDisplayedBot(
            currentBotId = current,
            messages = s.messages,
            settings = s.settings,
            readLaterIds = s.readLater.readLaterIds(),
            now = s.feedNow,
            databaseHistoryBotId = s.databaseHistoryBotId,
            sessionDeletedIds = s.databaseHistorySessionDeletedIds,
            pulledOlderIds = s.pulledOlderMessageIds,
            allowEmptyCurrent = manual,
        )

    @Test
    fun clearingLastVisibleMessagesSwitchesToNextBot() {
        val messages = listOf(
            msg("a", "ilan"),
            msg("b", "analyst", 30 * hour),
            msg("c", "ayelet"),
            msg("d", "groki"),
        )
        val cleared = settings.copy(clearedBefore = mapOf("ilan" to now - hour))
        val s = state(messages, cleared)
        assertEquals("ayelet", resolve(s, "ilan"))
        assertEquals("ilan", resolve(state(messages), "ilan"))
    }

    @Test
    fun deletingLastMessageWrapsAroundAndSkipsHiddenMessages() {
        val messages = listOf(
            msg("a", "ilan"),
            msg("b", "analyst"),
            msg("c", "groki"),
        )
        val deleted = settings.copy(locallyDeletedMessageIds = setOf("c"))
        assertEquals("ilan", resolve(state(messages, deleted), "groki"))
        assertEquals("analyst", resolve(state(messages, deleted, later = setOf("a")), "groki"))
    }

    @Test
    fun switchesToBotWithReadMessagesAndStaysWhenCurrentHasMessages() {
        val messages = listOf(msg("a", "ilan"), msg("b", "groki"))
        val read = settings.copy(readCursors = mapOf("groki" to now))
        val s = state(messages, read)
        assertEquals("groki", resolve(s, "analyst"))
        assertEquals("groki", resolve(s, "groki"))
        assertEquals(0, s.displayedButtons().first { it.id == "groki" }.unreadCount)
        assertEquals(1, s.displayedButtons().first { it.id == "groki" }.visibleCount)
    }

    @Test
    fun allBotsEmptyLeavesCurrentBotAndNoTarget() {
        val messages = listOf(
            msg("a", "ilan", 25 * hour),
            msg("b", "analyst"),
            msg("c", "groki"),
        )
        val s = state(
            messages,
            settings.copy(locallyDeletedMessageIds = setOf("b")),
            later = setOf("c"),
        )
        assertTrue(s.displayedFeed().isEmpty())
        assertTrue(s.displayedButtons().isEmpty())
        assertNull(nextBotWithVisibleMessages("groki", settings.botOrder, s.displayedButtons()))
        assertEquals("groki", resolve(s, "groki"))
        assertNull(resolve(state(emptyList()), null))
    }

    @Test
    fun initialSelectionAndManualEmptyOrHistorySelection() {
        val s = state(listOf(msg("a", "ilan"), msg("b", "ayelet")))
        assertEquals("ilan", resolve(s, null))
        assertEquals("ilan", resolve(s, "unknown"))
        assertEquals("analyst", resolve(s, "analyst", manual = true))
        val history = s.copy(databaseHistoryBotId = "groki")
        assertEquals("groki", resolve(history, "groki"))
    }

    @Test
    fun badgeIsZeroWhenOnlyOlderThan24Hours() {
        val messages = listOf(
            msg("old", "groki", 25 * hour),
            msg("boundary", "groki", DISPLAY_WINDOW_MS),
        )
        val s = state(messages)
        assertEquals(0, s.displayedButtons().firstOrNull { it.id == "groki" }?.unreadCount ?: 0)
        assertTrue(s.displayedFeed().isEmpty())
    }

    @Test
    fun badgesUseExactlyTheDisplayedMessages() {
        val messages = listOf(
            msg("read", "groki", 5 * hour),
            msg("visible1", "groki", 3 * hour),
            msg("visible2", "groki", 2 * hour),
            msg("later", "groki", hour),
            msg("deleted", "groki", hour),
            msg("old", "groki", 26 * hour),
            msg("future", "groki", hour).copy(publishAt = now + hour),
            msg("cleared", "ilan", 4 * hour),
        )
        val cfg = settings.copy(
            readCursors = mapOf("groki" to now - 4 * hour),
            locallyDeletedMessageIds = setOf("deleted"),
            clearedBefore = mapOf("ilan" to now - 4 * hour),
        )
        val s = state(messages, cfg, later = setOf("later"))
        assertEquals(listOf("read", "visible1", "visible2"), s.displayedFeed().map { it.id })
        val button = s.displayedButtons().single()
        assertEquals("groki", button.id)
        assertEquals(2, button.unreadCount)
        assertEquals(3, button.visibleCount)
        assertTrue(button.hasUnread)

        val laterOnly = state(listOf(msg("x", "groki"), msg("y", "ilan")), later = setOf("x"))
        assertEquals(0, laterOnly.displayedButtons().firstOrNull { it.id == "groki" }?.unreadCount ?: 0)
        assertEquals(listOf("ilan"), laterOnly.displayedButtons().map { it.id })
    }

    @Test
    fun expirationUpdatesDisplayAndBadgeTogether() {
        val messages = listOf(msg("a", "ilan", 23 * hour), msg("b", "groki", hour))
        assertEquals(2, state(messages).displayedButtons().sumOf { it.unreadCount })
        val expired = state(messages, time = now + hour)
        assertEquals(listOf("b"), expired.displayedFeed().map { it.id })
        assertEquals(1, expired.displayedButtons().single().unreadCount)
        assertEquals("groki", resolve(expired, "ilan"))
    }

    @Test
    fun explicitPullAndFullHistoryRemainVisibleAndCounted() {
        val old = msg("old", "groki", 30 * hour)
        val veryOld = msg("older", "groki", 50 * hour)
        val pulled = state(listOf(old, veryOld)).copy(pulledOlderMessageIds = setOf("old", "older"))
        assertEquals(listOf("old"), pulled.displayedFeed().map { it.id })
        assertEquals(1, pulled.displayedButtons().single().unreadCount)
        assertEquals("groki", resolve(pulled, "ilan"))

        val history = state(listOf(old, veryOld, msg("new", "ilan"))).copy(
            databaseHistoryBotId = "groki",
            databaseHistorySessionDeletedIds = setOf("older"),
        )
        assertEquals(
            listOf("old"),
            displayedBotMessages("groki", history.displayedFeed(), history.messages, "groki", setOf("older")).map { it.id },
        )
        assertEquals(1, history.displayedButtons().first { it.id == "groki" }.unreadCount)
        assertFalse(history.displayedFeed().any { it.id == "old" })
    }

    @Test
    fun tokenWatchBoldSectionTitleHasNoFeedbackRow() {
        val content = "**מה עושים (תובנות והמלצות)**\n\n**🔍 לבדיקה: שגרה ראשונה**\n• קפיצה נקייה, בלי חפיפה\n• שינוי אחרון בשגרה: אין שינוי מתועד\n\n**👀 לעקוב, לא תקלה: שגרה שנייה**\n• עלייה צפויה משינוי מתועד\n• אין קפיצה אמיתית בצעדים."
        val unfiltered = splitNewsItems(parseMarkdown(content))
        assertEquals(3, unfiltered.size)
        val layout = markdownFeedbackLayout(content)
        assertEquals(FeedbackLayoutKind.PerItem, layout.kind)
        assertEquals(listOf("item_1", "item_2"), layout.items.map { it.itemKey })
        assertTrue(layout.items[0].text.contains("לבדיקה"))
        assertTrue(layout.items[1].text.contains("לעקוב"))
        assertFalse(layout.items.any { it.text.contains("מה עושים") })

        val segments = splitByVideoMarkers(content, videoCount = 0, imageCount = 0)
        val rows = feedbackRowsForSegments(content, segments, layout)
        assertEquals(listOf("item_1", "item_2"), rows.map { it.item.itemKey })
    }

    @Test
    fun boldTitleFollowedByBodyInSameParagraphKeepsFeedback() {
        val content = listOf("**כותרת ראשונה**", "גוף ההודעה", "", "**כותרת שנייה**", "גוף נוסף").joinToString("\n")
        val layout = markdownFeedbackLayout(content)
        assertEquals(FeedbackLayoutKind.PerItem, layout.kind)
        assertEquals(listOf("item_0", "item_1"), layout.items.map { it.itemKey })
    }

    @Test
    fun trailingAndMixedTitleOnlyItemsAreRemovedWithoutChangingKeys() {
        val content = listOf("## כותרת", "", "**סעיף ריק**", "", "**סעיף עם תוכן**", "", "פסקת תוכן", "", "**סעיף אחרון ריק**").joinToString("\n")
        val layout = markdownFeedbackLayout(content)
        assertEquals(FeedbackLayoutKind.PerItem, layout.kind)
        assertEquals(listOf("item_2"), layout.items.map { it.itemKey })

        val empty = markdownFeedbackLayout(listOf("**כותרת אחת**", "", "**כותרת שתיים**").joinToString("\n"))
        assertEquals(FeedbackLayoutKind.WholeMessage, empty.kind)
        assertTrue(empty.items.isEmpty())
    }
}
