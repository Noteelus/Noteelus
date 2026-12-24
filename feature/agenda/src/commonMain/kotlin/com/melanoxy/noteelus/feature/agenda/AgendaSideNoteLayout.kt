package com.melanoxy.noteelus.feature.agenda

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.agenda.MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO
import com.melanoxy.noteelus.data.agenda.MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO
import com.melanoxy.noteelus.core.designsystem.components.HoverAccentIcon
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowsDiagonal
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.common.horizontalResizePointerIcon
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.agenda_side_note_close
import com.melanoxy.noteelus.core.resources.agenda_side_note_editor
import com.melanoxy.noteelus.core.resources.agenda_side_note_preview
import com.melanoxy.noteelus.core.resources.agenda_side_note_toggle_tooltip
import com.melanoxy.noteelus.core.resources.tab_bar_to_advanced
import com.melanoxy.noteelus.core.resources.tab_bar_to_minimal
import org.jetbrains.compose.resources.stringResource

@Composable
fun AgendaNoteSplitPane(
    isSideNoteOpen: Boolean,
    onOpenSideNote: () -> Unit,
    splitRatio: Float,
    onSplitRatioChange: (Float) -> Unit,
    agendaContent: @Composable () -> Unit,
    noteContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    // Narrower than this, the Agenda stands alone: no side note and no way to open it
    minWidthForSideNote: Dp = 0.dp,
    onSideNoteFitsChange: (Boolean) -> Unit = {},
) {
    val splitterWidth = 14.dp
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("agenda_note_split_pane"),
    ) {
        val density = LocalDensity.current
        val fitsSideNote = maxWidth >= minWidthForSideNote
        DisposableEffect(fitsSideNote) {
            onSideNoteFitsChange(fitsSideNote)
            onDispose { onSideNoteFitsChange(false) }
        }
        val containerHeight = maxHeight
        val totalPx = with(density) { (maxWidth - splitterWidth).coerceAtLeast(1.dp).toPx() }
        val minAgendaPx = with(density) { (if (maxWidth >= 720.dp) 380.dp else 240.dp).toPx() }
        val minNotePx = with(density) { (if (maxWidth >= 720.dp) 320.dp else 240.dp).toPx() }
        val minFraction = (minAgendaPx / totalPx).coerceIn(0.2f, 0.7f)
        val maxFraction = (1f - minNotePx / totalPx).coerceAtLeast(minFraction).coerceIn(minFraction, 0.85f)

        var liveRatio by remember {
            mutableFloatStateOf(splitRatio.coerceIn(MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO, MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO))
        }
        var isDragging by remember { mutableStateOf(false) }

        LaunchedEffect(splitRatio) {
            if (!isDragging) {
                liveRatio = splitRatio.coerceIn(MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO, MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO)
            }
        }

        val clampedRatio = liveRatio.coerceIn(minFraction, maxFraction)
        val interactionSource = remember { MutableInteractionSource() }
        val isHovered by interactionSource.collectIsHoveredAsState()
        val scaleInDp by animateDpAsState(
            targetValue = if (isHovered || isDragging) 12.dp else 8.dp,
            animationSpec = tween(durationMillis = 300),
            label = "agenda_splitter_width",
        )
        val colorAnimated by animateColorAsState(
            targetValue = if (isHovered || isDragging) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            },
            animationSpec = tween(durationMillis = 300),
            label = "agenda_splitter_color",
        )

        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(if (fitsSideNote && isSideNoteOpen) clampedRatio.coerceAtLeast(0.01f) else 1f)
                    .fillMaxHeight(),
            ) {
                agendaContent()
            }

            if (!fitsSideNote) {
                // The Agenda keeps its place in the row, so that turning the tablet does not reset it
            } else if (!isSideNoteOpen) {
                NoteeTooltip(labelResourceId = Res.string.agenda_side_note_toggle_tooltip) {
                    Box(
                        modifier = Modifier
                            .testTag("agenda_side_note_unfold")
                            .width(16.dp)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        HoverAccentIcon(
                            modifier = Modifier
                                .size(20.dp)
                                .padding(2.dp)
                                .aspectRatio(1f),
                            imageVector = NoteeIconPack.CaretLeft,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            accentColor = MaterialTheme.colorScheme.primary,
                            contentDescription = stringResource(Res.string.agenda_side_note_toggle_tooltip),
                            onClick = onOpenSideNote,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .testTag("agenda_note_splitter")
                        .width(splitterWidth)
                        .fillMaxHeight()
                        .hoverable(interactionSource)
                        .pointerHoverIcon(horizontalResizePointerIcon())
                        .pointerInput(totalPx, minFraction, maxFraction) {
                            detectHorizontalDragGestures(
                                onDragStart = { isDragging = true },
                                onDragEnd = {
                                    isDragging = false
                                    onSplitRatioChange(
                                        liveRatio.coerceIn(MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO, MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO)
                                    )
                                },
                                onDragCancel = {
                                    isDragging = false
                                    onSplitRatioChange(
                                        liveRatio.coerceIn(MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO, MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO)
                                    )
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    if (totalPx > 0f) {
                                        liveRatio = (liveRatio + dragAmount / totalPx).coerceIn(minFraction, maxFraction)
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .width(scaleInDp)
                            .height(containerHeight / 2 + scaleInDp * 6)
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

                Box(
                    modifier = Modifier
                        .weight((1f - clampedRatio).coerceAtLeast(0.01f))
                        .fillMaxHeight(),
                ) {
                    noteContent()
                }
            }
        }
    }
}

@Composable
fun AgendaSideNotePanel(
    isPreview: Boolean,
    isMinimal: Boolean,
    onSetPreview: (Boolean) -> Unit,
    onToggleMinimalist: () -> Unit,
    onCloseSideNote: () -> Unit,
    editorContent: @Composable () -> Unit,
    previewContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Notee.colors.windowBg)
            .testTag("agenda_side_note_panel"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, start = 8.dp, end = 14.dp)
                .height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Notee.colors.insetBg)
                    .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(8.dp))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SegmentedTabPill(
                    label = stringResource(Res.string.agenda_side_note_editor),
                    selected = !isPreview,
                    onClick = { onSetPreview(false) },
                )
                SegmentedTabPill(
                    label = stringResource(Res.string.agenda_side_note_preview),
                    selected = isPreview,
                    onClick = { onSetPreview(true) },
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NoteeIconButton(
                    icon = ActionbarIconPack.ArrowsDiagonal,
                    onClick = onToggleMinimalist,
                    tooltip = if (isMinimal) Res.string.tab_bar_to_advanced else Res.string.tab_bar_to_minimal,
                    size = 28.dp,
                    iconSize = 15.dp,
                    tint = if (isMinimal) Notee.colors.accent else Notee.colors.icon.copy(alpha = 0.55f),
                    isSelected = isMinimal,
                )
                NoteeIconButton(
                    icon = NoteeIconPack.X,
                    onClick = onCloseSideNote,
                    tooltip = Res.string.agenda_side_note_close,
                    size = 28.dp,
                    iconSize = 15.dp,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (isPreview) {
                previewContent()
            } else {
                editorContent()
            }
        }
    }
}
