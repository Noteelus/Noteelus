package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.data.drive.ComicHiddenSyncBridge
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.concurrent.Volatile
import kotlin.time.Clock

private const val PREFIX_SOURCE = "source|"
private const val PREFIX_FOLDER = "folder|"
private const val PREFIX_SERIES = "series|"
private const val PREFIX_COMIC = "comic|"

enum class ComicHiddenRuleKind {
    SOURCE,
    FOLDER,
    SERIES,
    COMIC,
}

fun hiddenRuleKindOf(key: String): ComicHiddenRuleKind = when {
    key.startsWith(PREFIX_SOURCE) -> ComicHiddenRuleKind.SOURCE
    key.startsWith(PREFIX_FOLDER) -> ComicHiddenRuleKind.FOLDER
    key.startsWith(PREFIX_SERIES) -> ComicHiddenRuleKind.SERIES
    else -> ComicHiddenRuleKind.COMIC
}

fun normalizeHiddenSegment(raw: String): String {
    val norm = normalizeComicSearchText(raw)
    if (norm.isNotEmpty()) return norm
    val cleaned = if (raw.any { it in '\u0300'..'\u036F' }) {
        buildString(raw.length) {
            for (ch in raw) {
                if (ch !in '\u0300'..'\u036F') append(ch)
            }
        }
    } else {
        raw
    }
    return cleaned.trim().lowercase()
}

fun hiddenSourceKey(sourceDisplayName: String): String =
    "$PREFIX_SOURCE${normalizeHiddenSegment(sourceDisplayName)}"

fun hiddenFolderKey(sourceDisplayName: String, relativeSegments: List<String>): String {
    val cleanSegments = relativeSegments.mapNotNull { seg ->
        normalizeHiddenSegment(seg).takeIf { it.isNotEmpty() }
    }
    if (cleanSegments.isEmpty()) return hiddenSourceKey(sourceDisplayName)
    return "$PREFIX_FOLDER${normalizeHiddenSegment(sourceDisplayName)}/${cleanSegments.joinToString("/")}"
}

fun hiddenSeriesKey(seriesName: String): String =
    "$PREFIX_SERIES${normalizeHiddenSegment(seriesName)}"

fun hiddenComicKey(storedName: String): String =
    "$PREFIX_COMIC$storedName"

private fun parentSegmentsOfRelativePath(relativePath: String?): List<String> {
    if (relativePath.isNullOrBlank()) return emptyList()
    val parts = relativePath.split('/', '\\')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (parts.size <= 1) return emptyList()
    return parts.subList(0, parts.size - 1)
}

private fun hasMultipleSourcesIn(items: List<ComicLibraryItem>): Boolean {
    var firstId: String? = null
    for (i in items.indices) {
        val item = items[i]
        if (!item.isExternal) continue
        val id = item.externalSourceId ?: continue
        if (firstId == null) {
            firstId = id
        } else if (id != firstId) {
            return true
        }
    }
    return false
}

/**
 * Resolves a portable `(ruleKey, displayLabel)` for a folder path using the external items inside
 * it so hiding a subfolder works identically whether 1 or multiple external sources are attached.
 */
fun resolveFolderHiddenRule(
    folderPath: List<String>,
    folderItems: List<ComicLibraryItem>,
    allItems: List<ComicLibraryItem>,
    hasMultipleSources: Boolean? = null,
): Pair<String, String>? {
    if (folderPath.isEmpty() || folderItems.isEmpty()) return null
    var sourceName: String? = null
    for (i in folderItems.indices) {
        val item = folderItems[i]
        if (item.isExternal) {
            sourceName = item.originLabel
            break
        }
    }
    if (sourceName == null) return null
    val multiSource = hasMultipleSources ?: hasMultipleSourcesIn(allItems)
    val label = folderPath.joinToString(" / ")
    return if (multiSource && folderPath.first().equals(sourceName, ignoreCase = true)) {
        val relSegs = folderPath.drop(1)
        if (relSegs.isEmpty()) {
            hiddenSourceKey(sourceName) to sourceName
        } else {
            hiddenFolderKey(sourceName, relSegs) to label
        }
    } else {
        hiddenFolderKey(sourceName, folderPath) to label
    }
}

