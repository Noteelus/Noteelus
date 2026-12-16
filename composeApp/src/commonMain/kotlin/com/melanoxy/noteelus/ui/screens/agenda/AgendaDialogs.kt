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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaEventRecurrence
import com.melanoxy.noteelus.data.agenda.AgendaLinkableAttachment
import com.melanoxy.noteelus.data.agenda.AgendaLinkableEvent
import com.melanoxy.noteelus.data.agenda.AgendaLinkableNote
import com.melanoxy.noteelus.data.agenda.AgendaLinkableTask
import com.melanoxy.noteelus.data.agenda.AgendaLinkedNoteRef
import com.melanoxy.noteelus.data.agenda.AgendaResolvedAttachmentInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedEventInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedTaskInfo
import com.melanoxy.noteelus.data.agenda.GoogleCalendarEventDraft
import com.melanoxy.noteelus.data.agenda.defaultGoogleCalendarReminders
import com.melanoxy.noteelus.data.agenda.inclusiveDateSpan
import com.melanoxy.noteelus.data.agenda.toggleDayBit
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.semantic.AgendaCrossTabSuggestion
import com.melanoxy.noteelus.data.semantic.AgendaRankedItem
import com.melanoxy.noteelus.data.semantic.AgendaSemanticCandidate
import com.melanoxy.noteelus.data.semantic.AgendaSemanticScores
import com.melanoxy.noteelus.data.semantic.SemanticModality
import com.melanoxy.noteelus.data.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.data.semantic.buildAgendaPickerContextQuery
import com.melanoxy.noteelus.data.semantic.buildCrossTabSuggestions
import com.melanoxy.noteelus.data.semantic.orderAgendaPickerItems
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerMode
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerType
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.NoteeDialogTextField
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.noteIconPicker.NoteIconPickerContent
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Box
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Paperclip
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.accentColorOf
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_search_clear
import noteelus.composeapp.generated.resources.agenda_a11y_delete_magnet_template
import noteelus.composeapp.generated.resources.agenda_add_task_hint
import noteelus.composeapp.generated.resources.agenda_add_task_priority
import noteelus.composeapp.generated.resources.agenda_add_task_title
import noteelus.composeapp.generated.resources.agenda_board_col_done
import noteelus.composeapp.generated.resources.agenda_board_col_todo
import noteelus.composeapp.generated.resources.agenda_board_col_waiting
import noteelus.composeapp.generated.resources.agenda_board_dialog_due_label
import noteelus.composeapp.generated.resources.agenda_board_dialog_edit_title
import noteelus.composeapp.generated.resources.agenda_board_dialog_new_title
import noteelus.composeapp.generated.resources.agenda_board_dialog_status_label
import noteelus.composeapp.generated.resources.agenda_board_dialog_subtasks_label
import noteelus.composeapp.generated.resources.agenda_board_due_next_week
import noteelus.composeapp.generated.resources.agenda_board_due_none
import noteelus.composeapp.generated.resources.agenda_board_due_today
import noteelus.composeapp.generated.resources.agenda_board_due_tomorrow
import noteelus.composeapp.generated.resources.agenda_board_due_week_end
import noteelus.composeapp.generated.resources.agenda_board_subtask_add_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_clear_date_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_delete_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_link_note_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_move_down_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_move_up_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_placeholder
import noteelus.composeapp.generated.resources.agenda_board_subtask_unlink_attachment_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_unlink_event_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_unlink_note_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_unlink_task_a11y
import noteelus.composeapp.generated.resources.agenda_detail_dialog_hint
import noteelus.composeapp.generated.resources.agenda_detail_dialog_title
import noteelus.composeapp.generated.resources.agenda_event_all_day_label
import noteelus.composeapp.generated.resources.agenda_event_calendar_label
import noteelus.composeapp.generated.resources.agenda_event_date_from
import noteelus.composeapp.generated.resources.agenda_event_date_to
import noteelus.composeapp.generated.resources.agenda_event_days_count
import noteelus.composeapp.generated.resources.agenda_event_delete
import noteelus.composeapp.generated.resources.agenda_event_dialog_edit
import noteelus.composeapp.generated.resources.agenda_event_dialog_new
import noteelus.composeapp.generated.resources.agenda_event_link_note_placeholder
import noteelus.composeapp.generated.resources.agenda_event_location_placeholder
import noteelus.composeapp.generated.resources.agenda_event_next_month_a11y
import noteelus.composeapp.generated.resources.agenda_event_open_note
import noteelus.composeapp.generated.resources.agenda_event_prev_month_a11y
import noteelus.composeapp.generated.resources.agenda_event_recurrence_daily
import noteelus.composeapp.generated.resources.agenda_event_recurrence_label
import noteelus.composeapp.generated.resources.agenda_event_recurrence_monthly
import noteelus.composeapp.generated.resources.agenda_event_recurrence_none
import noteelus.composeapp.generated.resources.agenda_event_recurrence_weekdays
import noteelus.composeapp.generated.resources.agenda_event_recurrence_weekly
import noteelus.composeapp.generated.resources.agenda_event_recurrence_yearly
import noteelus.composeapp.generated.resources.agenda_event_reminders_toggle
import noteelus.composeapp.generated.resources.agenda_event_title_placeholder
import noteelus.composeapp.generated.resources.agenda_goal_label
import noteelus.composeapp.generated.resources.agenda_goal_placeholder
import noteelus.composeapp.generated.resources.agenda_link_picker_title
import noteelus.composeapp.generated.resources.agenda_magnet_add_button
import noteelus.composeapp.generated.resources.agenda_magnet_color_label
import noteelus.composeapp.generated.resources.agenda_magnet_create_title
import noteelus.composeapp.generated.resources.agenda_magnet_edit_title
import noteelus.composeapp.generated.resources.agenda_magnet_editor_title
import noteelus.composeapp.generated.resources.agenda_magnet_icon_label
import noteelus.composeapp.generated.resources.agenda_magnet_name_label
import noteelus.composeapp.generated.resources.agenda_magnet_new_pill
import noteelus.composeapp.generated.resources.agenda_magnet_repeat_days_label
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.agenda_note_or_attachment_picker_title
import noteelus.composeapp.generated.resources.agenda_note_picker_add_attachment
import noteelus.composeapp.generated.resources.agenda_note_picker_add_attachment_confirm
import noteelus.composeapp.generated.resources.agenda_note_picker_attachment_target_label
import noteelus.composeapp.generated.resources.agenda_note_picker_attachments_empty
import noteelus.composeapp.generated.resources.agenda_note_picker_back
import noteelus.composeapp.generated.resources.agenda_note_picker_change_file
import noteelus.composeapp.generated.resources.agenda_note_picker_create_agenda_folder
import noteelus.composeapp.generated.resources.agenda_note_picker_create_confirm
import noteelus.composeapp.generated.resources.agenda_note_picker_create_event
import noteelus.composeapp.generated.resources.agenda_note_picker_create_new
import noteelus.composeapp.generated.resources.agenda_note_picker_empty
import noteelus.composeapp.generated.resources.agenda_note_picker_events_section
import noteelus.composeapp.generated.resources.agenda_note_picker_events_tasks_empty
import noteelus.composeapp.generated.resources.agenda_note_picker_location_label
import noteelus.composeapp.generated.resources.agenda_note_picker_new_title_hint
import noteelus.composeapp.generated.resources.agenda_note_picker_new_title_label
import noteelus.composeapp.generated.resources.agenda_note_picker_search_attachments
import noteelus.composeapp.generated.resources.agenda_note_picker_search_events_tasks
import noteelus.composeapp.generated.resources.agenda_note_picker_search_existing
import noteelus.composeapp.generated.resources.agenda_note_picker_space_label
import noteelus.composeapp.generated.resources.agenda_note_picker_switch_to_create
import noteelus.composeapp.generated.resources.agenda_note_picker_tab_attachments
import noteelus.composeapp.generated.resources.agenda_note_picker_tab_events_tasks
import noteelus.composeapp.generated.resources.agenda_note_picker_tab_existing
import noteelus.composeapp.generated.resources.agenda_note_picker_tab_new
import noteelus.composeapp.generated.resources.agenda_note_picker_tab_notes
import noteelus.composeapp.generated.resources.agenda_note_picker_tasks_section
import noteelus.composeapp.generated.resources.agenda_note_picker_title
import noteelus.composeapp.generated.resources.agenda_picker_suggested_section
import noteelus.composeapp.generated.resources.agenda_save
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.semantic_badge_audio
import noteelus.composeapp.generated.resources.semantic_badge_text
import noteelus.composeapp.generated.resources.semantic_badge_visual
import org.jetbrains.compose.resources.stringResource

data class AgendaWritableCalendarOption(
    val accountEmail: String,
    val calendarId: String,
    val label: String,
    val colorHex: String?,
)

