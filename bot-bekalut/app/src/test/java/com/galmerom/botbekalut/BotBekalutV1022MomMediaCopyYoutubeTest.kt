package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatImage
import com.galmerom.botbekalut.domain.ChatMessage
import com.galmerom.botbekalut.domain.ChatVideo
import com.galmerom.botbekalut.domain.MomArticleLayoutKind
import com.galmerom.botbekalut.domain.MomMedia
import com.galmerom.botbekalut.domain.isPostMediaFile
import com.galmerom.botbekalut.domain.messageFeedbackLayout
import com.galmerom.botbekalut.domain.momArticleLayoutForMessage
import com.galmerom.botbekalut.domain.momMediaByArticleKey
import com.galmerom.botbekalut.domain.momMediaForArticle
import com.galmerom.botbekalut.domain.momMediaWriteMap
import com.galmerom.botbekalut.domain.postCopyArticleText
import com.galmerom.botbekalut.domain.postCopyMediaForArticle
import com.galmerom.botbekalut.domain.postCopyMediaForFeedbackItem
import com.galmerom.botbekalut.domain.postCopyMediaForWholeMessage
import com.galmerom.botbekalut.domain.postCopyPlan
import com.galmerom.botbekalut.domain.postCopyText
import com.galmerom.botbekalut.domain.postMediaFileExtension
import com.galmerom.botbekalut.domain.postMediaMimeType
import com.galmerom.botbekalut.domain.VideoLaunch
import com.galmerom.botbekalut.domain.shouldPlayYoutubeInline
import com.galmerom.botbekalut.domain.videoLaunchFor
import com.galmerom.botbekalut.domain.youtubeEmbedHtml
import com.galmerom.botbekalut.domain.youtubeEmbedUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/**
 * 1.0.22 (task 101): «לאמא» picks store the article's media, the version at
 * the bottom of the side menu, «העתק תמונה» / «העתק פוסט», and the inline
 * YouTube player.
 */
class BotBekalutV1022MomMediaCopyYoutubeTest {

    private fun message(
        content: String,
        images: List<ChatImage> = emptyList(),
        videos: List<ChatVideo> = emptyList(),
        videoUrl: String? = null,
    ) = ChatMessage(
        id = "m1",
        botId = "koreh",
        botName = "קורא",
        publishedAt = 1L,
        content = content,
        images = images,
        videos = videos,
        videoUrl = videoUrl,
    )

    private fun mediaUrls(message: ChatMessage): Map<String, List<String>> =
        momMediaByArticleKey(message).mapValues { (_, media) -> media.map { it.url } }

    // ---- 1. «לאמא» media assignment ----

    @Test
    fun bulletDigestImageAfterEachBulletBelongsToThatBullet() {
        val msg = message(
            content = "**מקור**\n" +
                "• **ראשון:** גוף ראשון [לכתבה](https://example.com/a)\n" +
                "<!--IMG:1-->\n\n" +
                "• **שני:** גוף שני\n" +
                "<!--IMG:2-->\n\n" +
                "• **שלישי:** גוף שלישי",
            images = listOf(
                ChatImage(url = "https://example.com/1.jpg", alt = "אחת"),
                ChatImage(url = "https://example.com/2.jpg", alt = "שתיים"),
            ),
        )
        val layout = momArticleLayoutForMessage(msg)
        assertEquals(MomArticleLayoutKind.BulletDigest, layout.kind)
        assertEquals(
            mapOf(
                "bullet_0" to listOf("https://example.com/1.jpg"),
                "bullet_1" to listOf("https://example.com/2.jpg"),
                "bullet_2" to emptyList(),
            ),
            mediaUrls(msg),
        )
        // The pick itself (what saveMomPick stores) carries the image + alt.
        assertEquals(
            listOf(MomMedia("image", "https://example.com/1.jpg", "אחת")),
            momMediaForArticle(msg, layout.articles[0]),
        )
    }

