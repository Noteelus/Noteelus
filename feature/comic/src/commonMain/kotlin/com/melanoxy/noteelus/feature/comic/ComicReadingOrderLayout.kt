package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

enum class ComicReadingOrderTier {
    SHORT_SINGLE,
    LONG_SINGLE,
    MULTI_SERIES,
}

enum class ComicReadingOrderMode {
    PUBLICATION,
    CHRONOLOGICAL,
}

data class ResolvedReadingOrderItem(
    val entry: ComicReadingOrderEntryDto,
    val position: Int,
    val libraryItem: ComicLibraryItem?,
    val isRead: Boolean,
    val isInProgress: Boolean,
    val seriesKey: String,
    val displaySeries: String,
    val displayTitle: String,
    val displayIssue: String,
) {
    val isOwned: Boolean get() = libraryItem != null
    val isMissing: Boolean get() = libraryItem == null
}

data class ReadingOrderSeriesRow(
    val seriesKey: String,
    val displayName: String,
    val coverItem: ComicLibraryItem?,
    val totalCount: Int,
    val readCount: Int,
    val ownedCount: Int,
)

data class ReadingOrderTrackPlacement(
    val itemIndex: Int,
    val seriesRowIndex: Int,
    val xDp: Float,
)

data class ReadingOrderTrackLayout(
    val placements: List<ReadingOrderTrackPlacement>,
    val totalWidthDp: Float,
    val coverWidthDp: Float,
    val coverHeightDp: Float,
    val seriesRows: List<ReadingOrderSeriesRow>,
)

fun resolveReadingOrderTier(
    seriesCount: Int,
    totalEntries: Int,
): ComicReadingOrderTier = when {
    seriesCount >= 2 -> ComicReadingOrderTier.MULTI_SERIES
    totalEntries > 12 -> ComicReadingOrderTier.LONG_SINGLE
    else -> ComicReadingOrderTier.SHORT_SINGLE
}

private val NUMERIC_TOME_REGEX = Regex("""\d+(?:\.\d+)?""")
private val ISO_ORDER_DATE_REGEX = Regex("""(\d{4})(?:[-/.](\d{1,2})(?:[-/.](\d{1,2}))?)?""")
private val DMY_ORDER_DATE_REGEX = Regex("""^(\d{1,2})[-/.](\d{1,2})[-/.](\d{4})""")

internal fun parseNumericTome(raw: String): Double? {
    val cleaned = raw.trim()
        .replace(',', '.')
        .removePrefix("T.")
        .removePrefix("T")
        .removePrefix("#")
        .trim()
    if (cleaned.isEmpty()) return null
    val match = NUMERIC_TOME_REGEX.find(cleaned) ?: return null
    return match.value.toDoubleOrNull()
}

internal fun normalizeOrderDateKey(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    // Already YYYY-MM-DD or YYYY-MM or YYYY
    val isoMatch = ISO_ORDER_DATE_REGEX.find(trimmed)
    val dmyMatch = DMY_ORDER_DATE_REGEX.find(trimmed)
    return when {
        dmyMatch != null -> {
            val d = dmyMatch.groupValues[1].padStart(2, '0')
            val m = dmyMatch.groupValues[2].padStart(2, '0')
            val y = dmyMatch.groupValues[3]
            "$y-$m-$d"
        }
        isoMatch != null -> {
            val y = isoMatch.groupValues[1]
            val m = isoMatch.groupValues[2].takeIf { it.isNotEmpty() }?.padStart(2, '0') ?: "00"
            val d = isoMatch.groupValues[3].takeIf { it.isNotEmpty() }?.padStart(2, '0') ?: "00"
            "$y-$m-$d"
        }
        else -> ""
    }
}

internal fun formatReadingOrderDateShort(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val key = normalizeOrderDateKey(trimmed)
    if (key.length < 4) return trimmed
    val year = key.substring(0, 4)
    val month = key.substring(5, 7)
    val day = key.substring(8, 10)
    return when {
        month == "00" -> year
        day == "00" -> "$month/$year"
        else -> "$day/$month/$year"
    }
}

