package com.melanoxy.noteelus.data.comictranslation

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

private const val DETECTOR_INPUT_SIZE = 640
private const val CLASS_BUBBLE = 0
private const val CLASS_TEXT_BUBBLE = 1
private const val CLASS_TEXT_FREE = 2

data class RawDetection(
    val classId: Int,
    val score: Float,
    val box: NormRect,
)

data class DetectedComicRegion(
    val id: String,
    val kind: RegionKind,
    val textBox: NormRect,
    val bubbleBox: NormRect? = null,
    val score: Float = 1f,
)

/**
 * Pure Kotlin vertical tiling helper for tall Webtoon / Manhwa strips (`h / w > 2.2`).
 * Returns normalized vertical `[topY, bottomY]` windows with overlapping borders.
 */
fun computeWebtoonTiles(
    width: Int,
    height: Int,
    aspectThreshold: Float = 2.2f,
    overlapFraction: Float = 0.15f,
): List<Pair<Float, Float>> {
    if (width <= 0 || height <= 0) return listOf(0f to 1f)
    val ratio = height.toFloat() / width.toFloat()
    if (ratio <= aspectThreshold) return listOf(0f to 1f)

    val tileHeightPx = (width * 1.6f).coerceAtLeast(1f)
    val stepPx = (tileHeightPx * (1f - overlapFraction.coerceIn(0.05f, 0.4f))).coerceAtLeast(1f)
    val tiles = ArrayList<Pair<Float, Float>>()
    var y = 0f
    while (y < height) {
        val end = min(height.toFloat(), y + tileHeightPx)
        tiles += (y / height.toFloat()) to (end / height.toFloat())
        if (end >= height) break
        y += stepPx
    }
    return tiles
}

/**
 * Per-class Non-Maximum Suppression used after merging detections across Webtoon tiles.
 */
fun applyClassNms(detections: List<RawDetection>, iouThreshold: Float = 0.45f): List<RawDetection> {
    val result = ArrayList<RawDetection>()
    val byClass = detections.groupBy { it.classId }
    for ((_, group) in byClass) {
        val sorted = group.sortedByDescending { it.score }
        val kept = ArrayList<RawDetection>()
        for (det in sorted) {
            if (kept.none { it.box.iou(det.box) > iouThreshold }) {
                kept += det
            }
        }
        result += kept
    }
    return result
}

/**
 * Pairs `text_bubble` boxes with enclosing `bubble` boxes and classifies `text_free` boxes into
 * `CAPTION_BOX`, `FLOATING_TEXT`, or `SFX_DRAWN` using geometric & optional pixel stats.
 */
fun buildComicRegions(
    detections: List<RawDetection>,
    readingOrder: ComicTranslationReadingOrder,
    isLikelySfx: (NormRect) -> Boolean = { false },
    isLikelyCaption: (NormRect) -> Boolean = { false },
): List<DetectedComicRegion> {
    val bubbles = detections.filter { it.classId == CLASS_BUBBLE && it.score >= 0.35f }
    val textBoxes = detections.filter { (it.classId == CLASS_TEXT_BUBBLE || it.classId == CLASS_TEXT_FREE) && it.score >= 0.30f }

    val regions = ArrayList<DetectedComicRegion>()
    val usedBubbleIndices = HashSet<Int>()

    for (tb in textBoxes) {
        val matchingBubbleIdx = bubbles.indices
            .filter { idx -> bubbles[idx].box.containsCenterOf(tb.box) || bubbles[idx].box.iou(tb.box) >= 0.25f }
            .minByOrNull { idx -> bubbles[idx].box.area }

        val bubbleBox = matchingBubbleIdx?.let {
            usedBubbleIndices += it
            bubbles[it].box
        }

        val kind = when {
            tb.classId == CLASS_TEXT_BUBBLE || bubbleBox != null -> {
                if (isLikelyCaption(bubbleBox ?: tb.box)) RegionKind.CAPTION_BOX else RegionKind.SPEECH_BUBBLE
            }
            isLikelySfx(tb.box) -> RegionKind.SFX_DRAWN
            isLikelyCaption(tb.box) -> RegionKind.CAPTION_BOX
            else -> RegionKind.FLOATING_TEXT
        }

        regions += DetectedComicRegion(
            id = "",
            kind = kind,
            textBox = tb.box.clamped(),
            bubbleBox = bubbleBox?.clamped(),
            score = tb.score,
        )
    }

    val ordered = sortRegionsInReadingOrder(regions, readingOrder)
    return ordered.mapIndexed { idx, r -> r.copy(id = "r${idx.toString().padStart(2, '0')}") }
}

/**
 * Sorts comic regions into natural reading order:
 * - `LTR` (Franco-Belgian / US Comics): band rows top-to-bottom, left-to-right within each band.
 * - `RTL` (Manga): band rows top-to-bottom, right-to-left within each band.
 * - `WEBTOON`: strict top-to-bottom, left-to-right tie-break.
 */
