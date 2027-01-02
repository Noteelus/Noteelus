package com.melanoxy.noteelus.data.comictranslation

import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.Path
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Typeface
import org.jetbrains.skia.Data
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Skia full-page VF compositor used for standalone translated `.cbz` export and visual
 * preview rendering. Loads bundled SIL OFL comic fonts (`Patrick Hand`, `Patrick Hand SC`,
 * `Comic Neue`, `Literata`, `Nunito`) from classpath resources when available.
 */
object SkiaComicPageCompositor {

    private val loadedTypefaces = HashMap<String, Typeface>()

    fun loadBundledFont(resourcePath: String): Typeface? {
        loadedTypefaces[resourcePath]?.let { return it }
        val cl = Thread.currentThread().contextClassLoader
        val bytes = cl?.getResourceAsStream(resourcePath)?.use { it.readBytes() }
            ?: cl?.getResourceAsStream("composeResources/noteelus.core.resources.generated.resources/$resourcePath")?.use { it.readBytes() }
            ?: run {
                val candidates = listOf(
                    File("core/resources/src/commonMain/composeResources/$resourcePath"),
                    File("../../core/resources/src/commonMain/composeResources/$resourcePath"),
                    File("../core/resources/src/commonMain/composeResources/$resourcePath"),
                )
                candidates.firstOrNull { it.isFile }?.readBytes()
            }
            ?: return null
        val tf = runCatching {
            FontMgr.default.makeFromData(Data.makeFromBytes(bytes))
        }.getOrNull() ?: return null
        loadedTypefaces[resourcePath] = tf
        return tf
    }

    private fun resolveFallbackTypeface(): Typeface =
        FontMgr.default.matchFamilyStyle("Helvetica", org.jetbrains.skia.FontStyle.NORMAL)
            ?: FontMgr.default.matchFamilyStyle("Arial", org.jetbrains.skia.FontStyle.NORMAL)
            ?: FontMgr.default.matchFamilyStyle(null, org.jetbrains.skia.FontStyle.NORMAL)
            ?: Typeface.makeEmpty()

    private fun resolveTypeface(
        preset: ComicFontPreset,
        region: TranslatedRegion,
    ): Typeface {
        val fontRelPath = when (preset) {
            ComicFontPreset.CLEAN_SANS -> if (region.style.isBold) "font/nunito_bold.ttf" else "font/nunito_regular.ttf"
            ComicFontPreset.FRANCO_BELGE -> when {
                region.kind == RegionKind.CAPTION_BOX -> "font/literata_regular.ttf"
                region.style.isAllCaps -> "font/patrick_hand_sc_regular.ttf"
                else -> "font/patrick_hand_regular.ttf"
            }
            ComicFontPreset.US_COMICS -> when {
                region.style.isBold && region.style.isItalic -> "font/comic_neue_bold_italic.ttf"
                region.style.isBold -> "font/comic_neue_bold.ttf"
                region.style.isItalic -> "font/comic_neue_italic.ttf"
                else -> "font/comic_neue_regular.ttf"
            }
            ComicFontPreset.MANGA -> if (region.style.isBold) "font/comic_neue_bold.ttf" else "font/patrick_hand_regular.ttf"
            ComicFontPreset.AUTO -> when {
                region.kind == RegionKind.CAPTION_BOX -> "font/comic_neue_italic.ttf"
                region.style.isAllCaps -> "font/patrick_hand_sc_regular.ttf"
                region.style.isBold -> "font/comic_neue_bold.ttf"
                else -> "font/patrick_hand_regular.ttf"
            }
        }
        return loadBundledFont(fontRelPath)
            ?: resolveFallbackTypeface()
    }

