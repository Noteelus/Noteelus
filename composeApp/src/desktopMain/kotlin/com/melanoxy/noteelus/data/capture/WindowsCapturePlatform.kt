package com.melanoxy.noteelus.data.capture

import com.melanoxy.noteelus.data.services.appDataDirectory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Rectangle
import java.awt.Robot
import java.awt.SystemTray
import java.awt.Toolkit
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

private const val WIN_GWL_EXSTYLE = -20
private const val WIN_WS_EX_TRANSPARENT = 0x00000020
private const val WIN_WS_EX_TOOLWINDOW = 0x00000080
private const val WIN_WS_EX_APPWINDOW = 0x00040000
private const val WIN_WDA_EXCLUDEFROMCAPTURE = 0x00000011
private const val WIN_SWP_NOSIZE = 0x0001
private const val WIN_SWP_NOMOVE = 0x0002
private const val WIN_SWP_NOZORDER = 0x0004
private const val WIN_SWP_NOACTIVATE = 0x0010
private const val WIN_SWP_FRAMECHANGED = 0x0020
private const val WIN_SWP_SHOWWINDOW = 0x0040
private val WIN_HWND_TOPMOST = WinDef.HWND(Pointer.createConstant(-1))
private const val TRAY_POPOVER_WINDOW_TITLE = "Noteelus Tray"
private const val SCROLL_BORDER_WINDOW_TITLE = "Noteelus Scroll Border"
private const val SCROLL_CAPTURE_WINDOW_TITLE = "Noteelus Scroll Capture"
private const val VIDEO_RECORDER_BAR_WINDOW_TITLE = "Enregistrement Noteelus"
private const val VIDEO_COUNTDOWN_WINDOW_TITLE = "Noteelus Compte à rebours"

internal data class WindowsMonitorTransform(
    val logicalBounds: Rectangle,
    val scaleX: Double,
    val scaleY: Double,
)

internal fun physicalRectToLogical(
    physX: Int,
    physY: Int,
    physW: Int,
    physH: Int,
    monitors: List<WindowsMonitorTransform>,
): Rectangle {
    if (monitors.isEmpty()) return Rectangle(physX, physY, physW, physH)
    val cx = physX + physW * 0.5
    val cy = physY + physH * 0.5
    data class MappedMon(val mon: WindowsMonitorTransform, val px: Double, val py: Double, val pw: Double, val ph: Double)
    val mapped = monitors.map { m ->
        val sx = if (m.scaleX > 0.0) m.scaleX else 1.0
        val sy = if (m.scaleY > 0.0) m.scaleY else 1.0
        MappedMon(
            mon = m,
            px = m.logicalBounds.x * sx,
            py = m.logicalBounds.y * sy,
            pw = m.logicalBounds.width * sx,
            ph = m.logicalBounds.height * sy,
        )
    }
    val chosen = mapped.firstOrNull { mm ->
        cx >= mm.px && cx < mm.px + mm.pw && cy >= mm.py && cy < mm.py + mm.ph
    } ?: mapped.minByOrNull { mm ->
        val dx = when {
            cx < mm.px -> mm.px - cx
            cx > mm.px + mm.pw -> cx - (mm.px + mm.pw)
            else -> 0.0
        }
        val dy = when {
            cy < mm.py -> mm.py - cy
            cy > mm.py + mm.ph -> cy - (mm.py + mm.ph)
            else -> 0.0
        }
        dx * dx + dy * dy
    } ?: mapped.first()
    val sx = if (chosen.mon.scaleX > 0.0) chosen.mon.scaleX else 1.0
    val sy = if (chosen.mon.scaleY > 0.0) chosen.mon.scaleY else 1.0
    val lx = chosen.mon.logicalBounds.x + kotlin.math.round((physX - chosen.px) / sx).toInt()
    val ly = chosen.mon.logicalBounds.y + kotlin.math.round((physY - chosen.py) / sy).toInt()
    val lw = kotlin.math.round(physW / sx).toInt().coerceAtLeast(1)
    val lh = kotlin.math.round(physH / sy).toInt().coerceAtLeast(1)
    return Rectangle(lx, ly, lw, lh)
}

internal fun isWindowsTrayPopoverTrigger(button: Int, isPopupTrigger: Boolean): Boolean =
    button == MouseEvent.BUTTON1 || button == MouseEvent.BUTTON3 || isPopupTrigger

