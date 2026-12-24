package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.awt.Color as AwtColor
import java.awt.Font as AwtFont
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class DesktopMediaEditorEngine : MediaEditorEngine {

    private val macNativeVideoExtensions = setOf("mp4", "m4v", "mov")

    private fun isMacNativeContainer(pathOrName: String): Boolean =
        pathOrName.substringAfterLast('.', "").lowercase(Locale.US) in macNativeVideoExtensions

    private val ffmpegPath: String? by lazy { resolveDesktopBinary("ffmpeg") }
    private val ffprobePath: String? by lazy { resolveDesktopBinary("ffprobe") }

    override val supportsVideoExport: Boolean
        get() = (PlatformUtil.current == Platform.MacOS && MacAvVideoPlayer.isAvailable) || ffmpegPath != null

    override val supportsVideoEffects: Boolean
        get() = (PlatformUtil.current == Platform.MacOS && MacAvVideoPlayer.isAvailable) || ffmpegPath != null

    override fun supportsVideoExportFor(fileName: String): Boolean =
        (PlatformUtil.current == Platform.MacOS && MacAvVideoPlayer.isAvailable && isMacNativeContainer(fileName)) ||
            ffmpegPath != null

    override suspend fun probeImageSize(bytes: ByteArray): Pair<Int, Int>? = withContext(Dispatchers.Default) {
        runCatching {
            val img = Image.makeFromEncoded(bytes)
            val exif = readImageExifOrientation(bytes)
            if (exifOrientationSwapsDimensions(exif)) img.height to img.width else img.width to img.height
        }.getOrNull()
    }

    override suspend fun decodeImagePreview(bytes: ByteArray, maxDimensionPx: Int): ImagePreviewData? =
        withContext(Dispatchers.Default) {
            runCatching {
                val src = Image.makeFromEncoded(bytes)
                val exif = readImageExifOrientation(bytes)
                val uprightW = if (exifOrientationSwapsDimensions(exif)) src.height else src.width
                val uprightH = if (exifOrientationSwapsDimensions(exif)) src.width else src.height
                if (uprightW <= 0 || uprightH <= 0) return@runCatching null

                val maxSide = maxOf(uprightW, uprightH)
                val scale = if (maxSide > maxDimensionPx && maxDimensionPx > 0) {
                    maxDimensionPx.toFloat() / maxSide.toFloat()
                } else {
                    1f
                }
                val dstW = (uprightW * scale).roundToInt().coerceAtLeast(1)
                val dstH = (uprightH * scale).roundToInt().coerceAtLeast(1)

                val surface = Surface.makeRasterN32Premul(dstW, dstH)
                val canvas = surface.canvas
                canvas.save()
                canvas.translate(dstW / 2f, dstH / 2f)
                canvas.scale(dstW.toFloat() / uprightW.toFloat(), dstH.toFloat() / uprightH.toFloat())
                applyExifOrientation(canvas, exif)
                canvas.drawImageRect(
                    src,
                    Rect.makeWH(src.width.toFloat(), src.height.toFloat()),
                    Rect.makeXYWH(-src.width / 2f, -src.height / 2f, src.width.toFloat(), src.height.toFloat()),
                    SamplingMode.MITCHELL,
                    Paint().apply { isAntiAlias = true },
                    true,
                )
                canvas.restore()

                val snapshot = surface.makeImageSnapshot()
                val bitmap = Bitmap.makeFromImage(snapshot).asComposeImageBitmap()
                ImagePreviewData(
                    bitmap = bitmap,
                    sourceWidth = uprightW,
                    sourceHeight = uprightH,
                )
            }.getOrNull()
        }

    override suspend fun applyImageEdit(
        bytes: ByteArray,
        originalName: String,
        spec: ImageEditSpec,
    ): EditedImageResult = withContext(Dispatchers.Default) {
        val src = Image.makeFromEncoded(bytes)
        val exif = readImageExifOrientation(bytes)
        val uprightW = if (exifOrientationSwapsDimensions(exif)) src.height else src.width
        val uprightH = if (exifOrientationSwapsDimensions(exif)) src.width else src.height
        val srcExt = originalName.substringAfterLast('.', "").lowercase().ifEmpty { "png" }

        if (spec.isIdentity) {
            return@withContext EditedImageResult(
                bytes = bytes,
                fileName = originalName,
                extension = srcExt,
                width = uprightW,
                height = uprightH,
            )
        }

        val (dispW, dispH) = spec.displayDimensions(uprightW, uprightH)
        val cropX = (spec.crop.left * dispW).roundToInt().coerceIn(0, (dispW - 1).coerceAtLeast(0))
        val cropY = (spec.crop.top * dispH).roundToInt().coerceIn(0, (dispH - 1).coerceAtLeast(0))
        val outW = (spec.crop.width * dispW).roundToInt().coerceIn(1, (dispW - cropX).coerceAtLeast(1))
        val outH = (spec.crop.height * dispH).roundToInt().coerceIn(1, (dispH - cropY).coerceAtLeast(1))

        val surface = Surface.makeRasterN32Premul(outW, outH)
        val canvas = surface.canvas
        canvas.save()
        canvas.translate(-cropX.toFloat(), -cropY.toFloat())
        canvas.translate(dispW / 2f, dispH / 2f)
        canvas.scale(if (spec.flipHorizontal) -1f else 1f, if (spec.flipVertical) -1f else 1f)
        if (spec.normalizedRotation != 0) {
            canvas.rotate(spec.normalizedRotation.toFloat())
        }
        applyExifOrientation(canvas, exif)
        canvas.drawImageRect(
            src,
            Rect.makeWH(src.width.toFloat(), src.height.toFloat()),
            Rect.makeXYWH(-src.width / 2f, -src.height / 2f, src.width.toFloat(), src.height.toFloat()),
            SamplingMode.MITCHELL,
            Paint().apply { isAntiAlias = true },
            true,
        )
        canvas.restore()

        val (targetExt, encodeFormat, quality) = when (srcExt) {
            "jpg", "jpeg" -> Triple(srcExt, EncodedImageFormat.JPEG, 92)
            else -> Triple("png", EncodedImageFormat.PNG, 100)
        }
        val (outName, outExt) = editedFileNameFor(originalName, targetExt)
        val encoded = checkNotNull(surface.makeImageSnapshot().encodeToData(encodeFormat, quality)) {
            "Failed to encode edited image"
        }.bytes

        EditedImageResult(
            bytes = encoded,
            fileName = outName,
            extension = outExt,
            width = outW,
            height = outH,
        )
    }

    private data class ProbedVideoMeta(
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val videoCodec: String? = null,
    )

    override suspend fun probeVideoAudioTracks(sourcePath: String): List<VideoAudioTrack> = withContext(Dispatchers.IO) {
        val ffprobe = ffprobePath ?: return@withContext emptyList()
        var process: Process? = null
        try {
            process = ProcessBuilder(
                ffprobe,
                "-v", "error",
                "-select_streams", "a",
                "-show_entries", "stream=codec_name,channels:stream_tags=language,title:stream_disposition=default",
                "-of", "default=noprint_wrappers=0",
                sourcePath,
            ).redirectError(ProcessBuilder.Redirect.DISCARD).start()

            val stdout = process.inputStream.bufferedReader().readText()
            val finished = process.waitFor(15, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@withContext emptyList()
            }
            if (process.exitValue() != 0) return@withContext emptyList()

            val tracks = mutableListOf<VideoAudioTrack>()
            var inStream = false
            var codec: String? = null
            var channels = 0
            var language: String? = null
            var title: String? = null
            var isDefault = false

            stdout.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                when (line) {
                    "[STREAM]" -> {
                        inStream = true
                        codec = null
                        channels = 0
                        language = null
                        title = null
                        isDefault = false
                    }
                    "[/STREAM]" -> {
                        if (inStream) {
                            tracks += VideoAudioTrack(
                                index = tracks.size,
                                language = language,
                                title = title,
                                codec = codec,
                                channels = channels,
                                isDefault = isDefault,
                            )
                            inStream = false
                        }
                    }
                    else -> if (inStream) {
                        val eq = line.indexOf('=')
                        if (eq > 0) {
                            val k = line.substring(0, eq).trim()
                            val v = line.substring(eq + 1).trim()
                            when {
                                k == "codec_name" && v.isNotEmpty() -> codec = v
                                k == "channels" -> v.toIntOrNull()?.let { channels = it }
                                k.equals("TAG:language", ignoreCase = true) && v.isNotEmpty() -> language = v
                                k.equals("TAG:title", ignoreCase = true) && v.isNotEmpty() -> title = v
                                k.equals("DISPOSITION:default", ignoreCase = true) -> isDefault = (v == "1")
                            }
                        }
                    }
                }
            }
            tracks
        } catch (e: CancellationException) {
            process?.destroyForcibly()
            throw e
        } catch (_: Throwable) {
            process?.destroyForcibly()
            emptyList()
        }
    }

    override suspend fun probeVideoPoster(sourcePath: String, maxWidth: Int, atMillis: Long): VideoPoster? =
        withContext(Dispatchers.IO) {
            val meta = probeVideoMetadata(sourcePath) ?: return@withContext null
            if (meta.durationMs <= 0L) return@withContext null
            val frame = extractVideoFrame(sourcePath, maxWidth, atMillis)
            VideoPoster(
                picture = frame,
                width = meta.width,
                height = meta.height,
                durationMillis = meta.durationMs,
            )
        }

    override suspend fun extractVideoFrame(sourcePath: String, maxWidth: Int, atMillis: Long): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val ffmpeg = ffmpegPath ?: return@withContext null
            val safeMaxW = maxWidth.coerceAtLeast(16)
            val firstAttempt = decodeSingleFrame(ffmpeg, sourcePath, safeMaxW, atMillis)
            if (firstAttempt != null || atMillis <= 500L) {
                firstAttempt
            } else {
                decodeSingleFrame(ffmpeg, sourcePath, safeMaxW, (atMillis - 500L).coerceAtLeast(0L))
            }
        }

    override suspend fun extractVideoThumbnails(
        sourcePath: String,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        if (timestampsMillis.isEmpty() || ffmpegPath == null) return emptyList()
        val semaphore = Semaphore(4)
        return coroutineScope {
            timestampsMillis.map { ts ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        extractVideoFrame(sourcePath, maxWidth, ts)
                    }
                }
            }.awaitAll()
        }
    }

    private fun probeVideoMetadata(sourcePath: String): ProbedVideoMeta? {
        val ffprobe = ffprobePath ?: return null
        var process: Process? = null
        try {
            process = ProcessBuilder(
                ffprobe,
                "-v", "error",
                "-select_streams", "v:0",
                "-show_entries", "stream=width,height,codec_name:stream_side_data=rotation:stream_tags=rotate:format=duration",
                "-of", "default=noprint_wrappers=1",
                sourcePath,
            ).redirectError(ProcessBuilder.Redirect.DISCARD).start()

            val stdout = process.inputStream.bufferedReader().readText()
            val finished = process.waitFor(15, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return null
            }
            if (process.exitValue() != 0) return null

            var width = 0
            var height = 0
            var durationMs = 0L
            var rotationDeg = 0
            var videoCodec: String? = null
            stdout.lineSequence().forEach { line ->
                val idx = line.indexOf('=')
                if (idx <= 0) return@forEach
                val key = line.substring(0, idx).trim()
                val value = line.substring(idx + 1).trim()
                when (key) {
                    "width" -> value.toIntOrNull()?.let { if (it > 0) width = it }
                    "height" -> value.toIntOrNull()?.let { if (it > 0) height = it }
                    "codec_name" -> if (value.isNotEmpty() && value != "N/A") videoCodec = value
                    "duration" -> value.toDoubleOrNull()?.let { sec ->
                        if (sec.isFinite() && sec > 0.0) {
                            durationMs = (sec * 1000.0).roundToLong()
                        }
                    }
                    "rotation", "TAG:rotate" -> value.toDoubleOrNull()?.let { deg ->
                        if (deg.isFinite()) rotationDeg = deg.roundToInt()
                    }
                }
            }
            if (width <= 0 || height <= 0 || durationMs <= 0L) return null
            val normRot = ((rotationDeg % 360) + 360) % 360
            return if (normRot == 90 || normRot == 270) {
                ProbedVideoMeta(width = height, height = width, durationMs = durationMs, videoCodec = videoCodec)
            } else {
                ProbedVideoMeta(width = width, height = height, durationMs = durationMs, videoCodec = videoCodec)
            }
        } catch (e: CancellationException) {
            process?.destroyForcibly()
            throw e
        } catch (_: Throwable) {
            process?.destroyForcibly()
            return null
        }
    }

    private fun decodeSingleFrame(
        ffmpeg: String,
        sourcePath: String,
        maxWidth: Int,
        atMillis: Long,
    ): ImageBitmap? {
        var process: Process? = null
        try {
            val secStr = String.format(Locale.US, "%.3f", atMillis.coerceAtLeast(0L) / 1000.0)
            val vf = "scale=max(2\\,trunc(min($maxWidth\\,iw)/2)*2):-2"
            process = ProcessBuilder(
                ffmpeg,
                "-v", "error",
                "-ss", secStr,
                "-i", sourcePath,
                "-frames:v", "1",
                "-vf", vf,
                "-f", "image2pipe",
                "-vcodec", "mjpeg",
                "-q:v", "4",
                "-",
            ).redirectError(ProcessBuilder.Redirect.DISCARD).start()

            val bytes = process.inputStream.readBytes()
            val finished = process.waitFor(15, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return null
            }
            if (process.exitValue() != 0 || bytes.isEmpty()) return null
            val img = Image.makeFromEncoded(bytes)
            return Bitmap.makeFromImage(img).asComposeImageBitmap()
        } catch (e: CancellationException) {
            process?.destroyForcibly()
            throw e
        } catch (_: Throwable) {
            process?.destroyForcibly()
            return null
        }
    }

    override suspend fun exportVideoSegments(
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        selectedAudioTrackIndex: Int?,
        onProgress: (Float) -> Unit,
    ): Result<Unit> {
        if (PlatformUtil.current == Platform.MacOS &&
            MacAvVideoPlayer.isAvailable &&
            isMacNativeContainer(sourcePath)
        ) {
            onProgress(0.1f)
            val res = MacAvVideoPlayer.exportVideoSegments(
                sourcePath = sourcePath,
                keptRanges = keptRanges,
                outputPath = outputPath,
                selectedAudioTrackIndex = selectedAudioTrackIndex,
            )
            if (res.isSuccess) {
                onProgress(1f)
                return res
            }
            if (ffmpegPath == null) return res
        }
        val ffmpeg = ffmpegPath
            ?: return Result.failure(IllegalStateException("ffmpeg is not available on this system"))
        return exportWithFfmpeg(ffmpeg, sourcePath, keptRanges, outputPath, selectedAudioTrackIndex, onProgress)
    }

    override suspend fun exportVideoWithEffects(
        sourcePath: String,
        keptRanges: List<LongRange>,
        effects: VideoEffectTimeline,
        outputPath: String,
        selectedAudioTrackIndex: Int?,
        onProgress: (Float) -> Unit,
    ): Result<Unit> {
        if (effects.isEmpty) {
            return exportVideoSegments(sourcePath, keptRanges, outputPath, selectedAudioTrackIndex, onProgress)
        }
        val plan = buildVideoExportPlan(keptRanges, effects)
        if (plan.clips.isEmpty()) {
            return Result.failure(IllegalArgumentException("No segments to export"))
        }
        if (PlatformUtil.current == Platform.MacOS &&
            MacAvVideoPlayer.isAvailable &&
            isMacNativeContainer(sourcePath)
        ) {
            onProgress(0.1f)
            val res = MacAvVideoPlayer.exportVideoWithEffects(
                sourcePath = sourcePath,
                plan = plan,
                outputPath = outputPath,
                selectedAudioTrackIndex = selectedAudioTrackIndex,
            )
            if (res.isSuccess) {
                onProgress(1f)
                return res
            }
            if (ffmpegPath == null) return res
        }
        val ffmpeg = ffmpegPath
            ?: return Result.failure(IllegalStateException("ffmpeg is not available on this system"))
        return exportWithEffectsFfmpeg(ffmpeg, sourcePath, plan, outputPath, selectedAudioTrackIndex, onProgress)
    }

    private fun buildAtempoFilterChain(speed: Float): String {
        val parts = mutableListOf<String>()
        var remaining = speed.toDouble().coerceIn(0.25, 4.0)
        while (remaining > 2.0) {
            parts += "atempo=2.0"
            remaining /= 2.0
        }
        while (remaining < 0.5) {
            parts += "atempo=0.5"
            remaining /= 0.5
        }
        parts += String.format(Locale.US, "atempo=%.4f", remaining)
        return parts.joinToString(",")
    }

    private fun renderTextEffectOverlayPng(
        eff: VideoEffectSpan,
        videoW: Int,
        videoH: Int,
        outFile: File,
    ): Pair<Int, Int>? {
        val rawText = eff.text
        if (rawText.isBlank() || videoW <= 2 || videoH <= 2) return null
        val scale = eff.intensity.coerceIn(0.5f, 2.0f)
        val fontSizePx = (videoH * 0.052f * scale).coerceAtLeast(12f)
        val font = AwtFont(AwtFont.SANS_SERIF, AwtFont.BOLD, fontSizePx.roundToInt().coerceAtLeast(12))
        val hPad = fontSizePx * 0.52f
        val vPad = fontSizePx * 0.24f
        val cornerRadius = fontSizePx * 0.32f
        val margin = (videoH * 0.03f).coerceAtLeast(4f)
        val maxTextW = (videoW - 2f * (margin + hPad)).coerceAtLeast(40f)

        val scratch = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
        val scratchG = scratch.createGraphics()
        val lines = mutableListOf<String>()
        val fm = try {
            scratchG.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            scratchG.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            scratchG.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
            scratchG.font = font
            val metrics = scratchG.fontMetrics
            for (para in rawText.replace("\r\n", "\n").split('\n')) {
                if (para.isEmpty()) {
                    lines += ""
                    continue
                }
                val words = para.split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (words.isEmpty()) {
                    lines += ""
                    continue
                }
                var current = ""
                for (word in words) {
                    val candidate = if (current.isEmpty()) word else "$current $word"
                    if (current.isEmpty() || metrics.stringWidth(candidate) <= maxTextW) {
                        current = candidate
                    } else {
                        lines += current
                        current = word
                    }
                }
                if (current.isNotEmpty()) lines += current
            }
            metrics
        } finally {
            scratchG.dispose()
        }
        if (lines.isEmpty()) return null

        val textW = lines.maxOf { fm.stringWidth(it) }.toFloat().coerceAtLeast(4f).coerceAtMost(maxTextW)
        val lineH = fm.height.toFloat().coerceAtLeast(fontSizePx)
        val textH = lineH * lines.size
        val boxW = textW + 2f * hPad
        val boxH = textH + 2f * vPad
        val shadowPad = if (eff.textBackground) 2 else (fontSizePx * 0.36f).coerceAtLeast(4f).roundToInt()
        val imgW = (kotlin.math.ceil(boxW).toInt() + shadowPad * 2).coerceIn(1, videoW)
        val imgH = (kotlin.math.ceil(boxH).toInt() + shadowPad * 2).coerceIn(1, videoH)

        val argb = eff.textColorArgb
        val a = ((argb ushr 24) and 0xFF).let { if (it <= 2) 255 else it }
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val lum = 0.299 * (r / 255.0) + 0.587 * (g / 255.0) + 0.114 * (b / 255.0)
        val isDark = lum < 0.35

        val img = BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB)
        val g2 = img.createGraphics()
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
            g2.font = font
            if (eff.textBackground) {
                g2.color = if (isDark) AwtColor(255, 255, 255, 224) else AwtColor(17, 24, 39, 189)
                val arc = (cornerRadius * 2f).coerceAtMost(minOf(boxW, boxH))
                g2.fill(RoundRectangle2D.Float(shadowPad.toFloat(), shadowPad.toFloat(), boxW, boxH, arc, arc))
            }
            val fgColor = AwtColor(r, g, b, a)
            val shColor = if (isDark) AwtColor(255, 255, 255, 217) else AwtColor(0, 0, 0, 217)
            val shOffset = (fontSizePx * 0.06f).coerceAtLeast(1f)
            val baselineStart = shadowPad + vPad + fm.ascent
            lines.forEachIndexed { idx, line ->
                val lw = fm.stringWidth(line)
                val lx = shadowPad + (boxW - lw) * 0.5f
                val ly = baselineStart + idx * lineH
                if (!eff.textBackground) {
                    g2.color = shColor
                    g2.drawString(line, lx, ly + shOffset)
                }
                g2.color = fgColor
                g2.drawString(line, lx, ly)
            }
        } finally {
            g2.dispose()
        }

        if (!ImageIO.write(img, "png", outFile)) return null
        val maxLeft = (videoW - boxW - margin).coerceAtLeast(margin)
        val maxTop = (videoH - boxH - margin).coerceAtLeast(margin)
        val boxLeft = (eff.focusX * videoW - boxW * 0.5f).coerceIn(margin, maxLeft)
        val boxTop = (eff.focusY * videoH - boxH * 0.5f).coerceIn(margin, maxTop)
        val overlayX = (boxLeft - shadowPad).roundToInt().coerceIn(0, (videoW - imgW).coerceAtLeast(0))
        val overlayY = (boxTop - shadowPad).roundToInt().coerceIn(0, (videoH - imgH).coerceAtLeast(0))
        return overlayX to overlayY
    }

    private suspend fun exportWithEffectsFfmpeg(
        ffmpeg: String,
        sourcePath: String,
        plan: VideoExportPlan,
        outputPath: String,
        selectedAudioTrackIndex: Int?,
        onProgress: (Float) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        onProgress(0.05f)
        File(outputPath).parentFile?.mkdirs()
        val audioTracks = probeVideoAudioTracks(sourcePath)
        val includeAudio = selectedAudioTrackIndex != -1 && (audioTracks.isNotEmpty() || selectedAudioTrackIndex == null)
        val selectedAudioTrack = if (includeAudio && audioTracks.isNotEmpty()) {
            val defaultIdx = audioTracks.indexOfFirst { it.isDefault }.takeIf { it >= 0 } ?: 0
            val targetIdx = (selectedAudioTrackIndex ?: defaultIdx).coerceIn(0, audioTracks.lastIndex)
            audioTracks[targetIdx]
        } else null

        val formatSec: (Long) -> String = { ms -> String.format(Locale.US, "%.3f", ms / 1000.0) }
        val workDir = try {
            val attrs = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))
            Files.createTempDirectory("noteelus-fx-", attrs).toFile()
        } catch (_: UnsupportedOperationException) {
            Files.createTempDirectory("noteelus-fx-").toFile()
        }
        try {
            val clipFiles = mutableListOf<File>()
            plan.clips.forEachIndexed { idx, clip ->
                val clipFile = if (plan.clips.size == 1 && !plan.hasVisualEffects) {
                    File(outputPath)
                } else {
                    File(workDir, "clip_$idx.mp4")
                }
                val startMs = clip.startMs.coerceAtLeast(0L)
                val durMs = clip.sourceDurationMs.coerceAtLeast(1L)
                val preSeekMs = (startMs - 2_000L).coerceAtLeast(0L)
                val fineSeekMs = startMs - preSeekMs
                val spd = clip.speed.coerceIn(0.25f, 4f)
                val fineSec = formatSec(fineSeekMs)
                val durSec = formatSec(durMs)
                val vf = buildString {
                    append("trim=start=$fineSec:duration=$durSec")
                    append(String.format(Locale.US, ",setpts=(PTS-STARTPTS)/%.4f", spd))
                    append(",scale=trunc(iw/2)*2:trunc(ih/2)*2")
                    if (plan.hasSpeedChanges) {
                        append(",fps=30")
                    }
                }
                val audioArgs = if (!includeAudio) {
                    listOf("-an")
                } else {
                    val mapSpec = if (selectedAudioTrack != null) "0:a:${selectedAudioTrack.index}" else "0:a:0?"
                    val af = buildString {
                        append("atrim=start=$fineSec:duration=$durSec,asetpts=PTS-STARTPTS,aresample=async=1:first_pts=0")
                        if (abs(spd - 1f) > 0.01f) {
                            append(",${buildAtempoFilterChain(spd)}")
                        }
                    }
                    listOf("-map", mapSpec, "-af", af, "-c:a", "aac", "-b:a", "192k", "-ar", "48000", "-ac", "2")
                }
                val encoderCandidates = if (PlatformUtil.current == Platform.MacOS) {
                    listOf(
                        listOf("-c:v", "h264_videotoolbox", "-q:v", "80"),
                        listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "17"),
                    )
                } else {
                    listOf(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "17"))
                }
                var lastRes: Result<Unit>? = null
                for (vcArgs in encoderCandidates) {
                    val cmd = mutableListOf(ffmpeg, "-y", "-v", "error")
                    if (preSeekMs > 0L) cmd += listOf("-ss", formatSec(preSeekMs))
                    cmd += listOf("-i", sourcePath)
                    cmd += listOf(
                        "-map", "0:v:0",
                        "-sn", "-dn",
                        "-vf", vf,
                        "-pix_fmt", "yuv420p",
                        "-video_track_timescale", "90000",
                        "-avoid_negative_ts", "make_zero",
                    )
                    cmd += vcArgs
                    cmd += audioArgs
                    if (!plan.hasVisualEffects && plan.clips.size == 1) {
                        cmd += listOf("-movflags", "+faststart")
                    }
                    cmd += clipFile.absolutePath
                    lastRes = runFfmpegCommand(cmd, clipFile)
                    if (lastRes.isSuccess) break
                }
                if (lastRes?.isSuccess != true) {
                    runCatching { File(outputPath).delete() }
                    return@withContext lastRes ?: Result.failure(IllegalStateException("ffmpeg clip encode failed"))
                }
                clipFiles += clipFile
                onProgress(0.05f + 0.55f * ((idx + 1).toFloat() / plan.clips.size.toFloat()))
            }

            if (!plan.hasVisualEffects) {
                if (plan.clips.size == 1) {
                    onProgress(1f)
                    return@withContext Result.success(Unit)
                }
                val concatFile = File(workDir, "concat.txt")
                concatFile.writeText(clipFiles.joinToString("\n") { "file '${it.absolutePath.replace("'", "'\\''")}'" })
                val res = runFfmpegCommand(
                    listOf(ffmpeg, "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", concatFile.absolutePath, "-c", "copy", "-movflags", "+faststart", outputPath),
                    File(outputPath),
                )
                if (res.isSuccess) onProgress(1f)
                return@withContext res
            }

            val baseVideo = if (clipFiles.size == 1) {
                clipFiles.first()
            } else {
                val concatFile = File(workDir, "concat.txt")
                concatFile.writeText(clipFiles.joinToString("\n") { "file '${it.absolutePath.replace("'", "'\\''")}'" })
                val joined = File(workDir, "joined.mp4")
                val joinRes = runFfmpegCommand(
                    listOf(ffmpeg, "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", concatFile.absolutePath, "-c", "copy", joined.absolutePath),
                    joined,
                )
                if (joinRes.isFailure) return@withContext joinRes
                joined
            }

            val baseMeta = probeVideoMetadata(baseVideo.absolutePath)
            val w = (baseMeta?.width ?: 1280).let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)
            val h = (baseMeta?.height ?: 720).let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)

            // Build filter_complex chain: BLUR -> SPOTLIGHT -> ZOOM
            val chains = mutableListOf<String>()
            var cur = "[0:v]"
            var stage = 0
            val blurs = plan.visualEffects.filter { it.type == VideoEffectType.BLUR }
            for (eff in blurs) {
                val s = formatSec(eff.startMs)
                val e = formatSec(eff.endMs)
                val rw = (eff.regionWidth * w).roundToInt().coerceIn(8, w).let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)
                val rh = (eff.regionHeight * h).roundToInt().coerceIn(8, h).let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)
                val rx = (eff.focusX * w - rw * 0.5f).roundToInt().coerceIn(0, (w - rw).coerceAtLeast(0))
                val ry = (eff.focusY * h - rh * 0.5f).roundToInt().coerceIn(0, (h - rh).coerceAtLeast(0))
                // In yuv420p chroma planes are half-resolution, so boxblur requires radius < min(rw, rh) / 4.
                val maxRadius = (minOf(rw, rh) / 4 - 1).coerceAtLeast(1)
                val rad = (4f + 16f * eff.intensity.coerceIn(0.1f, 1f)).roundToInt().coerceIn(1, maxRadius)
                val a = "b${stage}a"
                val b = "b${stage}b"
                val bl = "b${stage}l"
                val out = "v${stage}"
                chains += "${cur}split=2[$a][$b]"
                chains += "[$b]crop=$rw:$rh:$rx:$ry,boxblur=luma_radius=$rad:luma_power=2:chroma_radius=$rad:chroma_power=2[$bl]"
                chains += "[$a][$bl]overlay=$rx:$ry:enable='between(t,$s,$e)'[$out]"
                cur = "[$out]"
                stage++
            }
            val spots = plan.visualEffects.filter { it.type == VideoEffectType.SPOTLIGHT }
            for (eff in spots) {
                val s = formatSec(eff.startMs)
                val e = formatSec(eff.endMs)
                val rw = (eff.regionWidth * w).roundToInt().coerceIn(8, w).let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)
                val rh = (eff.regionHeight * h).roundToInt().coerceIn(8, h).let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)
                val rx = (eff.focusX * w - rw * 0.5f).roundToInt().coerceIn(0, (w - rw).coerceAtLeast(0))
                val ry = (eff.focusY * h - rh * 0.5f).roundToInt().coerceIn(0, (h - rh).coerceAtLeast(0))
                val alpha = String.format(Locale.US, "%.2f", eff.intensity.coerceIn(0.1f, 0.9f))
                val a = "s${stage}a"
                val b = "s${stage}b"
                val dm = "s${stage}d"
                val lt = "s${stage}l"
                val out = "v${stage}"
                chains += "${cur}split=2[$a][$b]"
                chains += "[$a]drawbox=x=0:y=0:w=iw:h=ih:color=black@$alpha:t=fill:enable='between(t,$s,$e)'[$dm]"
                chains += "[$b]crop=$rw:$rh:$rx:$ry[$lt]"
                chains += "[$dm][$lt]overlay=$rx:$ry:enable='between(t,$s,$e)'[$out]"
                cur = "[$out]"
                stage++
            }
            val zooms = plan.visualEffects.filter { it.type == VideoEffectType.ZOOM }
            for (eff in zooms) {
                val sSec = eff.startMs.toDouble() / 1000.0
                val eSec = eff.endMs.toDouble() / 1000.0
                val durSec = (eSec - sSec).coerceAtLeast(0.05)
                val trSec = minOf(eff.transitionMs.toDouble() / 1000.0, durSec * 0.5).coerceAtLeast(0.01)
                val z = eff.intensity.coerceIn(1.05f, 4.0f)
                val fx = eff.focusX.coerceIn(0f, 1f)
                val fy = eff.focusY.coerceIn(0f, 1f)
                val pExpr = String.format(
                    Locale.US,
                    "between(t,%.3f,%.3f)*min(clip((t-%.3f)/%.3f,0,1),clip((%.3f-t)/%.3f,0,1))",
                    sSec, eSec, sSec, trSec, eSec, trSec,
                )
                val scaleExpr = String.format(Locale.US, "1+(%.4f)*%s", z - 1f, pExpr)
                val out = "v${stage}"
                chains += "${cur}scale=eval=frame:w='trunc((iw*($scaleExpr))/2)*2':h='trunc((ih*($scaleExpr))/2)*2',crop=$w:$h:x='max(0,min(iw-$w,(iw-$w)*%.4f))':y='max(0,min(ih-$h,(ih-$h)*%.4f))'[$out]".format(Locale.US, fx, fy)
                cur = "[$out]"
                stage++
            }
            val extraInputFiles = mutableListOf<File>()
            val texts = plan.visualEffects.filter { it.type == VideoEffectType.TEXT && it.text.isNotBlank() }
            texts.forEachIndexed { idx, eff ->
                val pngFile = File(workDir, "text_${idx}.png")
                val pos = renderTextEffectOverlayPng(eff, w, h, pngFile) ?: return@forEachIndexed
                extraInputFiles += pngFile
                val inputIndex = extraInputFiles.size
                val s = formatSec(eff.startMs)
                val e = formatSec(eff.endMs)
                val out = "v${stage}"
                chains += "${cur}[${inputIndex}:v]overlay=${pos.first}:${pos.second}:eof_action=repeat:enable='between(t,$s,$e)'[$out]"
                cur = "[$out]"
                stage++
            }
            val filterComplex = chains.joinToString(";")
            val finalVideoPad = cur
            val vcCandidates = if (PlatformUtil.current == Platform.MacOS) {
                listOf(
                    listOf("-c:v", "h264_videotoolbox", "-q:v", "80"),
                    listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "17"),
                )
            } else {
                listOf(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "17"))
            }
            var finalRes: Result<Unit>? = null
            for (vc in vcCandidates) {
                val cmd = buildList {
                    addAll(listOf(ffmpeg, "-y", "-v", "error", "-i", baseVideo.absolutePath))
                    extraInputFiles.forEach { png ->
                        addAll(listOf("-i", png.absolutePath))
                    }
                    addAll(listOf("-filter_complex", filterComplex, "-map", finalVideoPad, "-map", "0:a?"))
                    addAll(vc)
                    addAll(listOf("-pix_fmt", "yuv420p", "-c:a", "copy", "-movflags", "+faststart", outputPath))
                }
                finalRes = runFfmpegCommand(cmd, File(outputPath))
                if (finalRes.isSuccess) break
            }
            if (finalRes?.isSuccess == true) onProgress(1f)
            finalRes ?: Result.failure(IllegalStateException("ffmpeg effects pass failed"))
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    private fun isMp4CopyableVideoCodec(codec: String?): Boolean =
        codec?.lowercase(Locale.US) in setOf("h264", "hevc")

    private fun isMp4CopyableAudioCodec(codec: String?): Boolean =
        codec?.lowercase(Locale.US) in setOf("aac", "mp3", "alac")

    private fun videoTagArgs(codec: String?): List<String> =
        if (codec.equals("hevc", ignoreCase = true)) listOf("-tag:v", "hvc1") else emptyList()

    private suspend fun tryExportLosslessWithFfmpeg(
        ffmpeg: String,
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        meta: ProbedVideoMeta?,
        selectedAudioTrack: VideoAudioTrack?,
        includeAudio: Boolean,
        onProgress: (Float) -> Unit,
    ): Boolean {
        val videoCodec = meta?.videoCodec
        if (!isMp4CopyableVideoCodec(videoCodec)) return false

        val audioMapArgs = if (includeAudio && selectedAudioTrack != null) {
            val codecArgs = if (isMp4CopyableAudioCodec(selectedAudioTrack.codec)) {
                listOf("-c:a", "copy")
            } else {
                listOf("-c:a", "aac", "-b:a", "192k", "-ar", "48000", "-ac", "2")
            }
            listOf("-map", "0:a:${selectedAudioTrack.index}") + codecArgs
        } else {
            listOf("-an")
        }

        // Fast Path 1: Whole-video lossless container remux (e.g. MKV -> MP4 audio track switch with no cuts)
        val durationMs = meta?.durationMs ?: 0L
        val isWholeVideo = keptRanges.size == 1 &&
            keptRanges[0].first <= 50L &&
            durationMs > 0L &&
            keptRanges[0].last >= durationMs - 250L
        if (isWholeVideo) {
            val remuxCmd = buildList {
                addAll(listOf(ffmpeg, "-y", "-v", "error", "-i", sourcePath, "-map", "0:v:0"))
                addAll(audioMapArgs)
                addAll(listOf("-sn", "-dn", "-c:v", "copy"))
                addAll(videoTagArgs(videoCodec))
                addAll(listOf("-movflags", "+faststart", outputPath))
            }
            val res = runFfmpegCommand(remuxCmd, File(outputPath))
            if (res.isSuccess) {
                onProgress(1f)
                return true
            }
        }
        return false
    }

    override suspend fun exportVideoPreview(
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        selectedAudioTrackIndex: Int?,
        maxWidth: Int,
    ): Result<Unit> {
        val ffmpeg = ffmpegPath
            ?: return Result.failure(IllegalStateException("ffmpeg is not available on this system"))
        val safeMaxW = maxWidth.coerceAtLeast(16)
        return exportRangesWithFfmpeg(
            ffmpeg = ffmpeg,
            sourcePath = sourcePath,
            keptRanges = keptRanges,
            outputPath = outputPath,
            selectedAudioTrackIndex = selectedAudioTrackIndex,
            vfFilter = "scale=max(2\\,trunc(min($safeMaxW\\,iw)/2)*2):-2",
            macQuality = 62,
            x264Preset = "ultrafast",
            x264Crf = 24,
            audioBitrate = "128k",
            onProgress = {},
        )
    }

    private suspend fun exportWithFfmpeg(
        ffmpeg: String,
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        selectedAudioTrackIndex: Int?,
        onProgress: (Float) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (keptRanges.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No segments to export"))
        }
        onProgress(0.05f)
        File(outputPath).parentFile?.mkdirs()

        val meta = probeVideoMetadata(sourcePath)
        val audioTracks = probeVideoAudioTracks(sourcePath)
        val includeAudio = selectedAudioTrackIndex != -1 && (audioTracks.isNotEmpty() || selectedAudioTrackIndex == null)
        val selectedAudioTrack = if (includeAudio && audioTracks.isNotEmpty()) {
            val defaultIdx = audioTracks.indexOfFirst { it.isDefault }.takeIf { it >= 0 } ?: 0
            val targetIdx = (selectedAudioTrackIndex ?: defaultIdx).coerceIn(0, audioTracks.lastIndex)
            audioTracks[targetIdx]
        } else {
            null
        }

        if (tryExportLosslessWithFfmpeg(
                ffmpeg = ffmpeg,
                sourcePath = sourcePath,
                keptRanges = keptRanges,
                outputPath = outputPath,
                meta = meta,
                selectedAudioTrack = selectedAudioTrack,
                includeAudio = includeAudio,
                onProgress = onProgress,
            )
        ) {
            return@withContext Result.success(Unit)
        }

        exportRangesWithFfmpeg(
            ffmpeg = ffmpeg,
            sourcePath = sourcePath,
            keptRanges = keptRanges,
            outputPath = outputPath,
            selectedAudioTrackIndex = selectedAudioTrackIndex,
            vfFilter = "scale=trunc(iw/2)*2:trunc(ih/2)*2",
            macQuality = 80,
            x264Preset = "veryfast",
            x264Crf = 17,
            audioBitrate = "192k",
            preProbedTracks = audioTracks,
            onProgress = onProgress,
        )
    }

    private suspend fun exportRangesWithFfmpeg(
        ffmpeg: String,
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        selectedAudioTrackIndex: Int?,
        vfFilter: String,
        macQuality: Int,
        x264Preset: String,
        x264Crf: Int,
        audioBitrate: String,
        preProbedTracks: List<VideoAudioTrack>? = null,
        onProgress: (Float) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (keptRanges.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No segments to export"))
        }
        File(outputPath).parentFile?.mkdirs()

        val audioTracks = preProbedTracks ?: probeVideoAudioTracks(sourcePath)
        val includeAudio = selectedAudioTrackIndex != -1 && (audioTracks.isNotEmpty() || selectedAudioTrackIndex == null)
        val selectedAudioTrack = if (includeAudio && audioTracks.isNotEmpty()) {
            val defaultIdx = audioTracks.indexOfFirst { it.isDefault }.takeIf { it >= 0 } ?: 0
            val targetIdx = (selectedAudioTrackIndex ?: defaultIdx).coerceIn(0, audioTracks.lastIndex)
            audioTracks[targetIdx]
        } else {
            null
        }

        var workDir: File? = null
        try {
            val reencodeAudioArgs = if (!includeAudio) {
                listOf("-an")
            } else if (selectedAudioTrack != null) {
                listOf(
                    "-map", "0:a:${selectedAudioTrack.index}",
                    "-af", "aresample=async=1:first_pts=0",
                    "-c:a", "aac", "-b:a", audioBitrate, "-ar", "48000", "-ac", "2",
                )
            } else {
                listOf(
                    "-map", "0:a:0?",
                    "-af", "aresample=async=1:first_pts=0",
                    "-c:a", "aac", "-b:a", audioBitrate, "-ar", "48000", "-ac", "2",
                )
            }

            val formatSec: (Long) -> String = { ms -> String.format(Locale.US, "%.3f", ms / 1000.0) }
            val encodeSegment: (LongRange, File, Boolean) -> Result<Unit> = { range, targetFile, faststart ->
                val startMs = range.first.coerceAtLeast(0L)
                val durMs = (range.last - range.first).coerceAtLeast(1L)
                val preSeekMs = (startMs - 2_000L).coerceAtLeast(0L)
                val fineSeekMs = startMs - preSeekMs

                val encoderCandidates = if (PlatformUtil.current == Platform.MacOS) {
                    listOf(
                        listOf("-c:v", "h264_videotoolbox", "-q:v", macQuality.toString()),
                        listOf("-c:v", "libx264", "-preset", x264Preset, "-crf", x264Crf.toString()),
                    )
                } else {
                    listOf(listOf("-c:v", "libx264", "-preset", x264Preset, "-crf", x264Crf.toString()))
                }

                var lastError: Result<Unit>? = null
                for (videoCodecArgs in encoderCandidates) {
                    val cmd = mutableListOf(
                        ffmpeg,
                        "-y",
                        "-v", "error",
                    )
                    if (preSeekMs > 0L) {
                        cmd += listOf("-ss", formatSec(preSeekMs))
                    }
                    cmd += listOf("-i", sourcePath)
                    if (fineSeekMs > 0L) {
                        cmd += listOf("-ss", formatSec(fineSeekMs))
                    }
                    cmd += listOf(
                        "-t", formatSec(durMs),
                        "-map", "0:v:0",
                        "-sn", "-dn",
                        "-vf", vfFilter,
                        "-pix_fmt", "yuv420p",
                        "-g", "48",
                        "-video_track_timescale", "90000",
                        "-avoid_negative_ts", "make_zero",
                    )
                    cmd += videoCodecArgs
                    cmd += reencodeAudioArgs
                    if (faststart) {
                        cmd += listOf("-movflags", "+faststart")
                    }
                    cmd += targetFile.absolutePath

                    val runRes = runFfmpegCommand(cmd, targetFile)
                    if (runRes.isSuccess) {
                        lastError = runRes
                        break
                    } else {
                        lastError = runRes
                    }
                }
                lastError ?: Result.failure(IllegalStateException("ffmpeg segment export failed"))
            }

            if (keptRanges.size == 1) {
                val res = encodeSegment(keptRanges.first(), File(outputPath), true)
                if (res.isSuccess) {
                    onProgress(1f)
                }
                return@withContext res
            }

            workDir = try {
                val attrs = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))
                Files.createTempDirectory("noteelus-ffmpeg-", attrs).toFile()
            } catch (_: UnsupportedOperationException) {
                Files.createTempDirectory("noteelus-ffmpeg-").toFile()
            }
            val segmentFiles = mutableListOf<File>()
            keptRanges.forEachIndexed { idx, range ->
                val segFile = File(workDir, "seg_$idx.mp4")
                val res = encodeSegment(range, segFile, false)
                if (res.isFailure) {
                    runCatching { File(outputPath).delete() }
                    return@withContext res
                }
                segmentFiles += segFile
                onProgress(0.1f + 0.75f * ((idx + 1).toFloat() / keptRanges.size.toFloat()))
            }

            val concatFile = File(workDir, "concat.txt")
            concatFile.writeText(
                segmentFiles.joinToString("\n") { seg ->
                    val escaped = seg.absolutePath.replace("'", "'\\''")
                    "file '$escaped'"
                }
            )
            val concatCmd = listOf(
                ffmpeg,
                "-y",
                "-v", "error",
                "-f", "concat",
                "-safe", "0",
                "-i", concatFile.absolutePath,
                "-c", "copy",
                "-movflags", "+faststart",
                outputPath,
            )
            val concatRes = runFfmpegCommand(concatCmd, File(outputPath))
            if (concatRes.isSuccess) {
                onProgress(1f)
            }
            concatRes
        } catch (e: CancellationException) {
            runCatching { File(outputPath).delete() }
            throw e
        } catch (t: Throwable) {
            runCatching { File(outputPath).delete() }
            Result.failure(t)
        } finally {
            runCatching { workDir?.deleteRecursively() }
        }
    }

    private fun runFfmpegCommand(cmd: List<String>, outputFile: File): Result<Unit> {
        var process: Process? = null
        return try {
            process = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            val exit = process.waitFor()
            if (exit == 0 && outputFile.exists() && outputFile.length() > 0L) {
                Result.success(Unit)
            } else {
                runCatching { outputFile.delete() }
                Result.failure(IllegalStateException("ffmpeg failed ($exit): ${output.takeLast(300)}"))
            }
        } catch (e: CancellationException) {
            process?.destroyForcibly()
            runCatching { outputFile.delete() }
            throw e
        } catch (t: Throwable) {
            process?.destroyForcibly()
            runCatching { outputFile.delete() }
            Result.failure(t)
        }
    }
}

