package com.melanoxy.noteelus.data.capture

import com.melanoxy.noteelus.data.services.appDataDirectory
import com.melanoxy.noteelus.data.services.isOnThePath
import java.awt.GraphicsEnvironment
import java.awt.MenuItem
import java.awt.MouseInfo
import java.awt.PopupMenu
import java.awt.Rectangle
import java.awt.Robot
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.TrayIcon
import java.awt.datatransfer.DataFlavor
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.io.File
import java.security.MessageDigest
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

    private val isWaylandSession: Boolean
        get() = !System.getenv("WAYLAND_DISPLAY").isNullOrBlank()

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

    override fun getTrayAnchorRect(): TrayAnchorRect? {
        lastAnchor?.let { return it }
        val cfg = runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
        }.getOrNull() ?: return null
        val bounds = cfg.bounds
        val insets = runCatching { Toolkit.getDefaultToolkit().getScreenInsets(cfg) }.getOrNull()
        val topInset = insets?.top ?: 0
        val rightInset = insets?.right ?: 0
        val y = if (topInset > 0) bounds.y + topInset else bounds.y + bounds.height - (insets?.bottom ?: 48)
        val x = bounds.x + bounds.width - rightInset - 140
        return TrayAnchorRect(x.toDouble(), y.toDouble(), 24.0, 24.0)
    }

    override fun destroyTray() {
        val existing = trayIcon ?: return
        trayIcon = null
        runCatching { SystemTray.getSystemTray().remove(existing) }
    }

    // Linux AWT polling falls back to checking clipboard flavors directly inside ClipboardHistoryMonitor
    override fun getClipboardSequenceNumber(): Long = seqCounter.getAndIncrement()

    override fun isClipboardConcealed(): Boolean {
        val marker = concealedMarker ?: return false
        if (System.currentTimeMillis() - marker.timestampMs > CONCEALED_TTL_MS) {
            concealedMarker = null
            return false
        }
        val currentText = runCatching {
            val cb = Toolkit.getDefaultToolkit().systemClipboard
            if (cb.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                cb.getData(DataFlavor.stringFlavor) as? String
            } else null
        }.getOrNull() ?: return false
        return sha256Hex(currentText) == marker.sha256
    }

    override fun copyPngToClipboard(pngBytes: ByteArray): Boolean {
        if (pngBytes.isEmpty()) return false
        if (isWaylandSession && isOnThePath("wl-copy")) {
            val ok = runCatching {
                val proc = ProcessBuilder("wl-copy", "--type", "image/png")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
                proc.outputStream.use { it.write(pngBytes) }
                proc.waitFor(4, TimeUnit.SECONDS) && proc.exitValue() == 0
            }.getOrDefault(false)
            if (ok) return true
        }
        if (isOnThePath("xclip")) {
            val ok = runCatching {
                val proc = ProcessBuilder("xclip", "-selection", "clipboard", "-t", "image/png", "-i")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
                proc.outputStream.use { it.write(pngBytes) }
                proc.waitFor(4, TimeUnit.SECONDS) && proc.exitValue() == 0
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    override fun getFrontmostAppInfo(): FrontmostAppInfo? {
        if (isWaylandSession && !isOnThePath("xdotool")) return null
        return runCatching {
            val pid = if (isOnThePath("xdotool")) {
                runCaptureOutput(listOf("xdotool", "getactivewindow", "getwindowpid"), 2)?.trim()?.toLongOrNull()
            } else null
            if (pid == null || pid <= 0L) return@runCatching null
            val commFile = File("/proc/$pid/comm")
            val name = if (commFile.isFile && commFile.canRead()) {
                commFile.readText(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
            } else null
            if (name != null) FrontmostAppInfo(name = name, identifier = name.lowercase()) else null
        }.getOrNull()
    }

    override fun listWindows(): List<CaptureWindowInfo> {
        if (isWaylandSession && System.getenv("DISPLAY").isNullOrBlank()) return emptyList()
        if (!isOnThePath("wmctrl")) return emptyList()
        val selfPid = ProcessHandle.current().pid()
        val out = runCaptureOutput(listOf("wmctrl", "-lpG"), 3) ?: return emptyList()
        return parseWmctrlOutput(out, selfPid)
    }

    override fun captureRectToPng(
        x: Double,
        y: Double,
        w: Double,
        h: Double,
        windowId: Long,
        outPngPath: String,
    ): Result<Unit> = runCatching {
        val targetRect = if (windowId > 0L) {
            listWindows().firstOrNull { it.id == windowId }?.rect
                ?: Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
        } else {
            Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
        }
        val out = File(outPngPath)
        out.parentFile?.mkdirs()
        if (captureWaylandGrimPng(targetRect, out)) return@runCatching
        val robot = Robot()
        val img = runCatching {
            robot.createMultiResolutionScreenCapture(targetRect).resolutionVariants.lastOrNull()
        }.getOrNull() ?: robot.createScreenCapture(targetRect)
        check(ImageIO.write(toBufferedImage(img), "png", out)) { "Failed to write PNG" }
    }

    override fun captureRectBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = runCatching {
        val rect = Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
        captureWaylandGrimImage(rect)?.let { return@runCatching bufferedImageToBgraFrame(it) }
        bufferedImageToBgraFrame(Robot().createScreenCapture(rect))
    }.getOrNull()

    override fun captureRectBestBgra(x: Double, y: Double, w: Double, h: Double): BgraFrame? = runCatching {
        val rect = Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
        captureWaylandGrimImage(rect)?.let { return@runCatching bufferedImageToBgraFrame(it) }
        val robot = Robot()
        val img = runCatching {
            robot.createMultiResolutionScreenCapture(rect).resolutionVariants.lastOrNull()
        }.getOrNull() ?: robot.createScreenCapture(rect)
        bufferedImageToBgraFrame(toBufferedImage(img))
    }.getOrNull()

    private fun captureWaylandGrimPng(rect: Rectangle, outFile: File): Boolean {
        if (!isWaylandSession || !isOnThePath("grim")) return false
        return runCatching {
            val geom = "${rect.x},${rect.y} ${rect.width.coerceAtLeast(1)}x${rect.height.coerceAtLeast(1)}"
            val proc = ProcessBuilder("grim", "-g", geom, outFile.absolutePath)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            proc.waitFor(8, TimeUnit.SECONDS) && proc.exitValue() == 0 && outFile.isFile && outFile.length() > 0L
        }.getOrDefault(false)
    }

    private fun captureWaylandGrimImage(rect: Rectangle): BufferedImage? {
        if (!isWaylandSession || !isOnThePath("grim")) return null
        return runCatching {
            val geom = "${rect.x},${rect.y} ${rect.width.coerceAtLeast(1)}x${rect.height.coerceAtLeast(1)}"
            val proc = ProcessBuilder("grim", "-g", geom, "-")
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val img = proc.inputStream.use { ImageIO.read(it) }
            if (proc.waitFor(8, TimeUnit.SECONDS) && proc.exitValue() == 0) img else null
        }.getOrNull()
    }

    private fun toBufferedImage(img: java.awt.Image): BufferedImage {
        if (img is BufferedImage) return img
        val buffered = BufferedImage(
            img.getWidth(null).coerceAtLeast(1),
            img.getHeight(null).coerceAtLeast(1),
            BufferedImage.TYPE_INT_ARGB,
        )
        val g = buffered.createGraphics()
        g.drawImage(img, 0, 0, null)
        g.dispose()
        return buffered
    }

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
    ): Result<Long> = runCatching {
        val targetRect = if (windowId > 0L) {
            listWindows().firstOrNull { it.id == windowId }?.rect
                ?: Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(64), h.toInt().coerceAtLeast(64))
        } else {
            Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(64), h.toInt().coerceAtLeast(64))
        }
        val ew = targetRect.width.coerceAtLeast(64).let { if (it % 2 == 0) it else it + 1 }
        val eh = targetRect.height.coerceAtLeast(64).let { if (it % 2 == 0) it else it + 1 }
        val safeFps = options.fps.coerceIn(5, 60)
        val captureMic = options.captureMic
        val captureSystemAudio = options.captureSystemAudio
        val systemMonitor = if (captureSystemAudio) resolveDefaultAudioMonitor() else null

        if (isWaylandSession && isOnThePath("wf-recorder")) {
            val args = buildList {
                add("wf-recorder")
                add("-g"); add("${targetRect.x},${targetRect.y} ${ew}x${eh}")
                add("-r"); add(safeFps.toString())
                add("-f"); add(outputMp4Path)
                if (captureMic || systemMonitor != null) {
                    add("--audio=${systemMonitor ?: "default"}")
                }
            }
            val proc = ProcessBuilder(args)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val id = nextRecId.getAndIncrement()
            activeRecordings[id] = proc
            return@runCatching id
        }

        val display = System.getenv("DISPLAY") ?: ":0.0"
        val args = buildList {
            add("ffmpeg"); add("-y")
            add("-f"); add("x11grab"); add("-framerate"); add(safeFps.toString())
            add("-video_size"); add("${ew}x${eh}")
            add("-i"); add("$display+${targetRect.x},${targetRect.y}")
            val hasMic = captureMic
            val hasSys = systemMonitor != null
            if (hasMic) {
                add("-f"); add("pulse"); add("-i"); add("default")
            }
            if (hasSys) {
                add("-f"); add("pulse"); add("-i"); add(systemMonitor)
            }
            val audioInputs = (if (hasMic) 1 else 0) + (if (hasSys) 1 else 0)
            if (audioInputs == 2) {
                add("-filter_complex"); add("[1:a][2:a]amix=inputs=2:duration=shortest[aout]")
                add("-map"); add("0:v"); add("-map"); add("[aout]")
            }
            val crf = when (options.quality) {
                CaptureVideoQuality.LOW -> "28"
                CaptureVideoQuality.MEDIUM -> "23"
                CaptureVideoQuality.HIGH -> "18"
            }
            val scaleFilter = when (options.quality) {
                CaptureVideoQuality.LOW -> "scale='min(1280,iw)':-2"
                CaptureVideoQuality.MEDIUM -> "scale='min(1920,iw)':-2"
                CaptureVideoQuality.HIGH -> null
            }
            if (scaleFilter != null) {
                add("-vf"); add(scaleFilter)
            }
            add("-c:v"); add("libx264"); add("-preset"); add("veryfast"); add("-crf"); add(crf); add("-pix_fmt"); add("yuv420p")
            if (audioInputs > 0) {
                add("-c:a"); add("aac"); add("-b:a"); add("128k")
            }
            add("-movflags"); add("+faststart")
            add(outputMp4Path)
        }
        val proc = ProcessBuilder(args)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val id = nextRecId.getAndIncrement()
        activeRecordings[id] = proc
        id
    }

    private fun resolveDefaultAudioMonitor(): String? {
        if (!isOnThePath("pactl")) return null
        val sink = runCaptureOutput(listOf("pactl", "get-default-sink"), 2)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        return "$sink.monitor"
    }

    override fun pauseVideoRecording(handle: Long) = Unit
    override fun resumeVideoRecording(handle: Long) = Unit
    override fun setVideoMicMuted(handle: Long, muted: Boolean) = Unit

    override fun stopVideoRecording(handle: Long): Result<Unit> = runCatching {
        val proc = activeRecordings.remove(handle) ?: error("Recording not found")
        runCatching { proc.outputStream.write('q'.code); proc.outputStream.flush() }
        if (!proc.waitFor(8, TimeUnit.SECONDS)) {
            runCatching {
                ProcessBuilder("kill", "-INT", proc.pid().toString())
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
                    .waitFor(2, TimeUnit.SECONDS)
            }
            if (!proc.waitFor(4, TimeUnit.SECONDS)) proc.destroyForcibly()
        }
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
    ): Result<String?> = runCatching {
        val safeUrl = WebUrlGuard.validatePublicHttpUrl(url) ?: error("URL non autorisée pour Webclip")
        val browserExe = findLinuxHeadlessBrowser()
            ?: error("Chromium, Google Chrome, Brave, or Edge is required on Linux to refresh a Webclip card")
        val profileDir = java.nio.file.Files.createTempDirectory("noteelus-webclip-profile-").toFile()
        val rawShot = File.createTempFile("noteelus-webclip-", ".png")
        try {
            val vw = viewportW.coerceIn(320, 4096)
            val vh = viewportH.coerceIn(240, 4096)
            val proc = ProcessBuilder(
                browserExe,
                "--headless=new",
                "--disable-gpu",
                "--window-size=$vw,$vh",
                "--user-data-dir=${profileDir.absolutePath}",
                "--screenshot=${rawShot.absolutePath}",
                "--",
                safeUrl,
            ).redirectErrorStream(true).start()
            check(proc.waitFor(25, TimeUnit.SECONDS) && rawShot.isFile && rawShot.length() > 0L) {
                "Browser headless snapshot failed"
            }
            val full = ImageIO.read(rawShot) ?: error("Invalid snapshot PNG")
            val cl = cropL.coerceIn(0.0, 1.0)
            val ct = cropT.coerceIn(0.0, 1.0)
            val cw = cropW.coerceIn(0.05, 1.0 - cl)
            val ch = cropH.coerceIn(0.05, 1.0 - ct)
            val sx = (cl * full.width).toInt().coerceIn(0, full.width - 1)
            val sy = (ct * full.height).toInt().coerceIn(0, full.height - 1)
            val sw = (cw * full.width).toInt().coerceIn(1, full.width - sx)
            val sh = (ch * full.height).toInt().coerceIn(1, full.height - sy)
            val cropped = full.getSubimage(sx, sy, sw, sh)
            val outFile = File(outPngPath)
            outFile.parentFile?.mkdirs()
            check(ImageIO.write(cropped, "png", outFile)) { "Failed to write cropped webclip PNG" }
            null
        } finally {
            rawShot.delete()
            runCatching { profileDir.deleteRecursively() }
        }
    }

    private fun findLinuxHeadlessBrowser(): String? {
        val candidates = listOf(
            "google-chrome",
            "google-chrome-stable",
            "chromium",
            "chromium-browser",
            "brave-browser",
            "microsoft-edge",
        )
        return candidates.firstOrNull { isOnThePath(it) }
    }

    private fun runCaptureOutput(command: List<String>, timeoutSeconds: Long): String? = runCatching {
        val proc = ProcessBuilder(command)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val out = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
        if (!proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            proc.destroyForcibly()
            return null
        }
        if (proc.exitValue() == 0) out else null
    }.getOrNull()

    private data class ConcealedMarker(val sha256: String, val timestampMs: Long)

    companion object {
        private const val CONCEALED_TTL_MS = 60_000L

        @Volatile
        private var concealedMarker: ConcealedMarker? = null

        internal fun recordConcealedClipboardText(text: String, nowMs: Long = System.currentTimeMillis()) {
            concealedMarker = ConcealedMarker(sha256Hex(text), nowMs)
        }

        internal fun sha256Hex(text: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        internal fun parseWmctrlOutput(output: String, selfPid: Long): List<CaptureWindowInfo> {
            val result = mutableListOf<CaptureWindowInfo>()
            val lineRegex = Regex("""^(0x[0-9a-fA-F]+)\s+(-?\d+)\s+(\d+)\s+(-?\d+)\s+(-?\d+)\s+(\d+)\s+(\d+)\s+\S+\s*(.*)$""")
            for (raw in output.lineSequence()) {
                val match = lineRegex.matchEntire(raw.trim()) ?: continue
                val id = match.groupValues[1].removePrefix("0x").toLongOrNull(16) ?: continue
                val desktop = match.groupValues[2].toIntOrNull() ?: 0
                val pid = match.groupValues[3].toLongOrNull() ?: 0L
                val x = match.groupValues[4].toIntOrNull() ?: 0
                val y = match.groupValues[5].toIntOrNull() ?: 0
                val w = match.groupValues[6].toIntOrNull() ?: 0
                val h = match.groupValues[7].toIntOrNull() ?: 0
                val title = match.groupValues[8].trim()
                if (desktop < 0 || pid == selfPid || w < 40 || h < 40 || title.isEmpty()) continue
                val owner = runCatching {
                    val comm = File("/proc/$pid/comm")
                    if (pid > 0 && comm.isFile && comm.canRead()) comm.readText(Charsets.UTF_8).trim() else ""
                }.getOrDefault("")
                result += CaptureWindowInfo(id = id, owner = owner, title = title, x = x, y = y, w = w, h = h)
            }
            return result
        }
    }
}
