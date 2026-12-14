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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.graphics.Brush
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
import com.melanoxy.noteelus.data.semantic.NotesMapEdgeKind
import com.melanoxy.noteelus.data.semantic.NotesMapGraph
import com.melanoxy.noteelus.data.semantic.NotesMapNode
import com.melanoxy.noteelus.data.semantic.NotesMapNodeKind
import com.melanoxy.noteelus.data.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.data.semantic.filterLocalNeighborhood
import com.melanoxy.noteelus.data.semantic.layoutLocalRadar
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.RotateClockwise
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteIconVector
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
import kotlin.math.max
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

private data class ViewportTransform(
    val scale: Float,
    val originScreen: Offset,
) {
    fun toScreen(nx: Float, ny: Float): Offset =
        Offset(originScreen.x + nx * scale, originScreen.y + ny * scale)
}

private data class GraphBounds(
    val centerX: Float,
    val centerY: Float,
    val halfSpan: Float,
)

private fun computeGraphBounds(nodes: List<NotesMapNode>, isLocalRadar: Boolean): GraphBounds {
    if (isLocalRadar || nodes.isEmpty()) {
        return GraphBounds(centerX = 0f, centerY = 0f, halfSpan = 0.96f)
    }
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for (n in nodes) {
        if (n.x < minX) minX = n.x
        if (n.x > maxX) maxX = n.x
        if (n.y < minY) minY = n.y
        if (n.y > maxY) maxY = n.y
    }
    val cx = (minX + maxX) * 0.5f
    val cy = (minY + maxY) * 0.5f
    val spanX = ((maxX - minX) * 0.5f).coerceAtLeast(0.32f)
    val spanY = ((maxY - minY) * 0.5f).coerceAtLeast(0.28f)
    return GraphBounds(
        centerX = cx,
        centerY = cy,
        halfSpan = (max(spanX, spanY) + 0.16f).coerceIn(0.45f, 1.25f),
    )
}

