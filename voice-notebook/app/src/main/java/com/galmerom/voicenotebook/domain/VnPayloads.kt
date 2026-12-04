package com.galmerom.voicenotebook.domain

object VnPayloads {
    const val MAX_AUDIO_BYTES = 20_000_000L
    const val MAX_AUDIO_MS = 86_400_000L

    val errorKeys = setOf(
        "timestamp",
        "app_version",
        "exception_class",
        "message",
        "cause_chain",
        "model_name",
        "app_check_status",
        "audio_bytes",
        "audio_ms",
        "hebrew_reason",
    )
    val requiredErrorKeys = errorKeys - "hebrew_reason"

    fun errorFields(
        timestampMillis: Long,
        appVersion: String,
        exceptionClass: String,
        message: String,
        causeChain: String,
        modelName: String,
        appCheckStatus: String,
        audioBytes: Long,
        audioMs: Long,
        hebrewReason: String?,
    ): Map<String, Any> {
        val fields = linkedMapOf<String, Any>(
            "timestamp" to timestampMillis,
            "app_version" to appVersion.take(40),
            "exception_class" to exceptionClass.ifBlank { "none" }.take(200),
            "message" to message.ifBlank { "none" }.take(1500),
            "cause_chain" to causeChain.take(4000),
            "model_name" to modelName.take(80),
            "app_check_status" to appCheckStatus.take(80),
            "audio_bytes" to audioBytes.coerceIn(0L, MAX_AUDIO_BYTES),
            "audio_ms" to audioMs.coerceIn(0L, MAX_AUDIO_MS),
        )
        val reason = hebrewReason?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
        if (reason != null) fields["hebrew_reason"] = reason
        return fields
    }

    fun errorViolations(fields: Map<String, Any>): List<String> {
        val problems = mutableListOf<String>()
        if (!fields.keys.containsAll(requiredErrorKeys)) problems += "missing required keys"
        if (!errorKeys.containsAll(fields.keys)) problems += "unexpected keys"
        val version = fields["app_version"] as? String
        if (version == null || version.length > 40) problems += "app_version"
        val exceptionClass = fields["exception_class"] as? String
        if (exceptionClass == null || exceptionClass.isEmpty() || exceptionClass.length > 200) problems += "exception_class"
        val message = fields["message"] as? String
        if (message == null || message.length > 1500) problems += "message"
        val chain = fields["cause_chain"] as? String
        if (chain == null || chain.length > 4000) problems += "cause_chain"
        val model = fields["model_name"] as? String
        if (model == null || model.length > 80) problems += "model_name"
        val status = fields["app_check_status"] as? String
        if (status == null || status.length > 80) problems += "app_check_status"
        val bytes = fields["audio_bytes"]
        if (bytes !is Long || bytes !in 0L..MAX_AUDIO_BYTES) problems += "audio_bytes"
        val ms = fields["audio_ms"]
        if (ms !is Long || ms !in 0L..MAX_AUDIO_MS) problems += "audio_ms"
        val reason = fields["hebrew_reason"]
        if (reason != null && (reason !is String || reason.length > 300)) problems += "hebrew_reason"
        if (fields["timestamp"] !is Long) problems += "timestamp"
        return problems
    }

    fun deviceFields(
        token: String,
        appVersion: String,
        createdAtMillis: Long,
        deviceModel: String?,
    ): Map<String, Any> {
        val fields = linkedMapOf<String, Any>(
            "token" to token,
            "app_version" to appVersion.take(40),
            "created_at" to createdAtMillis,
        )
        val model = deviceModel?.take(80)?.takeIf { it.isNotEmpty() }
        if (model != null) fields["device_model"] = model
        return fields
    }

    fun deviceViolations(fields: Map<String, Any>): List<String> {
        val allowed = setOf("token", "app_version", "created_at", "device_model")
        val required = setOf("token", "app_version", "created_at")
        val problems = mutableListOf<String>()
        if (!fields.keys.containsAll(required)) problems += "missing required keys"
        if (!allowed.containsAll(fields.keys)) problems += "unexpected keys"
        val token = fields["token"] as? String
        if (token == null || token.length !in 30..64) problems += "token"
        val version = fields["app_version"] as? String
        if (version == null || version.length > 40) problems += "app_version"
        if (fields["created_at"] !is Long) problems += "created_at"
        val model = fields["device_model"]
        if (model != null && (model !is String || model.length > 80)) problems += "device_model"
        return problems
    }
}
