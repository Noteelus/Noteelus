package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionPanel
import com.melanoxy.noteelus.ui.components.items.actionBar.FilesEntryIcon
import com.melanoxy.noteelus.ui.components.items.actionBar.LocalPrettyViewFloatingBarState
import com.melanoxy.noteelus.ui.components.items.actionBar.PrettyViewFloatingBarState
import com.melanoxy.noteelus.ui.components.items.actionBar.PrettyViewFloatingIslands
import com.melanoxy.noteelus.ui.components.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.components.utils.keyboardLeavesNoRoom
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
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
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drawer_button_close
import noteelus.composeapp.generated.resources.drawer_button_settings
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MobileTwoPaneLayout(
    modifier: Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
    screenWidthDp: Dp,
    adaptToSoftKeyboard: Boolean,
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
            LaunchedEffect(index) {
                if (index != 1) floatingBarState.collapse()
            }

            Column(
                modifier = Modifier.slidingIntoTheNavigationStrip(backdrop),
            ) {
                barBackdrop(drawerState, index)

                CompositionLocalProvider(LocalPrettyViewFloatingBarState provides floatingBarState) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        SwitchPaneContent(
                            modifier = Modifier.fillMaxSize(),
                            index = index,
                            screenWidthDp = screenWidthDp,
                            firstContent = firstContent,
                            secondContent = secondContent,
                            onSwipeDetected = twoPaneLayoutUiState.onSwipeDetected,
                        )

                        if (index == 1 && (!adaptToSoftKeyboard || !keyboardLeavesNoRoom())) {
                            PrettyViewFloatingIslands(
                                state = floatingBarState,
                                actionBarUiState = actionBarUiState,
                            )
                        }
                    }
                }

                // On its side with the keyboard up, the phone has no height to spare for it.
                // Pretty view uses the floating islands above instead of this bottom slab.
                if (index == 0 && (!adaptToSoftKeyboard || !keyboardLeavesNoRoom())) Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    actionBar.invoke(actionBarUiState)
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DefaultPadding)
                .padding(horizontal = SmallPadding),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.width(IntrinsicSize.Min),
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = stringResource(Res.string.drawer_button_close),
                    tint = Notee.colors.icon,
                    modifier = Modifier
                        .size(IconSize)
                        .clickable {
                            scope.launch {
                                drawerState.close()
                            }
                        },
                )
                HorizontalDivider(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SmallPadding),
                    color = MaterialTheme.colorScheme.outline,
                    thickness = 2.dp,
                )
            }

            Text(
                modifier = Modifier
                    .offset(y = MediumPadding)
                    .padding(horizontal = DefaultPadding),
                text = "Noteelus",
                style = NoteeStyle().copy(
                    fontSize = MediumTextSize,
                ),
                fontWeight = FontWeight.Bold,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MediumPadding),
            ) {
                beforeFilesIcon()
                // « Fichiers », in the look that keeps it beside the gear (FilesEntry.kt)
                FilesEntryIcon(actionBarUiState.actionStateItems)
                beforeSettingsIcon()
                Icon(
                    imageVector = ActionbarIconPack.Settings,
                    contentDescription = stringResource(Res.string.drawer_button_settings),
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .size(IconSize)
                        .clickable {
                            actionBarUiState.onActionClick(ActionBarAction.OpenNoteeSettings)
                        },
                )
            }
        }

        Spacer(modifier = Modifier.height(MediumPadding))

        // ---- ACTION ITEMS IN A GRID ----

        val shareMenuEntries: @Composable () -> List<com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry> = {
            val isDriveConnected by actionBarUiState.isAnyDriveConnectedStateFlow.collectAsState()
            val canSharePublicly by actionBarUiState.canShareCurrentNotePubliclyStateFlow.collectAsState()
            val currentOutShare by actionBarUiState.currentNoteSharedOutStateFlow.collectAsState()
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
                    ActionPanel(actionStateItems = actionBarUiState.actionStateItems, shareMenuEntries = shareMenuEntries)
                    Spacer(modifier = Modifier.height(MediumPadding))
                }
            }
        } else {
            ActionPanel(actionStateItems = actionBarUiState.actionStateItems, shareMenuEntries = shareMenuEntries)
            Spacer(modifier = Modifier.height(MediumPadding))
        }

        // ---- EXPLORER ----
        Column(
            modifier = Modifier
                .padding(DefaultPadding)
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
    screenWidthDp: Dp,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    onSwipeDetected: () -> Unit,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    val screenWidth = with(LocalDensity.current) { screenWidthDp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(screenWidth) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        // If dragged more than 1/3 of the screen width, switch content
                        if (abs(offsetX) > screenWidth / 3) {
                            if (offsetX > 0 && index > 0) {
                                // Swiping right, go back
                                onSwipeDetected()
                            } else if (offsetX < 0 && index == 0) {
                                // Swiping left, go forward
                                onSwipeDetected()
                            }
                        }
                        // Reset offset
                        offsetX = 0f
                    },
                    onDragCancel = {
                        offsetX = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        // Only allow dragging in valid directions
                        when {
                            index == 0 && dragAmount > 0 -> return@detectHorizontalDragGestures // Can't swipe right on first page
                            index == 1 && dragAmount < 0 -> return@detectHorizontalDragGestures // Can't swipe left on last page
                            else -> offsetX += dragAmount
                        }
                    },
                )
            },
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