fun resolveFolderNodeHiddenRule(
    node: ComicFolderNode,
    allItems: List<ComicLibraryItem>,
    hasMultipleSources: Boolean? = null,
): Pair<String, String>? = resolveFolderHiddenRule(node.path, node.items, allItems, hasMultipleSources)

/**
 * Resolves a portable `(ruleKey, displayLabel)` for a series or leaf folder.
 * When browsing a leaf folder (`folderPath` non-empty) containing external items, hides the whole
 * folder so future files added there are hidden even if their embedded `ComicInfo.xml` differs.
 */
fun resolveSeriesHiddenRule(
    group: ComicSeriesGroup,
    folderPath: List<String>?,
    allItems: List<ComicLibraryItem>,
    hasMultipleSources: Boolean? = null,
): Pair<String, String> {
    if (!folderPath.isNullOrEmpty() && group.items.any { it.isExternal }) {
        resolveFolderHiddenRule(folderPath, group.items, allItems, hasMultipleSources)?.let { return it }
    }
    return hiddenSeriesKey(group.seriesName) to group.seriesName
}

/**
 * Immutable, pre-indexed matcher evaluating strict hierarchical hidden rules:
 * `source` -> `folder` (recursive) -> `series` -> `comic`.
 */
class ComicHiddenMatcher(
    val activeKeys: Set<String> = emptySet(),
) {
    private val sourceKeys: Set<String>
    private val folderPathsBySource: Map<String, Set<String>>
    private val seriesKeys: Set<String>
    private val comicKeys: Set<String>

    init {
        val sources = HashSet<String>()
        val folders = HashMap<String, HashSet<String>>()
        val series = HashSet<String>()
        val comics = HashSet<String>()
        for (raw in activeKeys) {
            when {
                raw.startsWith(PREFIX_SOURCE) -> {
                    val norm = raw.removePrefix(PREFIX_SOURCE).trim()
                    if (norm.isNotEmpty()) sources.add(norm)
                }
                raw.startsWith(PREFIX_FOLDER) -> {
                    val body = raw.removePrefix(PREFIX_FOLDER)
                    val slash = body.indexOf('/')
                    if (slash > 0 && slash + 1 < body.length) {
                        val normSource = body.substring(0, slash).trim()
                        val relPath = body.substring(slash + 1).trim('/').trim()
                        if (normSource.isNotEmpty() && relPath.isNotEmpty()) {
                            folders.getOrPut(normSource) { HashSet() }.add(relPath)
                        }
                    }
                }
                raw.startsWith(PREFIX_SERIES) -> {
                    val norm = raw.removePrefix(PREFIX_SERIES).trim()
                    if (norm.isNotEmpty()) series.add(norm)
                }
                raw.startsWith(PREFIX_COMIC) -> {
                    val stored = raw.removePrefix(PREFIX_COMIC)
                    if (stored.isNotEmpty()) comics.add(stored)
                }
            }
        }
        sourceKeys = sources
        folderPathsBySource = folders
        seriesKeys = series
        comicKeys = comics
    }

    val isEmpty: Boolean
        get() = sourceKeys.isEmpty() && folderPathsBySource.isEmpty() && seriesKeys.isEmpty() && comicKeys.isEmpty()

    fun isDirectlyHidden(key: String): Boolean = key in activeKeys

    fun isSourceHidden(sourceDisplayName: String): Boolean {
        if (sourceKeys.isEmpty()) return false
        return normalizeHiddenSegment(sourceDisplayName) in sourceKeys
    }

    fun isFolderHidden(sourceDisplayName: String, relativePath: String?): Boolean {
        if (sourceKeys.isEmpty() && folderPathsBySource.isEmpty()) return false
        val normSource = normalizeHiddenSegment(sourceDisplayName)
        if (normSource in sourceKeys) return true
        val hiddenFolders = folderPathsBySource[normSource] ?: return false
        val parentSegs = parentSegmentsOfRelativePath(relativePath)
        if (parentSegs.isEmpty()) return false
        val prefix = StringBuilder(relativePath?.length ?: 32)
        for (i in parentSegs.indices) {
            val seg = normalizeHiddenSegment(parentSegs[i])
            if (seg.isEmpty()) continue
            if (prefix.isNotEmpty()) prefix.append('/')
            prefix.append(seg)
            if (prefix.toString() in hiddenFolders) return true
        }
        return false
    }

    fun isItemHidden(item: ComicLibraryItem): Boolean {
        if (isEmpty) return false
        if (item.storedName in comicKeys) return true
        if (seriesKeys.isNotEmpty()) {
            val normSeries = item.normalizedSeries
            if (normSeries.isNotEmpty() && normSeries in seriesKeys) return true
        }
        if (item.isExternal && isFolderHidden(item.originLabel, item.externalRelativePath)) return true
        return false
    }

    /**
     * Stateful per-snapshot evaluator that caches source and parent-folder lookups so scanning
     * tens of thousands of external items normalizes each distinct folder path once.
     */
    inner class BatchEvaluator internal constructor() {
        private val sourceHiddenCache = HashMap<String, Boolean>(4)
        private val foldersForSourceCache = HashMap<String, Set<String>?>(4)
        private val folderHiddenBySourceAndParent = HashMap<String, HashMap<String, Boolean>>(4)

        fun isItemHidden(item: ComicLibraryItem): Boolean {
            if (this@ComicHiddenMatcher.isEmpty) return false
            if (item.storedName in comicKeys) return true
            if (seriesKeys.isNotEmpty()) {
                val normSeries = item.normalizedSeries
                if (normSeries.isNotEmpty() && normSeries in seriesKeys) return true
            }
            if (item.isExternal && isFolderHiddenCached(item.originLabel, item.externalRelativePath)) return true
            return false
        }

        fun isFolderHiddenCached(sourceDisplayName: String, relativePath: String?): Boolean {
            if (sourceKeys.isEmpty() && folderPathsBySource.isEmpty()) return false
            val sourceHidden = sourceHiddenCache.getOrPut(sourceDisplayName) {
                sourceKeys.isNotEmpty() && normalizeHiddenSegment(sourceDisplayName) in sourceKeys
            }
            if (sourceHidden) return true
            val hiddenFolders = foldersForSourceCache.getOrPut(sourceDisplayName) {
                folderPathsBySource[normalizeHiddenSegment(sourceDisplayName)]
            } ?: return false
            if (relativePath.isNullOrBlank()) return false
            val slash = maxOf(relativePath.lastIndexOf('/'), relativePath.lastIndexOf('\\'))
            if (slash <= 0) return false
            val parentDir = relativePath.substring(0, slash)
            val parentCache = folderHiddenBySourceAndParent.getOrPut(sourceDisplayName) { HashMap() }
            return parentCache.getOrPut(parentDir) {
                val prefix = StringBuilder(parentDir.length)
                var start = 0
                val len = parentDir.length
                while (start <= len) {
                    var end = start
                    while (end < len && parentDir[end] != '/' && parentDir[end] != '\\') {
                        end++
                    }
                    if (end > start) {
                        val rawSeg = parentDir.substring(start, end).trim()
                        if (rawSeg.isNotEmpty()) {
                            val seg = normalizeHiddenSegment(rawSeg)
                            if (seg.isNotEmpty()) {
                                if (prefix.isNotEmpty()) prefix.append('/')
                                prefix.append(seg)
                                if (prefix.toString() in hiddenFolders) return@getOrPut true
                            }
                        }
                    }
                    start = end + 1
                }
                false
            }
        }
        fun isExternalEntryHidden(
            entry: ComicExternalIndexEntry,
            sourceDisplayName: String,
            savedState: ComicReadingStateEntity?,
        ): Boolean {
            if (this@ComicHiddenMatcher.isEmpty) return false
            if (entry.key in comicKeys) return true
            if (isFolderHiddenCached(sourceDisplayName, entry.relativePath)) return true
            if (seriesKeys.isNotEmpty()) {
                val series = savedState?.seriesOverride?.takeIf { it.isNotBlank() }
                    ?: entry.metadata?.series?.takeIf { it.isNotBlank() }
                    ?: inferComicSeriesAndIssue(entry.fileName).first
                    ?: entry.parentFolderName?.takeIf { it.isNotBlank() }
                if (!series.isNullOrBlank() && normalizeHiddenSegment(series) in seriesKeys) {
                    return true
                }
            }
            return false
        }
    }

    fun createBatchEvaluator(): BatchEvaluator = BatchEvaluator()

    fun isExternalEntryHidden(
        entry: ComicExternalIndexEntry,
        sourceDisplayName: String,
        savedState: ComicReadingStateEntity?,
    ): Boolean {
        if (isEmpty) return false
        if (entry.key in comicKeys) return true
        if (isFolderHidden(sourceDisplayName, entry.relativePath)) return true
        if (seriesKeys.isNotEmpty()) {
            val series = savedState?.seriesOverride?.takeIf { it.isNotBlank() }
                ?: entry.metadata?.series?.takeIf { it.isNotBlank() }
                ?: inferComicSeriesAndIssue(entry.fileName).first
                ?: entry.parentFolderName?.takeIf { it.isNotBlank() }
            if (!series.isNullOrBlank() && normalizeHiddenSegment(series) in seriesKeys) {
                return true
            }
        }
        return false
    }

    fun isComicDirectlyHidden(storedName: String): Boolean = hiddenComicKey(storedName) in activeKeys

    fun isInheritedHiddenForComic(item: ComicLibraryItem): Boolean {
        if (isEmpty) return false
        if (seriesKeys.isNotEmpty()) {
            val normSeries = item.normalizedSeries
            if (normSeries.isNotEmpty() && normSeries in seriesKeys) return true
        }
        return item.isExternal && isFolderHidden(item.originLabel, item.externalRelativePath)
    }

    fun isReadingOrderHidden(
        order: ComicReadingOrderDto,
        allItems: List<ComicLibraryItem>,
    ): Boolean {
        if (isEmpty || order.entries.isEmpty()) return false
        val batch = createBatchEvaluator()
        val byStoredName = HashMap<String, ComicLibraryItem>(allItems.size * 2)
        for (item in allItems) {
            if (item.storedName !in byStoredName) byStoredName[item.storedName] = item
        }
        val matchIndex = lazy(LazyThreadSafetyMode.NONE) { LibraryMatchIndex(allItems) }
        var resolvedAny = false
        var allHidden = true
        for (entry in order.entries) {
            val key = entry.comicKey?.takeIf { it.isNotBlank() }
            val item = (key?.let { byStoredName[it] }) ?: matchIndex.value.match(entry) ?: continue
            resolvedAny = true
            if (!batch.isItemHidden(item)) {
                allHidden = false
                break
            }
        }
        return resolvedAny && allHidden
    }

    fun filterReadingOrders(
        orders: List<ComicReadingOrderDto>,
        allItems: List<ComicLibraryItem>,
    ): List<ComicReadingOrderDto> {
        if (isEmpty || orders.isEmpty()) return orders
        val batch = createBatchEvaluator()
        val byStoredName = HashMap<String, ComicLibraryItem>(allItems.size * 2)
        val hiddenKeys = HashSet<String>()
        for (item in allItems) {
            if (item.storedName !in byStoredName) byStoredName[item.storedName] = item
            if (batch.isItemHidden(item)) hiddenKeys.add(item.uniqueKey)
        }
        if (hiddenKeys.isEmpty()) return orders
        val matchIndex = lazy(LazyThreadSafetyMode.NONE) { LibraryMatchIndex(allItems) }
        val result = ArrayList<ComicReadingOrderDto>(orders.size)
        for (order in orders) {
            if (order.entries.isEmpty()) {
                result += order
                continue
            }
            var resolvedAny = false
            var allHidden = true
            val visibleEntries = ArrayList<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto>(order.entries.size)
            for (entry in order.entries) {
                val key = entry.comicKey?.takeIf { it.isNotBlank() }
                val resolved = (key?.let { byStoredName[it] }) ?: matchIndex.value.match(entry)
                if (resolved == null) {
                    visibleEntries += entry
                } else {
                    resolvedAny = true
                    if (resolved.uniqueKey !in hiddenKeys) {
                        allHidden = false
                        visibleEntries += entry
                    }
                }
            }
            if (resolvedAny && allHidden) continue
            if (visibleEntries.isEmpty()) continue
            result += if (visibleEntries.size == order.entries.size) order else order.copy(entries = visibleEntries)
        }
        return result
    }

    /**
     * Checks whether a semantic vector row (`ownerUuid` formatted like `series|<SeriesName>` or
     * `album|<uniqueKey>`) belongs to a hidden item/series so LAN semantic exports never leak it.
     */
    fun isSemanticOwnerHidden(ownerUuid: String): Boolean {
        if (isEmpty) return false
        return when {
            ownerUuid.startsWith("series|") -> {
                val seriesName = ownerUuid.removePrefix("series|")
                normalizeHiddenSegment(seriesName) in seriesKeys
            }
            ownerUuid.startsWith("album|ext|") -> {
                val rest = ownerUuid.removePrefix("album|ext|")
                val parts = rest.split('|')
                val relPath = parts.getOrNull(1)
                val stored = parts.getOrNull(2)
                (stored != null && stored in comicKeys) ||
                    (relPath != null && folderPathsBySource.values.any { set ->
                        val normParent = parentSegmentsOfRelativePath(relPath)
                            .map(::normalizeHiddenSegment)
                            .filter { it.isNotEmpty() }
                            .joinToString("/")
                        normParent.isNotEmpty() && set.any { prefix ->
                            normParent == prefix || normParent.startsWith("$prefix/")
                        }
                    })
            }
            ownerUuid.startsWith("album|int|") -> {
                val stored = ownerUuid.removePrefix("album|int|")
                stored in comicKeys
            }
            else -> false
        }
    }

    companion object {
        val EMPTY = ComicHiddenMatcher(emptySet())
    }
}

