package com.melanoxy.noteelus.feature.comic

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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_bar_drawer
import com.melanoxy.noteelus.core.resources.comic_hidden_lock_now
import com.melanoxy.noteelus.core.resources.comic_library_import
import com.melanoxy.noteelus.core.resources.comic_library_search_hint
import com.melanoxy.noteelus.core.resources.comic_library_sort_progress
import com.melanoxy.noteelus.core.resources.comic_library_sort_recent
import com.melanoxy.noteelus.core.resources.comic_library_sort_title
import com.melanoxy.noteelus.core.resources.comic_library_sort_updated
import com.melanoxy.noteelus.core.resources.comic_library_view_grid
import com.melanoxy.noteelus.core.resources.comic_library_view_list
import com.melanoxy.noteelus.core.resources.comic_library_view_folders
import com.melanoxy.noteelus.core.resources.comic_library_view_stats
import com.melanoxy.noteelus.core.resources.comic_reading_order_short_label
import com.melanoxy.noteelus.core.resources.comic_sources_button
import com.melanoxy.noteelus.core.resources.drawer_button_close
import com.melanoxy.noteelus.core.resources.top_bar_quick_actions
import com.melanoxy.noteelus.data.update.advertisedUpdate
import com.melanoxy.noteelus.feature.shell.update.AppUpdateBadgeDot
import com.melanoxy.noteelus.feature.shell.update.LocalAppUpdater
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal enum class ComicIslandMode { Compact, Search, Actions }

/**
 * Scroll and expansion state for the mobile floating island in the Comic Library,
 * matching the feel and hysteresis of PrettyViewFloatingBarState.
 */
@Stable
internal class ComicLibraryFloatingIslandState {
    var mode by mutableStateOf(ComicIslandMode.Compact)
    var isHiddenByScroll by mutableStateOf(false)

    private var accumDownPx = 0f
    private var accumUpPx = 0f

    fun onScrollDelta(
        deltaY: Float,
        isAtTop: Boolean,
        isAtBottom: Boolean,
        keepVisible: Boolean = false,
        hideThresholdPx: Float = 28f,
        showThresholdPx: Float = 14f,
    ) {
        if (mode != ComicIslandMode.Compact || keepVisible) {
            isHiddenByScroll = false
            accumDownPx = 0f
            accumUpPx = 0f
            return
        }
        if (isAtTop || isAtBottom) {
            isHiddenByScroll = false
            accumDownPx = 0f
            accumUpPx = 0f
            return
        }
        if (deltaY < 0f) {
            accumDownPx += -deltaY
            accumUpPx = 0f
            if (accumDownPx >= hideThresholdPx) isHiddenByScroll = true
        } else if (deltaY > 0f) {
            accumUpPx += deltaY
            accumDownPx = 0f
            if (accumUpPx >= showThresholdPx) isHiddenByScroll = false
        }
    }

    fun openSearch() {
        isHiddenByScroll = false
        mode = ComicIslandMode.Search
    }

    fun openActions() {
        isHiddenByScroll = false
        mode = ComicIslandMode.Actions
    }

    fun collapse() {
        mode = ComicIslandMode.Compact
    }
}

private val ComicIslandHeight = 58.dp
private val ComicIslandMarginX = 14.dp
private val ComicIslandBottomMargin = 16.dp

/**
 * Mobile floating frosted island for the Comic Library, matching the rendered note's
 * floating island (`☰ • 🔍 • +`) with liquid-spring expansion into Search and Actions modes.
 */
