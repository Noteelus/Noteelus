package com.melanoxy.noteelus.data.notes.repository.comicRepository

import kotlinx.serialization.Serializable

/**
 * A single comic entry inside a [ComicReadingOrderDto]. Owned entries carry [comicKey] pointing
 * to `ComicLibraryItem.storedName`; missing or upcoming entries leave [comicKey] null and can be
 * tracked using [markedRead].
 */
@Serializable
data class ComicReadingOrderEntryDto(
    val uid: String,
    val comicKey: String? = null,
    val seriesName: String,
    val tomeNumber: String = "",
    val title: String,
    val subSeries: String = "",
    val releaseDateIso: String = "",
    val markedRead: Boolean = false,
    val manualOrder: Int = 0,
    val timelineOrder: Int? = null,
    val eraLabel: String = "",
)

/**
 * Portable reading order covering a single series or a multi-series universe (e.g., spin-offs
 * ordered by release date, series/issue, or manual order). Synced inside `comics-state.json`.
 */
@Serializable
data class ComicReadingOrderDto(
    val id: String,
    val title: String,
    val sortRule: String = SORT_RULE_DATE,
    val includeMissing: Boolean = true,
    val sourceNoteUuid: String? = null,
    val syncNoteRead: Boolean = false,
    val entries: List<ComicReadingOrderEntryDto> = emptyList(),
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
) {
    companion object {
        const val SORT_RULE_DATE = "DATE"
        const val SORT_RULE_SERIES = "SERIES"
        const val SORT_RULE_MANUAL = "MANUAL"
        const val SORT_RULE_CHRONOLOGICAL = "CHRONOLOGICAL"
    }
}

/**
 * Deterministic per-`id` Last-Write-Wins merge for synced reading orders.
 * Compares `maxOf(updatedAt, deletedAt ?: 0L)`; tie-break favors non-deleted over deleted,
 * then more entries, then lexicographically greater title. Tombstones strip `entries`.
 */
fun mergeComicReadingOrderDtos(
    local: List<ComicReadingOrderDto>,
    remote: List<ComicReadingOrderDto>,
): List<ComicReadingOrderDto> {
    val byId = LinkedHashMap<String, ComicReadingOrderDto>()
    for (candidate in local + remote) {
        if (candidate.id.isBlank()) continue
        val prev = byId[candidate.id]
        val winner = if (prev == null) candidate else pickWinningReadingOrder(prev, candidate)
        byId[candidate.id] = winner
    }
    return byId.values
        .map { order ->
            if (order.deletedAt != null) {
                order.copy(entries = emptyList())
            } else {
                order
            }
        }
        .sortedBy { it.id }
}

private fun pickWinningReadingOrder(
    a: ComicReadingOrderDto,
    b: ComicReadingOrderDto,
): ComicReadingOrderDto {
    val tsA = maxOf(a.updatedAt, a.deletedAt ?: 0L)
    val tsB = maxOf(b.updatedAt, b.deletedAt ?: 0L)
    if (tsA != tsB) return if (tsB > tsA) b else a
    val aliveA = a.deletedAt == null
    val aliveB = b.deletedAt == null
    if (aliveA != aliveB) return if (aliveB) b else a
    if (a.entries.size != b.entries.size) return if (b.entries.size > a.entries.size) b else a
    return if (b.title > a.title) b else a
}
