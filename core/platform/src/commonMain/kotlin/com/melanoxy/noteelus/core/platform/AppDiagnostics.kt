package com.melanoxy.noteelus.core.platform

import kotlin.concurrent.Volatile
import kotlin.time.Clock

private const val MAX_DIAGNOSTIC_TRACE_LINES = 12
private val SAFE_EXTENSION = Regex("[A-Za-z0-9]{1,16}")

// Writes handled, non-fatal operational failures (video decoding/streaming, vault opening,
// Drive transfers, attachment imports) into crash.log so Settings -> À propos captures them too,
// while stripping exception messages whenever an encrypted container is open.
object AppDiagnostics {

    @Volatile
    private var sink: ((String) -> Unit)? = null

    @Volatile
    private var keepsNoMessage: () -> Boolean = { false }

    @Volatile
    private var telemetrySink: ((DiagnosticEvent) -> Unit)? = null

    fun install(storage: FileStorageManager, keepsNoMessage: () -> Boolean = { false }) {
        this.keepsNoMessage = keepsNoMessage
        this.sink = { entry -> runCatching { storage.appendToCrashLog(entry) } }
    }

    fun setTelemetrySink(sink: ((DiagnosticEvent) -> Unit)?) {
        this.telemetrySink = sink
    }

    fun reset() {
        sink = null
        keepsNoMessage = { false }
        telemetrySink = null
    }

    fun safeExtensionOf(nameOrPath: String): String {
        val leaf = nameOrPath.substringAfterLast('/').substringAfterLast('\\')
        if ('.' !in leaf) return "none"
        val ext = leaf.substringAfterLast('.').lowercase()
        return ext.takeIf { SAFE_EXTENSION.matches(it) } ?: "other"
    }

    fun recordError(
        tag: String,
        event: String,
        details: String? = null,
        throwable: Throwable? = null,
        safeTrace: String? = null,
        reportToTelemetry: Boolean = false,
    ) {
        val target = sink
        if (target != null) {
            try {
                val redact = runCatching { keepsNoMessage() }.getOrDefault(true)
                val entry = buildString {
                    append(Clock.System.now())
                    append(" [")
                    append(tag)
                    append("] ")
                    append(event)
                    if (!redact && !details.isNullOrBlank()) {
                        append(" (")
                        append(details)
                        append(')')
                    }
                    if (throwable != null) {
                        val rawTrace = throwable.stackTraceToString()
                        val filtered = if (redact) {
                            withoutMessages(rawTrace)
                        } else {
                            rawTrace
                        }
                        val trimmed = trimTraceLines(filtered)
                        if (trimmed.isNotBlank()) {
                            append('\n')
                            append(trimmed)
                        }
                    } else if (!safeTrace.isNullOrBlank()) {
                        val filtered = if (redact) withoutMessages(safeTrace) else safeTrace
                        val trimmed = trimTraceLines(filtered)
                        if (trimmed.isNotBlank()) {
                            append('\n')
                            append(trimmed)
                        }
                    }
                    append("\n\n")
                }
                target(entry)
            } catch (_: Throwable) {
            }
        }
        if (reportToTelemetry) {
            val telemetry = telemetrySink ?: return
            try {
                telemetry(
                    DiagnosticEvent(
                        tag = tag,
                        event = event,
                        throwable = throwable,
                        safeTrace = safeTrace,
                    ),
                )
            } catch (_: Throwable) {
            }
        }
    }

    private fun trimTraceLines(trace: String): String {
        val lines = trace.lineSequence().filter { it.isNotEmpty() }.toList()
        if (lines.size <= MAX_DIAGNOSTIC_TRACE_LINES) return lines.joinToString("\n")
        val kept = lines.take(MAX_DIAGNOSTIC_TRACE_LINES).toMutableList()
        val causedIndex = lines.indexOfFirst { it.trimStart().startsWith("Caused by: ") }
        if (causedIndex >= MAX_DIAGNOSTIC_TRACE_LINES) {
            kept += lines.drop(causedIndex).take(4)
        }
        return kept.joinToString("\n")
    }
}
