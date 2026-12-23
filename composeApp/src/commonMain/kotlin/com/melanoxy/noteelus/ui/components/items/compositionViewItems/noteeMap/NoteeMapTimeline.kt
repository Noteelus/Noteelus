package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.notee.NoteeMapPhotoRef
import com.melanoxy.noteelus.notee.NoteeMapStop
import com.melanoxy.noteelus.notee.NoteeMapTransport
import com.melanoxy.noteelus.notee.NoteeMapUnit
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.notee.formatMapDistance
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerMode
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerType
import com.melanoxy.noteelus.ui.components.fileKit.rememberFilePickerLauncher
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.LocalNoteeLargeViewer
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_map_add_photo
import noteelus.composeapp.generated.resources.composition_map_delete_step
import noteelus.composeapp.generated.resources.composition_map_departure
import noteelus.composeapp.generated.resources.composition_map_edit
import noteelus.composeapp.generated.resources.composition_map_empty_hint
import noteelus.composeapp.generated.resources.composition_map_move_down
import noteelus.composeapp.generated.resources.composition_map_move_up
import noteelus.composeapp.generated.resources.composition_map_transport_boat
import noteelus.composeapp.generated.resources.composition_map_transport_flight
import noteelus.composeapp.generated.resources.composition_map_transport_land
import noteelus.composeapp.generated.resources.composition_map_transport_walk
import org.jetbrains.compose.resources.stringResource

// Neat Premium alternating centered itinerary timeline:
// - Wide panes (>= 500dp, non-side-list): balanced alternating left/right tactile cards around a
//   mathematically centered vertical spine (every dot centered both horizontally and vertically).
// - Photos fill an opposite flush-height frame matching the card pixel-for-pixel; steps without
//   photos display a whisper-clean date & distance milestone vertically centered across from the dot.
// - 100% native Noteelus Inter typography, zero floating chrome at rest or in PDF, hover-only
//   inline quick actions tucked cleanly in the card footer.
// - Narrow panes (< 500dp) fall back to single-column left-spine cards; bare short side lists
//   (compactSide = true) use a tight single-column left-spine layout without BoxWithConstraints.

private val AlternatingMinWidth = 500.dp
private val AlternatingAxisWidth = 48.dp
private val AlternatingRowGap = 18.dp
private val NarrowAxisWidth = 28.dp
private val NarrowRowGap = 14.dp
private val CompactSideAxisWidth = 22.dp
private val CompactSideRowGap = 10.dp
private val PhotoCardMinHeight = 146.dp
private val CardCornerRadius = 10.dp

/** What one step's row shows and does; shared by the three row layouts. */
@Immutable
private data class TimelineRowData(
    val itemKey: String,
    val index: Int,
    val isFirst: Boolean,
    val isLast: Boolean,
    val stepCount: Int,
    val stepUi: NoteeMapStepUiState,
    val isActive: Boolean,
    val isPassed: Boolean,
    val unit: NoteeMapUnit,
    val showQuickActions: Boolean,
    val canEdit: Boolean,
    val forPdf: Boolean,
    val isFrench: Boolean,
    val palette: NoteeMapPalette,
    val actions: NoteeMapActions?,
    val onSelect: () -> Unit,
    val onEdit: () -> Unit,
    val onMoveUp: (() -> Unit)?,
    val onMoveDown: (() -> Unit)?,
    val onDelete: (() -> Unit)?,
)

