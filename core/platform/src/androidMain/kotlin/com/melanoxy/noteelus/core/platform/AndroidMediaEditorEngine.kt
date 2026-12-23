package com.melanoxy.noteelus.core.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.roundToInt

class AndroidMediaEditorEngine : MediaEditorEngine {

    override val supportsVideoExport: Boolean = true

    override suspend fun probeImageSize(bytes: ByteArray): Pair<Int, Int>? = withContext(Dispatchers.Default) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching null
            val exif = readImageExifOrientation(bytes)
            if (exifOrientationSwapsDimensions(exif)) opts.outHeight to opts.outWidth else opts.outWidth to opts.outHeight
        }.getOrNull()
    }

    override suspend fun decodeImagePreview(bytes: ByteArray, maxDimensionPx: Int): ImagePreviewData? =
        withContext(Dispatchers.Default) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val rawW = bounds.outWidth
                val rawH = bounds.outHeight
                if (rawW <= 0 || rawH <= 0) return@runCatching null

                val exif = readImageExifOrientation(bytes)
                val uprightW = if (exifOrientationSwapsDimensions(exif)) rawH else rawW
                val uprightH = if (exifOrientationSwapsDimensions(exif)) rawW else rawH

                var sampleSize = 1
                if (maxDimensionPx > 0) {
                    val maxRaw = maxOf(rawW, rawH)
                    while (maxRaw / (sampleSize * 2) >= maxDimensionPx) {
                        sampleSize *= 2
                    }
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return@runCatching null

                val matrix = Matrix().apply {
                    applyExifToMatrix(this, exif)
                    val curMax = maxOf(decoded.width, decoded.height)
                    if (maxDimensionPx > 0 && curMax > maxDimensionPx) {
                        val s = maxDimensionPx.toFloat() / curMax.toFloat()
                        postScale(s, s)
                    }
                }
                val oriented = if (!matrix.isIdentity) {
                    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }
                ImagePreviewData(
                    bitmap = oriented.asImageBitmap(),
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
        val srcExt = originalName.substringAfterLast('.', "").lowercase().ifEmpty { "png" }
        val exif = readImageExifOrientation(bytes)

        if (spec.isIdentity) {
            val size = probeImageSize(bytes) ?: (1 to 1)
            return@withContext EditedImageResult(
                bytes = bytes,
                fileName = originalName,
                extension = srcExt,
                width = size.first,
                height = size.second,
            )
        }

        val rawBitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) {
            "Could not decode image"
        }
        var transformed: Bitmap? = null
        var cropped: Bitmap? = null
        try {
            val matrix = Matrix().apply {
                applyExifToMatrix(this, exif)
                if (spec.normalizedRotation != 0) {
                    postRotate(spec.normalizedRotation.toFloat())
                }
                val sx = if (spec.flipHorizontal) -1f else 1f
                val sy = if (spec.flipVertical) -1f else 1f
                if (sx != 1f || sy != 1f) {
                    postScale(sx, sy)
                }
            }
            transformed = if (matrix.isIdentity) {
                rawBitmap
            } else {
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
            }
            val dispW = transformed.width
            val dispH = transformed.height
            val cropX = (spec.crop.left * dispW).roundToInt().coerceIn(0, (dispW - 1).coerceAtLeast(0))
            val cropY = (spec.crop.top * dispH).roundToInt().coerceIn(0, (dispH - 1).coerceAtLeast(0))
            val outW = (spec.crop.width * dispW).roundToInt().coerceIn(1, (dispW - cropX).coerceAtLeast(1))
            val outH = (spec.crop.height * dispH).roundToInt().coerceIn(1, (dispH - cropY).coerceAtLeast(1))

            cropped = if (cropX == 0 && cropY == 0 && outW == dispW && outH == dispH) {
                transformed
            } else {
                Bitmap.createBitmap(transformed, cropX, cropY, outW, outH)
            }

            val (targetExt, compressFormat, quality) = when (srcExt) {
                "jpg", "jpeg" -> Triple(srcExt, Bitmap.CompressFormat.JPEG, 92)
                else -> Triple("png", Bitmap.CompressFormat.PNG, 100)
            }
            val outStream = ByteArrayOutputStream()
            check(cropped.compress(compressFormat, quality, outStream)) {
                "Could not compress edited image"
            }
            val (outName, outExt) = editedFileNameFor(originalName, targetExt)
            EditedImageResult(
                bytes = outStream.toByteArray(),
                fileName = outName,
                extension = outExt,
                width = outW,
                height = outH,
            )
        } finally {
            if (cropped !== transformed && cropped != null && !cropped.isRecycled) cropped.recycle()
            if (transformed !== rawBitmap && transformed != null && !transformed.isRecycled) transformed.recycle()
            if (!rawBitmap.isRecycled) rawBitmap.recycle()
        }
    }

    override suspend fun probeVideoAudioTracks(sourcePath: String): List<VideoAudioTrack> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(sourcePath)
            val result = mutableListOf<VideoAudioTrack>()
            var audioIdx = 0
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("audio/")) continue
                val lang = if (format.containsKey(MediaFormat.KEY_LANGUAGE)) format.getString(MediaFormat.KEY_LANGUAGE) else null
                val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 0
                val codec = mime.substringAfter('/')
                result += VideoAudioTrack(
                    index = audioIdx,
                    language = lang,
                    codec = codec,
                    channels = channels,
                    isDefault = audioIdx == 0,
                )
                audioIdx++
            }
            result
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { extractor.release() }
        }
    }

    override suspend fun exportVideoSegments(
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        selectedAudioTrackIndex: Int?,
        onProgress: (Float) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (keptRanges.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No segments to export"))
        }
        val outFile = File(outputPath)
        outFile.parentFile?.mkdirs()
        if (outFile.exists()) outFile.delete()

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            onProgress(0.05f)
            val rotation = readRotationDegrees(sourcePath)

            videoExtractor.setDataSource(sourcePath)
            val srcVideoTrack = findTrackIndex(videoExtractor, "video/")
            val videoFormat = if (srcVideoTrack >= 0) videoExtractor.getTrackFormat(srcVideoTrack) else null

            audioExtractor.setDataSource(sourcePath)
            val srcAudioTrack = if (selectedAudioTrackIndex == -1) {
                -1
            } else {
                findNthTrackIndex(audioExtractor, "audio/", (selectedAudioTrackIndex ?: 0).coerceAtLeast(0))
            }
            val audioFormat = if (srcAudioTrack >= 0) audioExtractor.getTrackFormat(srcAudioTrack) else null

            if (srcVideoTrack < 0 && srcAudioTrack < 0) {
                return@withContext Result.failure(IllegalStateException("No video or audio tracks found"))
            }

            muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (rotation != 0) muxer.setOrientationHint(rotation)

            val dstVideoTrack = if (videoFormat != null) muxer.addTrack(videoFormat) else -1
            val dstAudioTrack = if (audioFormat != null) muxer.addTrack(audioFormat) else -1
            if (srcVideoTrack >= 0) videoExtractor.selectTrack(srcVideoTrack)
            if (srcAudioTrack >= 0) audioExtractor.selectTrack(srcAudioTrack)

            muxer.start()
            muxerStarted = true

            val bufferSize = maxOf(
                videoFormat?.let { if (it.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) it.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0 } ?: 0,
                audioFormat?.let { if (it.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) it.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0 } ?: 0,
                1024 * 1024,
            )
            val buffer = ByteBuffer.allocateDirect(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            var outputOffsetUs = 0L
            var lastWrittenVideoPts = -1L
            var lastWrittenAudioPts = -1L

            keptRanges.forEachIndexed { segIndex, range ->
                val requestedStartUs = range.first.coerceAtLeast(0L) * 1000L
                val requestedEndUs = range.last.coerceAtLeast(range.first) * 1000L

                var segOriginUs = requestedStartUs
                var segDurationUs = (requestedEndUs - requestedStartUs).coerceAtLeast(0L)

                if (dstVideoTrack >= 0) {
                    videoExtractor.seekTo(requestedStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    val firstSampleTime = videoExtractor.sampleTime
                    if (firstSampleTime >= 0L) {
                        segOriginUs = firstSampleTime
                    }
                    var lastSegRelativeUs = 0L
                    while (true) {
                        buffer.clear()
                        val sampleSize = videoExtractor.readSampleData(buffer, 0)
                        if (sampleSize < 0) break
                        val sampleTimeUs = videoExtractor.sampleTime
                        if (sampleTimeUs < 0L || sampleTimeUs > requestedEndUs) break

                        val relUs = (sampleTimeUs - segOriginUs).coerceAtLeast(0L)
                        lastSegRelativeUs = maxOf(lastSegRelativeUs, relUs)
                        var outPts = outputOffsetUs + relUs
                        if (outPts <= lastWrittenVideoPts) {
                            outPts = lastWrittenVideoPts + 1L
                        }
                        lastWrittenVideoPts = outPts

                        bufferInfo.offset = 0
                        bufferInfo.size = sampleSize
                        bufferInfo.presentationTimeUs = outPts
                        @Suppress("DEPRECATION")
                        bufferInfo.flags = videoExtractor.sampleFlags
                        muxer.writeSampleData(dstVideoTrack, buffer, bufferInfo)

                        if (!videoExtractor.advance()) break
                    }
                    segDurationUs = maxOf(lastSegRelativeUs, requestedEndUs - segOriginUs)
                }

                if (dstAudioTrack >= 0) {
                    audioExtractor.seekTo(segOriginUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    var lastAudioRelUs = 0L
                    while (true) {
                        buffer.clear()
                        val sampleSize = audioExtractor.readSampleData(buffer, 0)
                        if (sampleSize < 0) break
                        val sampleTimeUs = audioExtractor.sampleTime
                        if (sampleTimeUs < 0L || sampleTimeUs > requestedEndUs) break
                        if (sampleTimeUs >= segOriginUs) {
                            val relUs = sampleTimeUs - segOriginUs
                            lastAudioRelUs = maxOf(lastAudioRelUs, relUs)
                            var outPts = outputOffsetUs + relUs
                            if (outPts <= lastWrittenAudioPts) {
                                outPts = lastWrittenAudioPts + 1L
                            }
                            lastWrittenAudioPts = outPts

                            bufferInfo.offset = 0
                            bufferInfo.size = sampleSize
                            bufferInfo.presentationTimeUs = outPts
                            @Suppress("DEPRECATION")
                            bufferInfo.flags = audioExtractor.sampleFlags
                            muxer.writeSampleData(dstAudioTrack, buffer, bufferInfo)
                        }
                        if (!audioExtractor.advance()) break
                    }
                    if (dstVideoTrack < 0) {
                        segDurationUs = maxOf(lastAudioRelUs, requestedEndUs - segOriginUs)
                    }
                }

                outputOffsetUs += segDurationUs + 33_333L
                onProgress(0.1f + 0.85f * (segIndex + 1).toFloat() / keptRanges.size.toFloat())
            }

            muxer.stop()
            muxerStarted = false
            onProgress(1f)
            Result.success(Unit)
        } catch (e: CancellationException) {
            runCatching { outFile.delete() }
            throw e
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            Result.failure(t)
        } finally {
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }
}

private fun applyExifToMatrix(matrix: Matrix, orientation: Int) {
    when (orientation) {
        2 -> matrix.postScale(-1f, 1f)
        3 -> matrix.postRotate(180f)
        4 -> matrix.postScale(1f, -1f)
        5 -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        6 -> matrix.postRotate(90f)
        7 -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        8 -> matrix.postRotate(270f)
    }
}

private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int =
    findNthTrackIndex(extractor, mimePrefix, 0)

private fun findNthTrackIndex(extractor: MediaExtractor, mimePrefix: String, ordinal: Int): Int {
    val matches = mutableListOf<Int>()
    for (i in 0 until extractor.trackCount) {
        val format = extractor.getTrackFormat(i)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
        if (mime.startsWith(mimePrefix)) matches += i
    }
    if (matches.isEmpty()) return -1
    return matches[ordinal.coerceIn(0, matches.lastIndex)]
}

private fun readRotationDegrees(path: String): Int {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(path)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    } catch (_: Throwable) {
        0
    } finally {
        runCatching { retriever.release() }
    }
}
