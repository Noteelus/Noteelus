package com.melanoxy.noteelus.data.comictranslation

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxValue
import ai.onnxruntime.TensorInfo
import com.melanoxy.noteelus.data.localai.ThinkingTagFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.LongBuffer
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

private const val QWEN_EOS_IM_END = 151645L
private const val QWEN_EOS_ENDOFTEXT = 151643L
private const val QWEN_MAX_PROMPT_TOKENS = 1536
private const val QWEN_GENERAL_MAX_PROMPT_TOKENS = 2560

private val qwenJson = Json { ignoreUnknownKeys = true }

private val QWEN_LANG_NAMES = mapOf(
    "en" to "English",
    "fr" to "French",
    "es" to "Spanish",
    "de" to "German",
    "it" to "Italian",
    "pt" to "Portuguese",
    "ja" to "Japanese",
    "ko" to "Korean",
    "zh" to "Chinese",
    "ru" to "Russian",
    "tr" to "Turkish",
    "nl" to "Dutch",
    "pl" to "Polish",
    "ar" to "Arabic",
)

private val GPT2_PRE_TOKENIZE = Regex(
    """(?i:'s|'t|'re|'ve|'m|'ll|'d)|[^\r\n\p{L}\p{N}]?\p{L}+|\p{N}{1,3}| ?[^\s\p{L}\p{N}]+[\r\n]*|\s*[\r\n]+|\s+(?!\S)|\s+""",
)

/**
 * Pure Kotlin ByteLevel BPE tokenizer compatible with Hugging Face `tokenizer.json` used by
 * Qwen2.5 / Qwen3 ONNX models. Zero native tokenizer library required.
 */
