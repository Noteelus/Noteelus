package com.melanoxy.noteelus.data.comictranslation

import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.serialization.Serializable

@Serializable
data class TranslationModelManifest(
    val schemaVersion: Int = 1,
    val version: String,
    val packs: Map<String, TranslationPackSpec> = emptyMap(),
)

@Serializable
data class TranslationPackSpec(
    val id: String,
    val license: String,
    val displayName: String,
    val files: List<TranslationModelFileSpec> = emptyList(),
) {
    val totalSizeBytes: Long get() = files.sumOf { it.size }
}

@Serializable
data class TranslationModelFileSpec(
    val localName: String,
    val url: String,
    val size: Long,
    val sha256: String,
)

private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")

private val ALLOWED_HF_PREFIXES = listOf(
    "/ogkalu/comic-text-and-bubble-detector/resolve/",
    "/Carve/LaMa-ONNX/resolve/",
    "/monkt/paddleocr-onnx/resolve/",
    "/mayocream/manga-ocr-onnx/resolve/",
    "/Xenova/m2m100_418M/resolve/",
)

fun isValidTranslationFileSha256(value: String?): Boolean =
    value != null && SHA256_HEX_REGEX.matches(value.trim())

/**
 * Validates that a model download URL uses HTTPS on an explicitly allowlisted Hugging Face
 * model repo or Noteelus GitHub Releases path, with no userinfo or path traversal segments.
 */
fun isTrustedTranslationModelUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return false
    val url = try {
        Url(trimmed)
    } catch (_: Exception) {
        return false
    }
    if (url.protocol != URLProtocol.HTTPS) return false
    if (url.user != null || url.password != null) return false
    val path = url.encodedPath
    if (hasTraversal(path)) return false
    return when (url.host.lowercase()) {
        "huggingface.co" -> ALLOWED_HF_PREFIXES.any { path.startsWith(it) }
        "github.com" -> path.startsWith("/Noteelus/noteelus.github.io/releases/download/")
        else -> false
    }
}

private fun hasTraversal(encodedPath: String): Boolean =
    encodedPath.split('/').any { it == ".." || it == "." } || ('%' in encodedPath && (
        encodedPath.contains("%2e", ignoreCase = true) ||
            encodedPath.contains("%2f", ignoreCase = true) ||
            encodedPath.contains("%5c", ignoreCase = true)
        ))

const val DETECTOR_REV = "16e8a622f91fabc6b5b65c96d32d1183f8843546"
const val LAMA_REV = "c3c0c9e468934d62e79c329e35d82dd09ff8c444"
const val PADDLE_REV = "7b02d0a30a07ba2b92ad1ff5a8941ae2c633de65"
const val MANGA_OCR_REV = "24b12778d85800835e2ca409236de281b8ab7b9f"
const val M2M100_REV = "9c374f0b7aca709787cea97b047bfbbd1559d177"

/**
 * Verified embedded manifest with exact Hugging Face commit revisions, byte sizes, and SHA-256
 * hashes. Every single model uses a permissive license (Apache-2.0 or MIT).
 */
