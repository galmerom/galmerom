package com.galmerom.meetupspeakers

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.google.firebase.firestore.FirebaseFirestore
/**
 * Lightweight error reporting for debugging from the box (`python3 devkit/app_errors.py <slug>`).
 *
 * - [install] hooks the uncaught-exception handler: a crash is written to a local buffer first
 *   (always safe, even offline), then the previous handler runs so Android still shows/closes normally.
 * - [report] records a non-fatal error.
 * - Buffered errors are kept in filesDir/app_errors.jsonl (max [MAX_BUFFERED] lines).
 * - With Firebase (--firebase), [flush] uploads buffered errors to the Firestore collection [COLLECTION]
 *   using the same field names as vn_errors (timestamp, app_version, exception_class, message, cause_chain...).
 *   Add a create-only rule for that collection, and set "error_collection" in devkit/apps_registry.json.
 * - Optional: for full native crash reports add Firebase Crashlytics
 *   (plugin com.google.firebase.crashlytics + "com.google.firebase:firebase-crashlytics"), and call
 *   FirebaseCrashlytics.getInstance().recordException(t) inside [report].
 */
object ErrorReporter {
    const val COLLECTION = CrashReporter.COLLECTION
    private const val FILE = "app_errors.jsonl"
    private const val MAX_BUFFERED = 50
    private val lock = Any()

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                writeLocal(app, error, fatal = true, screen = thread.name)
            } catch (_: Throwable) {
                // never let reporting hide the original crash
            }
            previous?.uncaughtException(thread, error)
        }
        flush(app)
    }

    fun report(context: Context, error: Throwable, screen: String? = null) {
        val app = context.applicationContext
        try {
            writeLocal(app, error, fatal = false, screen = screen)
        } catch (_: Throwable) {
        }
    }

    private fun writeLocal(context: Context, error: Throwable, fatal: Boolean, screen: String?) {
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        val cause = generateSequence(error.cause) { it.cause }.take(5)
            .joinToString(" <- ") { it.javaClass.name + ": " + (it.message ?: "") }
        val doc = linkedMapOf<String, Any?>(
            "timestamp" to isoNow(),
            "app_version" to BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
            "exception_class" to error.javaClass.name,
            "message" to (error.message ?: "").take(1000),
            "cause_chain" to (cause.ifEmpty { sw.toString() }).take(4000),
            "model_name" to (Build.MANUFACTURER + " " + Build.MODEL),
            "fatal" to fatal,
            "screen" to (screen ?: ""),
            "slug" to AppConfig.SLUG,
        )
        synchronized(lock) {
            val f = File(context.filesDir, FILE)
            f.appendText(toJson(doc) + "\n")
            val lines = f.readLines()
            if (lines.size > MAX_BUFFERED) f.writeText(lines.takeLast(MAX_BUFFERED).joinToString("\n") + "\n")
        }
    }

    /** Upload buffered errors to Firestore, then clear the ones that were sent. Safe to call repeatedly. */
    fun flush(context: Context) {
        val app = context.applicationContext
        val f = File(app.filesDir, FILE)
        val lines = synchronized(lock) { if (f.exists()) f.readLines().filter { it.isNotBlank() } else emptyList() }
        if (lines.isEmpty()) return
        // Without google-services.json there is no Firebase app yet: keep the
        // buffered errors locally and let the app open normally.
        if (com.google.firebase.FirebaseApp.getApps(app).isEmpty()) return
        val db = try {
            FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            return
        }
        var pending = lines.size
        val failed = mutableListOf<String>()
        for (line in lines) {
            val data = parseFlatJson(line)
            db.collection(COLLECTION).add(data)
                .addOnCompleteListener { task ->
                    synchronized(lock) {
                        if (!task.isSuccessful) failed.add(line)
                        pending--
                        if (pending == 0) {
                            val newer = if (f.exists()) f.readLines().filter { it.isNotBlank() && it !in lines } else emptyList()
                            val keep = failed + newer
                            if (keep.isEmpty()) f.delete() else f.writeText(keep.joinToString("\n") + "\n")
                        }
                    }
                }
        }
    }

    private fun parseFlatJson(line: String): Map<String, Any> {
        val out = mutableMapOf<String, Any>()
        val re = Regex("\"((?:[^\"\\\\]|\\\\.)*)\":(?:\"((?:[^\"\\\\]|\\\\.)*)\"|(true|false))")
        for (m in re.findAll(line)) {
            val k = unescape(m.groupValues[1])
            out[k] = if (m.groupValues[3].isNotEmpty()) m.groupValues[3] == "true" else unescape(m.groupValues[2])
        }
        return out
    }

    private fun unescape(s: String): String =
        s.replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\")
    private fun isoNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun toJson(doc: Map<String, Any?>): String = doc.entries.joinToString(",", "{", "}") { (k, v) ->
        "\"" + k + "\":" + when (v) {
            is Boolean -> v.toString()
            else -> "\"" + escape(v?.toString() ?: "") + "\""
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
}
