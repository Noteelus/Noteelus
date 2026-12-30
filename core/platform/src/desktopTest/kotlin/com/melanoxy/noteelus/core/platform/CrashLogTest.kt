package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class CrashLogTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()

    @BeforeTest
    fun redirectHome() {
        System.setProperty("user.home", home.path)
    }

    @AfterTest
    fun restoreHome() {
        AppDiagnostics.reset()
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    @Test
    fun readCrashLogAndClearCrashLogWorkWithInMemoryFileStorageManagerAfterAppendToCrashLog() = runTest {
        val manager = InMemoryFileStorageManager()
        assertNull(manager.readCrashLog())

        manager.appendToCrashLog("crash entry 1\n")
        manager.appendToCrashLog("crash entry 2\n")

        val log = manager.readCrashLog()
        assertEquals("crash entry 1\ncrash entry 2\n", log)

        manager.clearCrashLog()
        assertNull(manager.readCrashLog())
    }

    @Test
    fun readCrashLogAndClearCrashLogWorkWithFileStorageManagerImplAfterAppendToCrashLog() = runTest {
        val manager = FileStorageManagerImpl()
        assertNull(manager.readCrashLog())

        manager.appendToCrashLog("real crash 1\n")
        manager.appendToCrashLog("real crash 2\n")

        val log = manager.readCrashLog()
        assertEquals("real crash 1\nreal crash 2\n", log)

        manager.clearCrashLog()
        assertNull(manager.readCrashLog())
    }

    @Test
    fun appDiagnosticsRecordsTimestampedErrorWithSanitizedExtension() = runTest {
        val manager = InMemoryFileStorageManager()
        AppDiagnostics.install(manager) { false }

        AppDiagnostics.recordError(
            tag = "video",
            event = "stream_open_failed",
            details = "ext=${AppDiagnostics.safeExtensionOf("/tmp/secret-folder/MyMovie.MP4")} size=977",
            throwable = IllegalStateException("The streaming video did not open"),
        )

        val log = manager.readCrashLog()!!
        assertContains(log, "[video] stream_open_failed (ext=mp4 size=977)")
        assertContains(log, "IllegalStateException: The streaming video did not open")
        assertFalse(log.contains("secret-folder"))
        assertFalse(log.contains("MyMovie"))
    }

    @Test
    fun appDiagnosticsStripsExceptionMessagesWhenEncryptedContainerIsOpen() = runTest {
        val manager = InMemoryFileStorageManager()
        AppDiagnostics.install(manager) { true }

        AppDiagnostics.recordError(
            tag = "vault",
            event = "opened_copy_exception",
            details = "ext=${AppDiagnostics.safeExtensionOf("noext")}",
            throwable = IllegalStateException("TopSecretNoteTitle"),
        )

        val log = manager.readCrashLog()!!
        assertContains(log, "[vault] opened_copy_exception")
        assertFalse(log.contains("ext="), "the details are kept out while a container is open")
        assertContains(log, "java.lang.IllegalStateException")
        assertFalse(log.contains("TopSecretNoteTitle"))
    }

    @Test
    fun pendingCrashReportIsReadAndClearedIndependentlyAndByClearCrashLog() = runTest {
        listOf(InMemoryFileStorageManager(), FileStorageManagerImpl()).forEach { manager ->
            assertNull(manager.readPendingCrashReport())

            manager.writePendingCrashReport("pending 1\n")
            assertEquals("pending 1\n", manager.readPendingCrashReport())

            manager.clearPendingCrashReport()
            assertNull(manager.readPendingCrashReport())

            manager.appendToCrashLog("full log entry\n")
            manager.writePendingCrashReport("pending 2\n")
            manager.clearCrashLog()
            assertNull(manager.readCrashLog())
            assertNull(manager.readPendingCrashReport())
        }
    }

    @Test
    fun appDiagnosticsWritesToCrashLogWithoutCreatingAPendingCrashReport() = runTest {
        val manager = InMemoryFileStorageManager()
        AppDiagnostics.install(manager) { false }

        AppDiagnostics.recordError(
            tag = "drive",
            event = "sync_failed",
            throwable = IllegalStateException("offline"),
        )

        assertContains(manager.readCrashLog()!!, "[drive] sync_failed")
        assertNull(manager.readPendingCrashReport())
    }

    @Test
    fun appDiagnosticsForwardsToTelemetrySinkOnlyWhenOptedInAndWithoutDetails() = runTest {
        val manager = InMemoryFileStorageManager()
        val forwarded = mutableListOf<DiagnosticEvent>()
        AppDiagnostics.install(manager) { false }
        AppDiagnostics.setTelemetrySink { forwarded += it }

        AppDiagnostics.recordError(
            tag = "video",
            event = "poster_failed",
            details = "secret.mp4",
            throwable = IllegalStateException("local only"),
        )
        assertEquals(0, forwarded.size)

        AppDiagnostics.recordError(
            tag = "vault",
            event = "seal_stream_failed",
            details = "ext=pdf secret_name",
            safeTrace = "NonFatal.vault.seal_stream_failed",
            reportToTelemetry = true,
        )
        assertEquals(1, forwarded.size)
        assertEquals("vault", forwarded[0].tag)
        assertEquals("seal_stream_failed", forwarded[0].event)
        assertEquals("NonFatal.vault.seal_stream_failed", forwarded[0].safeTrace)
        assertNull(forwarded[0].throwable)
        assertContains(manager.readCrashLog()!!, "NonFatal.vault.seal_stream_failed")

        AppDiagnostics.reset()
        AppDiagnostics.recordError(
            tag = "drive",
            event = "notes_sync_unexpected",
            reportToTelemetry = true,
        )
        assertEquals(1, forwarded.size)
    }
}