private enum class EventDatePickerTarget {
    Start,
    End,
}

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
    writableCalendars: List<AgendaWritableCalendarOption> = emptyList(),
    spaces: List<SpaceEntity> = emptyList(),
    defaultAccent: AccentColor = AccentColor.Coral,
    defaultGoogleRemindersEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (draft: GoogleCalendarEventDraft, linkedNoteUuid: String?, selectedCalendar: AgendaWritableCalendarOption?) -> Unit,
    onDelete: (() -> Unit)? = null,
    onOpenNote: ((Long) -> Unit)? = null,
) {
    val today = remember { AgendaDate.today() }
    val existingSpan = existingEvent?.inclusiveDateSpan()
    val startParts = existingEvent?.takeUnless { it.allDay }?.let {
        AgendaDate.fromEpochMillisToLocalDateTime(it.startEpochMs)
    }
    val endParts = existingEvent?.takeUnless { it.allDay }?.let {
        AgendaDate.fromEpochMillisToLocalDateTime(it.endEpochMs)
    }

    val safeStartHour = initialStartHour.coerceIn(0, 23)
    val defaultStartStr = "${safeStartHour.toString().padStart(2, '0')}:00"
    val defaultEndStr = if (safeStartHour >= 23) "23:59" else "${(safeStartHour + 1).toString().padStart(2, '0')}:00"

    val initialStartDate = existingSpan?.first ?: AgendaDate.parse(initialDateIso) ?: today
    val initialEndDate = existingSpan?.second ?: initialStartDate

    var title by remember { mutableStateOf(existingEvent?.title ?: initialTitle) }
    var dateIso by remember { mutableStateOf(initialStartDate.toIso()) }
    var endDateIso by remember { mutableStateOf(initialEndDate.toIso()) }
    var allDay by remember { mutableStateOf(existingEvent?.allDay ?: false) }
    var userTouchedAllDay by remember { mutableStateOf(existingEvent != null) }
    var activeDatePicker by remember { mutableStateOf<EventDatePickerTarget?>(null) }
    var pickerYear by remember { mutableStateOf(initialStartDate.year) }
    var pickerMonth by remember { mutableStateOf(initialStartDate.month) }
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
    var recurrence by remember { mutableStateOf(AgendaEventRecurrence.fromRrule(existingEvent?.recurrenceRule)) }
    var location by remember { mutableStateOf(existingEvent?.location.orEmpty()) }
    var selectedNoteUuid by remember { mutableStateOf(initialNoteUuid) }
    var selectedCalendar by remember { mutableStateOf(writableCalendars.firstOrNull()) }
    var enableDefaultGoogleReminders by remember(existingEvent?.eventId, defaultGoogleRemindersEnabled) {
        mutableStateOf(existingEvent?.remindersEnabled ?: defaultGoogleRemindersEnabled)
    }
    var userTouchedReminders by remember(existingEvent?.eventId) { mutableStateOf(false) }
    var showNotePicker by remember { mutableStateOf(false) }

    val startDate = remember(dateIso) { AgendaDate.parse(dateIso) ?: initialStartDate }
    val endDate = remember(endDateIso, startDate) {
        val parsed = AgendaDate.parse(endDateIso)
        if (parsed != null && parsed >= startDate) parsed else startDate
    }
    val spanDays = remember(startDate, endDate) {
        (endDate.toEpochDay() - startDate.toEpochDay() + 1L).toInt().coerceAtLeast(1)
    }

    val spaceById = remember(spaces) { spaces.associateBy { it.id } }
    val selectedNote = remember(linkableNotes, selectedNoteUuid) {
        linkableNotes.firstOrNull { it.noteUuid == selectedNoteUuid }
    }
    val accentFallback = Notee.colors.accent
    val eventDotColor = remember(existingEvent, selectedCalendar, accentFallback) {
        parseHexColorOrNull(selectedCalendar?.colorHex ?: existingEvent?.colorHex) ?: accentFallback
    }
    val sectionShape = RoundedCornerShape(10.dp)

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
                    dateIso = startDate.toIso(),
                    startHour = sh,
                    startMinute = sm,
                    endHour = eh,
                    endMinute = em,
                    allDay = allDay,
                    location = location.trim().takeIf { it.isNotEmpty() },
                    recurrence = recurrence,
                    reminders = if (existingEvent == null || userTouchedReminders) {
                        if (enableDefaultGoogleReminders) {
                            defaultGoogleCalendarReminders(allDay = allDay, startHour = sh, startMinute = sm)
                        } else {
                            emptyList()
                        }
                    } else {
                        null
                    },
                    endDateIso = endDate.toIso(),
                    remindersEnabled = if (existingEvent == null || userTouchedReminders) {
                        enableDefaultGoogleReminders
                    } else {
                        existingEvent.remindersEnabled
                    },
                ),
                selectedNoteUuid,
                if (existingEvent == null) selectedCalendar else null,
            )
        },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                // Hero title field
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(sectionShape)
                        .background(Notee.colors.insetBg)
                        .border(0.75.dp, Notee.colors.cardBorder, sectionShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(eventDotColor))
                    Box(Modifier.weight(1f)) {
                        if (title.isEmpty()) {
                            Text(
                                text = stringResource(Res.string.agenda_event_title_placeholder),
                                style = NoteeStyle().copy(fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textHint),
                            )
                        }
                        BasicTextField(
                            value = title,
                            onValueChange = { title = it },
                            singleLine = true,
                            cursorBrush = SolidColor(Notee.colors.accent),
                            textStyle = NoteeStyle().copy(fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Date & Time card (7-day quick strip + Du -> Au date-range selector + inline month picker + time/all-day)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(sectionShape)
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.cardBorder, sectionShape),
                ) {
                    if (activeDatePicker == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            weekDays.forEach { d ->
                                val iso = d.toIso()
                                val isEndpoint = d == startDate || d == endDate
                                val isInRange = d > startDate && d < endDate
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            when {
                                                isEndpoint -> Notee.colors.accent
                                                isInRange -> Notee.colors.accent.copy(alpha = 0.16f)
                                                else -> Notee.colors.cardBg
                                            }
                                        )
                                        .border(
                                            0.5.dp,
                                            when {
                                                isEndpoint -> Notee.colors.accent
                                                isInRange -> Notee.colors.accent.copy(alpha = 0.45f)
                                                else -> Notee.colors.cardBorder
                                            },
                                            RoundedCornerShape(7.dp),
                                        )
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable {
                                            dateIso = iso
                                            endDateIso = iso
                                        }
                                        .padding(vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text(
                                        text = weekdayShortLabel(d.dayOfWeek),
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(
                                            fontSize = 10.sp,
                                            color = when {
                                                isEndpoint -> Notee.colors.onAccent.copy(alpha = 0.85f)
                                                isInRange -> Notee.colors.accent
                                                else -> Notee.colors.textMuted
                                            },
                                        ),
                                    )
                                    Text(
                                        text = d.day.toString(),
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = when {
                                                isEndpoint -> Notee.colors.onAccent
                                                isInRange -> Notee.colors.accent
                                                else -> Notee.colors.text
                                            },
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    // Multi-day range bar (Du [date] -> Au [date] · N j)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 8.dp,
                                end = 8.dp,
                                top = if (activeDatePicker != null) 8.dp else 0.dp,
                                bottom = 8.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val showYear = startDate.year != today.year || endDate.year != today.year
                        AgendaDateRangePill(
                            prefix = stringResource(Res.string.agenda_event_date_from),
                            dateLabel = formatEventCompactDate(startDate, includeYear = showYear),
                            active = activeDatePicker == EventDatePickerTarget.Start,
                            onClick = {
                                if (activeDatePicker == EventDatePickerTarget.Start) {
                                    activeDatePicker = null
                                } else {
                                    pickerYear = startDate.year
                                    pickerMonth = startDate.month
                                    activeDatePicker = EventDatePickerTarget.Start
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("agenda_event_start_date_pill"),
                        )
                        Text(
                            text = "→",
                            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textHint),
                        )
                        AgendaDateRangePill(
                            prefix = stringResource(Res.string.agenda_event_date_to),
                            dateLabel = formatEventCompactDate(endDate, includeYear = showYear),
                            active = activeDatePicker == EventDatePickerTarget.End,
                            onClick = {
                                if (activeDatePicker == EventDatePickerTarget.End) {
                                    activeDatePicker = null
                                } else {
                                    pickerYear = endDate.year
                                    pickerMonth = endDate.month
                                    activeDatePicker = EventDatePickerTarget.End
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("agenda_event_end_date_pill"),
                        )
                        if (spanDays > 1) {
                            Box(
                                modifier = Modifier
                                    .testTag("agenda_event_days_badge")
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Notee.colors.accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.agenda_event_days_count, spanDays),
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Notee.colors.accent,
                                    ),
                                )
                            }
                        }
                    }

                    if (activeDatePicker != null) {
                        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
                        AgendaInlineDateRangeCalendar(
                            year = pickerYear,
                            month = pickerMonth,
                            today = today,
                            startDate = startDate,
                            endDate = endDate,
                            onPrevMonth = {
                                if (pickerMonth == 1) {
                                    pickerMonth = 12
                                    pickerYear -= 1
                                } else {
                                    pickerMonth -= 1
                                }
                            },
                            onNextMonth = {
                                if (pickerMonth == 12) {
                                    pickerMonth = 1
                                    pickerYear += 1
                                } else {
                                    pickerMonth += 1
                                }
                            },
                            onSelectDate = { clicked ->
                                when (activeDatePicker) {
                                    EventDatePickerTarget.Start -> {
                                        dateIso = clicked.toIso()
                                        if (clicked > endDate) {
                                            endDateIso = clicked.toIso()
                                        } else if (endDate > clicked && !userTouchedAllDay) {
                                            allDay = true
                                        }
                                        activeDatePicker = EventDatePickerTarget.End
                                    }
                                    EventDatePickerTarget.End -> {
                                        if (clicked < startDate) {
                                            dateIso = clicked.toIso()
                                            endDateIso = clicked.toIso()
                                            activeDatePicker = EventDatePickerTarget.End
                                        } else {
                                            endDateIso = clicked.toIso()
                                            if (clicked > startDate && !userTouchedAllDay) {
                                                allDay = true
                                            }
                                            activeDatePicker = null
                                        }
                                    }
                                    null -> Unit
                                }
                            },
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = noteIconVector(NoteIcon.Clock),
                                contentDescription = null,
                                tint = Notee.colors.textMuted,
                                modifier = Modifier.size(14.dp),
                            )
                            if (!allDay) {
                                CompactTimeInput(value = startTime, onValueChange = { startTime = it })
                                Text("–", style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted))
                                CompactTimeInput(value = endTime, onValueChange = { endTime = it })
                            } else {
                                Text(
                                    text = stringResource(Res.string.agenda_event_all_day_label),
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textMuted),
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .testTag("agenda_event_all_day_toggle")
                                .clip(RoundedCornerShape(6.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable {
                                    userTouchedAllDay = true
                                    allDay = !allDay
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.agenda_event_all_day_label),
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                            )
                            Box(
                                modifier = Modifier
                                    .width(32.dp)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (allDay) Notee.colors.accent else Notee.colors.cardBorder)
                                    .padding(2.dp),
                                contentAlignment = if (allDay) Alignment.CenterEnd else Alignment.CenterStart,
                            ) {
                                Box(
                                    Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(if (allDay) Notee.colors.onAccent else Notee.colors.cardBg),
                                )
                            }
                        }
                    }
                }

                // Recurrence frequency card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(sectionShape)
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.cardBorder, sectionShape)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = noteIconVector(NoteIcon.Repeat),
                            contentDescription = null,
                            tint = Notee.colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(Res.string.agenda_event_recurrence_label),
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        AgendaEventRecurrence.entries.forEach { freq ->
                            val selected = recurrence == freq
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        if (selected) Notee.colors.accent.copy(alpha = 0.16f) else Notee.colors.cardBg
                                    )
                                    .border(
                                        if (selected) 1.dp else 0.5.dp,
                                        if (selected) Notee.colors.accent else Notee.colors.cardBorder,
                                        RoundedCornerShape(7.dp),
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { recurrence = freq }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = recurrenceLabel(freq),
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) Notee.colors.accent else Notee.colors.textMuted,
                                    ),
                                )
                            }
                        }
                    }
                }

                // Details card (Location, Calendar selector when multiple, Searchable linked note across Spaces)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(sectionShape)
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.cardBorder, sectionShape),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                    ) {
                        Icon(
                            imageVector = noteIconVector(NoteIcon.MapPin),
                            contentDescription = null,
                            tint = Notee.colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Box(Modifier.weight(1f)) {
                            if (location.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.agenda_event_location_placeholder),
                                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textHint),
                                )
                            }
                            BasicTextField(
                                value = location,
                                onValueChange = { location = it },
                                singleLine = true,
                                cursorBrush = SolidColor(Notee.colors.accent),
                                textStyle = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agenda_event_reminders_toggle")
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                userTouchedReminders = true
                                enableDefaultGoogleReminders = !enableDefaultGoogleReminders
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = noteIconVector(NoteIcon.Bell),
                            contentDescription = null,
                            tint = if (enableDefaultGoogleReminders) Notee.colors.accent else Notee.colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(Res.string.agenda_event_reminders_toggle),
                            modifier = Modifier.weight(1f),
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                color = if (enableDefaultGoogleReminders) Notee.colors.text else Notee.colors.textMuted,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (enableDefaultGoogleReminders) Notee.colors.accent else Notee.colors.cardBorder)
                                .padding(2.dp),
                            contentAlignment = if (enableDefaultGoogleReminders) Alignment.CenterEnd else Alignment.CenterStart,
                        ) {
                            Box(
                                Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(if (enableDefaultGoogleReminders) Notee.colors.onAccent else Notee.colors.cardBg),
                            )
                        }
                    }

                    if (existingEvent == null && writableCalendars.size >= 2) {
                        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = noteIconVector(NoteIcon.Calendar),
                                    contentDescription = null,
                                    tint = Notee.colors.textMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.agenda_event_calendar_label),
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                writableCalendars.forEach { cal ->
                                    val isSel = selectedCalendar?.accountEmail == cal.accountEmail && selectedCalendar?.calendarId == cal.calendarId
                                    val dotColor = parseHexColorOrNull(cal.colorHex) ?: Notee.colors.accent
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (isSel) Notee.colors.accent.copy(alpha = 0.16f) else Notee.colors.cardBg)
                                            .border(
                                                if (isSel) 1.dp else 0.5.dp,
                                                if (isSel) Notee.colors.accent else Notee.colors.cardBorder,
                                                RoundedCornerShape(7.dp),
                                            )
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable { selectedCalendar = cal }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                                        Text(
                                            text = cal.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = NoteeStyle().copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (isSel) Notee.colors.accent else Notee.colors.text,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (linkableNotes.isNotEmpty()) {
                        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { showNotePicker = true }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.FileDescription,
                                contentDescription = null,
                                tint = Notee.colors.textMuted,
                                modifier = Modifier.size(14.dp),
                            )
                            if (selectedNote == null) {
                                Text(
                                    text = stringResource(Res.string.agenda_event_link_note_placeholder),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textHint),
                                )
                            } else {
                                Text(
                                    text = selectedNote.title,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                                )
                                if (onOpenNote != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Notee.colors.accent.copy(alpha = 0.14f))
                                            .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .testTag("agenda_event_dialog_open_note")
                                            .clickable { onOpenNote(selectedNote.noteId) }
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = "↗ ${stringResource(Res.string.agenda_event_open_note)}",
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Notee.colors.accent,
                                            ),
                                        )
                                    }
                                }
                                val noteSpace = spaceById[selectedNote.spaceId]
                                if (spaces.size >= 2 && noteSpace != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Notee.colors.cardBg)
                                            .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Box(
                                            Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(accentColorOf(noteSpace.accentColor ?: defaultAccent)),
                                        )
                                        Text(
                                            text = noteSpace.name,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable { selectedNoteUuid = null }
                                        .padding(2.dp),
                                ) {
                                    Icon(
                                        imageVector = NoteeIconPack.X,
                                        contentDescription = null,
                                        tint = Notee.colors.textMuted,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (existingEvent != null && onDelete != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(onClick = onDelete)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Trash,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(Res.string.agenda_event_delete),
                            style = NoteeStyle().copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.error,
                            ),
                        )
                    }
                }
            }
        },
    )

    if (showNotePicker) {
        AgendaNotePickerDialog(
            notes = linkableNotes,
            spaces = spaces,
            defaultAccent = defaultAccent,
            contextQuery = buildAgendaPickerContextQuery(primaryText = title, secondaryText = location),
            onDismiss = { showNotePicker = false },
            onPick = { picked ->
                selectedNoteUuid = picked.noteUuid
                showNotePicker = false
            },
        )
    }
}

@Composable
private fun formatEventCompactDate(date: AgendaDate, includeYear: Boolean): String {
    val monthLabel = monthShortLabel(date.month)
    return if (includeYear) {
        "${date.day} $monthLabel ${date.year}"
    } else {
        "${date.day} $monthLabel"
    }
}

@Composable
private fun AgendaDateRangePill(
    prefix: String,
    dateLabel: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(7.dp)
    Row(
        modifier = modifier
            .clip(pillShape)
            .background(if (active) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.cardBg)
            .border(
                width = if (active) 1.dp else 0.5.dp,
                color = if (active) Notee.colors.accent else Notee.colors.cardBorder,
                shape = pillShape,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = prefix,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 10.5.sp,
                color = if (active) Notee.colors.accent else Notee.colors.textMuted,
            ),
        )
        Text(
            text = dateLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) Notee.colors.accent else Notee.colors.text,
            ),
        )
    }
}

