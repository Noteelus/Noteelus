package com.melanoxy.noteelus.feature.editor.twoPaneLayout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.common.CONTENT_ANIMATION_DURATION
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.core.designsystem.theme.LocalNavigationBarBackdrop
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.clearOfTheBottomEdge
import com.melanoxy.noteelus.core.designsystem.theme.clearOfTheTopEdge
import com.melanoxy.noteelus.core.designsystem.theme.reachingTheBottomEdge
import com.melanoxy.noteelus.core.designsystem.theme.reachingTheTopEdge
import com.melanoxy.noteelus.core.designsystem.theme.slidingIntoTheNavigationStrip
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.utils.keyboardLeavesNoRoom
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drawer_button_close
import com.melanoxy.noteelus.feature.pane.LocalPrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyIslandMode
import com.melanoxy.noteelus.feature.pane.PrettyViewDockedBar
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingIslands
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.ClearFocusWhenDrawerOpens
import com.melanoxy.noteelus.core.common.window.TabletView
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.CloseDrawerOnBack
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.ClosePanelOnBack
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.LocalIsDrawerOpen
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.MobileDrawerRail
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.MobileRailWidth
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneEvent
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.keepDrawerOnResize
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.noFocusWhile
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.noFocusWhileDrawerClosed
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.noFocusWhileDrawerOpen
import com.melanoxy.noteelus.feature.shell.update.SuppressAppUpdateBanner
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterialApi::class)
@Composable
internal fun MobileTwoPaneLayout(
    modifier: Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
    adaptToSoftKeyboard: Boolean,
    singlePaneContent: (@Composable () -> Unit)? = null,
    // The colours behind the system's bars, from the drawer, the pane shown, and whether a tablet's
    // two panes are what is shown
    barBackdrop: @Composable (DrawerState, Int, Boolean) -> Unit = { _, _, _ -> },
    beforeFilesIcon: @Composable RowScope.() -> Unit = {},
    beforeSettingsIcon: @Composable RowScope.() -> Unit = {},
    // The apps that follow their window (Android, iOS) give this: in a tablet's window the two panes
    // show side by side. None (the web's narrow window) is the phone's one view at a time
    tablet: TabletLayout? = null,
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    ClearFocusWhenDrawerOpens(drawerState)
    CloseDrawerOnBack(drawerState)

    // A tablet has the phone's panel, in one piece, without the drawer. While one pane has the
    // window (the editor alone, the note alone, the Agenda) and the window is wide enough, the
    // panel stands beside it, open or closed as this device left it. While the editor and the
    // note both show, it comes over them, no wider than itself
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val isTabletWindow = tablet?.isTablet == true
    // The view the two panes show, which they say once they are there; unknown without them
    val hasTabletPanes = isTabletWindow && singlePaneContent == null
    var tabletView by remember { mutableStateOf<TabletView?>(null) }
    // The note edge to edge has nothing beside it: the panel comes over it
    var isNoteFullScreen by remember { mutableStateOf(false) }
    LaunchedEffect(hasTabletPanes) {
        if (!hasTabletPanes) {
            tabletView = null
            isNoteFullScreen = false
        }
    }
    val isViewKnown = !hasTabletPanes || tabletView != null
    val showsOnePane = singlePaneContent != null ||
        (tabletView != null && tabletView != TabletView.Both && !isNoteFullScreen)
    val isWideForPanel by remember(windowInfo, density) {
        derivedStateOf { with(density) { windowInfo.containerSize.width.toDp() } >= PanelBesideFromWidth }
    }
    val isPanelBeside = isTabletWindow && showsOnePane && isWideForPanel
    var isPanelDocked by remember { mutableStateOf(tablet?.settings?.isPanelDocked() == true) }
    var isPanelOver by remember { mutableStateOf(false) }
    val isPanelOverOpen = isTabletWindow && !isPanelBeside && isPanelOver
    val latestIsTabletWindow by rememberUpdatedState(isTabletWindow)
    val latestIsPanelBeside by rememberUpdatedState(isPanelBeside)
    fun dockPanel(docked: Boolean) {
        isPanelDocked = docked
        tablet?.settings?.setPanelDocked(docked)
    }
    fun closePanel() {
        if (!latestIsTabletWindow) {
            scope.launch { drawerState.close() }
        } else if (latestIsPanelBeside) {
            dockPanel(false)
        } else {
            isPanelOver = false
        }
    }
    // The panel over the panes covers the editor, as the open drawer does: the keyboard closes
    val focusManager = LocalFocusManager.current
    LaunchedEffect(isPanelOverOpen) {
        if (isPanelOverOpen) focusManager.clearFocus()
    }
    ClosePanelOnBack(isOver = isPanelOverOpen, onClose = { isPanelOver = false })
    // A window that becomes a tablet's with the drawer open: the panel takes over from it, beside
    // or over by the view the panes open on, so once that view is known. A window that goes back
    // to a phone's, or a pane that takes the window, leaves nothing over
    LaunchedEffect(isTabletWindow, isPanelBeside, isViewKnown) {
        if (isTabletWindow && drawerState.targetValue != DrawerValue.Closed) {
            if (!isViewKnown) return@LaunchedEffect
            drawerState.snapTo(DrawerValue.Closed)
            if (isPanelBeside) dockPanel(true) else isPanelOver = true
        } else if (!isTabletWindow || isPanelBeside) {
            isPanelOver = false
        }
    }

    LaunchedEffect(true) {
        twoPaneLayoutUiState.twoPaneLayoutEventSharedFlow.collectLatest { event ->
            when (event) {
                is TwoPaneEvent.ToggleDrawerOpening -> {
                    if (!latestIsTabletWindow) {
                        scope.launch { drawerState.open() }
                    } else if (latestIsPanelBeside) {
                        dockPanel(!isPanelDocked)
                    } else {
                        isPanelOver = !isPanelOver
                    }
                }
                is TwoPaneEvent.OpenDrawer -> {
                    if (!latestIsTabletWindow) {
                        scope.launch { drawerState.open() }
                    } else if (latestIsPanelBeside) {
                        dockPanel(true)
                    } else {
                        isPanelOver = true
                    }
                }
                // A note chosen in the panel: the panel beside the pane stays, the others leave
                is TwoPaneEvent.CloseDrawer -> {
                    if (!latestIsPanelBeside) closePanel()
                }
            }
        }
    }

    // The panel, the same in the drawer, beside a pane and over the two: it goes from one to the
    // other with all it remembers
    val panelContent: @Composable () -> Unit = {
        ActionBarDrawerContent(
            actionBarUiState = actionBarUiState,
            onClose = { closePanel() },
            beforeFilesIcon = beforeFilesIcon,
            beforeSettingsIcon = beforeSettingsIcon,
        )
    }
    val panel = if (tablet == null) panelContent else rememberMovable(panelContent)

    // The drawer, with its scrim, reaches down over the strip under the navigation bar to the screen's
    // bottom edge, as the bottom bar does: the strip goes on with what is above it. The screen
    // ends above the strip, or, under a gesture bar, lets the bottom bar slide down into it so that
    // the handle floats in the bar's own bottom margin, and the note takes the height. Réglages, over
    // the screen, hides the bar: it goes back up. Without a backdrop (iOS), these modifiers do nothing
    val backdrop = LocalNavigationBarBackdrop.current
    // The box is for a tablet's panel over its panes, which lies over all of this, the bars included
    Box(modifier = modifier, propagateMinConstraints = true) {
    ModalDrawer(
        // Closed, the drawer waits left of the screen, where a phone on its side has its camera
        // cutout: past the padding it would show there. The clip is after the reach: it goes with
        // the drawer over the strip
        modifier = Modifier
            .reachingTheBottomEdge(backdrop)
            .clipToBounds()
            .keepDrawerOnResize(drawerState),
        drawerState = drawerState,
        // A tablet's panel is not in the drawer, and no swipe brings an empty one
        gesturesEnabled = !isTabletWindow,
        drawerBackgroundColor = Notee.colors.drawerBg,
        drawerContentColor = Notee.colors.textDefault,
        drawerShape = RoundedCornerShape(
            topEnd = CornerShapeMaxSize,
            bottomEnd = CornerShapeMaxSize,
        ),
        drawerContent = {
            if (!isTabletWindow) Box(
                modifier = Modifier
                    // The panel reaches down over the strip: what it shows ends where it did
                    .clearOfTheBottomEdge(LocalNavigationBarBackdrop.current)
                    .fillMaxSize()
                    .noFocusWhileDrawerClosed(drawerState),
            ) { panel() }
        },
        content = {
            val floatingBarState = remember { PrettyViewFloatingBarState() }
            val index by twoPaneLayoutUiState.paneIndexStateFlow.collectAsState()
            val isSoftKeyboardOpen = LocalIsSoftKeyboardOpen.current == true
            val isDrawerOver by remember(drawerState) {
                derivedStateOf {
                    drawerState.targetValue != DrawerValue.Closed || drawerState.currentValue != DrawerValue.Closed
                }
            }
            val isDrawerOpen = isDrawerOver || isPanelOverOpen
            val latestIsPanelOverOpen by rememberUpdatedState(isPanelOverOpen)
            SuppressAppUpdateBanner(active = isDrawerOpen)
            // A tablet's two panes: the note stays in sight while the editor is the pane in use
            val areTabletPanes = tablet?.isTablet == true && singlePaneContent == null
            LaunchedEffect(index, areTabletPanes) {
                if (index != 1 && !areTabletPanes) floatingBarState.collapse()
            }
            LaunchedEffect(isSoftKeyboardOpen) {
                floatingBarState.isWhiteHiddenByScroll = false
            }

            val hasRoomForPrettyBar = !adaptToSoftKeyboard || !keyboardLeavesNoRoom()
            val shouldDockPrettyBar = isSoftKeyboardOpen || floatingBarState.islandMode != PrettyIslandMode.Compact

            // Where the window can turn from a phone's into a tablet's and back, the two panes go
            // from one arrangement to the other with all they remember
            // Whether this window has been a phone's since the layout opened: until then a tablet
            // opens as it was left (a window not yet measured counts as nothing)
            var wasPhone by remember { mutableStateOf(false) }
            if (tablet != null && !tablet.isTablet && !wasPhone) SideEffect {
                if (windowInfo.containerSize.width > 0) wasPhone = true
            }

            val editorPane = if (tablet == null) firstContent else rememberMovable(firstContent)
            val renderedPane = if (tablet == null) secondContent else rememberMovable(secondContent)

            CompositionLocalProvider(LocalIsDrawerOpen provides isDrawerOpen) {
                Column(
                    modifier = Modifier
                        .slidingIntoTheNavigationStrip(backdrop)
                        .noFocusWhileDrawerOpen(drawerState),
                ) {
                    // Edge to edge, the note's own colour goes on under the system's bars
                    barBackdrop(drawerState, index, areTabletPanes && !isNoteFullScreen)

                    CompositionLocalProvider(LocalPrettyViewFloatingBarState provides floatingBarState) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (isTabletWindow) PanelBeside(isOpen = isPanelBeside && isPanelDocked, hasPanel = isPanelBeside) {
                                if (isPanelBeside) panel()
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .noFocusWhile { latestIsPanelOverOpen },
                            ) {
                            if (singlePaneContent != null) {
                                singlePaneContent()
                            } else if (areTabletPanes && tablet != null) {
                                TabletTwoPanes(
                                    settings = tablet.settings,
                                    paneIndex = index,
                                    onPaneIndexChange = twoPaneLayoutUiState.onPaneIndexChange,
                                    actionBarUiState = actionBarUiState,
                                    floatingBarState = floatingBarState,
                                    hasRoomForBars = hasRoomForPrettyBar,
                                    editor = editorPane,
                                    rendered = renderedPane,
                                    actionBar = actionBar,
                                    opensAsLeft = !wasPhone,
                                    onViewShown = { view, isFullScreen ->
                                        tabletView = view
                                        isNoteFullScreen = isFullScreen
                                    },
                                    // With both panes back, the panel beside them leaves
                                    widthFromPanel = if (isPanelBeside && isPanelDocked) TabletPanelSpace else 0.dp,
                                )
                            } else {
                                SwitchPaneContent(
                                    modifier = Modifier.fillMaxSize(),
                                    index = index,
                                    firstContent = editorPane,
                                    secondContent = renderedPane,
                                )

                                if (index == 1 && hasRoomForPrettyBar && !shouldDockPrettyBar) {
                                    PrettyViewFloatingIslands(
                                        state = floatingBarState,
                                        actionBarUiState = actionBarUiState,
                                    )
                                }
                            }
                            }
                        }
                        }

                        if (singlePaneContent == null && !areTabletPanes && index == 1 && hasRoomForPrettyBar && shouldDockPrettyBar) {
                            PrettyViewDockedBar(
                                state = floatingBarState,
                                actionBarUiState = actionBarUiState,
                                isSoftKeyboardOpen = isSoftKeyboardOpen,
                            )
                        }
                    }

                    // On its side with the keyboard up, the phone has no height to spare for it.
                    // Pretty view uses the floating islands / docked bar above instead of this bottom slab.
                    if (singlePaneContent == null && !areTabletPanes && index == 0 && hasRoomForPrettyBar) Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        actionBar.invoke(actionBarUiState)
                    }
                }
            }
        },
    )
    if (isTabletWindow && !isPanelBeside) PanelOver(
        isOpen = isPanelOverOpen,
        onDismiss = { isPanelOver = false },
        content = panel,
    )
    }
}

