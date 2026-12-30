package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.Immutable
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.platform.ComicEntryNaturalComparator
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class ComicQuickSearchHit(
    val uniqueKey: String,
    val title: String,
    val subtitle: String,
    val formatLabel: String,
    val coverPath: String? = null,
    val pageBadge: String? = null,
    val isRead: Boolean = false,
    val isOffline: Boolean = false,
)

/**
 * Fast accent-insensitive comic search for the desktop `⌘P` Quick Command Palette.
 * Reads only the already-cached external library index (no folder rescan) and ranks matches
 * across title, series, filename, folder path, writer, penciller, and publisher.
 */
suspend fun searchComicsForQuickPalette(
    externalStore: ComicExternalLibraryStore?,
    comicStates: Map<String, ComicReadingStateEntity>,
    query: String,
    limit: Int = 8,
): List<ComicQuickSearchHit> {
    if (externalStore == null || limit <= 0) return emptyList()
    if (query.trim().isEmpty()) return emptyList()
    if (!externalStore.isLoaded.value) {
        externalStore.loadCached()
    }
    val entries = externalStore.entries.value
    if (entries.isEmpty()) return emptyList()
    val sourcesById = externalStore.sources.value.associateBy { it.id }
    val coverPaths = externalStore.coverPaths.value
    return withContext(Dispatchers.Default) {
        rankExternalComicsForQuickSearch(
            entries = entries,
            sourcesById = sourcesById,
            coverPaths = coverPaths,
            comicStates = comicStates,
            query = query,
            limit = limit,
        )
    }
}

private fun allTokensIn(haystack: String, tokens: List<String>): Boolean {
    if (haystack.isEmpty()) return false
    for (token in tokens) {
        if (!haystack.contains(token)) return false
    }
    return true
}

internal fun rankExternalComicsForQuickSearch(
    entries: List<ComicExternalIndexEntry>,
    sourcesById: Map<String, ComicExternalSource>,
    coverPaths: Map<String, String>,
    comicStates: Map<String, ComicReadingStateEntity>,
    query: String,
    limit: Int = 8,
): List<ComicQuickSearchHit> {
    if (entries.isEmpty() || limit <= 0) return emptyList()
    val normalizedQuery = normalizeComicSearchText(query)
    if (normalizedQuery.isEmpty()) return emptyList()
    val tokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()

    data class ScoredHit(
        val score: Int,
        val hit: ComicQuickSearchHit,
    )

    val scored = ArrayList<ScoredHit>(minOf(entries.size, 64))
    for (entry in entries) {
        val saved = comicStates[entry.key]
        val meta = entry.metadata
        val rawTitle = saved?.titleOverride?.takeIf { it.isNotBlank() }
            ?: meta?.title?.takeIf { it.isNotBlank() }
            ?: entry.fileName
        val displayTitle = cleanComicDisplayTitle(rawTitle)
        val series = saved?.seriesOverride?.takeIf { it.isNotBlank() }
            ?: meta?.series?.takeIf { it.isNotBlank() }
        val writer = saved?.writerOverride?.takeIf { it.isNotBlank() }
            ?: meta?.writer?.takeIf { it.isNotBlank() }
        val penciller = saved?.pencillerOverride?.takeIf { it.isNotBlank() }
            ?: meta?.penciller?.takeIf { it.isNotBlank() }
        val publisher = saved?.publisherOverride?.takeIf { it.isNotBlank() }
            ?: meta?.publisher?.takeIf { it.isNotBlank() }
        val folder = entry.parentFolderName?.takeIf { it.isNotBlank() }

        val normTitle = normalizeComicSearchText(displayTitle)
        val normSeries = series?.let(::normalizeComicSearchText).orEmpty()
        val normFolder = folder?.let(::normalizeComicSearchText).orEmpty()
        val normCombined = buildString(128) {
            append(normTitle)
            if (normSeries.isNotEmpty()) append(' ').append(normSeries)
            append(' ').append(normalizeComicSearchText(entry.fileName))
            if (normFolder.isNotEmpty()) append(' ').append(normFolder)
            if (entry.relativePath.isNotBlank()) append(' ').append(normalizeComicSearchText(entry.relativePath))
            if (!writer.isNullOrBlank()) append(' ').append(normalizeComicSearchText(writer))
            if (!penciller.isNullOrBlank()) append(' ').append(normalizeComicSearchText(penciller))
            if (!publisher.isNullOrBlank()) append(' ').append(normalizeComicSearchText(publisher))
        }

        if (!allTokensIn(normCombined, tokens)) continue

        var score = 15
        if (normTitle.startsWith(normalizedQuery)) {
            score += 120
        }
        if (normSeries.isNotEmpty() && normSeries.startsWith(normalizedQuery)) {
            score += 95
        }
        if (allTokensIn(normTitle, tokens)) {
            score += 60
        }
        if (allTokensIn(normSeries, tokens) || allTokensIn(normFolder, tokens)) {
            score += 40
        }

        val currentPage = saved?.currentPage ?: 0
        val pageCount = saved?.pageCount?.takeIf { it > 0 } ?: entry.pageCount
        val isRead = saved?.isRead == true
        val isOffline = sourcesById[entry.sourceId]?.isAccessible == false
        if (currentPage > 0 && !isRead) {
            score += 8
        }
        if (!isOffline) {
            score += 5
        }

        val primaryContext = when {
            !series.isNullOrBlank() && !series.equals(displayTitle, ignoreCase = true) -> series
            !folder.isNullOrBlank() && !folder.equals(displayTitle, ignoreCase = true) -> folder
            else -> null
        }
        val subtitle = listOfNotNull(primaryContext, writer?.takeIf { !it.equals(primaryContext, ignoreCase = true) })
            .joinToString(" · ")
        val pageBadge = if (!isRead && currentPage > 0 && pageCount > 0) {
            "p. ${(currentPage + 1).coerceAtMost(pageCount)}/$pageCount"
        } else {
            null
        }

        scored += ScoredHit(
            score = score,
            hit = ComicQuickSearchHit(
                uniqueKey = entry.uniqueKey,
                title = displayTitle,
                subtitle = subtitle,
                formatLabel = entry.format.badgeLabel,
                coverPath = coverPaths[entry.key],
                pageBadge = pageBadge,
                isRead = isRead,
                isOffline = isOffline,
            ),
        )
    }

    scored.sortWith { a, b ->
        val byScore = b.score.compareTo(a.score)
        if (byScore != 0) byScore else ComicEntryNaturalComparator.compare(a.hit.title, b.hit.title)
    }
    return scored.take(limit).map { it.hit }
}