class Qwen3BpeTokenizer(
    private val vocab: Map<String, Int>,
    private val merges: Map<Pair<String, String>, Int>,
    private val addedTokens: Map<String, Int>,
) {
    private val idToToken: Map<Int, String> = buildMap {
        for ((tok, id) in vocab) put(id, tok)
        for ((tok, id) in addedTokens) put(id, tok)
    }
    private val specialIds: Set<Int> = addedTokens.values.toSet()
    private val sortedAdded: List<String> = addedTokens.keys.sortedByDescending { it.length }
    private val bpeCache = ConcurrentHashMap<String, List<String>>()

    private val byteEncoder: Map<Int, Char> = buildGpt2ByteEncoder()
    private val byteDecoder: Map<Char, Int> = byteEncoder.entries.associate { (b, c) -> c to b }

    fun encode(text: String): LongArray {
        val out = ArrayList<Long>(text.length / 2 + 8)
        var pos = 0
        while (pos < text.length) {
            var matchedSpecial: String? = null
            var nextSpecialIdx = text.length
            for (sp in sortedAdded) {
                if (sp.isEmpty()) continue
                val idx = text.indexOf(sp, pos)
                if (idx >= 0 && idx < nextSpecialIdx) {
                    nextSpecialIdx = idx
                    matchedSpecial = sp
                }
            }
            if (nextSpecialIdx > pos) {
                encodeNormalSegment(text.substring(pos, nextSpecialIdx), out)
            }
            if (matchedSpecial != null) {
                out += addedTokens.getValue(matchedSpecial).toLong()
                pos = nextSpecialIdx + matchedSpecial.length
            } else {
                break
            }
        }
        return out.toLongArray()
    }

    private fun encodeNormalSegment(segment: String, out: MutableList<Long>) {
        for (match in GPT2_PRE_TOKENIZE.findAll(segment)) {
            val piece = match.value
            val bytes = piece.toByteArray(Charsets.UTF_8)
            val sb = StringBuilder(bytes.size)
            for (b in bytes) {
                sb.append(byteEncoder.getValue(b.toInt() and 0xFF))
            }
            val encodedPiece = sb.toString()
            for (tok in bpe(encodedPiece)) {
                val id = vocab[tok] ?: addedTokens[tok]
                if (id != null) {
                    out += id.toLong()
                }
            }
        }
    }

    private fun bpe(token: String): List<String> {
        bpeCache[token]?.let { return it }
        if (token.length <= 1) return listOf(token)
        var word = ArrayList<String>(token.length)
        for (ch in token) word += ch.toString()

        while (word.size > 1) {
            var bestRank = Int.MAX_VALUE
            var bestPair: Pair<String, String>? = null
            for (i in 0 until word.size - 1) {
                val pair = word[i] to word[i + 1]
                val rank = merges[pair] ?: continue
                if (rank < bestRank) {
                    bestRank = rank
                    bestPair = pair
                }
            }
            if (bestPair == null) break
            val next = ArrayList<String>(word.size)
            var i = 0
            while (i < word.size) {
                if (i < word.size - 1 && word[i] == bestPair.first && word[i + 1] == bestPair.second) {
                    next += bestPair.first + bestPair.second
                    i += 2
                } else {
                    next += word[i]
                    i++
                }
            }
            word = next
        }
        if (bpeCache.size < 16_384) bpeCache[token] = word
        return word
    }

    fun decode(ids: List<Long>, skipSpecialTokens: Boolean = true): String {
        val baos = ByteArrayOutputStream(ids.size * 3)
        for (rawId in ids) {
            val bytes = decodeTokenBytes(rawId, skipSpecialTokens)
            if (bytes.isNotEmpty()) baos.write(bytes)
        }
        return baos.toString(Charsets.UTF_8.name())
    }

    /**
     * Decodes a single token ID into raw UTF-8 bytes so incremental streaming can assemble
     * multi-byte characters (accented letters, CJK, emojis) without emitting replacement chars.
     */
    fun decodeTokenBytes(rawId: Long, skipSpecialTokens: Boolean = true): ByteArray {
        val id = rawId.toInt()
        if (skipSpecialTokens && (id in specialIds || id >= 151643)) return ByteArray(0)
        val tok = idToToken[id] ?: return ByteArray(0)
        if (id in specialIds) {
            return tok.toByteArray(Charsets.UTF_8)
        }
        val out = ByteArray(tok.length)
        var written = 0
        for (ch in tok) {
            val b = byteDecoder[ch]
            if (b != null) out[written++] = b.toByte()
        }
        return if (written == out.size) out else out.copyOf(written)
    }

    companion object {
        fun loadFromTokenizerJson(file: File): Qwen3BpeTokenizer {
            val root = qwenJson.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject
            val added = LinkedHashMap<String, Int>()
            root["added_tokens"]?.jsonArray?.forEach { el ->
                val obj = el.jsonObject
                val content = obj["content"]?.jsonPrimitive?.content ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.int ?: return@forEach
                added[content] = id
            }
            val modelObj = root["model"]?.jsonObject ?: error("Missing model object in tokenizer.json")
            val vocabObj = modelObj["vocab"]?.jsonObject ?: error("Missing model.vocab in tokenizer.json")
            val vocab = HashMap<String, Int>(vocabObj.size)
            for ((k, v) in vocabObj) {
                vocab[k] = v.jsonPrimitive.int
            }
            val mergesArr = modelObj["merges"]?.jsonArray ?: JsonArray(emptyList())
            val merges = HashMap<Pair<String, String>, Int>(mergesArr.size)
            mergesArr.forEachIndexed { idx, el ->
                when (el) {
                    is JsonPrimitive -> {
                        val parts = el.content.split(' ', limit = 2)
                        if (parts.size == 2) merges[parts[0] to parts[1]] = idx
                    }
                    is JsonArray -> {
                        if (el.size == 2) {
                            merges[el[0].jsonPrimitive.content to el[1].jsonPrimitive.content] = idx
                        }
                    }
                    else -> Unit
                }
            }
            return Qwen3BpeTokenizer(vocab = vocab, merges = merges, addedTokens = added)
        }

        private fun buildGpt2ByteEncoder(): Map<Int, Char> {
            val bs = ArrayList<Int>()
            for (c in '!'.code..'~'.code) bs += c
            for (c in '¡'.code..'¬'.code) bs += c
            for (c in '®'.code..'ÿ'.code) bs += c
            val cs = bs.toMutableList()
            var n = 0
            for (b in 0..255) {
                if (b !in bs) {
                    bs += b
                    cs += 256 + n
                    n++
                }
            }
            val map = HashMap<Int, Char>(256)
            for (i in bs.indices) {
                map[bs[i]] = cs[i].toChar()
            }
            return map
        }
    }
}

