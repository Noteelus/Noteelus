package com.melanoxy.noteelus.data.comictranslation

import ai.onnxruntime.OnnxTensor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.min

private const val M2M_EOS_ID = 2L
private const val M2M_UNK_ID = 3L
private const val M2M_DECODER_START_ID = 2L
private const val M2M_MAX_DECODE_TOKENS = 128

private val M2M100_LANG_CODES = listOf(
    "af", "am", "ar", "ast", "az", "ba", "be", "bg", "bn", "br",
    "bs", "ca", "ceb", "cs", "cy", "da", "de", "el", "en", "es",
    "et", "fa", "ff", "fi", "fr", "fy", "ga", "gd", "gl", "gu",
    "ha", "he", "hi", "hr", "ht", "hu", "hy", "id", "ig", "ilo",
    "is", "it", "ja", "jv", "ka", "kk", "km", "kn", "ko", "lb",
    "lg", "ln", "lo", "lt", "lv", "mg", "mk", "ml", "mn", "mr",
    "ms", "my", "ne", "nl", "no", "ns", "oc", "or", "pa", "pl",
    "ps", "pt", "ro", "ru", "sd", "si", "sk", "sl", "so", "sq",
    "sr", "ss", "su", "sv", "sw", "ta", "th", "tl", "tn", "tr",
    "uk", "ur", "uz", "vi", "wo", "xh", "yi", "yo", "zh", "zu",
)

val M2M100_LANG_TOKEN_IDS: Map<String, Long> =
    M2M100_LANG_CODES.mapIndexed { idx, code -> code to (128004L + idx) }.toMap()

private val m2mJson = Json { ignoreUnknownKeys = true }

/**
 * Lightweight greedy SentencePiece-style vocabulary tokenizer backed by M2M100 `vocab.json`.
 * Pure Kotlin, zero native SentencePiece library needed.
 */
class M2M100Tokenizer(
    private val tokenToId: Map<String, Int>,
) {
    private val idToToken: Array<String> = Array((tokenToId.values.maxOrNull() ?: 0) + 1) { "" }.also { arr ->
        for ((tok, id) in tokenToId) {
            if (id in arr.indices) arr[id] = tok
        }
    }
    private val maxPieceLen: Int = tokenToId.keys
        .filterNot { it.startsWith("__") && it.endsWith("__") }
        .maxOfOrNull { it.length }?.coerceAtMost(24) ?: 16

    fun langTokenId(langCode: String): Long? {
        val norm = normalizeTranslationLangCode(langCode)
        return tokenToId["__${norm}__"]?.toLong() ?: M2M100_LANG_TOKEN_IDS[norm]
    }

    fun encode(text: String, sourceLang: String): LongArray {
        val ids = ArrayList<Long>()
        val srcId = langTokenId(sourceLang) ?: langTokenId("en") ?: M2M_UNK_ID
        ids += srcId
        val spInput = "\u2581" + text.trim().replace(Regex("\\s+"), "\u2581")
        var i = 0
        while (i < spInput.length) {
            var matched = false
            val maxLen = min(maxPieceLen, spInput.length - i)
            for (len in maxLen downTo 1) {
                val sub = spInput.substring(i, i + len)
                val id = tokenToId[sub]
                if (id != null) {
                    ids += id.toLong()
                    i += len
                    matched = true
                    break
                }
            }
            if (!matched) {
                ids += M2M_UNK_ID
                i++
            }
        }
        ids += M2M_EOS_ID
        return ids.toLongArray()
    }

    fun decode(ids: List<Long>): String {
        val sb = StringBuilder()
        for (id in ids) {
            if (id == M2M_EOS_ID || id <= 3L || id >= 128004L) continue
            val tok = idToToken.getOrNull(id.toInt()) ?: continue
            if (tok.startsWith("__") && tok.endsWith("__")) continue
            sb.append(tok)
        }
        return sb.toString().replace('\u2581', ' ').trim()
    }

    companion object {
        fun loadFromVocabJson(file: File): M2M100Tokenizer {
            val map = LinkedHashMap<String, Int>()
            val obj = m2mJson.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject
            for ((k, v) in obj) {
                map[k] = v.jsonPrimitive.int
            }
            return M2M100Tokenizer(map)
        }
    }
}

