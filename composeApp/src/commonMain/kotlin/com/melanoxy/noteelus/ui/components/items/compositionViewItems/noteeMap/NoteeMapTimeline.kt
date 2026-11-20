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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import com.melanoxy.noteelus.ui.theme.EditorFontFamily
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_map_add_photo
import noteelus.composeapp.generated.resources.composition_map_delete_step
import noteelus.composeapp.generated.resources.composition_map_edit
import noteelus.composeapp.generated.resources.composition_map_empty_hint
import noteelus.composeapp.generated.resources.composition_map_move_down
import noteelus.composeapp.generated.resources.composition_map_move_up
import noteelus.composeapp.generated.resources.composition_map_transport_boat
import noteelus.composeapp.generated.resources.composition_map_transport_flight
import noteelus.composeapp.generated.resources.composition_map_transport_land
import noteelus.composeapp.generated.resources.composition_map_transport_walk
import org.jetbrains.compose.resources.stringResource

// Print-first minimalist editorial vertical itinerary:
// - Flows completely down the page with ZERO internal scrollbars so every step, note, and photo
//   renders crisply on printed/PDF documents.
// - Straight hairline vertical spine with accent progress segment down to the active stop dot.
// - In-app hover/active state reveals discreet inline quick actions (Modifier, + Photo, ↑ ↓, Suppr.)
//   without cluttering the resting document.