@Composable
private fun AgendaInlineDateRangeCalendar(
    year: Int,
    month: Int,
    today: AgendaDate,
    startDate: AgendaDate,
    endDate: AgendaDate,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (AgendaDate) -> Unit,
) {
    val monthGrid = remember(year, month) { buildCalendarMonthGrid(year, month) }
    val monthHeader = "${monthFullLabel(month).replaceFirstChar { it.uppercase() }} $year"

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.cardBg)
                    .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag("agenda_event_cal_prev_month")
                    .clickable(onClick = onPrevMonth),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(Res.string.agenda_event_prev_month_a11y),
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = monthHeader,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.text,
                ),
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.cardBg)
                    .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag("agenda_event_cal_next_month")
                    .clickable(onClick = onNextMonth),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(Res.string.agenda_event_next_month_a11y),
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Weekday labels (Mon..Sun)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (dow in 1..7) {
                Text(
                    text = weekdayShortLabel(dow).take(1).uppercase(),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                    style = NoteeStyle().copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.textHint,
                    ),
                )
            }
        }

        // 6-week calendar grid
        monthGrid.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                week.forEach { day ->
                    val inDisplayedMonth = day.month == month && day.year == year
                    val isStart = day == startDate
                    val isEnd = day == endDate
                    val isEndpoint = isStart || isEnd
                    val isInRange = day > startDate && day < endDate
                    val isToday = day == today
                    val cellShape = RoundedCornerShape(6.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .clip(cellShape)
                            .background(
                                when {
                                    isEndpoint -> Notee.colors.accent
                                    isInRange -> Notee.colors.accent.copy(alpha = 0.16f)
                                    else -> Color.Transparent
                                }
                            )
                            .then(
                                if (isToday && !isEndpoint) {
                                    Modifier.border(1.dp, Notee.colors.accent.copy(alpha = 0.6f), cellShape)
                                } else {
                                    Modifier
                                }
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .testTag("agenda_event_cal_day_${day.toIso()}")
                            .clickable { onSelectDate(day) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = day.day.toString(),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = if (isEndpoint || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                color = when {
                                    isEndpoint -> Notee.colors.onAccent
                                    isInRange -> Notee.colors.accent
                                    inDisplayedMonth -> Notee.colors.text
                                    else -> Notee.colors.textHint.copy(alpha = 0.6f)
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactTimeInput(
    value: String,
    onValueChange: (String) -> Unit,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        cursorBrush = SolidColor(Notee.colors.accent),
        textStyle = NoteeStyle().copy(
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = Notee.colors.text,
            textAlign = TextAlign.Center,
        ),
        modifier = Modifier
            .width(58.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(Notee.colors.cardBg)
            .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(7.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
    )
}

@Composable
private fun recurrenceLabel(recurrence: AgendaEventRecurrence): String = stringResource(
    when (recurrence) {
        AgendaEventRecurrence.None -> Res.string.agenda_event_recurrence_none
        AgendaEventRecurrence.Daily -> Res.string.agenda_event_recurrence_daily
        AgendaEventRecurrence.Weekdays -> Res.string.agenda_event_recurrence_weekdays
        AgendaEventRecurrence.Weekly -> Res.string.agenda_event_recurrence_weekly
        AgendaEventRecurrence.Monthly -> Res.string.agenda_event_recurrence_monthly
        AgendaEventRecurrence.Yearly -> Res.string.agenda_event_recurrence_yearly
    }
)

@Composable
fun AgendaTaskDialog(
    isEdit: Boolean = false,
    initialTitle: String = "",
    initialPriority: Boolean = false,
    initialSubtasks: List<AgendaSubtask> = emptyList(),
    initialRemindersEnabled: Boolean = false,
    defaultRemindersEnabled: Boolean = true,
    linkableNotes: List<AgendaLinkableNote> = emptyList(),
    linkableAttachments: List<AgendaLinkableAttachment> = emptyList(),
    linkableEvents: List<AgendaLinkableEvent> = emptyList(),
    linkableTasks: List<AgendaLinkableTask> = emptyList(),
    spaces: List<SpaceEntity> = emptyList(),
    destinations: List<AgendaNoteDestination> = emptyList(),
    initialSpaceId: Long? = null,
    lastSpaceId: Long? = null,
    lastPlace: NotePlace? = null,
    defaultAccent: AccentColor = AccentColor.Coral,
    onOpenNote: ((Long) -> Unit)? = null,
    onOpenAttachment: ((AgendaResolvedAttachmentInfo) -> Unit)? = null,
    onOpenEvent: ((AgendaResolvedEventInfo) -> Unit)? = null,
    onEditEvent: ((AgendaResolvedEventInfo) -> Unit)? = null,
    onOpenTask: ((AgendaResolvedTaskInfo) -> Unit)? = null,
    onEditTask: ((AgendaResolvedTaskInfo) -> Unit)? = null,
    onCreateNoteForSubtask: (suspend (title: String, destination: AgendaNoteDestination) -> String?)? = null,
    onImportAttachmentForSubtask: (suspend (file: AgendaPickedLocalFile, target: AgendaAttachmentImportTarget) -> Pair<String, String>?)? = null,
    onDismiss: () -> Unit,
    onSave: (title: String, priority: Boolean, subtasks: List<AgendaSubtask>, remindersEnabled: Boolean) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var priority by remember { mutableStateOf(initialPriority) }
    var subtasks by remember { mutableStateOf(initialSubtasks) }
    var subtaskDraft by remember { mutableStateOf("") }
    var pickingNoteForSubtaskId by remember { mutableStateOf<String?>(null) }
    val initialSubtaskIds = remember(initialSubtasks) { initialSubtasks.mapTo(HashSet()) { it.id } }
    val initialEffectiveReminders = if (isEdit) {
        initialRemindersEnabled || initialSubtasks.any { it.remindersEnabled }
    } else {
        defaultRemindersEnabled
    }
    var remindersEnabled by remember { mutableStateOf(initialEffectiveReminders) }
    var userTouchedReminders by remember { mutableStateOf(false) }
    val canPickForSubtask = linkableNotes.isNotEmpty() || linkableAttachments.isNotEmpty() ||
        linkableEvents.isNotEmpty() || linkableTasks.isNotEmpty() || destinations.isNotEmpty()
    val confirmTask: () -> Unit = {
        if (title.isNotBlank()) {
            val rawSubtasks = appendPendingSubtask(subtasks, subtaskDraft)
            val finalSubtasks = if (!isEdit || userTouchedReminders) {
                rawSubtasks.map { it.copy(remindersEnabled = remindersEnabled) }
            } else {
                rawSubtasks.map { sub ->
                    if (sub.id !in initialSubtaskIds) sub.copy(remindersEnabled = initialEffectiveReminders) else sub
                }
            }
            val finalReminders = if (!isEdit || userTouchedReminders) remindersEnabled else initialRemindersEnabled
            onSave(title.trim(), priority, finalSubtasks, finalReminders)
        }
    }

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = if (isEdit) Res.string.agenda_board_dialog_edit_title else Res.string.agenda_add_task_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.agenda_save,
        isConfirmEnabled = title.isNotBlank(),
        onConfirmation = confirmTask,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 3.dp, vertical = 2.dp),
            ) {
                NoteeDialogTextField(
                    value = title,
                    onValueChange = { title = it.replace('\n', ' ') },
                    label = stringResource(Res.string.agenda_add_task_hint),
                    placeholder = stringResource(Res.string.agenda_add_task_hint),
                    singleLine = false,
                    maxLines = 3,
                    onEnter = confirmTask,
                )
                AgendaSubtasksEditor(
                    subtasks = subtasks,
                    draft = subtaskDraft,
                    linkableNotes = linkableNotes,
                    linkableAttachments = linkableAttachments,
                    linkableEvents = linkableEvents,
                    linkableTasks = linkableTasks,
                    onDraftChange = { subtaskDraft = it },
                    onAddDraft = {
                        val updated = appendPendingSubtask(subtasks, subtaskDraft)
                        if (updated.size != subtasks.size) {
                            subtasks = updated
                            subtaskDraft = ""
                        }
                    },
                    onToggle = { id ->
                        subtasks = subtasks.map { if (it.id == id) it.copy(done = !it.done) else it }
                    },
                    onRename = { id, newTitle ->
                        subtasks = subtasks.map { if (it.id == id) it.copy(title = newTitle) else it }
                    },
                    onDelete = { id ->
                        subtasks = subtasks.filterNot { it.id == id }
                    },
                    onMove = { fromIdx, toIdx ->
                        if (fromIdx in subtasks.indices && toIdx in subtasks.indices && fromIdx != toIdx) {
                            val mutable = subtasks.toMutableList()
                            val moved = mutable.removeAt(fromIdx)
                            mutable.add(toIdx, moved)
                            subtasks = mutable
                        }
                    },
                    onPickNote = if (canPickForSubtask) {
                        { id -> pickingNoteForSubtaskId = id }
                    } else null,
                    onClearNote = { id ->
                        subtasks = subtasks.map { if (it.id == id) it.copy(linkedNoteUuid = null) else it }
                    },
                    onClearAttachment = { id ->
                        subtasks = subtasks.map {
                            if (it.id == id) it.copy(linkedAttachmentName = null, linkedAttachmentLabel = null) else it
                        }
                    },
                    onClearEvent = { id ->
                        subtasks = subtasks.map {
                            if (it.id == id) it.copy(linkedEventCalendarId = null, linkedEventId = null, linkedEventTitle = null) else it
                        }
                    },
                    onClearTask = { id ->
                        subtasks = subtasks.map {
                            if (it.id == id) it.copy(linkedTaskUuid = null, linkedTaskTitle = null) else it
                        }
                    },
                    onClearDate = { id ->
                        subtasks = subtasks.map { if (it.id == id) it.copy(dueDateIso = null) else it }
                    },
                    onOpenNote = onOpenNote,
                    onOpenAttachment = onOpenAttachment,
                    onOpenEvent = onOpenEvent,
                    onEditEvent = onEditEvent,
                    onOpenTask = onOpenTask,
                    onEditTask = onEditTask,
                )
                AgendaPriorityToggleRow(
                    checked = priority,
                    onToggle = { priority = !priority },
                )
                AgendaRemindersToggleRow(
                    checked = remindersEnabled,
                    onToggle = {
                        userTouchedReminders = true
                        remindersEnabled = !remindersEnabled
                    },
                    modifier = Modifier.testTag("agenda_task_reminders_toggle"),
                )
            }
        },
    )

    AgendaSubtaskPickerHost(
        targetSubId = pickingNoteForSubtaskId,
        parentTaskTitle = title,
        subtasks = subtasks,
        linkableNotes = linkableNotes,
        linkableAttachments = linkableAttachments,
        linkableEvents = linkableEvents,
        linkableTasks = linkableTasks,
        spaces = spaces,
        destinations = destinations,
        initialSpaceId = initialSpaceId,
        lastSpaceId = lastSpaceId,
        lastPlace = lastPlace,
        defaultAccent = defaultAccent,
        onCreateNoteForSubtask = onCreateNoteForSubtask,
        onImportAttachmentForSubtask = onImportAttachmentForSubtask,
        onUpdateSubtasks = { subtasks = it },
        onDismiss = { pickingNoteForSubtaskId = null },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaBoardTaskDialog(
    isEdit: Boolean,
    today: AgendaDate,
    weekDays: List<AgendaDate>,
    initialTitle: String = "",
    initialPriority: Boolean = false,
    initialStatus: AgendaBoardStatus = AgendaBoardStatus.TODO,
    initialDueDateIso: String? = null,
    initialSubtasks: List<AgendaSubtask> = emptyList(),
    initialRemindersEnabled: Boolean = false,
    defaultRemindersEnabled: Boolean = true,
    linkableNotes: List<AgendaLinkableNote> = emptyList(),
    linkableAttachments: List<AgendaLinkableAttachment> = emptyList(),
    linkableEvents: List<AgendaLinkableEvent> = emptyList(),
    linkableTasks: List<AgendaLinkableTask> = emptyList(),
    excludeTaskUuid: String? = null,
    spaces: List<SpaceEntity> = emptyList(),
    destinations: List<AgendaNoteDestination> = emptyList(),
    initialSpaceId: Long? = null,
    lastSpaceId: Long? = null,
    lastPlace: NotePlace? = null,
    defaultAccent: AccentColor = AccentColor.Coral,
    onOpenNote: ((Long) -> Unit)? = null,
    onOpenAttachment: ((AgendaResolvedAttachmentInfo) -> Unit)? = null,
    onOpenEvent: ((AgendaResolvedEventInfo) -> Unit)? = null,
    onEditEvent: ((AgendaResolvedEventInfo) -> Unit)? = null,
    onOpenTask: ((AgendaResolvedTaskInfo) -> Unit)? = null,
    onEditTask: ((AgendaResolvedTaskInfo) -> Unit)? = null,
    onCreateNoteForSubtask: (suspend (title: String, destination: AgendaNoteDestination) -> String?)? = null,
    onImportAttachmentForSubtask: (suspend (file: AgendaPickedLocalFile, target: AgendaAttachmentImportTarget) -> Pair<String, String>?)? = null,
    onDismiss: () -> Unit,
    onSave: (title: String, priority: Boolean, status: AgendaBoardStatus, dueDateIso: String?, subtasks: List<AgendaSubtask>, remindersEnabled: Boolean) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var priority by remember { mutableStateOf(initialPriority) }
    var status by remember { mutableStateOf(initialStatus) }
    var dueDateIso by remember { mutableStateOf(initialDueDateIso) }
    var subtasks by remember { mutableStateOf(initialSubtasks) }
    var subtaskDraft by remember { mutableStateOf("") }
    var pickingNoteForSubtaskId by remember { mutableStateOf<String?>(null) }
    val initialSubtaskIds = remember(initialSubtasks) { initialSubtasks.mapTo(HashSet()) { it.id } }
    val initialEffectiveReminders = if (isEdit) {
        initialRemindersEnabled || initialSubtasks.any { it.remindersEnabled }
    } else {
        defaultRemindersEnabled
    }
    var remindersEnabled by remember { mutableStateOf(initialEffectiveReminders) }
    var userTouchedReminders by remember { mutableStateOf(false) }
    val canPickForSubtask = linkableNotes.isNotEmpty() || linkableAttachments.isNotEmpty() ||
        linkableEvents.isNotEmpty() || linkableTasks.isNotEmpty() || destinations.isNotEmpty()

    val todayIso = today.toIso()
    val tomorrowIso = today.plusDays(1).toIso()
    val weekEndIso = today.weekStartMonday().plusDays(4).toIso()
    val nextWeekIso = today.plusDays(7).toIso()
    val confirmBoardTask: () -> Unit = {
        if (title.isNotBlank()) {
            val rawSubtasks = appendPendingSubtask(subtasks, subtaskDraft)
            val finalSubtasks = if (!isEdit || userTouchedReminders) {
                rawSubtasks.map { it.copy(remindersEnabled = remindersEnabled) }
            } else {
                rawSubtasks.map { sub ->
                    if (sub.id !in initialSubtaskIds) sub.copy(remindersEnabled = initialEffectiveReminders) else sub
                }
            }
            val finalReminders = if (!isEdit || userTouchedReminders) remindersEnabled else initialRemindersEnabled
            onSave(title.trim(), priority, status, dueDateIso, finalSubtasks, finalReminders)
        }
    }

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = if (isEdit) Res.string.agenda_board_dialog_edit_title else Res.string.agenda_board_dialog_new_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.agenda_save,
        isConfirmEnabled = title.isNotBlank(),
        onConfirmation = confirmBoardTask,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 3.dp, vertical = 2.dp),
            ) {
                NoteeDialogTextField(
                    value = title,
                    onValueChange = { title = it.replace('\n', ' ') },
                    label = stringResource(Res.string.agenda_add_task_hint),
                    placeholder = stringResource(Res.string.agenda_add_task_hint),
                    singleLine = false,
                    maxLines = 3,
                    onEnter = confirmBoardTask,
                )

                // Status selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(Res.string.agenda_board_dialog_status_label),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                    )
                    val choices = if (isEdit) {
                        listOf(
                            AgendaBoardStatus.TODO to stringResource(Res.string.agenda_board_col_todo),
                            AgendaBoardStatus.WAITING to stringResource(Res.string.agenda_board_col_waiting),
                            AgendaBoardStatus.DONE to stringResource(Res.string.agenda_board_col_done),
                        )
                    } else {
                        listOf(
                            AgendaBoardStatus.TODO to stringResource(Res.string.agenda_board_col_todo),
                            AgendaBoardStatus.WAITING to stringResource(Res.string.agenda_board_col_waiting),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.insetBg)
                            .padding(3.dp),
                    ) {
                        choices.forEach { (itemStatus, label) ->
                            SegmentedTabPill(
                                label = label,
                                selected = status == itemStatus,
                                onClick = { status = itemStatus },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Deadline quick options + viewed week days
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(Res.string.agenda_board_dialog_due_label),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                    )
                    val quickOptions = listOf(
                        null to stringResource(Res.string.agenda_board_due_none),
                        todayIso to stringResource(Res.string.agenda_board_due_today),
                        tomorrowIso to stringResource(Res.string.agenda_board_due_tomorrow),
                        weekEndIso to stringResource(Res.string.agenda_board_due_week_end),
                        nextWeekIso to stringResource(Res.string.agenda_board_due_next_week),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickOptions.forEach { (optIso, optLabel) ->
                            val selected = dueDateIso == optIso
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg)
                                    .border(
                                        0.75.dp,
                                        if (selected) Notee.colors.accent else Notee.colors.cardBorder,
                                        RoundedCornerShape(7.dp),
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { dueDateIso = optIso }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = optLabel,
                                    style = NoteeStyle().copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) Notee.colors.accent else Notee.colors.text,
                                    ),
                                )
                            }
                        }
                    }
                    if (weekDays.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            weekDays.forEach { day ->
                                val iso = day.toIso()
                                val selected = dueDateIso == iso
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) Notee.colors.accent else Notee.colors.insetBg)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable { dueDateIso = if (selected) null else iso }
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${weekdayShortLabel(day.dayOfWeek).take(1)} ${day.day}",
                                        style = NoteeStyle().copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) Notee.colors.onAccent else Notee.colors.textMuted,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                // Substeps checklist & progress
                AgendaSubtasksEditor(
                    subtasks = subtasks,
                    draft = subtaskDraft,
                    today = today,
                    linkableNotes = linkableNotes,
                    linkableAttachments = linkableAttachments,
                    linkableEvents = linkableEvents,
                    linkableTasks = linkableTasks,
                    onDraftChange = { subtaskDraft = it },
                    onAddDraft = {
                        val updated = appendPendingSubtask(subtasks, subtaskDraft)
                        if (updated.size != subtasks.size) {
                            subtasks = updated
                            subtaskDraft = ""
                        }
                    },
                    onToggle = { id ->
                        subtasks = subtasks.map { if (it.id == id) it.copy(done = !it.done) else it }
                    },
                    onRename = { id, newTitle ->
                        subtasks = subtasks.map { if (it.id == id) it.copy(title = newTitle) else it }
                    },
                    onDelete = { id ->
                        subtasks = subtasks.filterNot { it.id == id }
                    },
                    onMove = { fromIdx, toIdx ->
                        if (fromIdx in subtasks.indices && toIdx in subtasks.indices && fromIdx != toIdx) {
                            val mutable = subtasks.toMutableList()
                            val moved = mutable.removeAt(fromIdx)
                            mutable.add(toIdx, moved)
                            subtasks = mutable
                        }
                    },
                    onPickNote = if (canPickForSubtask) {
                        { id -> pickingNoteForSubtaskId = id }
                    } else null,
                    onClearNote = { id ->
                        subtasks = subtasks.map { if (it.id == id) it.copy(linkedNoteUuid = null) else it }
                    },
                    onClearAttachment = { id ->
                        subtasks = subtasks.map {
                            if (it.id == id) it.copy(linkedAttachmentName = null, linkedAttachmentLabel = null) else it
                        }
                    },
                    onClearEvent = { id ->
                        subtasks = subtasks.map {
                            if (it.id == id) it.copy(linkedEventCalendarId = null, linkedEventId = null, linkedEventTitle = null) else it
                        }
                    },
                    onClearTask = { id ->
                        subtasks = subtasks.map {
                            if (it.id == id) it.copy(linkedTaskUuid = null, linkedTaskTitle = null) else it
                        }
                    },
                    onClearDate = { id ->
                        subtasks = subtasks.map { if (it.id == id) it.copy(dueDateIso = null) else it }
                    },
                    onOpenNote = onOpenNote,
                    onOpenAttachment = onOpenAttachment,
                    onOpenEvent = onOpenEvent,
                    onEditEvent = onEditEvent,
                    onOpenTask = onOpenTask,
                    onEditTask = onEditTask,
                )

                // Urgent toggle
                AgendaPriorityToggleRow(
                    checked = priority,
                    onToggle = { priority = !priority },
                )

                // Reminders toggle (ON by default at creation, removable before saving)
                AgendaRemindersToggleRow(
                    checked = remindersEnabled,
                    onToggle = {
                        userTouchedReminders = true
                        remindersEnabled = !remindersEnabled
                    },
                    modifier = Modifier.testTag("agenda_board_task_reminders_toggle"),
                )
            }
        },
    )

    AgendaSubtaskPickerHost(
        targetSubId = pickingNoteForSubtaskId,
        parentTaskTitle = title,
        subtasks = subtasks,
        linkableNotes = linkableNotes,
        linkableAttachments = linkableAttachments,
        linkableEvents = linkableEvents,
        linkableTasks = linkableTasks,
        excludeTaskUuid = excludeTaskUuid,
        spaces = spaces,
        destinations = destinations,
        initialSpaceId = initialSpaceId,
        lastSpaceId = lastSpaceId,
        lastPlace = lastPlace,
        defaultAccent = defaultAccent,
        onCreateNoteForSubtask = onCreateNoteForSubtask,
        onImportAttachmentForSubtask = onImportAttachmentForSubtask,
        onUpdateSubtasks = { subtasks = it },
        onDismiss = { pickingNoteForSubtaskId = null },
    )
}

