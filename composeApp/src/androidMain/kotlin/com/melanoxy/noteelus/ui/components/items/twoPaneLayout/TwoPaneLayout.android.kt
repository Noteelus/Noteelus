package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.HoverAccentIcon
import com.melanoxy.noteelus.ui.components.items.NoteeIconWithShadow
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.VerticalGrid
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.actionbariconpack.X
import com.melanoxy.noteelus.ui.theme.CloudyGrayColor
import com.melanoxy.noteelus.ui.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.ui.theme.DefaultElevation
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.IslandWhiteColor
import com.melanoxy.noteelus.ui.theme.MediumElevation
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import com.melanoxy.noteelus.utils.CONTENT_ANIMATION_DURATION
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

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

    LaunchedEffect(true) {
        twoPaneLayoutUiState.twoPaneLayoutEventSharedFlow.collectLatest { event ->
            when (event) {
                is TwoPaneEvent.OpenDrawer -> {
                    scope.launch {
                        drawerState.open()
                    }
                }
            }
        }
    }


// Screen content

    ModalDrawer(modifier = modifier, drawerState = drawerState, drawerShape = RoundedCornerShape(
        topEnd = CornerShapeMaxSize, bottomEnd = CornerShapeMaxSize
    ), drawerContent = {
        ActionBarDrawerContent(
            actionBarUiState, drawerState, scope
        )
    }, content = {

        Column(

        ) {
            val index by twoPaneLayoutUiState.paneIndexStateFlow.collectAsState()

            SwitchPaneContent(
                modifier = Modifier.weight(1f),
                index = index,
                firstContent = firstContent,
                secondContent = secondContent,
                onSwipeDetected = twoPaneLayoutUiState.onSwipeDetected
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)

            ) {

                actionBar.invoke(actionBarUiState)

            }


        }

    })

}

@Composable
fun ActionBarDrawerContent(
    actionBarUiState: ActionBarUiState, drawerState: DrawerState, scope: CoroutineScope
) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(DefaultPadding),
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

                Icon(imageVector = ActionbarIconPack.X,
                    contentDescription = "Close",
                    tint = StormGrayColor,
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
                text = "Notee Action :",
                style = NoteeStyle().copy(
                    fontSize = MediumTextSize
                ),
                fontWeight = FontWeight.Bold
            )


            Icon(imageVector = ActionbarIconPack.Settings,
                contentDescription = "Close",
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier
                    .size(IconSize)
                    .clickable {
                        actionBarUiState.onActionClick(ActionBarAction.OpenNoteeSettings)
                    })


        }

        Spacer(modifier = Modifier.height(MediumPadding))
        /*Text(
            modifier = Modifier,
            text = "Notee Action",
            style = NoteeStyle().copy(
                fontSize = MediumTextSize,
            ),
            fontWeight = FontWeight.Bold,
        )*/
        Card(
            modifier = Modifier
                .padding(horizontal = DefaultPadding)
                .fillMaxWidth(),
            shape = CardDefaults.elevatedShape,
            colors = CardDefaults.cardColors(
                containerColor = SnowWhiteColor
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer),
            elevation = CardDefaults.cardElevation(
                defaultElevation = DefaultElevation
            ),
        ){



                VerticalGrid(
                    modifier = Modifier
                        .height(SmallIconSize * 3f),
                    columns = 4,
                ) {
                    actionBarUiState.actionItems.forEach { actionItem ->

                        if (actionItem.imageVector != ActionbarIconPack.Dots) {

                            NoteeTooltip(
                                labelResourceId = actionItem.labelResourceId,
                                backgroundColor = RavenBlackColor,
                                textColor = IslandWhiteColor
                            ) {
                                HoverAccentIcon(
                                    modifier = Modifier.size(SmallIconSize),
                                    imageVector = actionItem.imageVector,
                                    tint = actionItem.iconTint
                                        ?: MaterialTheme.colorScheme.onPrimaryContainer,
                                    accentColor = MaterialTheme.colorScheme.outline,
                                    onClick = actionItem.onClick
                                )

                            }
                        }

                    }


                }


        }


        Spacer(modifier = Modifier.height(MediumPadding))
        // ---- EXPLORER ----
        Column(
            modifier = Modifier
                //.padding(DefaultPadding)
                .fillMaxSize(),
            //horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            /*Text(
                modifier = Modifier
                    .padding(top = DefaultPadding)
                    .padding(horizontal = DefaultPadding),
                text = "Notee Explorer :",
                style = NoteeStyle().copy(
                    fontSize = MediumTextSize
                ),
                fontWeight = FontWeight.Bold
            )*/
            actionBarUiState.explorerContent?.invoke(actionBarUiState)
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
        .pointerInput(Unit) {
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