    @Test
    fun perItemImageNumberIsNotTheItemNumber() {
        // item_7 carries the fifth image; item_8 (last) takes the unmarked
        // rest, so item_7 must hold exactly images[4], never images[7].
        val content = buildString {
            for (index in 0..8) {
                append("## נושא $index\n\nגוף $index\n\n")
                if (index == 7) append("<!--IMG:5-->\n\n")
            }
        }.trim()
        val msg = message(
            content = content,
            images = (1..5).map { ChatImage(url = "https://example.com/$it.jpg") },
        )
        val layout = momArticleLayoutForMessage(msg)
        assertEquals(MomArticleLayoutKind.PerItem, layout.kind)
        assertEquals(
            listOf("https://example.com/5.jpg"),
            mediaUrls(msg)["item_7"],
        )
        assertEquals(
            listOf(
                "https://example.com/1.jpg",
                "https://example.com/2.jpg",
                "https://example.com/3.jpg",
                "https://example.com/4.jpg",
            ),
            mediaUrls(msg)["item_8"],
        )
        assertEquals(emptyList<String>(), mediaUrls(msg)["item_0"])
    }

    @Test
    fun videoMarkerStoresVideoWithPosterThumbNamePageAndDrive() {
        val msg = message(
            content = "**מקור**\n" +
                "• **ראשון:** גוף ראשון\n" +
                "<!--IMG:1-->\n<!--VIDEO:1-->\n\n" +
                "• **שני:** גוף שני\n" +
                "<!--IMG:2-->\n<!--VIDEO:2-->",
            images = listOf(
                ChatImage(url = "https://example.com/poster1.jpg"),
                ChatImage(url = "https://example.com/poster2.jpg"),
            ),
            videos = listOf(
                ChatVideo(
                    url = "https://example.com/v1.mp4",
                    driveId = "drive-1",
                    pageUrl = "https://example.com/page1",
                    name = "סרטון ראשון",
                ),
                ChatVideo(
                    url = "https://example.com/v2.mp4",
                    thumbUrl = "https://example.com/thumb2.jpg",
                    name = "סרטון שני",
                ),
            ),
        )
        val byKey = momMediaByArticleKey(msg)
        // Poster images are not stored as separate images; the first video
        // takes its poster as thumb_url, the second keeps its own thumbUrl.
        assertEquals(
            listOf(
                MomMedia(
                    type = "video",
                    url = "https://example.com/v1.mp4",
                    thumbUrl = "https://example.com/poster1.jpg",
                    name = "סרטון ראשון",
                    pageUrl = "https://example.com/page1",
                    driveId = "drive-1",
                ),
            ),
            byKey["bullet_0"],
        )
        assertEquals(
            listOf(
                MomMedia(
                    type = "video",
                    url = "https://example.com/v2.mp4",
                    thumbUrl = "https://example.com/thumb2.jpg",
                    name = "סרטון שני",
                ),
            ),
            byKey["bullet_1"],
        )
        // Stored map: exact keys, in the delivery script's names.
        val stored = momMediaWriteMap(byKey.getValue("bullet_0").single())
        assertEquals(
            listOf("type", "url", "thumb_url", "name", "page_url", "drive_id"),
            stored.keys.toList(),
        )
        assertEquals("video", stored["type"])
        assertEquals("https://example.com/poster1.jpg", stored["thumb_url"])
        assertEquals("drive-1", stored["drive_id"])
    }

    @Test
    fun markerBeforeFirstArticleAndUnderSectionHeadingGoesToFollowing() {
        val beforeFirst = message(
            content = "<!--IMG:1-->\n**מקור**\n" +
                "• **ראשון:** גוף ראשון\n\n" +
                "• **שני:** גוף שני\n<!--IMG:2-->",
            images = listOf(
                ChatImage(url = "https://example.com/1.jpg"),
                ChatImage(url = "https://example.com/2.jpg"),
            ),
        )
        assertEquals(
            mapOf(
                "bullet_0" to listOf("https://example.com/1.jpg"),
                "bullet_1" to listOf("https://example.com/2.jpg"),
            ),
            mediaUrls(beforeFirst),
        )

        val underHeading = message(
            content = "• **ראשון:** גוף ראשון\n\n" +
                "**מקור שני**\n<!--IMG:1-->\n• **שני:** גוף שני\n\n" +
                "• **שלישי:** גוף שלישי",
            images = listOf(ChatImage(url = "https://example.com/1.jpg")),
        )
        assertEquals(
            mapOf(
                "bullet_0" to emptyList(),
                "bullet_1" to listOf("https://example.com/1.jpg"),
                "bullet_2" to emptyList(),
            ),
            mediaUrls(underHeading),
        )
    }