private fun viewportOf(
    width: Float,
    height: Float,
    bounds: GraphBounds,
    zoom: Float,
    panOffset: Offset,
): ViewportTransform {
    val minDim = min(width * 0.86f, height * 0.82f).coerceAtLeast(120f)
    val scale = (minDim * 0.5f / bounds.halfSpan) * zoom
    val origin = Offset(
        x = width * 0.5f + panOffset.x - bounds.centerX * scale,
        y = height * 0.5f + panOffset.y - bounds.centerY * scale,
    )
    return ViewportTransform(scale = scale, originScreen = origin)
}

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
    val isLocalRadar = filterState.viewMode == NotesMapViewMode.LOCAL && localCenterId != null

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
        if (filterState.viewMode == NotesMapViewMode.LOCAL && localCenterId != null) {
            val sub = filterLocalNeighborhood(
                graph = graph,
                centerNodeId = localCenterId,
                hops = 1,
                minSemanticSimilarity = filterState.similarityThreshold,
                includeExplicit = filterState.showExplicitLinks,
                includeSemantic = filterState.showSemanticEdges,
                includeMedia = filterState.showMediaNodes,
                includeUnindexed = filterState.showUnindexedNotes,
            )
            layoutLocalRadar(
                localGraph = sub,
                centerNodeId = localCenterId,
                minSemanticSimilarity = filterState.similarityThreshold,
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
            val filteredClusters = graph.clusters.filter { cluster ->
                cluster.nodeIds.count { it in visibleIds } >= 2
            }
            graph.copy(
                nodes = filteredNodes,
                edges = filteredEdges,
                clusters = filteredClusters,
            )
        }
    }

    var zoom by remember { mutableStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var hoveredNodeId by remember { mutableStateOf<String?>(null) }
    var spaceMenuOpen by remember { mutableStateOf(false) }

    val nodeById = remember(displayedGraph.nodes) { displayedGraph.nodes.associateBy { it.id } }
    val inspectorNodeId = selectedNodeId ?: hoveredNodeId
    val inspectorNode = inspectorNodeId?.let { nodeById[it] } ?: selectedNodeId?.let { nodeById[it] }
    val canvasFocusedId = hoveredNodeId ?: selectedNodeId ?: if (isLocalRadar) localCenterId else null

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

    val adjacencyOfFocused = remember(displayedGraph.edges, canvasFocusedId) {
        if (canvasFocusedId == null) {
            emptySet()
        } else {
            buildSet {
                add(canvasFocusedId)
                for (edge in displayedGraph.edges) {
                    if (edge.sourceId == canvasFocusedId) add(edge.targetId)
                    else if (edge.targetId == canvasFocusedId) add(edge.sourceId)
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(windowBg),
    ) {
        // ---- Architectural Top Header Bar ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBg),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MapSearchField(
                        value = filterState.searchQuery,
                        placeholder = labels.searchHint,
                        clearA11y = labels.clearSearchA11y,
                        onValueChange = { onFilterChange(filterState.copy(searchQuery = it)) },
                        widthDp = 172,
                    )

                    ViewModeSegmentedPill(
                        mode = filterState.viewMode,
                        localEnabled = localCenterId != null,
                        globalLabel = labels.modeGlobal,
                        localLabel = labels.modeLocal,
                        onSelect = { nextMode ->
                            zoom = 1f
                            panOffset = Offset.Zero
                            onFilterChange(filterState.copy(viewMode = nextMode))
                        },
                    )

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
                                            zoom = 1f
                                            panOffset = Offset.Zero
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
                                                zoom = 1f
                                                panOffset = Offset.Zero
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
            HorizontalDivider(color = Notee.colors.divider)
        }

        // ---- Main Split Workspace: Interactive Canvas + Docked Right Inspector ----
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val useDockedSidebar = maxWidth >= 780.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Canvas Viewport
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(windowBg),
                ) {
                    if (displayedGraph.nodes.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = labels.emptyTitle,
                                style = NoteeStyle().copy(fontSize = 14.sp, color = textMuted),
                            )
                        }
                    } else {
                        ConstellationCanvasV2(
                            graph = displayedGraph,
                            isLocalRadar = isLocalRadar,
                            localCenterId = localCenterId,
                            openNodeId = activeOpenNodeId,
                            selectedNodeId = selectedNodeId,
                            hoveredNodeId = hoveredNodeId,
                            focusedNeighborhood = adjacencyOfFocused,
                            searchMatchingIds = searchMatchingIds,
                            hasActiveSearch = foldedQuery.isNotBlank(),
                            similarityThreshold = filterState.similarityThreshold,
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
                            onDoubleTapNode = { node -> onOpenNote(node.noteId) },
                            isDark = isDark,
                            windowBg = windowBg,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            accentColor = accentColor,
                            linkColor = linkColor,
                            textColor = textColor,
                            textMuted = textMuted,
                            gridDotColor = borderColor.copy(alpha = if (isDark) 0.18f else 0.28f),
                            defaultAccent = defaultAccent,
                            textMeasurer = textMeasurer,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Top-anchored popovers inside canvas area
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
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 14.dp, top = 12.dp),
                        )
                    }
                    if (filterState.showFiltersPopover) {
                        FiltersPopoverCard(
                            filterState = filterState,
                            labels = labels,
                            onFilterChange = onFilterChange,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 14.dp, top = 12.dp),
                        )
                    }

                    // Non-blocking onboarding notice when 0 notes indexed
                    if (graph.coverage.indexedNotes == 0 && graph.coverage.totalAccessibleNotes > 0 && !semanticSnapshot.indexProgress.isIndexing) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .widthIn(max = 540.dp)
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

                    // Compact Legend Pill (bottom-left)
                    if (useDockedSidebar || inspectorNode == null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 14.dp, bottom = 14.dp),
                            shape = RoundedCornerShape(9.dp),
                            color = cardBg.copy(alpha = 0.90f),
                            border = BorderStroke(0.75.dp, cardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                LegendItemDot(color = accentColor, filled = true, label = labels.legendIndexed)
                                LegendItemDot(color = textMuted, filled = false, label = labels.legendUnindexed)
                                LegendItemLine(color = textMuted, dashed = true, label = labels.legendSemantic)
                                LegendItemLine(color = linkColor, dashed = false, label = labels.legendExplicit)
                            }
                        }
                    }

                    // Zoom Controls Pill (bottom-right of canvas)
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = cardBg.copy(alpha = 0.94f),
                        border = BorderStroke(0.75.dp, cardBorder),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 14.dp)
                            .shadow(3.dp, RoundedCornerShape(9.dp), clip = false),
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

                    // Compact/Mobile floating bottom sheet inspector
                    if (!useDockedSidebar && inspectorNode != null) {
                        val neighborItems = rememberNeighborsOf(displayedGraph, nodeById, inspectorNode.id)
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .padding(12.dp)
                                .shadow(8.dp, RoundedCornerShape(14.dp), clip = false),
                            shape = RoundedCornerShape(14.dp),
                            color = cardBg,
                            border = BorderStroke(0.75.dp, cardBorder),
                        ) {
                            InspectorPanelBody(
                                node = inspectorNode,
                                neighbors = neighborItems,
                                activeSearchQuery = filterState.searchQuery,
                                isLocalCenteredHere = isLocalRadar && localCenterId == inspectorNode.id,
                                defaultAccent = defaultAccent,
                                labels = labels,
                                onDismiss = { onSelectNode(null) },
                                onConceptClick = { concept ->
                                    val next = if (foldForDeepSearch(filterState.searchQuery) == foldForDeepSearch(concept)) "" else concept
                                    onFilterChange(filterState.copy(searchQuery = next))
                                },
                                onSelectNeighbor = { nbrId -> onSelectNode(nbrId) },
                                onOpenNote = { onOpenNote(inspectorNode.noteId) },
                                onToggleLocal = {
                                    zoom = 1f
                                    panOffset = Offset.Zero
                                    if (isLocalRadar && localCenterId == inspectorNode.id) {
                                        onFilterChange(filterState.copy(viewMode = NotesMapViewMode.GLOBAL))
                                    } else {
                                        onSelectNode(inspectorNode.id)
                                        onFilterChange(filterState.copy(viewMode = NotesMapViewMode.LOCAL))
                                    }
                                },
                            )
                        }
                    }
                }

                // Desktop Docked Right-Hand Inspector Panel
                AnimatedVisibility(
                    visible = useDockedSidebar && inspectorNode != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    inspectorNode?.let { node ->
                        val neighborItems = rememberNeighborsOf(displayedGraph, nodeById, node.id)
                        Row(modifier = Modifier.fillMaxHeight()) {
                            VerticalDivider(color = Notee.colors.divider)
                            Box(
                                modifier = Modifier
                                    .width(332.dp)
                                    .fillMaxHeight()
                                    .background(cardBg),
                            ) {
                                InspectorPanelBody(
                                    node = node,
                                    neighbors = neighborItems,
                                    activeSearchQuery = filterState.searchQuery,
                                    isLocalCenteredHere = isLocalRadar && localCenterId == node.id,
                                    defaultAccent = defaultAccent,
                                    labels = labels,
                                    onDismiss = {
                                        onSelectNode(null)
                                        hoveredNodeId = null
                                    },
                                    onConceptClick = { concept ->
                                        val next = if (foldForDeepSearch(filterState.searchQuery) == foldForDeepSearch(concept)) "" else concept
                                        onFilterChange(filterState.copy(searchQuery = next))
                                    },
                                    onSelectNeighbor = { nbrId -> onSelectNode(nbrId) },
                                    onOpenNote = { onOpenNote(node.noteId) },
                                    onToggleLocal = {
                                        zoom = 1f
                                        panOffset = Offset.Zero
                                        if (isLocalRadar && localCenterId == node.id) {
                                            onFilterChange(filterState.copy(viewMode = NotesMapViewMode.GLOBAL))
                                        } else {
                                            onSelectNode(node.id)
                                            onFilterChange(filterState.copy(viewMode = NotesMapViewMode.LOCAL))
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberNeighborsOf(
    graph: NotesMapGraph,
    nodeById: Map<String, NotesMapNode>,
    nodeId: String,
): List<Pair<NotesMapNode, Float>> = remember(graph.edges, nodeById, nodeId) {
    graph.edges
        .asSequence()
        .filter { it.kind == NotesMapEdgeKind.SEMANTIC && (it.sourceId == nodeId || it.targetId == nodeId) }
        .mapNotNull { edge ->
            val otherId = if (edge.sourceId == nodeId) edge.targetId else edge.sourceId
            val other = nodeById[otherId] ?: return@mapNotNull null
            other to edge.weight
        }
        .sortedByDescending { it.second }
        .take(5)
        .toList()
}

@Composable
private fun ConstellationCanvasV2(
    graph: NotesMapGraph,
    isLocalRadar: Boolean,
    localCenterId: String?,
    openNodeId: String?,
    selectedNodeId: String?,
    hoveredNodeId: String?,
    focusedNeighborhood: Set<String>,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    similarityThreshold: Float,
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
    val bounds = remember(graph.nodes, isLocalRadar) { computeGraphBounds(graph.nodes, isLocalRadar) }
    val focusedId = hoveredNodeId ?: selectedNodeId ?: if (isLocalRadar) localCenterId else null

    // Prioritized label order across ALL clusters so the whole workspace remains informative
    val labelOrder = remember(
        graph.nodes,
        openNodeId,
        selectedNodeId,
        hoveredNodeId,
        focusedNeighborhood,
        searchMatchingIds,
    ) {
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
    val radarRingDash = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }

    fun nodeBaseColor(node: NotesMapNode): Color =
        node.containerColor?.let(::containerSwatchOf) ?: accentColorOf(node.spaceAccentColor ?: defaultAccent)

    fun nodeRadiusPx(node: NotesMapNode, densityPx: Float): Float {
        if (isLocalRadar && node.id == localCenterId) return 14.5f * densityPx
        if (node.kind != NotesMapNodeKind.NOTE) return 6.0f * densityPx
        if (!node.isIndexed) return 6.0f * densityPx
        val degree = (node.explicitLinkCount + node.semanticNeighborCount).coerceAtMost(8)
        return (7.5f + degree * 0.65f) * densityPx
    }

    Canvas(
        modifier = modifier
            .pointerInput(bounds, zoom, panOffset) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    val vp = viewportOf(size.width.toFloat(), size.height.toFloat(), bounds, zoom, panOffset)
                    val newZoom = (zoom * gestureZoom).coerceIn(0.35f, 4.0f)
                    val ratio = if (zoom > 0f) newZoom / zoom else 1f
                    // Keep cursor/centroid anchored during pinch
                    val screenOriginShift = (centroid - vp.originScreen) * (1f - ratio)
                    val nextPan = panOffset + pan + screenOriginShift
                    onZoomPan(newZoom, nextPan)
                }
            }
            .pointerInput(graph.nodes, bounds, zoom, panOffset) {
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
                                    val vp = viewportOf(size.width.toFloat(), size.height.toFloat(), bounds, zoom, panOffset)
                                    val cursor = change.position
                                    val nextPan = panOffset + (cursor - vp.originScreen) * (1f - ratio)
                                    onZoomPan(newZoom, nextPan)
                                }
                            }
                            PointerEventType.Move -> {
                                val pos = event.changes.firstOrNull()?.position
                                if (pos != null) {
                                    val vp = viewportOf(size.width.toFloat(), size.height.toFloat(), bounds, zoom, panOffset)
                                    val hit = findHitNodeV2(
                                        pos = pos,
                                        nodes = graph.nodes,
                                        vp = vp,
                                        hitPadPx = 15f * density,
                                    )
                                    onHoverNode(hit?.id)
                                }
                            }
                            PointerEventType.Exit -> onHoverNode(null)
                        }
                    }
                }
            }
            .pointerInput(graph.nodes, bounds, zoom, panOffset) {
                detectTapGestures(
                    onTap = { pos ->
                        val vp = viewportOf(size.width.toFloat(), size.height.toFloat(), bounds, zoom, panOffset)
                        val hit = findHitNodeV2(
                            pos = pos,
                            nodes = graph.nodes,
                            vp = vp,
                            hitPadPx = 15f * density,
                        )
                        onTapNode(hit?.id)
                    },
                    onDoubleTap = { pos ->
                        val vp = viewportOf(size.width.toFloat(), size.height.toFloat(), bounds, zoom, panOffset)
                        val hit = findHitNodeV2(
                            pos = pos,
                            nodes = graph.nodes,
                            vp = vp,
                            hitPadPx = 15f * density,
                        )
                        if (hit != null) onDoubleTapNode(hit)
                    },
                )
            }
            .then(if (hoveredNodeId != null) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
    ) {
        val w = size.width
        val h = size.height
        val vp = viewportOf(w, h, bounds, zoom, panOffset)

        fun toScreen(node: NotesMapNode): Offset = vp.toScreen(node.x, node.y)

        // 1. Soft blueprint dot grid + subtle ambient vignette
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    if (isDark) Color.White.copy(alpha = 0.025f) else accentColor.copy(alpha = 0.025f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = max(w, h) * 0.65f,
            )
        )

        val gridSpacing = (28f * density * zoom.coerceIn(0.7f, 1.4f)).coerceAtLeast(18f)
        val offsetX = ((vp.originScreen.x % gridSpacing) + gridSpacing) % gridSpacing
        val offsetY = ((vp.originScreen.y % gridSpacing) + gridSpacing) % gridSpacing
        val dotRadius = 0.9.dp.toPx()
        var gx = offsetX
        while (gx < w) {
            var gy = offsetY
            while (gy < h) {
                drawCircle(color = gridDotColor, radius = dotRadius, center = Offset(gx, gy))
                gy += gridSpacing
            }
            gx += gridSpacing
        }

        // 2a. Local Radar Concentric Rings (Local view)
        if (isLocalRadar) {
            val radarCenter = vp.toScreen(0f, 0f)
            val rings = listOf(
                0.30f to "85%",
                0.56f to "70%",
                0.82f to "55%",
            )
            val tickStyle = TextStyle(fontSize = 9.5.sp, fontWeight = FontWeight.Medium, color = textMuted.copy(alpha = 0.72f))
            for ((rWorld, label) in rings) {
                val rPx = rWorld * vp.scale
                drawCircle(
                    color = textMuted.copy(alpha = if (isDark) 0.22f else 0.28f),
                    radius = rPx,
                    center = radarCenter,
                    style = Stroke(width = 1.dp.toPx(), pathEffect = radarRingDash),
                )
                val measured = textMeasurer.measure(label, style = tickStyle)
                val lx = radarCenter.x - measured.size.width * 0.5f
                val ly = radarCenter.y - rPx - measured.size.height - 2.dp.toPx()
                drawText(measured, topLeft = Offset(lx, ly))
            }
        }

        // 2b. Glowing Cluster Nebulas & Topic Headers (Global view)
        val placedLabelRects = ArrayList<Rect>(56)
        if (!isLocalRadar && graph.clusters.isNotEmpty()) {
            val topicStyle = TextStyle(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
            )
            for (cluster in graph.clusters) {
                val cScreen = vp.toScreen(cluster.centerX, cluster.centerY)
                val cColor = cluster.containerColor?.let(::containerSwatchOf)
                    ?: accentColorOf(cluster.accentColor ?: defaultAccent)
                val nebulaRadius = (cluster.radius * vp.scale * 1.28f).coerceAtLeast(52.dp.toPx())

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            cColor.copy(alpha = if (isDark) 0.16f else 0.11f),
                            cColor.copy(alpha = if (isDark) 0.05f else 0.04f),
                            Color.Transparent,
                        ),
                        center = cScreen,
                        radius = nebulaRadius,
                    ),
                    radius = nebulaRadius,
                    center = cScreen,
                )
                drawCircle(
                    color = cColor.copy(alpha = if (isDark) 0.16f else 0.14f),
                    radius = cluster.radius * vp.scale,
                    center = cScreen,
                    style = Stroke(width = 0.75.dp.toPx()),
                )

                if (cluster.label.isNotBlank()) {
                    val topicText = cluster.label.uppercase()
                    val measured = textMeasurer.measure(
                        text = topicText,
                        style = topicStyle.copy(color = cColor.copy(alpha = if (isDark) 0.85f else 0.90f)),
                    )
                    val tx = (cScreen.x - measured.size.width * 0.5f)
                        .coerceIn(10.dp.toPx(), (w - measured.size.width - 10.dp.toPx()).coerceAtLeast(10.dp.toPx()))
                    val ty = (cScreen.y - cluster.radius * vp.scale - measured.size.height - 6.dp.toPx())
                        .coerceAtLeast(10.dp.toPx())
                    val tRect = Rect(tx, ty, tx + measured.size.width, ty + measured.size.height)
                    if (placedLabelRects.none { it.overlaps(tRect.inflate(4.dp.toPx())) }) {
                        placedLabelRects += tRect
                        drawText(measured, topLeft = Offset(tx, ty))
                    }
                }
            }
        }

        // 3. Curved Quadratic Bezier Edges
        val activePercentageAnchorId = when {
            isLocalRadar -> localCenterId
            focusedId != null -> focusedId
            else -> null
        }
        data class EdgePctCandidate(val p1: Offset, val ctrl: Offset, val p2: Offset, val weight: Float, val tint: Color)
        val edgePctBadges = mutableListOf<EdgePctCandidate>()

        for (edge in graph.edges) {
            val src = nodeById[edge.sourceId] ?: continue
            val dst = nodeById[edge.targetId] ?: continue
            val p1 = toScreen(src)
            val p2 = toScreen(dst)
            val dx = p2.x - p1.x
            val dy = p2.y - p1.y
            val len = hypot(dx, dy)
            val sign = if (((edge.sourceId.hashCode() * 31 + edge.targetId.hashCode()) and 1) == 0) 1f else -1f
            val curveOffset = if (len > 1f) (len * 0.11f).coerceAtMost(32.dp.toPx()) * sign else 0f
            val ctrl = if (len > 1f) {
                Offset((p1.x + p2.x) * 0.5f + (-dy / len) * curveOffset, (p1.y + p2.y) * 0.5f + (dx / len) * curveOffset)
            } else {
                Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f)
            }

            val edgePath = Path().apply {
                moveTo(p1.x, p1.y)
                quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
            }

            val isFocusedEdge = focusedId != null && (edge.sourceId == focusedId || edge.targetId == focusedId)
            val isAnchorEdge = activePercentageAnchorId != null && (edge.sourceId == activePercentageAnchorId || edge.targetId == activePercentageAnchorId)
            val isSearchMatchedEdge = hasActiveSearch && (edge.sourceId in searchMatchingIds || edge.targetId in searchMatchingIds)
            val dimAlphaFactor = when {
                hasActiveSearch && !isSearchMatchedEdge -> 0.25f
                focusedId != null && !isFocusedEdge -> 0.36f
                else -> 1f
            }

            val c1 = nodeBaseColor(src)
            val c2 = nodeBaseColor(dst)

            when (edge.kind) {
                NotesMapEdgeKind.EXPLICIT_LINK -> {
                    val alpha = (if (isFocusedEdge) 0.92f else 0.56f) * dimAlphaFactor
                    val strokeW = (if (isFocusedEdge) 2.2f else 1.5f).dp.toPx()
                    drawPath(
                        path = edgePath,
                        color = linkColor.copy(alpha = alpha),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }

                NotesMapEdgeKind.SEMANTIC -> {
                    val strength = ((edge.weight - similarityThreshold) / (1f - similarityThreshold).coerceAtLeast(0.05f))
                        .coerceIn(0f, 1f)
                    val baseAlpha = 0.26f + 0.44f * strength
                    val alpha = (if (isFocusedEdge) 0.90f else baseAlpha) * dimAlphaFactor
                    val strokeW = (if (isFocusedEdge) 2.0f else (1.05f + 0.95f * strength)).dp.toPx()
                    drawPath(
                        path = edgePath,
                        brush = Brush.linearGradient(
                            colors = listOf(c1.copy(alpha = alpha), c2.copy(alpha = alpha)),
                            start = p1,
                            end = p2,
                        ),
                        style = Stroke(width = strokeW, pathEffect = semanticDash, cap = StrokeCap.Round),
                    )
                    if (isAnchorEdge && edgePctBadges.size < 6) {
                        edgePctBadges += EdgePctCandidate(p1, ctrl, p2, edge.weight, if (isFocusedEdge) accentColor else textMuted)
                    }
                }

                NotesMapEdgeKind.ATTACHMENT -> {
                    val alpha = (if (isFocusedEdge) 0.72f else 0.36f) * dimAlphaFactor
                    drawPath(
                        path = edgePath,
                        color = textMuted.copy(alpha = alpha),
                        style = Stroke(width = 1.1.dp.toPx(), pathEffect = attachmentDash, cap = StrokeCap.Round),
                    )
                }
            }
        }

        // 4. Sculpted Nodes
        for (node in graph.nodes) {
            val pos = toScreen(node)
            val r = nodeRadiusPx(node, density)
            val baseColor = nodeBaseColor(node)

            val isSelected = node.id == selectedNodeId
            val isHovered = node.id == hoveredNodeId
            val isOpen = node.id == openNodeId
            val isRadarCenter = isLocalRadar && node.id == localCenterId
            val isSearchHit = node.id in searchMatchingIds
            val inFocusedNeighborhood = focusedId == null || node.id in focusedNeighborhood

            val alpha = when {
                hasActiveSearch && !isSearchHit && !isSelected && !isHovered -> 0.26f
                focusedId != null && !inFocusedNeighborhood -> 0.46f
                else -> 1f
            }

            if (node.kind == NotesMapNodeKind.NOTE) {
                if (node.isIndexed) {
                    val bloomRadius = if (isRadarCenter || isHovered || isSelected || isSearchHit) r * 2.3f else r * 1.85f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                baseColor.copy(alpha = (if (isRadarCenter || isHovered || isSelected || isSearchHit) 0.32f else 0.16f) * alpha),
                                Color.Transparent,
                            ),
                            center = pos,
                            radius = bloomRadius,
                        ),
                        radius = bloomRadius,
                        center = pos,
                    )
                    drawCircle(
                        color = baseColor.copy(alpha = alpha),
                        radius = r,
                        center = pos,
                    )
                    // Subtle inner specular highlight
                    drawCircle(
                        color = Color.White.copy(alpha = 0.24f * alpha),
                        radius = (r - 1.5.dp.toPx()).coerceAtLeast(1f),
                        center = pos,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawCircle(
                        color = windowBg.copy(alpha = 0.85f * alpha),
                        radius = r,
                        center = pos,
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                } else {
                    drawCircle(
                        color = cardBg.copy(alpha = 0.92f * alpha),
                        radius = r,
                        center = pos,
                    )
                    drawCircle(
                        color = baseColor.copy(alpha = 0.72f * alpha),
                        radius = r,
                        center = pos,
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = unindexedRingDash),
                    )
                }
            } else {
                val d = r * 1.25f
                val diamond = Path().apply {
                    moveTo(pos.x, pos.y - d)
                    lineTo(pos.x + d, pos.y)
                    lineTo(pos.x, pos.y + d)
                    lineTo(pos.x - d, pos.y)
                    close()
                }
                drawPath(path = diamond, color = baseColor.copy(alpha = 0.90f * alpha))
                drawPath(path = diamond, color = windowBg.copy(alpha = alpha), style = Stroke(width = 1.3.dp.toPx()))
            }

            if (isOpen && !isRadarCenter) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.88f),
                    radius = r + 3.8.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
            if (isHovered || isSelected || isSearchHit || isRadarCenter) {
                drawCircle(
                    color = (if (isSearchHit || isRadarCenter) accentColor else textColor).copy(alpha = 0.95f),
                    radius = r + 5.8.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            if (node.isEncryptedUnlocked && node.kind == NotesMapNodeKind.NOTE) {
                val badgeCenter = Offset(pos.x + r * 0.74f, pos.y - r * 0.74f)
                drawCircle(color = windowBg, radius = 3.2.dp.toPx(), center = badgeCenter)
                drawCircle(color = baseColor.copy(alpha = alpha), radius = 2.1.dp.toPx(), center = badgeCenter)
            }
        }

        // 5. Decluttered Labels across ALL clusters
        val labelStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
        val maxLabels = when {
            isLocalRadar -> 30
            zoom >= 1.7f -> 72
            zoom >= 1.15f -> 44
            else -> 28
        }

        for (node in labelOrder) {
            if (placedLabelRects.size >= maxLabels) break
            val isHero = node.id == hoveredNodeId ||
                node.id == selectedNodeId ||
                node.id == openNodeId ||
                (isLocalRadar && node.id == localCenterId) ||
                node.id in searchMatchingIds
            val isNeighborOfFocus = focusedId != null && node.id in focusedNeighborhood
            val keepMutedAmbient = focusedId != null && !isHero && !isNeighborOfFocus && node.isIndexed

            if (hasActiveSearch && !isHero && !isNeighborOfFocus) continue
            if (!node.isIndexed && !isHero && !isNeighborOfFocus && zoom < 1.1f && node.explicitLinkCount == 0) continue

            val pos = toScreen(node)
            if (pos.x < -30f || pos.x > w + 30f || pos.y < 14.dp.toPx() || pos.y > h - 18.dp.toPx()) continue

            val truncated = if (node.title.length > 26) node.title.take(25) + "…" else node.title
            val textAlpha = when {
                isHero || isNeighborOfFocus || focusedId == null -> 1f
                keepMutedAmbient -> 0.76f
                else -> 0.65f
            }
            val measured: TextLayoutResult = textMeasurer.measure(
                text = truncated,
                style = labelStyle.copy(
                    fontWeight = if (isHero) FontWeight.SemiBold else FontWeight.Medium,
                    color = (if (node.isIndexed || isHero) textColor else textMuted).copy(alpha = textAlpha),
                ),
            )
            val padH = 6.dp.toPx()
            val padV = 2.5.dp.toPx()
            val r = nodeRadiusPx(node, density)
            val boxW = measured.size.width + padH * 2
            val boxH = measured.size.height + padV * 2
            val boxLeft = (pos.x - boxW * 0.5f).coerceIn(8.dp.toPx(), (w - boxW - 8.dp.toPx()).coerceAtLeast(8.dp.toPx()))
            val belowRect = Rect(boxLeft, pos.y + r + 6.dp.toPx(), boxLeft + boxW, pos.y + r + 6.dp.toPx() + boxH)
            val aboveRect = Rect(boxLeft, pos.y - r - 6.dp.toPx() - boxH, boxLeft + boxW, pos.y - r - 6.dp.toPx())

            val belowCollides = placedLabelRects.any { it.overlaps(belowRect.inflate(4.dp.toPx())) }
            val aboveCollides = placedLabelRects.any { it.overlaps(aboveRect.inflate(4.dp.toPx())) }
            val chosen = when {
                !belowCollides && belowRect.bottom <= h - 10.dp.toPx() -> belowRect
                !aboveCollides && aboveRect.top >= 10.dp.toPx() -> aboveRect
                isHero -> belowRect
                else -> continue
            }

            placedLabelRects += chosen
            val bgAlpha = when {
                isHero -> 0.96f
                keepMutedAmbient -> if (isDark) 0.68f else 0.78f
                else -> if (isDark) 0.84f else 0.90f
            }

            drawRoundRect(
                color = cardBg.copy(alpha = bgAlpha),
                topLeft = chosen.topLeft,
                size = Size(chosen.width, chosen.height),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
            drawRoundRect(
                color = if (isHero) accentColor.copy(alpha = 0.65f) else cardBorder.copy(alpha = 0.65f * textAlpha),
                topLeft = chosen.topLeft,
                size = Size(chosen.width, chosen.height),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                style = Stroke(width = if (isHero) 1.dp.toPx() else 0.6.dp.toPx()),
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(chosen.left + padH, chosen.top + padV),
            )
        }

        // 6. Collision-free Semantic Similarity % Badges along curved edges
        if (edgePctBadges.isNotEmpty()) {
            val pctStyle = TextStyle(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
            val padH = 4.5.dp.toPx()
            val padV = 1.5.dp.toPx()
            val minEdgeLen = 40.dp.toPx()
            val endpointClearPx = 18.dp.toPx()

            fun bezierPoint(p1: Offset, ctrl: Offset, p2: Offset, t: Float): Offset {
                val u = 1f - t
                return Offset(
                    x = u * u * p1.x + 2f * u * t * ctrl.x + t * t * p2.x,
                    y = u * u * p1.y + 2f * u * t * ctrl.y + t * t * p2.y,
                )
            }

            for (cand in edgePctBadges) {
                val len = hypot(cand.p2.x - cand.p1.x, cand.p2.y - cand.p1.y)
                if (len < minEdgeLen) continue
                val pctText = "${(cand.weight * 100f).roundToInt()}%"
                val measured = textMeasurer.measure(pctText, style = pctStyle.copy(color = cand.tint))
                val bw = measured.size.width + padH * 2
                val bh = measured.size.height + padV * 2

                val sampleTs = listOf(0.50f, 0.38f, 0.62f, 0.30f, 0.70f)
                val chosenRect = sampleTs.firstNotNullOfOrNull { t ->
                    val pt = bezierPoint(cand.p1, cand.ctrl, cand.p2, t)
                    val rect = Rect(pt.x - bw * 0.5f, pt.y - bh * 0.5f, pt.x + bw * 0.5f, pt.y + bh * 0.5f)
                    val tooCloseToEnd = hypot(pt.x - cand.p1.x, pt.y - cand.p1.y) < endpointClearPx ||
                        hypot(pt.x - cand.p2.x, pt.y - cand.p2.y) < endpointClearPx
                    val overlapsText = placedLabelRects.any { it.overlaps(rect.inflate(3.dp.toPx())) }
                    if (!tooCloseToEnd && !overlapsText) rect else null
                } ?: continue

                placedLabelRects += chosenRect
                drawRoundRect(
                    color = cardBg.copy(alpha = 0.95f),
                    topLeft = chosenRect.topLeft,
                    size = Size(bw, bh),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawRoundRect(
                    color = cand.tint.copy(alpha = 0.45f),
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

private fun findHitNodeV2(
    pos: Offset,
    nodes: List<NotesMapNode>,
    vp: ViewportTransform,
    hitPadPx: Float,
): NotesMapNode? {
    var bestNode: NotesMapNode? = null
    var bestDist = Float.MAX_VALUE
    for (i in nodes.indices.reversed()) {
        val node = nodes[i]
        val screen = vp.toScreen(node.x, node.y)
        val dist = hypot(pos.x - screen.x, pos.y - screen.y)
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
private fun InspectorPanelBody(
    node: NotesMapNode,
    neighbors: List<Pair<NotesMapNode, Float>>,
    activeSearchQuery: String,
    isLocalCenteredHere: Boolean,
    defaultAccent: AccentColor,
    labels: NotesMapLabels,
    onDismiss: () -> Unit,
    onConceptClick: (String) -> Unit,
    onSelectNeighbor: (String) -> Unit,
    onOpenNote: () -> Unit,
    onToggleLocal: () -> Unit,
) {
    val dotColor = node.containerColor?.let(::containerSwatchOf) ?: accentColorOf(node.spaceAccentColor ?: defaultAccent)
    var chunksExpanded by remember(node.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Header with note icon badge + title + close
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(dotColor.copy(alpha = 0.14f))
                    .border(0.75.dp, dotColor.copy(alpha = 0.35f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = noteIconVector(node.icon),
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = dotColor,
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = node.title,
                        style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                        maxLines = 2,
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
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = labels.closeA11y }
                    .clickable(role = Role.Button, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = Notee.colors.textMuted,
                )
            }
        }

        // Status chips row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    .padding(horizontal = 8.dp, vertical = 3.5.dp),
            ) {
                Text(
                    text = statusText,
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                )
            }
            Text(
                text = labels.inspectorLinksStat(node.explicitLinkCount, node.semanticNeighborCount),
                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                maxLines = 1,
            )
        }

        // 2. Primary actions right under header
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                modifier = Modifier.weight(1f).height(32.dp),
            ) {
                Text(
                    text = labels.inspectorOpenNote,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isLocalCenteredHere) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg)
                    .border(
                        width = 0.75.dp,
                        color = if (isLocalCenteredHere) Notee.colors.accent.copy(alpha = 0.45f) else Notee.colors.border,
                        shape = RoundedCornerShape(8.dp),
                    )
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onToggleLocal)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isLocalCenteredHere) labels.inspectorShowAll else labels.inspectorCenterLocal,
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isLocalCenteredHere) Notee.colors.accent else Notee.colors.text,
                    ),
                )
            }
        }

        // 3. Concepts clés
        if (node.concepts.isNotEmpty()) {
            HorizontalDivider(color = Notee.colors.divider)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = labels.inspectorConceptsTitle,
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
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
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "#$concept",
                                style = NoteeStyle().copy(
                                    fontSize = 11.sp,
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

        // 4. Closest Semantic Neighbors with proportional similarity bars
        if (neighbors.isNotEmpty()) {
            HorizontalDivider(color = Notee.colors.divider)
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    text = labels.inspectorNeighborsTitle,
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                )
                for ((nbr, sim) in neighbors) {
                    val nbrColor = nbr.containerColor?.let(::containerSwatchOf)
                        ?: accentColorOf(nbr.spaceAccentColor ?: defaultAccent)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(Notee.colors.insetBgSoft)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button) { onSelectNeighbor(nbr.id) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = noteIconVector(nbr.icon),
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = nbrColor,
                            )
                            Text(
                                text = nbr.title,
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${(sim * 100f).roundToInt()}%",
                                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = nbrColor),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Notee.colors.insetBg),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(sim.coerceIn(0.05f, 1f))
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(nbrColor),
                            )
                        }
                    }
                }
            }
        }

        // 5. High-density 64-bar 256D Vector Spectrum
        if (node.vectorFingerprint.isNotEmpty()) {
            HorizontalDivider(color = Notee.colors.divider)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = labels.inspectorVectorLabel,
                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                    )
                    Text(
                        text = "256D · int8",
                        style = NoteeStyle().copy(fontSize = 10.sp, color = Notee.colors.textHint),
                    )
                }
                VectorSpectrumBar(
                    values = node.vectorFingerprint,
                    accent = dotColor,
                )
            }
        }

        // 6. Indexed Chunks
        if (node.chunks.isNotEmpty()) {
            HorizontalDivider(color = Notee.colors.divider)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = labels.inspectorChunksTitle(node.chunks.size),
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                )
                val shownChunks = if (chunksExpanded) node.chunks else node.chunks.take(2)
                for (chunk in shownChunks) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(Notee.colors.insetBgSoft)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        chunk.lineNumber?.let { ln ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Notee.colors.insetBg)
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = "L$ln",
                                    style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                                )
                            }
                        }
                        Text(
                            text = chunk.snippet.ifBlank { chunk.modality.wire },
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textFaded),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (!chunksExpanded && node.chunks.size > 2) {
                    Text(
                        text = labels.inspectorChunksMore(node.chunks.size - 2),
                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button) { chunksExpanded = true }
                            .padding(top = 1.dp),
                    )
                }
            }
        } else if (!node.snippet.isNullOrBlank()) {
            HorizontalDivider(color = Notee.colors.divider)
            Text(
                text = node.snippet,
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VectorSpectrumBar(
    values: List<Float>,
    accent: Color,
) {
    val trackColor = Notee.colors.insetBg
    val axisColor = Notee.colors.border
    val mutedBar = Notee.colors.textMuted.copy(alpha = 0.55f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(trackColor)
            .border(0.5.dp, axisColor.copy(alpha = 0.7f), RoundedCornerShape(7.dp)),
    ) {
        val midY = size.height * 0.5f
        drawLine(
            color = axisColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 0.6.dp.toPx(),
        )
        if (values.isEmpty()) return@Canvas
        val padX = 5.dp.toPx()
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val step = usableW / values.size.toFloat()
        val barW = (step * 0.58f).coerceIn(1.1f, 3.dp.toPx())
        val maxHalfH = (size.height * 0.5f) - 2.5.dp.toPx()

        for (i in values.indices) {
            val v = values[i].coerceIn(-1f, 1f)
            val bh = (abs(v) * maxHalfH).coerceAtLeast(1.2f)
            val x = padX + i * step + (step - barW) * 0.5f
            val top = if (v >= 0f) midY - bh else midY
            val barColor = if (v >= 0f) accent else mutedBar
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, top),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW * 0.35f, barW * 0.35f),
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
