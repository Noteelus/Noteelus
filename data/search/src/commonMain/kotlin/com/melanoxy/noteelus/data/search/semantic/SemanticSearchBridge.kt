package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.Volatile

data class SemanticSearchHit(
    val ownerKind: String,
    val ownerUuid: String,
    val itemKey: String,
    val modality: SemanticModality,
    val score: Float,
    val snippet: String?,
    val lineNumber: Int?,
)

data class SimilarNoteItem(
    val noteId: Long,
    val noteUuid: String,
    val title: String,
    val icon: String?,
    val spaceId: Long?,
    val spaceName: String,
    val spaceAccentColor: AccentColor?,
    val pathLabel: String,
    val similarity: Float,
)

data class AgendaSemanticCandidate(
    val id: String,
    val text: String,
)

data class AgendaSemanticScores(
    val noteScores: Map<String, Float> = emptyMap(),
    val attachmentScores: Map<String, Pair<Float, SemanticModality>> = emptyMap(),
    val eventScores: Map<String, Float> = emptyMap(),
    val taskScores: Map<String, Float> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = noteScores.isEmpty() &&
            attachmentScores.isEmpty() &&
            eventScores.isEmpty() &&
            taskScores.isEmpty()
}

interface SemanticSearchService {
    val settingsFlow: StateFlow<SemanticSettingsSnapshot>
    val comicIndexProgressFlow: StateFlow<ComicSemanticIndexProgress>
        get() = MutableStateFlow(ComicSemanticIndexProgress())
    val comicStatsFlow: StateFlow<ComicSemanticStats>
        get() = MutableStateFlow(ComicSemanticStats())

    suspend fun searchNotesAndFiles(
        query: String,
        scope: DeepSearchScope,
        corpus: DeepSearchCorpus,
        noteUuidByNoteId: Map<Long, String>,
        limit: Int = 30,
    ): List<SemanticSearchHit> = emptyList()

    suspend fun searchGalleryFiles(
        query: String,
        files: List<GalleryFile>,
        limit: Int = 60,
    ): Map<String, Pair<Float, SemanticModality>> = emptyMap()

    suspend fun findSimilarFiles(
        targetStoredName: String,
        files: List<GalleryFile>,
        limit: Int = 24,
    ): Map<String, Pair<Float, SemanticModality>> = emptyMap()

    suspend fun findSimilarNotes(
        openNoteUuid: String,
        limit: Int = 5,
    ): List<SimilarNoteItem> = emptyList()

    suspend fun prepareSettingsIndex(
        documents: List<Pair<String, String>>,
        cacheFingerprint: String,
    ) {}

    suspend fun searchSettings(
        query: String,
        documents: List<Pair<String, String>>,
        cacheFingerprint: String,
    ): Map<String, Float> = emptyMap()

    suspend fun rankAgendaPickerItems(
        query: String,
        noteUuids: Set<String> = emptySet(),
        attachmentStoredNames: Set<String> = emptySet(),
        attachmentHostNoteUuids: Map<String, List<String>> = emptyMap(),
        eventCandidates: List<AgendaSemanticCandidate> = emptyList(),
        taskCandidates: List<AgendaSemanticCandidate> = emptyList(),
        minScore: Float = 0.60f,
        limitPerKind: Int = 8,
    ): AgendaSemanticScores = AgendaSemanticScores()

    suspend fun indexComicSeries(
        inputs: List<ComicSemanticSeriesInput>,
        includeInteriorPages: Boolean = false,
        silentIfUpToDate: Boolean = false,
    ) {}

    fun cancelComicIndexing() {}

    suspend fun searchComicSeries(
        query: String,
        mode: ComicSemanticMode = ComicSemanticMode.ALL,
        limit: Int = 40,
    ): Map<String, ComicSemanticHit> = emptyMap()

    suspend fun findSimilarComicSeries(
        targetSeriesKey: String,
        mode: ComicSemanticMode = ComicSemanticMode.STORY,
        limit: Int = 12,
    ): List<ComicSimilarSeriesResult> = emptyList()

    suspend fun ensureComicTaxonomyAnchors() {}

    suspend fun getComicCorpusSnapshot(): ComicSemanticCorpusSnapshot = ComicSemanticCorpusSnapshot.EMPTY
}

interface SemanticController {
    fun setEnabled(enabled: Boolean)
    fun setVisionEnabled(enabled: Boolean)
    fun setAudioEnabled(enabled: Boolean)
    fun setDriveSyncEnabled(enabled: Boolean)
    fun setShowSimilarNotes(show: Boolean)
    fun downloadPack(pack: SemanticPackKind)
    fun cancelDownload(pack: SemanticPackKind)
    fun removePack(pack: SemanticPackKind)
    fun checkForModelUpdates()
    fun updateModelNow()
    fun dismissModelUpdate()
    fun reindexNow()
}

object NoOpSemanticSearchService : SemanticSearchService {
    private val empty = MutableStateFlow(SemanticSettingsSnapshot())
    override val settingsFlow: StateFlow<SemanticSettingsSnapshot> = empty.asStateFlow()
}

