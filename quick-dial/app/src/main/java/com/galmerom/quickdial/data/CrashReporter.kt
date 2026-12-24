package com.galmerom.quickdial.data

import android.content.Context
import android.os.Build
import com.galmerom.quickdial.BuildConfig
import com.galmerom.quickdial.domain.CrashReportFormat
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * One crash / non-fatal report, exactly the APP_RULES rule 18 fields.
 * The same shape is stored locally in `pending_crash.json` and, once an
 * uploader is registered, written to the Firestore collection
 * [CrashReporter.COLLECTION] (`quick_dial_errors`).
 *
 * [created_at] is epoch millis of when the report was created on the
 * device. A Firestore uploader should replace it with a server timestamp
 * in the uploaded document (see [toUploadMap]).
 */
@Serializable
data class CrashReportPayload(
    val app_version: String = "",
    val version_code: Int = 0,
    val sdk_int: Int = 0,
    val device_model: String = "",
    val thread_name: String = "",
    val last_stage: String = "",
    val exception_class: String = "",
    val message: String = "",
    val stack_trace: String = "",
    val occurred_at: Long = 0L,
    val created_at: Long = 0L,
)

/** Document map for upload, keyed by the rule 18 field names. */
fun CrashReportPayload.toUploadMap(): Map<String, Any?> = linkedMapOf(
    "app_version" to app_version,
    "version_code" to version_code,
    "sdk_int" to sdk_int,
    "device_model" to device_model,
    "thread_name" to thread_name,
    "last_stage" to last_stage,
    "exception_class" to exception_class,
    "message" to message,
    "stack_trace" to stack_trace,
    "occurred_at" to occurred_at,
    "created_at" to created_at,
)

/**
 * The upload point. Quick Dial has no Firebase dependency and no
 * `google-services.json`, so nothing implements this yet and pending
 * reports simply stay on the device.
 *
 * To enable upload to the Firestore collection `quick_dial_errors`:
 * 1. Create / pick a Firebase project for Quick Dial, register the Android
 *    app `com.galmerom.quickdial`, and add its `google-services.json` to
 *    `app/`.
 * 2. Add the `com.google.gms.google-services` plugin and the
 *    `firebase-firestore` dependency (version catalog + `app/build.gradle.kts`).
 * 3. Add the `INTERNET` permission to the manifest (the app has none today).
 * 4. Decide on sign-in: the app currently has no account. Rule 18 expects
 *    Firestore rules like
 *    `allow create: if isAllowedUser(); allow read, update, delete: if false;`
 *    on `quick_dial_errors`, which needs an authenticated user (or a
 *    deliberate, documented exception for this collection).
 * 5. Implement this interface with Firestore, e.g. add
 *    `payload.toUploadMap()` plus `"created_at"` replaced by a server
 *    timestamp to `collection`, returning `true` only after the write is
 *    accepted, then call [CrashReporter.registerUploader] (after Firebase
 *    init / sign-in) or pass the uploader to [CrashReporter.install].
 *    A pending report is then flushed and deleted; on any failure it
 *    stays in `pending_crash.json` for the next launch.
 */
interface CrashReportUploader {
    /** Return true only when the server accepted [payload]. */
    suspend fun upload(collection: String, payload: CrashReportPayload): Boolean
}

/**
 * Crash capture per APP_RULES rule 18, adapted from Bot Bekalut.
 *
 * Installed from `QuickDialApplication.onCreate`. An uncaught exception is
 * saved locally to `pending_crash.json` before the previous handler runs,
 * and flushed on a later launch once a [CrashReportUploader] is
 * registered. With no uploader (today: no Firebase), reports stay local.
 *
 * Nothing here may crash the app: every entry point swallows its own
 * failures, including a missing / broken uploader.
 */
object CrashReporter {
    const val PENDING_FILE = "pending_crash.json"
    const val COLLECTION = "quick_dial_errors"

    @Volatile
    var lastStage: String = "startup"
        private set

    @Volatile
    private var uploader: CrashReportUploader? = null

    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private var installed = false
    private val uploadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Basic non-fatal de-duplication: same stage + exception + message
    // reported again within the window is dropped.
    @Volatile
    private var lastNonFatalSignature: String? = null

    @Volatile
    private var lastNonFatalAt: Long = 0L