@Serializable
private data class QwenBubbleWire(
    val id: String,
    val text: String,
)

/**
 * Built-in local Qwen3-1.7B INT4 ONNX translator running directly on ONNX Runtime 1.23.2 CPU
 * with KV-cache reuse and `/no_think` prompting. Translates an entire comic page in one shot
 * for natural, context-aware dialogue while remaining 100% offline with zero external daemons.
 */
class OnnxQwen3Translator(
    private val modelManager: TranslationModelManager,
    scope: CoroutineScope,
) : AutoCloseable {
    private val session = LazyOrtSession(
        modelFileProvider = { modelManager.resolveFile(ComicTranslationPackKind.MT_LITE, "qwen3_1_7b_int4.onnx") },
        scope = scope,
        preferCoreMl = false,
    )

    @Volatile
    private var tokenizer: Qwen3BpeTokenizer? = null

    fun isReady(): Boolean =
        modelManager.resolveFile(ComicTranslationPackKind.MT_LITE, "qwen3_1_7b_int4.onnx") != null &&
            modelManager.resolveFile(ComicTranslationPackKind.MT_LITE, "qwen3_tokenizer.json") != null

    suspend fun translatePageBubbles(
        regions: List<LlmTranslationInputRegion>,
        sourceLang: String,
        targetLang: String,
    ): List<LlmTranslationOutputItem> = withContext(Dispatchers.Default) {
        if (regions.isEmpty()) return@withContext emptyList()
        val tok = ensureTokenizer()
        val normSrc = normalizeTranslationLangCode(sourceLang)
        val normTgt = normalizeTranslationLangCode(targetLang)
        val tgtName = QWEN_LANG_NAMES[normTgt] ?: normTgt
        val srcLabel = if (normSrc == "auto") "the original language" else (QWEN_LANG_NAMES[normSrc] ?: normSrc)

        val expectedIds = regions.map { it.id }.toSet()
        val taggedLines = regions.joinToString("\n") { r ->
            "${r.id}: ${normalizeAllCapsForMt(r.sourceText, normSrc)}"
        }
        val prompt = buildString {
            append("<|im_start|>system\n")
            append("You are a professional comic book translator. Translate every line from ")
            append(srcLabel)
            append(" into natural, idiomatic ")
            append(tgtName)
            append(" dialogue (as in a published comic book). Fix obvious OCR typos from context. Output ONLY 'ID: translation' lines, nothing else.")
            append("<|im_end|>\n")
            if (normTgt == "fr" && normSrc != "fr") {
                append("<|im_start|>user\nTranslate to French:\nex1: Hey... wait a second, okay?\nex2: So, um... have fun, I guess!\n<|im_end|>\n")
                append("<|im_start|>assistant\n<think>\n\n</think>\n\nex1: Hé… attends une seconde, d'accord ?\nex2: Alors, euh… amuse-toi bien, j'imagine !\n<|im_end|>\n")
            }
            append("<|im_start|>user\nTranslate to ")
            append(tgtName)
            append(":\n")
            append(taggedLines)
            append("<|im_end|>\n")
            append("<|im_start|>assistant\n<think>\n\n</think>\n\n")
        }

        val promptIdsRaw = tok.encode(prompt)
        val promptIds = if (promptIdsRaw.size > QWEN_MAX_PROMPT_TOKENS) {
            promptIdsRaw.copyOfRange(promptIdsRaw.size - QWEN_MAX_PROMPT_TOKENS, promptIdsRaw.size)
        } else {
            promptIdsRaw
        }
        val maxNewTokens = min(384, (regions.size * 44 + 48).coerceIn(96, 384))
        val rawOutput = generate(promptIds, maxNewTokens, tok)
        val parsed = parseTaggedTranslations(rawOutput, expectedIds)
        if (parsed.isNotEmpty()) return@withContext parsed
        val jsonFallback = parseLlmTranslationJson(rawOutput)
        if (!jsonFallback.isNullOrEmpty()) return@withContext jsonFallback
        emptyList()
    }

    suspend fun translateSingle(
        text: String,
        sourceLang: String,
        targetLang: String,
    ): String {
        val clean = text.trim()
        if (clean.isEmpty()) return ""
        val out = translatePageBubbles(
            regions = listOf(
                LlmTranslationInputRegion(
                    id = "r00",
                    kind = RegionKind.SPEECH_BUBBLE,
                    sourceText = clean,
                    charBudget = clean.length + 12,
                    isShouting = false,
                    isCaption = false,
                ),
            ),
            sourceLang = sourceLang,
            targetLang = targetLang,
        )
        return out.firstOrNull { it.id == "r00" }?.translation?.takeIf(String::isNotBlank) ?: clean
    }

    /**
     * Streams general-purpose ChatML responses token-by-token from the built-in Qwen3-1.7B INT4
     * ONNX model (reusing the shared KV-cache session). Safely buffers partial UTF-8 sequences
     * across BPE token boundaries and strips `<think>...</think>` tags incrementally.
     */
    fun generateStream(
        systemPrompt: String,
        userPrompt: String,
        maxNewTokens: Int = 512,
    ): Flow<String> = channelFlow {
        val tok = ensureTokenizer()
        val safeUserPrompt = userPrompt
            .replace("<|im_start|>", "<|im_start\u200B|>")
            .replace("<|im_end|>", "<|im_end\u200B|>")
        val prompt = buildString {
            append("<|im_start|>system\n")
            append(systemPrompt.trim())
            append("<|im_end|>\n")
            append("<|im_start|>user\n")
            append(safeUserPrompt)
            append("<|im_end|>\n")
            append("<|im_start|>assistant\n<think>\n\n</think>\n\n")
        }
        val promptIdsRaw = tok.encode(prompt)
        val promptIds = if (promptIdsRaw.size > QWEN_GENERAL_MAX_PROMPT_TOKENS) {
            // Keep system header prefix + tail of user prompt so instructions are never truncated away.
            val headKeep = min(256, QWEN_GENERAL_MAX_PROMPT_TOKENS / 4)
            val tailKeep = QWEN_GENERAL_MAX_PROMPT_TOKENS - headKeep
            LongArray(QWEN_GENERAL_MAX_PROMPT_TOKENS).also { dst ->
                System.arraycopy(promptIdsRaw, 0, dst, 0, headKeep)
                System.arraycopy(promptIdsRaw, promptIdsRaw.size - tailKeep, dst, headKeep, tailKeep)
            }
        } else {
            promptIdsRaw
        }
        val clampedMax = maxNewTokens.coerceIn(16, 1024)
        val thinkFilter = ThinkingTagFilter()
        val utf8Buf = ByteArrayOutputStream(32)

        session.withSession { env, ortSession, runOpts ->
            val inputNames = ortSession.inputNames.toList()
            val pastNames = inputNames.filter { it.startsWith("past_key_values.") }
            val hasPositionIds = "position_ids" in inputNames
            val firstKvInfo = pastNames.firstOrNull()?.let { ortSession.inputInfo[it]?.info as? TensorInfo }
            val kvType = firstKvInfo?.type ?: OnnxJavaType.FLOAT
            val kvHeads = firstKvInfo?.shape?.getOrNull(1)?.takeIf { it > 0L } ?: 8L
            val headDim = firstKvInfo?.shape?.getOrNull(3)?.takeIf { it > 0L } ?: 128L

            var currentKv = HashMap<String, OnnxTensor>()
            var totalSeqLen = promptIds.size.toLong()
            var currentIds = promptIds

            val initialEmpties = ArrayList<OnnxTensor>(pastNames.size)
            for (pName in pastNames) {
                val emptyShape = longArrayOf(1L, kvHeads, 0L, headDim)
                val emptyT = if (kvType == OnnxJavaType.FLOAT16) {
                    OnnxTensor.createTensor(env, ShortBuffer.allocate(0), emptyShape, OnnxJavaType.FLOAT16)
                } else {
                    OnnxTensor.createTensor(env, FloatBuffer.allocate(0), emptyShape)
                }
                initialEmpties += emptyT
                currentKv[pName] = emptyT
            }

            val presentOutputPairs = ortSession.outputNames
                .filter { it.startsWith("present.") }
                .map { outName -> outName to outName.replaceFirst("present.", "past_key_values.") }

            var lastResult: ai.onnxruntime.OrtSession.Result? = null
            try {
                for (step in 0 until clampedMax) {
                    if (!isActive) break
                    val seqLen = currentIds.size.toLong()
                    val maskArr = LongArray(totalSeqLen.toInt()) { 1L }
                    val idsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(currentIds), longArrayOf(1L, seqLen))
                    val maskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(maskArr), longArrayOf(1L, totalSeqLen))
                    val posTensor = if (hasPositionIds) {
                        val startPos = totalSeqLen - seqLen
                        val posArr = LongArray(seqLen.toInt()) { startPos + it }
                        OnnxTensor.createTensor(env, LongBuffer.wrap(posArr), longArrayOf(1L, seqLen))
                    } else null

                    val feeds = HashMap<String, OnnxTensor>(currentKv.size + 3)
                    feeds["input_ids"] = idsTensor
                    feeds["attention_mask"] = maskTensor
                    if (posTensor != null) feeds["position_ids"] = posTensor
                    feeds.putAll(currentKv)

                    val prevResult = lastResult
                    val result = try {
                        ortSession.run(feeds, runOpts)
                    } finally {
                        idsTensor.close()
                        maskTensor.close()
                        posTensor?.close()
                    }
                    if (step == 0) {
                        for (t in initialEmpties) runCatching { t.close() }
                        initialEmpties.clear()
                    } else {
                        prevResult?.close()
                    }
                    lastResult = result

                    val logitsVal: OnnxValue = result.get("logits").orElseGet { result[0] }
                    val nextId = argmaxLastLogit(logitsVal as OnnxTensor)
                    if (nextId == QWEN_EOS_IM_END || nextId == QWEN_EOS_ENDOFTEXT) break

                    val rawBytes = tok.decodeTokenBytes(nextId, skipSpecialTokens = true)
                    if (rawBytes.isNotEmpty()) {
                        utf8Buf.write(rawBytes)
                        val chunk = flushCompleteUtf8(utf8Buf)
                        if (chunk.isNotEmpty()) {
                            val clean = thinkFilter.push(chunk)
                            if (clean.isNotEmpty()) trySend(clean)
                        }
                    }

                    val nextKv = HashMap<String, OnnxTensor>(presentOutputPairs.size)
                    for ((outName, inName) in presentOutputPairs) {
                        val t = result.get(outName).orElse(null) as? OnnxTensor ?: continue
                        nextKv[inName] = t
                    }
                    currentKv = nextKv
                    currentIds = longArrayOf(nextId)
                    totalSeqLen += 1L
                }
            } finally {
                for (t in initialEmpties) runCatching { t.close() }
                lastResult?.close()
            }
        }

        if (utf8Buf.size() > 0) {
            val tail = thinkFilter.push(utf8Buf.toString(Charsets.UTF_8.name()))
            if (tail.isNotEmpty()) send(tail)
        }
        val fin = thinkFilter.finish()
        if (fin.isNotEmpty()) send(fin)
    }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.Default)

    private suspend fun generate(
        promptIds: LongArray,
        maxNewTokens: Int,
        tok: Qwen3BpeTokenizer,
    ): String = session.withSession { env, ortSession, runOpts ->
        val inputNames = ortSession.inputNames.toList()
        val pastNames = inputNames.filter { it.startsWith("past_key_values.") }
        val hasPositionIds = "position_ids" in inputNames
        val firstKvInfo = pastNames.firstOrNull()?.let { ortSession.inputInfo[it]?.info as? TensorInfo }
        val kvType = firstKvInfo?.type ?: OnnxJavaType.FLOAT
        val kvHeads = firstKvInfo?.shape?.getOrNull(1)?.takeIf { it > 0L } ?: 8L
        val headDim = firstKvInfo?.shape?.getOrNull(3)?.takeIf { it > 0L } ?: 128L

        val generated = ArrayList<Long>(maxNewTokens)
        var currentKv = HashMap<String, OnnxTensor>()
        var totalSeqLen = promptIds.size.toLong()
        var currentIds = promptIds

        // Track empty initial KV tensors so they are closed after prefill.
        val initialEmpties = ArrayList<OnnxTensor>(pastNames.size)
        for (pName in pastNames) {
            val emptyShape = longArrayOf(1L, kvHeads, 0L, headDim)
            val emptyT = if (kvType == OnnxJavaType.FLOAT16) {
                OnnxTensor.createTensor(env, ShortBuffer.allocate(0), emptyShape, OnnxJavaType.FLOAT16)
            } else {
                OnnxTensor.createTensor(env, FloatBuffer.allocate(0), emptyShape)
            }
            initialEmpties += emptyT
            currentKv[pName] = emptyT
        }

        // Map output `present.X.{key,value}` -> input `past_key_values.X.{key,value}`
        val presentOutputPairs = ortSession.outputNames
            .filter { it.startsWith("present.") }
            .map { outName -> outName to outName.replaceFirst("present.", "past_key_values.") }

        var lastResult: ai.onnxruntime.OrtSession.Result? = null
        try {
            for (step in 0 until maxNewTokens) {
                val seqLen = currentIds.size.toLong()
                val maskArr = LongArray(totalSeqLen.toInt()) { 1L }
                val idsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(currentIds), longArrayOf(1L, seqLen))
                val maskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(maskArr), longArrayOf(1L, totalSeqLen))
                val posTensor = if (hasPositionIds) {
                    val startPos = totalSeqLen - seqLen
                    val posArr = LongArray(seqLen.toInt()) { startPos + it }
                    OnnxTensor.createTensor(env, LongBuffer.wrap(posArr), longArrayOf(1L, seqLen))
                } else null

                val feeds = HashMap<String, OnnxTensor>(currentKv.size + 3)
                feeds["input_ids"] = idsTensor
                feeds["attention_mask"] = maskTensor
                if (posTensor != null) feeds["position_ids"] = posTensor
                feeds.putAll(currentKv)

                val prevResult = lastResult
                val result = try {
                    ortSession.run(feeds, runOpts)
                } finally {
                    idsTensor.close()
                    maskTensor.close()
                    posTensor?.close()
                }
                // Close previous step's result (which owns the old KV cache tensors) now that new ones are produced.
                if (step == 0) {
                    for (t in initialEmpties) runCatching { t.close() }
                    initialEmpties.clear()
                } else {
                    prevResult?.close()
                }
                lastResult = result

                val logitsVal: OnnxValue = result.get("logits").orElseGet { result[0] }
                val nextId = argmaxLastLogit(logitsVal as OnnxTensor)
                if (nextId == QWEN_EOS_IM_END || nextId == QWEN_EOS_ENDOFTEXT) break
                generated += nextId

                // Wire present.* outputs directly as next step's past_key_values.*
                val nextKv = HashMap<String, OnnxTensor>(presentOutputPairs.size)
                for ((outName, inName) in presentOutputPairs) {
                    val t = result.get(outName).orElse(null) as? OnnxTensor ?: continue
                    nextKv[inName] = t
                }
                currentKv = nextKv
                currentIds = longArrayOf(nextId)
                totalSeqLen += 1L
            }
        } finally {
            for (t in initialEmpties) runCatching { t.close() }
            lastResult?.close()
        }
        tok.decode(generated, skipSpecialTokens = true).trim()
    }

    private fun argmaxLastLogit(logitsTensor: OnnxTensor): Long {
        val info = logitsTensor.info
        val shape = info.shape // [1, seqLen, vocab]
        val seqLen = shape[1].toInt()
        val vocabSize = shape[2].toInt()
        val lastOffset = (seqLen - 1) * vocabSize
        return when (info.type) {
            OnnxJavaType.FLOAT16 -> {
                val buf = logitsTensor.shortBuffer
                var bestIdx = 0
                var bestVal = Float.NEGATIVE_INFINITY
                for (i in 0 until vocabSize) {
                    val v = fp16ToFloat(buf.get(lastOffset + i))
                    if (v > bestVal) {
                        bestVal = v
                        bestIdx = i
                    }
                }
                bestIdx.toLong()
            }
            else -> {
                val buf = logitsTensor.floatBuffer
                var bestIdx = 0
                var bestVal = Float.NEGATIVE_INFINITY
                for (i in 0 until vocabSize) {
                    val v = buf.get(lastOffset + i)
                    if (v > bestVal) {
                        bestVal = v
                        bestIdx = i
                    }
                }
                bestIdx.toLong()
            }
        }
    }

    private fun fp16ToFloat(h: Short): Float {
        val bits = h.toInt() and 0xFFFF
        val sign = (bits and 0x8000) shl 16
        val exp = (bits ushr 10) and 0x1F
        val mant = bits and 0x03FF
        return when {
            exp == 0 -> {
                if (mant == 0) java.lang.Float.intBitsToFloat(sign)
                else {
                    var m = mant
                    var e = 0
                    while ((m and 0x0400) == 0) {
                        m = m shl 1
                        e--
                    }
                    m = m and 0x03FF
                    java.lang.Float.intBitsToFloat(sign or ((127 - 15 + 1 + e) shl 23) or (m shl 13))
                }
            }
            exp == 31 -> java.lang.Float.intBitsToFloat(sign or 0x7F800000 or (mant shl 13))
            else -> java.lang.Float.intBitsToFloat(sign or ((exp + 127 - 15) shl 23) or (mant shl 13))
        }
    }

    private fun ensureTokenizer(): Qwen3BpeTokenizer {
        tokenizer?.let { return it }
        val file = modelManager.resolveFile(ComicTranslationPackKind.MT_LITE, "qwen3_tokenizer.json")
            ?: throw IllegalStateException("Qwen3 tokenizer is not installed")
        return Qwen3BpeTokenizer.loadFromTokenizerJson(file).also { tokenizer = it }
    }

    override fun close() {
        session.close()
        tokenizer = null
    }
}

