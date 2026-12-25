package com.galmerom.seriesmovies

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Automatic crash reporting (APP_RULES.md section 18). No extra dependencies.
 *
 * - [install] hooks Thread.uncaughtExceptionHandler as early as possible (Application.onCreate, SPEC 12.4). A crash is written
 *   locally to filesDir/[PENDING_FILE] before the app closes, then the previous handler runs so Android closes normally.
 * - On the next launch [flushPending] uploads the pending crash to the Firestore collection [COLLECTION]
 *   ("<slug>_errors") and deletes the local file only after a successful upload.
 * - [reportNonFatal] uploads a caught error (Firebase/Firestore/network) with simple de-duplication per stage+exception.
 * - [formatStackTrace] always puts a "=== ROOT CAUSE ===" block (deepest cause + its first 20 frames) at the TOP,
 *   before the 12,000-char cap, so a long Compose stack never hides the real reason.
 *
 * Firestore rule for [COLLECTION]: allow create: if isAllowedUser(); allow read, update, delete: if false;
 * Then set "error_collection" for this app in devkit/apps_registry.json and read reports with
 * `python3 devkit/app_errors.py series-movies`.
 */
object CrashReporter {
    const val COLLECTION = "series_movies_errors"
    private const val PENDING_FILE = "pending_crash.json"
    private const val MAX_STACK_CHARS = 12_000
    private const val ROOT_CAUSE_FRAME_LIMIT = 20
    internal const val ROOT_CAUSE_HEADER = "=== ROOT CAUSE ==="

    @Volatile
    var activeBotId: String? = null

    @Volatile
    var lastStage: String = "startup"
        private set

    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private val reportedNonFatal = mutableSetOf<String>()
    private val lock = Any()

