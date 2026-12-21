package com.galmerom.botbekalut.domain

import kotlin.math.max
import kotlin.math.min

/** Pixel offset of the zoomed image center from the viewport center. */
data class ZoomOffset(val x: Float, val y: Float) {
    companion object {
        val Zero = ZoomOffset(0f, 0f)
    }
}

data class ZoomSize(val width: Float, val height: Float)

data class ZoomTransform(val scale: Float, val offset: ZoomOffset)

const val MIN_ZOOM_SCALE = 1f
const val MAX_ZOOM_SCALE = 6f

/**
 * Size at which an image with [intrinsic] pixels is displayed inside [viewport]
 * with fit scaling (whole image visible, letterboxed). Falls back to the viewport
 * size while the intrinsic size is not known yet.
 */
fun fittedZoomContentSize(viewport: ZoomSize, intrinsic: ZoomSize): ZoomSize {
    if (viewport.width <= 0f || viewport.height <= 0f ||
        intrinsic.width <= 0f || intrinsic.height <= 0f ||
        !intrinsic.width.isFinite() || !intrinsic.height.isFinite()
    ) {
        return viewport
    }
    val factor = min(viewport.width / intrinsic.width, viewport.height / intrinsic.height)
    return ZoomSize(intrinsic.width * factor, intrinsic.height * factor)
}

/**
 * Limits [offset] so the scaled image cannot be dragged past its own edges.
 * When the scaled image is smaller than the viewport in one direction it stays
 * centered in that direction (offset 0 there).
 */
fun clampZoomOffset(
    offset: ZoomOffset,
    scale: Float,
    viewport: ZoomSize,
    content: ZoomSize,
): ZoomOffset {
    if (scale <= MIN_ZOOM_SCALE) return ZoomOffset.Zero
    val maxX = max(0f, (content.width * scale - viewport.width) / 2f)
    val maxY = max(0f, (content.height * scale - viewport.height) / 2f)
    return ZoomOffset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
}

/**
 * Applies one transform-gesture step.
 *
 * [panChange] is reported in the image's local (pre-scale) coordinates, because the
 * gesture detector sits inside the scaled graphics layer: a finger move of N screen
 * pixels is reported as N / scale. Adding it to the translation as-is therefore
 * moved the image at 1/scale of the finger speed — the slow-pan bug. Multiplying by
 * the scale converts it back to screen pixels, so the image follows the finger 1:1
 * at every zoom level. The result is clamped to the image edges.
 */
fun applyZoomGesture(
    current: ZoomTransform,
    zoomChange: Float,
    panChange: ZoomOffset,
    viewport: ZoomSize,
    content: ZoomSize,
): ZoomTransform {
    val nextScale = (current.scale * zoomChange).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
    if (nextScale <= MIN_ZOOM_SCALE) return ZoomTransform(MIN_ZOOM_SCALE, ZoomOffset.Zero)
    val moved = ZoomOffset(
        x = current.offset.x + panChange.x * nextScale,
        y = current.offset.y + panChange.y * nextScale,
    )
    return ZoomTransform(nextScale, clampZoomOffset(moved, nextScale, viewport, content))
}
