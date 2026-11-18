package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.animation.AnimatedVisibility
import com.melanoxy.noteelus.ui.components.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.ui.components.utils.keyboardLeavesNoRoom
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import com.melanoxy.noteelus.ui.components.items.drive.DriveWarning
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionPanel
import com.melanoxy.noteelus.ui.components.items.actionBar.FilesEntryIcon
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.BehindTheNavigationBar
import com.melanoxy.noteelus.ui.theme.LocalNavigationBarBackdrop
import com.melanoxy.noteelus.ui.theme.clearOfTheBottomEdge
import com.melanoxy.noteelus.ui.theme.reachingTheBottomEdge
import com.melanoxy.noteelus.ui.theme.slidingIntoTheNavigationStrip
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.utils.CONTENT_ANIMATION_DURATION
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drawer_button_close
import noteelus.composeapp.generated.resources.drawer_button_settings
import org.jetbrains.compose.resources.stringResource
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import noteelus.composeapp.generated.resources.lock_padlock
import org.koin.compose.currentKoinScope

@Composable
actual fun TwoPaneLayout(
    modifier: Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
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


// Screen content

    // The drawer, with its scrim, reaches down over the strip under the navigation bar to the screen's
    // bottom edge, as the bottom bar does: the strip goes on with what is above it. The screen
    // ends above the strip, or, under a gesture bar, lets the bottom bar slide down into it so that
    // the handle floats in the bar's own bottom margin, and the note takes the height. Réglages, over
    // the screen, hides the bar: it goes back up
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
        bottomEnd = CornerShapeMaxSize
    ), drawerContent = {
        ActionBarDrawerContent(
            actionBarUiState, drawerState, scope
        )
    }, content = {

        Column(
            modifier = Modifier.slidingIntoTheNavigationStrip(backdrop)
        ) {
            val index by twoPaneLayoutUiState.paneIndexStateFlow.collectAsState()

            SwitchPaneContent(
                modifier = Modifier.weight(1f),
                index = index,
                firstContent = firstContent,
                secondContent = secondContent,
                onSwipeDetected = twoPaneLayoutUiState.onSwipeDetected
            )

            // On its side with the keyboard up, the phone has no height to spare for it
            if (!keyboardLeavesNoRoom()) Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {

                BarBackdrop(drawerState)

                actionBar.invoke(actionBarUiState)

            }


        }

    })

}

// The strip under the system's navigation bar goes on with the bottom bar, which then runs to the
// bottom of the screen and carries the handle. The drawer, over the bar, reaches down over the strip
// too: the strip stays the bar's colour under its scrim, and under its panel the panel's own colour is
// what the system's icons are drawn over
@OptIn(ExperimentalMaterialApi::class)
@Composable
private fun BarBackdrop(drawerState: DrawerState) {
    val bar = MaterialTheme.colorScheme.background
    BehindTheNavigationBar(bar, iconsOver = if (drawerState.isOver()) Notee.colors.drawerBg else bar)
}

// Open, opening or closing: the drawer is over the bottom bar
@OptIn(ExperimentalMaterialApi::class)
private fun DrawerState.isOver() = targetValue != DrawerValue.Closed || currentValue != DrawerValue.Closed