@Composable
private fun AgendaSubtaskPickerHost(
    targetSubId: String?,
    parentTaskTitle: String = "",
    subtasks: List<AgendaSubtask>,
    linkableNotes: List<AgendaLinkableNote>,
    linkableAttachments: List<AgendaLinkableAttachment>,
    linkableEvents: List<AgendaLinkableEvent> = emptyList(),
    linkableTasks: List<AgendaLinkableTask> = emptyList(),
    excludeTaskUuid: String? = null,
    spaces: List<SpaceEntity>,
    destinations: List<AgendaNoteDestination>,
    initialSpaceId: Long?,
    lastSpaceId: Long?,
    lastPlace: NotePlace?,
    defaultAccent: AccentColor,
    onCreateNoteForSubtask: (suspend (title: String, destination: AgendaNoteDestination) -> String?)?,
    onImportAttachmentForSubtask: (suspend (file: AgendaPickedLocalFile, target: AgendaAttachmentImportTarget) -> Pair<String, String>?)?,
    onUpdateSubtasks: (List<AgendaSubtask>) -> Unit,
    onDismiss: () -> Unit,
) {
    val id = targetSubId ?: return
    val scope = rememberCoroutineScope()
    val currentSub = subtasks.firstOrNull { it.id == id }
    AgendaNotePickerDialog(
        notes = linkableNotes,
        attachments = linkableAttachments,
        events = linkableEvents,
        tasks = linkableTasks,
        excludeTaskUuid = excludeTaskUuid,
        spaces = spaces,
        destinations = destinations,
        initialSpaceId = initialSpaceId,
        lastSpaceId = lastSpaceId,
        lastPlace = lastPlace,
        preferredHostNoteUuid = currentSub?.linkedNoteUuid,
        defaultAccent = defaultAccent,
        contextQuery = buildAgendaPickerContextQuery(
            primaryText = currentSub?.title,
            secondaryText = parentTaskTitle,
        ),
        onDismiss = onDismiss,
        onPick = { picked ->
            onUpdateSubtasks(subtasks.map { if (it.id == id) it.copy(linkedNoteUuid = picked.noteUuid) else it })
            onDismiss()
        },
        onPickAttachment = { pickedAtt ->
            onUpdateSubtasks(
                subtasks.map {
                    if (it.id == id) {
                        it.copy(
                            linkedAttachmentName = pickedAtt.storedName,
                            linkedAttachmentLabel = pickedAtt.displayName,
                        )
                    } else it
                }
            )
            onDismiss()
        },
        onPickEvent = { pickedEv ->
            onUpdateSubtasks(
                subtasks.map {
                    if (it.id == id) {
                        it.copy(
                            linkedEventCalendarId = pickedEv.calendarId,
                            linkedEventId = pickedEv.eventId,
                            linkedEventTitle = pickedEv.title,
                        )
                    } else it
                }
            )
            onDismiss()
        },
        onPickTask = { pickedTask ->
            onUpdateSubtasks(
                subtasks.map {
                    if (it.id == id) {
                        it.copy(
                            linkedTaskUuid = pickedTask.uuid,
                            linkedTaskTitle = pickedTask.title,
                        )
                    } else it
                }
            )
            onDismiss()
        },
        onCreateNewNote = onCreateNoteForSubtask?.let { createFn ->
            { noteTitle, destination ->
                onDismiss()
                scope.launch {
                    val createdUuid = createFn(noteTitle, destination)
                    if (createdUuid != null) {
                        onUpdateSubtasks(subtasks.map { if (it.id == id) it.copy(linkedNoteUuid = createdUuid) else it })
                    }
                }
            }
        },
        onImportAttachment = onImportAttachmentForSubtask?.let { importFn ->
            { file, target ->
                onDismiss()
                scope.launch {
                    val imported = importFn(file, target)
                    if (imported != null) {
                        val (storedName, displayName) = imported
                        onUpdateSubtasks(
                            subtasks.map {
                                if (it.id == id) {
                                    it.copy(linkedAttachmentName = storedName, linkedAttachmentLabel = displayName)
                                } else it
                            }
                        )
                    }
                }
            }
        },
    )
}

private fun appendPendingSubtask(existing: List<AgendaSubtask>, rawDraft: String): List<AgendaSubtask> {
    val clean = rawDraft.trim()
    if (clean.isEmpty()) return existing
    return existing + AgendaSubtask(
        id = kotlin.uuid.Uuid.random().toString(),
        title = clean,
        done = false,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaSubtasksEditor(
    subtasks: List<AgendaSubtask>,
    draft: String,
    today: AgendaDate? = null,
    linkableNotes: List<AgendaLinkableNote> = emptyList(),
    linkableAttachments: List<AgendaLinkableAttachment> = emptyList(),
    linkableEvents: List<AgendaLinkableEvent> = emptyList(),
    linkableTasks: List<AgendaLinkableTask> = emptyList(),
    onDraftChange: (String) -> Unit,
    onAddDraft: () -> Unit,
    onToggle: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onMove: (Int, Int) -> Unit = { _, _ -> },
    onPickNote: ((String) -> Unit)? = null,
    onClearNote: (String) -> Unit = {},
    onClearAttachment: (String) -> Unit = {},
    onClearEvent: (String) -> Unit = {},
    onClearTask: (String) -> Unit = {},
    onClearDate: (String) -> Unit = {},
    onOpenNote: ((Long) -> Unit)? = null,
    onOpenAttachment: ((AgendaResolvedAttachmentInfo) -> Unit)? = null,
    onOpenEvent: ((AgendaResolvedEventInfo) -> Unit)? = null,
    onEditEvent: ((AgendaResolvedEventInfo) -> Unit)? = null,
    onOpenTask: ((AgendaResolvedTaskInfo) -> Unit)? = null,
    onEditTask: ((AgendaResolvedTaskInfo) -> Unit)? = null,
) {
    val percent = AgendaSubtaskCodec.completionPercent(subtasks)
    val doneCount = subtasks.count { it.done }
    val greenColor = if (Notee.colors.isDark) Color(0xFF4F9D54) else ForestGreenColor
    val notesByUuid = remember(linkableNotes) { linkableNotes.associateBy { it.noteUuid } }
    val attachmentsByLowerName = remember(linkableAttachments) {
        linkableAttachments.associateBy { it.storedName.lowercase() }
    }
    val eventsById = remember(linkableEvents) { linkableEvents.associateBy { it.eventId } }
    val tasksByUuid = remember(linkableTasks) { linkableTasks.associateBy { it.uuid } }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.agenda_board_dialog_subtasks_label),
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
            if (percent != null) {
                val badgeColor = when {
                    percent >= 100 -> greenColor
                    percent > 0 -> Notee.colors.accent
                    else -> Notee.colors.textMuted
                }
                val badgeBg = when {
                    percent >= 100 -> greenColor.copy(alpha = 0.14f)
                    percent > 0 -> Notee.colors.accent.copy(alpha = 0.12f)
                    else -> Notee.colors.insetBg
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 1.5.dp),
                ) {
                    Text(
                        text = "$doneCount/${subtasks.size} · $percent%",
                        style = NoteeStyle().copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor,
                        ),
                    )
                }
            }
        }

        if (percent != null) {
            AgendaSubtaskProgressBar(percent = percent, height = 3.dp)
        }

        if (subtasks.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Notee.colors.insetBg)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                subtasks.forEachIndexed { idx, item ->
                    key(item.id) {
                        val linkedNote = item.linkedNoteUuid?.let { notesByUuid[it] }
                        val linkedAttachment = item.linkedAttachmentName?.trim()?.takeIf { it.isNotEmpty() }?.let { stored ->
                            val found = attachmentsByLowerName[stored.lowercase()]
                            if (found != null) {
                                AgendaResolvedAttachmentInfo(
                                    storedName = found.storedName,
                                    displayName = found.displayName,
                                    extension = found.extension,
                                    isSealed = found.isSealed,
                                    containerUuid = found.containerUuid,
                                    hostNotes = found.hostNotes.map { hn ->
                                        AgendaLinkedNoteRef(
                                            noteUuid = hn.noteUuid,
                                            noteId = hn.noteId,
                                            title = hn.title,
                                        )
                                    },
                                )
                            } else {
                                AgendaResolvedAttachmentInfo(
                                    storedName = stored,
                                    displayName = item.linkedAttachmentLabel?.takeIf { it.isNotBlank() } ?: stored,
                                    extension = stored.substringAfterLast('.', "").lowercase(),
                                )
                            }
                        }
                        val linkedEvent = item.linkedEventId?.trim()?.takeIf { it.isNotEmpty() }?.let { evId ->
                            val found = eventsById[evId]
                            if (found != null) {
                                AgendaResolvedEventInfo(
                                    calendarId = found.calendarId,
                                    eventId = found.eventId,
                                    title = found.title,
                                    dateIso = found.dateIso,
                                    startEpochMs = found.startEpochMs,
                                    endEpochMs = found.endEpochMs,
                                    allDay = found.allDay,
                                    colorHex = found.colorHex,
                                    eventEntity = found.eventEntity,
                                )
                            } else {
                                AgendaResolvedEventInfo(
                                    calendarId = item.linkedEventCalendarId.orEmpty(),
                                    eventId = evId,
                                    title = item.linkedEventTitle?.takeIf { it.isNotBlank() } ?: evId,
                                    dateIso = item.dueDateIso.orEmpty(),
                                )
                            }
                        }
                        val linkedTask = item.linkedTaskUuid?.trim()?.takeIf { it.isNotEmpty() }?.let { tUuid ->
                            val found = tasksByUuid[tUuid]
                            if (found != null) {
                                AgendaResolvedTaskInfo(
                                    taskUuid = found.uuid,
                                    title = found.title,
                                    done = found.done,
                                    boardStatus = found.boardStatus,
                                    dueDateIso = found.dueDateIso,
                                    dateIso = found.dateIso,
                                )
                            } else {
                                AgendaResolvedTaskInfo(
                                    taskUuid = tUuid,
                                    title = item.linkedTaskTitle?.takeIf { it.isNotBlank() } ?: tUuid,
                                )
                            }
                        }
                        val dueLabel = item.dueDateIso?.let { iso -> today?.let { formatBoardDueDate(iso, it).first } ?: iso }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .testTag("agenda_dialog_subtask_toggle_${item.id}")
                                        .clickable { onToggle(item.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AgendaSubtaskCheckbox(
                                        checked = item.done,
                                        size = 14.dp,
                                        cornerRadius = 4.dp,
                                    )
                                }
                                BasicTextField(
                                    value = item.title,
                                    onValueChange = { onRename(item.id, it) },
                                    singleLine = true,
                                    textStyle = NoteeStyle().copy(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (item.done) Notee.colors.textMuted else Notee.colors.text,
                                    ),
                                    cursorBrush = SolidColor(Notee.colors.accent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("agenda_dialog_subtask_input_${item.id}"),
                                )
                                if (subtasks.size > 1) {
                                    NoteeIconButton(
                                        icon = Icons.Filled.KeyboardArrowUp,
                                        onClick = { if (idx > 0) onMove(idx, idx - 1) },
                                        tooltip = Res.string.agenda_board_subtask_move_up_a11y,
                                        size = 18.dp,
                                        iconSize = 13.dp,
                                        tint = if (idx > 0) Notee.colors.textMuted else Notee.colors.textHint.copy(alpha = 0.35f),
                                        modifier = Modifier.testTag("agenda_dialog_subtask_up_${item.id}"),
                                    )
                                    NoteeIconButton(
                                        icon = Icons.Filled.KeyboardArrowDown,
                                        onClick = { if (idx < subtasks.lastIndex) onMove(idx, idx + 1) },
                                        tooltip = Res.string.agenda_board_subtask_move_down_a11y,
                                        size = 18.dp,
                                        iconSize = 13.dp,
                                        tint = if (idx < subtasks.lastIndex) Notee.colors.textMuted else Notee.colors.textHint.copy(alpha = 0.35f),
                                        modifier = Modifier.testTag("agenda_dialog_subtask_down_${item.id}"),
                                    )
                                }
                                if (onPickNote != null) {
                                    NoteeIconButton(
                                        icon = AgendaIconLink,
                                        onClick = { onPickNote(item.id) },
                                        tooltip = Res.string.agenda_board_subtask_link_note_a11y,
                                        size = 18.dp,
                                        iconSize = 11.dp,
                                        tint = if (item.linkedNoteUuid != null ||
                                            item.linkedAttachmentName != null ||
                                            item.linkedEventId != null ||
                                            item.linkedTaskUuid != null
                                        ) {
                                            Notee.colors.accent
                                        } else {
                                            Notee.colors.textMuted
                                        },
                                        modifier = Modifier.testTag("agenda_dialog_subtask_note_${item.id}"),
                                    )
                                }
                                NoteeIconButton(
                                    icon = NoteeIconPack.X,
                                    onClick = { onDelete(item.id) },
                                    tooltip = Res.string.agenda_board_subtask_delete_a11y,
                                    size = 18.dp,
                                    iconSize = 11.dp,
                                    tint = Notee.colors.textMuted,
                                )
                            }
                            if (dueLabel != null || linkedNote != null || linkedAttachment != null || linkedEvent != null || linkedTask != null) {
                                FlowRow(
                                    modifier = Modifier.padding(start = 26.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (dueLabel != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Notee.colors.cardBg)
                                                .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                        ) {
                                            Icon(
                                                imageVector = AgendaIconCalendar,
                                                contentDescription = null,
                                                tint = Notee.colors.textMuted,
                                                modifier = Modifier.size(10.dp),
                                            )
                                            Text(
                                                text = dueLabel,
                                                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                                            )
                                            NoteeIconButton(
                                                icon = NoteeIconPack.X,
                                                onClick = { onClearDate(item.id) },
                                                tooltip = Res.string.agenda_board_subtask_clear_date_a11y,
                                                size = 12.dp,
                                                iconSize = 8.dp,
                                                tint = Notee.colors.textMuted,
                                            )
                                        }
                                    }
                                    if (linkedNote != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Notee.colors.accent.copy(alpha = 0.12f))
                                                .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.32f), RoundedCornerShape(4.dp))
                                                .then(
                                                    if (onOpenNote != null) {
                                                        Modifier
                                                            .pointerHoverIcon(PointerIcon.Hand)
                                                            .clickable { onOpenNote(linkedNote.noteId) }
                                                    } else Modifier
                                                )
                                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                        ) {
                                            Icon(
                                                imageVector = ActionbarIconPack.FileDescription,
                                                contentDescription = null,
                                                tint = Notee.colors.accent,
                                                modifier = Modifier.size(10.dp),
                                            )
                                            Text(
                                                text = linkedNote.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.accent),
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            NoteeIconButton(
                                                icon = NoteeIconPack.X,
                                                onClick = { onClearNote(item.id) },
                                                tooltip = Res.string.agenda_board_subtask_unlink_note_a11y,
                                                size = 12.dp,
                                                iconSize = 8.dp,
                                                tint = Notee.colors.accent,
                                            )
                                        }
                                    }
                                    if (linkedAttachment != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Notee.colors.accent.copy(alpha = 0.12f))
                                                .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.32f), RoundedCornerShape(4.dp))
                                                .then(
                                                    if (onOpenAttachment != null) {
                                                        Modifier
                                                            .pointerHoverIcon(PointerIcon.Hand)
                                                            .clickable { onOpenAttachment(linkedAttachment) }
                                                    } else Modifier
                                                )
                                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                        ) {
                                            Icon(
                                                imageVector = agendaAttachmentIcon(linkedAttachment.extension),
                                                contentDescription = null,
                                                tint = Notee.colors.accent,
                                                modifier = Modifier.size(10.dp),
                                            )
                                            Text(
                                                text = linkedAttachment.displayName,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.accent),
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            NoteeIconButton(
                                                icon = NoteeIconPack.X,
                                                onClick = { onClearAttachment(item.id) },
                                                tooltip = Res.string.agenda_board_subtask_unlink_attachment_a11y,
                                                size = 12.dp,
                                                iconSize = 8.dp,
                                                tint = Notee.colors.accent,
                                            )
                                        }
                                    }
                                    if (linkedEvent != null) {
                                        val evTint = parseHexColorOrNull(linkedEvent.colorHex) ?: Notee.colors.accent
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(evTint.copy(alpha = 0.12f))
                                                .border(0.5.dp, evTint.copy(alpha = 0.34f), RoundedCornerShape(4.dp))
                                                .then(
                                                    if (onOpenEvent != null) {
                                                        Modifier
                                                            .pointerHoverIcon(PointerIcon.Hand)
                                                            .clickable { onOpenEvent(linkedEvent) }
                                                    } else Modifier
                                                )
                                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                        ) {
                                            Icon(
                                                imageVector = AgendaIconCalendar,
                                                contentDescription = null,
                                                tint = evTint,
                                                modifier = Modifier.size(10.dp),
                                            )
                                            Text(
                                                text = linkedEvent.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 10.5.sp, color = evTint),
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (onEditEvent != null && linkedEvent.eventEntity != null) {
                                                NoteeIconButton(
                                                    icon = ActionbarIconPack.Pencil,
                                                    onClick = { onEditEvent(linkedEvent) },
                                                    tooltip = Res.string.agenda_event_dialog_edit,
                                                    size = 13.dp,
                                                    iconSize = 8.5.dp,
                                                    tint = evTint,
                                                    canFocus = false,
                                                )
                                            }
                                            NoteeIconButton(
                                                icon = NoteeIconPack.X,
                                                onClick = { onClearEvent(item.id) },
                                                tooltip = Res.string.agenda_board_subtask_unlink_event_a11y,
                                                size = 12.dp,
                                                iconSize = 8.dp,
                                                tint = evTint,
                                            )
                                        }
                                    }
                                    if (linkedTask != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Notee.colors.accent.copy(alpha = 0.12f))
                                                .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.32f), RoundedCornerShape(4.dp))
                                                .then(
                                                    if (onOpenTask != null) {
                                                        Modifier
                                                            .pointerHoverIcon(PointerIcon.Hand)
                                                            .clickable { onOpenTask(linkedTask) }
                                                    } else Modifier
                                                )
                                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                        ) {
                                            Icon(
                                                imageVector = AgendaIconTaskLink,
                                                contentDescription = null,
                                                tint = Notee.colors.accent,
                                                modifier = Modifier.size(10.dp),
                                            )
                                            Text(
                                                text = linkedTask.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(
                                                    fontSize = 10.5.sp,
                                                    textDecoration = if (linkedTask.done) TextDecoration.LineThrough else TextDecoration.None,
                                                    color = Notee.colors.accent,
                                                ),
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (onEditTask != null) {
                                                NoteeIconButton(
                                                    icon = ActionbarIconPack.Pencil,
                                                    onClick = { onEditTask(linkedTask) },
                                                    tooltip = Res.string.agenda_board_dialog_edit_title,
                                                    size = 13.dp,
                                                    iconSize = 8.5.dp,
                                                    tint = Notee.colors.accent,
                                                    canFocus = false,
                                                )
                                            }
                                            NoteeIconButton(
                                                icon = NoteeIconPack.X,
                                                onClick = { onClearTask(item.id) },
                                                tooltip = Res.string.agenda_board_subtask_unlink_task_a11y,
                                                size = 12.dp,
                                                iconSize = 8.dp,
                                                tint = Notee.colors.accent,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Notee.colors.cardBg)
                .border(0.75.dp, Notee.colors.border, RoundedCornerShape(8.dp))
                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (draft.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.agenda_board_subtask_placeholder),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    singleLine = true,
                    textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                    cursorBrush = SolidColor(Notee.colors.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                                onAddDraft()
                                true
                            } else {
                                false
                            }
                        },
                )
            }
            NoteeIconButton(
                icon = ActionbarIconPack.Plus,
                onClick = onAddDraft,
                tooltip = Res.string.agenda_board_subtask_add_a11y,
                size = 24.dp,
                iconSize = 13.dp,
                tint = if (draft.isNotBlank()) Notee.colors.accent else Notee.colors.textHint,
            )
        }
    }
}

