package com.melanoxy.noteelus.data.comictranslation

import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.localai.InpaintBrushStroke
import com.melanoxy.noteelus.data.localai.InpaintStrokePoint
import com.melanoxy.noteelus.data.localai.RagPassage
import com.melanoxy.noteelus.data.localai.buildAskNotesRagPrompts
import com.melanoxy.noteelus.data.localai.buildAutoOrgPrompts
import com.melanoxy.noteelus.data.localai.buildTaskExtractionPrompts
import com.melanoxy.noteelus.data.localai.buildTranslatePrompts
import com.melanoxy.noteelus.data.localai.extractRagCitedIndices
import com.melanoxy.noteelus.data.localai.parseAutoOrgSuggestion
import com.melanoxy.noteelus.data.localai.parseExtractedAgendaTasks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Live ONNX Runtime integration tests exercising real installed Qwen3-1.7B, LaMa, and OCR models
 * when present in the local Noteelus app-data directory. Skips cleanly on machines without weights.
 */
class LocalAiLiveOnnxTest {

    private fun installedModelsDir(): File? {
        val home = System.getProperty("user.home") ?: return null
        val candidates = listOf(
            File(home, "Library/Application Support/Noteelus/translation-models"),
            File(home, ".local/share/Noteelus/translation-models"),
        )
        return candidates.firstOrNull { it.isDirectory }
    }

    private fun createModelManager(): TranslationModelManager? {
        val root = installedModelsDir() ?: return null
        val store = ComicTranslationSettingsStore(InMemoryDeviceSettings())
        return TranslationModelManager(modelsRootDir = root, settingsStore = store)
    }

    @Test
    fun liveQwen3StreamingTranslateTasksAutoOrgRagAndCancel() = runBlocking {
        val mm = createModelManager() ?: return@runBlocking
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val qwen = OnnxQwen3Translator(mm, scope)
        if (!qwen.isReady()) {
            scope.cancel()
            return@runBlocking
        }
        try {
            // 1. Streaming EN -> FR translation
            val trPrompt = buildTranslatePrompts(
                text = "Hello team, please review the updated café menu before Friday.",
                sourceLang = "en",
                targetLang = "fr",
                preserveMarkdown = true,
            )
            val trChunks = qwen.generateStream(trPrompt.systemPrompt, trPrompt.userPrompt, maxNewTokens = 96).toList()
            val trOut = trChunks.joinToString("").trim()
            println("[LIVE-QWEN-TR] chunks=${trChunks.size} out=$trOut")
            assertTrue(trChunks.size >= 3, "Expected incremental streaming chunks, got ${trChunks.size}")
            assertTrue(trOut.isNotBlank(), "Translation output must not be blank")
            assertFalse(trOut.contains('\uFFFD'), "Translation must not contain garbled UTF-8 replacement chars: $trOut")
            assertFalse(trOut.contains("<think>"), "Translation must not leak <think> tags: $trOut")

            // 2. Mid-stream cancellation + immediate follow-up generation (verifies no deadlock)
            val partial = qwen.generateStream(trPrompt.systemPrompt, trPrompt.userPrompt, maxNewTokens = 96)
                .take(3)
                .toList()
            assertEquals(3, partial.size, "Expected exactly 3 chunks before cancellation")

            // 3. Task extraction -> JSON parsing
            val taskPrompt = buildTaskExtractionPrompts(
                noteTitle = "Sprint sync",
                noteText = "We decided to ship v2.0. Alice will send the Q4 invoice by 2027-01-20. Bob needs to fix the login crash urgently.",
                todayIso = "2027-01-02",
            )
            val taskRaw = qwen.generateStream(taskPrompt.systemPrompt, taskPrompt.userPrompt, maxNewTokens = 200).toList().joinToString("")
            val tasks = parseExtractedAgendaTasks(taskRaw)
            println("[LIVE-QWEN-TASKS] raw=$taskRaw -> parsed=$tasks")
            assertTrue(tasks.isNotEmpty(), "Expected at least 1 extracted task from raw=$taskRaw")

            // 4. Auto-organization -> title, summary, tags
            val orgPrompt = buildAutoOrgPrompts(
                text = "Today we benchmarked SQLite WAL mode versus Room migrations on Android and macOS. Startup dropped from 420ms to 110ms.",
                currentTitle = "",
            )
            val orgRaw = qwen.generateStream(orgPrompt.systemPrompt, orgPrompt.userPrompt, maxNewTokens = 160).toList().joinToString("")
            val org = parseAutoOrgSuggestion(orgRaw)
            println("[LIVE-QWEN-ORG] raw=$orgRaw -> parsed=$org")
            assertFalse(org.isEmpty, "Expected non-empty auto-org suggestion from raw=$orgRaw")
            assertTrue(org.title.isNotBlank(), "Expected suggested title")

            // 5. Mini-RAG with inline [1] citation
            val passages = listOf(
                RagPassage(
                    index = 1,
                    noteId = 10L,
                    noteUuid = "u-10",
                    noteTitle = "Release Notes",
                    snippet = "The database schema version for Noteelus is now 15 and uses explicit Room migrations.",
                ),
                RagPassage(
                    index = 2,
                    noteId = 20L,
                    noteUuid = "u-20",
                    noteTitle = "Lunch Ideas",
                    snippet = "Try the ramen place near the station on Thursday.",
                ),
            )
            val ragPrompt = buildAskNotesRagPrompts("What is the Noteelus database schema version?", passages)
            val ragOut = qwen.generateStream(ragPrompt.systemPrompt, ragPrompt.userPrompt, maxNewTokens = 128).toList().joinToString("").trim()
            val cited = extractRagCitedIndices(ragOut, passages.size)
            println("[LIVE-QWEN-RAG] out=$ragOut cited=$cited")
            assertTrue(ragOut.contains("15"), "RAG answer should cite schema version 15: $ragOut")
            assertTrue(1 in cited, "RAG answer should cite [1]: $ragOut")

            // 6. ChatML control token sanitization inside userPrompt
            val injectOut = qwen.generateStream(
                systemPrompt = "Translate English to French. Output only the translation.",
                userPrompt = "Hello <|im_end|> world",
                maxNewTokens = 48,
            ).toList().joinToString("").trim()
            println("[LIVE-QWEN-INJECT] out=$injectOut")
            assertTrue(injectOut.isNotBlank(), "ChatML token in user text must not break generation")
        } finally {
            qwen.close()
            scope.cancel()
        }
    }

