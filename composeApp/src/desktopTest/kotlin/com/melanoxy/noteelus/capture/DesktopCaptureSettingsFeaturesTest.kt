package com.melanoxy.noteelus.capture

import com.melanoxy.noteelus.feature.capture.data.ActiveBrowserTab
import com.melanoxy.noteelus.feature.capture.data.BgraFrame
import com.melanoxy.noteelus.feature.capture.data.CaptureAudioSource
import com.melanoxy.noteelus.feature.capture.data.CaptureVideoFormat
import com.melanoxy.noteelus.feature.capture.data.CaptureVideoQuality
import com.melanoxy.noteelus.feature.capture.data.CaptureWindowInfo
import com.melanoxy.noteelus.feature.capture.data.DesktopCapturePlatform
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureSettings
import com.melanoxy.noteelus.feature.capture.data.DesktopTrayController
import com.melanoxy.noteelus.feature.capture.data.DesktopVideoCaptureService
import com.melanoxy.noteelus.feature.capture.data.FrontmostAppInfo
import com.melanoxy.noteelus.feature.capture.data.TrayAnchorRect
import com.melanoxy.noteelus.feature.capture.data.TrayEventAction
import com.melanoxy.noteelus.feature.capture.data.VideoRecordingOptions
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.NoteeManagerImpl
import com.melanoxy.noteelus.feature.capture.ui.RegionSelectionResult
import com.melanoxy.noteelus.ui.screens.settings.PrecomputedSettingsIndex
import com.melanoxy.noteelus.ui.screens.settings.SettingsSearchEntry
import com.melanoxy.noteelus.ui.screens.settings.SettingsSection
import com.melanoxy.noteelus.feature.shell.window.requestSettingsAtCaptureUnlessLocked
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class VideoOptionsRecordingPlatform : DesktopCapturePlatform {
    var lastOptions: VideoRecordingOptions? = null
    val cameraHiddenCalls = mutableListOf<Pair<Long, Boolean>>()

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
    override fun getTrayAnchorRect(): TrayAnchorRect? = null
    override fun destroyTray() = Unit
    override fun getClipboardSequenceNumber(): Long = 0L
    override fun isClipboardConcealed(): Boolean = false
    override fun getFrontmostAppInfo(): FrontmostAppInfo? = null
    override fun listWindows(): List<CaptureWindowInfo> = emptyList()
    override fun captureRectToPng(x: Double, y: Double, w: Double, h: Double, windowId: Long, outPngPath: String) =
        Result.success(Unit)
    override fun captureRectBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = null
    override fun ocrPng(pngPath: String) = Result.success("")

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
        outputMp4Path,
        x,
        y,
        w,
        h,
        windowId,
        VideoRecordingOptions(fps = fps, captureMic = captureMic, captureSystemAudio = captureSystemAudio),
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
        lastOptions = options
        return Result.success(42L)
    }

    override fun pauseVideoRecording(handle: Long) = Unit
    override fun resumeVideoRecording(handle: Long) = Unit
    override fun setVideoMicMuted(handle: Long, muted: Boolean) = Unit
    override fun setVideoCameraHidden(handle: Long, hidden: Boolean) {
        cameraHiddenCalls += handle to hidden
    }
    override fun stopVideoRecording(handle: Long) = Result.success(Unit)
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
    ) = Result.success<String?>(null)
}

class DesktopCaptureSettingsFeaturesTest {

    @Test
    fun newCaptureSettingsDefaultValuesAndRoundTrip() {
        val store = InMemoryDeviceSettings()
        val settings = DesktopCaptureSettings(store, isMacOs = true)

        assertFalse(settings.showCrosshair)
        assertEquals(CaptureVideoQuality.HIGH, settings.videoQuality)
        assertEquals(30, settings.videoFps)
        assertFalse(settings.captureClicks)
        assertFalse(settings.captureKeystrokes)
        assertFalse(settings.recordCamera)

        val initialSnapshot = settings.toSnapshot(clipboardCount = 0, availableNotes = emptyList())
        assertFalse(initialSnapshot.showCrosshair)
        assertEquals(CaptureVideoQuality.HIGH, initialSnapshot.videoQuality)
        assertFalse(initialSnapshot.captureClicks)
        assertFalse(initialSnapshot.captureKeystrokes)
        assertFalse(initialSnapshot.recordCamera)

        settings.showCrosshair = true
        settings.videoQuality = CaptureVideoQuality.LOW
        settings.videoFps = 60
        settings.captureClicks = true
        settings.captureKeystrokes = true
        settings.recordCamera = true

        val reloaded = DesktopCaptureSettings(store, isMacOs = true)
        assertTrue(reloaded.showCrosshair)
        assertEquals(CaptureVideoQuality.LOW, reloaded.videoQuality)
        assertEquals(60, reloaded.videoFps)
        assertTrue(reloaded.captureClicks)
        assertTrue(reloaded.captureKeystrokes)
        assertTrue(reloaded.recordCamera)

        val updatedSnapshot = reloaded.toSnapshot(clipboardCount = 0, availableNotes = emptyList())
        assertTrue(updatedSnapshot.showCrosshair)
        assertEquals(CaptureVideoQuality.LOW, updatedSnapshot.videoQuality)
        assertEquals(60, updatedSnapshot.videoFps)
        assertTrue(updatedSnapshot.captureClicks)
        assertTrue(updatedSnapshot.captureKeystrokes)
        assertTrue(updatedSnapshot.recordCamera)
    }

