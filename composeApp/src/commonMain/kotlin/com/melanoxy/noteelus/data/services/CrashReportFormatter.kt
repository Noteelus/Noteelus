package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.ui.screens.settings.getAppVersion

const val CRASH_REPORT_GITHUB_ISSUES_NEW_URL = "https://github.com/Noteelus/noteelus.github.io/issues/new"
const val CRASH_REPORT_GITHUB_LABEL = "crash"
private const val MAX_GITHUB_ISSUE_URL_LENGTH = 7_000
private const val TRUNCATED_SUFFIX = "\n… (truncated)"
private const val TRUNCATED_PREFIX = "… (truncated)\n"

private val ISO_TIMESTAMP_LINE = Regex("^\\d{4}-\\d{2}-\\d{2}T\\S+.*")
private val EXCEPTION_CLASS_LINE = Regex("^([A-Za-z_][\\w$]*(?:\\.[A-Za-z_][\\w$]*)*)(?::.*)?$")

/**
 * Extracts a privacy-safe issue title containing only the app version and simple exception class
 * name (never the exception message).
 */
fun extractCrashTitle(report: String, version: String): String {
    val cleanVersion = version.trim().ifEmpty { "?" }
    for (rawLine in report.lineSequence()) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue
        if (ISO_TIMESTAMP_LINE.matches(line)) continue
        if (line.startsWith("Noteelus ")) continue
        if (line.startsWith("at ") || line.startsWith("... ")) continue
        if (line.startsWith("Caused by:") || line.startsWith("Suppressed:")) continue

        val className = EXCEPTION_CLASS_LINE.matchEntire(line)?.groupValues?.get(1) ?: continue
        val looksLikeThrowable = '.' in className ||
            className.endsWith("Exception") ||
            className.endsWith("Error") ||
            className.endsWith("Throwable")
        if (!looksLikeThrowable) continue

        val simpleName = className.substringAfterLast('.')
        if (simpleName.isNotEmpty()) {
            return "Crash ($cleanVersion): $simpleName"
        }
    }
    return "Crash ($cleanVersion)"
}

/**
 * Formats a crash report as GitHub-flavored Markdown with triple-backtick escaping.
 */
fun formatCrashReportMarkdown(
    report: String,
    version: String = getAppVersion(),
    system: String = crashSystemSummary(),
): String {
    val safeReport = report.trim().replace("```", "'''")
    return buildString {
        append("### Environment\n")
        append("- **Noteelus**: ").append(version.trim().ifEmpty { "?" }).append('\n')
        append("- **System**: ").append(system.trim().ifEmpty { "?" }).append("\n\n")
        append("### Steps to reproduce (optional)\n")
        append("<!-- Describe what you were doing right before the crash -->\n\n")
        append("### Crash log\n")
        append("```\n")
        append(safeReport)
        append("\n```")
    }
}

/**
 * Builds a pre-filled GitHub new-issue URL bounded to [MAX_GITHUB_ISSUE_URL_LENGTH] characters.
 * When [keepEnd] is true (e.g., full `crash.log` from Settings), truncation preserves the newest
 * entries at the end of the log.
 */
fun buildGitHubCrashIssueUrl(
    report: String,
    version: String = getAppVersion(),
    system: String = crashSystemSummary(),
    keepEnd: Boolean = false,
): String {
    val title = extractCrashTitle(report, version)

    fun urlFor(reportText: String): String {
        val body = formatCrashReportMarkdown(reportText, version, system)
        return buildString {
            append(CRASH_REPORT_GITHUB_ISSUES_NEW_URL)
            append("?labels=").append(percentEncodeRfc3986(CRASH_REPORT_GITHUB_LABEL))
            append("&title=").append(percentEncodeRfc3986(title))
            append("&body=").append(percentEncodeRfc3986(body))
        }
    }

    val fullUrl = urlFor(report)
    if (fullUrl.length <= MAX_GITHUB_ISSUE_URL_LENGTH) return fullUrl

    var low = 0
    var high = report.length
    var best = urlFor(if (keepEnd) TRUNCATED_PREFIX.trim() else TRUNCATED_SUFFIX.trim())
    while (low <= high) {
        val mid = (low + high) ushr 1
        val candidateReport = if (mid == 0) {
            if (keepEnd) TRUNCATED_PREFIX.trim() else TRUNCATED_SUFFIX.trim()
        } else if (keepEnd) {
            TRUNCATED_PREFIX + report.takeLast(mid).trimStart()
        } else {
            report.take(mid).trimEnd() + TRUNCATED_SUFFIX
        }
        val candidateUrl = urlFor(candidateReport)
        if (candidateUrl.length <= MAX_GITHUB_ISSUE_URL_LENGTH) {
            best = candidateUrl
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return best
}

private fun percentEncodeRfc3986(value: String): String {
    val bytes = value.encodeToByteArray()
    val out = StringBuilder(bytes.size * 2)
    for (b in bytes) {
        val code = b.toInt() and 0xFF
        if (isUnreservedRfc3986(code)) {
            out.append(code.toChar())
        } else {
            out.append('%')
            out.append(HEX_DIGITS[code ushr 4])
            out.append(HEX_DIGITS[code and 0x0F])
        }
    }
    return out.toString()
}

private fun isUnreservedRfc3986(code: Int): Boolean {
    return (code in 'A'.code..'Z'.code) ||
        (code in 'a'.code..'z'.code) ||
        (code in '0'.code..'9'.code) ||
        code == '-'.code ||
        code == '_'.code ||
        code == '.'.code ||
        code == '~'.code
}

private val HEX_DIGITS = charArrayOf(
    '0', '1', '2', '3', '4', '5', '6', '7',
    '8', '9', 'A', 'B', 'C', 'D', 'E', 'F',
)
