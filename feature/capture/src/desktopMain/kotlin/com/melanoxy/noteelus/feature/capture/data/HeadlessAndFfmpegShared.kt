package com.melanoxy.noteelus.feature.capture.data

import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

/** A platform that records from [VideoRecordingOptions]: the flag-by-flag overload forwards to it. */
internal interface ForwardingVideoCapturePlatform : DesktopCapturePlatform {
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
    ): Result<Long>
}

internal fun bufferedImageToBgraFrame(img: BufferedImage): BgraFrame {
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

/** Audio mix, scale and codec arguments that end an ffmpeg recording command, before the output path. */
internal fun MutableList<String>.addFfmpegEncodingArgs(audioInputs: Int, quality: CaptureVideoQuality) {
    if (audioInputs == 2) {
        add("-filter_complex"); add("[1:a][2:a]amix=inputs=2:duration=shortest[aout]")
        add("-map"); add("0:v"); add("-map"); add("[aout]")
    }
    val crf = when (quality) {
        CaptureVideoQuality.LOW -> "28"
        CaptureVideoQuality.MEDIUM -> "23"
        CaptureVideoQuality.HIGH -> "18"
    }
    val scaleFilter = when (quality) {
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
}

/** Webclip screenshot through a headless Chromium-family browser (Windows and Linux). */
internal fun captureHeadlessWebclipSnapshot(
    url: String,
    viewportW: Int,
    viewportH: Int,
    cropL: Double,
    cropT: Double,
    cropW: Double,
    cropH: Double,
    outPngPath: String,
    findBrowser: () -> String?,
    missingBrowserMessage: String,
): Result<String?> = runCatching {
    val safeUrl = WebUrlGuard.validatePublicHttpUrl(url) ?: error("URL non autorisée pour Webclip")
    val browserExe = findBrowser() ?: error(missingBrowserMessage)
    val profileDir = java.nio.file.Files.createTempDirectory("noteelus-webclip-profile-").toFile()
    val rawShot = File.createTempFile("noteelus-webclip-", ".png")
    var browser: Process? = null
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
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        browser = proc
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
        browser?.takeIf { it.isAlive }?.destroyForcibly()?.waitFor(2, TimeUnit.SECONDS)
        rawShot.delete()
        runCatching { profileDir.deleteRecursively() }
    }
}
