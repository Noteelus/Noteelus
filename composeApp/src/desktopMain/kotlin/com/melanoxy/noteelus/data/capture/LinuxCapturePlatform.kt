package com.melanoxy.noteelus.data.capture

import java.awt.MenuItem
import java.awt.MouseInfo
import java.awt.PopupMenu
import java.awt.Rectangle
import java.awt.Robot
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

class LinuxCapturePlatform : DesktopCapturePlatform {
    override val isSupported: Boolean = true

    @Volatile
    private var trayIcon: TrayIcon? = null
    @Volatile
    private var normalTrayImg: java.awt.Image? = null
    @Volatile
    private var recTrayImg: java.awt.Image? = null
    @Volatile
    private var lastAnchor: TrayAnchorRect? = null
    private val seqCounter = AtomicLong(1L)
    private val activeRecordings = ConcurrentHashMap<Long, Process>()
    private val nextRecId = AtomicLong(1L)

    override fun createTray(
        normalIconPath: String,
        recordingIconPath: String,
        openLabel: String,
        settingsLabel: String,
        quitLabel: String,
        onAction: (TrayEventAction) -> Unit,
    ): Boolean {
        if (!SystemTray.isSupported()) return false
        return runCatching {
            destroyTray()
            val tray = SystemTray.getSystemTray()
            val dim = tray.trayIconSize
            val normal = ImageIO.read(File(normalIconPath))?.getScaledInstance(dim.width, dim.height, java.awt.Image.SCALE_SMOOTH)
                ?: return false
            val rec = runCatching { ImageIO.read(File(recordingIconPath))?.getScaledInstance(dim.width, dim.height, java.awt.Image.SCALE_SMOOTH) }.getOrNull()
            normalTrayImg = normal
            recTrayImg = rec
            val popup = PopupMenu().apply {
                add(MenuItem(openLabel).apply { addActionListener { SwingUtilities.invokeLater { onAction(TrayEventAction.OPEN_APP) } } })
                add(MenuItem(settingsLabel).apply { addActionListener { SwingUtilities.invokeLater { onAction(TrayEventAction.OPEN_SETTINGS) } } })
                addSeparator()
                add(MenuItem(quitLabel).apply { addActionListener { SwingUtilities.invokeLater { onAction(TrayEventAction.QUIT_APP) } } })
            }
            val icon = TrayIcon(normal, "Noteelus", popup).apply {
                isImageAutoSize = true
                addMouseListener(object : MouseAdapter() {
                    override fun mouseReleased(e: MouseEvent) {
                        if (e.button == MouseEvent.BUTTON1 && !e.isPopupTrigger) {
                            runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()?.let { pt ->
                                lastAnchor = TrayAnchorRect(pt.x.toDouble(), pt.y.toDouble(), dim.width.toDouble(), dim.height.toDouble())
                            }
                            SwingUtilities.invokeLater { onAction(TrayEventAction.TOGGLE_POPOVER) }
                        }
                    }
                })
            }
            tray.add(icon)
            trayIcon = icon
            true
        }.getOrDefault(false)
    }

    override fun setTrayRecording(recording: Boolean) {
        val icon = trayIcon ?: return
        val target = if (recording && recTrayImg != null) recTrayImg else normalTrayImg
        if (target != null) SwingUtilities.invokeLater { icon.image = target }
    }

    override fun getTrayAnchorRect(): TrayAnchorRect? = lastAnchor

    override fun destroyTray() {
        val existing = trayIcon ?: return
        trayIcon = null
        runCatching { SystemTray.getSystemTray().remove(existing) }
    }

    // Linux AWT polling falls back to checking clipboard flavors directly inside ClipboardHistoryMonitor
    override fun getClipboardSequenceNumber(): Long = seqCounter.getAndIncrement()
    override fun isClipboardConcealed(): Boolean = false
    override fun getFrontmostAppInfo(): FrontmostAppInfo? = null
    override fun listWindows(): List<CaptureWindowInfo> = emptyList()

