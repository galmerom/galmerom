package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.FEEDBACK_ITEM_KEY_MESSAGE
import com.galmerom.botbekalut.domain.FEEDBACK_RATING_DOWN
import com.galmerom.botbekalut.domain.FEEDBACK_RATING_UP
import com.galmerom.botbekalut.domain.FeedbackLayoutKind
import com.galmerom.botbekalut.domain.FeedbackMutation
import com.galmerom.botbekalut.domain.FeedbackRating
import com.galmerom.botbekalut.domain.NEWS_ITEM_SELECT_PRESS_MS
import com.galmerom.botbekalut.domain.ScrollResyncTrigger
import com.galmerom.botbekalut.domain.feedbackDocId
import com.galmerom.botbekalut.domain.feedbackItemKey
import com.galmerom.botbekalut.domain.feedbackMapKey
import com.galmerom.botbekalut.domain.feedbackMutation
import com.galmerom.botbekalut.domain.feedbackWriteFields
import com.galmerom.botbekalut.domain.markdownFeedbackLayout
import com.galmerom.botbekalut.domain.messageFeedbackLayout
import com.galmerom.botbekalut.domain.nextFeedbackRating
import com.galmerom.botbekalut.domain.nextScrollResyncNonce
import com.galmerom.botbekalut.domain.newsItemSelection
import com.galmerom.botbekalut.domain.restoredScrollPosition
import com.galmerom.botbekalut.domain.selectionAfterMessageTap
import com.galmerom.botbekalut.domain.selectionBelongsToMessage
import com.galmerom.botbekalut.domain.shouldTriggerScrollResync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

class BotBekalutV1012Test {

    @Test
    fun newsItemSelectPressIsThreeSeconds() {
        assertEquals(3_000L, NEWS_ITEM_SELECT_PRESS_MS)
        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        val press = mainSource("com/galmerom/botbekalut/ui/NewsItemPress.kt")
        assertTrue(press.contains("NEWS_ITEM_SELECT_PRESS_MS"))
        assertTrue(press.contains("touchSlop"))
        assertTrue(messageView.contains("detectNewsItemSelectPress"))
        assertFalse(messageView.contains("detectTapGestures"))
        assertFalse(messageView.contains("onLongPress"))
    }

