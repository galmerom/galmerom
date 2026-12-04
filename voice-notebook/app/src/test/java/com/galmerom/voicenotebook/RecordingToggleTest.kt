package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.domain.RecordingFile
import com.galmerom.voicenotebook.widget.WidgetFace
import com.galmerom.voicenotebook.domain.RecordingToggle
import com.galmerom.voicenotebook.domain.TranscriptionRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingToggleTest {
    @Test
    fun toggleStartStopStart() {
        var active = false
        assertEquals(RecordingToggle.START, RecordingToggle.next(active))
        active = RecordingToggle.apply(active)
        assertTrue(active)
        assertEquals(RecordingToggle.STOP, RecordingToggle.next(active))
        active = RecordingToggle.apply(active)
        assertFalse(active)
        assertEquals(RecordingToggle.START, RecordingToggle.next(active))
        active = RecordingToggle.apply(active)
        assertTrue(active)
    }

    @Test
    fun emptyFileIsNotSentToGemini() {
        assertTrue(RecordingFile.isEmpty(3_232L, 0L))
        assertTrue(RecordingFile.isEmpty(20_000L, 200L))
        assertFalse(RecordingFile.isEmpty(20_000L, 2_000L))
        assertFalse(RecordingFile.isEmpty(20_000L, 0L))
        assertEquals("ההקלטה ריקה — נסה להקליט שוב", RecordingFile.EMPTY_MESSAGE)
    }

    @Test
    fun transcriptionDoesNotRescheduleItself() {
        assertFalse(TranscriptionRun.reschedules)
        assertTrue(TranscriptionRun.isTranscribing(pending = true, error = null))
        assertTrue(TranscriptionRun.isTranscribing(pending = true, error = "  "))
        assertFalse(TranscriptionRun.isTranscribing(pending = true, error = TranscriptionRun.INTERRUPTED))
        assertFalse(TranscriptionRun.isTranscribing(pending = false, error = null))
        assertEquals(60_000L, TranscriptionRun.TIMEOUT_MS)
    }

    @Test
    fun idleWidgetIsNotRedAndHidesTheTimer() {
        assertFalse(WidgetFace.showTimer(active = false))
        assertTrue(WidgetFace.showTimer(active = true))
        assertTrue(WidgetFace.color(active = false) != WidgetFace.color(active = true))
        assertEquals(WidgetFace.IDLE_COLOR, WidgetFace.color(active = false))
    }
}
