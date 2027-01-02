package com.melanoxy.noteelus.data.comictranslation

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Typeface
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Generates a side-by-side Light/Dark visual preview of bundled SIL OFL comic fonts
 * (`Patrick Hand SC`, `Patrick Hand`, `Comic Neue`, `Literata`) with full French diacritics
 * (`É, È, Ê, Ç, Œ, « »`), oval bubbles, stroked floating text, and untouched drawn SFX notes.
 *
 * Writes to the artifact path only when `-Dnoteelus.renderComicPreview=true` is passed.
 */
class ComicTranslationPreviewTest {

    @Test
    fun renderLightAndDarkComicTranslationPreview() {
        val pageW = 600
        val pageH = 820
        val lightPng = renderSamplePage(isDark = false, pageW = pageW, pageH = pageH)
        val darkPng = renderSamplePage(isDark = true, pageW = pageW, pageH = pageH)
        assertNotNull(lightPng)
        assertNotNull(darkPng)
        assertTrue(lightPng.size > 1_000)
        assertTrue(darkPng.size > 1_000)

        if (System.getProperty("noteelus.renderComicPreview") == "true") {
            val combinedW = pageW * 2 + 36
            val combinedH = pageH + 64
            val info = ImageInfo(combinedW, combinedH, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
            val bmp = Bitmap()
            bmp.allocPixels(info)
            val canvas = Canvas(bmp)
            canvas.clear(0xFF14161D.toInt())
            val titleTf = assertNotNull(SkiaComicPageCompositor.loadBundledFont("font/nunito_bold.ttf"))
            val titleFont = Font(titleTf, 18f)
            Paint().apply { color = 0xFFE5E7EB.toInt(); isAntiAlias = true }.use { p ->
                canvas.drawString("Light Reader Backdrop — VF Typesetting (OFL Fonts)", 24f, 36f, titleFont, p)
                canvas.drawString("Dark Reader Backdrop — VF Typesetting (OFL Fonts)", pageW + 32f, 36f, titleFont, p)
            }
            titleFont.close()
            Image.makeFromEncoded(lightPng).use { canvas.drawImage(it, 12f, 52f) }
            Image.makeFromEncoded(darkPng).use { canvas.drawImage(it, pageW + 24f, 52f) }

            val outPath = System.getProperty("noteelus.renderComicPreviewPath")
                ?: "/Users/maguillaud/.gemini/antigravity/brain/3c22c3c6-24ff-42e1-a915-5a2504308ef4/comic_translation_preview.png"
            val outFile = File(outPath)
            outFile.parentFile?.mkdirs()
            val bytes = Image.makeFromBitmap(bmp).use { it.encodeToData(EncodedImageFormat.PNG, 95)?.bytes }
            bmp.close()
            assertNotNull(bytes)
            outFile.writeBytes(bytes)
        }
    }

    private fun renderSamplePage(isDark: Boolean, pageW: Int, pageH: Int): ByteArray? {
        val info = ImageInfo(pageW, pageH, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        val canvas = Canvas(bmp)
        canvas.clear(if (isDark) 0xFF1B1F29.toInt() else 0xFFE7ECF3.toInt())

        // Panel backgrounds
        Paint().apply { color = if (isDark) 0xFF283044.toInt() else 0xFFD5DCE6.toInt() }.use { p ->
            canvas.drawRRect(RRect.makeXYWH(24f, 24f, 552f, 250f, 10f), p)
            canvas.drawRRect(RRect.makeXYWH(24f, 294f, 552f, 240f, 10f), p)
            canvas.drawRRect(RRect.makeXYWH(24f, 554f, 552f, 240f, 10f), p)
        }

        // Caption box (yellow Franco-Belgian cartouche)
        Paint().apply { color = 0xFFFFF3B0.toInt() }.use { p ->
            canvas.drawRect(Rect.makeLTRB(44f, 40f, 360f, 114f), p)
        }
        Paint().apply { color = 0xFF1F242D.toInt(); mode = PaintMode.STROKE; strokeWidth = 2f }.use { p ->
            canvas.drawRect(Rect.makeLTRB(44f, 40f, 360f, 114f), p)
        }

        // Speech bubble 1 (BD Franco-Belgian small caps)
        Paint().apply { color = 0xFFFFFFFF.toInt(); isAntiAlias = true }.use { p ->
            canvas.drawOval(Rect.makeLTRB(230f, 132f, 552f, 256f), p)
        }
        Paint().apply { color = 0xFF151515.toInt(); mode = PaintMode.STROKE; strokeWidth = 2.2f; isAntiAlias = true }.use { p ->
            canvas.drawOval(Rect.makeLTRB(230f, 132f, 552f, 256f), p)
        }

        // Speech bubble 2 (US Comics bold shout)
        Paint().apply { color = 0xFFFFFFFF.toInt(); isAntiAlias = true }.use { p ->
            canvas.drawOval(Rect.makeLTRB(48f, 326f, 386f, 474f), p)
        }
        Paint().apply { color = 0xFF151515.toInt(); mode = PaintMode.STROKE; strokeWidth = 2.5f; isAntiAlias = true }.use { p ->
            canvas.drawOval(Rect.makeLTRB(48f, 326f, 386f, 474f), p)
        }

        // Drawn SFX artwork (left untouched!)
        val sfxTf = SkiaComicPageCompositor.loadBundledFont("font/comic_neue_bold_italic.ttf") ?: Typeface.makeEmpty()
        val sfxFont = Font(sfxTf, 54f)
        Paint().apply { color = 0xFF111111.toInt(); mode = PaintMode.STROKE; strokeWidth = 8f; isAntiAlias = true }.use { p ->
            canvas.drawString("KRAKOOM!", 278f, 700f, sfxFont, p)
        }
        Paint().apply { color = 0xFFFF5722.toInt(); isAntiAlias = true }.use { p ->
            canvas.drawString("KRAKOOM!", 278f, 700f, sfxFont, p)
        }
        sfxFont.close()

        val baseImg = Image.makeFromBitmap(bmp)
        bmp.close()

        val page = ComicPageTranslation(
            pageIndex = 0,
            sourceWidth = pageW,
            sourceHeight = pageH,
            regions = listOf(
                TranslatedRegion(
                    id = "r00",
                    kind = RegionKind.CAPTION_BOX,
                    bubblePolygon = NormRect(48f / pageW, 44f / pageH, 356f / pageW, 110f / pageH).toPolygon(),
                    textBox = NormRect(48f / pageW, 44f / pageH, 356f / pageW, 110f / pageH),
                    style = RegionStyle(fgArgb = 0xFF1E1B14L, bgArgb = 0xFFFFF3B0L, isAllCaps = false),
                    sourceText = "Paris, midnight. The storm approaches.",
                    translatedText = "Paris, minuit. L'orage approche déjà sur la Seine…",
                ),
                TranslatedRegion(
                    id = "r01",
                    kind = RegionKind.SPEECH_BUBBLE,
                    bubblePolygon = ovalPolygon(NormRect(256f / pageW, 142f / pageH, 526f / pageW, 246f / pageH)),
                    textBox = NormRect(264f / pageW, 146f / pageH, 518f / pageW, 242f / pageH),
                    style = RegionStyle(fgArgb = 0xFF141414L, bgArgb = 0xFFFFFFFFL, isAllCaps = true),
                    sourceText = "Where did you put the key?",
                    translatedText = "« Où est passée la clé du cœur ? »",
                ),
                TranslatedRegion(
                    id = "r02",
                    kind = RegionKind.SPEECH_BUBBLE,
                    bubblePolygon = ovalPolygon(NormRect(72f / pageW, 340f / pageH, 362f / pageW, 460f / pageH)),
                    textBox = NormRect(82f / pageW, 344f / pageH, 352f / pageW, 456f / pageH),
                    style = RegionStyle(fgArgb = 0xFF111111L, bgArgb = 0xFFFFFFFFL, isBold = true, isAllCaps = false),
                    sourceText = "Wait! Écoutez ça !",
                    translatedText = "Attendez ! Écoutez cet écho derrière le mur !",
                ),
                TranslatedRegion(
                    id = "r03",
                    kind = RegionKind.FLOATING_TEXT,
                    bubblePolygon = NormRect(52f / pageW, 594f / pageH, 320f / pageW, 650f / pageH).toPolygon(),
                    textBox = NormRect(52f / pageW, 594f / pageH, 320f / pageW, 650f / pageH),
                    style = RegionStyle(
                        fgArgb = 0xFFFFFFFFL,
                        bgArgb = if (isDark) 0xFF283044L else 0xFFD5DCE6L,
                        hasStroke = true,
                        strokeArgb = 0xFF111111L,
                        isBold = true,
                    ),
                    sourceText = "Run!",
                    translatedText = "COUREZ VITE !",
                ),
                TranslatedRegion(
                    id = "r04",
                    kind = RegionKind.SFX_DRAWN,
                    bubblePolygon = NormRect(280f / pageW, 650f / pageH, 558f / pageW, 718f / pageH).toPolygon(),
                    textBox = NormRect(280f / pageW, 650f / pageH, 558f / pageW, 718f / pageH),
                    sourceText = "KRAKOOM!",
                    translatedText = "BOUM !",
                    sfxGloss = "BOUM !",
                ),
            ),
        )

        return baseImg.use {
            SkiaComicPageCompositor.renderTranslatedPagePng(
                baseImage = it,
                translation = page,
                patchBytesByRef = emptyMap(),
                fontPreset = ComicFontPreset.FRANCO_BELGE,
                sfxMode = SfxDisplayMode.DISCREET_NOTE,
                format = EncodedImageFormat.PNG,
            )
        }
    }

    private fun ovalPolygon(rect: NormRect, vertices: Int = 24): List<NormPoint> =
        (0 until vertices).map { i ->
            val a = (2.0 * Math.PI * i) / vertices
            NormPoint(
                x = rect.centerX + cos(a).toFloat() * rect.width * 0.5f,
                y = rect.centerY + sin(a).toFloat() * rect.height * 0.5f,
            )
        }
}