    @Test
    fun markerBeforeDetailsExpansionBelongsToThatArticle() {
        val msg = message(
            content = "**מקור**\n" +
                "• **ראשון:** גוף ראשון\n" +
                "<!--IMG:1-->\n" +
                ":::details הרחבה\nגוף ההרחבה\n:::\n\n" +
                "• **שני:** גוף שני",
            images = listOf(ChatImage(url = "https://example.com/1.jpg")),
        )
        assertEquals(
            mapOf(
                "bullet_0" to listOf("https://example.com/1.jpg"),
                "bullet_1" to emptyList(),
            ),
            mediaUrls(msg),
        )
    }

    @Test
    fun wholeMessageKeepsAllMediaAndDuplicatesAreRemoved() {
        val msg = message(
            content = "ידיעה אחת [לכתבה](https://example.com/a)\n" +
                "<!--IMG:1-->\n<!--VIDEO:1-->",
            images = listOf(
                ChatImage(url = "https://example.com/1.jpg"),
                ChatImage(url = "https://example.com/2.jpg"),
            ),
            videos = listOf(ChatVideo(url = "https://example.com/v.mp4")),
            videoUrl = "https://example.com/v.mp4",
        )
        val layout = momArticleLayoutForMessage(msg)
        assertEquals(MomArticleLayoutKind.WholeMessage, layout.kind)
        assertEquals(
            listOf(
                "https://example.com/v.mp4",
                "https://example.com/2.jpg",
            ),
            momMediaForArticle(msg, layout.articles.single()).map { it.url },
        )
    }

    @Test
    fun unmarkedImageBelongsToLastArticleOnlyAndNoCrossArticleDuplicates() {
        val unmarked = message(
            content = "**מקור**\n• **ראשון:** גוף\n\n• **שני:** גוף",
            images = listOf(ChatImage(url = "https://example.com/1.jpg")),
        )
        assertEquals(
            mapOf(
                "bullet_0" to emptyList(),
                "bullet_1" to listOf("https://example.com/1.jpg"),
            ),
            mediaUrls(unmarked),
        )

        val repeated = message(
            content = "**מקור**\n• **ראשון:** גוף\n<!--IMG:1-->\n\n" +
                "• **שני:** גוף\n<!--IMG:1-->\n\n• **שלישי:** גוף",
            images = listOf(ChatImage(url = "https://example.com/1.jpg")),
        )
        assertEquals(
            mapOf(
                "bullet_0" to listOf("https://example.com/1.jpg"),
                "bullet_1" to emptyList(),
                "bullet_2" to emptyList(),
            ),
            mediaUrls(repeated),
        )
    }

    @Test
    fun inlineMarkdownImageAndOutOfRangeMarkers() {
        val msg = message(
            content = "## נושא אחד\n\nגוף אחד\n\n" +
                "![גרף](https://example.com/chart.png)\n\n" +
                "## נושא שתיים\n\nגוף שתיים\n\n<!--IMG:9-->\n<!--VIDEO:9-->",
            images = listOf(ChatImage(url = "https://example.com/1.jpg")),
        )
        // The inline image belongs to its item; out-of-range markers are
        // ignored and the unmarked image lands on the last article.
        assertEquals(
            mapOf(
                "item_0" to listOf("https://example.com/chart.png"),
                "item_1" to listOf("https://example.com/1.jpg"),
            ),
            mediaUrls(msg),
        )
    }

    @Test
    fun storedMediaMapsOmitBlankOptionalKeys() {
        assertEquals(
            mapOf("type" to "image", "url" to "https://example.com/i.jpg"),
            momMediaWriteMap(MomMedia("image", "https://example.com/i.jpg")),
        )
        assertEquals(
            mapOf(
                "type" to "image",
                "url" to "https://example.com/i.jpg",
                "alt" to "תמונה",
            ),
            momMediaWriteMap(MomMedia("image", "https://example.com/i.jpg", "תמונה")),
        )
        assertEquals(
            mapOf("type" to "video", "url" to "https://example.com/v.mp4"),
            momMediaWriteMap(MomMedia("video", "https://example.com/v.mp4")),
        )
    }

    // ---- 2. Version in the side menu ----

    @Test
    fun sideMenuShowsVersionFromBuildConfigPinnedAtBottom() {
        val drawer = mainSource("com/galmerom/botbekalut/ui/DrawerSheet.kt")
        assertTrue(drawer.contains("BuildConfig.VERSION_NAME"))
        assertTrue(drawer.contains("גרסה \${BuildConfig.VERSION_NAME}"))
        assertFalse(drawer.contains("גרסה 1.0."))
        // Pinned below the scrollable menu, subtle small text.
        assertTrue(drawer.contains("fillMaxHeight()"))
        assertTrue(drawer.contains(".weight(1f)"))
        assertTrue(drawer.contains("verticalScroll"))
        assertTrue(drawer.contains("onSurfaceVariant"))
        assertTrue(
            drawer.indexOf("יציאה") < drawer.indexOf("BuildConfig.VERSION_NAME"),
        )
    }

