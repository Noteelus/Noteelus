package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.data.local.dao.SemanticVectorDao
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.semantic.NotesMapEngine
import com.melanoxy.noteelus.data.semantic.NotesMapGraph
import com.melanoxy.noteelus.data.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.data.vault.ContainerVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.file_name_untitled
import noteelus.composeapp.generated.resources.notes_map_all_spaces
import noteelus.composeapp.generated.resources.notes_map_clear_search_a11y
import noteelus.composeapp.generated.resources.notes_map_close_a11y
import noteelus.composeapp.generated.resources.notes_map_coverage_badge
import noteelus.composeapp.generated.resources.notes_map_coverage_indexing
import noteelus.composeapp.generated.resources.notes_map_diag_indexed_notes
import noteelus.composeapp.generated.resources.notes_map_diag_locked
import noteelus.composeapp.generated.resources.notes_map_diag_media
import noteelus.composeapp.generated.resources.notes_map_diag_mobile_hint
import noteelus.composeapp.generated.resources.notes_map_diag_model
import noteelus.composeapp.generated.resources.notes_map_diag_model_none
import noteelus.composeapp.generated.resources.notes_map_diag_open_settings
import noteelus.composeapp.generated.resources.notes_map_diag_reindex
import noteelus.composeapp.generated.resources.notes_map_diag_sealed
import noteelus.composeapp.generated.resources.notes_map_diag_title
import noteelus.composeapp.generated.resources.notes_map_diag_vectors
import noteelus.composeapp.generated.resources.notes_map_empty
import noteelus.composeapp.generated.resources.notes_map_filter_explicit
import noteelus.composeapp.generated.resources.notes_map_filter_media
import noteelus.composeapp.generated.resources.notes_map_filter_semantic
import noteelus.composeapp.generated.resources.notes_map_filter_similarity
import noteelus.composeapp.generated.resources.notes_map_filter_unindexed
import noteelus.composeapp.generated.resources.notes_map_filters_button
import noteelus.composeapp.generated.resources.notes_map_inspector_chunks
import noteelus.composeapp.generated.resources.notes_map_inspector_chunks_more
import noteelus.composeapp.generated.resources.notes_map_inspector_concepts
import noteelus.composeapp.generated.resources.notes_map_inspector_document
import noteelus.composeapp.generated.resources.notes_map_inspector_encrypted
import noteelus.composeapp.generated.resources.notes_map_inspector_indexed_chunks
import noteelus.composeapp.generated.resources.notes_map_inspector_links_stat
import noteelus.composeapp.generated.resources.notes_map_inspector_local
import noteelus.composeapp.generated.resources.notes_map_inspector_media
import noteelus.composeapp.generated.resources.notes_map_inspector_neighbors
import noteelus.composeapp.generated.resources.notes_map_inspector_open
import noteelus.composeapp.generated.resources.notes_map_inspector_show_all
import noteelus.composeapp.generated.resources.notes_map_inspector_unindexed
import noteelus.composeapp.generated.resources.notes_map_inspector_vector_label
import noteelus.composeapp.generated.resources.notes_map_legend_explicit
import noteelus.composeapp.generated.resources.notes_map_legend_indexed
import noteelus.composeapp.generated.resources.notes_map_legend_semantic
import noteelus.composeapp.generated.resources.notes_map_legend_unindexed
import noteelus.composeapp.generated.resources.notes_map_mode_global
import noteelus.composeapp.generated.resources.notes_map_mode_local
import noteelus.composeapp.generated.resources.notes_map_onboarding_desktop
import noteelus.composeapp.generated.resources.notes_map_onboarding_mobile
import noteelus.composeapp.generated.resources.notes_map_search_hint
import noteelus.composeapp.generated.resources.notes_map_title
import noteelus.composeapp.generated.resources.notes_map_zoom_fit_a11y
import noteelus.composeapp.generated.resources.notes_map_zoom_in_a11y
import noteelus.composeapp.generated.resources.notes_map_zoom_out_a11y
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

