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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.notee.NoteeMapStats
import com.melanoxy.noteelus.notee.NoteeMapUnit
import com.melanoxy.noteelus.notee.formatMapDistance
import com.melanoxy.noteelus.ui.theme.EditorFontFamily
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_map_add_step
import noteelus.composeapp.generated.resources.composition_map_days_short
import noteelus.composeapp.generated.resources.composition_map_empty_hint
import noteelus.composeapp.generated.resources.composition_map_move_down
import noteelus.composeapp.generated.resources.composition_map_move_up
import noteelus.composeapp.generated.resources.composition_map_stops_short
import org.jetbrains.compose.resources.stringResource

// Pure minimalist editorial vertical timeline inspired by the approved v2 design:
// straight hairline spine (zero zig-zag curve), bold accent progress stroke down to the active dot,
// quiet monospace dates on the left, bold cumulative distance on the active row, uppercase numbered
// labels on the right, subtle photo indicator dot, and quick ↑ ↓ reordering.

private val TimelineRowHeight = 40.dp
private val LeftMetricWidth = 74.dp
private val AxisColumnWidth = 22.dp

@Composable
internal fun NoteeMapTimeline(
    steps: List<NoteeMapStepUiState>,
    stats: NoteeMapStats,
    unit: NoteeMapUnit,
    activeIndex: Int,
    canEdit: Boolean,
    isFrench: Boolean,
    palette: NoteeMapPalette,
    onSelect: (Int) -> Unit,
    onReorder: ((fromLine: Int, toLine: Int) -> Unit)?,
    onAddClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val monoFont = EditorFontFamily()
    val unitLabel = if (unit == NoteeMapUnit.Mi) "mi" else "km"
    val secondarySummary = stats.durationDays?.let { stringResource(Res.string.composition_map_days_short, it) }
        ?: stringResource(Res.string.composition_map_stops_short, steps.size)
    val summaryText = "${formatMapDistance(stats.totalKm, unit)} $unitLabel · $secondarySummary"

    Column(
        modifier = modifier
            .background(palette.timelineBg),
    ) {
        Text(
            text = summaryText.lowercase(),
            style = NoteeStyle().copy(
                fontFamily = monoFont,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.7.sp,
                color = palette.textMuted,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        )

        if (steps.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.composition_map_empty_hint),
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = palette.textHint,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp,
                    ),
                )
            }
        } else {
            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                val totalHeight = TimelineRowHeight * steps.size
                // Pure vertical hairline spine + accent progress line + step dots (NO zig-zag curve!)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(totalHeight),
                ) {
                    val axisX = (LeftMetricWidth + AxisColumnWidth / 2).toPx()
                    val rowPx = TimelineRowHeight.toPx()
                    val yStart = rowPx * 0.5f
                    val yEnd = rowPx * (steps.size - 0.5f)
                    val clampedActive = activeIndex.coerceIn(0, steps.lastIndex)
                    val yActive = rowPx * (clampedActive + 0.5f)

                    if (steps.size > 1) {
                        drawLine(
                            color = palette.spine,
                            start = Offset(axisX, yStart),
                            end = Offset(axisX, yEnd),
                            strokeWidth = 1.dp.toPx(),
                        )
                        if (clampedActive > 0) {
                            drawLine(
                                color = palette.accent,
                                start = Offset(axisX, yStart),
                                end = Offset(axisX, yActive),
                                strokeWidth = 2.6.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }

                    for (idx in steps.indices) {
                        val cy = rowPx * (idx + 0.5f)
                        val center = Offset(axisX, cy)
                        when {
                            idx == clampedActive -> {
                                drawCircle(palette.accent.copy(alpha = 0.16f), radius = 7.5.dp.toPx(), center = center)
                                drawCircle(palette.accent, radius = 4.2.dp.toPx(), center = center)
                            }
                            idx < clampedActive -> {
                                drawCircle(palette.accent, radius = 2.3.dp.toPx(), center = center)
                            }
                            else -> {
                                drawCircle(palette.timelineBg, radius = 2.4.dp.toPx(), center = center)
                                drawCircle(palette.spine, radius = 2.4.dp.toPx(), center = center, style = Stroke(1.25.dp.toPx()))
                            }
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    steps.forEachIndexed { idx, stepUi ->
                        TimelineStepRow(
                            index = idx,
                            stepCount = steps.size,
                            stepUi = stepUi,
                            isActive = idx == activeIndex,
                            unit = unit,
                            isFrench = isFrench,
                            canReorder = canEdit && onReorder != null && steps.size > 1,
                            palette = palette,
                            monoFont = monoFont,
                            onClick = { onSelect(idx) },
                            onMoveUp = if (idx > 0 && onReorder != null) {
                                { onReorder(stepUi.stop.bodyLineIndex, steps[idx - 1].stop.bodyLineIndex) }
                            } else null,
                            onMoveDown = if (idx < steps.lastIndex && onReorder != null) {
                                { onReorder(stepUi.stop.bodyLineIndex, steps[idx + 1].stop.bodyLineIndex) }
                            } else null,
                        )
                    }
                }
            }
        }

        if (canEdit && onAddClick != null) {
            HorizontalDivider(thickness = 0.5.dp, color = palette.border)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            ) {
                val shape = RoundedCornerShape(7.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .border(0.75.dp, palette.border, shape)
                        .clickable(role = Role.Button, onClick = onAddClick)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "+ ${stringResource(Res.string.composition_map_add_step)}",
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textMuted,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineStepRow(
    index: Int,
    stepCount: Int,
    stepUi: NoteeMapStepUiState,
    isActive: Boolean,
    unit: NoteeMapUnit,
    isFrench: Boolean,
    canReorder: Boolean,
    palette: NoteeMapPalette,
    monoFont: androidx.compose.ui.text.font.FontFamily,
    onClick: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(6.dp)
    val moveUpLabel = stringResource(Res.string.composition_map_move_up)
    val moveDownLabel = stringResource(Res.string.composition_map_move_down)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TimelineRowHeight)
            .clip(shape)
            .background(if (isHovered) palette.text.copy(alpha = 0.045f) else androidx.compose.ui.graphics.Color.Transparent)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left metric column: bold cumulative distance on active step, quiet date on others
        Box(
            modifier = Modifier
                .width(LeftMetricWidth)
                .padding(end = 10.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (isActive) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatMapDistance(stepUi.cumulativeKm, unit),
                        style = NoteeStyle().copy(
                            fontFamily = monoFont,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            color = palette.text,
                            lineHeight = 13.sp,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = if (unit == NoteeMapUnit.Mi) "MI" else "KM",
                        style = NoteeStyle().copy(
                            fontFamily = monoFont,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.8.sp,
                            color = palette.textMuted,
                            lineHeight = 9.sp,
                        ),
                        maxLines = 1,
                    )
                }
            } else {
                val dateLabel = formatMapDateShort(stepUi.stop.date, isFrench)
                if (dateLabel.isNotEmpty()) {
                    Text(
                        text = dateLabel,
                        style = NoteeStyle().copy(
                            fontFamily = monoFont,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.4.sp,
                            color = palette.textHint,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        // Axis spacer (drawn by Canvas behind)
        Spacer(Modifier.width(AxisColumnWidth))

        // Right uppercase numbered label + subtle photo indicator + hover reorder buttons
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 6.dp, end = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val rank = (index + 1).toString().padStart(2, '0')
                Text(
                    text = "$rank ${stepUi.stop.name.uppercase()}",
                    style = NoteeStyle().copy(
                        fontFamily = monoFont,
                        fontSize = 10.5.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.7.sp,
                        color = if (isActive) palette.accent else palette.textMuted,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (stepUi.photos.isNotEmpty() && !(canReorder && isHovered)) {
                    Box(
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(if (isActive) palette.accent.copy(alpha = 0.7f) else palette.textHint),
                    )
                }
            }

            if (canReorder && isHovered && stepCount > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.timelineBg.copy(alpha = 0.94f))
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onMoveUp != null) {
                        ReorderMiniButton("↑", moveUpLabel, palette, onMoveUp)
                    }
                    if (onMoveDown != null) {
                        ReorderMiniButton("↓", moveDownLabel, palette, onMoveDown)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReorderMiniButton(
    glyph: String,
    a11yLabel: String,
    palette: NoteeMapPalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11yLabel },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = palette.textMuted),
        )
    }
}

internal fun formatMapDateShort(isoDate: String, french: Boolean): String {
    if (isoDate.length < 10) return ""
    val parts = isoDate.split('-')
    if (parts.size != 3) return ""
    val monthIdx = (parts[1].toIntOrNull() ?: return "") - 1
    if (monthIdx !in 0..11) return ""
    val months = if (french) MONTHS_FR else MONTHS_EN
    return "${parts[2]} ${months[monthIdx]}"
}

private val MONTHS_FR = listOf("JAN", "FÉV", "MAR", "AVR", "MAI", "JUN", "JUL", "AOÛ", "SEP", "OCT", "NOV", "DÉC")
private val MONTHS_EN = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
