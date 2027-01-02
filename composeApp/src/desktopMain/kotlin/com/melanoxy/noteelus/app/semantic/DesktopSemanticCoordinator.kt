package com.melanoxy.noteelus.app.semantic

import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.core.database.dao.DocumentFileDao
import com.melanoxy.noteelus.core.database.dao.SemanticIndexStats
import com.melanoxy.noteelus.core.database.dao.SemanticVectorDao
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_COMIC_SPACE_UUID
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_IMAGE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_TEXT
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_SERIES
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_TAXONOMY
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.common.appDataDirectory
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.search.semantic.AgendaSemanticCandidate
import com.melanoxy.noteelus.data.search.semantic.AgendaSemanticScores
import com.melanoxy.noteelus.data.search.semantic.ClipboardSemanticIndex
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticCorpusSnapshot
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticEngine
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticHit
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticIndexProgress
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticMode
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticSeriesInput
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticStats
import com.melanoxy.noteelus.data.search.semantic.ComicSimilarSeriesResult
import com.melanoxy.noteelus.data.search.semantic.ComicTaxonomy
import com.melanoxy.noteelus.data.search.semantic.DesktopAgendaSemanticRanker
import com.melanoxy.noteelus.data.search.semantic.DesktopSemanticIndexer
import com.melanoxy.noteelus.data.search.semantic.DesktopSettingsSemanticIndex
import com.melanoxy.noteelus.data.search.semantic.ExtractedSemanticRow
import com.melanoxy.noteelus.data.search.semantic.OnnxEmbeddingGemmaEngine
import com.melanoxy.noteelus.data.search.semantic.SEMANTIC_MODEL_ID
import com.melanoxy.noteelus.data.search.semantic.SEMANTIC_SWITCH
import com.melanoxy.noteelus.data.search.semantic.SemanticConfig
import com.melanoxy.noteelus.data.search.semantic.SemanticController
import com.melanoxy.noteelus.data.search.semantic.SemanticDriveSyncService
import com.melanoxy.noteelus.data.search.semantic.SemanticIndexProgress
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticModelManager
import com.melanoxy.noteelus.data.search.semantic.SemanticModelUpdateInfo
import com.melanoxy.noteelus.data.search.semantic.SemanticPackKind
import com.melanoxy.noteelus.data.search.semantic.SemanticPackState
import com.melanoxy.noteelus.data.search.semantic.SemanticQueryTask
import com.melanoxy.noteelus.data.search.semantic.SemanticRanking
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchHit
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchService
import com.melanoxy.noteelus.data.search.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.data.search.semantic.SemanticSettingsStore
import com.melanoxy.noteelus.data.search.semantic.SemanticTextChunker
import com.melanoxy.noteelus.data.search.semantic.SemanticVectorCodec
import com.melanoxy.noteelus.data.search.semantic.SemanticVectorMemoryCache
import com.melanoxy.noteelus.data.search.semantic.SimilarNoteItem
import com.melanoxy.noteelus.data.search.semantic.SimilarNotesEngine
import com.melanoxy.noteelus.app.di.getOrNullIfOpen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.core.Koin
import java.awt.GraphicsEnvironment
import java.io.File
import kotlin.concurrent.Volatile

private const val MAX_COORDINATOR_QUERY_CACHE = 64