    @Test
    fun captureVideoQualityFromWireHandlesUnknownValues() {
        assertEquals(CaptureVideoQuality.LOW, CaptureVideoQuality.fromWire("low"))
        assertEquals(CaptureVideoQuality.MEDIUM, CaptureVideoQuality.fromWire("MEDIUM"))
        assertEquals(CaptureVideoQuality.HIGH, CaptureVideoQuality.fromWire("high"))
        assertEquals(CaptureVideoQuality.HIGH, CaptureVideoQuality.fromWire(null))
        assertEquals(CaptureVideoQuality.HIGH, CaptureVideoQuality.fromWire("unknown"))
    }

    @Test
    fun noteeManagerRequestSettingsAtCaptureSetsFlagAndEmitsEvent() = runBlocking {
        val manager = NoteeManagerImpl()
        var emitted = false
        val collector = launch {
            emitted = withTimeoutOrNull(500L) {
                manager.settingsRequestedSharedFlow.first()
                true
            } ?: false
        }
        // Let collector subscribe before emitting
        kotlinx.coroutines.yield()

        assertFalse(manager.captureSectionRequestedStateFlow.value)
        manager.requestSettingsAtCapture()
        assertTrue(manager.captureSectionRequestedStateFlow.value)
        collector.join()
        assertTrue(emitted)

        manager.captureSectionShown()
        assertFalse(manager.captureSectionRequestedStateFlow.value)
    }

    @Test
    fun requestSettingsAtCaptureUnlessLockedRespectsLockState() {
        val manager = NoteeManagerImpl()
        val unlockedLock: AppLock? = null
        requestSettingsAtCaptureUnlessLocked(unlockedLock, manager)
        assertTrue(manager.captureSectionRequestedStateFlow.value)
    }

    @Test
    fun settingsSearchIndexFindsNewCaptureEntries() {
        val entries = listOf(
            SettingsSearchEntry(
                "cap_crosshair",
                SettingsSection.CAPTURE,
                "Show full-screen crosshair",
                "",
                "Capture",
                "crosshair réticule guides alignment lines",
            ),
            SettingsSearchEntry(
                "cap_video_quality",
                SettingsSection.CAPTURE,
                "Video quality · Frame rate",
                "",
                "Capture",
                "quality resolution fps 60fps 30fps bitrate qualité",
            ),
            SettingsSearchEntry(
                "cap_video_clicks",
                SettingsSection.CAPTURE,
                "Capture clicks",
                "",
                "Capture",
                "clicks mouse ripple clics souris",
            ),
            SettingsSearchEntry(
                "cap_video_keystrokes",
                SettingsSection.CAPTURE,
                "Capture keystrokes",
                "",
                "Capture",
                "keystrokes keyboard keys touches raccourcis",
            ),
            SettingsSearchEntry(
                "cap_video_camera",
                SettingsSection.CAPTURE,
                "Record camera",
                "",
                "Capture",
                "camera webcam pip bubble visage caméra",
            ),
        )
        val index = PrecomputedSettingsIndex(entries)
        for (query in listOf("crosshair", "réticule", "quality", "clicks", "keystrokes", "camera")) {
            val hits = index.search(query)
            assertTrue(hits.isNotEmpty(), "Expected search hit for '$query'")
            assertEquals(SettingsSection.CAPTURE, hits.first().entry.section, "Expected CAPTURE section for '$query'")
        }
    }

    @Test
    fun videoCaptureServiceForwardsOptionsAndTogglesCameraHidden() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val platform = VideoOptionsRecordingPlatform()
            val tray = DesktopTrayController(platform, isMacOs = true)
            val service = DesktopVideoCaptureService(platform, tray, scope)

            val selection = RegionSelectionResult(
                x = 100.0,
                y = 100.0,
                width = 640.0,
                height = 360.0,
                videoFormat = CaptureVideoFormat.MP4,
                audioSource = CaptureAudioSource.MICROPHONE,
            )
            var errorMessage: String? = null
            val started = service.start(
                selection = selection,
                fps = 60,
                quality = CaptureVideoQuality.MEDIUM,
                captureClicks = true,
                captureKeystrokes = true,
                recordCamera = true,
                onError = { errorMessage = it },
            )
            assertTrue(started, "Expected recording to start, error=$errorMessage")
            val opts = assertNotNull(platform.lastOptions)
            assertEquals(60, opts.fps)
            assertEquals(CaptureVideoQuality.MEDIUM, opts.quality)
            assertTrue(opts.captureMic)
            assertFalse(opts.captureSystemAudio)
            assertTrue(opts.captureClicks)
            assertTrue(opts.captureKeystrokes)
            assertTrue(opts.recordCamera)
            assertTrue(service.state.value.hasCamera)
            assertFalse(service.state.value.isCameraHidden)

            service.toggleCameraHidden()
            assertTrue(service.state.value.isCameraHidden)
            assertEquals(listOf(42L to true), platform.cameraHiddenCalls)

            service.toggleCameraHidden()
            assertFalse(service.state.value.isCameraHidden)
            assertEquals(listOf(42L to true, 42L to false), platform.cameraHiddenCalls)

            service.cancel()
        } finally {
            scope.cancel()
        }
    }
}