internal class LibraryMatchIndex(items: List<ComicLibraryItem>) {
    val byStoredName = HashMap<String, ComicLibraryItem>(items.size * 2)
    val bySeriesAndIssue = HashMap<String, ComicLibraryItem>(items.size * 2)
    val byNormalizedTitle = HashMap<String, ComicLibraryItem>(items.size * 2)

    init {
        for (item in items) {
            if (item.storedName !in byStoredName) byStoredName[item.storedName] = item
            val normSeries = normalizeComicSearchText(cleanComicDisplayTitle(item.effectiveSeries.orEmpty()))
            val issueNum = parseNumericTome(item.effectiveIssueNumber.orEmpty())
            if (normSeries.isNotEmpty() && issueNum != null) {
                val issueKey = "$normSeries|${issueKeyString(issueNum)}"
                if (issueKey !in bySeriesAndIssue) bySeriesAndIssue[issueKey] = item
            }
            val normTitle = normalizeComicSearchText(cleanComicDisplayTitle(item.effectiveTitle))
            if (normTitle.length >= 3) {
                if (normTitle !in byNormalizedTitle) byNormalizedTitle[normTitle] = item
            }
        }
    }

    fun match(entry: ComicReadingOrderEntryDto): ComicLibraryItem? {
        entry.comicKey?.takeIf { it.isNotBlank() }?.let { key ->
            byStoredName[key]?.let { return it }
        }
        val normSeries = normalizeComicSearchText(cleanComicDisplayTitle(entry.seriesName))
        val issueNum = parseNumericTome(entry.tomeNumber)
        if (normSeries.isNotEmpty() && issueNum != null) {
            val issueKey = "$normSeries|${issueKeyString(issueNum)}"
            bySeriesAndIssue[issueKey]?.let { return it }
        }
        val normTitle = normalizeComicSearchText(cleanComicDisplayTitle(entry.title))
        if (normTitle.length >= 3) {
            byNormalizedTitle[normTitle]?.let { return it }
        }
        if (normSeries.isNotEmpty() && normTitle.length >= 3) {
            byNormalizedTitle["$normSeries $normTitle"]?.let { return it }
        }
        return null
    }

    private fun issueKeyString(value: Double): String {
        val longVal = value.toLong()
        return if (value == longVal.toDouble()) longVal.toString() else value.toString()
    }
}

fun findLibraryItemForReadingOrderEntry(
    seriesName: String,
    tomeNumber: String,
    title: String,
    libraryItems: List<ComicLibraryItem>,
): ComicLibraryItem? = LibraryMatchIndex(libraryItems).match(
    ComicReadingOrderEntryDto(
        uid = "",
        comicKey = null,
        seriesName = seriesName,
        tomeNumber = tomeNumber,
        title = title,
    ),
)

fun findMatchingSavedReadingOrder(
    orders: List<ComicReadingOrderDto>,
    seriesItems: List<ComicLibraryItem>,
): ComicReadingOrderDto? {
    if (orders.isEmpty() || seriesItems.isEmpty()) return null
    val index = LibraryMatchIndex(seriesItems)
    return orders.firstOrNull { ord ->
        ord.deletedAt == null && ord.entries.any { entry -> index.match(entry) != null }
    }
}

fun hasDistinctChronologicalOrder(order: ComicReadingOrderDto): Boolean {
    if (order.entries.size < 2) return false
    if (order.entries.any { it.timelineOrder != null || it.eraLabel.isNotBlank() }) return true
    val pubOrder = resolveReadingOrderEntries(order, emptyList(), orderMode = ComicReadingOrderMode.PUBLICATION).map { it.entry.uid }
    val chrOrder = resolveReadingOrderEntries(order, emptyList(), orderMode = ComicReadingOrderMode.CHRONOLOGICAL).map { it.entry.uid }
    return pubOrder != chrOrder
}

