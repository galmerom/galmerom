package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.FEEDBACK_RATING_DOWN
import com.galmerom.botbekalut.domain.FEEDBACK_RATING_UP
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.NEWS_ITEM_SELECT_PRESS_MS
import com.galmerom.botbekalut.domain.ReadLaterEntry
import com.galmerom.botbekalut.domain.ReadLaterState
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SearchSource
import com.galmerom.botbekalut.domain.feedbackButtonStates
import com.galmerom.botbekalut.domain.nextFeedbackRating
import com.galmerom.botbekalut.domain.newsItemSelection
import com.galmerom.botbekalut.domain.searchAll
import com.galmerom.botbekalut.domain.searchSnippet
import com.galmerom.botbekalut.domain.selectionAfterItemTap
import com.galmerom.botbekalut.domain.selectionAfterOutsideTap
import com.galmerom.botbekalut.domain.shouldClearSelectionOnBlockTap
import com.galmerom.botbekalut.domain.shouldClearSelectionOnMessageTap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

class BotBekalutV1013Test {

    // (a) Feedback button state/logic

    @Test
    fun feedbackButtonStatesHighlightOnlyTheSelectedThumb() {
        val none = feedbackButtonStates(null)
        assertFalse(none.upSelected)
        assertFalse(none.downSelected)

        val up = feedbackButtonStates(FEEDBACK_RATING_UP)
        assertTrue(up.upSelected)
        assertFalse(up.downSelected)

        val down = feedbackButtonStates(FEEDBACK_RATING_DOWN)
        assertFalse(down.upSelected)
        assertTrue(down.downSelected)

        val unknown = feedbackButtonStates("maybe")
        assertFalse(unknown.upSelected)
        assertFalse(unknown.downSelected)
        assertTrue(feedbackButtonStates(" UP ").upSelected)
    }

    @Test
    fun feedbackToggleWriteSwitchAndClear() {
        assertEquals(FEEDBACK_RATING_UP, nextFeedbackRating(null, FeedbackRating.Up))
        assertEquals(FEEDBACK_RATING_DOWN, nextFeedbackRating(FEEDBACK_RATING_UP, FeedbackRating.Down))
        assertEquals(FEEDBACK_RATING_UP, nextFeedbackRating(FEEDBACK_RATING_DOWN, FeedbackRating.Up))
        assertNull(nextFeedbackRating(FEEDBACK_RATING_UP, FeedbackRating.Up))
        assertNull(nextFeedbackRating(FEEDBACK_RATING_DOWN, FeedbackRating.Down))
    }

    @Test
    fun feedbackButtonsAreFlatOutlineLeftAlignedAndBelowContent() {
        val buttons = mainSource("com/galmerom/botbekalut/ui/FeedbackButtons.kt")
        assertTrue(buttons.contains("Icons.Outlined.ThumbUp"))
        assertTrue(buttons.contains("Icons.Outlined.ThumbDown"))
        assertTrue(buttons.contains("Arrangement.End"))
        assertTrue(buttons.contains("17.dp"))
        assertTrue(buttons.contains("feedbackButtonStates"))
        assertFalse(buttons.contains("👍"))
        assertFalse(buttons.contains("👎"))
        // Per-item row is rendered after the item's last block, full width so
        // Arrangement.End puts it on the physical left in RTL.
        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        assertTrue(messageView.contains("index == it.endBlockIndex - 1"))
        // 1.0.14: the per-item row is rendered through ArticleActionRow,
        // which draws the same FeedbackButtons.
        assertTrue(messageView.contains("ArticleActionRow(") || messageView.contains("FeedbackButtons("))
        val actionRow = mainSource("com/galmerom/botbekalut/ui/MomPickButton.kt")
        assertTrue(actionRow.contains("FeedbackButtons("))
        assertTrue(actionRow.contains("Arrangement.End"))
    }

    // (b) Selection-clear state transitions

    @Test
    fun tappingOtherItemMessageOrOutsideClearsSelection() {
        val selected = newsItemSelection("msg-a", 2)!!
        // Tap on the selected item itself keeps it (action bar stays usable).
        assertEquals(selected, selectionAfterItemTap(selected, "msg-a", 2))
        // Tap on another item of the same message clears it.
        assertNull(selectionAfterItemTap(selected, "msg-a", 5))
        // Tap inside the same message but outside every item clears it.
        assertNull(selectionAfterItemTap(selected, "msg-a", null))
        // Tap on another message (item or not) clears it.
        assertNull(selectionAfterItemTap(selected, "msg-b", 2))
        assertNull(selectionAfterItemTap(selected, "msg-b", null))
        // Tap outside every message clears it; no selection stays no selection.
        assertNull(selectionAfterOutsideTap(selected))
        assertNull(selectionAfterItemTap(null, "msg-b", 0))
        assertNull(selectionAfterOutsideTap(null))
    }

