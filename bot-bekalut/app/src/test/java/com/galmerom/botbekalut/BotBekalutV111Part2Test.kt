package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.AppSettings
import com.galmerom.botbekalut.domain.Block
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.HighlightSpan
import com.galmerom.botbekalut.domain.Inline
import com.galmerom.botbekalut.domain.LineSpacingId
import com.galmerom.botbekalut.domain.LocalAnnotationsState
import com.galmerom.botbekalut.domain.ReadLaterEntry
import com.galmerom.botbekalut.domain.ReadLaterState
import com.galmerom.botbekalut.domain.SEARCH_SOURCE_CHIPS
import com.galmerom.botbekalut.domain.SavedSnippet
import com.galmerom.botbekalut.domain.SearchSource
import com.galmerom.botbekalut.domain.VideoLaunch
import com.galmerom.botbekalut.domain.blocksToPlain
import com.galmerom.botbekalut.domain.decodeLocalAnnotations
import com.galmerom.botbekalut.domain.displayTags
import com.galmerom.botbekalut.domain.encodeLocalAnnotations
import com.galmerom.botbekalut.domain.highlightRangesIn
import com.galmerom.botbekalut.domain.highlightsFor
import com.galmerom.botbekalut.domain.isHighlighted
import com.galmerom.botbekalut.domain.isLinkOnlyParagraph
import com.galmerom.botbekalut.domain.linksFromParagraph
import com.galmerom.botbekalut.domain.messagePlainText
import com.galmerom.botbekalut.domain.noteFor
import com.galmerom.botbekalut.domain.opensVideoFullscreen
import com.galmerom.botbekalut.domain.parseMarkdown
import com.galmerom.botbekalut.domain.savedTakeaways
import com.galmerom.botbekalut.domain.savedWithTag
import com.galmerom.botbekalut.domain.searchAll
import com.galmerom.botbekalut.domain.shareCardContent
import com.galmerom.botbekalut.domain.shareCardForMessage
import com.galmerom.botbekalut.domain.shareCardForSaved
import com.galmerom.botbekalut.domain.shouldPlayYoutubeInline
import com.galmerom.botbekalut.domain.tagsFor
import com.galmerom.botbekalut.domain.videoEmbedUrl
import com.galmerom.botbekalut.domain.videoLaunchFor
import com.galmerom.botbekalut.domain.vimeoVideoId
import com.galmerom.botbekalut.domain.withCreatedTag
import com.galmerom.botbekalut.domain.withHighlightAdded
import com.galmerom.botbekalut.domain.withHighlightRemoved
import com.galmerom.botbekalut.domain.withHighlightToggled
import com.galmerom.botbekalut.domain.withSavedAnnotationsDeleted
import com.galmerom.botbekalut.domain.withSavedNote
import com.galmerom.botbekalut.domain.withSavedTagToggled
import com.galmerom.botbekalut.domain.withTagDeleted
import com.galmerom.botbekalut.domain.withTagRenamed
import com.galmerom.botbekalut.ui.isSourceLinkLabel
import com.galmerom.botbekalut.ui.stripTrailingSourceLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/**
 * 1.1.1 part 2 (task 105): universal fullscreen video (V1-1–V1-5), the
 * English-term markup (E2-1), saved notes/tags/highlights (R5-4, R6-3,
 * R6-4), line spacing (R5-5), highlights-only saved view (R7-1), share as
 * image (R7-2), the 1.1.0 audit completions (A104-1–A104-4), the version
 * footer (K10-1) and version 1.1.1 / 25.
 */
class BotBekalutV111Part2Test {

    private fun savedSnippet(
        id: String,
        messageId: String = "msg-$id",
        snippet: String = "טקסט שמור $id",
    ) = SavedSnippet(
        id = id,
        snippet = snippet,
        botId = "koreh",
        botName = "קורא",
        savedAt = 300L,
        publishedAt = 100L,
        messageId = messageId,
    )