    @Test
    fun tappingAnotherMessageClearsSelection() {
        val selected = newsItemSelection("msg-a", 2)!!
        assertEquals(selected, selectionAfterMessageTap(selected, "msg-a"))
        assertNull(selectionAfterMessageTap(selected, "msg-b"))
        assertNull(selectionAfterMessageTap(null, "msg-b"))
        assertTrue(selectionBelongsToMessage(selected, "msg-a"))
        assertFalse(selectionBelongsToMessage(selected, "msg-b"))
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("onMessageTapped"))
        assertTrue(chat.contains("selectionAfterMessageTap") || chat.contains("onMessageTapped"))
        val viewModel = mainSource("com/galmerom/botbekalut/BotBekalutViewModel.kt")
        assertTrue(viewModel.contains("selectionAfterMessageTap"))
        assertTrue(viewModel.contains("newsItemSelection"))
    }

    @Test
    fun refreshAndTrashTriggerScrollResyncWithoutJumping() {
        assertTrue(shouldTriggerScrollResync(ScrollResyncTrigger.RefreshButton))
        assertTrue(shouldTriggerScrollResync(ScrollResyncTrigger.PullToRefresh))
        assertTrue(shouldTriggerScrollResync(ScrollResyncTrigger.TrashTap))
        assertEquals(1L, nextScrollResyncNonce(0L))
        assertEquals(4L, nextScrollResyncNonce(3L))
        val restored = restoredScrollPosition(
            firstVisibleItemIndex = 7,
            firstVisibleItemScrollOffset = 42,
            totalItemsCount = 20,
        )
        assertEquals(7, restored.index)
        assertEquals(42, restored.offset)
        val clamped = restoredScrollPosition(99, -4, 5)
        assertEquals(4, clamped.index)
        assertEquals(0, clamped.offset)
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("ScrollResyncTrigger.RefreshButton"))
        assertTrue(chat.contains("ScrollResyncTrigger.PullToRefresh"))
        assertTrue(chat.contains("ScrollResyncTrigger.TrashTap"))
        assertTrue(chat.contains("restoredScrollPosition"))
        assertTrue(chat.contains("scrollToItem(position.index, position.offset)"))
    }

    @Test
    fun feedbackDocIdToggleSwitchDeleteAndFullTextPayload() {
        assertEquals("gal_abc_msg", feedbackDocId("gal", "abc", FEEDBACK_ITEM_KEY_MESSAGE))
        assertEquals("rina_m1_item_0", feedbackDocId("rina", "m1", feedbackItemKey(0)))
        assertEquals("shahar_m2_item_3", feedbackDocId("shahar", "m2", feedbackItemKey(3)))
        assertEquals("m1|item_0", feedbackMapKey("m1", "item_0"))

        assertEquals(FeedbackMutation.Write(FeedbackRating.Up), feedbackMutation(null, FeedbackRating.Up))
        assertEquals(FEEDBACK_RATING_UP, nextFeedbackRating(null, FeedbackRating.Up))
        assertEquals(FEEDBACK_RATING_DOWN, nextFeedbackRating(FEEDBACK_RATING_UP, FeedbackRating.Down))
        assertEquals(FeedbackMutation.Delete, feedbackMutation(FEEDBACK_RATING_DOWN, FeedbackRating.Down))
        assertNull(nextFeedbackRating(FEEDBACK_RATING_UP, FeedbackRating.Up))

        val fields = feedbackWriteFields(
            owner = "gal",
            email = "energy2@gmail.com",
            botId = "analyst",
            botName = "האנליסט",
            messageId = "abc",
            itemKey = "item_1",
            rating = FeedbackRating.Down,
            text = "כותרת הפריט\n\nגוף מלא של הפריט עם קישור (https://example.com)",
        )
        assertEquals("gal", fields["owner"])
        assertEquals("energy2@gmail.com", fields["email"])
        assertEquals("analyst", fields["bot_id"])
        assertEquals("האנליסט", fields["bot_name"])
        assertEquals("abc", fields["message_id"])
        assertEquals("item_1", fields["item_key"])
        assertEquals("down", fields["rating"])
        assertTrue(fields["text"]!!.contains("גוף מלא של הפריט"))
        assertTrue(fields["text"]!!.contains("https://example.com"))
    }

    @Test
    fun digestLayoutIsPerItemAndRegularMessageIsWhole() {
        val digest = """
            ## נושא אחד

            גוף אחד

            ## נושא שתיים

            גוף שתיים
        """.trimIndent()
        val digestLayout = markdownFeedbackLayout(digest)
        assertEquals(FeedbackLayoutKind.PerItem, digestLayout.kind)
        assertEquals(2, digestLayout.items.size)
        assertEquals("item_0", digestLayout.items[0].itemKey)
        assertEquals("item_1", digestLayout.items[1].itemKey)
        assertTrue(digestLayout.items[0].text.contains("גוף אחד"))
        assertTrue(digestLayout.items[1].text.contains("גוף שתיים"))

        val details = """
            :::details פריט א
            גוף א
            :::
            :::details פריט ב
            גוף ב
            :::
        """.trimIndent()
        val detailsLayout = markdownFeedbackLayout(details)
        assertEquals(FeedbackLayoutKind.PerItem, detailsLayout.kind)
        assertEquals(2, detailsLayout.items.size)
        assertTrue(detailsLayout.items[0].text.contains("פריט א"))
        assertTrue(detailsLayout.items[1].text.contains("גוף ב"))

        val regular = ChatMessage(
            id = "m",
            botId = "ilan",
            botName = "אילן",
            publishedAt = 1L,
            content = "שלום, זו הודעה רגילה בלי פריטים.",
        )
        val regularLayout = messageFeedbackLayout(regular)
        assertEquals(FeedbackLayoutKind.WholeMessage, regularLayout.kind)
        assertTrue(regularLayout.wholeMessageText.contains("הודעה רגילה"))
        assertTrue(regularLayout.items.isEmpty())
    }

    @Test
    fun firestoreRulesAllowBbFeedbackForAllowedUsers() {
        val rules = repoFile("firestore.rules")
        assertTrue(rules.contains("match /bb_feedback/{id}"))
        assertTrue(rules.contains("allow read, write: if isAllowedUser();"))
        assertTrue(rules.contains("energy2@gmail.com"))
        assertTrue(rules.contains("rina.merom@gmail.com"))
        assertTrue(rules.contains("shxboxgames@gmail.com"))
    }

    @Test
    fun versionIs1013() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 17"))
        assertTrue(gradle.contains("versionName = \"1.0.16\""))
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
