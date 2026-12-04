package com.galmerom.voicenotebook

import com.galmerom.voicenotebook.domain.VnPayloads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VnPayloadTest {
    @Test
    fun errorPayloadMatchesFirestoreRule() {
        val fields = VnPayloads.errorFields(
            timestampMillis = 1_700_000_000_000L,
            appVersion = "1.0",
            exceptionClass = "FirebaseException",
            message = "PERMISSION_DENIED",
            causeChain = "FirebaseException: PERMISSION_DENIED",
            modelName = "gemini-3.8-flash",
            appCheckStatus = "denied",
            audioBytes = 120_000L,
            audioMs = 0L,
            hebrewReason = "המכשיר עדיין לא אושר",
        )
        assertEquals(VnPayloads.errorKeys, fields.keys)
        assertTrue(fields["audio_bytes"] is Long)
        assertTrue(fields["audio_ms"] is Long)
        assertTrue(fields["timestamp"] is Long)
        assertTrue(VnPayloads.errorViolations(fields).isEmpty())
    }

    @Test
    fun errorPayloadOmitsBlankHebrewReason() {
        val fields = VnPayloads.errorFields(
            timestampMillis = 1L,
            appVersion = "1.0",
            exceptionClass = "none",
            message = "none",
            causeChain = "none",
            modelName = "gemini-3.8-flash",
            appCheckStatus = "debug-provider",
            audioBytes = 0L,
            audioMs = 0L,
            hebrewReason = "  ",
        )
        assertEquals(VnPayloads.requiredErrorKeys, fields.keys)
        assertTrue(VnPayloads.errorViolations(fields).isEmpty())
    }

    @Test
    fun devicePayloadMatchesFirestoreRule() {
        val token = "11111111-2222-3333-4444-555555555555"
        val fields = VnPayloads.deviceFields(
            token = token,
            appVersion = "1.0",
            createdAtMillis = 1_700_000_000_000L,
            deviceModel = "Pixel 6",
        )
        assertEquals(setOf("token", "app_version", "created_at", "device_model"), fields.keys)
        assertEquals(token, fields["token"])
        assertTrue(fields["created_at"] is Long)
        assertTrue(VnPayloads.deviceViolations(fields).isEmpty())
    }

    @Test
    fun devicePayloadRejectsAShortToken() {
        val fields = VnPayloads.deviceFields("short", "1.0", 1L, null)
        assertTrue(VnPayloads.deviceViolations(fields).contains("token"))
    }
}