fun sortRegionsInReadingOrder(
    regions: List<DetectedComicRegion>,
    readingOrder: ComicTranslationReadingOrder,
): List<DetectedComicRegion> {
    if (regions.size <= 1) return regions
    if (readingOrder == ComicTranslationReadingOrder.WEBTOON) {
        return regions.sortedWith(compareBy({ it.textBox.top }, { it.textBox.left }))
    }

    // Group vertically overlapping regions into horizontal reading bands.
    val byTop = regions.sortedBy { it.textBox.centerY }
    val bands = ArrayList<MutableList<DetectedComicRegion>>()
    for (region in byTop) {
        val band = bands.lastOrNull()
        val ref = band?.firstOrNull()
        if (band != null && ref != null) {
            val overlapTop = max(ref.textBox.top, region.textBox.top)
            val overlapBot = min(ref.textBox.bottom, region.textBox.bottom)
            val minH = min(ref.textBox.height, region.textBox.height).coerceAtLeast(0.01f)
            val avgYDiff = kotlin.math.abs(ref.textBox.centerY - region.textBox.centerY)
            if (overlapBot - overlapTop > minH * 0.35f || avgYDiff < 0.045f) {
                band += region
                continue
            }
        }
        bands += mutableListOf(region)
    }

    val ordered = ArrayList<DetectedComicRegion>(regions.size)
    for (band in bands) {
        if (readingOrder == ComicTranslationReadingOrder.RTL) {
            ordered += band.sortedByDescending { it.textBox.centerX }
        } else {
            ordered += band.sortedBy { it.textBox.centerX }
        }
    }
    return ordered
}

