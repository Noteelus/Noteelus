package com.melanoxy.noteelus.feature.capture

import com.melanoxy.noteelus.feature.capture.data.ActiveBrowserTab
import com.melanoxy.noteelus.feature.capture.data.BackgroundCaptureSessionController
import com.melanoxy.noteelus.feature.capture.data.BgraFrame
import com.melanoxy.noteelus.feature.capture.data.CaptureWindowInfo
import com.melanoxy.noteelus.feature.capture.data.DesktopCapturePlatform
import com.melanoxy.noteelus.feature.capture.data.FrontmostAppInfo
import com.melanoxy.noteelus.feature.capture.data.TrayAnchorRect
import com.melanoxy.noteelus.feature.capture.data.TrayEventAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class RecordingCapturePlatform(
    var appFrontmost: Boolean = false,
) : DesktopCapturePlatform {
    val events = mutableListOf<String>()

    override val isSupported: Boolean = true
    override fun createTray(
        normalIconPath: String,
        recordingIconPath: String,
        openLabel: String,
        settingsLabel: String,
        quitLabel: String,
        onAction: (TrayEventAction) -> Unit,
    ): Boolean = true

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
    ) = Result.success(1L)

    override fun pauseVideoRecording(handle: Long) = Unit
    override fun resumeVideoRecording(handle: Long) = Unit
    override fun setVideoMicMuted(handle: Long, muted: Boolean) = Unit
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

    override fun isAppFrontmost(): Boolean {
        events += "isAppFrontmost:$appFrontmost"
        return appFrontmost
    }

    override fun rememberPreviousFrontApp() {
        events += "rememberPrev"
    }

    override fun beginBackgroundCapture() {
        events += "beginBg"
    }

    override fun reactivatePreviousFrontApp() {
        events += "reactivatePrev"
    }

    override fun endBackgroundCapture(restorePreviousApp: Boolean) {
        events += "endBg:$restorePreviousApp"
    }

    override fun endBackgroundCaptureForExternalApp() {
        events += "endBgExternal"
    }
}

class BackgroundCaptureSessionControllerTest {

    @Test
    fun trayMenuCaptureHidesWindowOnOpenReactivatesPrevAppOnCaptureAndRestoresAfterHudDismiss() {
        val platform = RecordingCapturePlatform(appFrontmost = false)
        val session = BackgroundCaptureSessionController(platform)

        session.onPopoverOpening()
        assertTrue(session.hasActiveSession)
        assertEquals(listOf("isAppFrontmost:false", "rememberPrev", "beginBg"), platform.events)

        // Clicking screenshot inside tray popover may activate Noteelus before onClick runs
        platform.appFrontmost = true
        session.onCaptureOverlayLaunching()
        assertTrue(session.hasActiveSession)
        assertEquals(
            listOf("isAppFrontmost:false", "rememberPrev", "beginBg", "reactivatePrev"),
            platform.events,
        )

        // Region captured, HUD still open -> stays active
        session.onOverlaysIdle(hasAnyActiveOverlay = true)
        assertTrue(session.hasActiveSession)
        assertEquals(
            listOf("isAppFrontmost:false", "rememberPrev", "beginBg", "reactivatePrev"),
            platform.events,
        )

        // HUD dismissed -> restores hidden window and reactivates previous app
        session.onOverlaysIdle(hasAnyActiveOverlay = false)
        assertFalse(session.hasActiveSession)
        assertEquals(
            listOf("isAppFrontmost:false", "rememberPrev", "beginBg", "reactivatePrev", "endBg:true"),
            platform.events,
        )
    }

    @Test
    fun trayMenuOutsideDismissEndsSessionAndRestoresPreviousApp() {
        val platform = RecordingCapturePlatform(appFrontmost = false)
        val session = BackgroundCaptureSessionController(platform)

        session.onPopoverOpening()
        assertTrue(session.hasActiveSession)

        session.onPopoverDismissed(hasOtherActiveOverlays = false)
        assertFalse(session.hasActiveSession)
        assertEquals(
            listOf("isAppFrontmost:false", "rememberPrev", "beginBg", "endBg:true"),
            platform.events,
        )
    }