/**
 * Turnkey offline M2M100-418M quantized ONNX translator running directly on Noteelus's bundled
 * ONNX Runtime 1.23.2 (supports 100 languages with zero external daemons).
 */
class OnnxM2M100Translator(
    private val modelManager: TranslationModelManager,
    scope: CoroutineScope,
) : AutoCloseable {
    private val encoderSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.MT_LITE, "encoder_model_quantized.onnx") },
        scope = scope,
        preferCoreMl = false,
    )
    private val decoderSession = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.MT_LITE, "decoder_model_merged_quantized.onnx") },
        scope = scope,
        preferCoreMl = false,
    )

    @Volatile
    private var tokenizer: M2M100Tokenizer? = null

    fun isReady(): Boolean = modelManager.isPackInstalled(ComicTranslationPackKind.MT_LITE)

    suspend fun translate(text: String, sourceLang: String, targetLang: String): String = withContext(Dispatchers.Default) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext ""
        val normSrc = if (sourceLang == "auto") detectScriptLanguage(clean) else normalizeTranslationLangCode(sourceLang)
        val normTgt = normalizeTranslationLangCode(targetLang)
        if (normSrc == normTgt) return@withContext clean

        val tok = ensureTokenizer()
        val tgtLangId = tok.langTokenId(normTgt)
            ?: throw IllegalStateException("Unsupported M2M100 target language: $normTgt")
        val normalizedForMt = normalizeAllCapsForMt(clean, normSrc)
        val inputIds = tok.encode(normalizedForMt, normSrc)
        val attentionMask = LongArray(inputIds.size) { 1L }

        val encOut: Pair<FloatArray, LongArray> = encoderSession.withSession { env, session, runOpts ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(inputIds), longArrayOf(1L, inputIds.size.toLong())).use { idsT ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(attentionMask), longArrayOf(1L, attentionMask.size.toLong())).use { maskT ->
                    session.run(mapOf("input_ids" to idsT, "attention_mask" to maskT), runOpts).use { out ->
                        val hidden = out[0].value as Array<Array<FloatArray>>
                        val seqLen = hidden[0].size
                        val dModel = hidden[0][0].size
                        val flat = FloatArray(seqLen * dModel)
                        for (s in 0 until seqLen) {
                            System.arraycopy(hidden[0][s], 0, flat, s * dModel, dModel)
                        }
                        flat to longArrayOf(1L, seqLen.toLong(), dModel.toLong())
                    }
                }
            }
        }

        val generated = ArrayList<Long>(32)
        generated += M2M_DECODER_START_ID
        generated += tgtLangId

        decoderSession.withSession { env, session, runOpts ->
            val inputNames = session.inputNames.toList()
            val hasPastFlag = "use_cache_branch" in inputNames
            val pastInputs = inputNames.filter { it.startsWith("past_key_values.") }

            OnnxTensor.createTensor(env, FloatBuffer.wrap(encOut.first), encOut.second).use { encHiddenT ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(attentionMask), longArrayOf(1L, attentionMask.size.toLong())).use { encMaskT ->
                    for (step in 0 until M2M_MAX_DECODE_TOKENS) {
                        val decIds = LongArray(generated.size) { generated[it] }
                        val created = ArrayList<OnnxTensor>()
                        val feeds = LinkedHashMap<String, OnnxTensor>()
                        try {
                            val decT = OnnxTensor.createTensor(env, LongBuffer.wrap(decIds), longArrayOf(1L, decIds.size.toLong())).also { created += it }
                            feeds["input_ids"] = decT
                            feeds["encoder_hidden_states"] = encHiddenT
                            feeds["encoder_attention_mask"] = encMaskT
                            if (hasPastFlag) {
                                val flagT = OnnxTensor.createTensor(env, booleanArrayOf(false)).also { created += it }
                                feeds["use_cache_branch"] = flagT
                            }
                            for (pName in pastInputs) {
                                val emptyT = OnnxTensor.createTensor(
                                    env,
                                    FloatBuffer.allocate(0),
                                    longArrayOf(1L, 16L, 0L, 64L),
                                ).also { created += it }
                                feeds[pName] = emptyT
                            }
                            val nextId = session.run(feeds, runOpts).use { out ->
                                val logits = out[0].value as Array<Array<FloatArray>>
                                val last = logits[0][logits[0].lastIndex]
                                pickNextTokenWithPenalty(last, generated)
                            }
                            if (nextId == M2M_EOS_ID) break
                            generated += nextId
                        } finally {
                            for (t in created) runCatching { t.close() }
                        }
                    }
                }
            }
        }
        tok.decode(generated.drop(2))
    }

    private fun pickNextTokenWithPenalty(logits: FloatArray, generated: List<Long>): Long {
        var best = 0
        var bestVal = Float.NEGATIVE_INFINITY
        val recent = generated.takeLast(8).toSet()
        for (i in logits.indices) {
            var v = logits[i]
            if (i.toLong() in recent) {
                v = if (v > 0f) v / 1.15f else v * 1.15f
            }
            if (v > bestVal) {
                bestVal = v
                best = i
            }
        }
        return best.toLong()
    }

    private fun ensureTokenizer(): M2M100Tokenizer {
        tokenizer?.let { return it }
        val vocabFile = modelManager.resolveFile(ComicTranslationPackKind.MT_LITE, "vocab.json")
            ?: throw IllegalStateException("M2M100 vocab.json is not installed")
        return M2M100Tokenizer.loadFromVocabJson(vocabFile).also { tokenizer = it }
    }

    override fun close() {
        encoderSession.close()
        decoderSession.close()
        tokenizer = null
    }
}

