package com.melanoxy.noteelus.data.comictranslation

import com.melanoxy.noteelus.core.crypto.sha256
import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.platform.ComicBookSession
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
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.math.max
import kotlin.math.min

/**
 * Loads raw comic page bytes as a Skia [Image], using `readPageBytes` for native archives
 * (`.cbz`, `.cbr`, `.cb7`, `.cbt`) and falling back to `renderPage(idx, 2400)` for `.pdf`
 * (whose `readPageBytes` unconditionally returns `null`).
 */
suspend fun loadComicPageForTranslation(
    session: ComicBookSession,
    pageIndex: Int,
): Pair<String, Image>? = withContext(Dispatchers.IO) {
    if (session.format.isNativeComicArchive) {
        val raw = session.readPageBytes(pageIndex)
        if (raw != null && raw.isNotEmpty()) {
            val hash = sha256(raw).joinToString("") { "%02x".format(it) }.take(16)
            val img = runCatching { Image.makeFromEncoded(raw) }.getOrNull()
            if (img != null) return@withContext hash to img
        }
    }
    val rendered = session.renderPage(pageIndex, maxWidthPx = 2_400) ?: return@withContext null
    val bmp = rendered.picture
    val w = bmp.width
    val h = bmp.height
    val argb = IntArray(w * h)
    bmp.readPixels(argb, 0, 0, w, h)
    val rgba = ByteArray(w * h * 4)
    for (i in argb.indices) {
        val c = argb[i]
        val o = i * 4
        rgba[o] = ((c ushr 16) and 0xFF).toByte()
        rgba[o + 1] = ((c ushr 8) and 0xFF).toByte()
        rgba[o + 2] = (c and 0xFF).toByte()
        rgba[o + 3] = ((c ushr 24) and 0xFF).toByte()
    }
    val hash = sha256Hex("pdf:${w}x${h}:$pageIndex:${argb.firstOrNull() ?: 0}:${argb.lastOrNull() ?: 0}").take(16)
    val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
    val skBmp = Bitmap()
    skBmp.allocPixels(info)
    try {
        skBmp.installPixels(info, rgba, w * 4)
        hash to Image.makeFromBitmap(skBmp)
    } finally {
        skBmp.close()
    }
}

