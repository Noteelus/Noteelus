package com.melanoxy.noteelus.core.platform

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.DoubleByReference
import com.sun.jna.ptr.IntByReference
import java.io.File
import java.security.MessageDigest

private const val MAC_CAPTURE_RESOURCE_PATH = "macos/libnoteelus_capture.dylib"

interface NoteelusCaptureLib : Library {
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

    fun ncap_ocr_image(
        bytes: ByteArray,
        len: Int,
        outUtf8: ByteArray,
        outCap: Int,
        errBuf: ByteArray,
        errLen: Int,
    ): Int

    fun ncap_ocr_image_layout(
        bytes: ByteArray,
        len: Int,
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

object MacCaptureNativeLoader {
    val lib: NoteelusCaptureLib? by lazy {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if ("mac" !in os) return@lazy null
        runCatching {
            val stream = MacCaptureNativeLoader::class.java.classLoader.getResourceAsStream(MAC_CAPTURE_RESOURCE_PATH)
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
