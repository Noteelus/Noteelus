package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.runtime.collectAsState
import com.melanoxy.noteelus.core.resources.footer_lines
import com.melanoxy.noteelus.core.resources.footer_media
import com.melanoxy.noteelus.core.resources.footer_characters
import com.melanoxy.noteelus.core.resources.footer_words
import com.melanoxy.noteelus.core.resources.two_pane_unfold_composition
import com.melanoxy.noteelus.core.resources.two_pane_unfold_editor
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.NoteCounts
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.core.designsystem.components.HoverAccentIcon
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.MaxPadding
import com.melanoxy.noteelus.core.designsystem.theme.SmallIconSize
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import org.jetbrains.compose.splitpane.ExperimentalSplitPaneApi
import org.jetbrains.compose.splitpane.HorizontalSplitPane
import org.jetbrains.compose.splitpane.SplitPaneState
import org.jetbrains.compose.splitpane.SplitterHandleAlignment
import org.jetbrains.compose.splitpane.rememberSplitPaneState
import java.awt.Cursor

private fun Modifier.cursorForHorizontalResize(): Modifier =
    pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))

@OptIn(ExperimentalSplitPaneApi::class)
@Composable
actual fun TwoPaneLayout(
    modifier: Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
    singlePaneContent: (@Composable () -> Unit)?,
    topBar: (@Composable () -> Unit)?,
) {
    TwoPaneLayout(
        modifier = modifier,
        twoPaneLayoutUiState = twoPaneLayoutUiState,
        actionBarUiState = actionBarUiState,
        firstContent = firstContent,
        secondContent = secondContent,
        actionBar = actionBar,
        splitPaneState = rememberSplitPaneState(initialPositionPercentage = twoPaneLayoutUiState.keptSplitPosition()),
        singlePaneContent = singlePaneContent,
        topBar = topBar,
    )
}

// Where the split goes when the pane shows: where the user left it
private fun TwoPaneLayoutUiState.keptSplitPosition(): Float = splitPositionStateFlow?.value ?: splitPosition