@Composable
private fun AgendaPriorityToggleRow(
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    val bg = if (checked) Notee.colors.accent.copy(alpha = 0.10f) else Notee.colors.insetBg
    val borderColor = if (checked) Notee.colors.accent.copy(alpha = 0.45f) else Notee.colors.cardBorder
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(0.75.dp, borderColor, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        AgendaSubtaskCheckbox(
            checked = checked,
            size = 15.dp,
            cornerRadius = 4.dp,
            accentOutline = true,
        )
        Text(
            text = stringResource(Res.string.agenda_add_task_priority),
            style = NoteeStyle().copy(
                fontSize = 12.5.sp,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                color = if (checked) Notee.colors.accent else Notee.colors.text,
            ),
            modifier = Modifier.weight(1f),
        )
        if (checked) {
            Icon(
                imageVector = AgendaIconUrgent,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun AgendaRemindersToggleRow(
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    val bg = if (checked) Notee.colors.accent.copy(alpha = 0.08f) else Notee.colors.insetBg
    val borderColor = if (checked) Notee.colors.accent.copy(alpha = 0.35f) else Notee.colors.cardBorder
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(0.75.dp, borderColor, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Switch, onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = noteIconVector(NoteIcon.Bell),
            contentDescription = null,
            tint = if (checked) Notee.colors.accent else Notee.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(Res.string.agenda_event_reminders_toggle),
            modifier = Modifier.weight(1f),
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                color = if (checked) Notee.colors.text else Notee.colors.textMuted,
            ),
        )
        Box(
            modifier = Modifier
                .width(32.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (checked) Notee.colors.accent else Notee.colors.cardBorder)
                .padding(2.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (checked) Notee.colors.onAccent else Notee.colors.cardBg),
            )
        }
    }
}

@Composable
private fun AgendaPickerSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    NoteeDialogTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        singleLine = true,
        textStyle = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal),
        leadingIcon = {
            Icon(
                imageVector = NoteeIconPack.Search,
                contentDescription = null,
                tint = Notee.colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
        },
        trailingIcon = if (value.isNotEmpty()) {
            {
                NoteeIconButton(
                    icon = NoteeIconPack.X,
                    onClick = { onValueChange("") },
                    tooltip = Res.string.a11y_search_clear,
                    size = 20.dp,
                    iconSize = 11.dp,
                    tint = Notee.colors.textMuted,
                )
            }
        } else null,
        modifier = modifier,
    )
}

@Composable
fun AgendaDetailDialog(
    initialDetail: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var detail by remember { mutableStateOf(initialDetail) }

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
            NoteeDialogTextField(
                value = detail,
                onValueChange = { detail = it.replace('\n', ' ') },
                label = stringResource(Res.string.agenda_detail_dialog_hint),
                placeholder = stringResource(Res.string.agenda_detail_dialog_hint),
                singleLine = false,
                maxLines = 3,
                onEnter = { onSave(detail.trim()) },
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
            NoteeDialogTextField(
                value = goal,
                onValueChange = { goal = it },
                placeholder = stringResource(Res.string.agenda_goal_placeholder),
                singleLine = false,
                minLines = 2,
                maxLines = 4,
            )
        },
    )
}

sealed interface AgendaNoteDestination {
    val spaceId: Long

    data class ExistingPlace(
        override val spaceId: Long,
        val place: NotePlace,
        val label: String,
        val parentContainerName: String? = null,
    ) : AgendaNoteDestination

    data class CreateAgendaFolder(
        override val spaceId: Long,
    ) : AgendaNoteDestination
}

internal fun defaultAgendaNoteDestination(
    spaceId: Long,
    destinations: List<AgendaNoteDestination>,
    lastSpaceId: Long?,
    lastPlace: NotePlace?,
): AgendaNoteDestination? {
    val forSpace = destinations.filter { it.spaceId == spaceId }
    if (forSpace.isEmpty()) return null
    if (lastSpaceId == spaceId && lastPlace != null) {
        forSpace.firstOrNull { it is AgendaNoteDestination.ExistingPlace && it.place == lastPlace }?.let { return it }
    }
    forSpace.firstOrNull {
        it is AgendaNoteDestination.ExistingPlace &&
            it.parentContainerName == null &&
            it.label.equals("Agenda", ignoreCase = true)
    }?.let { return it }
    forSpace.firstOrNull {
        it is AgendaNoteDestination.ExistingPlace && it.label.equals("Agenda", ignoreCase = true)
    }?.let { return it }
    return forSpace.firstOrNull { it is AgendaNoteDestination.ExistingPlace } ?: forSpace.firstOrNull()
}

sealed interface AgendaAttachmentImportTarget {
    data class ExistingNote(val note: AgendaLinkableNote) : AgendaAttachmentImportTarget
    data class NewNote(val title: String, val destination: AgendaNoteDestination) : AgendaAttachmentImportTarget
}

class AgendaPickedLocalFile(
    val name: String,
    val extension: String,
    val platformFile: PlatformFile? = null,
    val fallbackBytes: ByteArray? = null,
)

private enum class AgendaPickerTab { Notes, Attachments, EventsTasks }

private sealed interface AgendaSuggestedEventOrTask {
    val score: Float

    data class EventItem(val ranked: AgendaRankedItem<AgendaLinkableEvent>) : AgendaSuggestedEventOrTask {
        override val score: Float get() = ranked.score
    }

    data class TaskItem(val ranked: AgendaRankedItem<AgendaLinkableTask>) : AgendaSuggestedEventOrTask {
        override val score: Float get() = ranked.score
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaNotePickerDialog(
    notes: List<AgendaLinkableNote>,
    attachments: List<AgendaLinkableAttachment> = emptyList(),
    events: List<AgendaLinkableEvent> = emptyList(),
    tasks: List<AgendaLinkableTask> = emptyList(),
    excludeTaskUuid: String? = null,
    spaces: List<SpaceEntity> = emptyList(),
    destinations: List<AgendaNoteDestination> = emptyList(),
    initialSpaceId: Long? = null,
    lastSpaceId: Long? = null,
    lastPlace: NotePlace? = null,
    preferredHostNoteUuid: String? = null,
    defaultAccent: AccentColor = AccentColor.Coral,
    contextQuery: String = "",
    semanticRanker: (
        suspend (
            query: String,
            noteUuids: Set<String>,
            attachmentStoredNames: Set<String>,
            attachmentHostNoteUuids: Map<String, List<String>>,
            eventCandidates: List<AgendaSemanticCandidate>,
            taskCandidates: List<AgendaSemanticCandidate>,
            minScore: Float,
        ) -> AgendaSemanticScores
    )? = null,
    onDismiss: () -> Unit,
    onPick: (AgendaLinkableNote) -> Unit,
    onPickAttachment: ((AgendaLinkableAttachment) -> Unit)? = null,
    onPickEvent: ((AgendaLinkableEvent) -> Unit)? = null,
    onPickTask: ((AgendaLinkableTask) -> Unit)? = null,
    onCreateNewNote: ((title: String, destination: AgendaNoteDestination) -> Unit)? = null,
    onImportAttachment: ((file: AgendaPickedLocalFile, target: AgendaAttachmentImportTarget) -> Unit)? = null,
    onCreateEvent: ((initialTitle: String) -> Unit)? = null,
    onPickLocalFile: (suspend () -> AgendaPickedLocalFile?) = {
        FileKit.pickFile(type = PickerType.File(), mode = PickerMode.Single)?.let { pf ->
            AgendaPickedLocalFile(
                name = pf.name,
                extension = pf.name.substringAfterLast('.', "").takeIf { '.' in pf.name }.orEmpty(),
                platformFile = pf,
            )
        }
    },
) {
    val scope = rememberCoroutineScope()
    val allowAttachments = onPickAttachment != null || onImportAttachment != null
    val allowEventsTasks = onPickEvent != null || onPickTask != null
    val allowCreate = onCreateNewNote != null && destinations.isNotEmpty()
    val allowImportToNewNote = onImportAttachment != null && destinations.isNotEmpty()
    var activeTab by remember { mutableStateOf(AgendaPickerTab.Notes) }
    var creatingNewNote by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var attachmentQuery by remember { mutableStateOf("") }
    var eventTaskQuery by remember { mutableStateOf("") }
    var newTitle by remember { mutableStateOf("") }

    var pendingAttachment by remember { mutableStateOf<AgendaPickedLocalFile?>(null) }
    var attachmentToNewNote by remember(notes.isEmpty(), allowImportToNewNote) {
        mutableStateOf(notes.isEmpty() && allowImportToNewNote)
    }
    var targetNoteQuery by remember { mutableStateOf("") }
    var selectedHostNoteUuid by remember(notes, preferredHostNoteUuid) {
        mutableStateOf(
            preferredHostNoteUuid?.takeIf { u -> notes.any { it.noteUuid == u } }
                ?: notes.firstOrNull()?.noteUuid
        )
    }
    var newAttachmentNoteTitle by remember { mutableStateOf("") }

    val trimmedQuery = query.trim()
    val trimmedAttachmentQuery = attachmentQuery.trim()
    val trimmedEventTaskQuery = eventTaskQuery.trim()
    val trimmedTargetNoteQuery = targetNoteQuery.trim()
    val monthFullLabels = (1..12).map { monthFullLabel(it) }
    val monthShortLabels = (1..12).map { monthShortLabel(it) }
    val spaceById = remember(spaces) { spaces.associateBy { it.id } }
    val initialSelectedSpaceId = remember(spaces, destinations, initialSpaceId, lastSpaceId) {
        lastSpaceId?.takeIf { sid -> destinations.any { it.spaceId == sid } }
            ?: initialSpaceId?.takeIf { sid -> destinations.any { it.spaceId == sid } }
            ?: spaces.firstOrNull { sp -> destinations.any { it.spaceId == sp.id } }?.id
            ?: destinations.firstOrNull()?.spaceId
            ?: -1L
    }
    var selectedSpaceId by remember(spaces, destinations) { mutableStateOf(initialSelectedSpaceId) }
    val spaceDestinations = remember(destinations, selectedSpaceId) {
        destinations.filter { it.spaceId == selectedSpaceId }
    }
    var selectedDestination by remember(selectedSpaceId, spaceDestinations) {
        mutableStateOf(defaultAgendaNoteDestination(selectedSpaceId, destinations, lastSpaceId, lastPlace))
    }

    val filteredNotes = remember(notes, spaceById, trimmedQuery) {
        if (trimmedQuery.isEmpty()) notes
        else notes.filter { note ->
            note.title.contains(trimmedQuery, ignoreCase = true) ||
                (spaceById[note.spaceId]?.name?.contains(trimmedQuery, ignoreCase = true) == true)
        }
    }
    val filteredTargetNotes = remember(notes, spaceById, trimmedTargetNoteQuery) {
        if (trimmedTargetNoteQuery.isEmpty()) notes
        else notes.filter { note ->
            note.title.contains(trimmedTargetNoteQuery, ignoreCase = true) ||
                (spaceById[note.spaceId]?.name?.contains(trimmedTargetNoteQuery, ignoreCase = true) == true)
        }
    }
    val selectedHostNote = remember(notes, selectedHostNoteUuid) {
        notes.firstOrNull { it.noteUuid == selectedHostNoteUuid }
    }
    val filteredAttachments = remember(attachments, spaceById, trimmedAttachmentQuery) {
        if (trimmedAttachmentQuery.isEmpty()) attachments
        else attachments.filter { att ->
            att.displayName.contains(trimmedAttachmentQuery, ignoreCase = true) ||
                att.extension.contains(trimmedAttachmentQuery, ignoreCase = true) ||
                att.legends.any { it.contains(trimmedAttachmentQuery, ignoreCase = true) } ||
                att.hostNotes.any { it.title.contains(trimmedAttachmentQuery, ignoreCase = true) } ||
                (spaceById[att.spaceId]?.name?.contains(trimmedAttachmentQuery, ignoreCase = true) == true)
        }
    }
    val normalizedEventTaskQuery = remember(trimmedEventTaskQuery) { normalizeAgendaSearchText(trimmedEventTaskQuery) }
    val filteredEvents = remember(events, spaceById, normalizedEventTaskQuery, monthFullLabels, monthShortLabels, onPickEvent) {
        if (onPickEvent == null) emptyList()
        else if (normalizedEventTaskQuery.isEmpty()) events
        else events.filter { ev ->
            val parsedDate = AgendaDate.parse(ev.dateIso)
            val dateText = if (parsedDate != null) {
                "${parsedDate.day} ${monthFullLabels[parsedDate.month - 1]} ${monthShortLabels[parsedDate.month - 1]} ${parsedDate.year}"
            } else {
                ""
            }
            normalizeAgendaSearchText(ev.title).contains(normalizedEventTaskQuery) ||
                normalizeAgendaSearchText(ev.dateIso).contains(normalizedEventTaskQuery) ||
                normalizeAgendaSearchText(dateText).contains(normalizedEventTaskQuery) ||
                (spaceById[ev.spaceId]?.name?.let(::normalizeAgendaSearchText)?.contains(normalizedEventTaskQuery) == true)
        }
    }
    val filteredTasks = remember(tasks, excludeTaskUuid, spaceById, trimmedEventTaskQuery, onPickTask) {
        if (onPickTask == null) emptyList()
        else tasks.filter { t ->
            t.uuid != excludeTaskUuid && (
                trimmedEventTaskQuery.isEmpty() ||
                    t.title.contains(trimmedEventTaskQuery, ignoreCase = true) ||
                    (spaceById[t.spaceId]?.name?.contains(trimmedEventTaskQuery, ignoreCase = true) == true)
                )
        }
    }

    val semanticSnapshot by SemanticSearchBridge.settingsFlow.collectAsState()
    val canUseSemantic = semanticRanker != null || semanticSnapshot.isTextReady

    var notesSemanticScores by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var targetNotesSemanticScores by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var attachmentSemanticScores by remember { mutableStateOf<Map<String, Pair<Float, SemanticModality>>>(emptyMap()) }
    var eventsSemanticScores by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var tasksSemanticScores by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }

