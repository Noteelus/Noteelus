package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.search.foldForDeepSearch
import com.melanoxy.noteelus.data.semantic.NotesMapCoverage
import com.melanoxy.noteelus.data.semantic.NotesMapEdge
import com.melanoxy.noteelus.data.semantic.NotesMapEdgeKind
import com.melanoxy.noteelus.data.semantic.NotesMapGraph
import com.melanoxy.noteelus.data.semantic.NotesMapNode
import com.melanoxy.noteelus.data.semantic.NotesMapNodeKind
import com.melanoxy.noteelus.data.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.data.semantic.filterLocalNeighborhood
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.RotateClockwise
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.settings.SettingsSlider
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.accentColorOf
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

enum class NotesMapViewMode {
    GLOBAL,
    LOCAL,
}

@Immutable
data class NotesMapSpaceOption(
    val id: Long,
    val name: String,
    val accentColor: AccentColor?,
)

@Immutable
data class NotesMapFilterState(
    val viewMode: NotesMapViewMode = NotesMapViewMode.GLOBAL,
    val selectedSpaceId: Long? = null,
    val similarityThreshold: Float = 0.58f,
    val showSemanticEdges: Boolean = true,
    val showExplicitLinks: Boolean = true,
    val showMediaNodes: Boolean = true,
    val showUnindexedNotes: Boolean = true,
    val searchQuery: String = "",
    val showDiagnosticsPopover: Boolean = false,
    val showFiltersPopover: Boolean = false,
)

