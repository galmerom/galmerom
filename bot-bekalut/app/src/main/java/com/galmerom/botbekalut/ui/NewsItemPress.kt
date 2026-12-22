package com.galmerom.botbekalut.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import com.galmerom.botbekalut.domain.NEWS_ITEM_SELECT_PRESS_MS
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Waits for a continuous [NEWS_ITEM_SELECT_PRESS_MS] press. The timer is cancelled
 * when the pointer lifts, is cancelled by a parent (scroll), or moves past touch slop.
 */
suspend fun PointerInputScope.detectNewsItemSelectPress(
    timeoutMs: Long = NEWS_ITEM_SELECT_PRESS_MS,
    onSelect: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val pointerId = down.id
        val start = down.position
        val slop = viewConfiguration.touchSlop
        var cancelled = false
        val finishedEarly = withTimeoutOrNull(timeoutMs) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == pointerId }
                if (change == null) {
                    cancelled = true
                    return@withTimeoutOrNull true
                }
                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                    cancelled = true
                    return@withTimeoutOrNull true
                }
                val delta = change.position - start
                if (delta.distanceSquared() > slop * slop) {
                    cancelled = true
                    return@withTimeoutOrNull true
                }
            }
            @Suppress("UNREACHABLE_CODE")
            true
        }
        if (finishedEarly == null && !cancelled) {
            onSelect()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                change.consume()
                if (change.changedToUpIgnoreConsumed() || !change.pressed) break
            }
        }
    }
}

/** Tap that does not consume the pointer, so links and buttons still receive the click. */
suspend fun PointerInputScope.detectUnconsumedTap(onTap: () -> Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        val up = waitForUpOrCancellation()
        if (up != null) onTap()
    }
}

private fun Offset.distanceSquared(): Float = x * x + y * y