class ComicVisionDetector(
    private val modelManager: TranslationModelManager,
    scope: CoroutineScope,
) : AutoCloseable {
    private val detectorSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.VISION_CORE, "detector_int8.onnx") },
        scope = scope,
        // Live benchmark on Apple Silicon ORT 1.23.2 showed CPU (293ms load / 172ms infer) beats
        // CoreML EP (3251ms load / 474ms infer) due to INT8 graph partitioning overhead.
        preferCoreMl = false,
    )

    suspend fun detectRegions(
        pageImage: Image,
        readingOrder: ComicTranslationReadingOrder,
        isLikelySfx: (NormRect) -> Boolean,
        isLikelyCaption: (NormRect) -> Boolean,
    ): List<DetectedComicRegion> = withContext(Dispatchers.Default) {
        val w = pageImage.width
        val h = pageImage.height
        val tiles = computeWebtoonTiles(w, h)
        val rawAll = ArrayList<RawDetection>()

        for ((topNorm, botNorm) in tiles) {
            val tileTopPx = (topNorm * h).toInt().coerceIn(0, (h - 1).coerceAtLeast(0))
            val tileBotPx = (botNorm * h).toInt().coerceIn(tileTopPx + 1, h)
            val tileH = (tileBotPx - tileTopPx).coerceAtLeast(1)
            val tileDets = runDetectorOnCrop(pageImage, 0, tileTopPx, w, tileH)
            for (d in tileDets) {
                val mapped = NormRect(
                    left = d.box.left,
                    top = (tileTopPx + d.box.top * tileH) / h.toFloat(),
                    right = d.box.right,
                    bottom = (tileTopPx + d.box.bottom * tileH) / h.toFloat(),
                ).clamped()
                if (mapped.width > 0.01f && mapped.height > 0.008f) {
                    rawAll += d.copy(box = mapped)
                }
            }
        }

        val merged = applyClassNms(rawAll, iouThreshold = 0.45f)
        buildComicRegions(merged, readingOrder, isLikelySfx = isLikelySfx, isLikelyCaption = isLikelyCaption)
    }

    private suspend fun runDetectorOnCrop(
        pageImage: Image,
        srcX: Int,
        srcY: Int,
        srcW: Int,
        srcH: Int,
    ): List<RawDetection> {
        val nchw = preprocessForDetector(pageImage, srcX, srcY, srcW, srcH)
        return detectorSession.withSession { env, session, runOpts ->
            val inputNames = session.inputNames.toList()
            val imgInputName = inputNames.firstOrNull { it.contains("pixel", true) || it.contains("image", true) }
                ?: inputNames.first()
            val inputs = LinkedHashMap<String, OnnxTensor>()
            try {
                inputs[imgInputName] = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(nchw),
                    longArrayOf(1L, 3L, DETECTOR_INPUT_SIZE.toLong(), DETECTOR_INPUT_SIZE.toLong()),
                )
                val origSizesName = inputNames.firstOrNull { it.contains("orig", true) || it.contains("size", true) }
                if (origSizesName != null) {
                    inputs[origSizesName] = OnnxTensor.createTensor(
                        env,
                        LongBuffer.wrap(longArrayOf(1L, 1L)),
                        longArrayOf(1L, 2L),
                    )
                }
                session.run(inputs, runOpts).use { outputs ->
                    parseRtDetrOutputs(outputs)
                }
            } finally {
                for (t in inputs.values) runCatching { t.close() }
            }
        }
    }

    private fun preprocessForDetector(
        pageImage: Image,
        srcX: Int,
        srcY: Int,
        srcW: Int,
        srcH: Int,
    ): FloatArray {
        val info = ImageInfo(DETECTOR_INPUT_SIZE, DETECTOR_INPUT_SIZE, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val bitmap = Bitmap()
        bitmap.allocPixels(info)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawImageRect(
                image = pageImage,
                src = Rect.makeXYWH(srcX.toFloat(), srcY.toFloat(), srcW.toFloat(), srcH.toFloat()),
                dst = Rect.makeWH(DETECTOR_INPUT_SIZE.toFloat(), DETECTOR_INPUT_SIZE.toFloat()),
                samplingMode = SamplingMode.LINEAR,
                paint = null,
                strict = true,
            )
            val pixels = bitmap.readPixels(info, DETECTOR_INPUT_SIZE * 4, 0, 0) ?: ByteArray(DETECTOR_INPUT_SIZE * DETECTOR_INPUT_SIZE * 4)
            val plane = DETECTOR_INPUT_SIZE * DETECTOR_INPUT_SIZE
            val out = FloatArray(3 * plane)
            for (i in 0 until plane) {
                val base = i * 4
                val r = (pixels[base].toInt() and 0xFF) / 255f
                val g = (pixels[base + 1].toInt() and 0xFF) / 255f
                val b = (pixels[base + 2].toInt() and 0xFF) / 255f
                out[i] = r
                out[plane + i] = g
                out[2 * plane + i] = b
            }
            return out
        } finally {
            bitmap.close()
        }
    }

    private fun parseRtDetrOutputs(outputs: OrtSession.Result): List<RawDetection> {
        val outList = ArrayList<RawDetection>()
        val byName = LinkedHashMap<String, Any?>()
        for (entry in outputs) {
            byName[entry.key] = entry.value.value
        }

        // Case A: Hugging Face RTDetrV2ForObjectDetection (`logits [1, Q, C]` + `pred_boxes [1, Q, 4]`)
        val logitsObj = byName.entries.firstOrNull { it.key.contains("logit", true) }?.value
        val boxesObj = byName.entries.firstOrNull { it.key.contains("box", true) && !it.key.contains("label", true) }?.value
        if (logitsObj is Array<*> && boxesObj is Array<*>) {
            val logitsBatch = logitsObj[0] as? Array<*> ?: return emptyList()
            val boxesBatch = boxesObj[0] as? Array<*> ?: return emptyList()
            val count = min(logitsBatch.size, boxesBatch.size)
            for (q in 0 until count) {
                val scores = logitsBatch[q] as? FloatArray ?: continue
                val box = boxesBatch[q] as? FloatArray ?: continue
                if (scores.size < 3 || box.size < 4) continue
                var bestCls = 0
                var bestProb = sigmoid(scores[0])
                for (c in 1 until min(3, scores.size)) {
                    val p = sigmoid(scores[c])
                    if (p > bestProb) {
                        bestProb = p
                        bestCls = c
                    }
                }
                if (bestProb < 0.30f) continue
                val cx = box[0]
                val cy = box[1]
                val bw = box[2]
                val bh = box[3]
                val rect = NormRect(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f).clamped()
                if (rect.width > 0.005f && rect.height > 0.005f) {
                    outList += RawDetection(classId = bestCls, score = bestProb, box = rect)
                }
            }
            return outList
        }

        // Case B: Exported post-processed RT-DETR (`labels [1, N]`, `boxes [1, N, 4]`, `scores [1, N]`)
        val labelsObj = byName.entries.firstOrNull { it.key.contains("label", true) }?.value
        val scoresObj = byName.entries.firstOrNull { it.key.contains("score", true) }?.value
        if (labelsObj is Array<*> && boxesObj is Array<*> && scoresObj is Array<*>) {
            val labels = labelsObj[0] as? LongArray ?: return emptyList()
            val boxes = boxesObj[0] as? Array<*> ?: return emptyList()
            val scores = scoresObj[0] as? FloatArray ?: return emptyList()
            val count = min(labels.size, min(boxes.size, scores.size))
            for (i in 0 until count) {
                val s = scores[i]
                if (s < 0.30f) continue
                val b = boxes[i] as? FloatArray ?: continue
                if (b.size < 4) continue
                val scale = if (b.any { it > 2f }) 1f / DETECTOR_INPUT_SIZE else 1f
                val rect = NormRect(b[0] * scale, b[1] * scale, b[2] * scale, b[3] * scale).clamped()
                if (rect.width > 0.005f && rect.height > 0.005f) {
                    outList += RawDetection(classId = labels[i].toInt(), score = s, box = rect)
                }
            }
        }
        return outList
    }

    private fun sigmoid(x: Float): Float = (1.0 / (1.0 + exp(-x.toDouble()))).toFloat()

    override fun close() {
        detectorSession.close()
    }
}
