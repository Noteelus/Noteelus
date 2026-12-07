package com.melanoxy.noteelus.data.services

import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.notee.NoteePictureCrop
import kotlin.math.roundToInt

val FULL_IMAGE_CROP = NoteePictureCrop(0f, 0f, 1f, 1f)

const val MIN_VIDEO_SEGMENT_MS = 250L

enum class CropAspectPreset {
    Free,
    Original,
    Square,
    Landscape16x9,
    Landscape4x3,
    Landscape3x2;

    fun aspectRatio(imageDisplayRatio: Float): Float? = when (this) {
        Free -> null
        Original -> imageDisplayRatio.takeIf { it > 0f }
        Square -> 1f
        Landscape16x9 -> 16f / 9f
        Landscape4x3 -> 4f / 3f
        Landscape3x2 -> 3f / 2f
    }
}

/**
 * Non-destructive image edit state in post-EXIF, post-rotation, post-flip display coordinates.
 * Canonical pixel transform order: EXIF normalize -> rotate CW [rotationDegrees] ->
 * flip ([flipHorizontal], [flipVertical]) -> crop ([crop]).
 */
data class ImageEditSpec(
    val crop: NoteePictureCrop = FULL_IMAGE_CROP,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
) {
    val normalizedRotation: Int get() = ((rotationDegrees % 360) + 360) % 360

    val isIdentity: Boolean
        get() = normalizedRotation == 0 &&
            !flipHorizontal &&
            !flipVertical &&
            crop.left <= 0.0005f &&
            crop.top <= 0.0005f &&
            crop.width >= 0.9995f &&
            crop.height >= 0.9995f

    fun rotatedClockwise(): ImageEditSpec {
        val nextRot = (normalizedRotation + 90) % 360
        val nextCrop = clampCrop(
            NoteePictureCrop(
                left = 1f - (crop.top + crop.height),
                top = crop.left,
                width = crop.height,
                height = crop.width,
            )
        )
        return copy(
            crop = nextCrop,
            rotationDegrees = nextRot,
            flipHorizontal = flipVertical,
            flipVertical = flipHorizontal,
        )
    }

    fun rotatedCounterClockwise(): ImageEditSpec {
        val nextRot = (normalizedRotation + 270) % 360
        val nextCrop = clampCrop(
            NoteePictureCrop(
                left = crop.top,
                top = 1f - (crop.left + crop.width),
                width = crop.height,
                height = crop.width,
            )
        )
        return copy(
            crop = nextCrop,
            rotationDegrees = nextRot,
            flipHorizontal = flipVertical,
            flipVertical = flipHorizontal,
        )
    }

    fun flippedHorizontally(): ImageEditSpec = copy(
        crop = clampCrop(
            NoteePictureCrop(
                left = 1f - (crop.left + crop.width),
                top = crop.top,
                width = crop.width,
                height = crop.height,
            )
        ),
        flipHorizontal = !flipHorizontal,
    )

    fun flippedVertically(): ImageEditSpec = copy(
        crop = clampCrop(
            NoteePictureCrop(
                left = crop.left,
                top = 1f - (crop.top + crop.height),
                width = crop.width,
                height = crop.height,
            )
        ),
        flipVertical = !flipVertical,
    )

    fun displayDimensions(sourceWidth: Int, sourceHeight: Int): Pair<Int, Int> {
        val w = sourceWidth.coerceAtLeast(1)
        val h = sourceHeight.coerceAtLeast(1)
        return if (normalizedRotation == 90 || normalizedRotation == 270) h to w else w to h
    }

    fun outputDimensions(sourceWidth: Int, sourceHeight: Int): Pair<Int, Int> {
        val (dw, dh) = displayDimensions(sourceWidth, sourceHeight)
        val outW = (crop.width * dw).roundToInt().coerceIn(1, dw)
        val outH = (crop.height * dh).roundToInt().coerceIn(1, dh)
        return outW to outH
    }

    fun withAspectPreset(preset: CropAspectPreset, displayRatio: Float): ImageEditSpec {
        val targetRatio = preset.aspectRatio(displayRatio) ?: return this
        val safeDisplayRatio = displayRatio.takeIf { it > 0f } ?: 1f
        val normRatio = (targetRatio / safeDisplayRatio).coerceAtLeast(0.05f)
        val w: Float
        val h: Float
        if (normRatio >= 1f) {
            w = 1f
            h = (1f / normRatio).coerceIn(0.05f, 1f)
        } else {
            h = 1f
            w = normRatio.coerceIn(0.05f, 1f)
        }
        return copy(
            crop = NoteePictureCrop(
                left = (1f - w) * 0.5f,
                top = (1f - h) * 0.5f,
                width = w,
                height = h,
            )
        )
    }

    companion object {
        private fun clampCrop(c: NoteePictureCrop): NoteePictureCrop {
            val l = c.left.coerceIn(0f, 0.99f)
            val t = c.top.coerceIn(0f, 0.99f)
            val w = c.width.coerceIn(0.01f, 1f - l)
            val h = c.height.coerceIn(0.01f, 1f - t)
            return NoteePictureCrop(l, t, w, h)
        }
    }
}