class DesktopComicTranslationPipeline(
    private val modelManager: TranslationModelManager,
    private val settingsStore: ComicTranslationSettingsStore,
    private val store: ComicTranslationStore,
    scope: CoroutineScope,
) : AutoCloseable {

    val detector = ComicVisionDetector(modelManager, scope)
    val ocr = ComicTextOcrEngine(modelManager, scope)
    val lama = LamaInpainter(modelManager, scope)
    val qwenTranslator = OnnxQwen3Translator(modelManager, scope)
    val m2mTranslator = OnnxM2M100Translator(modelManager, scope)
    val llmClient = LocalLlmTranslationClient()

    suspend fun translatePage(
        session: ComicBookSession,
        request: ComicTranslationRequest,
        pageIndex: Int,
        previousPagesContext: List<String> = emptyList(),
    ): Result<ComicPageTranslation> = runCatching {
        val config = settingsStore.current
        if (!modelManager.isPackInstalled(ComicTranslationPackKind.VISION_CORE)) {
            throw IllegalStateException("Vision Core ONNX pack is not installed.")
        }
        val targetLang = normalizeTranslationLangCode(request.targetLang).takeIf { it != "auto" } ?: config.defaultTargetLang
        val sourceLang = normalizeTranslationLangCode(request.sourceLang)
        val loaded = loadComicPageForTranslation(session, pageIndex)
            ?: throw IllegalStateException("Unable to decode page $pageIndex")
        val (pageHash, pageImage) = loaded

        pageImage.use { img ->
            // Stage 1: Layout detection (RT-DETR-v2 + Webtoon tiling + reading-order sort)
            val detected = detector.detectRegions(
                pageImage = img,
                readingOrder = request.readingOrder,
                isLikelySfx = { box -> isLikelyDrawnSfx(cropImageRgba(img, box), box) },
                isLikelyCaption = { box -> isLikelyCaptionBox(cropImageRgba(img, box), box) },
            )

            // Stage 2: OCR + pure Skia style extraction & interior polygon estimation
            data class DraftRegion(
                val detected: DetectedComicRegion,
                val sourceText: String,
                val style: RegionStyle,
                val polygon: List<NormPoint>,
            )
            val drafts = ArrayList<DraftRegion>(detected.size)
            for (det in detected) {
                val styleCropRect = det.bubbleBox ?: det.textBox
                val crop = cropImageRgba(img, styleCropRect)
                val preStyle = extractRegionStyle(crop, "")
                val ocrText = ocr.recognizeRegion(
                    pageImage = img,
                    regionBox = det.textBox,
                    sourceLang = sourceLang,
                    bubbleBox = det.bubbleBox,
                    bgArgb = preStyle.bgArgb,
                )
                val style = extractRegionStyle(crop, ocrText)
                val poly = estimateBubblePolygon(crop, styleCropRect, style.bgArgb, det.kind)
                if (ocrText.isNotBlank()) {
                    drafts += DraftRegion(det, ocrText, style, poly)
                }
            }

            // Stage 3: Full-page context-aware Qwen3-1.7B ONNX translation (M2M100 fallback)
            val translatedById = LinkedHashMap<String, Pair<String, String?>>()
            val translatableDrafts = drafts.filterNot { it.detected.kind == RegionKind.SFX_DRAWN }
            var usedModelTag = "onnx:qwen3-1.7b-int4"
            if (translatableDrafts.isNotEmpty()) {
                if (qwenTranslator.isReady()) {
                    val inputs = translatableDrafts.map { d ->
                        LlmTranslationInputRegion(
                            id = d.detected.id,
                            kind = d.detected.kind,
                            sourceText = d.sourceText,
                            charBudget = max(12, (d.sourceText.length * 1.25f).toInt()),
                            isShouting = d.style.isBold || d.sourceText.contains('!'),
                            isCaption = d.detected.kind == RegionKind.CAPTION_BOX,
                        )
                    }
                    val batchOut = runCatching {
                        qwenTranslator.translatePageBubbles(inputs, sourceLang, targetLang)
                    }.getOrNull().orEmpty()
                    for (item in batchOut) {
                        if (item.translation.isNotBlank()) {
                            translatedById[item.id] = item.translation to item.sfxGloss
                        }
                    }
                    // Retry any individual missed region cleanly with Qwen3.
                    for (d in translatableDrafts) {
                        if (d.detected.id in translatedById) continue
                        val single = runCatching {
                            qwenTranslator.translateSingle(d.sourceText, sourceLang, targetLang)
                        }.getOrNull()
                        if (!single.isNullOrBlank()) {
                            translatedById[d.detected.id] = single to null
                        }
                    }
                } else if (m2mTranslator.isReady()) {
                    usedModelTag = "onnx:m2m100-418m"
                    for (d in translatableDrafts) {
                        val tr = m2mTranslator.translate(d.sourceText, sourceLang, targetLang)
                        translatedById[d.detected.id] = tr to null
                    }
                } else {
                    throw IllegalStateException("Built-in ONNX translation pack is not installed.")
                }
            }
            for (d in drafts) {
                if (d.detected.kind == RegionKind.SFX_DRAWN) {
                    translatedById[d.detected.id] = d.sourceText to d.sourceText.take(24)
                }
            }

            // Stage 4: Pixel-exact interior bubble cleaning (or Tier-2 LaMa crop for floating/noisy text)
            val finalRegions = ArrayList<TranslatedRegion>(drafts.size)
            for (d in drafts) {
                val (trText, sfxGloss) = translatedById[d.detected.id] ?: (d.sourceText to null)
                var patchRef: String? = null
                var patchBounds: NormRect? = null
                if (d.detected.kind == RegionKind.SPEECH_BUBBLE && !lama.needsTier2Inpaint(d.detected.kind, d.style, forceInpaint = false)) {
                    val cleanPatch = runCatching {
                        buildBubbleInteriorCleanPatch(img, d.detected.bubbleBox ?: d.detected.textBox, d.detected.textBox, d.style)
                    }.getOrNull()
                    if (cleanPatch != null) {
                        val ref = "p${pageIndex.toString().padStart(4, '0')}_${d.detected.id}.png"
                        if (store.writePatch(request.comicKey, targetLang, ref, cleanPatch.second, request.sealedContainerUuid)) {
                            patchRef = ref
                            patchBounds = cleanPatch.first
                        }
                    }
                } else if (lama.needsTier2Inpaint(d.detected.kind, d.style, forceInpaint = false)) {
                    val inpainted = runCatching {
                        lama.inpaintPatchPng(img, d.detected.textBox, d.style.bgArgb)
                    }.getOrNull()
                    if (inpainted != null) {
                        val ref = "p${pageIndex.toString().padStart(4, '0')}_${d.detected.id}.png"
                        if (store.writePatch(request.comicKey, targetLang, ref, inpainted.second, request.sealedContainerUuid)) {
                            patchRef = ref
                            patchBounds = inpainted.first
                        }
                    }
                }
                finalRegions += TranslatedRegion(
                    id = d.detected.id,
                    kind = d.detected.kind,
                    bubblePolygon = d.polygon,
                    textBox = d.detected.bubbleBox ?: d.detected.textBox,
                    patchBounds = patchBounds,
                    style = d.style,
                    sourceText = d.sourceText,
                    translatedText = trText,
                    sfxGloss = sfxGloss,
                    patchRef = patchRef,
                )
            }

            // Stage 5: Atomic sidecar persistence (preserving user-edited regions)
            val pageObj = ComicPageTranslation(
                pageIndex = pageIndex,
                pageHash = pageHash,
                sourceWidth = img.width,
                sourceHeight = img.height,
                regions = finalRegions,
                updatedAtMillis = System.currentTimeMillis(),
            )
            val modelTag = usedModelTag
            val engineKind = ComicTranslationEngineKind.ONNX_BUILTIN
            store.writePage(
                comicKey = request.comicKey,
                targetLang = targetLang,
                page = pageObj,
                sourceLang = sourceLang,
                engine = engineKind,
                modelId = modelTag,
                pageCount = max(request.pageCount, session.pageCount),
                sealedContainerUuid = request.sealedContainerUuid,
                resetUserEdits = request.resetUserEdits,
                nowMillis = pageObj.updatedAtMillis,
            ) ?: throw IllegalStateException("Failed to persist translation for page $pageIndex")
        }
    }

    /**
     * Runs targeted Tier-2 LaMa crop inpainting on a single existing region (e.g. when the user
     * chooses "Effacer et traduire dans l'image" for a drawn SFX).
     */
    suspend fun forceInpaintSingleRegion(
        session: ComicBookSession,
        request: ComicTranslationRequest,
        pageIndex: Int,
        regionId: String,
    ): Result<ComicPageTranslation> = runCatching {
        val targetLang = normalizeTranslationLangCode(request.targetLang).takeIf { it != "auto" }
            ?: settingsStore.current.defaultTargetLang
        val existing = store.readPage(request.comicKey, targetLang, pageIndex, request.sealedContainerUuid)
            ?: throw IllegalStateException("Page translation not found")
        val target = existing.regions.firstOrNull { it.id == regionId }
            ?: throw IllegalStateException("Region $regionId not found")
        val (_, img) = loadComicPageForTranslation(session, pageIndex)
            ?: throw IllegalStateException("Unable to decode page $pageIndex")
        img.use { pageImg ->
            val inpainted = lama.inpaintPatchPng(pageImg, target.textBox, target.style.bgArgb)
                ?: throw IllegalStateException("LaMa inpainting model unavailable")
            val ref = "p${pageIndex.toString().padStart(4, '0')}_${target.id}.png"
            store.writePatch(request.comicKey, targetLang, ref, inpainted.second, request.sealedContainerUuid)
            val updatedRegions = existing.regions.map { r ->
                if (r.id == regionId) {
                    r.copy(
                        forceInpaint = true,
                        patchRef = ref,
                        patchBounds = inpainted.first,
                        translatedText = r.translatedText.ifBlank { r.sfxGloss.orEmpty() },
                        userEdited = true,
                    )
                } else r
            }
            val updated = existing.copy(regions = updatedRegions, updatedAtMillis = System.currentTimeMillis())
            store.writePage(
                comicKey = request.comicKey,
                targetLang = targetLang,
                page = updated,
                sealedContainerUuid = request.sealedContainerUuid,
                resetUserEdits = true,
                nowMillis = updated.updatedAtMillis,
            ) ?: throw IllegalStateException("Failed to persist updated page")
        }
    }

    private fun renderAnnotatedThumbnailJpeg(image: Image, regions: List<DetectedComicRegion>): ByteArray? = runCatching {
        val maxSide = 1024f
        val scale = min(1f, maxSide / max(image.width, image.height).toFloat())
        val tw = max(64, (image.width * scale).toInt())
        val th = max(64, (image.height * scale).toInt())
        val info = ImageInfo(tw, th, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        try {
            val canvas = Canvas(bmp)
            canvas.drawImageRect(
                image = image,
                src = Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                dst = Rect.makeWH(tw.toFloat(), th.toFloat()),
                samplingMode = SamplingMode.LINEAR,
                paint = null,
                strict = true,
            )
            val paint = Paint().apply {
                isAntiAlias = true
                color = 0xFFE53935.toInt()
                mode = PaintMode.STROKE
                strokeWidth = 2.5f
            }
            paint.use { p ->
                for (r in regions) {
                    canvas.drawRect(
                        Rect.makeLTRB(r.textBox.left * tw, r.textBox.top * th, r.textBox.right * tw, r.textBox.bottom * th),
                        p,
                    )
                }
            }
            Image.makeFromBitmap(bmp).use { it.encodeToData(EncodedImageFormat.JPEG, 80)?.bytes }
        } finally {
            bmp.close()
        }
    }.getOrNull()

    override fun close() {
        detector.close()
        ocr.close()
        lama.close()
        qwenTranslator.close()
        m2mTranslator.close()
        llmClient.close()
    }
}
