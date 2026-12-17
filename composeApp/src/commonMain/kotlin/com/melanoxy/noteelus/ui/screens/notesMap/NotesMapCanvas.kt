package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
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
import androidx.compose.ui.text.font.FontFamily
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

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
    val similarityThreshold: Float = 0.62f,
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
    rightReservedPx: Float,
    topReservedPx: Float,
    bottomReservedPx: Float,
    bounds: GraphBounds,
    zoom: Float,
    panOffset: Offset,
): ViewportTransform {
    val usableW = (width - rightReservedPx).coerceAtLeast(160f)
    val usableH = (height - topReservedPx - bottomReservedPx).coerceAtLeast(160f)
    val minDim = min(usableW * 0.84f, usableH * 0.86f).coerceAtLeast(120f)
    val scale = (minDim * 0.5f / bounds.halfSpan) * zoom
    val centerScreenX = usableW * 0.5f
    val centerScreenY = topReservedPx + usableH * 0.5f
    val origin = Offset(
        x = centerScreenX + panOffset.x - bounds.centerX * scale,
        y = centerScreenY + panOffset.y - bounds.centerY * scale,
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
    val inspectorNode = selectedNodeId?.let { nodeById[it] }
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
    val textHint = Notee.colors.textHint
    val borderColor = Notee.colors.border
    val glassBg = cardBg.copy(alpha = if (isDark) 0.86f else 0.90f)
    val glassBorder = if (isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f)
    val textMeasurer = rememberTextMeasurer()
    val shaderKit = remember { NotesMapShaderKit() }

    val graphBounds = remember(displayedGraph.nodes, isLocalRadar) { computeGraphBounds(displayedGraph.nodes, isLocalRadar) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(windowBg),
    ) {
        val useFloatingRightSheet = maxWidth >= 780.dp
        val stackFiltersAboveInspector = useFloatingRightSheet && maxHeight >= 440.dp
        val isCompactWidth = maxWidth < 720.dp
        val hasInspector = inspectorNode != null
        val animatedRightReservedDp by animateFloatAsState(
            targetValue = if (useFloatingRightSheet && hasInspector) 334f else 0f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        )
        val zoomEndPadding by animateDpAsState(if (useFloatingRightSheet && hasInspector) 340.dp else 16.dp)

        // ---- 1. Full-Bleed Atmospheric Constellation Canvas ----
        if (displayedGraph.nodes.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = labels.emptyTitle,
                    style = NoteeStyle().copy(fontSize = 14.sp, color = textMuted),
                )
            }
        } else {
            AtmosphericConstellationCanvas(
                graph = displayedGraph,
                bounds = graphBounds,
                isLocalRadar = isLocalRadar,
                localCenterId = localCenterId,
                openNodeId = activeOpenNodeId,
                selectedNodeId = selectedNodeId,
                hoveredNodeId = hoveredNodeId,
                focusedNeighborhood = adjacencyOfFocused,
                searchMatchingIds = searchMatchingIds,
                hasActiveSearch = foldedQuery.isNotBlank(),
                similarityThreshold = filterState.similarityThreshold,
                rightReservedDp = animatedRightReservedDp,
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
                textHint = textHint,
                gridDotColor = borderColor.copy(alpha = if (isDark) 0.13f else 0.22f),
                defaultAccent = defaultAccent,
                textMeasurer = textMeasurer,
                shaderKit = shaderKit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // ---- 2. Floating Top Overlay Bar ----
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
                // Left glass capsule: Title + Coverage indicator
                Surface(
                    modifier = Modifier.shadow(6.dp, RoundedCornerShape(11.dp), clip = false),
                    shape = RoundedCornerShape(11.dp),
                    color = glassBg,
                    border = BorderStroke(0.6.dp, glassBorder),
                ) {
                    Row(
                        modifier = Modifier.height(34.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = labels.title,
                            style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = textColor),
                            maxLines = 1,
                        )
                        Box(Modifier.width(1.dp).height(14.dp).background(glassBorder))
                        CoverageInlineTrigger(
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
                }

                // Center floating segmented pill (desktop/tablet)
                if (!isCompactWidth) {
                    GlassSegmentedControl(
                        mode = filterState.viewMode,
                        localEnabled = localCenterId != null,
                        globalLabel = labels.modeGlobal,
                        localLabel = labels.modeLocal,
                        glassBg = glassBg,
                        glassBorder = glassBorder,
                        onSelect = { nextMode ->
                            zoom = 1f
                            panOffset = Offset.Zero
                            onFilterChange(filterState.copy(viewMode = nextMode))
                        },
                    )
                }

                // Right unified floating toolbar capsule
                Surface(
                    modifier = Modifier.shadow(6.dp, RoundedCornerShape(11.dp), clip = false),
                    shape = RoundedCornerShape(11.dp),
                    color = glassBg,
                    border = BorderStroke(0.6.dp, glassBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 10.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isCompactWidth) {
                            GlassSegmentedCompactInline(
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
                            Box(Modifier.width(1.dp).height(14.dp).background(glassBorder))
                        }

                        BorderlessSearchInput(
                            value = filterState.searchQuery,
                            placeholder = labels.searchHint,
                            clearA11y = labels.clearSearchA11y,
                            onValueChange = { onFilterChange(filterState.copy(searchQuery = it)) },
                            widthDp = if (isCompactWidth) 110 else 148,
                        )

                        Box(Modifier.width(1.dp).height(14.dp).background(glassBorder))

                        Box {
                            val selectedSpace = spaces.firstOrNull { it.id == filterState.selectedSpaceId }
                            val chipDot = selectedSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) }
                            InlineCapsuleAction(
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

                        InlineCapsuleAction(
                            label = labels.filtersButton,
                            dotColor = if (filterState.hasNonDefaultDisplayFilters()) accentColor else null,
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

                        Box(Modifier.width(1.dp).height(14.dp).background(glassBorder))

                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = labels.closeA11y }
                                .clickable(role = Role.Button, onClick = onClose),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = NoteeIconPack.X,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = textMuted,
                            )
                        }
                    }
                }
        }

        // ---- 3. Quiet Borderless Legend (Bottom-Left) ----
        if (useFloatingRightSheet || inspectorNode == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 18.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LegendItemDot(color = accentColor, filled = true, label = labels.legendIndexed)
                LegendItemDot(color = textMuted.copy(alpha = 0.7f), filled = false, label = labels.legendUnindexed)
                LegendItemLine(color = textMuted.copy(alpha = 0.7f), dashed = false, label = labels.legendSemantic)
                LegendItemLine(color = linkColor, dashed = false, label = labels.legendExplicit)
            }
        }

        // ---- 4. Slim Floating Glass Zoom Capsule ----
        if (useFloatingRightSheet || inspectorNode == null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = glassBg,
                border = BorderStroke(0.6.dp, glassBorder),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = zoomEndPadding, bottom = 14.dp)
                    .shadow(6.dp, RoundedCornerShape(10.dp), clip = false),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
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

        // ---- 5. Non-Blocking Onboarding Banner ----
        if (graph.coverage.indexedNotes == 0 && graph.coverage.totalAccessibleNotes > 0 && !semanticSnapshot.indexProgress.isIndexing) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 48.dp)
                    .widthIn(max = 520.dp)
                    .shadow(8.dp, RoundedCornerShape(12.dp), clip = false),
                shape = RoundedCornerShape(12.dp),
                color = glassBg,
                border = BorderStroke(0.6.dp, accentColor.copy(alpha = 0.35f)),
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

        // ---- 6. Floating Detached Frosted Inspector Sheet (stacked below Filters on desktop/tablet) ----
        val renderInspectorCard: @Composable (Modifier) -> Unit = { surfaceModifier ->
            inspectorNode?.let { node ->
                val neighborItems = rememberNeighborsOf(displayedGraph, nodeById, node.id)
                Surface(
                    modifier = surfaceModifier.shadow(14.dp, RoundedCornerShape(16.dp), clip = false),
                    shape = RoundedCornerShape(16.dp),
                    color = glassBg,
                    border = BorderStroke(0.6.dp, glassBorder),
                ) {
                    EditorialInspectorBody(
                        node = node,
                        neighbors = neighborItems,
                        activeSearchQuery = filterState.searchQuery,
                        isLocalCenteredHere = isLocalRadar && localCenterId == node.id,
                        defaultAccent = defaultAccent,
                        labels = labels,
                        shaderKit = shaderKit,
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

        if (stackFiltersAboveInspector) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 58.dp, end = 14.dp, bottom = 14.dp)
                    .width(314.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End,
            ) {
                if (filterState.showFiltersPopover) {
                    FiltersPopoverCard(
                        filterState = filterState,
                        labels = labels,
                        glassBorder = glassBorder,
                        onFilterChange = onFilterChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                AnimatedVisibility(
                    visible = inspectorNode != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = if (inspectorNode != null) Modifier.weight(1f) else Modifier,
                ) {
                    renderInspectorCard(Modifier.fillMaxWidth().fillMaxHeight())
                }
            }
        } else {
            AnimatedVisibility(
                visible = inspectorNode != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = if (useFloatingRightSheet) {
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 58.dp, end = 14.dp, bottom = 14.dp)
                } else {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                },
            ) {
                renderInspectorCard(
                    if (useFloatingRightSheet) {
                        Modifier.width(314.dp).fillMaxHeight()
                    } else {
                        Modifier.fillMaxWidth().heightIn(max = 360.dp)
                    },
                )
            }
        }

        // ---- 7. Top-Most Floating Popovers (always rendered above Inspector) ----
        if (filterState.showDiagnosticsPopover || (filterState.showFiltersPopover && !stackFiltersAboveInspector)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = 54.dp, start = 16.dp, end = 16.dp),
            ) {
                if (filterState.showDiagnosticsPopover) {
                    DiagnosticsPopoverCard(
                        coverage = graph.coverage,
                        snapshot = semanticSnapshot,
                        labels = labels,
                        glassBorder = glassBorder,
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
                if (filterState.showFiltersPopover && !stackFiltersAboveInspector) {
                    FiltersPopoverCard(
                        filterState = filterState,
                        labels = labels,
                        glassBorder = glassBorder,
                        onFilterChange = onFilterChange,
                        modifier = Modifier.align(Alignment.TopEnd),
                    )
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

private class NotesMapStarPhysics(initialSelectedId: String?) {
    var lastPointerPos: Offset? = null
    var heroScreenPos: Offset? = null
    var lastSelectedForSpin: String? = initialSelectedId
}

private class NotesMapAtmoCache {
    var bitmap: ImageBitmap? = null
    val drawScope = CanvasDrawScope()
    var lastKey: Any? = null
}

private data class EdgePctCandidate(
    val p1: Offset,
    val ctrl: Offset,
    val p2: Offset,
    val weight: Float,
    val tint: Color,
)

private fun nodeBaseColorOf(node: NotesMapNode, defaultAccent: AccentColor): Color =
    node.containerColor?.let(::containerSwatchOf) ?: accentColorOf(node.spaceAccentColor ?: defaultAccent)

private fun nodeRadiusPxOf(
    node: NotesMapNode,
    densityPx: Float,
    isLocalRadar: Boolean,
    localCenterId: String?,
    isHero: Boolean = false,
): Float {
    if (isHero) {
        return if (isLocalRadar && node.id == localCenterId) 22.5f * densityPx else 18.5f * densityPx
    }
    if (node.kind != NotesMapNodeKind.NOTE) return 6.2f * densityPx
    if (!node.isIndexed) return 5.2f * densityPx
    val degree = (node.explicitLinkCount + node.semanticNeighborCount).coerceAtMost(8)
    return (6.8f + degree * 0.48f) * densityPx
}

private fun evalQuadBezierPoint(a: Offset, c: Offset, b: Offset, t: Float): Offset {
    val u = 1f - t
    return Offset(
        x = u * u * a.x + 2f * u * t * c.x + t * t * b.x,
        y = u * u * a.y + 2f * u * t * c.y + t * t * b.y,
    )
}

@Composable
private fun AtmosphericConstellationCanvas(
    graph: NotesMapGraph,
    bounds: GraphBounds,
    isLocalRadar: Boolean,
    localCenterId: String?,
    openNodeId: String?,
    selectedNodeId: String?,
    hoveredNodeId: String?,
    focusedNeighborhood: Set<String>,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    similarityThreshold: Float,
    rightReservedDp: Float,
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
    textHint: Color,
    gridDotColor: Color,
    defaultAccent: AccentColor,
    textMeasurer: TextMeasurer,
    shaderKit: NotesMapShaderKit,
    modifier: Modifier = Modifier,
) {
    val nodeById = remember(graph.nodes) { graph.nodes.associateBy { it.id } }
    val focusedId = hoveredNodeId ?: selectedNodeId ?: if (isLocalRadar) localCenterId else null
    val latestNodes by rememberUpdatedState(graph.nodes)
    val latestBounds by rememberUpdatedState(bounds)
    val latestRightReservedDp by rememberUpdatedState(rightReservedDp)
    val latestZoom by rememberUpdatedState(zoom)
    val latestPanOffset by rememberUpdatedState(panOffset)
    val latestOnZoomPan by rememberUpdatedState(onZoomPan)
    val latestOnHoverNode by rememberUpdatedState(onHoverNode)
    val latestOnTapNode by rememberUpdatedState(onTapNode)
    val latestOnDoubleTapNode by rememberUpdatedState(onDoubleTapNode)
    val scope = rememberCoroutineScope()

    // Interactive pointer & Compose spring-damped 3D Gemini star physics (0% GPU at rest, 120 FPS on interaction)
    var pointerPos by remember { mutableStateOf<Offset?>(null) }
    val starYawAnim = remember { Animatable(0.24f) }
    val starPitchAnim = remember { Animatable(-0.18f) }
    val starSpinAnim = remember { Animatable(0f) }
    val energyPhaseAnim = remember { Animatable(0f) }
    val physics = remember { NotesMapStarPhysics(selectedNodeId) }

    LaunchedEffect(selectedNodeId, hoveredNodeId, isLocalRadar) {
        val isNewSelection = selectedNodeId != null && selectedNodeId != physics.lastSelectedForSpin
        if (isNewSelection) {
            launch {
                starYawAnim.animateTo(
                    targetValue = 0.24f,
                    animationSpec = spring(dampingRatio = 0.40f, stiffness = 135f),
                    initialVelocity = 9.0f,
                )
            }
            launch {
                starPitchAnim.animateTo(
                    targetValue = -0.18f,
                    animationSpec = spring(dampingRatio = 0.46f, stiffness = 150f),
                    initialVelocity = -2.6f,
                )
            }
            launch {
                starSpinAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.46f, stiffness = 120f),
                    initialVelocity = 2.4f,
                )
            }
        }
        physics.lastSelectedForSpin = selectedNodeId
        if (isNewSelection || hoveredNodeId != null) {
            launch {
                energyPhaseAnim.animateTo(
                    targetValue = energyPhaseAnim.value + 1.0f,
                    animationSpec = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                )
            }
        }
    }

    val animTimeSec = energyPhaseAnim.value * 3.2f
    val starYaw = starYawAnim.value
    val starPitch = starPitchAnim.value
    val starSpin = starSpinAnim.value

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

    val attachmentDash = remember { PathEffect.dashPathEffect(floatArrayOf(2.5f, 3.5f), 0f) }
    val radarRingDash = remember { PathEffect.dashPathEffect(floatArrayOf(3f, 5f), 0f) }
    val atmoCache = remember { NotesMapAtmoCache() }

    Box(modifier = modifier.clipToBounds()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val currentZoom = latestZoom
                        val currentPan = latestPanOffset
                        val vp = viewportOf(
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            rightReservedPx = latestRightReservedDp * density,
                            topReservedPx = 56f * density,
                            bottomReservedPx = 42f * density,
                            bounds = latestBounds,
                            zoom = currentZoom,
                            panOffset = currentPan,
                        )
                        val newZoom = (currentZoom * gestureZoom).coerceIn(0.35f, 4.0f)
                        val ratio = if (currentZoom > 0f) newZoom / currentZoom else 1f
                        val nextPan = currentPan + pan + (centroid - vp.originScreen) * (1f - ratio)
                        latestOnZoomPan(newZoom, nextPan)
                    }
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Scroll -> {
                                    val change = event.changes.firstOrNull() ?: continue
                                    val dy = change.scrollDelta.y
                                    if (dy != 0f) {
                                        val currentZoom = latestZoom
                                        val currentPan = latestPanOffset
                                        val factor = exp(-dy * 0.12f).coerceIn(0.75f, 1.35f)
                                        val newZoom = (currentZoom * factor).coerceIn(0.35f, 4.0f)
                                        val ratio = newZoom / currentZoom
                                        val vp = viewportOf(
                                            width = size.width.toFloat(),
                                            height = size.height.toFloat(),
                                            rightReservedPx = latestRightReservedDp * density,
                                            topReservedPx = 56f * density,
                                            bottomReservedPx = 42f * density,
                                            bounds = latestBounds,
                                            zoom = currentZoom,
                                            panOffset = currentPan,
                                        )
                                        val cursor = change.position
                                        val nextPan = currentPan + (cursor - vp.originScreen) * (1f - ratio)
                                        latestOnZoomPan(newZoom, nextPan)
                                    }
                                }
                                PointerEventType.Move -> {
                                    val pos = event.changes.firstOrNull()?.position
                                    if (pos != null) {
                                        val prev = physics.lastPointerPos
                                        val heroPos = physics.heroScreenPos
                                        if (heroPos != null) {
                                            val dx = pos.x - heroPos.x
                                            val dy = pos.y - heroPos.y
                                            val distToHero = hypot(dx, dy)
                                            if (distToHero < 200f * density) {
                                                val influence = (1f - distToHero / (200f * density)).coerceIn(0f, 1f)
                                                val pull = influence * influence
                                                val targetYaw = 0.24f + (dx / (110f * density)).coerceIn(-0.85f, 0.85f) * pull * 0.92f
                                                val targetPitch = -0.18f + (-dy / (110f * density)).coerceIn(-0.85f, 0.85f) * pull * 0.82f
                                                val dvx = if (prev != null) (pos.x - prev.x) / density else 0f
                                                val dvy = if (prev != null) (pos.y - prev.y) / density else 0f
                                                val closeFactor = (1f - distToHero / (78f * density)).coerceIn(0f, 1f)
                                                val yawImpulse = (dvx * 0.36f * closeFactor).coerceIn(-11f, 11f)
                                                val pitchImpulse = (-dvy * 0.30f * closeFactor).coerceIn(-9f, 9f)
                                                val spinImpulse = ((dvx - dvy) * 0.08f * closeFactor).coerceIn(-6f, 6f)
                                                scope.launch {
                                                    starYawAnim.animateTo(
                                                        targetValue = targetYaw,
                                                        animationSpec = spring(dampingRatio = 0.44f, stiffness = 150f),
                                                        initialVelocity = starYawAnim.velocity + yawImpulse,
                                                    )
                                                }
                                                scope.launch {
                                                    starPitchAnim.animateTo(
                                                        targetValue = targetPitch,
                                                        animationSpec = spring(dampingRatio = 0.46f, stiffness = 150f),
                                                        initialVelocity = starPitchAnim.velocity + pitchImpulse,
                                                    )
                                                }
                                                if (abs(spinImpulse) > 0.2f) {
                                                    scope.launch {
                                                        starSpinAnim.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(dampingRatio = 0.48f, stiffness = 120f),
                                                            initialVelocity = starSpinAnim.velocity + spinImpulse,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        physics.lastPointerPos = pos
                                        pointerPos = pos
                                        val vp = viewportOf(
                                            width = size.width.toFloat(),
                                            height = size.height.toFloat(),
                                            rightReservedPx = latestRightReservedDp * density,
                                            topReservedPx = 56f * density,
                                            bottomReservedPx = 42f * density,
                                            bounds = latestBounds,
                                            zoom = latestZoom,
                                            panOffset = latestPanOffset,
                                        )
                                        val hit = findHitNodeV3(pos, latestNodes, vp, hitPadPx = 16f * density)
                                        latestOnHoverNode(hit?.id)
                                    }
                                }
                                PointerEventType.Exit -> {
                                    pointerPos = null
                                    physics.lastPointerPos = null
                                    latestOnHoverNode(null)
                                    scope.launch {
                                        starYawAnim.animateTo(0.24f, spring(dampingRatio = 0.55f, stiffness = 120f))
                                    }
                                    scope.launch {
                                        starPitchAnim.animateTo(-0.18f, spring(dampingRatio = 0.55f, stiffness = 120f))
                                    }
                                }
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    var lastTapNode: NotesMapNode? = null
                    var lastTapPos = Offset.Zero
                    var lastTapMark: kotlin.time.TimeMark? = null
                    detectTapGestures(
                        onTap = { pos ->
                            val vp = viewportOf(
                                width = size.width.toFloat(),
                                height = size.height.toFloat(),
                                rightReservedPx = latestRightReservedDp * density,
                                topReservedPx = 56f * density,
                                bottomReservedPx = 42f * density,
                                bounds = latestBounds,
                                zoom = latestZoom,
                                panOffset = latestPanOffset,
                            )
                            val hit = findHitNodeV3(pos, latestNodes, vp, hitPadPx = 14f * density)
                            val prevNode = lastTapNode
                            val prevMark = lastTapMark
                            val isRapidSecondTap = prevNode != null &&
                                prevMark != null &&
                                prevMark.elapsedNow().inWholeMilliseconds <= 380L &&
                                (hit?.id == prevNode.id || hypot(pos.x - lastTapPos.x, pos.y - lastTapPos.y) <= 18f * density)
                            if (isRapidSecondTap) {
                                lastTapNode = null
                                lastTapMark = null
                                latestOnDoubleTapNode(prevNode)
                            } else {
                                lastTapNode = hit
                                lastTapPos = pos
                                lastTapMark = if (hit != null) kotlin.time.TimeSource.Monotonic.markNow() else null
                                latestOnTapNode(hit?.id)
                            }
                        },
                    )
                }
                .then(if (hoveredNodeId != null) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
        ) {
            val w = size.width
            val h = size.height
            val rightInsetPx = rightReservedDp * density
            val vp = viewportOf(
                width = w,
                height = h,
                rightReservedPx = rightInsetPx,
                topReservedPx = 56f * density,
                bottomReservedPx = 42f * density,
                bounds = bounds,
                zoom = zoom,
                panOffset = panOffset,
            )
            val activeHeroNode = focusedId?.let { nodeById[it] }
            physics.heroScreenPos = activeHeroNode?.let { vp.toScreen(it.x, it.y) }
            val heroAtmoColor = activeHeroNode?.let { nodeBaseColorOf(it, defaultAccent) } ?: accentColor
            val radarCenterPx = vp.toScreen(0f, 0f)

            drawCachedAtmosphere(
                atmoCache = atmoCache,
                shaderKit = shaderKit,
                graph = graph,
                nodeById = nodeById,
                vp = vp,
                zoom = zoom,
                panOffset = panOffset,
                rightInsetPx = rightInsetPx,
                pointerPos = pointerPos,
                isDark = isDark,
                isLocalRadar = isLocalRadar,
                radarCenterPx = radarCenterPx,
                windowBg = windowBg,
                heroAtmoColor = heroAtmoColor,
                defaultAccent = defaultAccent,
            )
            drawMicroDotMatrix(
                vp = vp,
                zoom = zoom,
                pointerPos = pointerPos,
                gridDotColor = gridDotColor,
                accentColor = accentColor,
                isDark = isDark,
            )
            if (isLocalRadar) {
                drawLocalRadarRings(
                    radarCenter = radarCenterPx,
                    vpScale = vp.scale,
                    heroTint = heroAtmoColor,
                    textMuted = textMuted,
                    textHint = textHint,
                    isDark = isDark,
                    radarRingDash = radarRingDash,
                    textMeasurer = textMeasurer,
                )
            }
            val placedLabelRects = ArrayList<Rect>(64)
            if (!isLocalRadar && graph.clusters.isNotEmpty()) {
                drawClusterTopicHeaders(
                    graph = graph,
                    nodeById = nodeById,
                    vp = vp,
                    rightInsetPx = rightInsetPx,
                    defaultAccent = defaultAccent,
                    isDark = isDark,
                    textMeasurer = textMeasurer,
                    placedLabelRects = placedLabelRects,
                )
            }
            val edgePctBadges = drawOpticalFilaments(
                graph = graph,
                nodeById = nodeById,
                vp = vp,
                isLocalRadar = isLocalRadar,
                localCenterId = localCenterId,
                focusedId = focusedId,
                searchMatchingIds = searchMatchingIds,
                hasActiveSearch = hasActiveSearch,
                similarityThreshold = similarityThreshold,
                animTimeSec = animTimeSec,
                isDark = isDark,
                accentColor = accentColor,
                linkColor = linkColor,
                textMuted = textMuted,
                defaultAccent = defaultAccent,
                attachmentDash = attachmentDash,
            )
            drawConstellationNodes(
                graph = graph,
                vp = vp,
                isLocalRadar = isLocalRadar,
                localCenterId = localCenterId,
                openNodeId = openNodeId,
                selectedNodeId = selectedNodeId,
                hoveredNodeId = hoveredNodeId,
                focusedId = focusedId,
                focusedNeighborhood = focusedNeighborhood,
                searchMatchingIds = searchMatchingIds,
                hasActiveSearch = hasActiveSearch,
                pointerPos = pointerPos,
                animTimeSec = animTimeSec,
                starYaw = starYaw,
                starPitch = starPitch,
                starSpin = starSpin,
                isDark = isDark,
                windowBg = windowBg,
                accentColor = accentColor,
                defaultAccent = defaultAccent,
                shaderKit = shaderKit,
            )
            val maxLabelX = (w - rightInsetPx - 8.dp.toPx()).coerceAtLeast(100f)
            drawEditorialNodeLabels(
                labelOrder = labelOrder,
                vp = vp,
                isLocalRadar = isLocalRadar,
                localCenterId = localCenterId,
                openNodeId = openNodeId,
                selectedNodeId = selectedNodeId,
                hoveredNodeId = hoveredNodeId,
                focusedId = focusedId,
                focusedNeighborhood = focusedNeighborhood,
                searchMatchingIds = searchMatchingIds,
                hasActiveSearch = hasActiveSearch,
                zoom = zoom,
                maxLabelX = maxLabelX,
                isDark = isDark,
                windowBg = windowBg,
                cardBg = cardBg,
                textColor = textColor,
                textMuted = textMuted,
                defaultAccent = defaultAccent,
                textMeasurer = textMeasurer,
                placedLabelRects = placedLabelRects,
            )
            if (edgePctBadges.isNotEmpty()) {
                drawEdgeSimilarityBadges(
                    edgePctBadges = edgePctBadges,
                    maxLabelX = maxLabelX,
                    isDark = isDark,
                    cardBg = cardBg,
                    textMeasurer = textMeasurer,
                    placedLabelRects = placedLabelRects,
                )
            }
        }
    }
}

private fun DrawScope.drawCachedAtmosphere(
    atmoCache: NotesMapAtmoCache,
    shaderKit: NotesMapShaderKit,
    graph: NotesMapGraph,
    nodeById: Map<String, NotesMapNode>,
    vp: ViewportTransform,
    zoom: Float,
    panOffset: Offset,
    rightInsetPx: Float,
    pointerPos: Offset?,
    isDark: Boolean,
    isLocalRadar: Boolean,
    radarCenterPx: Offset,
    windowBg: Color,
    heroAtmoColor: Color,
    defaultAccent: AccentColor,
) {
    val w = size.width
    val h = size.height
    if (!shaderKit.isAvailable || w < 4f || h < 4f) return

    val ptrQuantized = pointerPos?.let { Offset((it.x / 6f).roundToInt() * 6f, (it.y / 6f).roundToInt() * 6f) }
    val atmoKey = listOf(
        w.roundToInt(),
        h.roundToInt(),
        isDark,
        isLocalRadar,
        windowBg.value,
        heroAtmoColor.value,
        (zoom * 100f).roundToInt(),
        (panOffset.x / 2f).roundToInt(),
        (panOffset.y / 2f).roundToInt(),
        rightInsetPx.roundToInt(),
        ptrQuantized,
        graph.clusters.size,
        graph.nodes.size,
    )
    val targetW = (w * 0.25f).roundToInt().coerceIn(96, 360)
    val targetH = (h * 0.25f).roundToInt().coerceIn(64, 240)
    val sx = targetW.toFloat() / w
    val sy = targetH.toFloat() / h
    val sAvg = (sx + sy) * 0.5f

    if (atmoCache.bitmap == null || atmoCache.bitmap?.width != targetW || atmoCache.bitmap?.height != targetH || atmoCache.lastKey != atmoKey) {
        val bmp = atmoCache.bitmap?.takeIf { it.width == targetW && it.height == targetH }
            ?: ImageBitmap(targetW, targetH).also { atmoCache.bitmap = it }
        val clusterUniforms = if (!isLocalRadar && graph.clusters.isNotEmpty()) {
            graph.clusters.take(5).map { cluster ->
                val cColor = cluster.containerColor?.let(::containerSwatchOf)
                    ?: accentColorOf(cluster.accentColor ?: defaultAccent)
                var sumX = 0f
                var sumY = 0f
                var count = 0
                for (memberId in cluster.nodeIds) {
                    val m = nodeById[memberId] ?: continue
                    val ms = vp.toScreen(m.x, m.y)
                    sumX += ms.x
                    sumY += ms.y
                    count++
                }
                val center = if (count > 0) Offset(sumX / count, sumY / count) else vp.toScreen(cluster.centerX, cluster.centerY)
                var maxR = 110f * density
                for (memberId in cluster.nodeIds) {
                    val m = nodeById[memberId] ?: continue
                    val ms = vp.toScreen(m.x, m.y)
                    val d = hypot(ms.x - center.x, ms.y - center.y) + 75f * density
                    if (d > maxR) maxR = d
                }
                ClusterShaderUniform(
                    center = Offset(center.x * sx, center.y * sy),
                    radiusPx = maxR.coerceIn(115f * density, 380f * density) * sAvg,
                    color = cColor,
                )
            }
        } else {
            emptyList()
        }
        val brush = shaderKit.atmosphereBrush(
            width = targetW.toFloat(),
            height = targetH.toFloat(),
            timeSec = 0.6f,
            pointer = ptrQuantized?.let { Offset(it.x * sx, it.y * sy) },
            isDark = isDark,
            isLocalRadar = isLocalRadar,
            radarCenter = Offset(radarCenterPx.x * sx, radarCenterPx.y * sy),
            radarRadius = 0.86f * vp.scale * sAvg,
            bgColor = windowBg,
            accentColor = heroAtmoColor,
            clusters = clusterUniforms,
        )
        if (brush != null) {
            atmoCache.drawScope.draw(
                density = this,
                layoutDirection = LayoutDirection.Ltr,
                canvas = ComposeCanvas(bmp),
                size = Size(targetW.toFloat(), targetH.toFloat()),
            ) {
                drawRect(brush = brush, size = Size(targetW.toFloat(), targetH.toFloat()))
            }
            atmoCache.lastKey = atmoKey
        }
    }
    atmoCache.bitmap?.let { bmp ->
        drawImage(
            image = bmp,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(w.roundToInt(), h.roundToInt()),
            filterQuality = FilterQuality.High,
        )
    }
}

private fun DrawScope.drawMicroDotMatrix(
    vp: ViewportTransform,
    zoom: Float,
    pointerPos: Offset?,
    gridDotColor: Color,
    accentColor: Color,
    isDark: Boolean,
) {
    val w = size.width
    val h = size.height
    val gridSpacing = (28f * density * zoom.coerceIn(0.75f, 1.35f)).coerceAtLeast(19f)
    val offsetX = ((vp.originScreen.x % gridSpacing) + gridSpacing) % gridSpacing
    val offsetY = ((vp.originScreen.y % gridSpacing) + gridSpacing) % gridSpacing
    val dotRadius = 0.7.dp.toPx()
    val ptrWakeR = 150f * density
    var gx = offsetX
    while (gx < w) {
        var gy = offsetY
        while (gy < h) {
            var dotColor = gridDotColor
            var rDot = dotRadius
            if (pointerPos != null) {
                val pd = hypot(gx - pointerPos.x, gy - pointerPos.y)
                if (pd < ptrWakeR) {
                    val lift = (1f - pd / ptrWakeR).let { it * it }
                    dotColor = lerp(gridDotColor, accentColor.copy(alpha = if (isDark) 0.55f else 0.48f), lift * 0.72f)
                    rDot = dotRadius * (1f + lift * 0.65f)
                }
            }
            drawCircle(color = dotColor, radius = rDot, center = Offset(gx, gy))
            gy += gridSpacing
        }
        gx += gridSpacing
    }
}

private fun DrawScope.drawLocalRadarRings(
    radarCenter: Offset,
    vpScale: Float,
    heroTint: Color,
    textMuted: Color,
    textHint: Color,
    isDark: Boolean,
    radarRingDash: PathEffect,
    textMeasurer: TextMeasurer,
) {
    val rings = listOf(0.30f to "85%", 0.56f to "70%", 0.82f to "55%")
    val tickStyle = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = textHint.copy(alpha = 0.82f))
    for ((idx, pair) in rings.withIndex()) {
        val (rWorld, label) = pair
        val rPx = rWorld * vpScale
        val ringAlpha = (if (isDark) 0.24f else 0.22f) - idx * 0.04f
        drawCircle(
            color = lerp(textMuted, heroTint, 0.35f).copy(alpha = ringAlpha),
            radius = rPx,
            center = radarCenter,
            style = Stroke(width = 0.85.dp.toPx(), pathEffect = radarRingDash),
        )
        val measured = textMeasurer.measure(label, style = tickStyle)
        val lx = radarCenter.x - measured.size.width * 0.5f
        val ly = radarCenter.y - rPx - measured.size.height - 2.dp.toPx()
        drawText(measured, topLeft = Offset(lx, ly))
    }
}

private fun DrawScope.drawClusterTopicHeaders(
    graph: NotesMapGraph,
    nodeById: Map<String, NotesMapNode>,
    vp: ViewportTransform,
    rightInsetPx: Float,
    defaultAccent: AccentColor,
    isDark: Boolean,
    textMeasurer: TextMeasurer,
    placedLabelRects: MutableList<Rect>,
) {
    val w = size.width
    val h = size.height
    val topicStyle = TextStyle(
        fontSize = 9.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.4.sp,
    )
    for (cluster in graph.clusters) {
        val cColor = cluster.containerColor?.let(::containerSwatchOf)
            ?: accentColorOf(cluster.accentColor ?: defaultAccent)
        var topMostY = Float.POSITIVE_INFINITY
        var avgX = 0f
        var memberCount = 0
        var hasVisibleMember = false

        for (memberId in cluster.nodeIds) {
            val m = nodeById[memberId] ?: continue
            val ms = vp.toScreen(m.x, m.y)
            avgX += ms.x
            memberCount++
            if (ms.y < topMostY) topMostY = ms.y
            if (ms.x in 0f..w && ms.y in 0f..h) hasVisibleMember = true
        }

        if (cluster.label.isNotBlank() && memberCount > 0 && hasVisibleMember) {
            val topicText = cluster.label.uppercase()
            val labelColor = cColor.copy(alpha = if (isDark) 0.78f else 0.85f)
            val measured = textMeasurer.measure(text = topicText, style = topicStyle.copy(color = labelColor))
            val dotGap = 6.dp.toPx()
            val dotD = 4.dp.toPx()
            val totalW = dotD + dotGap + measured.size.width
            val maxRight = (w - rightInsetPx - 12.dp.toPx()).coerceAtLeast(100f)
            val startX = ((avgX / memberCount.toFloat()) - totalW * 0.5f)
                .coerceIn(14.dp.toPx(), (maxRight - totalW).coerceAtLeast(14.dp.toPx()))
            val startY = (topMostY - 32.dp.toPx()).coerceAtLeast(60.dp.toPx())
            val tRect = Rect(startX, startY, startX + totalW, startY + measured.size.height)
            if (placedLabelRects.none { it.overlaps(tRect.inflate(6.dp.toPx())) }) {
                placedLabelRects += tRect
                drawCircle(
                    color = labelColor,
                    radius = dotD * 0.5f,
                    center = Offset(startX + dotD * 0.5f, startY + measured.size.height * 0.5f),
                )
                drawText(measured, topLeft = Offset(startX + dotD + dotGap, startY))
            }
        }
    }
}

private fun DrawScope.drawOpticalFilaments(
    graph: NotesMapGraph,
    nodeById: Map<String, NotesMapNode>,
    vp: ViewportTransform,
    isLocalRadar: Boolean,
    localCenterId: String?,
    focusedId: String?,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    similarityThreshold: Float,
    animTimeSec: Float,
    isDark: Boolean,
    accentColor: Color,
    linkColor: Color,
    textMuted: Color,
    defaultAccent: AccentColor,
    attachmentDash: PathEffect,
): List<EdgePctCandidate> {
    val activePercentageAnchorId = when {
        isLocalRadar -> localCenterId
        focusedId != null -> focusedId
        else -> null
    }
    val edgePctBadges = mutableListOf<EdgePctCandidate>()

    for ((edgeIndex, edge) in graph.edges.withIndex()) {
        val src = nodeById[edge.sourceId] ?: continue
        val dst = nodeById[edge.targetId] ?: continue
        val p1 = vp.toScreen(src.x, src.y)
        val p2 = vp.toScreen(dst.x, dst.y)
        val dx = p2.x - p1.x
        val dy = p2.y - p1.y
        val len = hypot(dx, dy)
        val sign = if (((edge.sourceId.hashCode() * 31 + edge.targetId.hashCode()) and 1) == 0) 1f else -1f
        val curveOffset = if (len > 1f) (len * 0.12f).coerceAtMost(34.dp.toPx()) * sign else 0f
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
            hasActiveSearch && !isSearchMatchedEdge -> 0.18f
            focusedId != null && !isFocusedEdge -> 0.34f
            else -> 1f
        }

        val c1 = nodeBaseColorOf(src, defaultAccent)
        val c2 = nodeBaseColorOf(dst, defaultAccent)
        val cMid = lerp(c1, c2, 0.5f)

        when (edge.kind) {
            NotesMapEdgeKind.EXPLICIT_LINK -> {
                val alpha = (if (isFocusedEdge) 0.94f else 0.50f) * dimAlphaFactor
                val strokeW = (if (isFocusedEdge) 1.9f else 1.15f).dp.toPx()
                if (isFocusedEdge) {
                    drawPath(
                        path = edgePath,
                        color = linkColor.copy(alpha = if (isDark) 0.28f else 0.18f),
                        style = Stroke(width = 6.2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                drawPath(
                    path = edgePath,
                    color = linkColor.copy(alpha = alpha),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
                if (isFocusedEdge) {
                    drawPath(
                        path = edgePath,
                        color = Color.White.copy(alpha = if (isDark) 0.45f else 0.55f),
                        style = Stroke(width = 0.65.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            NotesMapEdgeKind.SEMANTIC -> {
                val strength = ((edge.weight - similarityThreshold) / (1f - similarityThreshold).coerceAtLeast(0.05f))
                    .coerceIn(0f, 1f)
                val baseAlpha = (if (isDark) 0.24f else 0.22f) + 0.30f * strength
                val alpha = (if (isFocusedEdge) 0.88f else baseAlpha) * dimAlphaFactor
                val strokeW = (if (isFocusedEdge) 1.75f else (0.9f + 0.65f * strength)).dp.toPx()

                if (isFocusedEdge || strength > 0.55f) {
                    val bloomAlpha = (if (isFocusedEdge) (if (isDark) 0.28f else 0.17f) else 0.08f) * dimAlphaFactor
                    val bloomW = (if (isFocusedEdge) 6.5f else 3.4f).dp.toPx()
                    drawPath(
                        path = edgePath,
                        brush = Brush.linearGradient(
                            colors = listOf(c1.copy(alpha = bloomAlpha), cMid.copy(alpha = bloomAlpha * 1.15f), c2.copy(alpha = bloomAlpha)),
                            start = p1,
                            end = p2,
                        ),
                        style = Stroke(width = bloomW, cap = StrokeCap.Round),
                    )
                }

                drawPath(
                    path = edgePath,
                    brush = Brush.linearGradient(
                        colors = listOf(c1.copy(alpha = alpha), lerp(cMid, Color.White, if (isFocusedEdge) 0.22f else 0f).copy(alpha = alpha), c2.copy(alpha = alpha)),
                        start = p1,
                        end = p2,
                    ),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )

                if (isFocusedEdge && len > 28.dp.toPx()) {
                    val fromSrc = edge.sourceId == focusedId
                    val speed = 0.26f + 0.18f * strength
                    val rawT = ((animTimeSec * speed + (edgeIndex * 0.29f + 0.34f)) % 1f)
                    val tPulse = if (fromSrc) rawT else (1f - rawT)
                    val pulsePos = evalQuadBezierPoint(p1, ctrl, p2, tPulse)
                    val edgeTint = lerp(c1, c2, tPulse)
                    val fadeEnds = (min(tPulse, 1f - tPulse) * 4.5f).coerceIn(0f, 1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.92f * fadeEnds),
                                edgeTint.copy(alpha = 0.58f * fadeEnds),
                                Color.Transparent,
                            ),
                            center = pulsePos,
                            radius = 7.5.dp.toPx(),
                        ),
                        radius = 7.5.dp.toPx(),
                        center = pulsePos,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.95f * fadeEnds),
                        radius = 1.9.dp.toPx(),
                        center = pulsePos,
                    )
                }

                if (isAnchorEdge && edgePctBadges.size < 6) {
                    edgePctBadges += EdgePctCandidate(p1, ctrl, p2, edge.weight, if (isFocusedEdge) lerp(cMid, accentColor, 0.35f) else textMuted)
                }
            }

            NotesMapEdgeKind.ATTACHMENT -> {
                val alpha = (if (isFocusedEdge) 0.72f else 0.34f) * dimAlphaFactor
                drawPath(
                    path = edgePath,
                    color = textMuted.copy(alpha = alpha),
                    style = Stroke(width = 0.95.dp.toPx(), pathEffect = attachmentDash, cap = StrokeCap.Round),
                )
            }
        }
    }
    return edgePctBadges
}

private fun DrawScope.drawConstellationNodes(
    graph: NotesMapGraph,
    vp: ViewportTransform,
    isLocalRadar: Boolean,
    localCenterId: String?,
    openNodeId: String?,
    selectedNodeId: String?,
    hoveredNodeId: String?,
    focusedId: String?,
    focusedNeighborhood: Set<String>,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    pointerPos: Offset?,
    animTimeSec: Float,
    starYaw: Float,
    starPitch: Float,
    starSpin: Float,
    isDark: Boolean,
    windowBg: Color,
    accentColor: Color,
    defaultAccent: AccentColor,
    shaderKit: NotesMapShaderKit,
) {
    val heroNodes = ArrayList<NotesMapNode>(3)
    for (node in graph.nodes) {
        val isHero = node.id == hoveredNodeId || node.id == selectedNodeId || (isLocalRadar && node.id == localCenterId)
        if (isHero) {
            heroNodes += node
            continue
        }
        val pos = vp.toScreen(node.x, node.y)
        val baseColor = nodeBaseColorOf(node, defaultAccent)
        val isOpen = node.id == openNodeId
        val isSearchHit = node.id in searchMatchingIds
        val inFocusedNeighborhood = focusedId == null || node.id in focusedNeighborhood

        val alpha = when {
            hasActiveSearch && !isSearchHit -> 0.28f
            focusedId != null && !inFocusedNeighborhood -> 0.52f
            else -> 1f
        }

        var proximityBoost = 0f
        var lightDir = Offset(-0.22f, -0.25f)
        if (pointerPos != null) {
            val pdx = pointerPos.x - pos.x
            val pdy = pointerPos.y - pos.y
            val pd = hypot(pdx, pdy)
            if (pd < 180f * density) {
                proximityBoost = ((1f - pd / (180f * density)).let { it * it }) * 0.16f
            }
            val norm = max(pd, 60f * density)
            lightDir = Offset(
                (pdx / norm).coerceIn(-0.9f, 0.9f),
                (pdy / norm).coerceIn(-0.9f, 0.9f),
            )
        }

        val r = nodeRadiusPxOf(node, density, isLocalRadar, localCenterId, isHero = false) * (1f + proximityBoost)
        val highlightBoost = when {
            isSearchHit -> 1f
            isOpen -> 0.75f
            focusedId != null && inFocusedNeighborhood -> 0.45f
            else -> 0f
        }

        if (node.kind == NotesMapNodeKind.NOTE) {
            if (node.isIndexed) {
                drawSculpturalGlassOrb(
                    shaderKit = shaderKit,
                    center = pos,
                    radiusPx = r,
                    baseColor = baseColor,
                    alpha = alpha,
                    lightDir = lightDir,
                    timeSec = animTimeSec,
                    isDark = isDark,
                    isFacetedDiamond = false,
                    highlight = highlightBoost,
                )
            } else {
                drawCircle(
                    color = windowBg.copy(alpha = 0.80f * alpha),
                    radius = r,
                    center = pos,
                )
                drawCircle(
                    color = baseColor.copy(alpha = 0.68f * alpha),
                    radius = r,
                    center = pos,
                    style = Stroke(width = 1.25.dp.toPx()),
                )
                drawCircle(
                    color = Color.White.copy(alpha = (if (isDark) 0.25f else 0.55f) * alpha),
                    radius = r * 0.30f,
                    center = Offset(pos.x - r * 0.30f, pos.y - r * 0.30f),
                )
            }
        } else {
            drawSculpturalGlassOrb(
                shaderKit = shaderKit,
                center = pos,
                radiusPx = r * 1.18f,
                baseColor = baseColor,
                alpha = alpha,
                lightDir = lightDir,
                timeSec = animTimeSec,
                isDark = isDark,
                isFacetedDiamond = true,
                highlight = highlightBoost,
            )
        }

        if (isOpen) {
            drawCircle(
                color = accentColor.copy(alpha = 0.80f),
                radius = r + 3.6.dp.toPx(),
                center = pos,
                style = Stroke(width = 1.25.dp.toPx()),
            )
        } else if (isSearchHit) {
            drawCircle(
                color = accentColor.copy(alpha = 0.92f),
                radius = r + 4.0.dp.toPx(),
                center = pos,
                style = Stroke(width = 1.25.dp.toPx()),
            )
        }
    }

    for (node in heroNodes) {
        val pos = vp.toScreen(node.x, node.y)
        val baseColor = nodeBaseColorOf(node, defaultAccent)
        val isHoveredHero = node.id == hoveredNodeId
        val isLocalHub = isLocalRadar && node.id == localCenterId
        val pulseScale = 1f + 0.035f * sin(animTimeSec * 2.2f) + (if (isHoveredHero) 0.11f else 0f)
        val starR = nodeRadiusPxOf(node, density, isLocalRadar, localCenterId, isHero = true) * pulseScale

        val lightPos = if (pointerPos != null) {
            Offset(
                ((pointerPos.x - pos.x) / (150f * density)).coerceIn(-1f, 1f),
                ((pointerPos.y - pos.y) / (150f * density)).coerceIn(-1f, 1f),
            )
        } else {
            Offset(0.18f * sin(animTimeSec * 0.9f), -0.15f * cos(animTimeSec * 0.7f))
        }

        drawHeroGeminiStar3D(
            shaderKit = shaderKit,
            center = pos,
            radiusPx = starR,
            timeSec = animTimeSec,
            tiltY = starYaw,
            tiltX = starPitch,
            spinZ = starSpin,
            baseColor = baseColor,
            alpha = 1f,
            lightPos = lightPos,
            isDark = isDark,
            intensity = if (isHoveredHero || isLocalHub) 1.24f else 1.12f,
        )
    }
}

private fun DrawScope.drawEditorialNodeLabels(
    labelOrder: List<NotesMapNode>,
    vp: ViewportTransform,
    isLocalRadar: Boolean,
    localCenterId: String?,
    openNodeId: String?,
    selectedNodeId: String?,
    hoveredNodeId: String?,
    focusedId: String?,
    focusedNeighborhood: Set<String>,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    zoom: Float,
    maxLabelX: Float,
    isDark: Boolean,
    windowBg: Color,
    cardBg: Color,
    textColor: Color,
    textMuted: Color,
    defaultAccent: AccentColor,
    textMeasurer: TextMeasurer,
    placedLabelRects: MutableList<Rect>,
) {
    val h = size.height
    val labelStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val maxLabels = when {
        isLocalRadar -> 28
        zoom >= 1.6f -> 60
        else -> 28
    }

    for (node in labelOrder) {
        if (placedLabelRects.size >= maxLabels) break
        val isPrimaryFocus = node.id == hoveredNodeId ||
            node.id == selectedNodeId ||
            (isLocalRadar && node.id == localCenterId)
        val isSearchHit = node.id in searchMatchingIds
        val isHero = isPrimaryFocus || isSearchHit
        val isOpen = node.id == openNodeId
        val isNeighborOfFocus = focusedId != null && node.id in focusedNeighborhood
        val keepMutedAmbient = focusedId != null && !isHero && !isNeighborOfFocus && node.isIndexed

        if (hasActiveSearch && !isHero && !isNeighborOfFocus) continue
        if (!node.isIndexed && !isHero && !isNeighborOfFocus && zoom < 1.1f && node.explicitLinkCount == 0) continue

        val pos = vp.toScreen(node.x, node.y)
        if (pos.x < 0f || pos.x > maxLabelX || pos.y < 52.dp.toPx() || pos.y > h - 32.dp.toPx()) continue

        val truncated = if (node.title.length > 26) node.title.take(25) + "…" else node.title
        val textAlpha = when {
            isHero || isOpen || isNeighborOfFocus || focusedId == null -> 0.96f
            keepMutedAmbient -> 0.70f
            else -> 0.58f
        }
        val labelShadow = if (!isHero) {
            Shadow(
                color = windowBg.copy(alpha = if (isDark) 0.94f else 0.92f),
                offset = Offset.Zero,
                blurRadius = 10f * density,
            )
        } else {
            null
        }
        val measured: TextLayoutResult = textMeasurer.measure(
            text = truncated,
            style = labelStyle.copy(
                fontWeight = if (isHero || isOpen) FontWeight.SemiBold else FontWeight.Medium,
                color = (if (node.isIndexed || isHero) textColor else textMuted).copy(alpha = textAlpha),
                shadow = labelShadow,
            ),
        )
        val padH = if (isHero) 8.dp.toPx() else 4.dp.toPx()
        val padV = if (isHero) 3.5.dp.toPx() else 1.5.dp.toPx()
        val r = nodeRadiusPxOf(node, density, isLocalRadar, localCenterId, isHero = isPrimaryFocus)
        val boxW = measured.size.width + padH * 2
        val boxH = measured.size.height + padV * 2
        val minLeft = 10.dp.toPx()
        val maxLeft = (maxLabelX - boxW).coerceAtLeast(minLeft)
        val boxLeft = (pos.x - boxW * 0.5f).coerceIn(minLeft, maxLeft)
        val gap = if (isPrimaryFocus) 15.dp.toPx() else 7.dp.toPx()
        val hGap = if (isPrimaryFocus) 14.dp.toPx() else 8.dp.toPx()
        val rightLeft = (pos.x + r + hGap).coerceIn(minLeft, maxLeft)
        val leftLeft = (pos.x - r - hGap - boxW).coerceIn(minLeft, maxLeft)
        val midTop = (pos.y - boxH * 0.5f).coerceIn(54.dp.toPx(), (h - 36.dp.toPx() - boxH).coerceAtLeast(54.dp.toPx()))
        val candidates = listOf(
            Rect(boxLeft, pos.y + r + gap, boxLeft + boxW, pos.y + r + gap + boxH),
            Rect(boxLeft, pos.y - r - gap - boxH, boxLeft + boxW, pos.y - r - gap),
            Rect(rightLeft, midTop, rightLeft + boxW, midTop + boxH),
            Rect(leftLeft, midTop, leftLeft + boxW, midTop + boxH),
        )
        val padCollision = 4.dp.toPx()
        val chosen = candidates.firstOrNull { cand ->
            cand.top >= 54.dp.toPx() &&
                cand.bottom <= h - 36.dp.toPx() &&
                placedLabelRects.none { it.overlaps(cand.inflate(padCollision)) }
        } ?: if (isPrimaryFocus) candidates.first() else continue

        placedLabelRects += chosen
        if (isHero) {
            val baseC = nodeBaseColorOf(node, defaultAccent)
            drawRoundRect(
                color = cardBg.copy(alpha = if (isDark) 0.92f else 0.96f),
                topLeft = chosen.topLeft,
                size = Size(chosen.width, chosen.height),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
            )
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        baseC.copy(alpha = 0.72f),
                        lerp(baseC, Color(0xFF4CC9F0), 0.45f).copy(alpha = 0.58f),
                        baseC.copy(alpha = 0.72f),
                    ),
                    start = chosen.topLeft,
                    end = chosen.bottomRight,
                ),
                topLeft = chosen.topLeft,
                size = Size(chosen.width, chosen.height),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(chosen.left + padH, chosen.top + padV),
        )
    }
}

private fun DrawScope.drawEdgeSimilarityBadges(
    edgePctBadges: List<EdgePctCandidate>,
    maxLabelX: Float,
    isDark: Boolean,
    cardBg: Color,
    textMeasurer: TextMeasurer,
    placedLabelRects: MutableList<Rect>,
) {
    val h = size.height
    val pctStyle = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    val padH = 4.dp.toPx()
    val padV = 1.dp.toPx()
    val minEdgeLen = 40.dp.toPx()
    val endpointClearPx = 18.dp.toPx()

    for (cand in edgePctBadges) {
        val len = hypot(cand.p2.x - cand.p1.x, cand.p2.y - cand.p1.y)
        if (len < minEdgeLen) continue
        val pctText = "${(cand.weight * 100f).roundToInt()}%"
        val measured = textMeasurer.measure(pctText, style = pctStyle.copy(color = cand.tint.copy(alpha = 0.92f)))
        val bw = measured.size.width + padH * 2
        val bh = measured.size.height + padV * 2

        val sampleTs = listOf(0.50f, 0.38f, 0.62f, 0.30f, 0.70f)
        val chosenRect = sampleTs.firstNotNullOfOrNull { t ->
            val pt = evalQuadBezierPoint(cand.p1, cand.ctrl, cand.p2, t)
            val rect = Rect(pt.x - bw * 0.5f, pt.y - bh * 0.5f, pt.x + bw * 0.5f, pt.y + bh * 0.5f)
            val tooCloseToEnd = hypot(pt.x - cand.p1.x, pt.y - cand.p1.y) < endpointClearPx ||
                hypot(pt.x - cand.p2.x, pt.y - cand.p2.y) < endpointClearPx
            val overlapsText = placedLabelRects.any { it.overlaps(rect.inflate(3.dp.toPx())) }
            val insideViewport = rect.left >= 8.dp.toPx() &&
                rect.right <= maxLabelX &&
                rect.top >= 52.dp.toPx() &&
                rect.bottom <= h - 32.dp.toPx()
            if (insideViewport && !tooCloseToEnd && !overlapsText) rect else null
        } ?: continue

        placedLabelRects += chosenRect
        drawRoundRect(
            color = cardBg.copy(alpha = if (isDark) 0.78f else 0.90f),
            topLeft = chosenRect.topLeft,
            size = Size(bw, bh),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
        )
        drawRoundRect(
            color = cand.tint.copy(alpha = if (isDark) 0.32f else 0.25f),
            topLeft = chosenRect.topLeft,
            size = Size(bw, bh),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            style = Stroke(width = 0.6.dp.toPx()),
        )
        drawText(measured, topLeft = Offset(chosenRect.left + padH, chosenRect.top + padV))
    }
}

private fun DrawScope.drawHeroGeminiStar3D(
    shaderKit: NotesMapShaderKit,
    center: Offset,
    radiusPx: Float,
    timeSec: Float,
    tiltY: Float,
    tiltX: Float,
    spinZ: Float,
    baseColor: Color,
    alpha: Float,
    lightPos: Offset,
    isDark: Boolean,
    intensity: Float,
) {
    val brush = shaderKit.geminiStarBrush(
        center = center,
        radiusPx = radiusPx,
        timeSec = timeSec,
        tiltY = tiltY,
        tiltX = tiltX,
        spinZ = spinZ,
        baseColor = baseColor,
        alpha = alpha,
        lightPos = lightPos,
        isDark = isDark,
        intensity = intensity,
    )
    if (brush != null) {
        val boxHalf = radiusPx * 2.18f
        drawRect(
            brush = brush,
            topLeft = Offset(center.x - boxHalf, center.y - boxHalf),
            size = Size(boxHalf * 2f, boxHalf * 2f),
        )
        return
    }

    // Layered glossy 4-point star fallback (Android API < 33)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(baseColor.copy(alpha = (if (isDark) 0.45f else 0.24f) * alpha), Color.Transparent),
            center = center,
            radius = radiusPx * 1.9f,
        ),
        radius = radiusPx * 1.9f,
        center = center,
    )
    val r = radiusPx * 1.05f
    val c = r * 0.24f
    val starPath = Path().apply {
        moveTo(center.x, center.y - r)
        cubicTo(center.x + c, center.y - c, center.x + c, center.y - c, center.x + r, center.y)
        cubicTo(center.x + c, center.y + c, center.x + c, center.y + c, center.x, center.y + r)
        cubicTo(center.x - c, center.y + c, center.x - c, center.y + c, center.x - r, center.y)
        cubicTo(center.x - c, center.y - c, center.x - c, center.y - c, center.x, center.y - r)
        close()
    }
    drawPath(
        path = starPath,
        brush = Brush.linearGradient(
            colors = listOf(
                lerp(baseColor, Color(0xFFFFD166), 0.35f).copy(alpha = alpha),
                baseColor.copy(alpha = alpha),
                lerp(baseColor, Color(0xFF4CC9F0), 0.42f).copy(alpha = alpha),
            ),
            start = Offset(center.x - r, center.y - r),
            end = Offset(center.x + r, center.y + r),
        ),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.62f * alpha),
        radius = r * 0.22f,
        center = Offset(center.x - r * 0.16f, center.y - r * 0.18f),
    )
}

private fun DrawScope.drawSculpturalGlassOrb(
    shaderKit: NotesMapShaderKit,
    center: Offset,
    radiusPx: Float,
    baseColor: Color,
    alpha: Float,
    lightDir: Offset,
    timeSec: Float,
    isDark: Boolean,
    isFacetedDiamond: Boolean,
    highlight: Float,
) {
    val brush = shaderKit.glassOrbBrush(
        center = center,
        radiusPx = radiusPx,
        baseColor = baseColor,
        alpha = alpha,
        lightDir = lightDir,
        timeSec = timeSec,
        isDark = isDark,
        isFacetedDiamond = isFacetedDiamond,
        highlight = highlight,
    )
    if (brush != null) {
        val boxHalf = radiusPx * 2.25f
        drawRect(
            brush = brush,
            topLeft = Offset(center.x - boxHalf, center.y - boxHalf),
            size = Size(boxHalf * 2f, boxHalf * 2f),
        )
        return
    }

    // Layered glossy orb / diamond fallback (Android API < 33)
    if (isFacetedDiamond) {
        val d = radiusPx * 1.15f
        val diamond = Path().apply {
            moveTo(center.x, center.y - d)
            lineTo(center.x + d, center.y)
            lineTo(center.x, center.y + d)
            lineTo(center.x - d, center.y)
            close()
        }
        drawPath(
            path = diamond,
            brush = Brush.linearGradient(
                colors = listOf(lerp(baseColor, Color.White, 0.32f).copy(alpha = alpha), baseColor.copy(alpha = alpha)),
                start = Offset(center.x - d, center.y - d),
                end = Offset(center.x + d, center.y + d),
            ),
        )
    } else {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    lerp(baseColor, Color.White, 0.45f).copy(alpha = alpha),
                    baseColor.copy(alpha = alpha),
                    lerp(baseColor, Color(0xFF4CC9F0), 0.25f).copy(alpha = alpha),
                ),
                center = Offset(center.x - radiusPx * 0.28f, center.y - radiusPx * 0.28f),
                radius = radiusPx * 1.35f,
            ),
            radius = radiusPx,
            center = center,
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.58f * alpha),
            radius = (radiusPx * 0.28f).coerceAtLeast(1.2f),
            center = Offset(center.x - radiusPx * 0.30f, center.y - radiusPx * 0.30f),
        )
    }
}

