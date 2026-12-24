package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.notee.NoteeMapPhotoRef
import com.melanoxy.noteelus.core.notee.NoteeMapStop
import com.melanoxy.noteelus.core.notee.NoteeMapTransport
import com.melanoxy.noteelus.core.notee.NoteeMapUnit
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.notee.WorldAtlas
import com.melanoxy.noteelus.core.notee.formatMapDistance
import com.melanoxy.noteelus.core.filekit.core.PickerMode
import com.melanoxy.noteelus.core.filekit.core.PickerType
import com.melanoxy.noteelus.core.filekit.rememberFilePickerLauncher
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.LocalNoteeLargeViewer
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneSelection
import com.melanoxy.noteelus.ui.screens.composition.suppressPaneBlockClick
import com.melanoxy.noteelus.core.designsystem.theme.EditorFontFamily
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_map_add_photo
import com.melanoxy.noteelus.core.resources.composition_map_cancel
import com.melanoxy.noteelus.core.resources.composition_map_close
import com.melanoxy.noteelus.core.resources.composition_map_delete_step
import com.melanoxy.noteelus.core.resources.composition_map_departure
import com.melanoxy.noteelus.core.resources.composition_map_edit_step
import com.melanoxy.noteelus.core.resources.composition_map_no_photos
import com.melanoxy.noteelus.core.resources.composition_map_save
import com.melanoxy.noteelus.core.resources.composition_map_step_date
import com.melanoxy.noteelus.core.resources.composition_map_step_name
import com.melanoxy.noteelus.core.resources.composition_map_step_note
import com.melanoxy.noteelus.core.resources.composition_map_transport_auto
import com.melanoxy.noteelus.core.resources.composition_map_transport_boat
import com.melanoxy.noteelus.core.resources.composition_map_transport_flight
import com.melanoxy.noteelus.core.resources.composition_map_transport_land
import com.melanoxy.noteelus.core.resources.composition_map_transport_walk
import org.jetbrains.compose.resources.stringResource

// Floating editorial step detail & photo card anchored in the bottom-right corner of the map.
// Displays up to 2 crisp photo thumbnails rendered via NoteePicture (opening Noteelus's native
// LocalNoteeLargeViewer fullscreen lightbox) plus quick edit, + Photo, and delete actions.

