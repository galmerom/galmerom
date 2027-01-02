package com.galmerom.botbekalut.ui

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import com.galmerom.botbekalut.domain.LONG_PRESS_THRESHOLD_MS
import com.galmerom.botbekalut.domain.LongPressOutcome
import com.galmerom.botbekalut.domain.LongPressTracker
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shared two-second long press (1.1.6, R161-27) for the excellent 👍
 * hold and the «לאמא, פתוח» hold.
 *
 * A short press is a normal tap ([onTap]). Holding continuously for
 * [LONG_PRESS_THRESHOLD_MS] fires [onLongPress] once at the threshold
 * with a light haptic; releasing afterwards does not also tap.
 * Releasing early is a tap, and scrolling (movement beyond the touch
 * slop, or the parent cancelling the gesture) fires neither.
 */
@Composable
fun Modifier.twoSecondLongPress(
    onTap: () -> Unit,
    onLongPress: () -> Unit,
): Modifier {
    val haptic = LocalHapticFeedback.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val currentTap = rememberUpdatedState(onTap)
    val currentLongPress = rememberUpdatedState(onLongPress)
    return this.pointerInput(touchSlop) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitFirstDown(requireUnconsumed = false)
                val tracker = LongPressTracker(touchSlopPx = touchSlop)
                tracker.onDown(down.uptimeMillis)
                var outcome = LongPressOutcome.Pending
                // Wait for release/cancel, but wake at the threshold so
                // the long press fires while the finger is still down.
                val up = withTimeoutOrNull(LONG_PRESS_THRESHOLD_MS) {
                    waitForUpOrCancellation()
                }
                if (up == null) {
                    // Threshold reached with the finger still down. A
                    // scroll would have cancelled the wait above; also
                    // check the latest position before firing.
                    val event = currentEvent
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change != null && change.pressed) {
                        val moved = (change.position - down.position).getDistance()
                        tracker.onMove(moved)
                    } else {
                        // Cancelled (for example by a scroll) before the
                        // threshold: neither tap nor long press.
                        tracker.onCancel()
                    }
                    val elapsed = SystemClock.uptimeMillis() - down.uptimeMillis
                    outcome = if (elapsed >= LONG_PRESS_THRESHOLD_MS) {
                        tracker.poll(down.uptimeMillis + LONG_PRESS_THRESHOLD_MS)
                    } else {
                        tracker.onCancel()
                    }
                    if (outcome == LongPressOutcome.LongPress) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentLongPress.value()
                        // Swallow the release so it cannot also tap.
                        waitForUpOrCancellation()
                    }
                } else {
                    val moved = (up.position - down.position).getDistance()
                    tracker.onMove(moved)
                    outcome = tracker.onUp(up.uptimeMillis)
                    when (outcome) {
                        LongPressOutcome.Tap -> currentTap.value()
                        LongPressOutcome.LongPress -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentLongPress.value()
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}