private fun findHitNodeV3(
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
private fun CoverageInlineTrigger(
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
            .clip(RoundedCornerShape(7.dp))
            .background(if (isSelected) Notee.colors.accent.copy(alpha = 0.14f) else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).background(statusColor, CircleShape))
        Text(
            text = text,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (isSelected) Notee.colors.accent else Notee.colors.textMuted,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun GlassSegmentedControl(
    mode: NotesMapViewMode,
    localEnabled: Boolean,
    globalLabel: String,
    localLabel: String,
    glassBg: Color,
    glassBorder: Color,
    onSelect: (NotesMapViewMode) -> Unit,
) {
    Surface(
        modifier = Modifier.shadow(6.dp, RoundedCornerShape(11.dp), clip = false),
        shape = RoundedCornerShape(11.dp),
        color = glassBg,
        border = BorderStroke(0.6.dp, glassBorder),
    ) {
        Row(
            modifier = Modifier.height(34.dp).padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            GlassSegmentChip(
                label = globalLabel,
                selected = mode == NotesMapViewMode.GLOBAL,
                enabled = true,
                onClick = { onSelect(NotesMapViewMode.GLOBAL) },
            )
            GlassSegmentChip(
                label = localLabel,
                selected = mode == NotesMapViewMode.LOCAL,
                enabled = localEnabled,
                onClick = { if (localEnabled) onSelect(NotesMapViewMode.LOCAL) },
            )
        }
    }
}

@Composable
private fun GlassSegmentedCompactInline(
    mode: NotesMapViewMode,
    localEnabled: Boolean,
    globalLabel: String,
    localLabel: String,
    onSelect: (NotesMapViewMode) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        GlassSegmentChip(
            label = globalLabel,
            selected = mode == NotesMapViewMode.GLOBAL,
            enabled = true,
            onClick = { onSelect(NotesMapViewMode.GLOBAL) },
        )
        GlassSegmentChip(
            label = localLabel,
            selected = mode == NotesMapViewMode.LOCAL,
            enabled = localEnabled,
            onClick = { if (localEnabled) onSelect(NotesMapViewMode.LOCAL) },
        )
    }
}

@Composable
private fun GlassSegmentChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val activeBg = if (Notee.colors.isDark) Color.White.copy(alpha = 0.10f) else Color.White
    Box(
        modifier = Modifier
            .height(26.dp)
            .then(
                if (selected && !Notee.colors.isDark) Modifier.shadow(1.5.dp, RoundedCornerShape(8.dp), clip = false)
                else Modifier
            )
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) activeBg else Color.Transparent)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
private fun BorderlessSearchInput(
    value: String,
    placeholder: String,
    clearA11y: String,
    onValueChange: (String) -> Unit,
    widthDp: Int,
) {
    Row(
        modifier = Modifier.width(widthDp.dp).height(26.dp),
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
private fun InlineCapsuleAction(
    label: String,
    dotColor: Color?,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (isActive) Notee.colors.accent.copy(alpha = 0.14f) else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dotColor != null) {
            Box(Modifier.size(6.5.dp).background(dotColor, CircleShape))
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
    glassBorder: Color,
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
            .shadow(12.dp, RoundedCornerShape(14.dp), clip = false),
        shape = RoundedCornerShape(14.dp),
        color = Notee.colors.menuBg,
        border = BorderStroke(0.6.dp, glassBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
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
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Notee.colors.insetBg),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Notee.colors.accent),
                )
            }

            Spacer(Modifier.height(2.dp))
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
                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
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
    glassBorder: Color,
    onFilterChange: (NotesMapFilterState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pct = (filterState.similarityThreshold * 100f).roundToInt()
    Surface(
        modifier = modifier
            .widthIn(min = 250.dp, max = 314.dp)
            .shadow(12.dp, RoundedCornerShape(14.dp), clip = false),
        shape = RoundedCornerShape(14.dp),
        color = Notee.colors.menuBg,
        border = BorderStroke(0.6.dp, glassBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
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
private fun EditorialInspectorBody(
    node: NotesMapNode,
    neighbors: List<Pair<NotesMapNode, Float>>,
    activeSearchQuery: String,
    isLocalCenteredHere: Boolean,
    defaultAccent: AccentColor,
    labels: NotesMapLabels,
    shaderKit: NotesMapShaderKit,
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
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Editorial Header
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(dotColor.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = noteIconVector(node.icon),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = dotColor,
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = node.title,
                            style = NoteeStyle().copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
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
                        text = "${node.spaceName} › ${node.pathLabel}",
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = labels.closeA11y }
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NoteeIconPack.X,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = Notee.colors.textMuted,
                    )
                }
            }

            // Quiet inline telemetry subtitle
            val statusText = when {
                node.kind != NotesMapNodeKind.NOTE -> labels.inspectorMediaChip
                node.isIndexed -> labels.inspectorIndexedChip(node.chunkCount)
                else -> labels.inspectorUnindexedChip
            }
            Text(
                text = "$statusText  ·  ${labels.inspectorLinksStat(node.explicitLinkCount, node.semanticNeighborCount)}",
                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                maxLines = 1,
            )

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onOpenNote,
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Notee.colors.accent,
                        contentColor = Notee.colors.onAccent,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).height(31.dp),
                ) {
                    Text(
                        text = labels.inspectorOpenNote,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
                    )
                }

                val toggleBg = if (isLocalCenteredHere) Notee.colors.accent.copy(alpha = 0.12f) else Notee.colors.insetBg
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(31.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(toggleBg)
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
        }

        // 2. Borderless Concepts Pills
        if (node.concepts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SectionEyebrow(labels.inspectorConceptsTitle)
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
                                .background(
                                    if (isActiveConcept) Notee.colors.accent
                                    else dotColor.copy(alpha = if (Notee.colors.isDark) 0.14f else 0.10f)
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) { onConceptClick(concept) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = concept,
                                style = NoteeStyle().copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isActiveConcept) Notee.colors.onAccent else Notee.colors.text,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 3. Clean Closest Neighbors (No Grey Boxes, No Progress Bars)
        if (neighbors.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionEyebrow(labels.inspectorNeighborsTitle)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for ((nbr, sim) in neighbors) {
                        val nbrColor = nbr.containerColor?.let(::containerSwatchOf)
                            ?: accentColorOf(nbr.spaceAccentColor ?: defaultAccent)
                        val interactionSource = remember(nbr.id) { MutableInteractionSource() }
                        val isHovered by interactionSource.collectIsHoveredAsState()
                        val badgeBgAlpha = if (Notee.colors.isDark) 0.16f else 0.11f
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .hoverable(interactionSource = interactionSource)
                                .background(if (isHovered) Notee.colors.menuLit else Color.Transparent)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) { onSelectNeighbor(nbr.id) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(nbrColor.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = noteIconVector(nbr.icon),
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = nbrColor,
                                )
                            }
                            Text(
                                text = nbr.title,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(nbrColor.copy(alpha = badgeBgAlpha))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${(sim * 100f).roundToInt()}%",
                                    style = NoteeStyle().copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = nbrColor,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Frameless 256D Cubic-Spline Mirror Waveform
        if (node.vectorFingerprint.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionEyebrow(labels.inspectorVectorLabel)
                    Text(
                        text = "256D · int8",
                        style = NoteeStyle().copy(
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Notee.colors.textHint,
                        ),
                    )
                }
                SmoothVectorWaveform(
                    values = node.vectorFingerprint,
                    accent = dotColor,
                    shaderKit = shaderKit,
                )
            }
        }

        // 5. Editorial Quote Strips for Indexed Passages
        if (node.chunks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionEyebrow(labels.inspectorChunksTitle(node.chunks.size))
                val shownChunks = if (chunksExpanded) node.chunks else node.chunks.take(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (chunk in shownChunks) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(dotColor.copy(alpha = 0.45f)),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                chunk.lineNumber?.let { ln ->
                                    Text(
                                        text = "L$ln",
                                        style = NoteeStyle().copy(
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = FontFamily.Monospace,
                                            color = Notee.colors.textHint,
                                        ),
                                    )
                                }
                                Text(
                                    text = chunk.snippet.ifBlank { chunk.modality.wire },
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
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
private fun SectionEyebrow(text: String) {
    Text(
        text = text.uppercase(),
        style = NoteeStyle().copy(
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.0.sp,
            color = Notee.colors.textHint,
        ),
        maxLines = 1,
    )
}

@Composable
private fun SmoothVectorWaveform(
    values: List<Float>,
    accent: Color,
    shaderKit: NotesMapShaderKit,
) {
    val isDark = Notee.colors.isDark
    val zeroLineColor = Notee.colors.border.copy(alpha = 0.45f)
    val waveTimeAnim = remember { Animatable(0.28f) }
    LaunchedEffect(values, accent) {
        waveTimeAnim.animateTo(
            targetValue = waveTimeAnim.value + 1.15f,
            animationSpec = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
        )
    }
    val waveTime = waveTimeAnim.value

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
    ) {
        val midY = size.height * 0.5f
        drawLine(
            color = zeroLineColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 0.6.dp.toPx(),
        )
        if (values.size < 2) return@Canvas

        val maxAmp = (size.height * 0.46f)
        val step = size.width / (values.size - 1).toFloat()

        // Smooth upper & lower symmetric envelope path from |value| and signed modulation
        val topPts = ArrayList<Offset>(values.size)
        val botPts = ArrayList<Offset>(values.size)
        for (i in values.indices) {
            val v = values[i].coerceIn(-1f, 1f)
            val x = i * step
            val amp = (abs(v) * maxAmp).coerceAtLeast(1.2.dp.toPx())
            topPts += Offset(x, midY - amp)
            botPts += Offset(x, midY + amp * 0.76f)
        }

        val upperStroke = Path().apply {
            moveTo(topPts[0].x, topPts[0].y)
            for (i in 0 until topPts.lastIndex) {
                val p0 = topPts[i]
                val p1 = topPts[i + 1]
                val mx = (p0.x + p1.x) * 0.5f
                cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
            }
        }

        val areaPath = Path().apply {
            addPath(upperStroke)
            lineTo(botPts.last().x, botPts.last().y)
            for (i in botPts.lastIndex downTo 1) {
                val p0 = botPts[i]
                val p1 = botPts[i - 1]
                val mx = (p0.x + p1.x) * 0.5f
                cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
            }
            close()
        }

        val prismFillBrush = shaderKit.waveformBrush(
            width = size.width,
            height = size.height,
            timeSec = waveTime,
            baseColor = accent,
            isDark = isDark,
        ) ?: Brush.horizontalGradient(
            colors = listOf(
                accent.copy(alpha = 0.42f),
                lerp(accent, Color(0xFF4CC9F0), 0.45f).copy(alpha = 0.42f),
                lerp(accent, Color(0xFFB5179E), 0.35f).copy(alpha = 0.38f),
            ),
        )
        drawPath(path = areaPath, brush = prismFillBrush)

        val prismStroke = Brush.horizontalGradient(
            colors = listOf(
                lerp(accent, Color(0xFFFFD166), 0.25f).copy(alpha = 0.95f),
                accent.copy(alpha = 0.98f),
                lerp(accent, Color(0xFF4CC9F0), 0.52f).copy(alpha = 0.95f),
                lerp(accent, Color(0xFFB5179E), 0.38f).copy(alpha = 0.95f),
            ),
        )
        // Soft optical glow under crest
        drawPath(
            path = upperStroke,
            brush = prismStroke,
            alpha = if (isDark) 0.38f else 0.24f,
            style = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round),
        )
        // Razor-crisp iridescent liquid crest
        drawPath(
            path = upperStroke,
            brush = prismStroke,
            style = Stroke(width = 1.45.dp.toPx(), cap = StrokeCap.Round),
        )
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
                .size(6.5.dp)
                .then(
                    if (filled) Modifier.background(color, CircleShape)
                    else Modifier.border(1.1.dp, color, CircleShape)
                ),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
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
                strokeWidth = 1.4.dp.toPx(),
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f) else null,
                cap = StrokeCap.Round,
            )
        }
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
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
            .size(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11y }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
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
            .size(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11y }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = Notee.colors.textMuted,
        )
    }
}