/**
 * Reads JPEG APP1 EXIF Orientation tag (0x0112), returning 1..8 (1 if absent or not a JPEG).
 */
fun readImageExifOrientation(bytes: ByteArray): Int {
    if (bytes.size < 12) return 1
    if ((bytes[0].toInt() and 0xFF) != 0xFF || (bytes[1].toInt() and 0xFF) != 0xD8) return 1
    var pos = 2
    while (pos + 4 <= bytes.size) {
        if ((bytes[pos].toInt() and 0xFF) != 0xFF) {
            pos++
            continue
        }
        while (pos < bytes.size && (bytes[pos].toInt() and 0xFF) == 0xFF) pos++
        if (pos >= bytes.size) break
        val marker = bytes[pos].toInt() and 0xFF
        pos++
        if (marker == 0xD9 || marker == 0xDA) break
        if (marker == 0x01 || (marker in 0xD0..0xD7)) continue
        if (pos + 2 > bytes.size) break
        val segLen = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
        if (segLen < 2 || pos + segLen > bytes.size) break
        if (marker == 0xE1 && segLen >= 16) {
            val exifStart = pos + 2
            if (bytes[exifStart] == 'E'.code.toByte() &&
                bytes[exifStart + 1] == 'x'.code.toByte() &&
                bytes[exifStart + 2] == 'i'.code.toByte() &&
                bytes[exifStart + 3] == 'f'.code.toByte() &&
                bytes[exifStart + 4] == 0.toByte() &&
                bytes[exifStart + 5] == 0.toByte()
            ) {
                val tiffStart = exifStart + 6
                val tiffEnd = pos + segLen
                parseTiffOrientation(bytes, tiffStart, tiffEnd)?.let { return it }
            }
        }
        pos += segLen
    }
    return 1
}

