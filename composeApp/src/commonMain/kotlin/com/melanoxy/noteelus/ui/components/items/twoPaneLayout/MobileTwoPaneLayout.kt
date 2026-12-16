package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.update.advertisedUpdate
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.screens.settings.AppUpdateBadgeDot
import com.melanoxy.noteelus.ui.screens.settings.AppUpdateDrawerCard
import com.melanoxy.noteelus.ui.screens.settings.LocalAppUpdater
import com.melanoxy.noteelus.ui.screens.settings.SuppressAppUpdateBanner
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionPanel
import com.melanoxy.noteelus.ui.components.items.actionBar.AgendaEntryIcon
import com.melanoxy.noteelus.ui.components.items.actionBar.FilesEntryIcon
import com.melanoxy.noteelus.ui.components.items.actionBar.NotesMapEntryIcon
import com.melanoxy.noteelus.ui.components.items.actionBar.LocalPrettyViewFloatingBarState
import com.melanoxy.noteelus.ui.components.items.actionBar.MobileDrawerHeaderButtonSize
import com.melanoxy.noteelus.ui.components.items.actionBar.MobileDrawerHeaderIconSize
import com.melanoxy.noteelus.ui.components.items.actionBar.PrettyIslandMode
import com.melanoxy.noteelus.ui.components.items.actionBar.PrettyViewDockedBar
import com.melanoxy.noteelus.ui.components.items.actionBar.PrettyViewFloatingBarState
import com.melanoxy.noteelus.ui.components.items.actionBar.PrettyViewFloatingIslands
import com.melanoxy.noteelus.ui.components.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.ui.components.utils.keyboardLeavesNoRoom
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.LocalNavigationBarBackdrop
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.clearOfTheBottomEdge
import com.melanoxy.noteelus.ui.theme.reachingTheBottomEdge
import com.melanoxy.noteelus.ui.theme.slidingIntoTheNavigationStrip
import com.melanoxy.noteelus.utils.CONTENT_ANIMATION_DURATION
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drawer_button_close
import noteelus.composeapp.generated.resources.drawer_button_settings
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
    barBackdrop: @Composable (DrawerState, Int) -> Unit = { _, _ -> },
    beforeFilesIcon: @Composable RowScope.() -> Unit = {},
    beforeSettingsIcon: @Composable RowScope.() -> Unit = {},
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
            LaunchedEffect(index) {
                if (index != 1) floatingBarState.collapse()
            }
            LaunchedEffect(isSoftKeyboardOpen) {
                floatingBarState.isWhiteHiddenByScroll = false
            }

            val hasRoomForPrettyBar = !adaptToSoftKeyboard || !keyboardLeavesNoRoom()
            val shouldDockPrettyBar = isSoftKeyboardOpen || floatingBarState.islandMode != PrettyIslandMode.Compact

            CompositionLocalProvider(LocalIsDrawerOpen provides isDrawerOpen) {
                Column(
                    modifier = Modifier
                        .slidingIntoTheNavigationStrip(backdrop)
                        .noFocusWhileDrawerOpen(drawerState),
                ) {
                    barBackdrop(drawerState, index)

                    CompositionLocalProvider(LocalPrettyViewFloatingBarState provides floatingBarState) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (singlePaneContent != null) {
                                singlePaneContent()
                            } else {
                                SwitchPaneContent(
                                    modifier = Modifier.fillMaxSize(),
                                    index = index,
                                    firstContent = firstContent,
                                    secondContent = secondContent,
                                )

                                if (index == 1 && hasRoomForPrettyBar && !shouldDockPrettyBar) {
                                    PrettyViewFloatingIslands(
                                        state = floatingBarState,
                                        actionBarUiState = actionBarUiState,
                                    )
                                }
                            }
                        }

                        if (singlePaneContent == null && index == 1 && hasRoomForPrettyBar && shouldDockPrettyBar) {
                            PrettyViewDockedBar(
                                state = floatingBarState,
                                actionBarUiState = actionBarUiState,
                                isSoftKeyboardOpen = isSoftKeyboardOpen,
                            )
                        }
                    }

                    // On its side with the keyboard up, the phone has no height to spare for it.
                    // Pretty view uses the floating islands / docked bar above instead of this bottom slab.
                    if (singlePaneContent == null && index == 0 && hasRoomForPrettyBar) Box(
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

@Composable
internal fun ActionBarDrawerContent(
    actionBarUiState: ActionBarUiState,
    drawerState: DrawerState,
    scope: CoroutineScope,
    adaptToSoftKeyboard: Boolean,
    beforeFilesIcon: @Composable RowScope.() -> Unit = {},
    beforeSettingsIcon: @Composable RowScope.() -> Unit = {},
) {
    Column(
        modifier = Modifier
            // The panel reaches down over the strip: what it shows ends where it did
            .clearOfTheBottomEdge(LocalNavigationBarBackdrop.current)
            .fillMaxSize()
            .noFocusWhileDrawerClosed(drawerState)
            .padding(vertical = DefaultPadding, horizontal = MediumPadding),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // ---- HEADER (close - title - settings) ----
        val appUpdater = LocalAppUpdater.current
        val hasUpdate = appUpdater?.state?.collectAsState()?.value?.advertisedUpdate != null

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DefaultPadding, vertical = SmallPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                NoteeIconButton(
                    icon = NoteeIconPack.X,
                    onClick = { scope.launch { drawerState.close() } },
                    tooltip = Res.string.drawer_button_close,
                    size = MobileDrawerHeaderButtonSize,
                    iconSize = MobileDrawerHeaderIconSize,
                    tint = Notee.colors.icon,
                )
                Box(
                    modifier = Modifier
                        .width(MobileDrawerHeaderIconSize)
                        .height(2.dp)
                        .background(Notee.colors.accent, RoundedCornerShape(1.dp)),
                )
            }

            Text(
                modifier = Modifier.padding(horizontal = DefaultPadding),
                text = "Noteelus",
                style = NoteeStyle().copy(
                    fontSize = MediumTextSize,
                ),
                fontWeight = FontWeight.SemiBold,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                beforeFilesIcon()
                // « Agenda » & « Fichiers », places of the app beside the gear
                AgendaEntryIcon(actionBarUiState.actionStateItems)
                FilesEntryIcon(actionBarUiState.actionStateItems)
                NotesMapEntryIcon(actionBarUiState.actionStateItems)
                beforeSettingsIcon()
                Box {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Settings,
                        onClick = {
                            actionBarUiState.onActionClick(ActionBarAction.OpenNoteeSettings)
                        },
                        tooltip = Res.string.drawer_button_settings,
                        size = MobileDrawerHeaderButtonSize,
                        iconSize = MobileDrawerHeaderIconSize,
                        tint = Notee.colors.icon.copy(alpha = 0.78f),
                    )
                    if (hasUpdate) {
                        AppUpdateBadgeDot(
                            ringColor = Notee.colors.drawerBg,
                            modifier = Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 2.dp),
                        )
                    }
                }
            }
        }

        if (!adaptToSoftKeyboard || LocalIsSoftKeyboardOpen.current != true) {
            AppUpdateDrawerCard(
                onBeforeOpen = { scope.launch { drawerState.close() } },
                appUpdater = appUpdater,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DefaultPadding)
                    .padding(top = SmallPadding),
            )
        }

        Spacer(modifier = Modifier.height(MediumPadding))

        // ---- ACTION ITEMS IN A GRID ----

        val isDriveConnected by actionBarUiState.isAnyDriveConnectedStateFlow.collectAsState()
        val canSharePublicly by actionBarUiState.canShareCurrentNotePubliclyStateFlow.collectAsState()
        val currentOutShare by actionBarUiState.currentNoteSharedOutStateFlow.collectAsState()
        val isSharingPublicly by actionBarUiState.isSharingPubliclyStateFlow.collectAsState()
        val shareMenuEntries: @Composable () -> List<com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry> = {
            com.melanoxy.noteelus.ui.components.items.drive.shareButtonMenuEntries(
                isDriveConnected = isDriveConnected,
                canShareCurrentNote = canSharePublicly,
                currentNoteOutShare = currentOutShare,
                onAction = actionBarUiState.onActionClick,
            )
        }
        if (adaptToSoftKeyboard) {
            // The only field of the drawer is the explorer's search: while its keyboard is up, the
            // actions fold so that the results have the room
            AnimatedVisibility(visible = LocalIsSoftKeyboardOpen.current != true) {
                Column {
                    ActionPanel(
                        actionStateItems = actionBarUiState.actionStateItems,
                        shareMenuEntries = shareMenuEntries,
                        isSharingPublicly = isSharingPublicly,
                        isCurrentNoteShared = currentOutShare != null,
                    )
                    Spacer(modifier = Modifier.height(MediumPadding))
                }
            }
        } else {
            ActionPanel(
                actionStateItems = actionBarUiState.actionStateItems,
                shareMenuEntries = shareMenuEntries,
                isSharingPublicly = isSharingPublicly,
                isCurrentNoteShared = currentOutShare != null,
            )
            Spacer(modifier = Modifier.height(MediumPadding))
        }

        // ---- EXPLORER ----
        Column(
            modifier = Modifier
                .padding(horizontal = DefaultPadding)
                .fillMaxSize(),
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