fun resolveReadingOrderEntries(
    order: ComicReadingOrderDto,
    libraryItems: List<ComicLibraryItem>,
    orderMode: ComicReadingOrderMode? = null,
): List<ResolvedReadingOrderItem> =
    resolveReadingOrderEntries(order, LibraryMatchIndex(libraryItems), orderMode = orderMode)

private fun resolveReadingOrderEntries(
    order: ComicReadingOrderDto,
    index: LibraryMatchIndex,
    orderMode: ComicReadingOrderMode? = null,
): List<ResolvedReadingOrderItem> {
    val matched = order.entries.map { entry ->
        val item = index.match(entry)
        entry to item
    }

    val filtered = if (order.includeMissing) {
        matched
    } else {
        matched.filter { (_, item) -> item != null }
    }

    val effectiveSort = when (orderMode) {
        ComicReadingOrderMode.PUBLICATION -> ComicReadingOrderDto.SORT_RULE_DATE
        ComicReadingOrderMode.CHRONOLOGICAL -> ComicReadingOrderDto.SORT_RULE_CHRONOLOGICAL
        null -> order.sortRule
    }

    val sorted = when (effectiveSort) {
        ComicReadingOrderDto.SORT_RULE_SERIES -> filtered.sortedWith(
            compareBy<Pair<ComicReadingOrderEntryDto, ComicLibraryItem?>>(
                { normalizeComicSearchText(it.first.seriesName) },
                { parseNumericTome(it.first.tomeNumber) ?: Double.MAX_VALUE },
                { it.first.manualOrder },
                { it.first.title.lowercase() },
            ),
        )
        ComicReadingOrderDto.SORT_RULE_MANUAL -> filtered.sortedWith(
            compareBy<Pair<ComicReadingOrderEntryDto, ComicLibraryItem?>>(
                { it.first.manualOrder },
                { normalizeComicSearchText(it.first.seriesName) },
                { parseNumericTome(it.first.tomeNumber) ?: Double.MAX_VALUE },
            ),
        )
        ComicReadingOrderDto.SORT_RULE_CHRONOLOGICAL -> filtered.sortedWith(
            compareBy<Pair<ComicReadingOrderEntryDto, ComicLibraryItem?>>(
                { it.first.timelineOrder ?: it.first.manualOrder },
                { it.first.manualOrder },
                { val k = normalizeOrderDateKey(it.first.releaseDateIso); if (k.isEmpty()) "9999-99-99" else k },
                { normalizeComicSearchText(it.first.seriesName) },
                { parseNumericTome(it.first.tomeNumber) ?: Double.MAX_VALUE },
            ),
        )
        else -> filtered.sortedWith(
            compareBy<Pair<ComicReadingOrderEntryDto, ComicLibraryItem?>>(
                { val k = normalizeOrderDateKey(it.first.releaseDateIso); if (k.isEmpty()) "9999-99-99" else k },
                { it.first.manualOrder },
                { normalizeComicSearchText(it.first.seriesName) },
                { parseNumericTome(it.first.tomeNumber) ?: Double.MAX_VALUE },
            ),
        )
    }

    return sorted.mapIndexed { idx, (entry, item) ->
        val displaySeries = cleanComicDisplayTitle(
            entry.seriesName.ifBlank { item?.effectiveSeries.orEmpty() },
        ).ifBlank { "?" }
        val seriesKey = normalizeComicSearchText(displaySeries).ifBlank { displaySeries.lowercase() }
        val displayTitle = cleanComicDisplayTitle(
            entry.title.ifBlank { item?.effectiveTitle.orEmpty() },
        ).ifBlank { displaySeries }
        val displayIssue = entry.tomeNumber.ifBlank { item?.effectiveIssueNumber.orEmpty() }
        val isRead = item?.progress?.isRead ?: entry.markedRead
        val isInProgress = item != null && item.readStatus == ComicReadStatus.READING
        ResolvedReadingOrderItem(
            entry = entry,
            position = idx + 1,
            libraryItem = item,
            isRead = isRead,
            isInProgress = isInProgress,
            seriesKey = seriesKey,
            displaySeries = displaySeries,
            displayTitle = displayTitle,
            displayIssue = displayIssue,
        )
    }
}

