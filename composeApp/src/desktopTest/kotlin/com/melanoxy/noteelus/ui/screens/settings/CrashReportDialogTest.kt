package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.crash_dialog_auto_sent_notice
import noteelus.composeapp.generated.resources.crash_dialog_body
import noteelus.composeapp.generated.resources.crash_dialog_copied
import noteelus.composeapp.generated.resources.crash_dialog_copy
import noteelus.composeapp.generated.resources.crash_dialog_dismiss
import noteelus.composeapp.generated.resources.crash_dialog_report_github
import org.jetbrains.compose.resources.getString
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertTrue

class CrashReportDialogTest {

    private fun waitUntil(description: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val start = System.currentTimeMillis()
        while (!condition()) {
            if (System.currentTimeMillis() - start > timeoutMillis) {
                error("Timed out waiting for $description")
            }
            Thread.sleep(16)
        }
    }

    @Test
    fun dialogShowsReportAndTriggersReportCopyAndDismissCallbacks() = runBlocking {
        val bodyText = getString(Res.string.crash_dialog_body)
        val reportLabel = getString(Res.string.crash_dialog_report_github)
        val copyLabel = getString(Res.string.crash_dialog_copy)
        val copiedLabel = getString(Res.string.crash_dialog_copied)
        val dismissLabel = getString(Res.string.crash_dialog_dismiss)

        val reportSample = "2026-12-03T05:10:00Z\nNoteelus 1.0.94 — macOS\njava.lang.IllegalStateException: test crash"
        val reported = AtomicBoolean(false)
        val copied = AtomicBoolean(false)
        val dismissed = AtomicBoolean(false)

        TestScene {
            NoteeTheme {
                CrashReportDialog(
                    report = reportSample,
                    onReportGitHub = { reported.set(true) },
                    onCopy = { copied.set(true) },
                    onDismiss = { dismissed.set(true) },
                )
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == bodyText })
            assertTrue(scene.texts.any { it.first.contains("java.lang.IllegalStateException: test crash") })

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == copyLabel } == true
            }
            waitUntil("onCopy called") { copied.get() }
            waitUntil("button switched to copied") { scene.texts.any { it.first == copiedLabel } }

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == reportLabel } == true
            }
            waitUntil("onReportGitHub called") { reported.get() }

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == dismissLabel } == true
            }
            waitUntil("onDismiss called") { dismissed.get() }
        }
    }

    @Test
    fun dialogShowsAutoSentNoticeWhenEnabled() = runBlocking {
        val noticeText = getString(Res.string.crash_dialog_auto_sent_notice)
        val reportSample = "2026-12-22T05:10:00Z\nNoteelus 1.0.266 — macOS\njava.lang.IllegalStateException: test crash"

        TestScene {
            NoteeTheme {
                CrashReportDialog(
                    report = reportSample,
                    autoSent = true,
                    onReportGitHub = {},
                    onCopy = {},
                    onDismiss = {},
                )
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == noticeText })
        }
    }
}
