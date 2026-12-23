@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.graphics.asComposeImageBitmap
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import platform.AVFoundation.AVAssetExportPresetHighestQuality
import platform.AVFoundation.AVAssetExportPresetPassthrough
import platform.AVFoundation.AVAssetExportSession
import platform.AVFoundation.AVAssetExportSessionStatusCompleted
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVFileTypeMPEG4
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.addMutableTrackWithMediaType
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.supportedFileTypes
import platform.AVFoundation.timeRange
import platform.AVFoundation.tracksWithMediaType
import platform.CoreMedia.CMTime
import platform.CoreMedia.CMTimeAdd
import platform.CoreMedia.CMTimeCompare
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeMinimum
import platform.CoreMedia.CMTimeRangeGetEnd
import platform.CoreMedia.CMTimeRangeMake
import platform.CoreMedia.CMTimeSubtract
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class IosMediaEditorEngine : MediaEditorEngine {

    override val supportsVideoExport: Boolean = true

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
        selectedAudioTrackIndex: Int?,
        onProgress: (Float) -> Unit,
    ): Result<Unit> {
        if (keptRanges.isEmpty()) {
            return Result.failure(IllegalArgumentException("No segments to export"))
        }
        val asset = AVURLAsset.URLAssetWithURL(NSURL.fileURLWithPath(sourcePath), options = null)
        @Suppress("UNCHECKED_CAST")
        val videoTracks = asset.tracksWithMediaType(AVMediaTypeVideo) as List<AVAssetTrack>
        @Suppress("UNCHECKED_CAST")
        val audioTracks = asset.tracksWithMediaType(AVMediaTypeAudio) as List<AVAssetTrack>
        val srcVideo = videoTracks.firstOrNull()
        val srcAudio = if (audioTracks.isNotEmpty() && selectedAudioTrackIndex != -1) {
            val idx = (selectedAudioTrackIndex ?: 0).coerceIn(0, audioTracks.lastIndex)
            audioTracks[idx]
        } else {
            null
        }
        if (srcVideo == null && srcAudio == null) {
            return Result.failure(IllegalStateException("No video or audio tracks found"))
        }

        val durMs = (CMTimeGetSeconds(asset.duration) * 1000.0).roundToLong().coerceAtLeast(0L)
        if (durMs <= 0L) {
            return Result.failure(IllegalStateException("Asset duration is zero"))
        }

        val composition = AVMutableComposition.composition()
        val compVideo = srcVideo?.let {
            composition.addMutableTrackWithMediaType(AVMediaTypeVideo, preferredTrackID = 0)?.apply {
                setPreferredTransform(it.preferredTransform)
            }
        }
        val compAudio = srcAudio?.let {
            composition.addMutableTrackWithMediaType(AVMediaTypeAudio, preferredTrackID = 0)
        }

        var cursor: CValue<CMTime> = CMTimeMake(0, 1000)
        var inserted = false
        for (range in keptRanges) {
            val sMs = range.first.coerceIn(0L, durMs)
            val eMs = range.last.coerceIn(0L, durMs)
            if (eMs <= sMs) continue
            val start = CMTimeMake(sMs, 1000)
            val dur = CMTimeMake(eMs - sMs, 1000)
            val cmRange = CMTimeRangeMake(start, dur)
            if (compVideo != null && srcVideo != null) {
                memScoped {
                    val err = alloc<ObjCObjectVar<NSError?>>()
                    if (!compVideo.insertTimeRange(cmRange, ofTrack = srcVideo, atTime = cursor, error = err.ptr)) {
                        return Result.failure(IllegalStateException(err.value?.localizedDescription ?: "Failed to insert video segment"))
                    }
                }
            }
            if (compAudio != null && srcAudio != null) {
                val audioEnd = CMTimeRangeGetEnd(srcAudio.timeRange)
                if (CMTimeCompare(start, audioEnd) < 0) {
                    val segEnd = CMTimeAdd(start, dur)
                    val clampedAudioEnd = CMTimeMinimum(segEnd, audioEnd)
                    if (CMTimeCompare(clampedAudioEnd, start) > 0) {
                        val audioRange = CMTimeRangeMake(start, CMTimeSubtract(clampedAudioEnd, start))
                        memScoped {
                            val err = alloc<ObjCObjectVar<NSError?>>()
                            compAudio.insertTimeRange(audioRange, ofTrack = srcAudio, atTime = cursor, error = err.ptr)
                        }
                    }
                }
            }
            cursor = CMTimeAdd(cursor, dur)
            inserted = true
        }
        if (!inserted) {
            return Result.failure(IllegalStateException("No valid segments to export"))
        }

        val fm = NSFileManager.defaultManager
        val isWholeVideo = keptRanges.size == 1 &&
            keptRanges[0].first <= 50L &&
            keptRanges[0].last >= durMs - 250L
        val presets = if (isWholeVideo) {
            listOf(AVAssetExportPresetPassthrough, AVAssetExportPresetHighestQuality)
        } else {
            listOf(AVAssetExportPresetHighestQuality, AVAssetExportPresetPassthrough)
        }
        var lastError: String? = null
        onProgress(0.2f)
        for (preset in presets) {
            if (fm.fileExistsAtPath(outputPath)) {
                fm.removeItemAtPath(outputPath, error = null)
            }
            val exporter = AVAssetExportSession.exportSessionWithAsset(composition, presetName = preset)
                ?: continue
            if (exporter.supportedFileTypes?.contains(AVFileTypeMPEG4) != true) continue
            exporter.outputURL = NSURL.fileURLWithPath(outputPath)
            exporter.outputFileType = AVFileTypeMPEG4
            exporter.shouldOptimizeForNetworkUse = true

            val res = suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { exporter.cancelExport() }
                exporter.exportAsynchronouslyWithCompletionHandler {
                    if (!cont.isActive) return@exportAsynchronouslyWithCompletionHandler
                    if (exporter.status == AVAssetExportSessionStatusCompleted) {
                        cont.resume(Result.success(Unit))
                    } else {
                        cont.resume(Result.failure(IllegalStateException(exporter.error?.localizedDescription ?: "Video export failed")))
                    }
                }
            }
            if (res.isSuccess && fm.fileExistsAtPath(outputPath)) {
                onProgress(1f)
                return res
            }
            lastError = res.exceptionOrNull()?.message
        }
        return Result.failure(IllegalStateException(lastError ?: "Video export failed"))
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