// The same content wherever it is called from: moved, it keeps what it remembers (a scroll, a
// field being typed in), where composing it anew would start it again
@Composable
private fun rememberMovable(content: @Composable () -> Unit): @Composable () -> Unit {
    val latest by rememberUpdatedState(content)
    return remember { movableContentOf { latest() } }
}

// How wide a tablet's window must be for the panel to stand beside a pane: the panel, and a pane
// about as wide as a phone
private val PanelBesideFromWidth = 720.dp
private val TabletPanelWidth = 320.dp
// What the panel takes of the window's width beside a pane, its margin with it
private val TabletPanelSpace: Dp = TabletPanelWidth + TabletPaneMargin
private val PanelOverShadow = 16.dp

const val TabletPanelTag = "tablet_panel"

// The phone's panel in one piece: a card on the window's colour like the panes where it stands
// beside one, the drawer's own shape where it comes over them
@Composable
private fun PanelCard(
    isOpen: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(CornerShapeMaxSize),
    isFramed: Boolean = true,
    content: @Composable () -> Unit,
) {
    val latestIsOpen by rememberUpdatedState(isOpen)
    Box(
        modifier = modifier
            .semantics { testTag = TabletPanelTag }
            .clip(shape)
            .background(Notee.colors.drawerBg)
            .then(if (isFramed) Modifier.border(1.dp, Notee.colors.cardBorder, shape) else Modifier)
            // A tap on an empty part of the card is the card's: it never reaches the scrim under it
            .pointerInput(Unit) {}
            // Closed, it is still composed, out of the window, as the drawer's is: it opens as it
            // was left, and nothing in it takes the focus meanwhile
            .noFocusWhile { !latestIsOpen },
    ) { content() }
}