private val AxisColumnWidth = 24.dp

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
    val monoFont = EditorFontFamily()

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
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = palette.textHint,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp,
                ),
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = if (compactSide) 12.dp else 4.dp,
                end = 4.dp,
                top = if (compactSide) 14.dp else 16.dp,
                bottom = if (compactSide) 10.dp else 4.dp,
            ),
    ) {
        steps.forEachIndexed { idx, stepUi ->
            EditorialItineraryRow(
                itemKey = itemKey,
                index = idx,
                isFirst = idx == 0,
                isLast = idx == steps.lastIndex,
                stepCount = steps.size,
                stepUi = stepUi,
                isActive = idx == activeIndex,
                isPassed = idx < activeIndex,
                unit = unit,
                compactSide = compactSide,
                showQuickActions = showQuickActions,
                canEdit = canEdit && !forPdf && actions != null,
                forPdf = forPdf,
                isFrench = isFrench,
                palette = palette,
                monoFont = monoFont,
                actions = actions,
                onSelect = { onSelect(idx) },
                onEdit = { onEditStep(idx) },
                onMoveUp = if (idx > 0 && actions != null) {
                    { actions.onReorderStop(stepUi.stop.bodyLineIndex, steps[idx - 1].stop.bodyLineIndex) }
                } else null,
                onMoveDown = if (idx < steps.lastIndex && actions != null) {
                    { actions.onReorderStop(stepUi.stop.bodyLineIndex, steps[idx + 1].stop.bodyLineIndex) }
                } else null,
                onDelete = if (actions != null) {
                    { actions.onDeleteStop(stepUi.stop.bodyLineIndex) }
                } else null,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorialItineraryRow(
    itemKey: String,
    index: Int,
    isFirst: Boolean,
    isLast: Boolean,
    stepCount: Int,
    stepUi: NoteeMapStepUiState,
    isActive: Boolean,
    isPassed: Boolean,
    unit: NoteeMapUnit,
    compactSide: Boolean,
    showQuickActions: Boolean,
    canEdit: Boolean,
    forPdf: Boolean,
    isFrench: Boolean,
    palette: NoteeMapPalette,
    monoFont: androidx.compose.ui.text.font.FontFamily,
    actions: NoteeMapActions?,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val stop = stepUi.stop
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val viewer = LocalNoteeLargeViewer.current

    val leftWidth = if (compactSide) 76.dp else 84.dp
    val unitSuffix = if (unit == NoteeMapUnit.Mi) "mi" else "km"
    val dateLabel = formatMapDateShort(stop.date, isFrench)
    val kmLabel = "${formatMapDistance(stepUi.cumulativeKm, unit)} $unitSuffix"
    val modeLabel = when (stop.transport) {
        NoteeMapTransport.Flight -> stringResource(Res.string.composition_map_transport_flight).lowercase()
        NoteeMapTransport.Land -> stringResource(Res.string.composition_map_transport_land).lowercase()
        NoteeMapTransport.Boat -> stringResource(Res.string.composition_map_transport_boat).lowercase()
        NoteeMapTransport.Walk -> stringResource(Res.string.composition_map_transport_walk).lowercase()
        NoteeMapTransport.Auto -> ""
    }

    val rowShape = RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(rowShape)
            .background(if (!forPdf && isHovered) palette.text.copy(alpha = 0.032f) else Color.Transparent)
            .then(
                if (forPdf) Modifier else Modifier
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onSelect)
                    .pointerHoverIcon(PointerIcon.Hand),
            ),
    ) {
        // Left column: quiet monospace date + cumulative distance
        Column(
            modifier = Modifier
                .width(leftWidth)
                .padding(end = if (compactSide) 8.dp else 10.dp, top = 1.dp, bottom = if (isLast) 2.dp else 14.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (dateLabel.isNotEmpty()) {
                Text(
                    text = dateLabel,
                    style = NoteeStyle().copy(
                        fontFamily = monoFont,
                        fontSize = 10.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        letterSpacing = 0.45.sp,
                        color = if (isActive) palette.accent else palette.textMuted,
                        lineHeight = 13.sp,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                text = kmLabel,
                style = NoteeStyle().copy(
                    fontFamily = monoFont,
                    fontSize = 9.5.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    letterSpacing = 0.2.sp,
                    color = if (isActive) palette.text else palette.textHint,
                    lineHeight = 12.sp,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }

        // Center straight vertical editorial spine + dot (automatically spans full row height)
        Canvas(
            modifier = Modifier
                .width(AxisColumnWidth)
                .fillMaxHeight(),
        ) {
            val cx = size.width * 0.5f
            val dotY = 7.5.dp.toPx()

            // Upper connecting spine from previous row
            if (!isFirst) {
                val upperDone = isPassed || isActive
                drawLine(
                    color = if (upperDone) palette.accent else palette.spine,
                    start = Offset(cx, 0f),
                    end = Offset(cx, dotY),
                    strokeWidth = (if (upperDone) 2.2.dp else 1.dp).toPx(),
                )
            }
            // Lower connecting spine to next row
            if (!isLast) {
                drawLine(
                    color = if (isPassed) palette.accent else palette.spine,
                    start = Offset(cx, dotY),
                    end = Offset(cx, size.height),
                    strokeWidth = (if (isPassed) 2.2.dp else 1.dp).toPx(),
                    cap = StrokeCap.Butt,
                )
            }

            // Step node dot
            val center = Offset(cx, dotY)
            when {
                isActive -> {
                    drawCircle(palette.accent.copy(alpha = 0.16f), radius = 7.5.dp.toPx(), center = center)
                    drawCircle(palette.pageBg, radius = 4.6.dp.toPx(), center = center)
                    drawCircle(palette.accent, radius = 4.6.dp.toPx(), center = center, style = Stroke(1.6.dp.toPx()))
                    drawCircle(palette.accent, radius = 2.6.dp.toPx(), center = center)
                }
                isPassed -> {
                    drawCircle(palette.accent, radius = 3.2.dp.toPx(), center = center)
                }
                else -> {
                    drawCircle(palette.pageBg, radius = 3.2.dp.toPx(), center = center)
                    drawCircle(palette.spine, radius = 3.2.dp.toPx(), center = center, style = Stroke(1.3.dp.toPx()))
                }
            }
        }

        // Right column: rank + place + quiet transport + inline quick actions + full note + photo thumbnails
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp, bottom = if (isLast) 2.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val rank = (index + 1).toString().padStart(2, '0')
                Text(
                    text = rank,
                    style = NoteeStyle().copy(
                        fontFamily = monoFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.5.sp,
                        color = palette.textHint,
                    ),
                )
                Text(
                    text = stop.name.uppercase(),
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.75.sp,
                        color = if (isActive) palette.accent else palette.text,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (modeLabel.isNotEmpty() && !compactSide) {
                    Text(
                        text = "· $modeLabel",
                        style = NoteeStyle().copy(
                            fontFamily = monoFont,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.4.sp,
                            color = palette.textHint,
                        ),
                    )
                }

                // Inline discreet quick actions: ONLY in-app when hovering/interacting, NEVER at rest or in PDF
                if (canEdit && actions != null && (isHovered || (isActive && showQuickActions))) {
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

            if (stop.note.isNotBlank()) {
                Text(
                    text = stop.note,
                    style = NoteeStyle().copy(
                        fontSize = if (compactSide) 11.sp else 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = palette.textMuted,
                        lineHeight = if (compactSide) 15.5.sp else 17.sp,
                    ),
                )
            }

            val resolvedPhotos = stepUi.photos.filter { it.path.isNotEmpty() }
            if (resolvedPhotos.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    resolvedPhotos.forEach { photo ->
                        val thumbShape = RoundedCornerShape(4.dp)
                        Box(
                            modifier = Modifier
                                .size(width = 76.dp, height = 48.dp)
                                .clip(thumbShape)
                                .background(palette.ocean)
                                .then(
                                    if (!forPdf && viewer != null) {
                                        Modifier
                                            .clickable(role = Role.Button) {
                                                viewer.open(itemKey, photo.viewerIndex)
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
                        }
                    }
                }
            }
        }
    }
}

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
    val shape = RoundedCornerShape(5.dp)
    val editText = stringResource(Res.string.composition_map_edit)
    val photoText = "+ ${stringResource(Res.string.composition_map_add_photo)}"
    val moveUpDesc = stringResource(Res.string.composition_map_move_up)
    val moveDownDesc = stringResource(Res.string.composition_map_move_down)
    val deleteDesc = stringResource(Res.string.composition_map_delete_step)

    Row(
        modifier = Modifier
            .clip(shape)
            .background(palette.pillBg)
            .border(0.65.dp, palette.border, shape)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = editText,
            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = palette.accent),
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onEdit)
                .pointerHoverIcon(PointerIcon.Hand),
        )
        Text("·", style = NoteeStyle().copy(fontSize = 10.sp, color = palette.border))
        Text(
            text = photoText,
            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Normal, color = palette.textMuted),
            modifier = Modifier
                .clickable(role = Role.Button, onClick = { photoPicker.launch() })
                .pointerHoverIcon(PointerIcon.Hand),
        )
        if (canMoveUp && onMoveUp != null) {
            Text("·", style = NoteeStyle().copy(fontSize = 10.sp, color = palette.border))
            Text(
                text = "↑",
                style = NoteeStyle().copy(fontSize = 10.sp, color = palette.textMuted),
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onMoveUp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = moveUpDesc },
            )
        }
        if (canMoveDown && onMoveDown != null) {
            Text("·", style = NoteeStyle().copy(fontSize = 10.sp, color = palette.border))
            Text(
                text = "↓",
                style = NoteeStyle().copy(fontSize = 10.sp, color = palette.textMuted),
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onMoveDown)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = moveDownDesc },
            )
        }
        if (onDelete != null) {
            Text("·", style = NoteeStyle().copy(fontSize = 10.sp, color = palette.border))
            Text(
                text = "×",
                style = NoteeStyle().copy(fontSize = 11.sp, color = palette.textMuted),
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
    val months = if (french) MONTHS_FR else MONTHS_EN
    return "${parts[2]} ${months[monthIdx]}"
}

private val MONTHS_FR = listOf("JAN", "FÉV", "MAR", "AVR", "MAI", "JUN", "JUL", "AOÛ", "SEP", "OCT", "NOV", "DÉC")
private val MONTHS_EN = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
