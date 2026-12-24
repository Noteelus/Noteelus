package com.melanoxy.noteelus.feature.capture.data

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class ScrollFrame(
    val width: Int,
    val height: Int,
    /** ARGB 32-bit pixels packed as `width * height` ints. */
    val pixels: IntArray,
) {
    init {
        require(width > 0 && height > 0) { "Frame dimensions must be positive" }
        require(pixels.size >= width * height) { "Pixel buffer too small" }
    }

    companion object {
        fun fromBgraBytes(width: Int, height: Int, bgra: ByteArray): ScrollFrame {
            val count = width * height
            val ints = IntArray(count)
            for (i in 0 until count) {
                val o = i * 4
                val b = bgra[o].toInt() and 0xFF
                val g = bgra[o + 1].toInt() and 0xFF
                val r = bgra[o + 2].toInt() and 0xFF
                ints[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            return ScrollFrame(width, height, ints)
        }
    }
}

sealed interface StitchStepResult {
    data class Initialized(val totalHeight: Int) : StitchStepResult
    data class Appended(val dy: Int, val totalHeight: Int) : StitchStepResult
    data class Rewound(val dy: Int, val totalHeight: Int) : StitchStepResult
    data class Unchanged(val totalHeight: Int) : StitchStepResult
    data class NoMatch(val totalHeight: Int) : StitchStepResult
    data class LimitReached(val totalHeight: Int) : StitchStepResult
}

/**
 * Position-tracked manual scroll stitcher.
 *
 * Key invariants:
 * - Tracks the viewport's exact global row position [viewportY] inside the stitched dynamic canvas.
 * - Matches bidirectionally (downward AND upward scrolling) using a 2-stage coarse-to-fine search
 *   over the full overlapping region with Zero-Mean Normalized Cross-Correlation (ZNCC) on
 *   vertically [1,2,1]/4 smoothed RGB descriptors. This stays accurate even across 0.5px Retina
 *   downscaled scroll phase shifts while decisively rejecting mismatched lines on white pages.
 * - Excludes the right scrollbar strip during matching so moving macOS/Windows scrollbars never
 *   corrupt alignment.
 * - Micro-refines and verifies against the stitched canvas itself to prevent cumulative drift and
 *   guarantee zero duplication on back-and-forth scrolling.
 * - Recovers automatically against the stitched canvas if the user scrolls too fast and then
 *   scrolls back into an overlapping region.
 * - Detects sticky headers/footers only once real scroll motion occurs and only for rows that
 *   actually stayed fixed while different content scrolled past them.
 */
class ScrollStitcher(
    private val maxTotalHeight: Int = 25_000,
) {
    private val lock = Any()

    private var frameWidth: Int = 0
    private var frameHeight: Int = 0
    private var sampleCols: IntArray = IntArray(0)

    private var firstFrame: ScrollFrame? = null
    private var prevFrame: ScrollFrame? = null
    private var prevSummaries: Array<RowSummary>? = null
    private var latestFrame: ScrollFrame? = null

    private var stickyTop: Int = 0
    private var stickyBottom: Int = 0
    private var stickyDetected: Boolean = false

    // Stitched dynamic body rows (unmodified original crisp pixels; excluding stickyTop / stickyBottom once detected)
    private val bodyRows = ArrayList<IntArray>()
    private val bodySummaries = ArrayList<RowSummary>()

    // Global Y index of prevFrame's dynamic top row inside bodyRows (may briefly be < 0 on top overscroll)
    private var viewportY: Int = 0

    val width: Int
        get() = synchronized(lock) { frameWidth }

    val currentTotalHeight: Int
        get() = synchronized(lock) { currentTotalHeightLocked() }

    private fun currentTotalHeightLocked(): Int =
        if (firstFrame == null) 0 else stickyTop + bodyRows.size + stickyBottom

    fun addFrame(frame: ScrollFrame): StitchStepResult = synchronized(lock) {
        if (firstFrame == null) {
            frameWidth = frame.width
            frameHeight = frame.height
            sampleCols = buildSampleColumns(frameWidth)
            val summaries = buildFrameSummaries(frame, sampleCols)
            firstFrame = frame
            prevFrame = frame
            prevSummaries = summaries
            latestFrame = frame
            for (y in 0 until frame.height) {
                bodyRows += rowCopy(frame, y)
                bodySummaries += summaries[y]
            }
            viewportY = 0
            return StitchStepResult.Initialized(currentTotalHeightLocked())
        }

        if (frame.width != frameWidth || frame.height != frameHeight) {
            return StitchStepResult.NoMatch(currentTotalHeightLocked())
        }
        val prev = prevFrame ?: return StitchStepResult.NoMatch(currentTotalHeightLocked())
        val prevSum = prevSummaries ?: return StitchStepResult.NoMatch(currentTotalHeightLocked())

        val currSum = buildFrameSummaries(frame, sampleCols)

        // Fast check for identical / virtually unchanged frame (caret blink, tiny hover)
        if (framesNearlyIdentical(prevSum, currSum, stickyTop, frameHeight - stickyBottom)) {
            return StitchStepResult.Unchanged(currentTotalHeightLocked())
        }

        // Before sticky margins are confirmed, detect real scroll on the safe central core first
        if (!stickyDetected) {
            val coreMargin = if (frameHeight >= 80) min(frameHeight / 8, 56) else 0
            val coreStart = coreMargin
            val coreEnd = frameHeight - coreMargin
            val coreHeight = coreEnd - coreStart
            if (coreHeight >= 24) {
                val coreMinOverlap = minOverlapFor(coreHeight)
                val coreMatch = findBestAlignment(
                    ref = prevSum,
                    refStart = coreStart,
                    refLen = coreHeight,
                    curr = currSum,
                    currStart = coreStart,
                    currLen = coreHeight,
                    minPos = -(coreHeight - coreMinOverlap),
                    maxPos = coreHeight - coreMinOverlap,
                    minOverlap = coreMinOverlap,
                    preferPos = 0,
                )
                if (coreMatch == null) {
                    return StitchStepResult.NoMatch(currentTotalHeightLocked())
                }
                if (abs(coreMatch.pos) < 8) {
                    // Wait until cumulative scroll from firstFrame reaches >= 8px so sticky header/footer
                    // detection has enough displacement to distinguish fixed bars from blank margins.
                    return StitchStepResult.Unchanged(currentTotalHeightLocked())
                }
                detectAndApplyStickyMargins(prev, frame, coreMatch.pos)
            } else {
                stickyDetected = true
            }
        }

        val dynStart = stickyTop
        val dynEnd = frameHeight - stickyBottom
        val dynHeight = dynEnd - dynStart
        if (dynHeight < 24) {
            return StitchStepResult.NoMatch(currentTotalHeightLocked())
        }

        val minOverlap = minOverlapFor(dynHeight)
        val maxDy = (dynHeight - minOverlap).coerceAtLeast(1)

        var resolvedY: Int? = null
        var resolvedFromPrevZero = false

        // 1. Try local bidirectional match against prevFrame (anchored at viewportY)
        val localMatch = findBestAlignment(
            ref = prevSum,
            refStart = dynStart,
            refLen = dynHeight,
            curr = currSum,
            currStart = dynStart,
            currLen = dynHeight,
            minPos = -maxDy,
            maxPos = maxDy,
            minOverlap = minOverlap,
            preferPos = 0,
        )
        if (localMatch != null) {
            if (localMatch.pos == 0) {
                resolvedFromPrevZero = true
                resolvedY = viewportY
            } else {
                val candidateY = viewportY + localMatch.pos
                resolvedY = verifyAndRefineAgainstCanvas(
                    candidateY = candidateY,
                    currSum = currSum,
                    dynStart = dynStart,
                    dynHeight = dynHeight,
                    minOverlap = minOverlap,
                )
            }
        }

        // 2. If local match failed or canvas verification disagreed, attempt direct recovery against canvas
        if (resolvedY == null) {
            resolvedY = recoverPositionInCanvas(
                currSum = currSum,
                dynStart = dynStart,
                dynHeight = dynHeight,
                minOverlap = minOverlap,
            )
        }

        if (resolvedY == null) {
            return StitchStepResult.NoMatch(currentTotalHeightLocked())
        }

        if (resolvedFromPrevZero) {
            return StitchStepResult.Unchanged(currentTotalHeightLocked())
        }

        val oldViewportY = viewportY
        viewportY = resolvedY
        prevFrame = frame
        prevSummaries = currSum

        val existingBottom = bodyRows.size
        val newBottom = resolvedY + dynHeight
        val newRowCount = newBottom - existingBottom

        if (newRowCount <= 0) {
            val delta = resolvedY - oldViewportY
            return if (delta == 0) {
                StitchStepResult.Unchanged(currentTotalHeightLocked())
            } else {
                StitchStepResult.Rewound(delta, currentTotalHeightLocked())
            }
        }

        val currentHeight = currentTotalHeightLocked()
        if (currentHeight >= maxTotalHeight) {
            return StitchStepResult.LimitReached(currentHeight)
        }

        val allowedAppend = (maxTotalHeight - currentHeight).coerceAtMost(newRowCount)
        val firstNewDynRow = existingBottom - resolvedY
        // Overwrite the previous bottom-edge rows (up to 8px) with the clean interior of the new frame
        // so any 1-3px bottom edge shadow, rounded corner, or scaling artifact never leaves horizontal seams.
        val seamHeal = min(8, min(firstNewDynRow, existingBottom))
        if (seamHeal > 0) {
            for (k in 1..seamHeal) {
                val dstIdx = existingBottom - k
                val srcY = dynStart + firstNewDynRow - k
                if (dstIdx in bodyRows.indices && srcY in dynStart until (dynEnd - 1)) {
                    bodyRows[dstIdx] = rowCopy(frame, srcY)
                    bodySummaries[dstIdx] = currSum[srcY]
                }
            }
        }
        for (i in 0 until allowedAppend) {
            val srcY = dynStart + firstNewDynRow + i
            if (srcY in dynStart until dynEnd) {
                bodyRows += rowCopy(frame, srcY)
                bodySummaries += currSum[srcY]
            }
        }
        latestFrame = frame
        return StitchStepResult.Appended(allowedAppend, currentTotalHeightLocked())
    }

    fun buildCombinedPixels(): IntArray? = synchronized(lock) {
        val first = firstFrame ?: return null
        val last = latestFrame ?: first
        val totalH = currentTotalHeightLocked()
        if (totalH <= 0 || frameWidth <= 0) return null
        val out = IntArray(frameWidth * totalH)
        var dstRow = 0
        for (y in 0 until stickyTop) {
            System.arraycopy(first.pixels, y * frameWidth, out, dstRow * frameWidth, frameWidth)
            dstRow++
        }
        for (row in bodyRows) {
            System.arraycopy(row, 0, out, dstRow * frameWidth, frameWidth)
            dstRow++
        }
        val footerStart = frameHeight - stickyBottom
        for (y in footerStart until frameHeight) {
            System.arraycopy(last.pixels, y * frameWidth, out, dstRow * frameWidth, frameWidth)
            dstRow++
        }
        out
    }

    fun renderPngBytes(): ByteArray? {
        val snapshot: Triple<IntArray, Int, Int> = synchronized(lock) {
            val pixels = buildCombinedPixels() ?: return null
            Triple(pixels, frameWidth, currentTotalHeightLocked())
        }
        val (pixels, w, totalH) = snapshot
        val bgra = ByteArray(w * totalH * 4)
        for (i in pixels.indices) {
            val p = pixels[i]
            val o = i * 4
            bgra[o] = (p and 0xFF).toByte()
            bgra[o + 1] = ((p ushr 8) and 0xFF).toByte()
            bgra[o + 2] = ((p ushr 16) and 0xFF).toByte()
            bgra[o + 3] = 0xFF.toByte()
        }
        val info = ImageInfo(w, totalH, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        return Bitmap().use { bitmap ->
            bitmap.allocPixels(info)
            bitmap.installPixels(info, bgra, w * 4)
            Image.makeFromBitmap(bitmap).use { image ->
                image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes }
            }
        }
    }

    private fun detectAndApplyStickyMargins(prev: ScrollFrame, curr: ScrollFrame, dy: Int) {
        val maxMargin = (frameHeight / 4).coerceAtLeast(0)

        var rawTop = 0
        while (rawTop < maxMargin && rowsClose(prev, rawTop, curr, rawTop)) {
            rawTop++
        }
        var confirmedTop = 0
        if (rawTop >= 4) {
            for (y in 0 until rawTop) {
                val movedFromOther = if (dy > 0) {
                    val shifted = y + dy
                    shifted < frameHeight && !rowsClose(prev, shifted, curr, y)
                } else {
                    val shifted = y - dy
                    shifted < frameHeight && !rowsClose(prev, y, curr, shifted)
                }
                if (movedFromOther) {
                    confirmedTop = y + 1
                }
            }
        }

        var rawBottom = 0
        while (rawBottom < maxMargin &&
            (frameHeight - 1 - rawBottom) > confirmedTop + 32 &&
            rowsClose(prev, frameHeight - 1 - rawBottom, curr, frameHeight - 1 - rawBottom)
        ) {
            rawBottom++
        }
        var confirmedBottom = 0
        if (rawBottom >= 4) {
            for (b in 0 until rawBottom) {
                val y = frameHeight - 1 - b
                val movedFromOther = if (dy > 0) {
                    val shifted = y - dy
                    shifted >= confirmedTop && !rowsClose(prev, y, curr, shifted)
                } else {
                    val shifted = y + dy
                    shifted >= confirmedTop && !rowsClose(prev, shifted, curr, y)
                }
                if (movedFromOther) {
                    confirmedBottom = b + 1
                }
            }
        }

        if (confirmedTop >= 4) stickyTop = confirmedTop
        if (confirmedBottom >= 4) stickyBottom = confirmedBottom
        if (stickyTop > 0 || stickyBottom > 0) {
            val first = firstFrame!!
            val firstSum = buildFrameSummaries(first, sampleCols)
            val newCap = (frameHeight - stickyTop - stickyBottom).coerceAtLeast(0)
            val initialBody = ArrayList<IntArray>(newCap)
            val initialSum = ArrayList<RowSummary>(newCap)
            for (y in stickyTop until (frameHeight - stickyBottom)) {
                initialBody += rowCopy(first, y)
                initialSum += firstSum[y]
            }
            bodyRows.clear()
            bodyRows.addAll(initialBody)
            bodySummaries.clear()
            bodySummaries.addAll(initialSum)
        }
        stickyDetected = true
    }

    private fun verifyAndRefineAgainstCanvas(
        candidateY: Int,
        currSum: Array<RowSummary>,
        dynStart: Int,
        dynHeight: Int,
        minOverlap: Int,
    ): Int? {
        val canvasLen = bodySummaries.size
        val ovStart = max(0, -candidateY)
        val ovEnd = min(dynHeight, canvasLen - candidateY)
        if (ovEnd - ovStart < minOverlap) {
            return null
        }

        // Micro-refine within ±3 rows directly against the stitched canvas to eliminate cumulative drift
        val refineRadius = 3
        var bestY = candidateY
        var bestMetrics: FineMetrics? = null
        val canvasList = bodySummaries

        for (delta in -refineRadius..refineRadius) {
            val pos = candidateY + delta
            val s = max(0, -pos)
            val e = min(dynHeight, canvasLen - pos)
            if (e - s < minOverlap) continue
            val m = evaluateFineMatch(
                refGet = { idx -> canvasList[idx] },
                refOffset = pos,
                currSum = currSum,
                currStart = dynStart,
                ovStart = s,
                ovEnd = e,
            )
            if (bestMetrics == null || m.loss < bestMetrics.loss) {
                bestMetrics = m
                bestY = pos
            }
        }

        val verified = bestMetrics ?: return null
        if (!verified.zncc.isFinite()) return null
        if (verified.zncc < CANVAS_VERIFY_MIN_ZNCC || verified.mad > CANVAS_VERIFY_MAX_MAD) return null
        return bestY
    }

    private fun recoverPositionInCanvas(
        currSum: Array<RowSummary>,
        dynStart: Int,
        dynHeight: Int,
        minOverlap: Int,
    ): Int? {
        val canvasLen = bodySummaries.size
        if (canvasLen < minOverlap) return null

        val refArray = bodySummaries.toTypedArray()
        val maxPos = canvasLen - minOverlap
        val recentStart = (canvasLen - 2_500).coerceAtLeast(0)
        val recentMatch = findBestAlignment(
            ref = refArray,
            refStart = 0,
            refLen = canvasLen,
            curr = currSum,
            currStart = dynStart,
            currLen = dynHeight,
            minPos = recentStart,
            maxPos = maxPos,
            minOverlap = minOverlap,
            preferPos = viewportY.coerceIn(recentStart, maxPos),
            requireHighConfidence = true,
        )
        if (recentMatch != null) return recentMatch.pos

        if (recentStart > 0) {
            val olderMatch = findBestAlignment(
                ref = refArray,
                refStart = 0,
                refLen = canvasLen,
                curr = currSum,
                currStart = dynStart,
                currLen = dynHeight,
                minPos = 0,
                maxPos = (recentStart - 1).coerceAtLeast(0),
                minOverlap = minOverlap,
                preferPos = -1,
                requireHighConfidence = true,
            )
            if (olderMatch != null) return olderMatch.pos
        }
        return null
    }

    private data class AlignmentMatch(
        val pos: Int,
        val metrics: FineMetrics,
    )

    private data class FineMetrics(
        val zncc: Double,
        val mad: Double,
    ) {
        val loss: Double
            get() = if (zncc.isFinite()) {
                (1.0 - zncc) * 100.0 + mad * 0.4
            } else {
                Double.MAX_VALUE
            }
    }

    private fun findBestAlignment(
        ref: Array<RowSummary>,
        refStart: Int,
        refLen: Int,
        curr: Array<RowSummary>,
        currStart: Int,
        currLen: Int,
        minPos: Int,
        maxPos: Int,
        minOverlap: Int,
        preferPos: Int,
        requireHighConfidence: Boolean = false,
    ): AlignmentMatch? {
        if (minPos > maxPos || refLen < minOverlap || currLen < minOverlap) return null

        // Check preferPos first for exact stationary frames (e.g. dy == 0 with blinking caret or hover)
        if (preferPos in minPos..maxPos) {
            val s0 = max(0, -preferPos)
            val e0 = min(currLen, refLen - preferPos)
            if (e0 - s0 >= minOverlap) {
                val m0 = evaluateFineMatch(
                    refGet = { idx -> ref[refStart + idx] },
                    refOffset = preferPos,
                    currSum = curr,
                    currStart = currStart,
                    ovStart = s0,
                    ovEnd = e0,
                )
                if (m0.mad <= STATIONARY_MAX_MAD && (!m0.zncc.isFinite() || m0.zncc >= STATIONARY_MIN_ZNCC)) {
                    return AlignmentMatch(preferPos, m0)
                }
            }
        }

        // Pre-identify textured rows inside curr so coarse search focuses on informative rows
        val texturedRows = IntArray(currLen)
        var texturedCount = 0
        for (r in 0 until currLen) {
            if (curr[currStart + r].isTextured) {
                texturedRows[texturedCount++] = r
            }
        }

        // Stage 1: Exhaustive coarse scan across all positions using 8-bucket smoothed RGB signatures
        val topK = 16
        val topPos = IntArray(topK) { Int.MIN_VALUE }
        val topScore = DoubleArray(topK) { Double.MAX_VALUE }
        var topCount = 0

        for (pos in minPos..maxPos) {
            val ovStart = max(0, -pos)
            val ovEnd = min(currLen, refLen - pos)
            if (ovEnd - ovStart < minOverlap) continue

            val score = coarseOverlapScore(
                ref = ref,
                refBase = refStart + pos,
                curr = curr,
                currStart = currStart,
                ovStart = ovStart,
                ovEnd = ovEnd,
                texturedRows = texturedRows,
                texturedCount = texturedCount,
            )

            // Keep topK distinct local peaks (replacing nearby worse candidate within ±2 rows)
            var merged = false
            for (k in 0 until topCount) {
                if (abs(topPos[k] - pos) <= 2) {
                    if (score < topScore[k]) {
                        topPos[k] = pos
                        topScore[k] = score
                    }
                    merged = true
                    break
                }
            }
            if (!merged) {
                if (topCount < topK) {
                    topPos[topCount] = pos
                    topScore[topCount] = score
                    topCount++
                } else {
                    var worstIdx = 0
                    for (k in 1 until topK) {
                        if (topScore[k] > topScore[worstIdx]) worstIdx = k
                    }
                    if (score < topScore[worstIdx]) {
                        topPos[worstIdx] = pos
                        topScore[worstIdx] = score
                    }
                }
            }
        }

        if (topCount == 0) return null

        // Stage 2: Fine ZNCC + smoothed MAD verification on top candidates and ±2 neighbors
        val evaluated = HashMap<Int, FineMetrics>(topCount * 5)
        fun evalAt(pos: Int) {
            if (pos !in minPos..maxPos || evaluated.containsKey(pos)) return
            val ovStart = max(0, -pos)
            val ovEnd = min(currLen, refLen - pos)
            if (ovEnd - ovStart < minOverlap) return
            evaluated[pos] = evaluateFineMatch(
                refGet = { idx -> ref[refStart + idx] },
                refOffset = pos,
                currSum = curr,
                currStart = currStart,
                ovStart = ovStart,
                ovEnd = ovEnd,
            )
        }

        for (k in 0 until topCount) {
            val center = topPos[k]
            for (d in -2..2) evalAt(center + d)
        }
        if (preferPos in minPos..maxPos) evalAt(preferPos)

        var bestPos = Int.MIN_VALUE
        var bestMetrics: FineMetrics? = null
        for ((pos, m) in evaluated) {
            if (!m.zncc.isFinite()) continue
            val curBest = bestMetrics
            if (curBest == null ||
                m.loss < curBest.loss - 0.15 ||
                (abs(m.loss - curBest.loss) <= 0.15 && abs(pos - preferPos) < abs(bestPos - preferPos))
            ) {
                bestPos = pos
                bestMetrics = m
            }
        }

        val best = bestMetrics ?: return null
        val minZncc = if (requireHighConfidence) RECOVERY_MIN_ZNCC else LOCAL_MIN_ZNCC
        val maxMad = if (requireHighConfidence) RECOVERY_MAX_MAD else LOCAL_MAX_MAD

        if (best.zncc < minZncc || best.mad > maxMad) return null

        // Uniqueness check: reject ambiguous periodic/flat matches unless the peak clearly stands out
        var secondBestZncc = Double.NEGATIVE_INFINITY
        for ((pos, m) in evaluated) {
            if (abs(pos - bestPos) >= 4 && m.zncc.isFinite() && m.zncc > secondBestZncc) {
                secondBestZncc = m.zncc
            }
        }

        if (bestPos != preferPos && secondBestZncc > Double.NEGATIVE_INFINITY) {
            val margin = best.zncc - secondBestZncc
            val requiredMargin = when {
                requireHighConfidence -> if (best.zncc >= 0.95) 0.03 else 0.08
                best.zncc >= 0.94 -> 0.015
                else -> 0.05
            }
            if (margin < requiredMargin) return null
        }

        return AlignmentMatch(bestPos, best)
    }

    private fun coarseOverlapScore(
        ref: Array<RowSummary>,
        refBase: Int,
        curr: Array<RowSummary>,
        currStart: Int,
        ovStart: Int,
        ovEnd: Int,
        texturedRows: IntArray,
        texturedCount: Int,
    ): Double {
        var diffSum = 0L
        var count = 0

        // Sample up to 16 textured rows inside [ovStart, ovEnd)
        if (texturedCount > 0) {
            var lo = 0
            var hi = texturedCount
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (texturedRows[mid] < ovStart) lo = mid + 1 else hi = mid
            }
            val firstIdx = lo
            lo = firstIdx
            hi = texturedCount
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (texturedRows[mid] < ovEnd) lo = mid + 1 else hi = mid
            }
            val avail = lo - firstIdx
            if (avail > 0) {
                val step = max(1, avail / 16)
                var i = firstIdx
                while (i < lo) {
                    val r = texturedRows[i]
                    diffSum += coarseRowDiff(ref[refBase + r], curr[currStart + r])
                    count += COARSE_BYTES
                    i += step
                }
            }
        }

        // Also sample 8 evenly-spaced rows across the whole overlap so blank/content mismatches are penalized
        val ovH = ovEnd - ovStart
        val uniformStep = max(1, ovH / 8)
        var r = ovStart
        while (r < ovEnd) {
            diffSum += coarseRowDiff(ref[refBase + r], curr[currStart + r])
            count += COARSE_BYTES
            r += uniformStep
        }

        return if (count == 0) Double.MAX_VALUE else diffSum.toDouble() / count
    }

    private inline fun evaluateFineMatch(
        refGet: (Int) -> RowSummary,
        refOffset: Int,
        currSum: Array<RowSummary>,
        currStart: Int,
        ovStart: Int,
        ovEnd: Int,
    ): FineMetrics {
        val ovH = ovEnd - ovStart
        val numCols = sampleCols.size
        val step = max(1, ovH / 64)

        var sumA = 0.0
        var sumB = 0.0
        var sumA2 = 0.0
        var sumB2 = 0.0
        var sumAB = 0.0
        var sumAbsDiff = 0L
        var count = 0

        var r = ovStart
        while (r < ovEnd) {
            val rp = refGet(refOffset + r).smoothRgb
            val cp = currSum[currStart + r].smoothRgb
            for (k in 0 until numCols) {
                val pa = rp[k]
                val pb = cp[k]
                val ra = (pa ushr 16) and 0xFF
                val ga = (pa ushr 8) and 0xFF
                val ba = pa and 0xFF
                val rb = (pb ushr 16) and 0xFF
                val gb = (pb ushr 8) and 0xFF
                val bb = pb and 0xFF

                sumAbsDiff += abs(ra - rb) + abs(ga - gb) + abs(ba - bb)
                sumA += (ra + ga + ba)
                sumB += (rb + gb + bb)
                sumA2 += (ra * ra + ga * ga + ba * ba)
                sumB2 += (rb * rb + gb * gb + bb * bb)
                sumAB += (ra * rb + ga * gb + ba * bb)
                count += 3
            }
            r += step
        }

        if (count == 0) return FineMetrics(Double.NaN, Double.MAX_VALUE)

        val invN = 1.0 / count
        val mad = sumAbsDiff * invN
        val meanA = sumA * invN
        val meanB = sumB * invN
        val varA = max(0.0, sumA2 * invN - meanA * meanA)
        val varB = max(0.0, sumB2 * invN - meanB * meanB)
        val stdA = sqrt(varA)
        val stdB = sqrt(varB)
        val zncc = if (stdA >= MIN_STD && stdB >= MIN_STD) {
            val cov = sumAB * invN - meanA * meanB
            (cov / (stdA * stdB)).coerceIn(-1.0, 1.0)
        } else {
            Double.NaN
        }

        return FineMetrics(zncc = zncc, mad = mad)
    }

    private fun framesNearlyIdentical(
        a: Array<RowSummary>,
        b: Array<RowSummary>,
        dynStart: Int,
        dynEnd: Int,
    ): Boolean {
        if (dynEnd <= dynStart) return true
        val m = evaluateFineMatch(
            refGet = { idx -> a[idx] },
            refOffset = dynStart,
            currSum = b,
            currStart = dynStart,
            ovStart = 0,
            ovEnd = dynEnd - dynStart,
        )
        return m.mad <= 0.6 && (!m.zncc.isFinite() || m.zncc >= 0.992)
    }

    private fun rowsClose(a: ScrollFrame, ay: Int, b: ScrollFrame, by: Int): Boolean {
        val cols = sampleCols
        if (cols.isEmpty()) return true
        var diff = 0L
        val offA = ay * frameWidth
        val offB = by * frameWidth
        for (i in cols.indices) {
            val x = cols[i]
            val pa = a.pixels[offA + x]
            val pb = b.pixels[offB + x]
            diff += abs(((pa ushr 16) and 0xFF) - ((pb ushr 16) and 0xFF))
            diff += abs(((pa ushr 8) and 0xFF) - ((pb ushr 8) and 0xFF))
            diff += abs((pa and 0xFF) - (pb and 0xFF))
        }
        return (diff.toDouble() / (cols.size * 3)) <= 2.5
    }

    private fun rowCopy(frame: ScrollFrame, y: Int): IntArray {
        val row = IntArray(frameWidth)
        System.arraycopy(frame.pixels, y * frameWidth, row, 0, frameWidth)
        return row
    }

    private fun minOverlapFor(height: Int): Int =
        max(20, min(height / 5, 64)).coerceAtMost((height - 4).coerceAtLeast(8))

    private class RowSummary(
        val coarseRgb: ByteArray,
        /** Vertically [1,2,1]/4 smoothed RGB samples across [sampleCols] (0x00RRGGBB). */
        val smoothRgb: IntArray,
        val isTextured: Boolean,
    )

    companion object {
        private const val COARSE_BUCKETS = 8
        private const val COARSE_BYTES = COARSE_BUCKETS * 3
        private const val MAX_SAMPLE_COLS = 64

        private const val MIN_STD = 2.0
        private const val STATIONARY_MAX_MAD = 1.8
        private const val STATIONARY_MIN_ZNCC = 0.94

        private const val LOCAL_MIN_ZNCC = 0.72
        private const val LOCAL_MAX_MAD = 14.0

        private const val CANVAS_VERIFY_MIN_ZNCC = 0.70
        private const val CANVAS_VERIFY_MAX_MAD = 15.0

        private const val RECOVERY_MIN_ZNCC = 0.80
        private const val RECOVERY_MAX_MAD = 10.5

        private fun buildSampleColumns(width: Int): IntArray {
            // Exclude the right edge where macOS/Windows overlay scrollbars move in the opposite direction
            val rightMargin = if (width >= 64) min(20, width / 12) else 0
            val leftMargin = if (width >= 64) min(4, width / 32) else 0
            val usableW = (width - leftMargin - rightMargin).coerceAtLeast(1)
            val count = min(MAX_SAMPLE_COLS, usableW)
            return IntArray(count) { k ->
                if (count == 1) leftMargin
                else leftMargin + (k * (usableW - 1)) / (count - 1)
            }
        }

        private fun buildFrameSummaries(frame: ScrollFrame, cols: IntArray): Array<RowSummary> {
            val h = frame.height
            val w = frame.width
            val numCols = cols.size
            val rawSampled = Array(h) { y ->
                val off = y * w
                IntArray(numCols) { k -> frame.pixels[off + cols[k]] }
            }

            // Apply 3-tap vertical smoothing [1, 2, 1]/4 for sub-pixel Retina scroll phase resilience
            val smoothSampled = Array(h) { y ->
                val prev = rawSampled[if (y > 0) y - 1 else 0]
                val curr = rawSampled[y]
                val next = rawSampled[if (y + 1 < h) y + 1 else h - 1]
                IntArray(numCols) { k ->
                    val p0 = prev[k]
                    val p1 = curr[k]
                    val p2 = next[k]
                    val r = (((p0 ushr 16) and 0xFF) + 2 * ((p1 ushr 16) and 0xFF) + ((p2 ushr 16) and 0xFF) + 2) ushr 2
                    val g = (((p0 ushr 8) and 0xFF) + 2 * ((p1 ushr 8) and 0xFF) + ((p2 ushr 8) and 0xFF) + 2) ushr 2
                    val b = ((p0 and 0xFF) + 2 * (p1 and 0xFF) + (p2 and 0xFF) + 2) ushr 2
                    (r shl 16) or (g shl 8) or b
                }
            }

            return Array(h) { y ->
                val sp = smoothSampled[y]
                val prevSp = smoothSampled[if (y > 0) y - 1 else 0]
                val cr = ByteArray(COARSE_BYTES)
                for (b in 0 until COARSE_BUCKETS) {
                    val cStart = (b * numCols) / COARSE_BUCKETS
                    val cEnd = max(cStart + 1, ((b + 1) * numCols) / COARSE_BUCKETS)
                    var sumR = 0
                    var sumG = 0
                    var sumB = 0
                    var n = 0
                    for (k in cStart until cEnd) {
                        val p = sp[k]
                        sumR += (p ushr 16) and 0xFF
                        sumG += (p ushr 8) and 0xFF
                        sumB += p and 0xFF
                        n++
                    }
                    val o = b * 3
                    cr[o] = (sumR / n).toByte()
                    cr[o + 1] = (sumG / n).toByte()
                    cr[o + 2] = (sumB / n).toByte()
                }

                var featureBits = 0
                for (k in 0 until numCols) {
                    val p = sp[k]
                    val hDiff = if (k > 0) rgbL1(p, sp[k - 1]) else 0
                    val vDiff = if (y > 0) rgbL1(p, prevSp[k]) else 0
                    if (hDiff >= 24 || vDiff >= 24) {
                        featureBits++
                    }
                }
                RowSummary(
                    coarseRgb = cr,
                    smoothRgb = sp,
                    isTextured = featureBits >= 2,
                )
            }
        }

        private fun rgbL1(a: Int, b: Int): Int =
            abs(((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF)) +
                abs(((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF)) +
                abs((a and 0xFF) - (b and 0xFF))

        private fun coarseRowDiff(a: RowSummary, b: RowSummary): Int {
            val ca = a.coarseRgb
            val cb = b.coarseRgb
            var sum = 0
            for (i in 0 until COARSE_BYTES) {
                sum += abs((ca[i].toInt() and 0xFF) - (cb[i].toInt() and 0xFF))
            }
            return sum
        }
    }
}
