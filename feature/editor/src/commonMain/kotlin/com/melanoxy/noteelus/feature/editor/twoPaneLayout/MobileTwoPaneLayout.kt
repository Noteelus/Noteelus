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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.key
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
import com.melanoxy.noteelus.core.designsystem.utils.DrawerSwipeSuppressionState
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.utils.LocalSuppressDrawerSwipe
import com.melanoxy.noteelus.core.designsystem.utils.keyboardLeavesNoRoom
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drawer_button_close
import com.melanoxy.noteelus.feature.pane.LocalPrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyIslandMode
import com.melanoxy.noteelus.feature.pane.PrettyViewDockedBar
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingIslands
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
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

    // A tablet has the phone's panel without the drawer: its rail holds the window's left edge,
    // and its list comes and goes beside it. While one pane has the window (the editor alone, the
    // note alone, the Agenda) and the window is wide enough, the list stands beside that pane,
    // open or closed as this device left it. While the editor and the note both show, it comes
    // over them, no wider than itself
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val isTabletWindow = tablet?.isTablet == true
    // The view the two panes show, which they say once they are there; unknown without them
    val hasTabletPanes = isTabletWindow && singlePaneContent == null
    var tabletView by remember { mutableStateOf<TabletView?>(null) }
    // The note edge to edge has nothing beside it: the rail leaves, and the list comes over it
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
    // How much of the list beside a pane shows, 0 to 1. Once the list is no longer its own (both
    // panes show again), it leaves at once: an empty card has nothing to slide away
    val panelBesideShown = key(isTabletWindow) {
        animateFloatAsState(
            targetValue = if (isPanelBeside && isPanelDocked) 1f else 0f,
            animationSpec = if (isPanelBeside) tween(CONTENT_ANIMATION_DURATION) else snap(),
            label = "panel beside",
        )
    }
    // How much of the rail shows, 0 to 1: all of it, but beside the note edge to edge
    val showsRail = isTabletWindow && !isNoteFullScreen
    val railShown = key(isTabletWindow) {
        animateFloatAsState(
            targetValue = if (showsRail) 1f else 0f,
            animationSpec = tween(CONTENT_ANIMATION_DURATION),
            label = "tablet rail",
        )
    }
    val isRailInSight by remember(railShown) { derivedStateOf { railShown.value > 0f } }
    // What the rail and the list take of the two panes' width, now and in the view they are going
    // to: they lay what they show out for the width they are going to
    val latestPanelBesideShown by rememberUpdatedState(panelBesideShown)
    val latestRailShown by rememberUpdatedState(railShown)
    val canPanelBeBeside by rememberUpdatedState(isTabletWindow && isWideForPanel && isPanelDocked)
    val panelBesideSpace = remember(density) {
        val list = with(density) { TabletPanelSpace.roundToPx() }
        val rail = with(density) { TabletRailSpace.roundToPx() }
        PanelBesideSpace(
            now = { (list * latestPanelBesideShown.value).roundToInt() + (rail * latestRailShown.value).roundToInt() },
            there = { onePane, edgeToEdge ->
                if (edgeToEdge) 0 else rail + if (onePane && canPanelBeBeside) list else 0
            },
        )
    }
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
    fun openPanel() {
        if (latestIsPanelBeside) dockPanel(true) else isPanelOver = true
    }
    // Whether the list shows, beside a pane or over the two: what the rail's first button tells
    val isListOpen = if (isPanelBeside) isPanelDocked else isPanelOver
    // The list over the panes covers the editor, as the open drawer does: the keyboard closes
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

    // A tablet's rail: at the window's edge, and with the list where the window shows none
    val rail: @Composable () -> Unit = {
        MobileDrawerRail(
            actionBarUiState = actionBarUiState,
            onClose = { closePanel() },
            beforeFilesIcon = beforeFilesIcon,
            beforeSettingsIcon = beforeSettingsIcon,
            isListOpen = isListOpen,
            // As the phone's bottom bar opens the drawer
            onMenu = { actionBarUiState.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked) },
            onShowList = { openPanel() },
        )
    }
    // The list of notes, the same in the drawer, beside a pane and over the two: it goes from one
    // to the other with all it remembers
    val listContent: @Composable () -> Unit = { PanelList(actionBarUiState) }
    val list = if (tablet == null) listContent else rememberMovable(listContent)

    // The drawer, with its scrim, reaches down over the strip under the navigation bar to the screen's
    // bottom edge, as the bottom bar does: the strip goes on with what is above it. The screen
    // ends above the strip, or, under a gesture bar, lets the bottom bar slide down into it so that
    // the handle floats in the bar's own bottom margin, and the note takes the height. Réglages, over
    // the screen, hides the bar: it goes back up. Without a backdrop (iOS), these modifiers do nothing
    val backdrop = LocalNavigationBarBackdrop.current
    val isSoftKeyboardOpen = LocalIsSoftKeyboardOpen.current == true
    val drawerSwipeSuppression = remember { DrawerSwipeSuppressionState() }
    ModalDrawer(
        // Closed, the drawer waits left of the screen, where a phone on its side has its camera
        // cutout: past the padding it would show there. The clip is after the reach: it goes with
        // the drawer over the strip. On a tablet it goes on over the status bar too, where the list
        // over the panes reaches, and what it holds starts where it did
        modifier = modifier
            .reachingTheBottomEdge(backdrop)
            .then(
                if (isTabletWindow) Modifier.reachingTheTopEdge(backdrop).clipToBounds().clearOfTheTopEdge(backdrop)
                else Modifier.clipToBounds()
            )
            .keepDrawerOnResize(drawerState),
        drawerState = drawerState,
        // A tablet's rail and list are not in the drawer, and no swipe brings an empty one.
        // While editing (keyboard open) or selecting text on touch, suppress swipe-to-open so the
        // drawer never steals drags on left-edge selection handles.
        gesturesEnabled = !isTabletWindow && (drawerState.isOpen || (!isSoftKeyboardOpen && !drawerSwipeSuppression.isSuppressed)),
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
            ) {
                ActionBarDrawerContent(
                    actionBarUiState = actionBarUiState,
                    onClose = { closePanel() },
                    beforeFilesIcon = beforeFilesIcon,
                    beforeSettingsIcon = beforeSettingsIcon,
                    list = list,
                )
            }
        },
        content = {
            val floatingBarState = remember { PrettyViewFloatingBarState() }
            val index by twoPaneLayoutUiState.paneIndexStateFlow.collectAsState()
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

            CompositionLocalProvider(
                LocalIsDrawerOpen provides isDrawerOpen,
                LocalSuppressDrawerSwipe provides drawerSwipeSuppression,
            ) {
                Column(
                    modifier = Modifier
                        .slidingIntoTheNavigationStrip(backdrop)
                        .noFocusWhileDrawerOpen(drawerState),
                ) {
                    // Edge to edge, the note's own colour goes on under the system's bars
                    barBackdrop(drawerState, index, areTabletPanes && !isNoteFullScreen)

                    CompositionLocalProvider(LocalPrettyViewFloatingBarState provides floatingBarState) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        // A tablet's rail and cards stand on the window's own colour
                        Row(modifier = Modifier.fillMaxSize().then(if (isTabletWindow) Modifier.background(Notee.colors.windowBg) else Modifier)) {
                            if (isTabletWindow && (showsRail || isRailInSight)) TabletRail(shown = { railShown.value }, content = rail)
                            if (isTabletWindow) PanelBeside(isOpen = isPanelBeside && isPanelDocked, shown = { panelBesideShown.value }) {
                                if (isPanelBeside) list()
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Box(modifier = Modifier.fillMaxSize().noFocusWhile { latestIsPanelOverOpen }) {
                            if (singlePaneContent != null) {
                                // Beside the rail, a screen alone keeps a card's margin from it
                                Box(Modifier.padding(start = if (isTabletWindow) TabletPaneMargin else 0.dp)) { singlePaneContent() }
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
                                    opensAsLeft = !wasPhone,
                                    onViewShown = { view, isFullScreen ->
                                        tabletView = view
                                        isNoteFullScreen = isFullScreen
                                    },
                                    // With both panes back, the list beside them leaves
                                    panel = panelBesideSpace,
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
                            if (isTabletWindow && !isPanelBeside) PanelOver(
                                isOpen = isPanelOverOpen,
                                onDismiss = { isPanelOver = false },
                                // Edge to edge the window has no rail: the list brings it
                                rail = if (showsRail) null else rail,
                                list = list,
                            )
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
}

// The same content wherever it is called from: moved, it keeps what it remembers (a scroll, a
// field being typed in), where composing it anew would start it again
@Composable
private fun rememberMovable(content: @Composable () -> Unit): @Composable () -> Unit {
    val latest by rememberUpdatedState(content)
    return remember { movableContentOf { latest() } }
}

// How wide a tablet's window must be for the list to stand beside a pane: the rail, the list, and
// a pane about as wide as a phone
private val PanelBesideFromWidth = 720.dp
// The list's card: with the rail, as wide as the phone's panel
private val TabletPanelWidth = 264.dp
// What the list takes of the window's width beside a pane, its margin with it
private val TabletPanelSpace: Dp = TabletPanelWidth + TabletPaneMargin
// What the rail's column keeps free right of its widest capsule
private val TabletRailMargin = 7.dp
// What the rail takes of the window's width: up to the edge of that capsule. What stands beside it
// brings a margin of its own, so a card is as far from the rail's capsules as from another card
private val TabletRailSpace: Dp = MobileRailWidth - TabletRailMargin
private val PanelOverShadow = 16.dp

const val TabletPanelTag = "tablet_panel"

// A tablet's list of notes: beside a pane, a card on the window's colour like the panes; over the
// two panes, the drawer's sheet, in one piece with the rail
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

// A tablet's rail, at the window's left edge whatever shows beside it. It leaves to the left as
// [shown] goes from 1 to 0, and what is beside it takes its place
@Composable
private fun TabletRail(shown: () -> Float, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .layout { measurable, constraints ->
                val own = MobileRailWidth.roundToPx()
                val space = TabletRailSpace.roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = own, maxWidth = own))
                val width = (space * shown()).roundToInt()
                layout(width, placeable.height) { placeable.place(width - space, 0) }
            }
            // Its last button ends where the cards do
            .padding(bottom = TabletPaneMargin),
    ) { content() }
}

// A tablet's list beside the pane that has the window: the pane makes room for it, as much as
// [shown] of the list, 0 to 1
@Composable
private fun PanelBeside(isOpen: Boolean, shown: () -> Float, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .clipToBounds()
            // As wide as what shows of it: the list keeps its width and slides in from the rail
            .layout { measurable, constraints ->
                val full = TabletPanelSpace.roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = full, maxWidth = full))
                val width = (full * shown()).roundToInt()
                layout(width, placeable.height) { placeable.place(width - full, 0) }
            }
            .padding(start = TabletPaneMargin, bottom = TabletPaneMargin),
    ) {
        PanelCard(isOpen = isOpen, modifier = Modifier.fillMaxSize(), content = content)
    }
}

