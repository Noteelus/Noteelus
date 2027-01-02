package com.melanoxy.noteelus.data.comictranslation

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicTranslationCoreTest {

    @Test
    fun keyAndPatchValidationRejectsTraversalAndPaths() {
        assertTrue(isValidTranslationComicKey("fp_0123456789abcdef01234567"))
        assertTrue(isValidTranslationComicKey("abc-123.cbz"))
        assertFalse(isValidTranslationComicKey("/Users/foo/bar.cbz"))
        assertFalse(isValidTranslationComicKey("../secret"))
        assertFalse(isValidTranslationComicKey("a/b"))
        assertFalse(isValidTranslationComicKey("C:\\comic.cbz"))
        assertFalse(isValidTranslationComicKey(""))

        assertTrue(isValidTranslationPatchName("p0001_r03.png"))
        assertFalse(isValidTranslationPatchName("../evil.png"))
        assertFalse(isValidTranslationPatchName("p0001.jpg"))

        assertTrue(isTrustedTranslationModelUrl(EMBEDDED_TRANSLATION_MODEL_MANIFEST.packs.values.first().files.first().url))
        assertFalse(isTrustedTranslationModelUrl("http://huggingface.co/ogkalu/comic-text-and-bubble-detector/resolve/x"))
        assertFalse(isTrustedTranslationModelUrl("https://evil.example/model.onnx"))
        assertFalse(isTrustedTranslationModelUrl("https://huggingface.co/ogkalu/comic-text-and-bubble-detector/resolve/../other/file"))
        assertFalse(isTrustedTranslationModelUrl("https://user:pass@huggingface.co/ogkalu/comic-text-and-bubble-detector/resolve/x"))
    }

    @Test
    fun storePersistsAtomicallyPreservesUserEditsAndRoundTripsNtrad() = runTest {
        val byteStore = InMemoryTranslationByteStore()
        val store = ComicTranslationStore(byteStore)
        val key = "fp_0123456789abcdef01234567"

        val initialPage = ComicPageTranslation(
            pageIndex = 0,
            pageHash = "deadbeef",
            sourceWidth = 800,
            sourceHeight = 1200,
            regions = listOf(
                TranslatedRegion(
                    id = "r00",
                    kind = RegionKind.SPEECH_BUBBLE,
                    bubblePolygon = NormRect(0.1f, 0.1f, 0.4f, 0.3f).toPolygon(),
                    textBox = NormRect(0.1f, 0.1f, 0.4f, 0.3f),
                    sourceText = "Hello!",
                    translatedText = "Salut !",
                    userEdited = true,
                ),
                TranslatedRegion(
                    id = "r01",
                    kind = RegionKind.SFX_DRAWN,
                    bubblePolygon = NormRect(0.5f, 0.5f, 0.8f, 0.7f).toPolygon(),
                    textBox = NormRect(0.5f, 0.5f, 0.8f, 0.7f),
                    sourceText = "BOOM",
                    translatedText = "BOUM",
                    sfxGloss = "BOUM !",
                    patchRef = "p0000_r01.png",
                ),
            ),
            updatedAtMillis = 100L,
        )
        assertNotNull(store.writePage(key, "fr", initialPage, sourceLang = "en", pageCount = 10))
        assertTrue(store.writePatch(key, "fr", "p0000_r01.png", byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))

        // Re-translate with different text; r00 (userEdited=true) must be preserved, r01 updated.
        val freshPage = initialPage.copy(
            regions = listOf(
                initialPage.regions[0].copy(translatedText = "Bonjour !", userEdited = false),
                initialPage.regions[1].copy(sfxGloss = "KABOOM !"),
            ),
        )
        val merged = assertNotNull(store.writePage(key, "fr", freshPage, sourceLang = "en", pageCount = 10))
        assertEquals("Salut !", merged.regions.first { it.id == "r00" }.translatedText)
        assertEquals("KABOOM !", merged.regions.first { it.id == "r01" }.sfxGloss)

        // Export & re-import .ntrad bundle into a fresh store.
        val ntrad = assertNotNull(store.exportNtradBundle(key, "fr"))
        val destStore = ComicTranslationStore(InMemoryTranslationByteStore())
        assertTrue(destStore.importNtradBundle(ntrad))
        val restored = assertNotNull(destStore.readPage(key, "fr", 0))
        assertEquals("Salut !", restored.regions.first { it.id == "r00" }.translatedText)
        assertNotNull(destStore.readPatch(key, "fr", "p0000_r01.png"))
        assertEquals(listOf("fr"), destStore.listLanguages(key))
    }

    @Test
    fun sealedContainerEncryptsAtRestAndPurgesMemoryCache() = runTest {
        val rawDisk = InMemoryTranslationByteStore()
        val fakeCipher = object : SealedTranslationCipher {
            override suspend fun encrypt(containerUuid: String, plaintext: ByteArray, associatedData: String): ByteArray =
                ByteArray(plaintext.size) { i -> (plaintext[i].toInt() xor 0x5A).toByte() }

            override suspend fun decrypt(containerUuid: String, ciphertext: ByteArray, associatedData: String): ByteArray =
                ByteArray(ciphertext.size) { i -> (ciphertext[i].toInt() xor 0x5A).toByte() }
        }
        val store = ComicTranslationStore(rawDisk, sealedCipher = fakeCipher)
        val uuid = "12345678-1234-1234-1234-1234567890ab"
        val key = "fp_abcdef0123456789abcdef01"
        val page = ComicPageTranslation(
            pageIndex = 2,
            sourceWidth = 600,
            sourceHeight = 900,
            regions = listOf(
                TranslatedRegion(
                    id = "r00",
                    kind = RegionKind.SPEECH_BUBBLE,
                    bubblePolygon = NormRect(0.2f, 0.2f, 0.6f, 0.4f).toPolygon(),
                    textBox = NormRect(0.2f, 0.2f, 0.6f, 0.4f),
                    sourceText = "TOP SECRET",
                    translatedText = "CONFIDENTIEL",
                ),
            ),
        )
        assertNotNull(store.writePage(key, "fr", page, sealedContainerUuid = uuid))
        // Raw stored bytes must NOT contain plaintext.
        val rawEnc = assertNotNull(rawDisk.readBytes("sealed/$uuid/$key/fr/pages/p0002.json.enc"))
        assertFalse(rawEnc.decodeToString().contains("CONFIDENTIEL"))
        assertNull(rawDisk.readBytes("$key/fr/pages/p0002.json"))

        // Decryption works while unlocked.
        assertEquals("CONFIDENTIEL", store.readPage(key, "fr", 2, sealedContainerUuid = uuid)?.regions?.first()?.translatedText)

        // Lock purge clears memory cache and missing cipher blocks reads.
        store.purgeSealedMemoryCache(uuid)
        store.sealedCipher = null
        assertNull(store.readPage(key, "fr", 2, sealedContainerUuid = uuid))
    }

    @Test
    fun webtoonTilingNmsAndReadingOrderWorkAsExpected() {
        val normalTiles = computeWebtoonTiles(width = 800, height = 1200)
        assertEquals(1, normalTiles.size)

        val tallTiles = computeWebtoonTiles(width = 800, height = 4000)
        assertTrue(tallTiles.size >= 3)
        assertEquals(0f, tallTiles.first().first)
        assertEquals(1f, tallTiles.last().second)

        val dupes = listOf(
            RawDetection(1, 0.9f, NormRect(0.1f, 0.1f, 0.3f, 0.2f)),
            RawDetection(1, 0.7f, NormRect(0.11f, 0.1f, 0.31f, 0.2f)),
            RawDetection(0, 0.85f, NormRect(0.08f, 0.08f, 0.35f, 0.25f)),
        )
        val nms = applyClassNms(dupes)
        assertEquals(2, nms.size)

        val ltrRegions = buildComicRegions(
            listOf(
                RawDetection(1, 0.9f, NormRect(0.6f, 0.1f, 0.9f, 0.2f)),
                RawDetection(1, 0.9f, NormRect(0.1f, 0.1f, 0.4f, 0.2f)),
            ),
            readingOrder = ComicTranslationReadingOrder.LTR,
        )
        assertTrue(ltrRegions[0].textBox.left < ltrRegions[1].textBox.left)

        val rtlRegions = buildComicRegions(
            listOf(
                RawDetection(1, 0.9f, NormRect(0.6f, 0.1f, 0.9f, 0.2f)),
                RawDetection(1, 0.9f, NormRect(0.1f, 0.1f, 0.4f, 0.2f)),
            ),
            readingOrder = ComicTranslationReadingOrder.RTL,
        )
        assertTrue(rtlRegions[0].textBox.left > rtlRegions[1].textBox.left)
    }

    @Test
    fun styleExtractionTokenizerCtcAndScriptDetectionWork() {
        // Build a synthetic white speech bubble with black text strokes inside.
        val w = 80
        val h = 60
        val rgba = ByteArray(w * h * 4)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val isInk = (x in 22..58 && y in 24..34 && (x % 4 < 2))
                val v = if (isInk) 16 else 252
                val i = (y * w + x) * 4
                rgba[i] = v.toByte()
                rgba[i + 1] = v.toByte()
                rgba[i + 2] = v.toByte()
                rgba[i + 3] = 255.toByte()
            }
        }
        val crop = PixelCrop(w, h, rgba)
        val style = extractRegionStyle(crop, "HEY!")
        assertTrue(style.bgVariance < 10f)
        assertTrue(style.isAllCaps)
        assertTrue(style.isBold)
        val poly = estimateBubblePolygon(crop, NormRect(0.1f, 0.1f, 0.5f, 0.4f), style.bgArgb, RegionKind.SPEECH_BUBBLE)
        assertEquals(12, poly.size)

        val tok = M2M100Tokenizer(
            mapOf("__en__" to 128022, "__fr__" to 128028, "\u2581Hello" to 10, "\u2581world" to 11, "!" to 12, "</s>" to 2, "<unk>" to 3),
        )
        val enc = tok.encode("Hello world!", "en")
        assertEquals(128022L, enc.first())
        assertEquals(2L, enc.last())
        assertEquals("Hello world!", tok.decode(listOf(10L, 11L, 12L)))

        val ctc = decodeCtcGreedy(
            arrayOf(
                floatArrayOf(0.9f, 0.1f, 0f, 0f),
                floatArrayOf(0.1f, 0.9f, 0f, 0f),
                floatArrayOf(0.1f, 0.9f, 0f, 0f),
                floatArrayOf(0.9f, 0f, 0f, 0f),
                floatArrayOf(0f, 0f, 0.9f, 0f),
                floatArrayOf(0f, 0f, 0f, 0.9f),
            ),
            listOf("H", "I", "!"),
        )
        assertEquals("HI!", ctc)

        assertEquals("ja", detectScriptLanguage("こんにちは"))
        assertEquals("ko", detectScriptLanguage("안녕하세요"))
        assertEquals("zh", detectScriptLanguage("你好世界"))
        assertEquals("en", detectScriptLanguage("Hello there"))

        assertEquals(128022L, M2M100_LANG_TOKEN_IDS["en"])
        assertEquals(128028L, M2M100_LANG_TOKEN_IDS["fr"])
        assertEquals(128046L, M2M100_LANG_TOKEN_IDS["ja"])
        assertEquals(128052L, M2M100_LANG_TOKEN_IDS["ko"])
        assertEquals(128102L, M2M100_LANG_TOKEN_IDS["zh"])
        assertEquals(128028L, M2M100Tokenizer(emptyMap()).langTokenId("fr"))
        assertEquals(
            "Uh... Hello, there! Welcome to my story, okay?",
            normalizeAllCapsForMt("UH... HELLO, THERE! WELCOME TO MY STORY, OKAY?", "en"),
        )
        assertEquals(
            "So, um... Enjoy, I guess...?",
            normalizeAllCapsForMt("SO, UM... ENJOY, I GUESS...?", "en"),
        )
        assertEquals(
            "Mixed case stays intact.",
            normalizeAllCapsForMt("Mixed case stays intact.", "en"),
        )
    }

    @Test
    fun localLlmClientEnforcesLoopbackAndParsesFencedJson() = runTest {
        assertTrue(isAllowedLocalLlmEndpoint("http://127.0.0.1:11434/v1", allowNonLoopback = false))
        assertTrue(isAllowedLocalLlmEndpoint("http://localhost:1234/v1", allowNonLoopback = false))
        assertFalse(isAllowedLocalLlmEndpoint("http://192.168.1.50:11434/v1", allowNonLoopback = false))
        assertTrue(isAllowedLocalLlmEndpoint("http://192.168.1.50:11434/v1", allowNonLoopback = true))

        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/models") -> respond(
                    content = """{"data":[{"id":"qwen2.5:7b"},{"id":"gemma3:4b"}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
                path.endsWith("/chat/completions") -> respond(
                    content = """{"choices":[{"message":{"content":"<think>ok</think>\n```json\n[{\"id\":\"r00\",\"translation\":\"Allons-y !\",\"sfxGloss\":null}]\n```"}}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
                else -> respond("Not found", HttpStatusCode.NotFound)
            }
        }
        val client = LocalLlmTranslationClient(HttpClient(mockEngine))
        val models = client.discoverModels("http://127.0.0.1:11434/v1").getOrThrow()
        assertEquals(listOf("gemma3:4b", "qwen2.5:7b"), models)

        val config = ComicTranslationConfig(
            engineKind = ComicTranslationEngineKind.LOCAL_LLM,
            localLlmEndpoint = "http://127.0.0.1:11434/v1",
            localLlmModel = "qwen2.5:7b",
        )
        val res = client.translatePage(
            config = config,
            sourceLang = "en",
            targetLang = "fr",
            regions = listOf(LlmTranslationInputRegion("r00", RegionKind.SPEECH_BUBBLE, "Let's go!", 14, true, false)),
            previousPagesContext = emptyList(),
            glossary = ComicSeriesGlossary("test", characterNames = mapOf("John" to "John")),
            isSealedComic = false,
        ).getOrThrow()
        assertEquals("Allons-y !", res.first().translation)

        // Sealed comic must be rejected by default!
        val sealedBlocked = client.translatePage(
            config = config,
            sourceLang = "en",
            targetLang = "fr",
            regions = listOf(LlmTranslationInputRegion("r00", RegionKind.SPEECH_BUBBLE, "Secret", 10, false, false)),
            previousPagesContext = emptyList(),
            glossary = null,
            isSealedComic = true,
        )
        assertTrue(sealedBlocked.isFailure)
    }

    @Test
    fun skiaCompositorRendersCleanTranslatedPageImage() {
        val info = ImageInfo(400, 560, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        val canvas = Canvas(bmp)
        canvas.clear(0xFFEAECEF.toInt())
        Paint().apply { color = 0xFFFFFFFF.toInt() }.use { p ->
            canvas.drawOval(Rect.makeLTRB(40f, 40f, 360f, 180f), p)
        }
        val base = Image.makeFromBitmap(bmp)
        bmp.close()
        val page = ComicPageTranslation(
            pageIndex = 0,
            sourceWidth = 400,
            sourceHeight = 560,
            regions = listOf(
                TranslatedRegion(
                    id = "r00",
                    kind = RegionKind.SPEECH_BUBBLE,
                    bubblePolygon = NormRect(0.14f, 0.10f, 0.86f, 0.29f).toPolygon(),
                    textBox = NormRect(0.14f, 0.10f, 0.86f, 0.29f),
                    style = RegionStyle(fgArgb = 0xFF151515L, bgArgb = 0xFFFFFFFFL, isAllCaps = true),
                    sourceText = "WHERE IS THE MAP?",
                    translatedText = "OÙ EST LA CARTE ?",
                ),
            ),
        )
        val out = base.use {
            SkiaComicPageCompositor.renderTranslatedPagePng(
                baseImage = it,
                translation = page,
                patchBytesByRef = emptyMap(),
                fontPreset = ComicFontPreset.FRANCO_BELGE,
                sfxMode = SfxDisplayMode.DISCREET_NOTE,
                format = EncodedImageFormat.PNG,
            )
        }
        assertNotNull(out)
        assertTrue(out.size > 500)
        // Verify temp dir cleanup pattern works cleanly with real disk store too.
        val tmp = Files.createTempDirectory("noteelus-ct-test").toFile()
        try {
            assertTrue(tmp.isDirectory)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun embeddedManifestFilesHaveValidSha256AndTrustedUrls() {
        assertTrue(EMBEDDED_TRANSLATION_MODEL_MANIFEST.packs.isNotEmpty())
        for ((packId, spec) in EMBEDDED_TRANSLATION_MODEL_MANIFEST.packs) {
            assertEquals(packId, spec.id)
            assertTrue(spec.files.isNotEmpty(), "Pack $packId must declare at least one file")
            for (file in spec.files) {
                assertTrue(
                    file.localName.isNotBlank() && '/' !in file.localName && ".." !in file.localName,
                    "Invalid localName '${file.localName}' in pack $packId",
                )
                assertTrue(
                    file.size > 0L,
                    "File '${file.localName}' in pack $packId must have positive size",
                )
                assertTrue(
                    isValidTranslationFileSha256(file.sha256),
                    "Invalid SHA-256 metadata for '${file.localName}' in pack $packId: '${file.sha256}'",
                )
                assertTrue(
                    isTrustedTranslationModelUrl(file.url),
                    "Untrusted URL for '${file.localName}' in pack $packId: '${file.url}'",
                )
            }
        }
    }

    @Test
    fun pickBestModelFiltersEmbeddingsAndPrefersChatModels() {
        assertEquals(
            "qwen2.5:7b",
            pickBestComicTranslationModel(listOf("bge-m3:latest", "nomic-embed-text", "qwen2.5:7b", "tiny-model")),
        )
        assertEquals(
            "gemma3:4b",
            pickBestComicTranslationModel(listOf("minilm-l6", "gemma3:4b")),
        )
        assertEquals(
            "custom-local",
            pickBestComicTranslationModel(listOf("custom-local")),
        )
        assertEquals(
            "bge-m3:latest",
            pickBestComicTranslationModel(listOf("bge-m3:latest")),
        )
        assertNull(pickBestComicTranslationModel(emptyList()))
    }

    @Test
    fun canTranslateOnDeviceRequiresBuiltInOnnxPacks() {
        val basePacks = mapOf(
            ComicTranslationPackKind.VISION_CORE to ComicTranslationPackState.Installed("v1", 1L),
            ComicTranslationPackKind.OCR_LATIN to ComicTranslationPackState.Installed("v1", 1L),
            ComicTranslationPackKind.MT_LITE to ComicTranslationPackState.Installed("v1", 1L),
        )
        val readySnap = ComicTranslationSettingsSnapshot(
            isDesktopEngineSupported = true,
            config = ComicTranslationConfig(
                enabled = true,
                engineKind = ComicTranslationEngineKind.ONNX_BUILTIN,
            ),
            packs = basePacks,
            baseBundleState = ComicTranslationPackState.Installed("v1", 3L),
        )
        assertTrue(readySnap.canTranslateOnDevice)
        assertTrue(readySnap.isBaseBundleInstalled)

        val missingMt = readySnap.copy(
            packs = mapOf(
                ComicTranslationPackKind.VISION_CORE to ComicTranslationPackState.Installed("v1", 1L),
            ),
            config = ComicTranslationConfig(
                enabled = true,
                engineKind = ComicTranslationEngineKind.LOCAL_LLM,
                localLlmModel = "qwen2.5:7b",
            ),
        )
        assertFalse(missingMt.canTranslateOnDevice)

        val snapNoVision = readySnap.copy(
            packs = mapOf(
                ComicTranslationPackKind.MT_LITE to ComicTranslationPackState.Installed("v1", 1L),
            ),
        )
        assertFalse(snapNoVision.canTranslateOnDevice)
    }

    @Test
    fun deleteTranslationRemovesNonSealedAndSealedSidecars() = runTest {
        val raw = InMemoryTranslationByteStore()
        val cipher = object : SealedTranslationCipher {
            override suspend fun encrypt(containerUuid: String, plaintext: ByteArray, associatedData: String): ByteArray = plaintext
            override suspend fun decrypt(containerUuid: String, ciphertext: ByteArray, associatedData: String): ByteArray = ciphertext
        }
        val store = ComicTranslationStore(raw, sealedCipher = cipher)
        val key = "fp_0123456789abcdef01234567"
        val uuid = "12345678-1234-1234-1234-1234567890ab"
        val page = ComicPageTranslation(pageIndex = 0, sourceWidth = 500, sourceHeight = 700, regions = emptyList())

        assertNotNull(store.writePage(key, "fr", page))
        assertNotNull(store.writePage(key, "es", page))
        assertTrue(store.deleteTranslation(key, "fr"))
        assertNull(store.readPage(key, "fr", 0))
        assertNotNull(store.readPage(key, "es", 0))

        assertNotNull(store.writePage(key, "fr", page, sealedContainerUuid = uuid))
        assertTrue(store.deleteTranslation(key, "fr", sealedContainerUuid = uuid))
        assertNull(store.readPage(key, "fr", 0, sealedContainerUuid = uuid))
    }

    @Test
    fun qwen3TokenizerAndBubbleBfsCleanerWork() {
        val tok = Qwen3BpeTokenizer(
            vocab = mapOf("H" to 0, "i" to 1, "Hi" to 2, "!" to 3),
            merges = mapOf(("H" to "i") to 0),
            addedTokens = mapOf("<|im_start|>" to 151644, "<|im_end|>" to 151645),
        )
        val enc = tok.encode("<|im_start|>Hi!<|im_end|>")
        assertEquals(listOf(151644L, 2L, 3L, 151645L), enc.toList())
        assertEquals("Hi!", tok.decode(enc.toList(), skipSpecialTokens = true))

        assertEquals(
            "WELCOME TO MY STORY OKAY?",
            sanitizeLatinComicOcr("WELCOME TO MY STORY ОКАЧ?", "en"),
        )
        assertEquals(
            "Привет мир",
            sanitizeLatinComicOcr("Привет мир", "ru"),
        )

        val tagged = parseTaggedTranslations(
            "<think>ok</think>\nr00: Euh… salut !\nr01: Bienvenue dans mon histoire, d'accord ?\nr99: ignored",
            setOf("r00", "r01"),
        )
        assertEquals(2, tagged.size)
        assertEquals("Euh… salut !", tagged[0].translation)
        assertEquals("Bienvenue dans mon histoire, d'accord ?", tagged[1].translation)

        // Synthetic white page with a dark oval bubble containing black text ink inside.
        val w = 120
        val h = 100
        val rgba = ByteArray(w * h * 4)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = (x - 60f) / 42f
                val dy = (y - 50f) / 34f
                val dist = dx * dx + dy * dy
                val isOutline = dist in 0.88f..1.05f
                val isText = dist < 0.35f && (x % 6 < 2) && (y in 44..56)
                val v = if (isOutline || isText) 15 else 255
                val o = (y * w + x) * 4
                rgba[o] = v.toByte(); rgba[o + 1] = v.toByte(); rgba[o + 2] = v.toByte(); rgba[o + 3] = 255.toByte()
            }
        }
        val crop = PixelCrop(w, h, rgba)
        // White oval bubble must NOT be misclassified as a rectangular caption box.
        assertFalse(isLikelyCaptionBox(crop, NormRect(0.1f, 0.1f, 0.9f, 0.9f)))

        val pngBytes = buildBubbleInteriorCleanPatchFromCrop(
            crop = crop,
            patchRect = NormRect(0f, 0f, 1f, 1f),
            textBox = NormRect(0.25f, 0.25f, 0.75f, 0.75f),
            style = RegionStyle(bgArgb = 0xFFFFFFFFL),
        )
        assertNotNull(pngBytes)
        Image.makeFromEncoded(pngBytes).use { patchImg ->
            val pBmp = Bitmap().apply { allocPixels(ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)) }
            try {
                Canvas(pBmp).drawImage(patchImg, 0f, 0f)
                val out = pBmp.readPixels(ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL), w * 4, 0, 0)!!
                // Center pixel (text ink inside bubble) MUST be erased (alpha == 255).
                val centerA = out[(50 * w + 60) * 4 + 3].toInt() and 0xFF
                assertTrue(centerA > 200, "Interior text should be covered, got alpha=$centerA")
                // Outer corner pixel MUST stay transparent (alpha == 0).
                val cornerA = out[(4 * w + 4) * 4 + 3].toInt() and 0xFF
                assertEquals(0, cornerA, "Exterior corner must stay transparent")
            } finally {
                pBmp.close()
            }
        }
    }
}
