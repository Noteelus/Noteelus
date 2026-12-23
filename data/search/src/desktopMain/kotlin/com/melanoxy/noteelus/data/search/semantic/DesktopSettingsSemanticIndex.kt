package com.melanoxy.noteelus.data.search.semantic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

private const val SETTINGS_INDEX_MAGIC = 0x4E534931 // "NSI1"
private const val SETTINGS_INDEX_FORMAT_VERSION = 1

/**
 * Disk-backed cache of pre-computed quantized 256D embeddings for Noteelus Settings entries.
 * Persists at `semantic-models/settings-index.bin` keyed by `(modelVersion, cacheFingerprint)` so
 * re-opening Settings never re-embeds unchanged labels/strings.
 */
class DesktopSettingsSemanticIndex(
    private val cacheFile: File,
    private val embedDocument: suspend (String) -> FloatArray,
    private val embedQuery: suspend (String) -> FloatArray,
) {
    private val mutex = Mutex()

    private var cachedModelVersion: String? = null
    private var cachedFingerprint: String? = null
    private var cachedVectors: Map<String, ByteArray> = emptyMap()

    suspend fun ensurePrepared(
        modelVersion: String,
        cacheFingerprint: String,
        documents: List<Pair<String, String>>,
    ): Map<String, ByteArray> = mutex.withLock {
        if (documents.isEmpty()) return@withLock emptyMap()
        if (cachedModelVersion == modelVersion &&
            cachedFingerprint == cacheFingerprint &&
            cachedVectors.isNotEmpty()
        ) {
            return@withLock cachedVectors
        }

        val disk = withContext(Dispatchers.IO) { readFromDisk(modelVersion, cacheFingerprint) }
        if (disk != null && disk.size == documents.size) {
            cachedModelVersion = modelVersion
            cachedFingerprint = cacheFingerprint
            cachedVectors = disk
            return@withLock disk
        }

        val fresh = LinkedHashMap<String, ByteArray>(documents.size)
        for ((id, text) in documents) {
            val raw = runCatching { embedDocument(text) }.getOrNull() ?: continue
            val norm = runCatching { SemanticVectorCodec.truncateAndNormalize(raw, SEMANTIC_DEFAULT_DIMS) }.getOrNull() ?: continue
            fresh[id] = SemanticVectorCodec.quantizeInt8(norm)
        }
        if (fresh.isNotEmpty()) {
            cachedModelVersion = modelVersion
            cachedFingerprint = cacheFingerprint
            cachedVectors = fresh
            withContext(Dispatchers.IO) {
                writeToDisk(modelVersion, cacheFingerprint, fresh)
            }
        }
        fresh
    }

    suspend fun search(
        query: String,
        modelVersion: String,
        cacheFingerprint: String,
        documents: List<Pair<String, String>>,
    ): Map<String, Float> {
        val trimmed = query.trim()
        if (trimmed.length < 2 || documents.isEmpty()) return emptyMap()
        val vectors = ensurePrepared(modelVersion, cacheFingerprint, documents)
        if (vectors.isEmpty()) return emptyMap()

        val rawQuery = runCatching { embedQuery(trimmed) }.getOrNull() ?: return emptyMap()
        val queryUnit = runCatching { SemanticVectorCodec.truncateAndNormalize(rawQuery, SEMANTIC_DEFAULT_DIMS) }.getOrNull()
            ?: return emptyMap()

        val allScores = HashMap<String, Float>(vectors.size)
        for ((id, bytes) in vectors) {
            allScores[id] = SemanticVectorCodec.dotProductQuantized(queryUnit, bytes)
        }
        val cutoff = SemanticRanking.adaptiveSearchCutoff(
            allCandidateScores = allScores.values,
            baseFloor = 0.64f,
            strongFloor = 0.68f,
        )
        val scores = HashMap<String, Float>()
        for ((id, sim) in allScores) {
            if (sim >= cutoff) scores[id] = sim
        }
        return scores
    }

    private fun readFromDisk(expectedModelVersion: String, expectedFingerprint: String): Map<String, ByteArray>? {
        if (!cacheFile.isFile) return null
        return runCatching {
            DataInputStream(BufferedInputStream(cacheFile.inputStream())).use { inp ->
                if (inp.readInt() != SETTINGS_INDEX_MAGIC) return@runCatching null
                if (inp.readInt() != SETTINGS_INDEX_FORMAT_VERSION) return@runCatching null
                val ver = inp.readUTF()
                val fp = inp.readUTF()
                if (ver != expectedModelVersion || fp != expectedFingerprint) return@runCatching null
                val count = inp.readInt()
                if (count < 0 || count > 2000) return@runCatching null
                val map = LinkedHashMap<String, ByteArray>(count)
                repeat(count) {
                    val id = inp.readUTF()
                    val len = inp.readInt()
                    if (len !in 5..4096) return@runCatching null
                    val vec = ByteArray(len)
                    inp.readFully(vec)
                    map[id] = vec
                }
                map
            }
        }.getOrNull()
    }

    private fun writeToDisk(modelVersion: String, cacheFingerprint: String, vectors: Map<String, ByteArray>) {
        runCatching {
            cacheFile.parentFile?.mkdirs()
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            DataOutputStream(BufferedOutputStream(tmp.outputStream())).use { out ->
                out.writeInt(SETTINGS_INDEX_MAGIC)
                out.writeInt(SETTINGS_INDEX_FORMAT_VERSION)
                out.writeUTF(modelVersion)
                out.writeUTF(cacheFingerprint)
                out.writeInt(vectors.size)
                for ((id, vec) in vectors) {
                    out.writeUTF(id)
                    out.writeInt(vec.size)
                    out.write(vec)
                }
            }
            if (cacheFile.exists()) cacheFile.delete()
            tmp.renameTo(cacheFile)
        }
    }
}