/**
 * Converts ALL CAPS comic lettering into sentence case before M2M100 tokenization so SentencePiece
 * produces standard subwords and higher-quality translations. Style extraction still reads the
 * original OCR casing so bubble rendering preserves authentic ALL CAPS.
 */
fun normalizeAllCapsForMt(text: String, sourceLang: String = "en"): String {
    val letters = text.filter { it.isLetter() }
    if (letters.length < 4) return text
    val upperCount = letters.count { it.isUpperCase() }
    if (upperCount.toFloat() / letters.length <= 0.85f) return text
    val lower = text.lowercase()
    val sb = StringBuilder(lower.length)
    var capNext = true
    for (ch in lower) {
        if (capNext && ch.isLetter()) {
            sb.append(ch.uppercaseChar())
            capNext = false
        } else {
            sb.append(ch)
            if (ch == '.' || ch == '!' || ch == '?') {
                capNext = true
            }
        }
    }
    val sentence = sb.toString()
    return if (normalizeTranslationLangCode(sourceLang) == "en") {
        sentence.replace(Regex("\\bi\\b")) { "I" }
    } else {
        sentence
    }
}

/**
 * Lightweight Unicode script heuristic for `sourceLang == "auto"`.
 */
fun detectScriptLanguage(text: String): String {
    var jp = 0
    var ko = 0
    var zh = 0
    var cyr = 0
    for (ch in text) {
        when (ch.code) {
            in 0x3040..0x30FF -> jp++
            in 0xAC00..0xD7AF, in 0x1100..0x11FF -> ko++
            in 0x4E00..0x9FFF -> zh++
            in 0x0400..0x04FF -> cyr++
        }
    }
    return when {
        jp > 0 -> "ja"
        ko > 0 -> "ko"
        zh > 0 -> "zh"
        cyr > 0 -> "ru"
        else -> "en"
    }
}
