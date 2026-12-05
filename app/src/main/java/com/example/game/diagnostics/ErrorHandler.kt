package com.example.game.diagnostics

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ErrorSeverity {
    INFO,
    WARNING,
    ERROR,
    CRITICAL
}

data class ErrorRecord(
    val timestampMs: Long,
    val category: String,
    val message: String,
    val severity: ErrorSeverity,
    val stackSnippet: String? = null
)

/**
 * Centralized error detection, logging, and diagnostic reporting hub.
 * Maintains a bounded ring buffer to prevent memory leaks and never logs
 * sensitive credentials or personal data.
 */
object ErrorHandler {
    private const val TAG = "ClassicCandyDiag"
    private const val MAX_RECORDS = 100

    private val lock = Any()
    private val buffer = ArrayDeque<ErrorRecord>(MAX_RECORDS)
    private val _records = MutableStateFlow<List<ErrorRecord>>(emptyList())
    val records: StateFlow<List<ErrorRecord>> = _records.asStateFlow()

    fun reportError(
        category: String,
        message: String,
        throwable: Throwable? = null,
        severity: ErrorSeverity = ErrorSeverity.ERROR
    ) {
        val snippet = throwable?.stackTrace?.take(4)?.joinToString("\n") { "  at $it" }
        val record = ErrorRecord(
            timestampMs = System.currentTimeMillis(),
            category = category,
            message = message,
            severity = severity,
            stackSnippet = snippet
        )

        synchronized(lock) {
            if (buffer.size >= MAX_RECORDS) {
                buffer.removeFirst()
            }
            buffer.addLast(record)
            _records.value = buffer.toList()
        }

        try {
            when (severity) {
                ErrorSeverity.INFO -> Log.i(TAG, "[$category] $message")
                ErrorSeverity.WARNING -> Log.w(TAG, "[$category] $message", throwable)
                ErrorSeverity.ERROR, ErrorSeverity.CRITICAL -> Log.e(TAG, "[$category] $message", throwable)
            }
        } catch (_: RuntimeException) {
            // Safe fallback in pure JVM unit test environments without Android Log stubs
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _records.value = emptyList()
        }
    }

    fun buildDiagnosticSummary(appVersion: String, contentVersion: Int, levelsValid: Boolean): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val snapshot = synchronized(lock) { buffer.toList() }
        return buildString {
            appendLine("Classic Candy Diagnostic Report")
            appendLine("App Version: $appVersion | Content Version: $contentVersion")
            appendLine("500-Level Validation: ${if (levelsValid) "PASSED" else "ISSUES DETECTED"}")
            appendLine("Recorded Events: ${snapshot.size}")
            appendLine("---")
            if (snapshot.isEmpty()) {
                appendLine("No errors or warnings recorded.")
            } else {
                snapshot.takeLast(25).forEach { rec ->
                    appendLine("[${fmt.format(Date(rec.timestampMs))}] ${rec.severity} (${rec.category}): ${rec.message}")
                    if (!rec.stackSnippet.isNullOrBlank()) {
                        appendLine(rec.stackSnippet)
                    }
                }
            }
        }
    }
}