    suspend fun runSemanticRanker(
        effectiveQuery: String,
        noteUuids: Set<String> = emptySet(),
        attachmentStoredNames: Set<String> = emptySet(),
        attachmentHostNoteUuids: Map<String, List<String>> = emptyMap(),
        eventCandidates: List<AgendaSemanticCandidate> = emptyList(),
        taskCandidates: List<AgendaSemanticCandidate> = emptyList(),
        minScore: Float = 0.60f,
    ): AgendaSemanticScores = if (semanticRanker != null) {
        semanticRanker.invoke(
            effectiveQuery,
            noteUuids,
            attachmentStoredNames,
            attachmentHostNoteUuids,
            eventCandidates,
            taskCandidates,
            minScore,
        )
    } else {
        SemanticSearchBridge.rankAgendaPickerItems(
            query = effectiveQuery,
            noteUuids = noteUuids,
            attachmentStoredNames = attachmentStoredNames,
            attachmentHostNoteUuids = attachmentHostNoteUuids,
            eventCandidates = eventCandidates,
            taskCandidates = taskCandidates,
            minScore = minScore,
        )
    }

    val noteUuidSet = remember(notes) { notes.mapTo(HashSet(notes.size)) { it.noteUuid } }
    val attachmentStoredSet = remember(attachments) {
        attachments.mapTo(HashSet(attachments.size)) { it.storedName }
    }
    val attachmentHostMap = remember(attachments) {
        attachments.associate { att -> att.storedName to att.hostNotes.map { it.noteUuid } }
    }
    val baseEvents = remember(events, onPickEvent) {
        if (onPickEvent == null) emptyList() else events
    }
    val baseTasks = remember(tasks, excludeTaskUuid, onPickTask) {
        if (onPickTask == null) emptyList() else tasks.filter { it.uuid != excludeTaskUuid }
    }

    var crossTabScores by remember { mutableStateOf(AgendaSemanticScores()) }
    val validEventKeys = remember(baseEvents) {
        baseEvents.mapTo(HashSet(baseEvents.size)) { "${it.calendarId}:${it.eventId}" }
    }
    val validTaskUuids = remember(baseTasks) {
        baseTasks.mapTo(HashSet(baseTasks.size)) { it.uuid }
    }
    val noteByUuid = remember(notes) { notes.associateBy { it.noteUuid } }
    val attachmentByStoredName = remember(attachments) { attachments.associateBy { it.storedName } }
    val eventByKey = remember(baseEvents) { baseEvents.associateBy { "${it.calendarId}:${it.eventId}" } }
    val taskByUuid = remember(baseTasks) { baseTasks.associateBy { it.uuid } }

    // Cross-tab quick-pick ranking on open (Stage 1: indexed Room notes & attachments; Stage 2: events & tasks)
    LaunchedEffect(
        allowAttachments,
        allowEventsTasks,
        canUseSemantic,
        contextQuery,
        noteUuidSet,
        attachmentStoredSet,
        attachmentHostMap,
        baseEvents,
        baseTasks,
        onPickAttachment,
    ) {
        val trimmedCtx = contextQuery.trim()
        if ((!allowAttachments && !allowEventsTasks) || !canUseSemantic || trimmedCtx.length < 2) {
            crossTabScores = AgendaSemanticScores()
            return@LaunchedEffect
        }
        val attSet = if (onPickAttachment != null) attachmentStoredSet else emptySet()
        val attHost = if (onPickAttachment != null) attachmentHostMap else emptyMap()

        var merged = AgendaSemanticScores()
        if (noteUuidSet.isNotEmpty() || attSet.isNotEmpty()) {
            val stage1 = runCatching {
                runSemanticRanker(
                    effectiveQuery = trimmedCtx,
                    noteUuids = noteUuidSet,
                    attachmentStoredNames = attSet,
                    attachmentHostNoteUuids = attHost,
                )
            }.getOrNull()
            if (stage1 != null) {
                merged = merged.copy(
                    noteScores = stage1.noteScores,
                    attachmentScores = stage1.attachmentScores,
                )
            }
        }
        crossTabScores = merged

        if (allowEventsTasks && (baseEvents.isNotEmpty() || baseTasks.isNotEmpty())) {
            val eventCands = baseEvents.map { AgendaSemanticCandidate("${it.calendarId}:${it.eventId}", it.title) }
            val taskCands = baseTasks.map { AgendaSemanticCandidate(it.uuid, it.title) }
            val stage2 = runCatching {
                runSemanticRanker(
                    effectiveQuery = trimmedCtx,
                    eventCandidates = eventCands,
                    taskCandidates = taskCands,
                )
            }.getOrNull()
            if (stage2 != null) {
                crossTabScores = merged.copy(
                    eventScores = stage2.eventScores,
                    taskScores = stage2.taskScores,
                )
            }
        }
    }

    val crossTabSuggestions = remember(
        crossTabScores,
        noteUuidSet,
        attachmentStoredSet,
        validEventKeys,
        validTaskUuids,
        onPickAttachment,
    ) {
        buildCrossTabSuggestions(
            scores = crossTabScores,
            validNoteUuids = noteUuidSet,
            validAttachmentStoredNames = if (onPickAttachment != null) attachmentStoredSet else emptySet(),
            validEventKeys = validEventKeys,
            validTaskUuids = validTaskUuids,
            maxItems = 3,
        )
    }

    // 1. Notes tab semantic ranking
    LaunchedEffect(activeTab, creatingNewNote, trimmedQuery, contextQuery, noteUuidSet, canUseSemantic) {
        if (activeTab != AgendaPickerTab.Notes || creatingNewNote || !canUseSemantic || noteUuidSet.isEmpty()) {
            notesSemanticScores = emptyMap()
            return@LaunchedEffect
        }
        val effectiveQuery = trimmedQuery.ifEmpty { contextQuery.trim() }
        if (effectiveQuery.length < 2) {
            notesSemanticScores = emptyMap()
            return@LaunchedEffect
        }
        if (trimmedQuery.isNotEmpty()) delay(160)
        val result = runCatching {
            runSemanticRanker(effectiveQuery = effectiveQuery, noteUuids = noteUuidSet)
        }.getOrNull()
        notesSemanticScores = result?.noteScores.orEmpty()
    }

    // 2. Attachments tab (list mode) semantic ranking
    LaunchedEffect(
        activeTab,
        pendingAttachment,
        trimmedAttachmentQuery,
        contextQuery,
        attachmentStoredSet,
        attachmentHostMap,
        canUseSemantic,
    ) {
        if (activeTab != AgendaPickerTab.Attachments ||
            pendingAttachment != null ||
            !canUseSemantic ||
            attachmentStoredSet.isEmpty()
        ) {
            attachmentSemanticScores = emptyMap()
            return@LaunchedEffect
        }
        val effectiveQuery = trimmedAttachmentQuery.ifEmpty { contextQuery.trim() }
        if (effectiveQuery.length < 2) {
            attachmentSemanticScores = emptyMap()
            return@LaunchedEffect
        }
        if (trimmedAttachmentQuery.isNotEmpty()) delay(160)
        val result = runCatching {
            runSemanticRanker(
                effectiveQuery = effectiveQuery,
                attachmentStoredNames = attachmentStoredSet,
                attachmentHostNoteUuids = attachmentHostMap,
            )
        }.getOrNull()
        attachmentSemanticScores = result?.attachmentScores.orEmpty()
    }

    // 3. Attachments tab (host note selection during import) semantic ranking
    LaunchedEffect(
        activeTab,
        pendingAttachment,
        attachmentToNewNote,
        trimmedTargetNoteQuery,
        contextQuery,
        noteUuidSet,
        canUseSemantic,
    ) {
        val chosen = pendingAttachment
        if (activeTab != AgendaPickerTab.Attachments ||
            chosen == null ||
            attachmentToNewNote ||
            !canUseSemantic ||
            noteUuidSet.isEmpty()
        ) {
            targetNotesSemanticScores = emptyMap()
            return@LaunchedEffect
        }
        val effectiveQuery = trimmedTargetNoteQuery.ifEmpty {
            buildAgendaPickerContextQuery(
                primaryText = chosen.name.substringBeforeLast('.', chosen.name),
                secondaryText = contextQuery,
            )
        }
        if (effectiveQuery.length < 2) {
            targetNotesSemanticScores = emptyMap()
            return@LaunchedEffect
        }
        if (trimmedTargetNoteQuery.isNotEmpty()) delay(160)
        val result = runCatching {
            runSemanticRanker(effectiveQuery = effectiveQuery, noteUuids = noteUuidSet)
        }.getOrNull()
        targetNotesSemanticScores = result?.noteScores.orEmpty()
    }

    // 4. Events & Tasks tab semantic ranking (runs lazily only when EventsTasks tab is active)
    LaunchedEffect(
        activeTab,
        trimmedEventTaskQuery,
        contextQuery,
        baseEvents,
        baseTasks,
        canUseSemantic,
    ) {
        if (activeTab != AgendaPickerTab.EventsTasks ||
            !canUseSemantic ||
            (baseEvents.isEmpty() && baseTasks.isEmpty())
        ) {
            eventsSemanticScores = emptyMap()
            tasksSemanticScores = emptyMap()
            return@LaunchedEffect
        }
        val effectiveQuery = trimmedEventTaskQuery.ifEmpty { contextQuery.trim() }
        if (effectiveQuery.length < 2) {
            eventsSemanticScores = emptyMap()
            tasksSemanticScores = emptyMap()
            return@LaunchedEffect
        }
        if (trimmedEventTaskQuery.isNotEmpty()) delay(160)
        val eventCands = baseEvents.map { AgendaSemanticCandidate("${it.calendarId}:${it.eventId}", it.title) }
        val taskCands = baseTasks.map { AgendaSemanticCandidate(it.uuid, it.title) }
        val result = runCatching {
            runSemanticRanker(
                effectiveQuery = effectiveQuery,
                eventCandidates = eventCands,
                taskCandidates = taskCands,
            )
        }.getOrNull()
        eventsSemanticScores = result?.eventScores.orEmpty()
        tasksSemanticScores = result?.taskScores.orEmpty()
    }

    val orderedNotes = remember(notes, filteredNotes, trimmedQuery, notesSemanticScores) {
        orderAgendaPickerItems(
            allItems = notes,
            lexicalMatches = filteredNotes,
            query = trimmedQuery,
            keyOf = { it.noteUuid },
            semanticScores = notesSemanticScores,
        )
    }
    val orderedTargetNotes = remember(notes, filteredTargetNotes, trimmedTargetNoteQuery, targetNotesSemanticScores) {
        orderAgendaPickerItems(
            allItems = notes,
            lexicalMatches = filteredTargetNotes,
            query = trimmedTargetNoteQuery,
            keyOf = { it.noteUuid },
            semanticScores = targetNotesSemanticScores,
        )
    }
    val orderedAttachments = remember(attachments, filteredAttachments, trimmedAttachmentQuery, attachmentSemanticScores) {
        orderAgendaPickerItems(
            allItems = attachments,
            lexicalMatches = filteredAttachments,
            query = trimmedAttachmentQuery,
            keyOf = { it.storedName },
            semanticScores = attachmentSemanticScores.mapValues { it.value.first },
            semanticModalities = attachmentSemanticScores.mapValues { it.value.second },
        )
    }
    val orderedEvents = remember(baseEvents, filteredEvents, trimmedEventTaskQuery, eventsSemanticScores) {
        orderAgendaPickerItems(
            allItems = baseEvents,
            lexicalMatches = filteredEvents,
            query = trimmedEventTaskQuery,
            keyOf = { "${it.calendarId}:${it.eventId}" },
            semanticScores = eventsSemanticScores,
        )
    }
    val orderedTasks = remember(baseTasks, filteredTasks, trimmedEventTaskQuery, tasksSemanticScores) {
        orderAgendaPickerItems(
            allItems = baseTasks,
            lexicalMatches = filteredTasks,
            query = trimmedEventTaskQuery,
            keyOf = { it.uuid },
            semanticScores = tasksSemanticScores,
        )
    }
    val combinedSuggestedEventsTasks = remember(trimmedEventTaskQuery, orderedEvents, orderedTasks) {
        if (trimmedEventTaskQuery.isNotEmpty()) {
            emptyList()
        } else {
            (orderedEvents.suggested.map { AgendaSuggestedEventOrTask.EventItem(it) } +
                orderedTasks.suggested.map { AgendaSuggestedEventOrTask.TaskItem(it) })
                .sortedByDescending { it.score }
                .take(4)
        }
    }
    val regularEventItems = remember(trimmedEventTaskQuery, baseEvents, combinedSuggestedEventsTasks, orderedEvents) {
        if (trimmedEventTaskQuery.isNotEmpty()) {
            orderedEvents.regular
        } else {
            val suggestedKeys = combinedSuggestedEventsTasks
                .mapNotNull { (it as? AgendaSuggestedEventOrTask.EventItem)?.let { e -> "${e.ranked.item.calendarId}:${e.ranked.item.eventId}" } }
                .toHashSet()
            baseEvents.filter { "${it.calendarId}:${it.eventId}" !in suggestedKeys }.map { AgendaRankedItem(it) }
        }
    }
    val regularTaskItems = remember(trimmedEventTaskQuery, baseTasks, combinedSuggestedEventsTasks, orderedTasks) {
        if (trimmedEventTaskQuery.isNotEmpty()) {
            orderedTasks.regular
        } else {
            val suggestedKeys = combinedSuggestedEventsTasks
                .mapNotNull { (it as? AgendaSuggestedEventOrTask.TaskItem)?.let { t -> t.ranked.item.uuid } }
                .toHashSet()
            baseTasks.filter { it.uuid !in suggestedKeys }.map { AgendaRankedItem(it) }
        }
    }

    val launchLocalFilePicker: () -> Unit = {
        scope.launch {
            val picked = onPickLocalFile()
            if (picked != null) {
                pendingAttachment = picked
                val baseName = picked.name.substringBeforeLast('.', picked.name)
                if (newAttachmentNoteTitle.isBlank()) {
                    newAttachmentNoteTitle = baseName
                }
                if (notes.isEmpty() && allowImportToNewNote) {
                    attachmentToNewNote = true
                }
            }
        }
    }