    fun install(context: Context) {
        runCatching {
            if (previousHandler != null) return
            previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            val app = context.applicationContext
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching { persistPendingCrash(app, thread, throwable) }
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun setStage(stage: String) {
        runCatching { if (stage.isNotBlank()) lastStage = stage }
    }

    internal fun persistPendingCrash(context: Context, thread: Thread, throwable: Throwable) {
        val payload = buildPayload(throwable, thread.name, System.currentTimeMillis(), fatal = true)
        runCatching { pendingFile(context).writeText(toJson(payload)) }
    }

    /** Upload the crash saved by the previous run (if any). Safe to call repeatedly, e.g. after sign-in. */
    fun flushPending(context: Context) {
        val app = context.applicationContext
        Thread({
            runCatching {
                val file = pendingFile(app)
                if (!file.isFile) return@runCatching
                val raw = file.readText().takeIf { it.isNotBlank() } ?: return@runCatching
                val data = parseFlatJson(raw) ?: run {
                    runCatching { file.delete() }
                    return@runCatching
                }
                if (uploadBlocking(data)) runCatching { file.delete() }
            }
        }, "crash-reporter-flush").start()
    }

    /** Report a caught (non-fatal) error. The same stage + exception class is uploaded at most once per process. */
    fun reportNonFatal(context: Context, stage: String, throwable: Throwable) {
        val key = stage + "|" + throwable.javaClass.name
        synchronized(lock) {
            if (!reportedNonFatal.add(key)) return
        }
        setStage(stage)
        val payload = buildPayload(throwable, Thread.currentThread().name, System.currentTimeMillis(), fatal = false)
        Thread({ runCatching { uploadBlocking(payload) } }, "crash-reporter-nonfatal").start()
    }

    internal fun buildPayload(throwable: Throwable, threadName: String, occurredAt: Long, fatal: Boolean): Map<String, Any?> =
        linkedMapOf(
            "app_version" to BuildConfig.VERSION_NAME,
            "version_code" to BuildConfig.VERSION_CODE,
            "device_model" to (Build.MANUFACTURER + " " + Build.MODEL).trim(),
            "sdk_int" to Build.VERSION.SDK_INT,
            "exception_class" to throwable.javaClass.name,
            "message" to (throwable.message ?: "").take(1000),
            "stack_trace" to formatStackTrace(throwable, MAX_STACK_CHARS),
            "thread_name" to threadName,
            "active_bot_id" to activeBotId,
            "last_stage" to lastStage,
            "fatal" to fatal,
            "occurred_at" to occurredAt,
            // SPEC 12.4 required field; uploadBlocking replaces it with a server timestamp.
            "created_at" to occurredAt,
        )

    internal fun formatStackTrace(throwable: Throwable, maxChars: Int): String {
        var root: Throwable = throwable
        val seenRoot = mutableSetOf<Throwable>()
        while (root.cause != null && root.cause !in seenRoot && root.cause !== root) {
            seenRoot += root
            root = root.cause!!
        }
        val rootHeader = buildString {
            append(ROOT_CAUSE_HEADER).append('\n')
            append(root.javaClass.name).append(": ").append(root.message ?: "").append('\n')
            val rootTrace = StringWriter()
            root.printStackTrace(PrintWriter(rootTrace))
            rootTrace.toString().lineSequence().drop(1).take(ROOT_CAUSE_FRAME_LIMIT).forEach { append(it).append('\n') }
            append('\n')
        }
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        var trace = writer.toString()
        var cause = throwable.cause
        val seen = mutableSetOf<Throwable>(throwable)
        while (cause != null && cause !in seen) {
            seen += cause
            writer.buffer.setLength(0)
            cause.printStackTrace(PrintWriter(writer))
            trace += "\nCaused by: " + writer.toString()
            cause = cause.cause
        }
        val combined = rootHeader + trace
        if (combined.length <= maxChars) return combined
        val tailBudget = (maxChars - rootHeader.length).coerceAtLeast(0)
        return (rootHeader + trace.take(tailBudget)).take(maxChars)
    }

    private fun pendingFile(context: Context): File = File(context.filesDir, PENDING_FILE)

    private fun uploadBlocking(data: Map<String, Any?>): Boolean {
        val latch = java.util.concurrent.CountDownLatch(1)
        var ok = false
        val doc = LinkedHashMap<String, Any?>(data)
        doc["created_at"] = com.google.firebase.firestore.FieldValue.serverTimestamp()
        runCatching {
            com.google.firebase.firestore.FirebaseFirestore.getInstance().collection(COLLECTION).add(doc)
                .addOnCompleteListener { task ->
                    ok = task.isSuccessful
                    latch.countDown()
                }
        }.onFailure { latch.countDown() }
        runCatching { latch.await(30, java.util.concurrent.TimeUnit.SECONDS) }
        return ok
    }
    private fun toJson(doc: Map<String, Any?>): String = doc.entries.joinToString(",", "{", "}") { (k, v) ->
        "\"" + k + "\":" + when (val x = v) {
            null -> "null"
            is Boolean, is Int, is Long -> x.toString()
            else -> "\"" + escape(x.toString()) + "\""
        }
    }

    private fun escape(s: String): String = buildString {
        for (c in s) when (c) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
        }
    }

    /** Minimal flat-JSON reader for the pending crash file (strings, integers, booleans, null). */
    internal fun parseFlatJson(text: String): Map<String, Any?>? = runCatching {
        val out = linkedMapOf<String, Any?>()
        var i = text.indexOf('{') + 1
        fun skipWs() { while (i < text.length && text[i].isWhitespace()) i++ }
        fun readString(): String {
            val sb = StringBuilder()
            i++ // opening quote
            while (i < text.length && text[i] != '"') {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) {
                    val n = text[i + 1]
                    when (n) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            sb.append(text.substring(i + 2, i + 6).toInt(16).toChar())
                            i += 4
                        }
                        else -> sb.append(n)
                    }
                    i += 2
                } else {
                    sb.append(c)
                    i++
                }
            }
            i++ // closing quote
            return sb.toString()
        }
        while (i < text.length) {
            skipWs()
            if (i >= text.length || text[i] == '}') break
            if (text[i] == ',') { i++; continue }
            val key = readString()
            skipWs()
            if (text[i] == ':') i++
            skipWs()
            val value: Any? = if (text[i] == '"') {
                readString()
            } else {
                val start = i
                while (i < text.length && text[i] != ',' && text[i] != '}') i++
                when (val raw = text.substring(start, i).trim()) {
                    "null" -> null
                    "true" -> true
                    "false" -> false
                    else -> raw.toLongOrNull() ?: raw
                }
            }
            out[key] = value
        }
        out
    }.getOrNull()
}
