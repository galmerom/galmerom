package com.galmerom.quickdial.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** APP_RULES rule 18: the pending/uploaded report carries exactly these fields. */
class CrashReporterPayloadTest {
    private val requiredFields = listOf(
        "app_version",
        "version_code",
        "sdk_int",
        "device_model",
        "thread_name",
        "last_stage",
        "exception_class",
        "message",
        "stack_trace",
        "occurred_at",
        "created_at",
    )

    private val payload = CrashReportPayload(
        app_version = "1.1",
        version_code = 2,
        sdk_int = 35,
        device_model = "Google Pixel",
        thread_name = "main",
        last_stage = "startup",
        exception_class = "java.lang.IllegalStateException",
        message = "boom",
        stack_trace = "=== ROOT CAUSE ===\njava.lang.IllegalStateException: boom",
        occurred_at = 1_700_000_000_000L,
        created_at = 1_700_000_000_000L,
    )

    @Test
    fun pendingJsonHasExactlyTheRequiredFieldsAndRoundTrips() {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        val encoded = json.encodeToString(payload)
        assertEquals(requiredFields, Json.parseToJsonElement(encoded).jsonObject.keys.toList())
        assertEquals(payload, json.decodeFromString<CrashReportPayload>(encoded))
    }

    @Test
    fun uploadMapHasExactlyTheRequiredFields() {
        val map = payload.toUploadMap()
        assertEquals(requiredFields, map.keys.toList())
        assertEquals("1.1", map["app_version"])
        assertEquals(2, map["version_code"])
        assertEquals("quick_dial_errors", CrashReporter.COLLECTION)
        assertEquals("pending_crash.json", CrashReporter.PENDING_FILE)
    }
}
