package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.database.dao.SemanticVectorDao
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    private val mutex = Mutex()

    private var cachedModelId: String? = null
    private var cachedModelVersion: String? = null
    private var cachedOpenContainers: Set<String> = emptySet()
    private var cachedKeySwaps: Int = -1
    private var cachedGeneration: Long = -1L
    private var entries: List<CachedSemanticVector> = emptyList()

    @kotlin.concurrent.Volatile
    private var generation: Long = 0L

    fun invalidate() {
        generation++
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
            val vaultState = vault?.state?.value
            val openNow = vaultState?.open.orEmpty()
            val swapsNow = vaultState?.keySwaps ?: 0
            val genNow = generation

            if (cachedModelId == modelId &&
                cachedModelVersion == modelVersion &&
                cachedOpenContainers == openNow &&
                cachedKeySwaps == swapsNow &&
                cachedGeneration == genNow
            ) {
                return@withLock entries
            }

            clearLocked()
            val rows = vectorDao.getLiveForModel(modelId, modelVersion)
            val decoded = ArrayList<CachedSemanticVector>(rows.size)
            for (row in rows) {
                decodeRow(row, openNow)?.let { decoded += it }
            }
            cachedModelId = modelId
            cachedModelVersion = modelVersion
            cachedOpenContainers = openNow
            cachedKeySwaps = swapsNow
            cachedGeneration = genNow
            entries = decoded
            decoded
        }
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

    private fun clearLocked() {
        for (entry in entries) {
            if (entry.containerUuid != null) {
                entry.vectorBytes.fill(0)
            }
        }
        entries = emptyList()
        cachedModelId = null
        cachedModelVersion = null
        cachedOpenContainers = emptySet()
        cachedKeySwaps = -1
        cachedGeneration = -1L
    }
}
