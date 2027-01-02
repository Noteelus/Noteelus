package com.melanoxy.noteelus.app.mcp

import com.melanoxy.noteelus.app.di.getOrNullIfOpen
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeNoNetwork
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.platform.UnsupportedComicExternalFolderAccess
import com.melanoxy.noteelus.data.drive.ComicDriveSyncService
import com.melanoxy.noteelus.data.mcp.McpComicLibraryPort
import com.melanoxy.noteelus.data.mcp.McpToolCallResult
import com.melanoxy.noteelus.data.mcp.bool
import com.melanoxy.noteelus.data.mcp.int
import com.melanoxy.noteelus.data.mcp.str
import com.melanoxy.noteelus.data.notes.lock.ComicHiddenLock
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticMode
import com.melanoxy.noteelus.data.search.semantic.SemanticDriveSyncService
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.feature.comic.ComicBrowseEntry
import com.melanoxy.noteelus.feature.comic.ComicCloudBackingStore
import com.melanoxy.noteelus.feature.comic.ComicExternalLibraryStore
import com.melanoxy.noteelus.feature.comic.ComicHiddenMatcher
import com.melanoxy.noteelus.feature.comic.ComicHiddenStore
import com.melanoxy.noteelus.feature.comic.ComicLibraryFilter
import com.melanoxy.noteelus.feature.comic.ComicLibraryItem
import com.melanoxy.noteelus.feature.comic.ComicLibrarySort
import com.melanoxy.noteelus.feature.comic.ComicMetadataBatchProgress
import com.melanoxy.noteelus.feature.comic.ComicMetadataLookupService
import com.melanoxy.noteelus.feature.comic.ComicReadStatus
import com.melanoxy.noteelus.feature.comic.ComicReaderPreferences
import com.melanoxy.noteelus.feature.comic.ComicReadingOrderStore
import com.melanoxy.noteelus.feature.comic.LibraryWorkspaceSnapshot
import com.melanoxy.noteelus.feature.comic.buildComicFolderView
import com.melanoxy.noteelus.feature.comic.buildComicSemanticSeriesInputs
import com.melanoxy.noteelus.feature.comic.buildLibraryWorkspaceSnapshot
import com.melanoxy.noteelus.feature.comic.cleanComicDisplayTitle
import com.melanoxy.noteelus.feature.comic.findFolderReadingOrders
import com.melanoxy.noteelus.feature.comic.findLibraryItemForReadingOrderEntry
import com.melanoxy.noteelus.feature.comic.groupComicsIntoSeries
import com.melanoxy.noteelus.feature.comic.itemsInsideComicFolder
import com.melanoxy.noteelus.feature.comic.resolveComicLookupLanguage
import com.melanoxy.noteelus.feature.comic.resolveReadingOrderEntries
import com.melanoxy.noteelus.feature.comic.runComicMetadataBatchEnrichment
import com.melanoxy.noteelus.feature.comic.searchComicLibrary
import com.melanoxy.noteelus.feature.comic.selectSeriesNeedingMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.koin.core.Koin
import java.util.Locale

private const val DEFAULT_STANDALONE_LABEL = "Divers"