    @Test
    fun blockAndMessageTapPredicatesMatchSelectionOwnership() {
        // No selection: nothing intercepts taps.
        assertFalse(shouldClearSelectionOnBlockTap(false, null, 0))
        assertFalse(shouldClearSelectionOnBlockTap(false, 2, 5))
        assertFalse(shouldClearSelectionOnMessageTap(false, null))
        // Selection in another message: every block/message tap clears.
        assertTrue(shouldClearSelectionOnBlockTap(true, null, 0))
        assertTrue(shouldClearSelectionOnBlockTap(true, null, null))
        assertTrue(shouldClearSelectionOnMessageTap(true, null))
        // Selection in this message: only taps outside the selected item clear,
        // and the bubble-level interceptor stays out of the way.
        assertFalse(shouldClearSelectionOnBlockTap(true, 2, 2))
        assertTrue(shouldClearSelectionOnBlockTap(true, 2, 5))
        assertTrue(shouldClearSelectionOnBlockTap(true, 2, null))
        assertFalse(shouldClearSelectionOnMessageTap(true, 2))
    }

    @Test
    fun selectionClearInterceptsInitialPassAndKeepsThreeSecondPress() {
        assertEquals(3_000L, NEWS_ITEM_SELECT_PRESS_MS)
        val press = mainSource("com/galmerom/botbekalut/ui/NewsItemPress.kt")
        assertTrue(press.contains("detectSelectionClearTap"))
        assertTrue(press.contains("PointerEventPass.Initial"))
        assertTrue(press.contains("detectUnconsumedTapOnFinalPass"))
        assertTrue(press.contains("PointerEventPass.Final"))
        assertTrue(press.contains("NEWS_ITEM_SELECT_PRESS_MS"))
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("shouldClearSelectionOnMessageTap"))
        assertTrue(chat.contains("selectionActive = newsItemSelection != null"))
        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        assertTrue(messageView.contains("shouldClearSelectionOnBlockTap"))
        assertTrue(messageView.contains("detectSelectionClearTap"))
        assertTrue(messageView.contains("detectNewsItemSelectPress"))
    }

    // (c) Full-text search across bot messages, saved, and read-later

    private fun feedMessage(
        id: String,
        botId: String,
        botName: String,
        publishedAt: Long,
        content: String,
        routineName: String = "",
        extendedBody: String? = null,
    ) = ChatMessage(
        id = id,
        botId = botId,
        botName = botName,
        routineName = routineName,
        publishedAt = publishedAt,
        content = content,
        extendedBody = extendedBody,
    )

    @Test
    fun searchFindsHebrewAndEnglishCaseInsensitiveAcrossAllBots() {
        val messages = listOf(
            feedMessage(
                "m1", "ilan", "אילן", 100L,
                "## כותרת ראשונה\n\nגוף על בינה מלאכותית בגליל.\n\n## כותרת שנייה\n\nעוד גוף.",
            ),
            feedMessage(
                "m2", "analyst", "האנליסט", 200L,
                "Market update: NVIDIA shares rose after earnings.",
            ),
            feedMessage("m3", "groki", "גרוקי", 300L, "הודעה בלי המילה המבוקשת."),
        )
        val hebrew = searchAll("בינה מלאכותית", messages, emptyList(), ReadLaterState())
        assertEquals(1, hebrew.size)
        assertEquals("m1", hebrew[0].messageId)
        assertEquals(SearchSource.Feed, hebrew[0].source)
        assertEquals("פיד", hebrew[0].sourceLabel)
        assertEquals("אילן", hebrew[0].botName)
        assertTrue(hebrew[0].snippet.contains("בינה מלאכותית"))

        // Item title match.
        assertEquals(1, searchAll("כותרת שנייה", messages, emptyList(), ReadLaterState()).size)

        val english = searchAll("nvidia", messages, emptyList(), ReadLaterState())
        assertEquals(1, english.size)
        assertEquals("m2", english[0].messageId)
        val hit = english[0]
        assertEquals(
            "NVIDIA",
            hit.snippet.substring(hit.matchStart, hit.matchStart + hit.matchLength),
        )
        assertEquals(1, searchAll("NvIdIa", messages, emptyList(), ReadLaterState()).size)
    }

    @Test
    fun searchCoversSavedAndReadLaterWithBadgesAndFilter() {
        val feed = listOf(
            feedMessage("m1", "ilan", "אילן", 100L, "דיווח על נמל חיפה והסחר."),
        )
        val saved = listOf(
            SavedSnippet(
                id = "s1",
                snippet = "קטע שמור על נמל חיפה מהשבוע שעבר.",
                botId = "analyst",
                botName = "האנליסט",
                savedAt = 500L,
                publishedAt = 90L,
                messageId = "old-1",
            ),
        )
        val readLater = ReadLaterState(
            entries = listOf(
                ReadLaterEntry(
                    message = feedMessage(
                        "m9", "ayelet", "איילת", 400L, "לקרוא אחר כך על נמל חיפה.",
                    ),
                    markedAt = 450L,
                ),
            ),
        )
        val hits = searchAll("נמל חיפה", feed, saved, readLater)
        assertEquals(3, hits.size)
        // Newest first: saved (500), read-later (400), feed (100).
        assertEquals(SearchSource.Saved, hits[0].source)
        assertEquals("שמורים", hits[0].sourceLabel)
        assertEquals("s1", hits[0].savedId)
        assertEquals(SearchSource.ReadLater, hits[1].source)
        assertEquals("לקריאה מאוחרת", hits[1].sourceLabel)
        assertEquals("m9", hits[1].messageId)
        assertEquals(SearchSource.Feed, hits[2].source)

        val onlySaved = searchAll(
            "נמל חיפה", feed, saved, readLater, sourceFilter = SearchSource.Saved,
        )
        assertEquals(1, onlySaved.size)
        assertEquals(SearchSource.Saved, onlySaved[0].source)
        val onlyReadLater = searchAll(
            "נמל חיפה", feed, saved, readLater, sourceFilter = SearchSource.ReadLater,
        )
        assertEquals(1, onlyReadLater.size)
        assertEquals("איילת", onlyReadLater[0].botName)
    }

    @Test
    fun searchMatchesSourceLabelsBotNameAndExtendedBody() {
        val messages = listOf(
            feedMessage(
                "m1", "analyst", "האנליסט", 100L, "גוף קצר.",
                routineName = "סקירת בוקר",
                extendedBody = "הרחבה עם פרטים על תחבורה ציבורית.",
            ),
        )
        assertEquals(1, searchAll("סקירת בוקר", messages, emptyList(), ReadLaterState()).size)
        assertEquals(1, searchAll("האנליסט", messages, emptyList(), ReadLaterState()).size)
        assertEquals(1, searchAll("תחבורה ציבורית", messages, emptyList(), ReadLaterState()).size)
    }

    @Test
    fun searchExcludesLocallyDeletedDedupesAndHandlesBlankQuery() {
        val message = feedMessage("m1", "ilan", "אילן", 100L, "מילה ייחודית כאן.")
        val duplicate = message.copy()
        val readLater = ReadLaterState(entries = listOf(ReadLaterEntry(message, markedAt = 1L)))
        // Same message in feed (twice) and read-later: one hit per source.
        val hits = searchAll("ייחודית", listOf(message, duplicate), emptyList(), readLater)
        assertEquals(2, hits.size)
        assertEquals(
            setOf(SearchSource.Feed, SearchSource.ReadLater),
            hits.map { it.source }.toSet(),
        )
        // Locally deleted feed copy never resurfaces; read-later snapshot stays.
        val afterDelete = searchAll(
            "ייחודית", listOf(message), emptyList(), readLater,
            locallyDeletedIds = setOf("m1"),
        )
        assertEquals(1, afterDelete.size)
        assertEquals(SearchSource.ReadLater, afterDelete[0].source)

        assertTrue(searchAll("", listOf(message), emptyList(), ReadLaterState()).isEmpty())
        assertTrue(searchAll("   ", listOf(message), emptyList(), ReadLaterState()).isEmpty())
        assertTrue(searchAll("לא קיים", listOf(message), emptyList(), ReadLaterState()).isEmpty())
    }

    @Test
    fun searchSnippetWindowsAroundMatchWithValidHighlightRange() {
        val field = "א".repeat(200) + "יעד" + "ב".repeat(200)
        val (snippet, matchStart) = searchSnippet(field, 200, 3)
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
        assertEquals("יעד", snippet.substring(matchStart, matchStart + 3))
        val (short, shortStart) = searchSnippet("שלום עולם", 5, 4)
        assertEquals("שלום עולם", short)
        assertEquals(5, shortStart)
    }

    @Test
    fun searchUiIsReachableAndRespectsInsetsAndTheme() {
        val screen = mainSource("com/galmerom/botbekalut/ui/SearchScreen.kt")
        assertTrue(screen.contains("statusBarsPadding()"))
        assertTrue(screen.contains("FilterChip"))
        assertTrue(screen.contains("MaterialTheme.colorScheme"))
        assertTrue(screen.contains("buildSearchDocuments"))
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("SearchIconButton"))
        assertTrue(chat.contains("onOpenSearch"))
        val app = mainSource("com/galmerom/botbekalut/ui/BotBekalutApp.kt")
        assertTrue(app.contains("SearchScreen("))
        assertTrue(app.contains("openFeedMessage"))
        assertTrue(app.contains("showSearch"))
    }

    @Test
    fun versionIs1013() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 19"))
        assertTrue(gradle.contains("versionName = \"1.0.18\""))
    }

    private fun mainSource(relative: String): String {
        val candidates = listOf(
            Paths.get("src/main/java", relative),
            Paths.get("app/src/main/java", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }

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
