package com.melanoxy.noteelus.data.capture

import com.melanoxy.noteelus.ui.capture.CaptureOverlayPurpose
import com.melanoxy.noteelus.ui.capture.RegionSelectionResult
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.DoubleByReference
import com.sun.jna.ptr.IntByReference
import kotlinx.serialization.json.Json
import java.awt.Rectangle
import java.io.File
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.swing.SwingUtilities

private const val MAC_CAPTURE_RESOURCE_PATH = "macos/libnoteelus_capture.dylib"

internal interface NoteelusCaptureLib : Library {
    fun interface TrayCallback : Callback {
        fun invoke(action: Int)
    }

    fun interface VoidCallback : Callback {
        fun invoke()
    }

    fun interface NotifClickCallback : Callback {
        fun invoke(payloadJsonUtf8: String?)
    }

    fun interface SelectorResultCallback : Callback {
        fun invoke(
            status: Int,
            x: Double,
            y: Double,
            w: Double,
            h: Double,
            windowId: Int,
            videoFormat: Int,
            audioSource: Int,
            dispX: Double,
            dispY: Double,
            dispW: Double,
            dispH: Double,
            pngBytes: Pointer?,
            pngLen: Int,
            imgW: Int,
            imgH: Int,
            ocrTextUtf8: String?,
            errUtf8: String?,
        )
    }

    fun ncap_available(): Int
    fun ncap_has_screen_permission(): Int
    fun ncap_request_screen_permission(): Int
    fun ncap_request_camera_permission()

    fun ncap_tray_create(
        iconPngPath: String,
        recIconPngPath: String,
        openLabel: String,
        settingsLabel: String,
        quitLabel: String,
        cb: TrayCallback,
    ): Int

    fun ncap_tray_set_recording(recording: Int)
    fun ncap_tray_get_anchor_rect(
        outX: DoubleByReference,
        outY: DoubleByReference,
        outW: DoubleByReference,
        outH: DoubleByReference,
    ): Int

    fun ncap_tray_destroy()
    fun ncap_set_dock_visible(visible: Int)

    fun ncap_pasteboard_change_count(): Long
    fun ncap_pasteboard_is_concealed(): Int
    fun ncap_pasteboard_set_png(pngBytes: ByteArray, len: Int): Int
    fun ncap_frontmost_app_info(
        outName: ByteArray,
        nameLen: Int,
        outBundleId: ByteArray,
        bundleLen: Int,
    ): Int

    fun ncap_is_app_frontmost(): Int
    fun ncap_remember_prev_front_app()
    fun ncap_begin_background_capture()
    fun ncap_reactivate_prev_front_app()
    fun ncap_end_background_capture(restorePrevApp: Int)
    fun ncap_configure_overlay_window(windowTitleUtf8: String, levelKind: Int)
    fun ncap_configure_screen_overlay_window(windowTitleUtf8: String, x: Double, y: Double, w: Double, h: Double)
    fun ncap_start_outside_click_monitor(ownerTitleUtf8: String, cb: VoidCallback)
    fun ncap_stop_outside_click_monitor()

    fun ncap_list_windows(outJson: ByteArray, outCap: Int): Int

    fun ncap_capture_rect_png(
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        windowId: Int,
        outPngPath: String,
        errBuf: ByteArray,
        errLen: Int,
    ): Int

    fun ncap_capture_rect_bgra(
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        outBgra: ByteArray,
        outCap: Int,
        outW: IntByReference,
        outH: IntByReference,
    ): Int

    fun ncap_capture_rect_bgra_alloc(
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        bestResolution: Int,
        outW: IntByReference,
        outH: IntByReference,
        outByteLen: IntByReference,
    ): Pointer?

    fun ncap_free_buffer(ptr: Pointer?)

    fun ncap_ocr_warmup()

    fun ncap_ocr_png(
        pngPath: String,
        outUtf8: ByteArray,
        outCap: Int,
        errBuf: ByteArray,
        errLen: Int,
    ): Int

    fun ncap_selector_start(
        purpose: Int,
        freezeScreen: Int,
        showCrosshair: Int,
        initialVideoFormat: Int,
        initialAudioSource: Int,
        dismissTitleUtf8: String?,
        dismissDelayMs: Int,
        cb: SelectorResultCallback,
    ): Int

    fun ncap_selector_cancel()