    private fun message(
        id: String,
        content: String,
        botId: String = "koreh",
    ) = ChatMessage(
        id = id,
        botId = botId,
        botName = "קורא",
        publishedAt = 100L,
        content = content,
    )

    // ---- V1: every video opens fullscreen on tap, never inline ----

    @Test
    fun directVideoTapLaunchesFullscreenNotInline() {
        assertEquals(
            VideoLaunch.FullscreenDirect,
            videoLaunchFor("https://example.com/clip.mp4"),
        )
        assertEquals(
            VideoLaunch.FullscreenDirect,
            videoLaunchFor("https://example.com/clip.webm?token=1"),
        )
        assertTrue(opensVideoFullscreen("https://example.com/clip.mp4"))
        val inline = mainSource("com/galmerom/botbekalut/ui/InlineVideo.kt")
        assertTrue(inline.contains("videoLauncher.launch(video.url, knownVideoCard = true)"))
        assertTrue(inline.contains("onFullscreen(playbackKey, created)"))
        assertFalse(inline.contains("AndroidView("))
    }

    @Test
    fun youtubeTapLaunchesFullscreenNotInline() {
        assertEquals(
            VideoLaunch.FullscreenEmbed,
            videoLaunchFor("https://www.youtube.com/watch?v=abc123"),
        )
        assertEquals(
            VideoLaunch.FullscreenEmbed,
            videoLaunchFor("https://youtu.be/abc123"),
        )
        assertFalse(shouldPlayYoutubeInline("https://youtu.be/abc123"))
        assertEquals(
            "https://www.youtube.com/embed/abc123?autoplay=1&playsinline=1&rel=0",
            videoEmbedUrl("https://youtu.be/abc123"),
        )
        val preview = mainSource("com/galmerom/botbekalut/ui/VideoPreview.kt")
        assertTrue(preview.contains("videoLauncher.launch(url, knownVideoCard = true)"))
        assertFalse(preview.contains("YoutubeInlinePlayer"))
    }

    @Test
    fun vimeoAndXAndFutureFormatsOpenFullscreen() {
        assertEquals("123456789", vimeoVideoId("https://vimeo.com/123456789"))
        assertEquals(
            VideoLaunch.FullscreenEmbed,
            videoLaunchFor("https://vimeo.com/123456789"),
        )
        assertEquals(
            "https://player.vimeo.com/video/123456789?autoplay=1",
            videoEmbedUrl("https://vimeo.com/123456789"),
        )
        assertEquals(
            VideoLaunch.FullscreenExternal,
            videoLaunchFor("https://x.com/user/status/123"),
        )
        // A known video card of an unknown future format still fullscreen.
        assertEquals(
            VideoLaunch.FullscreenExternal,
            videoLaunchFor("https://example.com/watch/xyz", knownVideoCard = true),
        )
        // Non-video links keep opening as before.
        assertEquals(
            VideoLaunch.NotVideo,
            videoLaunchFor("https://example.com/article"),
        )
        assertFalse(opensVideoFullscreen("https://example.com/article"))
    }

    @Test
    fun sharedFullscreenHelperIsUsedByEveryVideoEntryPoint() {
        val launch = mainSource("com/galmerom/botbekalut/ui/FullscreenVideoLaunch.kt")
        assertTrue(launch.contains("class FullscreenVideoLauncher"))
        assertTrue(launch.contains("fun launch(url: String, knownVideoCard: Boolean = false)"))
        assertTrue(launch.contains("פתח ביוטיוב"))
        for (file in listOf(
            "com/galmerom/botbekalut/ui/InlineVideo.kt",
            "com/galmerom/botbekalut/ui/VideoPreview.kt",
            "com/galmerom/botbekalut/ui/SavedScreen.kt",
            "com/galmerom/botbekalut/ui/MessageView.kt",
            "com/galmerom/botbekalut/ui/TableView.kt",
            "com/galmerom/botbekalut/ui/MessageRichUi.kt",
        )) {
            assertTrue(file, mainSource(file).contains("rememberFullscreenVideoLauncher"))
        }
        // Closing fullscreen releases playback (V1-3).
        val inline = mainSource("com/galmerom/botbekalut/ui/InlineVideo.kt")
        assertTrue(inline.contains("wasFullscreen"))
        assertTrue(inline.contains("players.release(playbackKey)"))
        // Long-press save on media is preserved (V1-4).
        assertTrue(inline.contains("onSave = onSave"))
        val preview = mainSource("com/galmerom/botbekalut/ui/VideoPreview.kt")
        assertTrue(preview.contains("canSaveVideoUrlToSaved(url)"))
    }

