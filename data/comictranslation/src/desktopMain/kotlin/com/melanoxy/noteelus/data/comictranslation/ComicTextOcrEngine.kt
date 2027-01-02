package com.melanoxy.noteelus.data.comictranslation

import ai.onnxruntime.OnnxTensor
import com.melanoxy.noteelus.core.platform.DesktopImageTextReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

private const val OCR_REC_HEIGHT = 48
private const val MANGA_OCR_SIZE = 224
private const val MANGA_OCR_MAX_TOKENS = 160
private const val DB_DET_SIDE = 640

/**
 * Pure Kotlin CTC greedy decoder for PaddleOCR recognition models (`[1, T, V]` logits).
 */
fun decodeCtcGreedy(logits: Array<FloatArray>, vocab: List<String>): String {
    val sb = StringBuilder()
    var prevIdx = -1
    for (step in logits) {
        if (step.isEmpty()) continue
        var bestIdx = 0
        var bestVal = step[0]
        for (i in 1 until step.size) {
            if (step[i] > bestVal) {
                bestVal = step[i]
                bestIdx = i
            }
        }
        // Index 0 is CTC blank in PaddleOCR models.
        if (bestIdx != 0 && bestIdx != prevIdx) {
            val token = vocab.getOrNull(bestIdx - 1)
            if (token != null) {
                sb.append(token)
            } else if (bestIdx == vocab.size + 1) {
                sb.append(' ')
            }
        }
        prevIdx = bestIdx
    }
    return sb.toString().replace(Regex("\\s+"), " ").trim()
}

/**
 * Connected-component line box extractor over a DBNet probability map `[H, W]`.
 */
fun extractLineBoxesFromProbMap(
    probs: FloatArray,
    width: Int,
    height: Int,
    threshold: Float = 0.30f,
): List<NormRect> {
    val visited = BooleanArray(width * height)
    val queue = IntArray(width * height)
    val boxes = ArrayList<NormRect>()

    for (y in 0 until height) {
        for (x in 0 until width) {
            val start = y * width + x
            if (visited[start] || probs[start] < threshold) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true
            var minX = x
            var maxX = x
            var minY = y
            var maxY = y
            var count = 0
            while (head < tail) {
                val cur = queue[head++]
                val cy = cur / width
                val cx = cur % width
                count++
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy
                if (cx > 0 && !visited[cur - 1] && probs[cur - 1] >= threshold) {
                    visited[cur - 1] = true; queue[tail++] = cur - 1
                }
                if (cx + 1 < width && !visited[cur + 1] && probs[cur + 1] >= threshold) {
                    visited[cur + 1] = true; queue[tail++] = cur + 1
                }
                if (cy > 0 && !visited[cur - width] && probs[cur - width] >= threshold) {
                    visited[cur - width] = true; queue[tail++] = cur - width
                }
                if (cy + 1 < height && !visited[cur + width] && probs[cur + width] >= threshold) {
                    visited[cur + width] = true; queue[tail++] = cur + width
                }
            }
            if (count >= 12 && maxX - minX >= 4 && maxY - minY >= 3) {
                boxes += NormRect(
                    left = (minX.toFloat() / width).coerceIn(0f, 1f),
                    top = (minY.toFloat() / height).coerceIn(0f, 1f),
                    right = ((maxX + 1).toFloat() / width).coerceIn(0f, 1f),
                    bottom = ((maxY + 1).toFloat() / height).coerceIn(0f, 1f),
                ).expandedBy(0.01f, 0.018f)
            }
        }
    }
    return boxes.sortedWith(compareBy({ it.top }, { it.left }))
}