// A tablet's list over the editor and the note, which beside them would leave them too little
// room. It is the phone's open drawer, in one piece with the rail and no card (« quand le left
// panel est flottant il y a un petit gap autour du panel, il est mal intégré »): against the rail,
// their line between them, from the screen's top edge to its bottom edge over the system's bars,
// its right corners rounded, a shadow and no border, with a scrim on what it leaves in sight. The
// rail stays in reach beside it. Where the window shows no rail (the note edge to edge), the list
// brings [rail] with it
@Composable
private fun PanelOver(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    rail: (@Composable () -> Unit)?,
    list: @Composable () -> Unit,
) {
    // The slide is read where it is drawn: a frame of it redraws the list and its scrim, and
    // composes nothing
    val shown = animateFloatAsState(if (isOpen) 1f else 0f, tween(CONTENT_ANIMATION_DURATION), label = "panel over")
    val isInSight by remember { derivedStateOf { shown.value > 0f } }
    val backdrop = LocalNavigationBarBackdrop.current
    val shape = RoundedCornerShape(topEnd = CornerShapeMaxSize, bottomEnd = CornerShapeMaxSize)
    val closeLabel = stringResource(Res.string.drawer_button_close)
    // What the sheet has left of its line: the rail itself, or the rest of the column of the rail
    // that stands in the window, which ends inside the panes' room
    val railPart = if (rail != null) MobileRailWidth else TabletRailMargin
    // Closed, the list waits left of the panes, behind the rail: nothing of it is drawn there, and
    // it takes no touch. The clip is after the two reaches: it goes with the list over the bars
    Box(Modifier.fillMaxSize().reachingTheBottomEdge(backdrop).reachingTheTopEdge(backdrop).clipToBounds()) {
        if (isOpen || isInSight) Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = railPart)
                .graphicsLayer { alpha = shown.value }
                .background(Color.Black.copy(alpha = 0.32f))
                .then(
                    if (isOpen) Modifier
                        // What a screen reader says of the scrim: it closes the list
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
                .width(railPart + TabletPanelWidth)
                // Closed, it waits left of the panes, its shadow with it
                .graphicsLayer { translationX = -(size.width + PanelOverShadow.toPx()) * (1f - shown.value) }
                .shadow(elevation = if (isOpen || isInSight) PanelOverShadow else 0.dp, shape = shape),
        ) {
            PanelCard(isOpen = isOpen, modifier = Modifier.fillMaxSize(), shape = shape, isFramed = false) {
                // The rail's column and its line go on behind the bars, to the screen's two edges
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(railPart).fillMaxHeight().background(Notee.colors.windowBg))
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Notee.colors.cardBorder))
                }
                // What it shows starts under the status bar and ends above the strip, as in the drawer
                Row(Modifier.clearOfTheBottomEdge(backdrop).clearOfTheTopEdge(backdrop).fillMaxSize()) {
                    Box(Modifier.width(railPart).fillMaxHeight()) { if (rail != null) rail() }
                    Spacer(Modifier.width(1.dp))
                    Box(Modifier.weight(1f).fillMaxHeight()) { list() }
                }
            }
        }
    }
}

@Composable
internal fun ActionBarDrawerContent(
    actionBarUiState: ActionBarUiState,
    // Closes the drawer that holds the panel
    onClose: () -> Unit,
    beforeFilesIcon: @Composable RowScope.() -> Unit = {},
    beforeSettingsIcon: @Composable RowScope.() -> Unit = {},
    list: @Composable () -> Unit = { PanelList(actionBarUiState) },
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
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { list() }
    }
}

// The list of notes with what stands around it: the search, the spaces
@Composable
private fun PanelList(actionBarUiState: ActionBarUiState) {
    Column(modifier = Modifier.fillMaxSize().background(Notee.colors.drawerBg)) {
        actionBarUiState.explorerContent.invoke(actionBarUiState)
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
