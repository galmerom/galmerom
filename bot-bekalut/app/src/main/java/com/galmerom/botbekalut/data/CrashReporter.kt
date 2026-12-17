package com.galmerom.botbekalut.data

import android.content.Context
import android.os.Build
import com.galmerom.botbekalut.BuildConfig
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

object CrashReporter {
    private const val PENDING_FILE = "pending_crash.json"
    private const val MAX_STACK_CHARS = 12_000
    internal const val ROOT_CAUSE_HEADER = "=== ROOT CAUSE ==="
    private const val COLLECTION = "bb_errors"

    @Volatile
    var activeBotId: String? = null

    @Volatile
    var lastStage: String = "startup"
        private set

    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private val uploadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun install(context: Context) {
        runCatching {
            if (previousHandler != null) return
            previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching { persistPendingCrash(context.applicationContext, thread, throwable) }
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun setStage(stage: String) {
        runCatching {
            if (stage.isNotBlank()) lastStage = stage
        }
    }

    fun flushPending(context: Context, firestore: FirebaseFirestore) {
        uploadScope.launch {
            runCatching { flushPendingSync(context.applicationContext, firestore) }
        }
    }

    fun reportNonFatal(context: Context, firestore: FirebaseFirestore, stage: String, throwable: Throwable) {
        uploadScope.launch {
            runCatching {
                setStage(stage)
                val payload = buildPayload(
                    throwable = throwable,
                    threadName = Thread.currentThread().name,
                    occurredAt = System.currentTimeMillis(),
                )
                uploadPayload(firestore, payload)
            }
        }
    }

    internal suspend fun flushPendingSync(context: Context, firestore: FirebaseFirestore) {
        val file = pendingFile(context)
        if (!file.isFile) return
        val raw = runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
        val payload = runCatching { json.decodeFromString<PendingCrashPayload>(raw) }.getOrNull() ?: run {
            runCatching { file.delete() }
            return
        }
        val uploaded = runCatching { uploadPayloadBlocking(firestore, payload) }.getOrDefault(false)
        if (uploaded) runCatching { file.delete() }
    }

    internal fun persistPendingCrash(context: Context, thread: Thread, throwable: Throwable) {
        val payload = buildPayload(throwable, thread.name, System.currentTimeMillis())
        val text = json.encodeToString(payload)
        val file = pendingFile(context)
        runCatching {
            file.writeText(text)
        }
    }

    internal fun buildPayload(throwable: Throwable, threadName: String, occurredAt: Long): PendingCrashPayload =
        PendingCrashPayload(
            app_version = BuildConfig.VERSION_NAME,
            version_code = BuildConfig.VERSION_CODE,
            device_model = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            sdk_int = Build.VERSION.SDK_INT,
            exception_class = throwable::class.java.name,
            message = throwable.message.orEmpty(),
            stack_trace = formatStackTrace(throwable, MAX_STACK_CHARS),
            thread_name = threadName,
            active_bot_id = activeBotId,
            last_stage = lastStage,
            occurred_at = occurredAt,
        )

    internal fun formatStackTrace(throwable: Throwable, maxChars: Int): String {
        var root: Throwable = throwable
        while (root.cause != null) {
            root = root.cause!!
        }
        val rootHeader = buildString {
            appendLine("=== ROOT CAUSE ===")
            appendLine("${root.javaClass.name}: ${root.message.orEmpty()}")
            val rootTrace = StringWriter()
            root.printStackTrace(PrintWriter(rootTrace))
            rootTrace.toString().lineSequence().drop(1).take(ROOT_CAUSE_FRAME_LIMIT).forEach { line ->
                appendLine(line)
            }
            appendLine()
        }
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        var trace = writer.toString()
        var cause = throwable.cause
        val seen = mutableSetOf<Throwable>()
        while (cause != null && cause !in seen) {
            seen += cause
            writer.buffer.setLength(0)
            cause.printStackTrace(PrintWriter(writer))
            trace += "\nCaused by: ${writer}"
            cause = cause.cause
        }
        val combined = rootHeader.toString() + trace
        if (combined.length <= maxChars) return combined
        val tailBudget = (maxChars - rootHeader.length).coerceAtLeast(0)
        return (rootHeader.toString() + trace.take(tailBudget)).take(maxChars)
    }

    private const val ROOT_CAUSE_FRAME_LIMIT = 20

    private fun pendingFile(context: Context): File = File(context.filesDir, PENDING_FILE)

    private suspend fun uploadPayload(firestore: FirebaseFirestore, payload: PendingCrashPayload) {
        uploadPayloadBlocking(firestore, payload)
    }

    private suspend fun uploadPayloadBlocking(firestore: FirebaseFirestore, payload: PendingCrashPayload): Boolean {
        val doc = linkedMapOf<String, Any?>(
            "app_version" to payload.app_version,
            "version_code" to payload.version_code,
            "device_model" to payload.device_model,
            "sdk_int" to payload.sdk_int,
            "exception_class" to payload.exception_class,
            "message" to payload.message,
            "stack_trace" to payload.stack_trace,
            "thread_name" to payload.thread_name,
            "active_bot_id" to payload.active_bot_id,
            "last_stage" to payload.last_stage,
            "occurred_at" to payload.occurred_at,
            "created_at" to FieldValue.serverTimestamp(),
        )
        return runCatching {
            firestore.collection(COLLECTION).add(doc).await()
            true
        }.getOrDefault(false)
    }
}

@Serializable
internal data class PendingCrashPayload(
    val app_version: String,
    val version_code: Int,
    val device_model: String,
    val sdk_int: Int,
    val exception_class: String,
    val message: String,
    val stack_trace: String,
    val thread_name: String,
    val active_bot_id: String? = null,
    val last_stage: String,
    val occurred_at: Long,
)