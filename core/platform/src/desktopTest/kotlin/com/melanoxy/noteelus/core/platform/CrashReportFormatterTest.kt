package com.melanoxy.noteelus.data.services

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashReportFormatterTest {

    @Test
    fun extractCrashTitleUsesSimpleExceptionClassAndNeverIncludesExceptionMessage() {
        val report = """
            2026-12-03T05:10:00Z
            Noteelus 1.0.94 — Mac OS X 15.2 (aarch64), Java 21.0.5
            java.lang.IllegalStateException: Secret note title should never leak
                at com.melanoxy.noteelus.AppKt.App(App.kt:42)
        """.trimIndent()

        val title = extractCrashTitle(report, "1.0.94")

        assertEquals("Crash (1.0.94): IllegalStateException", title)
        assertFalse("Secret note title" in title)
    }

    @Test
    fun extractCrashTitleFallsBackWhenNoExceptionClassIsPresent() {
        assertEquals("Crash (1.0.94)", extractCrashTitle("2026-12-03T05:10:00Z\njust text", "1.0.94"))
    }

    @Test
    fun formatCrashReportMarkdownEscapesTripleBackticksAndIncludesEnvironment() {
        val report = "java.lang.RuntimeException: bad ```fence```\n\tat Foo.bar(Foo.kt:1)"
        val markdown = formatCrashReportMarkdown(report, version = "1.0.94", system = "Android 15 (API 35)")

        assertContains(markdown, "- **Noteelus**: 1.0.94")
        assertContains(markdown, "- **System**: Android 15 (API 35)")
        assertContains(markdown, "bad '''fence'''")
        assertFalse("```fence```" in markdown)
    }

    @Test
    fun buildGitHubCrashIssueUrlTargetsPublicRepoWithCrashLabelAndPercentEncodesUtf8() {
        val report = """
            2026-12-03T05:10:00Z
            Noteelus 1.0.94 — Mac OS X 15.2 (aarch64)
            java.lang.IllegalStateException: Échec réseau & paramètres = ?
                at com.melanoxy.noteelus.AppKt.App(App.kt:10)
        """.trimIndent()

        val url = buildGitHubCrashIssueUrl(report, version = "1.0.94", system = "Mac OS X 15.2 (aarch64)")

        assertTrue(url.startsWith("$CRASH_REPORT_GITHUB_ISSUES_NEW_URL?labels=crash&title="))
        assertContains(url, "&body=")
        assertContains(url, "%C3%89chec")
        assertFalse(' ' in url)
        assertFalse('\n' in url)
        assertFalse('&' in url.substringAfter("&body="))
    }

    @Test
    fun buildGitHubCrashIssueUrlCapsOversizedReportsInBothKeepStartAndKeepEndModes() {
        val oversized = buildString {
            append("2026-12-03T05:00:00Z\nNoteelus 1.0.94 — TestOS\njava.lang.IllegalStateException: OLD_START\n")
            repeat(500) { append("\tat com.melanoxy.noteelus.Frame$it(File.kt:$it)\n") }
            append("2026-12-03T05:10:00Z\nNoteelus 1.0.94 — TestOS\njava.lang.IllegalArgumentException: LATEST_END\n")
        }

        val startKeptUrl = buildGitHubCrashIssueUrl(oversized, version = "1.0.94", system = "TestOS", keepEnd = false)
        assertTrue(startKeptUrl.length <= 7_000, "URL length was ${startKeptUrl.length}")
        assertContains(startKeptUrl, "OLD_START")
        assertContains(startKeptUrl, "truncated")

        val endKeptUrl = buildGitHubCrashIssueUrl(oversized, version = "1.0.94", system = "TestOS", keepEnd = true)
        assertTrue(endKeptUrl.length <= 7_000, "URL length was ${endKeptUrl.length}")
        assertContains(endKeptUrl, "LATEST_END")
        assertFalse("OLD_START" in endKeptUrl)
        assertContains(endKeptUrl, "truncated")
    }

    @Test
    fun extractCrashTitleAndMarkdownPreferLoggedVersionWhenReportedAfterUpgrade() {
        val report = """
            2026-12-15T01:18:45.650873Z
            Noteelus 1.0.203 — Android 17 (API 37, arm64-v8a)
            java.lang.ExceptionInInitializerError
                at com.melanoxy.noteelus.data.semantic.NotesMapEngineKt.<clinit>(NotesMapEngine.kt:1)
        """.trimIndent()

        assertEquals(
            "Crash (1.0.203): ExceptionInInitializerError",
            extractCrashTitle(report, version = "1.0.204"),
        )
        val markdown = formatCrashReportMarkdown(report, version = "1.0.204", system = "Android 17 (API 37)")
        assertContains(markdown, "- **Noteelus**: 1.0.203 (reported from 1.0.204)")
    }

    @Test
    fun extractCrashTitleUsesNewestEntryWhenKeepEndIsTrue() {
        val report = """
            2026-12-15T01:18:45.650873Z
            Noteelus 1.0.203 — Android 17 (API 37, arm64-v8a)
            java.lang.ExceptionInInitializerError
                at com.melanoxy.noteelus.data.semantic.NotesMapEngineKt.<clinit>(NotesMapEngine.kt:1)

            2026-12-15T02:10:00Z
            Noteelus 1.0.205 — Android 17 (API 37, arm64-v8a)
            java.lang.IllegalArgumentException: bad input
                at com.melanoxy.noteelus.AppKt.App(App.kt:42)
        """.trimIndent()

        assertEquals(
            "Crash (1.0.205): IllegalArgumentException",
            extractCrashTitle(report, version = "1.0.205", keepEnd = true),
        )
    }

    @Test
    fun buildGitHubCrashIssueUrlKeepEndPreservesNewestCrashHeaderWhenSingleEntryIsOversized() {
        val oversized = buildString {
            append("2026-12-17T01:00:00Z\nNoteelus 1.0.246 — Android 16\njava.lang.IllegalStateException: OLD_CRASH\n")
            append("\tat com.melanoxy.noteelus.OldFrame(Old.kt:1)\n\n")
            append("2026-12-18T07:57:02Z\nNoteelus 1.0.247 — Android 16\njava.lang.IllegalArgumentException: NEWEST_HEADER\n")
            repeat(500) { append("\tat com.melanoxy.noteelus.Frame$it(File.kt:$it)\n") }
        }

        val url = buildGitHubCrashIssueUrl(oversized, version = "1.0.247", system = "Android 16", keepEnd = true)

        assertTrue(url.length <= 7_000, "URL length was ${url.length}")
        assertContains(url, "NEWEST_HEADER")
        assertContains(url, "Frame0")
        assertFalse("OLD_CRASH" in url)
        assertContains(url, "truncated")
    }
}
