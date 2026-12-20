package com.example.core.security

import android.util.Log

/**
 * Security-hardened logger that redacts SIP credentials, digest headers,
 * Authorization tokens, and passwords before writing to Android Logcat.
 */
object SecureLogger {
    private const val PREFIX = "IPCALL/"

    private val sensitivePatterns = listOf(
        Regex("""(?i)(authorization|proxy-authorization)\s*:\s*.*"""),
        Regex("""(?i)(password|passphrase|secret|api[_-]?key|token|bearer)\s*[=:]\s*[^\s,;]+"""),
        Regex("""(?i)(response|cnonce|nonce)\s*=\s*"?[^",\s]+"?""")
    )

    fun redact(message: String): String {
        var sanitized = message
        for (pattern in sensitivePatterns) {
            sanitized = sanitized.replace(pattern) { match ->
                val head = match.value.substringBefore(':').substringBefore('=').trim()
                "$head=[REDACTED]"
            }
        }
        return sanitized
    }

    fun d(tag: String, message: String) {
        Log.d(PREFIX + tag, redact(message))
    }

    fun i(tag: String, message: String) {
        Log.i(PREFIX + tag, redact(message))
    }

    fun w(tag: String, message: String) {
        Log.w(PREFIX + tag, redact(message))
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        Log.e(PREFIX + tag, redact(message), throwable)
    }
}
