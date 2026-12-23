package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import com.melanoxy.noteelus.core.common.horizontalResizePointerIcon
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.NoteCounts
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState
import kotlinx.coroutines.flow.MutableStateFlow
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.footer_characters
import com.melanoxy.noteelus.core.resources.footer_lines
import com.melanoxy.noteelus.core.resources.footer_media
import com.melanoxy.noteelus.core.resources.footer_words
import com.melanoxy.noteelus.core.resources.two_pane_unfold_composition
import com.melanoxy.noteelus.core.resources.two_pane_unfold_editor
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val NARROW_VIEWPORT_BREAKPOINT = 720.dp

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
    BoxWithConstraints(modifier = modifier) {
        if (maxWidth < NARROW_VIEWPORT_BREAKPOINT) {
            MobileTwoPaneLayout(
                modifier = Modifier.fillMaxSize(),
                twoPaneLayoutUiState = twoPaneLayoutUiState,
                actionBarUiState = actionBarUiState,
                firstContent = firstContent,
                secondContent = secondContent,
                actionBar = actionBar,
                singlePaneContent = singlePaneContent,
                adaptToSoftKeyboard = false,
            )
            return@BoxWithConstraints
        }

        val isOnMinimalist by twoPaneLayoutUiState.isOnMinimalistVersionStateFlow.collectAsStateWithLifecycle()
        val isFirstScreenToFold by twoPaneLayoutUiState.isFirstScreenToFoldStateFlow.collectAsStateWithLifecycle()
        val isSecondScreenToFold by twoPaneLayoutUiState.isSecondScreenToFoldStateFlow.collectAsStateWithLifecycle()

        val hideFirstScreen = isFirstScreenToFold && !isOnMinimalist
        val hideSecondScreen = !hideFirstScreen && (isSecondScreenToFold || isOnMinimalist)

        val interactionSource = remember { MutableInteractionSource() }
        val isHovered by interactionSource.collectIsHoveredAsState()
        var isDragging by remember { mutableStateOf(false) }

        val keptSplit by remember(twoPaneLayoutUiState) {
            twoPaneLayoutUiState.splitPositionStateFlow ?: MutableStateFlow(twoPaneLayoutUiState.splitPosition)
        }.collectAsState()
        var splitFraction by remember { mutableFloatStateOf(keptSplit.coerceIn(0.15f, 0.85f)) }

        LaunchedEffect(hideFirstScreen, hideSecondScreen, keptSplit) {
            if (!hideFirstScreen && !hideSecondScreen) {
                val target = keptSplit.coerceIn(0.15f, 0.85f)
                val animator = Animatable(splitFraction)
                animator.animateTo(targetValue = target, animationSpec = tween(240)) {
                    splitFraction = value
                }
            }
        }

        val scaleInDp by animateDpAsState(
            targetValue = if (isHovered || isDragging) 12.dp else 8.dp,
            animationSpec = tween(durationMillis = 250),
            label = "webSplitScale",
        )
        val colorAnimated by animateColorAsState(
            targetValue = if (isHovered || isDragging) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            animationSpec = tween(durationMillis = 250),
            label = "webSplitColor",
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isDragging) Modifier.pointerHoverIcon(horizontalResizePointerIcon(), overrideDescendants = true)
                    else Modifier
                )
                .padding(DefaultPadding),
        ) {
            AnimatedVisibility(
                visible = !isOnMinimalist,
                enter = slideInHorizontally(initialOffsetX = { -it }, animationSpec = tween(350)),
                exit = slideOutHorizontally(targetOffsetX = { -it }, animationSpec = tween(350)),
            ) {
                if (!isOnMinimalist) {
                    Box(
                        modifier = Modifier
                            .wrapContentSize()
                            .padding(end = if (hideFirstScreen) 0.dp else DefaultPadding),
                    ) {
                        actionBar(actionBarUiState)
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!isOnMinimalist) {
                    topBar?.invoke()
                }
                if (singlePaneContent != null) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        singlePaneContent()
                    }
                } else {
                    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        val splitMaxHeight = maxHeight
                        val density = LocalDensity.current
                        val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val minPanePx = with(density) { twoPaneLayoutUiState.paneMinSize.toPx() }
                        val minFrac = (minPanePx / totalWidthPx).coerceIn(0.12f, 0.45f)
                        val maxFrac = (1f - minFrac).coerceIn(0.55f, 0.88f)
                        val clamped = splitFraction.coerceIn(minFrac, maxFrac)

                        Row(modifier = Modifier.fillMaxSize()) {
                            if (!hideFirstScreen) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .weight(if (hideSecondScreen) 1f else clamped),
                                ) {
                                    firstContent()
                                }
                            }

                            if (!isOnMinimalist) {
                                if (!hideFirstScreen && !hideSecondScreen) {
                                    Box(
                                        modifier = Modifier
                                            .width(18.dp)
                                            .fillMaxHeight()
                                            .hoverable(interactionSource)
                                            .pointerHoverIcon(horizontalResizePointerIcon())
                                            .pointerInput(totalWidthPx, minFrac, maxFrac) {
                                                detectDragGestures(
                                                    onDragStart = { isDragging = true },
                                                    onDragEnd = {
                                                        isDragging = false
                                                        twoPaneLayoutUiState.onSplitPositionChange(splitFraction)
                                                    },
                                                    onDragCancel = {
                                                        isDragging = false
                                                        twoPaneLayoutUiState.onSplitPositionChange(splitFraction)
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        splitFraction = (splitFraction + dragAmount.x / totalWidthPx)
                                                            .coerceIn(minFrac, maxFrac)
                                                    },
                                                )
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .width(scaleInDp)
                                                .height(splitMaxHeight / 2 + scaleInDp * 6)
                                                .background(colorAnimated, RoundedCornerShape(4.dp)),
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            repeat(3) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .height(8.dp)
                                                        .width(4.dp)
                                                        .background(
                                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                                                            RoundedCornerShape(4.dp),
                                                        ),
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                            }
                                        }
                                    }
                                } else {
                                    val isEditorHidden = hideFirstScreen
                                    Box(
                                        modifier = Modifier
                                            .width(20.dp)
                                            .padding(vertical = BigPadding * 4)
                                            .background(
                                                Color.Transparent,
                                                if (isEditorHidden) RoundedCornerShape(topEnd = CornerShapeInSize, bottomEnd = CornerShapeInSize)
                                                else RoundedCornerShape(topStart = CornerShapeInSize, bottomStart = CornerShapeInSize),
                                            )
                                            .fillMaxHeight(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        HoverAccentIcon(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .padding(2.dp)
                                                .aspectRatio(1f),
                                            imageVector = if (isEditorHidden) NoteeIconPack.CaretRight else NoteeIconPack.CaretLeft,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            accentColor = MaterialTheme.colorScheme.primary,
                                            contentDescription = stringResource(
                                                if (isEditorHidden) Res.string.two_pane_unfold_editor
                                                else Res.string.two_pane_unfold_composition
                                            ),
                                            onClick = {
                                                if (isEditorHidden) twoPaneLayoutUiState.onUnFoldFirstScreen()
                                                else twoPaneLayoutUiState.onUnFoldSecondScreen()
                                            },
                                        )
                                    }
                                }
                            }

                            if (!hideSecondScreen) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .weight(if (hideFirstScreen) 1f else (1f - clamped)),
                                ) {
                                    secondContent()
                                }
                            }
                        }
                    }
                }

                if (!isOnMinimalist && singlePaneContent == null) {
                    Row(
                        modifier = Modifier.height(MaxPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        val counts by twoPaneLayoutUiState.noteCountsStateFlow.collectAsState()
                        val footerText = webFooterCountsText(counts)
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
    }
}

@Composable
private fun webFooterCountsText(counts: NoteCounts): String = buildList {
    if (counts.words > 0) add(pluralStringResource(Res.plurals.footer_words, counts.words, counts.words))
    if (counts.characters > 0) add(pluralStringResource(Res.plurals.footer_characters, counts.characters, counts.characters))
    if (counts.lines > 0) add(pluralStringResource(Res.plurals.footer_lines, counts.lines, counts.lines))
    if (counts.media > 0) add(pluralStringResource(Res.plurals.footer_media, counts.media, counts.media))
}.joinToString(" • ")