@Immutable
data class NotesMapLabels(
    val title: String = "Notes Map",
    val searchHint: String = "Highlight a note...",
    val clearSearchA11y: String = "Clear search",
    val modeGlobal: String = "All",
    val modeLocal: String = "Local",
    val allSpaces: String = "All spaces",
    val filtersButton: String = "Filters",
    val closeA11y: String = "Close Notes Map",
    val coverageBadge: (Int, Int) -> String = { indexed, total -> "$indexed / $total indexed" },
    val coverageIndexingProgress: (Int, Int) -> String = { done, total -> "Indexing $done / $total..." },
    val diagTitle: String = "Indexing status",
    val diagIndexedNotes: (Int, Int) -> String = { indexed, total -> "$indexed of $total accessible notes indexed" },
    val diagVectorsRow: (Int) -> String = { count -> "Vectors stored: $count" },
    val diagMediaRow: (Int) -> String = { count -> "Indexed media nodes: $count" },
    val diagSealedRow: (Int) -> String = { count -> "Unlocked vault notes: $count" },
    val diagLockedNotice: (Int) -> String = { count -> "$count locked encrypted container(s) hidden" },
    val diagModelRow: (String) -> String = { ver -> "EmbeddingGemma 2 · $ver" },
    val diagModelNone: String = "No active vector index yet",
    val diagReindexAction: String = "Rebuild index",
    val diagOpenSettingsAction: String = "Enable semantic search",
    val diagMobileSyncHint: String = "Synced automatically from Desktop via Google Drive.",
    val filterSimilarityLabel: (Int) -> String = { pct -> "Semantic threshold: $pct%" },
    val filterSemanticEdges: String = "Semantic links",
    val filterExplicitLinks: String = "Explicit ::note links",
    val filterMediaNodes: String = "Attached media nodes",
    val filterUnindexedNotes: String = "Unindexed notes (outer ring)",
    val inspectorIndexedChip: (Int) -> String = { chunks -> "Indexed · $chunks chunks" },
    val inspectorUnindexedChip: String = "Not indexed yet",
    val inspectorMediaChip: String = "Indexed media",
    val inspectorLinksStat: (Int, Int) -> String = { explicit, semantic -> "$explicit ::note · $semantic semantic" },
    val inspectorConceptsTitle: String = "Concepts",
    val inspectorVectorLabel: String = "256D vector",
    val inspectorNeighborsTitle: String = "Closest notes",
    val inspectorChunksTitle: (Int) -> String = { count -> "Vectorized passages ($count)" },
    val inspectorChunksMore: (Int) -> String = { count -> "+$count more" },
    val inspectorShowAll: String = "Show all",
    val inspectorOpenNote: String = "Open note",
    val inspectorCenterLocal: String = "Local view",
    val inspectorEncryptedBadge: String = "Unlocked vault",
    val legendIndexed: String = "Indexed",
    val legendUnindexed: String = "Unindexed",
    val legendSemantic: String = "Semantic",
    val legendExplicit: String = "::note",
    val zoomInA11y: String = "Zoom in",
    val zoomOutA11y: String = "Zoom out",
    val zoomFitA11y: String = "Reset view",
    val emptyTitle: String = "No accessible notes in this scope.",
    val onboardingDesktopBanner: String = "Enable EmbeddingGemma 2 in Settings to organize notes into semantic clusters.",
    val onboardingMobileBanner: String = "Enable Drive semantic sync on Desktop and mobile to display semantic clusters here.",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotesMapContent(
    graph: NotesMapGraph,
    filterState: NotesMapFilterState,
    onFilterChange: (NotesMapFilterState) -> Unit,
    spaces: List<NotesMapSpaceOption>,
    openNoteId: Long?,
    selectedNodeId: String?,
    onSelectNode: (String?) -> Unit,
    semanticSnapshot: SemanticSettingsSnapshot,
    defaultAccent: AccentColor,
    labels: NotesMapLabels,
    onOpenNote: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onReindexNow: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeOpenNodeId = remember(graph.nodes, openNoteId) {
        openNoteId?.let { id ->
            graph.nodes.firstOrNull { it.kind == NotesMapNodeKind.NOTE && it.noteId == id }?.id
        }
    }
    val localCenterId = selectedNodeId ?: activeOpenNodeId

    val displayedGraph = remember(
        graph,
        filterState.viewMode,
        filterState.similarityThreshold,
        filterState.showSemanticEdges,
        filterState.showExplicitLinks,
        filterState.showMediaNodes,
        filterState.showUnindexedNotes,
        localCenterId,
    ) {
        val base = if (filterState.viewMode == NotesMapViewMode.LOCAL && localCenterId != null) {
            filterLocalNeighborhood(
                graph = graph,
                centerNodeId = localCenterId,
                hops = 1,
                minSemanticSimilarity = filterState.similarityThreshold,
                includeExplicit = filterState.showExplicitLinks,
                includeSemantic = filterState.showSemanticEdges,
                includeMedia = filterState.showMediaNodes,
                includeUnindexed = filterState.showUnindexedNotes,
            )
        } else {
            val filteredNodes = graph.nodes.filter { node ->
                (filterState.showMediaNodes || node.kind == NotesMapNodeKind.NOTE) &&
                    (filterState.showUnindexedNotes || node.isIndexed)
            }
            val visibleIds = filteredNodes.mapTo(HashSet()) { it.id }
            val filteredEdges = graph.edges.filter { edge ->
                edge.sourceId in visibleIds &&
                    edge.targetId in visibleIds &&
                    when (edge.kind) {
                        NotesMapEdgeKind.EXPLICIT_LINK -> filterState.showExplicitLinks
                        NotesMapEdgeKind.SEMANTIC -> filterState.showSemanticEdges && edge.weight >= filterState.similarityThreshold
                        NotesMapEdgeKind.ATTACHMENT -> filterState.showMediaNodes
                    }
            }
            graph.copy(nodes = filteredNodes, edges = filteredEdges)
        }
        base
    }

    var zoom by remember { mutableStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var hoveredNodeId by remember { mutableStateOf<String?>(null) }
    var spaceMenuOpen by remember { mutableStateOf(false) }

    val nodeById = remember(displayedGraph.nodes) { displayedGraph.nodes.associateBy { it.id } }
    val focusedNodeId = hoveredNodeId ?: selectedNodeId
    val focusedNode = focusedNodeId?.let { nodeById[it] } ?: selectedNodeId?.let { nodeById[it] }

    val foldedQuery = remember(filterState.searchQuery) { foldForDeepSearch(filterState.searchQuery.trim()) }
    val searchMatchingIds = remember(displayedGraph.nodes, foldedQuery) {
        if (foldedQuery.isBlank()) {
            emptySet()
        } else {
            displayedGraph.nodes.mapNotNull { n ->
                val titleMatch = foldForDeepSearch(n.title).contains(foldedQuery)
                val pathMatch = foldForDeepSearch(n.pathLabel).contains(foldedQuery)
                val snippetMatch = n.snippet?.let { foldForDeepSearch(it).contains(foldedQuery) } == true
                val conceptMatch = n.concepts.any { foldForDeepSearch(it).contains(foldedQuery) }
                if (titleMatch || pathMatch || snippetMatch || conceptMatch) n.id else null
            }.toSet()
        }
    }

    val adjacencyOfFocused = remember(displayedGraph.edges, focusedNodeId) {
        if (focusedNodeId == null) {
            emptySet()
        } else {
            buildSet {
                add(focusedNodeId)
                for (edge in displayedGraph.edges) {
                    if (edge.sourceId == focusedNodeId) add(edge.targetId)
                    else if (edge.targetId == focusedNodeId) add(edge.sourceId)
                }
            }
        }
    }

    val isDark = Notee.colors.isDark
    val windowBg = Notee.colors.windowBg
    val cardBg = Notee.colors.cardBg
    val cardBorder = Notee.colors.cardBorder
    val accentColor = Notee.colors.accent
    val linkColor = Notee.colors.link
    val textColor = Notee.colors.text
    val textMuted = Notee.colors.textMuted
    val borderColor = Notee.colors.border
    val textMeasurer = rememberTextMeasurer()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(windowBg),
    ) {
        val isCompactWidth = maxWidth < 680.dp

        // ---- Interactive Constellation Canvas ----
        if (displayedGraph.nodes.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labels.emptyTitle,
                    style = NoteeStyle().copy(fontSize = 14.sp, color = textMuted),
                )
            }
        } else {
            ConstellationCanvas(
                graph = displayedGraph,
                openNodeId = activeOpenNodeId,
                selectedNodeId = selectedNodeId,
                hoveredNodeId = hoveredNodeId,
                localCenterId = if (filterState.viewMode == NotesMapViewMode.LOCAL) localCenterId else null,
                focusedNeighborhood = adjacencyOfFocused,
                searchMatchingIds = searchMatchingIds,
                hasActiveSearch = foldedQuery.isNotBlank(),
                similarityThreshold = filterState.similarityThreshold,
                showOuterOrbit = filterState.viewMode == NotesMapViewMode.GLOBAL &&
                    filterState.showUnindexedNotes &&
                    displayedGraph.nodes.any { !it.isIndexed } &&
                    displayedGraph.nodes.any { it.isIndexed },
                zoom = zoom,
                panOffset = panOffset,
                onZoomPan = { nextZoom, nextPan ->
                    zoom = nextZoom.coerceIn(0.35f, 4.0f)
                    panOffset = nextPan
                },
                onHoverNode = { hoveredNodeId = it },
                onTapNode = { nodeId ->
                    onSelectNode(nodeId)
                    if (filterState.showDiagnosticsPopover || filterState.showFiltersPopover) {
                        onFilterChange(filterState.copy(showDiagnosticsPopover = false, showFiltersPopover = false))
                    }
                },
                onDoubleTapNode = { node ->
                    onOpenNote(node.noteId)
                },
                isDark = isDark,
                windowBg = windowBg,
                cardBg = cardBg,
                cardBorder = cardBorder,
                accentColor = accentColor,
                linkColor = linkColor,
                textColor = textColor,
                textMuted = textMuted,
                gridDotColor = borderColor.copy(alpha = if (isDark) 0.30f else 0.45f),
                defaultAccent = defaultAccent,
                textMeasurer = textMeasurer,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // ---- Top Floating Toolbar ----
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(4.dp, RoundedCornerShape(12.dp), clip = false),
                shape = RoundedCornerShape(12.dp),
                color = cardBg.copy(alpha = if (isDark) 0.94f else 0.96f),
                border = BorderStroke(0.75.dp, cardBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Title + Coverage Badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = labels.title,
                            style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = textColor),
                            maxLines = 1,
                        )
                        CoverageBadgePill(
                            coverage = graph.coverage,
                            snapshot = semanticSnapshot,
                            labels = labels,
                            isSelected = filterState.showDiagnosticsPopover,
                            onClick = {
                                onFilterChange(
                                    filterState.copy(
                                        showDiagnosticsPopover = !filterState.showDiagnosticsPopover,
                                        showFiltersPopover = false,
                                    )
                                )
                            },
                        )
                    }

                    Spacer(Modifier.weight(1f, fill = true))

                    // Controls strip (horizontally scrollable on narrow screens so nothing clips/overflows)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Search highlight field
                        MapSearchField(
                            value = filterState.searchQuery,
                            placeholder = labels.searchHint,
                            clearA11y = labels.clearSearchA11y,
                            onValueChange = { onFilterChange(filterState.copy(searchQuery = it)) },
                            widthDp = if (isCompactWidth) 130 else 175,
                        )

                        // All / Local segmented toggle
                        ViewModeSegmentedPill(
                            mode = filterState.viewMode,
                            localEnabled = localCenterId != null,
                            globalLabel = labels.modeGlobal,
                            localLabel = labels.modeLocal,
                            onSelect = { nextMode ->
                                onFilterChange(filterState.copy(viewMode = nextMode))
                            },
                        )

                        // Space filter selector
                        Box {
                            val selectedSpace = spaces.firstOrNull { it.id == filterState.selectedSpaceId }
                            val chipDot = selectedSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) }
                            FilterPillButton(
                                label = selectedSpace?.name ?: labels.allSpaces,
                                dotColor = chipDot,
                                isActive = filterState.selectedSpaceId != null,
                                onClick = { spaceMenuOpen = true },
                            )
                            if (spaceMenuOpen) {
                                val spaceEntries = buildList<NoteeMenuEntry> {
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = labels.allSpaces,
                                            onClick = {
                                                spaceMenuOpen = false
                                                onFilterChange(filterState.copy(selectedSpaceId = null))
                                            },
                                        )
                                    )
                                    if (spaces.isNotEmpty()) add(NoteeMenuEntry.Divider)
                                    for (sp in spaces) {
                                        add(
                                            NoteeMenuEntry.Action(
                                                label = sp.name,
                                                dotColor = accentColorOf(sp.accentColor ?: defaultAccent),
                                                onClick = {
                                                    spaceMenuOpen = false
                                                    onFilterChange(filterState.copy(selectedSpaceId = sp.id))
                                                },
                                            )
                                        )
                                    }
                                }
                                NoteeMenu(
                                    expanded = true,
                                    onDismissRequest = { spaceMenuOpen = false },
                                    entries = spaceEntries,
                                )
                            }
                        }

                        // Filters popover button
                        FilterPillButton(
                            label = labels.filtersButton,
                            dotColor = null,
                            isActive = filterState.showFiltersPopover,
                            onClick = {
                                onFilterChange(
                                    filterState.copy(
                                        showFiltersPopover = !filterState.showFiltersPopover,
                                        showDiagnosticsPopover = false,
                                    )
                                )
                            },
                        )
                    }

                    // Close button
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = labels.closeA11y }
                            .clickable(role = Role.Button, onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = NoteeIconPack.X,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = textMuted,
                        )
                    }
                }
            }

            // Popover row: Diagnostics (start) or Filters (end)
            Box(modifier = Modifier.fillMaxWidth()) {
                if (filterState.showDiagnosticsPopover) {
                    DiagnosticsPopoverCard(
                        coverage = graph.coverage,
                        snapshot = semanticSnapshot,
                        labels = labels,
                        onReindexNow = {
                            onFilterChange(filterState.copy(showDiagnosticsPopover = false))
                            onReindexNow()
                        },
                        onOpenSettings = {
                            onFilterChange(filterState.copy(showDiagnosticsPopover = false))
                            onOpenSettings()
                        },
                        modifier = Modifier.align(Alignment.TopStart),
                    )
                }
                if (filterState.showFiltersPopover) {
                    FiltersPopoverCard(
                        filterState = filterState,
                        labels = labels,
                        onFilterChange = onFilterChange,
                        modifier = Modifier.align(Alignment.TopEnd),
                    )
                }
            }
        }

        // ---- Non-blocking Onboarding Banner (when 0 notes indexed) ----
        if (graph.coverage.indexedNotes == 0 && graph.coverage.totalAccessibleNotes > 0 && !semanticSnapshot.indexProgress.isIndexing) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .widthIn(max = 560.dp)
                    .shadow(4.dp, RoundedCornerShape(10.dp), clip = false),
                shape = RoundedCornerShape(10.dp),
                color = cardBg.copy(alpha = 0.96f),
                border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = if (semanticSnapshot.isDesktopEngineSupported) {
                            labels.onboardingDesktopBanner
                        } else {
                            labels.onboardingMobileBanner
                        },
                        style = NoteeStyle().copy(fontSize = 12.sp, color = textColor),
                        modifier = Modifier.weight(1f),
                    )
                    if (semanticSnapshot.isDesktopEngineSupported) {
                        val actionLabel = if (semanticSnapshot.isTextReady) labels.diagReindexAction else labels.diagOpenSettingsAction
                        val actionClick = if (semanticSnapshot.isTextReady) onReindexNow else onOpenSettings
                        SmallAccentButton(label = actionLabel, onClick = actionClick)
                    }
                }
            }
        }

        // ---- Bottom-Left Floating Node Inspector Card ----
        AnimatedVisibility(
            visible = focusedNode != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = 14.dp, end = 14.dp),
        ) {
            focusedNode?.let { node ->
                val neighborItems = remember(displayedGraph.edges, nodeById, node.id) {
                    displayedGraph.edges
                        .asSequence()
                        .filter { it.kind == NotesMapEdgeKind.SEMANTIC && (it.sourceId == node.id || it.targetId == node.id) }
                        .mapNotNull { edge ->
                            val otherId = if (edge.sourceId == node.id) edge.targetId else edge.sourceId
                            val other = nodeById[otherId] ?: return@mapNotNull null
                            other to edge.weight
                        }
                        .sortedByDescending { it.second }
                        .take(4)
                        .toList()
                }
                NodeInspectorCard(
                    node = node,
                    neighbors = neighborItems,
                    activeSearchQuery = filterState.searchQuery,
                    isLocalCenteredHere = filterState.viewMode == NotesMapViewMode.LOCAL && localCenterId == node.id,
                    defaultAccent = defaultAccent,
                    labels = labels,
                    onConceptClick = { concept ->
                        val nextQuery = if (foldForDeepSearch(filterState.searchQuery) == foldForDeepSearch(concept)) "" else concept
                        onFilterChange(filterState.copy(searchQuery = nextQuery))
                    },
                    onSelectNeighbor = { neighborId -> onSelectNode(neighborId) },
                    onOpenNote = { onOpenNote(node.noteId) },
                    onToggleLocal = {
                        if (filterState.viewMode == NotesMapViewMode.LOCAL && localCenterId == node.id) {
                            onFilterChange(filterState.copy(viewMode = NotesMapViewMode.GLOBAL))
                        } else {
                            onSelectNode(node.id)
                            onFilterChange(filterState.copy(viewMode = NotesMapViewMode.LOCAL))
                        }
                    },
                )
            }
        }

        // ---- Bottom-Right Legend + Zoom Controls ----
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!isCompactWidth) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = cardBg.copy(alpha = 0.92f),
                    border = BorderStroke(0.75.dp, cardBorder),
                ) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        LegendItemDot(color = accentColor, filled = true, label = labels.legendIndexed)
                        LegendItemDot(color = textMuted, filled = false, label = labels.legendUnindexed)
                        LegendItemLine(color = textMuted, dashed = true, label = labels.legendSemantic)
                        LegendItemLine(color = linkColor, dashed = false, label = labels.legendExplicit)
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(9.dp),
                color = cardBg.copy(alpha = 0.94f),
                border = BorderStroke(0.75.dp, cardBorder),
                modifier = Modifier.shadow(3.dp, RoundedCornerShape(9.dp), clip = false),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(4.dp),
                ) {
                    ZoomControlButton(
                        symbol = "−",
                        a11y = labels.zoomOutA11y,
                        onClick = { zoom = (zoom / 1.25f).coerceIn(0.35f, 4.0f) },
                    )
                    ZoomControlIconButton(
                        icon = ActionbarIconPack.Focus2,
                        a11y = labels.zoomFitA11y,
                        onClick = {
                            zoom = 1f
                            panOffset = Offset.Zero
                        },
                    )
                    ZoomControlButton(
                        symbol = "+",
                        a11y = labels.zoomInA11y,
                        onClick = { zoom = (zoom * 1.25f).coerceIn(0.35f, 4.0f) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ConstellationCanvas(
    graph: NotesMapGraph,
    openNodeId: String?,
    selectedNodeId: String?,
    hoveredNodeId: String?,
    localCenterId: String?,
    focusedNeighborhood: Set<String>,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    similarityThreshold: Float,
    showOuterOrbit: Boolean,
    zoom: Float,
    panOffset: Offset,
    onZoomPan: (Float, Offset) -> Unit,
    onHoverNode: (String?) -> Unit,
    onTapNode: (String?) -> Unit,
    onDoubleTapNode: (NotesMapNode) -> Unit,
    isDark: Boolean,
    windowBg: Color,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    linkColor: Color,
    textColor: Color,
    textMuted: Color,
    gridDotColor: Color,
    defaultAccent: AccentColor,
    textMeasurer: TextMeasurer,
    modifier: Modifier = Modifier,
) {
    val nodeById = remember(graph.nodes) { graph.nodes.associateBy { it.id } }
    val focusedId = hoveredNodeId ?: selectedNodeId

    // Precompute prioritized label order so hubs & focused nodes always win decluttering
    val labelOrder = remember(graph.nodes, openNodeId, selectedNodeId, hoveredNodeId, focusedNeighborhood, searchMatchingIds) {
        graph.nodes.sortedWith(
            compareByDescending<NotesMapNode> { it.id == hoveredNodeId || it.id == selectedNodeId }
                .thenByDescending { it.id == openNodeId }
                .thenByDescending { it.id in searchMatchingIds }
                .thenByDescending { it.id in focusedNeighborhood }
                .thenByDescending { it.isIndexed }
                .thenByDescending { it.explicitLinkCount + it.semanticNeighborCount }
                .thenByDescending { it.chunkCount }
                .thenBy { it.id }
        )
    }

    val semanticDash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f) }
    val attachmentDash = remember { PathEffect.dashPathEffect(floatArrayOf(3f, 4f), 0f) }
    val unindexedRingDash = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f) }
    val orbitDash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }

    fun nodeBaseColor(node: NotesMapNode): Color =
        node.containerColor?.let(::containerSwatchOf) ?: accentColorOf(node.spaceAccentColor ?: defaultAccent)

    fun nodeRadiusPx(node: NotesMapNode, densityPx: Float): Float {
        if (node.kind != NotesMapNodeKind.NOTE) return 5.5f * densityPx
        if (!node.isIndexed) return 5.5f * densityPx
        val degree = (node.explicitLinkCount + node.semanticNeighborCount).coerceAtMost(8)
        return (6.5f + degree * 0.65f) * densityPx
    }

    Canvas(
        modifier = modifier
            .pointerInput(zoom, panOffset) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    val center = Offset(size.width * 0.5f, size.height * 0.52f)
                    val newZoom = (zoom * gestureZoom).coerceIn(0.35f, 4.0f)
                    val ratio = if (zoom > 0f) newZoom / zoom else 1f
                    val nextPan = (centroid - center) - ((centroid - center) - (panOffset + pan)) * ratio
                    onZoomPan(newZoom, nextPan)
                }
            }
            .pointerInput(graph.nodes, zoom, panOffset) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Scroll -> {
                                val change = event.changes.firstOrNull() ?: continue
                                val dy = change.scrollDelta.y
                                if (dy != 0f) {
                                    val factor = exp(-dy * 0.12f).coerceIn(0.75f, 1.35f)
                                    val newZoom = (zoom * factor).coerceIn(0.35f, 4.0f)
                                    val ratio = newZoom / zoom
                                    val center = Offset(size.width * 0.5f, size.height * 0.52f)
                                    val cursor = change.position
                                    val nextPan = (cursor - center) - ((cursor - center) - panOffset) * ratio
                                    onZoomPan(newZoom, nextPan)
                                }
                            }
                            PointerEventType.Move -> {
                                val pos = event.changes.firstOrNull()?.position
                                if (pos != null) {
                                    val baseScale = min(size.width.toFloat(), size.height.toFloat()) * 0.36f
                                    val center = Offset(size.width * 0.5f, size.height * 0.52f)
                                    val hit = findHitNode(
                                        pos = pos,
                                        nodes = graph.nodes,
                                        center = center,
                                        pan = panOffset,
                                        scale = baseScale * zoom,
                                        hitPadPx = 14f * density,
                                    )
                                    onHoverNode(hit?.id)
                                }
                            }
                            PointerEventType.Exit -> onHoverNode(null)
                        }
                    }
                }
            }
            .pointerInput(graph.nodes, zoom, panOffset) {
                detectTapGestures(
                    onTap = { pos ->
                        val baseScale = min(size.width.toFloat(), size.height.toFloat()) * 0.36f
                        val center = Offset(size.width * 0.5f, size.height * 0.52f)
                        val hit = findHitNode(
                            pos = pos,
                            nodes = graph.nodes,
                            center = center,
                            pan = panOffset,
                            scale = baseScale * zoom,
                            hitPadPx = 14f * density,
                        )
                        onTapNode(hit?.id)
                    },
                    onDoubleTap = { pos ->
                        val baseScale = min(size.width.toFloat(), size.height.toFloat()) * 0.36f
                        val center = Offset(size.width * 0.5f, size.height * 0.52f)
                        val hit = findHitNode(
                            pos = pos,
                            nodes = graph.nodes,
                            center = center,
                            pan = panOffset,
                            scale = baseScale * zoom,
                            hitPadPx = 14f * density,
                        )
                        if (hit != null) onDoubleTapNode(hit)
                    },
                )
            }
            .then(if (hoveredNodeId != null) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
    ) {
        val w = size.width
        val h = size.height
        val baseScale = min(w, h) * 0.36f
        val worldScale = baseScale * zoom
        val center = Offset(w * 0.5f, h * 0.52f) + panOffset

        fun toScreen(node: NotesMapNode): Offset =
            Offset(center.x + node.x * worldScale, center.y + node.y * worldScale)

        // 1. Subtle blueprint dot grid
        val gridSpacing = (32f * density * zoom.coerceIn(0.6f, 1.5f)).coerceAtLeast(18f)
        val offsetX = ((center.x % gridSpacing) + gridSpacing) % gridSpacing
        val offsetY = ((center.y % gridSpacing) + gridSpacing) % gridSpacing
        val dotRadius = 1.dp.toPx()
        var gx = offsetX
        while (gx < w) {
            var gy = offsetY
            while (gy < h) {
                drawCircle(color = gridDotColor, radius = dotRadius, center = Offset(gx, gy))
                gy += gridSpacing
            }
            gx += gridSpacing
        }

        // 2. Subtle outer orbit boundary between indexed core and unindexed outer notes
        if (showOuterOrbit) {
            val orbitRadius = 1.01f * worldScale
            drawCircle(
                color = textMuted.copy(alpha = if (isDark) 0.16f else 0.20f),
                radius = orbitRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx(), pathEffect = orbitDash),
            )
        }

        // 3. Edges
        val activePercentageAnchorId = focusedId ?: localCenterId
        data class EdgePctCandidate(val p1: Offset, val p2: Offset, val weight: Float, val tint: Color)
        val edgePctBadges = mutableListOf<EdgePctCandidate>()
        for (edge in graph.edges) {
            val src = nodeById[edge.sourceId] ?: continue
            val dst = nodeById[edge.targetId] ?: continue
            val p1 = toScreen(src)
            val p2 = toScreen(dst)

            val isFocusedEdge = focusedId != null && (edge.sourceId == focusedId || edge.targetId == focusedId)
            val isAnchorEdge = activePercentageAnchorId != null && (edge.sourceId == activePercentageAnchorId || edge.targetId == activePercentageAnchorId)
            val isSearchMatchedEdge = hasActiveSearch && (edge.sourceId in searchMatchingIds || edge.targetId in searchMatchingIds)
            val dimAlphaFactor = when {
                focusedId != null && !isFocusedEdge -> 0.28f
                hasActiveSearch && !isSearchMatchedEdge -> 0.24f
                else -> 1f
            }

            when (edge.kind) {
                NotesMapEdgeKind.EXPLICIT_LINK -> {
                    val alpha = (if (isFocusedEdge) 0.90f else 0.50f) * dimAlphaFactor
                    val strokeW = (if (isFocusedEdge) 2.2f else 1.4f).dp.toPx()
                    drawLine(
                        color = linkColor.copy(alpha = alpha),
                        start = p1,
                        end = p2,
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }

                NotesMapEdgeKind.SEMANTIC -> {
                    val strength = ((edge.weight - similarityThreshold) / (1f - similarityThreshold).coerceAtLeast(0.05f))
                        .coerceIn(0f, 1f)
                    val baseAlpha = 0.22f + 0.45f * strength
                    val alpha = (if (isFocusedEdge) 0.92f else baseAlpha) * dimAlphaFactor
                    val strokeW = (if (isFocusedEdge) 2.0f else (1.0f + 1.0f * strength)).dp.toPx()
                    drawLine(
                        color = (if (isFocusedEdge) accentColor else textMuted).copy(alpha = alpha),
                        start = p1,
                        end = p2,
                        strokeWidth = strokeW,
                        pathEffect = semanticDash,
                        cap = StrokeCap.Round,
                    )
                    if (isAnchorEdge && edgePctBadges.size < 6) {
                        edgePctBadges += EdgePctCandidate(p1, p2, edge.weight, if (isFocusedEdge) accentColor else textMuted)
                    }
                }

                NotesMapEdgeKind.ATTACHMENT -> {
                    val alpha = (if (isFocusedEdge) 0.72f else 0.34f) * dimAlphaFactor
                    drawLine(
                        color = textMuted.copy(alpha = alpha),
                        start = p1,
                        end = p2,
                        strokeWidth = 1.1.dp.toPx(),
                        pathEffect = attachmentDash,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        // 4. Nodes
        for (node in graph.nodes) {
            val pos = toScreen(node)
            val r = nodeRadiusPx(node, density)
            val baseColor = nodeBaseColor(node)

            val isSelected = node.id == selectedNodeId
            val isHovered = node.id == hoveredNodeId
            val isOpen = node.id == openNodeId
            val isSearchHit = node.id in searchMatchingIds
            val inFocusedNeighborhood = focusedId == null || node.id in focusedNeighborhood

            val alpha = when {
                hasActiveSearch && !isSearchHit && !isSelected && !isHovered -> 0.24f
                focusedId != null && !inFocusedNeighborhood -> 0.38f
                else -> 1f
            }

            if (node.kind == NotesMapNodeKind.NOTE) {
                if (node.isIndexed) {
                    // Ambient semantic glow
                    drawCircle(
                        color = baseColor.copy(alpha = (if (isHovered || isSelected || isSearchHit) 0.28f else 0.12f) * alpha),
                        radius = r * 1.9f,
                        center = pos,
                    )
                    // Core circle
                    drawCircle(
                        color = baseColor.copy(alpha = alpha),
                        radius = r,
                        center = pos,
                    )
                    // Crisp inner rim so adjacent dots stay distinct
                    drawCircle(
                        color = windowBg.copy(alpha = 0.85f * alpha),
                        radius = r,
                        center = pos,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                } else {
                    // Unindexed note: subtle tinted fill + dashed outline
                    drawCircle(
                        color = cardBg.copy(alpha = 0.90f * alpha),
                        radius = r,
                        center = pos,
                    )
                    drawCircle(
                        color = baseColor.copy(alpha = 0.65f * alpha),
                        radius = r,
                        center = pos,
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = unindexedRingDash),
                    )
                }
            } else {
                // Indexed media node: crisp rotated diamond
                val d = r * 1.25f
                val diamond = Path().apply {
                    moveTo(pos.x, pos.y - d)
                    lineTo(pos.x + d, pos.y)
                    lineTo(pos.x, pos.y + d)
                    lineTo(pos.x - d, pos.y)
                    close()
                }
                drawPath(path = diamond, color = baseColor.copy(alpha = 0.88f * alpha))
                drawPath(path = diamond, color = windowBg.copy(alpha = alpha), style = Stroke(width = 1.3.dp.toPx()))
            }

            // Highlight rings: Open note, Search hit, Hover/Selected
            if (isOpen) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.90f),
                    radius = r + 4.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 1.8.dp.toPx()),
                )
            }
            if (isHovered || isSelected || isSearchHit) {
                drawCircle(
                    color = (if (isSearchHit) accentColor else textColor).copy(alpha = 0.95f),
                    radius = r + 6.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            // Tiny shield/lock dot for unlocked encrypted container notes
            if (node.isEncryptedUnlocked && node.kind == NotesMapNodeKind.NOTE) {
                val badgeCenter = Offset(pos.x + r * 0.72f, pos.y - r * 0.72f)
                drawCircle(color = windowBg, radius = 3.2.dp.toPx(), center = badgeCenter)
                drawCircle(color = baseColor.copy(alpha = alpha), radius = 2.1.dp.toPx(), center = badgeCenter)
            }
        }

        // 5. Decluttered Labels with Pill Backing
        val placedLabelRects = ArrayList<Rect>(48)
        val labelStyle = TextStyle(
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
        )
        val maxLabels = when {
            zoom >= 1.8f -> 80
            zoom >= 1.15f -> 46
            else -> 26
        }

        for (node in labelOrder) {
            if (placedLabelRects.size >= maxLabels) break
            val forceShow = node.id == hoveredNodeId ||
                node.id == selectedNodeId ||
                node.id == openNodeId ||
                node.id in searchMatchingIds
            val isNeighborOfFocus = focusedId != null && node.id in focusedNeighborhood
            if (!forceShow && !isNeighborOfFocus && hasActiveSearch) continue
            if (!forceShow && !isNeighborOfFocus && focusedId != null) continue
            if (!node.isIndexed && !forceShow && zoom < 1.1f && node.explicitLinkCount == 0) continue

            val pos = toScreen(node)
            if (pos.x < -40f || pos.x > w + 40f || pos.y < 52.dp.toPx() || pos.y > h - 24.dp.toPx()) continue

            val truncated = if (node.title.length > 26) node.title.take(25) + "…" else node.title
            val measured: TextLayoutResult = textMeasurer.measure(
                text = truncated,
                style = labelStyle.copy(
                    fontWeight = if (forceShow) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (node.isIndexed || forceShow) textColor else textMuted,
                ),
            )
            val padH = 5.dp.toPx()
            val padV = 2.dp.toPx()
            val r = nodeRadiusPx(node, density)
            val boxW = measured.size.width + padH * 2
            val boxH = measured.size.height + padV * 2
            val boxLeft = (pos.x - boxW * 0.5f).coerceIn(8.dp.toPx(), (w - boxW - 8.dp.toPx()).coerceAtLeast(8.dp.toPx()))
            val belowRect = Rect(boxLeft, pos.y + r + 5.dp.toPx(), boxLeft + boxW, pos.y + r + 5.dp.toPx() + boxH)
            val aboveRect = Rect(boxLeft, pos.y - r - 5.dp.toPx() - boxH, boxLeft + boxW, pos.y - r - 5.dp.toPx())
            val belowCollides = placedLabelRects.any { it.overlaps(belowRect.inflate(4.dp.toPx())) }
            val aboveCollides = placedLabelRects.any { it.overlaps(aboveRect.inflate(4.dp.toPx())) }
            val rect = when {
                !belowCollides -> belowRect
                !aboveCollides && aboveRect.top >= 56.dp.toPx() -> aboveRect
                forceShow -> belowRect
                else -> continue
            }

            placedLabelRects += rect

            drawRoundRect(
                color = cardBg.copy(alpha = if (forceShow) 0.96f else if (isDark) 0.84f else 0.88f),
                topLeft = rect.topLeft,
                size = Size(rect.width, rect.height),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
            drawRoundRect(
                color = if (forceShow) accentColor.copy(alpha = 0.65f) else cardBorder.copy(alpha = 0.70f),
                topLeft = rect.topLeft,
                size = Size(rect.width, rect.height),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                style = Stroke(width = if (forceShow) 1.dp.toPx() else 0.6.dp.toPx()),
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(rect.left + padH, rect.top + padV),
            )
        }

        // 6. Semantic similarity % pills placed cleanly without overlapping node labels or circles
        if (edgePctBadges.isNotEmpty()) {
            val pctStyle = TextStyle(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = textColor)
            val padH = 4.dp.toPx()
            val padV = 1.5.dp.toPx()
            val minEdgeLen = 36.dp.toPx()
            val normalOffsetPx = 13.dp.toPx()
            val endpointClearPx = 15.dp.toPx()

            for (cand in edgePctBadges) {
                val dx = cand.p2.x - cand.p1.x
                val dy = cand.p2.y - cand.p1.y
                val len = hypot(dx, dy)
                if (len < minEdgeLen) continue
                val nx = -dy / len
                val ny = dx / len
                val mid = Offset((cand.p1.x + cand.p2.x) * 0.5f, (cand.p1.y + cand.p2.y) * 0.5f)
                val candidates = listOf(
                    mid,
                    Offset(mid.x + nx * normalOffsetPx, mid.y + ny * normalOffsetPx),
                    Offset(mid.x - nx * normalOffsetPx, mid.y - ny * normalOffsetPx),
                    Offset(cand.p1.x + dx * 0.36f, cand.p1.y + dy * 0.36f),
                    Offset(cand.p1.x + dx * 0.64f, cand.p1.y + dy * 0.64f),
                )

                val pctText = "${(cand.weight * 100f).roundToInt()}%"
                val measured = textMeasurer.measure(pctText, style = pctStyle.copy(color = cand.tint))
                val bw = measured.size.width + padH * 2
                val bh = measured.size.height + padV * 2

                val chosenRect = candidates.firstNotNullOfOrNull { centerCand ->
                    val rect = Rect(
                        centerCand.x - bw * 0.5f,
                        centerCand.y - bh * 0.5f,
                        centerCand.x + bw * 0.5f,
                        centerCand.y + bh * 0.5f,
                    )
                    val tooCloseToEndpoint = hypot(centerCand.x - cand.p1.x, centerCand.y - cand.p1.y) < endpointClearPx ||
                        hypot(centerCand.x - cand.p2.x, centerCand.y - cand.p2.y) < endpointClearPx
                    val overlapsText = placedLabelRects.any { it.overlaps(rect.inflate(3.dp.toPx())) }
                    if (!tooCloseToEndpoint && !overlapsText) rect else null
                } ?: continue

                placedLabelRects += chosenRect
                drawRoundRect(
                    color = cardBg.copy(alpha = 0.95f),
                    topLeft = chosenRect.topLeft,
                    size = Size(bw, bh),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawRoundRect(
                    color = cand.tint.copy(alpha = 0.50f),
                    topLeft = chosenRect.topLeft,
                    size = Size(bw, bh),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 0.6.dp.toPx()),
                )
                drawText(measured, topLeft = Offset(chosenRect.left + padH, chosenRect.top + padV))
            }
        }
    }
}

private fun findHitNode(
    pos: Offset,
    nodes: List<NotesMapNode>,
    center: Offset,
    pan: Offset,
    scale: Float,
    hitPadPx: Float,
): NotesMapNode? {
    val worldCenter = center + pan
    var bestNode: NotesMapNode? = null
    var bestDist = Float.MAX_VALUE
    for (i in nodes.indices.reversed()) {
        val node = nodes[i]
        val sx = worldCenter.x + node.x * scale
        val sy = worldCenter.y + node.y * scale
        val dist = hypot(pos.x - sx, pos.y - sy)
        val radius = hitPadPx + (if (node.isIndexed) 4f else 0f)
        if (dist <= radius && dist < bestDist) {
            bestDist = dist
            bestNode = node
        }
    }
    return bestNode
}

@Composable
private fun CoverageBadgePill(
    coverage: NotesMapCoverage,
    snapshot: SemanticSettingsSnapshot,
    labels: NotesMapLabels,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val isIndexing = snapshot.indexProgress.isIndexing
    val statusColor = when {
        isIndexing -> Notee.colors.accent
        coverage.indexedNotes == coverage.totalAccessibleNotes && coverage.totalAccessibleNotes > 0 -> Color(0xFF28A745)
        coverage.indexedNotes > 0 -> Notee.colors.accent
        else -> Notee.colors.textMuted
    }
    val text = if (isIndexing && snapshot.indexProgress.totalCount > 0) {
        labels.coverageIndexingProgress(snapshot.indexProgress.indexedCount, snapshot.indexProgress.totalCount)
    } else {
        labels.coverageBadge(coverage.indexedNotes, coverage.totalAccessibleNotes)
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (isSelected) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg)
            .border(
                width = 0.75.dp,
                color = if (isSelected) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.border,
                shape = RoundedCornerShape(999.dp),
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(statusColor, CircleShape),
        )
        Text(
            text = text,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            maxLines = 1,
        )
    }
}

@Composable
private fun MapSearchField(
    value: String,
    placeholder: String,
    clearA11y: String,
    onValueChange: (String) -> Unit,
    widthDp: Int,
) {
    Row(
        modifier = Modifier
            .width(widthDp.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.windowBg)
            .border(0.75.dp, Notee.colors.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = NoteeIconPack.Search,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = Notee.colors.textMuted,
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textHint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.text),
                cursorBrush = SolidColor(Notee.colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = clearA11y }
                    .clickable(role = Role.Button) { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                    tint = Notee.colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun ViewModeSegmentedPill(
    mode: NotesMapViewMode,
    localEnabled: Boolean,
    globalLabel: String,
    localLabel: String,
    onSelect: (NotesMapViewMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .border(0.75.dp, Notee.colors.border, RoundedCornerShape(8.dp))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SegmentChip(
            label = globalLabel,
            selected = mode == NotesMapViewMode.GLOBAL,
            enabled = true,
            onClick = { onSelect(NotesMapViewMode.GLOBAL) },
        )
        SegmentChip(
            label = localLabel,
            selected = mode == NotesMapViewMode.LOCAL,
            enabled = localEnabled,
            onClick = { if (localEnabled) onSelect(NotesMapViewMode.LOCAL) },
        )
    }
}

@Composable
private fun SegmentChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Notee.colors.cardBg else Color.Transparent)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    !enabled -> Notee.colors.textHint
                    selected -> Notee.colors.text
                    else -> Notee.colors.textMuted
                },
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun FilterPillButton(
    label: String,
    dotColor: Color?,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isActive) Notee.colors.accent.copy(alpha = 0.12f) else Notee.colors.insetBg)
            .border(
                width = 0.75.dp,
                color = if (isActive) Notee.colors.accent.copy(alpha = 0.45f) else Notee.colors.border,
                shape = RoundedCornerShape(8.dp),
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dotColor != null) {
            Box(Modifier.size(7.dp).background(dotColor, CircleShape))
        }
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isActive) Notee.colors.accent else Notee.colors.text,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DiagnosticsPopoverCard(
    coverage: NotesMapCoverage,
    snapshot: SemanticSettingsSnapshot,
    labels: NotesMapLabels,
    onReindexNow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ratio = if (coverage.totalAccessibleNotes > 0) {
        (coverage.indexedNotes.toFloat() / coverage.totalAccessibleNotes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier
            .widthIn(min = 260.dp, max = 330.dp)
            .shadow(6.dp, RoundedCornerShape(11.dp), clip = false),
        shape = RoundedCornerShape(11.dp),
        color = Notee.colors.menuBg,
        border = BorderStroke(0.75.dp, Notee.colors.menuBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = labels.diagTitle,
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
            )
            Text(
                text = labels.diagIndexedNotes(coverage.indexedNotes, coverage.totalAccessibleNotes),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
            )
            // Coverage progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Notee.colors.insetBg),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Notee.colors.accent),
                )
            }

            HorizontalDivider(color = Notee.colors.divider)

            DiagnosticStatRow(labels.diagVectorsRow(coverage.indexedVectorRows))
            if (coverage.indexedMediaNodes > 0) {
                DiagnosticStatRow(labels.diagMediaRow(coverage.indexedMediaNodes))
            }
            if (coverage.indexedSealedNotes > 0) {
                DiagnosticStatRow(labels.diagSealedRow(coverage.indexedSealedNotes))
            }
            if (coverage.lockedContainerCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = Notee.colors.textMuted,
                    )
                    DiagnosticStatRow(labels.diagLockedNotice(coverage.lockedContainerCount))
                }
            }
            Text(
                text = coverage.modelVersion?.let(labels.diagModelRow) ?: labels.diagModelNone,
                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
            )

            Spacer(Modifier.height(2.dp))
            if (snapshot.isDesktopEngineSupported) {
                if (snapshot.isTextReady) {
                    SmallAccentButton(
                        label = labels.diagReindexAction,
                        icon = ActionbarIconPack.RotateClockwise,
                        onClick = onReindexNow,
                    )
                } else {
                    SmallAccentButton(
                        label = labels.diagOpenSettingsAction,
                        icon = ActionbarIconPack.Settings,
                        onClick = onOpenSettings,
                    )
                }
            } else {
                Text(
                    text = labels.diagMobileSyncHint,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                )
            }
        }
    }
}