private val comicHiddenRulesJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Holds hidden (« Masqués ») collection, series, and comic rules with LWW timestamps and syncs
 * them through Google Drive (`comics-state.json`) via [ComicHiddenSyncBridge].
 */
class ComicHiddenStore(
    private val preferences: ComicReaderPreferences?,
    private val clock: Clock = Clock.System,
    private val onChanged: () -> Unit = {},
    private val persistScope: CoroutineScope? = null,
) : ComicHiddenSyncBridge {

    private val entriesState = MutableStateFlow(loadInitialEntries())
    private val activeRulesState = MutableStateFlow(activeRulesOf(entriesState.value))
    private val activeKeysState = MutableStateFlow(activeKeysOf(entriesState.value))
    private val matcherState = MutableStateFlow(ComicHiddenMatcher(activeKeysState.value))
    private val persistMutex = Mutex()
    @Volatile
    private var pendingPersistSnapshot: Map<String, ComicHiddenRuleDto>? = null

    val entries: StateFlow<Map<String, ComicHiddenRuleDto>> = entriesState.asStateFlow()
    val activeRules: StateFlow<List<ComicHiddenRuleDto>> = activeRulesState.asStateFlow()
    val activeKeys: StateFlow<Set<String>> = activeKeysState.asStateFlow()
    val matcher: StateFlow<ComicHiddenMatcher> = matcherState.asStateFlow()

    private fun loadInitialEntries(): Map<String, ComicHiddenRuleDto> {
        val raw = preferences?.loadHiddenRulesSyncJson() ?: return emptyMap()
        val decoded = runCatching {
            comicHiddenRulesJson.decodeFromString(
                ListSerializer(ComicHiddenRuleDto.serializer()),
                raw,
            )
        }.getOrDefault(emptyList())
        val map = LinkedHashMap<String, ComicHiddenRuleDto>(decoded.size)
        for (dto in decoded) {
            if (dto.key.isNotBlank()) map[dto.key] = dto
        }
        return map
    }

    private fun activeRulesOf(map: Map<String, ComicHiddenRuleDto>): List<ComicHiddenRuleDto> =
        map.values
            .filter { it.hidden }
            .sortedWith(
                compareBy<ComicHiddenRuleDto> { hiddenRuleKindOf(it.key).ordinal }
                    .thenBy { it.label.ifBlank { it.key }.lowercase() },
            )

    private fun activeKeysOf(map: Map<String, ComicHiddenRuleDto>): Set<String> =
        map.values.asSequence().filter { it.hidden }.map { it.key }.toCollection(LinkedHashSet())

    private fun publish(next: Map<String, ComicHiddenRuleDto>, persistAndNotify: Boolean) {
        entriesState.value = next
        activeRulesState.value = activeRulesOf(next)
        val keys = activeKeysOf(next)
        activeKeysState.value = keys
        matcherState.value = if (keys.isEmpty()) ComicHiddenMatcher.EMPTY else ComicHiddenMatcher(keys)
        schedulePersist(next)
        if (persistAndNotify) {
            onChanged()
        }
    }

    private fun schedulePersist(map: Map<String, ComicHiddenRuleDto>) {
        if (preferences == null) return
        val scope = persistScope
        if (scope == null) {
            persistSync(map)
            return
        }
        pendingPersistSnapshot = map
        scope.launch(IoDispatcher) {
            persistMutex.withLock {
                while (true) {
                    val snap = pendingPersistSnapshot ?: break
                    pendingPersistSnapshot = null
                    persistSync(snap)
                }
            }
        }
    }

    private fun persistSync(map: Map<String, ComicHiddenRuleDto>) {
        val prefs = preferences ?: return
        val encoded = runCatching {
            comicHiddenRulesJson.encodeToString(
                ListSerializer(ComicHiddenRuleDto.serializer()),
                map.values.sortedBy { it.key },
            )
        }.getOrNull() ?: return
        prefs.saveHiddenRulesSyncJson(encoded)
    }

    fun setHidden(key: String, label: String, hidden: Boolean) {
        if (key.isBlank()) return
        val current = entriesState.value
        val prev = current[key]
        if (prev != null && prev.hidden == hidden && (label.isBlank() || prev.label == label)) return
        val now = clock.now().toEpochMilliseconds()
        val next = LinkedHashMap(current)
        next[key] = ComicHiddenRuleDto(
            key = key,
            label = label.ifBlank { prev?.label.orEmpty() },
            hidden = hidden,
            updatedAt = now,
        )
        publish(next, persistAndNotify = true)
    }

    fun hide(key: String, label: String) = setHidden(key, label, hidden = true)

    fun unhide(key: String) = setHidden(key, label = entriesState.value[key]?.label.orEmpty(), hidden = false)

    fun unhideAll() {
        val current = entriesState.value
        if (current.values.none { it.hidden }) return
        val now = clock.now().toEpochMilliseconds()
        val next = LinkedHashMap<String, ComicHiddenRuleDto>(current.size)
        for ((k, dto) in current) {
            next[k] = if (dto.hidden) dto.copy(hidden = false, updatedAt = now) else dto
        }
        publish(next, persistAndNotify = true)
    }

    override suspend fun exportLocalHiddenRules(): List<ComicHiddenRuleDto> =
        entriesState.value.values.sortedBy { it.key }

    override suspend fun applyMergedHiddenRules(merged: List<ComicHiddenRuleDto>): Boolean {
        val nextMap = LinkedHashMap<String, ComicHiddenRuleDto>(merged.size)
        for (dto in merged.sortedBy { it.key }) {
            if (dto.key.isNotBlank()) nextMap[dto.key] = dto
        }
        if (nextMap == entriesState.value) return false
        publish(nextMap, persistAndNotify = false)
        return true
    }
}
