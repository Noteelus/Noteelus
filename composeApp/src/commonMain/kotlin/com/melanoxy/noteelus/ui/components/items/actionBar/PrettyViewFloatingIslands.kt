package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchBarEditorUiState
import com.melanoxy.noteelus.ui.components.utils.notSystemGestures
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Transfer
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.composition.PaneInsertKind
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.action_bar_drawer
import noteelus.composeapp.generated.resources.action_bar_switch_view
import noteelus.composeapp.generated.resources.composition_insert_block
import noteelus.composeapp.generated.resources.composition_insert_divider
import noteelus.composeapp.generated.resources.composition_insert_list
import noteelus.composeapp.generated.resources.composition_insert_picture
import noteelus.composeapp.generated.resources.composition_insert_text
import noteelus.composeapp.generated.resources.composition_insert_title
import noteelus.composeapp.generated.resources.composition_large_next
import noteelus.composeapp.generated.resources.composition_large_previous
import noteelus.composeapp.generated.resources.drawer_button_close
import noteelus.composeapp.generated.resources.searchbar_search_hint
import noteelus.composeapp.generated.resources.toolbar_blockquote
import noteelus.composeapp.generated.resources.toolbar_checkbox
import noteelus.composeapp.generated.resources.toolbar_code
import noteelus.composeapp.generated.resources.toolbar_collapsed_section
import noteelus.composeapp.generated.resources.toolbar_note_link
import noteelus.composeapp.generated.resources.toolbar_table
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

enum class PrettyIslandMode { Compact, Search, Insert }

enum class PillEdgeSide { Left, Right }

/**
 * Shared scroll and expansion state for the two floating Pretty View islands on mobile.
 */
@Stable
class PrettyViewFloatingBarState {
    var isWhiteHiddenByScroll by mutableStateOf(false)
    var islandMode by mutableStateOf(PrettyIslandMode.Compact)
    var canInsertBlocks by mutableStateOf(true)
    var searchBarUiState by mutableStateOf<SearchBarEditorUiState?>(null)
    var onInsertBlock by mutableStateOf<((PaneInsertKind) -> Unit)?>(null)

    private var accumDownPx = 0f
    private var accumUpPx = 0f

    fun onScrollDelta(
        deltaY: Float,
        isAtTop: Boolean,
        isAtBottom: Boolean,
        hideThresholdPx: Float = 28f,
        showThresholdPx: Float = 14f,
    ) {
        if (islandMode != PrettyIslandMode.Compact) return
        if (isAtTop || isAtBottom) {
            isWhiteHiddenByScroll = false
            accumDownPx = 0f
            accumUpPx = 0f
            return
        }
        if (deltaY < 0f) {
            accumDownPx += -deltaY
            accumUpPx = 0f
            if (accumDownPx >= hideThresholdPx) isWhiteHiddenByScroll = true
        } else if (deltaY > 0f) {
            accumUpPx += deltaY
            accumDownPx = 0f
            if (accumUpPx >= showThresholdPx) isWhiteHiddenByScroll = false
        }
    }

    fun resetForNote() {
        isWhiteHiddenByScroll = false
        islandMode = PrettyIslandMode.Compact
        accumDownPx = 0f
        accumUpPx = 0f
    }

    fun openSearch() {
        isWhiteHiddenByScroll = false
        islandMode = PrettyIslandMode.Search
        val search = searchBarUiState
        if (search != null && !search.isSearchBarEditorVisible.value) {
            search.onToggleSearchBar()
        }
    }

    fun openInsert() {
        isWhiteHiddenByScroll = false
        islandMode = PrettyIslandMode.Insert
    }

    fun collapse() {
        val search = searchBarUiState
        if (islandMode == PrettyIslandMode.Search && search != null && search.isSearchBarEditorVisible.value) {
            search.onToggleSearchBar()
        }
        islandMode = PrettyIslandMode.Compact
    }
}

