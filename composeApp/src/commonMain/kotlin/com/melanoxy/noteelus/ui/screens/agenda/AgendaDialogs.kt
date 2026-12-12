package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaLinkableNote
import com.melanoxy.noteelus.data.agenda.GoogleCalendarEventDraft
import com.melanoxy.noteelus.data.agenda.toggleDayBit
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.noteIconPicker.NoteIconPickerContent
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_a11y_delete_magnet_template
import noteelus.composeapp.generated.resources.agenda_add_task_hint
import noteelus.composeapp.generated.resources.agenda_add_task_priority
import noteelus.composeapp.generated.resources.agenda_add_task_title
import noteelus.composeapp.generated.resources.agenda_detail_dialog_hint
import noteelus.composeapp.generated.resources.agenda_detail_dialog_title
import noteelus.composeapp.generated.resources.agenda_event_all_day_label
import noteelus.composeapp.generated.resources.agenda_event_day_label
import noteelus.composeapp.generated.resources.agenda_event_delete
import noteelus.composeapp.generated.resources.agenda_event_dialog_edit
import noteelus.composeapp.generated.resources.agenda_event_dialog_new
import noteelus.composeapp.generated.resources.agenda_event_end_label
import noteelus.composeapp.generated.resources.agenda_event_location_label
import noteelus.composeapp.generated.resources.agenda_event_note_label
import noteelus.composeapp.generated.resources.agenda_event_note_none
import noteelus.composeapp.generated.resources.agenda_event_start_label
import noteelus.composeapp.generated.resources.agenda_event_title_label
import noteelus.composeapp.generated.resources.agenda_goal_label
import noteelus.composeapp.generated.resources.agenda_goal_placeholder
import noteelus.composeapp.generated.resources.agenda_magnet_add_button
import noteelus.composeapp.generated.resources.agenda_magnet_color_label
import noteelus.composeapp.generated.resources.agenda_magnet_create_title
import noteelus.composeapp.generated.resources.agenda_magnet_edit_title
import noteelus.composeapp.generated.resources.agenda_magnet_editor_title
import noteelus.composeapp.generated.resources.agenda_magnet_icon_label
import noteelus.composeapp.generated.resources.agenda_magnet_name_label
import noteelus.composeapp.generated.resources.agenda_magnet_new_pill
import noteelus.composeapp.generated.resources.agenda_magnet_repeat_days_label
import noteelus.composeapp.generated.resources.agenda_note_picker_create_named
import noteelus.composeapp.generated.resources.agenda_note_picker_create_new
import noteelus.composeapp.generated.resources.agenda_note_picker_empty
import noteelus.composeapp.generated.resources.agenda_note_picker_search_hint
import noteelus.composeapp.generated.resources.agenda_note_picker_title
import noteelus.composeapp.generated.resources.agenda_save
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaEventDialog(
    weekDays: List<AgendaDate>,
    initialDateIso: String,
    existingEvent: AgendaCalendarEventCacheEntity?,
    initialTitle: String = "",
    initialNoteUuid: String? = null,
    initialStartHour: Int = 9,
    linkableNotes: List<AgendaLinkableNote>,
    onDismiss: () -> Unit,
    onSave: (draft: GoogleCalendarEventDraft, linkedNoteUuid: String?) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val startParts = existingEvent?.let {
        AgendaDate.fromEpochMillisToLocalDateTime(it.startEpochMs)
    }
    val endParts = existingEvent?.let {
        AgendaDate.fromEpochMillisToLocalDateTime(it.endEpochMs)
    }

    val safeStartHour = initialStartHour.coerceIn(0, 23)
    val defaultStartStr = "${safeStartHour.toString().padStart(2, '0')}:00"
    val defaultEndStr = if (safeStartHour >= 23) "23:59" else "${(safeStartHour + 1).toString().padStart(2, '0')}:00"

    var title by remember { mutableStateOf(existingEvent?.title ?: initialTitle) }
    var dateIso by remember { mutableStateOf(startParts?.date?.toIso() ?: initialDateIso) }
    var allDay by remember { mutableStateOf(existingEvent?.allDay ?: false) }
    var startTime by remember {
        mutableStateOf(
            startParts?.let { "${it.hour.toString().padStart(2, '0')}:${it.minute.toString().padStart(2, '0')}" }
                ?: defaultStartStr
        )
    }
    var endTime by remember {
        mutableStateOf(
            endParts?.let { "${it.hour.toString().padStart(2, '0')}:${it.minute.toString().padStart(2, '0')}" }
                ?: defaultEndStr
        )
    }
    var location by remember { mutableStateOf(existingEvent?.location.orEmpty()) }
    var selectedNoteUuid by remember { mutableStateOf(initialNoteUuid) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Notee.colors.accent,
        unfocusedBorderColor = Notee.colors.border,
        focusedTextColor = Notee.colors.text,
        unfocusedTextColor = Notee.colors.text,
        cursorColor = Notee.colors.accent,
    )

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = if (existingEvent == null) Res.string.agenda_event_dialog_new else Res.string.agenda_event_dialog_edit,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.agenda_save,
        isConfirmEnabled = title.isNotBlank(),
        onConfirmation = {
            val (sh, sm) = parseHourMinute(startTime, defaultHour = 9, defaultMin = 0)
            val (eh, em) = parseHourMinute(endTime, defaultHour = (sh + 1).coerceAtMost(23), defaultMin = sm)
            onSave(
                GoogleCalendarEventDraft(
                    title = title.trim(),
                    dateIso = dateIso,
                    startHour = sh,
                    startMinute = sm,
                    endHour = eh,
                    endMinute = em,
                    allDay = allDay,
                    location = location.trim().takeIf { it.isNotEmpty() },
                ),
                selectedNoteUuid,
            )
        },
        additionalButtonTextResourceId = if (existingEvent != null && onDelete != null) Res.string.agenda_event_delete else null,
        onAdditionalButtonClicked = { onDelete?.invoke() },
        additionalContent = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(Res.string.agenda_event_title_label), fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = stringResource(Res.string.agenda_event_day_label),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    weekDays.forEach { d ->
                        val iso = d.toIso()
                        val selected = iso == dateIso
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) Notee.colors.accent else Notee.colors.insetBg
                                )
                                .border(
                                    0.5.dp,
                                    if (selected) Notee.colors.accent else Notee.colors.cardBorder,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { dateIso = iso }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "${weekdayShortLabel(d.dayOfWeek)} ${d.day}",
                                style = NoteeStyle().copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (selected) Notee.colors.onAccent else Notee.colors.text,
                                ),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(Res.string.agenda_event_all_day_label),
                        style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                    )
                    Switch(
                        checked = allDay,
                        onCheckedChange = { allDay = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Notee.colors.onAccent, checkedTrackColor = Notee.colors.accent),
                    )
                }

                if (!allDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = startTime,
                            onValueChange = { startTime = it },
                            label = { Text(stringResource(Res.string.agenda_event_start_label), fontSize = 11.sp) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = endTime,
                            onValueChange = { endTime = it },
                            label = { Text(stringResource(Res.string.agenda_event_end_label), fontSize = 11.sp) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(stringResource(Res.string.agenda_event_location_label), fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (linkableNotes.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.agenda_event_note_label),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val noneSelected = selectedNoteUuid == null
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (noneSelected) Notee.colors.accent else Notee.colors.insetBg)
                                .clickable { selectedNoteUuid = null }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.agenda_event_note_none),
                                style = NoteeStyle().copy(
                                    fontSize = 11.5.sp,
                                    color = if (noneSelected) Notee.colors.onAccent else Notee.colors.textMuted,
                                ),
                            )
                        }
                        linkableNotes.take(8).forEach { note ->
                            val isSel = selectedNoteUuid == note.noteUuid
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) Notee.colors.accent else Notee.colors.insetBg)
                                    .clickable { selectedNoteUuid = note.noteUuid }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = note.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(
                                        fontSize = 11.5.sp,
                                        color = if (isSel) Notee.colors.onAccent else Notee.colors.text,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
fun AgendaTaskDialog(
    initialTitle: String = "",
    initialPriority: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (title: String, priority: Boolean) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var priority by remember { mutableStateOf(initialPriority) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Notee.colors.accent,
        unfocusedBorderColor = Notee.colors.border,
        focusedTextColor = Notee.colors.text,
        unfocusedTextColor = Notee.colors.text,
        cursorColor = Notee.colors.accent,
    )

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.agenda_add_task_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.agenda_save,
        isConfirmEnabled = title.isNotBlank(),
        onConfirmation = { onSave(title.trim(), priority) },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(Res.string.agenda_add_task_hint), fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { priority = !priority },
                ) {
                    Checkbox(
                        checked = priority,
                        onCheckedChange = { priority = it },
                        colors = CheckboxDefaults.colors(checkedColor = Notee.colors.accent),
                    )
                    Text(
                        text = stringResource(Res.string.agenda_add_task_priority),
                        style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                    )
                }
            }
        },
    )
}