val EMBEDDED_TRANSLATION_MODEL_MANIFEST = TranslationModelManifest(
    schemaVersion = 1,
    version = "2027-01-02-v1",
    packs = mapOf(
        ComicTranslationPackKind.VISION_CORE.id to TranslationPackSpec(
            id = ComicTranslationPackKind.VISION_CORE.id,
            license = "Apache-2.0",
            displayName = "Vision Core (RT-DETR-v2 + PP-OCRv5 det + LaMa)",
            files = listOf(
                TranslationModelFileSpec(
                    localName = "detector_int8.onnx",
                    url = "https://huggingface.co/ogkalu/comic-text-and-bubble-detector/resolve/$DETECTOR_REV/detector_int8.onnx",
                    size = 43_838_857L,
                    sha256 = "b5022ad46416b6fe4f88b0cc082cfd2ff5b1cfc624088c2f19879485493f5913",
                ),
                TranslationModelFileSpec(
                    localName = "ppocrv5_det.onnx",
                    url = "https://huggingface.co/monkt/paddleocr-onnx/resolve/$PADDLE_REV/detection/v5/det.onnx",
                    size = 88_030_804L,
                    sha256 = "61824840edf6e74581898930b8091b1b2318f4b2705a2e8a40ad3de7ac480133",
                ),
                TranslationModelFileSpec(
                    localName = "lama_fp32.onnx",
                    url = "https://huggingface.co/Carve/LaMa-ONNX/resolve/$LAMA_REV/lama_fp32.onnx",
                    size = 208_044_816L,
                    sha256 = "1faef5301d78db7dda502fe59966957ec4b79dd64e16f03ed96913c7a4eb68d6",
                ),
            ),
        ),
        ComicTranslationPackKind.OCR_LATIN.id to TranslationPackSpec(
            id = ComicTranslationPackKind.OCR_LATIN.id,
            license = "Apache-2.0",
            displayName = "OCR Latin (PP-OCRv5)",
            files = listOf(
                TranslationModelFileSpec(
                    localName = "latin_rec.onnx",
                    url = "https://huggingface.co/monkt/paddleocr-onnx/resolve/$PADDLE_REV/languages/latin/rec.onnx",
                    size = 7_862_832L,
                    sha256 = "614ffc2d6d3902d360fad7f1b0dd455ee45e877069d14c4e51a99dc4ef144409",
                ),
                TranslationModelFileSpec(
                    localName = "latin_dict.txt",
                    url = "https://huggingface.co/monkt/paddleocr-onnx/resolve/$PADDLE_REV/languages/latin/dict.txt",
                    size = 1_634L,
                    sha256 = "3c0a8a79b612653c25f765271714f71281e4e955962c153e272b7b8c1d2b13ff",
                ),
            ),
        ),
        ComicTranslationPackKind.OCR_CJK.id to TranslationPackSpec(
            id = ComicTranslationPackKind.OCR_CJK.id,
            license = "Apache-2.0",
            displayName = "OCR Manga / CJK (Manga-OCR + PP-OCRv5 KR/ZH)",
            files = listOf(
                TranslationModelFileSpec(
                    localName = "manga_ocr_encoder.onnx",
                    url = "https://huggingface.co/mayocream/manga-ocr-onnx/resolve/$MANGA_OCR_REV/encoder_model.onnx",
                    size = 343_454_249L,
                    sha256 = "15fa8155fe9bc1a7d25d9bb353debaa4def033d0174e907dbd2dd6d995def85f",
                ),
                TranslationModelFileSpec(
                    localName = "manga_ocr_decoder.onnx",
                    url = "https://huggingface.co/mayocream/manga-ocr-onnx/resolve/$MANGA_OCR_REV/decoder_model.onnx",
                    size = 117_480_262L,
                    sha256 = "ef7765261e9d1cdc34d89356986c2bbc2a082897f753a89605ae80fdfa61f5e8",
                ),
                TranslationModelFileSpec(
                    localName = "manga_ocr_vocab.txt",
                    url = "https://huggingface.co/mayocream/manga-ocr-onnx/resolve/$MANGA_OCR_REV/vocab.txt",
                    size = 30_216L,
                    sha256 = "5cb5c5586d98a2f331d9f8828e4586479b0611bfba5d8c3b6dadffc84d6a36a3",
                ),
                TranslationModelFileSpec(
                    localName = "korean_rec.onnx",
                    url = "https://huggingface.co/monkt/paddleocr-onnx/resolve/$PADDLE_REV/languages/korean/rec.onnx",
                    size = 13_401_252L,
                    sha256 = "322f140154c820fcb83c3d24cfe42c9ec70dd1a1834163306a7338136e4f1eaa",
                ),
                TranslationModelFileSpec(
                    localName = "korean_dict.txt",
                    url = "https://huggingface.co/monkt/paddleocr-onnx/resolve/$PADDLE_REV/languages/korean/dict.txt",
                    size = 47_451L,
                    sha256 = "a88071c68c01707489baa79ebe0405b7beb5cca229f4fc94cc3ef992328802d7",
                ),
                TranslationModelFileSpec(
                    localName = "chinese_rec.onnx",
                    url = "https://huggingface.co/monkt/paddleocr-onnx/resolve/$PADDLE_REV/languages/chinese/rec.onnx",
                    size = 84_468_836L,
                    sha256 = "26fa4f47060f58e25962b9af6beaee05c8182b90e026c4ecc6db165d9dfdc38a",
                ),
                TranslationModelFileSpec(
                    localName = "chinese_dict.txt",
                    url = "https://huggingface.co/monkt/paddleocr-onnx/resolve/$PADDLE_REV/languages/chinese/dict.txt",
                    size = 74_012L,
                    sha256 = "d1979e9f794c464c0d2e0b70a7fe14dd978e9dc644c0e71f14158cdf8342af1b",
                ),
            ),
        ),
        ComicTranslationPackKind.MT_LITE.id to TranslationPackSpec(
            id = ComicTranslationPackKind.MT_LITE.id,
            license = "MIT",
            displayName = "Translator M2M100-418M (INT8 ONNX)",
            files = listOf(
                TranslationModelFileSpec(
                    localName = "encoder_model_quantized.onnx",
                    url = "https://huggingface.co/Xenova/m2m100_418M/resolve/$M2M100_REV/onnx/encoder_model_quantized.onnx",
                    size = 287_856_370L,
                    sha256 = "13a94e354a9140764eb81102d77d3ec6952d796e6f113c651eeb3c3443da0386",
                ),
                TranslationModelFileSpec(
                    localName = "decoder_model_merged_quantized.onnx",
                    url = "https://huggingface.co/Xenova/m2m100_418M/resolve/$M2M100_REV/onnx/decoder_model_merged_quantized.onnx",
                    size = 344_128_178L,
                    sha256 = "007654bcabb6cea6fd3bde34ce933137b431330b3755781145d7b6906270b45a",
                ),
                TranslationModelFileSpec(
                    localName = "tokenizer.json",
                    url = "https://huggingface.co/Xenova/m2m100_418M/resolve/$M2M100_REV/tokenizer.json",
                    size = 7_988_527L,
                    sha256 = "03d9e111731c2d71f39a2c2a88499743e4c251385d07f0384b4349a23ba54363",
                ),
                TranslationModelFileSpec(
                    localName = "vocab.json",
                    url = "https://huggingface.co/Xenova/m2m100_418M/resolve/$M2M100_REV/vocab.json",
                    size = 3_708_092L,
                    sha256 = "b6e77e474aeea8f441363aca7614317c06381f3eacfe10fb9856d5081d1074cc",
                ),
                TranslationModelFileSpec(
                    localName = "tokenizer_config.json",
                    url = "https://huggingface.co/Xenova/m2m100_418M/resolve/$M2M100_REV/tokenizer_config.json",
                    size = 1_813L,
                    sha256 = "bacfd4b9da25a61e017abe660465f616c9a1a3f5e23ab9ad3326c3788f2d9f",
                ),
                TranslationModelFileSpec(
                    localName = "config.json",
                    url = "https://huggingface.co/Xenova/m2m100_418M/resolve/$M2M100_REV/config.json",
                    size = 908L,
                    sha256 = "1dbdf77ddc7809acd4c54ccf0eab46f840b40174afb1b6f6de8787244e832938",
                ),
            ),
        ),
    ),
)