@Composable
internal fun NoteeMapTimeline(
    itemKey: String,
    steps: List<NoteeMapStepUiState>,
    unit: NoteeMapUnit,
    activeIndex: Int,
    compactSide: Boolean,
    showQuickActions: Boolean,
    canEdit: Boolean,
    forPdf: Boolean,
    isFrench: Boolean,
    palette: NoteeMapPalette,
    actions: NoteeMapActions?,
    onSelect: (Int) -> Unit,
    onEditStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (steps.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(Res.string.composition_map_empty_hint),
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = palette.textHint,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp,
                ),
            )
        }
        return
    }

    val effectiveCanEdit = canEdit && !forPdf && actions != null

    // Bare side-by-side list (parent Row uses IntrinsicSize.Min): avoid BoxWithConstraints here
    if (compactSide) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
        ) {
            steps.forEachIndexed { idx, stepUi ->
                CompactSideTimelineRow(
                    TimelineRowData(
                        itemKey = itemKey,
                        index = idx,
                        isFirst = idx == 0,
                        isLast = idx == steps.lastIndex,
                        stepCount = steps.size,
                        stepUi = stepUi,
                        isActive = idx == activeIndex,
                        isPassed = idx < activeIndex,
                        unit = unit,
                        showQuickActions = showQuickActions,
                        canEdit = effectiveCanEdit,
                        forPdf = forPdf,
                        isFrench = isFrench,
                        palette = palette,
                        actions = actions,
                        onSelect = { onSelect(idx) },
                        onEdit = { onEditStep(idx) },
                        onMoveUp = moveUpCallback(idx, steps, actions),
                        onMoveDown = moveDownCallback(idx, steps, actions),
                        onDelete = deleteCallback(stepUi, actions),
                    ),
                )
            }
        }
        return
    }

    // Full-width below-map or fullscreen panel: responsive alternating vs narrow single-column
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val useAlternating = maxWidth >= AlternatingMinWidth
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp, bottom = 12.dp),
        ) {
            steps.forEachIndexed { idx, stepUi ->
                val row = TimelineRowData(
                    itemKey = itemKey,
                    index = idx,
                    isFirst = idx == 0,
                    isLast = idx == steps.lastIndex,
                    stepCount = steps.size,
                    stepUi = stepUi,
                    isActive = idx == activeIndex,
                    isPassed = idx < activeIndex,
                    unit = unit,
                    showQuickActions = showQuickActions,
                    canEdit = effectiveCanEdit,
                    forPdf = forPdf,
                    isFrench = isFrench,
                    palette = palette,
                    actions = actions,
                    onSelect = { onSelect(idx) },
                    onEdit = { onEditStep(idx) },
                    onMoveUp = moveUpCallback(idx, steps, actions),
                    onMoveDown = moveDownCallback(idx, steps, actions),
                    onDelete = deleteCallback(stepUi, actions),
                )
                if (useAlternating) {
                    AlternatingTimelineRow(row)
                } else {
                    NarrowTimelineRow(row)
                }
            }
        }
    }
}

private fun moveUpCallback(idx: Int, steps: List<NoteeMapStepUiState>, actions: NoteeMapActions?): (() -> Unit)? =
    if (idx > 0 && actions != null) {
        { actions.onReorderStop(steps[idx].stop.bodyLineIndex, steps[idx - 1].stop.bodyLineIndex) }
    } else null

private fun moveDownCallback(idx: Int, steps: List<NoteeMapStepUiState>, actions: NoteeMapActions?): (() -> Unit)? =
    if (idx < steps.lastIndex && actions != null) {
        { actions.onReorderStop(steps[idx].stop.bodyLineIndex, steps[idx + 1].stop.bodyLineIndex) }
    } else null

private fun deleteCallback(stepUi: NoteeMapStepUiState, actions: NoteeMapActions?): (() -> Unit)? =
    if (actions != null) {
        { actions.onDeleteStop(stepUi.stop.bodyLineIndex) }
    } else null

@Composable
private fun stepDistanceAndTransport(index: Int, stepUi: NoteeMapStepUiState, unit: NoteeMapUnit): String {
    val unitSuffix = if (unit == NoteeMapUnit.Mi) "mi" else "km"
    val distLabel = if (index == 0) {
        stringResource(Res.string.composition_map_departure)
    } else {
        "${formatMapDistance(stepUi.cumulativeKm, unit)} $unitSuffix"
    }
    val modeLabel = when (stepUi.stop.transport) {
        NoteeMapTransport.Flight -> stringResource(Res.string.composition_map_transport_flight)
        NoteeMapTransport.Land -> stringResource(Res.string.composition_map_transport_land)
        NoteeMapTransport.Boat -> stringResource(Res.string.composition_map_transport_boat)
        NoteeMapTransport.Walk -> stringResource(Res.string.composition_map_transport_walk)
        NoteeMapTransport.Auto -> ""
    }
    return if (modeLabel.isNotEmpty()) "$distLabel · $modeLabel" else distLabel
}

