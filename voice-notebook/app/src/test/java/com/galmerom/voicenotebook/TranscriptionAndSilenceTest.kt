package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.domain.SilenceWatch
import com.galmerom.voicenotebook.domain.TranscriptionFailure
import com.galmerom.voicenotebook.domain.classifyTranscriptionError
import com.galmerom.voicenotebook.domain.shouldShowSummary
import com.galmerom.voicenotebook.domain.transcriptionMessage
import com.galmerom.voicenotebook.domain.transcriptionRetries
import com.galmerom.voicenotebook.domain.transcriptionScreenText
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptionAndSilenceTest {
    @Test
    fun mapsKnownFailuresToHebrew() {
        assertEquals(TranscriptionFailure.APP_CHECK, classifyTranscriptionError(RuntimeException("Firebase App Check token rejected")))
        assertEquals(TranscriptionFailure.API_DISABLED, classifyTranscriptionError(IllegalStateException("generativelanguage.googleapis.com has not been used")))
        assertEquals(TranscriptionFailure.MODEL, classifyTranscriptionError(IllegalArgumentException("thinking level minimal is not supported")))
        assertEquals(TranscriptionFailure.OFFLINE, classifyTranscriptionError(IOException("Unable to resolve host")))
        assertTrue(transcriptionMessage(TranscriptionFailure.OFFLINE).contains("אין חיבור"))
        assertFalse(transcriptionRetries(TranscriptionFailure.MISSING_FILE))
        assertTrue(transcriptionRetries(TranscriptionFailure.OTHER))
    }

    @Test
    fun genericFailureIncludesExceptionClass() {
        val error = RuntimeException("something else")
        val failure = classifyTranscriptionError(error)
        assertEquals(TranscriptionFailure.OTHER, failure)
        val text = transcriptionScreenText(failure, error.javaClass.simpleName)
        assertTrue(text.contains("RuntimeException"))
        assertTrue(text.contains("התמלול"))
        assertTrue(text != transcriptionMessage(TranscriptionFailure.OTHER))
    }

    @Test
    fun permissionDeniedAnd403AreAppCheck() {
        assertEquals(TranscriptionFailure.APP_CHECK, classifyTranscriptionError(RuntimeException("PERMISSION_DENIED")))
        assertEquals(TranscriptionFailure.APP_CHECK, classifyTranscriptionError(IllegalStateException("HTTP 403")))
    }

    @Test
    fun throwableSubclassIsMappedWithItsClassName() {
        val error = SampleFailure()
        val text = transcriptionScreenText(classifyTranscriptionError(error), error.javaClass.simpleName)
        assertTrue(text.contains("SampleFailure"))
        assertTrue(text.contains("·"))
    }

    @Test
    fun silenceResetsOnSoundAndStopsAfterOneQuietMinute() {
        val start = 1_000L
        val stillQuiet = SilenceWatch.nextQuietStart(start, start + 30_000, amplitude = 100)
        assertEquals(start, stillQuiet)
        assertFalse(SilenceWatch.shouldStop(stillQuiet, start + 59_000))
        assertTrue(SilenceWatch.shouldStop(stillQuiet, start + 60_000))
        val talked = SilenceWatch.nextQuietStart(start, start + 20_000, amplitude = 2_000)
        assertEquals(start + 20_000, talked)
        assertFalse(SilenceWatch.shouldStop(talked, start + 70_000))
        assertFalse(SilenceWatch.heardSpeech(100))
        assertTrue(SilenceWatch.heardSpeech(SilenceWatch.AMPLITUDE_THRESHOLD))
    }

    @Test
    fun summaryShowsForLongTextOrLongAudioOnly() {
        assertFalse(shouldShowSummary(null, "קצר", 2_000_000))
        assertFalse(shouldShowSummary("סיכום", "קצר", 1_000))
        assertTrue(shouldShowSummary("סיכום", "א".repeat(400), 1_000))
        assertTrue(shouldShowSummary("סיכום", "קצר", 960_000))
    }
}

private class SampleFailure : Error("boom")
