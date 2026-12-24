package com.melanoxy.noteelus.feature.capture

import com.melanoxy.noteelus.feature.capture.data.ActiveBrowserTab
import com.melanoxy.noteelus.feature.capture.data.BgraFrame
import com.melanoxy.noteelus.feature.capture.data.CaptureDestinationKind
import com.melanoxy.noteelus.feature.capture.data.CaptureNoteWriter
import com.melanoxy.noteelus.core.platform.CaptureShortcutAction
import com.melanoxy.noteelus.feature.capture.data.CaptureVideoFormat
import com.melanoxy.noteelus.feature.capture.data.CaptureWindowInfo
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureCoordinator
import com.melanoxy.noteelus.feature.capture.data.DesktopCapturePlatform
import com.melanoxy.noteelus.feature.capture.data.DesktopTrayController
import com.melanoxy.noteelus.feature.capture.data.DesktopVideoCaptureService
import com.melanoxy.noteelus.feature.capture.data.DesktopWebClipService
import com.melanoxy.noteelus.feature.capture.data.FrontmostAppInfo
import com.melanoxy.noteelus.core.platform.MacCaptureNativeLoader
import com.melanoxy.noteelus.feature.capture.data.MacCapturePlatform
import com.melanoxy.noteelus.feature.capture.data.NativeSelectorOutcome
import com.melanoxy.noteelus.feature.capture.data.NativeSelectorRequest
import com.melanoxy.noteelus.feature.capture.data.TrayAnchorRect
import com.melanoxy.noteelus.feature.capture.data.TrayEventAction
import com.melanoxy.noteelus.feature.capture.data.VideoRecordingOptions
import com.melanoxy.noteelus.feature.capture.data.shouldAbortLaunchForMissingScreenPermission
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.DesktopMediaEditorEngine
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.NoteeManagerImpl
import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.feature.capture.ui.CaptureOverlayPurpose
import com.melanoxy.noteelus.feature.capture.ui.CapturedArtifact
import com.melanoxy.noteelus.feature.capture.ui.RegionSelectionResult
import com.melanoxy.noteelus.feature.capture.ui.computeCountdownWindowPosition
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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
    override var supportsPausedVideoStart: Boolean = true,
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
    var videoStartSucceeds = true
    var videoStartStartedGate: CompletableDeferred<Unit>? = null
    var videoStartGate: CompletableDeferred<Unit>? = null
    val startedMp4Paths = mutableListOf<String>()
    var lastVideoStartOptions: VideoRecordingOptions? = null
    var resumeVideoCalls = 0
    var videoStopDelayGate: CompletableDeferred<Unit>? = null
    var videoStopCalls = 0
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

    override fun endBackgroundCaptureForExternalApp() {
        bgEvents += "endBgExternal"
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
    ): Result<Long> = startVideoRecording(
        outputMp4Path = outputMp4Path,
        x = x,
        y = y,
        w = w,
        h = h,
        windowId = windowId,
        options = VideoRecordingOptions(
            fps = fps,
            captureMic = captureMic,
            captureSystemAudio = captureSystemAudio,
        ),
    )

    override fun startVideoRecording(
        outputMp4Path: String,
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        windowId: Long,
        options: VideoRecordingOptions,
    ): Result<Long> {
        lastVideoStartOptions = options
        startedMp4Paths += outputMp4Path
        videoStartStartedGate?.complete(Unit)
        videoStartGate?.let { gate -> runBlocking { gate.await() } }
        if (!videoStartSucceeds) {
            return Result.failure(IllegalStateException("Video start denied"))
        }
        File(outputMp4Path).apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        return Result.success(101L)
    }
    override fun pauseVideoRecording(handle: Long) = Unit
    override fun resumeVideoRecording(handle: Long) {
        resumeVideoCalls++
    }
    override fun setVideoMicMuted(handle: Long, muted: Boolean) = Unit
    override fun stopVideoRecording(handle: Long): Result<Unit> {
        videoStopCalls++
        videoStopDelayGate?.let { gate -> runBlocking { gate.await() } }
        return Result.success(Unit)
    }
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
    private lateinit var database: com.melanoxy.noteelus.core.database.NoteeDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var repository: NoteRepositoryImp
    private lateinit var noteWriter: CaptureNoteWriter
    private lateinit var deviceSettings: InMemoryDeviceSettings
    private lateinit var fakePlatform: FakeNativeSelectorPlatform
    private lateinit var coordinator: DesktopCaptureCoordinator
    private val lenientJson = Json { ignoreUnknownKeys = true }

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
                    single<com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository> { repository }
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
            videoCountdownStepMs = 25L,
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
    fun directSilentSaveToastKeepsBackgroundSessionActiveUntilDismissed() = runBlocking {
        val samplePng = makeSamplePngBytes()
        fakePlatform.appFrontmost = false
        coordinator.settings.directSilentSave = true
        coordinator.settings.defaultDestinationKind = CaptureDestinationKind.INBOX

        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        val cb = assertNotNull(fakePlatform.pendingCallback)
        cb(
            NativeSelectorOutcome.Selected(
                selection = RegionSelectionResult(10.0, 20.0, 160.0, 48.0, displayBounds = Rectangle(0, 0, 1440, 900)),
                pngBytes = samplePng,
                imageWidth = 640,
                imageHeight = 96,
            )
        )

        awaitCondition { coordinator.uiState.value.silentToast != null }
        assertTrue(fakePlatform.bgEvents.contains("beginBg"), "Expected beginBg when silent toast opens from background")
        assertFalse(fakePlatform.bgEvents.any { it.startsWith("endBg:") }, "Background session must remain active while toast is visible")

        coordinator.dismissSilentToast()
        assertNull(coordinator.uiState.value.silentToast)
        assertTrue(fakePlatform.bgEvents.contains("endBg:true"), "Expected endBg:true after dismissing toast")
    }

    @Test
    fun clickingEditFromSilentToastKeepsBackgroundSessionContinuous() = runBlocking {
        val samplePng = makeSamplePngBytes()
        fakePlatform.appFrontmost = false
        coordinator.settings.directSilentSave = true
        coordinator.settings.defaultDestinationKind = CaptureDestinationKind.INBOX

        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        val cb = assertNotNull(fakePlatform.pendingCallback)
        cb(
            NativeSelectorOutcome.Selected(
                selection = RegionSelectionResult(10.0, 20.0, 160.0, 48.0, displayBounds = Rectangle(0, 0, 1440, 900)),
                pngBytes = samplePng,
                imageWidth = 640,
                imageHeight = 96,
            )
        )

        awaitCondition { coordinator.uiState.value.silentToast?.editableArtifact != null }
        val artifact = assertNotNull(coordinator.uiState.value.silentToast?.editableArtifact)
        coordinator.editFromSilentToast(artifact)

        assertNull(coordinator.uiState.value.silentToast)
        assertEquals(artifact, coordinator.uiState.value.editingArtifact)
        assertTrue(fakePlatform.bgEvents.contains("beginBg"))
        assertFalse(fakePlatform.bgEvents.any { it.startsWith("endBg:") }, "Background session must stay active when transitioning from toast to editor")
    }

    @Test
    fun revealClipboardFileFromBackgroundTrayEndsSessionForExternalAppWithoutOpeningMainWindow() = runBlocking {
        fakePlatform.appFrontmost = false

        coordinator.openCapturePopover()
        assertTrue(coordinator.uiState.value.popoverVisible)

        coordinator.revealClipboardFile("/nonexistent-noteelus-test-dir/capture.mp4")

        assertFalse(coordinator.uiState.value.popoverVisible)
        assertTrue(fakePlatform.bgEvents.contains("endBgExternal"))
        assertFalse(fakePlatform.bgEvents.contains("endBg:false"))
        awaitCondition { fakePlatform.bgEvents.contains("reactivatePrev") }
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
        mac.endBackgroundCaptureForExternalApp()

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

    @Test
    fun quickTextOcrPreservesDraftAcrossCancelErrorBlankMissingPermissionAndResult() = runBlocking {
        coordinator.settings.directSilentSave = true
        coordinator.settings.defaultDestinationKind = CaptureDestinationKind.INBOX

        // 1. Open Quick Text
        coordinator.triggerCapture(CaptureShortcutAction.TEXT_CAPTURE)
        assertTrue(coordinator.uiState.value.quickTextVisible)
        assertFalse(coordinator.uiState.value.quickTextHiddenForOcr)

        // 2. Trigger OCR from Quick Text and cancel -> draft preserved & window unhides
        coordinator.triggerOcrCapture(fromQuickText = true)
        assertTrue(coordinator.uiState.value.quickTextVisible)
        assertTrue(coordinator.uiState.value.quickTextHiddenForOcr)
        assertEquals("Capture texte Noteelus", fakePlatform.startedRequests.last().dismissWindowTitle)

        fakePlatform.pendingCallback!!(NativeSelectorOutcome.Cancelled)
        awaitCondition { !coordinator.uiState.value.quickTextHiddenForOcr }
        assertTrue(coordinator.uiState.value.quickTextVisible)
        assertNull(coordinator.uiState.value.pendingQuickTextOcr)

        // 3. Trigger OCR and receive error -> draft preserved & toast shown
        coordinator.triggerOcrCapture(fromQuickText = true)
        assertTrue(coordinator.uiState.value.quickTextHiddenForOcr)
        fakePlatform.pendingCallback!!(NativeSelectorOutcome.Error("Erreur OCR test"))
        awaitCondition { !coordinator.uiState.value.quickTextHiddenForOcr && coordinator.uiState.value.silentToast != null }
        assertTrue(coordinator.uiState.value.quickTextVisible)
        assertEquals("Erreur OCR test", coordinator.uiState.value.silentToast?.summary)

        // 4. Trigger OCR and receive blank text -> draft preserved, directSilentSave bypassed
        coordinator.triggerOcrCapture(fromQuickText = true)
        fakePlatform.pendingCallback!!(
            NativeSelectorOutcome.Selected(RegionSelectionResult(0.0, 0.0, 120.0, 40.0), ocrText = "  \n "),
        )
        awaitCondition { !coordinator.uiState.value.quickTextHiddenForOcr && coordinator.uiState.value.silentToast != null }
        assertTrue(coordinator.uiState.value.quickTextVisible)
        assertNull(coordinator.uiState.value.pendingQuickTextOcr)
        assertEquals("Aucun texte détecté", coordinator.uiState.value.silentToast?.summary)

        // 5. Missing screen permission on macOS keeps Quick Text visible & unhidden
        val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
        if (isMac) {
            fakePlatform.screenPermissionGranted = false
            coordinator.triggerOcrCapture(fromQuickText = true)
            awaitCondition { coordinator.uiState.value.silentToast != null }
            assertTrue(coordinator.uiState.value.quickTextVisible)
            assertFalse(coordinator.uiState.value.quickTextHiddenForOcr)
            fakePlatform.screenPermissionGranted = true
        }

        // 6. Trigger OCR with valid text -> delivers pendingQuickTextOcr instead of silent saving
        coordinator.triggerOcrCapture(fromQuickText = true)
        assertTrue(coordinator.uiState.value.quickTextHiddenForOcr)
        fakePlatform.pendingCallback!!(
            NativeSelectorOutcome.Selected(RegionSelectionResult(0.0, 0.0, 120.0, 40.0), ocrText = "Texte ajouté au brouillon"),
        )
        awaitCondition { !coordinator.uiState.value.quickTextHiddenForOcr && coordinator.uiState.value.pendingQuickTextOcr != null }
        assertTrue(coordinator.uiState.value.quickTextVisible)
        assertEquals("Texte ajouté au brouillon", coordinator.uiState.value.pendingQuickTextOcr)
    }

    @Test
    fun videoCaptureServiceSerializesStopCancelAndRejectsStartWhileStopping() = runBlocking {
        val tray = DesktopTrayController(fakePlatform, isMacOs = true)
        val videoService = DesktopVideoCaptureService(fakePlatform, tray, scope)
        val gate = CompletableDeferred<Unit>()
        fakePlatform.videoStopDelayGate = gate

        val region = RegionSelectionResult(
            x = 10.0,
            y = 10.0,
            width = 320.0,
            height = 240.0,
            videoFormat = CaptureVideoFormat.MP4,
        )
        val started = videoService.start(region, fps = 30) {}
        assertTrue(started)
        assertTrue(videoService.state.value.isRecording)
        assertTrue(videoService.state.value.isBusy)

        val stopDeferred = async { videoService.stop() }
        awaitCondition { videoService.state.value.isStopping }
        assertFalse(videoService.state.value.isRecording)
        assertTrue(videoService.state.value.isBusy)

        // Starting while isStopping must be rejected
        assertFalse(videoService.start(region, fps = 30) {})

        // Cancelling while stop() is in-flight must serialize cleanly without double-stopping handle
        videoService.cancel()
        delay(40L)
        gate.complete(Unit)

        val stopResult = stopDeferred.await()
        assertTrue(stopResult.isSuccess, "Expected stop to finish cleanly: ${stopResult.exceptionOrNull()?.message}")
        val (outFile, _) = stopResult.getOrThrow()
        assertEquals(1, fakePlatform.videoStopCalls)
        awaitCondition { !videoService.state.value.isBusy }
        assertFalse(videoService.state.value.isRecording)
        assertFalse(videoService.state.value.isStopping)
        assertNull(videoService.state.value.outputPath)
        outFile.delete()

        // GIF mode resets state & targetFile cleanly even when encoding/conversion fails, and subsequent cancel is a no-op
        val gifRegion = region.copy(videoFormat = CaptureVideoFormat.GIF)
        assertTrue(videoService.start(gifRegion, fps = 10) {})
        assertTrue(videoService.state.value.isGif)
        val gifStop = videoService.stop()
        // Whether pure-JVM GIF (0 frames -> fail) or dummy MP4->ffmpeg (dummy bytes -> fail), state & targetFile must reset cleanly
        assertTrue(gifStop.isFailure)
        assertFalse(videoService.state.value.isBusy)
        assertNull(videoService.state.value.outputPath)
        videoService.cancel()
        delay(40L)
        assertFalse(videoService.state.value.isBusy)
    }

    @Test
    fun launchingSelectorCleansUpActiveScrollDisplacedHudVideoAndVideoStartFailure() = runBlocking {
        coordinator.clipboardStore.ensureLoaded()
        // 1. Scroll region active -> launching new selector clears scrollRegion
        coordinator.triggerCapture(CaptureShortcutAction.SCROLL_SCREENSHOT)
        fakePlatform.pendingCallback!!(
            NativeSelectorOutcome.Selected(RegionSelectionResult(0.0, 0.0, 300.0, 400.0)),
        )
        awaitCondition { coordinator.uiState.value.scrollRegion != null }

        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        assertNull(coordinator.uiState.value.scrollRegion)
        assertEquals(2, fakePlatform.startedRequests.size)
        fakePlatform.pendingCallback!!(NativeSelectorOutcome.Cancelled)

        // 2. Active HUD video -> superseding selector clears hudArtifact & deletes managed temp video
        coordinator.triggerCapture(CaptureShortcutAction.VIDEO_CAPTURE)
        fakePlatform.pendingCallback!!(
            NativeSelectorOutcome.Selected(
                RegionSelectionResult(0.0, 0.0, 320.0, 240.0, videoFormat = CaptureVideoFormat.MP4),
            ),
        )
        awaitCondition { coordinator.videoService.state.value.isRecording }
        val recordedMp4Path = assertNotNull(coordinator.videoService.state.value.outputPath)
        assertTrue(File(recordedMp4Path).isFile)

        // Second VIDEO_CAPTURE trigger stops active recording and presents CapturedArtifact.Video in HUD
        coordinator.triggerCapture(CaptureShortcutAction.VIDEO_CAPTURE)
        awaitCondition { coordinator.uiState.value.hudArtifact is CapturedArtifact.Video }
        val hudVideo = assertIs<CapturedArtifact.Video>(coordinator.uiState.value.hudArtifact)
        assertEquals(recordedMp4Path, hudVideo.localPath)

        // Superseding selector clears hudArtifact, passes "Aperçu capture" dismiss title, and deletes displaced video file
        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        assertNull(coordinator.uiState.value.hudArtifact)
        assertEquals("Aperçu capture", fakePlatform.startedRequests.last().dismissWindowTitle)
        awaitCondition { !File(recordedMp4Path).exists() }
        assertFalse(File(recordedMp4Path).exists(), "Displaced HUD video file should be deleted")
        fakePlatform.pendingCallback!!(NativeSelectorOutcome.Cancelled)

        // 3. Verify videoStart failing in Compose fallback cleans up background session after 120ms delay
        fakePlatform.bgEvents.clear()
        fakePlatform.appFrontmost = false
        fakePlatform.startShouldSucceed = false
        fakePlatform.videoStartSucceeds = false
        coordinator.triggerCapture(CaptureShortcutAction.VIDEO_CAPTURE)
        awaitCondition { coordinator.uiState.value.selectorPurpose == CaptureOverlayPurpose.VIDEO }

        val method = coordinator.javaClass.getDeclaredMethod(
            "onRegionSelected",
            CaptureOverlayPurpose::class.java,
            RegionSelectionResult::class.java,
        ).apply { isAccessible = true }
        method.invoke(
            coordinator,
            CaptureOverlayPurpose.VIDEO,
            RegionSelectionResult(10.0, 10.0, 200.0, 150.0, videoFormat = CaptureVideoFormat.MP4),
        )
        awaitCondition(timeoutMs = 2_000L) { fakePlatform.bgEvents.contains("endBg:true") }
        assertFalse(coordinator.videoService.state.value.isBusy)
    }

    @Test
    fun macOsNativeDylibListWindowsProducesValidJsonEvenWithBoundedBufferAndOverlayCallsAreSafe() {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if ("mac" !in os) return

        val native = assertNotNull(MacCaptureNativeLoader.lib)
        val mac = MacCapturePlatform()
        assertTrue(mac.isSupported)

        // Small and standard buffers must always produce valid NUL-terminated JSON arrays
        for (cap in listOf(32, 128, 64 * 1024)) {
            val buf = ByteArray(cap)
            val ok = native.ncap_list_windows(buf, buf.size)
            assertEquals(1, ok, "ncap_list_windows failed for cap=$cap")
            val zero = buf.indexOf(0)
            val raw = buf.decodeToString(0, if (zero >= 0) zero else buf.size)
            assertTrue(raw.startsWith("[") && raw.endsWith("]"), "Expected valid JSON array bounds for cap=$cap, got: '$raw'")
            val parsed = lenientJson.decodeFromString<List<CaptureWindowInfo>>(raw)
            assertNotNull(parsed)
        }

        // Too-small buffer (<= 2) returns 0 cleanly without buffer overflow
        assertEquals(0, native.ncap_list_windows(ByteArray(2), 2))

        // Overlay & cancel functions are safe no-ops when idle / without matching window
        native.ncap_selector_cancel()
        native.ncap_configure_overlay_window("Enregistrement Noteelus", 0)
        native.ncap_configure_overlay_window("Noteelus Compte à rebours", 0)

        // Repeated OCR followed by cancel must stay safe and never leave stray state
        val ocrFile = File(tempDir, "ocr-teardown-smoke.png").apply {
            writeBytes(makeSamplePngBytes("OCR Teardown Test"))
        }
        val ocrRes = mac.ocrPng(ocrFile.absolutePath)
        assertTrue(ocrRes.isSuccess, "Expected OCR smoke to succeed, got: ${ocrRes.exceptionOrNull()?.message}")
        mac.cancelNativeRegionSelector()

        // Blank PNG OCR succeeds cleanly; invalid path returns 0 with error message
        val blankPng = makeSamplePngBytes(text = null)
        val blankFile = File(tempDir, "blank-ocr.png").apply { writeBytes(blankPng) }
        val blankRes = mac.ocrPng(blankFile.absolutePath)
        assertTrue(blankRes.isSuccess, "Expected blank PNG OCR to succeed, got: ${blankRes.exceptionOrNull()?.message}")

        val missingRes = mac.ocrPng(File(tempDir, "does-not-exist.png").absolutePath)
        assertTrue(missingRes.isFailure)
    }

    @Test
    fun supersedingEditorSubCaptureResetsHiddenStateAndAuxiliaryDialogsCancelActiveSelector() = runBlocking {
        val samplePng = makeSamplePngBytes()
        val entry = assertNotNull(coordinator.clipboardStore.recordImage(samplePng, 640, 96))

        val editClipboardMethod = coordinator.javaClass.getDeclaredMethod(
            "editClipboardImage",
            com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry::class.java,
        ).apply { isAccessible = true }
        val launchSubCaptureMethod = coordinator.javaClass.getDeclaredMethod(
            "launchEditorOverlaySubCapture",
        ).apply { isAccessible = true }

        // 1. Non-screenshot selector superseding an in-flight editor sub-capture dismisses editor & resets hidden flag
        editClipboardMethod.invoke(coordinator, entry)
        awaitCondition { coordinator.uiState.value.editingArtifact is CapturedArtifact.Image }
        launchSubCaptureMethod.invoke(coordinator)
        assertTrue(coordinator.uiState.value.editingHiddenForSubCapture)
        assertNotNull(coordinator.uiState.value.editingArtifact)

        coordinator.triggerCapture(CaptureShortcutAction.OCR_CAPTURE)
        assertNull(coordinator.uiState.value.editingArtifact)
        assertFalse(coordinator.uiState.value.editingHiddenForSubCapture)
        fakePlatform.pendingCallback!!(NativeSelectorOutcome.Cancelled)

        // 2. Standalone SCREENSHOT_AREA superseding an in-flight editor sub-capture also dismisses editor & resets flag
        editClipboardMethod.invoke(coordinator, entry)
        awaitCondition { coordinator.uiState.value.editingArtifact is CapturedArtifact.Image }
        launchSubCaptureMethod.invoke(coordinator)
        assertTrue(coordinator.uiState.value.editingHiddenForSubCapture)

        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        assertNull(coordinator.uiState.value.editingArtifact)
        assertFalse(coordinator.uiState.value.editingHiddenForSubCapture)
        fakePlatform.pendingCallback!!(NativeSelectorOutcome.Cancelled)

        // 3. Opening Quick Text, Webclip, or Clipboard Palette cancels any active selector cleanly
        val cancelBefore = fakePlatform.cancelCalls
        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        coordinator.triggerCapture(CaptureShortcutAction.TEXT_CAPTURE)
        assertTrue(coordinator.uiState.value.quickTextVisible)
        assertNull(coordinator.uiState.value.selectorPurpose)
        assertEquals(cancelBefore + 1, fakePlatform.cancelCalls)

        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        coordinator.triggerCapture(CaptureShortcutAction.WEBCLIP)
        assertTrue(coordinator.uiState.value.webClipVisible)
        assertNull(coordinator.uiState.value.selectorPurpose)
        assertEquals(cancelBefore + 2, fakePlatform.cancelCalls)

        coordinator.triggerCapture(CaptureShortcutAction.SCREENSHOT_AREA)
        coordinator.triggerCapture(CaptureShortcutAction.CLIPBOARD_HISTORY)
        assertTrue(coordinator.uiState.value.clipboardPaletteVisible)
        assertNull(coordinator.uiState.value.selectorPurpose)
        assertEquals(cancelBefore + 3, fakePlatform.cancelCalls)

        // 4. Opening Quick Text during an editor sub-capture cancels the selector & resets editingHiddenForSubCapture
        editClipboardMethod.invoke(coordinator, entry)
        awaitCondition { coordinator.uiState.value.editingArtifact is CapturedArtifact.Image }
        launchSubCaptureMethod.invoke(coordinator)
        assertTrue(coordinator.uiState.value.editingHiddenForSubCapture)
        coordinator.triggerCapture(CaptureShortcutAction.TEXT_CAPTURE)
        assertFalse(coordinator.uiState.value.editingHiddenForSubCapture)
        assertTrue(coordinator.uiState.value.quickTextVisible)
        assertEquals(cancelBefore + 4, fakePlatform.cancelCalls)
    }

    @Test
    fun coordinatorStopFinalisesAnInProgressRecordingBeforeReturning() {
        val region = RegionSelectionResult(
            x = 10.0,
            y = 10.0,
            width = 320.0,
            height = 240.0,
            videoFormat = CaptureVideoFormat.MP4,
        )
        assertTrue(coordinator.videoService.start(region, fps = 30) {})

        coordinator.stop()

        assertEquals(1, fakePlatform.videoStopCalls)
        assertFalse(coordinator.videoService.state.value.isBusy)
        assertTrue(File(fakePlatform.startedMp4Paths.single()).isFile, "The finalised clip must be kept")
    }

    @Test
    fun videoCaptureServiceCancelDuringInFlightStartStopsReturnedHandleAndDeletesTempFile() = runBlocking {
        val tray = DesktopTrayController(fakePlatform, isMacOs = true)
        val videoService = DesktopVideoCaptureService(fakePlatform, tray, scope)
        val startedGate = CompletableDeferred<Unit>()
        val releaseGate = CompletableDeferred<Unit>()
        fakePlatform.videoStartStartedGate = startedGate
        fakePlatform.videoStartGate = releaseGate

        val region = RegionSelectionResult(
            x = 10.0,
            y = 10.0,
            width = 320.0,
            height = 240.0,
            videoFormat = CaptureVideoFormat.MP4,
        )
        val startDeferred = async(Dispatchers.IO) {
            videoService.start(region, fps = 30) {}
        }
        startedGate.await()

        // Cancel concurrently while platform.startVideoRecording(...) is still blocked
        videoService.cancel()
        releaseGate.complete(Unit)

        assertFalse(startDeferred.await(), "start() must return false when cancelled mid-flight")
        assertEquals(1, fakePlatform.videoStopCalls, "Newly returned native handle must be stopped immediately")
        val createdPath = fakePlatform.startedMp4Paths.single()
        assertFalse(File(createdPath).exists(), "Temp MP4 file created during aborted start must be deleted")
        assertFalse(videoService.state.value.isRecording)
        assertFalse(videoService.state.value.isBusy)
        assertNull(videoService.state.value.outputPath)
    }

    @Test
    fun videoCountdownPrewarmsPausedOnSupportedPlatformThenActivatesRecording() = runBlocking {
        fakePlatform.supportsPausedVideoStart = true
        val startedGate = CompletableDeferred<Unit>()
        fakePlatform.videoStartStartedGate = startedGate

        coordinator.triggerCapture(CaptureShortcutAction.VIDEO_CAPTURE)
        fakePlatform.pendingCallback!!(
            NativeSelectorOutcome.Selected(
                RegionSelectionResult(
                    x = 100.0,
                    y = 120.0,
                    width = 640.0,
                    height = 480.0,
                    videoFormat = CaptureVideoFormat.MP4,
                ),
            ),
        )

        startedGate.await()
        assertEquals(true, fakePlatform.lastVideoStartOptions?.startPaused)
        awaitCondition { coordinator.videoService.state.value.isPreparing || coordinator.videoService.state.value.isRecording }

        // Wait for the short 3 x 25ms countdown to complete
        awaitCondition { coordinator.videoService.state.value.isRecording }
        assertNull(coordinator.uiState.value.videoCountdown)
        assertFalse(coordinator.videoService.state.value.isPreparing)
        assertEquals(1, fakePlatform.resumeVideoCalls)

        coordinator.videoService.cancel()
        awaitCondition { !coordinator.videoService.state.value.isBusy }
    }

    @Test
    fun videoCountdownCancelStopsPrewarmedHandleDeletesFileAndEndsBackgroundSession() = runBlocking {
        // Use a dedicated coordinator with a long countdown step so we can inspect preparing state deterministically
        val localCoordinator = DesktopCaptureCoordinator(
            koin = org.koin.core.context.GlobalContext.get(),
            scope = scope,
            onOpenMainWindow = {},
            onOpenSettings = {},
            onQuitApp = {},
            videoCountdownStepMs = 5_000L,
        )
        try {
            fakePlatform.supportsPausedVideoStart = true
            fakePlatform.appFrontmost = false
            fakePlatform.bgEvents.clear()
            localCoordinator.triggerCapture(CaptureShortcutAction.VIDEO_CAPTURE)
            fakePlatform.pendingCallback!!(
                NativeSelectorOutcome.Selected(
                    RegionSelectionResult(20.0, 20.0, 320.0, 240.0, videoFormat = CaptureVideoFormat.MP4),
                ),
            )
            awaitCondition { localCoordinator.videoService.state.value.isPreparing && localCoordinator.uiState.value.videoCountdown != null }
            assertFalse(localCoordinator.videoService.state.value.isRecording)
            assertEquals(true, fakePlatform.lastVideoStartOptions?.startPaused)
            val prewarmPath = assertNotNull(localCoordinator.videoService.state.value.outputPath)
            assertTrue(File(prewarmPath).isFile)

            // Second VIDEO_CAPTURE trigger during countdown cancels instead of opening selector
            val selectorCallsBefore = fakePlatform.startedRequests.size
            localCoordinator.triggerCapture(CaptureShortcutAction.VIDEO_CAPTURE)
            assertEquals(selectorCallsBefore, fakePlatform.startedRequests.size)

            assertNull(localCoordinator.uiState.value.videoCountdown)
            awaitCondition {
                fakePlatform.videoStopCalls == 1 &&
                    !localCoordinator.videoService.state.value.isBusy &&
                    fakePlatform.bgEvents.contains("endBg:true")
            }
            assertEquals(0, fakePlatform.resumeVideoCalls)
            assertFalse(File(prewarmPath).exists())
            assertTrue(fakePlatform.bgEvents.contains("endBg:true"))
        } finally {
            localCoordinator.stop()
        }
    }

    @Test
    fun videoCountdownPrewarmFailureAbortsImmediatelyShowsToastAndEndsBackgroundSession() = runBlocking {
        val localCoordinator = DesktopCaptureCoordinator(
            koin = org.koin.core.context.GlobalContext.get(),
            scope = scope,
            onOpenMainWindow = {},
            onOpenSettings = {},
            onQuitApp = {},
            videoCountdownStepMs = 5_000L,
        )
        try {
            fakePlatform.supportsPausedVideoStart = true
            fakePlatform.videoStartSucceeds = false
            fakePlatform.appFrontmost = false
            fakePlatform.bgEvents.clear()

            localCoordinator.triggerCapture(CaptureShortcutAction.VIDEO_CAPTURE)
            fakePlatform.pendingCallback!!(
                NativeSelectorOutcome.Selected(
                    RegionSelectionResult(10.0, 10.0, 320.0, 240.0, videoFormat = CaptureVideoFormat.MP4),
                ),
            )

            // Must abort well before the 5_000ms step expires
            awaitCondition(timeoutMs = 1_500L) {
                localCoordinator.uiState.value.silentToast != null && localCoordinator.uiState.value.videoCountdown == null
            }
            assertEquals("Video start denied", localCoordinator.uiState.value.silentToast?.summary)
            assertFalse(localCoordinator.videoService.state.value.isBusy)
            assertEquals(0, fakePlatform.resumeVideoCalls)

            localCoordinator.dismissSilentToast()
            assertTrue(fakePlatform.bgEvents.contains("endBg:true"))
        } finally {
            localCoordinator.stop()
        }
    }

    @Test
    fun videoCountdownNonPrewarmPlatformStartsAfterCountdownWithoutPausedFlag() = runBlocking {
        fakePlatform.supportsPausedVideoStart = false
        coordinator.triggerCapture(CaptureShortcutAction.VIDEO_CAPTURE)
        fakePlatform.pendingCallback!!(
            NativeSelectorOutcome.Selected(
                RegionSelectionResult(50.0, 60.0, 400.0, 300.0, videoFormat = CaptureVideoFormat.MP4),
            ),
        )

        // Immediately after selection, countdown is visible and native start has not been called yet
        awaitCondition { coordinator.uiState.value.videoCountdown != null }
        assertTrue(fakePlatform.startedMp4Paths.isEmpty())

        awaitCondition { coordinator.videoService.state.value.isRecording }
        assertNull(coordinator.uiState.value.videoCountdown)
        assertEquals(false, fakePlatform.lastVideoStartOptions?.startPaused)
        assertEquals(0, fakePlatform.resumeVideoCalls)
        assertEquals(1, fakePlatform.startedMp4Paths.size)

        coordinator.videoService.cancel()
        awaitCondition { !coordinator.videoService.state.value.isBusy }
    }

    @Test
    fun computeCountdownWindowPositionCentersAndClampsWithinDisplayBounds() {
        val display = Rectangle(0, 0, 1440, 900)
        // Centered large region
        val centered = computeCountdownWindowPosition(
            selection = RegionSelectionResult(200.0, 150.0, 600.0, 400.0, displayBounds = display),
            windowWidth = 164,
            windowHeight = 164,
        )
        assertEquals(418 to 268, centered)

        // Tiny region at top-left corner clamps inside margin
        val topLeft = computeCountdownWindowPosition(
            selection = RegionSelectionResult(0.0, 0.0, 40.0, 40.0, displayBounds = display),
            windowWidth = 164,
            windowHeight = 164,
            margin = 16,
        )
        assertEquals(16 to 16, topLeft)

        // Tiny region at bottom-right corner on a secondary monitor clamps safely
        val secondary = Rectangle(1440, 100, 1280, 720)
        val bottomRight = computeCountdownWindowPosition(
            selection = RegionSelectionResult(2700.0, 800.0, 20.0, 20.0, displayBounds = secondary),
            windowWidth = 164,
            windowHeight = 164,
            margin = 16,
        )
        assertEquals((1440 + 1280 - 164 - 16) to (100 + 720 - 164 - 16), bottomRight)
    }
}
