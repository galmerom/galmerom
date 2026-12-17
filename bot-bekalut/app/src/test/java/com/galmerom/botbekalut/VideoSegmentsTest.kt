package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ChatVideo
import com.galmerom.botbekalut.domain.VideoSegment
import com.galmerom.botbekalut.domain.displayName
import com.galmerom.botbekalut.domain.isDirectVideo
import com.galmerom.botbekalut.domain.splitByVideoMarkers
import com.galmerom.botbekalut.domain.stripVideoMarkers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSegmentsTest {
    @Test
    fun markersInOrderSplitTextAndVideos() {
        val content = "פתיח\n<!--VIDEO:1-->\nאמצע\n<!--VIDEO:2-->\nסוף"
        val segments = splitByVideoMarkers(content, 2)
        assertEquals(
            listOf("פתיח", "אמצע", "סוף"),
            segments.filterIsInstance<VideoSegment.Text>().map { it.markdown },
        )
        assertEquals(listOf(0, 1), segments.filterIsInstance<VideoSegment.Video>().map { it.index })
    }

    @Test
    fun outOfOrderAndDuplicatesDoNotAppendAgain() {
        val content = "א\n<!--VIDEO:2-->\nב\n<!--VIDEO:2-->\nג\n<!--VIDEO:1-->"
        val videos = splitByVideoMarkers(content, 2).filterIsInstance<VideoSegment.Video>().map { it.index }
        assertEquals(listOf(1, 1, 0), videos)
    }

    @Test
    fun noMarkersAppendEveryVideo() {
        val segments = splitByVideoMarkers("רק טקסט", 2)
        assertEquals(VideoSegment.Text("רק טקסט"), segments.first())
        assertEquals(listOf(0, 1), segments.filterIsInstance<VideoSegment.Video>().map { it.index })
    }

    @Test
    fun outOfRangeMarkersAreDropped() {
        val content = "שורה\n<!--VIDEO:9-->\n<!--VIDEO:0-->\nעוד"
        val segments = splitByVideoMarkers(content, 1)
        assertEquals(listOf("שורה", "עוד"), segments.filterIsInstance<VideoSegment.Text>().map { it.markdown })
        assertEquals(listOf(0), segments.filterIsInstance<VideoSegment.Video>().map { it.index })
        assertFalse(stripVideoMarkers(content).contains("VIDEO"))
    }

    @Test
    fun crlfAndSplitPartKeepOnlyThatPartsMarker() {
        val part = "חלק\r\n<!--VIDEO:1-->\r\nהמשך"
        val segments = splitByVideoMarkers(part, 1)
        assertTrue(segments[0] is VideoSegment.Text && (segments[0] as VideoSegment.Text).markdown == "חלק")
        assertEquals(0, (segments[1] as VideoSegment.Video).index)
        assertEquals("המשך", (segments[2] as VideoSegment.Text).markdown)
    }

    @Test
    fun imageAndVideoMarkersStayInDocumentOrder() {
        val content = "פתיח\n<!--IMG:1-->\nאמצע\n<!--VIDEO:1-->\nסוף"
        val segments = splitByVideoMarkers(content, videoCount = 1, imageCount = 1)
        assertEquals(
            listOf(
                VideoSegment.Text("פתיח"),
                VideoSegment.Image(0),
                VideoSegment.Text("אמצע"),
                VideoSegment.Video(0),
                VideoSegment.Text("סוף"),
            ),
            segments,
        )
        val unmarked = splitByVideoMarkers("רק טקסט", videoCount = 1, imageCount = 1)
        assertTrue(unmarked.none { it is VideoSegment.Image })
        assertEquals(listOf(0), unmarked.filterIsInstance<VideoSegment.Video>().map { it.index })
        val dropped = splitByVideoMarkers("לפני\n<!--IMG:9-->\nאחרי", videoCount = 0, imageCount = 1)
        assertEquals(listOf("לפני", "אחרי"), dropped.filterIsInstance<VideoSegment.Text>().map { it.markdown })
        assertTrue(dropped.none { it is VideoSegment.Image })
        val mixed = "שורה\r\n<!--IMG:1-->\r\n<!--VIDEO:1-->\r\nסוף"
        assertEquals("שורה\nסוף", stripVideoMarkers(mixed))
        assertFalse(stripVideoMarkers(mixed).contains("IMG"))
        assertFalse(stripVideoMarkers(mixed).contains("VIDEO"))
        val crlf = splitByVideoMarkers("חלק\r\n<!--IMG:1-->\r\nהמשך", videoCount = 0, imageCount = 1)
        assertEquals(VideoSegment.Text("חלק"), crlf[0])
        assertEquals(VideoSegment.Image(0), crlf[1])
        assertEquals(VideoSegment.Text("המשך"), crlf[2])
    }

    @Test
    fun imageDirectlyBeforeVideoBecomesItsPoster() {
        val content = "טקסט\n<!--IMG:1-->\n<!--VIDEO:1-->\nסוף"
        val segments = splitByVideoMarkers(content, videoCount = 1, imageCount = 1)
        assertEquals(
            listOf(
                VideoSegment.Text("טקסט"),
                VideoSegment.Video(index = 0, posterImageIndex = 0),
                VideoSegment.Text("סוף"),
            ),
            segments,
        )
    }

    @Test
    fun imageSeparatedFromVideoByTextStaysSeparate() {
        val content = "<!--IMG:1-->\nבין\n<!--VIDEO:1-->"
        val segments = splitByVideoMarkers(content, videoCount = 1, imageCount = 1)
        assertEquals(
            listOf(
                VideoSegment.Image(0),
                VideoSegment.Text("בין"),
                VideoSegment.Video(0),
            ),
            segments,
        )
    }

    @Test
    fun directUrlsAndDisplayNames() {
        assertTrue(isDirectVideo("https://cdn.example.com/a.mp4"))
        assertTrue(isDirectVideo("https://cdn.example.com/a.webm?x=1"))
        assertTrue(isDirectVideo("https://cdn.example.com/live.m3u8"))
        assertTrue(isDirectVideo("https://cdn.example.com/clip.MOV"))
        assertFalse(isDirectVideo("https://www.youtube.com/watch?v=abc"))
        assertFalse(isDirectVideo("https://x.com/i/status/1"))
        assertEquals("בוקר", displayName(ChatVideo(url = "https://x/a.mp4", name = "בוקר")))
        assertEquals("a.mp4", displayName(ChatVideo(url = "https://cdn.example.com/a.mp4?t=1")))
    }
}
