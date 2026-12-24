package com.melanoxy.noteelus.feature.capture.data

/**
 * Coordinates the native background-capture session so opening the tray menu or
 * launching capture overlays while another app is active never raises Noteelus's
 * main window or steals Space focus.
 */
internal class BackgroundCaptureSessionController(
    private val platform: DesktopCapturePlatform,
) {
    @Volatile
    private var popoverOpenedFromBackground: Boolean = false

    @Volatile
    private var isActive: Boolean = false

    val hasActiveSession: Boolean
        get() = isActive

    private fun ensureActive() {
        if (!isActive) {
            platform.rememberPreviousFrontApp()
            platform.beginBackgroundCapture()
            isActive = true
        }
    }

    fun onPopoverOpening() {
        val fromBackground = !platform.isAppFrontmost()
        popoverOpenedFromBackground = fromBackground
        if (fromBackground) {
            ensureActive()
        }
    }

    fun onPopoverDismissed(hasOtherActiveOverlays: Boolean) {
        popoverOpenedFromBackground = false
        if (!hasOtherActiveOverlays) {
            end(restorePreviousApp = true)
        }
    }

    fun onCaptureOverlayLaunching() {
        val fromBackground = popoverOpenedFromBackground || isActive || !platform.isAppFrontmost()
        popoverOpenedFromBackground = false
        if (fromBackground) {
            ensureActive()
            platform.reactivatePreviousFrontApp()
        }
    }

    fun onAuxiliaryOverlayOpening() {
        val fromBackground = popoverOpenedFromBackground || isActive || !platform.isAppFrontmost()
        popoverOpenedFromBackground = false
        if (fromBackground) {
            ensureActive()
        }
    }

    fun onOverlaysIdle(hasAnyActiveOverlay: Boolean) {
        if (!hasAnyActiveOverlay) {
            end(restorePreviousApp = true)
        }
    }

    fun onOpenMainWindow() {
        popoverOpenedFromBackground = false
        isActive = false
        platform.endBackgroundCapture(restorePreviousApp = false)
    }

    fun end(restorePreviousApp: Boolean) {
        popoverOpenedFromBackground = false
        if (isActive) {
            isActive = false
            platform.endBackgroundCapture(restorePreviousApp)
        }
    }

    fun endForExternalApp() {
        popoverOpenedFromBackground = false
        if (isActive) {
            isActive = false
            platform.endBackgroundCaptureForExternalApp()
        }
    }
}
