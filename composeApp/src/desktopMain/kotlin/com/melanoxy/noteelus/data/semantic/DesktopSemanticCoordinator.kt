package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.data.local.dao.DocumentFileDao
import com.melanoxy.noteelus.data.local.dao.SemanticIndexStats
import com.melanoxy.noteelus.data.local.dao.SemanticVectorDao
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.GalleryFile
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.appDataDirectory
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.di.getOrNullIfOpen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.Koin
import java.awt.GraphicsEnvironment
import java.io.File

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
        embedQuery = { q -> engine.embedQuery(q) },
    )

    private val agendaSemanticRanker = DesktopAgendaSemanticRanker(
        vectorDao = vectorDao,
        extractRowPayload = ::extractRowPayload,
        embedQuery = { q -> engine.embedQuery(q) },
        embedDocument = { text -> engine.embedDocument(null, text) },
    )

    private val _lastErrorFlow = MutableStateFlow<String?>(null)
    private val _settings = MutableStateFlow(SemanticSettingsSnapshot(isDesktopEngineSupported = true))
    override val settingsFlow: StateFlow<SemanticSettingsSnapshot> = _settings.asStateFlow()

    private var startupJob: Job? = null
    private var snapshotJob: Job? = null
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
    }

    fun stop() {
        startupJob?.cancel()
        startupJob = null
        snapshotJob?.cancel()
        snapshotJob = null
        packDownloadJobs.values.forEach { it.cancel() }
        packDownloadJobs.clear()
        updateJob?.cancel()
        indexer.stop()
        clipboardIndex.stop()
        agendaSemanticRanker.clear()
        engine.close()
        SemanticSearchBridge.detach(this)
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

        val queryVec = runCatching { engine.embedQuery(trimmed) }.getOrNull() ?: return emptyList()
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

        val rows = vectorDao.getLiveForModel(SEMANTIC_MODEL_ID, version)
        val bestByOwner = HashMap<Pair<String, String>, SemanticSearchHit>()
        for (row in rows) {
            val isNote = row.ownerKind == SEMANTIC_OWNER_NOTE || row.ownerKind == SEMANTIC_OWNER_SEALED_NOTE
            val isFile = row.ownerKind == SEMANTIC_OWNER_FILE || row.ownerKind == SEMANTIC_OWNER_SEALED_FILE
            if (isNote && row.ownerUuid !in allowedNoteUuids) continue
            if (isFile && row.ownerUuid !in allowedFileStoredNames) continue

            val (vecBytes, modality, snippet, lineNumber) = extractRowPayload(row) ?: continue
            val score = SemanticVectorCodec.dotProductQuantized(queryVec, vecBytes)
            if (score < 0.62f) continue

            val ownerKey = row.ownerKind to row.ownerUuid
            val prev = bestByOwner[ownerKey]
            if (prev == null || score > prev.score) {
                bestByOwner[ownerKey] = SemanticSearchHit(
                    ownerKind = row.ownerKind,
                    ownerUuid = row.ownerUuid,
                    itemKey = row.itemKey,
                    modality = modality,
                    score = score,
                    snippet = snippet,
                    lineNumber = lineNumber,
                )
            }
        }
        return bestByOwner.values.sortedByDescending { it.score }.take(limit)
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

        val queryVec = runCatching { engine.embedQuery(trimmed) }.getOrNull() ?: return emptyMap()
        val fileByStored = files.associateBy { it.storedName }
        val rows = vectorDao.getLiveForModel(SEMANTIC_MODEL_ID, version)
        val best = HashMap<String, Pair<Float, SemanticModality>>()
        for (row in rows) {
            if (row.ownerKind != SEMANTIC_OWNER_FILE && row.ownerKind != SEMANTIC_OWNER_SEALED_FILE) continue
            val gf = fileByStored[row.ownerUuid] ?: continue
            if (gf.isSealed && row.containerUuid != gf.containerUuid) continue
            val (vecBytes, modality, _, _) = extractRowPayload(row) ?: continue
            val score = SemanticVectorCodec.dotProductQuantized(queryVec, vecBytes)
            if (score < 0.62f) continue
            val prev = best[row.ownerUuid]
            if (prev == null || score > prev.first) {
                best[row.ownerUuid] = score to modality
            }
        }
        return best.entries.sortedByDescending { it.value.first }.take(limit).associate { it.key to it.value }
    }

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
        val vaultRef = vault ?: return null
        if (!vaultRef.isOpen(row.containerUuid)) return null
        val sealed = row.sealedPayload ?: return null
        val plain = vaultRef.openSemanticPiece(
            containerUuid = row.containerUuid,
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
