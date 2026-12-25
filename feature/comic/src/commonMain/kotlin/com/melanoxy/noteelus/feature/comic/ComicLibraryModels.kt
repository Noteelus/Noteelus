package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.Immutable
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicEntryNaturalComparator
import com.melanoxy.noteelus.core.platform.ComicFormat

enum class ComicLibraryFilter {
    ALL,
    FAVORITES,
    READING,
    UNREAD,
    READ,
}

enum class ComicLibraryViewMode {
    SERIES,
    GRID,
}

enum class ComicReadStatus {
    UNREAD,
    READING,
    READ,
}

@Immutable
data class ComicLibraryItem(
    val storedName: String,
    val path: String,
    val fileName: String,
    val displayCaption: String?,
    val format: ComicFormat,
    val sizeBytes: Long?,
    val isOnlineOnly: Boolean,
    val isSealed: Boolean,
    val sealedContainerUuid: String?,
    val originLabel: String,
    val noteTitleForGrouping: String?,
    val noteId: Long? = null,
    val coverPosterPath: String?,
    val progress: ComicCardProgress,
    val lastReadAt: Long = 0L,
    val comicInfo: ComicBookMetadata? = null,
    val isExternal: Boolean = false,
    val externalSourceId: String? = null,
    val externalRelativePath: String? = null,
    val isOfflineUnavailable: Boolean = false,
) {
    private val inferred: Pair<String?, String?>
        get() = inferComicSeriesAndIssue(displayCaption ?: fileName)

    val isFavorite: Boolean get() = progress.isFavorite

    val effectiveTitle: String
        get() = progress.titleOverride?.takeIf { it.isNotBlank() }
            ?: comicInfo?.title?.takeIf { it.isNotBlank() }
            ?: displayCaption?.takeIf { it.isNotBlank() }
            ?: fileName.substringBeforeLast('.')

    val effectiveSeries: String?
        get() = progress.seriesOverride?.takeIf { it.isNotBlank() }
            ?: comicInfo?.series?.takeIf { it.isNotBlank() }
            ?: inferred.first
            ?: noteTitleForGrouping?.takeIf { it.isNotBlank() }

    val effectiveIssueNumber: String?
        get() = progress.issueNumberOverride?.takeIf { it.isNotBlank() }
            ?: comicInfo?.number?.takeIf { it.isNotBlank() }
            ?: inferred.second

    val effectiveManga: Boolean
        get() = when (progress.readingDirectionOverride) {
            ComicReadingDirection.RTL -> true
            ComicReadingDirection.LTR -> false
            null -> comicInfo?.manga?.isRightToLeft == true
        }

    val effectiveMetadata: ComicBookMetadata?
        get() {
            val base = comicInfo
            val hasOverride = progress.titleOverride != null ||
                progress.seriesOverride != null ||
                progress.issueNumberOverride != null ||
                progress.summaryOverride != null ||
                progress.writerOverride != null ||
                progress.pencillerOverride != null ||
                progress.publisherOverride != null ||
                progress.yearOverride != null ||
                progress.genreOverride != null
            if (base == null && !hasOverride) return null
            return ComicBookMetadata(
                title = progress.titleOverride?.takeIf { it.isNotBlank() } ?: base?.title ?: effectiveTitle,
                series = progress.seriesOverride?.takeIf { it.isNotBlank() } ?: base?.series,
                number = progress.issueNumberOverride?.takeIf { it.isNotBlank() } ?: base?.number,
                volume = base?.volume,
                count = base?.count,
                summary = progress.summaryOverride?.takeIf { it.isNotBlank() } ?: base?.summary,
                writer = progress.writerOverride?.takeIf { it.isNotBlank() } ?: base?.writer,
                penciller = progress.pencillerOverride?.takeIf { it.isNotBlank() } ?: base?.penciller,
                inker = base?.inker,
                colorist = base?.colorist,
                publisher = progress.publisherOverride?.takeIf { it.isNotBlank() } ?: base?.publisher,
                year = progress.yearOverride ?: base?.year,
                genre = progress.genreOverride?.takeIf { it.isNotBlank() } ?: base?.genre,
                languageIso = base?.languageIso,
                manga = base?.manga ?: if (effectiveManga) com.melanoxy.noteelus.core.platform.ComicMangaMode.YES_RIGHT_TO_LEFT else com.melanoxy.noteelus.core.platform.ComicMangaMode.UNKNOWN,
                pageCount = base?.pageCount ?: progress.pageCount.takeIf { it > 0 },
                pageMetadata = base?.pageMetadata.orEmpty(),
            )
        }

    val readStatus: ComicReadStatus
        get() = when {
            progress.isRead -> ComicReadStatus.READ
            progress.currentPage > 0 -> ComicReadStatus.READING
            else -> ComicReadStatus.UNREAD
        }
}

@Immutable
data class ComicSeriesGroup(
    val seriesName: String,
    val isStandaloneBucket: Boolean,
    val items: List<ComicLibraryItem>,
) {
    val readCount: Int get() = items.count { it.readStatus == ComicReadStatus.READ }
    val readingCount: Int get() = items.count { it.readStatus == ComicReadStatus.READING }
    val leadItem: ComicLibraryItem get() = items.first()
}

