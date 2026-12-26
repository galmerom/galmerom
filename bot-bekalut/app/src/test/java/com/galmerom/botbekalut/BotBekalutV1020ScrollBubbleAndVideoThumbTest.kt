package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.resolveVideoPreviewThumbUrl
import com.galmerom.botbekalut.domain.scrollPercentBubbleY
import com.galmerom.botbekalut.domain.youtubeThumbnailUrl
import com.galmerom.botbekalut.domain.youtubeVideoId
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_BASELINE_OFFSET_DP
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_DIAMETER_DP
import com.galmerom.botbekalut.ui.GLOSSARY_DOT_SPACING_DP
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
 * 1.0.20 (task 091): the scroll percent bubble sits at the left edge, just
 * above the scrollbar thumb (just below it near 0%), instead of 28dp into
 * the feed text centered on the thumb; and external video links (for example
 * an X post) show their Firestore `thumb_url` in the preview card instead of
 * an empty light-blue box. Glossary dots, signing and direct-file playback
 * are unchanged.
 */
class BotBekalutV1020ScrollBubbleAndVideoThumbTest {

    // ---- Bubble placement (pure helper, pixel values) ----

    private fun bubbleY(thumbTopPx: Float, thumbPx: Float = 120f): Float =
        scrollPercentBubbleY(
            thumbTopPx = thumbTopPx,
            thumbBottomPx = thumbTopPx + thumbPx,
            bubbleHeightPx = 22f,
            gapPx = 4f,
            padPx = 8f,
            heightPx = 1000f,
        )

    @Test
    fun bubbleSitsAboveThumbMidScroll() {
        val thumbTopPx = 500f
        val y = bubbleY(thumbTopPx)
        // Directly above the thumb with the 4px gap.
        assertEquals(thumbTopPx, y + 22f + 4f, 0.001f)
        assertTrue(y >= 8f)
    }

    @Test
    fun bubbleFlipsBelowThumbAtTop() {
        // 0%: thumb top at the track top, no room above.
        val y = bubbleY(thumbTopPx = 8f)
        assertEquals(8f + 120f + 4f, y, 0.001f)
        // Inside the track and not covering the thumb.
        assertTrue(y >= 8f + 120f)
        assertTrue(y + 22f <= 1000f - 8f)
    }

    @Test
    fun bubbleStaysAboveThumbAndInsideTrackAtBottom() {
        // 100%: thumb bottom at the track bottom.
        val thumbPx = 120f
        val thumbTopPx = 1000f - 8f - thumbPx
        val y = bubbleY(thumbTopPx, thumbPx)
        assertEquals(thumbTopPx, y + 22f + 4f, 0.001f)
        assertTrue(y >= 8f)
        assertTrue(y + 22f <= 1000f - 8f)
    }

    @Test
    fun bubbleIsClampedInsideTrackWhenFlipWouldOverflow() {
        // Tiny track: the flipped position would fall outside, clamp wins.
        val y = scrollPercentBubbleY(
            thumbTopPx = 8f,
            thumbBottomPx = 48f,
            bubbleHeightPx = 22f,
            gapPx = 4f,
            padPx = 8f,
            heightPx = 60f,
        )
        assertTrue(y >= 8f)
        assertTrue(y + 22f <= 60f - 8f)
    }

    @Test
    fun bubbleSourceIsAtLeftEdgeCompactAndHasNoPointerInput() {
        val scrollbar = mainSource("com/galmerom/botbekalut/ui/FeedScrollbar.kt")
        assertTrue(scrollbar.contains("scrollPercentBubbleY("))
        assertTrue(scrollbar.contains("uiConfig.scrollBubbleOffsetXDp.dp.roundToPx()"))
        assertFalse(scrollbar.contains("28.dp"))
        assertTrue(scrollbar.contains(".padding(horizontal = 4.dp, vertical = 1.dp)"))
        assertTrue(scrollbar.contains("scrollPercentLabel(bubbleProgress)"))
        // The bubble Box itself still has no pointer input.
        val bubble = scrollbar.substringAfter("scrollPercentVisible(scrollable")
        assertFalse(bubble.contains("pointerInput"))
    }

    // ---- Video preview thumbnail resolution ----