object SemanticSearchBridge {
    private val _settings = MutableStateFlow(SemanticSettingsSnapshot())
    val settingsFlow: StateFlow<SemanticSettingsSnapshot> = _settings.asStateFlow()

    private val _comicIndexProgress = MutableStateFlow(ComicSemanticIndexProgress())
    val comicIndexProgressFlow: StateFlow<ComicSemanticIndexProgress> = _comicIndexProgress.asStateFlow()

    private val _comicStats = MutableStateFlow(ComicSemanticStats())
    val comicStatsFlow: StateFlow<ComicSemanticStats> = _comicStats.asStateFlow()

    @Volatile
    var controller: SemanticController? = null
        private set

    @Volatile
    var service: SemanticSearchService = NoOpSemanticSearchService
        private set

    fun attach(service: SemanticSearchService, controller: SemanticController?) {
        this.service = service
        this.controller = controller
        _settings.value = service.settingsFlow.value
        _comicIndexProgress.value = service.comicIndexProgressFlow.value
        _comicStats.value = service.comicStatsFlow.value
    }

    fun update(snapshot: SemanticSettingsSnapshot) {
        _settings.value = snapshot
    }

    fun updateComicProgress(progress: ComicSemanticIndexProgress) {
        _comicIndexProgress.value = progress
    }

    fun updateComicStats(stats: ComicSemanticStats) {
        _comicStats.value = stats
    }

    fun detach(service: SemanticSearchService) {
        if (this.service === service) {
            this.service = NoOpSemanticSearchService
            this.controller = null
            _settings.value = SemanticSettingsSnapshot()
            _comicIndexProgress.value = ComicSemanticIndexProgress()
            _comicStats.value = ComicSemanticStats()
        }
    }

    suspend fun searchNotesAndFiles(
        query: String,
        scope: DeepSearchScope,
        corpus: DeepSearchCorpus,
        noteUuidByNoteId: Map<Long, String>,
        limit: Int = 30,
    ): List<SemanticSearchHit> = service.searchNotesAndFiles(query, scope, corpus, noteUuidByNoteId, limit)

    suspend fun searchGalleryFiles(
        query: String,
        files: List<GalleryFile>,
        limit: Int = 60,
    ): Map<String, Pair<Float, SemanticModality>> = service.searchGalleryFiles(query, files, limit)

    suspend fun findSimilarFiles(
        targetStoredName: String,
        files: List<GalleryFile>,
        limit: Int = 24,
    ): Map<String, Pair<Float, SemanticModality>> = service.findSimilarFiles(targetStoredName, files, limit)

    suspend fun findSimilarNotes(
        openNoteUuid: String,
        limit: Int = 5,
    ): List<SimilarNoteItem> = service.findSimilarNotes(openNoteUuid, limit)

    suspend fun prepareSettingsIndex(
        documents: List<Pair<String, String>>,
        cacheFingerprint: String,
    ) = service.prepareSettingsIndex(documents, cacheFingerprint)

    suspend fun searchSettings(
        query: String,
        documents: List<Pair<String, String>>,
        cacheFingerprint: String,
    ): Map<String, Float> = service.searchSettings(query, documents, cacheFingerprint)

    suspend fun rankAgendaPickerItems(
        query: String,
        noteUuids: Set<String> = emptySet(),
        attachmentStoredNames: Set<String> = emptySet(),
        attachmentHostNoteUuids: Map<String, List<String>> = emptyMap(),
        eventCandidates: List<AgendaSemanticCandidate> = emptyList(),
        taskCandidates: List<AgendaSemanticCandidate> = emptyList(),
        minScore: Float = 0.60f,
        limitPerKind: Int = 8,
    ): AgendaSemanticScores = service.rankAgendaPickerItems(
        query = query,
        noteUuids = noteUuids,
        attachmentStoredNames = attachmentStoredNames,
        attachmentHostNoteUuids = attachmentHostNoteUuids,
        eventCandidates = eventCandidates,
        taskCandidates = taskCandidates,
        minScore = minScore,
        limitPerKind = limitPerKind,
    )

    suspend fun indexComicSeries(
        inputs: List<ComicSemanticSeriesInput>,
        includeInteriorPages: Boolean = false,
        silentIfUpToDate: Boolean = false,
    ) = service.indexComicSeries(inputs, includeInteriorPages, silentIfUpToDate)

    fun cancelComicIndexing() = service.cancelComicIndexing()

    suspend fun searchComicSeries(
        query: String,
        mode: ComicSemanticMode = ComicSemanticMode.ALL,
        limit: Int = 40,
    ): Map<String, ComicSemanticHit> = service.searchComicSeries(query, mode, limit)

    suspend fun findSimilarComicSeries(
        targetSeriesKey: String,
        mode: ComicSemanticMode = ComicSemanticMode.STORY,
        limit: Int = 12,
    ): List<ComicSimilarSeriesResult> = service.findSimilarComicSeries(targetSeriesKey, mode, limit)

    suspend fun ensureComicTaxonomyAnchors() = service.ensureComicTaxonomyAnchors()

    suspend fun getComicCorpusSnapshot(): ComicSemanticCorpusSnapshot = service.getComicCorpusSnapshot()
}
