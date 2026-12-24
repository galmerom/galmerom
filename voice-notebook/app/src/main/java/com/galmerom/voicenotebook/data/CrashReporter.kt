package com.galmerom.voicenotebook.data

import android.content.Context
import android.os.Build
import android.os.Process
import com.galmerom.voicenotebook.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Full crash reporting (APP_RULES 18), adapted from bot-bekalut's CrashReporter.
 *
 * [install] is called first thing in `VoiceNotebookApp.onCreate()`: an uncaught
 * exception is written to a local `pending_crash.json` before the process dies,
 * and [flushPending] uploads it to the Firestore `voice_notebook_errors`
 * collection on the next start. The file is deleted only after a successful
 * upload, so a crash while offline is retried on the following start.
 *
 * This complements [ErrorReporter], which keeps reporting transcription
 * failures to `vn_errors` unchanged.
 */
object CrashReporter {
    private const val PENDING_FILE = "pending_crash.json"
    internal const val MAX_STACK_CHARS = 12_000
    internal const val ROOT_CAUSE_HEADER = "=== ROOT CAUSE ==="
    private const val ROOT_CAUSE_FRAME_LIMIT = 20
    private const val COLLECTION = "voice_notebook_errors"
    private const val NON_FATAL_DEDUP_WINDOW_MS = 60_000L

    @Volatile
    var lastStage: String = "startup"
        private set

    @Volatile
    private var installed = false

    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private val uploadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val recentNonFatals = mutableMapOf<String, Long>()

    fun install(context: Context) {
        runCatching {
            if (installed) return
            installed = true
            previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            val appContext = context.applicationContext
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching { persistPendingCrash(appContext, thread, throwable) }
                val previous = previousHandler
                if (previous != null) {
                    previous.uncaughtException(thread, throwable)
                } else {
                    // No platform handler to delegate to: do not leave a
                    // half-dead process behind after a fatal crash.
                    Process.killProcess(Process.myPid())
                    kotlin.system.exitProcess(10)
                }
            }
        }
    }

    fun setStage(stage: String) {
        runCatching {
            if (stage.isNotBlank()) lastStage = stage
        }
    }

    /** Upload a pending crash from a previous run, if any. Call after App Check is installed. */
    fun flushPending(context: Context, firestore: FirebaseFirestore = Firebase.firestore) {
        uploadScope.launch {
            runCatching { flushPendingSync(context.applicationContext, firestore) }
        }
    }

    /**
     * Report a caught critical error (Firebase/Firestore/network) to the same
     * collection, with basic de-duplication: the same stage + exception +
     * message is uploaded at most once per minute.
     */
    fun reportNonFatal(
        context: Context,
        stage: String,
        throwable: Throwable,
        firestore: FirebaseFirestore = Firebase.firestore,
    ) {
        val key = "$stage|${throwable.javaClass.name}|${throwable.message.orEmpty()}"
        val now = System.currentTimeMillis()
        synchronized(recentNonFatals) {
            val last = recentNonFatals[key]
            if (last != null && now - last < NON_FATAL_DEDUP_WINDOW_MS) return
            if (recentNonFatals.size > 64) {
                recentNonFatals.entries.removeAll { now - it.value >= NON_FATAL_DEDUP_WINDOW_MS }
            }
            recentNonFatals[key] = now
        }
        uploadScope.launch {
            runCatching {
                setStage(stage)
                val payload = buildPayload(
                    throwable = throwable,
                    threadName = Thread.currentThread().name,
                    occurredAt = now,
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
            // Corrupt pending file: drop it instead of retrying forever.
            runCatching { file.delete() }
            return
        }
        val uploaded = runCatching { uploadPayload(firestore, payload) }.getOrDefault(false)
        if (uploaded) runCatching { file.delete() }
    }

    internal fun persistPendingCrash(context: Context, thread: Thread, throwable: Throwable) {
        val payload = buildPayload(throwable, thread.name, System.currentTimeMillis())
        val text = json.encodeToString(payload)
        val file = pendingFile(context)
        runCatching {
            // Write-then-rename so a crash mid-write cannot leave a torn file.
            val temp = File(file.parentFile, "$PENDING_FILE.tmp")
            temp.writeText(text)
            if (!temp.renameTo(file)) {
                file.writeText(text)
                temp.delete()
            }
        }
    }

    internal fun buildPayload(throwable: Throwable, threadName: String, occurredAt: Long): PendingCrashPayload =
        PendingCrashPayload(
            app_version = BuildConfig.VERSION_NAME,
            version_code = BuildConfig.VERSION_CODE,
            sdk_int = Build.VERSION.SDK_INT,
            device_model = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            thread_name = threadName,
            last_stage = lastStage,
            exception_class = throwable.javaClass.name,
            message = throwable.message.orEmpty(),
            stack_trace = formatStackTrace(throwable, MAX_STACK_CHARS),
            occurred_at = occurredAt,
        )

    /**
     * The deepest cause (root cause, first [ROOT_CAUSE_FRAME_LIMIT] frames) is
     * placed at the very top under [ROOT_CAUSE_HEADER], before the full trace,
     * and truncation to [maxChars] preserves that block — a long Compose stack
     * can never cut the real cause off (APP_RULES 18).
     */
    internal fun formatStackTrace(throwable: Throwable, maxChars: Int): String {
        var root: Throwable = throwable
        val seenRoots = mutableSetOf<Throwable>()
        while (true) {
            val cause = root.cause ?: break
            if (!seenRoots.add(cause)) break
            root = cause
        }
        val rootHeader = buildString {
            appendLine(ROOT_CAUSE_HEADER)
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
            trace += "\nCaused by: $writer"
            cause = cause.cause
        }
        val combined = rootHeader + trace
        if (combined.length <= maxChars) return combined
        val tailBudget = (maxChars - rootHeader.length).coerceAtLeast(0)
        return (rootHeader + trace.take(tailBudget)).take(maxChars)
    }

    private fun pendingFile(context: Context): File = File(context.filesDir, PENDING_FILE)

    private suspend fun uploadPayload(firestore: FirebaseFirestore, payload: PendingCrashPayload): Boolean {
        val doc = linkedMapOf<String, Any?>(
            "app_version" to payload.app_version,
            "version_code" to payload.version_code,
            "sdk_int" to payload.sdk_int,
            "device_model" to payload.device_model,
            "thread_name" to payload.thread_name,
            "last_stage" to payload.last_stage,
            "exception_class" to payload.exception_class,
            "message" to payload.message,
            "stack_trace" to payload.stack_trace,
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
    val sdk_int: Int,
    val device_model: String,
    val thread_name: String,
    val last_stage: String,
    val exception_class: String,
    val message: String,
    val stack_trace: String,
    val occurred_at: Long,
)
