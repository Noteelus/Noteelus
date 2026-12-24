package com.melanoxy.noteelus.core.platform

fun parseSingleByteRange(header: String, totalSize: Long): Pair<Long, Long>? {
    if (totalSize <= 0L) return null
    val trimmed = header.trim()
    if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
    val spec = trimmed.substring(6).substringBefore(',').trim()
    val dash = spec.indexOf('-')
    if (dash < 0) return null
    val startPart = spec.substring(0, dash).trim()
    val endPart = spec.substring(dash + 1).trim()
    if (startPart.isEmpty()) {
        val suffix = endPart.toLongOrNull() ?: return null
        if (suffix <= 0L) return null
        val start = (totalSize - suffix).coerceAtLeast(0L)
        return start to (totalSize - 1L)
    }
    val start = startPart.toLongOrNull() ?: return null
    if (start < 0L || start >= totalSize) return null
    val end = if (endPart.isEmpty()) {
        totalSize - 1L
    } else {
        val parsed = endPart.toLongOrNull() ?: return null
        if (parsed < start) return null
        parsed.coerceAtMost(totalSize - 1L)
    }
    return start to end
}