val LocalPrettyViewFloatingBarState = compositionLocalOf<PrettyViewFloatingBarState?> { null }

internal data class PillReleaseTarget(
    val side: PillEdgeSide,
    val targetX: Float,
    val targetY: Float,
    val isStashed: Boolean,
)

internal fun resolvePillRelease(
    x: Float,
    y: Float,
    velocityX: Float,
    containerWidth: Float,
    containerHeight: Float,
    pillWidth: Float,
    pillHeight: Float,
    marginX: Float,
    topLimit: Float,
    bottomLimit: Float,
    peekWidth: Float,
    stashThresholdPx: Float,
    flickVelocityPxPerSec: Float,
    whiteIslandVisible: Boolean,
    whiteIslandTopLimit: Float,
): PillReleaseTarget {
    val nearestSide = if (x + pillWidth / 2f < containerWidth / 2f) PillEdgeSide.Left else PillEdgeSide.Right
    val pushedLeft = x < -stashThresholdPx || (nearestSide == PillEdgeSide.Left && velocityX < -flickVelocityPxPerSec)
    val pushedRight = x > containerWidth - pillWidth + stashThresholdPx ||
        (nearestSide == PillEdgeSide.Right && velocityX > flickVelocityPxPerSec)
    val isStashed = pushedLeft || pushedRight

    val targetX = when {
        isStashed && nearestSide == PillEdgeSide.Left -> -(pillWidth - peekWidth)
        isStashed && nearestSide == PillEdgeSide.Right -> containerWidth - peekWidth
        nearestSide == PillEdgeSide.Left -> marginX
        else -> containerWidth - marginX - pillWidth
    }

    var targetY = y.coerceIn(topLimit, bottomLimit)
    if (!isStashed && nearestSide == PillEdgeSide.Left && whiteIslandVisible && targetY > whiteIslandTopLimit) {
        targetY = whiteIslandTopLimit.coerceIn(topLimit, bottomLimit)
    }
    return PillReleaseTarget(
        side = nearestSide,
        targetX = targetX,
        targetY = targetY,
        isStashed = isStashed,
    )
}

private data class QuickInsertChip(
    val kind: PaneInsertKind,
    val labelRes: StringResource,
)

private val QuickInsertChips = listOf(
    QuickInsertChip(PaneInsertKind.Text, Res.string.composition_insert_text),
    QuickInsertChip(PaneInsertKind.Heading2, Res.string.composition_insert_title),
    QuickInsertChip(PaneInsertKind.BulletList, Res.string.composition_insert_list),
    QuickInsertChip(PaneInsertKind.Checklist, Res.string.toolbar_checkbox),
    QuickInsertChip(PaneInsertKind.Table, Res.string.toolbar_table),
    QuickInsertChip(PaneInsertKind.Picture, Res.string.composition_insert_picture),
    QuickInsertChip(PaneInsertKind.Quote, Res.string.toolbar_blockquote),
    QuickInsertChip(PaneInsertKind.Code, Res.string.toolbar_code),
    QuickInsertChip(PaneInsertKind.Section, Res.string.toolbar_collapsed_section),
    QuickInsertChip(PaneInsertKind.NoteLink, Res.string.toolbar_note_link),
    QuickInsertChip(PaneInsertKind.Divider, Res.string.composition_insert_divider),
)

private val IslandHeight = 46.dp
private val IslandMarginX = 14.dp
private val IslandBottomMargin = 14.dp
private val PillWidth = 58.dp
private val PillPeekWidth = 22.dp
private val PillTopMargin = 16.dp

/**
 * Mobile Pretty View floating controls:
 * - Left frosted white island (`☰ • 🔍 • +`) that hides on scroll and expands with a liquid volume spring.
 * - Right draggable accent pill (`⇄`) with magnetic edge-snap, YouTube PiP half-stash, and automatic vanish when the white island expands.
 */