internal fun computeWindowsToolWindowExStyle(currentExStyle: Int): Int =
    (currentExStyle or WIN_WS_EX_TOOLWINDOW) and WIN_WS_EX_APPWINDOW.inv()

internal fun computeWindowsScrollBorderExStyle(currentExStyle: Int): Int =
    computeWindowsToolWindowExStyle(currentExStyle) or WIN_WS_EX_TRANSPARENT

internal fun shouldExcludeWindowsOverlayFromCapture(windowTitle: String): Boolean =
    windowTitle == SCROLL_BORDER_WINDOW_TITLE ||
        windowTitle == SCROLL_CAPTURE_WINDOW_TITLE ||
        windowTitle == VIDEO_RECORDER_BAR_WINDOW_TITLE ||
        windowTitle == VIDEO_COUNTDOWN_WINDOW_TITLE

class WindowsCapturePlatform : DesktopCapturePlatform {
    override val isSupported: Boolean = true

    @Volatile
    private var trayIcon: TrayIcon? = null
    @Volatile
    private var normalTrayImg: java.awt.Image? = null
    @Volatile
    private var recTrayImg: java.awt.Image? = null
    @Volatile
    private var lastAnchor: TrayAnchorRect? = null
    private val foregroundedTrayWindows =
        java.util.Collections.newSetFromMap(java.util.WeakHashMap<java.awt.Window, Boolean>())

    private val ffmpegPath: String? by lazy { resolveWindowsBinary("ffmpeg") }
    private val activeRecordings = ConcurrentHashMap<Long, WindowsRecordingProcess>()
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