    @Test
    fun externalVideoLinkUsesExplicitThumbUrl() {
        assertEquals(
            "https://pbs.twimg.com/amplify_video_thumb/1/img/a.jpg",
            resolveVideoPreviewThumbUrl(
                url = "https://x.com/user/status/123",
                thumbUrl = "https://pbs.twimg.com/amplify_video_thumb/1/img/a.jpg",
            ),
        )
        // Surrounding whitespace is trimmed.
        assertEquals(
            "https://pbs.twimg.com/amplify_video_thumb/1/img/a.jpg",
            resolveVideoPreviewThumbUrl(
                url = "https://x.com/user/status/123",
                thumbUrl = "  https://pbs.twimg.com/amplify_video_thumb/1/img/a.jpg  ",
            ),
        )
    }

    @Test
    fun youtubeWithoutThumbUrlUsesYoutubeThumbnail() {
        val url = "https://www.youtube.com/watch?v=abc123XYZ_-"
        assertEquals(
            youtubeThumbnailUrl(youtubeVideoId(url)!!),
            resolveVideoPreviewThumbUrl(url = url, thumbUrl = ""),
        )
        // A whitespace-only thumb_url counts as blank.
        assertEquals(
            youtubeThumbnailUrl(youtubeVideoId(url)!!),
            resolveVideoPreviewThumbUrl(url = url, thumbUrl = "   "),
        )
    }

    @Test
    fun youtubeWithExplicitThumbUrlPrefersThumbUrl() {
        assertEquals(
            "https://example.com/thumb.jpg",
            resolveVideoPreviewThumbUrl(
                url = "https://www.youtube.com/watch?v=abc123XYZ_-",
                thumbUrl = "https://example.com/thumb.jpg",
            ),
        )
    }

    @Test
    fun nonYoutubeWithoutThumbUrlHasNoThumbnail() {
        assertNull(
            resolveVideoPreviewThumbUrl(url = "https://x.com/user/status/123", thumbUrl = ""),
        )
        assertNull(
            resolveVideoPreviewThumbUrl(url = "https://x.com/user/status/123", thumbUrl = "  "),
        )
    }

    @Test
    fun previewAndChatScreenPassThumbUrlAndDirectBranchUnchanged() {
        val preview = mainSource("com/galmerom/botbekalut/ui/VideoPreview.kt")
        assertTrue(preview.contains("thumbUrl: String = \"\""))
        assertTrue(preview.contains("resolveVideoPreviewThumbUrl(url, thumbUrl)"))
        assertTrue(preview.contains("remember(url, thumbUrl)"))

        val chat = mainSource("com/galmerom/botbekalut/ui/ChatScreen.kt")
        assertTrue(
            chat.contains("val previewThumb = clip.thumbUrl.ifBlank { poster?.url.orEmpty() }"),
        )
        assertTrue(chat.contains("thumbUrl = previewThumb"))
        // Poster repeated above the card only when not used as its thumbnail.
        assertTrue(
            chat.contains(
                "poster != null && poster.url.isNotBlank() && clip.thumbUrl.isNotBlank() && poster.url != clip.thumbUrl",
            ),
        )
        assertTrue(chat.contains("val link = clip.pageUrl.ifBlank { clip.url }"))
        // Direct files still play inline, poster as thumbnail when thumb is blank.
        assertTrue(chat.contains("if (isDirectVideo(clip.url))"))
        assertTrue(chat.contains("clip.copy(thumbUrl = poster.url)"))
        assertTrue(chat.contains("InlineVideo("))
    }

    // ---- Version, signing, glossary unchanged ----

    @Test
    fun versionIs1021AndSigningStillReadsKeystoreProperties() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 22"))
        assertTrue(gradle.contains("versionName = \"1.0.21\""))
        assertTrue(gradle.contains("keystore.properties"))
    }

    @Test
    fun glossaryDotGeometryUnchanged() {
        assertEquals(4.6f, GLOSSARY_DOT_DIAMETER_DP, 0.001f)
        assertEquals(10.5f, GLOSSARY_DOT_SPACING_DP, 0.001f)
        assertEquals(3.6f, GLOSSARY_DOT_BASELINE_OFFSET_DP, 0.001f)
        val color = mainSource("com/galmerom/botbekalut/ui/theme/Color.kt")
        assertTrue(color.contains("val GlossaryUnderlineGreen = Color(0xFF7EC89A)"))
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
