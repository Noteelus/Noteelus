package com.melanoxy.noteelus.feature.notesmap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.BlendMode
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
import androidx.compose.ui.graphics.StrokeJoin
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
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.data.search.foldForDeepSearch
import com.melanoxy.noteelus.data.search.semantic.NotesMapCluster
import com.melanoxy.noteelus.data.search.semantic.NotesMapCoverage
import com.melanoxy.noteelus.data.search.semantic.NotesMapEdgeKind
import com.melanoxy.noteelus.data.search.semantic.NotesMapGraph
import com.melanoxy.noteelus.data.search.semantic.NotesMapNode
import com.melanoxy.noteelus.data.search.semantic.NotesMapNodeKind
import com.melanoxy.noteelus.data.search.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.data.search.semantic.filterLocalNeighborhood
import com.melanoxy.noteelus.data.search.semantic.layoutLocalRadar
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.RotateClockwise
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSlider
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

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
    val inspectorDocumentChip: String = "Indexed document",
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

internal data class ViewportTransform(
    val scale: Float,
    val centerScreen: Offset,
    val centerX: Float,
    val centerY: Float,
) {
    val originScreen: Offset get() = centerScreen

    fun toScreen(nx: Float, ny: Float): Offset = Offset(
        x = centerScreen.x + (nx - centerX) * scale,
        y = centerScreen.y + (ny - centerY) * scale,
    )
}

internal data class GraphBounds(
    val centerX: Float,
    val centerY: Float,
    val halfSpan: Float,
)

internal fun computeGraphBounds(
    nodes: List<NotesMapNode>,
    isLocalRadar: Boolean,
): GraphBounds {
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
        halfSpan = (max(spanX, spanY) + 0.22f).coerceIn(0.48f, 1.30f),
    )
}

