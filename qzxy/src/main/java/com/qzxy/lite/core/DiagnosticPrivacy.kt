package com.qzxy.lite.core

/** Strict allowlist: no raw message, URL, body, identifier or error text survives. */
object DiagnosticPrivacy {
    private val safeTags = setOf("boot", "http", "diag", "crash", "bath")
    private val safeEvents = setOf("start", "log", "cleared", "open", "bind", "failed")
    private val safeMethods = setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")

    fun event(tag: String, message: String): String {
        val safeTag = tag.lowercase().takeIf { it in safeTags } ?: "event"
        val label = message.trim().takeWhile { it.isLetter() }.lowercase()
            .takeIf { it in safeEvents } ?: "recorded"
        return "tag=" + safeTag + " event=" + label
    }

    fun http(method: String, code: Int?, durationMs: Long): String {
        val safeMethod = method.uppercase().takeIf { it in safeMethods } ?: "OTHER"
        val safeCode = code?.takeIf { it in 100..599 } ?: 0
        return "method=" + safeMethod + " code=" + safeCode + " durationMs=" + durationMs.coerceIn(0, 86_400_000)
    }

    /** Fail closed, including numeric/JSON/form/case/encoded identifiers and unknown fields. */
    @Suppress("UNUSED_PARAMETER")
    fun redact(text: String): String = "[content omitted]"
}