@Composable
fun NotesMapScreen(
    spacesTreeStateFlow: StateFlow<SpacesTree>,
    deepSearchCorpusStateFlow: StateFlow<DeepSearchCorpus>,
    openNoteIdStateFlow: StateFlow<Long?>,
    defaultAccent: AccentColor,
    onOpenNote: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val koin = currentKoinScope()
    val vectorDao = remember(koin) { koin.getOrNull<SemanticVectorDao>() }
    val vault = remember(koin) { koin.getOrNull<ContainerVault>() }
    val engine = remember(vectorDao, vault) { vectorDao?.let { NotesMapEngine(it, vault) } }

    val spacesTree by spacesTreeStateFlow.collectAsState()
    val corpus by deepSearchCorpusStateFlow.collectAsState()
    val openNoteId by openNoteIdStateFlow.collectAsState()
    val semanticSnapshot by SemanticSearchBridge.settingsFlow.collectAsState()
    val liveVectorCount by remember(vectorDao) {
        vectorDao?.observeLiveCount() ?: MutableStateFlow(0)
    }.collectAsState(0)

    val untitledLabel = stringResource(Res.string.file_name_untitled)

    val deviceSettings = remember(koin) { koin.getOrNull<DeviceSettings>() }
    val filterPrefs = remember(deviceSettings) { deviceSettings?.let(::NotesMapFilterPreferences) }
    var filterState by remember(filterPrefs) { mutableStateOf(filterPrefs?.load() ?: NotesMapFilterState()) }
    val latestFilterState by rememberUpdatedState(filterState)
    var selectedNodeId by remember { mutableStateOf<String?>(null) }
    var graph by remember { mutableStateOf(NotesMapGraph()) }

    val spaceOptions = remember(spacesTree) {
        spacesTree.spaces
            .filterNot { it.space.isLanSpace }
            .map { branch ->
                NotesMapSpaceOption(
                    id = branch.space.id,
                    name = branch.space.name,
                    accentColor = branch.space.accentColor,
                )
            }
    }

    LaunchedEffect(spaceOptions, filterState.selectedSpaceId) {
        val selectedId = filterState.selectedSpaceId ?: return@LaunchedEffect
        if (spaceOptions.isNotEmpty() && spaceOptions.none { it.id == selectedId }) {
            filterState = filterState.copy(selectedSpaceId = null)
        }
    }

    LaunchedEffect(
        filterPrefs,
        filterState.viewMode,
        filterState.selectedSpaceId,
        filterState.similarityThreshold,
        filterState.showSemanticEdges,
        filterState.showExplicitLinks,
        filterState.showMediaNodes,
        filterState.showUnindexedNotes,
    ) {
        if (filterPrefs == null) return@LaunchedEffect
        delay(150)
        filterPrefs.save(filterState)
    }

    DisposableEffect(filterPrefs) {
        onDispose {
            filterPrefs?.save(latestFilterState)
        }
    }

    LaunchedEffect(
        engine,
        spacesTree,
        corpus,
        liveVectorCount,
        filterState.selectedSpaceId,
        filterState.showMediaNodes,
        semanticSnapshot.installedVersion,
        semanticSnapshot.indexProgress.isIndexing,
        untitledLabel,
    ) {
        if (engine == null) return@LaunchedEffect
        // Throttle rebuilds while background indexing streams new vectors so the map stays responsive
        delay(if (semanticSnapshot.indexProgress.isIndexing) 1_200L else 120L)
        val built = withContext(Dispatchers.Default) {
            engine.buildGraph(
                spacesTree = spacesTree,
                corpus = corpus,
                spaceIdFilter = filterState.selectedSpaceId,
                includeMedia = filterState.showMediaNodes,
                untitledLabel = untitledLabel,
                preferredModelVersion = semanticSnapshot.installedVersion,
            )
        }
        graph = built
    }

    val labels = rememberNotesMapLabels()

    NotesMapContent(
        graph = graph,
        filterState = filterState,
        onFilterChange = { filterState = it },
        spaces = spaceOptions,
        openNoteId = openNoteId,
        selectedNodeId = selectedNodeId,
        onSelectNode = { selectedNodeId = it },
        semanticSnapshot = semanticSnapshot,
        defaultAccent = defaultAccent,
        labels = labels,
        onOpenNote = onOpenNote,
        onOpenSettings = onOpenSettings,
        onReindexNow = { SemanticSearchBridge.controller?.reindexNow() },
        onClose = onClose,
        modifier = modifier,
    )
}

