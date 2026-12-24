package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.core.notee.NoteePictureCrop
import kotlin.math.roundToInt
import kotlin.math.roundToLong

val FULL_IMAGE_CROP = NoteePictureCrop(0f, 0f, 1f, 1f)

const val MIN_VIDEO_SEGMENT_MS = 250L
const val MIN_VIDEO_EFFECT_MS = 300L

enum class VideoEffectType(val code: Int) {
    ZOOM(0),
    SPOTLIGHT(1),
    BLUR(2),
    SPEED(3),
    TEXT(4);
}

data class VideoEffectSpan(
    val id: Long,
    val type: VideoEffectType,
    val startMs: Long,
    val endMs: Long,
    val intensity: Float = 1.5f,
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val regionWidth: Float = 0.34f,
    val regionHeight: Float = 0.24f,
    val transitionMs: Long = 300L,
    val text: String = "",
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val textBackground: Boolean = true,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

fun evaluateVideoEffectProgress(span: VideoEffectSpan, positionMs: Long): Float {
    if (positionMs < span.startMs || positionMs > span.endMs) return 0f
    val dur = span.durationMs
    if (dur <= 0L) return 0f
    if (span.transitionMs <= 0L) return 1f
    val effTrans = minOf(span.transitionMs, dur / 2L).coerceAtLeast(1L)
    val raw = when {
        positionMs < span.startMs + effTrans -> (positionMs - span.startMs).toFloat() / effTrans.toFloat()
        positionMs > span.endMs - effTrans -> (span.endMs - positionMs).toFloat() / effTrans.toFloat()
        else -> 1f
    }.coerceIn(0f, 1f)
    return raw * raw * (3f - 2f * raw)
}

data class VideoEffectTimeline(
    val effects: List<VideoEffectSpan> = emptyList(),
    val nextId: Long = 1L,
) {
    val isEmpty: Boolean get() = effects.isEmpty()

    fun effectById(id: Long?): VideoEffectSpan? =
        if (id == null) null else effects.firstOrNull { it.id == id }

    fun addEffect(
        type: VideoEffectType,
        atMs: Long,
        totalDurationMs: Long,
        defaultSpanMs: Long = 2_500L,
        defaultText: String = "",
    ): Pair<VideoEffectTimeline, Long?> {
        if (totalDurationMs < MIN_VIDEO_EFFECT_MS) return this to null
        val sameType = effects.filter { it.type == type }.sortedBy { it.startMs }
        val desiredLen = minOf(defaultSpanMs.coerceAtLeast(MIN_VIDEO_EFFECT_MS), totalDurationMs)
        val anchor = atMs.coerceIn(0L, totalDurationMs)

        // Collect all free gaps on this effect type's lane
        val gaps = mutableListOf<Pair<Long, Long>>()
        var cursor = 0L
        for (s in sameType) {
            if (s.startMs - cursor >= MIN_VIDEO_EFFECT_MS) {
                gaps += cursor to s.startMs
            }
            if (s.endMs > cursor) cursor = s.endMs
        }
        if (totalDurationMs - cursor >= MIN_VIDEO_EFFECT_MS) {
            gaps += cursor to totalDurationMs
        }
        if (gaps.isEmpty()) return this to null

        // Pick gap containing anchor, otherwise closest gap to anchor
        val chosenGap = gaps.firstOrNull { (gs, ge) -> anchor in gs..ge }
            ?: gaps.minByOrNull { (gs, ge) ->
                when {
                    anchor < gs -> gs - anchor
                    anchor > ge -> anchor - ge
                    else -> 0L
                }
            }
            ?: return this to null

        val (gapStart, gapEnd) = chosenGap
        val gapLen = gapEnd - gapStart
        val spanLen = minOf(desiredLen, gapLen)
        val start = anchor.coerceIn(gapStart, gapEnd - spanLen)
        val end = start + spanLen

        val newId = nextId
        val span = when (type) {
            VideoEffectType.ZOOM -> VideoEffectSpan(
                id = newId,
                type = type,
                startMs = start,
                endMs = end,
                intensity = 1.5f,
                focusX = 0.5f,
                focusY = 0.5f,
                transitionMs = 350L,
            )
            VideoEffectType.SPOTLIGHT -> VideoEffectSpan(
                id = newId,
                type = type,
                startMs = start,
                endMs = end,
                intensity = 0.65f,
                focusX = 0.5f,
                focusY = 0.5f,
                regionWidth = 0.36f,
                regionHeight = 0.28f,
                transitionMs = 250L,
            )
            VideoEffectType.BLUR -> VideoEffectSpan(
                id = newId,
                type = type,
                startMs = start,
                endMs = end,
                intensity = 0.7f,
                focusX = 0.5f,
                focusY = 0.5f,
                regionWidth = 0.30f,
                regionHeight = 0.18f,
                transitionMs = 150L,
            )
            VideoEffectType.SPEED -> VideoEffectSpan(
                id = newId,
                type = type,
                startMs = start,
                endMs = end,
                intensity = 2.0f,
                transitionMs = 0L,
            )
            VideoEffectType.TEXT -> VideoEffectSpan(
                id = newId,
                type = type,
                startMs = start,
                endMs = end,
                intensity = 1.0f,
                focusX = 0.5f,
                focusY = 0.82f,
                transitionMs = 180L,
                text = defaultText,
                textColorArgb = 0xFFFFFFFF.toInt(),
                textBackground = true,
            )
        }
        val updated = (effects + span).sortedWith(compareBy({ it.startMs }, { it.type.code }, { it.id }))
        return copy(effects = updated, nextId = nextId + 1L) to newId
    }

    fun updateEffect(id: Long, transform: (VideoEffectSpan) -> VideoEffectSpan): VideoEffectTimeline {
        val idx = effects.indexOfFirst { it.id == id }
        if (idx < 0) return this
        val next = effects.toMutableList()
        next[idx] = transform(next[idx])
        return copy(effects = next)
    }

    fun moveEffect(id: Long, newStartMs: Long, totalDurationMs: Long): VideoEffectTimeline {
        val target = effects.firstOrNull { it.id == id } ?: return this
        val dur = target.durationMs
        if (dur <= 0L || totalDurationMs < dur) return this
        val sameType = effects.filter { it.type == target.type && it.id != id }.sortedBy { it.startMs }
        val prevEnd = sameType.lastOrNull { it.endMs <= target.startMs }?.endMs ?: 0L
        val nextStart = sameType.firstOrNull { it.startMs >= target.endMs }?.startMs ?: totalDurationMs
        val maxStart = (nextStart - dur).coerceAtLeast(prevEnd)
        val clampedStart = newStartMs.coerceIn(prevEnd, maxStart)
        if (clampedStart == target.startMs) return this
        val updated = effects.map {
            if (it.id == id) it.copy(startMs = clampedStart, endMs = clampedStart + dur) else it
        }.sortedWith(compareBy({ it.startMs }, { it.type.code }, { it.id }))
        return copy(effects = updated)
    }

    fun resizeEffectStart(id: Long, newStartMs: Long): VideoEffectTimeline {
        val target = effects.firstOrNull { it.id == id } ?: return this
        val prevEnd = effects
            .filter { it.type == target.type && it.id != id && it.endMs <= target.startMs }
            .maxOfOrNull { it.endMs } ?: 0L
        val maxStart = (target.endMs - MIN_VIDEO_EFFECT_MS).coerceAtLeast(prevEnd)
        val clamped = newStartMs.coerceIn(prevEnd, maxStart)
        if (clamped == target.startMs) return this
        return copy(
            effects = effects.map { if (it.id == id) it.copy(startMs = clamped) else it }
                .sortedWith(compareBy({ it.startMs }, { it.type.code }, { it.id }))
        )
    }

    fun resizeEffectEnd(id: Long, newEndMs: Long, totalDurationMs: Long): VideoEffectTimeline {
        val target = effects.firstOrNull { it.id == id } ?: return this
        val nextStart = effects
            .filter { it.type == target.type && it.id != id && it.startMs >= target.endMs }
            .minOfOrNull { it.startMs } ?: totalDurationMs
        val minEnd = (target.startMs + MIN_VIDEO_EFFECT_MS).coerceAtMost(nextStart)
        val clamped = newEndMs.coerceIn(minEnd, nextStart.coerceAtLeast(minEnd))
        if (clamped == target.endMs) return this
        return copy(
            effects = effects.map { if (it.id == id) it.copy(endMs = clamped) else it }
                .sortedWith(compareBy({ it.startMs }, { it.type.code }, { it.id }))
        )
    }

    fun removeEffect(id: Long): VideoEffectTimeline =
        if (effects.none { it.id == id }) this else copy(effects = effects.filterNot { it.id == id })

    fun activeAt(positionMs: Long): List<Pair<VideoEffectSpan, Float>> =
        effects.mapNotNull { span ->
            val p = evaluateVideoEffectProgress(span, positionMs)
            if (p > 0.001f) span to p else null
        }

    fun speedAt(positionMs: Long): Float =
        effects.firstOrNull { it.type == VideoEffectType.SPEED && positionMs in it.startMs..it.endMs }
            ?.intensity
            ?.coerceIn(0.25f, 4f)
            ?: 1f
}

data class VideoExportClip(
    val startMs: Long,
    val endMs: Long,
    val speed: Float = 1f,
) {
    val sourceDurationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
    val outputDurationMs: Long
        get() = (sourceDurationMs.toDouble() / speed.toDouble().coerceAtLeast(0.1)).roundToLong().coerceAtLeast(1L)
}

data class VideoExportPlan(
    val clips: List<VideoExportClip>,
    val visualEffects: List<VideoEffectSpan>,
) {
    val hasSpeedChanges: Boolean get() = clips.any { kotlin.math.abs(it.speed - 1f) > 0.01f }
    val hasVisualEffects: Boolean get() = visualEffects.isNotEmpty()
    val totalOutputDurationMs: Long get() = clips.sumOf { it.outputDurationMs }
}

fun buildVideoExportPlan(
    keptRanges: List<LongRange>,
    effects: VideoEffectTimeline,
): VideoExportPlan {
    val speedSpans = effects.effects
        .filter { it.type == VideoEffectType.SPEED && it.durationMs > 0L }
        .sortedBy { it.startMs }
    val clips = mutableListOf<VideoExportClip>()
    for (range in keptRanges) {
        val rs = range.first
        val re = range.last
        if (re <= rs) continue
        val splits = mutableSetOf(rs, re)
        for (sp in speedSpans) {
            if (sp.startMs in (rs + 1)..(re - 1)) splits += sp.startMs
            if (sp.endMs in (rs + 1)..(re - 1)) splits += sp.endMs
        }
        val pts = splits.sorted()
        for (i in 0 until pts.lastIndex) {
            val s = pts[i]
            val e = pts[i + 1]
            if (e <= s) continue
            val mid = s + (e - s) / 2L
            val speed = speedSpans.firstOrNull { mid >= it.startMs && mid < it.endMs }
                ?.intensity
                ?.coerceIn(0.25f, 4f)
                ?: 1f
            clips += VideoExportClip(startMs = s, endMs = e, speed = speed)
        }
    }

    data class MappedClip(val clip: VideoExportClip, val outStartMs: Long, val outEndMs: Long)
    var outCursor = 0L
    val mapped = clips.map { c ->
        val dur = c.outputDurationMs
        val entry = MappedClip(c, outCursor, outCursor + dur)
        outCursor += dur
        entry
    }

    val visualSources = effects.effects.filter {
        it.type != VideoEffectType.SPEED &&
            it.durationMs > 0L &&
            (it.type != VideoEffectType.TEXT || it.text.isNotBlank())
    }
    val projected = mutableListOf<VideoEffectSpan>()
    var nextProjId = 1L
    for (eff in visualSources) {
        val pieces = mutableListOf<VideoEffectSpan>()
        for (mc in mapped) {
            val ovS = maxOf(eff.startMs, mc.clip.startMs)
            val ovE = minOf(eff.endMs, mc.clip.endMs)
            if (ovE <= ovS) continue
            val spd = mc.clip.speed.toDouble().coerceAtLeast(0.1)
            val outS = mc.outStartMs + ((ovS - mc.clip.startMs).toDouble() / spd).roundToLong()
            val outE = mc.outStartMs + ((ovE - mc.clip.startMs).toDouble() / spd).roundToLong()
            if (outE <= outS) continue
            val scaledTrans = (eff.transitionMs.toDouble() / spd).roundToLong().coerceAtLeast(0L)
            val prev = pieces.lastOrNull()
            if (prev != null && kotlin.math.abs(prev.endMs - outS) <= 2L) {
                pieces[pieces.lastIndex] = prev.copy(
                    endMs = outE,
                    transitionMs = minOf(prev.transitionMs, scaledTrans),
                )
            } else {
                pieces += eff.copy(
                    id = nextProjId++,
                    startMs = outS,
                    endMs = outE,
                    transitionMs = scaledTrans,
                )
            }
        }
        projected += pieces
    }

    return VideoExportPlan(
        clips = clips,
        visualEffects = projected.sortedWith(compareBy({ it.startMs }, { it.type.code })),
    )
}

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
    val supportsVideoEffects: Boolean get() = false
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
    suspend fun exportVideoWithEffects(
        sourcePath: String,
        keptRanges: List<LongRange>,
        effects: VideoEffectTimeline,
        outputPath: String,
        selectedAudioTrackIndex: Int? = null,
        onProgress: (Float) -> Unit = {},
    ): Result<Unit> = exportVideoSegments(
        sourcePath = sourcePath,
        keptRanges = keptRanges,
        outputPath = outputPath,
        selectedAudioTrackIndex = selectedAudioTrackIndex,
        onProgress = onProgress,
    )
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