    fun ncap_rec_start(
        outMp4Path: String,
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        windowId: Int,
        fps: Int,
        captureMic: Int,
        captureSystemAudio: Int,
        videoQuality: Int,
        captureClicks: Int,
        captureKeystrokes: Int,
        recordCamera: Int,
        startPaused: Int,
        errBuf: ByteArray,
        errLen: Int,
    ): Long

    fun ncap_rec_pause(handle: Long)
    fun ncap_rec_resume(handle: Long)
    fun ncap_rec_set_mic_muted(handle: Long, muted: Int)
    fun ncap_rec_set_camera_hidden(handle: Long, hidden: Int)
    fun ncap_rec_stop(handle: Long, errBuf: ByteArray, errLen: Int): Int

    fun ncap_active_browser_tab(
        outUrl: ByteArray,
        urlCap: Int,
        outTitle: ByteArray,
        titleCap: Int,
    ): Int

    fun ncap_webclip_snapshot(
        urlUtf8: String,
        vw: Int,
        vh: Int,
        scrollY: Int,
        cropL: Double,
        cropT: Double,
        cropW: Double,
        cropH: Double,
        outPngPath: String,
        outTitle: ByteArray,
        titleCap: Int,
        errBuf: ByteArray,
        errLen: Int,
    ): Int

    fun ncap_init_keyboard_layout(onChanged: VoidCallback?)
    fun ncap_mac_vk_for_ascii(asciiUpper: Int): Int

    fun ncap_install_login_launch_observer()
    fun ncap_login_item_available(): Int
    fun ncap_login_item_is_enabled(): Int
    fun ncap_login_item_set_enabled(enabled: Int, errBuf: ByteArray, errLen: Int): Int
    fun ncap_was_launched_as_login_item(): Int

    fun ncap_notif_available(): Int
    fun ncap_notif_install(cb: NotifClickCallback?)
    fun ncap_notif_auth_status(): Int
    fun ncap_notif_request_auth()
    fun ncap_notif_deliver(
        identifierUtf8: String,
        titleUtf8: String,
        subtitleUtf8: String,
        bodyUtf8: String,
        threadIdUtf8: String,
        payloadJsonUtf8: String,
        playSound: Int,
        delaySeconds: Double,
    ): Int
    fun ncap_notif_remove_pending_ids(idsNewlineUtf8: String)
    fun ncap_notif_remove_pending_with_prefix(prefixUtf8: String)
    fun ncap_notif_sync_scheduled(prefixUtf8: String, itemsJsonUtf8: String): Int
}

internal object MacCaptureNativeLoader {
    val lib: NoteelusCaptureLib? by lazy {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if ("mac" !in os) return@lazy null
        runCatching {
            val stream = MacCapturePlatform::class.java.classLoader.getResourceAsStream(MAC_CAPTURE_RESOURCE_PATH)
                ?: return@runCatching null
            val bytes = stream.use { it.readBytes() }
            if (bytes.isEmpty()) return@runCatching null
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val hash = digest.take(8).joinToString("") { "%02x".format(it) }
            val tempDir = File(System.getProperty("java.io.tmpdir"))
            val outFile = File(tempDir, "noteelus-capture-$hash.dylib")
            if (!outFile.exists() || outFile.length() != bytes.size.toLong()) {
                val staging = File(tempDir, "noteelus-capture-$hash-${ProcessHandle.current().pid()}.tmp")
                staging.writeBytes(bytes)
                if (!staging.renameTo(outFile)) {
                    if (!outFile.exists()) outFile.writeBytes(bytes)
                    staging.delete()
                }
            }
            runCatching { CaptureTempCleanup.pruneStaleTempArtifacts(tempDir, "noteelus-capture-", outFile.name) }
            val loaded = Native.load(outFile.absolutePath, NoteelusCaptureLib::class.java)
            if (loaded.ncap_available() == 1) loaded else null
        }.getOrNull()
    }
}

object MacLoginItemNative {
    fun installLoginLaunchObserver() {
        MacCaptureNativeLoader.lib?.ncap_install_login_launch_observer()
    }

    fun isAvailable(): Boolean =
        MacCaptureNativeLoader.lib?.ncap_login_item_available() == 1

    fun isEnabled(): Boolean =
        MacCaptureNativeLoader.lib?.ncap_login_item_is_enabled() == 1

