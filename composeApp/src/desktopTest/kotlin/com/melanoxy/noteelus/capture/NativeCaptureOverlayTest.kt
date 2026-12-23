package com.melanoxy.noteelus.capture

import com.melanoxy.noteelus.data.capture.ActiveBrowserTab
import com.melanoxy.noteelus.data.capture.BgraFrame
import com.melanoxy.noteelus.data.capture.CaptureDestinationKind
import com.melanoxy.noteelus.data.capture.CaptureNoteWriter
import com.melanoxy.noteelus.data.capture.CaptureShortcutAction
import com.melanoxy.noteelus.data.capture.CaptureWindowInfo
import com.melanoxy.noteelus.data.capture.DesktopCaptureCoordinator
import com.melanoxy.noteelus.data.capture.DesktopCapturePlatform
import com.melanoxy.noteelus.data.capture.DesktopWebClipService
import com.melanoxy.noteelus.data.capture.FrontmostAppInfo
import com.melanoxy.noteelus.data.capture.MacCapturePlatform
import com.melanoxy.noteelus.data.capture.NativeSelectorOutcome
import com.melanoxy.noteelus.data.capture.NativeSelectorRequest
import com.melanoxy.noteelus.data.capture.TrayAnchorRect
import com.melanoxy.noteelus.data.capture.TrayEventAction
import com.melanoxy.noteelus.data.capture.shouldAbortLaunchForMissingScreenPermission
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.DesktopMediaEditorEngine
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.NoteFiles
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.NoteeManagerImpl
import com.melanoxy.noteelus.data.services.appDataDirectoryOverride
import com.melanoxy.noteelus.ui.capture.CaptureOverlayPurpose
import com.melanoxy.noteelus.ui.capture.CapturedArtifact
import com.melanoxy.noteelus.ui.capture.RegionSelectionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Surface
import org.jetbrains.skia.TextLine
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.awt.Rectangle
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeNativeSelectorPlatform(
    override val supportsNativeRegionSelector: Boolean = true,
) : DesktopCapturePlatform {
    override val isSupported: Boolean = true
    val startedRequests = mutableListOf<NativeSelectorRequest>()
    var pendingCallback: ((NativeSelectorOutcome) -> Unit)? = null
    var cancelCalls = 0
    var captureRectToPngCalls = 0
    var ocrPngCalls = 0
    var warmupCalls = 0
    var startShouldSucceed = true
    var appFrontmost = false
    var screenPermissionGranted = true
    var trayAction: ((TrayEventAction) -> Unit)? = null
    val bgEvents = mutableListOf<String>()

    override fun hasScreenCapturePermission(): Boolean = screenPermissionGranted
    override fun requestScreenCapturePermission(): Boolean = screenPermissionGranted

    override fun rememberPreviousFrontApp() {
        bgEvents += "rememberPrev"
    }

    override fun beginBackgroundCapture() {
        bgEvents += "beginBg"
    }

    override fun reactivatePreviousFrontApp() {
        bgEvents += "reactivatePrev"
    }

    override fun endBackgroundCapture(restorePreviousApp: Boolean) {
        bgEvents += "endBg:$restorePreviousApp"
    }

    override fun createTray(
        normalIconPath: String,
        recordingIconPath: String,
        openLabel: String,
        settingsLabel: String,
        quitLabel: String,
        onAction: (TrayEventAction) -> Unit,
    ): Boolean {
        trayAction = onAction
        return true
    }

    override fun setTrayRecording(recording: Boolean) = Unit
    override fun getTrayAnchorRect(): TrayAnchorRect? = null
    override fun destroyTray() = Unit
    override fun getClipboardSequenceNumber(): Long = 0L
    override fun isClipboardConcealed(): Boolean = false
    override fun getFrontmostAppInfo(): FrontmostAppInfo? = null
    override fun isAppFrontmost(): Boolean = appFrontmost
    override fun listWindows(): List<CaptureWindowInfo> = emptyList()
    override fun captureRectToPng(x: Double, y: Double, w: Double, h: Double, windowId: Long, outPngPath: String): Result<Unit> {
        captureRectToPngCalls++
        return Result.failure(IllegalStateException("captureRectToPng should not be called when PNG bytes are provided"))
    }
    override fun captureRectBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = null
    override fun ocrPng(pngPath: String): Result<String> {
        ocrPngCalls++
        return Result.failure(IllegalStateException("ocrPng should not be called when OCR text is provided"))
    }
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

    override fun warmupOcr() {
        warmupCalls++
    }

    override fun startNativeRegionSelector(
        request: NativeSelectorRequest,
        onResult: (NativeSelectorOutcome) -> Unit,
    ): Boolean {
        startedRequests += request
        if (!startShouldSucceed) return false
        pendingCallback = onResult
        return true
    }

    override fun cancelNativeRegionSelector() {
        cancelCalls++
    }
}