/**
 * Computes the series-aware greedy chronological track layout matching the validated mockup:
 * strictly preserves global reading order (`x[i] < x[i+1]`) while guaranteeing zero cover overlap
 * inside every series row.
 */
fun computeReadingOrderTrackLayout(
    items: List<ResolvedReadingOrderItem>,
): ReadingOrderTrackLayout {
    if (items.isEmpty()) {
        return ReadingOrderTrackLayout(
            placements = emptyList(),
            totalWidthDp = 0f,
            coverWidthDp = 46f,
            coverHeightDp = 66f,
            seriesRows = emptyList(),
        )
    }

    val rowBuilder = LinkedHashMap<String, MutableList<ResolvedReadingOrderItem>>()
    for (item in items) {
        rowBuilder.getOrPut(item.seriesKey) { mutableListOf() }.add(item)
    }

    val seriesRows = rowBuilder.entries.map { (key, rowItems) ->
        ReadingOrderSeriesRow(
            seriesKey = key,
            displayName = rowItems.first().displaySeries,
            coverItem = rowItems.firstOrNull { it.libraryItem != null }?.libraryItem,
            totalCount = rowItems.size,
            readCount = rowItems.count { it.isRead },
            ownedCount = rowItems.count { it.isOwned },
        )
    }
    val rowIndexByKey = seriesRows.withIndex().associate { (i, row) -> row.seriesKey to i }

    val isDense = seriesRows.size >= 4
    val coverW = if (isDense) 40f else 46f
    val coverH = if (isDense) 58f else 66f
    val gapSame = if (isDense) 48f else 54f
    val gapDiff = if (isDense) 22f else 28f
    val startPad = 14f
    val endPad = 24f

    val lastXBySeries = HashMap<Int, Float>(seriesRows.size * 2)
    var lastX = startPad - gapDiff
    val placements = ArrayList<ReadingOrderTrackPlacement>(items.size)

    for (i in items.indices) {
        val rowIdx = rowIndexByKey[items[i].seriesKey] ?: 0
        val minDiffX = lastX + gapDiff
        val prevSameX = lastXBySeries[rowIdx]
        val x = if (prevSameX != null) {
            maxOf(minDiffX, prevSameX + gapSame)
        } else {
            minDiffX
        }
        val finalX = maxOf(startPad, x)
        lastX = finalX
        lastXBySeries[rowIdx] = finalX
        placements += ReadingOrderTrackPlacement(
            itemIndex = i,
            seriesRowIndex = rowIdx,
            xDp = finalX,
        )
    }

    val totalWidthDp = lastX + coverW + endPad
    return ReadingOrderTrackLayout(
        placements = placements,
        totalWidthDp = totalWidthDp,
        coverWidthDp = coverW,
        coverHeightDp = coverH,
        seriesRows = seriesRows,
    )
}

fun findFrontierIndex(items: List<ResolvedReadingOrderItem>): Int {
    if (items.isEmpty()) return 0
    val firstUnread = items.indexOfFirst { !it.isRead }
    return if (firstUnread >= 0) firstUnread else items.lastIndex
}