/**
 * Extracts all complete leading UTF-8 codepoint bytes from [buf], leaving any trailing incomplete
 * multi-byte sequence inside [buf] for the next token.
 */
internal fun flushCompleteUtf8(buf: ByteArrayOutputStream): String {
    val bytes = buf.toByteArray()
    if (bytes.isEmpty()) return ""
    var completeLen = bytes.size
    // Walk backwards at most 3 bytes to check if the tail starts an incomplete UTF-8 sequence.
    val checkStart = (bytes.size - 3).coerceAtLeast(0)
    var i = bytes.size - 1
    while (i >= checkStart) {
        val b = bytes[i].toInt() and 0xFF
        if ((b and 0x80) == 0) {
            // ASCII byte: everything up to here is complete.
            break
        }
        if ((b and 0xC0) == 0xC0) {
            // Leading byte of multi-byte sequence.
            val expectedLen = when {
                (b and 0xF8) == 0xF0 -> 4
                (b and 0xF0) == 0xE0 -> 3
                (b and 0xE0) == 0xC0 -> 2
                else -> 1
            }
            val avail = bytes.size - i
            if (avail < expectedLen) {
                completeLen = i
            }
            break
        }
        i--
    }
    if (completeLen <= 0) return ""
    val out = String(bytes, 0, completeLen, Charsets.UTF_8)
    buf.reset()
    if (completeLen < bytes.size) {
        buf.write(bytes, completeLen, bytes.size - completeLen)
    }
    return out
}

private val TAGGED_LINE_REGEX = Regex("""^\s*(r\d+)\s*[:：]\s*(.+?)\s*$""")

/**
 * Parses `ID: translation` lines emitted by Qwen3 (ignoring optional `<think>...</think>` blocks
 * or markdown code fences). Only keeps IDs present in [expectedIds].
 */
fun parseTaggedTranslations(
    rawOutput: String,
    expectedIds: Set<String>,
): List<LlmTranslationOutputItem> {
    val cleaned = rawOutput
        .replace(Regex("(?s)<think>.*?</think>"), "")
        .replace(Regex("```[a-zA-Z]*"), "")
        .replace("```", "")
    val byId = LinkedHashMap<String, LlmTranslationOutputItem>()
    for (line in cleaned.lines()) {
        val m = TAGGED_LINE_REGEX.matchEntire(line) ?: continue
        val id = m.groupValues[1]
        if (id !in expectedIds || id in byId) continue
        val tr = m.groupValues[2].trim().trim('"').trim()
        if (tr.isNotEmpty()) {
            byId[id] = LlmTranslationOutputItem(id = id, translation = tr)
        }
    }
    return byId.values.toList()
}
