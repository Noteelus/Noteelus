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

enum class ComicLibraryDisplayLayout {
    GRID,
    LIST,
}

enum class ComicLibrarySort {
    RECENT,
    TITLE_AZ,
    PROGRESS,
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
    /**
     * Stable UI identity unique per physical file instance so duplicate files sharing the same
     * content fingerprint (`fp_...`) never collide in Compose lazy grids/lists.
     */
    val uniqueKey: String = if (isExternal) {
        "ext|${externalSourceId.orEmpty()}|${externalRelativePath ?: path}|$storedName"
    } else {
        "int|$storedName"
    }

    private val inferred: Pair<String?, String?> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        inferComicSeriesAndIssue(displayCaption ?: fileName)
    }

    val isFavorite: Boolean get() = progress.isFavorite

    val effectiveTitle: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        progress.titleOverride?.takeIf { it.isNotBlank() }
            ?: comicInfo?.title?.takeIf { it.isNotBlank() }
            ?: displayCaption?.takeIf { it.isNotBlank() }
            ?: fileName.substringBeforeLast('.')
    }

    val effectiveSeries: String? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        progress.seriesOverride?.takeIf { it.isNotBlank() }
            ?: comicInfo?.series?.takeIf { it.isNotBlank() }
            ?: inferred.first
            ?: noteTitleForGrouping?.takeIf { it.isNotBlank() }
    }

    val effectiveIssueNumber: String? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        progress.issueNumberOverride?.takeIf { it.isNotBlank() }
            ?: comicInfo?.number?.takeIf { it.isNotBlank() }
            ?: inferred.second
    }

    val effectiveManga: Boolean
        get() = when (progress.readingDirectionOverride) {
            ComicReadingDirection.RTL -> true
            ComicReadingDirection.LTR -> false
            null -> comicInfo?.manga?.isRightToLeft == true
        }

    val effectiveMetadata: ComicBookMetadata? by lazy(LazyThreadSafetyMode.PUBLICATION) {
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
        if (base == null && !hasOverride) {
            null
        } else {
            ComicBookMetadata(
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
    }

    val searchIndexText: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val meta = effectiveMetadata
        buildString(128) {
            append(effectiveTitle.lowercase())
            effectiveSeries?.let { append('\u0000'); append(it.lowercase()) }
            meta?.authorsLine?.let { append('\u0000'); append(it.lowercase()) }
            meta?.publisher?.let { append('\u0000'); append(it.lowercase()) }
            meta?.genre?.let { append('\u0000'); append(it.lowercase()) }
            meta?.summary?.let { append('\u0000'); append(it.lowercase()) }
            append('\u0000'); append(originLabel.lowercase())
            append('\u0000'); append(fileName.lowercase())
        }
    }

    val readStatus: ComicReadStatus
        get() = when {
            progress.isRead -> ComicReadStatus.READ
            progress.currentPage > 0 -> ComicReadStatus.READING
            else -> ComicReadStatus.UNREAD
        }
}

data class ComicLibraryCounts(
    val all: Int = 0,
    val favorites: Int = 0,
    val reading: Int = 0,
    val unread: Int = 0,
    val read: Int = 0,
)

fun computeComicLibraryCounts(items: List<ComicLibraryItem>): ComicLibraryCounts {
    var fav = 0
    var reading = 0
    var unread = 0
    var read = 0
    for (item in items) {
        if (item.isFavorite) fav++
        when (item.readStatus) {
            ComicReadStatus.READING -> reading++
            ComicReadStatus.UNREAD -> unread++
            ComicReadStatus.READ -> read++
        }
    }
    return ComicLibraryCounts(
        all = items.size,
        favorites = fav,
        reading = reading,
        unread = unread,
        read = read,
    )
}

@Immutable
data class ComicSeriesGroup(
    val seriesName: String,
    val isStandaloneBucket: Boolean,
    val items: List<ComicLibraryItem>,
) {
    val uniqueKey: String
        get() = "${if (isStandaloneBucket) "standalone" else "series"}|$seriesName"
    val readCount: Int get() = items.count { it.readStatus == ComicReadStatus.READ }
    val readingCount: Int get() = items.count { it.readStatus == ComicReadStatus.READING }
    val leadItem: ComicLibraryItem get() = items.first()
    val isFavorite: Boolean get() = items.any { it.isFavorite }
    val isOfflineUnavailable: Boolean get() = items.all { it.isOfflineUnavailable }
    val isOnlineOnly: Boolean get() = items.all { it.isOnlineOnly }
    val isExternal: Boolean get() = items.any { it.isExternal }
    val effectiveManga: Boolean get() = items.any { it.effectiveManga }
    val lastReadAt: Long get() = items.maxOfOrNull { it.lastReadAt } ?: 0L
    val progressFraction: Float
        get() = when {
            items.isEmpty() -> 0f
            items.size == 1 -> leadItem.progress.progressFraction
            else -> (items.sumOf { it.progress.progressFraction.toDouble() } / items.size).toFloat().coerceIn(0f, 1f)
        }
    val nextToReadItem: ComicLibraryItem
        get() = items.filter { it.readStatus == ComicReadStatus.READING }.maxByOrNull { it.lastReadAt }
            ?: items.firstOrNull { it.readStatus == ComicReadStatus.UNREAD }
            ?: leadItem
    val mergedMetadata: ComicBookMetadata?
        get() {
            val metas = items.mapNotNull { it.effectiveMetadata }
            if (metas.isEmpty()) return null
            val first = metas.first()
            return ComicBookMetadata(
                title = seriesName,
                series = seriesName,
                writer = metas.firstNotNullOfOrNull { it.writer?.takeIf(String::isNotBlank) },
                penciller = metas.firstNotNullOfOrNull { it.penciller?.takeIf(String::isNotBlank) },
                publisher = metas.firstNotNullOfOrNull { it.publisher?.takeIf(String::isNotBlank) },
                year = metas.mapNotNull { it.year }.minOrNull(),
                genre = metas.firstNotNullOfOrNull { it.genre?.takeIf(String::isNotBlank) },
                summary = metas.firstNotNullOfOrNull { it.summary?.takeIf(String::isNotBlank) },
                languageIso = first.languageIso,
                manga = first.manga,
            )
        }
}

