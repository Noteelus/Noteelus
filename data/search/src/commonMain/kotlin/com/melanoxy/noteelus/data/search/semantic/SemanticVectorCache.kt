package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.database.dao.SemanticVectorDao
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_SERIES
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_TAXONOMY
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

data class CachedSemanticVector(
    val itemKey: String,
    val ownerKind: String,
    val ownerUuid: String,
    val containerUuid: String?,
    val spaceUuid: String?,
    val modality: SemanticModality,
    val snippet: String?,
    val lineNumber: Int?,
    val vectorBytes: ByteArray,
)

/**
 * Compact in-memory cache of decoded/decrypted 256D `int8` semantic vectors (~260 bytes/vector).
 *
 * Eliminates repeated SQLite `SELECT *` scans and per-keystroke AES-256-GCM decryptions while
 * enforcing strict privacy invariants:
 * - Zeroes and evicts sealed container vectors immediately whenever a container locks, keys swap,
 *   or `AppLock` engages.
 * - Automatically invalidates whenever the backing model version or caller invalidation token changes.
 */
class SemanticVectorMemoryCache(
    private val vectorDao: SemanticVectorDao,
    private val vault: ContainerVault?,
    private val appLock: AppLock? = null,
) {
    private data class CorpusCacheKey(
        val modelVersion: String?,
        val modality: SemanticModality,
    )

    private val mutex = Mutex()

    private var cachedModelId: String? = null
    private var cachedModelVersion: String? = null
    private var cachedOpenContainers: Set<String> = emptySet()
    private var cachedKeySwaps: Int = -1
    private var cachedGeneration: Long = -1L
    private var entries: List<CachedSemanticVector> = emptyList()
    private var cachedModelComicEntries: List<ComicVectorEntry> = emptyList()

    private var cachedAllComicGeneration: Long = -1L
    private var allComicEntries: List<ComicVectorEntry> = emptyList()

    private var cachedCorpusGeneration: Long = -1L
    @Volatile
    private var comicCorpora: Map<CorpusCacheKey, ComicSimilarityCorpus> = emptyMap()

    private var cachedTaxonomyGeneration: Long = -1L
    private var cachedTaxonomyModelVersion: String? = null
    private var cachedGenreAnchors: Map<String, FloatArray> = emptyMap()
    private var cachedVisualAnchors: Map<String, FloatArray> = emptyMap()

    @OptIn(ExperimentalAtomicApi::class)
    private val generation = AtomicLong(0L)

    @OptIn(ExperimentalAtomicApi::class)
    fun invalidate() {
        generation.incrementAndFetch()
        comicCorpora = emptyMap()
    }

    suspend fun clearAndZero() {
        mutex.withLock {
            clearLocked()
        }
    }

    /**
     * Evicts any cached vectors belonging to containers that are no longer open in [vault], or
     * clears the entire cache if [appLock] is locked.
     */
    suspend fun purgeLockedContainers() {
        mutex.withLock {
            if (appLock?.state?.value?.isLocked == true) {
                clearLocked()
                return
            }
            val openNow = vault?.state?.value?.open.orEmpty()
            val swapsNow = vault?.state?.value?.keySwaps ?: 0
            if (swapsNow != cachedKeySwaps) {
                clearLocked()
                return
            }
            val closed = cachedOpenContainers - openNow
            if (closed.isNotEmpty()) {
                for (entry in entries) {
                    if (entry.containerUuid != null && entry.containerUuid in closed) {
                        entry.vectorBytes.fill(0)
                    }
                }
                entries = entries.filter { it.containerUuid == null || it.containerUuid !in closed }
                cachedOpenContainers = cachedOpenContainers - closed
            }
        }
    }

    suspend fun getLiveForModel(
        modelId: String,
        modelVersion: String,
    ): List<CachedSemanticVector> {
        if (appLock?.state?.value?.isLocked == true) {
            clearAndZero()
            return emptyList()
        }
        return mutex.withLock {
            if (appLock?.state?.value?.isLocked == true) {
                clearLocked()
                return@withLock emptyList()
            }
            getLiveForModelLocked(modelId, modelVersion)
        }
    }

    suspend fun getComicEntries(
        modelId: String = SEMANTIC_MODEL_ID,
        modelVersion: String? = null,
    ): List<ComicVectorEntry> {
        if (appLock?.state?.value?.isLocked == true) {
            clearAndZero()
            return emptyList()
        }
        return mutex.withLock {
            if (appLock?.state?.value?.isLocked == true) {
                clearLocked()
                return@withLock emptyList()
            }
            if (modelVersion != null) {
                getLiveForModelLocked(modelId, modelVersion)
                cachedModelComicEntries
            } else {
                getAllComicEntriesLocked()
            }
        }
    }

    @OptIn(ExperimentalAtomicApi::class)
    suspend fun getComicSimilarityCorpus(
        modelVersion: String? = null,
        modality: SemanticModality,
        modelId: String = SEMANTIC_MODEL_ID,
    ): ComicSimilarityCorpus? {
        if (appLock?.state?.value?.isLocked == true) {
            clearAndZero()
            return null
        }
        return mutex.withLock {
            if (appLock?.state?.value?.isLocked == true) {
                clearLocked()
                return@withLock null
            }
            val genNow = generation.load()
            if (cachedCorpusGeneration != genNow) {
                comicCorpora = emptyMap()
                cachedCorpusGeneration = genNow
            }
            val cacheKey = CorpusCacheKey(modelVersion = modelVersion, modality = modality)
            comicCorpora[cacheKey]?.let { return@withLock it }

            val sourceEntries = if (modelVersion != null) {
                getLiveForModelLocked(modelId, modelVersion)
                cachedModelComicEntries
            } else {
                getAllComicEntriesLocked()
            }
            if (sourceEntries.isEmpty()) return@withLock null
            val corpus = ComicSemanticEngine.buildSimilarityCorpus(sourceEntries, modality)
            if (generation.load() == genNow) {
                comicCorpora = comicCorpora + (cacheKey to corpus)
            }
            corpus
        }
    }

    @OptIn(ExperimentalAtomicApi::class)
    suspend fun getComicTaxonomyAnchors(
        modelVersion: String? = null,
    ): Pair<Map<String, FloatArray>, Map<String, FloatArray>> {
        if (appLock?.state?.value?.isLocked == true) {
            clearAndZero()
            return emptyMap<String, FloatArray>() to emptyMap()
        }
        return mutex.withLock {
            if (appLock?.state?.value?.isLocked == true) {
                clearLocked()
                return@withLock emptyMap<String, FloatArray>() to emptyMap()
            }
            val genNow = generation.load()
            if (cachedTaxonomyGeneration == genNow && cachedTaxonomyModelVersion == modelVersion) {
                return@withLock cachedGenreAnchors to cachedVisualAnchors
            }
            val rows = vectorDao.getLiveByOwnerKind(SEMANTIC_OWNER_COMIC_TAXONOMY)
            val genres = LinkedHashMap<String, FloatArray>()
            val visuals = LinkedHashMap<String, FloatArray>()
            for (row in rows) {
                if (modelVersion != null && row.modelVersion != modelVersion) continue
                val bytes = row.vectorBytes ?: continue
                val vec = runCatching { SemanticVectorCodec.dequantizeInt8(bytes) }.getOrNull() ?: continue
                when (SemanticModality.fromWire(row.modality)) {
                    SemanticModality.TEXT -> genres[row.ownerUuid] = vec
                    SemanticModality.IMAGE -> visuals[row.ownerUuid] = vec
                    else -> Unit
                }
            }
            cachedTaxonomyGeneration = genNow
            cachedTaxonomyModelVersion = modelVersion
            cachedGenreAnchors = genres
            cachedVisualAnchors = visuals
            genres to visuals
        }
    }

    @OptIn(ExperimentalAtomicApi::class)
    private suspend fun getLiveForModelLocked(
        modelId: String,
        modelVersion: String,
    ): List<CachedSemanticVector> {
        val vaultState = vault?.state?.value
        val openNow = vaultState?.open.orEmpty()
        val swapsNow = vaultState?.keySwaps ?: 0
        val genNow = generation.load()

        if (cachedModelId == modelId &&
            cachedModelVersion == modelVersion &&
            cachedOpenContainers == openNow &&
            cachedKeySwaps == swapsNow &&
            cachedGeneration == genNow
        ) {
            return entries
        }

        val versionChanged = cachedModelId != modelId || cachedModelVersion != modelVersion
        clearModelLocked()
        if (versionChanged || cachedCorpusGeneration != genNow) {
            comicCorpora = emptyMap()
            cachedCorpusGeneration = genNow
        }
        val rows = vectorDao.getLiveForModel(modelId, modelVersion)
        val decoded = ArrayList<CachedSemanticVector>(rows.size)
        val comicDecoded = ArrayList<ComicVectorEntry>()
        for (row in rows) {
            decodeRow(row, openNow)?.let { cached ->
                decoded += cached
                if (cached.ownerKind == SEMANTIC_OWNER_COMIC_SERIES) {
                    comicDecoded += ComicVectorEntry(
                        seriesKey = cached.ownerUuid,
                        modality = cached.modality,
                        vectorBytes = cached.vectorBytes,
                    )
                }
            }
        }
        cachedModelId = modelId
        cachedModelVersion = modelVersion
        cachedOpenContainers = openNow
        cachedKeySwaps = swapsNow
        cachedGeneration = genNow
        entries = decoded
        cachedModelComicEntries = comicDecoded
        return decoded
    }

    @OptIn(ExperimentalAtomicApi::class)
    private suspend fun getAllComicEntriesLocked(): List<ComicVectorEntry> {
        val genNow = generation.load()
        if (cachedAllComicGeneration == genNow) {
            return allComicEntries
        }
        val rows = vectorDao.getLiveByOwnerKind(SEMANTIC_OWNER_COMIC_SERIES)
        val decoded = rows.mapNotNull { row ->
            val bytes = row.vectorBytes ?: return@mapNotNull null
            val modality = SemanticModality.fromWire(row.modality) ?: SemanticModality.TEXT
            ComicVectorEntry(
                seriesKey = row.ownerUuid,
                modality = modality,
                vectorBytes = bytes,
            )
        }
        allComicEntries = decoded
        cachedAllComicGeneration = genNow
        return decoded
    }

    private suspend fun decodeRow(
        row: SemanticVectorEntity,
        openContainers: Set<String>,
    ): CachedSemanticVector? {
        if (row.containerUuid == null) {
            val vec = row.vectorBytes ?: return null
            val mod = SemanticModality.fromWire(row.modality) ?: SemanticModality.TEXT
            return CachedSemanticVector(
                itemKey = row.itemKey,
                ownerKind = row.ownerKind,
                ownerUuid = row.ownerUuid,
                containerUuid = null,
                spaceUuid = row.spaceUuid,
                modality = mod,
                snippet = row.snippet,
                lineNumber = row.lineNumber,
                vectorBytes = vec,
            )
        }
        val rowContainerUuid = row.containerUuid ?: return null
        if (rowContainerUuid !in openContainers) return null
        val vaultRef = vault ?: return null
        if (!vaultRef.isOpen(rowContainerUuid)) return null
        val sealed = row.sealedPayload ?: return null
        val plain = vaultRef.openSemanticPiece(
            containerUuid = rowContainerUuid,
            itemUuid = SemanticVectorCodec.semanticPieceUuid(row.itemKey),
            sealed = sealed,
        ) ?: return null
        return try {
            val payload = SemanticVectorCodec.decodeSealedPayload(plain) ?: return null
            CachedSemanticVector(
                itemKey = row.itemKey,
                ownerKind = row.ownerKind,
                ownerUuid = row.ownerUuid,
                containerUuid = row.containerUuid,
                spaceUuid = null,
                modality = payload.modality,
                snippet = payload.snippet,
                lineNumber = payload.lineNumber,
                vectorBytes = payload.vectorBytes.copyOf(),
            )
        } finally {
            plain.fill(0)
        }
    }

    private fun clearModelLocked() {
        for (entry in entries) {
            if (entry.containerUuid != null) {
                entry.vectorBytes.fill(0)
            }
        }
        entries = emptyList()
        cachedModelComicEntries = emptyList()
        cachedModelId = null
        cachedModelVersion = null
        cachedOpenContainers = emptySet()
        cachedKeySwaps = -1
        cachedGeneration = -1L
    }

    private fun clearLocked() {
        clearModelLocked()
        allComicEntries = emptyList()
        cachedAllComicGeneration = -1L
        comicCorpora = emptyMap()
        cachedCorpusGeneration = -1L
        cachedTaxonomyGeneration = -1L
        cachedTaxonomyModelVersion = null
        cachedGenreAnchors = emptyMap()
        cachedVisualAnchors = emptyMap()
    }
}