    // ---- E2-1: {{term|English}} ----

    @Test
    fun englishTermParsesIntoItsOwnNode() {
        val blocks = parseMarkdown("הטיל {{סופר הבי|Super Heavy}} שוגר")
        val paragraph = blocks.single() as Block.Paragraph
        val term = paragraph.inlines.filterIsInstance<Inline.EnglishTerm>().single()
        assertEquals("Super Heavy", term.english)
        assertEquals("הטיל סופר הבי שוגר", blocksToPlain(blocks))
    }

    @Test
    fun englishTermWithoutPipeUnclosedOrEmptySidesStaysLiteral() {
        for (raw in listOf(
            "{{סופר}}",
            "{{סופר|Super Heavy}",
            "{{סופר|Super Heavy",
            "{{|Super Heavy}}",
            "{{סופר|}}",
            "{{ | }}",
        )) {
            val blocks = parseMarkdown(raw)
            val paragraph = blocks.single() as Block.Paragraph
            assertTrue(raw, paragraph.inlines.none { it is Inline.EnglishTerm })
            assertEquals(raw, blocksToPlain(blocks))
        }
    }

    @Test
    fun englishTermEscapedAndInsideCodeStaysLiteral() {
        val escaped = parseMarkdown("\\{\\{סופר|Super Heavy}}")
        assertEquals("{{סופר|Super Heavy}}", blocksToPlain(escaped))
        val code = parseMarkdown("`{{סופר|Super Heavy}}`")
        val paragraph = code.single() as Block.Paragraph
        assertEquals(
            listOf(Inline.Code("{{סופר|Super Heavy}}")),
            paragraph.inlines,
        )
    }

    @Test
    fun englishTermDoesNotCollideWithGlossary() {
        val blocks = parseMarkdown("[[מונח|הגדרה]] ו{{סופר|Super}}")
        val paragraph = blocks.single() as Block.Paragraph
        assertEquals(1, paragraph.inlines.count { it is Inline.Glossary })
        assertEquals(1, paragraph.inlines.count { it is Inline.EnglishTerm })
        assertEquals("מונח וסופר", blocksToPlain(blocks))
        // Plain output (copy/share/search/saved) keeps only the Hebrew term.
        assertEquals(
            "סופר",
            messagePlainText(message("m1", "{{סופר|Super Heavy}}")),
        )
    }

    @Test
    fun englishTermWorksInHeadingListDetailsAndTableCell() {
        val heading = parseMarkdown("## {{סופר|Super}}").single() as Block.Heading
        assertTrue(heading.inlines.any { it is Inline.EnglishTerm })
        val list = parseMarkdown("- {{סופר|Super}}").single() as Block.BulletList
        assertTrue(list.items.single().inlines.any { it is Inline.EnglishTerm })
        val table = parseMarkdown(
            "| שם | ערך |\n|---|---|\n| {{סופר|Super}} | 1 |",
        ).filterIsInstance<Block.Table>().single()
        assertEquals(2, table.rows[1].size)
        assertTrue(table.rows[1][0].contains("{{סופר|Super}}"))
        assertEquals("שם\tערך\nסופר\t1", blocksToPlain(listOf(table)))
    }

