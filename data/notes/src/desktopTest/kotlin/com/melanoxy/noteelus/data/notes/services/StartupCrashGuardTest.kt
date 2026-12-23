package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.core.platform.CRASH_LOG_FILE_NAME
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.platform.PENDING_CRASH_FILE_NAME
import java.awt.AWTError
import java.io.File
import java.util.Locale
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StartupCrashGuardTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()

    @BeforeTest
    fun setUp() {
        StartupCrashGuard.resetForTests()
        System.setProperty("user.home", home.path)
    }

    @AfterTest
    fun tearDown() {
        StartupCrashGuard.resetForTests()
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    @Test
    fun summarizeThrowableIncludesMessagesWhenNotRedactedAndStripsWhenRedacted() {
        val root = ClassNotFoundException("secret-note-content")
        val top = AWTError("Assistive Technology not found: secret-provider").apply { initCause(root) }

        val full = StartupCrashGuard.summarizeThrowable(top, redactMessages = false)
        assertContains(full, "java.awt.AWTError: Assistive Technology not found: secret-provider")
        assertContains(full, "Caused by: java.lang.ClassNotFoundException: secret-note-content")

        val redacted = StartupCrashGuard.summarizeThrowable(top, redactMessages = true)
        assertEquals(
            "java.awt.AWTError\nCaused by: java.lang.ClassNotFoundException",
            redacted,
        )
        assertFalse("secret-note-content" in redacted)
        assertFalse("secret-provider" in redacted)
    }

    @Test
    fun formatStartupErrorDialogLocalizesFrenchAndEnglishWithPlatformHint() {
        val error = IllegalStateException("boom")
        val logPath = "/tmp/Noteelus/crash.log"

        val (frTitle, frWinBody) = StartupCrashGuard.formatStartupErrorDialog(
            throwable = error,
            crashLogPath = logPath,
            redactMessages = false,
            locale = Locale.FRENCH,
            isWindows = true,
        )
        assertEquals("Noteelus — Erreur au démarrage", frTitle)
        assertContains(frWinBody, "Journal de plantage :\n$logPath")
        assertContains(frWinBody, "Ctrl+C")

        val (_, frMacBody) = StartupCrashGuard.formatStartupErrorDialog(
            throwable = error,
            crashLogPath = logPath,
            redactMessages = false,
            locale = Locale.FRENCH,
            isWindows = false,
        )
        assertFalse("Ctrl+C" in frMacBody)

        val (enTitle, enWinBody) = StartupCrashGuard.formatStartupErrorDialog(
            throwable = error,
            crashLogPath = logPath,
            redactMessages = false,
            locale = Locale.ENGLISH,
            isWindows = true,
        )
        assertEquals("Noteelus — Startup error", enTitle)
        assertContains(enWinBody, "Crash log:\n$logPath")
        assertContains(enWinBody, "Ctrl+C")
    }

    @Test
    fun isDialogAllowedRespectsSuppressionAndSystemProperties() {
        assertTrue(StartupCrashGuard.isDialogAllowed { null })
        assertFalse(StartupCrashGuard.isDialogAllowed { if (it == KEY_STORE_SWITCH) "memory" else null })
        assertFalse(StartupCrashGuard.isDialogAllowed { if (it == "java.awt.headless") "true" else null })
        assertFalse(StartupCrashGuard.isDialogAllowed { if (it == STARTUP_DIALOG_SWITCH) "off" else null })

        StartupCrashGuard.suppressDialog()
        assertFalse(StartupCrashGuard.isDialogAllowed { null })
    }

    @Test
    fun recordWithoutKoinWritesCrashLogAndPendingCrashReport() {
        val storage = FileStorageManagerImpl()
        assertTrue(storage.getStoragePath().startsWith(home.path))

        StartupCrashGuard.recordWithoutKoin(
            throwable = IllegalStateException("startup exploded"),
            fileStorageManager = storage,
            appVersion = { "1.0.136" },
            systemSummary = { "Windows 10 10.0 (amd64), Java 21.0.6" },
        )

        val crashLog = File(storage.getStoragePath(), CRASH_LOG_FILE_NAME)
        val pending = File(storage.getStoragePath(), PENDING_CRASH_FILE_NAME)
        assertTrue(crashLog.isFile)
        assertTrue(pending.isFile)
        assertContains(crashLog.readText(), "Noteelus 1.0.136 — Windows 10 10.0 (amd64), Java 21.0.6")
        assertContains(crashLog.readText(), "java.lang.IllegalStateException: startup exploded")
        assertContains(pending.readText(), "java.lang.IllegalStateException: startup exploded")
    }

    @Test
    fun dialogShowsAtMostOnceBeforeWindowOpensAndNeverAfterWindowOpens() {
        val shown = mutableListOf<Pair<String, String>>()
        val crash = IllegalStateException("fatal")

        assertTrue(
            StartupCrashGuard.maybeShowDialog(
                throwable = crash,
                redactMessages = false,
                getProperty = { null },
                crashLogPathProvider = { "/tmp/crash.log" },
                showDialog = { title, body -> shown += title to body },
            ),
        )
        assertFalse(
            StartupCrashGuard.maybeShowDialog(
                throwable = crash,
                redactMessages = false,
                getProperty = { null },
                crashLogPathProvider = { "/tmp/crash.log" },
                showDialog = { title, body -> shown += title to body },
            ),
        )
        assertEquals(1, shown.size)

        StartupCrashGuard.resetForTests()
        StartupCrashGuard.markWindowOpened()
        assertFalse(
            StartupCrashGuard.maybeShowDialog(
                throwable = crash,
                redactMessages = false,
                getProperty = { null },
                crashLogPathProvider = { "/tmp/crash.log" },
                showDialog = { title, body -> shown += title to body },
            ),
        )
        assertEquals(1, shown.size)
    }
}