@Composable
private fun rememberNotesMapLabels(): NotesMapLabels {
    val coverageBadgeFmt = stringResource(Res.string.notes_map_coverage_badge, 999111, 999222)
    val coverageIndexingFmt = stringResource(Res.string.notes_map_coverage_indexing, 999111, 999222)
    val diagIndexedFmt = stringResource(Res.string.notes_map_diag_indexed_notes, 999111, 999222)
    val diagVectorsFmt = stringResource(Res.string.notes_map_diag_vectors, 999111)
    val diagMediaFmt = stringResource(Res.string.notes_map_diag_media, 999111)
    val diagSealedFmt = stringResource(Res.string.notes_map_diag_sealed, 999111)
    val diagLockedFmt = stringResource(Res.string.notes_map_diag_locked, 999111)
    val diagModelFmt = stringResource(Res.string.notes_map_diag_model, "__VER__")
    val filterSimFmt = stringResource(Res.string.notes_map_filter_similarity, 999111)
    val inspectorChunksFmt = stringResource(Res.string.notes_map_inspector_indexed_chunks, 999111)
    val inspectorLinksFmt = stringResource(Res.string.notes_map_inspector_links_stat, 999111, 999222)
    val inspectorChunksTitleFmt = stringResource(Res.string.notes_map_inspector_chunks, 999111)
    val inspectorChunksMoreFmt = stringResource(Res.string.notes_map_inspector_chunks_more, 999111)

    val title = stringResource(Res.string.notes_map_title)
    val searchHint = stringResource(Res.string.notes_map_search_hint)
    val clearSearchA11y = stringResource(Res.string.notes_map_clear_search_a11y)
    val modeGlobal = stringResource(Res.string.notes_map_mode_global)
    val modeLocal = stringResource(Res.string.notes_map_mode_local)
    val allSpaces = stringResource(Res.string.notes_map_all_spaces)
    val filtersButton = stringResource(Res.string.notes_map_filters_button)
    val closeA11y = stringResource(Res.string.notes_map_close_a11y)
    val diagTitle = stringResource(Res.string.notes_map_diag_title)
    val diagModelNone = stringResource(Res.string.notes_map_diag_model_none)
    val diagReindexAction = stringResource(Res.string.notes_map_diag_reindex)
    val diagOpenSettingsAction = stringResource(Res.string.notes_map_diag_open_settings)
    val diagMobileSyncHint = stringResource(Res.string.notes_map_diag_mobile_hint)
    val filterSemanticEdges = stringResource(Res.string.notes_map_filter_semantic)
    val filterExplicitLinks = stringResource(Res.string.notes_map_filter_explicit)
    val filterMediaNodes = stringResource(Res.string.notes_map_filter_media)
    val filterUnindexedNotes = stringResource(Res.string.notes_map_filter_unindexed)
    val inspectorUnindexedChip = stringResource(Res.string.notes_map_inspector_unindexed)
    val inspectorMediaChip = stringResource(Res.string.notes_map_inspector_media)
    val inspectorDocumentChip = stringResource(Res.string.notes_map_inspector_document)
    val inspectorOpenNote = stringResource(Res.string.notes_map_inspector_open)
    val inspectorCenterLocal = stringResource(Res.string.notes_map_inspector_local)
    val inspectorEncryptedBadge = stringResource(Res.string.notes_map_inspector_encrypted)
    val inspectorConceptsTitle = stringResource(Res.string.notes_map_inspector_concepts)
    val inspectorVectorLabel = stringResource(Res.string.notes_map_inspector_vector_label)
    val inspectorNeighborsTitle = stringResource(Res.string.notes_map_inspector_neighbors)
    val inspectorShowAll = stringResource(Res.string.notes_map_inspector_show_all)
    val legendIndexed = stringResource(Res.string.notes_map_legend_indexed)
    val legendUnindexed = stringResource(Res.string.notes_map_legend_unindexed)
    val legendSemantic = stringResource(Res.string.notes_map_legend_semantic)
    val legendExplicit = stringResource(Res.string.notes_map_legend_explicit)
    val zoomInA11y = stringResource(Res.string.notes_map_zoom_in_a11y)
    val zoomOutA11y = stringResource(Res.string.notes_map_zoom_out_a11y)
    val zoomFitA11y = stringResource(Res.string.notes_map_zoom_fit_a11y)
    val emptyTitle = stringResource(Res.string.notes_map_empty)
    val onboardingDesktop = stringResource(Res.string.notes_map_onboarding_desktop)
    val onboardingMobile = stringResource(Res.string.notes_map_onboarding_mobile)

    return remember(
        coverageBadgeFmt,
        coverageIndexingFmt,
        diagIndexedFmt,
        diagVectorsFmt,
        diagMediaFmt,
        diagSealedFmt,
        diagLockedFmt,
        diagModelFmt,
        filterSimFmt,
        inspectorChunksFmt,
        inspectorLinksFmt,
        inspectorChunksTitleFmt,
        inspectorChunksMoreFmt,
        title,
        searchHint,
        clearSearchA11y,
        modeGlobal,
        modeLocal,
        allSpaces,
        filtersButton,
        closeA11y,
        diagTitle,
        diagModelNone,
        diagReindexAction,
        diagOpenSettingsAction,
        diagMobileSyncHint,
        filterSemanticEdges,
        filterExplicitLinks,
        filterMediaNodes,
        filterUnindexedNotes,
        inspectorUnindexedChip,
        inspectorMediaChip,
        inspectorDocumentChip,
        inspectorOpenNote,
        inspectorCenterLocal,
        inspectorEncryptedBadge,
        inspectorConceptsTitle,
        inspectorVectorLabel,
        inspectorNeighborsTitle,
        inspectorShowAll,
        legendIndexed,
        legendUnindexed,
        legendSemantic,
        legendExplicit,
        zoomInA11y,
        zoomOutA11y,
        zoomFitA11y,
        emptyTitle,
        onboardingDesktop,
        onboardingMobile,
    ) {
        NotesMapLabels(
            title = title,
            searchHint = searchHint,
            clearSearchA11y = clearSearchA11y,
            modeGlobal = modeGlobal,
            modeLocal = modeLocal,
            allSpaces = allSpaces,
            filtersButton = filtersButton,
            closeA11y = closeA11y,
            coverageBadge = { a, b -> coverageBadgeFmt.replace("999111", a.toString()).replace("999222", b.toString()) },
            coverageIndexingProgress = { a, b -> coverageIndexingFmt.replace("999111", a.toString()).replace("999222", b.toString()) },
            diagTitle = diagTitle,
            diagIndexedNotes = { a, b -> diagIndexedFmt.replace("999111", a.toString()).replace("999222", b.toString()) },
            diagVectorsRow = { a -> diagVectorsFmt.replace("999111", a.toString()) },
            diagMediaRow = { a -> diagMediaFmt.replace("999111", a.toString()) },
            diagSealedRow = { a -> diagSealedFmt.replace("999111", a.toString()) },
            diagLockedNotice = { a -> diagLockedFmt.replace("999111", a.toString()) },
            diagModelRow = { ver -> diagModelFmt.replace("__VER__", ver) },
            diagModelNone = diagModelNone,
            diagReindexAction = diagReindexAction,
            diagOpenSettingsAction = diagOpenSettingsAction,
            diagMobileSyncHint = diagMobileSyncHint,
            filterSimilarityLabel = { pct -> filterSimFmt.replace("999111", pct.toString()) },
            filterSemanticEdges = filterSemanticEdges,
            filterExplicitLinks = filterExplicitLinks,
            filterMediaNodes = filterMediaNodes,
            filterUnindexedNotes = filterUnindexedNotes,
            inspectorIndexedChip = { chunks -> inspectorChunksFmt.replace("999111", chunks.toString()) },
            inspectorUnindexedChip = inspectorUnindexedChip,
            inspectorMediaChip = inspectorMediaChip,
            inspectorDocumentChip = inspectorDocumentChip,
            inspectorLinksStat = { a, b -> inspectorLinksFmt.replace("999111", a.toString()).replace("999222", b.toString()) },
            inspectorConceptsTitle = inspectorConceptsTitle,
            inspectorVectorLabel = inspectorVectorLabel,
            inspectorNeighborsTitle = inspectorNeighborsTitle,
            inspectorChunksTitle = { c -> inspectorChunksTitleFmt.replace("999111", c.toString()) },
            inspectorChunksMore = { c -> inspectorChunksMoreFmt.replace("999111", c.toString()) },
            inspectorShowAll = inspectorShowAll,
            inspectorOpenNote = inspectorOpenNote,
            inspectorCenterLocal = inspectorCenterLocal,
            inspectorEncryptedBadge = inspectorEncryptedBadge,
            legendIndexed = legendIndexed,
            legendUnindexed = legendUnindexed,
            legendSemantic = legendSemantic,
            legendExplicit = legendExplicit,
            zoomInA11y = zoomInA11y,
            zoomOutA11y = zoomOutA11y,
            zoomFitA11y = zoomFitA11y,
            emptyTitle = emptyTitle,
            onboardingDesktopBanner = onboardingDesktop,
            onboardingMobileBanner = onboardingMobile,
        )
    }
}
