package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.ChatRow
import com.galmerom.botbekalut.domain.buildChatRows
import com.galmerom.botbekalut.domain.computePostDeleteScrollTarget
import com.galmerom.botbekalut.domain.shouldApplyPostDeleteScroll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/**
 * Source-level checks for the UI parts of task 030 that have no pure function:
 * no long-press delete on a message, the trash icon still requests deletion with
 * a 48dp touch target, and the image caption is laid out below the image.
 * (No compose UI test harness exists in this project; the caption layout is also
 * verified manually on device — see test-output.txt.)
 */
class Task030SourceTest {

    private fun mainSource(relative: String): String {
        val candidates = listOf(
            Paths.get("src/main/java", relative),
            Paths.get("app/src/main/java", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }

    @Test
    fun messageHasNoLongPressDeleteHandlerAndTrashStillRequestsDeletion() {
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertFalse(chat.contains("onLongPressDelete"))
        assertFalse(chat.contains("detectTapGestures"))
        assertTrue(chat.contains("onRequestDelete"))
        assertTrue(chat.contains("מחק הודעה"))
        // Trash icon touch target is at least 48dp.
        val trashIndex = chat.indexOf("מחק הודעה")
        val beforeTrash = chat.substring(0, trashIndex)
        assertTrue(beforeTrash.contains("Modifier.size(48.dp)"))
        assertFalse(chat.contains("onLongPress = { onRequestDelete"))
    }

    @Test
    fun imageCaptionIsBelowImageInColumn() {
        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        val chatImage = messageView.substring(messageView.indexOf("fun ChatImage"))
        val columnIndex = chatImage.indexOf("Column(")
        val mediaIndex = chatImage.indexOf("MediaWithSaveMenu(")
        val imageIndex = chatImage.indexOf("AsyncImage(")
        val captionIndex = chatImage.lastIndexOf("DirectedRow(blockDirection(alt))")
        assertTrue(columnIndex in 0 until mediaIndex)
        assertTrue(mediaIndex < imageIndex)
        assertTrue(imageIndex < captionIndex)
        assertTrue(chatImage.contains(".padding(top = 4.dp)"))
    }

    @Test
    fun readLaterFeedShowsBotLabelAndRemainingDaysAndDrawerEntryExists() {
        val screen = mainSource("com/galmerom/botbekalut/ui/ReadLaterScreen.kt")
        assertTrue(screen.contains("showRoutineHeaders = false"))
        assertTrue(screen.contains("readLaterMarkedAt"))
        val drawer = mainSource("com/galmerom/botbekalut/ui/DrawerSheet.kt")
        assertTrue(drawer.contains("קריאה מאוחרת"))
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("Icons.Filled.Schedule"))
        assertTrue(chat.contains("Icons.Outlined.Schedule"))
    }

    @Test
    fun postDeleteScrollWaitsForDeletionToLand() {
        val a = msg("a", 1_000)
        val b = msg("b", 2_000)
        val c = msg("c", 3_000)
        assertFalse(shouldApplyPostDeleteScroll(listOf(a, b, c), "b"))
        assertTrue(shouldApplyPostDeleteScroll(listOf(a, c), "b"))
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("shouldApplyPostDeleteScroll"))
    }

    @Test
    fun postDeleteTargetInReadLaterFeedHasNoRoutineRows() {
        val a = msg("a", 1_000)
        val b = msg("b", 2_000)
        val c = msg("c", 3_000)
        val after = listOf(a, c)
        val target = computePostDeleteScrollTarget(
            messagesBefore = listOf(a, b, c),
            messagesAfter = after,
            deletedMessageId = "b",
            includeRoutineHeaders = false,
        )!!
        assertEquals("c", target.messageId)
        val rows = buildChatRows(after, includeRoutineHeaders = false)
        assertTrue(rows.none { it is ChatRow.Routine })
        assertEquals(
            rows.indexOfFirst { it is ChatRow.Message && it.message.id == "c" },
            target.rowIndex,
        )
        // Deleting the last message targets the previous one, also without routines.
        val lastTarget = computePostDeleteScrollTarget(
            messagesBefore = listOf(a, b),
            messagesAfter = listOf(a),
            deletedMessageId = "b",
            includeRoutineHeaders = false,
        )!!
        assertEquals("a", lastTarget.messageId)
    }

    private fun msg(id: String, publishedAt: Long) = ChatMessage(
        id = id,
        botId = "ilan",
        botName = "אילן",
        routineId = "morning",
        routineName = "בוקר",
        publishedAt = publishedAt,
        content = "שלום",
    )
}