    @Test
    fun englishTermBlueUnderlineAndPopupAreWired() {
        val underline = mainSource("com/galmerom/botbekalut/ui/GlossaryUnderline.kt")
        assertTrue(underline.contains("val EnglishTermBlue = Color(0xFF1E5BB8)"))
        assertTrue(underline.contains("englishTermDottedUnderline"))
        // Glossary green parameters are untouched.
        assertTrue(underline.contains("GLOSSARY_DOT_DIAMETER_DP = 4.6f"))
        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        assertTrue(messageView.contains("englishTermDottedUnderline(annotated, textLayout)"))
        assertTrue(messageView.contains("EnglishTermDialog("))
        val table = mainSource("com/galmerom/botbekalut/ui/TableView.kt")
        assertTrue(table.contains("englishTermDottedUnderline(annotated, textLayout)"))
        val dialogs = mainSource("com/galmerom/botbekalut/ui/OpaqueDialogs.kt")
        assertTrue(dialogs.contains("fun EnglishTermDialog"))
        assertTrue(dialogs.contains("LayoutDirection.Ltr"))
    }

    // ---- R5-4 / R6-3 / R6-4: local notes, tags, highlights ----

    @Test
    fun savedNoteSetClearAndPersistenceRoundTrip() {
        var state = LocalAnnotationsState()
        state = withSavedNote(state, "s1", "  להראות לאמא  ")
        assertEquals("להראות לאמא", state.noteFor("s1"))
        val decoded = decodeLocalAnnotations(encodeLocalAnnotations(state))
        assertEquals(state, decoded)
        // An empty saved note removes the note.
        state = withSavedNote(state, "s1", "   ")
        assertEquals("", state.noteFor("s1"))
        assertTrue(state.saved.isEmpty())
        assertEquals(LocalAnnotationsState(), decodeLocalAnnotations(null))
        assertEquals(LocalAnnotationsState(), decodeLocalAnnotations("not json"))
    }

    @Test
    fun tagsCreateToggleRenameDeleteAndFilter() {
        var state = LocalAnnotationsState()
        assertEquals(
            listOf("מעניין", "לקנות", "השקעות", "לטיול"),
            state.displayTags(),
        )
        state = withCreatedTag(state, "משפחה")
        state = withCreatedTag(state, "משפחה")
        assertEquals(listOf("משפחה"), state.allTags)
        state = withSavedTagToggled(state, "s1", "משפחה")
        state = withSavedTagToggled(state, "s2", "לקנות")
        assertEquals(listOf("משפחה"), state.tagsFor("s1"))
        val snippets = listOf(savedSnippet("s1"), savedSnippet("s2"), savedSnippet("s3"))
        assertEquals(listOf("s1"), savedWithTag(snippets, state, "משפחה").map { it.id })
        assertEquals(snippets, savedWithTag(snippets, state, null))
        // Toggling off removes; rename and delete apply everywhere.
        state = withSavedTagToggled(state, "s1", "משפחה")
        assertTrue(state.tagsFor("s1").isEmpty())
        state = withSavedTagToggled(state, "s1", "משפחה")
        state = withTagRenamed(state, "משפחה", "בית")
        assertEquals(listOf("בית"), state.tagsFor("s1"))
        assertTrue("בית" in state.allTags)
        state = withTagDeleted(state, "בית")
        assertTrue(state.tagsFor("s1").isEmpty())
        assertFalse("בית" in state.allTags)
        assertEquals(state, decodeLocalAnnotations(encodeLocalAnnotations(state)))
    }

