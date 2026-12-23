package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.about_crash_log_clear
import noteelus.composeapp.generated.resources.about_crash_log_copy
import noteelus.composeapp.generated.resources.about_crash_log_report
import noteelus.composeapp.generated.resources.about_licences
import noteelus.composeapp.generated.resources.about_no_crash
import noteelus.composeapp.generated.resources.about_support_kofi
import org.jetbrains.compose.resources.getString
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AboutSectionTest {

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
    fun theVersionIsShown() {
        val version = "3.14.159"
        TestScene {
            NoteeTheme {
                AboutSection(
                    version = version,
                    crashLog = null,
                    onCopy = {},
                    onClear = {}
                )
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == version || it.first.contains(version) }, "Version not found in texts")
            assertTrue(scene.texts.any { it.first == "Noteelus" || it.first.contains("Noteelus") }, "Noteelus not found in texts")
        }
    }

    @Test
    fun noCrashTheNoCrashLineAndNoCopyOrClearButtons() = runBlocking {
        val noCrashText = getString(Res.string.about_no_crash)
        val copyText = getString(Res.string.about_crash_log_copy)
        val clearText = getString(Res.string.about_crash_log_clear)

        listOf(null, "", "   \n\t  ").forEach { emptyCrashLog ->
            TestScene {
                NoteeTheme {
                    AboutSection(
                        version = "1.0.0",
                        crashLog = emptyCrashLog,
                        onCopy = {},
                        onClear = {}
                    )
                }
            }.use { scene ->
                assertTrue(scene.texts.any { it.first == noCrashText }, "Expected '$noCrashText' for log '$emptyCrashLog'")
                assertFalse(scene.texts.any { it.first == copyText }, "Copy button should not be shown")
                assertFalse(scene.texts.any { it.first == clearText }, "Clear button should not be shown")
            }
        }
    }

    @Test
    fun aCrashLogItsEndIsShownCopyGivesTheFullLogAndClearCallsOnClear() = runBlocking {
        val fullLog = "Error at line 1\nError at line 2\nError at line 3"
        val copiedLog = AtomicReference<String?>()
        val cleared = AtomicBoolean(false)
        val copyText = getString(Res.string.about_crash_log_copy)
        val clearText = getString(Res.string.about_crash_log_clear)

        TestScene {
            NoteeTheme {
                AboutSection(
                    version = "1.0.0",
                    crashLog = fullLog,
                    onCopy = { copiedLog.set(it) },
                    onClear = { cleared.set(true) }
                )
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first.contains("Error at line 3") }, "End of crash log not shown")

            // Click Copy button
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == copyText } == true
            }
            waitUntil("onCopy called") { copiedLog.get() != null }
            assertEquals(fullLog, copiedLog.get())

            // Click Clear button
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == clearText } == true
            }
            waitUntil("onClear called") { cleared.get() }
            assertTrue(cleared.get())
        }
    }

    @Test
    fun aLogLongerThan4000CharactersShowsOnlyItsEnd() = runBlocking {
        val prefix = "START_OF_VERY_LONG_CRASH_LOG_THAT_MUST_NOT_BE_SHOWN"
        val suffix = "END_OF_CRASH_LOG"
        val padding = "x".repeat(5000)
        val fullLog = "$prefix$padding$suffix"
        val expectedEnd = fullLog.takeLast(4000)
        val copiedLog = AtomicReference<String?>()
        val copyText = getString(Res.string.about_crash_log_copy)

        TestScene {
            NoteeTheme {
                AboutSection(
                    version = "1.0.0",
                    crashLog = fullLog,
                    onCopy = { copiedLog.set(it) },
                    onClear = {}
                )
            }
        }.use { scene ->
            // The displayed log must contain the suffix but NOT the prefix
            assertTrue(scene.texts.any { it.first.contains(suffix) }, "Suffix of log should be shown")
            assertFalse(scene.texts.any { it.first.contains(prefix) }, "Prefix of log longer than 4000 chars should not be shown")
            assertTrue(scene.texts.any { it.first == expectedEnd }, "Exact last 4000 chars should be in texts")

            // But Copy must still receive the fullLog
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == copyText } == true
            }
            waitUntil("onCopy called") { copiedLog.get() != null }
            assertEquals(fullLog, copiedLog.get())
        }
    }

    @Test
    fun openingLicencesShowsALibraryNameThatAppearsInTheNoticesFile() = runBlocking {
        val licencesRowText = getString(Res.string.about_licences)
        val libraryName = "FileKit"

        TestScene {
            NoteeTheme {
                AboutSection(
                    version = "1.0.0",
                    crashLog = null,
                    onCopy = {},
                    onClear = {}
                )
            }
        }.use { scene ->
            // Initially closed: libraryName should not be shown
            assertFalse(scene.texts.any { it.first.contains(libraryName) }, "Library name should not be visible before opening Licences")

            // Click the Licences row to open
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == licencesRowText } == true
            }

            // Now libraryName should appear
            waitUntil("library name is shown") {
                scene.texts.any { it.first.contains(libraryName) }
            }
            assertTrue(scene.texts.any { it.first.contains(libraryName) })

            // Click again to close
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == licencesRowText } == true
            }
            waitUntil("library name is hidden") {
                !scene.texts.any { it.first.contains(libraryName) }
            }
            assertFalse(scene.texts.any { it.first.contains(libraryName) })
        }
    }

    @Test
    fun reportOnGitHubButtonIsShownOnlyWithACrashLogAndPassesFullLog() = runBlocking {
        val reportText = getString(Res.string.about_crash_log_report)
        val fullLog = "2026-12-03T05:00:00Z\nNoteelus 1.0.94 — macOS\njava.lang.IllegalStateException: boom"
        val reported = AtomicReference<String?>()

        TestScene {
            NoteeTheme {
                AboutSection(
                    version = "1.0.94",
                    crashLog = null,
                    onCopy = {},
                    onClear = {},
                    onReportGitHub = { reported.set(it) },
                )
            }
        }.use { scene ->
            assertFalse(scene.texts.any { it.first == reportText })
        }

        TestScene {
            NoteeTheme {
                AboutSection(
                    version = "1.0.94",
                    crashLog = fullLog,
                    onCopy = {},
                    onClear = {},
                    onReportGitHub = { reported.set(it) },
                )
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == reportText })
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == reportText } == true
            }
            waitUntil("onReportGitHub called") { reported.get() != null }
            assertEquals(fullLog, reported.get())
        }
    }

    @Test
    fun crashLogActionButtonsStayOnOneRowAtPhoneWidth() = runBlocking {
        val previousLocale = Locale.getDefault()
        try {
            listOf(Locale.FRANCE, Locale.US).forEach { locale ->
                Locale.setDefault(locale)
                val copyText = getString(Res.string.about_crash_log_copy)
                val reportText = getString(Res.string.about_crash_log_report)
                val clearText = getString(Res.string.about_crash_log_clear)

                TestScene(width = 360, height = 500) {
                    NoteeTheme {
                        AboutSection(
                            version = "1.0.96",
                            crashLog = "java.lang.IllegalStateException: boom",
                            onCopy = {},
                            onClear = {},
                            onReportGitHub = {},
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                }.use { scene ->
                    scene.renderFrame()
                    scene.renderFrame()
                    val copyBounds = assertNotNull(
                        scene.boundsOf { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == copyText } == true
                        },
                        "Copy button not found for $locale",
                    )
                    val reportBounds = assertNotNull(
                        scene.boundsOf { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == reportText } == true
                        },
                        "Report button not found for $locale",
                    )
                    val clearBounds = assertNotNull(
                        scene.boundsOf { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == clearText } == true
                        },
                        "Clear button not found for $locale",
                    )

                    assertTrue(
                        abs(copyBounds.center.y - reportBounds.center.y) < 1f,
                        "Expected Copy and Report on the same row for $locale: $copyBounds vs $reportBounds",
                    )
                    assertTrue(
                        abs(reportBounds.center.y - clearBounds.center.y) < 1f,
                        "Expected Report and Clear on the same row for $locale: $reportBounds vs $clearBounds",
                    )
                    assertTrue(
                        copyBounds.right <= reportBounds.left && reportBounds.right <= clearBounds.left,
                        "Expected Copy, Report, Clear left-to-right for $locale",
                    )
                    assertTrue(
                        clearBounds.right <= 360f,
                        "Expected Clear button within 360dp phone width for $locale: $clearBounds",
                    )
                }
            }
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    @Test
    fun crashLogActionButtonsStayOnOneRowInDesktopSidePanel() = runBlocking {
        val previousLocale = Locale.getDefault()
        try {
            listOf(Locale.FRANCE, Locale.US).forEach { locale ->
                Locale.setDefault(locale)
                val copyText = getString(Res.string.about_crash_log_copy)
                val reportText = getString(Res.string.about_crash_log_report)
                val clearText = getString(Res.string.about_crash_log_clear)

                // Desktop Settings side panel is 300.dp wide minus 8.dp*2 (group) minus 12.dp*2 (card) = 260.dp inner width
                TestScene(width = 300, height = 500) {
                    NoteeTheme {
                        AboutSection(
                            version = "1.0.197",
                            crashLog = "java.lang.IllegalStateException: boom",
                            onCopy = {},
                            onClear = {},
                            onReportGitHub = {},
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }.use { scene ->
                    scene.renderFrame()
                    scene.renderFrame()
                    val copyBounds = assertNotNull(
                        scene.boundsOf { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == copyText } == true
                        },
                        "Copy button not found for $locale",
                    )
                    val reportBounds = assertNotNull(
                        scene.boundsOf { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == reportText } == true
                        },
                        "Report button not found for $locale",
                    )
                    val clearBounds = assertNotNull(
                        scene.boundsOf { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == clearText } == true
                        },
                        "Clear button not found for $locale",
                    )

                    assertTrue(
                        abs(copyBounds.center.y - reportBounds.center.y) < 1f,
                        "Expected Copy and Report on the same row for $locale: $copyBounds vs $reportBounds",
                    )
                    assertTrue(
                        abs(reportBounds.center.y - clearBounds.center.y) < 1f,
                        "Expected Report and Clear on the same row for $locale: $reportBounds vs $clearBounds",
                    )
                    assertTrue(
                        copyBounds.right <= reportBounds.left && reportBounds.right <= clearBounds.left,
                        "Expected Copy, Report, Clear left-to-right for $locale",
                    )
                    assertTrue(
                        clearBounds.right <= 280f,
                        "Expected Clear button within 260dp side-panel content width for $locale: $clearBounds",
                    )
                }
            }
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    @Test
    fun supportKofiIconButtonIsShownOnlyWhenCallbackProvidedAndInvokesIt() = runBlocking {
        val label = getString(Res.string.about_support_kofi)
        val clicked = AtomicBoolean(false)

        TestScene {
            NoteeTheme {
                AboutSection(
                    version = "1.0.0",
                    crashLog = null,
                    onCopy = {},
                    onClear = {},
                    onOpenSupport = null,
                )
            }
        }.use { scene ->
            assertTrue(
                scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.contains(label) } == true
                } == null,
                "Ko-fi button should be hidden when onOpenSupport is null",
            )
        }

        TestScene {
            NoteeTheme {
                AboutSection(
                    version = "1.0.0",
                    crashLog = null,
                    onCopy = {},
                    onClear = {},
                    onOpenSupport = { clicked.set(true) },
                )
            }
        }.use { scene ->
            val matcher: (androidx.compose.ui.semantics.SemanticsNode) -> Boolean = { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.contains(label) } == true
            }
            assertNotNull(scene.boundsOf(matcher), "Expected Ko-fi support icon button")
            scene.clickOn(matcher)
            waitUntil("onOpenSupport called") { clicked.get() }
            assertTrue(clicked.get())
        }
    }
}