@Composable
internal fun NoteeMapStepCard(
    itemKey: String,
    index: Int,
    stepUi: NoteeMapStepUiState,
    atlas: WorldAtlas,
    unit: NoteeMapUnit,
    isFrench: Boolean,
    actions: NoteeMapActions?,
    palette: NoteeMapPalette,
    onClose: () -> Unit,
    startInEditMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val stop = stepUi.stop
    val monoFont = EditorFontFamily()
    val viewer = LocalNoteeLargeViewer.current
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(10.dp)
    var editing by remember(stop.bodyLineIndex, stop.name, startInEditMode) { mutableStateOf(startInEditMode && actions != null) }

    val photoPicker = rememberFilePickerLauncher(
        type = PickerType.Image,
        mode = PickerMode.Single,
        platformSettings = LocalAppConfiguration.current.platformSettings,
    ) { picked ->
        if (picked == null || actions == null) return@rememberFilePickerLauncher
        scope.launch {
            val bytes = runCatching { picked.readBytes() }.getOrNull() ?: return@launch
            val stored = actions.onStorePhoto(picked.name, bytes) ?: return@launch
            val nextDate = stop.date.ifBlank { stored.exif.date.orEmpty() }
            val nextPhotos = stop.photos + NoteeMapPhotoRef(alt = stored.caption, dest = stored.storedName)
            actions.onUpdateStop(stop.bodyLineIndex, stop.copy(date = nextDate, photos = nextPhotos))
        }
    }

    val paneSelection = LocalPaneSelection.current
    Box(
        modifier = modifier
            .width(282.dp)
            .shadow(8.dp, shape, ambientColor = Color.Black.copy(alpha = 0.16f), spotColor = Color.Black.copy(alpha = 0.16f))
            .clip(shape)
            .background(palette.pillBg)
            .border(0.75.dp, palette.border, shape)
            .suppressPaneBlockClick(paneSelection)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (editing && actions != null) {
            StepInlineEditor(
                stop = stop,
                palette = palette,
                onCancel = { editing = false },
                onSave = { updated ->
                    actions.onUpdateStop(stop.bodyLineIndex, updated)
                    editing = false
                },
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Header: "04 Kyoto" + edit / +photo / delete / close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = (index + 1).toString().padStart(2, '0'),
                            style = NoteeStyle().copy(
                                fontFamily = monoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                            ),
                        )
                        Text(
                            text = stop.name,
                            style = NoteeStyle().copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.text,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (actions != null) {
                            val editDesc = stringResource(Res.string.composition_map_edit_step)
                            CardMiniIcon(editDesc, palette, onClick = { editing = true }) {
                                Icon(
                                    imageVector = ActionbarIconPack.Pencil,
                                    contentDescription = null,
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            val deleteDesc = stringResource(Res.string.composition_map_delete_step)
                            CardMiniIcon(deleteDesc, palette, onClick = { actions.onDeleteStop(stop.bodyLineIndex) }) {
                                Icon(
                                    imageVector = ActionbarIconPack.Trash,
                                    contentDescription = null,
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                        val closeDesc = stringResource(Res.string.composition_map_close)
                        CardMiniIcon(closeDesc, palette, onClick = onClose) {
                            Icon(
                                imageVector = NoteeIconPack.X,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }

                // Meta line: Country · Date · Cumulative distance
                val countryName = if (stop.iso.isNotBlank()) atlas.countryName(stop.iso, isFrench) else ""
                val dateShort = formatMapDateShort(stop.date, isFrench)
                val distLabel = if (index == 0) {
                    stringResource(Res.string.composition_map_departure)
                } else {
                    "${formatMapDistance(stepUi.cumulativeKm, unit)} ${if (unit == NoteeMapUnit.Mi) "mi" else "km"}"
                }
                val metaParts = listOfNotNull(
                    countryName.takeIf { it.isNotEmpty() },
                    dateShort.takeIf { it.isNotEmpty() },
                    distLabel,
                ).joinToString(" · ")
                Text(
                    text = metaParts,
                    style = NoteeStyle().copy(
                        fontFamily = monoFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.2.sp,
                        color = palette.textMuted,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (stop.note.isNotBlank()) {
                    Text(
                        text = stop.note,
                        style = NoteeStyle().copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 16.sp,
                            color = palette.textMuted,
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Photo strip (resolved local / encrypted vault photos via NoteePicture)
                val resolvedPhotos = stepUi.photos.filter { it.path.isNotEmpty() }
                if (resolvedPhotos.isNotEmpty()) {
                    val shown = resolvedPhotos.take(2)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        shown.forEachIndexed { idx, photo ->
                            val thumbShape = RoundedCornerShape(6.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(66.dp)
                                    .clip(thumbShape)
                                    .border(0.5.dp, palette.border, thumbShape)
                                    .clickable(
                                        enabled = viewer != null && photo.viewerIndex >= 0,
                                        role = Role.Button,
                                    ) {
                                        viewer?.open(itemKey, photo.viewerIndex)
                                    }
                                    .pointerHoverIcon(PointerIcon.Hand),
                            ) {
                                NoteePicture(
                                    path = photo.path,
                                    look = NoteePictureLook(),
                                    fill = true,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.45f to Color.Transparent,
                                                1f to Color.Black.copy(alpha = 0.56f),
                                            ),
                                        ),
                                )
                                val extraCount = if (idx == shown.lastIndex && resolvedPhotos.size > 2) {
                                    " +${resolvedPhotos.size - 2}"
                                } else ""
                                val caption = (photo.alt.ifBlank { stop.name }) + extraCount
                                Text(
                                    text = caption,
                                    style = NoteeStyle().copy(
                                        fontFamily = monoFont,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = Color.White.copy(alpha = 0.94f),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.composition_map_no_photos),
                            style = NoteeStyle().copy(
                                fontFamily = monoFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Normal,
                                color = palette.textHint,
                            ),
                        )
                        if (actions != null) {
                            AddPhotoChip(palette) { photoPicker.launch() }
                        }
                    }
                }

                if (resolvedPhotos.isNotEmpty() && actions != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        AddPhotoChip(palette) { photoPicker.launch() }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddPhotoChip(palette: NoteeMapPalette, onClick: () -> Unit) {
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .border(0.6.dp, palette.border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = "+ ${stringResource(Res.string.composition_map_add_photo)}",
            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = palette.textMuted),
        )
    }
}

@Composable
private fun CardMiniIcon(
    a11yLabel: String,
    palette: NoteeMapPalette,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11yLabel },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun StepInlineEditor(
    stop: NoteeMapStop,
    palette: NoteeMapPalette,
    onCancel: () -> Unit,
    onSave: (NoteeMapStop) -> Unit,
) {
    var name by remember(stop) { mutableStateOf(stop.name) }
    var date by remember(stop) { mutableStateOf(stop.date) }
    var note by remember(stop) { mutableStateOf(stop.note) }
    var transport by remember(stop) { mutableStateOf(stop.transport) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CompactMapField(
            value = name,
            onValueChange = { name = it },
            placeholder = stringResource(Res.string.composition_map_step_name),
            palette = palette,
        )
        CompactMapField(
            value = date,
            onValueChange = { date = it },
            placeholder = stringResource(Res.string.composition_map_step_date),
            palette = palette,
        )
        CompactMapField(
            value = note,
            onValueChange = { note = it },
            placeholder = stringResource(Res.string.composition_map_step_note),
            palette = palette,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val options = listOf(
                NoteeMapTransport.Auto to stringResource(Res.string.composition_map_transport_auto),
                NoteeMapTransport.Flight to stringResource(Res.string.composition_map_transport_flight),
                NoteeMapTransport.Land to stringResource(Res.string.composition_map_transport_land),
                NoteeMapTransport.Boat to stringResource(Res.string.composition_map_transport_boat),
                NoteeMapTransport.Walk to stringResource(Res.string.composition_map_transport_walk),
            )
            options.forEach { (mode, label) ->
                val active = transport == mode
                val chipShape = RoundedCornerShape(5.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(chipShape)
                        .background(if (active) palette.accent.copy(alpha = 0.16f) else Color.Transparent)
                        .border(0.6.dp, if (active) palette.accent else palette.border, chipShape)
                        .clickable(role = Role.Button) { transport = mode }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = NoteeStyle().copy(
                            fontSize = 9.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) palette.accent else palette.textMuted,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onCancel)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                Text(
                    text = stringResource(Res.string.composition_map_cancel),
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = palette.textMuted),
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.accent)
                    .clickable(role = Role.Button) {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            onSave(
                                stop.copy(
                                    name = trimmed,
                                    date = date.trim(),
                                    note = note.trim(),
                                    transport = transport,
                                ),
                            )
                        }
                    }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = stringResource(Res.string.composition_map_save),
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                )
            }
        }
    }
}

@Composable
internal fun CompactMapField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: NoteeMapPalette,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(7.dp)
    val style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = palette.text)
    BasicTextField(
        value = value,
        onValueChange = { if ('`' !in it) onValueChange(it) },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(palette.accent),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(palette.ocean.copy(alpha = 0.65f))
                    .border(0.75.dp, palette.border, shape)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
            ) {
                if (value.isEmpty()) {
                    Text(placeholder, style = style.copy(color = palette.textHint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                inner()
            }
        },
    )
}