class NativeCaptureOverlayTest {

    private lateinit var tempDir: File
    private lateinit var database: com.melanoxy.noteelus.data.local.database.NoteeDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var repository: NoteRepositoryImp
    private lateinit var noteWriter: CaptureNoteWriter
    private lateinit var deviceSettings: InMemoryDeviceSettings
    private lateinit var fakePlatform: FakeNativeSelectorPlatform
    private lateinit var coordinator: DesktopCaptureCoordinator

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("noteelus-native-cap-test-").toFile()
        appDataDirectoryOverride = tempDir
        database = inMemoryNoteeDatabase()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val storage = object : FileStorageManager {
            override fun getStoragePath(): String = tempDir.absolutePath
            override suspend fun saveFile(fileName: String, data: ByteArray): String {
                val out = File(tempDir, "${System.nanoTime()}-$fileName")
                out.writeBytes(data)
                return out.absolutePath
            }
            override suspend fun saveFileNamed(fileName: String, data: ByteArray): String {
                val out = File(tempDir, fileName)
                out.writeBytes(data)
                return out.absolutePath
            }
            override suspend fun readFile(filePath: String): ByteArray? = File(filePath).takeIf { it.isFile }?.readBytes()
            override suspend fun deleteFile(filePath: String): Boolean = File(filePath).delete()
            override suspend fun fileExists(filePath: String): Boolean = File(filePath).exists()
            override fun appendToCrashLog(entry: String) = Unit
        }
        repository = NoteRepositoryImp(
            database.folderDao(),
            database.noteDao(),
            database.explorerOrderDao(),
            database.trashDao(),
            database.containerDao(),
            scope,
            fileStorageManager = storage,
        )
        runBlocking {
            repository.createFolder(FolderEntity(name = "Notes"))
        }
        val noteFiles = NoteFiles(storage, database)
        noteWriter = CaptureNoteWriter(repository, noteFiles, vault = null, appLock = null)
        deviceSettings = InMemoryDeviceSettings()
        fakePlatform = FakeNativeSelectorPlatform(supportsNativeRegionSelector = true)
        val webClipService = DesktopWebClipService(fakePlatform, noteWriter)
        val noteeManager: NoteeManager = NoteeManagerImpl()
        val mediaEditorEngine: MediaEditorEngine = DesktopMediaEditorEngine()