private val SERIES_PATTERNS = listOf(
    // e.g. "Elfes - T01 - Le Crystal", "Blacksad T.02 Arctic-Nation", "Pepper & Carrot · Tome 1 — Potion"
    Regex("""^(.+?)\s*[-–—·•_:.\s]+\s*(?:tome|t\.?|vol\.?|volume|v\.?|ch\.?|chapitre|#|n°|no\.?)\s*0*(\d+(?:\.\d+)?)\b.*$""", RegexOption.IGNORE_CASE),
    // e.g. "One Piece 012 (2024)"
    Regex("""^([A-Za-zÀ-ÿ'’\s]{3,}?)\s+0*(\d{1,4})(?:\s*[-–—(].*)?$"""),
)

private val TRAILING_FORMAT_PAREN_REGEX =
    Regex("""\s*\(\s*(?:cbz|cbr|cb7|cbt|pdf)(?:\s+[a-z0-9._-]+)?\s*\)\s*$""", RegexOption.IGNORE_CASE)

/**
 * Strips redundant trailing format tags like `(CBZ)` / `(CBT TAR...)` and dangling separators when
 * rendering inferred or fallback comic titles. Explicit manual overrides are never passed here.
 */
fun cleanComicDisplayTitle(raw: String): String =
    raw.trim(' ', '-', '–', '—', '·', '•', '_', '.', ':', '/', '|')
        .replace(TRAILING_FORMAT_PAREN_REGEX, "")
        .trim(' ', '-', '–', '—', '·', '•', '_', '.', ':', '/', '|')
        .ifBlank { raw.trim() }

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
        val series = m.groupValues[1].trim(' ', '-', '–', '—', '·', '•', '_', '.', ':', '/', '|')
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
        item.searchIndexText.contains(q)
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
    val bySeries = linkedMapOf<String, Pair<String, MutableList<ComicLibraryItem>>>()
    val standalone = mutableListOf<ComicLibraryItem>()

    for (item in items) {
        val series = item.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() }
        if (series != null) {
            val normalizedKey = series.lowercase()
            bySeries.getOrPut(normalizedKey) { series to mutableListOf() }.second.add(item)
        } else {
            standalone += item
        }
    }

    val groups = mutableListOf<ComicSeriesGroup>()
    for ((_, pair) in bySeries) {
        val (displaySeriesName, list) = pair
        groups += ComicSeriesGroup(
            seriesName = displaySeriesName,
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

fun sortComicSeriesGroups(
    groups: List<ComicSeriesGroup>,
    sort: ComicLibrarySort,
): List<ComicSeriesGroup> {
    if (groups.size <= 1) return groups
    return when (sort) {
        ComicLibrarySort.RECENT -> groups.sortedWith { a, b ->
            val cmpRecent = b.lastReadAt.compareTo(a.lastReadAt)
            if (cmpRecent != 0) return@sortedWith cmpRecent
            val cmpFav = b.isFavorite.compareTo(a.isFavorite)
            if (cmpFav != 0) return@sortedWith cmpFav
            if (a.isStandaloneBucket != b.isStandaloneBucket) return@sortedWith if (a.isStandaloneBucket) 1 else -1
            ComicEntryNaturalComparator.compare(a.seriesName, b.seriesName)
        }
        ComicLibrarySort.TITLE_AZ -> groups.sortedWith { a, b ->
            if (a.isStandaloneBucket != b.isStandaloneBucket) return@sortedWith if (a.isStandaloneBucket) 1 else -1
            ComicEntryNaturalComparator.compare(a.seriesName, b.seriesName)
        }
        ComicLibrarySort.PROGRESS -> groups.sortedWith { a, b ->
            val cmpProg = b.progressFraction.compareTo(a.progressFraction)
            if (cmpProg != 0) return@sortedWith cmpProg
            ComicEntryNaturalComparator.compare(a.seriesName, b.seriesName)
        }
    }
}

fun sortComicItems(
    items: List<ComicLibraryItem>,
    sort: ComicLibrarySort,
): List<ComicLibraryItem> {
    if (items.size <= 1) return items
    return when (sort) {
        ComicLibrarySort.RECENT -> items.sortedWith { a, b ->
            val cmpRecent = b.lastReadAt.compareTo(a.lastReadAt)
            if (cmpRecent != 0) return@sortedWith cmpRecent
            val cmpFav = b.isFavorite.compareTo(a.isFavorite)
            if (cmpFav != 0) return@sortedWith cmpFav
            ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
        }
        ComicLibrarySort.TITLE_AZ -> items.sortedWith { a, b ->
            ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
        }
        ComicLibrarySort.PROGRESS -> items.sortedWith { a, b ->
            val cmpProg = b.progress.progressFraction.compareTo(a.progress.progressFraction)
            if (cmpProg != 0) return@sortedWith cmpProg
            ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
        }
    }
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