class DesktopSemanticCoordinator(
    private val koin: Koin,
    private val scope: CoroutineScope,
    private val clipboardStoreProvider: () -> ClipboardHistoryStore? = { null },
    private val clipboardImageProvider: (ClipboardEntry) -> File? = { null },
) : SemanticSearchService, SemanticController {

    private val settingsStore: SemanticSettingsStore = koin.get()
    private val vectorDao: SemanticVectorDao = koin.get()
    private val noteRepository: NoteRepository = koin.get()
    private val documentFileDao: DocumentFileDao? = koin.getOrNull()
    private val storage: FileStorageManager = koin.get()
    private val vault: ContainerVault? = koin.getOrNull()
    private val appLock: AppLock? = koin.getOrNull()
    private val mediaEditorEngine: MediaEditorEngine? = koin.getOrNull()
    private val driveSyncService: SemanticDriveSyncService? = koin.getOrNullIfOpen()
    private val driveSync: DriveSync? = koin.getOrNullIfOpen()
    private val lanSpaceService: LanSpaceService? = koin.getOrNullIfOpen()

    private val modelManager = SemanticModelManager(
        modelsRootDir = File(appDataDirectory(), "semantic-models"),
        settingsStore = settingsStore,
    )

    private val _isWarmFlow = MutableStateFlow(false)

    private val engine = OnnxEmbeddingGemmaEngine(
        modelDirProvider = { modelManager.activeVersionDir() },
        visionAllowedProvider = {
            settingsStore.current.visionEnabled &&
                modelManager.packStatesFlow.value[SemanticPackKind.VISION] is SemanticPackState.Installed
        },
        audioAllowedProvider = {
            settingsStore.current.audioEnabled &&
                modelManager.packStatesFlow.value[SemanticPackKind.AUDIO] is SemanticPackState.Installed
        },
        scope = scope,
        onWarmStateChanged = { _isWarmFlow.value = it },
    )

    private val vectorCache = SemanticVectorMemoryCache(vectorDao, vault, appLock)
    private val queryCacheLock = Any()
    private var queryCacheModelVersion: String? = null
    private val queryVectorCache = object : LinkedHashMap<String, FloatArray>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?): Boolean =
            size > MAX_COORDINATOR_QUERY_CACHE
    }

    private val indexer = DesktopSemanticIndexer(
        noteRepository = noteRepository,
        vectorDao = vectorDao,
        documentFileDao = documentFileDao,
        storage = storage,
        vault = vault,
        appLock = appLock,
        mediaEditorEngine = mediaEditorEngine,
        settingsStore = settingsStore,
        modelManager = modelManager,
        engine = engine,
        driveSyncService = driveSyncService,
        driveLocalMediaVersion = driveSync?.localMediaVersion,
        lanLocalMediaVersion = lanSpaceService?.localMediaVersionFlow,
        scope = scope,
        onIndexMutated = { vectorCache.invalidate() },
    )

    val clipboardIndex = ClipboardSemanticIndex(
        baseDir = File(appDataDirectory(), "clipboard-history"),
        storeProvider = clipboardStoreProvider,
        imageFileProvider = clipboardImageProvider,
        settingsStore = settingsStore,
        modelManager = modelManager,
        engine = engine,
        scope = scope,
        deferInitialLoad = true,
    )

    private val similarNotesEngine = SimilarNotesEngine(vectorDao, vault)

    private val settingsSemanticIndex = DesktopSettingsSemanticIndex(
        cacheFile = File(appDataDirectory(), "semantic-models/settings-index.bin"),
        embedDocument = { text -> engine.embedDocument(null, text) },
        embedQuery = { q -> engine.embedQuery(q, task = SemanticQueryTask.SEARCH) },
    )

    private val agendaSemanticRanker = DesktopAgendaSemanticRanker(
        vectorDao = vectorDao,
        extractRowPayload = ::extractRowPayload,
        embedQuery = { q -> engine.embedQuery(q, task = SemanticQueryTask.SEARCH) },
        embedDocument = { text -> engine.embedDocument(null, text) },
        cachedRowsProvider = { version -> vectorCache.getLiveForModel(SEMANTIC_MODEL_ID, version) },
    )

    private val _lastErrorFlow = MutableStateFlow<String?>(null)
    private val _settings = MutableStateFlow(SemanticSettingsSnapshot(isDesktopEngineSupported = true))
    override val settingsFlow: StateFlow<SemanticSettingsSnapshot> = _settings.asStateFlow()

    private val _comicIndexProgress = MutableStateFlow(ComicSemanticIndexProgress())
    override val comicIndexProgressFlow: StateFlow<ComicSemanticIndexProgress> = _comicIndexProgress.asStateFlow()

    private val _comicStats = MutableStateFlow(ComicSemanticStats())
    override val comicStatsFlow: StateFlow<ComicSemanticStats> = _comicStats.asStateFlow()

    private val comicIndexMutex = Mutex()
    @Volatile
    private var comicIndexJob: Job? = null

    private var startupJob: Job? = null
    private var snapshotJob: Job? = null
    private var comicStatsJob: Job? = null
    private var cacheGuardJob: Job? = null
    private var packDownloadJobs = mutableMapOf<SemanticPackKind, Job>()
    private var updateJob: Job? = null

    fun isEnabledEnvironment(): Boolean =
        !GraphicsEnvironment.isHeadless() && System.getProperty(SEMANTIC_SWITCH) != "off"

    fun start() {
        if (!isEnabledEnvironment()) return
        SemanticSearchBridge.attach(this, this)
        startupJob?.cancel()
        startupJob = scope.launch(Dispatchers.IO) {
            modelManager.refreshLocalStates()
            clipboardIndex.ensureLoaded()
            indexer.start()
            clipboardIndex.start()

            if (settingsStore.current.enabled) {
                runCatching { modelManager.checkForUpdatesIfDue(force = false) }
            }
        }

        cacheGuardJob?.cancel()
        cacheGuardJob = scope.launch {
            val lockFlow = appLock?.state ?: MutableStateFlow(null)
            val vaultFlow = vault?.state ?: MutableStateFlow(null)
            combine(lockFlow, vaultFlow, vectorDao.observeLiveCount()) { lock, _, _ -> lock }
                .collectLatest { lock ->
                    if (lock?.isLocked == true) {
                        vectorCache.clearAndZero()
                    } else {
                        vectorCache.purgeLockedContainers()
                        vectorCache.invalidate()
                    }
                }
        }

        snapshotJob?.cancel()
        snapshotJob = scope.launch {
            combine(
                settingsStore.configFlow,
                modelManager.packStatesFlow,
                vectorDao.observeStats(),
                indexer.progressFlow,
                modelManager.availableUpdateFlow,
            ) { cfg, packs, stats, progress, update ->
                Triple(cfg, packs, stats) to (progress to update)
            }.combine(
                combine(modelManager.checkingUpdateFlow, _isWarmFlow, _lastErrorFlow) { chk, warm, err ->
                    Triple(chk, warm, err)
                }
            ) { (left, right), (checking, warm, err) ->
                val (cfg, packs, stats) = left
                val (progress, update) = right
                buildSnapshot(cfg, packs, stats, progress, update, checking, warm, err)
            }.collectLatest { snap ->
                _settings.value = snap
                SemanticSearchBridge.update(snap)
            }
        }

        comicStatsJob?.cancel()
        comicStatsJob = scope.launch {
            combine(
                vectorDao.observeLiveCountByOwnerKindAndModality(SEMANTIC_OWNER_COMIC_SERIES, SEMANTIC_MODALITY_TEXT),
                vectorDao.observeLiveCountByOwnerKindAndModality(SEMANTIC_OWNER_COMIC_SERIES, SEMANTIC_MODALITY_IMAGE),
            ) { textCount, visualCount ->
                ComicSemanticStats(textSeriesCount = textCount, visualSeriesCount = visualCount)
            }.collectLatest { stats ->
                _comicStats.value = stats
                SemanticSearchBridge.updateComicStats(stats)
            }
        }
    }

    fun stop() {
        startupJob?.cancel()
        startupJob = null
        snapshotJob?.cancel()
        snapshotJob = null
        comicStatsJob?.cancel()
        comicStatsJob = null
        comicIndexJob?.cancel()
        comicIndexJob = null
        cacheGuardJob?.cancel()
        cacheGuardJob = null
        packDownloadJobs.values.forEach { it.cancel() }
        packDownloadJobs.clear()
        updateJob?.cancel()
        indexer.stop()
        clipboardIndex.stop()
        agendaSemanticRanker.clear()
        clearQueryCache()
        scope.launch { vectorCache.clearAndZero() }
        engine.close()
        SemanticSearchBridge.detach(this)
    }

    private fun clearQueryCache() {
        synchronized(queryCacheLock) {
            queryCacheModelVersion = null
            queryVectorCache.clear()
        }
    }

    private suspend fun getOrComputeQueryVector(
        modelVersion: String,
        trimmedQuery: String,
        task: SemanticQueryTask = SemanticTextChunker.detectQueryTask(trimmedQuery),
    ): FloatArray? {
        val cacheKey = "${task.name}:${trimmedQuery.lowercase()}"
        synchronized(queryCacheLock) {
            if (queryCacheModelVersion != modelVersion) {
                queryCacheModelVersion = modelVersion
                queryVectorCache.clear()
            }
            queryVectorCache[cacheKey]?.let { return it }
        }
        val vec = runCatching { engine.embedQuery(trimmedQuery, task = task) }.getOrNull() ?: return null
        synchronized(queryCacheLock) {
            if (queryCacheModelVersion != modelVersion) {
                queryCacheModelVersion = modelVersion
                queryVectorCache.clear()
            }
            queryVectorCache[cacheKey] = vec
        }
        return vec
    }

    /**
     * Computes a quantized 256D query embedding for an authenticated LAN mobile peer so Android/iOS
     * can search local synced Room vectors with zero on-device ML runtime.
     */
    suspend fun embedQueryQuantizedForLan(query: String): Pair<String, ByteArray>? {
        val trimmed = query.trim()
        if (trimmed.length < 2) return null
        val snap = _settings.value
        if (!snap.isTextReady) return null
        val version = snap.installedVersion ?: return null
        val vec = getOrComputeQueryVector(version, trimmed) ?: return null
        return version to SemanticVectorCodec.quantizeInt8(vec)
    }

    override suspend fun searchNotesAndFiles(
        query: String,
        scope: DeepSearchScope,
        corpus: DeepSearchCorpus,
        noteUuidByNoteId: Map<Long, String>,
        limit: Int,
    ): List<SemanticSearchHit> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val snap = _settings.value
        if (!snap.isTextReady) return emptyList()
        val version = snap.installedVersion ?: return emptyList()

        val queryVec = getOrComputeQueryVector(version, trimmed) ?: return emptyList()
        val scopedDocs = if (scope == DeepSearchScope.ACTIVE_SPACE) {
            corpus.documents.filter { it.isActiveSpace }
        } else {
            corpus.documents
        }
        val allowedNoteUuids = HashSet<String>(scopedDocs.size)
        val allowedFileStoredNames = HashSet<String>()
        for (doc in scopedDocs) {
            noteUuidByNoteId[doc.noteId]?.let { allowedNoteUuids += it }
            for (att in doc.attachments) allowedFileStoredNames += att.storedName
        }

        val rows = vectorCache.getLiveForModel(SEMANTIC_MODEL_ID, version)
        val bestByOwner = HashMap<Pair<String, String>, SemanticSearchHit>()
        for (row in rows) {
            val isNote = row.ownerKind == SEMANTIC_OWNER_NOTE || row.ownerKind == SEMANTIC_OWNER_SEALED_NOTE
            val isFile = row.ownerKind == SEMANTIC_OWNER_FILE || row.ownerKind == SEMANTIC_OWNER_SEALED_FILE
            if (isNote && row.ownerUuid !in allowedNoteUuids) continue
            if (isFile && row.ownerUuid !in allowedFileStoredNames) continue
            if (!isNote && !isFile) continue

            val score = SemanticVectorCodec.dotProductQuantized(queryVec, row.vectorBytes)
            val ownerKey = row.ownerKind to row.ownerUuid
            val prev = bestByOwner[ownerKey]
            if (prev == null || score > prev.score) {
                bestByOwner[ownerKey] = SemanticSearchHit(
                    ownerKind = row.ownerKind,
                    ownerUuid = row.ownerUuid,
                    itemKey = row.itemKey,
                    modality = row.modality,
                    score = score,
                    snippet = row.snippet,
                    lineNumber = row.lineNumber,
                )
            }
        }
        if (bestByOwner.isEmpty()) return emptyList()
        val cutoff = SemanticRanking.adaptiveSearchCutoff(
            allCandidateScores = bestByOwner.values.map { it.score },
            baseFloor = SemanticRanking.DEFAULT_MIN_SEARCH_FLOOR,
        )
        return bestByOwner.values
            .asSequence()
            .filter { it.score >= cutoff }
            .sortedByDescending { it.score }
            .take(limit)
            .toList()
    }

    override suspend fun searchGalleryFiles(
        query: String,
        files: List<GalleryFile>,
        limit: Int,
    ): Map<String, Pair<Float, SemanticModality>> {
        val trimmed = query.trim()
        if (trimmed.length < 2 || files.isEmpty()) return emptyMap()
        val snap = _settings.value
        if (!snap.isTextReady) return emptyMap()
        val version = snap.installedVersion ?: return emptyMap()

        val queryVec = getOrComputeQueryVector(version, trimmed, task = SemanticQueryTask.SEARCH) ?: return emptyMap()
        val fileByStored = files.associateBy { it.storedName }
        val rows = vectorCache.getLiveForModel(SEMANTIC_MODEL_ID, version)
        val best = HashMap<String, Pair<Float, SemanticModality>>()
        for (row in rows) {
            if (row.ownerKind != SEMANTIC_OWNER_FILE && row.ownerKind != SEMANTIC_OWNER_SEALED_FILE) continue
            val gf = fileByStored[row.ownerUuid] ?: continue
            if (gf.isSealed && row.containerUuid != gf.containerUuid) continue
            val score = SemanticVectorCodec.dotProductQuantized(queryVec, row.vectorBytes)
            val prev = best[row.ownerUuid]
            if (prev == null || score > prev.first) {
                best[row.ownerUuid] = score to row.modality
            }
        }
        if (best.isEmpty()) return emptyMap()
        val cutoff = SemanticRanking.adaptiveSearchCutoff(
            allCandidateScores = best.values.map { it.first },
            baseFloor = SemanticRanking.DEFAULT_MIN_SEARCH_FLOOR,
        )
        return best.entries
            .asSequence()
            .filter { it.value.first >= cutoff }
            .sortedByDescending { it.value.first }
            .take(limit)
            .associate { it.key to it.value }
    }

    override suspend fun findSimilarFiles(
        targetStoredName: String,
        files: List<GalleryFile>,
        limit: Int,
    ): Map<String, Pair<Float, SemanticModality>> =
        similarNotesEngine.findSimilarFiles(targetStoredName, files, limit = limit)

    override suspend fun findSimilarNotes(openNoteUuid: String, limit: Int): List<SimilarNoteItem> {
        if (!settingsStore.current.showSimilarNotes) return emptyList()
        val tree = noteRepository.getSpacesTreeFlow().first()
        return similarNotesEngine.findSimilarNotes(
            openNoteUuid = openNoteUuid,
            spacesTree = tree,
            limit = limit,
        )
    }

    override suspend fun prepareSettingsIndex(
        documents: List<Pair<String, String>>,
        cacheFingerprint: String,
    ) {
        val snap = _settings.value
        if (!snap.isTextReady) return
        val version = snap.installedVersion ?: return
        settingsSemanticIndex.ensurePrepared(version, cacheFingerprint, documents)
    }

    override suspend fun searchSettings(
        query: String,
        documents: List<Pair<String, String>>,
        cacheFingerprint: String,
    ): Map<String, Float> {
        val snap = _settings.value
        if (!snap.isTextReady) return emptyMap()
        val version = snap.installedVersion ?: return emptyMap()
        return settingsSemanticIndex.search(query, version, cacheFingerprint, documents)
    }

    override suspend fun rankAgendaPickerItems(
        query: String,
        noteUuids: Set<String>,
        attachmentStoredNames: Set<String>,
        attachmentHostNoteUuids: Map<String, List<String>>,
        eventCandidates: List<AgendaSemanticCandidate>,
        taskCandidates: List<AgendaSemanticCandidate>,
        minScore: Float,
        limitPerKind: Int,
    ): AgendaSemanticScores {
        val snap = _settings.value
        if (!snap.isTextReady) return AgendaSemanticScores()
        val version = snap.installedVersion ?: return AgendaSemanticScores()
        return agendaSemanticRanker.rank(
            modelVersion = version,
            query = query,
            noteUuids = noteUuids,
            attachmentStoredNames = attachmentStoredNames,
            attachmentHostNoteUuids = attachmentHostNoteUuids,
            eventCandidates = eventCandidates,
            taskCandidates = taskCandidates,
            minScore = minScore,
            limitPerKind = limitPerKind,
        )
    }

    override fun cancelComicIndexing() {
        comicIndexJob?.cancel()
        comicIndexJob = null
        val cur = _comicIndexProgress.value
        if (cur.isRunning) {
            val stopped = cur.copy(isRunning = false, isFinished = false, currentLabel = null)
            _comicIndexProgress.value = stopped
            SemanticSearchBridge.updateComicProgress(stopped)
        }
    }

    override suspend fun indexComicSeries(
        inputs: List<ComicSemanticSeriesInput>,
        includeInteriorPages: Boolean,
        silentIfUpToDate: Boolean,
    ) {
        val snap = _settings.value
        if (!snap.isTextReady) return
        val modelVersion = snap.installedVersion ?: return
        val visionReady = snap.visionEnabled &&
            modelManager.packStatesFlow.value[SemanticPackKind.VISION] is SemanticPackState.Installed

        if (inputs.isEmpty()) {
            if (!silentIfUpToDate) {
                val done = ComicSemanticIndexProgress(isRunning = false, isFinished = true)
                _comicIndexProgress.value = done
                SemanticSearchBridge.updateComicProgress(done)
            }
            return
        }

        if (silentIfUpToDate && comicIndexJob?.isActive == true) {
            return
        }
        if (!silentIfUpToDate) {
            comicIndexJob?.cancel()
        }

        val currentJob = this@DesktopSemanticCoordinator.scope.launch(Dispatchers.IO) {
            comicIndexMutex.withLock {
                var processed = 0
                var total = inputs.size
                var indexedText = 0
                var indexedVisual = 0
                var mutated = false
                var newlyIndexedSinceSync = 0
                var pendingItemsSinceFlush = 0
                val pendingUpserts = ArrayList<SemanticVectorEntity>(40)

                try {
                    val existingByKey = vectorDao.getAllPlainForSpaceIncludingDeleted(SEMANTIC_COMIC_SPACE_UUID)
                        .associateBy { it.itemKey }
                    val now = System.currentTimeMillis()

                    // Tombstone stale comic series keys removed from the library or belonging to another model version.
                    // Always preserve taxonomy anchor vectors stored in the same semantic space.
                    val activeKeys = HashSet<String>(inputs.size * 2 + ComicTaxonomy.ALL.size)
                    for (bucket in ComicTaxonomy.ALL) {
                        activeKeys += ComicTaxonomy.itemKeyFor(bucket)
                    }
                    for (input in inputs) {
                        activeKeys += ComicSemanticEngine.itemKeyText(input.seriesKey)
                        if (visionReady && !input.coverPath.isNullOrBlank()) {
                            activeKeys += ComicSemanticEngine.itemKeyVisual(input.seriesKey)
                        }
                    }
                    val staleKeys = existingByKey.values.mapNotNull { row ->
                        if (row.deletedAt != null) return@mapNotNull null
                        if (row.itemKey !in activeKeys || row.modelVersion != modelVersion) row.itemKey else null
                    }
                    if (staleKeys.isNotEmpty()) {
                        vectorDao.markDeletedByItemKeys(staleKeys, now)
                        vectorCache.invalidate()
                        mutated = true
                    }

                    val taxonomyMutated = runCatching {
                        ensureComicTaxonomyAnchorsLocked(modelVersion, existingByKey)
                    }.getOrDefault(false)
                    if (taxonomyMutated) {
                        mutated = true
                        driveSyncService?.scheduleSync()
                    }

                    data class DirtyComicInput(
                        val input: ComicSemanticSeriesInput,
                        val needsText: Boolean,
                        val needsVisual: Boolean,
                        val expectedTextHash: String,
                        val expectedVisualHash: String?,
                    )
                    val modeTag = if (includeInteriorPages) "p3" else "p1"
                    val dirtyInputs = ArrayList<DirtyComicInput>()
                    for (input in inputs) {
                        val textKey = ComicSemanticEngine.itemKeyText(input.seriesKey)
                        val expectedTextHash = "$modelVersion|ct1|${input.textHash}"
                        val existingText = existingByKey[textKey]
                        val textFresh = existingText != null &&
                            existingText.deletedAt == null &&
                            existingText.modelVersion == modelVersion &&
                            existingText.contentHash == expectedTextHash
                        val needsText = !textFresh && input.textDocument.isNotBlank()

                        val coverPath = input.coverPath
                        val expectedVisualHash = if (visionReady && !coverPath.isNullOrBlank()) {
                            "$modelVersion|cv1|$modeTag|${input.visualHash ?: coverPath}"
                        } else null
                        val needsVisual = if (expectedVisualHash != null) {
                            val visualKey = ComicSemanticEngine.itemKeyVisual(input.seriesKey)
                            val existingVisual = existingByKey[visualKey]
                            val visualFresh = existingVisual != null &&
                                existingVisual.deletedAt == null &&
                                existingVisual.modelVersion == modelVersion &&
                                existingVisual.contentHash == expectedVisualHash
                            !visualFresh
                        } else false

                        if (needsText || needsVisual) {
                            dirtyInputs += DirtyComicInput(
                                input = input,
                                needsText = needsText,
                                needsVisual = needsVisual,
                                expectedTextHash = expectedTextHash,
                                expectedVisualHash = expectedVisualHash,
                            )
                        }
                    }

                    val shortCircuitDone = dirtyInputs.isEmpty()
                    if (!shortCircuitDone) {
                        val totalAll = inputs.size
                        val alreadyDone = (totalAll - dirtyInputs.size).coerceAtLeast(0)
                        total = totalAll
                        processed = alreadyDone
                        val initial = ComicSemanticIndexProgress(
                            processed = alreadyDone,
                            total = totalAll,
                            isRunning = true,
                            isFinished = false,
                        )
                        _comicIndexProgress.value = initial
                        SemanticSearchBridge.updateComicProgress(initial)
                        var lastProgressEmitAt = System.currentTimeMillis()

                        for (dirty in dirtyInputs) {
                            coroutineContext.ensureActive()
                            val input = dirty.input
                            processed++
                            val nowMs = System.currentTimeMillis()
                            if (processed == alreadyDone + 1 || processed == total || nowMs - lastProgressEmitAt >= 150L) {
                                lastProgressEmitAt = nowMs
                                val textProgress = ComicSemanticIndexProgress(
                                    processed = processed,
                                    total = total,
                                    indexedText = indexedText,
                                    indexedVisual = indexedVisual,
                                    isRunning = true,
                                    isFinished = false,
                                    currentLabel = input.seriesName,
                                )
                                _comicIndexProgress.value = textProgress
                                SemanticSearchBridge.updateComicProgress(textProgress)
                            }

                            var itemProducedVector = false
                            if (dirty.needsText) {
                                val textKey = ComicSemanticEngine.itemKeyText(input.seriesKey)
                                val vec = runCatching {
                                    engine.embedDocument(title = input.seriesName, content = input.textDocument)
                                }.getOrNull()
                                if (vec != null) {
                                    pendingUpserts += SemanticVectorEntity(
                                        itemKey = textKey,
                                        ownerKind = SEMANTIC_OWNER_COMIC_SERIES,
                                        ownerUuid = input.seriesKey,
                                        containerUuid = null,
                                        spaceUuid = SEMANTIC_COMIC_SPACE_UUID,
                                        modality = SEMANTIC_MODALITY_TEXT,
                                        modelId = SEMANTIC_MODEL_ID,
                                        modelVersion = modelVersion,
                                        dims = vec.size,
                                        contentHash = dirty.expectedTextHash,
                                        vectorBytes = SemanticVectorCodec.quantizeInt8(vec),
                                        snippet = input.seriesName.take(120),
                                        lineNumber = null,
                                        sealedPayload = null,
                                        updatedAt = System.currentTimeMillis(),
                                        deletedAt = null,
                                    )
                                    indexedText++
                                    itemProducedVector = true
                                    mutated = true
                                }
                            }

                            val coverPath = input.coverPath
                            val expectedVisualHash = dirty.expectedVisualHash
                            if (dirty.needsVisual && !coverPath.isNullOrBlank() && expectedVisualHash != null) {
                                val visualKey = ComicSemanticEngine.itemKeyVisual(input.seriesKey)
                                val coverBytes = runCatching {
                                    val f = File(coverPath)
                                    if (f.isFile && f.length() in 64L..(12L * 1024L * 1024L)) f.readBytes() else null
                                }.getOrNull()
                                if (coverBytes != null) {
                                    val coverVec = runCatching {
                                        engine.embedImage(coverBytes, title = null)
                                    }.getOrNull()
                                    if (coverVec != null) {
                                        val interiorVecs = if (includeInteriorPages && input.sampleInteriorPages != null) {
                                            val pages = runCatching { input.sampleInteriorPages!!.invoke() }
                                                .getOrDefault(emptyList())
                                            pages.mapNotNull { pageBytes ->
                                                if (pageBytes.size < 64) return@mapNotNull null
                                                runCatching { engine.embedImage(pageBytes, title = null) }.getOrNull()
                                            }
                                        } else {
                                            emptyList()
                                        }
                                        val finalVisualVec = ComicSemanticEngine.combineWeightedVisualVectors(
                                            coverVec = coverVec,
                                            interiorVecs = interiorVecs,
                                        )
                                        pendingUpserts += SemanticVectorEntity(
                                            itemKey = visualKey,
                                            ownerKind = SEMANTIC_OWNER_COMIC_SERIES,
                                            ownerUuid = input.seriesKey,
                                            containerUuid = null,
                                            spaceUuid = SEMANTIC_COMIC_SPACE_UUID,
                                            modality = SEMANTIC_MODALITY_IMAGE,
                                            modelId = SEMANTIC_MODEL_ID,
                                            modelVersion = modelVersion,
                                            dims = finalVisualVec.size,
                                            contentHash = expectedVisualHash,
                                            vectorBytes = SemanticVectorCodec.quantizeInt8(finalVisualVec),
                                            snippet = input.seriesName.take(120),
                                            lineNumber = null,
                                            sealedPayload = null,
                                            updatedAt = System.currentTimeMillis(),
                                            deletedAt = null,
                                        )
                                        indexedVisual++
                                        itemProducedVector = true
                                        mutated = true
                                    }
                                }
                            }

                            if (itemProducedVector) {
                                pendingItemsSinceFlush++
                            }
                            if (pendingItemsSinceFlush >= 20 && pendingUpserts.isNotEmpty()) {
                                val flushedCount = pendingItemsSinceFlush
                                vectorDao.upsertAll(pendingUpserts.toList())
                                pendingUpserts.clear()
                                pendingItemsSinceFlush = 0
                                vectorCache.invalidate()
                                newlyIndexedSinceSync += flushedCount
                                if (newlyIndexedSinceSync >= 50) {
                                    newlyIndexedSinceSync = 0
                                    driveSyncService?.scheduleSync()
                                }
                            }
                        }
                        if (pendingUpserts.isNotEmpty()) {
                            val flushedCount = pendingItemsSinceFlush
                            vectorDao.upsertAll(pendingUpserts.toList())
                            pendingUpserts.clear()
                            pendingItemsSinceFlush = 0
                            vectorCache.invalidate()
                            newlyIndexedSinceSync += flushedCount
                        }
                    }

                    if (mutated) {
                        driveSyncService?.scheduleSync()
                    }
                    if (shortCircuitDone) {
                        if (!silentIfUpToDate) {
                            val finished = ComicSemanticIndexProgress(
                                processed = inputs.size,
                                total = inputs.size,
                                indexedText = 0,
                                indexedVisual = 0,
                                isRunning = false,
                                isFinished = true,
                                currentLabel = null,
                            )
                            _comicIndexProgress.value = finished
                            SemanticSearchBridge.updateComicProgress(finished)
                        }
                        return@withLock
                    }
                    val finished = ComicSemanticIndexProgress(
                        processed = processed,
                        total = total,
                        indexedText = indexedText,
                        indexedVisual = indexedVisual,
                        isRunning = false,
                        isFinished = true,
                        currentLabel = null,
                    )
                    _comicIndexProgress.value = finished
                    SemanticSearchBridge.updateComicProgress(finished)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    val stopped = ComicSemanticIndexProgress(
                        processed = processed,
                        total = total,
                        indexedText = indexedText,
                        indexedVisual = indexedVisual,
                        isRunning = false,
                        isFinished = false,
                        currentLabel = null,
                    )
                    _comicIndexProgress.value = stopped
                    SemanticSearchBridge.updateComicProgress(stopped)
                    throw cancelled
                } finally {
                    withContext(NonCancellable) {
                        if (pendingUpserts.isNotEmpty()) {
                            vectorDao.upsertAll(pendingUpserts.toList())
                            pendingUpserts.clear()
                            vectorCache.invalidate()
                        }
                        if (mutated) {
                            driveSyncService?.scheduleSync()
                        }
                    }
                    if (comicIndexJob === coroutineContext[Job]) {
                        comicIndexJob = null
                    }
                }
            }
        }
        comicIndexJob = currentJob
        currentJob.join()
    }

    override suspend fun searchComicSeries(
        query: String,
        mode: ComicSemanticMode,
        limit: Int,
    ): Map<String, ComicSemanticHit> {
        val trimmed = query.trim()
        if (trimmed.length < 2 || limit <= 0) return emptyMap()
        val snap = _settings.value
        if (!snap.isTextReady) return emptyMap()
        val version = snap.installedVersion ?: return emptyMap()
        val queryVec = getOrComputeQueryVector(version, trimmed, task = SemanticQueryTask.SEARCH) ?: return emptyMap()
        val entries = vectorCache.getComicEntries(modelId = SEMANTIC_MODEL_ID, modelVersion = version)
        if (entries.isEmpty()) return emptyMap()
        return ComicSemanticEngine.scoreQueryAgainstComicEntries(queryVec, entries, mode, limit)
    }

    override suspend fun findSimilarComicSeries(
        targetSeriesKey: String,
        mode: ComicSemanticMode,
        limit: Int,
    ): List<ComicSimilarSeriesResult> {
        if (targetSeriesKey.isBlank() || limit <= 0) return emptyList()
        val version = _settings.value.installedVersion
        val storyCorpus = if (mode == ComicSemanticMode.STORY || mode == ComicSemanticMode.ALL) {
            vectorCache.getComicSimilarityCorpus(modelVersion = version, modality = SemanticModality.TEXT)
        } else null
        val visualCorpus = if (mode == ComicSemanticMode.VISUAL || mode == ComicSemanticMode.ALL) {
            vectorCache.getComicSimilarityCorpus(modelVersion = version, modality = SemanticModality.IMAGE)
        } else null
        return ComicSemanticEngine.findSimilarSeriesFromCorpora(
            targetSeriesKey = targetSeriesKey,
            storyCorpus = storyCorpus,
            visualCorpus = visualCorpus,
            mode = mode,
            limit = limit,
        )
    }

    override suspend fun ensureComicTaxonomyAnchors() {
        val snap = _settings.value
        if (!snap.isTextReady) return
        val modelVersion = snap.installedVersion ?: return
        withContext(Dispatchers.IO) {
            comicIndexMutex.withLock {
                val existingByKey = vectorDao.getAllPlainForSpaceIncludingDeleted(SEMANTIC_COMIC_SPACE_UUID)
                    .associateBy { it.itemKey }
                val mutated = ensureComicTaxonomyAnchorsLocked(modelVersion, existingByKey)
                if (mutated) {
                    driveSyncService?.scheduleSync()
                }
            }
        }
    }

    private suspend fun ensureComicTaxonomyAnchorsLocked(
        modelVersion: String,
        existingByKey: Map<String, SemanticVectorEntity>,
    ): Boolean {
        val upserts = ArrayList<SemanticVectorEntity>()
        val now = System.currentTimeMillis()
        for (bucket in ComicTaxonomy.ALL) {
            val itemKey = ComicTaxonomy.itemKeyFor(bucket)
            val expectedHash = ComicTaxonomy.contentHashFor(bucket, modelVersion)
            val existing = existingByKey[itemKey]
            val fresh = existing != null &&
                existing.deletedAt == null &&
                existing.modelVersion == modelVersion &&
                existing.contentHash == expectedHash
            if (fresh) continue
            val vec = runCatching {
                engine.embedQuery(bucket.anchorPrompt, task = SemanticQueryTask.SEARCH)
            }.getOrNull() ?: continue
            upserts += SemanticVectorEntity(
                itemKey = itemKey,
                ownerKind = SEMANTIC_OWNER_COMIC_TAXONOMY,
                ownerUuid = bucket.id,
                containerUuid = null,
                spaceUuid = SEMANTIC_COMIC_SPACE_UUID,
                modality = ComicTaxonomy.modalityFor(bucket).wire,
                modelId = SEMANTIC_MODEL_ID,
                modelVersion = modelVersion,
                dims = vec.size,
                contentHash = expectedHash,
                vectorBytes = SemanticVectorCodec.quantizeInt8(vec),
                snippet = bucket.id,
                lineNumber = null,
                sealedPayload = null,
                updatedAt = now,
                deletedAt = null,
            )
        }
        if (upserts.isEmpty()) return false
        vectorDao.upsertAll(upserts)
        vectorCache.invalidate()
        return true
    }

    override suspend fun getComicCorpusSnapshot(): ComicSemanticCorpusSnapshot {
        val version = _settings.value.installedVersion
        val storyCorpus = vectorCache.getComicSimilarityCorpus(modelVersion = version, modality = SemanticModality.TEXT)
        val visualCorpus = vectorCache.getComicSimilarityCorpus(modelVersion = version, modality = SemanticModality.IMAGE)
        val (genreAnchors, visualAnchors) = vectorCache.getComicTaxonomyAnchors(modelVersion = version)
        return ComicSemanticCorpusSnapshot(
            storyCorpus = storyCorpus,
            visualCorpus = visualCorpus,
            genreAnchors = genreAnchors,
            visualAnchors = visualAnchors,
        )
    }

    override fun setEnabled(enabled: Boolean) {
        _lastErrorFlow.value = null
        settingsStore.setEnabled(enabled)
        if (enabled) {
            val textPack = modelManager.packStatesFlow.value[SemanticPackKind.TEXT]
            if (textPack !is SemanticPackState.Installed && textPack !is SemanticPackState.Downloading) {
                downloadPack(SemanticPackKind.TEXT)
            } else {
                indexer.scheduleIndex(immediate = true)
            }
            scope.launch { runCatching { modelManager.checkForUpdatesIfDue(force = false) } }
        } else {
            scope.launch { engine.unload() }
        }
    }

    override fun setVisionEnabled(enabled: Boolean) {
        _lastErrorFlow.value = null
        settingsStore.setVisionEnabled(enabled)
        if (enabled) {
            val pack = modelManager.packStatesFlow.value[SemanticPackKind.VISION]
            if (pack !is SemanticPackState.Installed && pack !is SemanticPackState.Downloading) {
                downloadPack(SemanticPackKind.VISION)
            } else {
                indexer.scheduleIndex(immediate = true)
            }
        }
    }

    override fun setAudioEnabled(enabled: Boolean) {
        _lastErrorFlow.value = null
        settingsStore.setAudioEnabled(enabled)
        if (enabled) {
            val pack = modelManager.packStatesFlow.value[SemanticPackKind.AUDIO]
            if (pack !is SemanticPackState.Installed && pack !is SemanticPackState.Downloading) {
                downloadPack(SemanticPackKind.AUDIO)
            } else {
                indexer.scheduleIndex(immediate = true)
            }
        }
    }

    override fun setDriveSyncEnabled(enabled: Boolean) {
        settingsStore.setDriveSyncEnabled(enabled)
        if (enabled) driveSyncService?.scheduleSync()
    }

    override fun setShowSimilarNotes(show: Boolean) {
        settingsStore.setShowSimilarNotes(show)
    }

    override fun downloadPack(pack: SemanticPackKind) {
        _lastErrorFlow.value = null
        packDownloadJobs[pack]?.cancel()
        packDownloadJobs[pack] = scope.launch(Dispatchers.IO) {
            val res = modelManager.downloadPack(pack)
            res.onFailure { _lastErrorFlow.value = it.message }
            res.onSuccess {
                if (pack == SemanticPackKind.VISION) settingsStore.setVisionEnabled(true)
                if (pack == SemanticPackKind.AUDIO) settingsStore.setAudioEnabled(true)
                if (settingsStore.current.enabled) indexer.scheduleIndex(immediate = true)
            }
        }
    }

    override fun cancelDownload(pack: SemanticPackKind) {
        packDownloadJobs.remove(pack)?.cancel()
        modelManager.cancelDownload(pack)
    }

    override fun removePack(pack: SemanticPackKind) {
        scope.launch(Dispatchers.IO) {
            clearQueryCache()
            vectorCache.invalidate()
            engine.unload()
            modelManager.removePack(pack)
            if (pack == SemanticPackKind.VISION) settingsStore.setVisionEnabled(false)
            if (pack == SemanticPackKind.AUDIO) settingsStore.setAudioEnabled(false)
        }
    }

    override fun checkForModelUpdates() {
        updateJob?.cancel()
        updateJob = scope.launch(Dispatchers.IO) {
            runCatching { modelManager.checkForUpdatesIfDue(force = true) }
                .onFailure { _lastErrorFlow.value = it.message }
        }
    }

    override fun updateModelNow() {
        updateJob?.cancel()
        updateJob = scope.launch(Dispatchers.IO) {
            agendaSemanticRanker.clear()
            clearQueryCache()
            vectorCache.invalidate()
            engine.unload()
            val res = modelManager.updateInstalledPacks()
            res.onFailure { _lastErrorFlow.value = it.message }
            res.onSuccess { indexer.scheduleIndex(immediate = true) }
        }
    }

    override fun dismissModelUpdate() {
        modelManager.dismissUpdate()
    }

    override fun reindexNow() {
        indexer.scheduleIndex(immediate = true, forceRebuild = true)
    }

    private suspend fun extractRowPayload(row: SemanticVectorEntity): ExtractedSemanticRow? {
        if (row.containerUuid == null) {
            val vec = row.vectorBytes ?: return null
            val mod = SemanticModality.fromWire(row.modality) ?: SemanticModality.TEXT
            return ExtractedSemanticRow(vec, mod, row.snippet, row.lineNumber)
        }
        val rowContainerUuid = row.containerUuid ?: return null
        val vaultRef = vault ?: return null
        if (!vaultRef.isOpen(rowContainerUuid)) return null
        val sealed = row.sealedPayload ?: return null
        val plain = vaultRef.openSemanticPiece(
            containerUuid = rowContainerUuid,
            itemUuid = SemanticVectorCodec.semanticPieceUuid(row.itemKey),
            sealed = sealed,
        ) ?: return null
        return try {
            val decoded = SemanticVectorCodec.decodeSealedPayload(plain) ?: return null
            ExtractedSemanticRow(decoded.vectorBytes, decoded.modality, decoded.snippet, decoded.lineNumber)
        } finally {
            plain.fill(0)
        }
    }

    private fun buildSnapshot(
        cfg: SemanticConfig,
        packs: Map<SemanticPackKind, SemanticPackState>,
        stats: SemanticIndexStats,
        progress: SemanticIndexProgress,
        update: SemanticModelUpdateInfo?,
        checking: Boolean,
        warm: Boolean,
        lastError: String?,
    ): SemanticSettingsSnapshot = SemanticSettingsSnapshot(
        isDesktopEngineSupported = true,
        enabled = cfg.enabled,
        visionEnabled = cfg.visionEnabled,
        audioEnabled = cfg.audioEnabled,
        driveSyncEnabled = cfg.driveSyncEnabled,
        showSimilarNotes = cfg.showSimilarNotes,
        modelId = SEMANTIC_MODEL_ID,
        installedVersion = cfg.installedVersion,
        textPack = packs[SemanticPackKind.TEXT] ?: SemanticPackState.NotInstalled,
        visionPack = packs[SemanticPackKind.VISION] ?: SemanticPackState.NotInstalled,
        audioPack = packs[SemanticPackKind.AUDIO] ?: SemanticPackState.NotInstalled,
        isEngineWarm = warm,
        indexedNoteVectors = stats.plainNoteRows,
        indexedFileVectors = stats.plainFileRows,
        indexedSealedVectors = stats.sealedRows,
        indexProgress = progress,
        availableUpdate = update,
        isCheckingUpdate = checking,
        lastError = lastError,
    )
}
