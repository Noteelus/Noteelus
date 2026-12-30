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
