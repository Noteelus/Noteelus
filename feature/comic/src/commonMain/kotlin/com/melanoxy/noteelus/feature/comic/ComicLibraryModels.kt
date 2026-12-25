package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.Immutable
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicEntryNaturalComparator
import com.melanoxy.noteelus.core.platform.ComicFormat

enum class ComicLibraryFilter {
    ALL,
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
) {
    private val inferred: Pair<String?, String?>
        get() = inferComicSeriesAndIssue(displayCaption ?: fileName)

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
            ComicLibraryFilter.READING -> item.readStatus == ComicReadStatus.READING
            ComicLibraryFilter.UNREAD -> item.readStatus == ComicReadStatus.UNREAD
            ComicLibraryFilter.READ -> item.readStatus == ComicReadStatus.READ
        }
        if (!matchesFilter) return@filter false
        if (q.isEmpty()) return@filter true
        item.effectiveTitle.lowercase().contains(q) ||
            item.effectiveSeries?.lowercase()?.contains(q) == true ||
            item.comicInfo?.authorsLine?.lowercase()?.contains(q) == true ||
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
