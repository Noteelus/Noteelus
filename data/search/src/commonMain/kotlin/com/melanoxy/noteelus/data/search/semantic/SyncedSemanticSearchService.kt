package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.database.dao.SemanticIndexStats
import com.melanoxy.noteelus.core.database.dao.SemanticVectorDao
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_IMAGE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_TEXT
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_SERIES
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Lightweight read-only [SemanticSearchService] for Android / iOS (zero ML runtime, zero compute).
 * Reads synced quantized vectors from Room to power « Notes similaires » and Settings status.
 */
class SyncedSemanticSearchService(
    private val vectorDao: SemanticVectorDao,
    private val noteRepository: NoteRepository,
    private val settingsStore: SemanticSettingsStore,
    private val vault: ContainerVault? = null,
    private val scope: CoroutineScope,
    private val untitledLabel: () -> String = { "Sans titre" },
    private val remoteQueryEmbedder: (suspend (String) -> Pair<String, ByteArray>?)? = null,
) : SemanticSearchService, SemanticController {

    private val vectorCache = SemanticVectorMemoryCache(vectorDao, vault)
    private val similarNotesEngine = SimilarNotesEngine(vectorDao, vault)
    private val _settings = MutableStateFlow(buildSnapshot(SemanticIndexStats(0, 0, 0, 0)))
    override val settingsFlow: StateFlow<SemanticSettingsSnapshot> = _settings.asStateFlow()

    private val _comicStats = MutableStateFlow(ComicSemanticStats())
    override val comicStatsFlow: StateFlow<ComicSemanticStats> = _comicStats.asStateFlow()

    fun start() {
        SemanticSearchBridge.attach(this, this)
        scope.launch {
            combine(vectorDao.observeStats(), settingsStore.configFlow) { stats, _ ->
                vectorCache.invalidate()
                buildSnapshot(stats)
            }.collectLatest { snap ->
                _settings.value = snap
                SemanticSearchBridge.update(snap)
            }
        }
        scope.launch {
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

    override suspend fun searchNotesAndFiles(
        query: String,
        scope: DeepSearchScope,
        corpus: DeepSearchCorpus,
        noteUuidByNoteId: Map<Long, String>,
        limit: Int,
    ): List<SemanticSearchHit> {
        val trimmed = query.trim()
        val embedder = remoteQueryEmbedder ?: return emptyList()
        if (trimmed.length < 2) return emptyList()
        val (version, quantizedQuery) = runCatching { embedder(trimmed) }.getOrNull() ?: return emptyList()
        val queryVec = runCatching { SemanticVectorCodec.dequantizeInt8(quantizedQuery) }.getOrNull() ?: return emptyList()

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
        val cutoff = SemanticRanking.adaptiveSearchCutoff(bestByOwner.values.map { it.score })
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
        val embedder = remoteQueryEmbedder ?: return emptyMap()
        if (trimmed.length < 2 || files.isEmpty()) return emptyMap()
        val (version, quantizedQuery) = runCatching { embedder(trimmed) }.getOrNull() ?: return emptyMap()
        val queryVec = runCatching { SemanticVectorCodec.dequantizeInt8(quantizedQuery) }.getOrNull() ?: return emptyMap()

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
        val cutoff = SemanticRanking.adaptiveSearchCutoff(best.values.map { it.first })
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
            untitledLabel = untitledLabel(),
            limit = limit,
        )
    }

    override suspend fun searchComicSeries(
        query: String,
        mode: ComicSemanticMode,
        limit: Int,
    ): Map<String, ComicSemanticHit> {
        val trimmed = query.trim()
        val embedder = remoteQueryEmbedder ?: return emptyMap()
        if (trimmed.length < 2 || limit <= 0) return emptyMap()
        val (version, quantizedQuery) = runCatching { embedder(trimmed) }.getOrNull() ?: return emptyMap()
        val queryVec = runCatching { SemanticVectorCodec.dequantizeInt8(quantizedQuery) }.getOrNull() ?: return emptyMap()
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
        val storyCorpus = if (mode == ComicSemanticMode.STORY || mode == ComicSemanticMode.ALL) {
            vectorCache.getComicSimilarityCorpus(modelVersion = null, modality = SemanticModality.TEXT)
        } else null
        val visualCorpus = if (mode == ComicSemanticMode.VISUAL || mode == ComicSemanticMode.ALL) {
            vectorCache.getComicSimilarityCorpus(modelVersion = null, modality = SemanticModality.IMAGE)
        } else null
        return ComicSemanticEngine.findSimilarSeriesFromCorpora(
            targetSeriesKey = targetSeriesKey,
            storyCorpus = storyCorpus,
            visualCorpus = visualCorpus,
            mode = mode,
            limit = limit,
        )
    }

    override suspend fun getComicCorpusSnapshot(): ComicSemanticCorpusSnapshot {
        val storyCorpus = vectorCache.getComicSimilarityCorpus(modelVersion = null, modality = SemanticModality.TEXT)
        val visualCorpus = vectorCache.getComicSimilarityCorpus(modelVersion = null, modality = SemanticModality.IMAGE)
        val (genreAnchors, visualAnchors) = vectorCache.getComicTaxonomyAnchors(modelVersion = null)
        return ComicSemanticCorpusSnapshot(
            storyCorpus = storyCorpus,
            visualCorpus = visualCorpus,
            genreAnchors = genreAnchors,
            visualAnchors = visualAnchors,
        )
    }

    override fun setEnabled(enabled: Boolean) {
        settingsStore.setEnabled(enabled)
    }

    override fun setVisionEnabled(enabled: Boolean) {
        settingsStore.setVisionEnabled(enabled)
    }

    override fun setAudioEnabled(enabled: Boolean) {
        settingsStore.setAudioEnabled(enabled)
    }

    override fun setDriveSyncEnabled(enabled: Boolean) {
        settingsStore.setDriveSyncEnabled(enabled)
    }

    override fun setShowSimilarNotes(show: Boolean) {
        settingsStore.setShowSimilarNotes(show)
    }

    override fun downloadPack(pack: SemanticPackKind) = Unit
    override fun cancelDownload(pack: SemanticPackKind) = Unit
    override fun removePack(pack: SemanticPackKind) = Unit
    override fun checkForModelUpdates() = Unit
    override fun updateModelNow() = Unit
    override fun dismissModelUpdate() = Unit
    override fun reindexNow() = Unit

    private fun buildSnapshot(stats: SemanticIndexStats): SemanticSettingsSnapshot {
        val cfg = settingsStore.current
        return SemanticSettingsSnapshot(
            isDesktopEngineSupported = false,
            enabled = cfg.enabled,
            visionEnabled = cfg.visionEnabled,
            audioEnabled = cfg.audioEnabled,
            driveSyncEnabled = cfg.driveSyncEnabled,
            showSimilarNotes = cfg.showSimilarNotes,
            indexedNoteVectors = stats.plainNoteRows,
            indexedFileVectors = stats.plainFileRows,
            indexedSealedVectors = stats.sealedRows,
        )
    }
}
