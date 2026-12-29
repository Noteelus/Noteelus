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
import com.melanoxy.noteelus.feature.capture.data.LinuxCapturePlatform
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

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

    @Test
    fun linuxPlatformDisablesSequenceNumbersAndReturnsConstantZero() {
        val linux = LinuxCapturePlatform()
        assertFalse(linux.hasClipboardSequenceNumber)
        assertEquals(0L, linux.getClipboardSequenceNumber())
        assertEquals(0L, linux.getClipboardSequenceNumber())
        assertEquals(0L, linux.getClipboardSequenceNumber())
    }

    @Test
    fun linuxPollingSkipsFrontmostAndPngReencodingWhileIdleAndHidesExcludedAppOnSwitch() = runTest {
        var frontmost = FrontmostAppInfo("Firefox", "firefox")
        var clipboard: Transferable? = StringSelection("unchanged-text")
        val platform = StubCapturePlatform(
            sequenceProvider = { 0L },
            hasClipboardSequenceNumber = false,
            concealedProvider = { false },
            frontmostProvider = { frontmost },
        )
        val settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false).apply {
            clipboardExcludedApps = "1password"
        }
        val storeDir = tempDir.resolve("store-linux-idle")
        val store = ClipboardHistoryStore(storeDir)
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = store,
            settings = settings,
            noteWriter = noteWriter,
            scope = scope,
            readClipboardContents = { clipboard },
        )

        // 1. Unchanged text across repeated pollOnce() calls checks frontmost app at most once
        repeat(5) { monitor.pollOnce() }
        assertEquals(1, platform.frontmostChecks)
        assertEquals(listOf("unchanged-text"), store.entriesFlow.value.map { it.text })

        // 2. Unchanged BufferedImage across repeated pollOnce() calls checks frontmost & writes PNG only once
        val img = solidImage(6, 6, BufferedImage.TYPE_INT_ARGB, 0xFF112233.toInt())
        clipboard = imageTransferable(img)
        repeat(5) { monitor.pollOnce() }
        assertEquals(2, platform.frontmostChecks)
        assertEquals(2, store.entriesFlow.value.size)
        val mediaFiles = storeDir.resolve("media").listFiles()?.toList().orEmpty()
        assertEquals(1, mediaFiles.size)

        // 3. Excluded app text/image is never leaked when switching to an allowed app
        frontmost = FrontmostAppInfo("1Password", "com.1password.app")
        clipboard = StringSelection("top-secret-password")
        repeat(3) { monitor.pollOnce() }
        assertEquals(3, platform.frontmostChecks)
        assertEquals(2, store.entriesFlow.value.size)

        frontmost = FrontmostAppInfo("Notes", "com.notes.app")
        repeat(3) { monitor.pollOnce() }
        assertEquals(3, platform.frontmostChecks, "excluded text must stay suppressed after app switch without re-checking frontmost")
        assertEquals(2, store.entriesFlow.value.size)

        frontmost = FrontmostAppInfo("1Password", "com.1password.app")
        clipboard = imageTransferable(solidImage(4, 4, BufferedImage.TYPE_INT_ARGB, 0xFF445566.toInt()))
        repeat(2) { monitor.pollOnce() }
        assertEquals(4, platform.frontmostChecks)
        assertEquals(2, store.entriesFlow.value.size)

        frontmost = FrontmostAppInfo("Notes", "com.notes.app")
        repeat(2) { monitor.pollOnce() }
        assertEquals(4, platform.frontmostChecks, "excluded image must stay suppressed after app switch")
        assertEquals(2, store.entriesFlow.value.size)

        // 4. Subsequent non-excluded copy records normally
        clipboard = StringSelection("public-note")
        monitor.pollOnce()
        assertEquals(5, platform.frontmostChecks)
        assertEquals("public-note", store.entriesFlow.value.first().text)
    }

    @Test
    fun crossKindClearingAllowsRecopyingSameTextAfterRestoredOrSkippedImage() = runTest {
        var frontmost = FrontmostAppInfo("App1", "app1")
        var clipboard: Transferable? = StringSelection("foo")
        val platform = StubCapturePlatform(
            sequenceProvider = { 0L },
            hasClipboardSequenceNumber = false,
            concealedProvider = { false },
            frontmostProvider = { frontmost },
        )
        val settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false).apply {
            clipboardExcludedApps = "1password"
        }
        val store = ClipboardHistoryStore(tempDir.resolve("store-crosskind"))
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = store,
            settings = settings,
            noteWriter = noteWriter,
            scope = scope,
            readClipboardContents = { clipboard },
        )

        // 1. Copy text "foo"
        monitor.pollOnce()
        assertEquals("foo", store.entriesFlow.value.first().text)
        assertEquals("App1", store.entriesFlow.value.first().sourceApp)

        // 2. Restore an image (runInternalClipboardWrite(expectedHash = null)), consumed on next pollOnce()
        val restoredImg = solidImage(5, 5, BufferedImage.TYPE_INT_ARGB, 0xFF00AA00.toInt())
        assertEquals(true, monitor.runInternalClipboardWrite(expectedHash = null) {
            clipboard = imageTransferable(restoredImg)
            true
        })
        monitor.pollOnce() // syncSeenClipboardBaseline() sets lastRawImageKey and clears lastHashSeen

        // 3. Copy "foo" again -> must be recorded!
        frontmost = FrontmostAppInfo("App2", "app2")
        clipboard = StringSelection("foo")
        monitor.pollOnce()
        assertEquals("foo", store.entriesFlow.value.first().text)
        assertEquals("App2", store.entriesFlow.value.first().sourceApp)

        // 4. Skip an image from an excluded app -> must also clear lastHashSeen
        frontmost = FrontmostAppInfo("1Password", "com.1password.app")
        clipboard = imageTransferable(solidImage(5, 5, BufferedImage.TYPE_INT_ARGB, 0xFFAA0000.toInt()))
        monitor.pollOnce()

        // 5. Copy "foo" again in an allowed app -> must be recorded!
        frontmost = FrontmostAppInfo("App3", "app3")
        clipboard = StringSelection("foo")
        monitor.pollOnce()
        assertEquals("foo", store.entriesFlow.value.first().text)
        assertEquals("App3", store.entriesFlow.value.first().sourceApp)
    }

    @Test
    fun internalWriteOnLinuxClearsFlagOnFailureOrHashedSuccessAndPrimesImageBaseline() = runTest {
        val frontmost = FrontmostAppInfo("Editor", "editor")
        var clipboard: Transferable? = null
        val platform = StubCapturePlatform(
            sequenceProvider = { 0L },
            hasClipboardSequenceNumber = false,
            concealedProvider = { false },
            frontmostProvider = { frontmost },
        )
        val store = ClipboardHistoryStore(tempDir.resolve("store-internal-linux"))
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = store,
            settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false),
            noteWriter = noteWriter,
            scope = scope,
            readClipboardContents = { clipboard },
        )

        // 1. Failure clears ignoreNextChangeFlag so next real copy is not swallowed
        assertEquals(false, monitor.runInternalClipboardWrite(expectedHash = "txt:1:1") { false })
        clipboard = StringSelection("after-fail")
        monitor.pollOnce()
        assertEquals("after-fail", store.entriesFlow.value.first().text)
        assertEquals(1, platform.frontmostChecks)

        // 2. expectedHash != null success primes lastHashSeen and clears ignoreNextChangeFlag
        val restoredText = "restored-snippet"
        val expectedHash = "txt:${restoredText.hashCode()}:${restoredText.length}"
        assertEquals(true, monitor.runInternalClipboardWrite(expectedHash = expectedHash) {
            clipboard = StringSelection(restoredText)
            true
        })
        monitor.pollOnce() // deduplicated by lastHashSeen without calling getFrontmostAppInfo()
        assertEquals(1, platform.frontmostChecks)
        assertEquals(1, store.entriesFlow.value.size)

        clipboard = StringSelection("user-copy-after-text-restore")
        monitor.pollOnce() // NOT swallowed!
        assertEquals(2, platform.frontmostChecks)
        assertEquals("user-copy-after-text-restore", store.entriesFlow.value.first().text)

        // 3. expectedHash == null image write leaves flag armed, primes lastRawImageKey on first poll,
        //    and avoids re-recording the restored image on subsequent polls
        val restoredImg = solidImage(7, 7, BufferedImage.TYPE_INT_ARGB, 0xFF224466.toInt())
        assertEquals(true, monitor.runInternalClipboardWrite(expectedHash = null) {
            clipboard = imageTransferable(restoredImg)
            true
        })
        repeat(4) { monitor.pollOnce() }
        assertEquals(2, platform.frontmostChecks, "restored image must be primed without checking frontmost or recording")
        assertEquals(2, store.entriesFlow.value.size)

        // 4. Next distinct image copy records normally
        clipboard = imageTransferable(solidImage(7, 7, BufferedImage.TYPE_INT_ARGB, 0xFF664422.toInt()))
        monitor.pollOnce()
        assertEquals(3, platform.frontmostChecks)
        assertEquals(3, store.entriesFlow.value.size)
        assertEquals(ClipboardItemKind.IMAGE, store.entriesFlow.value.first().kind)
    }

    @Test
    fun concurrentInternalImageWriteAndPollOnceDoNotDuplicateOrLoseBaseline() = runBlocking {
        val clipboard = AtomicReference<Transferable?>(null)
        val platform = StubCapturePlatform(
            sequenceProvider = { 0L },
            hasClipboardSequenceNumber = false,
            concealedProvider = { false },
            frontmostProvider = { FrontmostAppInfo("Editor", "editor") },
        )
        val store = ClipboardHistoryStore(tempDir.resolve("store-concurrent-linux"))
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = store,
            settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false),
            noteWriter = noteWriter,
            scope = scope,
            readClipboardContents = { clipboard.get() },
        )

        val img = solidImage(6, 6, BufferedImage.TYPE_INT_ARGB, 0xFF335577.toInt())
        val writeEntered = CountDownLatch(1)
        val writeJob = launch(Dispatchers.IO) {
            val ok = monitor.runInternalClipboardWrite(expectedHash = null) {
                writeEntered.countDown()
                Thread.sleep(60)
                clipboard.set(imageTransferable(img))
                true
            }
            assertEquals(true, ok)
        }
        assertEquals(true, writeEntered.await(2, TimeUnit.SECONDS))
        val pollJob = launch(Dispatchers.Default) { monitor.pollOnce() }
        writeJob.join()
        pollJob.join()

        repeat(3) { monitor.pollOnce() }
        assertEquals(emptyList(), store.entriesFlow.value, "internal image write must never be duplicated by concurrent pollOnce()")
        assertEquals(0, platform.frontmostChecks)
    }

    @Test
    fun immediateUserTextCopyAfterInternalImageWriteIsNotSwallowedOnLinux() = runTest {
        var clipboard: Transferable? = null
        val platform = StubCapturePlatform(
            sequenceProvider = { 0L },
            hasClipboardSequenceNumber = false,
            concealedProvider = { false },
            frontmostProvider = { FrontmostAppInfo("Terminal", "terminal") },
        )
        val store = ClipboardHistoryStore(tempDir.resolve("store-immediate-user-copy"))
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = store,
            settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false),
            noteWriter = noteWriter,
            scope = scope,
            readClipboardContents = { clipboard },
        )

        val restoredImg = solidImage(6, 6, BufferedImage.TYPE_INT_ARGB, 0xFF123456.toInt())
        assertEquals(true, monitor.runInternalClipboardWrite(expectedHash = null) {
            clipboard = imageTransferable(restoredImg)
            true
        })

        // User immediately copies text before pollOnce() runs
        clipboard = StringSelection("important-user-copy")
        monitor.pollOnce()

        assertEquals(listOf("important-user-copy"), store.entriesFlow.value.map { it.text })
        assertEquals(1, platform.frontmostChecks)
    }

    @Test
    fun recordFromCaptureImagePrimesRawImageBaselineOnLinux() = runTest {
        val capturedImg = solidImage(8, 8, BufferedImage.TYPE_INT_ARGB, 0xFF778899.toInt())
        val clipboard: Transferable = imageTransferable(capturedImg)
        val platform = StubCapturePlatform(
            sequenceProvider = { 0L },
            hasClipboardSequenceNumber = false,
            concealedProvider = { false },
            frontmostProvider = { FrontmostAppInfo("Editor", "editor") },
        )
        val store = ClipboardHistoryStore(tempDir.resolve("store-capture-prime"))
        val monitor = ClipboardHistoryMonitor(
            platform = platform,
            store = store,
            settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false),
            noteWriter = noteWriter,
            scope = scope,
            readClipboardContents = { clipboard },
        )

        // Encode with non-default compression so PNG bytes differ from ImageIO.write defaults
        val pngBytes = ByteArrayOutputStream().use { out ->
            val writer = ImageIO.getImageWritersByFormatName("png").next()
            try {
                ImageIO.createImageOutputStream(out).use { ios ->
                    writer.output = ios
                    val param = writer.defaultWriteParam.apply {
                        if (canWriteCompressed()) {
                            compressionMode = ImageWriteParam.MODE_EXPLICIT
                            compressionQuality = 0.0f
                        }
                    }
                    writer.write(null, IIOImage(capturedImg, null, null), param)
                }
            } finally {
                writer.dispose()
            }
            out.toByteArray()
        }

        monitor.recordFromCaptureImage(pngBytes, capturedImg.width, capturedImg.height)
        repeat(4) { monitor.pollOnce() }

        assertEquals(1, store.entriesFlow.value.size, "captured image must not be duplicated by subsequent Linux polls")
        assertEquals(0, platform.frontmostChecks)
    }

    @Test
    fun rawImageFingerprintSupportsMultipleBufferedImageTypesAndDetectsDifferences() {
        val monitor = ClipboardHistoryMonitor(
            platform = StubCapturePlatform(sequenceProvider = { 0L }),
            store = ClipboardHistoryStore(tempDir.resolve("store-fp")),
            settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false),
            noteWriter = noteWriter,
            scope = scope,
        )

        for (type in listOf(BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_BYTE_INDEXED, BufferedImage.TYPE_INT_BGR)) {
            val a = solidImage(8, 8, type, 0xFF336699.toInt())
            val b = solidImage(8, 8, type, 0xFF336699.toInt())
            assertEquals(monitor.rawImageFingerprint(a), monitor.rawImageFingerprint(b))

            val singlePixelDiff = solidImage(8, 8, type, 0xFF336699.toInt()).apply {
                setRGB(4, 4, 0xFFFF0000.toInt())
            }
            assertNotEquals(monitor.rawImageFingerprint(a), monitor.rawImageFingerprint(singlePixelDiff))

            val dimDiff = solidImage(8, 9, type, 0xFF336699.toInt())
            assertNotEquals(monitor.rawImageFingerprint(a), monitor.rawImageFingerprint(dimDiff))
        }
    }

    private fun solidImage(w: Int, h: Int, type: Int, argb: Int): BufferedImage =
        BufferedImage(w, h, type).apply {
            for (y in 0 until h) {
                for (x in 0 until w) {
                    setRGB(x, y, argb)
                }
            }
        }

    private fun imageTransferable(image: BufferedImage): Transferable = object : Transferable {
        override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor == DataFlavor.imageFlavor
        override fun getTransferData(flavor: DataFlavor): Any =
            if (flavor == DataFlavor.imageFlavor) image else throw UnsupportedFlavorException(flavor)
    }

    private class StubCapturePlatform(
        private val sequenceProvider: () -> Long,
        override val hasClipboardSequenceNumber: Boolean = true,
        private val concealedProvider: () -> Boolean = { true },
        private val frontmostProvider: () -> FrontmostAppInfo? = { null },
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
            return concealedProvider()
        }
        override fun getFrontmostAppInfo(): FrontmostAppInfo? {
            frontmostChecks += 1
            return frontmostProvider()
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