// Alternating left/right Neat Premium row with mathematically centered spine & dots (both X and Y).
// Uses a custom 2-pass Layout (never IntrinsicSize.Min) so NoteePicture (BoxWithConstraints) fills
// the exact height of its sibling card without triggering SubcomposeLayout intrinsic exceptions.
@Composable
private fun AlternatingTimelineRow(row: TimelineRowData) {
    val itemKey = row.itemKey
    val index = row.index
    val isFirst = row.isFirst
    val isLast = row.isLast
    val stepCount = row.stepCount
    val stepUi = row.stepUi
    val isActive = row.isActive
    val isPassed = row.isPassed
    val unit = row.unit
    val showQuickActions = row.showQuickActions
    val canEdit = row.canEdit
    val forPdf = row.forPdf
    val isFrench = row.isFrench
    val palette = row.palette
    val actions = row.actions
    val onSelect = row.onSelect
    val onEdit = row.onEdit
    val onMoveUp = row.onMoveUp
    val onMoveDown = row.onMoveDown
    val onDelete = row.onDelete
    val stop = stepUi.stop
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val resolvedPhotos = remember(stepUi.photos) { stepUi.photos.filter { it.path.isNotEmpty() } }
    val hasPhotos = resolvedPhotos.isNotEmpty()
    val cardOnLeft = index % 2 == 0
    val dateLabel = formatMapDateShort(stop.date, isFrench)
    val metaLabel = stepDistanceAndTransport(index, stepUi, unit)

    val rowModifier = Modifier
        .fillMaxWidth()
        .then(if (forPdf) Modifier else Modifier.hoverable(interaction))

    AlternatingTimelineRowLayout(
        cardOnLeft = cardOnLeft,
        hasPhotos = hasPhotos,
        isLast = isLast,
        axisWidth = AlternatingAxisWidth,
        rowGap = AlternatingRowGap,
        modifier = rowModifier,
        card = {
            StepNarrativeCard(
                stop = stop,
                dateLabel = dateLabel,
                metaLabel = metaLabel,
                showMetaInsideCard = hasPhotos,
                spineOnRight = cardOnLeft,
                isActive = isActive,
                isHovered = isHovered,
                showQuickActions = showQuickActions,
                canEdit = canEdit,
                forPdf = forPdf,
                stepCount = stepCount,
                palette = palette,
                actions = actions,
                interactionSource = interaction,
                onSelect = onSelect,
                onEdit = onEdit,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
                onDelete = onDelete,
                inlinePhotos = emptyList(),
                itemKey = itemKey,
                minCardHeight = if (hasPhotos) PhotoCardMinHeight else 54.dp,
            )
        },
        opposite = {
            if (hasPhotos) {
                StepPhotoFrame(
                    itemKey = itemKey,
                    photos = resolvedPhotos,
                    palette = palette,
                    forPdf = forPdf,
                    onFallbackClick = onSelect,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                StepDateMilestone(
                    dateLabel = dateLabel,
                    metaLabel = metaLabel,
                    alignEnd = !cardOnLeft,
                    isActive = isActive,
                    palette = palette,
                    forPdf = forPdf,
                    onClick = onSelect,
                )
            }
        },
        axis = {
            TimelineSpineCanvas(
                isFirst = isFirst,
                isLast = isLast,
                isActive = isActive,
                isPassed = isPassed,
                rowGap = AlternatingRowGap,
                palette = palette,
                modifier = Modifier.fillMaxSize(),
            )
        },
    )
}

@Composable
private fun AlternatingTimelineRowLayout(
    cardOnLeft: Boolean,
    hasPhotos: Boolean,
    isLast: Boolean,
    axisWidth: Dp,
    rowGap: Dp,
    modifier: Modifier = Modifier,
    card: @Composable () -> Unit,
    opposite: @Composable () -> Unit,
    axis: @Composable () -> Unit,
) {
    Layout(
        content = {
            card()
            opposite()
            axis()
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val totalW = constraints.maxWidth
        val targetAxisW = axisWidth.roundToPx()
        val sideW = ((totalW - targetAxisW) / 2).coerceAtLeast(0)
        // Exact symmetry: left = sideW, right = sideW, axis center = totalW / 2f
        val actualAxisW = (totalW - 2 * sideW).coerceAtLeast(0)
        val bottomGapPx = if (isLast) 0 else rowGap.roundToPx()

        val cardMeasurable = measurables[0]
        val oppMeasurable = measurables[1]
        val axisMeasurable = measurables[2]

        val minCardH = if (hasPhotos) PhotoCardMinHeight.roundToPx() else 54.dp.roundToPx()
        val cardPlaceable = cardMeasurable.measure(
            Constraints(
                minWidth = sideW,
                maxWidth = sideW,
                minHeight = minCardH,
                maxHeight = Constraints.Infinity,
            ),
        )

        val oppPlaceable = if (hasPhotos) {
            oppMeasurable.measure(Constraints.fixed(sideW, cardPlaceable.height))
        } else {
            oppMeasurable.measure(
                Constraints(
                    minWidth = sideW,
                    maxWidth = sideW,
                    minHeight = 0,
                    maxHeight = Constraints.Infinity,
                ),
            )
        }

        val contentH = maxOf(cardPlaceable.height, oppPlaceable.height)
        val cardY = (contentH - cardPlaceable.height) / 2
        val oppY = (contentH - oppPlaceable.height) / 2
        val totalH = contentH + bottomGapPx

        val axisPlaceable = axisMeasurable.measure(Constraints.fixed(actualAxisW, totalH))

        layout(totalW, totalH) {
            if (cardOnLeft) {
                cardPlaceable.placeRelative(0, cardY)
                axisPlaceable.placeRelative(sideW, 0)
                oppPlaceable.placeRelative(sideW + actualAxisW, oppY)
            } else {
                oppPlaceable.placeRelative(0, oppY)
                axisPlaceable.placeRelative(sideW, 0)
                cardPlaceable.placeRelative(sideW + actualAxisW, cardY)
            }
        }
    }
}

// Single-column Neat Premium card fallback for narrow panes / mobile (< 500dp)
@Composable
private fun NarrowTimelineRow(row: TimelineRowData) {
    val itemKey = row.itemKey
    val index = row.index
    val isFirst = row.isFirst
    val isLast = row.isLast
    val stepCount = row.stepCount
    val stepUi = row.stepUi
    val isActive = row.isActive
    val isPassed = row.isPassed
    val unit = row.unit
    val showQuickActions = row.showQuickActions
    val canEdit = row.canEdit
    val forPdf = row.forPdf
    val isFrench = row.isFrench
    val palette = row.palette
    val actions = row.actions
    val onSelect = row.onSelect
    val onEdit = row.onEdit
    val onMoveUp = row.onMoveUp
    val onMoveDown = row.onMoveDown
    val onDelete = row.onDelete
    val stop = stepUi.stop
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val resolvedPhotos = remember(stepUi.photos) { stepUi.photos.filter { it.path.isNotEmpty() } }
    val dateLabel = formatMapDateShort(stop.date, isFrench)
    val metaLabel = stepDistanceAndTransport(index, stepUi, unit)

    LeftSpineRowLayout(
        isLast = isLast,
        axisWidth = NarrowAxisWidth,
        gapAfterAxis = 8.dp,
        rowGap = NarrowRowGap,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (forPdf) Modifier else Modifier.hoverable(interaction)),
        axis = {
            TimelineSpineCanvas(
                isFirst = isFirst,
                isLast = isLast,
                isActive = isActive,
                isPassed = isPassed,
                rowGap = NarrowRowGap,
                palette = palette,
                modifier = Modifier.fillMaxSize(),
            )
        },
        content = {
            StepNarrativeCard(
                stop = stop,
                dateLabel = dateLabel,
                metaLabel = metaLabel,
                showMetaInsideCard = true,
                spineOnRight = false,
                isActive = isActive,
                isHovered = isHovered,
                showQuickActions = showQuickActions,
                canEdit = canEdit,
                forPdf = forPdf,
                stepCount = stepCount,
                palette = palette,
                actions = actions,
                interactionSource = interaction,
                onSelect = onSelect,
                onEdit = onEdit,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
                onDelete = onDelete,
                inlinePhotos = resolvedPhotos,
                itemKey = itemKey,
                compactPadding = true,
            )
        },
    )
}

// Clean compact side-by-side row (Minimal timeline mode): fixed 2-line height so hovering
// floats quick actions over the bottom-right corner with zero vertical layout shift.
@Composable
private fun CompactSideTimelineRow(row: TimelineRowData) {
    val index = row.index
    val isFirst = row.isFirst
    val isLast = row.isLast
    val stepCount = row.stepCount
    val stepUi = row.stepUi
    val isActive = row.isActive
    val isPassed = row.isPassed
    val unit = row.unit
    val showQuickActions = row.showQuickActions
    val canEdit = row.canEdit
    val forPdf = row.forPdf
    val isFrench = row.isFrench
    val palette = row.palette
    val actions = row.actions
    val onSelect = row.onSelect
    val onEdit = row.onEdit
    val onMoveUp = row.onMoveUp
    val onMoveDown = row.onMoveDown
    val onDelete = row.onDelete
    val stop = stepUi.stop
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val dateLabel = formatMapDateShort(stop.date, isFrench)
    val metaLabel = stepDistanceAndTransport(index, stepUi, unit)
    val rowShape = RoundedCornerShape(8.dp)
    val showQuickBar = canEdit && actions != null && (isHovered || (isActive && showQuickActions))

    LeftSpineRowLayout(
        isLast = isLast,
        axisWidth = CompactSideAxisWidth,
        gapAfterAxis = 6.dp,
        rowGap = CompactSideRowGap,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (forPdf) Modifier else Modifier
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onSelect)
                    .pointerHoverIcon(PointerIcon.Hand),
            ),
        axis = {
            TimelineSpineCanvas(
                isFirst = isFirst,
                isLast = isLast,
                isActive = isActive,
                isPassed = isPassed,
                rowGap = CompactSideRowGap,
                palette = palette,
                compact = true,
                modifier = Modifier.fillMaxSize(),
            )
        },
        content = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(rowShape)
                    .background(if (isActive) palette.timelineCardBg else Color.Transparent)
                    .then(
                        if (isActive || (!forPdf && isHovered)) {
                            Modifier.border(
                                width = 0.75.dp,
                                color = if (isActive) palette.timelineCardBorderActive else palette.timelineCardBorder,
                                shape = rowShape,
                            )
                        } else Modifier,
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stop.name,
                            style = NoteeStyle().copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.15).sp,
                                color = if (isActive) palette.accent else palette.text,
                                lineHeight = 16.sp,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (dateLabel.isNotEmpty()) {
                            Text(
                                text = dateLabel,
                                style = NoteeStyle().copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                    color = palette.textMuted,
                                ),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                    Text(
                        text = metaLabel,
                        style = NoteeStyle().copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Normal,
                            fontFeatureSettings = "tnum",
                            color = palette.textMuted.copy(alpha = 0.80f),
                            lineHeight = 14.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Overlaid via matchParentSize so hovering never shifts row height or dots
                if (showQuickBar && actions != null) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(end = 6.dp, bottom = 5.dp),
                        contentAlignment = Alignment.BottomEnd,
                    ) {
                        InlineStepQuickActions(
                            stop = stop,
                            actions = actions,
                            palette = palette,
                            canMoveUp = onMoveUp != null && stepCount > 1,
                            canMoveDown = onMoveDown != null && stepCount > 1,
                            onEdit = onEdit,
                            onMoveUp = onMoveUp,
                            onMoveDown = onMoveDown,
                            onDelete = onDelete,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun LeftSpineRowLayout(
    isLast: Boolean,
    axisWidth: Dp,
    gapAfterAxis: Dp,
    rowGap: Dp,
    modifier: Modifier = Modifier,
    axis: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Layout(
        content = {
            axis()
            content()
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val totalW = constraints.maxWidth
        val axisW = axisWidth.roundToPx()
        val gapW = gapAfterAxis.roundToPx()
        val contentW = (totalW - axisW - gapW).coerceAtLeast(0)
        val bottomGapPx = if (isLast) 0 else rowGap.roundToPx()

        val contentPlaceable = measurables[1].measure(
            Constraints(
                minWidth = contentW,
                maxWidth = contentW,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            ),
        )
        val totalH = contentPlaceable.height + bottomGapPx
        val axisPlaceable = measurables[0].measure(Constraints.fixed(axisW, totalH))

        layout(totalW, totalH) {
            axisPlaceable.placeRelative(0, 0)
            contentPlaceable.placeRelative(axisW + gapW, 0)
        }
    }
}

// Vertical editorial spine + mathematically centered dot (cx = width / 2, dotY = contentH / 2).
// Breaks the spine line cleanly around every dot instead of painting an opaque halo circle, so
// it stays seamless over pageBg, hoverGround, dark themes, and transparent PDF exports.
@Composable
private fun TimelineSpineCanvas(
    isFirst: Boolean,
    isLast: Boolean,
    isActive: Boolean,
    isPassed: Boolean,
    rowGap: Dp,
    palette: NoteeMapPalette,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val bottomGapPx = if (isLast) 0f else rowGap.toPx()
        val contentH = (size.height - bottomGapPx).coerceAtLeast(1f)
        val cx = size.width * 0.5f
        val dotY = contentH * 0.5f

        val spineStroke = (if (compact) 1.35.dp else 1.5.dp).toPx()
        val activeSpineColor = palette.accent.copy(alpha = 0.85f)
        val haloGap = when {
            isActive -> (if (compact) 8.5.dp else 10.5.dp).toPx()
            else -> (if (compact) 6.5.dp else 8.dp).toPx()
        }

        // Upper spine from top edge of row down to dot halo
        if (!isFirst) {
            val upperEnd = (dotY - haloGap).coerceAtLeast(0f)
            if (upperEnd > 0.5f) {
                val upperDone = isPassed || isActive
                drawLine(
                    color = if (upperDone) activeSpineColor else palette.spine,
                    start = Offset(cx, 0f),
                    end = Offset(cx, upperEnd),
                    strokeWidth = spineStroke,
                    cap = StrokeCap.Butt,
                )
            }
        }

        // Lower spine from dot halo down through the row gap to meet the next row seamlessly
        if (!isLast) {
            val lowerStart = (dotY + haloGap).coerceAtMost(size.height)
            if (size.height - lowerStart > 0.5f) {
                drawLine(
                    color = if (isPassed) activeSpineColor else palette.spine,
                    start = Offset(cx, lowerStart),
                    end = Offset(cx, size.height),
                    strokeWidth = spineStroke,
                    cap = StrokeCap.Butt,
                )
            }
        }

        // Centered step node dot
        val center = Offset(cx, dotY)
        when {
            isActive -> {
                val glowRadius = (if (compact) 8.dp else 10.dp).toPx()
                val ringRadius = (if (compact) 5.dp else 6.dp).toPx()
                val coreRadius = (if (compact) 2.7.dp else 3.3.dp).toPx()
                drawCircle(
                    color = palette.accent.copy(alpha = if (palette.isDark) 0.18f else 0.13f),
                    radius = glowRadius,
                    center = center,
                )
                drawCircle(
                    color = palette.accent,
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = palette.accent,
                    radius = coreRadius,
                    center = center,
                )
            }
            isPassed -> {
                drawCircle(
                    color = palette.accent,
                    radius = (if (compact) 3.1.dp else 3.7.dp).toPx(),
                    center = center,
                )
            }
            else -> {
                drawCircle(
                    color = palette.textHint,
                    radius = (if (compact) 3.dp else 3.5.dp).toPx(),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }
    }
}

// Neat Premium tactile narrative card: crisp hairline border, subtle elevation in Light,
// top specular sheen in Dark, and a 2.5dp spine-facing vertical accent bar when active.
// Quick actions overlay via matchParentSize so hovering never shifts card height, photos, or dots.
@Composable
private fun StepNarrativeCard(
    stop: NoteeMapStop,
    dateLabel: String,
    metaLabel: String,
    showMetaInsideCard: Boolean,
    spineOnRight: Boolean,
    isActive: Boolean,
    isHovered: Boolean,
    showQuickActions: Boolean,
    canEdit: Boolean,
    forPdf: Boolean,
    stepCount: Int,
    palette: NoteeMapPalette,
    actions: NoteeMapActions?,
    interactionSource: MutableInteractionSource,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    inlinePhotos: List<NoteeMapPhotoUiState>,
    itemKey: String,
    compactPadding: Boolean = false,
    minCardHeight: Dp = 0.dp,
) {
    val cardShape = RoundedCornerShape(CardCornerRadius)
    val showQuickBar = canEdit && actions != null && (isHovered || (isActive && showQuickActions))
    val showFooterMeta = showMetaInsideCard && metaLabel.isNotEmpty()
    val borderColor = if (isActive || (!forPdf && isHovered)) palette.timelineCardBorderActive else palette.timelineCardBorder

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!palette.isDark && !forPdf) {
                    Modifier.shadow(
                        elevation = 1.5.dp,
                        shape = cardShape,
                        ambientColor = Color(0xFF101216).copy(alpha = 0.08f),
                        spotColor = Color(0xFF101216).copy(alpha = 0.08f),
                    )
                } else Modifier,
            )
            .clip(cardShape)
            .background(palette.timelineCardBg)
            .border(1.dp, borderColor, cardShape)
            .drawWithContent {
                drawContent()
                // Subtle top specular highlight in Dark mode
                if (palette.isDark && palette.timelineCardTopSheen.alpha > 0f) {
                    val sheenInset = CardCornerRadius.toPx()
                    if (size.width > sheenInset * 2f) {
                        drawLine(
                            color = palette.timelineCardTopSheen,
                            start = Offset(sheenInset, 0.75.dp.toPx()),
                            end = Offset(size.width - sheenInset, 0.75.dp.toPx()),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }
                // Crisp 2.5dp vertical accent bar along the spine-facing edge of the active step
                if (isActive) {
                    val barW = 2.5.dp.toPx()
                    val insetY = 12.dp.toPx().coerceAtMost(size.height * 0.25f)
                    val barH = (size.height - insetY * 2f).coerceAtLeast(10.dp.toPx())
                    val barX = if (spineOnRight) size.width - barW else 0f
                    drawRoundRect(
                        color = palette.accent,
                        topLeft = Offset(barX, insetY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
            }
            .then(
                if (forPdf) Modifier else Modifier
                    .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onSelect)
                    .pointerHoverIcon(PointerIcon.Hand),
            ),
    ) {
        // Resting content column — zero hover-dependent children so measured height never changes
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minCardHeight)
                .padding(
                    horizontal = if (compactPadding) 14.dp else 17.dp,
                    vertical = if (compactPadding) 12.dp else 14.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stop.name,
                        style = NoteeStyle().copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp,
                            color = if (isActive) palette.accent else palette.text,
                            lineHeight = 18.sp,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (showMetaInsideCard && dateLabel.isNotEmpty()) {
                        Text(
                            text = dateLabel,
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                color = palette.textMuted,
                                lineHeight = 15.sp,
                            ),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }

                if (stop.note.isNotBlank()) {
                    Text(
                        text = stop.note,
                        style = NoteeStyle().copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = palette.textMuted,
                            lineHeight = 19.sp,
                        ),
                    )
                }

                if (inlinePhotos.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    StepPhotoFrame(
                        itemKey = itemKey,
                        photos = inlinePhotos,
                        palette = palette,
                        forPdf = forPdf,
                        onFallbackClick = onSelect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp),
                    )
                }
            }

            if (showFooterMeta) {
                Text(
                    text = metaLabel,
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        color = palette.textMuted.copy(alpha = 0.80f),
                        lineHeight = 15.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }

        // Hover/touch quick actions float cleanly via matchParentSize — zero layout shift
        if (showQuickBar && actions != null) {
            val actionsAlignment = if (showMetaInsideCard) Alignment.BottomEnd else Alignment.TopEnd
            val actionsPadding = if (showMetaInsideCard) {
                PaddingValues(end = 10.dp, bottom = 9.dp)
            } else {
                PaddingValues(end = 10.dp, top = 10.dp)
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(actionsPadding),
                contentAlignment = actionsAlignment,
            ) {
                InlineStepQuickActions(
                    stop = stop,
                    actions = actions,
                    palette = palette,
                    canMoveUp = onMoveUp != null && stepCount > 1,
                    canMoveDown = onMoveDown != null && stepCount > 1,
                    onEdit = onEdit,
                    onMoveUp = onMoveUp,
                    onMoveDown = onMoveDown,
                    onDelete = onDelete,
                )
            }
        }
    }
}

// Flush-height gallery photo frame matching the sibling narrative card pixel-for-pixel.
@Composable
private fun StepPhotoFrame(
    itemKey: String,
    photos: List<NoteeMapPhotoUiState>,
    palette: NoteeMapPalette,
    forPdf: Boolean,
    onFallbackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewer = LocalNoteeLargeViewer.current
    val shape = RoundedCornerShape(CardCornerRadius)

    Box(
        modifier = modifier
            .then(
                if (!palette.isDark && !forPdf) {
                    Modifier.shadow(
                        elevation = 1.5.dp,
                        shape = shape,
                        ambientColor = Color(0xFF101216).copy(alpha = 0.08f),
                        spotColor = Color(0xFF101216).copy(alpha = 0.08f),
                    )
                } else Modifier,
            )
            .clip(shape)
            .background(palette.timelineCardBg),
    ) {
        if (photos.size == 1) {
            val photo = photos[0]
            PhotoTile(
                itemKey = itemKey,
                photo = photo,
                showCaption = photo.alt.isNotBlank(),
                extraCount = 0,
                viewer = viewer,
                forPdf = forPdf,
                onFallbackClick = onFallbackClick,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val shown = photos.take(2)
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                shown.forEachIndexed { tileIdx, photo ->
                    val extra = if (tileIdx == shown.lastIndex && photos.size > 2) photos.size - 2 else 0
                    PhotoTile(
                        itemKey = itemKey,
                        photo = photo,
                        showCaption = photo.alt.isNotBlank() && extra == 0,
                        extraCount = extra,
                        viewer = viewer,
                        forPdf = forPdf,
                        onFallbackClick = onFallbackClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }

        // Crisp subtle inner hairline ring over photo corners
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, palette.photoRing, shape),
        )
    }
}

@Composable
private fun PhotoTile(
    itemKey: String,
    photo: NoteeMapPhotoUiState,
    showCaption: Boolean,
    extraCount: Int,
    viewer: com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeLargeViewer?,
    forPdf: Boolean,
    onFallbackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.then(
            if (!forPdf) {
                Modifier
                    .clickable(role = Role.Button) {
                        if (viewer != null && photo.viewerIndex >= 0) {
                            viewer.open(itemKey, photo.viewerIndex)
                        } else {
                            onFallbackClick()
                        }
                    }
                    .pointerHoverIcon(PointerIcon.Hand)
            } else Modifier,
        ),
    ) {
        NoteePicture(
            path = photo.path,
            look = NoteePictureLook(),
            fill = true,
            modifier = Modifier.fillMaxSize(),
        )

        if (showCaption) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color(0xFF0C0E12).copy(alpha = 0.56f),
                        ),
                    )
                    .padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 9.dp),
            ) {
                Text(
                    text = photo.alt,
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.93f),
                        lineHeight = 15.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (extraCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF0C0E12).copy(alpha = 0.64f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "+$extraCount",
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        color = Color.White,
                    ),
                )
            }
        }
    }
}