@Composable
fun PrettyViewFloatingIslands(
    state: PrettyViewFloatingBarState,
    actionBarUiState: ActionBarUiState,
    modifier: Modifier = Modifier,
) {
    val isExpanded = state.islandMode != PrettyIslandMode.Compact
    if (isExpanded) {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { state.collapse() },
        )
    }

    val expandProgress = remember { Animatable(0f) }
    val hideProgress = remember { Animatable(0f) }

    LaunchedEffect(state.islandMode) {
        expandProgress.animateTo(
            targetValue = if (state.islandMode != PrettyIslandMode.Compact) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.68f, stiffness = 280f),
        )
    }

    LaunchedEffect(state.isWhiteHiddenByScroll, state.islandMode) {
        val shouldHide = state.islandMode == PrettyIslandMode.Compact && state.isWhiteHiddenByScroll
        hideProgress.animateTo(
            targetValue = if (shouldHide) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val pillWPx = with(density) { PillWidth.toPx() }
        val pillHPx = with(density) { IslandHeight.toPx() }
        val marginXPx = with(density) { IslandMarginX.toPx() }
        val bottomMarginPx = with(density) { IslandBottomMargin.toPx() }
        val peekPx = with(density) { PillPeekWidth.toPx() }
        val topLimitPx = with(density) { PillTopMargin.toPx() }.coerceAtMost((heightPx - pillHPx).coerceAtLeast(0f))
        val bottomLimitPx = (heightPx - bottomMarginPx - pillHPx).coerceAtLeast(topLimitPx)
        val whiteIslandTopLimitPx = (bottomLimitPx - with(density) { (IslandHeight + 12.dp).toPx() }).coerceAtLeast(topLimitPx)
        val stashThresholdPx = with(density) { 8.dp.toPx() }
        val flickVelocityPxPerSec = with(density) { 420.dp.toPx() }

        val scope = rememberCoroutineScope()
        var pillSide by remember { mutableStateOf(PillEdgeSide.Right) }
        var isStashed by remember { mutableStateOf(false) }
        var isDragging by remember { mutableStateOf(false) }
        var draggingOverEdge by remember { mutableStateOf<PillEdgeSide?>(null) }
        var hasInitializedPos by remember { mutableStateOf(false) }
        val pillX = remember { Animatable(0f) }
        val pillY = remember { Animatable(0f) }

        LaunchedEffect(widthPx, heightPx) {
            if (widthPx <= 0f || heightPx <= 0f) return@LaunchedEffect
            if (!hasInitializedPos) {
                pillX.snapTo((widthPx - marginXPx - pillWPx).coerceAtLeast(0f))
                pillY.snapTo(bottomLimitPx)
                hasInitializedPos = true
            } else if (!isDragging) {
                val targetX = when {
                    isStashed && pillSide == PillEdgeSide.Left -> -(pillWPx - peekPx)
                    isStashed && pillSide == PillEdgeSide.Right -> widthPx - peekPx
                    pillSide == PillEdgeSide.Left -> marginXPx
                    else -> (widthPx - marginXPx - pillWPx).coerceAtLeast(0f)
                }
                val whiteVisible = !state.isWhiteHiddenByScroll || state.islandMode != PrettyIslandMode.Compact
                var targetY = pillY.value.coerceIn(topLimitPx, bottomLimitPx)
                if (!isStashed && pillSide == PillEdgeSide.Left && whiteVisible && targetY > whiteIslandTopLimitPx) {
                    targetY = whiteIslandTopLimitPx.coerceIn(topLimitPx, bottomLimitPx)
                }
                pillX.snapTo(targetX)
                pillY.snapTo(targetY)
            }
        }

        // Edge dock indicator while dragging past left/right edge
        EdgeDockIndicator(
            side = draggingOverEdge,
            topPadding = PillTopMargin,
            bottomPadding = IslandBottomMargin,
        )

        // Left frosted white island
        val compactWidth = if (state.canInsertBlocks) 144.dp else 100.dp
        val expandedWidth = (maxWidth - IslandMarginX * 2).coerceAtLeast(compactWidth)
        val tExpand = expandProgress.value.coerceIn(0f, 1f)
        val tHide = hideProgress.value.coerceIn(0f, 1f)
        val currentWidth: Dp = lerp(compactWidth, expandedWidth, tExpand)
        val swell = sin(tExpand * PI).toFloat()
        val hideOffsetPx = tHide * with(density) { 80.dp.toPx() }
        val whiteAlpha = (1f - tHide * 1.15f).coerceIn(0f, 1f)
        val glassSurface = Notee.colors.menuBg.copy(alpha = if (Notee.colors.isDark) 0.94f else 0.96f)

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = IslandMarginX, bottom = IslandBottomMargin)
                .graphicsLayer {
                    translationY = hideOffsetPx
                    alpha = whiteAlpha
                    scaleX = 1f - 0.07f * tHide
                    scaleY = (1f + 0.085f * swell) * (1f - 0.07f * tHide)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .width(currentWidth)
                .height(IslandHeight)
                .shadow(elevation = 8.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(glassSurface)
                .border(1.dp, Notee.colors.menuBorder, CircleShape)
                .drawWithContent {
                    drawContent()
                    if (swell > 0.02f) {
                        val highlight = Color.White.copy(alpha = (0.28f * swell).coerceIn(0f, 0.35f))
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, highlight, Color.Transparent),
                            ),
                        )
                    }
                }
                .semantics { testTag = "pretty_white_island" },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = state.islandMode,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(90)) },
                label = "prettyWhiteIslandMode",
            ) { mode ->
                val modeInteractive = mode == state.islandMode && (mode != PrettyIslandMode.Compact || tHide < 0.5f)
                when (mode) {
                    PrettyIslandMode.Compact -> CompactIslandContent(
                        canInsertBlocks = state.canInsertBlocks,
                        isInteractive = modeInteractive,
                        onOpenDrawer = {
                            actionBarUiState.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
                        },
                        onOpenSearch = { state.openSearch() },
                        onOpenInsert = { state.openInsert() },
                    )
                    PrettyIslandMode.Search -> SearchIslandContent(
                        searchBarUiState = state.searchBarUiState,
                        isInteractive = modeInteractive,
                        onClose = { state.collapse() },
                    )
                    PrettyIslandMode.Insert -> InsertIslandContent(
                        isInteractive = modeInteractive,
                        onPickBlock = { kind ->
                            state.onInsertBlock?.invoke(kind)
                            state.collapse()
                        },
                        onClose = { state.collapse() },
                    )
                }
            }
        }

        // Right draggable PiP accent pill — disappears completely when white island expands
        val vanish = tExpand
        val pillAlpha = (1f - vanish * 1.25f).coerceIn(0f, 1f)
        if (hasInitializedPos && pillAlpha > 0.01f) {
            val vanishOffsetX = if (pillSide == PillEdgeSide.Right) {
                vanish * with(density) { 48.dp.toPx() }
            } else {
                -vanish * with(density) { 48.dp.toPx() }
            }
            val pillScale = 1f - 0.28f * vanish
            val pillShape = when {
                isStashed && pillSide == PillEdgeSide.Right -> RoundedCornerShape(topStart = 23.dp, bottomStart = 23.dp, topEnd = 6.dp, bottomEnd = 6.dp)
                isStashed && pillSide == PillEdgeSide.Left -> RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 23.dp, bottomEnd = 23.dp)
                else -> CircleShape
            }
            val switchLabel = stringResource(Res.string.action_bar_switch_view)
            val latestWidthPx by rememberUpdatedState(widthPx)
            val latestHeightPx by rememberUpdatedState(heightPx)
            val latestBottomLimitPx by rememberUpdatedState(bottomLimitPx)
            val latestWhiteTopLimitPx by rememberUpdatedState(whiteIslandTopLimitPx)
            val latestWhiteVisible by rememberUpdatedState(!state.isWhiteHiddenByScroll && state.islandMode == PrettyIslandMode.Compact)

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (pillX.value + vanishOffsetX).roundToInt(),
                            y = pillY.value.roundToInt(),
                        )
                    }
                    .size(width = PillWidth, height = IslandHeight)
                    .graphicsLayer {
                        alpha = pillAlpha
                        scaleX = pillScale
                        scaleY = pillScale
                    }
                    .notSystemGestures(outset = 8.dp)
                    .shadow(elevation = 8.dp, shape = pillShape, clip = false)
                    .clip(pillShape)
                    .background(Notee.colors.accent)
                    .semantics {
                        testTag = "pretty_accent_pill"
                        contentDescription = switchLabel
                    }
                    .let { base ->
                        if (isExpanded) base
                        else base
                            .pointerInput(Unit) {
                                val velocityTracker = VelocityTracker()
                                detectDragGestures(
                                    onDragStart = {
                                        isDragging = true
                                        velocityTracker.resetTracking()
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        val nextX = (pillX.value + dragAmount.x)
                                            .coerceIn(-(pillWPx - peekPx), latestWidthPx - peekPx)
                                        val nextY = (pillY.value + dragAmount.y)
                                            .coerceIn(topLimitPx, latestBottomLimitPx)
                                        draggingOverEdge = when {
                                            nextX < -2f -> PillEdgeSide.Left
                                            nextX > latestWidthPx - pillWPx + 2f -> PillEdgeSide.Right
                                            else -> null
                                        }
                                        scope.launch {
                                            pillX.snapTo(nextX)
                                            pillY.snapTo(nextY)
                                        }
                                    },
                                    onDragEnd = {
                                        isDragging = false
                                        draggingOverEdge = null
                                        val vx = velocityTracker.calculateVelocity().x
                                        val release = resolvePillRelease(
                                            x = pillX.value,
                                            y = pillY.value,
                                            velocityX = vx,
                                            containerWidth = latestWidthPx,
                                            containerHeight = latestHeightPx,
                                            pillWidth = pillWPx,
                                            pillHeight = pillHPx,
                                            marginX = marginXPx,
                                            topLimit = topLimitPx,
                                            bottomLimit = latestBottomLimitPx,
                                            peekWidth = peekPx,
                                            stashThresholdPx = stashThresholdPx,
                                            flickVelocityPxPerSec = flickVelocityPxPerSec,
                                            whiteIslandVisible = latestWhiteVisible,
                                            whiteIslandTopLimit = latestWhiteTopLimitPx,
                                        )
                                        pillSide = release.side
                                        isStashed = release.isStashed
                                        scope.launch {
                                            launch { pillX.animateTo(release.targetX, spring(dampingRatio = 0.72f, stiffness = 340f)) }
                                            launch { pillY.animateTo(release.targetY, spring(dampingRatio = 0.76f, stiffness = 340f)) }
                                        }
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                        draggingOverEdge = null
                                        val release = resolvePillRelease(
                                            x = pillX.value,
                                            y = pillY.value,
                                            velocityX = 0f,
                                            containerWidth = latestWidthPx,
                                            containerHeight = latestHeightPx,
                                            pillWidth = pillWPx,
                                            pillHeight = pillHPx,
                                            marginX = marginXPx,
                                            topLimit = topLimitPx,
                                            bottomLimit = latestBottomLimitPx,
                                            peekWidth = peekPx,
                                            stashThresholdPx = stashThresholdPx,
                                            flickVelocityPxPerSec = flickVelocityPxPerSec,
                                            whiteIslandVisible = latestWhiteVisible,
                                            whiteIslandTopLimit = latestWhiteTopLimitPx,
                                        )
                                        pillSide = release.side
                                        isStashed = release.isStashed
                                        scope.launch {
                                            launch { pillX.animateTo(release.targetX, spring(dampingRatio = 0.72f, stiffness = 340f)) }
                                            launch { pillY.animateTo(release.targetY, spring(dampingRatio = 0.76f, stiffness = 340f)) }
                                        }
                                    },
                                )
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                            ) {
                                if (isStashed) {
                                    isStashed = false
                                    val unstashX = if (pillSide == PillEdgeSide.Left) marginXPx else latestWidthPx - marginXPx - pillWPx
                                    val unstashY = if (pillSide == PillEdgeSide.Left && latestWhiteVisible && pillY.value > latestWhiteTopLimitPx) {
                                        latestWhiteTopLimitPx.coerceIn(topLimitPx, latestBottomLimitPx)
                                    } else {
                                        pillY.value.coerceIn(topLimitPx, latestBottomLimitPx)
                                    }
                                    scope.launch {
                                        launch { pillX.animateTo(unstashX, spring(dampingRatio = 0.72f, stiffness = 340f)) }
                                        launch { pillY.animateTo(unstashY, spring(dampingRatio = 0.76f, stiffness = 340f)) }
                                    }
                                } else {
                                    actionBarUiState.onActionClick(ActionBarAction.OnToggleSwitchViewButtonClicked)
                                }
                            }
                    },
                contentAlignment = when {
                    isStashed && pillSide == PillEdgeSide.Right -> Alignment.CenterStart
                    isStashed && pillSide == PillEdgeSide.Left -> Alignment.CenterEnd
                    else -> Alignment.Center
                },
            ) {
                when {
                    isStashed && pillSide == PillEdgeSide.Right -> Icon(
                        imageVector = ActionbarIconPack.ChevronLeft,
                        contentDescription = null,
                        tint = Notee.colors.onAccent,
                        modifier = Modifier.padding(start = 4.dp).size(16.dp),
                    )
                    isStashed && pillSide == PillEdgeSide.Left -> Icon(
                        imageVector = ActionbarIconPack.ChevronRight,
                        contentDescription = null,
                        tint = Notee.colors.onAccent,
                        modifier = Modifier.padding(end = 4.dp).size(16.dp),
                    )
                    else -> Icon(
                        imageVector = ActionbarIconPack.Transfer,
                        contentDescription = null,
                        tint = Notee.colors.onAccent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EdgeDockIndicator(
    side: PillEdgeSide?,
    topPadding: Dp,
    bottomPadding: Dp,
) {
    if (side == null) return
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val alignment = if (side == PillEdgeSide.Left) Alignment.CenterStart else Alignment.CenterEnd
        Box(
            modifier = Modifier
                .align(alignment)
                .padding(top = topPadding, bottom = bottomPadding)
                .width(6.dp)
                .height((maxHeight * 0.45f).coerceAtLeast(48.dp))
                .background(
                    color = Notee.colors.accent.copy(alpha = 0.45f),
                    shape = if (side == PillEdgeSide.Left) {
                        RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp)
                    } else {
                        RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)
                    },
                ),
        )
    }
}

