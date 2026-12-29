package com.melanoxy.noteelus.feature.capture.data

import com.melanoxy.noteelus.feature.capture.ui.CaptureOverlayPurpose
import com.melanoxy.noteelus.feature.capture.ui.RegionSelectionResult
import kotlinx.serialization.Serializable
import java.awt.GraphicsEnvironment
import java.awt.Rectangle

@Serializable
data class CaptureWindowInfo(
    val id: Long,
    val owner: String,
    val title: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
) {
    val rect: Rectangle get() = Rectangle(x, y, w, h)
}

data class TrayAnchorRect(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)

data class FrontmostAppInfo(
    val name: String,
    val identifier: String,
)

data class ActiveBrowserTab(
    val url: String,
    val title: String,
)

enum class TrayEventAction(val code: Int) {
    TOGGLE_POPOVER(1),
    OPEN_APP(2),
    OPEN_SETTINGS(3),
    QUIT_APP(4);

    companion object {
        fun fromCode(code: Int): TrayEventAction =
            entries.firstOrNull { it.code == code } ?: TOGGLE_POPOVER
    }
}

data class VideoRecordingOptions(
    val fps: Int = 30,
    val quality: CaptureVideoQuality = CaptureVideoQuality.HIGH,
    val captureMic: Boolean = false,
    val captureSystemAudio: Boolean = false,
    val captureClicks: Boolean = false,
    val captureKeystrokes: Boolean = false,
    val recordCamera: Boolean = false,
    val startPaused: Boolean = false,
)

interface DesktopCapturePlatform {
    val isSupported: Boolean
    fun hasScreenCapturePermission(): Boolean = true
    fun requestScreenCapturePermission(): Boolean = true
    fun requestCameraPermission() {}

    fun createTray(
        normalIconPath: String,
        recordingIconPath: String,
        openLabel: String,
        settingsLabel: String,
        quitLabel: String,
        onAction: (TrayEventAction) -> Unit,
    ): Boolean

    fun setTrayRecording(recording: Boolean)
    fun getTrayAnchorRect(): TrayAnchorRect?
    fun destroyTray()
    fun setDockVisible(visible: Boolean) {}

    val hasClipboardSequenceNumber: Boolean get() = true
    fun getClipboardSequenceNumber(): Long
    fun isClipboardConcealed(): Boolean
    fun copyPngToClipboard(pngBytes: ByteArray): Boolean = false
    fun getFrontmostAppInfo(): FrontmostAppInfo?

    fun isAppFrontmost(): Boolean = true
    fun rememberPreviousFrontApp() {}
    fun beginBackgroundCapture() {}
    fun reactivatePreviousFrontApp() {}
    fun endBackgroundCapture(restorePreviousApp: Boolean = true) {}
    fun endBackgroundCaptureForExternalApp() {}
    fun configureOverlayWindow(windowTitle: String, isScreenOverlay: Boolean) {}
    fun setOverlayModalChildActive(windowTitle: String, active: Boolean) {}
    fun configureScreenOverlayWindow(windowTitle: String, x: Double, y: Double, width: Double, height: Double) {
        configureOverlayWindow(windowTitle, isScreenOverlay = true)
    }
    fun registerOutsideClickDismiss(ownerWindowTitle: String, onOutsideClick: () -> Unit): () -> Unit = {}
    fun initKeyboardLayoutListener(onChanged: () -> Unit) = Unit
    fun macVirtualKeyCodeForAscii(asciiUpper: Int): Int? = null

    fun listWindows(): List<CaptureWindowInfo>
    fun captureRectToPng(x: Double, y: Double, w: Double, h: Double, windowId: Long, outPngPath: String): Result<Unit>
    fun captureRectBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame?
    fun captureRectBestBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = captureRectBgra(x, y, w, h)

    fun ocrPng(pngPath: String): Result<String>

    fun startVideoRecording(
        outputMp4Path: String,
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        windowId: Long,
        fps: Int,
        captureMic: Boolean,
        captureSystemAudio: Boolean,
    ): Result<Long>

    fun startVideoRecording(
        outputMp4Path: String,
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        windowId: Long,
        options: VideoRecordingOptions,
    ): Result<Long> = startVideoRecording(
        outputMp4Path = outputMp4Path,
        x = x,
        y = y,
        w = w,
        h = h,
        windowId = windowId,
        fps = options.fps,
        captureMic = options.captureMic,
        captureSystemAudio = options.captureSystemAudio,
    )

    fun pauseVideoRecording(handle: Long)
    fun resumeVideoRecording(handle: Long)
    fun setVideoMicMuted(handle: Long, muted: Boolean)
    fun setVideoCameraHidden(handle: Long, hidden: Boolean) {}
    fun stopVideoRecording(handle: Long): Result<Unit>