internal fun viewportOf(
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
    val minDim = min(usableW * 0.86f, usableH * 0.86f).coerceAtLeast(120f)
    val scale = (minDim * 0.5f / bounds.halfSpan) * zoom
    val centerScreenX = usableW * 0.5f + panOffset.x
    val centerScreenY = topReservedPx + usableH * 0.5f + panOffset.y
    return ViewportTransform(
        scale = scale,
        centerScreen = Offset(centerScreenX, centerScreenY),
        centerX = bounds.centerX,
        centerY = bounds.centerY,
    )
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

    var zoom by remember { mutableFloatStateOf(1f) }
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

    val graphBounds = remember(displayedGraph.nodes, isLocalRadar) {
        computeGraphBounds(displayedGraph.nodes, isLocalRadar)
    }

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

        // ---- 1. Full-Bleed Swiss Topographic Canvas ----
        if (displayedGraph.nodes.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = labels.emptyTitle,
                    style = NoteeStyle().copy(fontSize = 14.sp, color = textMuted),
                )
            }
        } else {
            SwissTopographicCanvas(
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
                topReservedDp = if (isCompactWidth) 96f else 56f,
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
                accentColor = accentColor,
                linkColor = linkColor,
                textColor = textColor,
                textMuted = textMuted,
                textHint = textHint,
                gridDotColor = textMuted.copy(alpha = if (isDark) 0.26f else 0.24f),
                defaultAccent = defaultAccent,
                textMeasurer = textMeasurer,
                shaderKit = shaderKit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // ---- 2. Floating Top Overlay Bar ----
        val renderToolbarControls: @Composable (includeClose: Boolean) -> Unit = { includeClose ->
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
                widthDp = if (isCompactWidth) 74 else 148,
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

            if (includeClose) {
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

        val renderHeaderTitleCapsule: @Composable (Modifier) -> Unit = { capsuleModifier ->
            Surface(
                modifier = capsuleModifier.shadow(6.dp, RoundedCornerShape(11.dp), clip = false),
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
        }

        if (isCompactWidth) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    renderHeaderTitleCapsule(Modifier.weight(1f, fill = false).padding(end = 8.dp))

                    Surface(
                        modifier = Modifier
                            .size(34.dp)
                            .shadow(6.dp, RoundedCornerShape(11.dp), clip = false),
                        shape = RoundedCornerShape(11.dp),
                        color = glassBg,
                        border = BorderStroke(0.6.dp, glassBorder),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(11.dp))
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

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(6.dp, RoundedCornerShape(11.dp), clip = false),
                    shape = RoundedCornerShape(11.dp),
                    color = glassBg,
                    border = BorderStroke(0.6.dp, glassBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        renderToolbarControls(false)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                renderHeaderTitleCapsule(Modifier)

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
                        renderToolbarControls(true)
                    }
                }
            }
        }

        // ---- 3. Quiet Borderless Legend (Bottom-Left) ----
        if (useFloatingRightSheet || inspectorNode == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = if (isCompactWidth) 12.dp else 18.dp,
                        end = if (isCompactWidth) 104.dp else 18.dp,
                        bottom = 16.dp,
                    )
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 6.dp else 12.dp),
            ) {
                LegendItemDot(color = accentColor, filled = true, label = labels.legendIndexed, compact = isCompactWidth)
                LegendItemDot(color = textMuted.copy(alpha = 0.7f), filled = false, label = labels.legendUnindexed, compact = isCompactWidth)
                LegendItemLine(color = textMuted.copy(alpha = 0.7f), dashed = false, label = labels.legendSemantic, compact = isCompactWidth)
                LegendItemLine(color = linkColor, dashed = false, label = labels.legendExplicit, compact = isCompactWidth)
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
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (isCompactWidth) 96.dp else 48.dp,
                        bottom = if (isCompactWidth) 56.dp else 48.dp,
                    )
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
                    color = if (useFloatingRightSheet) glassBg else cardBg.copy(alpha = 0.97f),
                    border = BorderStroke(0.6.dp, glassBorder),
                ) {
                    EditorialInspectorBody(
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
                    .padding(top = if (isCompactWidth) 96.dp else 54.dp, start = 16.dp, end = 16.dp),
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
            .widthIn(min = 276.dp, max = 328.dp)
            .shadow(12.dp, RoundedCornerShape(14.dp), clip = false),
        shape = RoundedCornerShape(14.dp),
        color = Notee.colors.menuBg,
        border = BorderStroke(0.6.dp, glassBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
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
    val boxShape = RoundedCornerShape(5.dp)
    val checkColor = Notee.colors.onAccent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(boxShape)
                .background(if (checked) Notee.colors.accent else Color.Transparent)
                .border(
                    width = if (checked) 0.dp else 1.5.dp,
                    color = if (checked) Color.Transparent else Notee.colors.textMuted.copy(alpha = 0.65f),
                    shape = boxShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Canvas(modifier = Modifier.size(11.dp)) {
                    val check = Path().apply {
                        moveTo(size.width * 0.15f, size.height * 0.52f)
                        lineTo(size.width * 0.42f, size.height * 0.78f)
                        lineTo(size.width * 0.86f, size.height * 0.24f)
                    }
                    drawPath(
                        path = check,
                        color = checkColor,
                        style = Stroke(
                            width = 1.9.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
        Text(
            text = label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            softWrap = true,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = Notee.colors.text,
            ),
            modifier = Modifier.weight(1f),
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
                node.kind == NotesMapNodeKind.DOCUMENT -> labels.inspectorDocumentChip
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
                text = node.snippet!!,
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
) {
    val zeroLineColor = Notee.colors.border.copy(alpha = 0.45f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp),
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
            val amp = (abs(v) * maxAmp).coerceAtLeast(1.dp.toPx())
            topPts += Offset(x, midY - amp)
            botPts += Offset(x, midY + amp * 0.72f)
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

        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accent.copy(alpha = 0.34f),
                    accent.copy(alpha = 0.08f),
                ),
            ),
        )
        drawPath(
            path = upperStroke,
            color = accent.copy(alpha = 0.90f),
            style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round),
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
private fun LegendItemDot(color: Color, filled: Boolean, label: String, compact: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 5.5.dp else 6.5.dp)
                .then(
                    if (filled) Modifier.background(color, CircleShape)
                    else Modifier.border(1.1.dp, color, CircleShape)
                ),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = if (compact) 9.5.sp else 10.5.sp, color = Notee.colors.textMuted),
            maxLines = 1,
        )
    }
}

@Composable
private fun LegendItemLine(color: Color, dashed: Boolean, label: String, compact: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp),
    ) {
        Canvas(modifier = Modifier.width(if (compact) 10.dp else 14.dp).height(6.dp)) {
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
            style = NoteeStyle().copy(fontSize = if (compact) 9.5.sp else 10.5.sp, color = Notee.colors.textMuted),
            maxLines = 1,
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