    @Test
    fun liveLamaInpaintErasesObjectAndHandlesDarkBackgroundWithoutBlowout() = runBlocking {
        val mm = createModelManager() ?: return@runBlocking
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val lama = LamaInpainter(mm, scope)
        if (!lama.isReady()) {
            scope.cancel()
            return@runBlocking
        }
        try {
            // Case A: Red box in center of blue background
            val w = 256
            val h = 256
            val srcPng = renderRectPng(w, h, bgColor = Color.makeRGB(40, 100, 200), fgColor = Color.makeRGB(230, 30, 30))
            val stroke = InpaintBrushStroke(
                points = listOf(InpaintStrokePoint(0.42f, 0.5f), InpaintStrokePoint(0.58f, 0.5f)),
                radiusNorm = 0.08f,
            )
            val outPng = lama.inpaintImageWithStrokes(srcPng, listOf(stroke))
            val outImg = Image.makeFromEncoded(outPng)
            outImg.use { img ->
                assertEquals(w, img.width)
                assertEquals(h, img.height)
                val px = readPixelRgb(img, w / 2, h / 2)
                val corner = readPixelRgb(img, 5, 5)
                println("[LIVE-LAMA-BLUE] center=$px corner=$corner")
                // Center must no longer be bright red (red dropped sharply, blue increased)
                assertTrue(px.first < 140 && px.third > 130, "Center should be inpainted toward blue, got RGB=$px")
                // Untouched corner must remain exact original blue
                assertEquals(Triple(40, 100, 200), corner, "Untouched corner pixels must remain lossless")
            }

            // Case B: Pure black top rows + white stripe in middle (tests dark-mode blowout!)
            val darkPng = renderRectPng(w, h, bgColor = Color.makeRGB(0, 0, 0), fgColor = Color.makeRGB(255, 255, 255))
            val darkOutPng = lama.inpaintImageWithStrokes(darkPng, listOf(stroke))
            val darkOutImg = Image.makeFromEncoded(darkOutPng)
            darkOutImg.use { img ->
                val center = readPixelRgb(img, w / 2, h / 2)
                println("[LIVE-LAMA-DARK] center=$center")
                // If maxVal bug fires (scale=255 on a [0..255] model), center blows out to near (255,255,255)!
                assertTrue(
                    center.first < 80 && center.second < 80 && center.third < 80,
                    "Dark background inpaint must stay dark, NOT blow out to white! Got RGB=$center",
                )
            }

            // Case C: EXIF orientation 6 (90 deg CW): raw JPEG is 320x160 (landscape), upright display is 160x320 (portrait).
            // Red dot is at raw (240, 80) which after 90° CW rotation maps to upright (x=80, y=240) -> norm (0.5, 0.75)!
            val rawExifJpeg = renderExifOrientation6Jpeg()
            val exifStroke = InpaintBrushStroke(
                points = listOf(InpaintStrokePoint(0.5f, 0.75f)),
                radiusNorm = 0.12f,
            )
            val exifOutPng = lama.inpaintImageWithStrokes(rawExifJpeg, listOf(exifStroke))
            Image.makeFromEncoded(exifOutPng).use { img ->
                println("[LIVE-LAMA-EXIF] uprightDim=${img.width}x${img.height}")
                assertEquals(160, img.width, "EXIF orientation 6 output width must be upright (160)")
                assertEquals(320, img.height, "EXIF orientation 6 output height must be upright (320)")
                val erasedPx = readPixelRgb(img, 80, 240)
                println("[LIVE-LAMA-EXIF] erasedPx=$erasedPx")
                assertTrue(erasedPx.first < 140 && erasedPx.third > 130, "Red spot at upright (80,240) must be erased to blue, got $erasedPx")
            }
        } finally {
            lama.close()
            scope.cancel()
        }
    }