    fun getActiveBrowserTab(): ActiveBrowserTab?
    fun captureWebclipSnapshot(
        url: String,
        viewportW: Int,
        viewportH: Int,
        scrollY: Int,
        cropL: Double,
        cropT: Double,
        cropW: Double,
        cropH: Double,
        outPngPath: String,
    ): Result<String?>

    val supportsNativeRegionSelector: Boolean get() = false
    val supportsPausedVideoStart: Boolean get() = false
    fun warmupOcr() {}
    fun startNativeRegionSelector(
        request: NativeSelectorRequest,
        onResult: (NativeSelectorOutcome) -> Unit,
    ): Boolean = false
    fun cancelNativeRegionSelector() {}
}

data class NativeSelectorRequest(
    val purpose: CaptureOverlayPurpose,
    val freezeScreen: Boolean,
    val showCrosshair: Boolean = false,
    val initialVideoFormat: CaptureVideoFormat,
    val initialAudioSource: CaptureAudioSource,
    val dismissWindowTitle: String? = null,
    val dismissDelayMs: Int = 0,
)

sealed class NativeSelectorOutcome {
    data object Cancelled : NativeSelectorOutcome()
    data class Error(val message: String) : NativeSelectorOutcome()
    data class Selected(
        val selection: RegionSelectionResult,
        val pngBytes: ByteArray? = null,
        val imageWidth: Int = 0,
        val imageHeight: Int = 0,
        val ocrText: String? = null,
    ) : NativeSelectorOutcome()
}

class BgraFrame(
    val width: Int,
    val height: Int,
    val bgra: ByteArray,
)

object DesktopCapturePlatformFactory {
    fun create(): DesktopCapturePlatform {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") {
            return NoOpDesktopCapturePlatform
        }
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            "mac" in os -> MacCapturePlatform()
            "win" in os -> WindowsCapturePlatform()
            else -> LinuxCapturePlatform()
        }
    }
}

object NoOpDesktopCapturePlatform : DesktopCapturePlatform {
    override val isSupported: Boolean = false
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
    override fun captureRectToPng(x: Double, y: Double, w: Double, h: Double, windowId: Long, outPngPath: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Capture unavailable"))
    override fun captureRectBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = null
    override fun ocrPng(pngPath: String): Result<String> = Result.failure(UnsupportedOperationException("OCR unavailable"))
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
    ): Result<Long> = Result.failure(UnsupportedOperationException("Video capture unavailable"))
    override fun pauseVideoRecording(handle: Long) = Unit
    override fun resumeVideoRecording(handle: Long) = Unit
    override fun setVideoMicMuted(handle: Long, muted: Boolean) = Unit
    override fun stopVideoRecording(handle: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException("Video capture unavailable"))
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
    ): Result<String?> = Result.failure(UnsupportedOperationException("Webclip snapshot unavailable"))
}

internal fun copyPngToSystemClipboard(
    platform: DesktopCapturePlatform,
    pngBytes: ByteArray,
): Boolean {
    if (pngBytes.isEmpty()) return false
    if (runCatching { platform.copyPngToClipboard(pngBytes) }.getOrDefault(false)) {
        return true
    }
    val decoded = runCatching { javax.imageio.ImageIO.read(pngBytes.inputStream()) }.getOrNull() ?: return false
    val imgType = if (decoded.colorModel.hasAlpha()) java.awt.image.BufferedImage.TYPE_INT_ARGB
    else java.awt.image.BufferedImage.TYPE_INT_RGB
    val normalized = if (decoded.type == imgType) {
        decoded
    } else {
        java.awt.image.BufferedImage(decoded.width.coerceAtLeast(1), decoded.height.coerceAtLeast(1), imgType).also { out ->
            val g = out.createGraphics()
            g.drawImage(decoded, 0, 0, null)
            g.dispose()
        }
    }
    return runCatching {
        java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(
            object : java.awt.datatransfer.Transferable {
                override fun getTransferDataFlavors() = arrayOf(java.awt.datatransfer.DataFlavor.imageFlavor)
                override fun isDataFlavorSupported(flavor: java.awt.datatransfer.DataFlavor) =
                    flavor == java.awt.datatransfer.DataFlavor.imageFlavor
                override fun getTransferData(flavor: java.awt.datatransfer.DataFlavor): Any =
                    if (flavor == java.awt.datatransfer.DataFlavor.imageFlavor) normalized
                    else throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
            },
            null,
        )
    }.isSuccess
}