@Composable
fun ActionBarDrawerContent(
    actionBarUiState: ActionBarUiState, drawerState: DrawerState, scope: CoroutineScope
) {

    Column(
        modifier = Modifier
            // The panel reaches down over the strip: what it shows ends where it did
            .clearOfTheBottomEdge(LocalNavigationBarBackdrop.current)
            .fillMaxSize()
            .noFocusWhileDrawerClosed(drawerState)
            .padding(vertical = DefaultPadding, horizontal = MediumPadding),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        // ---- HEADER (close - title - settings) ----

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DefaultPadding)
                .padding( horizontal = SmallPadding),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {

            Column(
                modifier = Modifier.width(IntrinsicSize.Min),
            ) {

                Icon(imageVector = NoteeIconPack.X,
                    contentDescription = stringResource(Res.string.drawer_button_close),
                    tint = Notee.colors.icon,
                    modifier = Modifier

                        .size(IconSize)
                        .clickable {
                            scope.launch {
                                drawerState.close()
                            }
                        })
                HorizontalDivider(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SmallPadding),
                    color = MaterialTheme.colorScheme.outline,
                    thickness = 2.dp
                )

            }

            Text(
                modifier = Modifier
                    //.padding(top = DefaultPadding)
                    .offset(y= MediumPadding)
                    .padding(horizontal = DefaultPadding),
                text = "Noteelus",
                style = NoteeStyle().copy(
                    fontSize = MediumTextSize
                ),
                fontWeight = FontWeight.Bold
            )


            // Drive's warning, then the padlock beside the gear, in its colour and size: locks the app at once
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MediumPadding)) {
                // Only when Drive has a problem, beside the way to Réglages
                DriveWarning(size = IconSize)
                // « Fichiers », in the look that keeps it beside the gear (FilesEntry.kt)
                FilesEntryIcon(actionBarUiState.actionStateItems)
                val appLock = currentKoinScope().getOrNull<AppLock>()
                if (appLock != null && appLock.canLock) {
                    Icon(imageVector = ActionbarIconPack.Lock,
                        contentDescription = stringResource(Res.string.lock_padlock),
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier
                            .size(IconSize)
                            .clickable { appLock.onPadlock() })
                }
                Icon(imageVector = ActionbarIconPack.Settings,
                    contentDescription = stringResource(Res.string.drawer_button_settings),
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .size(IconSize)
                        .clickable {
                            actionBarUiState.onActionClick(ActionBarAction.OpenNoteeSettings)
                        })
            }


        }

        Spacer(modifier = Modifier.height(MediumPadding))

        // ---- ACTION ITEMS IN A GRID ----

        // The only field of the drawer is the explorer's search: while its keyboard is up, the
        // actions fold so that the results have the room
        AnimatedVisibility(visible = LocalIsSoftKeyboardOpen.current != true) {
            Column {
                ActionPanel(actionStateItems = actionBarUiState.actionStateItems)
                Spacer(modifier = Modifier.height(MediumPadding))
            }
        }

        // ---- EXPLORER ----
        Column(
            modifier = Modifier
                .padding(DefaultPadding)
                .fillMaxSize(),
        ) {
            actionBarUiState.explorerContent.invoke(actionBarUiState)
        }


        // ---- ActionItems ----





    }

}

@Composable
private fun SwitchPaneContent(
    modifier: Modifier,
    index: Int,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    onSwipeDetected: () -> Unit
) {

    var offsetX by remember { mutableFloatStateOf(0f) }
    val screenWidth =
        with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }

    //CONTENT TAB
    Box(modifier = modifier
        .fillMaxSize()
        //.weight(1f)
        .pointerInput(screenWidth) {
            detectHorizontalDragGestures(onDragEnd = {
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
            }, onDragCancel = {
                offsetX = 0f
            }, onHorizontalDrag = { change, dragAmount ->
                change.consume()
                // Only allow dragging in valid directions
                when {
                    index == 0 && dragAmount > 0 -> return@detectHorizontalDragGestures // Can't swipe right on first page
                    index == 1 && dragAmount < 0 -> return@detectHorizontalDragGestures // Can't swipe left on last page
                    else -> offsetX += dragAmount
                }
            })
        }) {

        AnimatedContent(
            modifier = Modifier.fillMaxSize(), targetState = index, transitionSpec = {
                if (targetState > initialState) {
                    slideInHorizontally(animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        initialOffsetX = { fullWidth -> fullWidth }) togetherWith slideOutHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        targetOffsetX = { fullWidth -> -fullWidth })
                } else {
                    slideInHorizontally(animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        initialOffsetX = { fullWidth -> -fullWidth }) togetherWith slideOutHorizontally(
                        animationSpec = tween(CONTENT_ANIMATION_DURATION),
                        targetOffsetX = { fullWidth -> fullWidth })
                }
            }, label = ""
        ) { targetState ->

            if (targetState == 0) firstContent.invoke() else secondContent.invoke()

        }
    }

}