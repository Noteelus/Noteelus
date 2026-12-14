package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.local.dao.SemanticIndexStats
import com.melanoxy.noteelus.data.local.dao.SemanticVectorDao
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.vault.ContainerVault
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
) : SemanticSearchService, SemanticController {

    private val similarNotesEngine = SimilarNotesEngine(vectorDao, vault)
    private val _settings = MutableStateFlow(buildSnapshot(SemanticIndexStats(0, 0, 0, 0)))
    override val settingsFlow: StateFlow<SemanticSettingsSnapshot> = _settings.asStateFlow()

    fun start() {
        SemanticSearchBridge.attach(this, this)
        scope.launch {
            combine(vectorDao.observeStats(), settingsStore.configFlow) { stats, _ ->
                buildSnapshot(stats)
            }.collectLatest { snap ->
                _settings.value = snap
                SemanticSearchBridge.update(snap)
            }
        }
    }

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