// A tablet's panel beside the pane that has the window: the pane makes room for it. Once the
// panel is no longer its own (both panes show again), it leaves at once: an empty card has
// nothing to slide away
@Composable
private fun PanelBeside(isOpen: Boolean, hasPanel: Boolean, content: @Composable () -> Unit) {
    val shown by animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = if (hasPanel) tween(CONTENT_ANIMATION_DURATION) else snap(),
        label = "panel beside",
    )
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .clipToBounds()
            // As wide as what shows of it: the panel keeps its width and slides in from the left
            .layout { measurable, constraints ->
                val full = TabletPanelSpace.roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = full, maxWidth = full))
                val width = (full * shown).roundToInt()
                layout(width, placeable.height) { placeable.place(width - full, 0) }
            }
            .padding(start = TabletPaneMargin, bottom = TabletPaneMargin),
    ) {
        PanelCard(isOpen = isOpen, modifier = Modifier.fillMaxSize(), content = content)
    }
}

// A tablet's panel over the editor and the note, where the drawer would cover them whole: the
// phone's drawer, no wider than the panel. It holds the window's left edge from the screen's top
// to its bottom, over the status bar and the strip under the navigation bar, and so does its
// scrim: nothing of the window shows around it
@Composable
private fun PanelOver(isOpen: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    // The slide is read where it is drawn: a frame of it redraws the panel and its scrim, and
    // composes nothing
    val shown = animateFloatAsState(if (isOpen) 1f else 0f, tween(CONTENT_ANIMATION_DURATION), label = "panel over")
    val isInSight by remember { derivedStateOf { shown.value > 0f } }
    val backdrop = LocalNavigationBarBackdrop.current
    val shape = RoundedCornerShape(topEnd = CornerShapeMaxSize, bottomEnd = CornerShapeMaxSize)
    val closeLabel = stringResource(Res.string.drawer_button_close)
    // Closed, the panel waits left of the window, where a device on its side may have its camera
    // cutout: past the padding it would show there, and take a touch. The clip is after the two
    // reaches: it goes with the panel over the bars
    Box(Modifier.fillMaxSize().reachingTheBottomEdge(backdrop).reachingTheTopEdge(backdrop).clipToBounds()) {
        if (isOpen || isInSight) Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = shown.value }
                .background(Color.Black.copy(alpha = 0.32f))
                .then(
                    if (isOpen) Modifier
                        // What a screen reader says of the scrim: it closes the panel
                        .semantics { contentDescription = closeLabel }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ) else Modifier,
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(TabletPanelWidth)
                // Closed, it waits left of the window, its shadow with it
                .graphicsLayer { translationX = -(size.width + PanelOverShadow.toPx()) * (1f - shown.value) }
                .shadow(elevation = if (isOpen || isInSight) PanelOverShadow else 0.dp, shape = shape),
        ) {
            PanelCard(isOpen = isOpen, modifier = Modifier.fillMaxSize(), shape = shape, isFramed = false) {
                // The rail's column and its line go on behind the bars, to the screen's two edges
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(MobileRailWidth).fillMaxHeight().background(Notee.colors.windowBg))
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Notee.colors.cardBorder))
                }
                // What it shows starts under the status bar and ends above the strip, as in the drawer
                Box(Modifier.clearOfTheBottomEdge(backdrop).clearOfTheTopEdge(backdrop).fillMaxSize()) { content() }
            }
        }
    }
}