        stopKoin()
        val koinApp = startKoin {
            modules(
                module {
                    single<DesktopCapturePlatform> { fakePlatform }
                    single<DeviceSettings> { deviceSettings }
                    single<com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository> { repository }
                    single { noteWriter }
                    single { webClipService }
                    single<NoteeManager> { noteeManager }
                    single<FileStorageManager> { storage }
                    single<MediaEditorEngine> { mediaEditorEngine }
                }
            )
        }
        coordinator = DesktopCaptureCoordinator(
            koin = koinApp.koin,
            scope = scope,
            onOpenMainWindow = {},
            onOpenSettings = {},
            onQuitApp = {},
        )
        coordinator.settings.defaultDestinationKind = CaptureDestinationKind.INBOX
        coordinator.settings.directSilentSave = false
    }

    @AfterTest
    fun tearDown() {
        coordinator.stop()
        scope.cancel()
        database.close()
        stopKoin()
        appDataDirectoryOverride = null
        tempDir.deleteRecursively()
    }

    private fun makeSamplePngBytes(text: String? = null): ByteArray =
        Surface.makeRasterN32Premul(640, 96).use { surface ->
            val canvas = surface.canvas
            canvas.clear(0xFFFFFFFF.toInt())
            if (text != null) {
                Paint().use { paint ->
                    paint.color = 0xFF111111.toInt()
                    Font(null, 20f).use { font ->
                        TextLine.make(text, font).use { line ->
                            canvas.drawTextLine(line, 20f, 56f, paint)
                        }
                    }
                }
            } else {
                Paint().use { paint ->
                    paint.color = 0xFF3377EE.toInt()
                    canvas.drawRect(org.jetbrains.skia.Rect.makeXYWH(10f, 10f, 100f, 40f), paint)
                }
            }
            surface.makeImageSnapshot().use { img ->
                img.encodeToData(EncodedImageFormat.PNG)!!.bytes
            }
        }

    private suspend fun awaitCondition(timeoutMs: Long = 2_000L, predicate: () -> Boolean) {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (!predicate() && System.nanoTime() < deadline) {
            delay(15L)
        }
    }

    @Test
    fun nativeScreenshotUsesDirectPngBytesWithoutDiskCapture() = runBlocking {
        val samplePng = makeSamplePngBytes()
        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)

        assertEquals(1, fakePlatform.startedRequests.size)
        val req = fakePlatform.startedRequests.single()
        assertEquals(CaptureOverlayPurpose.SCREENSHOT, req.purpose)
        assertEquals(0, req.dismissDelayMs)
        assertNull(req.dismissWindowTitle)
        assertNull(coordinator.uiState.value.selectorPurpose)

        val cb = assertNotNull(fakePlatform.pendingCallback)
        cb(
            NativeSelectorOutcome.Selected(
                selection = RegionSelectionResult(100.0, 120.0, 160.0, 48.0, displayBounds = Rectangle(0, 0, 1440, 900)),
                pngBytes = samplePng,
                imageWidth = 640,
                imageHeight = 96,
            )
        )

        awaitCondition { coordinator.uiState.value.hudArtifact != null }
        val imageArtifact = assertIs<CapturedArtifact.Image>(coordinator.uiState.value.hudArtifact)
        assertEquals(640, imageArtifact.width)
        assertEquals(96, imageArtifact.height)
        assertContentEquals(samplePng, imageArtifact.pngBytes)
        assertEquals(0, fakePlatform.captureRectToPngCalls)
    }

    @Test
    fun nativeOcrOpensQuickTextWithRecognizedTextAndShowsToastWhenBlank() = runBlocking {
        coordinator.triggerCapture(CaptureShortcutAction.OCR_CAPTURE)
        val cb1 = assertNotNull(fakePlatform.pendingCallback)
        cb1(
            NativeSelectorOutcome.Selected(
                selection = RegionSelectionResult(10.0, 20.0, 200.0, 80.0),
                ocrText = "Texte reconnu nativement",
            )
        )

        awaitCondition { coordinator.uiState.value.quickTextVisible }
        assertTrue(coordinator.uiState.value.quickTextVisible)
        assertEquals("Texte reconnu nativement", coordinator.uiState.value.quickTextInitial)
        assertEquals(0, fakePlatform.ocrPngCalls)

        // Blank OCR result should surface a visible toast rather than opening quick-text
        coordinator.triggerCapture(CaptureShortcutAction.OCR_CAPTURE)
        val cb2 = assertNotNull(fakePlatform.pendingCallback)
        cb2(
            NativeSelectorOutcome.Selected(
                selection = RegionSelectionResult(10.0, 20.0, 200.0, 80.0),
                ocrText = "   \n  ",
            )
        )
        awaitCondition { coordinator.uiState.value.silentToast != null }
        assertFalse(coordinator.uiState.value.quickTextVisible)
        assertEquals("Aucun texte détecté", coordinator.uiState.value.silentToast?.summary)
    }

    @Test
    fun nativeSelectorCancelAndErrorUpdateStateCleanly() = runBlocking {
        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        val cbCancel = assertNotNull(fakePlatform.pendingCallback)
        cbCancel(NativeSelectorOutcome.Cancelled)
        delay(80L)
        assertNull(coordinator.uiState.value.hudArtifact)
        assertNull(coordinator.uiState.value.silentToast)

        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        val cbErr = assertNotNull(fakePlatform.pendingCallback)
        cbErr(NativeSelectorOutcome.Error("Permission écran refusée"))
        awaitCondition { coordinator.uiState.value.silentToast != null }
        assertEquals("Permission écran refusée", coordinator.uiState.value.silentToast?.summary)
    }

    @Test
    fun rapidSupersedingNativeSelectorStartsIgnoreStaleCallbacks() = runBlocking {
        val samplePng = makeSamplePngBytes()
        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        val firstCb = assertNotNull(fakePlatform.pendingCallback)

        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        val secondCb = assertNotNull(fakePlatform.pendingCallback)
        assertEquals(2, fakePlatform.startedRequests.size)

        // Stale cancellation/error from the superseded first launch must not disturb the second
        firstCb(NativeSelectorOutcome.Cancelled)
        firstCb(NativeSelectorOutcome.Error("Stale timeout"))
        delay(50L)
        assertNull(coordinator.uiState.value.silentToast)

        secondCb(
            NativeSelectorOutcome.Selected(
                selection = RegionSelectionResult(40.0, 60.0, 200.0, 120.0, displayBounds = Rectangle(0, 0, 1440, 900)),
                pngBytes = samplePng,
                imageWidth = 640,
                imageHeight = 96,
            )
        )
        awaitCondition { coordinator.uiState.value.hudArtifact != null }
        val artifact = assertIs<CapturedArtifact.Image>(coordinator.uiState.value.hudArtifact)
        assertContentEquals(samplePng, artifact.pngBytes)
    }

    @Test
    fun fallsBackToComposeSelectorWhenNativeSelectorReturnsFalse() = runBlocking {
        fakePlatform.startShouldSucceed = false
        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        awaitCondition { coordinator.uiState.value.selectorPurpose != null }
        assertEquals(CaptureOverlayPurpose.SCREENSHOT, coordinator.uiState.value.selectorPurpose)
    }

    @Test
    fun missingScreenPermissionAbortsLaunchAndShowsToast() = runBlocking {
        assertTrue(shouldAbortLaunchForMissingScreenPermission(isMacOs = true, hasScreenPermission = false))
        assertFalse(shouldAbortLaunchForMissingScreenPermission(isMacOs = true, hasScreenPermission = true))
        assertFalse(shouldAbortLaunchForMissingScreenPermission(isMacOs = false, hasScreenPermission = false))

        val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
        if (!isMac) return@runBlocking

        fakePlatform.screenPermissionGranted = false
        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        awaitCondition { coordinator.uiState.value.silentToast != null }
        assertTrue(fakePlatform.startedRequests.isEmpty())
        assertNull(coordinator.uiState.value.selectorPurpose)
        assertTrue(
            coordinator.uiState.value.silentToast?.summary?.contains("enregistrement d’écran", ignoreCase = true) == true,
        )
    }

    @Test
    fun webclipEaselPassesExplicitDismissTitleAndClearsActiveToast() = runBlocking {
        // Seed an active silent toast first
        coordinator.triggerCapture(CaptureShortcutAction.OCR_CAPTURE)
        val ocrCb = assertNotNull(fakePlatform.pendingCallback)
        ocrCb(NativeSelectorOutcome.Selected(RegionSelectionResult(0.0, 0.0, 100.0, 50.0), ocrText = "   "))
        awaitCondition { coordinator.uiState.value.silentToast != null }

        coordinator.launchSelector(
            purpose = CaptureOverlayPurpose.WEBCLIP_EASEL,
            waitForWindowDismiss = true,
            explicitDismissTitle = "Noteelus Webclip",
        )
        assertNull(coordinator.uiState.value.silentToast)
        val req = fakePlatform.startedRequests.last()
        assertEquals(CaptureOverlayPurpose.WEBCLIP_EASEL, req.purpose)
        assertEquals("Noteelus Webclip", req.dismissWindowTitle)
        assertEquals(24, req.dismissDelayMs)
    }

    @Test
    fun trayToNativeCaptureReactivatesPreviousAppAndSilentFallbackStartsBackgroundSession() = runBlocking {
        val samplePng = makeSamplePngBytes()
        fakePlatform.appFrontmost = false
        coordinator.settings.directSilentSave = true
        // Point to a non-existent specific note so direct silent save falls back to opening the HUD
        coordinator.settings.defaultDestinationKind = CaptureDestinationKind.SPECIFIC_NOTE
        coordinator.settings.defaultDestinationNoteId = 999_999L

        // 1. Tray popover opened from background -> launch native selector -> reactivates previous app
        coordinator.openCapturePopover()
        awaitCondition { coordinator.uiState.value.popoverVisible }
        assertTrue(fakePlatform.bgEvents.contains("beginBg"), "Expected beginBg when opening tray from background")

        fakePlatform.appFrontmost = true
        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        assertTrue(fakePlatform.bgEvents.contains("reactivatePrev"), "Expected reactivatePrev when launching native selector from tray")

        val cb = assertNotNull(fakePlatform.pendingCallback)
        cb(
            NativeSelectorOutcome.Selected(
                selection = RegionSelectionResult(10.0, 20.0, 160.0, 48.0, displayBounds = Rectangle(0, 0, 1440, 900)),
                pngBytes = samplePng,
                imageWidth = 640,
                imageHeight = 96,
            )
        )
        awaitCondition { coordinator.uiState.value.hudArtifact != null }
        assertIs<CapturedArtifact.Image>(coordinator.uiState.value.hudArtifact)
        assertFalse(fakePlatform.bgEvents.any { it.startsWith("endBg:") }, "Background session should stay active while HUD is open")
    }

    @Test
    fun directSilentSaveFallbackToHudStartsBackgroundSession() = runBlocking {
        val samplePng = makeSamplePngBytes()
        fakePlatform.appFrontmost = false
        coordinator.settings.directSilentSave = true
        coordinator.settings.defaultDestinationKind = CaptureDestinationKind.SPECIFIC_NOTE
        coordinator.settings.defaultDestinationNoteId = 999_999L

        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        assertTrue(fakePlatform.bgEvents.isEmpty(), "Hotkey native selector should not eagerly begin background session")

        val cb = assertNotNull(fakePlatform.pendingCallback)
        cb(
            NativeSelectorOutcome.Selected(
                selection = RegionSelectionResult(10.0, 20.0, 160.0, 48.0, displayBounds = Rectangle(0, 0, 1440, 900)),
                pngBytes = samplePng,
                imageWidth = 640,
                imageHeight = 96,
            )
        )
        awaitCondition { coordinator.uiState.value.hudArtifact != null }
        assertTrue(fakePlatform.bgEvents.contains("beginBg"), "Expected beginBg when silent save falls back to opening the HUD from background")
    }

    @Test
    fun macOsNativeDylibLoadsAndVisionOcrIsFast() {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if ("mac" !in os) return

        val mac = MacCapturePlatform()
        assertTrue(mac.isSupported, "libnoteelus_capture.dylib should load on macOS")
        assertTrue(mac.supportsNativeRegionSelector, "Native region selector should be supported on macOS")
        // Cancelling when no selector session is active must be a safe no-op
        mac.cancelNativeRegionSelector()

        mac.warmupOcr()
        val pngFile = File(tempDir, "ocr-smoke.png")
        pngFile.writeBytes(makeSamplePngBytes("Noteelus OCR 2026 — https://noteelus.github.io/"))

        // First OCR in a freshly compiled process warms Vision/ANE; verify Accurate text quality
        val firstResult = mac.ocrPng(pngFile.absolutePath)
        assertTrue(firstResult.isSuccess, "First Vision OCR failed: ${firstResult.exceptionOrNull()?.message}")
        val firstText = firstResult.getOrThrow()
        assertTrue(firstText.contains("Noteelus", ignoreCase = true), "Expected 'Noteelus' in: '$firstText'")
        assertTrue(
            firstText.contains("https://noteelus.github.io", ignoreCase = true),
            "Expected Accurate URL recognition in: '$firstText'",
        )

        // Second OCR in the same warmed process must stay fast (< 500 ms)
        val t0 = System.nanoTime()
        val warmResult = mac.ocrPng(pngFile.absolutePath)
        val warmMs = (System.nanoTime() - t0) / 1_000_000L

        assertTrue(warmResult.isSuccess, "Warm Vision OCR failed: ${warmResult.exceptionOrNull()?.message}")
        assertTrue(warmMs < 500L, "Expected warm Vision OCR < 500ms, took ${warmMs}ms")
    }
}