fun applyExifOrientation(canvas: Canvas, orientation: Int) {
    when (orientation) {
        2 -> canvas.scale(-1f, 1f)
        3 -> canvas.rotate(180f)
        4 -> canvas.scale(1f, -1f)
        5 -> {
            canvas.scale(-1f, 1f)
            canvas.rotate(90f)
        }
        6 -> canvas.rotate(90f)
        7 -> {
            canvas.scale(-1f, 1f)
            canvas.rotate(270f)
        }
        8 -> canvas.rotate(270f)
    }
}

fun resolveDesktopBinary(name: String): String? {
    val envOverride = System.getenv("NOTEELUS_${name.uppercase(Locale.US)}")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    val platformDirs = when (PlatformUtil.current) {
        Platform.MacOS -> listOf("/opt/homebrew/bin", "/usr/local/bin", "/opt/local/bin", "/usr/bin")
        Platform.Linux -> listOf("/usr/local/bin", "/usr/bin", "/snap/bin")
        else -> emptyList()
    }
    val pathDirs = System.getenv("PATH")
        ?.split(File.pathSeparator)
        ?.filter { it.isNotBlank() }
        .orEmpty()

    val candidates = buildList {
        if (envOverride != null) add(envOverride)
        val fileNames = if (PlatformUtil.current == Platform.Windows) {
            listOf("$name.exe", name)
        } else {
            listOf(name)
        }
        for (dir in platformDirs + pathDirs) {
            for (fileName in fileNames) {
                add(File(dir, fileName).absolutePath)
            }
        }
    }.distinct()

    for (candidate in candidates) {
        val file = File(candidate)
        if (!file.isFile || !file.canExecute()) continue
        var proc: Process? = null
        val ok = runCatching {
            proc = ProcessBuilder(candidate, "-version")
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            val finished = proc!!.waitFor(5, TimeUnit.SECONDS)
            if (!finished) {
                proc!!.destroyForcibly()
                false
            } else {
                proc!!.exitValue() == 0
            }
        }.getOrElse {
            proc?.destroyForcibly()
            false
        }
        if (ok) return candidate
    }
    return null
}