    @Test
    fun openingMainWindowFromTrayEndsSessionWithoutRestoringPreviousApp() {
        val platform = RecordingCapturePlatform(appFrontmost = false)
        val session = BackgroundCaptureSessionController(platform)

        session.onPopoverOpening()
        assertTrue(session.hasActiveSession)

        session.onOpenMainWindow()
        assertFalse(session.hasActiveSession)
        assertEquals(
            listOf("isAppFrontmost:false", "rememberPrev", "beginBg", "endBg:false"),
            platform.events,
        )
    }

    @Test
    fun openingTrayWhileFrontmostDoesNotBeginOrReactivate() {
        val platform = RecordingCapturePlatform(appFrontmost = true)
        val session = BackgroundCaptureSessionController(platform)

        session.onPopoverOpening()
        assertFalse(session.hasActiveSession)

        session.onCaptureOverlayLaunching()
        assertFalse(session.hasActiveSession)

        session.onOverlaysIdle(hasAnyActiveOverlay = false)
        assertFalse(session.hasActiveSession)

        assertEquals(listOf("isAppFrontmost:true", "isAppFrontmost:true"), platform.events)
    }

    @Test
    fun openMainWindowAlwaysNotifiesPlatformEndBgFalseEvenWhenInactive() {
        val platform = RecordingCapturePlatform(appFrontmost = false)
        val session = BackgroundCaptureSessionController(platform)

        assertFalse(session.hasActiveSession)
        session.onOpenMainWindow()
        assertFalse(session.hasActiveSession)
        assertEquals(listOf("endBg:false"), platform.events)
    }

    @Test
    fun hotkeyCaptureFromBackgroundStartsSessionReactivatesAndRestoresOnEsc() {
        val platform = RecordingCapturePlatform(appFrontmost = false)
        val session = BackgroundCaptureSessionController(platform)

        session.onCaptureOverlayLaunching()
        assertTrue(session.hasActiveSession)
        assertEquals(
            listOf("isAppFrontmost:false", "rememberPrev", "beginBg", "reactivatePrev"),
            platform.events,
        )

        session.onOverlaysIdle(hasAnyActiveOverlay = false)
        assertFalse(session.hasActiveSession)
        assertEquals(
            listOf("isAppFrontmost:false", "rememberPrev", "beginBg", "reactivatePrev", "endBg:true"),
            platform.events,
        )
    }

    @Test
    fun endForExternalAppEndsBackgroundSessionWithoutOpeningMainWindowOrRestoringTwice() {
        val platform = RecordingCapturePlatform(appFrontmost = false)
        val session = BackgroundCaptureSessionController(platform)

        session.onPopoverOpening()
        assertTrue(session.hasActiveSession)

        session.endForExternalApp()
        assertFalse(session.hasActiveSession)
        assertEquals(
            listOf("isAppFrontmost:false", "rememberPrev", "beginBg", "endBgExternal"),
            platform.events,
        )

        session.onPopoverDismissed(hasOtherActiveOverlays = false)
        assertFalse(session.hasActiveSession)
        assertEquals(
            listOf("isAppFrontmost:false", "rememberPrev", "beginBg", "endBgExternal"),
            platform.events,
        )
    }

    @Test
    fun endForExternalAppWhenInactiveIsNoOp() {
        val platform = RecordingCapturePlatform(appFrontmost = true)
        val session = BackgroundCaptureSessionController(platform)

        session.onPopoverOpening()
        assertFalse(session.hasActiveSession)

        session.endForExternalApp()
        assertFalse(session.hasActiveSession)
        assertEquals(listOf("isAppFrontmost:true"), platform.events)
    }
}