    fun renderTranslatedPagePng(
        baseImage: Image,
        translation: ComicPageTranslation,
        patchBytesByRef: Map<String, ByteArray>,
        fontPreset: ComicFontPreset,
        sfxMode: SfxDisplayMode,
        quality: Int = 92,
        format: EncodedImageFormat = EncodedImageFormat.JPEG,
    ): ByteArray? {
        val w = baseImage.width
        val h = baseImage.height
        val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        return try {
            val canvas = Canvas(bmp)
            canvas.drawImage(baseImage, 0f, 0f)

            // Pass 1: Cleaning (Tier-1 vector fill or Tier-2 LaMa patch)
            for (region in translation.regions) {
                if (!region.shouldCleanAndTypeset) continue
                val patchRef = region.patchRef
                val patchBytes = patchRef?.let { patchBytesByRef[it] }
                if (patchBytes != null) {
                    val pRect = (region.patchBounds ?: region.textBox).clamped()
                    val patchImg = runCatching { Image.makeFromEncoded(patchBytes) }.getOrNull()
                    if (patchImg != null) {
                        patchImg.use {
                            canvas.drawImageRect(
                                image = it,
                                src = Rect.makeWH(it.width.toFloat(), it.height.toFloat()),
                                dst = Rect.makeLTRB(pRect.left * w, pRect.top * h, pRect.right * w, pRect.bottom * h),
                                samplingMode = SamplingMode.LINEAR,
                                paint = null,
                                strict = true,
                            )
                        }
                        continue
                    }
                }
                val poly = region.effectivePolygon
                if (poly.size >= 3) {
                    val path = org.jetbrains.skia.PathBuilder().run {
                        moveTo(poly[0].x * w, poly[0].y * h)
                        for (i in 1 until poly.size) lineTo(poly[i].x * w, poly[i].y * h)
                        closePath()
                        detach()
                    }
                    Paint().apply {
                        isAntiAlias = true
                        color = region.style.bgArgb.toInt()
                        mode = PaintMode.FILL
                    }.use { canvas.drawPath(path, it) }
                    path.close()
                }
            }

            // Pass 2: Styled lettering & discreet SFX notes
            for (region in translation.regions) {
                if (region.hidden) continue
                if (region.kind == RegionKind.SFX_DRAWN && !region.forceInpaint) {
                    if (sfxMode == SfxDisplayMode.DISCREET_NOTE) {
                        val gloss = region.sfxGloss?.takeIf(String::isNotBlank)
                            ?: region.translatedText.takeIf(String::isNotBlank)
                            ?: continue
                        drawSfxGlossPill(canvas, region.textBox, gloss, w, h)
                    }
                    continue
                }
                val text = region.translatedText.trim()
                if (text.isEmpty()) continue
                val renderedText = if (region.style.isAllCaps) text.uppercase() else text
                drawFittedRegionText(canvas, region, renderedText, fontPreset, w, h)
            }

            Image.makeFromBitmap(bmp).use { it.encodeToData(format, quality)?.bytes }
        } finally {
            bmp.close()
        }
    }

    private fun drawSfxGlossPill(canvas: Canvas, box: NormRect, gloss: String, w: Int, h: Int) {
        val tf = loadBundledFont("font/nunito_bold.ttf") ?: resolveFallbackTypeface()
        val fontSize = (min(w, h) * 0.019f).coerceIn(11f, 22f)
        val font = Font(tf, fontSize)
        val tw = font.measureTextWidth(gloss)
        val padX = fontSize * 0.55f
        val padY = fontSize * 0.30f
        val pillW = tw + padX * 2f
        val pillH = fontSize + padY * 2f
        val px = (box.right * w - pillW * 0.5f).coerceIn(4f, (w - pillW - 4f).coerceAtLeast(4f))
        val py = (box.bottom * h - pillH * 0.25f).coerceIn(4f, (h - pillH - 4f).coerceAtLeast(4f))
        val rrect = RRect.makeXYWH(px, py, pillW, pillH, pillH * 0.5f)
        Paint().apply {
            isAntiAlias = true
            color = 0xCC1B1E24.toInt()
            mode = PaintMode.FILL
        }.use { canvas.drawRRect(rrect, it) }
        Paint().apply {
            isAntiAlias = true
            color = 0xFFF7F8FA.toInt()
            mode = PaintMode.FILL
        }.use {
            canvas.drawString(gloss, px + padX, py + padY + fontSize * 0.80f, font, it)
        }
        font.close()
    }

    private fun drawFittedRegionText(
        canvas: Canvas,
        region: TranslatedRegion,
        text: String,
        fontPreset: ComicFontPreset,
        w: Int,
        h: Int,
    ) {
        val rect = region.textBox
        val wFactor = if (region.kind == RegionKind.SPEECH_BUBBLE) 0.72f else 0.86f
        val hFactor = if (region.kind == RegionKind.SPEECH_BUBBLE) 0.70f else 0.84f
        val boxW = max(16f, rect.width * w * wFactor)
        val boxH = max(16f, rect.height * h * hFactor)
        val cx = rect.centerX * w
        val cy = rect.centerY * h
        val tf = resolveTypeface(fontPreset, region)

        var lo = 9f
        var hi = (min(w, h) * 0.048f).coerceIn(14f, 64f)
        var bestSize = lo
        var bestLines = wrapWordsBalanced(text, boxW, Font(tf, lo))
        repeat(9) {
            val mid = (lo + hi) * 0.5f
            val f = Font(tf, mid)
            val lines = wrapWordsBalanced(text, boxW, f)
            val lineHeight = mid * 1.18f
            val totalH = lines.size * lineHeight
            val fitsW = lines.all { f.measureTextWidth(it) <= boxW * 1.02f }
            f.close()
            if (fitsW && totalH <= boxH) {
                bestSize = mid
                bestLines = lines
                lo = mid
            } else {
                hi = mid
            }
        }

        val font = Font(tf, bestSize)
        val lineHeight = bestSize * 1.18f
        val startY = cy - (bestLines.size * lineHeight) * 0.5f + bestSize * 0.84f

        canvas.save()
        if (region.style.rotationDeg != 0f) {
            canvas.rotate(region.style.rotationDeg, cx, cy)
        }
        for ((idx, line) in bestLines.withIndex()) {
            val lw = font.measureTextWidth(line)
            val lx = when (region.style.alignment) {
                TextAlignMode.START -> cx - boxW * 0.5f
                TextAlignMode.END -> cx + boxW * 0.5f - lw
                TextAlignMode.CENTER -> cx - lw * 0.5f
            }
            val ly = startY + idx * lineHeight
            if (region.style.hasStroke) {
                Paint().apply {
                    isAntiAlias = true
                    color = region.style.strokeArgb.toInt()
                    mode = PaintMode.STROKE
                    strokeWidth = max(1.5f, bestSize * 0.14f)
                }.use { canvas.drawString(line, lx, ly, font, it) }
            }
            Paint().apply {
                isAntiAlias = true
                color = region.style.fgArgb.toInt()
                mode = PaintMode.FILL
            }.use { canvas.drawString(line, lx, ly, font, it) }
        }
        canvas.restore()
        font.close()
    }

