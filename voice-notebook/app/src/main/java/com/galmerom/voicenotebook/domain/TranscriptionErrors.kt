package com.galmerom.voicenotebook.domain

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class TranscriptionFailure {
    OFFLINE,
    APP_CHECK,
    API_DISABLED,
    MODEL,
    EMPTY,
    UNPARSABLE,
    MISSING_FILE,
    TOO_LARGE,
    OTHER,
}

fun classifyTranscriptionError(error: Throwable): TranscriptionFailure {
    val chain = generateSequence(error) { it.cause }.take(6).toList()
    val text = chain.joinToString(" ") { "${it.javaClass.name} ${it.message.orEmpty()}" }.lowercase()
    return when {
        "app check" in text ||
            "appcheck" in text ||
            "app_check" in text ||
            "permission_denied" in text ||
            "permission denied" in text ||
            " 403" in text ||
            text.contains("403") -> TranscriptionFailure.APP_CHECK
        "has not been used" in text ||
            "service_disabled" in text ||
            "api_disabled" in text ||
            "it is disabled" in text ||
            ("generativelanguage" in text && ("disabled" in text || "not been used" in text || "not enabled" in text)) ||
            ("firebasevertexai" in text && ("disabled" in text || "not been used" in text)) ->
            TranscriptionFailure.API_DISABLED
        "thinking" in text ||
            "minimal" in text ||
            ("model" in text && ("not found" in text || "unsupported" in text || "invalid" in text)) ->
            TranscriptionFailure.MODEL
        chain.any { it is UnknownHostException || it is SocketTimeoutException || it is IOException } ->
            TranscriptionFailure.OFFLINE
        else -> TranscriptionFailure.OTHER
    }
}

fun transcriptionMessage(failure: TranscriptionFailure): String = when (failure) {
    TranscriptionFailure.OFFLINE -> "אין חיבור. התמלול ימשיך כשהרשת תחזור."
    TranscriptionFailure.APP_CHECK -> "App Check חסם את הבקשה. צריך לרשום את אסימון הבדיקה במסוף Firebase."
    TranscriptionFailure.API_DISABLED -> "שירות Gemini לא מופעל בפרויקט Firebase."
    TranscriptionFailure.MODEL -> "המודל או הגדרת החשיבה נדחו."
    TranscriptionFailure.EMPTY -> "התמלול חזר ריק."
    TranscriptionFailure.UNPARSABLE -> "התשובה מהמודל לא ניתנת לקריאה."
    TranscriptionFailure.MISSING_FILE -> "קובץ ההקלטה לא נמצא."
    TranscriptionFailure.TOO_LARGE -> "ההקלטה נשמרה, אבל היא גדולה מדי לתמלול בקריאה אחת. אפשר לערוך את הטקסט ידנית."
    TranscriptionFailure.OTHER -> "התמלול לא הצליח. ננסה שוב."
}

fun transcriptionRetries(failure: TranscriptionFailure): Boolean = when (failure) {
    TranscriptionFailure.MISSING_FILE, TranscriptionFailure.TOO_LARGE -> false
    else -> true
}

fun transcriptionScreenText(failure: TranscriptionFailure, exceptionClass: String?): String {
    val hint = exceptionClass?.takeIf { it.isNotBlank() && it != "none" } ?: "אין חריגה"
    return "${transcriptionMessage(failure)} · $hint"
}
