package com.melanoxy.noteelus.data.comictranslation

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Font
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Typeface
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Live ONNX Runtime 1.23.2 benchmark & tensor-contract verifier for real Hugging Face models:
 * - `ogkalu/comic-text-and-bubble-detector` (`detector_int8.onnx`, 41.8 MB, Apache-2.0)
 * - `monkt/paddleocr-onnx` (`languages/latin/rec.onnx` + `dict.txt`, 7.9 MB, Apache-2.0)
 *
 * Skipped during normal `desktopTest`; enable explicitly via:
 * `-Dnoteelus.comicTranslation.liveBenchmark=true`
 */
class OnnxComicTranslationLiveBenchmarkTest {

    @Test
    fun benchmarkDetectorAndLatinOcrCpuVsCoreMl() = runTest {
        if (System.getProperty("noteelus.comicTranslation.liveBenchmark") != "true") {
            return@runTest
        }

        val tmpDir = Files.createTempDirectory("noteelus-onnx-bench").toFile()
        val benchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val manifest = EMBEDDED_TRANSLATION_MODEL_MANIFEST
            val detSpec = manifest.packs.getValue(ComicTranslationPackKind.VISION_CORE.id)
                .files.first { it.localName == "detector_int8.onnx" }
            val recSpec = manifest.packs.getValue(ComicTranslationPackKind.OCR_LATIN.id)
                .files.first { it.localName == "latin_rec.onnx" }
            val dictSpec = manifest.packs.getValue(ComicTranslationPackKind.OCR_LATIN.id)
                .files.first { it.localName == "latin_dict.txt" }

            val visionDir = File(File(tmpDir, manifest.version), ComicTranslationPackKind.VISION_CORE.id).apply { mkdirs() }
            val latinDir = File(File(tmpDir, manifest.version), ComicTranslationPackKind.OCR_LATIN.id).apply { mkdirs() }

            val detFile = downloadVerified(detSpec, File(visionDir, detSpec.localName))
            val recFile = downloadVerified(recSpec, File(latinDir, recSpec.localName))
            val dictFile = downloadVerified(dictSpec, File(latinDir, dictSpec.localName))

            val env = OrtEnvironment.getEnvironment()
            val syntheticPage = buildSyntheticComicPage(800, 1100)

            syntheticPage.use { pageImg ->
                // 1. Inspect & benchmark detector_int8.onnx on CPU vs CoreML EP
                println("=== ONNX BENCHMARK: detector_int8.onnx (${detFile.length() / 1_048_576} MB) ===")
                val nchw640 = renderToNchw(pageImg, 640, 640, floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f))
                for (preferCoreMl in listOf(false, true)) {
                    val label = if (preferCoreMl) "CoreML+CPU" else "CPU"
                    val tLoad0 = System.nanoTime()
                    val session = openOrtSession(env, detFile, preferCoreMl = preferCoreMl)
                    val loadMs = (System.nanoTime() - tLoad0) / 1_000_000.0
                    session.use { s ->
                        if (!preferCoreMl) {
                            println("  inputs:  ${s.inputInfo}")
                            println("  outputs: ${s.outputInfo}")
                        }
                        val names = s.inputNames.toList()
                        val imgName = names.firstOrNull { it.contains("pixel", true) || it.contains("image", true) } ?: names.first()
                        val origName = names.firstOrNull { it.contains("orig", true) || it.contains("size", true) }
                        val feeds = LinkedHashMap<String, OnnxTensor>()
                        try {
                            feeds[imgName] = OnnxTensor.createTensor(env, FloatBuffer.wrap(nchw640), longArrayOf(1L, 3L, 640L, 640L))
                            if (origName != null) {
                                feeds[origName] = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(640L, 640L)), longArrayOf(1L, 2L))
                            }
                            // Warmup
                            s.run(feeds).close()
                            val runs = 3
                            val t0 = System.nanoTime()
                            repeat(runs) { s.run(feeds).close() }
                            val avgMs = (System.nanoTime() - t0) / 1_000_000.0 / runs
                            println("  [$label] load=${"%.1f".format(loadMs)}ms  warm_avg=${"%.1f".format(avgMs)}ms")
                        } finally {
                            feeds.values.forEach { runCatching { it.close() } }
                        }
                    }
                }

                // 2. Inspect & benchmark latin_rec.onnx
                println("=== ONNX BENCHMARK: latin_rec.onnx (${recFile.length() / 1_048_576} MB) ===")
                val nchwRec = renderToNchw(pageImg, 320, 48, floatArrayOf(0.5f, 0.5f, 0.5f), floatArrayOf(0.5f, 0.5f, 0.5f))
                for (preferCoreMl in listOf(false, true)) {
                    val label = if (preferCoreMl) "CoreML+CPU" else "CPU"
                    val tLoad0 = System.nanoTime()
                    val session = openOrtSession(env, recFile, preferCoreMl = preferCoreMl)
                    val loadMs = (System.nanoTime() - tLoad0) / 1_000_000.0
                    session.use { s ->
                        if (!preferCoreMl) {
                            println("  inputs:  ${s.inputInfo}")
                            println("  outputs: ${s.outputInfo}")
                        }
                        val imgName = s.inputNames.first()
                        OnnxTensor.createTensor(env, FloatBuffer.wrap(nchwRec), longArrayOf(1L, 3L, 48L, 320L)).use { t ->
                            s.run(mapOf(imgName to t)).close()
                            val runs = 5
                            val t0 = System.nanoTime()
                            repeat(runs) { s.run(mapOf(imgName to t)).close() }
                            val avgMs = (System.nanoTime() - t0) / 1_000_000.0 / runs
                            println("  [$label] load=${"%.1f".format(loadMs)}ms  warm_avg=${"%.1f".format(avgMs)}ms")
                        }
                    }
                }

                // 3. End-to-end ComicVisionDetector + PaddleOCR Latin recognition test
                val settingsStore = ComicTranslationSettingsStore(InMemoryDeviceSettings())
                val manager = TranslationModelManager(tmpDir, settingsStore, manifest)
                val detector = ComicVisionDetector(manager, benchScope)
                val regions = detector.detectRegions(
                    pageImage = pageImg,
                    readingOrder = ComicTranslationReadingOrder.LTR,
                    isLikelySfx = { box -> isLikelyDrawnSfx(cropImageRgba(pageImg, box), box) },
                    isLikelyCaption = { box -> isLikelyCaptionBox(cropImageRgba(pageImg, box), box) },
                )
                detector.close()
                println("=== E2E DETECTIONS: count=${regions.size} ===")
                regions.forEach { println("  ${it.id} kind=${it.kind} score=${"%.3f".format(it.score)} box=${it.textBox} bubble=${it.bubbleBox}") }
                assertTrue(regions.isNotEmpty(), "Expected detector_int8.onnx to detect at least one bubble or text region")

                val vocab = dictFile.readLines(Charsets.UTF_8)
                val recSession = openOrtSession(env, recFile, preferCoreMl = false)
                val lineCrop = NormRect(0.11f, 0.145f, 0.65f, 0.215f)
                val lineNchw = renderRegionToNchwLocal(pageImg, lineCrop, 48)
                val recognized = recSession.use { s ->
                    val w = lineNchw.second
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(lineNchw.first), longArrayOf(1L, 3L, 48L, w.toLong())).use { t ->
                        s.run(mapOf(s.inputNames.first() to t)).use { out ->
                            val batch = out[0].value as Array<*>
                            val steps = batch[0] as Array<*>
                            decodeCtcGreedy(Array(steps.size) { i -> steps[i] as FloatArray }, vocab)
                        }
                    }
                }
                println("=== E2E LATIN OCR RESULT: '$recognized' ===")
                assertTrue(recognized.isNotBlank(), "Expected latin_rec.onnx to recognize synthetic text")
            }
        } finally {
            benchScope.cancel()
            tmpDir.deleteRecursively()
        }
    }

    private fun downloadVerified(spec: TranslationModelFileSpec, target: File): File {
        val url = java.net.URI(spec.url).toURL()
        val digest = MessageDigest.getInstance("SHA-256")
        url.openStream().use { input ->
            target.outputStream().buffered(64 * 1024).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    digest.update(buf, 0, n)
                }
            }
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        check(target.length() == spec.size) { "Size mismatch for ${spec.localName}: ${target.length()} != ${spec.size}" }
        check(sha.equals(spec.sha256, ignoreCase = true)) { "SHA-256 mismatch for ${spec.localName}: $sha != ${spec.sha256}" }
        return target
    }

    private fun buildSyntheticComicPage(w: Int, h: Int): Image {
        val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        val canvas = Canvas(bmp)
        canvas.clear(0xFFFFFFFF.toInt())
        Paint().apply { color = 0xFFCFD8E3.toInt() }.use { p ->
            canvas.drawRRect(RRect.makeXYWH(36f, 36f, w - 72f, 460f, 12f), p)
            canvas.drawRRect(RRect.makeXYWH(36f, 526f, w - 72f, 520f, 12f), p)
        }
        Paint().apply { color = 0xFF1A1E24.toInt(); mode = PaintMode.STROKE; strokeWidth = 4f }.use { p ->
            canvas.drawRRect(RRect.makeXYWH(36f, 36f, w - 72f, 460f, 12f), p)
            canvas.drawRRect(RRect.makeXYWH(36f, 526f, w - 72f, 520f, 12f), p)
        }
        // Bubble 1
        val b1 = Rect.makeLTRB(70f, 90f, 560f, 290f)
        Paint().apply { color = 0xFFFFFFFF.toInt(); isAntiAlias = true }.use { canvas.drawOval(b1, it) }
        Paint().apply { color = 0xFF111111.toInt(); mode = PaintMode.STROKE; strokeWidth = 3f; isAntiAlias = true }.use { canvas.drawOval(b1, it) }
        // Bubble 2
        val b2 = Rect.makeLTRB(220f, 620f, 710f, 840f)
        Paint().apply { color = 0xFFFFFFFF.toInt(); isAntiAlias = true }.use { canvas.drawOval(b2, it) }
        Paint().apply { color = 0xFF111111.toInt(); mode = PaintMode.STROKE; strokeWidth = 3f; isAntiAlias = true }.use { canvas.drawOval(b2, it) }

        val tf = SkiaComicPageCompositor.loadBundledFont("font/comic_neue_bold.ttf") ?: Typeface.makeEmpty()
        val font = Font(tf, 36f)
        Paint().apply { color = 0xFF111111.toInt(); isAntiAlias = true }.use { p ->
            canvas.drawString("HELLO NOTEELUS!", 125f, 198f, font, p)
            canvas.drawString("WHERE IS THE KEY?", 285f, 742f, font, p)
        }
        font.close()
        return Image.makeFromBitmap(bmp).also { bmp.close() }
    }

    private fun renderToNchw(image: Image, outW: Int, outH: Int, mean: FloatArray, std: FloatArray): FloatArray {
        val info = ImageInfo(outW, outH, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        try {
            Canvas(bmp).drawImageRect(
                image = image,
                src = Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                dst = Rect.makeWH(outW.toFloat(), outH.toFloat()),
                samplingMode = org.jetbrains.skia.SamplingMode.LINEAR,
                paint = null,
                strict = true,
            )
            val px = bmp.readPixels(info, outW * 4, 0, 0) ?: ByteArray(outW * outH * 4)
            val plane = outW * outH
            val out = FloatArray(3 * plane)
            for (i in 0 until plane) {
                val b = i * 4
                out[i] = ((px[b].toInt() and 0xFF) / 255f - mean[0]) / std[0]
                out[plane + i] = ((px[b + 1].toInt() and 0xFF) / 255f - mean[1]) / std[1]
                out[2 * plane + i] = ((px[b + 2].toInt() and 0xFF) / 255f - mean[2]) / std[2]
            }
            return out
        } finally {
            bmp.close()
        }
    }

    private fun renderRegionToNchwLocal(image: Image, rect: NormRect, outH: Int): Pair<FloatArray, Int> {
        val sx = rect.left * image.width
        val sy = rect.top * image.height
        val sw = (rect.width * image.width).coerceAtLeast(1f)
        val sh = (rect.height * image.height).coerceAtLeast(1f)
        val outW = (sw * (outH / sh)).toInt().coerceIn(32, 1024)
        val info = ImageInfo(outW, outH, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        try {
            Canvas(bmp).drawImageRect(
                image = image,
                src = Rect.makeXYWH(sx, sy, sw, sh),
                dst = Rect.makeWH(outW.toFloat(), outH.toFloat()),
                samplingMode = org.jetbrains.skia.SamplingMode.LINEAR,
                paint = null,
                strict = true,
            )
            val px = bmp.readPixels(info, outW * 4, 0, 0) ?: ByteArray(outW * outH * 4)
            val plane = outW * outH
            val out = FloatArray(3 * plane)
            for (i in 0 until plane) {
                val b = i * 4
                out[i] = ((px[b].toInt() and 0xFF) / 255f - 0.5f) / 0.5f
                out[plane + i] = ((px[b + 1].toInt() and 0xFF) / 255f - 0.5f) / 0.5f
                out[2 * plane + i] = ((px[b + 2].toInt() and 0xFF) / 255f - 0.5f) / 0.5f
            }
            return out to outW
        } finally {
            bmp.close()
        }
    }

    @Test
    fun endToEndLocalModelsSmokeTest() = runTest {
        if (System.getProperty("noteelus.comicTranslation.liveE2e") != "true") {
            return@runTest
        }
        val modelsRoot = File(System.getProperty("user.home"), "Library/Application Support/Noteelus/translation-models")
        assertTrue(modelsRoot.isDirectory, "Installed models dir not found: $modelsRoot")
        val settingsStore = ComicTranslationSettingsStore(InMemoryDeviceSettings())
        val manager = TranslationModelManager(modelsRoot, settingsStore)
        manager.refreshLocalStates()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            println("=== LIVE E2E CHECK ===")
            println("  VISION_CORE installed=${manager.isPackInstalled(ComicTranslationPackKind.VISION_CORE)}")
            println("  OCR_LATIN   installed=${manager.isPackInstalled(ComicTranslationPackKind.OCR_LATIN)}")
            println("  MT_LITE     installed=${manager.isPackInstalled(ComicTranslationPackKind.MT_LITE)}")

            // 1. Real M2M100 ONNX translation check on actual comic lines
            OnnxM2M100Translator(manager, scope).use { mt ->
                val samples = listOf(
                    "UH... HELLO, THERE!",
                    "WELCOME TO MY STORY, OKAY?",
                    "IT'S A STORY ABOUT-- WELL, YOU'LL SEE WHAT IT'S ABOUT.",
                    "SO, UM... ENJOY, I GUESS...?",
                )
                for (s in samples) {
                    val t0 = System.nanoTime()
                    val fr = mt.translate(s, "en", "fr")
                    val ms = (System.nanoTime() - t0) / 1_000_000.0
                    println("  [MT ${"%.0f".format(ms)}ms] '$s' -> '$fr'")
                    assertTrue(fr.isNotBlank(), "Empty translation for '$s'")
                }
            }

            // 2. Full Vision + OCR + Style + Polygon + LaMa check
            val screenshotFile = File("/Users/maguillaud/.gemini/antigravity/brain/3c22c3c6-24ff-42e1-a915-5a2504308ef4/.user_uploaded/media_1798876987632_6ce0f6c9.png")
            val pageImg = if (screenshotFile.isFile) {
                Image.makeFromEncoded(screenshotFile.readBytes()).use { full ->
                    val cw = (full.width * 0.45f).toInt()
                    val cx = (full.width * 0.275f).toInt()
                    val info = ImageInfo(cw, full.height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
                    val bmp = Bitmap().apply { allocPixels(info) }
                    try {
                        Canvas(bmp).drawImageRect(
                            image = full,
                            src = Rect.makeXYWH(cx.toFloat(), 0f, cw.toFloat(), full.height.toFloat()),
                            dst = Rect.makeWH(cw.toFloat(), full.height.toFloat()),
                            samplingMode = org.jetbrains.skia.SamplingMode.LINEAR,
                            paint = null,
                            strict = true,
                        )
                        Image.makeFromBitmap(bmp)
                    } finally {
                        bmp.close()
                    }
                }
            } else {
                buildSyntheticComicPage(800, 1100)
            }

            pageImg.use { img ->
                ComicVisionDetector(manager, scope).use { det ->
                    ComicTextOcrEngine(manager, scope).use { ocr ->
                        LamaInpainter(manager, scope).use { lama ->
                            val t0 = System.nanoTime()
                            val regions = det.detectRegions(
                                pageImage = img,
                                readingOrder = ComicTranslationReadingOrder.LTR,
                                isLikelySfx = { box -> isLikelyDrawnSfx(cropImageRgba(img, box), box) },
                                isLikelyCaption = { box -> isLikelyCaptionBox(cropImageRgba(img, box), box) },
                            )
                            val detMs = (System.nanoTime() - t0) / 1_000_000.0
                            println("  [DET ${"%.0f".format(detMs)}ms] found ${regions.size} regions")
                            assertTrue(regions.isNotEmpty(), "Expected at least one detected region")
                            for (r in regions.take(6)) {
                                val tOcr = System.nanoTime()
                                val text = ocr.recognizeRegion(img, r.textBox, "en")
                                val ocrMs = (System.nanoTime() - tOcr) / 1_000_000.0
                                val style = extractRegionStyle(cropImageRgba(img, r.bubbleBox ?: r.textBox), text)
                                val poly = estimateBubblePolygon(cropImageRgba(img, r.bubbleBox ?: r.textBox), r.bubbleBox ?: r.textBox, style.bgArgb, r.kind)
                                println("  [OCR ${"%.0f".format(ocrMs)}ms] ${r.id} ${r.kind} poly=${poly.size} var=${"%.1f".format(style.bgVariance)} txt='$text'")
                            }
                            val firstBox = regions.first().textBox
                            val firstStyle = extractRegionStyle(cropImageRgba(img, firstBox), "TEST")
                            val tLama = System.nanoTime()
                            val patch = lama.inpaintPatchPng(img, firstBox, firstStyle.bgArgb)
                            val lamaMs = (System.nanoTime() - tLama) / 1_000_000.0
                            println("  [LAMA ${"%.0f".format(lamaMs)}ms] patch=${patch?.second?.size ?: -1} bytes")
                            assertTrue(patch != null && patch.second.isNotEmpty(), "LaMa inpainting returned null/empty")
                        }
                    }
                }
            }
            println("=== LIVE E2E PASSED ===")
        } finally {
            scope.cancel()
        }
    }
}
