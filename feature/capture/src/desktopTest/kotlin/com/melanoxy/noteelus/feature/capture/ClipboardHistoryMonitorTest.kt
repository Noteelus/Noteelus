package com.melanoxy.noteelus.feature.capture

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.feature.capture.data.ActiveBrowserTab
import com.melanoxy.noteelus.feature.capture.data.BgraFrame
import com.melanoxy.noteelus.feature.capture.data.CaptureNoteWriter
import com.melanoxy.noteelus.feature.capture.data.CaptureWindowInfo
import com.melanoxy.noteelus.feature.capture.data.DesktopCapturePlatform
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureSettings
import com.melanoxy.noteelus.feature.capture.data.FrontmostAppInfo
import com.melanoxy.noteelus.feature.capture.data.TrayEventAction
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.feature.capture.data.clipboard.ClipboardHistoryMonitor
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.feature.capture.data.clipboard.ClipboardPasteResult
import com.melanoxy.noteelus.data.keychain.AutoTypePasteResult
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.feature.capture.ui.ClipboardHistoryListContent
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlin.test.assertNotNull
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

    @Test
    fun restoreAndPasteAtCursorMapsAutoTypeOutcomeCleanly() {
        val platform = StubCapturePlatform(sequenceProvider = { 0L })
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = ClipboardHistoryStore(tempDir.resolve("store")),
            settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = true),
            noteWriter = noteWriter,
            scope = scope,
        )
        val entry = ClipboardEntry(
            id = "e-1",
            kind = ClipboardItemKind.TEXT,
            createdAtMs = 1_000L,
            contentHash = "h1",
            text = "Bonjour curseur",
        )
        val missingImage = ClipboardEntry(
            id = "e-img",
            kind = ClipboardItemKind.IMAGE,
            createdAtMs = 1_000L,
            contentHash = "h2",
            imageFileName = "does-not-exist.png",
        )

        assertEquals(
            ClipboardPasteResult.Failed,
            monitor.restoreAndPasteAtCursor(missingImage) { AutoTypePasteResult.Pasted },
        )
        // On non-headless dev machines, restoreToClipboard succeeds and maps each paste outcome
        if (monitor.restoreToClipboard(entry, plainTextOnly = false, pasteImmediately = false)) {
            assertEquals(
                ClipboardPasteResult.Pasted,
                monitor.restoreAndPasteAtCursor(entry) { AutoTypePasteResult.Pasted },
            )
            assertEquals(
                ClipboardPasteResult.CopiedNeedsAccessibility,
                monitor.restoreAndPasteAtCursor(entry) { AutoTypePasteResult.NeedsMacAccessibility },
            )
            assertEquals(
                ClipboardPasteResult.CopiedOnly,
                monitor.restoreAndPasteAtCursor(entry) { AutoTypePasteResult.Failed },
            )
        }
    }

    @Test
    fun rowClickCopiesOnlyAndOrangePlusInsertsAtCursor() = runTest {
        val entry = ClipboardEntry(
            id = "clip-42",
            kind = ClipboardItemKind.TEXT,
            createdAtMs = 1_000L,
            contentHash = "h42",
            text = "Texte à insérer",
        )
        val copied = mutableListOf<String>()
        val inserted = mutableListOf<String>()

        TestScene(width = 320, height = 280) {
            NoteeTheme {
                Box(Modifier.fillMaxSize()) {
                    ClipboardHistoryListContent(
                        entries = listOf(entry),
                        query = "",
                        onQueryChange = {},
                        selectedIndex = 0,
                        onSelectIndex = {},
                        isPaused = false,
                        linkedNoteTitle = null,
                        imageFileOf = { null },
                        onCopyEntry = { e, _ -> copied += e.id },
                        onInsertAtCursor = { e, _ -> inserted += e.id },
                        onTogglePin = {},
                        onDeleteEntry = {},
                        onTogglePaused = {},
                        onClearUnpinned = {},
                        autoFocusSearch = false,
                        compact = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()

            // Clicking the row copies only
            val textBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Texte à insérer" } == true }
            )
            scene.clickAt(textBounds.center.x, textBounds.center.y)
            scene.renderFrame()
            assertEquals(listOf("clip-42"), copied)
            assertEquals(emptyList(), inserted)

            // Clicking the orange '+' button writes at cursor
            val insertBtn = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "clipboard_row_insert_clip-42" }
            )
            scene.clickAt(insertBtn.center.x, insertBtn.center.y)
            scene.renderFrame()
            assertEquals(listOf("clip-42"), copied)
            assertEquals(listOf("clip-42"), inserted)
        }
    }

    @Test
    fun failedRestoreAndBackToBackInternalWritesDoNotSwallowNextRealCopy() = runTest {
        var seq = 10L
        val platform = StubCapturePlatform(sequenceProvider = { seq })
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = ClipboardHistoryStore(tempDir.resolve("store-leak")),
            settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = true),
            noteWriter = noteWriter,
            scope = scope,
        )
        // Baseline poll at seq 10
        monitor.pollOnce()
        assertEquals(1, platform.concealedChecks)

        // 1. Failed restore (missing image file) must NOT leak a skip into the next real user copy
        val missingImage = ClipboardEntry(
            id = "e-missing",
            kind = ClipboardItemKind.IMAGE,
            createdAtMs = 1_000L,
            contentHash = "h-missing",
            imageFileName = "does-not-exist.png",
        )
        assertEquals(false, monitor.restoreToClipboard(missingImage))
        seq = 11L
        monitor.pollOnce()
        assertEquals(2, platform.concealedChecks, "Failed restore must not swallow the next real copy")

        // 2. Two back-to-back internal writes inside one poll window advance lastSeq synchronously
        //    so neither leaves a stale skip flag for the user's next real copy.
        assertEquals(true, monitor.runInternalClipboardWrite(expectedHash = "txt:1:1") { seq = 12L; true })
        assertEquals(true, monitor.runInternalClipboardWrite(expectedHash = "txt:2:1") { seq = 13L; true })
        monitor.pollOnce() // seq == 13 == lastSeq -> no-op
        assertEquals(2, platform.concealedChecks)

        seq = 14L // User's real copy!
        monitor.pollOnce()
        assertEquals(3, platform.concealedChecks, "User copy immediately after back-to-back restores must be processed")

        // 3. Repeated direct ignoreNextChange() calls collapse to a single boolean skip (never > 1)
        monitor.ignoreNextChange()
        monitor.ignoreNextChange()
        seq = 15L
        monitor.pollOnce() // skipped once
        assertEquals(3, platform.concealedChecks)
        seq = 16L
        monitor.pollOnce() // next real copy MUST NOT be swallowed!
        assertEquals(4, platform.concealedChecks)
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