@Composable
internal fun ActionBarDrawerContent(
    actionBarUiState: ActionBarUiState,
    // Closes what holds the panel: the drawer, or the panel itself beside a tablet's panes
    onClose: () -> Unit,
    beforeFilesIcon: @Composable RowScope.() -> Unit = {},
    beforeSettingsIcon: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier = Modifier.fillMaxSize()) {
        MobileDrawerRail(
            actionBarUiState = actionBarUiState,
            onClose = onClose,
            beforeFilesIcon = beforeFilesIcon,
            beforeSettingsIcon = beforeSettingsIcon,
        )
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(1.dp)
                .background(Notee.colors.cardBorder),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Notee.colors.drawerBg),
        ) {
            actionBarUiState.explorerContent.invoke(actionBarUiState)
        }
    }
}

@Composable
internal fun SwitchPaneContent(
    modifier: Modifier,
    index: Int,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        AnimatedContent(
            modifier = Modifier.fillMaxSize(),
            targetState = index,
            transitionSpec = {
                if (targetState > initialState) {
                    slideInHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        initialOffsetX = { fullWidth -> fullWidth },
                    ) togetherWith slideOutHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        targetOffsetX = { fullWidth -> -fullWidth },
                    )
                } else {
                    slideInHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        initialOffsetX = { fullWidth -> -fullWidth },
                    ) togetherWith slideOutHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        targetOffsetX = { fullWidth -> fullWidth },
                    )
                }
            },
            label = "",
        ) { targetState ->
            if (targetState == 0) firstContent.invoke() else secondContent.invoke()
        }
    }
}