@OptIn(ExperimentalUuidApi::class)
fun buildReadingOrderFromSeriesGroups(
    id: String,
    title: String,
    groups: List<ComicSeriesGroup>,
    sortRule: String,
    includeMissing: Boolean,
    preservedMissing: List<ComicReadingOrderEntryDto> = emptyList(),
    sourceNoteUuid: String? = null,
    syncNoteRead: Boolean = false,
): ComicReadingOrderDto {
    var orderCursor = 0
    val ownedEntries = groups.flatMap { group ->
        val cleanSeries = cleanComicDisplayTitle(group.seriesName)
        group.items.map { item ->
            val year = item.effectiveMetadata?.year ?: extractYearFromComicTitle(item.effectiveTitle)
            ComicReadingOrderEntryDto(
                uid = "k_${item.storedName}_${orderCursor}",
                comicKey = item.storedName,
                seriesName = cleanSeries,
                tomeNumber = item.effectiveIssueNumber.orEmpty(),
                title = cleanComicDisplayTitle(item.effectiveTitle),
                subSeries = "",
                releaseDateIso = year?.toString().orEmpty(),
                markedRead = item.progress.isRead,
                manualOrder = orderCursor++,
            )
        }
    }
    val preservedKeys = HashSet<Pair<String, Int>>(preservedMissing.size * 2)
    for (missing in preservedMissing) {
        val tomeInt = missing.tomeNumber.trim().removePrefix("#").trimStart('0').toIntOrNull()
        if (tomeInt != null && tomeInt > 0) {
            preservedKeys.add(normalizeComicSearchText(missing.seriesName) to tomeInt)
        }
    }
    val autoMissingEntries = if (includeMissing) {
        buildList {
            for (group in groups) {
                if (group.isStandaloneBucket) continue
                val cleanSeries = cleanComicDisplayTitle(group.seriesName)
                val seriesNorm = normalizeComicSearchText(cleanSeries)
                for (entry in buildSeriesVolumeEntries(group)) {
                    if (entry !is ComicSeriesVolumeEntry.Missing) continue
                    if ((seriesNorm to entry.issueNumber) in preservedKeys) continue
                    add(
                        ComicReadingOrderEntryDto(
                            uid = "gap_${seriesNorm}_${entry.issueNumber}",
                            comicKey = null,
                            seriesName = cleanSeries,
                            tomeNumber = entry.issueNumber.toString(),
                            title = "$cleanSeries #${entry.issueNumber}",
                            subSeries = "",
                            releaseDateIso = "",
                            markedRead = false,
                            manualOrder = orderCursor++,
                        ),
                    )
                }
            }
        }
    } else {
        emptyList()
    }
    val missingEntries = preservedMissing.map { missing ->
        missing.copy(
            uid = missing.uid.ifBlank { "m_${Uuid.random()}" },
            manualOrder = orderCursor++,
        )
    }
    return ComicReadingOrderDto(
        id = id.ifBlank { "ro_${Uuid.random()}" },
        title = title.trim().ifBlank { groups.firstOrNull()?.let { cleanComicDisplayTitle(it.seriesName) }.orEmpty() },
        sortRule = sortRule,
        includeMissing = includeMissing,
        sourceNoteUuid = sourceNoteUuid,
        syncNoteRead = syncNoteRead,
        entries = ownedEntries + autoMissingEntries + missingEntries,
    )
}

fun buildAdHocSeriesReadingOrder(group: ComicSeriesGroup): ComicReadingOrderDto =
    buildReadingOrderFromSeriesGroups(
        id = "adhoc|${group.uniqueKey}",
        title = cleanComicDisplayTitle(group.seriesName),
        groups = listOf(group),
        sortRule = ComicReadingOrderDto.SORT_RULE_SERIES,
        includeMissing = true,
    )

data class FolderReadingOrderItem(
    val order: ComicReadingOrderDto,
    val resolvedItems: List<ResolvedReadingOrderItem>,
    val frontierItem: ResolvedReadingOrderItem?,
    val readCount: Int,
    val totalCount: Int,
    val coverItems: List<ComicLibraryItem>,
) {
    val seriesCount: Int
        get() = resolvedItems.mapTo(HashSet(resolvedItems.size)) { it.seriesKey }.size.coerceAtLeast(1)
}

/**
 * Selects a compact chronological slice around [frontierItem] (aiming for 3 prior items before
 * the active frontier, clamped cleanly to the bounds of [resolvedItems]) for the folder banner.
 */