@Composable
internal fun ComicLibraryFloatingIsland(
    state: ComicLibraryFloatingIslandState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    sortOrder: ComicLibrarySort,
    onCycleSort: () -> Unit,
    displayLayout: ComicLibraryDisplayLayout,
    onToggleDisplayLayout: () -> Unit,
    viewMode: ComicLibraryViewMode,
    onToggleViewMode: () -> Unit,
    onOpenDrawer: (() -> Unit)?,
    onImportComics: (() -> Unit)?,
    onManageSources: (() -> Unit)?,
    onOpenReadingOrders: (() -> Unit)? = null,
    onLockHidden: (() -> Unit)? = null,
    onOpenStats: (() -> Unit)? = null,
    statsActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isExpanded = state.mode != ComicIslandMode.Compact
    if (isExpanded) {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { state.collapse() },
        )
    }

    val expandProgress = remember { Animatable(if (isExpanded) 1f else 0f) }
    val hideProgress = remember { Animatable(0f) }

    LaunchedEffect(state.mode) {
        launch {
            expandProgress.animateTo(
                targetValue = if (state.mode != ComicIslandMode.Compact) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 280f),
            )
        }
    }

    LaunchedEffect(state.isHiddenByScroll, state.mode, searchQuery) {
        val shouldHide = state.mode == ComicIslandMode.Compact && state.isHiddenByScroll && searchQuery.isBlank()
        hideProgress.animateTo(
            targetValue = if (shouldHide) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val compactWidth = if (onOpenDrawer != null) 196.dp else 136.dp
        val expandedWidth = (maxWidth - ComicIslandMarginX * 2).coerceAtLeast(compactWidth)
        val tExpand = expandProgress.value.coerceIn(0f, 1f)
        val tHide = hideProgress.value.coerceIn(0f, 1f)
        val currentWidth: Dp = lerp(compactWidth, expandedWidth, tExpand)
        val islandShape = RoundedCornerShape(ComicIslandHeight / 2)
        val swell = sin(tExpand * PI).toFloat()
        val hideOffsetPx = tHide * with(density) { 80.dp.toPx() }
        val islandAlpha = (1f - tHide * 1.15f).coerceIn(0f, 1f)
        val colors = Notee.colors
        val centered = onOpenDrawer == null
        val glassSurface = (if (colors.isDark) colors.menuBg else colors.cardBg).copy(alpha = 0.97f)
        val islandBorder = if (colors.isDark) Color.White.copy(alpha = 0.12f) else colors.menuBorder

        Box(
            modifier = Modifier
                .align(if (centered) Alignment.BottomCenter else Alignment.BottomStart)
                .padding(
                    start = if (centered) 0.dp else ComicIslandMarginX,
                    bottom = if (centered) 14.dp else ComicIslandBottomMargin,
                )
                .graphicsLayer {
                    translationY = hideOffsetPx
                    alpha = islandAlpha
                    scaleX = 1f - 0.07f * tHide
                    scaleY = (1f + 0.085f * swell) * (1f - 0.07f * tHide)
                    transformOrigin = TransformOrigin(if (centered) 0.5f else 0f, 0.5f)
                }
                .width(currentWidth)
                .height(ComicIslandHeight)
                .shadow(elevation = 10.dp, shape = islandShape, clip = false)
                .clip(islandShape)
                .background(glassSurface)
                .border(1.dp, islandBorder, islandShape)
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
                .semantics { testTag = "comic_floating_island" },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = state.mode,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(90)) },
                label = "comicFloatingIslandMode",
            ) { mode ->
                val modeInteractive = mode == state.mode && (mode != ComicIslandMode.Compact || tHide < 0.5f)
                when (mode) {
                    ComicIslandMode.Compact -> ComicCompactIslandContent(
                        hasSearchQuery = searchQuery.isNotBlank(),
                        isInteractive = modeInteractive,
                        onOpenDrawer = onOpenDrawer,
                        onOpenSearch = { state.openSearch() },
                        onOpenActions = { state.openActions() },
                    )
                    ComicIslandMode.Search -> ComicSearchIslandContent(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        isInteractive = modeInteractive,
                        onClose = {
                            if (searchQuery.isNotEmpty()) {
                                onSearchQueryChange("")
                            }
                            state.collapse()
                        },
                    )
                    ComicIslandMode.Actions -> ComicActionsIslandContent(
                        sortOrder = sortOrder,
                        displayLayout = displayLayout,
                        viewMode = viewMode,
                        isInteractive = modeInteractive,
                        onImportComics = onImportComics?.let { action ->
                            {
                                state.collapse()
                                action()
                            }
                        },
                        onManageSources = onManageSources?.let { action ->
                            {
                                state.collapse()
                                action()
                            }
                        },
                        onOpenReadingOrders = onOpenReadingOrders?.let { action ->
                            {
                                state.collapse()
                                action()
                            }
                        },
                        onLockHidden = onLockHidden?.let { action ->
                            {
                                state.collapse()
                                action()
                            }
                        },
                        onOpenStats = onOpenStats?.let { action ->
                            {
                                state.collapse()
                                action()
                            }
                        },
                        statsActive = statsActive,
                        onCycleSort = onCycleSort,
                        onToggleDisplayLayout = onToggleDisplayLayout,
                        onToggleViewMode = onToggleViewMode,
                        onClose = { state.collapse() },
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicCompactIslandContent(
    hasSearchQuery: Boolean,
    isInteractive: Boolean,
    onOpenDrawer: (() -> Unit)?,
    onOpenSearch: () -> Unit,
    onOpenActions: () -> Unit,
) {
    val colors = Notee.colors
    val drawerDesc = stringResource(Res.string.action_bar_drawer)
    val searchDesc = stringResource(Res.string.comic_library_search_hint)
    val actionsDesc = stringResource(Res.string.top_bar_quick_actions)
    val hasUpdate = LocalAppUpdater.current?.state?.collectAsState()?.value?.advertisedUpdate != null

    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        if (onOpenDrawer != null) {
            ComicIslandIconButton(
                tag = "comic_island_drawer",
                description = drawerDesc,
                enabled = isInteractive,
                onClick = onOpenDrawer,
            ) {
                Box {
                    Icon(
                        imageVector = ActionbarIconPack.Menu2,
                        contentDescription = null,
                        tint = colors.text,
                        modifier = Modifier.size(24.dp),
                    )
                    if (hasUpdate) {
                        AppUpdateBadgeDot(
                            ringColor = colors.cardBg,
                            modifier = Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp),
                        )
                    }
                }
            }
            ComicAccentDot()
        }
        ComicIslandIconButton(
            tag = "comic_island_search",
            description = searchDesc,
            enabled = isInteractive,
            onClick = onOpenSearch,
        ) {
            Box {
                Icon(
                    imageVector = NoteeIconPack.Search,
                    contentDescription = null,
                    tint = if (hasSearchQuery) colors.accent else colors.icon,
                    modifier = Modifier.size(22.dp),
                )
                if (hasSearchQuery) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.accent),
                    )
                }
            }
        }
        ComicAccentDot()
        ComicIslandIconButton(
            tag = "comic_island_actions",
            description = actionsDesc,
            enabled = isInteractive,
            onClick = onOpenActions,
        ) {
            Icon(
                imageVector = ActionbarIconPack.Plus,
                contentDescription = null,
                tint = colors.icon,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun ComicSearchIslandContent(
    query: String,
    onQueryChange: (String) -> Unit,
    isInteractive: Boolean,
    onClose: () -> Unit,
) {
    val colors = Notee.colors
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    val hint = stringResource(Res.string.comic_library_search_hint)
    val closeDesc = stringResource(Res.string.drawer_button_close)

    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = NoteeIconPack.Search,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = hint,
                    style = NoteeStyle().copy(fontSize = 15.sp, color = colors.textMuted),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = NoteeStyle().copy(fontSize = 15.sp, color = colors.text),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .semantics { testTag = "comic_island_search_input" },
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) { innerTextField() }
                },
            )
        }
        ComicIslandIconButton(
            tag = "comic_island_close",
            description = closeDesc,
            enabled = isInteractive,
            size = 42.dp,
            onClick = onClose,
        ) {
            Icon(
                imageVector = NoteeIconPack.X,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ComicActionsIslandContent(
    sortOrder: ComicLibrarySort,
    displayLayout: ComicLibraryDisplayLayout,
    viewMode: ComicLibraryViewMode,
    isInteractive: Boolean,
    onImportComics: (() -> Unit)?,
    onManageSources: (() -> Unit)?,
    onOpenReadingOrders: (() -> Unit)? = null,
    onLockHidden: (() -> Unit)? = null,
    onOpenStats: (() -> Unit)? = null,
    statsActive: Boolean = false,
    onCycleSort: () -> Unit,
    onToggleDisplayLayout: () -> Unit,
    onToggleViewMode: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = Notee.colors
    val closeDesc = stringResource(Res.string.drawer_button_close)
    val sortLabel = stringResource(
        when (sortOrder) {
            ComicLibrarySort.RECENT -> Res.string.comic_library_sort_recent
            ComicLibrarySort.UPDATED -> Res.string.comic_library_sort_updated
            ComicLibrarySort.TITLE_AZ -> Res.string.comic_library_sort_title
            ComicLibrarySort.PROGRESS -> Res.string.comic_library_sort_progress
        },
    )
    val layoutIsGrid = displayLayout == ComicLibraryDisplayLayout.GRID
    val layoutLabel = stringResource(
        if (layoutIsGrid) Res.string.comic_library_view_list else Res.string.comic_library_view_grid,
    )

    Row(
        modifier = Modifier.fillMaxSize().padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (onImportComics != null) {
                ComicIslandChip(
                    tag = "comic_island_chip_import",
                    icon = ActionbarIconPack.Plus,
                    iconTint = colors.accent,
                    label = stringResource(Res.string.comic_library_import),
                    enabled = isInteractive,
                    onClick = onImportComics,
                )
            }
            if (onOpenReadingOrders != null) {
                ComicIslandChip(
                    tag = "comic_island_chip_reading_orders",
                    icon = ComicReadingOrderIcon,
                    iconTint = colors.text,
                    label = stringResource(Res.string.comic_reading_order_short_label),
                    enabled = isInteractive,
                    onClick = onOpenReadingOrders,
                )
            }
            if (onOpenStats != null) {
                ComicIslandChip(
                    tag = "comic_island_chip_stats",
                    icon = ComicStatsIcon,
                    iconTint = if (statsActive) colors.accent else colors.text,
                    label = stringResource(Res.string.comic_library_view_stats),
                    highlighted = statsActive,
                    enabled = isInteractive,
                    onClick = onOpenStats,
                )
            }
            if (onLockHidden != null) {
                ComicIslandChip(
                    tag = "comic_island_chip_lock_hidden",
                    icon = ComicEyeOffIcon,
                    iconTint = colors.accent,
                    label = stringResource(Res.string.comic_hidden_lock_now),
                    enabled = isInteractive,
                    onClick = onLockHidden,
                )
            }
            if (onManageSources != null) {
                ComicIslandChip(
                    tag = "comic_island_chip_sources",
                    icon = ActionbarIconPack.Settings,
                    iconTint = colors.text,
                    label = stringResource(Res.string.comic_sources_button),
                    enabled = isInteractive,
                    onClick = onManageSources,
                )
            }
            ComicIslandChip(
                tag = "comic_island_chip_sort",
                icon = ComicSortIcon,
                iconTint = colors.text,
                label = sortLabel,
                enabled = isInteractive,
                onClick = onCycleSort,
            )
            ComicIslandChip(
                tag = "comic_island_chip_layout",
                icon = if (layoutIsGrid) ComicListViewIcon else ComicPageGridIcon,
                iconTint = colors.text,
                label = layoutLabel,
                enabled = isInteractive,
                onClick = onToggleDisplayLayout,
            )
        }
        Spacer(Modifier.width(6.dp))
        ComicIslandIconButton(
            tag = "comic_island_close",
            description = closeDesc,
            enabled = isInteractive,
            size = 40.dp,
            onClick = onClose,
        ) {
            Icon(
                imageVector = NoteeIconPack.X,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun ComicIslandChip(
    tag: String,
    icon: ImageVector,
    iconTint: Color,
    label: String,
    enabled: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val chipBg = when {
        highlighted -> colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.14f)
        colors.isDark -> Color.White.copy(alpha = 0.09f)
        else -> colors.insetBg
    }
    Row(
        modifier = Modifier
            .height(38.dp)
            .semantics { testTag = tag }
            .clip(CircleShape)
            .background(chipBg)
            .focusProperties { canFocus = false }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (highlighted) colors.accent else colors.text,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ComicAccentDot() {
    Box(
        modifier = Modifier
            .size(5.dp)
            .clip(CircleShape)
            .background(Notee.colors.accent),
    )
}

@Composable
private fun ComicIslandIconButton(
    tag: String,
    description: String,
    enabled: Boolean = true,
    size: Dp = 48.dp,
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
            .focusProperties { canFocus = false }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
