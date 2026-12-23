package com.melanoxy.noteelus.data.search.semantic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Pure-Kotlin Hugging Face `tokenizer.json` BPE tokenizer for Gemma 4 / EmbeddingGemma 2:
 * - Splits on `added_tokens` (`special == true`) literally before normalization.
 * - Normalizer: replaces ASCII space `' '` with `'▁'` (`\u2581`).
 * - BPE merges with rank priority and `byte_fallback` (`<0xNN>`), `fuse_unk = true`.
 * - Wraps text sequences with `<bos>` (id 2) and `<eos>` (id 1).
 */
class Gemma4BpeTokenizer private constructor(
    private val vocab: HashMap<String, Int>,
    private val mergeRanks: HashMap<Long, Int>,
    private val specialTokens: List<Pair<String, Int>>,
    private val byteTokens: IntArray,
    val bosId: Int,
    val eosId: Int,
    val padId: Int,
    val unkId: Int,
) {
    private val specialRegex: Regex? = if (specialTokens.isEmpty()) null else {
        specialTokens
            .sortedByDescending { it.first.length }
            .joinToString("|") { Regex.escape(it.first) }
            .let { Regex(it) }
    }
    private val specialMap: Map<String, Int> = specialTokens.toMap()

    fun encode(
        text: String,
        addBos: Boolean = true,
        addEos: Boolean = true,
        maxLength: Int = DEFAULT_MAX_TOKENS,
    ): LongArray {
        val ids = ArrayList<Int>(minOf(maxLength, text.length / 2 + 8))
        if (addBos) ids += bosId

        val maxBody = (maxLength - (if (addBos) 1 else 0) - (if (addEos) 1 else 0)).coerceAtLeast(0)
        if (text.isNotEmpty() && maxBody > 0) {
            if (specialRegex == null) {
                encodeNormalizedSegment(text, ids, maxBody)
            } else {
                var cursor = 0
                for (match in specialRegex.findAll(text)) {
                    if (ids.size - (if (addBos) 1 else 0) >= maxBody) break
                    if (match.range.first > cursor) {
                        encodeNormalizedSegment(text.substring(cursor, match.range.first), ids, maxBody - (ids.size - (if (addBos) 1 else 0)))
                    }
                    if (ids.size - (if (addBos) 1 else 0) < maxBody) {
                        specialMap[match.value]?.let { ids += it }
                    }
                    cursor = match.range.last + 1
                }
                if (cursor < text.length && ids.size - (if (addBos) 1 else 0) < maxBody) {
                    encodeNormalizedSegment(text.substring(cursor), ids, maxBody - (ids.size - (if (addBos) 1 else 0)))
                }
            }
        }

        if (addEos) ids += eosId
        return LongArray(ids.size) { ids[it].toLong() }
    }

    fun encodeImagePlaceholder(numSoftTokens: Int): LongArray {
        val count = numSoftTokens.coerceAtLeast(1)
        val out = LongArray(4 + count)
        var idx = 0
        out[idx++] = bosId.toLong()
        out[idx++] = BOI_TOKEN_ID
        repeat(count) { out[idx++] = IMAGE_TOKEN_ID }
        out[idx++] = EOI_TOKEN_ID
        out[idx] = eosId.toLong()
        return out
    }

    /**
     * Wraps image soft-token placeholders with EmbeddingGemma 2's asymmetric document prompt
     * (`title: <title|none> | text: <|image>...<image|>`), improving image-to-query retrieval margin.
     */
    fun encodeImageDocument(numSoftTokens: Int, title: String? = null): LongArray {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: "none"
        val prefixIds = encode(
            text = "title: $cleanTitle | text: ",
            addBos = false,
            addEos = false,
            maxLength = 64,
        )
        val count = numSoftTokens.coerceAtLeast(1)
        val out = LongArray(4 + prefixIds.size + count)
        var idx = 0
        out[idx++] = bosId.toLong()
        prefixIds.copyInto(out, idx)
        idx += prefixIds.size
        out[idx++] = BOI_TOKEN_ID
        repeat(count) { out[idx++] = IMAGE_TOKEN_ID }
        out[idx++] = EOI_TOKEN_ID
        out[idx] = eosId.toLong()
        return out
    }

    fun encodeVideoPlaceholders(frameCount: Int, softTokensPerFrame: Int): LongArray {
        val frames = frameCount.coerceAtLeast(1)
        val perFrame = softTokensPerFrame.coerceAtLeast(1)
        val blockLen = 2 + perFrame
        val out = LongArray(2 + frames * blockLen)
        var idx = 0
        out[idx++] = bosId.toLong()
        repeat(frames) {
            out[idx++] = BOI_TOKEN_ID
            repeat(perFrame) { out[idx++] = VIDEO_TOKEN_ID }
            out[idx++] = EOI_TOKEN_ID
        }
        out[idx] = eosId.toLong()
        return out
    }

    /**
     * Wraps video frame placeholders with EmbeddingGemma 2's asymmetric document prompt
     * (`title: <title|none> | text: <|image><|video|>...<image|>`).
     */
    fun encodeVideoDocument(frameCount: Int, softTokensPerFrame: Int, title: String? = null): LongArray {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: "none"
        val prefixIds = encode(
            text = "title: $cleanTitle | text: ",
            addBos = false,
            addEos = false,
            maxLength = 64,
        )
        val frames = frameCount.coerceAtLeast(1)
        val perFrame = softTokensPerFrame.coerceAtLeast(1)
        val blockLen = 2 + perFrame
        val out = LongArray(2 + prefixIds.size + frames * blockLen)
        var idx = 0
        out[idx++] = bosId.toLong()
        prefixIds.copyInto(out, idx)
        idx += prefixIds.size
        repeat(frames) {
            out[idx++] = BOI_TOKEN_ID
            repeat(perFrame) { out[idx++] = VIDEO_TOKEN_ID }
            out[idx++] = EOI_TOKEN_ID
        }
        out[idx] = eosId.toLong()
        return out
    }

    fun encodeAudioPlaceholder(numSoftTokens: Int): LongArray {
        val count = numSoftTokens.coerceAtLeast(1)
        val out = LongArray(4 + count)
        var idx = 0
        out[idx++] = bosId.toLong()
        out[idx++] = BOA_TOKEN_ID
        repeat(count) { out[idx++] = AUDIO_TOKEN_ID }
        out[idx++] = EOA_TOKEN_ID
        out[idx] = eosId.toLong()
        return out
    }

    /**
     * Wraps audio soft-token placeholders with EmbeddingGemma 2's asymmetric document prompt
     * (`title: <title|none> | text: <|audio><|audio|>...<audio|>`).
     */
    fun encodeAudioDocument(numSoftTokens: Int, title: String? = null): LongArray {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: "none"
        val prefixIds = encode(
            text = "title: $cleanTitle | text: ",
            addBos = false,
            addEos = false,
            maxLength = 64,
        )
        val count = numSoftTokens.coerceAtLeast(1)
        val out = LongArray(4 + prefixIds.size + count)
        var idx = 0
        out[idx++] = bosId.toLong()
        prefixIds.copyInto(out, idx)
        idx += prefixIds.size
        out[idx++] = BOA_TOKEN_ID
        repeat(count) { out[idx++] = AUDIO_TOKEN_ID }
        out[idx++] = EOA_TOKEN_ID
        out[idx] = eosId.toLong()
        return out
    }

    private fun encodeNormalizedSegment(segment: String, out: MutableList<Int>, budget: Int) {
        if (segment.isEmpty() || budget <= 0) return
        val normalized = segment.replace(' ', '\u2581')
        val limit = out.size + budget
        var start = 0
        while (start < normalized.length && out.size < limit) {
            val nextBoundary = normalized.indexOf('\u2581', start + 1)
            val end = if (nextBoundary < 0) normalized.length else nextBoundary
            val piece = normalized.substring(start, end)
            if (piece.isEmpty()) break
            bpeEncodePiece(piece, out, limit - out.size)
            start = end
        }
    }

    private fun bpeEncodePiece(piece: String, out: MutableList<Int>, remainingBudget: Int) {
        if (piece.isEmpty() || remainingBudget <= 0) return
        var left = remainingBudget
        // Fast path: whole piece in vocab
        vocab[piece]?.let { directId ->
            out += directId
            return
        }

        val tokens = ArrayList<String>(piece.length)
        var i = 0
        while (i < piece.length) {
            val cp = piece.codePointAt(i)
            val chStr = String(Character.toChars(cp))
            if (vocab.containsKey(chStr)) {
                tokens += chStr
            } else {
                // Byte fallback for unknown codepoint
                val utf8 = chStr.encodeToByteArray()
                for (b in utf8) {
                    tokens += byteHexToken(b.toInt() and 0xFF)
                }
            }
            i += Character.charCount(cp)
        }

        if (tokens.size > 1) {
            while (tokens.size > 1) {
                var bestRank = Int.MAX_VALUE
                var bestIdx = -1
                for (idx in 0 until tokens.size - 1) {
                    val leftId = vocab[tokens[idx]] ?: continue
                    val rightId = vocab[tokens[idx + 1]] ?: continue
                    val rank = mergeRanks[packPair(leftId, rightId)] ?: continue
                    if (rank < bestRank) {
                        bestRank = rank
                        bestIdx = idx
                    }
                }
                if (bestIdx < 0) break
                val merged = tokens[bestIdx] + tokens[bestIdx + 1]
                if (!vocab.containsKey(merged)) break
                tokens[bestIdx] = merged
                tokens.removeAt(bestIdx + 1)
            }
        }

        var lastWasUnk = false
        for (tok in tokens) {
            if (left <= 0) break
            val id = vocab[tok]
            if (id != null) {
                out += id
                left--
                lastWasUnk = false
            } else {
                val bytes = tok.encodeToByteArray()
                var emittedByte = false
                for (b in bytes) {
                    if (left <= 0) break
                    val bid = byteTokens[b.toInt() and 0xFF]
                    if (bid >= 0) {
                        out += bid
                        left--
                        emittedByte = true
                        lastWasUnk = false
                    }
                }
                if (!emittedByte && !lastWasUnk && left > 0) {
                    out += unkId
                    left--
                    lastWasUnk = true
                }
            }
        }
    }

    companion object {
        const val DEFAULT_MAX_TOKENS = 2048
        const val MAX_CONTEXT_TOKENS = 8192

        const val PAD_TOKEN_ID = 0L
        const val EOS_TOKEN_ID = 1L
        const val BOS_TOKEN_ID = 2L
        const val BOI_TOKEN_ID = 255999L
        const val BOA_TOKEN_ID = 256000L
        const val IMAGE_TOKEN_ID = 258880L
        const val AUDIO_TOKEN_ID = 258881L
        const val EOI_TOKEN_ID = 258882L
        const val EOA_TOKEN_ID = 258883L
        const val VIDEO_TOKEN_ID = 258884L

        private const val CACHE_MAGIC = 0x4E425431 // "NBT1"
        private const val CACHE_FORMAT_VERSION = 1

        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Loads `tokenizer.json`, accelerating cold starts via a compact binary cache (`tokenizer.nbt`)
         * keyed on the source file's size and last-modified timestamp (avoiding re-parsing 32 MB JSON).
         */
        fun fromFile(file: File): Gemma4BpeTokenizer {
            val cacheFile = File(file.parentFile ?: file.absoluteFile.parentFile, "${file.name}.nbt")
            val srcSize = file.length()
            val srcMtime = file.lastModified()
            if (cacheFile.isFile) {
                readBinaryCache(cacheFile, srcSize, srcMtime)?.let { return it }
            }
            val parsed = fromJsonString(file.readText(Charsets.UTF_8))
            runCatching { writeBinaryCache(cacheFile, parsed, srcSize, srcMtime) }
            return parsed
        }

        private fun readBinaryCache(cacheFile: File, expectedSize: Long, expectedMtime: Long): Gemma4BpeTokenizer? =
            runCatching {
                DataInputStream(BufferedInputStream(cacheFile.inputStream(), 65_536)).use { inp ->
                    if (inp.readInt() != CACHE_MAGIC) return@runCatching null
                    if (inp.readInt() != CACHE_FORMAT_VERSION) return@runCatching null
                    if (inp.readLong() != expectedSize || inp.readLong() != expectedMtime) return@runCatching null
                    val bosId = inp.readInt()
                    val eosId = inp.readInt()
                    val padId = inp.readInt()
                    val unkId = inp.readInt()

                    val vocabCount = inp.readInt()
                    if (vocabCount !in 1..2_000_000) return@runCatching null
                    val vocab = HashMap<String, Int>((vocabCount * 4) / 3 + 16)
                    repeat(vocabCount) {
                        val len = inp.readUnsignedShort()
                        val bytes = ByteArray(len)
                        inp.readFully(bytes)
                        val token = String(bytes, Charsets.UTF_8)
                        val id = inp.readInt()
                        vocab[token] = id
                    }

                    val mergeCount = inp.readInt()
                    if (mergeCount !in 0..5_000_000) return@runCatching null
                    val mergeRanks = HashMap<Long, Int>((mergeCount * 4) / 3 + 16)
                    repeat(mergeCount) {
                        val pair = inp.readLong()
                        val rank = inp.readInt()
                        mergeRanks[pair] = rank
                    }

                    val specialCount = inp.readInt()
                    if (specialCount !in 0..100_000) return@runCatching null
                    val specials = ArrayList<Pair<String, Int>>(specialCount)
                    repeat(specialCount) {
                        val len = inp.readUnsignedShort()
                        val bytes = ByteArray(len)
                        inp.readFully(bytes)
                        val tok = String(bytes, Charsets.UTF_8)
                        val id = inp.readInt()
                        specials += tok to id
                    }

                    val byteTokens = IntArray(256) { inp.readInt() }
                    Gemma4BpeTokenizer(
                        vocab = vocab,
                        mergeRanks = mergeRanks,
                        specialTokens = specials,
                        byteTokens = byteTokens,
                        bosId = bosId,
                        eosId = eosId,
                        padId = padId,
                        unkId = unkId,
                    )
                }
            }.getOrNull()

        private fun writeBinaryCache(
            cacheFile: File,
            tok: Gemma4BpeTokenizer,
            srcSize: Long,
            srcMtime: Long,
        ) {
            val parent = cacheFile.parentFile ?: return
            val tmp = File(parent, "${cacheFile.name}.tmp")
            DataOutputStream(BufferedOutputStream(tmp.outputStream(), 65_536)).use { out ->
                out.writeInt(CACHE_MAGIC)
                out.writeInt(CACHE_FORMAT_VERSION)
                out.writeLong(srcSize)
                out.writeLong(srcMtime)
                out.writeInt(tok.bosId)
                out.writeInt(tok.eosId)
                out.writeInt(tok.padId)
                out.writeInt(tok.unkId)

                out.writeInt(tok.vocab.size)
                for ((token, id) in tok.vocab) {
                    val bytes = token.toByteArray(Charsets.UTF_8)
                    out.writeShort(bytes.size)
                    out.write(bytes)
                    out.writeInt(id)
                }

                out.writeInt(tok.mergeRanks.size)
                for ((pair, rank) in tok.mergeRanks) {
                    out.writeLong(pair)
                    out.writeInt(rank)
                }

                out.writeInt(tok.specialTokens.size)
                for ((token, id) in tok.specialTokens) {
                    val bytes = token.toByteArray(Charsets.UTF_8)
                    out.writeShort(bytes.size)
                    out.write(bytes)
                    out.writeInt(id)
                }

                for (bid in tok.byteTokens) {
                    out.writeInt(bid)
                }
            }
            try {
                Files.move(tmp.toPath(), cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }

        fun fromJsonString(rawJson: String): Gemma4BpeTokenizer {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val model = root["model"]?.jsonObject ?: error("tokenizer.json missing 'model'")
            val vocabObj = model["vocab"]?.jsonObject ?: error("tokenizer.json missing 'model.vocab'")
            val mergesArr = model["merges"]?.jsonArray ?: JsonArray(emptyList())

            val vocab = HashMap<String, Int>(vocabObj.size * 2)
            for ((token, el) in vocabObj.entries) {
                val id = el.jsonPrimitive.intOrNull ?: continue
                vocab[token] = id
            }

            val specialTokens = mutableListOf<Pair<String, Int>>()
            val addedArr = root["added_tokens"]?.jsonArray
            if (addedArr != null) {
                for (el in addedArr) {
                    val obj = el as? JsonObject ?: continue
                    val content = obj["content"]?.jsonPrimitive?.content ?: continue
                    val id = obj["id"]?.jsonPrimitive?.intOrNull ?: vocab[content] ?: continue
                    vocab.putIfAbsent(content, id)
                    if (obj["special"]?.jsonPrimitive?.booleanOrNull == true) {
                        specialTokens += content to id
                    }
                }
            }

            val mergeRanks = HashMap<Long, Int>(mergesArr.size * 2)
            mergesArr.forEachIndexed { rank, el ->
                val (a, b) = when (el) {
                    is JsonArray -> {
                        if (el.size < 2) return@forEachIndexed
                        el[0].jsonPrimitive.content to el[1].jsonPrimitive.content
                    }
                    else -> {
                        val parts = el.jsonPrimitive.content.split(' ', limit = 2)
                        if (parts.size < 2) return@forEachIndexed
                        parts[0] to parts[1]
                    }
                }
                val idA = vocab[a] ?: return@forEachIndexed
                val idB = vocab[b] ?: return@forEachIndexed
                mergeRanks.putIfAbsent(packPair(idA, idB), rank)
            }

            val byteTokens = IntArray(256) { byteVal ->
                vocab[byteHexToken(byteVal)] ?: -1
            }

            return Gemma4BpeTokenizer(
                vocab = vocab,
                mergeRanks = mergeRanks,
                specialTokens = specialTokens,
                byteTokens = byteTokens,
                bosId = vocab["<bos>"] ?: BOS_TOKEN_ID.toInt(),
                eosId = vocab["<eos>"] ?: EOS_TOKEN_ID.toInt(),
                padId = vocab["<pad>"] ?: PAD_TOKEN_ID.toInt(),
                unkId = vocab["<unk>"] ?: 3,
            )
        }

        private fun packPair(leftId: Int, rightId: Int): Long =
            (leftId.toLong() shl 32) or (rightId.toLong() and 0xFFFF_FFFFL)

        private fun byteHexToken(unsignedByte: Int): String =
            "<0x%02X>".format(unsignedByte and 0xFF)
    }
}