@Composable
private fun DiagnosticStatRow(text: String) {
    Text(
        text = text,
        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.text),
    )
}

@Composable
private fun FiltersPopoverCard(
    filterState: NotesMapFilterState,
    labels: NotesMapLabels,
    onFilterChange: (NotesMapFilterState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pct = (filterState.similarityThreshold * 100f).roundToInt()
    Surface(
        modifier = modifier
            .widthIn(min = 250.dp, max = 300.dp)
            .shadow(6.dp, RoundedCornerShape(11.dp), clip = false),
        shape = RoundedCornerShape(11.dp),
        color = Notee.colors.menuBg,
        border = BorderStroke(0.75.dp, Notee.colors.menuBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = labels.filterSimilarityLabel(pct),
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
            SettingsSlider(
                value = filterState.similarityThreshold,
                range = 0.45f..0.85f,
                onValueChange = { onFilterChange(filterState.copy(similarityThreshold = it)) },
            )
            HorizontalDivider(color = Notee.colors.divider)
            FilterCheckRow(
                label = labels.filterSemanticEdges,
                checked = filterState.showSemanticEdges,
                onCheckedChange = { onFilterChange(filterState.copy(showSemanticEdges = it)) },
            )
            FilterCheckRow(
                label = labels.filterExplicitLinks,
                checked = filterState.showExplicitLinks,
                onCheckedChange = { onFilterChange(filterState.copy(showExplicitLinks = it)) },
            )
            FilterCheckRow(
                label = labels.filterMediaNodes,
                checked = filterState.showMediaNodes,
                onCheckedChange = { onFilterChange(filterState.copy(showMediaNodes = it)) },
            )
            FilterCheckRow(
                label = labels.filterUnindexedNotes,
                checked = filterState.showUnindexedNotes,
                onCheckedChange = { onFilterChange(filterState.copy(showUnindexedNotes = it)) },
            )
        }
    }
}

@Composable
private fun FilterCheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = Notee.colors.accent,
                uncheckedColor = Notee.colors.textMuted,
                checkmarkColor = Notee.colors.onAccent,
            ),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NodeInspectorCard(
    node: NotesMapNode,
    neighbors: List<Pair<NotesMapNode, Float>>,
    activeSearchQuery: String,
    isLocalCenteredHere: Boolean,
    defaultAccent: AccentColor,
    labels: NotesMapLabels,
    onConceptClick: (String) -> Unit,
    onSelectNeighbor: (String) -> Unit,
    onOpenNote: () -> Unit,
    onToggleLocal: () -> Unit,
) {
    val dotColor = node.containerColor?.let(::containerSwatchOf) ?: accentColorOf(node.spaceAccentColor ?: defaultAccent)
    var chunksExpanded by remember(node.id) { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .widthIn(min = 285.dp, max = 355.dp)
            .heightIn(max = 460.dp)
            .shadow(6.dp, RoundedCornerShape(12.dp), clip = false),
        shape = RoundedCornerShape(12.dp),
        color = Notee.colors.cardBg.copy(alpha = 0.97f),
        border = BorderStroke(0.75.dp, Notee.colors.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(Modifier.size(9.dp).background(dotColor, CircleShape))
                Text(
                    text = node.title,
                    style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (node.isEncryptedUnlocked) {
                    Icon(
                        imageVector = ActionbarIconPack.Lock,
                        contentDescription = labels.inspectorEncryptedBadge,
                        modifier = Modifier.size(13.dp),
                        tint = Notee.colors.textMuted,
                    )
                }
            }

            Text(
                text = "${node.spaceName} · ${node.pathLabel}",
                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val statusText = when {
                    node.kind != NotesMapNodeKind.NOTE -> labels.inspectorMediaChip
                    node.isIndexed -> labels.inspectorIndexedChip(node.chunkCount)
                    else -> labels.inspectorUnindexedChip
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Notee.colors.insetBg)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = statusText,
                        style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                    )
                }
                Text(
                    text = labels.inspectorLinksStat(node.explicitLinkCount, node.semanticNeighborCount),
                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                    maxLines = 1,
                )
            }

            if (node.concepts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = labels.inspectorConceptsTitle,
                        style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        for (concept in node.concepts) {
                            val isActiveConcept = activeSearchQuery.isNotBlank() &&
                                foldForDeepSearch(activeSearchQuery) == foldForDeepSearch(concept)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isActiveConcept) Notee.colors.accent.copy(alpha = 0.16f) else Notee.colors.insetBg)
                                    .border(
                                        width = 0.6.dp,
                                        color = if (isActiveConcept) Notee.colors.accent else Notee.colors.border,
                                        shape = RoundedCornerShape(999.dp),
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) { onConceptClick(concept) }
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp),
                            ) {
                                Text(
                                    text = concept,
                                    style = NoteeStyle().copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isActiveConcept) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isActiveConcept) Notee.colors.accent else Notee.colors.text,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (node.vectorFingerprint.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = labels.inspectorVectorLabel,
                        style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                    )
                    VectorFingerprintBar(
                        values = node.vectorFingerprint,
                        accent = dotColor,
                    )
                }
            }

            if (neighbors.isNotEmpty()) {
                HorizontalDivider(color = Notee.colors.divider)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = labels.inspectorNeighborsTitle,
                        style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                    )
                    for ((nbr, sim) in neighbors) {
                        val nbrColor = nbr.containerColor?.let(::containerSwatchOf)
                            ?: accentColorOf(nbr.spaceAccentColor ?: defaultAccent)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) { onSelectNeighbor(nbr.id) }
                                .padding(horizontal = 4.dp, vertical = 2.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(6.dp).background(nbrColor, CircleShape))
                            Text(
                                text = nbr.title,
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${(sim * 100f).roundToInt()}%",
                                style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                            )
                        }
                    }
                }
            }

            if (node.chunks.isNotEmpty()) {
                HorizontalDivider(color = Notee.colors.divider)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = labels.inspectorChunksTitle(node.chunks.size),
                        style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                    )
                    val shownChunks = if (chunksExpanded) node.chunks else node.chunks.take(2)
                    for (chunk in shownChunks) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(Notee.colors.insetBgSoft)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            chunk.lineNumber?.let { ln ->
                                Text(
                                    text = "L$ln",
                                    style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textHint),
                                )
                            }
                            Text(
                                text = chunk.snippet.ifBlank { chunk.modality.wire },
                                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textFaded),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (!chunksExpanded && node.chunks.size > 2) {
                        Text(
                            text = labels.inspectorChunksMore(node.chunks.size - 2),
                            style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                            modifier = Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) { chunksExpanded = true }
                                .padding(top = 1.dp),
                        )
                    }
                }
            } else if (!node.snippet.isNullOrBlank()) {
                Text(
                    text = node.snippet,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onOpenNote,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Notee.colors.accent,
                        contentColor = Notee.colors.onAccent,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Text(
                        text = labels.inspectorOpenNote,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
                    )
                }

                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.insetBg)
                        .border(0.75.dp, Notee.colors.border, RoundedCornerShape(8.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onToggleLocal)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isLocalCenteredHere) labels.inspectorShowAll else labels.inspectorCenterLocal,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                    )
                }
            }
        }
    }
}