    val isCreatingNoteConfirm = activeTab == AgendaPickerTab.Notes && allowCreate && creatingNewNote
    val isImportingAttachmentConfirm = activeTab == AgendaPickerTab.Attachments && onImportAttachment != null && pendingAttachment != null
    val confirmRes = when {
        isCreatingNoteConfirm -> Res.string.agenda_note_picker_create_confirm
        isImportingAttachmentConfirm -> Res.string.agenda_note_picker_add_attachment_confirm
        else -> null
    }
    val confirmEnabled = when {
        isCreatingNoteConfirm -> selectedDestination != null
        isImportingAttachmentConfirm -> if (attachmentToNewNote) selectedDestination != null else selectedHostNote != null
        else -> true
    }

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = when {
            allowEventsTasks -> Res.string.agenda_link_picker_title
            allowAttachments -> Res.string.agenda_note_or_attachment_picker_title
            else -> Res.string.agenda_note_picker_title
        },
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = confirmRes,
        isConfirmEnabled = confirmEnabled,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        maxWidth = 440.dp,
        onConfirmation = {
            when {
                isCreatingNoteConfirm -> {
                    selectedDestination?.let { dest -> onCreateNewNote?.invoke(newTitle.trim(), dest) }
                }
                isImportingAttachmentConfirm -> {
                    val file = pendingAttachment ?: return@NoteeDialogBox
                    val target: AgendaAttachmentImportTarget? = if (attachmentToNewNote) {
                        selectedDestination?.let { dest ->
                            AgendaAttachmentImportTarget.NewNote(
                                title = newAttachmentNoteTitle.trim(),
                                destination = dest,
                            )
                        }
                    } else {
                        selectedHostNote?.let { host ->
                            AgendaAttachmentImportTarget.ExistingNote(host)
                        }
                    }
                    if (target != null) {
                        onImportAttachment?.invoke(file, target)
                    }
                }
                else -> onDismiss()
            }
        },
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val activeTabQueryEmpty = when (activeTab) {
                    AgendaPickerTab.Notes -> trimmedQuery.isEmpty()
                    AgendaPickerTab.Attachments -> trimmedAttachmentQuery.isEmpty()
                    AgendaPickerTab.EventsTasks -> trimmedEventTaskQuery.isEmpty()
                }
                val showCrossTabSuggestedStrip = (allowAttachments || allowEventsTasks) &&
                    activeTabQueryEmpty &&
                    !creatingNewNote &&
                    pendingAttachment == null &&
                    crossTabSuggestions.isNotEmpty()
                if (showCrossTabSuggestedStrip) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AgendaPickerSuggestedHeader(
                            modifier = Modifier.testTag("agenda_picker_cross_tab_suggested_header"),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            crossTabSuggestions.forEach { suggestion ->
                                when (suggestion) {
                                    is AgendaCrossTabSuggestion.Note -> {
                                        val note = noteByUuid[suggestion.noteUuid] ?: return@forEach
                                        AgendaPickerCrossTabSuggestionChip(
                                            label = note.title,
                                            icon = ActionbarIconPack.FileDescription,
                                            iconTint = Notee.colors.accent,
                                            onClick = { onPick(note) },
                                            modifier = Modifier.testTag("agenda_picker_quick_note_${note.noteUuid}"),
                                        )
                                    }
                                    is AgendaCrossTabSuggestion.Attachment -> {
                                        val att = attachmentByStoredName[suggestion.storedName] ?: return@forEach
                                        AgendaPickerCrossTabSuggestionChip(
                                            label = att.displayName,
                                            icon = agendaAttachmentIcon(att.extension),
                                            iconTint = Notee.colors.accent,
                                            onClick = { onPickAttachment?.invoke(att) },
                                            modifier = Modifier.testTag("agenda_picker_quick_att_${att.storedName}"),
                                        )
                                    }
                                    is AgendaCrossTabSuggestion.Event -> {
                                        val ev = eventByKey[suggestion.eventKey] ?: return@forEach
                                        val evColor = parseHexColorOrNull(ev.colorHex) ?: Notee.colors.accent
                                        AgendaPickerCrossTabSuggestionChip(
                                            label = ev.title,
                                            icon = AgendaIconCalendar,
                                            iconTint = evColor,
                                            onClick = { onPickEvent?.invoke(ev) },
                                            modifier = Modifier.testTag("agenda_picker_quick_ev_${ev.eventId}"),
                                        )
                                    }
                                    is AgendaCrossTabSuggestion.Task -> {
                                        val t = taskByUuid[suggestion.taskUuid] ?: return@forEach
                                        AgendaPickerCrossTabSuggestionChip(
                                            label = t.title,
                                            icon = AgendaIconTaskLink,
                                            iconTint = if (t.done) Notee.colors.textMuted else Notee.colors.accent,
                                            onClick = { onPickTask?.invoke(t) },
                                            modifier = Modifier.testTag("agenda_picker_quick_task_${t.uuid}"),
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = Notee.colors.border.copy(alpha = 0.5f))
                    }
                }
                if (allowAttachments || allowEventsTasks) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.insetBg)
                            .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(8.dp))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        SegmentedTabPill(
                            label = stringResource(Res.string.agenda_note_picker_tab_notes),
                            selected = activeTab == AgendaPickerTab.Notes,
                            onClick = {
                                activeTab = AgendaPickerTab.Notes
                                pendingAttachment = null
                            },
                            modifier = Modifier.weight(1f).testTag("agenda_picker_tab_notes"),
                        )
                        if (allowAttachments) {
                            SegmentedTabPill(
                                label = stringResource(Res.string.agenda_note_picker_tab_attachments),
                                selected = activeTab == AgendaPickerTab.Attachments,
                                onClick = {
                                    activeTab = AgendaPickerTab.Attachments
                                    creatingNewNote = false
                                },
                                modifier = Modifier.weight(1f).testTag("agenda_picker_tab_attachments"),
                            )
                        }
                        if (allowEventsTasks) {
                            SegmentedTabPill(
                                label = stringResource(Res.string.agenda_note_picker_tab_events_tasks),
                                selected = activeTab == AgendaPickerTab.EventsTasks,
                                onClick = {
                                    activeTab = AgendaPickerTab.EventsTasks
                                    creatingNewNote = false
                                    pendingAttachment = null
                                },
                                modifier = Modifier.weight(1f).testTag("agenda_picker_tab_events_tasks"),
                            )
                        }
                    }
                }

                when (activeTab) {
                    AgendaPickerTab.Notes -> {
                        if (!creatingNewNote || !allowCreate) {
                            AgendaPickerSearchField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = stringResource(Res.string.agenda_note_picker_search_existing),
                            )
                            if (allowCreate) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Notee.colors.accent.copy(alpha = 0.11f))
                                        .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.40f), RoundedCornerShape(8.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .testTag("agenda_picker_inline_new_note")
                                        .clickable {
                                            if (newTitle.isBlank() && trimmedQuery.isNotEmpty()) {
                                                newTitle = trimmedQuery
                                            }
                                            creatingNewNote = true
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = ActionbarIconPack.Plus,
                                        contentDescription = null,
                                        tint = Notee.colors.accent,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = if (trimmedQuery.isNotEmpty()) {
                                            stringResource(Res.string.agenda_note_picker_switch_to_create, trimmedQuery)
                                        } else {
                                            stringResource(Res.string.agenda_note_picker_create_new)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Notee.colors.accent,
                                        ),
                                    )
                                }
                            }
                            if (orderedNotes.suggested.isEmpty() && orderedNotes.regular.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.agenda_note_picker_empty),
                                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (orderedNotes.suggested.isNotEmpty()) {
                                        item(key = "section_suggested_notes") {
                                            AgendaPickerSuggestedHeader(
                                                modifier = Modifier.testTag("agenda_picker_suggested_notes_header"),
                                            )
                                        }
                                        items(orderedNotes.suggested, key = { it.item.noteUuid }) { ranked ->
                                            val note = ranked.item
                                            val noteSpace = spaceById[note.spaceId]
                                            AgendaPickerNoteRow(
                                                title = note.title,
                                                spaceName = noteSpace?.name,
                                                spaceColor = noteSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                                showSpaceBadge = spaces.size >= 2,
                                                selected = false,
                                                highlighted = true,
                                                onClick = { onPick(note) },
                                                modifier = Modifier.testTag("agenda_picker_note_${note.noteUuid}"),
                                            )
                                        }
                                        if (orderedNotes.regular.isNotEmpty()) {
                                            item(key = "divider_suggested_notes") {
                                                HorizontalDivider(
                                                    color = Notee.colors.border.copy(alpha = 0.5f),
                                                    modifier = Modifier.padding(vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    items(orderedNotes.regular, key = { it.item.noteUuid }) { ranked ->
                                        val note = ranked.item
                                        val noteSpace = spaceById[note.spaceId]
                                        AgendaPickerNoteRow(
                                            title = note.title,
                                            spaceName = noteSpace?.name,
                                            spaceColor = noteSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                            showSpaceBadge = spaces.size >= 2,
                                            selected = false,
                                            semanticBadgeModality = if (ranked.isSemanticMatch) ranked.semanticModality ?: SemanticModality.TEXT else null,
                                            onClick = { onPick(note) },
                                            modifier = Modifier.testTag("agenda_picker_note_${note.noteUuid}"),
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Notee.colors.insetBg)
                                        .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(6.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .testTag("agenda_picker_create_note_back")
                                        .clickable { creatingNewNote = false }
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = null,
                                        tint = Notee.colors.textMuted,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = stringResource(Res.string.agenda_note_picker_back),
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                                    )
                                }
                                Text(
                                    text = stringResource(Res.string.agenda_note_picker_tab_new),
                                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                                )
                            }
                            AgendaNoteCreationForm(
                                title = newTitle,
                                onTitleChange = { newTitle = it },
                                spaces = spaces,
                                selectedSpaceId = selectedSpaceId,
                                onSelectSpaceId = { selectedSpaceId = it },
                                spaceDestinations = spaceDestinations,
                                selectedDestination = selectedDestination,
                                onSelectDestination = { selectedDestination = it },
                                defaultAccent = defaultAccent,
                                destinationsMaxHeight = 175.dp,
                            )
                        }
                    }
                    AgendaPickerTab.Attachments -> {
                        val chosenFile = pendingAttachment
                        if (chosenFile == null) {
                            AgendaPickerSearchField(
                                value = attachmentQuery,
                                onValueChange = { attachmentQuery = it },
                                placeholder = stringResource(Res.string.agenda_note_picker_search_attachments),
                                modifier = Modifier.testTag("agenda_picker_search_attachments"),
                            )
                            if (onImportAttachment != null && (notes.isNotEmpty() || allowImportToNewNote)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Notee.colors.accent.copy(alpha = 0.11f))
                                        .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.40f), RoundedCornerShape(8.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .testTag("agenda_picker_add_attachment")
                                        .clickable(onClick = launchLocalFilePicker)
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = ToolbarIconPack.Paperclip,
                                        contentDescription = null,
                                        tint = Notee.colors.accent,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = stringResource(Res.string.agenda_note_picker_add_attachment),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Notee.colors.accent,
                                        ),
                                    )
                                }
                            }
                            if (orderedAttachments.suggested.isEmpty() && orderedAttachments.regular.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.agenda_note_picker_attachments_empty),
                                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (orderedAttachments.suggested.isNotEmpty()) {
                                        item(key = "section_suggested_attachments") {
                                            AgendaPickerSuggestedHeader(
                                                modifier = Modifier.testTag("agenda_picker_suggested_attachments_header"),
                                            )
                                        }
                                        items(orderedAttachments.suggested, key = { it.item.storedName }) { ranked ->
                                            val att = ranked.item
                                            val attSpace = spaceById[att.spaceId]
                                            AgendaPickerAttachmentRow(
                                                attachment = att,
                                                spaceName = attSpace?.name,
                                                spaceColor = attSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                                showSpaceBadge = spaces.size >= 2,
                                                highlighted = true,
                                                semanticBadgeModality = ranked.semanticModality,
                                                onClick = { onPickAttachment?.invoke(att) },
                                                modifier = Modifier.testTag("agenda_picker_attachment_${att.storedName}"),
                                            )
                                        }
                                        if (orderedAttachments.regular.isNotEmpty()) {
                                            item(key = "divider_suggested_attachments") {
                                                HorizontalDivider(
                                                    color = Notee.colors.border.copy(alpha = 0.5f),
                                                    modifier = Modifier.padding(vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    items(orderedAttachments.regular, key = { it.item.storedName }) { ranked ->
                                        val att = ranked.item
                                        val attSpace = spaceById[att.spaceId]
                                        AgendaPickerAttachmentRow(
                                            attachment = att,
                                            spaceName = attSpace?.name,
                                            spaceColor = attSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                            showSpaceBadge = spaces.size >= 2,
                                            semanticBadgeModality = if (ranked.isSemanticMatch) ranked.semanticModality ?: SemanticModality.TEXT else null,
                                            onClick = { onPickAttachment?.invoke(att) },
                                            modifier = Modifier.testTag("agenda_picker_attachment_${att.storedName}"),
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Notee.colors.insetBg)
                                        .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(6.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .testTag("agenda_picker_import_att_back")
                                        .clickable { pendingAttachment = null }
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = null,
                                        tint = Notee.colors.textMuted,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = stringResource(Res.string.agenda_note_picker_back),
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Notee.colors.accent.copy(alpha = 0.10f))
                                        .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = agendaAttachmentIcon(chosenFile.extension),
                                        contentDescription = null,
                                        tint = Notee.colors.accent,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = chosenFile.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                                    )
                                }
                                Text(
                                    text = stringResource(Res.string.agenda_note_picker_change_file),
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .testTag("agenda_picker_change_file")
                                        .clickable(onClick = launchLocalFilePicker)
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }

                            Text(
                                text = stringResource(Res.string.agenda_note_picker_attachment_target_label),
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                            )

                            if (notes.isNotEmpty() && allowImportToNewNote) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Notee.colors.insetBg)
                                        .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(8.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    SegmentedTabPill(
                                        label = stringResource(Res.string.agenda_note_picker_tab_existing),
                                        selected = !attachmentToNewNote,
                                        onClick = { attachmentToNewNote = false },
                                        modifier = Modifier.weight(1f).testTag("agenda_picker_att_target_existing"),
                                    )
                                    SegmentedTabPill(
                                        label = stringResource(Res.string.agenda_note_picker_tab_new),
                                        selected = attachmentToNewNote,
                                        onClick = { attachmentToNewNote = true },
                                        modifier = Modifier.weight(1f).testTag("agenda_picker_att_target_new"),
                                    )
                                }
                            }

                            if (!attachmentToNewNote && notes.isNotEmpty()) {
                                AgendaPickerSearchField(
                                    value = targetNoteQuery,
                                    onValueChange = { targetNoteQuery = it },
                                    placeholder = stringResource(Res.string.agenda_note_picker_search_existing),
                                )
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (orderedTargetNotes.suggested.isNotEmpty()) {
                                        item(key = "section_suggested_target_notes") {
                                            AgendaPickerSuggestedHeader(
                                                modifier = Modifier.testTag("agenda_picker_suggested_target_notes_header"),
                                            )
                                        }
                                        items(orderedTargetNotes.suggested, key = { it.item.noteUuid }) { ranked ->
                                            val note = ranked.item
                                            val noteSpace = spaceById[note.spaceId]
                                            AgendaPickerNoteRow(
                                                title = note.title,
                                                spaceName = noteSpace?.name,
                                                spaceColor = noteSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                                showSpaceBadge = spaces.size >= 2,
                                                selected = note.noteUuid == selectedHostNoteUuid,
                                                highlighted = true,
                                                onClick = { selectedHostNoteUuid = note.noteUuid },
                                                modifier = Modifier.testTag("agenda_picker_att_host_${note.noteUuid}"),
                                            )
                                        }
                                        if (orderedTargetNotes.regular.isNotEmpty()) {
                                            item(key = "divider_suggested_target_notes") {
                                                HorizontalDivider(
                                                    color = Notee.colors.border.copy(alpha = 0.5f),
                                                    modifier = Modifier.padding(vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    items(orderedTargetNotes.regular, key = { it.item.noteUuid }) { ranked ->
                                        val note = ranked.item
                                        val noteSpace = spaceById[note.spaceId]
                                        AgendaPickerNoteRow(
                                            title = note.title,
                                            spaceName = noteSpace?.name,
                                            spaceColor = noteSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                            showSpaceBadge = spaces.size >= 2,
                                            selected = note.noteUuid == selectedHostNoteUuid,
                                            semanticBadgeModality = if (ranked.isSemanticMatch) ranked.semanticModality ?: SemanticModality.TEXT else null,
                                            onClick = { selectedHostNoteUuid = note.noteUuid },
                                            modifier = Modifier.testTag("agenda_picker_att_host_${note.noteUuid}"),
                                        )
                                    }
                                }
                            } else if (allowImportToNewNote) {
                                AgendaNoteCreationForm(
                                    title = newAttachmentNoteTitle,
                                    onTitleChange = { newAttachmentNoteTitle = it },
                                    spaces = spaces,
                                    selectedSpaceId = selectedSpaceId,
                                    onSelectSpaceId = { selectedSpaceId = it },
                                    spaceDestinations = spaceDestinations,
                                    selectedDestination = selectedDestination,
                                    onSelectDestination = { selectedDestination = it },
                                    defaultAccent = defaultAccent,
                                    destinationsMaxHeight = 150.dp,
                                )
                            }
                        }
                    }
                    AgendaPickerTab.EventsTasks -> {
                        AgendaPickerSearchField(
                            value = eventTaskQuery,
                            onValueChange = { eventTaskQuery = it },
                            placeholder = stringResource(Res.string.agenda_note_picker_search_events_tasks),
                            modifier = Modifier.testTag("agenda_picker_search_events_tasks"),
                        )
                        if (onCreateEvent != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Notee.colors.accent.copy(alpha = 0.11f))
                                    .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.40f), RoundedCornerShape(8.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .testTag("agenda_picker_create_event")
                                    .clickable { onCreateEvent(trimmedEventTaskQuery) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = AgendaIconCalendar,
                                    contentDescription = null,
                                    tint = Notee.colors.accent,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.agenda_note_picker_create_event),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Notee.colors.accent,
                                    ),
                                )
                            }
                        }
                        if (combinedSuggestedEventsTasks.isEmpty() && regularEventItems.isEmpty() && regularTaskItems.isEmpty()) {
                            Text(
                                text = stringResource(Res.string.agenda_note_picker_events_tasks_empty),
                                style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (combinedSuggestedEventsTasks.isNotEmpty()) {
                                    item(key = "section_suggested_events_tasks") {
                                        AgendaPickerSuggestedHeader(
                                            modifier = Modifier.testTag("agenda_picker_suggested_events_tasks_header"),
                                        )
                                    }
                                    items(
                                        items = combinedSuggestedEventsTasks,
                                        key = { entry ->
                                            when (entry) {
                                                is AgendaSuggestedEventOrTask.EventItem -> "ev:${entry.ranked.item.calendarId}:${entry.ranked.item.eventId}"
                                                is AgendaSuggestedEventOrTask.TaskItem -> "task:${entry.ranked.item.uuid}"
                                            }
                                        },
                                    ) { entry ->
                                        when (entry) {
                                            is AgendaSuggestedEventOrTask.EventItem -> {
                                                val ev = entry.ranked.item
                                                val evSpace = spaceById[ev.spaceId]
                                                AgendaPickerEventRow(
                                                    event = ev,
                                                    spaceName = evSpace?.name,
                                                    spaceColor = evSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                                    showSpaceBadge = spaces.size >= 2,
                                                    highlighted = true,
                                                    onClick = { onPickEvent?.invoke(ev) },
                                                    modifier = Modifier.testTag("agenda_picker_event_${ev.eventId}"),
                                                )
                                            }
                                            is AgendaSuggestedEventOrTask.TaskItem -> {
                                                val t = entry.ranked.item
                                                val taskSpace = spaceById[t.spaceId]
                                                AgendaPickerTaskRow(
                                                    task = t,
                                                    spaceName = taskSpace?.name,
                                                    spaceColor = taskSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                                    showSpaceBadge = spaces.size >= 2,
                                                    highlighted = true,
                                                    onClick = { onPickTask?.invoke(t) },
                                                    modifier = Modifier.testTag("agenda_picker_task_${t.uuid}"),
                                                )
                                            }
                                        }
                                    }
                                    if (regularEventItems.isNotEmpty() || regularTaskItems.isNotEmpty()) {
                                        item(key = "divider_suggested_events_tasks") {
                                            HorizontalDivider(
                                                color = Notee.colors.border.copy(alpha = 0.5f),
                                                modifier = Modifier.padding(vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                if (regularEventItems.isNotEmpty()) {
                                    item(key = "section_events") {
                                        Text(
                                            text = stringResource(Res.string.agenda_note_picker_events_section),
                                            style = NoteeStyle().copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Notee.colors.textMuted,
                                            ),
                                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                                        )
                                    }
                                    items(regularEventItems, key = { "ev:${it.item.calendarId}:${it.item.eventId}" }) { ranked ->
                                        val ev = ranked.item
                                        val evSpace = spaceById[ev.spaceId]
                                        AgendaPickerEventRow(
                                            event = ev,
                                            spaceName = evSpace?.name,
                                            spaceColor = evSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                            showSpaceBadge = spaces.size >= 2,
                                            semanticBadgeModality = if (ranked.isSemanticMatch) ranked.semanticModality ?: SemanticModality.TEXT else null,
                                            onClick = { onPickEvent?.invoke(ev) },
                                            modifier = Modifier.testTag("agenda_picker_event_${ev.eventId}"),
                                        )
                                    }
                                }
                                if (regularTaskItems.isNotEmpty()) {
                                    item(key = "section_tasks") {
                                        Text(
                                            text = stringResource(Res.string.agenda_note_picker_tasks_section),
                                            style = NoteeStyle().copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Notee.colors.textMuted,
                                            ),
                                            modifier = Modifier.padding(top = if (regularEventItems.isNotEmpty()) 6.dp else 2.dp, bottom = 2.dp),
                                        )
                                    }
                                    items(regularTaskItems, key = { "task:${it.item.uuid}" }) { ranked ->
                                        val t = ranked.item
                                        val taskSpace = spaceById[t.spaceId]
                                        AgendaPickerTaskRow(
                                            task = t,
                                            spaceName = taskSpace?.name,
                                            spaceColor = taskSpace?.let { accentColorOf(it.accentColor ?: defaultAccent) },
                                            showSpaceBadge = spaces.size >= 2,
                                            semanticBadgeModality = if (ranked.isSemanticMatch) ranked.semanticModality ?: SemanticModality.TEXT else null,
                                            onClick = { onPickTask?.invoke(t) },
                                            modifier = Modifier.testTag("agenda_picker_task_${t.uuid}"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun AgendaPickerSuggestedHeader(
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(Res.string.agenda_picker_suggested_section),
        style = NoteeStyle().copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Notee.colors.accent,
        ),
        modifier = modifier.padding(top = 2.dp, bottom = 2.dp),
    )
}

@Composable
private fun AgendaPickerCrossTabSuggestionChip(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.accent.copy(alpha = 0.08f))
            .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.text,
            ),
            modifier = Modifier.widthIn(max = 175.dp),
        )
    }
}

@Composable
private fun AgendaPickerSemanticBadge(
    modality: SemanticModality?,
    modifier: Modifier = Modifier,
) {
    val badgeRes = when (modality) {
        SemanticModality.IMAGE, SemanticModality.VIDEO -> Res.string.semantic_badge_visual
        SemanticModality.AUDIO -> Res.string.semantic_badge_audio
        else -> Res.string.semantic_badge_text
    }
    Box(
        modifier = modifier
            .background(Notee.colors.accent.copy(alpha = 0.13f), RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = stringResource(badgeRes),
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.accent,
            ),
        )
    }
}

@Composable
private fun AgendaPickerSpaceChip(
    spaceName: String?,
    spaceColor: Color?,
    showSpaceBadge: Boolean,
) {
    if (!showSpaceBadge || spaceName == null || spaceColor == null) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Notee.colors.cardBg)
            .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(spaceColor),
        )
        Text(
            text = spaceName,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
        )
    }
}

