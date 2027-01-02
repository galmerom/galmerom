package com.galmerom.botbekalut.domain

/**
 * Shared two-second long-press logic (1.1.6, R161-27), used by the
 * excellent 👍 hold and the «לאמא, פתוח» hold. Pure so the threshold,
 * scroll cancellation and no-tap-after-long-press rules are unit-testable
 * without Compose; the UI component feeds it pointer events.
 */
const val LONG_PRESS_THRESHOLD_MS = 2_000L

enum class LongPressOutcome {
    /** Still pressed, threshold not reached yet. */
    Pending,

    /** Released before the threshold: a normal tap. */
    Tap,

    /** Held for the full threshold: the long press fired. */
    LongPress,

    /** Moved/scrolled (or cancelled) before the threshold: neither. */
    Cancelled,
}

/**
 * Tracks one press. [onDown] starts it, [onMove] reports movement in
 * pixels from the down position, [onUp] ends it. [poll] is called by the
 * UI while the finger is down so the long press (and its haptic) fires
 * at the threshold, not only on release.
 */
class LongPressTracker(
    private val thresholdMs: Long = LONG_PRESS_THRESHOLD_MS,
    private val touchSlopPx: Float = 24f,
) {
    private var downAtMs: Long? = null
    private var fired = false
    private var cancelled = false

    fun onDown(nowMs: Long) {
        downAtMs = nowMs
        fired = false
        cancelled = false
    }

    /** Movement beyond the touch slop (a scroll) cancels a pending press. */
    fun onMove(distancePx: Float): LongPressOutcome {
        if (!fired && distancePx > touchSlopPx) cancelled = true
        return outcome()
    }

    fun onCancel(): LongPressOutcome {
        if (!fired) cancelled = true
        return outcome()
    }

    /**
     * Called while pressed. Returns [LongPressOutcome.LongPress] exactly
     * once, when the threshold is first reached, so the UI can fire the
     * action and haptic then; [LongPressOutcome.Pending] before that.
     */
    fun poll(nowMs: Long): LongPressOutcome {
        val down = downAtMs ?: return LongPressOutcome.Cancelled
        if (cancelled) return LongPressOutcome.Cancelled
        if (!fired && nowMs - down >= thresholdMs) {
            fired = true
            return LongPressOutcome.LongPress
        }
        return if (fired) LongPressOutcome.LongPress else LongPressOutcome.Pending
    }

    /**
     * Release. A press that already fired stays [LongPressOutcome.LongPress]
     * (releasing must not also trigger a tap); a short press is a tap; a
     * scrolled press is cancelled and triggers neither.
     */
    fun onUp(nowMs: Long): LongPressOutcome {
        val down = downAtMs
        downAtMs = null
        if (down == null || cancelled) return LongPressOutcome.Cancelled
        if (fired || nowMs - down >= thresholdMs) return LongPressOutcome.LongPress
        return LongPressOutcome.Tap
    }

    private fun outcome(): LongPressOutcome = when {
        fired -> LongPressOutcome.LongPress
        cancelled -> LongPressOutcome.Cancelled
        else -> LongPressOutcome.Pending
    }
}