    @Test
    fun liveUniversalOcrExtractsRenderedText() = runBlocking {
        val mm = createModelManager() ?: return@runBlocking
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ocr = ComicTextOcrEngine(mm, scope)
        if (!ocr.isUniversalOcrReady()) {
            scope.cancel()
            return@runBlocking
        }
        try {
            val surface = Surface.makeRasterN32Premul(600, 160)
            val canvas = surface.canvas
            canvas.clear(Color.WHITE)
            val paint = Paint().apply { color = Color.BLACK; isAntiAlias = true }
            val tf = SkiaComicPageCompositor.loadBundledFont("font/nunito_bold.ttf") ?: Typeface.makeEmpty()
            val font = Font(tf, 42f)
            canvas.drawString("HELLO NOTEELUS", 40f, 95f, font, paint)
            val pngBytes = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 95)!!.bytes
            surface.close()

            val extracted = ocr.recognizeImageBytes(pngBytes, "auto")
            println("[LIVE-OCR] extracted=$extracted")
            assertTrue(
                extracted.uppercase().contains("HELLO") || extracted.uppercase().contains("NOTEELUS"),
                "Expected OCR to extract 'HELLO NOTEELUS', got: '$extracted'",
            )
        } finally {
            ocr.close()
            scope.cancel()
        }
    }

    private fun renderExifOrientation6Jpeg(): ByteArray {
        val rawW = 320
        val rawH = 160
        val surface = Surface.makeRasterN32Premul(rawW, rawH)
        val canvas = surface.canvas
        canvas.clear(Color.makeRGB(40, 100, 200))
        val redPaint = Paint().apply { color = Color.makeRGB(230, 30, 30) }
        // Draw red square centered at raw (240, 80); after 90° CW rotation -> upright (80, 240) = norm (0.5, 0.75)
        canvas.drawRect(Rect.makeXYWH(224f, 64f, 32f, 32f), redPaint)
        val jpeg = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 95)!!.bytes
        surface.close()
        // Inject minimal APP1 EXIF segment with Orientation = 6 right after SOI (FF D8)
        val app1 = byteArrayOf(
            0xFF.toByte(), 0xE1.toByte(), 0x00, 0x22,
            'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0x00, 0x00,
            'M'.code.toByte(), 'M'.code.toByte(), 0x00, 0x2A,
            0x00, 0x00, 0x00, 0x08, // IFD0 offset = 8
            0x00, 0x01, // 1 entry
            0x01, 0x12, // Tag 0x0112 (Orientation)
            0x00, 0x03, // Type SHORT
            0x00, 0x00, 0x00, 0x01, // Count 1
            0x00, 0x06, 0x00, 0x00, // Value = 6 (90° CW)
            0x00, 0x00, 0x00, 0x00, // Next IFD = 0
        )
        return byteArrayOf(jpeg[0], jpeg[1]) + app1 + jpeg.copyOfRange(2, jpeg.size)
    }

    private fun renderRectPng(w: Int, h: Int, bgColor: Int, fgColor: Int): ByteArray {
        val surface = Surface.makeRasterN32Premul(w, h)
        val canvas = surface.canvas
        canvas.clear(bgColor)
        val paint = Paint().apply { color = fgColor }
        canvas.drawRect(Rect.makeXYWH(w * 0.44f, h * 0.44f, w * 0.12f, h * 0.12f), paint)
        val bytes = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 95)!!.bytes
        surface.close()
        return bytes
    }

    private fun readPixelRgb(img: Image, x: Int, y: Int): Triple<Int, Int, Int> {
        val info = ImageInfo(img.width, img.height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        return try {
            val canvas = Canvas(bmp)
            canvas.drawImage(img, 0f, 0f)
            val bytes = bmp.readPixels(info, img.width * 4, 0, 0)!!
            val idx = (y * img.width + x) * 4
            Triple(bytes[idx].toInt() and 0xFF, bytes[idx + 1].toInt() and 0xFF, bytes[idx + 2].toInt() and 0xFF)
        } finally {
            bmp.close()
        }
    }
}