    @Test
    fun highlightsAddRemoveToggleAndOccurrenceRanges() {
        var state = LocalAnnotationsState()
        state = withHighlightAdded(state, "m1", "משפט חשוב")
        state = withHighlightAdded(state, "m1", "משפט חשוב")
        assertEquals(1, state.highlightsFor("m1").size)
        assertTrue(state.isHighlighted("m1", "משפט חשוב"))
        // Default occurrence -1 marks every occurrence.
        assertEquals(
            listOf(0..2, 4..6),
            highlightRangesIn("אבא אבא", HighlightSpan("m1", "אבא", -1)),
        )
        assertEquals(
            listOf(4..6),
            highlightRangesIn("אבא אבא", HighlightSpan("m1", "אבא", 1)),
        )
        assertTrue(highlightRangesIn("אבא", HighlightSpan("m1", "אמא", -1)).isEmpty())
        state = withHighlightToggled(state, "m1", "משפט חשוב")
        assertFalse(state.isHighlighted("m1", "משפט חשוב"))
        state = withHighlightToggled(state, "m1", "משפט חשוב")
        state = withHighlightRemoved(state, "m1", "משפט חשוב")
        assertTrue(state.highlights.isEmpty())
        assertEquals(state, decodeLocalAnnotations(encodeLocalAnnotations(state)))
    }

    @Test
    fun deletingSavedItemDeletesNoteTagsAndHighlights() {
        var state = LocalAnnotationsState()
        state = withSavedNote(state, "s1", "הערה")
        state = withSavedTagToggled(state, "s1", "מעניין")
        state = withHighlightAdded(state, "msg-s1", "משפט")
        state = withSavedNote(state, "s2", "אחרת")
        state = withSavedAnnotationsDeleted(state, "s1", "msg-s1")
        assertEquals("", state.noteFor("s1"))
        assertTrue(state.tagsFor("s1").isEmpty())
        assertTrue(state.highlightsFor("msg-s1").isEmpty())
        assertEquals("אחרת", state.noteFor("s2"))
        // The ViewModel cleans up on delete; Firestore is never touched.
        val viewModel = mainSource("com/galmerom/botbekalut/BotBekalutViewModel.kt")
        assertTrue(viewModel.contains("withSavedAnnotationsDeleted(it, snippet.id, snippet.messageId)"))
        val store = mainSource("com/galmerom/botbekalut/data/LocalAnnotationsStore.kt")
        assertTrue(store.contains("bot_bekalut_local_annotations"))
        assertFalse(store.contains("FirebaseFirestore"))
    }

