package com.melanoxy.noteelus.data.services

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.Platform
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.PlatformUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

class DesktopMediaEditorEngine : MediaEditorEngine {

    private val hasFfmpeg: Boolean by lazy {
        if (PlatformUtil.current == Platform.MacOS && MacAvVideoPlayer.isAvailable) {
            true
        } else {
            runCatching {
                val proc = ProcessBuilder("ffmpeg", "-version")
                    .redirectErrorStream(true)
                    .start()
                proc.waitFor() == 0
            }.getOrDefault(false)
        }
    }

    override val supportsVideoExport: Boolean
        get() = (PlatformUtil.current == Platform.MacOS && MacAvVideoPlayer.isAvailable) || hasFfmpeg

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

    override suspend fun exportVideoSegments(
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        onProgress: (Float) -> Unit,
    ): Result<Unit> {
        if (PlatformUtil.current == Platform.MacOS && MacAvVideoPlayer.isAvailable) {
            onProgress(0.1f)
            val res = MacAvVideoPlayer.exportVideoSegments(sourcePath, keptRanges, outputPath)
            if (res.isSuccess) onProgress(1f)
            return res
        }
        if (!hasFfmpeg) {
            return Result.failure(IllegalStateException("ffmpeg is not available on this system"))
        }
        return exportWithFfmpeg(sourcePath, keptRanges, outputPath, onProgress)
    }

    private suspend fun exportWithFfmpeg(
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        onProgress: (Float) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (keptRanges.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No segments to export"))
        }
        val hasAudio = runCatching {
            val probe = ProcessBuilder(
                "ffprobe", "-v", "error", "-select_streams", "a",
                "-show_entries", "stream=index", "-of", "csv=p=0", sourcePath
            ).redirectErrorStream(true).start()
            val out = probe.inputStream.bufferedReader().readText().trim()
            probe.waitFor() == 0 && out.isNotEmpty()
        }.getOrDefault(false)

        onProgress(0.15f)
        File(outputPath).parentFile?.mkdirs()

        val filter = buildString {
            keptRanges.forEachIndexed { idx, range ->
                val startSec = String.format(Locale.US, "%.3f", range.first / 1000.0)
                val endSec = String.format(Locale.US, "%.3f", range.last / 1000.0)
                append("[0:v]trim=start=$startSec:end=$endSec,setpts=PTS-STARTPTS[v$idx];")
                if (hasAudio) {
                    append("[0:a]atrim=start=$startSec:end=$endSec,asetpts=PTS-STARTPTS[a$idx];")
                }
            }
            for (idx in keptRanges.indices) {
                append("[v$idx]")
                if (hasAudio) append("[a$idx]")
            }
            if (hasAudio) {
                append("concat=n=${keptRanges.size}:v=1:a=1[outv][outa]")
            } else {
                append("concat=n=${keptRanges.size}:v=1:a=0[outv]")
            }
        }

        val cmd = mutableListOf(
            "ffmpeg", "-y", "-i", sourcePath,
            "-filter_complex", filter,
            "-map", "[outv]",
        )
        if (hasAudio) {
            cmd += listOf("-map", "[outa]")
        }
        cmd += listOf("-movflags", "+faststart", outputPath)

        try {
            val process = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            val exit = process.waitFor()
            if (exit == 0 && File(outputPath).exists() && File(outputPath).length() > 0L) {
                onProgress(1f)
                Result.success(Unit)
            } else {
                runCatching { File(outputPath).delete() }
                Result.failure(IllegalStateException("ffmpeg failed ($exit): ${output.takeLast(300)}"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            runCatching { File(outputPath).delete() }
            Result.failure(t)
        }
    }
}

private fun applyExifOrientation(canvas: Canvas, orientation: Int) {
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