// Opposite column when a step has no photos: clean human date & distance/transport milestone
// vertically centered right across from the center dot.
@Composable
private fun StepDateMilestone(
    dateLabel: String,
    metaLabel: String,
    alignEnd: Boolean,
    isActive: Boolean,
    palette: NoteeMapPalette,
    forPdf: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (forPdf) Modifier else Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .pointerHoverIcon(PointerIcon.Hand),
            )
            .padding(
                start = if (alignEnd) 0.dp else 4.dp,
                end = if (alignEnd) 4.dp else 0.dp,
            ),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (dateLabel.isNotEmpty()) {
            Text(
                text = dateLabel,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    color = if (isActive) palette.accent else palette.text.copy(alpha = 0.78f),
                    lineHeight = 17.sp,
                    textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                ),
                maxLines = 1,
                softWrap = false,
            )
            if (metaLabel.isNotEmpty()) {
                Text(
                    text = metaLabel,
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Normal,
                        fontFeatureSettings = "tnum",
                        color = palette.textMuted.copy(alpha = 0.80f),
                        lineHeight = 15.sp,
                        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (metaLabel.isNotEmpty()) {
            Text(
                text = metaLabel,
                style = NoteeStyle().copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    color = if (isActive) palette.accent else palette.textMuted,
                    lineHeight = 16.sp,
                    textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// Keep rememberFilePickerLauncher strictly inside this hover-only composable so resting
// documents, PDF exports, and headless tests never read LocalAppConfiguration.current.
@Composable
private fun InlineStepQuickActions(
    stop: NoteeMapStop,
    actions: NoteeMapActions,
    palette: NoteeMapPalette,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val photoPicker = rememberFilePickerLauncher(
        type = PickerType.Image,
        mode = PickerMode.Single,
        platformSettings = LocalAppConfiguration.current.platformSettings,
    ) { picked ->
        if (picked == null) return@rememberFilePickerLauncher
        scope.launch {
            val bytes = runCatching { picked.readBytes() }.getOrNull() ?: return@launch
            val stored = actions.onStorePhoto(picked.name, bytes) ?: return@launch
            val nextDate = stop.date.ifBlank { stored.exif.date.orEmpty() }
            val nextPhotos = stop.photos + NoteeMapPhotoRef(alt = stored.caption, dest = stored.storedName)
            actions.onUpdateStop(stop.bodyLineIndex, stop.copy(date = nextDate, photos = nextPhotos))
        }
    }
    val shape = RoundedCornerShape(6.dp)
    val editText = stringResource(Res.string.composition_map_edit)
    val photoText = "+ ${stringResource(Res.string.composition_map_add_photo)}"
    val moveUpDesc = stringResource(Res.string.composition_map_move_up)
    val moveDownDesc = stringResource(Res.string.composition_map_move_down)
    val deleteDesc = stringResource(Res.string.composition_map_delete_step)

    Row(
        modifier = Modifier
            .shadow(2.dp, shape, ambientColor = Color.Black.copy(alpha = 0.08f))
            .clip(shape)
            .background(palette.pillBg)
            .border(0.75.dp, palette.timelineCardBorderActive, shape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = editText,
            style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = palette.accent),
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onEdit)
                .pointerHoverIcon(PointerIcon.Hand),
        )
        Text("·", style = NoteeStyle().copy(fontSize = 10.5.sp, color = palette.textHint.copy(alpha = 0.55f)))
        Text(
            text = photoText,
            style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = palette.textMuted),
            modifier = Modifier
                .clickable(role = Role.Button, onClick = { photoPicker.launch() })
                .pointerHoverIcon(PointerIcon.Hand),
        )
        if (canMoveUp && onMoveUp != null) {
            Text("·", style = NoteeStyle().copy(fontSize = 10.5.sp, color = palette.textHint.copy(alpha = 0.55f)))
            Text(
                text = "↑",
                style = NoteeStyle().copy(fontSize = 10.5.sp, color = palette.textMuted),
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onMoveUp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = moveUpDesc },
            )
        }
        if (canMoveDown && onMoveDown != null) {
            Text("·", style = NoteeStyle().copy(fontSize = 10.5.sp, color = palette.textHint.copy(alpha = 0.55f)))
            Text(
                text = "↓",
                style = NoteeStyle().copy(fontSize = 10.5.sp, color = palette.textMuted),
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onMoveDown)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = moveDownDesc },
            )
        }
        if (onDelete != null) {
            Text("·", style = NoteeStyle().copy(fontSize = 10.5.sp, color = palette.textHint.copy(alpha = 0.55f)))
            Text(
                text = "×",
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = palette.textMuted),
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onDelete)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = deleteDesc },
            )
        }
    }
}

internal fun formatMapDateShort(isoDate: String, french: Boolean): String {
    if (isoDate.length < 10) return ""
    val parts = isoDate.split('-')
    if (parts.size != 3) return ""
    val monthIdx = (parts[1].toIntOrNull() ?: return "") - 1
    if (monthIdx !in 0..11) return ""
    val day = parts[2].take(2).toIntOrNull() ?: return ""
    val months = if (french) MONTHS_FR else MONTHS_EN
    return "$day ${months[monthIdx]}"
}

private val MONTHS_FR = listOf("janv.", "févr.", "mars", "avril", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")
private val MONTHS_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
