package com.melanoxy.noteelus.feature.editor.twoPaneLayout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.common.CONTENT_ANIMATION_DURATION
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.core.designsystem.theme.LocalNavigationBarBackdrop
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.clearOfTheBottomEdge
import com.melanoxy.noteelus.core.designsystem.theme.reachingTheBottomEdge
import com.melanoxy.noteelus.core.designsystem.theme.slidingIntoTheNavigationStrip
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.utils.keyboardLeavesNoRoom
import com.melanoxy.noteelus.feature.pane.LocalPrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyIslandMode
import com.melanoxy.noteelus.feature.pane.PrettyViewDockedBar
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingIslands
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.ClearFocusWhenDrawerOpens
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.CloseDrawerOnBack
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.LocalIsDrawerOpen
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.MobileDrawerRail
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneEvent
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.keepDrawerOnResize
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.noFocusWhileDrawerClosed
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.noFocusWhileDrawerOpen
import com.melanoxy.noteelus.feature.shell.update.SuppressAppUpdateBanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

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

    LaunchedEffect(true) {
        twoPaneLayoutUiState.twoPaneLayoutEventSharedFlow.collectLatest { event ->
            when (event) {
                is TwoPaneEvent.ToggleDrawerOpening -> {
                    scope.launch {
                        drawerState.open()
                    }
                }
                is TwoPaneEvent.CloseDrawer -> {
                    scope.launch {
                        drawerState.close()
                    }
                }
            }
        }
    }

    // The drawer, with its scrim, reaches down over the strip under the navigation bar to the screen's
    // bottom edge, as the bottom bar does: the strip goes on with what is above it. The screen
    // ends above the strip, or, under a gesture bar, lets the bottom bar slide down into it so that
    // the handle floats in the bar's own bottom margin, and the note takes the height. Réglages, over
    // the screen, hides the bar: it goes back up. Without a backdrop (iOS), these modifiers do nothing
    val backdrop = LocalNavigationBarBackdrop.current
    ModalDrawer(
        // Closed, the drawer waits left of the screen, where a phone on its side has its camera
        // cutout: past the padding it would show there. The clip is after the reach: it goes with
        // the drawer over the strip
        modifier = modifier
            .reachingTheBottomEdge(backdrop)
            .clipToBounds()
            .keepDrawerOnResize(drawerState),
        drawerState = drawerState,
        drawerBackgroundColor = Notee.colors.drawerBg,
        drawerContentColor = Notee.colors.textDefault,
        drawerShape = RoundedCornerShape(
            topEnd = CornerShapeMaxSize,
            bottomEnd = CornerShapeMaxSize,
        ),
        drawerContent = {
            ActionBarDrawerContent(
                actionBarUiState = actionBarUiState,
                drawerState = drawerState,
                scope = scope,
                adaptToSoftKeyboard = adaptToSoftKeyboard,
                beforeFilesIcon = beforeFilesIcon,
                beforeSettingsIcon = beforeSettingsIcon,
            )
        },
        content = {
            val floatingBarState = remember { PrettyViewFloatingBarState() }
            val index by twoPaneLayoutUiState.paneIndexStateFlow.collectAsState()
            val isSoftKeyboardOpen = LocalIsSoftKeyboardOpen.current == true
            val isDrawerOpen by remember(drawerState) {
                derivedStateOf {
                    drawerState.targetValue != DrawerValue.Closed || drawerState.currentValue != DrawerValue.Closed
                }
            }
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
            val windowInfo = LocalWindowInfo.current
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
                    barBackdrop(drawerState, index, areTabletPanes)

                    CompositionLocalProvider(LocalPrettyViewFloatingBarState provides floatingBarState) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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

@Composable
internal fun ActionBarDrawerContent(
    actionBarUiState: ActionBarUiState,
    drawerState: DrawerState,
    scope: CoroutineScope,
    @Suppress("UNUSED_PARAMETER") adaptToSoftKeyboard: Boolean,
    beforeFilesIcon: @Composable RowScope.() -> Unit = {},
    beforeSettingsIcon: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            // The panel reaches down over the strip: what it shows ends where it did
            .clearOfTheBottomEdge(LocalNavigationBarBackdrop.current)
            .fillMaxSize()
            .noFocusWhileDrawerClosed(drawerState),
    ) {
        MobileDrawerRail(
            actionBarUiState = actionBarUiState,
            drawerState = drawerState,
            scope = scope,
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
