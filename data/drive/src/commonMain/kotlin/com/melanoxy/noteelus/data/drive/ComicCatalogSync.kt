package com.melanoxy.noteelus.data.drive

import kotlinx.serialization.Serializable

/**
 * Portable comic metadata synced inside `comics-catalog.json` on Google Drive.
 * Strictly mirrors `ComicExternalMetadataDto` with zero local filesystem paths.
 */
@Serializable
data class CloudComicMetadataDto(
    val title: String? = null,
    val series: String? = null,
    val number: String? = null,
    val volume: String? = null,
    val count: Int? = null,
    val summary: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val inker: String? = null,
    val colorist: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val languageIso: String? = null,
    val manga: String = "UNKNOWN",
    val pageCount: Int? = null,
)

/**
 * Lightweight catalog entry synced on Google Drive so devices without the external hard drive
 * connected can browse the anchored library hierarchy and metadata offline. Contains no local
 * paths, OS bookmarks, or cover binaries.
 */
@Serializable
data class CloudComicEntryDto(
    val key: String,
    val relativePath: String,
    val fileName: String,
    val formatName: String,
    val sizeBytes: Long? = null,
    val lastModifiedMillis: Long = 0L,
    val addedAtMillis: Long = 0L,
    val pageCount: Int = 0,
    val metadata: CloudComicMetadataDto? = null,
)

@Serializable
data class CloudComicSourceCatalogDto(
    val sourceId: String,
    val displayName: String,
    val updatedAtMillis: Long = 0L,
    val deletedAtMillis: Long? = null,
    val entries: List<CloudComicEntryDto> = emptyList(),
)

@Serializable
data class CloudComicCatalogPayload(
    val schemaVersion: Int = 1,
    val sources: List<CloudComicSourceCatalogDto> = emptyList(),
)

/**
 * Deterministic LWW merge for cloud comic catalog sources keyed by `sourceId`.
 * Tie-break favors non-deleted over deleted, then more entries, then `displayName`.
 */
fun mergeCloudComicCatalogSources(
    local: List<CloudComicSourceCatalogDto>,
    remote: List<CloudComicSourceCatalogDto>,
): List<CloudComicSourceCatalogDto> {
    val byId = LinkedHashMap<String, CloudComicSourceCatalogDto>()
    for (candidate in local + remote) {
        val existing = byId[candidate.sourceId]
        val winner = if (existing == null) candidate else pickWinningCatalogSource(existing, candidate)
        byId[candidate.sourceId] = winner
    }
    return byId.values
        .map { source ->
            if (source.deletedAtMillis != null) {
                source.copy(entries = emptyList())
            } else {
                source.copy(
                    entries = source.entries.sortedWith(
                        compareBy<CloudComicEntryDto> { it.relativePath }.thenBy { it.key },
                    ),
                )
            }
        }
        .sortedBy { it.sourceId }
}

private fun pickWinningCatalogSource(
    a: CloudComicSourceCatalogDto,
    b: CloudComicSourceCatalogDto,
): CloudComicSourceCatalogDto {
    val tsA = maxOf(a.updatedAtMillis, a.deletedAtMillis ?: 0L)
    val tsB = maxOf(b.updatedAtMillis, b.deletedAtMillis ?: 0L)
    if (tsA != tsB) return if (tsB > tsA) b else a
    val aliveA = a.deletedAtMillis == null
    val aliveB = b.deletedAtMillis == null
    if (aliveA != aliveB) return if (aliveB) b else a
    if (a.entries.size != b.entries.size) return if (b.entries.size > a.entries.size) b else a
    return if (b.displayName > a.displayName) b else a
}

/**
 * Bridge implemented by `ComicExternalLibraryStore` (in `feature:comic`) so `data:drive` can
 * sync the anchored external catalog without depending upward on feature modules.
 */
interface ComicCatalogSyncBridge {
    suspend fun exportLocalCatalogSources(): List<CloudComicSourceCatalogDto>
    suspend fun currentSyncedCatalogHash(): String?
    suspend fun applyMergedCloudCatalog(
        sources: List<CloudComicSourceCatalogDto>,
        mergedHash: String,
    ): Boolean
}

