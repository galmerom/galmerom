package com.galmerom.botbekalut

import com.galmerom.botbekalut.domain.ZoomOffset
import com.galmerom.botbekalut.domain.ZoomSize
import com.galmerom.botbekalut.domain.ZoomTransform
import com.galmerom.botbekalut.domain.applyZoomGesture
import com.galmerom.botbekalut.domain.clampZoomOffset
import com.galmerom.botbekalut.domain.fittedZoomContentSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomPanTest {
    private val viewport = ZoomSize(400f, 800f)
    private val content = ZoomSize(400f, 800f)

    @Test
    fun panFollowsFingerDistanceAtZoomAboveOne() {
        // The gesture reports pan in local (pre-scale) coordinates: a 20px finger
        // move at scale 2 arrives as 10. The image must move the full 20px.
        val atTwo = applyZoomGesture(
            current = ZoomTransform(2f, ZoomOffset.Zero),
            zoomChange = 1f,
            panChange = ZoomOffset(10f, -5f),
            viewport = viewport,
            content = content,
        )
        assertEquals(20f, atTwo.offset.x, 0.001f)
        assertEquals(-10f, atTwo.offset.y, 0.001f)

        val atThree = applyZoomGesture(
            current = ZoomTransform(3f, ZoomOffset.Zero),
            zoomChange = 1f,
            panChange = ZoomOffset(10f, 10f),
            viewport = viewport,
            content = content,
        )
        assertEquals(30f, atThree.offset.x, 0.001f)
        assertEquals(30f, atThree.offset.y, 0.001f)

        val atOneAndHalf = applyZoomGesture(
            current = ZoomTransform(1.5f, ZoomOffset.Zero),
            zoomChange = 1f,
            panChange = ZoomOffset(-20f, 0f),
            viewport = viewport,
            content = content,
        )
        assertEquals(-30f, atOneAndHalf.offset.x, 0.001f)
    }

    @Test
    fun panIsClampedToImageEdges() {
        // Scale 2: scaled content 800x1600 in a 400x800 viewport, so the offset
        // may move at most (800-400)/2=200 horizontally and (1600-800)/2=400 vertically.
        val clamped = applyZoomGesture(
            current = ZoomTransform(2f, ZoomOffset.Zero),
            zoomChange = 1f,
            panChange = ZoomOffset(10_000f, -10_000f),
            viewport = viewport,
            content = content,
        )
        assertEquals(200f, clamped.offset.x, 0.001f)
        assertEquals(-400f, clamped.offset.y, 0.001f)
    }

    @Test
    fun scaledImageSmallerThanViewportStaysCenteredInThatDirection() {
        // Letterboxed image 400x300; at scale 2 it is 800x600, still shorter than
        // the 800px viewport, so vertical offset must stay 0.
        val letterboxed = ZoomSize(400f, 300f)
        val clamped = clampZoomOffset(ZoomOffset(500f, 500f), 2f, viewport, letterboxed)
        assertEquals(200f, clamped.x, 0.001f)
        assertEquals(0f, clamped.y, 0.001f)
    }

    @Test
    fun zoomingBackToOneResetsOffsetAndScaleIsCapped() {
        val reset = applyZoomGesture(
            current = ZoomTransform(2f, ZoomOffset(100f, 100f)),
            zoomChange = 0.4f,
            panChange = ZoomOffset(10f, 10f),
            viewport = viewport,
            content = content,
        )
        assertEquals(1f, reset.scale, 0.001f)
        assertEquals(ZoomOffset.Zero, reset.offset)

        val capped = applyZoomGesture(
            current = ZoomTransform(5f, ZoomOffset.Zero),
            zoomChange = 2f,
            panChange = ZoomOffset.Zero,
            viewport = viewport,
            content = content,
        )
        assertEquals(6f, capped.scale, 0.001f)
    }

    @Test
    fun fittedContentSizeLetterboxesAndFallsBackToViewport() {
        val fitted = fittedZoomContentSize(viewport, ZoomSize(1600f, 900f))
        assertEquals(400f, fitted.width, 0.001f)
        assertEquals(225f, fitted.height, 0.001f)
        assertEquals(viewport, fittedZoomContentSize(viewport, ZoomSize(0f, 0f)))
    }
}