class ComicTextOcrEngine(
    private val modelManager: TranslationModelManager,
    scope: CoroutineScope,
) : AutoCloseable {
    private val dbDetSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.VISION_CORE, "ppocrv5_det.onnx") },
        scope = scope,
        preferCoreMl = false,
    )
    private val latinRecSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.OCR_LATIN, "latin_rec.onnx") },
        scope = scope,
        preferCoreMl = false,
    )
    private val koreanRecSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.OCR_CJK, "korean_rec.onnx") },
        scope = scope,
        preferCoreMl = false,
    )
    private val chineseRecSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.OCR_CJK, "chinese_rec.onnx") },
        scope = scope,
        preferCoreMl = false,
    )
    private val mangaEncSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.OCR_CJK, "manga_ocr_encoder.onnx") },
        scope = scope,
        preferCoreMl = true,
    )
    private val mangaDecSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.OCR_CJK, "manga_ocr_decoder.onnx") },
        scope = scope,
        preferCoreMl = false,
    )

    private val nativeReader by lazy { DesktopImageTextReader() }
    private val dictCache = ConcurrentHashMap<String, List<String>>()

    private fun isMacOs(): Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("mac")

    fun isUniversalOcrReady(): Boolean =
        nativeReader.isAvailable ||
            modelManager.isPackInstalled(ComicTranslationPackKind.OCR_LATIN) ||
            modelManager.isPackInstalled(ComicTranslationPackKind.OCR_CJK)

    /**
     * Universal OCR for arbitrary images / screenshots / note attachments.
     * Routes to Manga-OCR / PP-OCRv5 CJK when requested & installed, Apple Vision on macOS, or
     * PP-OCRv5 DBNet + Latin recognition / native fallback on Windows & Linux.
     */
    suspend fun recognizeImageBytes(
        imageBytes: ByteArray,
        languageHint: String = "auto",
    ): String = withContext(Dispatchers.Default) {
        if (imageBytes.isEmpty()) return@withContext ""
        val normLang = normalizeTranslationLangCode(languageHint)
        // Fast path on macOS for auto/Latin languages: Apple Vision handles multi-column & multi-line natively.
        if (normLang !in setOf("ja", "ko", "zh") && isMacOs() && nativeReader.isAvailable) {
            val native = runCatching { nativeReader.read(imageBytes).trim() }.getOrDefault("")
            if (native.isNotBlank()) return@withContext native
        }
        val img = runCatching { Image.makeFromEncoded(imageBytes) }.getOrNull()
            ?: return@withContext if (nativeReader.isAvailable) runCatching { nativeReader.read(imageBytes).trim() }.getOrDefault("") else ""
        img.use { decoded ->
            val fullBox = NormRect(0f, 0f, 1f, 1f)
            when {
                normLang == "ja" && modelManager.isPackInstalled(ComicTranslationPackKind.OCR_CJK) -> {
                    val lineRects = runCatching { detectTextLines(decoded, fullBox) }.getOrNull().orEmpty()
                    if (lineRects.size in 1..40) {
                        lineRects.mapNotNull { rect ->
                            runCatching { recognizeMangaOcr(decoded, rect) }.getOrNull()?.takeIf(String::isNotBlank)
                        }.joinToString("\n")
                    } else {
                        recognizeMangaOcr(decoded, fullBox)
                    }
                }
                normLang == "ko" && modelManager.isPackInstalled(ComicTranslationPackKind.OCR_CJK) ->
                    recognizePaddleMultiLine(decoded, fullBox, koreanRecSession, "korean_dict.txt", ComicTranslationPackKind.OCR_CJK, "\n")
                normLang == "zh" && modelManager.isPackInstalled(ComicTranslationPackKind.OCR_CJK) ->
                    recognizePaddleMultiLine(decoded, fullBox, chineseRecSession, "chinese_dict.txt", ComicTranslationPackKind.OCR_CJK, "\n")
                modelManager.isPackInstalled(ComicTranslationPackKind.OCR_LATIN) ->
                    recognizePaddleMultiLine(decoded, fullBox, latinRecSession, "latin_dict.txt", ComicTranslationPackKind.OCR_LATIN, "\n")
                nativeReader.isAvailable ->
                    runCatching { nativeReader.read(imageBytes).trim() }.getOrDefault("")
                else -> ""
            }
        }
    }

    suspend fun recognizeRegion(
        pageImage: Image,
        regionBox: NormRect,
        sourceLang: String,
        bubbleBox: NormRect? = null,
        bgArgb: Long = 0xFFFFFFFFL,
    ): String = withContext(Dispatchers.Default) {
        val normLang = normalizeTranslationLangCode(sourceLang)
        when {
            normLang == "ja" && modelManager.isPackInstalled(ComicTranslationPackKind.OCR_CJK) ->
                recognizeMangaOcr(pageImage, regionBox)
            normLang == "ko" && modelManager.isPackInstalled(ComicTranslationPackKind.OCR_CJK) ->
                recognizePaddleMultiLine(pageImage, regionBox, koreanRecSession, "korean_dict.txt", ComicTranslationPackKind.OCR_CJK)
            normLang == "zh" && modelManager.isPackInstalled(ComicTranslationPackKind.OCR_CJK) ->
                recognizePaddleMultiLine(pageImage, regionBox, chineseRecSession, "chinese_dict.txt", ComicTranslationPackKind.OCR_CJK)
            normLang !in setOf("ja", "ko", "zh") && isMacOs() && nativeReader.isAvailable -> {
                val vision = recognizeWithNativeVisionPadded(pageImage, regionBox, normLang, bubbleBox, bgArgb)
                if (vision.isNotBlank()) vision
                else if (modelManager.isPackInstalled(ComicTranslationPackKind.OCR_LATIN)) {
                    sanitizeLatinComicOcr(
                        recognizePaddleMultiLine(pageImage, regionBox, latinRecSession, "latin_dict.txt", ComicTranslationPackKind.OCR_LATIN),
                        normLang,
                    )
                } else ""
            }
            modelManager.isPackInstalled(ComicTranslationPackKind.OCR_LATIN) && normLang !in setOf("ja", "ko", "zh") ->
                sanitizeLatinComicOcr(
                    recognizePaddleMultiLine(pageImage, regionBox, latinRecSession, "latin_dict.txt", ComicTranslationPackKind.OCR_LATIN),
                    normLang,
                )
            else -> sanitizeLatinComicOcr(recognizeWithNativeFallback(pageImage, regionBox), normLang)
        }
    }

    private suspend fun recognizePaddleMultiLine(
        pageImage: Image,
        regionBox: NormRect,
        recSession: LazyOrtSession,
        dictName: String,
        dictPack: ComicTranslationPackKind,
        separator: String = " ",
    ): String {
        val lineRects = runCatching { detectTextLines(pageImage, regionBox) }.getOrNull().orEmpty()
        val targets = if (lineRects.isNotEmpty()) {
            lineRects.map { line ->
                NormRect(
                    left = regionBox.left + line.left * regionBox.width,
                    top = regionBox.top + line.top * regionBox.height,
                    right = regionBox.left + line.right * regionBox.width,
                    bottom = regionBox.top + line.bottom * regionBox.height,
                ).clamped()
            }
        } else {
            listOf(regionBox)
        }
        val vocab = loadDict(dictPack, dictName)
        if (vocab.isEmpty()) return recognizeWithNativeFallback(pageImage, regionBox)
        val lines = ArrayList<String>(targets.size)
        for (rect in targets) {
            val txt = runCatching { runPaddleRec(pageImage, rect, recSession, vocab) }.getOrDefault("")
            if (txt.isNotBlank()) lines += txt
        }
        return if (lines.isEmpty()) recognizeWithNativeFallback(pageImage, regionBox) else lines.joinToString(separator)
    }

    private suspend fun detectTextLines(pageImage: Image, regionBox: NormRect): List<NormRect> {
        val cropW = (regionBox.width * pageImage.width).toInt().coerceAtLeast(32)
        val cropH = (regionBox.height * pageImage.height).toInt().coerceAtLeast(32)
        val scale = min(DB_DET_SIDE.toFloat() / max(cropW, cropH), 1f)
        val targetW = (((cropW * scale).toInt() + 31) / 32 * 32).coerceIn(64, DB_DET_SIDE)
        val targetH = (((cropH * scale).toInt() + 31) / 32 * 32).coerceIn(64, DB_DET_SIDE)
        val nchw = renderRegionToNchw(
            image = pageImage,
            rect = regionBox,
            outW = targetW,
            outH = targetH,
            mean = floatArrayOf(0.485f, 0.456f, 0.406f),
            std = floatArrayOf(0.229f, 0.224f, 0.225f),
        )
        return dbDetSession.withSession { env, session, runOpts ->
            val inputName = session.inputNames.first()
            OnnxTensor.createTensor(env, FloatBuffer.wrap(nchw), longArrayOf(1L, 3L, targetH.toLong(), targetW.toLong())).use { tensor ->
                session.run(mapOf(inputName to tensor), runOpts).use { outputs ->
                    val arr = outputs[0].value as Array<*>
                    val ch = (arr[0] as Array<*>)[0] as Array<*>
                    val outH = ch.size
                    val outW = (ch[0] as FloatArray).size
                    val flat = FloatArray(outH * outW)
                    for (y in 0 until outH) {
                        System.arraycopy(ch[y] as FloatArray, 0, flat, y * outW, outW)
                    }
                    extractLineBoxesFromProbMap(flat, outW, outH)
                }
            }
        }
    }

    private suspend fun runPaddleRec(
        pageImage: Image,
        rect: NormRect,
        recSession: LazyOrtSession,
        vocab: List<String>,
    ): String {
        val rw = max(1f, rect.width * pageImage.width)
        val rh = max(1f, rect.height * pageImage.height)
        val targetW = (rw * (OCR_REC_HEIGHT / rh)).toInt().coerceIn(32, 1024)
        val nchw = renderRegionToNchw(
            image = pageImage,
            rect = rect,
            outW = targetW,
            outH = OCR_REC_HEIGHT,
            mean = floatArrayOf(0.5f, 0.5f, 0.5f),
            std = floatArrayOf(0.5f, 0.5f, 0.5f),
        )
        return recSession.withSession { env, session, runOpts ->
            val inputName = session.inputNames.first()
            OnnxTensor.createTensor(env, FloatBuffer.wrap(nchw), longArrayOf(1L, 3L, OCR_REC_HEIGHT.toLong(), targetW.toLong())).use { tensor ->
                session.run(mapOf(inputName to tensor), runOpts).use { outputs ->
                    val batch = outputs[0].value as Array<*>
                    val steps = batch[0] as Array<*>
                    val matrix = Array(steps.size) { i -> steps[i] as FloatArray }
                    decodeCtcGreedy(matrix, vocab)
                }
            }
        }
    }

    private suspend fun recognizeMangaOcr(pageImage: Image, regionBox: NormRect): String {
        val vocabFile = modelManager.resolveFile(ComicTranslationPackKind.OCR_CJK, "manga_ocr_vocab.txt")
            ?: return recognizeWithNativeFallback(pageImage, regionBox)
        val vocab = loadVocabFile(vocabFile)
        if (vocab.isEmpty()) return recognizeWithNativeFallback(pageImage, regionBox)

        val clsId = vocab.indexOf("[CLS]").takeIf { it >= 0 } ?: 2L.toInt()
        val sepId = vocab.indexOf("[SEP]").takeIf { it >= 0 } ?: 3L.toInt()
        val nchw = renderRegionToNchw(
            image = pageImage,
            rect = regionBox,
            outW = MANGA_OCR_SIZE,
            outH = MANGA_OCR_SIZE,
            mean = floatArrayOf(0.5f, 0.5f, 0.5f),
            std = floatArrayOf(0.5f, 0.5f, 0.5f),
        )

        val encoderHidden: Pair<Array<Array<FloatArray>>, LongArray> = mangaEncSession.withSession { env, session, runOpts ->
            val inputName = session.inputNames.first()
            OnnxTensor.createTensor(env, FloatBuffer.wrap(nchw), longArrayOf(1L, 3L, MANGA_OCR_SIZE.toLong(), MANGA_OCR_SIZE.toLong())).use { t ->
                session.run(mapOf(inputName to t), runOpts).use { out ->
                    val v = out[0].value as Array<Array<FloatArray>>
                    val seqLen = v[0].size.toLong()
                    val dim = v[0][0].size.toLong()
                    v to longArrayOf(1L, seqLen, dim)
                }
            }
        }

        val generated = ArrayList<Int>(64)
        generated += clsId
        mangaDecSession.withSession { env, session, runOpts ->
            val encSize = (encoderHidden.second[1] * encoderHidden.second[2]).toInt()
            val encFlat = FloatArray(encSize)
            val seq = encoderHidden.first[0]
            val dim = seq[0].size
            for (i in seq.indices) {
                System.arraycopy(seq[i], 0, encFlat, i * dim, dim)
            }
            val names = session.inputNames.toList()
            val idsName = names.firstOrNull { it.contains("input_ids", true) } ?: names[0]
            val encName = names.firstOrNull { it.contains("encoder", true) } ?: names.getOrElse(1) { names[0] }
            OnnxTensor.createTensor(env, FloatBuffer.wrap(encFlat), encoderHidden.second).use { encT ->
                for (step in 0 until MANGA_OCR_MAX_TOKENS) {
                    val ids = LongArray(generated.size) { generated[it].toLong() }
                    OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1L, ids.size.toLong())).use { idT ->
                        val nextId = session.run(mapOf(idsName to idT, encName to encT), runOpts).use { out ->
                            val logits = out[0].value as Array<Array<FloatArray>>
                            val last = logits[0][logits[0].lastIndex]
                            var best = 0
                            var bestV = last[0]
                            for (k in 1 until last.size) {
                                if (last[k] > bestV) { bestV = last[k]; best = k }
                            }
                            best
                        }
                        if (nextId == sepId) return@use
                        generated += nextId
                    }
                    if (generated.lastOrNull() == sepId) break
                }
            }
        }

        return generated.drop(1)
            .mapNotNull { id -> vocab.getOrNull(id) }
            .filterNot { it.startsWith("[") && it.endsWith("]") }
            .joinToString("") { if (it.startsWith("##")) it.substring(2) else it }
            .trim()
    }

    private suspend fun recognizeWithNativeVisionPadded(
        pageImage: Image,
        regionBox: NormRect,
        sourceLang: String,
        bubbleBox: NormRect?,
        bgArgb: Long,
    ): String = runCatching {
        val maskedImg = if (bubbleBox != null) {
            extractBubbleInteriorOnlyImage(
                pageImage = pageImage,
                bubbleBox = bubbleBox,
                textBox = regionBox,
                style = RegionStyle(bgArgb = bgArgb),
            )
        } else null
        val png = try {
            val targetImg = maskedImg ?: pageImage
            val srcRect = if (maskedImg != null) {
                Rect.makeWH(maskedImg.width.toFloat(), maskedImg.height.toFloat())
            } else {
                val sx = (regionBox.left * pageImage.width).toInt().coerceIn(0, (pageImage.width - 1).coerceAtLeast(0))
                val sy = (regionBox.top * pageImage.height).toInt().coerceIn(0, (pageImage.height - 1).coerceAtLeast(0))
                val sw = ((regionBox.right * pageImage.width).toInt() - sx).coerceAtLeast(1).coerceAtMost(pageImage.width - sx)
                val sh = ((regionBox.bottom * pageImage.height).toInt() - sy).coerceAtLeast(1).coerceAtMost(pageImage.height - sy)
                Rect.makeXYWH(sx.toFloat(), sy.toFloat(), sw.toFloat(), sh.toFloat())
            }
            val sw = srcRect.width.toInt().coerceAtLeast(1)
            val sh = srcRect.height.toInt().coerceAtLeast(1)
            val scale = if (sw < 360) 2 else 1
            val pad = 24
            val dw = sw * scale + pad * 2
            val dh = sh * scale + pad * 2
            val info = ImageInfo(dw, dh, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
            val bmp = Bitmap()
            bmp.allocPixels(info)
            try {
                val canvas = Canvas(bmp)
                canvas.clear(0xFFFFFFFF.toInt())
                canvas.drawImageRect(
                    image = targetImg,
                    src = srcRect,
                    dst = Rect.makeXYWH(pad.toFloat(), pad.toFloat(), (sw * scale).toFloat(), (sh * scale).toFloat()),
                    samplingMode = SamplingMode.LINEAR,
                    paint = null,
                    strict = true,
                )
                Image.makeFromBitmap(bmp).use { it.encodeToData(EncodedImageFormat.PNG, 100)?.bytes }
            } finally {
                bmp.close()
            }
        } finally {
            maskedImg?.close()
        }
        if (png == null || !nativeReader.isAvailable) return@runCatching ""
        val raw = nativeReader.read(png)
            .replace("-\n", "")
            .replace('\n', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        sanitizeLatinComicOcr(raw, sourceLang)
    }.getOrDefault("")

    private suspend fun recognizeWithNativeFallback(pageImage: Image, regionBox: NormRect): String = runCatching {
        val sx = (regionBox.left * pageImage.width).toInt().coerceIn(0, (pageImage.width - 1).coerceAtLeast(0))
        val sy = (regionBox.top * pageImage.height).toInt().coerceIn(0, (pageImage.height - 1).coerceAtLeast(0))
        val sw = ((regionBox.right * pageImage.width).toInt() - sx).coerceAtLeast(1).coerceAtMost(pageImage.width - sx)
        val sh = ((regionBox.bottom * pageImage.height).toInt() - sy).coerceAtLeast(1).coerceAtMost(pageImage.height - sy)
        val info = ImageInfo(sw, sh, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        val png = try {
            Canvas(bmp).drawImageRect(
                image = pageImage,
                src = Rect.makeXYWH(sx.toFloat(), sy.toFloat(), sw.toFloat(), sh.toFloat()),
                dst = Rect.makeWH(sw.toFloat(), sh.toFloat()),
                samplingMode = SamplingMode.LINEAR,
                paint = null,
                strict = true,
            )
            Image.makeFromBitmap(bmp).use { it.encodeToData(EncodedImageFormat.PNG, 100)?.bytes }
        } finally {
            bmp.close()
        }
        if (png == null || !nativeReader.isAvailable) return@runCatching ""
        nativeReader.read(png).replace(Regex("\\s+"), " ").trim()
    }.getOrDefault("")

    private fun renderRegionToNchw(
        image: Image,
        rect: NormRect,
        outW: Int,
        outH: Int,
        mean: FloatArray,
        std: FloatArray,
    ): FloatArray {
        val sx = (rect.left * image.width).toFloat().coerceIn(0f, (image.width - 1).coerceAtLeast(0).toFloat())
        val sy = (rect.top * image.height).toFloat().coerceIn(0f, (image.height - 1).coerceAtLeast(0).toFloat())
        val sw = (rect.width * image.width).coerceAtLeast(1f).coerceAtMost(image.width - sx)
        val sh = (rect.height * image.height).coerceAtLeast(1f).coerceAtMost(image.height - sy)
        val info = ImageInfo(outW, outH, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        try {
            Canvas(bmp).drawImageRect(
                image = image,
                src = Rect.makeXYWH(sx, sy, sw, sh),
                dst = Rect.makeWH(outW.toFloat(), outH.toFloat()),
                samplingMode = SamplingMode.LINEAR,
                paint = null,
                strict = true,
            )
            val px = bmp.readPixels(info, outW * 4, 0, 0) ?: ByteArray(outW * outH * 4)
            val plane = outW * outH
            val out = FloatArray(3 * plane)
            for (i in 0 until plane) {
                val b = i * 4
                val r = (px[b].toInt() and 0xFF) / 255f
                val g = (px[b + 1].toInt() and 0xFF) / 255f
                val bl = (px[b + 2].toInt() and 0xFF) / 255f
                out[i] = (r - mean[0]) / std[0]
                out[plane + i] = (g - mean[1]) / std[1]
                out[2 * plane + i] = (bl - mean[2]) / std[2]
            }
            return out
        } finally {
            bmp.close()
        }
    }

    private fun loadDict(pack: ComicTranslationPackKind, fileName: String): List<String> =
        dictCache.getOrPut("${pack.id}/$fileName") {
            val f = modelManager.resolveFile(pack, fileName) ?: return@getOrPut emptyList()
            loadVocabFile(f)
        }

    private fun loadVocabFile(file: File): List<String> =
        runCatching { file.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())

    override fun close() {
        dbDetSession.close()
        latinRecSession.close()
        koreanRecSession.close()
        chineseRecSession.close()
        mangaEncSession.close()
        mangaDecSession.close()
    }
}

private val CYRILLIC_TO_LATIN_HOMOGLYPHS = mapOf(
    'А' to 'A', 'В' to 'B', 'Е' to 'E', 'К' to 'K', 'М' to 'M', 'Н' to 'H',
    'О' to 'O', 'Р' to 'P', 'С' to 'C', 'Т' to 'T', 'Х' to 'X', 'Ч' to 'Y', 'У' to 'Y',
    'а' to 'a', 'е' to 'e', 'к' to 'k', 'м' to 'm', 'н' to 'h',
    'о' to 'o', 'р' to 'p', 'с' to 'c', 'т' to 't', 'х' to 'x', 'ч' to 'y', 'у' to 'y',
)

/**
 * Replaces stray Cyrillic homoglyphs misread by OCR on stylized Latin comic lettering
 * (e.g. `"OKAY?"` read as `"ОКАЧ?"`) when the line is predominantly Latin script.
 */
fun sanitizeLatinComicOcr(raw: String, sourceLang: String): String {
    if (normalizeTranslationLangCode(sourceLang) == "ru") return raw
    var latinCount = 0
    var cyrillicCount = 0
    for (ch in raw) {
        when (ch) {
            in 'A'..'Z', in 'a'..'z' -> latinCount++
            in '\u0400'..'\u04FF' -> cyrillicCount++
        }
    }
    if (cyrillicCount == 0 || latinCount == 0 || latinCount < cyrillicCount) return raw
    val sb = StringBuilder(raw.length)
    for (ch in raw) {
        if (ch in '\uAC00'..'\uD7AF' || ch in '\u1100'..'\u11FF' || ch in '\u3130'..'\u318F') continue
        sb.append(CYRILLIC_TO_LATIN_HOMOGLYPHS[ch] ?: ch)
    }
    return sb.toString().replace(Regex("\\s+"), " ").trim()
}