fun selectFolderBannerWindow(
    resolvedItems: List<ResolvedReadingOrderItem>,
    frontierItem: ResolvedReadingOrderItem?,
    maxItems: Int = 9,
): List<ResolvedReadingOrderItem> {
    if (resolvedItems.isEmpty() || maxItems <= 0) return emptyList()
    if (resolvedItems.size <= maxItems) return resolvedItems
    val frontierIdx = frontierItem?.entry?.uid?.let { uid ->
        resolvedItems.indexOfFirst { it.entry.uid == uid }.takeIf { it >= 0 }
    } ?: resolvedItems.indexOfFirst { !it.isRead }.let { if (it >= 0) it else resolvedItems.lastIndex }
    val start = (frontierIdx - 3).coerceIn(0, resolvedItems.size - maxItems)
    return resolvedItems.subList(start, start + maxItems)
}

/**
 * Finds saved reading orders that meaningfully cover the comics inside a Collection folder
 * (at least 2 owned entries inside the folder, or the single entry if it is a 1-issue order).
 */
fun findFolderReadingOrders(
    orders: List<ComicReadingOrderDto>,
    folderItems: List<ComicLibraryItem>,
    allItems: List<ComicLibraryItem>,
): List<FolderReadingOrderItem> {
    if (orders.isEmpty() || folderItems.isEmpty()) return emptyList()
    val folderUniqueKeys = folderItems.mapTo(HashSet(folderItems.size)) { it.uniqueKey }
    val folderStoredNames = folderItems.mapTo(HashSet(folderItems.size)) { it.storedName }
    val matchIndex = LibraryMatchIndex(allItems)
    val matches = mutableListOf<Pair<Int, FolderReadingOrderItem>>()

    for (order in orders) {
        if (order.deletedAt != null) continue
        val resolved = resolveReadingOrderEntries(order, matchIndex)
        if (resolved.isEmpty()) continue
        var ownedInFolder = 0
        var ownedTotal = 0
        for (item in resolved) {
            val lib = item.libraryItem ?: continue
            ownedTotal++
            if (lib.uniqueKey in folderUniqueKeys || lib.storedName in folderStoredNames) {
                ownedInFolder++
            }
        }
        val qualifies = ownedInFolder >= 2 || (ownedInFolder == 1 && ownedTotal == 1)
        if (!qualifies) continue

        val readCount = resolved.count { it.isRead }
        val frontierIdx = resolved.indexOfFirst { !it.isRead }.let { if (it >= 0) it else resolved.lastIndex.coerceAtLeast(0) }
        val frontierItem = resolved.getOrNull(frontierIdx)

        val picked = mutableListOf<ComicLibraryItem>()
        val pickedKeys = mutableSetOf<String>()
        val pickedSeries = mutableSetOf<String>()

        frontierItem?.libraryItem?.let { lib ->
            picked += lib
            pickedKeys += lib.uniqueKey
            pickedSeries += frontierItem.seriesKey
        }
        val ownedResolved = resolved.filter { it.libraryItem != null }
        val orderedCandidates = ownedResolved.filter { it.libraryItem?.coverPosterPath != null } +
            ownedResolved.filter { it.libraryItem?.coverPosterPath == null }
        for (cand in orderedCandidates) {
            if (picked.size >= 3) break
            val lib = cand.libraryItem ?: continue
            if (lib.uniqueKey in pickedKeys || cand.seriesKey in pickedSeries) continue
            picked += lib
            pickedKeys += lib.uniqueKey
            pickedSeries += cand.seriesKey
        }
        for (cand in orderedCandidates) {
            if (picked.size >= 3) break
            val lib = cand.libraryItem ?: continue
            if (lib.uniqueKey in pickedKeys) continue
            picked += lib
            pickedKeys += lib.uniqueKey
        }

        matches += ownedInFolder to FolderReadingOrderItem(
            order = order,
            resolvedItems = resolved,
            frontierItem = frontierItem,
            readCount = readCount,
            totalCount = resolved.size,
            coverItems = picked,
        )
    }

    return matches
        .sortedWith(compareByDescending<Pair<Int, FolderReadingOrderItem>> { it.first }.thenBy { it.second.order.title.lowercase() })
        .map { it.second }
}