@OptIn(ExperimentalSplitPaneApi::class)
@Composable
internal fun TwoPaneLayout(
    modifier: Modifier = Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
    splitPaneState: SplitPaneState = rememberSplitPaneState(initialPositionPercentage = twoPaneLayoutUiState.keptSplitPosition()),
    singlePaneContent: (@Composable () -> Unit)? = null,
    topBar: (@Composable () -> Unit)? = null,
) {

    val isOnMinimalist by twoPaneLayoutUiState.isOnMinimalistVersionStateFlow.collectAsStateWithLifecycle()
    val isFirstScreenToFold by twoPaneLayoutUiState.isFirstScreenToFoldStateFlow.collectAsStateWithLifecycle()
    val isSecondScreenToFold by twoPaneLayoutUiState.isSecondScreenToFoldStateFlow.collectAsStateWithLifecycle()

    val hideFirstScreen = isFirstScreenToFold && !isOnMinimalist
    val hideSecondScreen = !hideFirstScreen && (isSecondScreenToFold || isOnMinimalist)

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    var isDragging by remember { mutableStateOf(false) }
    var barCentreX by remember { mutableStateOf(0f) }

    val scaleInDp by animateDpAsState(
        targetValue = if (isHovered || isDragging) 12.dp else 8.dp,
        animationSpec = tween(durationMillis = 300),
        label = ""
    )

    val colorAnimated by animateColorAsState(
        targetValue = if (isHovered || isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(
            alpha = 0.7f
        ), animationSpec = tween(durationMillis = 300), label = ""
    )

    // Where the bar goes: the place the user left it at, which App may read after the first frame.
    // The pane slides in from the edge it was hidden at, as at launch; a new kept place moves the
    // bar from where it is
    val keptSplit by remember(twoPaneLayoutUiState) {
        twoPaneLayoutUiState.splitPositionStateFlow ?: MutableStateFlow(twoPaneLayoutUiState.splitPosition)
    }.collectAsState()
    val hiddenFrom = remember { mutableStateOf<Float?>(if (hideFirstScreen) 0f else 1f) }
    LaunchedEffect(hideFirstScreen, hideSecondScreen, keptSplit) {

        when {
            hideFirstScreen -> {
                splitPaneState.positionPercentage = 0f
                hiddenFrom.value = 0f
            }
            hideSecondScreen -> {
                splitPaneState.positionPercentage = 1f
                hiddenFrom.value = 1f
            }
            else -> {
                val animator = Animatable(hiddenFrom.value ?: splitPaneState.positionPercentage)
                hiddenFrom.value = null

                animator.animateTo(
                    targetValue = keptSplit,
                    animationSpec = tween(300)
                ) {
                    splitPaneState.positionPercentage = this.value
                }
            }
        }

    }

    Row(
        modifier = modifier
            .then(
                if (isDragging) Modifier.pointerHoverIcon(
                    PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)),
                    overrideDescendants = true
                ) else Modifier
            )
            .padding(DefaultPadding)
    ) {

        AnimatedVisibility(
            visible = !isOnMinimalist, enter = slideInHorizontally(
                initialOffsetX = { fullWidth -> -fullWidth },
                animationSpec = tween(durationMillis = 400)
            ), exit = slideOutHorizontally(
                targetOffsetX = { fullWidth -> -fullWidth },
                animationSpec = tween(durationMillis = 400)
            )
        ) {
            if (!isOnMinimalist) Box(
                modifier = Modifier.wrapContentSize().padding(end = if (hideFirstScreen) 0.dp else DefaultPadding),
            ) {
                actionBar(actionBarUiState)
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isOnMinimalist) {
                topBar?.invoke()
            }
            if (singlePaneContent != null) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    singlePaneContent()
                }
            } else {
            HorizontalSplitPane(
                modifier = Modifier
                    .testTag("two_pane_split_pane")
                    .weight(1f)
                    .then(
                        if (isDragging) Modifier.pointerHoverIcon(
                            PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)),
                            overrideDescendants = true
                        ) else Modifier
                    ),
                splitPaneState = splitPaneState
            ) {

                first(if (hideFirstScreen) 0.dp else twoPaneLayoutUiState.paneMinSize) {
                    if (!hideFirstScreen) firstContent()
                }

                second(if (hideSecondScreen) 0.dp else twoPaneLayoutUiState.paneMinSize) {
                    if (!isSecondScreenToFold || isFirstScreenToFold) secondContent()
                }
                if (!isOnMinimalist) splitter {

                    visiblePart {

                        Box(
                            modifier = Modifier.width(if (hideFirstScreen || hideSecondScreen) 12.dp else 20.dp).fillMaxHeight()
                        )
                    }

                    handle(
                        alignment = SplitterHandleAlignment.ABOVE
                    ) {

                        if (!hideFirstScreen && !hideSecondScreen) {

                            BoxWithConstraints(
                                modifier = Modifier.width(14.dp).fillMaxHeight()
                                    .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
                                    .hoverable(interactionSource).cursorForHorizontalResize()
                            ) {
                                // Drag indicators
                                Column(
                                    modifier = Modifier
                                        .testTag("two_pane_splitter_handle")
                                        .width(scaleInDp)
                                        .height(maxHeight / 2 + scaleInDp * 6).background(
                                            colorAnimated, RoundedCornerShape(4.dp)
                                        ).align(Alignment.Center)
                                        .onGloballyPositioned { coordinates ->
                                            barCentreX = coordinates.positionInWindow().x + coordinates.size.width / 2f
                                        }
                                        .pointerInput(splitPaneState) {
                                            var startPointerX = 0f
                                            var grabOffset = 0f
                                            var total = 0f
                                            detectDragGestures(
                                                onDragStart = { offset ->
                                                    isDragging = true
                                                    grabOffset = offset.x - size.width / 2f
                                                    startPointerX = barCentreX + grabOffset
                                                    total = 0f
                                                },
                                                // The bar's new place is kept for the next launch
                                                onDragEnd = {
                                                    isDragging = false
                                                    twoPaneLayoutUiState.onSplitPositionChange(splitPaneState.positionPercentage)
                                                },
                                                onDragCancel = {
                                                    isDragging = false
                                                    twoPaneLayoutUiState.onSplitPositionChange(splitPaneState.positionPercentage)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    total += dragAmount.x
                                                    val pointerX = startPointerX + total
                                                    val delta = pointerX - barCentreX - grabOffset
                                                    splitPaneState.dispatchRawMovement(delta)
                                                }
                                            )
                                        }
                                    ,
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {

                                    repeat(3) {

                                        Spacer(modifier = Modifier.height(2.dp))

                                        Box(
                                            modifier = Modifier.height(8.dp).width(4.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.onPrimary.copy(
                                                        alpha = 0.9f
                                                    ),
                                                    RoundedCornerShape(4.dp)
                                                )
                                        )

                                        Spacer(modifier = Modifier.height(2.dp))

                                    }

                                }
                            }

                        } else {
                            val isEditorHidden = hideFirstScreen
                            Box(
                                Modifier
                                    .padding(vertical = BigPadding * 4)
                                    .background(
                                        Color.Transparent,
                                        if (isEditorHidden) RoundedCornerShape(
                                            topStart = 0.dp,
                                            bottomStart = 0.dp,
                                            topEnd = CornerShapeInSize,
                                            bottomEnd = CornerShapeInSize,
                                        ) else RoundedCornerShape(
                                            topStart = CornerShapeInSize,
                                            bottomStart = CornerShapeInSize,
                                            topEnd = 0.dp,
                                            bottomEnd = 0.dp,
                                        )
                                    )
                                    .wrapContentWidth()
                                    .fillMaxHeight()

                            ){

                                HoverAccentIcon(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .padding(2.dp)
                                        .aspectRatio(1f)
                                        .align(Alignment.Center),
                                    imageVector = if (isEditorHidden) NoteeIconPack.CaretRight else NoteeIconPack.CaretLeft,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    contentDescription = stringResource(
                                        if (isEditorHidden) Res.string.two_pane_unfold_editor else Res.string.two_pane_unfold_composition
                                    ),
                                    onClick = {
                                        if (isEditorHidden) twoPaneLayoutUiState.onUnFoldFirstScreen()
                                        else twoPaneLayoutUiState.onUnFoldSecondScreen()
                                    }
                                )

                            }

                        }
                    }

                }
            }
            }
            if (!isOnMinimalist && singlePaneContent == null) Row(
                modifier = Modifier.height(MaxPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End

            ) {

                // The open note's counts, which a fixed text stood in for until now
                val counts by twoPaneLayoutUiState.noteCountsStateFlow.collectAsState()
                val footerText = footerCountsText(counts)
                if (footerText.isNotEmpty()) {
                    Text(
                        modifier = Modifier.wrapContentWidth(),
                        color = MaterialTheme.colorScheme.surfaceTint,
                        text = footerText,
                        fontSize = 12.sp,
                    )
                }

            }

        }

    }
}

@Composable
internal fun footerCountsText(counts: NoteCounts): String = buildList {
    if (counts.words > 0) add(pluralStringResource(Res.plurals.footer_words, counts.words, counts.words))
    if (counts.characters > 0) add(pluralStringResource(Res.plurals.footer_characters, counts.characters, counts.characters))
    if (counts.lines > 0) add(pluralStringResource(Res.plurals.footer_lines, counts.lines, counts.lines))
    if (counts.media > 0) add(pluralStringResource(Res.plurals.footer_media, counts.media, counts.media))
}.joinToString(" • ")
