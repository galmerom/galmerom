package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.SHARED_VIDEOS_DIR
import com.galmerom.botbekalut.domain.VideoSharePlan
import com.galmerom.botbekalut.domain.isValidVideoRelativePath
import com.galmerom.botbekalut.domain.localFilePathOf
import com.galmerom.botbekalut.domain.sharedVideoCacheFileName
import com.galmerom.botbekalut.domain.videoDownloadMimeType
import com.galmerom.botbekalut.domain.videoDownloadRelativePath
import com.galmerom.botbekalut.domain.videoSharePlan
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.1.2: video download fix (MediaStore.Video.Media under Movies/בוט בקלות
 * instead of MediaStore.Downloads, which rejected the Movies path on
 * Android 10+) and the video share button (direct file vs YouTube link).
 */
class BotBekalutV112VideoDownloadShareTest {

    // ---- Download fix ----

    @Test
    fun downloadRelativePathIsMoviesFolder() {
        assertEquals("Movies/בוט בקלות", videoDownloadRelativePath())
        assertTrue(isValidVideoRelativePath(videoDownloadRelativePath()))
        // The Downloads collection only accepts Download/ paths.
        assertFalse(isValidVideoRelativePath("Download/בוט בקלות"))
    }

    @Test
    fun downloaderUsesVideoCollectionNotDownloads() {
        val source = mainSource("com/galmerom/botbekalut/data/VideoDownloader.kt")
        assertTrue(source.contains("MediaStore.Video.Media.EXTERNAL_CONTENT_URI"))
        assertTrue(source.contains("videoDownloadRelativePath()"))
        assertFalse(source.contains("MediaStore.Downloads"))
        assertTrue(source.contains("MediaStore.Video.Media.IS_PENDING"))
        // Fallback to the app Movies folder and failure handling stay.
        assertTrue(source.contains("saveToAppMovies"))
        assertTrue(source.contains("catch (_: Exception)"))
    }

    @Test
    fun downloadToastFeedbackIsClear() {
        val inline = mainSource("com/galmerom/botbekalut/ui/InlineVideo.kt")
        assertTrue(inline.contains("מוריד…"))
        assertTrue(inline.contains("הסרטון נשמר בסרטים › בוט בקלות"))
        assertTrue(inline.contains("לא ניתן להוריד את הסרטון"))
    }

    @Test
    fun downloadMimeTypes() {
        assertEquals("video/mp4", videoDownloadMimeType("https://example.com/a.mp4?x=1"))
        assertEquals("video/webm", videoDownloadMimeType("https://example.com/a.webm"))
        assertEquals("video/quicktime", videoDownloadMimeType("https://example.com/a.mov"))
    }

    // ---- Share helper ----

    @Test
    fun directVideoFileIsSharedAsFile() {
        val plan = videoSharePlan("https://example.com/clip.mp4")
        assertTrue(plan is VideoSharePlan.FileShare)
        plan as VideoSharePlan.FileShare
        assertEquals("video/mp4", plan.mimeType)
        assertTrue(plan.cacheFileName.endsWith(".mp4"))
        val webm = videoSharePlan("https://example.com/clip.webm?token=1") as VideoSharePlan.FileShare
        assertEquals("video/webm", webm.mimeType)
        assertTrue(webm.cacheFileName.endsWith(".webm"))
    }

    @Test
    fun savedLocalVideoIsSharedAsFile() {
        val plan = videoSharePlan("file:///data/user/0/com.galmerom.botbekalut/files/saved/vid_abc.mp4")
        assertTrue(plan is VideoSharePlan.FileShare)
        assertEquals(
            "/data/user/0/com.galmerom.botbekalut/files/saved/vid_abc.mp4",
            localFilePathOf("file:///data/user/0/com.galmerom.botbekalut/files/saved/vid_abc.mp4"),
        )
    }

    @Test
    fun youtubeLinkIsSharedAsText() {
        for (url in listOf(
            "https://www.youtube.com/watch?v=abc123",
            "https://youtu.be/abc123",
            "https://www.youtube.com/shorts/abc123",
        )) {
            val plan = videoSharePlan(url)
            assertTrue(url, plan is VideoSharePlan.LinkShare)
            assertEquals(url, (plan as VideoSharePlan.LinkShare).url)
        }
        // Other video pages (Vimeo, X) are links too, not downloadable files.
        assertTrue(videoSharePlan("https://vimeo.com/123456789") is VideoSharePlan.LinkShare)
        assertTrue(videoSharePlan("https://x.com/user/status/123") is VideoSharePlan.LinkShare)
        assertEquals(VideoSharePlan.None, videoSharePlan("  "))
    }

    @Test
    fun cacheFileNameIsStableAndDistinct() {
        val a = sharedVideoCacheFileName("https://example.com/clip.mp4")
        assertEquals(a, sharedVideoCacheFileName("https://example.com/clip.mp4"))
        assertNotEquals(a, sharedVideoCacheFileName("https://example.com/other.mp4"))
        assertFalse(a.contains("/"))
        assertEquals("shared_videos", SHARED_VIDEOS_DIR)
    }

    @Test
    fun shareIntentUsesFileProviderAndTextForLinks() {
        val share = mainSource("com/galmerom/botbekalut/ui/VideoShareActions.kt")
        assertTrue(share.contains("Intent.ACTION_SEND"))
        assertTrue(share.contains("type = mimeType"))
        assertTrue(share.contains("Intent.FLAG_GRANT_READ_URI_PERMISSION"))
        assertTrue(share.contains("FileProvider.getUriForFile(context, \"\${context.packageName}.fileprovider\""))
        assertTrue(share.contains("type = \"text/plain\""))
        assertTrue(share.contains("SHARED_VIDEOS_DIR"))
        assertTrue(share.contains("isFile && target.length() > 0L"))
        assertTrue(share.contains("CircularProgressIndicator"))
        val paths = repoFile("app/src/main/res/xml/file_paths.xml")
        assertTrue(paths.contains("path=\"shared_videos/\""))
        assertTrue(paths.contains("path=\"shared/\""))
    }

    @Test
    fun shareButtonOnInlinePreviewSavedAndFullscreen() {
        for (file in listOf(
            "com/galmerom/botbekalut/ui/InlineVideo.kt",
            "com/galmerom/botbekalut/ui/VideoPreview.kt",
            "com/galmerom/botbekalut/ui/SavedScreen.kt",
            "com/galmerom/botbekalut/ui/FullscreenVideo.kt",
            "com/galmerom/botbekalut/ui/FullscreenVideoLaunch.kt",
        )) {
            assertTrue(file, mainSource(file).contains("VideoShareButton("))
        }
    }

    @Test
    fun versionIs112AndSigningUnchanged() {
        val gradle = repoFile("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 28"))
        assertTrue(gradle.contains("versionName = \"1.1.4\""))
        assertTrue(gradle.contains("keystore.properties"))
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
