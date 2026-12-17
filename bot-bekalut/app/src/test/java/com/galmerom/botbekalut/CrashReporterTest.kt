package com.galmerom.botbekalut

import com.galmerom.botbekalut.data.CrashReporter
import com.galmerom.botbekalut.data.PendingCrashPayload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CrashReporterTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun stackTraceIncludesCauseChainAndTruncates() {
        val root = IllegalStateException("root", IOException("io"))
        val full = CrashReporter.formatStackTrace(root, 12_000)
        assertTrue(full.contains(CrashReporter.ROOT_CAUSE_HEADER))
        assertTrue(full.indexOf(CrashReporter.ROOT_CAUSE_HEADER) < full.indexOf("Caused by"))
        assertTrue(full.contains("IOException"))
        assertTrue(full.contains("IllegalStateException"))
        val truncated = CrashReporter.formatStackTrace(root, 512)
        assertTrue(truncated.startsWith(CrashReporter.ROOT_CAUSE_HEADER))
        assertTrue(truncated.length <= 512)
    }

    @Test
    fun payloadRoundTripsThroughJson() {
        val payload = CrashReporter.buildPayload(
            throwable = RuntimeException("boom"),
            threadName = "main",
            occurredAt = 1_700_000_000_000L,
        )
        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<PendingCrashPayload>(encoded)
        assertEquals(payload.app_version, decoded.app_version)
        assertEquals(payload.version_code, decoded.version_code)
        assertEquals(payload.exception_class, decoded.exception_class)
        assertEquals(payload.last_stage, decoded.last_stage)
        assertEquals(payload.occurred_at, decoded.occurred_at)
        assertTrue(decoded.stack_trace.contains("RuntimeException"))
    }

    @Test
    fun corruptPendingJsonIsIgnoredSafely() {
        val broken = """{"app_version":1}"""
        val decoded = runCatching { json.decodeFromString<PendingCrashPayload>(broken) }.getOrNull()
        assertEquals(null, decoded)
    }
}