    fun setEnabled(enabled: Boolean): Boolean {
        val native = MacCaptureNativeLoader.lib ?: return false
        val err = ByteArray(512)
        val ok = native.ncap_login_item_set_enabled(if (enabled) 1 else 0, err, err.size) == 1
        if (!ok) {
            val end = err.indexOf(0).let { if (it < 0) err.size else it }
            val msg = String(err, 0, end, Charsets.UTF_8).trim()
            if (msg.isNotEmpty()) {
                System.err.println("Noteelus SMAppService(enabled=$enabled): $msg")
            }
        }
        return ok
    }

    fun wasLaunchedAsLoginItem(): Boolean =
        MacCaptureNativeLoader.lib?.ncap_was_launched_as_login_item() == 1
}

class MacCapturePlatform : DesktopCapturePlatform {
    private val lib: NoteelusCaptureLib? get() = MacCaptureNativeLoader.lib
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var keepCallback: NoteelusCaptureLib.TrayCallback? = null

    @Volatile
    private var keepOutsideClickCallback: NoteelusCaptureLib.VoidCallback? = null
    private val outsideClickToken = AtomicLong(0L)

    @Volatile
    private var keepKeyboardLayoutCallback: NoteelusCaptureLib.VoidCallback? = null

    private val activeSelectorCallbacks: MutableSet<NoteelusCaptureLib.SelectorResultCallback> =
        Collections.newSetFromMap(ConcurrentHashMap())