private fun parseTiffOrientation(bytes: ByteArray, tiffStart: Int, tiffEnd: Int): Int? {
    if (tiffStart + 8 > tiffEnd) return null
    val littleEndian = when {
        bytes[tiffStart] == 'I'.code.toByte() && bytes[tiffStart + 1] == 'I'.code.toByte() -> true
        bytes[tiffStart] == 'M'.code.toByte() && bytes[tiffStart + 1] == 'M'.code.toByte() -> false
        else -> return null
    }
    fun u16(offset: Int): Int {
        if (offset + 2 > tiffEnd) return 0
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        return if (littleEndian) (b1 shl 8) or b0 else (b0 shl 8) or b1
    }
    fun u32(offset: Int): Long {
        if (offset + 4 > tiffEnd) return 0L
        val b0 = (bytes[offset].toInt() and 0xFF).toLong()
        val b1 = (bytes[offset + 1].toInt() and 0xFF).toLong()
        val b2 = (bytes[offset + 2].toInt() and 0xFF).toLong()
        val b3 = (bytes[offset + 3].toInt() and 0xFF).toLong()
        return if (littleEndian) (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
        else (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }
    if (u16(tiffStart + 2) != 42) return null
    val ifdOffset = u32(tiffStart + 4)
    if (ifdOffset < 8L || tiffStart + ifdOffset + 2 > tiffEnd) return null
    val ifdPos = (tiffStart + ifdOffset).toInt()
    val count = u16(ifdPos)
    for (i in 0 until count) {
        val entry = ifdPos + 2 + i * 12
        if (entry + 12 > tiffEnd) break
        val tag = u16(entry)
        if (tag == 0x0112) {
            val type = u16(entry + 2)
            val valCount = u32(entry + 4)
            if (type == 3 && valCount >= 1L) {
                val orientation = u16(entry + 8)
                if (orientation in 1..8) return orientation
            }
        }
    }
    return null
}

fun exifOrientationSwapsDimensions(orientation: Int): Boolean = orientation in 5..8

data class VideoSegment(
    val id: Long,
    val startMs: Long,
    val endMs: Long,
    val kept: Boolean = true,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class VideoCutTimeline(
    val durationMs: Long,
    val segments: List<VideoSegment>,
    val nextId: Long = 2L,
) {
    fun splitAt(timeMs: Long): Pair<VideoCutTimeline, Long?> {
        if (durationMs <= 0L) return this to null
        val index = segments.indexOfFirst { timeMs >= it.startMs && timeMs <= it.endMs }
        if (index < 0) return this to null
        val target = segments[index]
        if (timeMs - target.startMs < MIN_VIDEO_SEGMENT_MS || target.endMs - timeMs < MIN_VIDEO_SEGMENT_MS) {
            return this to null
        }
        val rightId = nextId
        val left = target.copy(endMs = timeMs)
        val right = VideoSegment(id = rightId, startMs = timeMs, endMs = target.endMs, kept = target.kept)
        val updated = segments.toMutableList().apply {
            set(index, left)
            add(index + 1, right)
        }
        return VideoCutTimeline(durationMs = durationMs, segments = updated, nextId = nextId + 1L) to rightId
    }

    fun splitAndSelect(timeMs: Long): Pair<VideoCutTimeline, Long?> {
        if (durationMs <= 0L) return this to null
        val index = segments.indexOfFirst { timeMs >= it.startMs && timeMs <= it.endMs }
        if (index < 0) return this to null
        val target = segments[index]
        val (updated, rightId) = splitAt(timeMs)
        if (rightId == null) return this to null
        val hasKeptLeft = index > 0 && segments[index - 1].kept
        val hasKeptRight = index < segments.lastIndex && segments[index + 1].kept
        val selectedId = if (target.kept && hasKeptLeft && !hasKeptRight) target.id else rightId
        return updated to selectedId
    }

    fun toggleKept(segmentId: Long): VideoCutTimeline {
        val index = segments.indexOfFirst { it.id == segmentId }
        if (index < 0) return this
        val target = segments[index]
        if (target.kept && segments.count { it.kept } <= 1) return this
        val updated = segments.toMutableList().apply {
            set(index, target.copy(kept = !target.kept))
        }
        return copy(segments = updated)
    }

    fun moveBoundary(leftIndex: Int, newTimeMs: Long): VideoCutTimeline {
        if (leftIndex < 0 || leftIndex + 1 >= segments.size) return this
        val left = segments[leftIndex]
        val right = segments[leftIndex + 1]
        val minT = left.startMs + MIN_VIDEO_SEGMENT_MS
        val maxT = right.endMs - MIN_VIDEO_SEGMENT_MS
        if (minT > maxT) return this
        val clamped = newTimeMs.coerceIn(minT, maxT)
        if (clamped == left.endMs) return this
        val updated = segments.toMutableList().apply {
            set(leftIndex, left.copy(endMs = clamped))
            set(leftIndex + 1, right.copy(startMs = clamped))
        }
        return copy(segments = updated)
    }

    fun trimStart(newStartMs: Long): VideoCutTimeline {
        if (segments.isEmpty() || durationMs <= 0L) return this
        val first = segments.first()
        return if (first.kept) {
            if (newStartMs < MIN_VIDEO_SEGMENT_MS || first.durationMs < 2 * MIN_VIDEO_SEGMENT_MS) return this
            val clamped = newStartMs.coerceIn(MIN_VIDEO_SEGMENT_MS, first.endMs - MIN_VIDEO_SEGMENT_MS)
            val cut = VideoSegment(id = nextId, startMs = 0L, endMs = clamped, kept = false)
            val rest = first.copy(startMs = clamped)
            copy(
                segments = listOf(cut, rest) + segments.drop(1),
                nextId = nextId + 1L,
            )
        } else {
            if (segments.size < 2) return this
            val second = segments[1]
            if (newStartMs < MIN_VIDEO_SEGMENT_MS) {
                val merged = second.copy(startMs = 0L)
                copy(segments = listOf(merged) + segments.drop(2))
            } else {
                moveBoundary(0, newStartMs)
            }
        }
    }

    fun trimEnd(newEndMs: Long): VideoCutTimeline {
        if (segments.isEmpty() || durationMs <= 0L) return this
        val lastIdx = segments.lastIndex
        val last = segments[lastIdx]
        return if (last.kept) {
            if (durationMs - newEndMs < MIN_VIDEO_SEGMENT_MS || last.durationMs < 2 * MIN_VIDEO_SEGMENT_MS) return this
            val clamped = newEndMs.coerceIn(last.startMs + MIN_VIDEO_SEGMENT_MS, durationMs - MIN_VIDEO_SEGMENT_MS)
            val keptPart = last.copy(endMs = clamped)
            val cut = VideoSegment(id = nextId, startMs = clamped, endMs = durationMs, kept = false)
            copy(
                segments = segments.dropLast(1) + listOf(keptPart, cut),
                nextId = nextId + 1L,
            )
        } else {
            if (segments.size < 2) return this
            val prev = segments[lastIdx - 1]
            if (durationMs - newEndMs < MIN_VIDEO_SEGMENT_MS) {
                val merged = prev.copy(endMs = durationMs)
                copy(segments = segments.dropLast(2) + listOf(merged))
            } else {
                moveBoundary(lastIdx - 1, newEndMs)
            }
        }
    }

    fun mergeBoundary(leftIndex: Int): VideoCutTimeline {
        if (leftIndex < 0 || leftIndex + 1 >= segments.size) return this
        val left = segments[leftIndex]
        val right = segments[leftIndex + 1]
        val merged = VideoSegment(
            id = left.id,
            startMs = left.startMs,
            endMs = right.endMs,
            kept = left.kept || right.kept,
        )
        val updated = segments.toMutableList().apply {
            set(leftIndex, merged)
            removeAt(leftIndex + 1)
        }
        return copy(segments = updated)
    }

    fun keptRanges(): List<LongRange> {
        val ranges = mutableListOf<LongRange>()
        for (segment in segments) {
            if (!segment.kept || segment.endMs <= segment.startMs) continue
            val last = ranges.lastOrNull()
            if (last != null && last.last == segment.startMs) {
                ranges[ranges.lastIndex] = last.first..segment.endMs
            } else {
                ranges += segment.startMs..segment.endMs
            }
        }
        return ranges
    }

    fun totalKeptDurationMs(): Long = keptRanges().sumOf { it.last - it.first }

    fun isUnmodified(): Boolean {
        val kept = keptRanges()
        return kept.size == 1 && kept[0].first == 0L && kept[0].last == durationMs
    }

    fun segmentAt(positionMs: Long): VideoSegment? =
        segments.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }
            ?: segments.lastOrNull()?.takeIf { positionMs == it.endMs }

    /**
     * During preview playback:
     * - returns `null` when [positionMs] is inside a kept segment
     * - returns the next kept segment's `startMs` when inside a cut segment with a later kept segment
     * - returns `-1L` when at or past the end of the last kept segment
     */
    fun playbackTargetFor(positionMs: Long): Long? {
        val kept = keptRanges()
        if (kept.isEmpty()) return -1L
        val lastEnd = kept.last().last
        if (positionMs >= lastEnd - 15L) return -1L
        for (range in kept) {
            if (positionMs >= range.first && positionMs < range.last - 15L) return null
            if (positionMs < range.first) return range.first
        }
        return -1L
    }

    fun previewRangesFrom(positionMs: Long, maxDurationMs: Long = 30_000L): List<LongRange> {
        val kept = keptRanges()
        if (kept.isEmpty()) return emptyList()
        val target = playbackTargetFor(positionMs)
        val effectiveStart = when {
            target == -1L -> kept.first().first
            target != null -> target
            else -> positionMs.coerceIn(0L, durationMs)
        }
        var remaining = maxDurationMs.coerceAtLeast(1L)
        val result = mutableListOf<LongRange>()
        for (range in kept) {
            if (range.last <= effectiveStart) continue
            val segStart = maxOf(range.first, effectiveStart)
            val avail = range.last - segStart
            if (avail <= 0L) continue
            val take = minOf(avail, remaining)
            val segEnd = segStart + take
            if (segEnd > segStart) {
                result += segStart..segEnd
                remaining -= take
            }
            if (remaining <= 0L) break
        }
        return result
    }

    companion object {
        fun full(durationMs: Long): VideoCutTimeline {
            val safeDuration = durationMs.coerceAtLeast(0L)
            val segs = if (safeDuration > 0L) listOf(VideoSegment(1L, 0L, safeDuration, kept = true)) else emptyList()
            return VideoCutTimeline(durationMs = safeDuration, segments = segs, nextId = 2L)
        }
    }
}

data class ImagePreviewData(
    val bitmap: ImageBitmap,
    val sourceWidth: Int,
    val sourceHeight: Int,
)

data class EditedImageResult(
    val bytes: ByteArray,
    val fileName: String,
    val extension: String,
    val width: Int,
    val height: Int,
)

data class VideoAudioTrack(
    val index: Int,
    val language: String? = null,
    val title: String? = null,
    val codec: String? = null,
    val channels: Int = 0,
    val isDefault: Boolean = false,
) {
    fun displayLabel(trackNumberPrefix: String): String {
        val langPart = language?.trim()?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }?.uppercase()
        val rawTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val mainPart = rawTitle ?: "$trackNumberPrefix ${index + 1}"
        val channelPart = when (channels) {
            1 -> "1.0"
            2 -> "2.0"
            6 -> "5.1"
            8 -> "7.1"
            in 3..Int.MAX_VALUE -> "${channels}ch"
            else -> null
        }
        val codecPart = codec?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()
        val techPart = listOfNotNull(codecPart, channelPart).joinToString(" ").takeIf { it.isNotEmpty() }
        val includeTech = techPart != null && (
            rawTitle == null || (
                (codecPart == null || !rawTitle.contains(codecPart, ignoreCase = true)) &&
                    (channelPart == null || !rawTitle.contains(channelPart, ignoreCase = true)) &&
                    !rawTitle.contains(techPart, ignoreCase = true)
                )
            )
        return listOfNotNull(langPart, mainPart, techPart.takeIf { includeTech }).joinToString(" · ")
    }
}

interface MediaEditorEngine {
    val supportsVideoExport: Boolean
    fun supportsVideoExportFor(fileName: String): Boolean = supportsVideoExport
    suspend fun probeImageSize(bytes: ByteArray): Pair<Int, Int>?
    suspend fun decodeImagePreview(bytes: ByteArray, maxDimensionPx: Int = 1600): ImagePreviewData?
    suspend fun applyImageEdit(bytes: ByteArray, originalName: String, spec: ImageEditSpec): EditedImageResult
    suspend fun probeVideoPoster(sourcePath: String, maxWidth: Int = 960, atMillis: Long = 0L): VideoPoster? = null
    suspend fun extractVideoFrame(sourcePath: String, maxWidth: Int = 960, atMillis: Long): ImageBitmap? = null
    suspend fun extractVideoThumbnails(
        sourcePath: String,
        timestampsMillis: List<Long>,
        maxWidth: Int = 160,
    ): List<ImageBitmap?> = emptyList()
    suspend fun probeVideoAudioTracks(sourcePath: String): List<VideoAudioTrack> = emptyList()
    suspend fun exportVideoSegments(
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        selectedAudioTrackIndex: Int? = null,
        onProgress: (Float) -> Unit = {},
    ): Result<Unit>
    suspend fun exportVideoPreview(
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        selectedAudioTrackIndex: Int? = null,
        maxWidth: Int = 854,
    ): Result<Unit> = exportVideoSegments(
        sourcePath = sourcePath,
        keptRanges = keptRanges,
        outputPath = outputPath,
        selectedAudioTrackIndex = selectedAudioTrackIndex,
    )
}

fun mapPreviewPositionToSourceMs(previewRanges: List<LongRange>, previewPosMs: Long): Long {
    if (previewRanges.isEmpty()) return 0L
    var acc = 0L
    val target = previewPosMs.coerceAtLeast(0L)
    for (range in previewRanges) {
        val len = (range.last - range.first).coerceAtLeast(0L)
        if (target <= acc + len) {
            return (range.first + (target - acc)).coerceIn(range.first, range.last)
        }
        acc += len
    }
    return previewRanges.last().last
}

fun mapSourcePositionToPreviewMs(previewRanges: List<LongRange>, sourceMs: Long): Long? {
    var acc = 0L
    for (range in previewRanges) {
        val len = (range.last - range.first).coerceAtLeast(0L)
        if (sourceMs in range.first..range.last) {
            return acc + (sourceMs - range.first)
        }
        acc += len
    }
    return null
}

fun editedFileNameFor(originalName: String, targetExt: String): Pair<String, String> {
    val cleanExt = targetExt.trimStart('.').lowercase().ifEmpty { "png" }
    val stem = originalName.substringBeforeLast('.', originalName).ifBlank { "media" }
    return "$stem.$cleanExt" to cleanExt
}