    /**
     * Install the uncaught-exception handler (once) and, when an
     * [uploader] is given, register it and flush any pending report.
     * Safe to call on every launch; never throws.
     */
    @Synchronized
    fun install(context: Context, uploader: CrashReportUploader? = null) {
        runCatching {
            val appContext = context.applicationContext
            if (uploader != null) this.uploader = uploader
            if (!installed) {
                installed = true
                previousHandler = Thread.getDefaultUncaughtExceptionHandler()
                Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                    runCatching { persistPendingCrash(appContext, thread, throwable) }
                    previousHandler?.uncaughtException(thread, throwable)
                }
            }
            flushPending(appContext)
        }
    }

    /**
     * Register the upload implementation (e.g. after Firebase init and
     * sign-in) and flush any pending report. Never throws.
     */
    fun registerUploader(context: Context, uploader: CrashReportUploader) {
        runCatching {
            this.uploader = uploader
            flushPending(context.applicationContext)
        }
    }

    /** Record where the app currently is; reported as `last_stage`. */
    fun setStage(stage: String) {
        runCatching {
            if (stage.isNotBlank()) lastStage = stage
        }
    }

    /**
     * Upload the pending report if an uploader is registered; otherwise
     * leave it on the device. Never throws.
     */
    fun flushPending(context: Context) {
        val currentUploader = uploader ?: return
        val appContext = runCatching { context.applicationContext }.getOrNull() ?: return
        uploadScope.launch {
            runCatching { flushPendingSync(appContext, currentUploader) }
        }
    }

    /**
     * Report a handled (non-fatal) error, de-duplicated. Uploaded directly
     * when an uploader is registered; otherwise kept as the pending report
     * only when no crash report is already waiting, so a non-fatal never
     * overwrites a real crash. Never throws.
     */
    fun reportNonFatal(context: Context, stage: String, throwable: Throwable) {
        runCatching {
            setStage(stage)
            val now = System.currentTimeMillis()
            val signature = "$stage|${throwable.javaClass.name}|${throwable.message.orEmpty()}"
            if (signature == lastNonFatalSignature && now - lastNonFatalAt < NON_FATAL_DEDUP_MS) {
                return
            }
            lastNonFatalSignature = signature
            lastNonFatalAt = now
            val appContext = context.applicationContext
            val payload = buildPayload(throwable, Thread.currentThread().name, now)
            val currentUploader = uploader
            if (currentUploader != null) {
                uploadScope.launch {
                    runCatching { currentUploader.upload(COLLECTION, payload) }
                }
            } else if (!pendingFile(appContext).isFile) {
                writePending(appContext, payload)
            }
        }
    }

    internal suspend fun flushPendingSync(context: Context, uploader: CrashReportUploader) {
        val file = pendingFile(context)
        if (!file.isFile) return
        val raw = runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
        val payload = runCatching { json.decodeFromString<CrashReportPayload>(raw) }.getOrNull()
        if (payload == null) {
            // Corrupt pending file can never be uploaded; drop it so it
            // does not block every future flush.
            runCatching { file.delete() }
            return
        }
        val uploaded = runCatching { uploader.upload(COLLECTION, payload) }.getOrDefault(false)
        if (uploaded) {
            // Delete only if no newer crash replaced the file meanwhile.
            runCatching {
                if (file.readText() == raw) file.delete()
            }
        }
    }

    internal fun persistPendingCrash(context: Context, thread: Thread, throwable: Throwable) {
        val payload = buildPayload(throwable, thread.name, System.currentTimeMillis())
        writePending(context, payload)
    }

    internal fun buildPayload(
        throwable: Throwable,
        threadName: String,
        occurredAt: Long,
    ): CrashReportPayload = CrashReportPayload(
        app_version = BuildConfig.VERSION_NAME.orEmpty(),
        version_code = BuildConfig.VERSION_CODE,
        sdk_int = Build.VERSION.SDK_INT,
        device_model = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim(),
        thread_name = threadName,
        last_stage = lastStage,
        exception_class = throwable.javaClass.name,
        message = throwable.message.orEmpty(),
        stack_trace = CrashReportFormat.formatStackTrace(throwable),
        occurred_at = occurredAt,
        created_at = occurredAt,
    )

    private fun writePending(context: Context, payload: CrashReportPayload) {
        runCatching {
            val text = json.encodeToString(payload)
            val file = pendingFile(context)
            // Write beside the target and rename, so a process death
            // mid-write cannot leave a half-written pending report.
            val temp = File(file.parentFile, "$PENDING_FILE.tmp")
            val renamed = runCatching {
                temp.writeText(text)
                temp.renameTo(file)
            }.getOrDefault(false)
            if (!renamed) {
                runCatching { temp.delete() }
                file.writeText(text)
            }
        }
    }

    private fun pendingFile(context: Context): File = File(context.filesDir, PENDING_FILE)

    private const val NON_FATAL_DEDUP_MS = 60_000L
}