    private val retainedCallbacks = ConcurrentHashMap<Long, Any>()
    private val retainedCallbackSeq = AtomicLong(0L)
    private val callbackRetentionExecutor: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "Noteelus-MacCallbackRetention").apply { isDaemon = true }
        }
    }

    private fun retainBriefly(callback: Any?, delayMs: Long = 1_000L) {
        if (callback == null) return
        val id = retainedCallbackSeq.incrementAndGet()
        retainedCallbacks[id] = callback
        runCatching {
            callbackRetentionExecutor.schedule(
                { retainedCallbacks.remove(id) },
                delayMs,
                TimeUnit.MILLISECONDS,
            )
        }.onFailure {
            retainedCallbacks.remove(id)
        }
    }

    private val bgraLock = Any()

    @Volatile
    private var reusableBgraBuf = ByteArray(1920 * 1080 * 4)

    override val isSupported: Boolean get() = lib != null
    override val supportsNativeRegionSelector: Boolean get() = lib != null
    override val supportsPausedVideoStart: Boolean get() = lib != null

    override fun hasScreenCapturePermission(): Boolean =
        lib?.ncap_has_screen_permission() == 1

    override fun requestScreenCapturePermission(): Boolean =
        lib?.ncap_request_screen_permission() == 1

    override fun requestCameraPermission() {
        lib?.ncap_request_camera_permission()
    }

    override fun createTray(
        normalIconPath: String,
        recordingIconPath: String,
        openLabel: String,
        settingsLabel: String,
        quitLabel: String,
        onAction: (TrayEventAction) -> Unit,
    ): Boolean {
        val native = lib ?: return false
        val cb = NoteelusCaptureLib.TrayCallback { code ->
            SwingUtilities.invokeLater { onAction(TrayEventAction.fromCode(code)) }
        }
        val previous = keepCallback
        keepCallback = cb
        retainBriefly(previous)
        return native.ncap_tray_create(normalIconPath, recordingIconPath, openLabel, settingsLabel, quitLabel, cb) == 1
    }

    override fun setTrayRecording(recording: Boolean) {
        lib?.ncap_tray_set_recording(if (recording) 1 else 0)
    }

    override fun getTrayAnchorRect(): TrayAnchorRect? {
        val native = lib ?: return null
        val x = DoubleByReference()
        val y = DoubleByReference()
        val w = DoubleByReference()
        val h = DoubleByReference()
        if (native.ncap_tray_get_anchor_rect(x, y, w, h) != 1) return null
        return TrayAnchorRect(x.value, y.value, w.value, h.value)
    }

    override fun destroyTray() {
        val displaced = keepCallback
        lib?.ncap_tray_destroy()
        keepCallback = null
        retainBriefly(displaced)
    }

    override fun setDockVisible(visible: Boolean) {
        lib?.ncap_set_dock_visible(if (visible) 1 else 0)
    }

    override fun getClipboardSequenceNumber(): Long =
        lib?.ncap_pasteboard_change_count() ?: 0L

    override fun isClipboardConcealed(): Boolean =
        lib?.ncap_pasteboard_is_concealed() == 1

    override fun copyPngToClipboard(pngBytes: ByteArray): Boolean {
        if (pngBytes.isEmpty()) return false
        val native = lib ?: return false
        return native.ncap_pasteboard_set_png(pngBytes, pngBytes.size) == 1
    }

    override fun isAppFrontmost(): Boolean =
        lib?.ncap_is_app_frontmost() == 1

    override fun rememberPreviousFrontApp() {
        lib?.ncap_remember_prev_front_app()
    }

    override fun beginBackgroundCapture() {
        lib?.ncap_begin_background_capture()
    }

    override fun reactivatePreviousFrontApp() {
        lib?.ncap_reactivate_prev_front_app()
    }

    override fun endBackgroundCapture(restorePreviousApp: Boolean) {
        lib?.ncap_end_background_capture(if (restorePreviousApp) 1 else 0)
    }

    override fun configureOverlayWindow(windowTitle: String, isScreenOverlay: Boolean) {
        lib?.ncap_configure_overlay_window(windowTitle, if (isScreenOverlay) 1 else 0)
    }

    override fun setOverlayModalChildActive(windowTitle: String, active: Boolean) {
        lib?.ncap_configure_overlay_window(windowTitle, if (active) 2 else 0)
    }

    override fun configureScreenOverlayWindow(windowTitle: String, x: Double, y: Double, width: Double, height: Double) {
        lib?.ncap_configure_screen_overlay_window(windowTitle, x, y, width, height)
    }

    override fun registerOutsideClickDismiss(ownerWindowTitle: String, onOutsideClick: () -> Unit): () -> Unit {
        val native = lib ?: return {}
        val token = outsideClickToken.incrementAndGet()
        val cb = NoteelusCaptureLib.VoidCallback {
            SwingUtilities.invokeLater { onOutsideClick() }
        }
        val previous = keepOutsideClickCallback
        keepOutsideClickCallback = cb
        retainBriefly(previous)
        native.ncap_start_outside_click_monitor(ownerWindowTitle, cb)
        return {
            if (outsideClickToken.compareAndSet(token, token)) {
                val displaced = keepOutsideClickCallback
                native.ncap_stop_outside_click_monitor()
                keepOutsideClickCallback = null
                retainBriefly(displaced)
            }
        }
    }

    override fun initKeyboardLayoutListener(onChanged: () -> Unit) {
        val native = lib ?: return
        val cb = NoteelusCaptureLib.VoidCallback { onChanged() }
        keepKeyboardLayoutCallback = cb
        native.ncap_init_keyboard_layout(cb)
    }

    override fun macVirtualKeyCodeForAscii(asciiUpper: Int): Int? {
        val native = lib ?: return null
        val vk = native.ncap_mac_vk_for_ascii(asciiUpper)
        return vk.takeIf { it >= 0 }
    }

    override fun getFrontmostAppInfo(): FrontmostAppInfo? {
        val native = lib ?: return null
        val nameBuf = ByteArray(512)
        val bundleBuf = ByteArray(512)
        if (native.ncap_frontmost_app_info(nameBuf, nameBuf.size, bundleBuf, bundleBuf.size) != 1) return null
        return FrontmostAppInfo(
            name = cString(nameBuf),
            identifier = cString(bundleBuf),
        )
    }

    override fun listWindows(): List<CaptureWindowInfo> {
        val native = lib ?: return emptyList()
        val buf = ByteArray(64 * 1024)
        if (native.ncap_list_windows(buf, buf.size) != 1) return emptyList()
        val raw = cString(buf)
        return runCatching { json.decodeFromString<List<CaptureWindowInfo>>(raw) }.getOrDefault(emptyList())
    }

    override fun captureRectToPng(
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        windowId: Long,
        outPngPath: String,
    ): Result<Unit> {
        val native = lib ?: return Result.failure(IllegalStateException("Native macOS capture unavailable"))
        val errBuf = ByteArray(1024)
        val ok = native.ncap_capture_rect_png(x, y, w, h, windowId.toInt(), outPngPath, errBuf, errBuf.size)
        return if (ok == 1) Result.success(Unit)
        else Result.failure(IllegalStateException(cString(errBuf).ifBlank { "Screenshot failed" }))
    }

    override fun captureRectBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? {
        val native = lib ?: return null
        val outW = IntByReference()
        val outH = IntByReference()
        synchronized(bgraLock) {
            var res = native.ncap_capture_rect_bgra(x, y, w, h, reusableBgraBuf, reusableBgraBuf.size, outW, outH)
            if (res < 0) {
                reusableBgraBuf = ByteArray(-res + 4096)
                res = native.ncap_capture_rect_bgra(x, y, w, h, reusableBgraBuf, reusableBgraBuf.size, outW, outH)
            }
            if (res <= 0 || outW.value <= 0 || outH.value <= 0) return null
            return BgraFrame(outW.value, outH.value, reusableBgraBuf.copyOf(res))
        }
    }

    override fun captureRectBestBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? {
        val native = lib ?: return null
        val outW = IntByReference()
        val outH = IntByReference()
        val outByteLen = IntByReference()
        val ptr = native.ncap_capture_rect_bgra_alloc(x, y, w, h, 1, outW, outH, outByteLen) ?: return null
        return try {
            val iw = outW.value
            val ih = outH.value
            val len = outByteLen.value
            if (iw <= 0 || ih <= 0 || len <= 0) null
            else BgraFrame(iw, ih, ptr.getByteArray(0, len))
        } finally {
            native.ncap_free_buffer(ptr)
        }
    }

    override fun warmupOcr() {
        lib?.ncap_ocr_warmup()
    }

    override fun startNativeRegionSelector(
        request: NativeSelectorRequest,
        onResult: (NativeSelectorOutcome) -> Unit,
    ): Boolean {
        val native = lib ?: return false
        val purposeCode = when (request.purpose) {
            CaptureOverlayPurpose.SCREENSHOT -> 0
            CaptureOverlayPurpose.OCR -> 1
            CaptureOverlayPurpose.SCROLL_MANUAL -> 2
            CaptureOverlayPurpose.VIDEO -> 3
            CaptureOverlayPurpose.WEBCLIP_EASEL -> 4
        }
        val initialFmtCode = if (request.initialVideoFormat == CaptureVideoFormat.GIF) 1 else 0
        val initialAudioCode = when (request.initialAudioSource) {
            CaptureAudioSource.NONE -> 0
            CaptureAudioSource.MICROPHONE -> 1
            CaptureAudioSource.SYSTEM -> 2
            CaptureAudioSource.BOTH -> 3
        }
        val escToken = DesktopGlobalHotkeyRegistry.acquireEscapeSuspensionToken()
        val escReleased = AtomicBoolean(false)
        fun releaseEscapeOnce() {
            if (escReleased.compareAndSet(false, true)) {
                DesktopGlobalHotkeyRegistry.releaseEscapeSuspensionToken(escToken)
            }
        }
        lateinit var cb: NoteelusCaptureLib.SelectorResultCallback
        cb = NoteelusCaptureLib.SelectorResultCallback { status, x, y, w, h, windowId, videoFormat, audioSource, dispX, dispY, dispW, dispH, pngPtr, pngLen, imgW, imgH, ocrTextUtf8, errUtf8 ->
            try {
                val outcome = when (status) {
                    0 -> NativeSelectorOutcome.Cancelled
                    1 -> {
                        val copiedPng = if (pngPtr != null && pngLen > 0) pngPtr.getByteArray(0, pngLen) else null
                        val fmt = if (videoFormat == 1) CaptureVideoFormat.GIF else CaptureVideoFormat.MP4
                        val audio = when (audioSource) {
                            0 -> CaptureAudioSource.NONE
                            2 -> CaptureAudioSource.SYSTEM
                            3 -> CaptureAudioSource.BOTH
                            else -> CaptureAudioSource.MICROPHONE
                        }
                        val sel = RegionSelectionResult(
                            x = x,
                            y = y,
                            width = w,
                            height = h,
                            windowId = windowId.toLong() and 0xFFFFFFFFL,
                            videoFormat = fmt,
                            audioSource = audio,
                            displayBounds = Rectangle(
                                dispX.toInt(),
                                dispY.toInt(),
                                dispW.toInt().coerceAtLeast(1),
                                dispH.toInt().coerceAtLeast(1),
                            ),
                        )
                        NativeSelectorOutcome.Selected(
                            selection = sel,
                            pngBytes = copiedPng,
                            imageWidth = imgW,
                            imageHeight = imgH,
                            ocrText = ocrTextUtf8,
                        )
                    }
                    else -> NativeSelectorOutcome.Error(errUtf8?.takeIf { it.isNotBlank() } ?: "Capture d'écran impossible")
                }
                releaseEscapeOnce()
                onResult(outcome)
            } finally {
                activeSelectorCallbacks.remove(cb)
                releaseEscapeOnce()
            }
        }
        activeSelectorCallbacks.add(cb)
        val started = runCatching {
            native.ncap_selector_start(
                purposeCode,
                if (request.freezeScreen) 1 else 0,
                if (request.showCrosshair) 1 else 0,
                initialFmtCode,
                initialAudioCode,
                request.dismissWindowTitle,
                request.dismissDelayMs,
                cb,
            ) == 1
        }.getOrDefault(false)
        if (!started) {
            activeSelectorCallbacks.remove(cb)
            releaseEscapeOnce()
        }
        return started
    }

    override fun cancelNativeRegionSelector() {
        lib?.ncap_selector_cancel()
    }

    override fun ocrPng(pngPath: String): Result<String> {
        val native = lib ?: return Result.failure(IllegalStateException("Vision OCR unavailable"))
        val outBuf = ByteArray(128 * 1024)
        val errBuf = ByteArray(1024)
        val ok = native.ncap_ocr_png(pngPath, outBuf, outBuf.size, errBuf, errBuf.size)
        return if (ok == 1) Result.success(cString(outBuf))
        else Result.failure(IllegalStateException(cString(errBuf).ifBlank { "OCR failed" }))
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
        val native = lib ?: return Result.failure(IllegalStateException("Native video capture unavailable"))
        val errBuf = ByteArray(1024)
        val qualityCode = when (options.quality) {
            CaptureVideoQuality.LOW -> 0
            CaptureVideoQuality.MEDIUM -> 1
            CaptureVideoQuality.HIGH -> 2
        }
        val handle = native.ncap_rec_start(
            outputMp4Path,
            x,
            y,
            w,
            h,
            windowId.toInt(),
            options.fps,
            if (options.captureMic) 1 else 0,
            if (options.captureSystemAudio) 1 else 0,
            qualityCode,
            if (options.captureClicks) 1 else 0,
            if (options.captureKeystrokes) 1 else 0,
            if (options.recordCamera) 1 else 0,
            if (options.startPaused) 1 else 0,
            errBuf,
            errBuf.size,
        )
        return if (handle > 0L) Result.success(handle)
        else Result.failure(IllegalStateException(cString(errBuf).ifBlank { "Unable to start recording" }))
    }

    override fun pauseVideoRecording(handle: Long) {
        lib?.ncap_rec_pause(handle)
    }

    override fun resumeVideoRecording(handle: Long) {
        lib?.ncap_rec_resume(handle)
    }

    override fun setVideoMicMuted(handle: Long, muted: Boolean) {
        lib?.ncap_rec_set_mic_muted(handle, if (muted) 1 else 0)
    }

    override fun setVideoCameraHidden(handle: Long, hidden: Boolean) {
        lib?.ncap_rec_set_camera_hidden(handle, if (hidden) 1 else 0)
    }

    override fun stopVideoRecording(handle: Long): Result<Unit> {
        val native = lib ?: return Result.failure(IllegalStateException("Native video capture unavailable"))
        val errBuf = ByteArray(1024)
        val ok = native.ncap_rec_stop(handle, errBuf, errBuf.size)
        return if (ok == 1) Result.success(Unit)
        else Result.failure(IllegalStateException(cString(errBuf).ifBlank { "Unable to stop recording" }))
    }

    override fun getActiveBrowserTab(): ActiveBrowserTab? {
        val native = lib ?: return null
        val urlBuf = ByteArray(4096)
        val titleBuf = ByteArray(2048)
        if (native.ncap_active_browser_tab(urlBuf, urlBuf.size, titleBuf, titleBuf.size) != 1) return null
        val url = cString(urlBuf)
        if (url.isBlank()) return null
        return ActiveBrowserTab(url = url, title = cString(titleBuf))
    }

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
    ): Result<String?> {
        val native = lib ?: return Result.failure(IllegalStateException("WKWebView unavailable"))
        val titleBuf = ByteArray(2048)
        val errBuf = ByteArray(1024)
        val ok = native.ncap_webclip_snapshot(
            url,
            viewportW,
            viewportH,
            scrollY,
            cropL,
            cropT,
            cropW,
            cropH,
            outPngPath,
            titleBuf,
            titleBuf.size,
            errBuf,
            errBuf.size,
        )
        return if (ok == 1) Result.success(cString(titleBuf).takeIf { it.isNotBlank() })
        else Result.failure(IllegalStateException(cString(errBuf).ifBlank { "Webclip snapshot failed" }))
    }

    private fun cString(bytes: ByteArray): String {
        val zero = bytes.indexOf(0)
        val len = if (zero >= 0) zero else bytes.size
        return bytes.decodeToString(0, len)
    }
}