@Composable
private fun AgendaPickerNoteRow(
    title: String,
    spaceName: String?,
    spaceColor: Color?,
    showSpaceBadge: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    semanticBadgeModality: SemanticModality? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Notee.colors.accent.copy(alpha = 0.12f) else Notee.colors.insetBg)
            .then(
                when {
                    selected -> Modifier.border(1.dp, Notee.colors.accent, RoundedCornerShape(8.dp))
                    highlighted -> Modifier.border(0.75.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                    else -> Modifier
                }
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = Notee.colors.text,
            ),
        )
        if (semanticBadgeModality != null) {
            AgendaPickerSemanticBadge(modality = semanticBadgeModality)
        }
        AgendaPickerSpaceChip(
            spaceName = spaceName,
            spaceColor = spaceColor,
            showSpaceBadge = showSpaceBadge,
        )
    }
}

@Composable
private fun AgendaPickerAttachmentRow(
    attachment: AgendaLinkableAttachment,
    spaceName: String?,
    spaceColor: Color?,
    showSpaceBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    semanticBadgeModality: SemanticModality? = null,
) {
    val hostLabel = attachment.hostNotes.joinToString(" · ") { it.title }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .then(
                if (highlighted) Modifier.border(0.75.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                else Modifier
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = agendaAttachmentIcon(attachment.extension),
            contentDescription = null,
            tint = Notee.colors.accent,
            modifier = Modifier.size(16.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = attachment.displayName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.text,
                ),
            )
            if (hostLabel.isNotEmpty()) {
                Text(
                    text = hostLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        color = Notee.colors.textMuted,
                    ),
                )
            }
        }
        if (semanticBadgeModality != null) {
            AgendaPickerSemanticBadge(modality = semanticBadgeModality)
        }
        if (attachment.extension.isNotBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Notee.colors.cardBg)
                    .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = attachment.extension.uppercase(),
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.textMuted,
                    ),
                )
            }
        }
        AgendaPickerSpaceChip(
            spaceName = spaceName,
            spaceColor = spaceColor,
            showSpaceBadge = showSpaceBadge,
        )
    }
}

@Composable
private fun AgendaPickerEventRow(
    event: AgendaLinkableEvent,
    spaceName: String?,
    spaceColor: Color?,
    showSpaceBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    semanticBadgeModality: SemanticModality? = null,
) {
    val evColor = parseHexColorOrNull(event.colorHex) ?: Notee.colors.accent
    val evMeta = formatAgendaEventShortMeta(
        dateIso = event.dateIso,
        startEpochMs = event.startEpochMs,
        endEpochMs = event.endEpochMs,
        allDay = event.allDay,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .then(
                if (highlighted) Modifier.border(0.75.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                else Modifier
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(evColor),
        )
        Icon(
            imageVector = AgendaIconCalendar,
            contentDescription = null,
            tint = evColor,
            modifier = Modifier.size(14.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = event.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.text,
                ),
            )
            Text(
                text = evMeta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    color = Notee.colors.textMuted,
                ),
            )
        }
        if (semanticBadgeModality != null) {
            AgendaPickerSemanticBadge(modality = semanticBadgeModality)
        }
        AgendaPickerSpaceChip(
            spaceName = spaceName,
            spaceColor = spaceColor,
            showSpaceBadge = showSpaceBadge,
        )
    }
}

@Composable
private fun AgendaPickerTaskRow(
    task: AgendaLinkableTask,
    spaceName: String?,
    spaceColor: Color?,
    showSpaceBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    semanticBadgeModality: SemanticModality? = null,
) {
    val statusLabel = when (AgendaBoardStatus.fromWire(task.boardStatus)) {
        AgendaBoardStatus.TODO -> stringResource(Res.string.agenda_board_col_todo)
        AgendaBoardStatus.WAITING -> stringResource(Res.string.agenda_board_col_waiting)
        AgendaBoardStatus.DONE -> stringResource(Res.string.agenda_board_col_done)
        null -> null
    }
    val taskDate = task.dueDateIso ?: task.dateIso
    val subtitle = listOfNotNull(statusLabel, taskDate).joinToString(" · ")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .then(
                if (highlighted) Modifier.border(0.75.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                else Modifier
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = AgendaIconTaskLink,
            contentDescription = null,
            tint = if (task.done) Notee.colors.textMuted else Notee.colors.accent,
            modifier = Modifier.size(14.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = task.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (task.done) Notee.colors.textMuted else Notee.colors.text,
                ),
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                )
            }
        }
        if (semanticBadgeModality != null) {
            AgendaPickerSemanticBadge(modality = semanticBadgeModality)
        }
        AgendaPickerSpaceChip(
            spaceName = spaceName,
            spaceColor = spaceColor,
            showSpaceBadge = showSpaceBadge,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaNoteCreationForm(
    title: String,
    onTitleChange: (String) -> Unit,
    spaces: List<SpaceEntity>,
    selectedSpaceId: Long,
    onSelectSpaceId: (Long) -> Unit,
    spaceDestinations: List<AgendaNoteDestination>,
    selectedDestination: AgendaNoteDestination?,
    onSelectDestination: (AgendaNoteDestination) -> Unit,
    defaultAccent: AccentColor,
    destinationsMaxHeight: androidx.compose.ui.unit.Dp,
) {
    NoteeDialogTextField(
        value = title,
        onValueChange = onTitleChange,
        label = stringResource(Res.string.agenda_note_picker_new_title_label),
        placeholder = stringResource(Res.string.agenda_note_picker_new_title_hint),
        singleLine = true,
        modifier = Modifier.testTag("agenda_picker_new_note_title"),
    )
    if (spaces.size >= 2) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(Res.string.agenda_note_picker_space_label),
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                spaces.forEach { space ->
                    val selected = space.id == selectedSpaceId
                    val dotColor = accentColorOf(space.accentColor ?: defaultAccent)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg)
                            .border(
                                width = if (selected) 1.dp else 0.5.dp,
                                color = if (selected) Notee.colors.accent else Notee.colors.cardBorder,
                                shape = RoundedCornerShape(7.dp),
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectSpaceId(space.id) }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                        Text(
                            text = space.name,
                            maxLines = 1,
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) Notee.colors.accent else Notee.colors.text,
                            ),
                        )
                    }
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(Res.string.agenda_note_picker_location_label),
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = destinationsMaxHeight),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(spaceDestinations) { dest ->
                val isSelected = selectedDestination == dest
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                isSelected -> Notee.colors.accent.copy(alpha = 0.12f)
                                else -> Notee.colors.insetBg
                            },
                        )
                        .border(
                            width = if (isSelected) 1.dp else 0.5.dp,
                            color = if (isSelected) Notee.colors.accent else Notee.colors.cardBorder,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onSelectDestination(dest) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (dest) {
                        is AgendaNoteDestination.ExistingPlace -> {
                            val icon = when (dest.place) {
                                is NotePlace.Folder -> ActionbarIconPack.Folder
                                is NotePlace.Container -> ActionbarIconPack.Box
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) Notee.colors.accent else Notee.colors.textMuted,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = dest.parentContainerName?.let { "$it / ${dest.label}" } ?: dest.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                    color = Notee.colors.text,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        is AgendaNoteDestination.CreateAgendaFolder -> {
                            Icon(
                                imageVector = ActionbarIconPack.Folder,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(Res.string.agenda_note_picker_create_agenda_folder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = Notee.colors.accent,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 3.dp, vertical = 2.dp),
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
                    NoteeDialogTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = stringResource(Res.string.agenda_magnet_name_label),
                        placeholder = stringResource(Res.string.agenda_magnet_name_label),
                        singleLine = true,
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

private fun normalizeAgendaSearchText(raw: String): String = buildString(raw.length) {
    for (ch in raw.lowercase()) {
        append(
            when (ch) {
                'á', 'à', 'â', 'ä', 'ã', 'å' -> 'a'
                'é', 'è', 'ê', 'ë' -> 'e'
                'í', 'ì', 'î', 'ï' -> 'i'
                'ó', 'ò', 'ô', 'ö', 'õ' -> 'o'
                'ú', 'ù', 'û', 'ü' -> 'u'
                'ç' -> 'c'
                'ñ' -> 'n'
                'ý', 'ÿ' -> 'y'
                else -> ch
            }
        )
    }
}

private fun parseHourMinute(raw: String, defaultHour: Int, defaultMin: Int): Pair<Int, Int> {
    val clean = raw.trim().replace('h', ':').replace('H', ':')
    val parts = clean.split(':')
    val h = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: defaultHour
    val m = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: defaultMin
    return h to m
}
