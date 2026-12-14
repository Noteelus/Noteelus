package com.melanoxy.noteelus.capture

import com.melanoxy.noteelus.data.capture.ActiveBrowserTab
import com.melanoxy.noteelus.data.capture.BgraFrame
import com.melanoxy.noteelus.data.capture.CaptureNoteWriter
import com.melanoxy.noteelus.data.capture.CaptureWindowInfo
import com.melanoxy.noteelus.data.capture.DesktopCapturePlatform
import com.melanoxy.noteelus.data.capture.DesktopCaptureSettings
import com.melanoxy.noteelus.data.capture.FrontmostAppInfo
import com.melanoxy.noteelus.data.capture.TrayEventAction
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardHistoryMonitor
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.NoteFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ClipboardHistoryMonitorTest {

    private val database = inMemoryNoteeDatabase()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tempDir = Files.createTempDirectory("noteelus-clipmon-").toFile()
    private val storage = object : FileStorageManager {
        override fun getStoragePath(): String = tempDir.absolutePath
        override suspend fun saveFile(fileName: String, data: ByteArray): String = tempDir.resolve(fileName).absolutePath
        override suspend fun saveFileNamed(fileName: String, data: ByteArray): String = tempDir.resolve(fileName).absolutePath
        override suspend fun readFile(filePath: String): ByteArray? = null
        override suspend fun deleteFile(filePath: String): Boolean = false
        override suspend fun fileExists(filePath: String): Boolean = false
        override fun appendToCrashLog(entry: String) = Unit
    }
    private val repository = NoteRepositoryImp(
        database.folderDao(),
        database.noteDao(),
        database.explorerOrderDao(),
        database.trashDao(),
        database.containerDao(),
        scope,
        fileStorageManager = storage,
    )
    private val noteWriter = CaptureNoteWriter(repository, NoteFiles(storage, database), vault = null, appLock = null)

    @AfterTest
    fun tearDown() {
        scope.cancel()
        database.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun repeatedZeroSequenceNumberShortCircuitsWithoutReadingClipboardOrProcess() = runTest {
        val platform = StubCapturePlatform(sequenceProvider = { 0L })
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = ClipboardHistoryStore(tempDir.resolve("store")),
            settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false),
            noteWriter = noteWriter,
            scope = scope,
        )

        monitor.pollOnce()
        monitor.pollOnce()
        monitor.pollOnce()

        assertEquals(1, platform.concealedChecks)
        assertEquals(0, platform.frontmostChecks)
    }

    @Test
    fun incrementingSequenceNumberAdvancesThroughPollingChecks() = runTest {
        var seq = 0L
        val platform = StubCapturePlatform(sequenceProvider = { ++seq })
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = ClipboardHistoryStore(tempDir.resolve("store")),
            settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false),
            noteWriter = noteWriter,
            scope = scope,
        )

        monitor.pollOnce()
        monitor.pollOnce()
        monitor.pollOnce()

        assertEquals(3, platform.concealedChecks)
        assertEquals(0, platform.frontmostChecks)
    }

    private class StubCapturePlatform(
        private val sequenceProvider: () -> Long,
    ) : DesktopCapturePlatform {
        var concealedChecks = 0
        var frontmostChecks = 0

        override val isSupported: Boolean = true
        override fun createTray(
            normalIconPath: String,
            recordingIconPath: String,
            openLabel: String,
            settingsLabel: String,
            quitLabel: String,
            onAction: (TrayEventAction) -> Unit,
        ): Boolean = false
        override fun setTrayRecording(recording: Boolean) = Unit
        override fun getTrayAnchorRect() = null
        override fun destroyTray() = Unit
        override fun getClipboardSequenceNumber(): Long = sequenceProvider()
        override fun isClipboardConcealed(): Boolean {
            concealedChecks += 1
            return true
        }
        override fun getFrontmostAppInfo(): FrontmostAppInfo? {
            frontmostChecks += 1
            return null
        }
        override fun listWindows(): List<CaptureWindowInfo> = emptyList()
        override fun captureRectToPng(x: Double, y: Double, w: Double, h: Double, windowId: Long, outPngPath: String): Result<Unit> =
            Result.failure(UnsupportedOperationException())
        override fun captureRectBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = null
        override fun ocrPng(pngPath: String): Result<String> = Result.failure(UnsupportedOperationException())
        override fun startVideoRecording(
            outputMp4Path: String,
            x: Double,
            y: Double,
            w: Double,
            h: Double,
            windowId: Long,
            fps: Int,
            captureMic: Boolean,
            captureSystemAudio: Boolean,
        ): Result<Long> = Result.failure(UnsupportedOperationException())
        override fun pauseVideoRecording(handle: Long) = Unit
        override fun resumeVideoRecording(handle: Long) = Unit
        override fun setVideoMicMuted(handle: Long, muted: Boolean) = Unit
        override fun stopVideoRecording(handle: Long): Result<Unit> = Result.failure(UnsupportedOperationException())
        override fun getActiveBrowserTab(): ActiveBrowserTab? = null
        override fun captureWebclipSnapshot(
            url: String,
            viewportW: Int,
            viewportH: Int,
            scrollY: Int,
            cropL: Double,
            cropT: Double,
            cropW: Double,
            cropH: Double,
            outPngPath: String,
        ): Result<String?> = Result.failure(UnsupportedOperationException())
    }
}