private val SERIES_PATTERNS = listOf(
    // e.g. "Elfes - T01 - Le Crystal", "Blacksad T.02 Arctic-Nation", "Akira Tome 3"
    Regex("""^(.+?)\s*[-–—_:.\s]+\s*(?:tome|t\.?|vol\.?|volume|v\.?|ch\.?|chapitre|#|n°|no\.?)\s*0*(\d+(?:\.\d+)?)\b.*$""", RegexOption.IGNORE_CASE),
    // e.g. "One Piece 012 (2024)"
    Regex("""^([A-Za-zÀ-ÿ'’\s]{3,}?)\s+0*(\d{1,4})(?:\s*[-–—(].*)?$"""),
)

/**
 * Best-effort series name + issue number extraction from common French/English BD/Manga filenames
 * when neither manual overrides nor `ComicInfo.xml` are present.
 */
fun inferComicSeriesAndIssue(rawName: String): Pair<String?, String?> {
    val clean = rawName
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .substringBeforeLast('.')
        .replace('_', ' ')
        .trim()
    if (clean.isEmpty()) return null to null
    for (pattern in SERIES_PATTERNS) {
        val m = pattern.matchEntire(clean) ?: continue
        val series = m.groupValues[1].trim(' ', '-', '–', '—', '_', '.', ':')
        val issue = m.groupValues[2].trim()
        if (series.length >= 2 && issue.isNotEmpty()) {
            return series to issue
        }
    }
    return null to null
}

fun filterComicLibrary(
    items: List<ComicLibraryItem>,
    filter: ComicLibraryFilter,
    query: String,
): List<ComicLibraryItem> {
    val q = query.trim().lowercase()
    return items.filter { item ->
        val matchesFilter = when (filter) {
            ComicLibraryFilter.ALL -> true
            ComicLibraryFilter.FAVORITES -> item.isFavorite
            ComicLibraryFilter.READING -> item.readStatus == ComicReadStatus.READING
            ComicLibraryFilter.UNREAD -> item.readStatus == ComicReadStatus.UNREAD
            ComicLibraryFilter.READ -> item.readStatus == ComicReadStatus.READ
        }
        if (!matchesFilter) return@filter false
        if (q.isEmpty()) return@filter true
        val meta = item.effectiveMetadata
        item.effectiveTitle.lowercase().contains(q) ||
            item.effectiveSeries?.lowercase()?.contains(q) == true ||
            meta?.authorsLine?.lowercase()?.contains(q) == true ||
            meta?.publisher?.lowercase()?.contains(q) == true ||
            meta?.genre?.lowercase()?.contains(q) == true ||
            meta?.summary?.lowercase()?.contains(q) == true ||
            item.originLabel.lowercase().contains(q) ||
            item.fileName.lowercase().contains(q)
    }
}

fun continueReadingComics(items: List<ComicLibraryItem>, limit: Int = 6): List<ComicLibraryItem> =
    items.filter { it.readStatus == ComicReadStatus.READING }
        .sortedByDescending { it.lastReadAt }
        .take(limit)

private val ComicIssueComparator: Comparator<ComicLibraryItem> = Comparator { a, b ->
    val na = a.effectiveIssueNumber?.toDoubleOrNull()
    val nb = b.effectiveIssueNumber?.toDoubleOrNull()
    when {
        na != null && nb != null && na != nb -> na.compareTo(nb)
        na != null && nb == null -> -1
        na == null && nb != null -> 1
        else -> ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
    }
}

fun groupComicsIntoSeries(
    items: List<ComicLibraryItem>,
    standaloneLabel: String,
): List<ComicSeriesGroup> {
    if (items.isEmpty()) return emptyList()
    val bySeries = linkedMapOf<String, MutableList<ComicLibraryItem>>()
    val standalone = mutableListOf<ComicLibraryItem>()

    for (item in items) {
        val series = item.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() }
        if (series != null) {
            bySeries.getOrPut(series) { mutableListOf() }.add(item)
        } else {
            standalone += item
        }
    }

    val groups = mutableListOf<ComicSeriesGroup>()
    for ((seriesName, list) in bySeries) {
        groups += ComicSeriesGroup(
            seriesName = seriesName,
            isStandaloneBucket = false,
            items = list.sortedWith(ComicIssueComparator),
        )
    }
    groups.sortWith { a, b -> ComicEntryNaturalComparator.compare(a.seriesName, b.seriesName) }
    if (standalone.isNotEmpty()) {
        groups += ComicSeriesGroup(
            seriesName = standaloneLabel,
            isStandaloneBucket = true,
            items = standalone.sortedWith(ComicIssueComparator),
        )
    }
    return groups
}

/**
 * Returns the ordered playlist of sibling issues for [current] (its series in issue order, or
 * all items sorted naturally if standalone) so the reader can seamlessly advance to Next/Prev issue.
 */
fun orderedPlaylistForComic(
    current: ComicLibraryItem,
    allItems: List<ComicLibraryItem>,
): List<ComicLibraryItem> {
    val series = current.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() }
    if (series != null) {
        val siblings = allItems.filter { it.effectiveSeries?.equals(series, ignoreCase = true) == true }
        if (siblings.size > 1) return siblings.sortedWith(ComicIssueComparator)
    }
    return listOf(current)
}