@Composable
private fun CompactIslandContent(
    canInsertBlocks: Boolean,
    isInteractive: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenInsert: () -> Unit,
) {
    val drawerDesc = stringResource(Res.string.action_bar_drawer)
    val searchDesc = stringResource(Res.string.searchbar_search_hint)
    val insertDesc = stringResource(Res.string.composition_insert_block)
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        IslandIconButton(
            tag = "pretty_island_drawer",
            description = drawerDesc,
            enabled = isInteractive,
            onClick = onOpenDrawer,
        ) {
            Icon(ActionbarIconPack.Menu2, contentDescription = null, tint = Notee.colors.text, modifier = Modifier.size(19.dp))
        }
        AccentDot()
        IslandIconButton(
            tag = "pretty_island_search",
            description = searchDesc,
            enabled = isInteractive,
            onClick = onOpenSearch,
        ) {
            Icon(NoteeIconPack.Search, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(17.dp))
        }
        if (canInsertBlocks) {
            AccentDot()
            IslandIconButton(
                tag = "pretty_island_insert",
                description = insertDesc,
                enabled = isInteractive,
                onClick = onOpenInsert,
            ) {
                Icon(ActionbarIconPack.Plus, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SearchIslandContent(
    searchBarUiState: SearchBarEditorUiState?,
    isInteractive: Boolean,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    val query = searchBarUiState?.searchBarUiState?.searchFieldValueStateFlow?.collectAsState()?.value ?: ""
    val trailingHint = searchBarUiState?.searchBarUiState?.trailingHintStateFlow?.collectAsState()?.value ?: ""
    val hint = stringResource(Res.string.searchbar_search_hint)
    val prevDesc = stringResource(Res.string.composition_large_previous)
    val nextDesc = stringResource(Res.string.composition_large_next)
    val closeDesc = stringResource(Res.string.drawer_button_close)

    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoteeIconPack.Search, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = hint,
                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = { searchBarUiState?.searchBarUiState?.onSearchBarTextFieldValueChange?.invoke(it) },
                singleLine = true,
                textStyle = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                cursorBrush = SolidColor(Notee.colors.accent),
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .semantics { testTag = "pretty_island_search_input" },
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) { innerTextField() }
                },
            )
        }
        if (trailingHint.isNotEmpty()) {
            Text(
                text = trailingHint,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (query.isNotEmpty() && searchBarUiState != null) {
            IslandIconButton(
                tag = "pretty_island_search_prev",
                description = prevDesc,
                enabled = isInteractive,
                size = 28.dp,
                onClick = { searchBarUiState.onNavigateToNextOrPreviousFoundItemClicked(-1) },
            ) {
                Icon(ActionbarIconPack.ChevronLeft, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(16.dp))
            }
            IslandIconButton(
                tag = "pretty_island_search_next",
                description = nextDesc,
                enabled = isInteractive,
                size = 28.dp,
                onClick = { searchBarUiState.onNavigateToNextOrPreviousFoundItemClicked(1) },
            ) {
                Icon(ActionbarIconPack.ChevronRight, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(16.dp))
            }
        }
        IslandIconButton(
            tag = "pretty_island_close",
            description = closeDesc,
            enabled = isInteractive,
            size = 30.dp,
            onClick = onClose,
        ) {
            Icon(NoteeIconPack.X, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun InsertIslandContent(
    isInteractive: Boolean,
    onPickBlock: (PaneInsertKind) -> Unit,
    onClose: () -> Unit,
) {
    val closeDesc = stringResource(Res.string.drawer_button_close)
    Row(
        modifier = Modifier.fillMaxSize().padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            QuickInsertChips.forEach { chip ->
                val label = stringResource(chip.labelRes)
                Box(
                    modifier = Modifier
                        .semantics { testTag = "pretty_insert_chip_${chip.kind.name}" }
                        .clip(CircleShape)
                        .background(Notee.colors.insetBg)
                        .clickable(enabled = isInteractive, role = Role.Button) { onPickBlock(chip.kind) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = NoteeStyle().copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.text,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        IslandIconButton(
            tag = "pretty_island_close",
            description = closeDesc,
            enabled = isInteractive,
            size = 30.dp,
            onClick = onClose,
        ) {
            Icon(NoteeIconPack.X, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun AccentDot() {
    Box(
        modifier = Modifier
            .size(4.dp)
            .clip(CircleShape)
            .background(Notee.colors.accent),
    )
}

@Composable
private fun IslandIconButton(
    tag: String,
    description: String,
    enabled: Boolean = true,
    size: Dp = 34.dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .semantics {
                testTag = tag
                contentDescription = description
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