            val icon = TrayIcon(normal, "Noteelus", null).apply {
                isImageAutoSize = true
                addMouseListener(object : MouseAdapter() {
                    override fun mouseReleased(e: MouseEvent) {
                        if (isWindowsTrayPopoverTrigger(e.button, e.isPopupTrigger)) {
                            val pt = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
                            if (pt != null) {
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
        if (target != null) {
            SwingUtilities.invokeLater { icon.image = target }
        }
    }

    override fun getTrayAnchorRect(): TrayAnchorRect? {
        lastAnchor?.let { return it }
        val bounds = runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.bounds
        }.getOrNull() ?: return null
        val insets = runCatching {
            Toolkit.getDefaultToolkit().getScreenInsets(
                GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
            )
        }.getOrNull()
        val bottomY = bounds.y + bounds.height - (insets?.bottom ?: 48)
        return TrayAnchorRect((bounds.x + bounds.width - 140).toDouble(), bottomY.toDouble(), 24.0, 24.0)
    }

    override fun destroyTray() {
        val existing = trayIcon ?: return
        trayIcon = null
        runCatching { SystemTray.getSystemTray().remove(existing) }
    }

    override fun configureOverlayWindow(windowTitle: String, isScreenOverlay: Boolean) {
        val apply = {
            runCatching {
                val win = java.awt.Window.getWindows().firstOrNull { w ->
                    w.isDisplayable && (
                        (w as? java.awt.Frame)?.title == windowTitle ||
                            (w as? java.awt.Dialog)?.title == windowTitle
                        )
                } ?: return@runCatching
                val hwnd = Native.getComponentPointer(win)?.let { WinDef.HWND(it) } ?: return@runCatching
                val exStyle = User32.INSTANCE.GetWindowLong(hwnd, WIN_GWL_EXSTYLE)
                val isScrollBorder = windowTitle == SCROLL_BORDER_WINDOW_TITLE
                val isExcludedFromCapture = shouldExcludeWindowsOverlayFromCapture(windowTitle)
                val desired = if (isScrollBorder) computeWindowsScrollBorderExStyle(exStyle) else computeWindowsToolWindowExStyle(exStyle)
                if (desired != exStyle) {
                    User32.INSTANCE.SetWindowLong(hwnd, WIN_GWL_EXSTYLE, desired)
                    User32.INSTANCE.SetWindowPos(
                        hwnd,
                        null,
                        0,
                        0,
                        0,
                        0,
                        WIN_SWP_NOMOVE or WIN_SWP_NOSIZE or WIN_SWP_NOZORDER or WIN_SWP_NOACTIVATE or WIN_SWP_FRAMECHANGED,
                    )
                }
                if (isExcludedFromCapture) {
                    runCatching { WinNativeUser32.INSTANCE.SetWindowDisplayAffinity(hwnd, WIN_WDA_EXCLUDEFROMCAPTURE) }
                }
                if (isScreenOverlay && win.isShowing) {
                    User32.INSTANCE.SetWindowPos(
                        hwnd,
                        WIN_HWND_TOPMOST,
                        0,
                        0,
                        0,
                        0,
                        WIN_SWP_NOMOVE or WIN_SWP_NOSIZE or WIN_SWP_SHOWWINDOW,
                    )
                } else if (!isScreenOverlay &&
                    windowTitle == TRAY_POPOVER_WINDOW_TITLE &&
                    win.isShowing &&
                    win.isFocusableWindow &&
                    foregroundedTrayWindows.add(win)
                ) {
                    win.toFront()
                    win.requestFocus()
                    runCatching { User32.INSTANCE.SetForegroundWindow(hwnd) }
                }
            }
        }
        if (SwingUtilities.isEventDispatchThread()) {
            apply()
        } else {
            SwingUtilities.invokeLater { apply() }
        }
    }

    override fun getClipboardSequenceNumber(): Long =
        runCatching { WinNativeUser32.INSTANCE.GetClipboardSequenceNumber().toLong() }.getOrDefault(0L)

    private val concealedFormatIds: List<Int> by lazy {
        val u32 = WinNativeUser32.INSTANCE
        listOf(
            "ExcludeClipboardContentFromMonitorProcessing",
            "CanIncludeInClipboardHistory",
            "CanUploadDataToCloudClipboard",
        ).mapNotNull { name ->
            u32.RegisterClipboardFormatW(name).takeIf { it != 0 }
        }
    }

    override fun isClipboardConcealed(): Boolean = runCatching {
        val u32 = WinNativeUser32.INSTANCE
        concealedFormatIds.any { fmt -> u32.IsClipboardFormatAvailable(fmt) }
    }.getOrDefault(false)

    override fun getFrontmostAppInfo(): FrontmostAppInfo? = runCatching {
        val hwnd = User32.INSTANCE.GetForegroundWindow() ?: return null
        val pidRef = IntByReference()
        User32.INSTANCE.GetWindowThreadProcessId(hwnd, pidRef)
        val pid = pidRef.value
        if (pid <= 0) return null
        val proc = Kernel32.INSTANCE.OpenProcess(WinNT.PROCESS_QUERY_INFORMATION or WinNT.PROCESS_VM_READ, false, pid)
            ?: return null
        try {
            val buf = CharArray(512)
            val len = WinPsapiLib.INSTANCE.GetModuleBaseNameW(proc, null, buf, buf.size)
            val exe = if (len > 0) String(buf, 0, len) else return null
            val display = exe.removeSuffix(".exe").removeSuffix(".EXE")
            FrontmostAppInfo(name = display, identifier = exe.lowercase())
        } finally {
            Kernel32.INSTANCE.CloseHandle(proc)
        }
    }.getOrNull()

    override fun configureScreenOverlayWindow(windowTitle: String, x: Double, y: Double, width: Double, height: Double) {
        configureOverlayWindow(windowTitle, isScreenOverlay = true)
    }

    override fun listWindows(): List<CaptureWindowInfo> = runCatching {
        val result = mutableListOf<CaptureWindowInfo>()
        val selfPid = ProcessHandle.current().pid().toInt()
        val monitors = runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { dev ->
                val cfg = dev.defaultConfiguration
                val tx = cfg.defaultTransform
                WindowsMonitorTransform(cfg.bounds, tx.scaleX, tx.scaleY)
            }
        }.getOrDefault(emptyList())
        User32.INSTANCE.EnumWindows({ hwnd, _ ->
            if (!User32.INSTANCE.IsWindowVisible(hwnd)) return@EnumWindows true
            val pidRef = IntByReference()
            User32.INSTANCE.GetWindowThreadProcessId(hwnd, pidRef)
            if (pidRef.value == selfPid) return@EnumWindows true
            val titleBuf = CharArray(512)
            val titleLen = User32.INSTANCE.GetWindowText(hwnd, titleBuf, titleBuf.size)
            val title = if (titleLen > 0) String(titleBuf, 0, titleLen).trim() else ""
            if (title.isEmpty()) return@EnumWindows true
            val rect = WinDef.RECT()
            val gotDwm = runCatching {
                DwmapiLib.INSTANCE.DwmGetWindowAttribute(hwnd, DWMWA_EXTENDED_FRAME_BOUNDS, rect, rect.size()) == 0
            }.getOrDefault(false)
            if (!gotDwm) User32.INSTANCE.GetWindowRect(hwnd, rect)
            val physW = rect.right - rect.left
            val physH = rect.bottom - rect.top
            if (physW >= 40 && physH >= 40) {
                val logical = physicalRectToLogical(rect.left, rect.top, physW, physH, monitors)
                result += CaptureWindowInfo(
                    id = Pointer.nativeValue(hwnd.pointer),
                    owner = "",
                    title = title,
                    x = logical.x,
                    y = logical.y,
                    w = logical.width,
                    h = logical.height,
                )
            }
            true
        }, null)
        result
    }.getOrDefault(emptyList())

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
        val robot = Robot()
        val captured = robot.createMultiResolutionScreenCapture(targetRect)
        val img = captured.resolutionVariants.lastOrNull() ?: robot.createScreenCapture(targetRect)
        val buffered = toBufferedImage(img)
        val outFile = File(outPngPath)
        outFile.parentFile?.mkdirs()
        check(ImageIO.write(buffered, "png", outFile)) { "Failed to write PNG" }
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
        bufferedImageToBgraFrame(toBufferedImage(img))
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
        val script = """
            Add-Type -AssemblyName System.Runtime.WindowsRuntime
            ${'$'}null = [Windows.Storage.StorageFile,Windows.Storage,ContentType=WindowsRuntime]
            ${'$'}null = [Windows.Graphics.Imaging.BitmapDecoder,Windows.Graphics.Imaging,ContentType=WindowsRuntime]
            ${'$'}null = [Windows.Media.Ocr.OcrEngine,Windows.Foundation,ContentType=WindowsRuntime]
            function Await(${'$'}WinRtTask, ${'$'}ResultType) {
                ${'$'}asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { ${'$'}_.Name -eq 'AsTask' -and ${'$'}_.GetParameters().Count -eq 1 -and ${'$'}_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
                ${'$'}asTask = ${'$'}asTaskGeneric.MakeGenericMethod(${'$'}ResultType)
                ${'$'}netTask = ${'$'}asTask.Invoke(${'$'}null, @(${'$'}WinRtTask))
                ${'$'}netTask.Wait(-1) | Out-Null
                ${'$'}netTask.Result
            }
            ${'$'}file = Await ([Windows.Storage.StorageFile]::GetFileFromPathAsync(${'$'}env:NOTEELUS_OCR_PNG)) ([Windows.Storage.StorageFile])
            ${'$'}stream = Await (${'$'}file.OpenAsync([Windows.Storage.FileAccessMode]::Read)) ([Windows.Storage.Streams.IRandomAccessStream])
            ${'$'}decoder = Await ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync(${'$'}stream)) ([Windows.Graphics.Imaging.BitmapDecoder])
            ${'$'}bitmap = Await (${'$'}decoder.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap])
            ${'$'}engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages()
            ${'$'}res = Await (${'$'}engine.RecognizeAsync(${'$'}bitmap)) ([Windows.Media.Ocr.OcrResult])
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            ${'$'}res.Lines | ForEach-Object { Write-Output ${'$'}_.Text }
        """.trimIndent()
        val sysRoot = (System.getenv("SystemRoot") ?: "C:\\Windows").trimEnd('\\', '/')
        val psExe = "$sysRoot\\System32\\WindowsPowerShell\\v1.0\\powershell.exe"
        val pb = ProcessBuilder(psExe, "-NoProfile", "-NonInteractive", "-Command", script)
            .redirectErrorStream(true)
        pb.environment()["NOTEELUS_OCR_PNG"] = pngPath
        val proc = pb.start()
        val out = proc.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
        check(proc.waitFor(15, TimeUnit.SECONDS) && proc.exitValue() == 0) { "Windows OCR failed: $out" }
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
        val ffmpeg = ffmpegPath
            ?: error("ffmpeg est requis sur Windows pour enregistrer en MP4 (installez ffmpeg ou utilisez le mode GIF)")
        val targetRect = if (windowId > 0L) {
            listWindows().firstOrNull { it.id == windowId }?.rect
                ?: Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(64), h.toInt().coerceAtLeast(64))
        } else {
            Rectangle(x.toInt(), y.toInt(), w.toInt().coerceAtLeast(64), h.toInt().coerceAtLeast(64))
        }
        val evenW = (targetRect.width.coerceAtLeast(64)).let { if (it % 2 == 0) it else it + 1 }
        val evenH = (targetRect.height.coerceAtLeast(64)).let { if (it % 2 == 0) it else it + 1 }
        val safeFps = options.fps.coerceIn(5, 60)
        val captureMic = options.captureMic
        val captureSystemAudio = options.captureSystemAudio

        val dshowDevices = if (captureMic || captureSystemAudio) listWindowsDirectShowAudioDevices(ffmpeg) else emptyList()
        val micDevice = if (captureMic) dshowDevices.firstOrNull { "stereo mix" !in it.lowercase() && "virtual" !in it.lowercase() } else null
        val loopbackDevice = if (captureSystemAudio) dshowDevices.firstOrNull { "stereo mix" in it.lowercase() || "virtual-audio" in it.lowercase() || "cable" in it.lowercase() } else null

        val args = buildList {
            add(ffmpeg); add("-y")
            add("-f"); add("gdigrab")
            add("-framerate"); add(safeFps.toString())
            add("-offset_x"); add(targetRect.x.toString())
            add("-offset_y"); add(targetRect.y.toString())
            add("-video_size"); add("${evenW}x${evenH}")
            add("-i"); add("desktop")
            if (micDevice != null) {
                add("-f"); add("dshow"); add("-i"); add("audio=$micDevice")
            }
            if (loopbackDevice != null) {
                add("-f"); add("dshow"); add("-i"); add("audio=$loopbackDevice")
            }
            val audioInputs = listOfNotNull(micDevice, loopbackDevice).size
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

        val process = ProcessBuilder(args)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val id = nextRecId.getAndIncrement()
        activeRecordings[id] = WindowsRecordingProcess(process)
        id
    }

    override fun pauseVideoRecording(handle: Long) = Unit
    override fun resumeVideoRecording(handle: Long) = Unit
    override fun setVideoMicMuted(handle: Long, muted: Boolean) = Unit

    override fun stopVideoRecording(handle: Long): Result<Unit> = runCatching {
        val rec = activeRecordings.remove(handle) ?: error("Recording not found")
        runCatching {
            rec.process.outputStream.write('q'.code)
            rec.process.outputStream.flush()
        }
        val exited = rec.process.waitFor(8, TimeUnit.SECONDS)
        if (!exited) {
            rec.process.destroyForcibly()
            error("ffmpeg stop timeout")
        }
    }

    override fun getActiveBrowserTab(): ActiveBrowserTab? = runCatching {
        val script = """
            Add-Type -AssemblyName UIAutomationClient
            Add-Type -AssemblyName UIAutomationTypes
            ${'$'}root = [System.Windows.Automation.AutomationElement]::RootElement
            ${'$'}fg = [System.Windows.Automation.AutomationElement]::FocusedElement
            ${'$'}win = ${'$'}fg
            while (${'$'}win -ne ${'$'}null -and ${'$'}win.Current.ControlType -ne [System.Windows.Automation.ControlType]::Window) {
                ${'$'}win = [System.Windows.Automation.TreeWalker]::ControlViewWalker.GetParent(${'$'}win)
            }
            if (${'$'}win -ne ${'$'}null) {
                ${'$'}cond = New-Object System.Windows.Automation.PropertyCondition([System.Windows.Automation.AutomationElement]::ControlTypeProperty, [System.Windows.Automation.ControlType]::Edit)
                ${'$'}edits = ${'$'}win.FindAll([System.Windows.Automation.TreeScope]::Descendants, ${'$'}cond)
                foreach (${'$'}e in ${'$'}edits) {
                    ${'$'}vp = ${'$'}null
                    if (${'$'}e.TryGetCurrentPattern([System.Windows.Automation.ValuePattern]::Pattern, [ref]${'$'}vp)) {
                        ${'$'}v = ${'$'}vp.Current.Value
                        if (${'$'}v -match '^https?://' -or ${'$'}v -match '^[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}(/|$)') {
                            Write-Output ${'$'}v
                            Write-Output ${'$'}win.Current.Name
                            break
                        }
                    }
                }
            }
        """.trimIndent()
        val sysRoot = (System.getenv("SystemRoot") ?: "C:\\Windows").trimEnd('\\', '/')
        val psExe = "$sysRoot\\System32\\WindowsPowerShell\\v1.0\\powershell.exe"
        val proc = ProcessBuilder(psExe, "-NoProfile", "-NonInteractive", "-Command", script)
            .redirectErrorStream(true)
            .start()
        if (!proc.waitFor(4, TimeUnit.SECONDS)) {
            proc.destroyForcibly()
            return null
        }
        val lines = proc.inputStream.bufferedReader(Charsets.UTF_8).readLines().map { it.trim() }.filter { it.isNotEmpty() }
        val rawUrl = lines.firstOrNull() ?: return null
        val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
        ActiveBrowserTab(url = url, title = lines.getOrNull(1).orEmpty())
    }.getOrNull()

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
        val browserExe = findWindowsHeadlessBrowser()
            ?: error("Microsoft Edge ou Google Chrome requis sur Windows pour actualiser une carte Webclip")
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

    private fun toBufferedImage(img: java.awt.Image): BufferedImage {
        if (img is BufferedImage) return img
        val b = BufferedImage(img.getWidth(null), img.getHeight(null), BufferedImage.TYPE_INT_ARGB)
        val g = b.createGraphics()
        g.drawImage(img, 0, 0, null)
        g.dispose()
        return b
    }

    private fun listWindowsDirectShowAudioDevices(ffmpeg: String): List<String> = runCatching {
        val proc = ProcessBuilder(ffmpeg, "-list_devices", "true", "-f", "dshow", "-i", "dummy")
            .redirectErrorStream(true)
            .start()
        val output = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
        proc.waitFor(5, TimeUnit.SECONDS)
        val audioSection = output.lines()
        val devices = mutableListOf<String>()
        val quoteRegex = Regex(""""([^"]+)"\s*\(audio\)""")
        for (line in audioSection) {
            quoteRegex.find(line)?.groupValues?.getOrNull(1)?.let { devices += it }
        }
        devices
    }.getOrDefault(emptyList())

    private fun findWindowsHeadlessBrowser(): String? {
        val candidates = listOf(
            "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
            "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
            "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
            "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe",
        )
        return candidates.firstOrNull { File(it).isFile }
    }

    private fun resolveWindowsBinary(name: String): String? {
        val envOverride = System.getenv("NOTEELUS_${name.uppercase()}")?.trim()?.takeIf { it.isNotEmpty() }
        val dirs = listOfNotNull(envOverride) +
            System.getenv("PATH")?.split(File.pathSeparator).orEmpty()
                .map { File(it, "$name.exe").absolutePath }
        return dirs.firstOrNull { File(it).isFile }
    }

    private data class WindowsRecordingProcess(val process: Process)

    internal interface WinNativeUser32 : StdCallLibrary {
        fun GetClipboardSequenceNumber(): Int
        fun RegisterClipboardFormatW(lpszFormat: String): Int
        fun IsClipboardFormatAvailable(format: Int): Boolean
        fun SetWindowDisplayAffinity(hwnd: WinDef.HWND, dwAffinity: Int): Boolean

        companion object {
            val INSTANCE: WinNativeUser32 by lazy {
                Native.load("user32", WinNativeUser32::class.java, W32APIOptions.UNICODE_OPTIONS)
            }
        }
    }

    internal interface DwmapiLib : StdCallLibrary {
        fun DwmGetWindowAttribute(
            hwnd: WinDef.HWND,
            dwAttribute: Int,
            pvAttribute: WinDef.RECT,
            cbAttribute: Int,
        ): Int

        companion object {
            val INSTANCE: DwmapiLib by lazy {
                Native.load("dwmapi", DwmapiLib::class.java, W32APIOptions.DEFAULT_OPTIONS)
            }
        }
    }

    internal interface WinPsapiLib : StdCallLibrary {
        fun GetModuleBaseNameW(
            hProcess: WinNT.HANDLE,
            hModule: WinDef.HMODULE?,
            lpBaseName: CharArray,
            nSize: Int,
        ): Int

        companion object {
            val INSTANCE: WinPsapiLib by lazy {
                Native.load("psapi", WinPsapiLib::class.java, W32APIOptions.DEFAULT_OPTIONS)
            }
        }
    }

    companion object {
        private const val DWMWA_EXTENDED_FRAME_BOUNDS = 9
    }
}
