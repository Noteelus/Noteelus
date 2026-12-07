package com.melanoxy.noteelus.data.services

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.Platform
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.PlatformUtil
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
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class DesktopMediaEditorEngine : MediaEditorEngine {

    private val macNativeVideoExtensions = setOf("mp4", "m4v", "mov")

    private fun isMacNativeContainer(pathOrName: String): Boolean =
        pathOrName.substringAfterLast('.', "").lowercase(Locale.US) in macNativeVideoExtensions

    private val ffmpegPath: String? by lazy { resolveBinary("ffmpeg") }
    private val ffprobePath: String? by lazy { resolveBinary("ffprobe") }

    private fun resolveBinary(name: String): String? {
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

    override val supportsVideoExport: Boolean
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

    private fun isMp4CopyableVideoCodec(codec: String?): Boolean =
        codec?.lowercase(Locale.US) in setOf("h264", "hevc")

    private fun isMp4CopyableAudioCodec(codec: String?): Boolean =
        codec?.lowercase(Locale.US) in setOf("aac", "mp3", "alac")

    private fun videoTagArgs(codec: String?): List<String> =
        if (codec.equals("hevc", ignoreCase = true)) listOf("-tag:v", "hvc1") else emptyList()

    private fun findPrecedingKeyframeMs(sourcePath: String, targetMs: Long): Long? {
        if (targetMs <= 15L) return 0L
        val ffprobe = ffprobePath ?: return null
        val fromSec = String.format(Locale.US, "%.3f", (targetMs - 15_000L).coerceAtLeast(0L) / 1000.0)
        val toSec = String.format(Locale.US, "%.3f", (targetMs + 500L) / 1000.0)
        var process: Process? = null
        return try {
            process = ProcessBuilder(
                ffprobe,
                "-v", "error",
                "-select_streams", "v:0",
                "-read_intervals", "$fromSec%$toSec",
                "-show_entries", "packet=pts_time,flags",
                "-of", "csv=p=0",
                sourcePath,
            ).redirectError(ProcessBuilder.Redirect.DISCARD).start()

            val stdout = process.inputStream.bufferedReader().readText()
            val finished = process.waitFor(15, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return null
            }
            if (process.exitValue() != 0) return null

            var bestMs: Long? = null
            stdout.lineSequence().forEach { line ->
                val parts = line.trim().split(',')
                if (parts.size < 2 || !parts[1].startsWith("K")) return@forEach
                val sec = parts[0].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return@forEach
                val ptsMs = (sec * 1000.0).roundToLong()
                if (ptsMs <= targetMs + 50L && (bestMs == null || ptsMs > bestMs!!)) {
                    bestMs = ptsMs
                }
            }
            if (bestMs != null) bestMs else if (targetMs <= 15_000L) 0L else null
        } catch (e: CancellationException) {
            process?.destroyForcibly()
            throw e
        } catch (_: Throwable) {
            process?.destroyForcibly()
            null
        }
    }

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
            return false
        }

        // Fast Path 2: Lossless keyframe-aligned slice + AVAssetExportPresetPassthrough trim on macOS
        if (PlatformUtil.current != Platform.MacOS || !MacAvVideoPlayer.isAvailable) return false

        val workDir = Files.createTempDirectory("noteelus-lossless-").toFile()
        try {
            val trimmedFiles = mutableListOf<File>()
            keptRanges.forEachIndexed { idx, range ->
                val startMs = range.first.coerceAtLeast(0L)
                val endMs = range.last.coerceAtLeast(startMs + 1L)
                val kfMs = findPrecedingKeyframeMs(sourcePath, startMs) ?: return false

                val seekMs = minOf(startMs, kfMs + 2L)
                val sliceDurMs = (endMs - kfMs) + 1_500L
                val sliceFile = File(workDir, "slice_$idx.mp4")
                val sliceCmd = buildList {
                    addAll(
                        listOf(
                            ffmpeg, "-y", "-v", "error",
                            "-ss", String.format(Locale.US, "%.3f", seekMs / 1000.0),
                            "-i", sourcePath,
                            "-t", String.format(Locale.US, "%.3f", sliceDurMs / 1000.0),
                            "-map", "0:v:0",
                        )
                    )
                    addAll(audioMapArgs)
                    addAll(listOf("-sn", "-dn", "-c:v", "copy"))
                    addAll(videoTagArgs(videoCodec))
                    addAll(listOf("-avoid_negative_ts", "make_zero", sliceFile.absolutePath))
                }
                if (runFfmpegCommand(sliceCmd, sliceFile).isFailure) return false

                val relStart = (startMs - kfMs).coerceAtLeast(0L)
                val relEnd = (endMs - kfMs).coerceAtLeast(relStart + 1L)
                val targetTrimFile = if (keptRanges.size == 1) File(outputPath) else File(workDir, "trim_$idx.mp4")
                val trimRes = MacAvVideoPlayer.exportVideoSegments(
                    sourcePath = sliceFile.absolutePath,
                    keptRanges = listOf(relStart..relEnd),
                    outputPath = targetTrimFile.absolutePath,
                    selectedAudioTrackIndex = if (includeAudio && selectedAudioTrack != null) 0 else -1,
                )
                runCatching { sliceFile.delete() }
                if (trimRes.isFailure || !targetTrimFile.exists() || targetTrimFile.length() <= 0L) {
                    runCatching { targetTrimFile.delete() }
                    return false
                }

                val trimmedMeta = probeVideoMetadata(targetTrimFile.absolutePath) ?: run {
                    runCatching { targetTrimFile.delete() }
                    return false
                }
                val expectedDur = endMs - startMs
                if (abs(trimmedMeta.durationMs - expectedDur) > 1_000L) {
                    runCatching { targetTrimFile.delete() }
                    return false
                }

                trimmedFiles += targetTrimFile
                onProgress(0.1f + 0.75f * ((idx + 1).toFloat() / keptRanges.size.toFloat()))
            }

            if (keptRanges.size == 1) {
                onProgress(1f)
                return true
            }

            val concatFile = File(workDir, "concat.txt")
            concatFile.writeText(
                trimmedFiles.joinToString("\n") { seg ->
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
            if (runFfmpegCommand(concatCmd, File(outputPath)).isFailure) return false
            onProgress(1f)
            return true
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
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

        var workDir: File? = null
        try {
            val reencodeAudioArgs = if (!includeAudio) {
                listOf("-an")
            } else if (selectedAudioTrack != null) {
                listOf("-map", "0:a:${selectedAudioTrack.index}", "-c:a", "aac", "-b:a", "192k", "-ar", "48000", "-ac", "2")
            } else {
                listOf("-map", "0:a:0?", "-c:a", "aac", "-b:a", "192k", "-ar", "48000", "-ac", "2")
            }

            val encodeSegment: (LongRange, File, Boolean) -> Result<Unit> = { range, targetFile, faststart ->
                val startMs = range.first.coerceAtLeast(0L)
                val durMs = (range.last - range.first).coerceAtLeast(1L)
                val startSec = String.format(Locale.US, "%.3f", startMs / 1000.0)
                val durSec = String.format(Locale.US, "%.3f", durMs / 1000.0)

                val encoderCandidates = if (PlatformUtil.current == Platform.MacOS) {
                    listOf(
                        listOf("-c:v", "h264_videotoolbox", "-q:v", "75"),
                        listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "18"),
                    )
                } else {
                    listOf(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "18"))
                }

                var lastError: Result<Unit>? = null
                for (videoCodecArgs in encoderCandidates) {
                    val cmd = mutableListOf(
                        ffmpeg,
                        "-y",
                        "-v", "error",
                        "-ss", startSec,
                        "-i", sourcePath,
                        "-t", durSec,
                        "-map", "0:v:0",
                    )
                    cmd += listOf("-sn", "-dn", "-vf", "scale=trunc(iw/2)*2:trunc(ih/2)*2", "-pix_fmt", "yuv420p")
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

            workDir = Files.createTempDirectory("noteelus-ffmpeg-").toFile()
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
