package com.galmerom.botbekalut.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isConsumed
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

/**
 * Tap interceptor used only while a news-item selection is active, on a
 * message/block that is not the selected item. It watches the
 * [PointerEventPass.Initial] pass, so it sees the tap before the child
 * `SelectionContainer`, links, or buttons can swallow it in the Main pass.
 * A confirmed tap (up within the long-press timeout, without moving past
 * touch slop) consumes the up event, so no native text-selection handles
 * open and no link/button fires, and then runs [onTap] to clear the blue
 * selection. Scrolls (past slop) and long presses (past the timeout, e.g.
 * the 3-second press that selects another item) are left untouched.
 */
suspend fun PointerInputScope.detectSelectionClearTap(onTap: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(
            requireUnconsumed = false,
            pass = PointerEventPass.Initial,
        )
        // The down was already consumed upstream; not ours to claim.
        if (down.isConsumed) return@awaitEachGesture
        val pointerId = down.id
        val start = down.position
        val slop = viewConfiguration.touchSlop
        var tapUp: PointerInputChange? = null
        var aborted = false
        val finished = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == pointerId }
                if (change == null) {
                    aborted = true
                    break
                }
                val delta = change.position - start
                if (delta.distanceSquared() > slop * slop) {
                    aborted = true
                    break
                }
                if (change.changedToUpIgnoreConsumed()) {
                    tapUp = change
                    break
                }
                if (!change.pressed) {
                    aborted = true
                    break
                }
            }
            true
        }
        val up = tapUp
        if (finished != null && !aborted && up != null) {
            up.consume()
            onTap()
        }
    }
}

/**
 * Tap that nobody else consumed, watched on the [PointerEventPass.Final]
 * pass. Used at screen level while a news-item selection is active: a tap
 * in the gaps between messages, on a day/routine header, or on the top bar
 * reaches Final unconsumed and clears the selection, while taps on buttons,
 * links, the selected item's action bar, or selectable text are consumed by
 * their owners first and do not clear it here. Long presses and scrolls do
 * not count as taps.
 */
suspend fun PointerInputScope.detectUnconsumedTapOnFinalPass(onTap: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(
            requireUnconsumed = false,
            pass = PointerEventPass.Final,
        )
        val pointerId = down.id
        val start = down.position
        val slop = viewConfiguration.touchSlop
        var tapUp: PointerInputChange? = null
        var aborted = false
        val finished = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.firstOrNull { it.id == pointerId }
                if (change == null) {
                    aborted = true
                    break
                }
                val delta = change.position - start
                if (delta.distanceSquared() > slop * slop) {
                    aborted = true
                    break
                }
                if (change.changedToUpIgnoreConsumed()) {
                    tapUp = change
                    break
                }
                if (!change.pressed) {
                    aborted = true
                    break
                }
            }
            true
        }
        val up = tapUp
        if (finished != null && !aborted && up != null && !up.isConsumed) {
            onTap()
        }
    }
}

private fun Offset.distanceSquared(): Float = x * x + y * y