    // ---- 3. Copy image / copy post ----

    @Test
    fun postCopyTextKeepsLinksAndRemovesMarkers() {
        val text = postCopyText(
            "**כותרת** גוף [לכתבה](https://example.com/a)\n" +
                "<!--IMG:1-->\n\nשורה שנייה\n<!--VIDEO:1-->",
        )
        assertTrue(text.contains("[לכתבה](https://example.com/a)"))
        assertFalse(text.contains("IMG:"))
        assertFalse(text.contains("VIDEO:"))
        assertTrue(text.contains("שורה שנייה"))
    }

    @Test
    fun articleCopyTextRewritesLinksToMarkdownForm() {
        val msg = message(
            content = "**מקור**\n" +
                "• **ראשון:** גוף [לכתבה](https://example.com/a)\n<!--IMG:1-->\n\n" +
                "• **שני:** גוף שני",
            images = listOf(ChatImage(url = "https://example.com/1.jpg")),
        )
        val article = momArticleLayoutForMessage(msg).articles[0]
        val text = postCopyArticleText(msg, article)
        assertTrue(text.contains("[לכתבה](https://example.com/a)"))
        assertFalse(text.contains("(https://example.com/a) ["))
        assertFalse(text.contains("IMG:"))
    }

    @Test
    fun copyMediaPerArticleRowVersusWholeMessageRow() {
        val msg = message(
            content = "**מקור**\n• **ראשון:** גוף\n<!--IMG:1-->\n\n" +
                "• **שני:** גוף\n<!--IMG:2-->",
            images = listOf(
                ChatImage(url = "https://example.com/1.jpg"),
                ChatImage(url = "https://example.com/2.jpg"),
            ),
        )
        val articles = momArticleLayoutForMessage(msg).articles
        assertEquals(
            listOf("https://example.com/1.jpg"),
            postCopyMediaForArticle(msg, articles[0]).map { it.url },
        )
        assertEquals(
            listOf("https://example.com/2.jpg"),
            postCopyMediaForArticle(msg, articles[1]).map { it.url },
        )
        assertEquals(
            listOf("https://example.com/1.jpg", "https://example.com/2.jpg"),
            postCopyMediaForWholeMessage(msg).map { it.url },
        )
    }

    @Test
    fun copyMediaForFeedbackItemRow() {
        val msg = message(
            content = "## נושא אחד\n\nגוף אחד\n\n<!--IMG:1-->\n\n" +
                "## נושא שתיים\n\nגוף שתיים\n\n<!--IMG:2-->",
            images = listOf(
                ChatImage(url = "https://example.com/1.jpg"),
                ChatImage(url = "https://example.com/2.jpg"),
            ),
        )
        val items = messageFeedbackLayout(msg).items
        assertEquals(2, items.size)
        assertEquals(
            listOf("https://example.com/1.jpg"),
            postCopyMediaForFeedbackItem(msg, items[0], items).map { it.url },
        )
        assertEquals(
            listOf("https://example.com/2.jpg"),
            postCopyMediaForFeedbackItem(msg, items[1], items).map { it.url },
        )
    }

    @Test
    fun nonDirectVideoLinkGoesIntoTextNotAsFile() {
        val plan = postCopyPlan(
            text = "גוף הפוסט",
            media = listOf(
                MomMedia("image", "https://example.com/i.png"),
                MomMedia("video", "https://www.youtube.com/watch?v=abc123"),
                MomMedia("video", "https://example.com/v.mp4"),
                MomMedia("video", "https://example.com/live.m3u8"),
                MomMedia(
                    type = "video",
                    url = "https://example.com/page",
                    pageUrl = "https://x.com/user/status/1",
                ),
            ),
        )
        assertEquals(
            listOf("https://example.com/i.png", "https://example.com/v.mp4"),
            plan.fileMedia.map { it.url },
        )
        assertEquals(
            listOf(
                "https://www.youtube.com/watch?v=abc123",
                "https://example.com/live.m3u8",
                "https://x.com/user/status/1",
            ),
            plan.linkUrls,
        )
        assertTrue(plan.text.startsWith("גוף הפוסט"))
        assertTrue(plan.text.contains("https://www.youtube.com/watch?v=abc123"))
        assertTrue(plan.text.contains("https://x.com/user/status/1"))
        assertTrue(isPostMediaFile(MomMedia("video", "https://example.com/v.webm")))
        assertFalse(isPostMediaFile(MomMedia("video", "https://youtu.be/abc123")))
        assertEquals(
            "image/png",
            postMediaMimeType(MomMedia("image", "https://example.com/i.png")),
        )
        assertEquals(
            "video/mp4",
            postMediaMimeType(MomMedia("video", "https://example.com/v.mp4")),
        )
        assertEquals(
            ".mp4",
            postMediaFileExtension(MomMedia("video", "https://example.com/v.mp4")),
        )
    }