/**
 * Bridge implemented by `ComicContinueIgnoreStore` (in `feature:comic`) so `data:drive` can sync
 * excluded/hidden « Continue Reading » items inside `comics-state.json`.
 */
interface ComicContinueIgnoreSyncBridge {
    suspend fun exportLocalContinueIgnored(): List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicContinueIgnoreDto>
    suspend fun applyMergedContinueIgnored(
        merged: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicContinueIgnoreDto>,
    ): Boolean
}

/**
 * Bridge implemented by `ComicReadingOrderStore` (in `feature:comic`) so `data:drive` can sync
 * comic reading orders inside `comics-state.json`.
 */
interface ComicReadingOrderSyncBridge {
    suspend fun exportLocalReadingOrders(): List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto>
    suspend fun applyMergedReadingOrders(
        merged: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto>,
    ): Boolean
}

/**
 * Bridge implemented by `ComicHiddenStore` (in `feature:comic`) so `data:drive` can sync hidden
 * collections, series, and comics inside `comics-state.json`.
 */
interface ComicHiddenSyncBridge {
    suspend fun exportLocalHiddenRules(): List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto>
    suspend fun applyMergedHiddenRules(
        merged: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto>,
    ): Boolean
}

@Serializable
data class ComicCoverPackRefDto(
    val packId: String,
    val fileId: String,
    val byteSize: Long = 0L,
    val keys: List<String> = emptyList(),
)

@Serializable
data class ComicCoverManifestPayload(
    val schemaVersion: Int = 1,
    val packs: List<ComicCoverPackRefDto> = emptyList(),
)

/**
 * Deterministic union of immutable cover pack references keyed by `packId`, preserving priority
 * order so series-lead packs remain first.
 */
fun mergeComicCoverPacks(
    a: List<ComicCoverPackRefDto>,
    b: List<ComicCoverPackRefDto>,
): List<ComicCoverPackRefDto> {
    val byId = LinkedHashMap<String, ComicCoverPackRefDto>(a.size + b.size)
    for (pack in a) {
        if (pack.packId.isNotBlank() && pack.fileId.isNotBlank() && pack.packId !in byId) {
            byId[pack.packId] = pack
        }
    }
    for (pack in b) {
        if (pack.packId.isNotBlank() && pack.fileId.isNotBlank() && pack.packId !in byId) {
            byId[pack.packId] = pack
        }
    }
    return byId.values.toList()
}

/**
 * Bridge implemented by `ComicExternalLibraryStore` (in `feature:comic`) so `data:drive` can
 * automatically sync sharded cover packs without depending upward on feature modules.
 */
interface ComicCoverSyncBridge {
    /** Local cached cover keys for accessible local sources, ordered with series-lead covers first. */
    suspend fun listLocalCoverKeysPrioritized(): List<String>
    /**
     * Local cached cover keys for accessible local sources, ordered with series-lead covers first,
     * optionally reusing pre-scanned [existingKeys] to avoid duplicate cover directory scans.
     */
    suspend fun listLocalCoverKeysPrioritized(existingKeys: Set<String>): List<String> =
        listLocalCoverKeysPrioritized()
    /** Returns compact JPEG bytes suitable for Drive upload (re-encoded to <=220px Q72 when >20 KB). */
    suspend fun readCoverBytesForCloudPack(comicKey: String): ByteArray?
    /** All cover keys already present on this device (local + cached from LAN/Drive). */
    suspend fun existingLocalCoverKeys(): Set<String>
    /** Saves a batch of downloaded covers (never overwriting existing files) and updates coverPaths once. */
    suspend fun saveCloudCoversBatch(covers: Map<String, ByteArray>): Int
    /**
     * Complete set of comic keys currently known to exist across all active catalogs (accessible
     * and unplugged local sources, LAN, and synced Drive cloud catalog), or `null` when catalog
     * awareness is unavailable (so all remote pack keys remain downloadable and no Drive packs
     * are garbage-collected).
     */
    suspend fun knownLiveCatalogCoverKeys(): Set<String>? = null
}