    override fun captureRectToPng(x: Double, y: Double, w: Double, h: Double, windowId: Long, outPngPath: String): Result<Unit> = runCatching {
        val rect = Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
        val img = Robot().createScreenCapture(rect)
        val out = File(outPngPath)
        out.parentFile?.mkdirs()
        check(ImageIO.write(img, "png", out)) { "Failed to write PNG" }
    }

    override fun captureRectBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = runCatching {
        val rect = Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
        bufferedImageToBgraFrame(Robot().createScreenCapture(rect))
    }.getOrNull()

    override fun captureRectBestBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = runCatching {
        val rect = Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
        val robot = Robot()
        val img = runCatching {
            robot.createMultiResolutionScreenCapture(rect).resolutionVariants.lastOrNull()
        }.getOrNull() ?: robot.createScreenCapture(rect)
        val buffered = if (img is BufferedImage) img else BufferedImage(
            img.getWidth(null).coerceAtLeast(1),
            img.getHeight(null).coerceAtLeast(1),
            BufferedImage.TYPE_INT_ARGB,
        ).also { out ->
            val g = out.createGraphics()
            g.drawImage(img, 0, 0, null)
            g.dispose()
        }
        bufferedImageToBgraFrame(buffered)
    }.getOrNull()

    private fun bufferedImageToBgraFrame(img: BufferedImage): BgraFrame {
        val iw = img.width
        val ih = img.height
        val argb = img.getRGB(0, 0, iw, ih, null, 0, iw)
        val bgra = ByteArray(iw * ih * 4)
        for (i in argb.indices) {
            val p = argb[i]
            val o = i * 4
            bgra[o] = (p and 0xFF).toByte()
            bgra[o + 1] = ((p ushr 8) and 0xFF).toByte()
            bgra[o + 2] = ((p ushr 16) and 0xFF).toByte()
            bgra[o + 3] = ((p ushr 24) and 0xFF).toByte()
        }
        return BgraFrame(iw, ih, bgra)
    }

    override fun ocrPng(pngPath: String): Result<String> = runCatching {
        val proc = ProcessBuilder("tesseract", pngPath, "stdout", "-l", "fra+eng")
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val out = proc.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
        check(proc.waitFor(10, TimeUnit.SECONDS) && proc.exitValue() == 0) { "Tesseract OCR unavailable" }
        out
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
    ): Result<Long> = runCatching {
        val ew = w.toInt().coerceAtLeast(64).let { if (it % 2 == 0) it else it + 1 }
        val eh = h.toInt().coerceAtLeast(64).let { if (it % 2 == 0) it else it + 1 }
        val display = System.getenv("DISPLAY") ?: ":0.0"
        val args = buildList {
            add("ffmpeg"); add("-y")
            add("-f"); add("x11grab"); add("-framerate"); add(fps.coerceIn(5, 60).toString())
            add("-video_size"); add("${ew}x${eh}")
            add("-i"); add("$display+${x.toInt()},${y.toInt()}")
            if (captureMic) {
                add("-f"); add("pulse"); add("-i"); add("default")
                add("-c:a"); add("aac")
            }
            add("-c:v"); add("libx264"); add("-preset"); add("veryfast"); add("-pix_fmt"); add("yuv420p")
            add(outputMp4Path)
        }
        val proc = ProcessBuilder(args).redirectErrorStream(true).start()
        val id = nextRecId.getAndIncrement()
        activeRecordings[id] = proc
        id
    }

    override fun pauseVideoRecording(handle: Long) = Unit
    override fun resumeVideoRecording(handle: Long) = Unit
    override fun setVideoMicMuted(handle: Long, muted: Boolean) = Unit

    override fun stopVideoRecording(handle: Long): Result<Unit> = runCatching {
        val proc = activeRecordings.remove(handle) ?: error("Recording not found")
        runCatching { proc.outputStream.write('q'.code); proc.outputStream.flush() }
        if (!proc.waitFor(8, TimeUnit.SECONDS)) proc.destroyForcibly()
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
    ): Result<String?> = Result.failure(UnsupportedOperationException("Webclip live refresh not supported on Linux fallback"))
}