class DesktopMcpComicLibraryPort(
    private val koin: Koin,
    private val scope: CoroutineScope,
) : McpComicLibraryPort {

    private val externalStore: ComicExternalLibraryStore?
        get() = koin.getOrNullIfOpen()
    private val comicStateRepository: ComicStateRepository?
        get() = koin.getOrNullIfOpen()
    private val readingOrderStore: ComicReadingOrderStore?
        get() = koin.getOrNullIfOpen()
    private val hiddenStore: ComicHiddenStore?
        get() = koin.getOrNullIfOpen()
    private val hiddenLock: ComicHiddenLock?
        get() = koin.getOrNullIfOpen()
    private val comicDriveSync: ComicDriveSyncService?
        get() = koin.getOrNullIfOpen()
    private val semanticDriveSync: SemanticDriveSyncService?
        get() = koin.getOrNullIfOpen()
    private val cloudBackingStore: ComicCloudBackingStore?
        get() = koin.getOrNullIfOpen()
    private val driveAuth: DriveAuth?
        get() = koin.getOrNullIfOpen()
    private val noteFiles: NoteFiles?
        get() = koin.getOrNullIfOpen()
    private val storage: FileStorageManager?
        get() = koin.getOrNullIfOpen()
    private val externalAccess: ComicExternalFolderAccess
        get() = koin.getOrNullIfOpen() ?: UnsupportedComicExternalFolderAccess
    private val comicOpener: ComicBookOpener
        get() = koin.getOrNullIfOpen() ?: UnsupportedComicBookOpener
    private val apiFetcher: NoteeApiFetcher
        get() = koin.getOrNullIfOpen() ?: NoteeNoNetwork
    private val preferences: ComicReaderPreferences?
        get() = koin.getOrNullIfOpen<DeviceSettings>()?.let(::ComicReaderPreferences)

    private val syncJobLock = Any()
    @Volatile
    private var syncPipelineJob: Job? = null
    private val _metadataProgress = MutableStateFlow<ComicMetadataBatchProgress?>(null)
    private val _lastSyncSummary = MutableStateFlow<JsonObject?>(null)

    override val isAvailable: Boolean
        get() = externalStore != null || comicStateRepository != null || readingOrderStore != null

    private fun activeHiddenMatcher(): ComicHiddenMatcher? {
        if (hiddenLock?.state?.value?.isUnlocked == true) return null
        return hiddenStore?.matcher?.value?.takeIf { !it.isEmpty }
    }

    private suspend fun loadSnapshot(
        ensureExternalLoaded: Boolean = true,
        includeHidden: Boolean = false,
    ): LibraryWorkspaceSnapshot {
        val extStore = externalStore
        if (ensureExternalLoaded && extStore != null && !extStore.isLoaded.value) {
            runCatching { extStore.ensureLoadedAndRefresh(autoRefresh = false) }
        }
        val files = runCatching {
            noteFiles?.gallery?.library(noteId = null, place = null, openText = "")?.files.orEmpty()
        }.getOrDefault(emptyList())
        val states = comicStateRepository?.states?.value.orEmpty()
        val extEntries = extStore?.entries?.value.orEmpty()
        val extSources = extStore?.sources?.value.orEmpty().associateBy { it.id }
        val extCovers = extStore?.coverPaths?.value.orEmpty()
        val lanKeys = extStore?.lanAvailableKeys?.value.orEmpty()
        val driveAvailable = cloudBackingStore?.availableCloudFiles?.value?.keys.orEmpty()
        val driveRequested = cloudBackingStore?.requestedKeys?.value.orEmpty()
        val driveTransfers = cloudBackingStore?.transferStates?.value.orEmpty()
        val localStorage = storage
        val posterPaths = HashMap<String, String?>()
        if (localStorage != null) {
            for (f in files) {
                val p = when {
                    runCatching { localStorage.posterFileExists(f.storedName) }.getOrDefault(false) ->
                        localStorage.posterPathOf(f.storedName)
                    runCatching { localStorage.comicCoverExists(f.storedName) }.getOrDefault(false) ->
                        localStorage.comicCoverPathOf(f.storedName)
                    else -> null
                }
                if (p != null) posterPaths[f.storedName] = p
            }
        }
        val snapshot = buildLibraryWorkspaceSnapshot(
            libraryFiles = files,
            externalEntries = extEntries,
            externalSourceById = extSources,
            externalCoverPaths = extCovers,
            comicStates = states,
            comicPosterPaths = posterPaths,
            standaloneOriginLabel = DEFAULT_STANDALONE_LABEL,
            lanAvailableKeys = lanKeys,
            driveBackedKeys = driveAvailable,
            driveRequestedKeys = driveRequested,
            driveTransferStates = driveTransfers,
            hiddenMatcher = activeHiddenMatcher(),
        )
        val matcher = activeHiddenMatcher()
        return if (!includeHidden && matcher != null) {
            val visibleItems = snapshot.items.filterNot { it.isHidden }
            val visibleKeys = visibleItems.mapTo(HashSet(visibleItems.size)) { it.uniqueKey }
            LibraryWorkspaceSnapshot(
                items = visibleItems,
                externalEntryByUniqueKey = snapshot.externalEntryByUniqueKey.filterKeys { it in visibleKeys },
            )
        } else {
            snapshot
        }
    }

    private fun isDriveSignedIn(): Boolean {
        val auth = driveAuth ?: return false
        return auth.account.value is DriveAccount.SignedIn ||
            auth.secondaryAccounts.value.any { it.account is DriveAccount.SignedIn }
    }

    override suspend fun getLibraryStatus(): McpToolCallResult {
        val snapshot = loadSnapshot(ensureExternalLoaded = true)
        val extStore = externalStore
        val prefs = preferences
        val checkedSeries = prefs?.loadMetadataCheckedSeries().orEmpty()
        val pendingTargets = selectSeriesNeedingMetadata(snapshot.items, DEFAULT_STANDALONE_LABEL, checkedSeries)
        val semSettings = SemanticSearchBridge.settingsFlow.value
        val semStats = SemanticSearchBridge.comicStatsFlow.value
        val semProgress = SemanticSearchBridge.comicIndexProgressFlow.value
        val scanProgress = extStore?.indexingProgress?.value
        val metaProg = _metadataProgress.value
        val matcher = activeHiddenMatcher()
        val orders = readingOrderStore?.readingOrders?.value.orEmpty().let { raw ->
            if (matcher != null) {
                val allSnapshot = loadSnapshot(ensureExternalLoaded = false, includeHidden = true)
                matcher.filterReadingOrders(raw, allSnapshot.items)
            } else {
                raw
            }
        }
        val sources = extStore?.sources?.value.orEmpty().let { raw ->
            if (matcher != null) raw.filterNot { matcher.isSourceHidden(it.displayName) } else raw
        }

        var readCount = 0
        var readingCount = 0
        var unreadCount = 0
        var favCount = 0
        var extCount = 0
        for (item in snapshot.items) {
            if (item.isExternal) extCount++
            if (item.isFavorite) favCount++
            when (item.readStatus) {
                ComicReadStatus.READ -> readCount++
                ComicReadStatus.READING -> readingCount++
                ComicReadStatus.UNREAD -> unreadCount++
            }
        }

        val payload = buildJsonObject {
            put("sources", buildJsonArray {
                for (s in sources) {
                    add(buildJsonObject {
                        put("id", s.id)
                        put("display_name", s.displayName)
                        put("path", extStore?.formatDisplayPath(s) ?: s.path)
                        put("is_accessible", s.isAccessible)
                        put("item_count", s.itemCount)
                        put("is_cloud_synced", s.isCloudSynced)
                        put("is_lan_remote", s.isLanRemote)
                    })
                }
            })
            put("counts", buildJsonObject {
                put("total", snapshot.items.size)
                put("external", extCount)
                put("internal", snapshot.items.size - extCount)
                put("read", readCount)
                put("reading", readingCount)
                put("unread", unreadCount)
                put("favorites", favCount)
                put("reading_orders", orders.size)
            })
            put("external_scan", buildJsonObject {
                put("is_running", scanProgress != null)
                if (scanProgress != null) {
                    put("processed", scanProgress.first)
                    put("total", scanProgress.second)
                }
            })
            put("metadata_enrichment", buildJsonObject {
                put("is_running", metaProg?.isRunning == true)
                put("processed", metaProg?.processed ?: 0)
                put("total", metaProg?.total ?: 0)
                put("enriched", metaProg?.enriched ?: 0)
                put("is_finished", metaProg?.isFinished == true)
                put("pending_series_count", pendingTargets.size)
                put("checked_series_count", checkedSeries.size)
                put("auto_enrich", prefs?.loadAutoMetadataEnrich() ?: false)
            })
            put("semantic_index", buildJsonObject {
                put("supported", semSettings.isDesktopEngineSupported)
                put("enabled", semSettings.enabled)
                put("text_ready", semSettings.isTextReady)
                put("vision_ready", semSettings.isVisionReady)
                put("is_running", semProgress.isRunning)
                put("processed", semProgress.processed)
                put("total", semProgress.total)
                put("indexed_text", semProgress.indexedText)
                put("indexed_visual", semProgress.indexedVisual)
                put("text_series_count", semStats.textSeriesCount)
                put("visual_series_count", semStats.visualSeriesCount)
                put("include_interior_pages", prefs?.loadSemanticIncludeInteriorPages() ?: false)
                put("auto_index", prefs?.loadAutoSemanticIndex() ?: true)
            })
            put("drive_sync", buildJsonObject {
                put("signed_in", isDriveSignedIn())
            })
            put("mcp_sync_running", synchronized(syncJobLock) { syncPipelineJob?.isActive == true })
            _lastSyncSummary.value?.let { put("last_mcp_sync", it) }
        }
        return McpToolCallResult.json(payload)
    }

    override suspend fun listCollections(folderPath: String?, includeItems: Boolean, limit: Int): McpToolCallResult {
        val snapshot = loadSnapshot(ensureExternalLoaded = true)
        val pathSegments = folderPath
            .orEmpty()
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val entries = buildComicFolderView(snapshot.items, pathSegments, ComicLibrarySort.TITLE_AZ)
        val matcher = activeHiddenMatcher()
        val rawOrders = readingOrderStore?.readingOrders?.value.orEmpty()
        val orders = if (matcher != null && rawOrders.isNotEmpty()) {
            matcher.filterReadingOrders(rawOrders, loadSnapshot(ensureExternalLoaded = false, includeHidden = true).items)
        } else {
            rawOrders
        }
        val folderOrders = if (pathSegments.isNotEmpty() && orders.isNotEmpty()) {
            val inside = itemsInsideComicFolder(snapshot.items, pathSegments)
            findFolderReadingOrders(orders, inside, snapshot.items)
        } else {
            emptyList()
        }

        val capped = entries.take(limit)
        val payload = buildJsonObject {
            put("folder_path", pathSegments.joinToString("/"))
            put("total_entries", entries.size)
            put("truncated", entries.size > capped.size)
            put("reading_orders", buildJsonArray {
                for (fo in folderOrders) {
                    add(buildJsonObject {
                        put("id", fo.order.id)
                        put("title", fo.order.title)
                        put("sort_rule", fo.order.sortRule)
                        put("read_count", fo.readCount)
                        put("total_count", fo.totalCount)
                        put("series_count", fo.seriesCount)
                        fo.frontierItem?.let { f ->
                            put("next_item", "${f.displaySeries} ${f.displayIssue} - ${f.displayTitle}".trim())
                        }
                    })
                }
            })
            put("entries", buildJsonArray {
                for (entry in capped) {
                    when (entry) {
                        is ComicBrowseEntry.Subfolder -> {
                            val node = entry.node
                            add(buildJsonObject {
                                put("kind", "subfolder")
                                put("name", node.name)
                                put("path", node.path.joinToString("/"))
                                put("direct_subfolder_count", node.directSubfolderCount)
                                put("item_count", node.items.size)
                                put("read_count", node.readCount)
                                if (includeItems) {
                                    put("items", buildJsonArray { node.items.forEach { add(itemJson(it)) } })
                                }
                            })
                        }
                        is ComicBrowseEntry.Series -> {
                            val group = entry.group
                            val meta = group.mergedMetadata
                            add(buildJsonObject {
                                put("kind", "series")
                                put("name", group.seriesName)
                                entry.folderPath?.let { put("path", it.joinToString("/")) }
                                put("item_count", group.items.size)
                                put("read_count", group.readCount)
                                put("metadata_covered", !meta?.summary.isNullOrBlank() || (!meta?.authorsLine.isNullOrBlank() && !meta.publisher.isNullOrBlank()))
                                meta?.writer?.let { put("writer", it) }
                                meta?.penciller?.let { put("penciller", it) }
                                meta?.publisher?.let { put("publisher", it) }
                                if (includeItems) {
                                    put("items", buildJsonArray { group.items.forEach { add(itemJson(it)) } })
                                }
                            })
                        }
                        is ComicBrowseEntry.Album -> {
                            add(buildJsonObject {
                                put("kind", "album")
                                val itemObj = itemJson(entry.item)
                                for ((k, v) in itemObj) put(k, v)
                            })
                        }
                    }
                }
            })
        }
        return McpToolCallResult.json(payload)
    }

    override suspend fun searchComics(query: String, mode: String, filter: String, limit: Int): McpToolCallResult {
        val snapshot = loadSnapshot(ensureExternalLoaded = true)
        val parsedFilter = when (filter.lowercase()) {
            "favorites" -> ComicLibraryFilter.FAVORITES
            "reading" -> ComicLibraryFilter.READING
            "unread" -> ComicLibraryFilter.UNREAD
            "read" -> ComicLibraryFilter.READ
            else -> ComicLibraryFilter.ALL
        }
        val normalizedMode = mode.lowercase()
        val lexical = if (normalizedMode != "semantic") {
            searchComicLibrary(snapshot.items, parsedFilter, query)
        } else {
            null
        }
        val semanticHits = if (normalizedMode != "lexical" && SemanticSearchBridge.settingsFlow.value.isTextReady) {
            runCatching {
                SemanticSearchBridge.searchComicSeries(query, mode = ComicSemanticMode.ALL, limit = limit)
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val results = LinkedHashMap<String, JsonObject>()
        if (lexical != null) {
            for (item in lexical.items) {
                if (results.size >= limit) break
                val score = lexical.scoresByUniqueKey[item.uniqueKey] ?: 0
                results[item.uniqueKey] = itemJson(item, matchType = "lexical", lexicalScore = score)
            }
        }
        if (semanticHits.isNotEmpty()) {
            val allGroups = groupComicsIntoSeries(snapshot.items, DEFAULT_STANDALONE_LABEL)
            val groupByKey = buildMap {
                for (sg in allGroups) {
                    put(sg.uniqueKey, sg)
                    if (sg.isStandaloneBucket) {
                        for (it in sg.items) put("album|${it.uniqueKey}", sg.copy(seriesName = cleanComicDisplayTitle(it.effectiveTitle), isStandaloneBucket = false, items = listOf(it)))
                    } else if (sg.items.size == 1) {
                        put("album|${sg.leadItem.uniqueKey}", sg)
                    }
                }
            }
            for (hit in semanticHits.values.sortedByDescending { it.score }) {
                if (results.size >= limit) break
                val group = groupByKey[hit.seriesKey] ?: continue
                val lead = group.leadItem
                val prev = results[lead.uniqueKey]
                if (prev != null) {
                    results[lead.uniqueKey] = itemJson(
                        item = lead,
                        matchType = "hybrid",
                        semanticScore = hit.score,
                    )
                } else {
                    results[lead.uniqueKey] = itemJson(
                        item = lead,
                        matchType = "semantic",
                        semanticScore = hit.score,
                    )
                }
            }
        }

        val payload = buildJsonObject {
            put("query", query)
            put("mode", normalizedMode)
            put("filter", parsedFilter.name.lowercase())
            put("total_results", results.size)
            put("results", buildJsonArray { results.values.forEach { add(it) } })
        }
        return McpToolCallResult.json(payload)
    }

    override suspend fun listReadingOrders(orderId: String?, includeEntries: Boolean): McpToolCallResult {
        val snapshot = loadSnapshot(ensureExternalLoaded = true)
        val matcher = activeHiddenMatcher()
        val orders = readingOrderStore?.readingOrders?.value.orEmpty().let { raw ->
            if (matcher != null) {
                matcher.filterReadingOrders(raw, loadSnapshot(ensureExternalLoaded = false, includeHidden = true).items)
            } else {
                raw
            }
        }
        val filtered = if (!orderId.isNullOrBlank()) {
            orders.filter { it.id == orderId }
        } else {
            orders
        }
        if (!orderId.isNullOrBlank() && filtered.isEmpty()) {
            return McpToolCallResult.error("Reading order not found: $orderId", code = "NOT_FOUND")
        }

        val payload = buildJsonObject {
            put("total_orders", filtered.size)
            put("orders", buildJsonArray {
                for (order in filtered) {
                    val resolved = resolveReadingOrderEntries(order, snapshot.items)
                    val ownedCount = resolved.count { it.isOwned }
                    val readCount = resolved.count { it.isRead }
                    val frontier = resolved.firstOrNull { !it.isRead } ?: resolved.lastOrNull()
                    add(buildJsonObject {
                        put("id", order.id)
                        put("title", order.title)
                        put("sort_rule", order.sortRule)
                        put("include_missing", order.includeMissing)
                        put("total_count", resolved.size)
                        put("owned_count", ownedCount)
                        put("missing_count", resolved.size - ownedCount)
                        put("read_count", readCount)
                        put("updated_at", order.updatedAt)
                        frontier?.let { f ->
                            put("frontier", buildJsonObject {
                                put("position", f.position)
                                put("series_name", f.displaySeries)
                                put("tome_number", f.displayIssue)
                                put("title", f.displayTitle)
                                put("is_owned", f.isOwned)
                            })
                        }
                        if (includeEntries) {
                            put("entries", buildJsonArray {
                                for (r in resolved) {
                                    add(buildJsonObject {
                                        put("position", r.position)
                                        put("uid", r.entry.uid)
                                        r.entry.comicKey?.let { put("comic_key", it) }
                                        put("series_name", r.displaySeries)
                                        put("tome_number", r.displayIssue)
                                        put("title", r.displayTitle)
                                        put("sub_series", r.entry.subSeries)
                                        put("release_date_iso", r.entry.releaseDateIso)
                                        put("manual_order", r.entry.manualOrder)
                                        r.entry.timelineOrder?.let { put("timeline_order", it) }
                                        if (r.entry.eraLabel.isNotBlank()) put("era_label", r.entry.eraLabel)
                                        put("is_owned", r.isOwned)
                                        put("is_read", r.isRead)
                                        r.libraryItem?.externalRelativePath?.let { put("relative_path", it) }
                                    })
                                }
                            })
                        }
                    })
                }
            })
        }
        return McpToolCallResult.json(payload)
    }

    override suspend fun syncLibrary(
        rescanSources: Boolean,
        sourceId: String?,
        syncDrive: Boolean,
        enrichMetadata: Boolean,
        resetCheckedMetadata: Boolean,
        indexSemantic: Boolean,
        includeInteriorPages: Boolean?,
        wait: Boolean,
    ): McpToolCallResult {
        val existingRunning = synchronized(syncJobLock) { syncPipelineJob?.isActive == true }
        if (existingRunning && !wait) {
            return McpToolCallResult.json(buildJsonObject {
                put("status", "already_running")
                put("message", "A comic library sync pipeline is already running. Check get_comic_library_status.")
            })
        }
        val activeJob = if (existingRunning) {
            synchronized(syncJobLock) { syncPipelineJob }
        } else {
            null
        }
        if (activeJob != null && wait) {
            activeJob.join()
            return McpToolCallResult.json(_lastSyncSummary.value ?: buildJsonObject { put("status", "completed") })
        }

        val job = scope.launch(Dispatchers.IO) {
            val stages = mutableListOf<String>()
            var rescannedCount = 0
            var enrichedCount = 0
            var processedMeta = 0
            var semanticRan = false
            var driveSynced = false
            val errors = mutableListOf<String>()
            val startedAt = System.currentTimeMillis()
            try {
                if (rescanSources) {
                    val extStore = externalStore
                    if (extStore != null) {
                        runCatching {
                            if (sourceId != null) extStore.rescanSource(sourceId) else extStore.rescanAll()
                        }.onSuccess {
                            stages += "rescan_sources"
                            rescannedCount = extStore.entries.value.size
                        }.onFailure { t ->
                            if (t is CancellationException) throw t
                            errors += "rescan_sources: ${t.message ?: t::class.simpleName}"
                        }
                    }
                }

                if (enrichMetadata) {
                    val stateRepo = comicStateRepository
                    if (stateRepo != null) {
                        val prefs = preferences
                        val initialChecked = if (resetCheckedMetadata) {
                            prefs?.saveMetadataCheckedSeries(emptySet())
                            emptySet()
                        } else {
                            prefs?.loadMetadataCheckedSeries().orEmpty()
                        }
                        val freshSnapshot = loadSnapshot(ensureExternalLoaded = false)
                        val lang = resolveComicLookupLanguage(Locale.getDefault().toLanguageTag())
                        val lookup = ComicMetadataLookupService(apiFetcher)
                        runCatching {
                            runComicMetadataBatchEnrichment(
                                items = freshSnapshot.items,
                                standaloneLabel = DEFAULT_STANDALONE_LABEL,
                                initialChecked = initialChecked,
                                metadataLookup = lookup,
                                comicStateRepository = stateRepo,
                                languageIso = lang,
                                onCheckedSnapshot = { prefs?.saveMetadataCheckedSeries(it) },
                                onProgress = { _metadataProgress.value = it },
                            )
                        }.onSuccess { res ->
                            stages += "enrich_metadata"
                            processedMeta = res.processed
                            enrichedCount = res.enriched
                        }.onFailure { t ->
                            if (t is CancellationException) throw t
                            errors += "enrich_metadata: ${t.message ?: t::class.simpleName}"
                        }
                    }
                }

                if (indexSemantic) {
                    val semSettings = SemanticSearchBridge.settingsFlow.value
                    if (semSettings.isDesktopEngineSupported && semSettings.isTextReady) {
                        val freshSnapshot = loadSnapshot(ensureExternalLoaded = false)
                        val extSources = externalStore?.sources?.value.orEmpty().associateBy { it.id }
                        val includeInteriors = includeInteriorPages ?: preferences?.loadSemanticIncludeInteriorPages() ?: false
                        val inputs = buildComicSemanticSeriesInputs(
                            items = freshSnapshot.items,
                            standaloneLabel = DEFAULT_STANDALONE_LABEL,
                            includeInteriorPages = includeInteriors,
                            comicOpener = comicOpener,
                            externalAccess = externalAccess,
                            externalEntryByUniqueKey = freshSnapshot.externalEntryByUniqueKey,
                            externalSourceById = extSources,
                        )
                        runCatching {
                            SemanticSearchBridge.indexComicSeries(
                                inputs = inputs,
                                includeInteriorPages = includeInteriors,
                                silentIfUpToDate = false,
                            )
                        }.onSuccess {
                            stages += "index_semantic"
                            semanticRan = true
                        }.onFailure { t ->
                            if (t is CancellationException) throw t
                            errors += "index_semantic: ${t.message ?: t::class.simpleName}"
                        }
                    } else {
                        errors += "index_semantic: EmbeddingGemma 2 text model is not ready"
                    }
                }

                if (syncDrive) {
                    runCatching {
                        comicDriveSync?.syncAllAccounts()
                        semanticDriveSync?.syncAllAccounts()
                    }.onSuccess {
                        stages += "sync_drive"
                        driveSynced = true
                    }.onFailure { t ->
                        if (t is CancellationException) throw t
                        errors += "sync_drive: ${t.message ?: t::class.simpleName}"
                    }
                }
            } finally {
                val finishedAt = System.currentTimeMillis()
                val summary = buildJsonObject {
                    put("status", if (errors.isEmpty()) "completed" else "completed_with_errors")
                    put("duration_ms", finishedAt - startedAt)
                    put("stages_completed", buildJsonArray { stages.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                    put("rescanned_entry_count", rescannedCount)
                    put("metadata_processed", processedMeta)
                    put("metadata_enriched", enrichedCount)
                    put("semantic_indexed", semanticRan)
                    put("drive_synced", driveSynced)
                    if (errors.isNotEmpty()) {
                        put("errors", buildJsonArray { errors.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                    }
                }
                _lastSyncSummary.value = summary
            }
        }
        synchronized(syncJobLock) { syncPipelineJob = job }

        return if (wait) {
            job.join()
            McpToolCallResult.json(_lastSyncSummary.value ?: buildJsonObject { put("status", "completed") })
        } else {
            McpToolCallResult.json(buildJsonObject {
                put("status", "started")
                put("rescan_sources", rescanSources)
                put("enrich_metadata", enrichMetadata)
                put("index_semantic", indexSemantic)
                put("sync_drive", syncDrive)
                put("message", "Comic library sync started in background. Poll get_comic_library_status for progress.")
            })
        }
    }

    override suspend fun upsertReadingOrder(args: JsonObject): McpToolCallResult {
        val store = readingOrderStore
            ?: return McpToolCallResult.error("Reading order store is unavailable.", code = "COMIC_LIBRARY_UNAVAILABLE")
        val id = args.str("id")?.trim().orEmpty()
        val title = args.str("title")?.trim().orEmpty()
        if (id.isEmpty() || title.isEmpty()) {
            return McpToolCallResult.error("Both 'id' and 'title' are required.", code = "INVALID_PARAMS")
        }
        val rawEntries = args["entries"] as? JsonArray
            ?: return McpToolCallResult.error("Missing required 'entries' array.", code = "INVALID_PARAMS")
        val sortRule = when (args.str("sort_rule")?.uppercase()) {
            ComicReadingOrderDto.SORT_RULE_MANUAL -> ComicReadingOrderDto.SORT_RULE_MANUAL
            ComicReadingOrderDto.SORT_RULE_SERIES -> ComicReadingOrderDto.SORT_RULE_SERIES
            ComicReadingOrderDto.SORT_RULE_CHRONOLOGICAL -> ComicReadingOrderDto.SORT_RULE_CHRONOLOGICAL
            else -> ComicReadingOrderDto.SORT_RULE_DATE
        }
        val includeMissing = args.bool("include_missing") ?: true

        val snapshot = loadSnapshot(ensureExternalLoaded = true)
        val parsedEntries = ArrayList<ComicReadingOrderEntryDto>(rawEntries.size)
        for ((idx, el) in rawEntries.withIndex()) {
            val obj = el as? JsonObject
                ?: return McpToolCallResult.error("Entry at index $idx must be an object.", code = "INVALID_PARAMS")
            val seriesName = obj.str("series_name")?.trim().orEmpty()
            val entryTitle = obj.str("title")?.trim().orEmpty()
            if (seriesName.isEmpty() || entryTitle.isEmpty()) {
                return McpToolCallResult.error("Entry $idx requires non-empty 'series_name' and 'title'.", code = "INVALID_PARAMS")
            }
            val tomeNumber = obj.str("tome_number")?.trim().orEmpty()
            val providedKey = obj.str("comic_key")?.takeIf { it.isNotBlank() }
            val explicitMissing = obj.containsKey("comic_key") && providedKey == null
            val resolvedKey = when {
                providedKey != null -> providedKey
                explicitMissing -> null
                else -> findLibraryItemForReadingOrderEntry(seriesName, tomeNumber, entryTitle, snapshot.items)?.storedName
            }
            parsedEntries += ComicReadingOrderEntryDto(
                uid = obj.str("uid")?.takeIf { it.isNotBlank() } ?: "${id}_${idx + 1}",
                comicKey = resolvedKey,
                seriesName = seriesName,
                tomeNumber = tomeNumber,
                title = entryTitle,
                subSeries = obj.str("sub_series").orEmpty(),
                releaseDateIso = obj.str("release_date_iso").orEmpty(),
                markedRead = obj.bool("marked_read") ?: false,
                manualOrder = obj.int("manual_order") ?: idx,
                timelineOrder = obj.int("timeline_order"),
                eraLabel = obj.str("era_label").orEmpty(),
            )
        }

        val dto = ComicReadingOrderDto(
            id = id,
            title = title,
            sortRule = sortRule,
            includeMissing = includeMissing,
            entries = parsedEntries,
        )
        store.upsertOrder(dto)

        val resolved = resolveReadingOrderEntries(dto, snapshot.items)
        val ownedCount = resolved.count { it.isOwned }
        return McpToolCallResult.json(buildJsonObject {
            put("id", dto.id)
            put("title", dto.title)
            put("sort_rule", dto.sortRule)
            put("include_missing", dto.includeMissing)
            put("total_count", resolved.size)
            put("owned_count", ownedCount)
            put("missing_count", resolved.size - ownedCount)
        })
    }

    override suspend fun deleteReadingOrder(orderId: String): McpToolCallResult {
        val store = readingOrderStore
            ?: return McpToolCallResult.error("Reading order store is unavailable.", code = "COMIC_LIBRARY_UNAVAILABLE")
        val existing = store.readingOrders.value.firstOrNull { it.id == orderId }
            ?: return McpToolCallResult.error("Reading order not found: $orderId", code = "NOT_FOUND")
        store.deleteOrder(orderId)
        return McpToolCallResult.json(buildJsonObject {
            put("deleted", true)
            put("id", existing.id)
            put("title", existing.title)
        })
    }

    override suspend fun updateComicMetadata(args: JsonObject): McpToolCallResult {
        val stateRepo = comicStateRepository
            ?: return McpToolCallResult.error("Comic state repository is unavailable.", code = "COMIC_LIBRARY_UNAVAILABLE")
        val comicKey = args.str("comic_key")?.trim().orEmpty()
        if (comicKey.isEmpty()) {
            return McpToolCallResult.error("Missing required 'comic_key' parameter.", code = "INVALID_PARAMS")
        }
        val prev = stateRepo.states.value[comicKey]
        val snapshot = loadSnapshot(ensureExternalLoaded = false)
        val item = snapshot.items.firstOrNull { it.storedName == comicKey }
        val sealedUuid = item?.sealedContainerUuid

        val nextTitle = if (args.containsKey("title")) args.str("title") else prev?.titleOverride
        val nextSeries = if (args.containsKey("series")) args.str("series") else prev?.seriesOverride
        val nextIssue = if (args.containsKey("issue_number")) args.str("issue_number") else prev?.issueNumberOverride
        val nextSummary = if (args.containsKey("summary")) args.str("summary") else prev?.summaryOverride
        val nextWriter = if (args.containsKey("writer")) args.str("writer") else prev?.writerOverride
        val nextPenciller = if (args.containsKey("penciller")) args.str("penciller") else prev?.pencillerOverride
        val nextPublisher = if (args.containsKey("publisher")) args.str("publisher") else prev?.publisherOverride
        val nextYear = if (args.containsKey("year")) args.int("year") else prev?.yearOverride
        val nextGenre = if (args.containsKey("genre")) args.str("genre") else prev?.genreOverride
        val nextDirection = if (args.containsKey("is_manga")) {
            if (args.bool("is_manga") == true) "RTL" else "LTR"
        } else {
            prev?.readingDirectionOverride
        }
        val nextFav = if (args.containsKey("is_favorite")) args.bool("is_favorite") else prev?.isFavorite

        stateRepo.updateMetadataOverrides(
            storedName = comicKey,
            titleOverride = nextTitle,
            seriesOverride = nextSeries,
            issueNumberOverride = nextIssue,
            readingDirectionOverride = nextDirection,
            sealedContainerUuid = sealedUuid,
            isFavorite = nextFav,
            summaryOverride = nextSummary,
            writerOverride = nextWriter,
            pencillerOverride = nextPenciller,
            publisherOverride = nextPublisher,
            yearOverride = nextYear,
            genreOverride = nextGenre,
            updateExtendedMetadata = true,
        )
        args.bool("is_read")?.let { read ->
            stateRepo.markRead(
                storedName = comicKey,
                isRead = read,
                pageCount = item?.progress?.pageCount ?: prev?.pageCount ?: 0,
                sealedContainerUuid = sealedUuid,
            )
            if (read) cloudBackingStore?.clearRequestIfPresent(comicKey)
        }
        return McpToolCallResult.json(buildJsonObject {
            put("updated", true)
            put("comic_key", comicKey)
            nextTitle?.let { put("title", it) }
            nextSeries?.let { put("series", it) }
            nextIssue?.let { put("issue_number", it) }
            nextYear?.let { put("year", it) }
        })
    }

    private fun itemJson(
        item: ComicLibraryItem,
        matchType: String? = null,
        lexicalScore: Int? = null,
        semanticScore: Float? = null,
    ): JsonObject = buildJsonObject {
        put("comic_key", item.storedName)
        item.externalRelativePath?.let { put("relative_path", it) }
        put("file_name", item.fileName)
        item.effectiveSeries?.let { put("series", it) }
        put("title", item.effectiveTitle)
        item.effectiveIssueNumber?.let { put("issue_number", it) }
        put("format", item.format.name)
        put("read_status", item.readStatus.name.lowercase())
        put("is_favorite", item.isFavorite)
        put("is_offline_unavailable", item.isOfflineUnavailable)
        if (matchType != null) put("match_type", matchType)
        if (lexicalScore != null) put("lexical_score", lexicalScore)
        if (semanticScore != null) put("semantic_score", semanticScore)
        item.effectiveMetadata?.let { meta ->
            put("metadata", buildJsonObject {
                meta.writer?.let { put("writer", it) }
                meta.penciller?.let { put("penciller", it) }
                meta.publisher?.let { put("publisher", it) }
                meta.year?.let { put("year", it) }
                meta.genre?.let { put("genre", it) }
                meta.summary?.let { put("summary", it.take(300)) }
            })
        }
    }
}