@Composable
fun AgendaDetailDialog(
    initialDetail: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var detail by remember { mutableStateOf(initialDetail) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Notee.colors.accent,
        unfocusedBorderColor = Notee.colors.border,
        focusedTextColor = Notee.colors.text,
        unfocusedTextColor = Notee.colors.text,
        cursorColor = Notee.colors.accent,
    )

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.agenda_detail_dialog_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.agenda_save,
        onConfirmation = { onSave(detail.trim()) },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            OutlinedTextField(
                value = detail,
                onValueChange = { detail = it },
                label = { Text(stringResource(Res.string.agenda_detail_dialog_hint), fontSize = 12.sp) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

@Composable
fun AgendaWeeklyGoalDialog(
    initialGoal: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var goal by remember { mutableStateOf(initialGoal) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Notee.colors.accent,
        unfocusedBorderColor = Notee.colors.border,
        focusedTextColor = Notee.colors.text,
        unfocusedTextColor = Notee.colors.text,
        cursorColor = Notee.colors.accent,
    )

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.agenda_goal_label,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.agenda_save,
        onConfirmation = { onSave(goal.trim()) },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            OutlinedTextField(
                value = goal,
                onValueChange = { goal = it },
                label = { Text(stringResource(Res.string.agenda_goal_placeholder), fontSize = 12.sp) },
                singleLine = false,
                maxLines = 3,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

@Composable
fun AgendaNotePickerDialog(
    notes: List<AgendaLinkableNote>,
    onDismiss: () -> Unit,
    onPick: (AgendaLinkableNote) -> Unit,
    onCreateNewNote: ((initialTitle: String) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    val trimmedQuery = query.trim()
    val filteredNotes = remember(notes, trimmedQuery) {
        if (trimmedQuery.isEmpty()) notes
        else notes.filter { it.title.contains(trimmedQuery, ignoreCase = true) }
    }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Notee.colors.text,
        unfocusedTextColor = Notee.colors.text,
        cursorColor = Notee.colors.accent,
        focusedBorderColor = Notee.colors.accent,
        unfocusedBorderColor = Notee.colors.border,
        focusedLabelColor = Notee.colors.accent,
        unfocusedLabelColor = Notee.colors.textMuted,
    )

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.agenda_note_picker_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = null,
        onConfirmation = onDismiss,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(Res.string.agenda_note_picker_search_hint), fontSize = 12.5.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onCreateNewNote != null) {
                    val createText = if (trimmedQuery.isNotEmpty()) {
                        stringResource(Res.string.agenda_note_picker_create_named, trimmedQuery)
                    } else {
                        stringResource(Res.string.agenda_note_picker_create_new)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.accent.copy(alpha = 0.13f))
                            .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onCreateNewNote(trimmedQuery) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = createText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Notee.colors.accent,
                            ),
                        )
                    }
                }
                if (filteredNotes.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.agenda_note_picker_empty),
                        style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(filteredNotes, key = { it.noteUuid }) { note ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Notee.colors.insetBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onPick(note) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = note.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaMagnetManagerDialog(
    templates: List<AgendaMagnetTemplateEntity>,
    onDismiss: () -> Unit,
    onCreate: (label: String, iconKey: String, color: ContainerColor, recurrenceMask: Int) -> Unit,
    onUpdate: (uuid: String, label: String, iconKey: String, color: ContainerColor, recurrenceMask: Int) -> Unit,
    onDelete: (uuid: String) -> Unit,
) {
    var editingUuid by remember { mutableStateOf<String?>(null) }
    var label by remember { mutableStateOf("") }
    var iconKey by remember { mutableStateOf("run") }
    var color by remember { mutableStateOf(ContainerColor.Green) }
    var recurrenceMask by remember { mutableStateOf(0) }
    var iconSearchQuery by remember { mutableStateOf("") }
    val isTouch = getPlatform().platformCategory == PlatformCategory.MOBILE

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Notee.colors.accent,
        unfocusedBorderColor = Notee.colors.border,
        focusedTextColor = Notee.colors.text,
        unfocusedTextColor = Notee.colors.text,
        cursorColor = Notee.colors.accent,
    )

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = if (editingUuid == null) Res.string.agenda_magnet_create_title else Res.string.agenda_magnet_edit_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = if (editingUuid != null) Res.string.agenda_save else Res.string.agenda_magnet_add_button,
        isConfirmEnabled = label.isNotBlank(),
        maxWidth = 456.dp,
        onConfirmation = {
            val trimmed = label.trim()
            if (trimmed.isNotEmpty()) {
                val id = editingUuid
                if (id == null) {
                    onCreate(trimmed, iconKey, color, recurrenceMask)
                } else {
                    onUpdate(id, trimmed, iconKey, color, recurrenceMask)
                }
                editingUuid = null
                label = ""
                iconSearchQuery = ""
                recurrenceMask = 0
            }
        },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (templates.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        templates.forEach { tmpl ->
                            val swatch = containerSwatchOf(ContainerColor.entries.firstOrNull { it.name == tmpl.color } ?: ContainerColor.Grey)
                            val isSelected = editingUuid == tmpl.uuid
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(swatch.copy(alpha = if (isSelected) 0.28f else 0.14f))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 0.75.dp,
                                        color = if (isSelected) swatch else swatch.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(999.dp),
                                    )
                                    .clickable {
                                        editingUuid = tmpl.uuid
                                        label = tmpl.label
                                        iconKey = agendaNoteIconFor(tmpl.iconKey).wireValue
                                        color = ContainerColor.entries.firstOrNull { it.name == tmpl.color } ?: ContainerColor.Grey
                                        recurrenceMask = tmpl.defaultRecurrenceMask
                                    }
                                    .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            ) {
                                Icon(
                                    imageVector = agendaIconFor(tmpl.iconKey),
                                    contentDescription = null,
                                    tint = swatch,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = tmpl.label,
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                                )
                                NoteeIconButton(
                                    icon = ActionbarIconPack.Trash,
                                    onClick = {
                                        if (editingUuid == tmpl.uuid) {
                                            editingUuid = null
                                            label = ""
                                            recurrenceMask = 0
                                        }
                                        onDelete(tmpl.uuid)
                                    },
                                    tooltip = Res.string.agenda_a11y_delete_magnet_template,
                                    size = 20.dp,
                                    iconSize = 12.dp,
                                    tint = Notee.colors.textMuted,
                                )
                            }
                        }
                        if (editingUuid != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Notee.colors.accent.copy(alpha = 0.12f))
                                    .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                                    .clickable {
                                        editingUuid = null
                                        label = ""
                                        recurrenceMask = 0
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.agenda_magnet_new_pill),
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = Notee.colors.divider)
                }

                // Live preview pill + label input
                val previewSwatch = containerSwatchOf(color)
                val selectedNoteIcon = agendaNoteIconFor(iconKey)
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(previewSwatch.copy(alpha = 0.16f))
                                .border(0.75.dp, previewSwatch.copy(alpha = 0.40f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Icon(
                                imageVector = noteIconVector(selectedNoteIcon),
                                contentDescription = null,
                                tint = previewSwatch,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = label.ifBlank { stringResource(Res.string.agenda_magnet_name_label) },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (label.isBlank()) Notee.colors.textMuted else Notee.colors.text,
                                ),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text(stringResource(Res.string.agenda_magnet_name_label), fontSize = 12.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text(
                    text = stringResource(Res.string.agenda_magnet_icon_label),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                )
                NoteIconPickerContent(
                    previewTitle = null,
                    noteCount = 1,
                    selectedIcon = selectedNoteIcon,
                    isTouch = isTouch,
                    onSelectIcon = { chosen ->
                        if (chosen != null) iconKey = chosen.wireValue
                    },
                    searchQuery = iconSearchQuery,
                    onSearchQueryChange = { iconSearchQuery = it },
                    gridMaxHeight = 190.dp,
                    showPreviewRow = false,
                    includeDefaultIcon = false,
                )

                Text(
                    text = stringResource(Res.string.agenda_magnet_color_label),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ContainerColor.entries.forEach { candidate ->
                        val swatch = containerSwatchOf(candidate)
                        val selected = color == candidate
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) Notee.colors.text else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { color = candidate },
                        )
                    }
                }

                Text(
                    text = stringResource(Res.string.agenda_magnet_repeat_days_label),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    (1..7).forEach { dow ->
                        val bit = 1 shl (dow - 1)
                        val active = (recurrenceMask and bit) != 0
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) Notee.colors.accent else Notee.colors.insetBg)
                                .clickable { recurrenceMask = recurrenceMask.toggleDayBit(dow) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = weekdayShortLabel(dow).take(1),
                                style = NoteeStyle().copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) Notee.colors.onAccent else Notee.colors.textMuted,
                                ),
                            )
                        }
                    }
                }
            }
        },
    )
}

private fun parseHourMinute(raw: String, defaultHour: Int, defaultMin: Int): Pair<Int, Int> {
    val clean = raw.trim().replace('h', ':').replace('H', ':')
    val parts = clean.split(':')
    val h = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: defaultHour
    val m = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: defaultMin
    return h to m
}
