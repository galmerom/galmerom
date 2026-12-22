package com.galmerom.karmielnow

import android.content.Context
import android.os.Build
import android.util.Log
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
import java.util.Collections

/**
 * Automatic crash and critical-error reporting to the Firestore `kn_errors`
 * collection (item 12), adapted from the bot-bekalut CrashReporter reference.
 *
 * A crash is written synchronously to `pending_crash.json` in the app files
 * directory (Firestore cannot be trusted during process death) and uploaded
 * on the next launch, after sign-in, via [flushPending]. The local file is
 * deleted only after a successful upload.
 */
object CrashReporter {
    private const val TAG = "CrashReporter"
    private const val PENDING_FILE = "pending_crash.json"
    private const val MAX_STACK_CHARS = 12_000
    private const val ROOT_CAUSE_FRAME_LIMIT = 20
    private const val COLLECTION = "kn_errors"

    internal const val ROOT_CAUSE_HEADER = "=== ROOT CAUSE ==="

    @Volatile
    var lastStage: String = "startup"
        private set

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var appVersion: String = ""

    @Volatile
    private var versionCode: Long = 0L

    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private val uploadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Non-fatal de-duplication for this app session: exception class + message. */
    private val reportedNonFatals: MutableSet<String> =
        Collections.synchronizedSet(mutableSetOf<String>())

    fun install(context: Context) {
        runCatching {
            val app = context.applicationContext
            appContext = app
            runCatching {
                val info = app.packageManager.getPackageInfo(app.packageName, 0)
                appVersion = info.versionName.orEmpty()
                versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
            }
            if (previousHandler != null) return
            previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching { persistPendingCrash(app, thread, throwable) }
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    /** Track the current screen name so a crash report says where it happened. */
    fun setStage(stage: String) {
        runCatching {
            if (stage.isNotBlank()) lastStage = stage
        }
    }

    /**
     * Upload a pending crash from a previous run. Call after the user is
     * signed in (the `kn_errors` rule requires a member). The local file is
     * deleted only after a successful upload.
     */
    fun flushPending() {
        val context = appContext ?: return
        uploadScope.launch {
            runCatching { flushPendingSync(context, FirebaseFirestore.getInstance()) }
                .onFailure { Log.w(TAG, "flushPending failed", it) }
        }
    }

    fun flushPending(context: Context) {
        if (appContext == null) install(context)
        flushPending()
    }

    /**
     * Report a critical non-fatal error (Firestore/network failure, watch
     * listener error, ...) to `kn_errors`. The same exception class + message
     * is reported at most once per app session.
     */
    fun reportNonFatal(stage: String, throwable: Throwable) {
        if (!reportedNonFatals.add(dedupKey(throwable))) return
        Log.w(TAG, "non-fatal at $stage", throwable)
        uploadScope.launch {
            runCatching {
                val payload = buildPayload(
                    kind = "non_fatal",
                    throwable = throwable,
                    threadName = Thread.currentThread().name,
                    occurredAt = System.currentTimeMillis(),
                    stage = stage.ifBlank { lastStage },
                )
                uploadPayload(FirebaseFirestore.getInstance(), payload)
            }.onFailure { Log.w(TAG, "reportNonFatal upload failed", it) }
        }
    }

    internal fun dedupKey(throwable: Throwable): String =
        "${throwable::class.java.name}|${throwable.message.orEmpty()}"

    internal suspend fun flushPendingSync(context: Context, firestore: FirebaseFirestore) {
        val file = pendingFile(context)
        if (!file.isFile) return
        val raw = runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
        val payload = runCatching { json.decodeFromString<PendingCrashPayload>(raw) }.getOrNull() ?: run {
            // A corrupt file can never upload; drop it instead of retrying forever.
            runCatching { file.delete() }
            return
        }
        val uploaded = runCatching { uploadPayload(firestore, payload) }.getOrDefault(false)
        if (uploaded) runCatching { file.delete() }
    }

    internal fun persistPendingCrash(context: Context, thread: Thread, throwable: Throwable) {
        val payload = buildPayload(
            kind = "crash",
            throwable = throwable,
            threadName = thread.name,
            occurredAt = System.currentTimeMillis(),
            stage = lastStage,
        )
        pendingFile(context).writeText(json.encodeToString(payload))
    }

    internal fun buildPayload(
        kind: String,
        throwable: Throwable,
        threadName: String,
        occurredAt: Long,
        stage: String,
    ): PendingCrashPayload = PendingCrashPayload(
        kind = kind,
        app_version = appVersion,
        version_code = versionCode,
        sdk_int = Build.VERSION.SDK_INT,
        device_model = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        thread_name = threadName,
        last_stage = stage,
        exception_class = throwable::class.java.name,
        message = throwable.message.orEmpty(),
        stack_trace = formatStackTrace(throwable, MAX_STACK_CHARS),
        occurred_at = occurredAt,
    )

    /**
     * The deepest `Caused by:` exception first (header + its first frames),
     * then the full trace, truncated to [maxChars] so a long Compose stack
     * never cuts off the real cause.
     */
    internal fun formatStackTrace(throwable: Throwable, maxChars: Int): String {
        var root: Throwable = throwable
        val seen = mutableSetOf<Throwable>()
        while (true) {
            val cause = root.cause ?: break
            if (!seen.add(root)) break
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
        val seenCauses = mutableSetOf<Throwable>()
        while (cause != null && seenCauses.add(cause)) {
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
            "kind" to payload.kind,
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
    val kind: String = "crash",
    val app_version: String,
    val version_code: Long,
    val sdk_int: Int,
    val device_model: String,
    val thread_name: String,
    val last_stage: String,
    val exception_class: String,
    val message: String,
    val stack_trace: String,
    val occurred_at: Long,
)