    @Test
    fun copyImageMenuFileProviderAndManifest() {
        val menu = mainSource("com/galmerom/botbekalut/ui/MediaSaveGestures.kt")
        assertTrue(menu.contains("onCopy"))
        assertTrue(menu.contains("העתק תמונה"))
        assertTrue(menu.contains("שמור בשמורים"))
        assertTrue(menu.contains("onSave != null || onCopy != null"))

        val messageView = mainSource("com/galmerom/botbekalut/ui/MessageView.kt")
        assertTrue(messageView.contains("copyImageToClipboard(context, url, scope)"))

        val manifest = repoFile("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("androidx.core.content.FileProvider"))
        assertTrue(manifest.contains("android:exported=\"false\""))
        assertTrue(manifest.contains("android:grantUriPermissions=\"true\""))
        assertTrue(manifest.contains("\${applicationId}.fileprovider"))
        assertTrue(manifest.contains("@xml/file_paths"))

        val paths = repoFile("app/src/main/res/xml/file_paths.xml")
        assertTrue(paths.contains("<cache-path"))
        assertTrue(paths.contains("path=\"shared/\""))
        assertFalse(paths.contains("files-path"))
        assertFalse(paths.contains("external"))

        val actions = mainSource("com/galmerom/botbekalut/ui/PostCopyActions.kt")
        assertTrue(actions.contains("ClipData.newUri"))
        assertTrue(actions.contains("התמונה הועתקה"))
        assertTrue(actions.contains("לא ניתן להעתיק את התמונה"))
        assertTrue(actions.contains("cacheDir"))
        assertTrue(actions.contains("\${context.packageName}.fileprovider"))
    }

    @Test
    fun copyPostIconAtPhysicalRightEndOfActionRows() {
        val row = mainSource("com/galmerom/botbekalut/ui/MomPickButton.kt")
        assertTrue(row.contains("Icons.Outlined.ContentCopy"))
        assertTrue(row.contains("contentDescription = \"העתק פוסט\""))
        assertTrue(row.contains("Modifier.size(17.dp)"))
        assertTrue(row.contains(".size(40.dp)"))
        assertTrue(row.contains("onSurfaceVariant"))
        // RTL: the first child lands at the physical right edge; the weighted
        // spacer after it pushes «לאמא» and the thumbs to the physical left.
        val actionRow = row.substring(row.indexOf("fun ArticleActionRow"))
        val copyIndex = actionRow.indexOf("CopyPostButton(")
        val spacerIndex = actionRow.indexOf("Spacer(Modifier.weight(1f))")
        val momIndex = actionRow.indexOf("MomPickButton(status")
        val thumbsIndex = actionRow.indexOf("FeedbackButtons(")
        assertTrue(copyIndex in 0 until spacerIndex)
        assertTrue(spacerIndex < momIndex)
        assertTrue(momIndex < thumbsIndex)
        assertTrue(actionRow.contains("Arrangement.End"))

        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(chat.contains("CopyPostButton("))
        assertTrue(chat.contains("copyWholePost(share = false)"))
        assertTrue(chat.contains("copyWholePost(share = true)"))

        val actions = mainSource("com/galmerom/botbekalut/ui/PostCopyActions.kt")
        assertTrue(actions.contains("clip.addItem"))
        assertTrue(actions.contains("ClipDescription"))
        assertTrue(actions.contains("Intent.ACTION_SEND_MULTIPLE"))
        assertTrue(actions.contains("Intent.ACTION_SEND"))
        assertTrue(actions.contains("Intent.EXTRA_TEXT"))
        assertTrue(actions.contains("Intent.EXTRA_STREAM"))
        assertTrue(actions.contains("FLAG_GRANT_READ_URI_PERMISSION"))
        assertTrue(actions.contains("Intent.createChooser"))
        assertTrue(actions.contains("שתף את כל הפוסט"))
        assertTrue(actions.contains("מכין וידאו…"))
        assertTrue(actions.contains("הפוסט הועתק"))
    }

    // ---- 4. Inline YouTube player ----

    @Test
    fun youtubeEmbedUrlForWatchShortsAndShortLinks() {
        val expected =
            "https://www.youtube.com/embed/abc123?autoplay=1&playsinline=1&rel=0"
        assertEquals(
            expected,
            youtubeEmbedUrl("https://www.youtube.com/watch?v=abc123&t=5"),
        )
        assertEquals(expected, youtubeEmbedUrl("https://youtu.be/abc123"))
        assertEquals(
            expected,
            youtubeEmbedUrl("https://www.youtube.com/shorts/abc123"),
        )
        assertEquals(
            expected,
            youtubeEmbedUrl("https://music.youtube.com/watch?v=abc123"),
        )
        assertEquals(
            expected,
            youtubeEmbedUrl("https://www.youtube.com/embed/abc123"),
        )
    }

    @Test
    fun nonYoutubeLinksDoNotPlayInline() {
        assertNull(youtubeEmbedUrl("https://x.com/user/status/123"))
        assertNull(youtubeEmbedUrl("https://example.com/v.mp4"))
        assertFalse(shouldPlayYoutubeInline("https://x.com/user/status/123"))
        assertFalse(shouldPlayYoutubeInline("https://example.com/v.mp4"))
        // 1.1.1 (V1-1): YouTube no longer plays inline either; it opens
        // fullscreen through the shared helper.
        assertFalse(shouldPlayYoutubeInline("https://youtu.be/abc123"))
        assertFalse(
            shouldPlayYoutubeInline("https://www.youtube.com/watch?v=abc123"),
        )
        assertEquals(
            VideoLaunch.FullscreenEmbed,
            videoLaunchFor("https://youtu.be/abc123"),
        )
    }

    @Test
    fun youtubeEmbedHtmlHostsAutoplayingIframe() {
        val html = youtubeEmbedHtml("abc123")
        assertTrue(html.contains("<iframe"))
        assertTrue(
            html.contains(
                "https://www.youtube.com/embed/abc123?autoplay=1&playsinline=1&rel=0",
            ),
        )
        assertTrue(html.contains("allowfullscreen"))
    }

    @Test
    fun videoPreviewOpensYoutubeFullscreenWithFallback() {
        // 1.1.1 (V1-1/V1-2): the card tap routes through the shared
        // fullscreen helper; the embed WebView lives in the fullscreen
        // dialog, never inline in the card.
        val preview = mainSource("com/galmerom/botbekalut/ui/VideoPreview.kt")
        assertTrue(preview.contains("rememberFullscreenVideoLauncher()"))
        assertTrue(preview.contains("videoLauncher.launch(url, knownVideoCard = true)"))
        assertFalse(preview.contains("YoutubeInlinePlayer"))
        assertTrue(preview.contains("aspectRatio(16f / 9f)"))
        // Long-press save on the preview card is unchanged.
        assertTrue(preview.contains("canSaveVideoUrlToSaved(url)"))
        assertTrue(preview.contains("MediaWithSaveMenu("))
        val launch = mainSource("com/galmerom/botbekalut/ui/FullscreenVideoLaunch.kt")
        assertTrue(launch.contains("WebView"))
        assertTrue(launch.contains("javaScriptEnabled = true"))
        assertTrue(launch.contains("domStorageEnabled = true"))
        assertTrue(launch.contains("mediaPlaybackRequiresUserGesture = false"))
        assertTrue(launch.contains("loadDataWithBaseURL"))
        assertTrue(launch.contains("onShowCustomView"))
        assertTrue(launch.contains("onHideCustomView"))
        assertTrue(launch.contains("פתח ביוטיוב"))
        assertTrue(launch.contains("destroy()"))
        assertTrue(launch.contains("DialogProperties("))
    }

    // ---- Version ----

    @Test
    fun versionIs1022AndSigningStillReadsKeystoreProperties() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 27"))
        assertTrue(gradle.contains("versionName = \"1.1.3\""))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(gradle.contains("buildConfig = true"))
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