    @Test
    fun markerSelectionActionAndSavedHighlightAreWired() {
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("\"סמן במרקר\""))
        assertTrue(chat.contains("\"הסר מרקר\""))
        assertTrue(chat.contains("annotations.onToggleHighlight(message.id, selected)"))
        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        assertTrue(messageView.contains("highlightRangesIn(base.text, highlights)"))
        assertTrue(messageView.contains("SpanStyle(background = Color(0xFFFFF59D))"))
        val saved = mainSource("com/galmerom/botbekalut/ui/SavedScreen.kt")
        assertTrue(saved.contains("messageId = snippet.messageId"))
        assertTrue(saved.contains("+ הוסף הערה אישית"))
        assertTrue(saved.contains("\"הערה: \$note\""))
    }

    // ---- R7-1: highlights-only saved view ----

    @Test
    fun highlightsOnlyFilterKeepsOnlyHighlightOrNoteItems() {
        var state = LocalAnnotationsState()
        state = withHighlightAdded(state, "msg-s1", "משפט מודגש")
        state = withSavedNote(state, "s2", "הערה")
        state = withSavedTagToggled(state, "s2", "מעניין")
        val snippets = listOf(savedSnippet("s1"), savedSnippet("s2"), savedSnippet("s3"))
        val takeaways = savedTakeaways(snippets, state)
        assertEquals(listOf("s1", "s2"), takeaways.map { it.snippet.id })
        assertEquals(listOf("משפט מודגש"), takeaways[0].highlights)
        assertEquals("הערה", takeaways[1].note)
        assertEquals(listOf("מעניין"), takeaways[1].tags)
        val saved = mainSource("com/galmerom/botbekalut/ui/SavedScreen.kt")
        assertTrue(saved.contains("\"הודעות מלאות\""))
        assertTrue(saved.contains("\"רק הדגשות והערות\""))
        assertTrue(saved.contains("פריטים עם הדגשות או הערות"))
        assertTrue(saved.contains("\"להודעה המלאה ›\""))
    }

    // ---- R5-5: line spacing ----

    @Test
    fun lineSpacingValuesDefaultAndPersistenceShape() {
        assertEquals(
            listOf("צפוף", "רגיל", "מרווח"),
            LineSpacingId.entries.map { it.label },
        )
        assertEquals(LineSpacingId.Regular, LineSpacingId.fromId("regular"))
        assertEquals(LineSpacingId.Regular, LineSpacingId.fromId("bogus"))
        assertEquals(1f, LineSpacingId.Regular.multiplier, 0.001f)
        assertTrue(LineSpacingId.Compact.multiplier < 1f)
        assertTrue(LineSpacingId.Spacious.multiplier > 1f)
        assertEquals(30f, LineSpacingId.Regular.lineHeightSp(30f), 0.001f)
        assertEquals(37.5f, LineSpacingId.Spacious.lineHeightSp(30f), 0.001f)
        assertEquals("regular", AppSettings().lineSpacing)
        assertEquals(
            "regular",
            AppSettings(lineSpacing = "bogus").sanitized().lineSpacing,
        )
        assertEquals(
            "spacious",
            AppSettings(lineSpacing = "spacious").sanitized().lineSpacing,
        )
    }

    @Test
    fun lineSpacingDrawerSampleAndTypographyAreWired() {
        val drawer = mainSource("com/galmerom/botbekalut/ui/DrawerSheet.kt")
        assertTrue(drawer.contains("\"ריווח בין השורות\""))
        assertTrue(drawer.contains("LineSpacingId.entries.forEach"))
        assertTrue(drawer.contains("זוהי דוגמה קצרה לריווח בין השורות"))
        assertTrue(
            drawer.indexOf("\"גודל גופן\"") < drawer.indexOf("\"ריווח בין השורות\""),
        )
        val type = mainSource("com/galmerom/botbekalut/ui/theme/Type.kt")
        assertTrue(type.contains("fun appTypography(lineSpacing: LineSpacingId)"))
        val app = mainSource("com/galmerom/botbekalut/ui/BotBekalutApp.kt")
        assertTrue(app.contains("lineSpacing = LineSpacingId.fromId(state.settings.lineSpacing)"))
        assertTrue(app.contains("onLineSpacing = viewModel::setLineSpacing"))
    }

    // ---- R7-2: share as image ----

    @Test
    fun shareCardContentUsesHighlightsOverBody() {
        val card = shareCardContent(
            botName = "קורא",
            botColorHex = "#1565C0",
            title = "",
            bodyText = "כותרת\nגוף ההודעה המלא",
            highlights = listOf("משפט מודגש"),
            dateLabel = "12:00",
        )
        assertEquals("קורא", card.botName)
        assertEquals("כותרת", card.title)
        assertEquals(listOf("משפט מודגש"), card.quotes)
        assertEquals("", card.body)
        assertEquals("בוט בקלות", card.footer)
        assertEquals("12:00", card.dateLabel)
    }

    @Test
    fun shareCardContentBodyTitleDedupAndBuilders() {
        val card = shareCardContent(
            botName = "קורא",
            botColorHex = null,
            title = "",
            bodyText = "כותרת\nשורה שנייה",
            highlights = emptyList(),
            dateLabel = "",
        )
        assertEquals("כותרת", card.title)
        assertEquals("שורה שנייה", card.body)
        assertTrue(card.quotes.isEmpty())
        val fromMessage = shareCardForMessage(
            message("m1", "**כותרת**\nגוף"),
            highlights = emptyList(),
            dateLabel = "1.1",
        )
        assertEquals("קורא", fromMessage.botName)
        assertTrue(fromMessage.title.contains("כותרת"))
        val fromSaved = shareCardForSaved(
            savedSnippet("s1", snippet = "טקסט שמור"),
            highlights = listOf("טקסט"),
            dateLabel = "1.1",
        )
        assertEquals(listOf("טקסט"), fromSaved.quotes)
    }

    @Test
    fun shareAsImageRenderingAndButtonsAreWired() {
        val share = mainSource("com/galmerom/botbekalut/ui/ShareImage.kt")
        assertTrue(share.contains("Intent.ACTION_SEND"))
        assertTrue(share.contains("type = \"image/png\""))
        assertTrue(share.contains("FileProvider.getUriForFile"))
        assertTrue(share.contains("File(context.cacheDir, \"shared\")"))
        assertTrue(share.contains("FLAG_GRANT_READ_URI_PERMISSION"))
        val buttons = mainSource("com/galmerom/botbekalut/ui/MomPickButton.kt")
        assertTrue(buttons.contains("contentDescription = \"שתף כתמונה\""))
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("ShareImageButton("))
        assertTrue(chat.contains("shareCardForMessage("))
        val saved = mainSource("com/galmerom/botbekalut/ui/SavedScreen.kt")
        assertTrue(saved.contains("ShareImageButton("))
        assertTrue(saved.contains("shareCardForSaved("))
    }

    // ---- A104-1: compact header ----

    @Test
    fun auditHeaderPaddingRemovedAndButtonsCompact() {
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertFalse(chat.contains(".statusBarsPadding()"))
        assertEquals(2, chat.split("Modifier.heightIn(min = 36.dp)").size - 1)
        assertEquals(
            2,
            chat.split("contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)")
                .size - 1,
        )
        // Scaffold still applies the system-bar padding in the app root.
        val app = mainSource("com/galmerom/botbekalut/ui/BotBekalutApp.kt")
        assertTrue(app.contains("Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->"))
    }

    // ---- A104-2: visible share button next to copy ----

    @Test
    fun auditVisibleShareButtonNextToCopySharesThePost() {
        val buttons = mainSource("com/galmerom/botbekalut/ui/MomPickButton.kt")
        assertTrue(buttons.contains("Icons.Outlined.Share"))
        assertTrue(buttons.contains("contentDescription = \"שיתוף\""))
        val actionRow = buttons.substring(buttons.indexOf("fun ArticleActionRow"))
        assertTrue(
            actionRow.indexOf("CopyPostButton(") <
                actionRow.indexOf("SharePostButton("),
        )
        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("SharePostButton(onSharePost = { copyWholePost(share = true) })"))
        // Copy and its long press are kept.
        assertTrue(chat.contains("copyWholePost(share = false)"))
        val saved = mainSource("com/galmerom/botbekalut/ui/SavedScreen.kt")
        assertTrue(saved.contains("SharePostButton(onSharePost = { shareSavedText(context, snippet) })"))
        assertTrue(saved.contains("CopyPostButton("))
    }

    // ---- A104-3: source link labels ----

    @Test
    fun auditSourceLinkLabelsIncludePostAndReadArticle() {
        for (label in listOf(
            "לכתבה", "מקור", "למקור", "מקור הכתבה", "קישור לכתבה",
            "לכתבה המלאה", "לפוסט", "לקריאת הכתבה",
        )) {
            assertTrue(
                label,
                isSourceLinkLabel(
                    Inline.Link(listOf(Inline.Text(label)), "https://example.com"),
                ),
            )
        }
        assertFalse(
            isSourceLinkLabel(
                Inline.Link(listOf(Inline.Text("קישור רגיל")), "https://example.com"),
            ),
        )
    }

    @Test
    fun auditSourceLinkStandaloneAndInline() {
        for (label in listOf("לפוסט", "לקריאת הכתבה")) {
            val standalone = parseMarkdown("[$label](https://example.com/x)")
                .single() as Block.Paragraph
            assertTrue(label, isLinkOnlyParagraph(standalone.inlines))
            val single = linksFromParagraph(standalone.inlines).single()
            assertTrue(label, isSourceLinkLabel(single))
            val inline = parseMarkdown("טקסט ההודעה [$label](https://example.com/x)")
                .single() as Block.Paragraph
            val stripped = stripTrailingSourceLink(inline.inlines)
            assertEquals("https://example.com/x", stripped?.second)
        }
        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        assertTrue(messageView.contains("\"לפוסט\""))
        assertTrue(messageView.contains("\"לקריאת הכתבה\""))
        // No expansion: physical left corner (End in RTL).
        assertTrue(messageView.contains("Arrangement.End"))
        assertTrue(messageView.contains("insideExpansion: Boolean = false"))
    }

    // ---- A104-4: search «פיד» chip ----

    @Test
    fun auditSearchChipsAllFourAndFiltering() {
        assertEquals(
            listOf("הכל", "פיד", "שמורים", "קריאה מאוחרת"),
            SEARCH_SOURCE_CHIPS.map { it.label },
        )
        assertEquals(
            listOf(null, SearchSource.Feed, SearchSource.Saved, SearchSource.ReadLater),
            SEARCH_SOURCE_CHIPS.map { it.source },
        )
        val feed = listOf(message("f1", "יעד בפיד"))
        val saved = listOf(savedSnippet("s1", snippet = "יעד בשמורים"))
        val readLater = ReadLaterState(
            entries = listOf(
                ReadLaterEntry(message("r1", "יעד בקריאה מאוחרת"), markedAt = 1L),
            ),
        )
        assertEquals(
            3,
            searchAll("יעד", feed, saved, readLater).size,
        )
        assertEquals(
            listOf(SearchSource.Feed),
            searchAll("יעד", feed, saved, readLater, sourceFilter = SearchSource.Feed)
                .map { it.source },
        )
        assertEquals(
            listOf(SearchSource.Saved),
            searchAll("יעד", feed, saved, readLater, sourceFilter = SearchSource.Saved)
                .map { it.source },
        )
        assertEquals(
            listOf(SearchSource.ReadLater),
            searchAll("יעד", feed, saved, readLater, sourceFilter = SearchSource.ReadLater)
                .map { it.source },
        )
        val screen = mainSource("com/galmerom/botbekalut/ui/SearchScreen.kt")
        assertTrue(screen.contains("SEARCH_SOURCE_CHIPS.forEach"))
    }

    // ---- K10-1 + version + excluded ----

    @Test
    fun versionFooterKeptAfterLineSpacing() {
        val drawer = mainSource("com/galmerom/botbekalut/ui/DrawerSheet.kt")
        assertTrue(drawer.contains("גרסה \${BuildConfig.VERSION_NAME}"))
        assertTrue(drawer.contains("color = MaterialTheme.colorScheme.onSurfaceVariant"))
        assertTrue(
            drawer.indexOf("\"ריווח בין השורות\"") <
                drawer.indexOf("גרסה \${BuildConfig.VERSION_NAME}"),
        )
        val app = mainSource("com/galmerom/botbekalut/ui/BotBekalutApp.kt")
        assertTrue(app.contains("ModalDrawerSheet {"))
    }

    @Test
    fun versionIs111AndSigningUnchanged() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 29"))
        assertTrue(gradle.contains("versionName = \"1.1.5\""))
        assertTrue(gradle.contains("keystore.properties"))
    }

    @Test
    fun excludedFeaturesAreNotImplemented() {
        val drawer = mainSource("com/galmerom/botbekalut/ui/DrawerSheet.kt")
        val saved = mainSource("com/galmerom/botbekalut/ui/SavedScreen.kt")
        val search = mainSource("com/galmerom/botbekalut/ui/SearchScreen.kt")
        for (label in listOf(
            "הקרא", "מצב לילה", "חדש מאז", "כותרות בלבד",
            "הזכר לי", "גלריית מדיה", "הודעות מוצמדות", "כל הבוטים ביחד",
        )) {
            assertFalse(label, drawer.contains(label))
            assertFalse(label, saved.contains(label))
            assertFalse(label, search.contains(label))
        }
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
            Paths.get("app", relative.removePrefix("app/")),
            Paths.get("..", relative),
        )
        val path: Path = candidates.first { Files.isRegularFile(it) }
        return path.readText()
    }
}
