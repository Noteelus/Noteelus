package com.melanoxy.noteelus.data.services

const val CRASH_LOG_FILE_NAME = "crash.log"
const val CRASH_LOG_MAX_BYTES = 64 * 1024
const val PENDING_CRASH_FILE_NAME = "pending-crash.log"
const val PENDING_CRASH_MAX_BYTES = 16 * 1024

// The newest crashes are at the end
internal fun keepCrashLogEnd(log: ByteArray): ByteArray {
    return log.copyOfRange(maxOf(0, log.size - CRASH_LOG_MAX_BYTES), log.size)
}

// Keeps the start of the latest crash (timestamp, version, OS, exception header, top stack frames)
internal fun capPendingCrashBytes(bytes: ByteArray): ByteArray {
    return if (bytes.size <= PENDING_CRASH_MAX_BYTES) bytes else bytes.copyOf(PENDING_CRASH_MAX_BYTES)
}

// Short, privacy-safe OS / runtime description for crash reports (safe on a dying thread)
expect fun crashSystemSummary(): String

// A stack trace with its messages taken out: each exception's class, « Caused by: » and
// « Suppressed: » with their classes, and the frames. A line that is none of these is a message's
// A frame is « at <method>(<File.kt:line|Unknown Source|Native Method|Compiled Code>) » and nothing else:
// a line of a message that starts with « at » (a note's text quoted inside parens) is not one
private val FRAME = Regex("^\\s*(at [A-Za-z0-9_.$<>/\\-]+\\((?:[A-Za-z0-9_.\\-$]+:\\d+|Unknown Source|Native Method|Compiled Code)\\)|\\.\\.\\. \\d+ more)\\s*$")
private val HEADER = Regex("^(\\s*)(Caused by: |Suppressed: )?([\\w$.]+)(: .*)?$")

internal fun withoutMessages(trace: String): String {
    var isFirst = true
    var afterAFrame = true
    return trace.lines().mapNotNull { line ->
        when {
            FRAME.containsMatchIn(line) -> line.also { afterAFrame = true }
            isFirst || (afterAFrame && line.trimStart().let { it.startsWith("Caused by: ") || it.startsWith("Suppressed: ") }) -> {
                isFirst = false
                afterAFrame = false
                HEADER.find(line)?.let { "${it.groupValues[1]}${it.groupValues[2]}${it.groupValues[3]}" }
            }
            else -> null
        }
    }.joinToString("\n")
}
