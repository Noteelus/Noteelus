package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaMobileMode
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.accentColorOf
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_a11y_next_week
import noteelus.composeapp.generated.resources.agenda_a11y_prev_week
import noteelus.composeapp.generated.resources.agenda_add_note_short
import noteelus.composeapp.generated.resources.agenda_day_notes_empty
import noteelus.composeapp.generated.resources.agenda_day_notes_title
import noteelus.composeapp.generated.resources.agenda_day_summary_events
import noteelus.composeapp.generated.resources.agenda_day_summary_magnets
import noteelus.composeapp.generated.resources.agenda_day_summary_tasks
import noteelus.composeapp.generated.resources.agenda_day_tasks_title
import noteelus.composeapp.generated.resources.agenda_day_zone_subtask_singular
import noteelus.composeapp.generated.resources.agenda_day_zone_subtasks_plural
import noteelus.composeapp.generated.resources.agenda_google_calendar_none
import noteelus.composeapp.generated.resources.agenda_google_calendar_title
import noteelus.composeapp.generated.resources.agenda_google_tasks_reconnect_pill
import noteelus.composeapp.generated.resources.agenda_magnet_new_pill
import noteelus.composeapp.generated.resources.agenda_magnet_note_label
import noteelus.composeapp.generated.resources.agenda_magnets_day_title
import noteelus.composeapp.generated.resources.agenda_magnets_empty_day
import noteelus.composeapp.generated.resources.agenda_magnets_manage
import noteelus.composeapp.generated.resources.agenda_magnets_tray_prompt
import noteelus.composeapp.generated.resources.agenda_menu_detach_day_note
import noteelus.composeapp.generated.resources.agenda_mobile_day
import noteelus.composeapp.generated.resources.agenda_mobile_week
import noteelus.composeapp.generated.resources.agenda_new_event_short
import noteelus.composeapp.generated.resources.agenda_week_days_overview
import noteelus.composeapp.generated.resources.agenda_week_short
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaMobileContent(
    snapshot: AgendaWeekSnapshot,
    today: AgendaDate,
    selectedDateIso: String,
    mobileMode: AgendaMobileMode,
    onMobileModeChange: (AgendaMobileMode) -> Unit,
    spaces: List<SpaceEntity>,
    activeSpace: SpaceEntity?,
    defaultAccent: AccentColor,
    callbacks: AgendaUiCallbacks,
    focusTarget: AgendaCalendarFocusTarget? = null,
    tasksNeedsReconnect: Boolean = false,
    nowMillis: Long? = null,
    initialDatePickerOpen: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val effectiveNowMillis = rememberAgendaNowMillis(nowMillis)
    val weekDays = remember(snapshot.weekStart) { snapshot.weekStart.weekDays() }
    val spaceById = remember(spaces) { spaces.associateBy { it.id } }
    val selectedDate = remember(weekDays, selectedDateIso, today) {
        AgendaDate.parse(selectedDateIso)?.takeIf { it in weekDays }
            ?: weekDays.firstOrNull { it == today }
            ?: weekDays.first()
    }
    val selectedIso = selectedDate.toIso()
    var datePickerOpen by remember { mutableStateOf(initialDatePickerOpen) }
    var mobileRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var expandedDayTaskUuids by remember { mutableStateOf(emptySet<String>()) }
    val expandedCardCoordsMap = remember { mutableStateMapOf<String, LayoutCoordinates>() }
    val weekLabel = stringResource(Res.string.agenda_week_short, snapshot.weekStart.weekNumber())
    val monthLabel = monthShortLabel(selectedDate.month).replaceFirstChar { it.uppercase() }
    val monthYearLabel = if (selectedDate.year != today.year) {
        "$monthLabel ${selectedDate.year}"
    } else {
        monthLabel
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Notee.colors.windowBg)
            .onGloballyPositioned { mobileRootCoords = it }
            .collapseExpandedOnOutsideClick(
                containerCoordsProvider = { mobileRootCoords },
                expandedCoordsMap = expandedCardCoordsMap,
                captureExpandedAtDown = { expandedDayTaskUuids.takeIf { it.isNotEmpty() } },
                onCollapseAtRelease = { atDown -> expandedDayTaskUuids = expandedDayTaskUuids - atDown },
            ),
    ) {
        // Mobile Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                // Fixed-position week stepper matching Desktop
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(10.dp)),
                ) {
                    NoteeIconButton(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        onClick = { callbacks.onShiftWeek(-1) },
                        tooltip = Res.string.agenda_a11y_prev_week,
                        size = 34.dp,
                        iconSize = 20.dp,
                    )
                    Box(Modifier.width(0.5.dp).height(16.dp).background(Notee.colors.cardBorder))
                    NoteeIconButton(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        onClick = { callbacks.onShiftWeek(1) },
                        tooltip = Res.string.agenda_a11y_next_week,
                        size = 34.dp,
                        iconSize = 20.dp,
                    )
                }

                // Clickable week / month trigger opening the full calendar navigator
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (datePickerOpen) Notee.colors.insetBg else Color.Transparent)
                        .clickable { datePickerOpen = true }
                        .padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = weekLabel,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Notee.colors.text,
                        ),
                    )
                    Text(
                        text = "·",
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 13.5.sp,
                            color = Notee.colors.textHint,
                        ),
                    )
                    Text(
                        text = monthYearLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                        style = NoteeStyle().copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.textMuted,
                        ),
                    )
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = if (datePickerOpen) Notee.colors.accent else Notee.colors.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            // Day | Week segmented pill
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Notee.colors.insetBg)
                    .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(10.dp))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SegmentedTabPill(
                    label = stringResource(Res.string.agenda_mobile_day),
                    selected = mobileMode == AgendaMobileMode.Day,
                    onClick = { onMobileModeChange(AgendaMobileMode.Day) },
                    comfortable = true,
                )
                SegmentedTabPill(
                    label = stringResource(Res.string.agenda_mobile_week),
                    selected = mobileMode == AgendaMobileMode.Week,
                    onClick = { onMobileModeChange(AgendaMobileMode.Week) },
                    comfortable = true,
                )
            }
        }

        if (tasksNeedsReconnect) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 6.dp)
                    .height(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Notee.colors.accent.copy(alpha = 0.12f))
                    .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag("agenda_tasks_reconnect_pill")
                    .clickable(onClick = callbacks.onReconnectGoogleTasks)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = stringResource(Res.string.agenda_google_tasks_reconnect_pill),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.accent,
                    ),
                )
            }
        }

        if (mobileMode == AgendaMobileMode.Day) {
            // 7-day strip (swipe horizontally to step weeks)
            val swipeThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
            val currentOnShiftWeek by rememberUpdatedState(callbacks.onShiftWeek)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var totalDragX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDragX = 0f },
                            onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                            onDragEnd = {
                                if (totalDragX <= -swipeThresholdPx) {
                                    currentOnShiftWeek(1)
                                } else if (totalDragX >= swipeThresholdPx) {
                                    currentOnShiftWeek(-1)
                                }
                                totalDragX = 0f
                            },
                            onDragCancel = { totalDragX = 0f },
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                weekDays.forEach { day ->
                    val iso = day.toIso()
                    val isSelected = iso == selectedIso
                    val isToday = day == today
                    val hasEvents = snapshot.eventsByDay[iso].orEmpty().isNotEmpty()
                    val hasMagnets = snapshot.magnetInstancesByDay[iso].orEmpty().isNotEmpty() ||
                        snapshot.dayNotesByDay[iso].orEmpty().isNotEmpty()

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isSelected -> Notee.colors.accent
                                    isToday -> Notee.colors.accent.copy(alpha = 0.12f)
                                    else -> Color.Transparent
                                }
                            )
                            .clickable { callbacks.onSelectDay(iso) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = weekdayShortLabel(day.dayOfWeek).take(1),
                            style = NoteeStyle().copy(
                                fontSize = 12.5.sp,
                                color = if (isSelected) Notee.colors.onAccent.copy(alpha = 0.85f) else Notee.colors.textMuted,
                            ),
                        )
                        Text(
                            text = day.day.toString(),
                            style = NoteeStyle().copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isSelected -> Notee.colors.onAccent
                                    isToday -> Notee.colors.accent
                                    else -> Notee.colors.text
                                },
                            ),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.height(6.dp)) {
                            if (hasEvents) {
                                Box(
                                    Modifier.size(5.dp).clip(CircleShape)
                                        .background(if (isSelected) Notee.colors.onAccent else Notee.colors.accent)
                                )
                            }
                            if (hasMagnets) {
                                Box(
                                    Modifier.size(5.dp).clip(CircleShape)
                                        .background(if (isSelected) Notee.colors.onAccent.copy(alpha = 0.8f) else Color(0xFF74C579))
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = Notee.colors.divider)

            // Scrollable day cards
            val dayEvents = snapshot.eventsByDay[selectedIso].orEmpty()
            val dayTasks = snapshot.dayTasksByDay[selectedIso].orEmpty()
            val dayScheduledSubtasks = snapshot.daySubtasksByDay[selectedIso].orEmpty()
            val dayNotes = snapshot.dayNotesByDay[selectedIso].orEmpty()
            val dayMagnets = snapshot.magnetInstancesByDay[selectedIso].orEmpty()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Card 1: Google Calendar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(Notee.colors.cardBg)
                        .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(13.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.agenda_google_calendar_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                        )
                        Text(
                            text = stringResource(Res.string.agenda_new_event_short),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { callbacks.onOpenNewEvent(selectedIso) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    AgendaDayHourlyTimeline(
                        date = selectedDate,
                        events = dayEvents,
                        isToday = selectedDate == today,
                        compact = false,
                        hourHeight = 54.dp,
                        spaceById = spaceById,
                        defaultAccent = defaultAccent,
                        onEditEvent = callbacks.onEditEvent,
                        onOpenNote = callbacks.onOpenNote,
                        onHourClick = { hour -> callbacks.onOpenNewEventAt(selectedIso, hour) },
                        nowMillis = effectiveNowMillis,
                        focusTarget = focusTarget,
                        comfortable = true,
                    )
                }

                // Card 2: Day Tasks (only shown when scheduled board tasks/subtasks or existing day tasks are on this date)
                if (dayTasks.isNotEmpty() || dayScheduledSubtasks.isNotEmpty()) {
                    val totalTasks = dayTasks.size + dayScheduledSubtasks.size
                    val doneTasks = dayTasks.count { it.task.done } + dayScheduledSubtasks.count { it.subtaskView.subtask.done }
                    val allTasksDone = totalTasks > 0 && doneTasks == totalTasks
                    val zoneBg = if (allTasksDone) {
                        Notee.colors.cardBg
                    } else {
                        Notee.colors.accent.copy(alpha = if (Notee.colors.isDark) 0.08f else 0.065f)
                    }
                    val zoneBorder = if (allTasksDone) {
                        Notee.colors.cardBorder
                    } else {
                        Notee.colors.accent.copy(alpha = if (Notee.colors.isDark) 0.24f else 0.22f)
                    }
                    val headerTint = if (allTasksDone) Notee.colors.textMuted else Notee.colors.accent
                    val countBadge = if (doneTasks == 0) "$totalTasks" else "$doneTasks/$totalTasks"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(zoneBg)
                            .border(1.dp, zoneBorder, RoundedCornerShape(13.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = AgendaIconCheck,
                                    contentDescription = null,
                                    tint = headerTint,
                                    modifier = Modifier.size(14.dp),
                                )
                                val mobileZoneTitleRes = when {
                                    dayTasks.isEmpty() && dayScheduledSubtasks.size == 1 -> Res.string.agenda_day_zone_subtask_singular
                                    dayTasks.isEmpty() -> Res.string.agenda_day_zone_subtasks_plural
                                    else -> Res.string.agenda_day_tasks_title
                                }
                                Text(
                                    text = stringResource(mobileZoneTitleRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = headerTint),
                                )
                            }
                            Text(
                                text = countBadge,
                                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = headerTint.copy(alpha = 0.85f)),
                            )
                        }
                        dayTasks.forEach { tv ->
                            key(tv.task.uuid) {
                                AgendaTaskRow(
                                    taskView = tv,
                                    today = today,
                                    spaceDotColor = null,
                                    onToggleDone = { callbacks.onToggleTaskDone(tv.task.uuid) },
                                    onTogglePriority = { callbacks.onToggleTaskPriority(tv.task.uuid) },
                                    onLinkNote = { callbacks.onLinkNoteToTask(tv.task.uuid) },
                                    onUnlinkNote = { callbacks.onUnlinkNoteFromTask(tv.task.uuid) },
                                    onUnlinkAttachment = { callbacks.onUnlinkAttachmentFromTask(tv.task.uuid) },
                                    onUnlinkEvent = { callbacks.onUnlinkEventFromTask(tv.task.uuid) },
                                    onUnlinkTask = { callbacks.onUnlinkTaskFromTask(tv.task.uuid) },
                                    onDelete = { callbacks.onDeleteTask(tv.task.uuid) },
                                    onOpenNote = { tv.linkedNoteId?.let(callbacks.onOpenNote) },
                                    onOpenNoteId = callbacks.onOpenNote,
                                    onOpenAttachment = callbacks.onOpenAttachment,
                                    onOpenEvent = callbacks.onOpenLinkedEvent,
                                    onEditEvent = callbacks.onEditLinkedEvent,
                                    onOpenTask = callbacks.onOpenLinkedTask,
                                    onEditTask = callbacks.onEditLinkedTask,
                                    onEdit = { callbacks.onEditBoardTask(tv) },
                                    onJumpToDate = callbacks.onJumpToDate,
                                    onFocusSubtaskInCalendar = { subId, subDate ->
                                        callbacks.onFocusTaskInCalendar(tv.task.uuid, subDate.toIso(), subId)
                                    },
                                    isFocused = focusTarget?.dateIso == selectedIso &&
                                        focusTarget.taskUuid == tv.task.uuid &&
                                        focusTarget.subtaskId == null,
                                    focusNonce = focusTarget?.nonce ?: 0L,
                                    onToggleSubtask = { subId -> callbacks.onToggleBoardSubtask(tv.task.uuid, subId) },
                                    onRenameSubtask = { subId, newTitle -> callbacks.onRenameBoardSubtask(tv.task.uuid, subId, newTitle) },
                                    onDeleteSubtask = { subId -> callbacks.onDeleteBoardSubtask(tv.task.uuid, subId) },
                                    onLinkSubtaskNote = { subId -> callbacks.onLinkNoteToSubtask(tv.task.uuid, subId) },
                                    onUnlinkSubtaskNote = { subId -> callbacks.onUnlinkNoteFromSubtask(tv.task.uuid, subId) },
                                    onUnlinkSubtaskAttachment = { subId -> callbacks.onUnlinkAttachmentFromSubtask(tv.task.uuid, subId) },
                                    onUnlinkSubtaskEvent = { subId -> callbacks.onUnlinkEventFromSubtask(tv.task.uuid, subId) },
                                    onUnlinkSubtaskTask = { subId -> callbacks.onUnlinkTaskFromSubtask(tv.task.uuid, subId) },
                                    onClearSubtaskDate = { subId -> callbacks.onSetSubtaskDueDate(tv.task.uuid, subId, null) },
                                    expanded = tv.task.uuid in expandedDayTaskUuids,
                                    onToggleExpanded = {
                                        expandedDayTaskUuids = if (tv.task.uuid in expandedDayTaskUuids) {
                                            expandedDayTaskUuids - tv.task.uuid
                                        } else {
                                            setOf(tv.task.uuid)
                                        }
                                    },
                                    onExpandedCoordinatesKnown = { coords ->
                                        if (coords == null) expandedCardCoordsMap.remove(tv.task.uuid)
                                        else expandedCardCoordsMap[tv.task.uuid] = coords
                                    },
                                    alwaysShowSubtaskActions = true,
                                    comfortable = true,
                                )
                            }
                        }
                        dayScheduledSubtasks.forEach { item ->
                            key("${item.parentTaskUuid}:${item.subtaskView.subtask.id}") {
                                AgendaScheduledSubtaskRow(
                                    item = item,
                                    onToggleDone = { callbacks.onToggleBoardSubtask(item.parentTaskUuid, item.subtaskView.subtask.id) },
                                    onOpenNote = callbacks.onOpenNote,
                                    onOpenAttachment = callbacks.onOpenAttachment,
                                    onOpenEvent = callbacks.onOpenLinkedEvent,
                                    onEditEvent = callbacks.onEditLinkedEvent,
                                    onOpenTask = callbacks.onOpenLinkedTask,
                                    onEditTask = callbacks.onEditLinkedTask,
                                    onRenameSubtask = { newTitle ->
                                        callbacks.onRenameBoardSubtask(item.parentTaskUuid, item.subtaskView.subtask.id, newTitle)
                                    },
                                    onLinkNote = { callbacks.onLinkNoteToSubtask(item.parentTaskUuid, item.subtaskView.subtask.id) },
                                    onUnlinkNote = { callbacks.onUnlinkNoteFromSubtask(item.parentTaskUuid, item.subtaskView.subtask.id) },
                                    onUnlinkAttachment = { callbacks.onUnlinkAttachmentFromSubtask(item.parentTaskUuid, item.subtaskView.subtask.id) },
                                    onUnlinkEvent = { callbacks.onUnlinkEventFromSubtask(item.parentTaskUuid, item.subtaskView.subtask.id) },
                                    onUnlinkTask = { callbacks.onUnlinkTaskFromSubtask(item.parentTaskUuid, item.subtaskView.subtask.id) },
                                    onClearDate = { callbacks.onSetSubtaskDueDate(item.parentTaskUuid, item.subtaskView.subtask.id, null) },
                                    onDeleteSubtask = { callbacks.onDeleteBoardSubtask(item.parentTaskUuid, item.subtaskView.subtask.id) },
                                    isFocused = focusTarget?.dateIso == selectedIso &&
                                        focusTarget.taskUuid == item.parentTaskUuid &&
                                        focusTarget.subtaskId == item.subtaskView.subtask.id,
                                    focusNonce = focusTarget?.nonce ?: 0L,
                                    alwaysShowActions = true,
                                    comfortable = true,
                                )
                            }
                        }
                    }
                }

                // Card 3: Day Notes (standalone notes attached to this day)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(Notee.colors.cardBg)
                        .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(13.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.agenda_day_notes_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                        )
                        Text(
                            text = stringResource(Res.string.agenda_add_note_short),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { callbacks.onOpenAttachDayNote(selectedIso) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    if (dayNotes.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.agenda_day_notes_empty),
                            style = NoteeStyle().copy(fontSize = 13.5.sp, color = Notee.colors.textHint),
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            dayNotes.forEach { noteView ->
                                AgendaPinnedNoteChip(
                                    view = noteView,
                                    spaceDotColor = null,
                                    onOpen = { noteView.noteId?.let(callbacks.onOpenNote) },
                                    onUnpin = { callbacks.onDetachDayNote(noteView.pinned.uuid) },
                                    removeLabelRes = Res.string.agenda_menu_detach_day_note,
                                    comfortable = true,
                                )
                            }
                        }
                    }
                }

                // Card 4: Today's magnets
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(Notee.colors.cardBg)
                        .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(13.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.agenda_magnets_day_title),
                        style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textMuted),
                    )
                    if (dayMagnets.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.agenda_magnets_empty_day),
                            style = NoteeStyle().copy(fontSize = 13.5.sp, color = Notee.colors.textHint),
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            dayMagnets.forEach { inst ->
                                AgendaPlacedMagnetChip(
                                    view = inst,
                                    showDetail = true,
                                    spaceDotColor = null,
                                    onToggleDone = { callbacks.onToggleMagnetDone(inst.instance.uuid) },
                                    onEditDetail = { callbacks.onEditMagnetDetail(inst) },
                                    onToggleRepeat = { callbacks.onToggleMagnetRepeat(inst) },
                                    onPromoteToEvent = { callbacks.onPromoteMagnetToEvent(inst) },
                                    onRemove = { callbacks.onDeleteMagnetInstance(inst.instance.uuid) },
                                    comfortable = true,
                                )
                            }
                        }
                    }
                }
            }

            // Bottom 1-tap Magnet Quick-Tray
            HorizontalDivider(color = Notee.colors.divider)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Notee.colors.cardBg)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(Res.string.agenda_magnets_tray_prompt, weekdayFullLabel(selectedDate.dayOfWeek)),
                        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                    )
                    NoteeIconButton(
                        icon = ActionbarIconPack.Settings,
                        onClick = callbacks.onOpenMagnetManager,
                        tooltip = Res.string.agenda_magnets_manage,
                        size = 30.dp,
                        iconSize = 16.dp,
                        tint = Notee.colors.textMuted,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Notee.colors.accent.copy(alpha = 0.14f))
                            .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.34f), RoundedCornerShape(999.dp))
                            .clickable { callbacks.onOpenAttachDayNote(selectedIso) }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.FileDescription,
                            contentDescription = null,
                            tint = Notee.colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(Res.string.agenda_magnet_note_label),
                            style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                        )
                    }
                    snapshot.templates.forEach { tmpl ->
                        val swatch = magnetColorOf(tmpl.color)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(swatch.copy(alpha = 0.14f))
                                .border(0.75.dp, swatch.copy(alpha = 0.34f), RoundedCornerShape(999.dp))
                                .clickable { callbacks.onPlaceMagnet(tmpl.uuid, selectedIso) }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = agendaIconFor(tmpl.iconKey),
                                contentDescription = null,
                                tint = swatch,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = tmpl.label,
                                style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Notee.colors.accent.copy(alpha = 0.10f))
                            .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .clickable(onClick = callbacks.onOpenMagnetManager)
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.agenda_magnet_new_pill),
                            style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                        )
                    }
                }
            }
        } else {
            // Mobile Week / Board Mode
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AgendaBoardCompactPanel(
                    snapshot = snapshot,
                    today = today,
                    callbacks = callbacks,
                    focusTarget = focusTarget,
                    comfortable = true,
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(Notee.colors.cardBg)
                        .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(13.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(Res.string.agenda_week_days_overview),
                            style = NoteeStyle().copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                        )
                        Text(
                            text = formatWeekRangeLabel(snapshot.weekStart),
                            style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                        )
                    }
                    HorizontalDivider(color = Notee.colors.divider)
                    val magnetSummaryColor = if (Notee.colors.isDark) ForestGreenColor else Color(0xFF4B9E51)
                    weekDays.forEachIndexed { idx, day ->
                        val iso = day.toIso()
                        val isToday = day == today
                        val evCount = snapshot.eventsByDay[iso].orEmpty().size
                        val taskCount = snapshot.dayTasksByDay[iso].orEmpty().count { !it.task.done } +
                            snapshot.daySubtasksByDay[iso].orEmpty().count { !it.subtaskView.subtask.done }
                        val magCount = snapshot.magnetInstancesByDay[iso].orEmpty().size
                        val eventsLabel = if (evCount > 0) {
                            pluralStringResource(Res.plurals.agenda_day_summary_events, evCount, evCount)
                        } else {
                            null
                        }
                        val tasksLabel = if (taskCount > 0) {
                            pluralStringResource(Res.plurals.agenda_day_summary_tasks, taskCount, taskCount)
                        } else {
                            null
                        }
                        val magnetsLabel = if (magCount > 0) {
                            pluralStringResource(Res.plurals.agenda_day_summary_magnets, magCount, magCount)
                        } else {
                            null
                        }
                        val summaryText = buildAnnotatedString {
                            val parts = buildList {
                                if (eventsLabel != null) {
                                    add(eventsLabel to SpanStyle(color = Notee.colors.textMuted))
                                }
                                if (tasksLabel != null) {
                                    add(
                                        tasksLabel to SpanStyle(
                                            color = Notee.colors.accent,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )
                                }
                                if (magnetsLabel != null) {
                                    add(magnetsLabel to SpanStyle(color = magnetSummaryColor))
                                }
                            }
                            if (parts.isEmpty()) {
                                withStyle(SpanStyle(color = Notee.colors.textHint)) {
                                    append("—")
                                }
                            } else {
                                parts.forEachIndexed { partIdx, (label, style) ->
                                    if (partIdx > 0) {
                                        withStyle(SpanStyle(color = Notee.colors.textHint)) {
                                            append(" · ")
                                        }
                                    }
                                    withStyle(style) {
                                        append(label)
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isToday) Notee.colors.accent.copy(alpha = if (Notee.colors.isDark) 0.11f else 0.08f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    callbacks.onSelectDay(iso)
                                    onMobileModeChange(AgendaMobileMode.Day)
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${weekdayShortLabel(day.dayOfWeek)} ${day.day}",
                                style = NoteeStyle().copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isToday) Notee.colors.accent else Notee.colors.text,
                                ),
                            )
                            Text(
                                text = summaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = 13.sp),
                            )
                        }
                        if (idx < weekDays.lastIndex) {
                            HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
                        }
                    }
                }
            }
        }
    }

    if (datePickerOpen) {
        AgendaDateNavigatorDialog(
            currentWeekStart = snapshot.weekStart,
            selectedDate = selectedDate,
            today = today,
            onJumpToDate = callbacks.onJumpToDate,
            onResetToday = callbacks.onResetToday,
            onDismiss = { datePickerOpen = false },
        )
    }
}