@Composable
private fun VectorFingerprintBar(
    values: List<Float>,
    accent: Color,
) {
    val trackColor = Notee.colors.insetBg
    val axisColor = Notee.colors.border
    val borderColor = Notee.colors.border.copy(alpha = 0.65f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(trackColor)
            .border(0.5.dp, borderColor, RoundedCornerShape(6.dp)),
    ) {
        val midY = size.height * 0.5f
        drawLine(
            color = axisColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 0.7.dp.toPx(),
        )
        if (values.isEmpty()) return@Canvas
        val padX = 4.dp.toPx()
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val step = usableW / values.size.toFloat()
        val barW = (step * 0.62f).coerceAtLeast(1.5f)
        val maxHalfH = (size.height * 0.5f) - 2.5.dp.toPx()

        for (i in values.indices) {
            val v = values[i].coerceIn(-1f, 1f)
            val bh = (abs(v) * maxHalfH).coerceAtLeast(1.5f)
            val x = padX + i * step + (step - barW) * 0.5f
            val top = if (v >= 0f) midY - bh else midY
            val barColor = if (v >= 0f) accent else accent.copy(alpha = 0.45f)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, top),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW * 0.4f, barW * 0.4f),
            )
        }
    }
}

@Composable
private fun SmallAccentButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Notee.colors.accent,
            contentColor = Notee.colors.onAccent,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.height(30.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = Notee.colors.onAccent,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
            maxLines = 1,
        )
    }
}

@Composable
private fun LegendItemDot(color: Color, filled: Boolean, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .then(
                    if (filled) Modifier.background(color, CircleShape)
                    else Modifier.border(1.3.dp, color, CircleShape)
                ),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
        )
    }
}

@Composable
private fun LegendItemLine(color: Color, dashed: Boolean, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Canvas(modifier = Modifier.width(14.dp).height(6.dp)) {
            val y = size.height * 0.5f
            drawLine(
                color = color,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.6.dp.toPx(),
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f) else null,
                cap = StrokeCap.Round,
            )
        }
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
        )
    }
}

@Composable
private fun ZoomControlButton(
    symbol: String,
    a11y: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11y }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
        )
    }
}

@Composable
private fun ZoomControlIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    a11y: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11y }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = Notee.colors.textMuted,
        )
    }
}