    private fun wrapWordsBalanced(text: String, maxWidthPx: Float, font: Font): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = ArrayList<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (current.isEmpty() || font.measureTextWidth(candidate) <= maxWidthPx) {
                current = StringBuilder(candidate)
            } else {
                lines += current.toString()
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return lines
    }
}

suspend fun exportTranslatedComicCbz(
    session: ComicBookSession,
    store: ComicTranslationStore,
    comicKey: String,
    targetLang: String,
    outputPath: String,
    fontPreset: ComicFontPreset,
    sfxMode: SfxDisplayMode,
    sealedContainerUuid: String? = null,
): Result<Long> = withContext(Dispatchers.IO) {
    runCatching {
        val outFile = File(outputPath)
        outFile.parentFile?.mkdirs()
        val tmpFile = File(outFile.parentFile, "${outFile.name}.part")
        try {
            ZipOutputStream(tmpFile.outputStream().buffered()).use { zip ->
                for (pageIdx in 0 until session.pageCount) {
                    val entryName = "page_${pageIdx.toString().padStart(4, '0')}.jpg"
                    val rawBytes = if (session.format.isNativeComicArchive) {
                        session.readPageBytes(pageIdx)
                    } else null
                    val translation = store.readPage(comicKey, targetLang, pageIdx, sealedContainerUuid)
                    val outBytes: ByteArray? = if (translation == null || translation.regions.isEmpty()) {
                        rawBytes ?: session.renderPage(pageIdx, maxWidthPx = 2_400)?.let {
                            encodePageFallbackJpeg(it.picture)
                        }
                    } else {
                        val skiaImg = if (rawBytes != null) {
                            runCatching { Image.makeFromEncoded(rawBytes) }.getOrNull()
                        } else null
                        if (skiaImg != null) {
                            skiaImg.use { img ->
                                val patches = LinkedHashMap<String, ByteArray>()
                                for (r in translation.regions) {
                                    val ref = r.patchRef ?: continue
                                    store.readPatch(comicKey, targetLang, ref, sealedContainerUuid)?.let { patches[ref] = it }
                                }
                                SkiaComicPageCompositor.renderTranslatedPagePng(
                                    baseImage = img,
                                    translation = translation,
                                    patchBytesByRef = patches,
                                    fontPreset = fontPreset,
                                    sfxMode = sfxMode,
                                    format = EncodedImageFormat.JPEG,
                                )
                            }
                        } else {
                            rawBytes
                        }
                    }
                    if (outBytes != null && outBytes.isNotEmpty()) {
                        zip.putNextEntry(ZipEntry(entryName))
                        zip.write(outBytes)
                        zip.closeEntry()
                    }
                }
            }
            if (!tmpFile.renameTo(outFile)) {
                outFile.delete()
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            outFile.length()
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }
}

private fun encodePageFallbackJpeg(bitmap: androidx.compose.ui.graphics.ImageBitmap): ByteArray? = runCatching {
    val w = bitmap.width
    val h = bitmap.height
    val argb = IntArray(w * h)
    bitmap.readPixels(argb, 0, 0, w, h)
    val rgba = ByteArray(w * h * 4)
    for (i in argb.indices) {
        val c = argb[i]
        val o = i * 4
        rgba[o] = ((c ushr 16) and 0xFF).toByte()
        rgba[o + 1] = ((c ushr 8) and 0xFF).toByte()
        rgba[o + 2] = (c and 0xFF).toByte()
        rgba[o + 3] = ((c ushr 24) and 0xFF).toByte()
    }
    val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
    val skBmp = Bitmap()
    skBmp.allocPixels(info)
    try {
        skBmp.installPixels(info, rgba, w * 4)
        Image.makeFromBitmap(skBmp).use { it.encodeToData(EncodedImageFormat.JPEG, 92)?.bytes }
    } finally {
        skBmp.close()
    }
}.getOrNull()
