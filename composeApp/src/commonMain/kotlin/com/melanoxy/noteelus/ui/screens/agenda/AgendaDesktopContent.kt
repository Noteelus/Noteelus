package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncStatus
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaDesktopViewMode
import com.melanoxy.noteelus.data.agenda.AgendaMagnetInstanceView
import com.melanoxy.noteelus.data.agenda.AgendaPinnedNoteView
import com.melanoxy.noteelus.data.agenda.AgendaResolvedAttachmentInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedEventInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedTaskInfo
import com.melanoxy.noteelus.data.agenda.AgendaScheduledSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.agenda.DEFAULT_AGENDA_BOARD_HEIGHT_DP
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.accentColorOf
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_a11y_close
import noteelus.composeapp.generated.resources.agenda_a11y_magnet_options
import noteelus.composeapp.generated.resources.agenda_a11y_next_week
import noteelus.composeapp.generated.resources.agenda_a11y_prev_week
import noteelus.composeapp.generated.resources.agenda_a11y_task_options
import noteelus.composeapp.generated.resources.agenda_add_weekly_task
import noteelus.composeapp.generated.resources.agenda_all_day
import noteelus.composeapp.generated.resources.agenda_board_dialog_edit_title
import noteelus.composeapp.generated.resources.agenda_board_menu_edit
import noteelus.composeapp.generated.resources.agenda_board_subtask_delete_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_edit_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_remove_from_day
import noteelus.composeapp.generated.resources.agenda_board_tab_label
import noteelus.composeapp.generated.resources.agenda_collapse
import noteelus.composeapp.generated.resources.agenda_day_free
import noteelus.composeapp.generated.resources.agenda_day_notes_empty
import noteelus.composeapp.generated.resources.agenda_day_notes_title
import noteelus.composeapp.generated.resources.agenda_day_tasks_title
import noteelus.composeapp.generated.resources.agenda_day_zone_subtask_singular
import noteelus.composeapp.generated.resources.agenda_day_zone_subtasks_plural
import noteelus.composeapp.generated.resources.agenda_day_zone_task_singular
import noteelus.composeapp.generated.resources.agenda_event_dialog_edit
import noteelus.composeapp.generated.resources.agenda_event_dialog_new
import noteelus.composeapp.generated.resources.agenda_expand
import noteelus.composeapp.generated.resources.agenda_focus_day_tab
import noteelus.composeapp.generated.resources.agenda_focus_detail_subtitle
import noteelus.composeapp.generated.resources.agenda_goal_label
import noteelus.composeapp.generated.resources.agenda_goal_placeholder
import noteelus.composeapp.generated.resources.agenda_google_calendar_none
import noteelus.composeapp.generated.resources.agenda_google_calendar_title
import noteelus.composeapp.generated.resources.agenda_google_tasks_reconnect_pill
import noteelus.composeapp.generated.resources.agenda_magnet_add_hover
import noteelus.composeapp.generated.resources.agenda_magnet_new_pill
import noteelus.composeapp.generated.resources.agenda_magnet_note_label
import noteelus.composeapp.generated.resources.agenda_magnets_day_title
import noteelus.composeapp.generated.resources.agenda_magnets_drop_hint
import noteelus.composeapp.generated.resources.agenda_magnets_hint
import noteelus.composeapp.generated.resources.agenda_magnets_label
import noteelus.composeapp.generated.resources.agenda_magnets_manage
import noteelus.composeapp.generated.resources.agenda_menu_delete_task
import noteelus.composeapp.generated.resources.agenda_menu_detail
import noteelus.composeapp.generated.resources.agenda_menu_detach_day_note
import noteelus.composeapp.generated.resources.agenda_menu_link_note
import noteelus.composeapp.generated.resources.agenda_menu_promote_event
import noteelus.composeapp.generated.resources.agenda_menu_remove_magnet
import noteelus.composeapp.generated.resources.agenda_menu_repeat_weekly
import noteelus.composeapp.generated.resources.agenda_menu_toggle_priority
import noteelus.composeapp.generated.resources.agenda_menu_unlink_attachment
import noteelus.composeapp.generated.resources.agenda_menu_unlink_event
import noteelus.composeapp.generated.resources.agenda_menu_unlink_note
import noteelus.composeapp.generated.resources.agenda_menu_unlink_task
import noteelus.composeapp.generated.resources.agenda_menu_unpin_note
import noteelus.composeapp.generated.resources.agenda_new_event
import noteelus.composeapp.generated.resources.agenda_new_event_short
import noteelus.composeapp.generated.resources.agenda_note_picker_tasks_section
import noteelus.composeapp.generated.resources.agenda_notes_count_short
import noteelus.composeapp.generated.resources.agenda_pin_note_button
import noteelus.composeapp.generated.resources.agenda_pinned_notes_empty
import noteelus.composeapp.generated.resources.agenda_pinned_notes_label
import noteelus.composeapp.generated.resources.agenda_rollover_banner
import noteelus.composeapp.generated.resources.agenda_rollover_button
import noteelus.composeapp.generated.resources.agenda_rollover_dismiss
import noteelus.composeapp.generated.resources.agenda_tasks_count_short
import noteelus.composeapp.generated.resources.agenda_this_week_title
import noteelus.composeapp.generated.resources.agenda_view_columns
import noteelus.composeapp.generated.resources.agenda_view_list
import noteelus.composeapp.generated.resources.agenda_week_short
import noteelus.composeapp.generated.resources.agenda_weekly_tasks_empty
import noteelus.composeapp.generated.resources.agenda_weekly_tasks_label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

internal const val AGENDA_NOTE_MAGNET_UUID = "__agenda_note_magnet__"

data class AgendaCalendarFocusTarget(
    val dateIso: String? = null,
    val eventId: String? = null,
    val calendarId: String? = null,
    val taskUuid: String? = null,
    val subtaskId: String? = null,
    val boardTaskUuid: String? = null,
    val nonce: Long = 0L,
)

data class AgendaUiCallbacks(
    val onClose: () -> Unit,
    val onShiftWeek: (Int) -> Unit,
    val onResetToday: () -> Unit,
    val onJumpToDate: (AgendaDate) -> Unit = {},
    val onSelectDay: (String) -> Unit,
    val onSetDesktopViewMode: (AgendaDesktopViewMode) -> Unit,
    val onToggleStripOpen: () -> Unit,
    val onSyncCalendar: () -> Unit,
    val onOpenCalendarSettings: () -> Unit,
    val onOpenNewEvent: (String) -> Unit,
    val onOpenNewEventAt: (dateIso: String, startHour: Int) -> Unit = { _, _ -> },
    val onEditEvent: (AgendaCalendarEventView) -> Unit,
    val onOpenAddDayTask: (String) -> Unit = {},
    val onOpenAddWeeklyTask: () -> Unit,
    val onToggleTaskDone: (String) -> Unit,
    val onToggleTaskPriority: (String) -> Unit,
    val onLinkNoteToTask: (String) -> Unit,
    val onUnlinkNoteFromTask: (String) -> Unit,
    val onDeleteTask: (String) -> Unit,
    val onPlaceMagnet: (templateUuid: String, dateIso: String) -> Unit,
    val onToggleMagnetDone: (String) -> Unit,
    val onEditMagnetDetail: (AgendaMagnetInstanceView) -> Unit,
    val onToggleMagnetRepeat: (AgendaMagnetInstanceView) -> Unit,
    val onPromoteMagnetToEvent: (AgendaMagnetInstanceView) -> Unit,
    val onDeleteMagnetInstance: (String) -> Unit,
    val onOpenMagnetManager: () -> Unit,
    val onEditWeeklyGoal: () -> Unit,
    val onRolloverPreviousWeek: () -> Unit,
    val onDismissRollover: () -> Unit,
    val onOpenPinNotePicker: () -> Unit,
    val onUnpinNote: (String) -> Unit,
    val onOpenAttachDayNote: (dateIso: String) -> Unit = {},
    val onDetachDayNote: (pinnedUuid: String) -> Unit = {},
    val onOpenNote: (Long) -> Unit,
    val onQuickAddBoardTask: (title: String, status: AgendaBoardStatus) -> Unit = { _, _ -> },
    val onOpenAddBoardTask: (AgendaBoardStatus) -> Unit = {},
    val onEditBoardTask: (AgendaTaskView) -> Unit = {},
    val onMoveBoardTaskStatus: (taskUuid: String, status: AgendaBoardStatus) -> Unit = { _, _ -> },
    val onSetTaskDueDate: (taskUuid: String, dueDateIso: String?) -> Unit = { _, _ -> },
    val onArchiveAllDoneTasks: () -> Unit = {},
    val onToggleBoardSubtask: (taskUuid: String, subtaskId: String) -> Unit = { _, _ -> },
    val onAddBoardSubtask: (taskUuid: String, title: String) -> Unit = { _, _ -> },
    val onRenameBoardSubtask: (taskUuid: String, subtaskId: String, newTitle: String) -> Unit = { _, _, _ -> },
    val onDeleteBoardSubtask: (taskUuid: String, subtaskId: String) -> Unit = { _, _ -> },
    val onReorderBoardSubtasks: (taskUuid: String, orderedSubtaskIds: List<String>) -> Unit = { _, _ -> },
    val onSetSubtaskDueDate: (taskUuid: String, subtaskId: String, dueDateIso: String?) -> Unit = { _, _, _ -> },
    val onLinkNoteToSubtask: (taskUuid: String, subtaskId: String) -> Unit = { _, _ -> },
    val onUnlinkNoteFromSubtask: (taskUuid: String, subtaskId: String) -> Unit = { _, _ -> },
    val onUnlinkAttachmentFromTask: (String) -> Unit = {},
    val onUnlinkAttachmentFromSubtask: (taskUuid: String, subtaskId: String) -> Unit = { _, _ -> },
    val onUnlinkEventFromTask: (String) -> Unit = {},
    val onUnlinkTaskFromTask: (String) -> Unit = {},
    val onUnlinkEventFromSubtask: (taskUuid: String, subtaskId: String) -> Unit = { _, _ -> },
    val onUnlinkTaskFromSubtask: (taskUuid: String, subtaskId: String) -> Unit = { _, _ -> },
    val onOpenAttachment: (AgendaResolvedAttachmentInfo) -> Unit = {},
    val onOpenLinkedEvent: (AgendaResolvedEventInfo) -> Unit = {},
    val onEditLinkedEvent: (AgendaResolvedEventInfo) -> Unit = {},
    val onOpenLinkedTask: (AgendaResolvedTaskInfo) -> Unit = {},
    val onEditLinkedTask: (AgendaResolvedTaskInfo) -> Unit = {},
    val onFocusTaskInCalendar: (taskUuid: String, dateIso: String, subtaskId: String?) -> Unit = { _, _, _ -> },
    val onReconnectGoogleTasks: () -> Unit = {},
)

private data class ExpandedTasksSnapshot(
    val boardUuids: Set<String>,
    val dayUuids: Set<String>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaDesktopContent(
    snapshot: AgendaWeekSnapshot,
    today: AgendaDate,
    selectedDateIso: String,
    viewMode: AgendaDesktopViewMode,
    stripOpen: Boolean,
    spaces: List<SpaceEntity>,
    activeSpace: SpaceEntity?,
    defaultAccent: AccentColor,
    syncStatus: AgendaCalendarSyncStatus,
    isCalendarConnected: Boolean,
    callbacks: AgendaUiCallbacks,
    focusTarget: AgendaCalendarFocusTarget? = null,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
    tasksNeedsReconnect: Boolean = false,
    nowMillis: Long? = null,
    boardHeightDp: Float = DEFAULT_AGENDA_BOARD_HEIGHT_DP,
    onBoardHeightChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val effectiveNowMillis = rememberAgendaNowMillis(nowMillis)
    val currentNowParts = remember(effectiveNowMillis) { AgendaDate.fromEpochMillisToLocalDateTime(effectiveNowMillis) }
    val todayClockLabel = formatClockTime(currentNowParts.hour, currentNowParts.minute)
    val weekDays = remember(snapshot.weekStart) { snapshot.weekStart.weekDays() }
    val spaceById = remember(spaces) { spaces.associateBy { it.id } }
    var armedTemplate by remember { mutableStateOf<AgendaMagnetTemplateEntity?>(null) }
    var listRightTabIsWeek by remember { mutableStateOf(false) }
    LaunchedEffect(focusTarget?.nonce) {
        val target = focusTarget ?: return@LaunchedEffect
        if (target.dateIso != null) {
            listRightTabIsWeek = false
        } else if (target.boardTaskUuid != null) {
            listRightTabIsWeek = true
        }
    }

    // Expanded task cards (click-outside collapses them)
    var expandedBoardTaskUuids by remember { mutableStateOf(emptySet<String>()) }
    var expandedDayTaskUuids by remember { mutableStateOf(emptySet<String>()) }
    val expandedCardCoordsMap = remember { mutableStateMapOf<String, LayoutCoordinates>() }

    // Pointer drag-and-drop state relative to the outer Agenda BoxWithConstraints coordinates
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var draggingTemplate by remember { mutableStateOf<AgendaMagnetTemplateEntity?>(null) }
    var draggingBoardTask by remember { mutableStateOf<AgendaTaskView?>(null) }
    var draggingSubtask by remember { mutableStateOf<Pair<AgendaTaskView, AgendaSubtask>?>(null) }
    var dragPointerLocal by remember { mutableStateOf(Offset.Zero) }
    val subtaskListCoordsMap = remember { mutableStateMapOf<String, LayoutCoordinates>() }
    val subtaskRowCoordsMap = remember { mutableStateMapOf<String, MutableMap<String, LayoutCoordinates>>() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Notee.colors.windowBg)
            .onGloballyPositioned { rootCoords = it }
            .collapseExpandedOnOutsideClick(
                containerCoordsProvider = { rootCoords },
                expandedCoordsMap = expandedCardCoordsMap,
                captureExpandedAtDown = {
                    if (expandedBoardTaskUuids.isEmpty() && expandedDayTaskUuids.isEmpty()) {
                        null
                    } else {
                        ExpandedTasksSnapshot(expandedBoardTaskUuids, expandedDayTaskUuids)
                    }
                },
                onCollapseAtRelease = { snap ->
                    expandedBoardTaskUuids = expandedBoardTaskUuids - snap.boardUuids
                    expandedDayTaskUuids = expandedDayTaskUuids - snap.dayUuids
                },
            ),
    ) {
        val effectiveViewMode = if (maxWidth < 840.dp && viewMode != AgendaDesktopViewMode.List) {
            AgendaDesktopViewMode.List
        } else {
            viewMode
        }
        val weekDayIsos = remember(weekDays) { weekDays.map { it.toIso() }.toSet() }
        val dayCoordsMap = remember(snapshot.weekIso, effectiveViewMode) { mutableStateMapOf<String, LayoutCoordinates>() }
        val boardColCoordsMap = remember(effectiveViewMode, stripOpen) { mutableStateMapOf<AgendaBoardStatus, LayoutCoordinates>() }
        fun toAgendaLocal(source: LayoutCoordinates, localOffset: Offset): Offset? {
            val root = rootCoords?.takeIf { it.isAttached } ?: return null
            if (!source.isAttached) return null
            return root.localPositionOf(source, localOffset)
        }
        fun findDropTarget(posLocal: Offset): String? {
            val root = rootCoords?.takeIf { it.isAttached } ?: return null
            return dayCoordsMap.entries.firstOrNull { (iso, coords) ->
                iso in weekDayIsos && coords.isAttached &&
                    root.localBoundingBoxOf(coords, clipBounds = false).contains(posLocal)
            }?.key
        }
        fun findBoardDropTarget(posLocal: Offset): AgendaBoardStatus? {
            val root = rootCoords?.takeIf { it.isAttached } ?: return null
            return boardColCoordsMap.entries.firstOrNull { (_, coords) ->
                coords.isAttached &&
                    root.localBoundingBoxOf(coords, clipBounds = false).contains(posLocal)
            }?.key
        }
        fun findSubtaskReorderTarget(posLocal: Offset): Pair<String, Int>? {
            val active = draggingSubtask ?: return null
            val parentUuid = active.first.task.uuid
            val root = rootCoords?.takeIf { it.isAttached } ?: return null
            val listCoords = subtaskListCoordsMap[parentUuid]?.takeIf { it.isAttached } ?: return null
            val listBox = root.localBoundingBoxOf(listCoords, clipBounds = false)
            val expandedBox = Rect(
                left = listBox.left - 32f,
                top = listBox.top - 24f,
                right = listBox.right + 32f,
                bottom = listBox.bottom + 24f,
            )
            if (!expandedBox.contains(posLocal)) return null
            val rowMap = subtaskRowCoordsMap[parentUuid].orEmpty()
            var slot = 0
            for (st in active.first.subtasks) {
                val row = rowMap[st.id]?.takeIf { it.isAttached } ?: continue
                val rowCenterY = root.localBoundingBoxOf(row, clipBounds = false).center.y
                if (posLocal.y > rowCenterY) slot++
            }
            return parentUuid to slot
        }
        val hoveredDropDateIso = if (draggingTemplate != null || draggingBoardTask != null || draggingSubtask != null) {
            findDropTarget(dragPointerLocal)
        } else {
            null
        }
        val hoveredDropBoardStatus = if (draggingBoardTask != null) {
            findBoardDropTarget(dragPointerLocal)
        } else {
            null
        }
        val hoveredSubtaskReorderTarget = if (draggingSubtask != null && hoveredDropDateIso == null) {
            findSubtaskReorderTarget(dragPointerLocal)
        } else {
            null
        }
        val draggingSubtaskKey = draggingSubtask?.let { (parent, sub) -> parent.task.uuid to sub.id }
        val onSubtaskListCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { taskUuid, coords ->
            if (coords == null) {
                subtaskListCoordsMap.remove(taskUuid)
            } else {
                subtaskListCoordsMap[taskUuid] = coords
            }
        }
        val onSubtaskRowCoordinatesKnown: (String, String, LayoutCoordinates?) -> Unit = { taskUuid, subId, coords ->
            if (coords == null) {
                subtaskRowCoordsMap[taskUuid]?.remove(subId)
            } else {
                subtaskRowCoordsMap.getOrPut(taskUuid) { mutableStateMapOf() }[subId] = coords
            }
        }
        val onSubtaskDragStart: (AgendaTaskView, AgendaSubtask, LayoutCoordinates, Offset) -> Unit = { parent, sub, source, localOffset ->
            armedTemplate = null
            draggingSubtask = parent to sub
            toAgendaLocal(source, localOffset)?.let { dragPointerLocal = it }
        }
        val onSubtaskDragMove: (LayoutCoordinates, Offset) -> Unit = { source, localOffset ->
            toAgendaLocal(source, localOffset)?.let { dragPointerLocal = it }
        }
        val onSubtaskDragEnd: () -> Unit = {
            val active = draggingSubtask
            if (active != null) {
                val (parent, sub) = active
                val targetDay = findDropTarget(dragPointerLocal)
                val reorderTarget = if (targetDay == null) findSubtaskReorderTarget(dragPointerLocal) else null
                when {
                    targetDay != null -> callbacks.onSetSubtaskDueDate(parent.task.uuid, sub.id, targetDay)
                    reorderTarget != null && reorderTarget.first == parent.task.uuid -> {
                        val reordered = AgendaSubtaskCodec.reorderByInsertionSlot(parent.subtasks, sub.id, reorderTarget.second)
                        if (reordered != parent.subtasks) {
                            callbacks.onReorderBoardSubtasks(parent.task.uuid, reordered.map { it.id })
                        }
                    }
                }
            }
            draggingSubtask = null
        }
        val onSubtaskDragCancel: () -> Unit = { draggingSubtask = null }
        val onExpandedCardCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { key, coords ->
            if (coords == null) {
                expandedCardCoordsMap.remove(key)
            } else {
                expandedCardCoordsMap[key] = coords
            }
        }
        fun applyTemplateOnDay(tmpl: AgendaMagnetTemplateEntity, dateIso: String) {
            if (tmpl.uuid == AGENDA_NOTE_MAGNET_UUID) {
                callbacks.onOpenAttachDayNote(dateIso)
            } else {
                callbacks.onPlaceMagnet(tmpl.uuid, dateIso)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            AgendaDesktopHeader(
                snapshot = snapshot,
                today = today,
                viewMode = viewMode,
                selectedDateIso = selectedDateIso,
                availableWidth = this@BoxWithConstraints.maxWidth,
                tasksNeedsReconnect = tasksNeedsReconnect,
                callbacks = callbacks,
            )

            // Compact 1-row Magnet Dock
            AgendaDesktopMagnetDock(
                templates = snapshot.templates,
                armedTemplateUuid = armedTemplate?.uuid,
                onToggleArm = { tmpl ->
                    armedTemplate = if (armedTemplate?.uuid == tmpl.uuid) null else tmpl
                },
                onDragStart = { tmpl, source, localOffset ->
                    armedTemplate = null
                    draggingTemplate = tmpl
                    toAgendaLocal(source, localOffset)?.let { dragPointerLocal = it }
                },
                onDragMove = { source, localOffset ->
                    toAgendaLocal(source, localOffset)?.let { dragPointerLocal = it }
                },
                onDragEnd = {
                    val tmpl = draggingTemplate
                    val target = findDropTarget(dragPointerLocal)
                    if (tmpl != null && target != null) {
                        applyTemplateOnDay(tmpl, target)
                    }
                    draggingTemplate = null
                },
                onDragCancel = { draggingTemplate = null },
                onManageMagnets = callbacks.onOpenMagnetManager,
            )

            // Main Workspace
            when (effectiveViewMode) {
                AgendaDesktopViewMode.Columns -> {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        weekDays.forEach { day ->
                            AgendaDayColumnCard(
                                date = day,
                                today = today,
                                isToday = day == today,
                                nowMillis = effectiveNowMillis,
                                todayClockLabel = if (day == today) todayClockLabel else null,
                                isArmed = armedTemplate != null,
                                isDropTarget = hoveredDropDateIso == day.toIso(),
                                snapshot = snapshot,
                                spaceById = spaceById,
                                defaultAccent = defaultAccent,
                                expandedDayTaskUuids = expandedDayTaskUuids,
                                onToggleDayTaskExpanded = { uuid ->
                                    expandedDayTaskUuids = if (uuid in expandedDayTaskUuids) {
                                        expandedDayTaskUuids - uuid
                                    } else {
                                        setOf(uuid)
                                    }
                                },
                                onExpandedCardCoordinatesKnown = onExpandedCardCoordinatesKnown,
                                onCoordinatesKnown = { dayCoordsMap[day.toIso()] = it },
                                onDayClick = {
                                    val armed = armedTemplate
                                    if (armed != null) {
                                        applyTemplateOnDay(armed, day.toIso())
                                        armedTemplate = null
                                    } else {
                                        callbacks.onSelectDay(day.toIso())
                                    }
                                },
                                onScheduledSubtaskDragStart = { item, source, offset ->
                                    val syntheticParent = AgendaTaskView(
                                        task = AgendaTaskEntity(
                                            uuid = item.parentTaskUuid,
                                            spaceId = 0L,
                                            title = item.parentTaskTitle,
                                            priority = item.parentTaskPriority,
                                            boardStatus = item.parentTaskBoardStatus,
                                        ),
                                        linkedNoteId = null,
                                        linkedNoteTitle = null,
                                    )
                                    onSubtaskDragStart(syntheticParent, item.subtaskView.subtask, source, offset)
                                },
                                onScheduledSubtaskDragMove = onSubtaskDragMove,
                                onScheduledSubtaskDragEnd = onSubtaskDragEnd,
                                onScheduledSubtaskDragCancel = onSubtaskDragCancel,
                                callbacks = callbacks,
                                focusTarget = focusTarget,
                                hoverDelayMillis = hoverDelayMillis,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }

                    AgendaBoardPanel(
                        snapshot = snapshot,
                        today = today,
                        stripOpen = stripOpen,
                        boardHeightDp = boardHeightDp,
                        onBoardHeightChange = onBoardHeightChange,
                        hoveredDropStatus = hoveredDropBoardStatus,
                        onColumnCoordinatesKnown = { status, coords -> boardColCoordsMap[status] = coords },
                        onTaskDragStart = { tv, source, localOffset ->
                            armedTemplate = null
                            draggingBoardTask = tv
                            toAgendaLocal(source, localOffset)?.let { dragPointerLocal = it }
                        },
                        onTaskDragMove = { source, localOffset ->
                            toAgendaLocal(source, localOffset)?.let { dragPointerLocal = it }
                        },
                        onTaskDragEnd = {
                            val draggedTask = draggingBoardTask
                            if (draggedTask != null) {
                                val targetCol = findBoardDropTarget(dragPointerLocal)
                                val targetDay = findDropTarget(dragPointerLocal)
                                when {
                                    targetCol != null -> callbacks.onMoveBoardTaskStatus(draggedTask.task.uuid, targetCol)
                                    targetDay != null -> callbacks.onSetTaskDueDate(draggedTask.task.uuid, targetDay)
                                }
                            }
                            draggingBoardTask = null
                        },
                        onTaskDragCancel = { draggingBoardTask = null },
                        callbacks = callbacks,
                        focusTarget = focusTarget,
                        expandedSubtaskUuids = expandedBoardTaskUuids,
                        onExpandedSubtaskUuidsChange = { expandedBoardTaskUuids = it },
                        onExpandedCardCoordinatesKnown = { uuid, coords -> onExpandedCardCoordinatesKnown("board:$uuid", coords) },
                        hoveredSubtaskReorderTarget = hoveredSubtaskReorderTarget,
                        draggingSubtaskKey = draggingSubtaskKey,
                        onSubtaskListCoordinatesKnown = onSubtaskListCoordinatesKnown,
                        onSubtaskRowCoordinatesKnown = onSubtaskRowCoordinatesKnown,
                        onSubtaskDragStart = onSubtaskDragStart,
                        onSubtaskDragMove = onSubtaskDragMove,
                        onSubtaskDragEnd = onSubtaskDragEnd,
                        onSubtaskDragCancel = onSubtaskDragCancel,
                    )
                }

                AgendaDesktopViewMode.List -> {
                    val selectedDate = AgendaDate.parse(selectedDateIso)
                        ?.takeIf { it in weekDays }
                        ?: weekDays.firstOrNull { it == today }
                        ?: weekDays.first()
                    val showSideFocusPanel = this@BoxWithConstraints.maxWidth >= 580.dp

                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Left: 7 horizontal bands
                        Column(
                            modifier = Modifier
                                .weight(if (showSideFocusPanel) 1.55f else 1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Notee.colors.cardBg)
                                .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(12.dp))
                                .verticalScroll(rememberScrollState()),
                        ) {
                            weekDays.forEachIndexed { idx, day ->
                                if (idx > 0) HorizontalDivider(color = Notee.colors.divider)
                                val iso = day.toIso()
                                AgendaListDayRow(
                                    date = day,
                                    isToday = day == today,
                                    isSelected = iso == selectedDate.toIso(),
                                    isArmed = armedTemplate != null,
                                    isDropTarget = hoveredDropDateIso == iso,
                                    events = snapshot.eventsByDay[iso].orEmpty(),
                                    tasks = snapshot.dayTasksByDay[iso].orEmpty(),
                                    daySubtasks = snapshot.daySubtasksByDay[iso].orEmpty(),
                                    dayNotes = snapshot.dayNotesByDay[iso].orEmpty(),
                                    magnets = snapshot.magnetInstancesByDay[iso].orEmpty(),
                                    spaceById = spaceById,
                                    defaultAccent = defaultAccent,
                                    onCoordinatesKnown = { dayCoordsMap[iso] = it },
                                    onRowClick = {
                                        val armed = armedTemplate
                                        if (armed != null) {
                                            applyTemplateOnDay(armed, iso)
                                            armedTemplate = null
                                        } else {
                                            callbacks.onSelectDay(iso)
                                            listRightTabIsWeek = false
                                        }
                                    },
                                    isFocused = focusTarget?.dateIso == iso,
                                    hoverDelayMillis = hoverDelayMillis,
                                    callbacks = callbacks,
                                )
                            }
                        }

                        if (showSideFocusPanel) {
                            // Right: Focus panel (Day details / This week)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Notee.colors.cardBg)
                                    .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Notee.colors.insetBg)
                                        .padding(3.dp),
                                ) {
                                    SegmentedTabPill(
                                        label = stringResource(
                                            Res.string.agenda_focus_day_tab,
                                            "${weekdayShortLabel(selectedDate.dayOfWeek)} ${selectedDate.day}",
                                        ),
                                        selected = !listRightTabIsWeek,
                                        onClick = { listRightTabIsWeek = false },
                                        modifier = Modifier.weight(1f),
                                    )
                                    SegmentedTabPill(
                                        label = stringResource(Res.string.agenda_board_tab_label),
                                        selected = listRightTabIsWeek,
                                        onClick = { listRightTabIsWeek = true },
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (!listRightTabIsWeek) {
                                        AgendaFocusDayPanel(
                                            date = selectedDate,
                                            today = today,
                                            isToday = selectedDate == today,
                                            nowMillis = effectiveNowMillis,
                                            snapshot = snapshot,
                                            spaceById = spaceById,
                                            defaultAccent = defaultAccent,
                                            expandedDayTaskUuids = expandedDayTaskUuids,
                                            onToggleDayTaskExpanded = { uuid ->
                                                expandedDayTaskUuids = if (uuid in expandedDayTaskUuids) {
                                                    expandedDayTaskUuids - uuid
                                                } else {
                                                    setOf(uuid)
                                                }
                                            },
                                            onExpandedCardCoordinatesKnown = onExpandedCardCoordinatesKnown,
                                            callbacks = callbacks,
                                            focusTarget = focusTarget,
                                            hoverDelayMillis = hoverDelayMillis,
                                        )
                                    } else {
                                        AgendaBoardCompactPanel(
                                            snapshot = snapshot,
                                            today = today,
                                            callbacks = callbacks,
                                            focusTarget = focusTarget,
                                            expandedSubtaskUuids = expandedBoardTaskUuids,
                                            onExpandedSubtaskUuidsChange = { expandedBoardTaskUuids = it },
                                            onExpandedCardCoordinatesKnown = { uuid, coords -> onExpandedCardCoordinatesKnown("board:$uuid", coords) },
                                            hoveredSubtaskReorderTarget = hoveredSubtaskReorderTarget,
                                            draggingSubtaskKey = draggingSubtaskKey,
                                            onSubtaskListCoordinatesKnown = onSubtaskListCoordinatesKnown,
                                            onSubtaskRowCoordinatesKnown = onSubtaskRowCoordinatesKnown,
                                            onSubtaskDragStart = onSubtaskDragStart,
                                            onSubtaskDragMove = onSubtaskDragMove,
                                            onSubtaskDragEnd = onSubtaskDragEnd,
                                            onSubtaskDragCancel = onSubtaskDragCancel,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!showSideFocusPanel) {
                        AgendaBoardPanel(
                            snapshot = snapshot,
                            today = today,
                            stripOpen = stripOpen,
                            boardHeightDp = boardHeightDp,
                            onBoardHeightChange = onBoardHeightChange,
                            hoveredDropStatus = hoveredDropBoardStatus,
                            onColumnCoordinatesKnown = { status, coords -> boardColCoordsMap[status] = coords },
                            onTaskDragStart = { tv, source, localOffset ->
                                armedTemplate = null
                                draggingBoardTask = tv
                                toAgendaLocal(source, localOffset)?.let { dragPointerLocal = it }
                            },
                            onTaskDragMove = { source, localOffset ->
                                toAgendaLocal(source, localOffset)?.let { dragPointerLocal = it }
                            },
                            onTaskDragEnd = {
                                val draggedTask = draggingBoardTask
                                if (draggedTask != null) {
                                    val targetCol = findBoardDropTarget(dragPointerLocal)
                                    val targetDay = findDropTarget(dragPointerLocal)
                                    when {
                                        targetCol != null -> callbacks.onMoveBoardTaskStatus(draggedTask.task.uuid, targetCol)
                                        targetDay != null -> callbacks.onSetTaskDueDate(draggedTask.task.uuid, targetDay)
                                    }
                                }
                                draggingBoardTask = null
                            },
                            onTaskDragCancel = { draggingBoardTask = null },
                            callbacks = callbacks,
                            focusTarget = focusTarget,
                            expandedSubtaskUuids = expandedBoardTaskUuids,
                            onExpandedSubtaskUuidsChange = { expandedBoardTaskUuids = it },
                            onExpandedCardCoordinatesKnown = { uuid, coords -> onExpandedCardCoordinatesKnown("board:$uuid", coords) },
                            hoveredSubtaskReorderTarget = hoveredSubtaskReorderTarget,
                            draggingSubtaskKey = draggingSubtaskKey,
                            onSubtaskListCoordinatesKnown = onSubtaskListCoordinatesKnown,
                            onSubtaskRowCoordinatesKnown = onSubtaskRowCoordinatesKnown,
                            onSubtaskDragStart = onSubtaskDragStart,
                            onSubtaskDragMove = onSubtaskDragMove,
                            onSubtaskDragEnd = onSubtaskDragEnd,
                            onSubtaskDragCancel = onSubtaskDragCancel,
                        )
                    }
                }
            }
        }

        // Floating drag ghost for Magnet Dock
        draggingTemplate?.let { tmpl ->
            val isNoteMagnet = tmpl.uuid == AGENDA_NOTE_MAGNET_UUID
            val swatch = if (isNoteMagnet) Notee.colors.accent else magnetColorOf(tmpl.color)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .zIndex(50f)
                    .offset {
                        IntOffset(
                            (dragPointerLocal.x - 40f).roundToInt(),
                            (dragPointerLocal.y - 16f).roundToInt(),
                        )
                    }
                    .clip(RoundedCornerShape(999.dp))
                    .background(Notee.colors.cardBg)
                    .border(1.5.dp, swatch, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Icon(
                    imageVector = if (isNoteMagnet) ActionbarIconPack.FileDescription else agendaIconFor(tmpl.iconKey),
                    contentDescription = null,
                    tint = swatch,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = tmpl.label,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                )
            }
        }

        // Floating drag ghost for Board Task
        draggingBoardTask?.let { tv ->
            AgendaBoardTaskDragGhost(
                taskView = tv,
                pointerLocal = dragPointerLocal,
            )
        }

        // Floating drag ghost for individual Subtask
        draggingSubtask?.let { (parent, sub) ->
            AgendaSubtaskDragGhost(
                parentTaskTitle = parent.task.title,
                subtask = sub,
                targetDateIso = hoveredDropDateIso,
                today = today,
                pointerLocal = dragPointerLocal,
            )
        }
    }
}

@Composable
private fun AgendaDesktopHeader(
    snapshot: AgendaWeekSnapshot,
    today: AgendaDate,
    viewMode: AgendaDesktopViewMode,
    selectedDateIso: String,
    availableWidth: Dp,
    tasksNeedsReconnect: Boolean = false,
    callbacks: AgendaUiCallbacks,
) {
    val displayDate = remember(snapshot.weekStart, selectedDateIso, today) {
        val weekDays = snapshot.weekStart.weekDays()
        AgendaDate.parse(selectedDateIso)?.takeIf { it in weekDays }
            ?: today.takeIf { it in weekDays }
            ?: snapshot.weekStart
    }
    var datePickerOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Left: fixed-position week stepper + clickable full date title with calendar popover
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Notee.colors.insetBg)
                    .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(7.dp)),
            ) {
                NoteeIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    onClick = { callbacks.onShiftWeek(-1) },
                    tooltip = Res.string.agenda_a11y_prev_week,
                    size = 28.dp,
                    iconSize = 16.dp,
                )
                Box(Modifier.width(0.5.dp).height(14.dp).background(Notee.colors.cardBorder))
                NoteeIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    onClick = { callbacks.onShiftWeek(1) },
                    tooltip = Res.string.agenda_a11y_next_week,
                    size = 28.dp,
                    iconSize = 16.dp,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 2.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (datePickerOpen) Notee.colors.insetBg else Color.Transparent)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { datePickerOpen = !datePickerOpen }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "${weekdayFullLabel(displayDate.dayOfWeek)} ${displayDate.day} ${monthFullLabel(displayDate.month)}",
                            style = NoteeStyle().copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Notee.colors.text,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = displayDate.year.toString(),
                            style = NoteeStyle().copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Normal,
                                color = Notee.colors.textMuted,
                            ),
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (datePickerOpen) Notee.colors.accent else Notee.colors.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (datePickerOpen) {
                        AgendaDateNavigatorPopover(
                            currentWeekStart = snapshot.weekStart,
                            selectedDate = displayDate,
                            today = today,
                            onJumpToDate = callbacks.onJumpToDate,
                            onResetToday = callbacks.onResetToday,
                            onDismiss = { datePickerOpen = false },
                        )
                    }
                }
            }
        }

        // Right: pinned single-line controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (tasksNeedsReconnect) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.accent.copy(alpha = 0.12f))
                        .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .testTag("agenda_tasks_reconnect_pill")
                        .clickable(onClick = callbacks.onReconnectGoogleTasks)
                        .padding(horizontal = 9.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.agenda_google_tasks_reconnect_pill),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.accent,
                        ),
                    )
                }
            }
            // Segmented Colonnes | Liste (hidden when side pane narrows Agenda into automatic list)
            if (availableWidth >= 680.dp) {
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
                        label = stringResource(Res.string.agenda_view_columns),
                        selected = viewMode == AgendaDesktopViewMode.Columns,
                        onClick = { callbacks.onSetDesktopViewMode(AgendaDesktopViewMode.Columns) },
                    )
                    SegmentedTabPill(
                        label = stringResource(Res.string.agenda_view_list),
                        selected = viewMode == AgendaDesktopViewMode.List,
                        onClick = { callbacks.onSetDesktopViewMode(AgendaDesktopViewMode.List) },
                    )
                }
            }

            // Primary + Event button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Notee.colors.accent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { callbacks.onOpenNewEvent(selectedDateIso) }
                    .padding(horizontal = 10.dp),
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Plus,
                    contentDescription = null,
                    tint = Notee.colors.onAccent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(if (availableWidth < 640.dp) Res.string.agenda_new_event_short else Res.string.agenda_new_event),
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.onAccent),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaDesktopMagnetDock(
    templates: List<AgendaMagnetTemplateEntity>,
    armedTemplateUuid: String?,
    onToggleArm: (AgendaMagnetTemplateEntity) -> Unit,
    onDragStart: (AgendaMagnetTemplateEntity, LayoutCoordinates, Offset) -> Unit,
    onDragMove: (LayoutCoordinates, Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onManageMagnets: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(Notee.colors.cardBg)
            .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(Res.string.agenda_magnets_label),
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                modifier = Modifier.align(Alignment.CenterVertically).padding(end = 4.dp),
            )
            val currentOnToggleArm by rememberUpdatedState(onToggleArm)
            val currentOnDragStart by rememberUpdatedState(onDragStart)
            val currentOnDragMove by rememberUpdatedState(onDragMove)
            val currentOnDragEnd by rememberUpdatedState(onDragEnd)
            val currentOnDragCancel by rememberUpdatedState(onDragCancel)
            val noteLabel = stringResource(Res.string.agenda_magnet_note_label)
            val dockTemplates = remember(templates, noteLabel) {
                val noteMagnet = AgendaMagnetTemplateEntity(
                    uuid = AGENDA_NOTE_MAGNET_UUID,
                    spaceId = 0L,
                    label = noteLabel,
                    iconKey = "note",
                    color = "Coral",
                )
                listOf(noteMagnet) + templates
            }
            dockTemplates.forEach { tmpl ->
                val isNoteMagnet = tmpl.uuid == AGENDA_NOTE_MAGNET_UUID
                val swatch = if (isNoteMagnet) Notee.colors.accent else magnetColorOf(tmpl.color)
                val armed = tmpl.uuid == armedTemplateUuid
                var pillCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .onGloballyPositioned { pillCoords = it }
                        .clip(RoundedCornerShape(999.dp))
                        .background(swatch.copy(alpha = if (armed) 0.26f else 0.13f))
                        .border(
                            width = if (armed) 1.5.dp else 0.75.dp,
                            color = if (armed) swatch else swatch.copy(alpha = 0.32f),
                            shape = RoundedCornerShape(999.dp),
                        )
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { role = Role.Button }
                        .pointerInput(tmpl.uuid) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (down.type != PointerType.Touch && !currentEvent.buttons.isPrimaryPressed) {
                                    return@awaitEachGesture
                                }
                                var dragged = false
                                var finished = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            if (dragged) {
                                                finished = true
                                                currentOnDragEnd()
                                            } else {
                                                currentOnToggleArm(tmpl)
                                            }
                                            break
                                        }
                                        if (!dragged && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                            dragged = true
                                            pillCoords?.let { currentOnDragStart(tmpl, it, change.position) }
                                        }
                                        if (dragged) {
                                            change.consume()
                                            pillCoords?.let { currentOnDragMove(it, change.position) }
                                        }
                                    }
                                } finally {
                                    if (dragged && !finished) {
                                        currentOnDragCancel()
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = if (isNoteMagnet) ActionbarIconPack.FileDescription else agendaIconFor(tmpl.iconKey),
                        contentDescription = null,
                        tint = swatch,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = tmpl.label,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Notee.colors.accent.copy(alpha = 0.10f))
                    .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onManageMagnets)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.agenda_magnet_new_pill),
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 8.dp),
        ) {
            Text(
                text = stringResource(Res.string.agenda_magnets_hint),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
            )
            NoteeIconButton(
                icon = ActionbarIconPack.Settings,
                onClick = onManageMagnets,
                tooltip = Res.string.agenda_magnets_manage,
                size = 26.dp,
                iconSize = 14.dp,
                tint = Notee.colors.textMuted,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaDayColumnCard(
    date: AgendaDate,
    today: AgendaDate,
    isToday: Boolean,
    nowMillis: Long,
    todayClockLabel: String?,
    isArmed: Boolean,
    isDropTarget: Boolean,
    snapshot: AgendaWeekSnapshot,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    expandedDayTaskUuids: Set<String> = emptySet(),
    onToggleDayTaskExpanded: (String) -> Unit = {},
    onExpandedCardCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    onCoordinatesKnown: (LayoutCoordinates) -> Unit,
    onDayClick: () -> Unit,
    onScheduledSubtaskDragStart: (AgendaScheduledSubtaskView, LayoutCoordinates, Offset) -> Unit = { _, _, _ -> },
    onScheduledSubtaskDragMove: (LayoutCoordinates, Offset) -> Unit = { _, _ -> },
    onScheduledSubtaskDragEnd: () -> Unit = {},
    onScheduledSubtaskDragCancel: () -> Unit = {},
    callbacks: AgendaUiCallbacks,
    focusTarget: AgendaCalendarFocusTarget? = null,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
    modifier: Modifier = Modifier,
) {
    val iso = date.toIso()
    val events = snapshot.eventsByDay[iso].orEmpty()
    val tasks = snapshot.dayTasksByDay[iso].orEmpty()
    val scheduledSubtasks = snapshot.daySubtasksByDay[iso].orEmpty()
    val dayNotes = snapshot.dayNotesByDay[iso].orEmpty()
    val magnets = snapshot.magnetInstancesByDay[iso].orEmpty()
    val isFocusedDay = focusTarget?.dateIso == iso

    val cardInteraction = remember { MutableInteractionSource() }
    val isCardHovered by cardInteraction.collectIsHoveredAsState()
    val showAddHover = isArmed && isCardHovered

    val borderColor = when {
        isDropTarget || showAddHover || isFocusedDay -> Notee.colors.accent
        isToday -> Notee.colors.accent.copy(alpha = 0.75f)
        isArmed -> Notee.colors.accent.copy(alpha = 0.45f)
        else -> Notee.colors.cardBorder
    }

    Column(
        modifier = modifier
            .onGloballyPositioned { onCoordinatesKnown(it) }
            .testTag("agenda_day_column_$iso")
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    isDropTarget || showAddHover || isFocusedDay -> Notee.colors.accent.copy(alpha = 0.055f).compositeOver(Notee.colors.cardBg)
                    else -> Notee.colors.cardBg
                }
            )
            .border(
                width = when {
                    isFocusedDay -> 1.75.dp
                    isToday || isDropTarget || showAddHover -> 1.25.dp
                    else -> 1.dp
                },
                color = borderColor,
                shape = RoundedCornerShape(12.dp),
            )
            .then(if (isArmed) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = cardInteraction, indication = null, onClick = onDayClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Day header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = weekdayShortLabel(date.dayOfWeek),
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isToday) Notee.colors.accent else Notee.colors.text,
                    ),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (isToday) Notee.colors.accent else Color.Transparent)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = date.day.toString(),
                        style = NoteeStyle().copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isToday) Notee.colors.onAccent else Notee.colors.textMuted,
                        ),
                    )
                }
                if (isToday && todayClockLabel != null) {
                    Text(
                        text = todayClockLabel,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.textHint,
                        ),
                    )
                }
            }
            Box(
                modifier = Modifier.height(24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (showAddHover) {
                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Notee.colors.accent.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.agenda_magnet_add_hover),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Notee.colors.accent,
                            ),
                        )
                    }
                } else {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Plus,
                        onClick = { callbacks.onOpenNewEvent(iso) },
                        tooltip = Res.string.agenda_event_dialog_new,
                        size = 24.dp,
                        iconSize = 13.dp,
                        tint = Notee.colors.textMuted,
                        modifier = Modifier.testTag("agenda_day_add_event_$iso"),
                    )
                }
            }
        }
        HorizontalDivider(color = Notee.colors.divider)

        // Middle scrollable area: Day tasks -> Attached standalone day notes -> Hourly Google Calendar timeline
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (tasks.isNotEmpty() || scheduledSubtasks.isNotEmpty()) {
                val totalTasks = tasks.size + scheduledSubtasks.size
                val doneTasks = tasks.count { it.task.done } + scheduledSubtasks.count { it.subtaskView.subtask.done }
                val allTasksDone = totalTasks > 0 && doneTasks == totalTasks
                val zoneAccent = Notee.colors.accent
                val zoneBg = if (allTasksDone) {
                    Notee.colors.insetBg
                } else {
                    zoneAccent.copy(alpha = if (Notee.colors.isDark) 0.08f else 0.065f)
                }
                val zoneBorder = if (allTasksDone) {
                    Notee.colors.divider
                } else {
                    zoneAccent.copy(alpha = if (Notee.colors.isDark) 0.24f else 0.22f)
                }
                val headerTint = if (allTasksDone) Notee.colors.textMuted else zoneAccent
                val countBadge = if (doneTasks == 0) "$totalTasks" else "$doneTasks/$totalTasks"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(zoneBg)
                        .border(0.75.dp, zoneBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 5.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = AgendaIconCheck,
                                contentDescription = null,
                                tint = headerTint,
                                modifier = Modifier.size(10.dp),
                            )
                            val zoneTitleRes = when {
                                tasks.isEmpty() && scheduledSubtasks.size == 1 -> Res.string.agenda_day_zone_subtask_singular
                                tasks.isEmpty() -> Res.string.agenda_day_zone_subtasks_plural
                                scheduledSubtasks.isEmpty() && tasks.size == 1 -> Res.string.agenda_day_zone_task_singular
                                else -> Res.string.agenda_note_picker_tasks_section
                            }
                            Text(
                                text = stringResource(zoneTitleRes).uppercase(),
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(
                                    fontSize = 9.5.sp,
                                    lineHeight = 12.sp,
                                    lineHeightStyle = LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.None,
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp,
                                    color = headerTint,
                                ),
                            )
                        }
                        Text(
                            text = countBadge,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 9.5.sp,
                                lineHeight = 12.sp,
                                lineHeightStyle = LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.None,
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = headerTint.copy(alpha = 0.85f),
                            ),
                        )
                    }
                    tasks.forEach { taskView ->
                        key(taskView.task.uuid) {
                            AgendaTaskRow(
                                taskView = taskView,
                                today = today,
                                spaceDotColor = null,
                                onToggleDone = { callbacks.onToggleTaskDone(taskView.task.uuid) },
                                onTogglePriority = { callbacks.onToggleTaskPriority(taskView.task.uuid) },
                                onLinkNote = { callbacks.onLinkNoteToTask(taskView.task.uuid) },
                                onUnlinkNote = { callbacks.onUnlinkNoteFromTask(taskView.task.uuid) },
                                onUnlinkAttachment = { callbacks.onUnlinkAttachmentFromTask(taskView.task.uuid) },
                                onUnlinkEvent = { callbacks.onUnlinkEventFromTask(taskView.task.uuid) },
                                onUnlinkTask = { callbacks.onUnlinkTaskFromTask(taskView.task.uuid) },
                                onDelete = { callbacks.onDeleteTask(taskView.task.uuid) },
                                onOpenNote = { taskView.linkedNoteId?.let(callbacks.onOpenNote) },
                                onOpenNoteId = callbacks.onOpenNote,
                                onOpenAttachment = callbacks.onOpenAttachment,
                                onOpenEvent = callbacks.onOpenLinkedEvent,
                                onEditEvent = callbacks.onEditLinkedEvent,
                                onOpenTask = callbacks.onOpenLinkedTask,
                                onEditTask = callbacks.onEditLinkedTask,
                                onEdit = { callbacks.onEditBoardTask(taskView) },
                                onJumpToDate = callbacks.onJumpToDate,
                                onFocusSubtaskInCalendar = { subId, subDate ->
                                    callbacks.onFocusTaskInCalendar(taskView.task.uuid, subDate.toIso(), subId)
                                },
                                isFocused = focusTarget?.dateIso == iso &&
                                    focusTarget.taskUuid == taskView.task.uuid &&
                                    focusTarget.subtaskId == null,
                                focusNonce = focusTarget?.nonce ?: 0L,
                                hoverDelayMillis = hoverDelayMillis,
                                onToggleSubtask = { subId -> callbacks.onToggleBoardSubtask(taskView.task.uuid, subId) },
                                onRenameSubtask = { subId, newTitle -> callbacks.onRenameBoardSubtask(taskView.task.uuid, subId, newTitle) },
                                onDeleteSubtask = { subId -> callbacks.onDeleteBoardSubtask(taskView.task.uuid, subId) },
                                onLinkSubtaskNote = { subId -> callbacks.onLinkNoteToSubtask(taskView.task.uuid, subId) },
                                onUnlinkSubtaskNote = { subId -> callbacks.onUnlinkNoteFromSubtask(taskView.task.uuid, subId) },
                                onUnlinkSubtaskAttachment = { subId -> callbacks.onUnlinkAttachmentFromSubtask(taskView.task.uuid, subId) },
                                onUnlinkSubtaskEvent = { subId -> callbacks.onUnlinkEventFromSubtask(taskView.task.uuid, subId) },
                                onUnlinkSubtaskTask = { subId -> callbacks.onUnlinkTaskFromSubtask(taskView.task.uuid, subId) },
                                onClearSubtaskDate = { subId -> callbacks.onSetSubtaskDueDate(taskView.task.uuid, subId, null) },
                                expanded = taskView.task.uuid in expandedDayTaskUuids,
                                onToggleExpanded = { onToggleDayTaskExpanded(taskView.task.uuid) },
                                onExpandedCoordinatesKnown = { coords -> onExpandedCardCoordinatesKnown("day:${taskView.task.uuid}", coords) },
                            )
                        }
                    }
                    scheduledSubtasks.forEach { item ->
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
                                isFocused = focusTarget?.dateIso == iso &&
                                    focusTarget.taskUuid == item.parentTaskUuid &&
                                    focusTarget.subtaskId == item.subtaskView.subtask.id,
                                focusNonce = focusTarget?.nonce ?: 0L,
                                hoverDelayMillis = hoverDelayMillis,
                                dragEnabled = true,
                                onDragStart = { coords, offset -> onScheduledSubtaskDragStart(item, coords, offset) },
                                onDragMove = onScheduledSubtaskDragMove,
                                onDragEnd = onScheduledSubtaskDragEnd,
                                onDragCancel = onScheduledSubtaskDragCancel,
                            )
                        }
                    }
                }
                HorizontalDivider(color = Notee.colors.divider)
            }
            if (dayNotes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayNotes.forEach { noteView ->
                        AgendaDayNoteRow(
                            view = noteView,
                            spaceDotColor = null,
                            onOpen = { noteView.noteId?.let(callbacks.onOpenNote) },
                            onDetach = { callbacks.onDetachDayNote(noteView.pinned.uuid) },
                            hoverDelayMillis = hoverDelayMillis,
                        )
                    }
                }
                HorizontalDivider(color = Notee.colors.divider)
            }

            AgendaDayHourlyTimeline(
                date = date,
                events = events,
                isToday = isToday,
                compact = true,
                hourHeight = 30.dp,
                spaceById = spaceById,
                defaultAccent = defaultAccent,
                onEditEvent = callbacks.onEditEvent,
                onOpenNote = callbacks.onOpenNote,
                onHourClick = if (isArmed) null else { hour -> callbacks.onOpenNewEventAt(iso, hour) },
                nowMillis = nowMillis,
                focusTarget = focusTarget,
                hoverDelayMillis = hoverDelayMillis,
            )
        }

        // Bottom horizon: Magnets
        if (magnets.isNotEmpty() || isDropTarget) {
            HorizontalDivider(color = Notee.colors.divider)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                magnets.forEach { inst ->
                    AgendaPlacedMagnetChip(
                        view = inst,
                        showDetail = false,
                        spaceDotColor = null,
                        onToggleDone = { callbacks.onToggleMagnetDone(inst.instance.uuid) },
                        onEditDetail = { callbacks.onEditMagnetDetail(inst) },
                        onToggleRepeat = { callbacks.onToggleMagnetRepeat(inst) },
                        onPromoteToEvent = { callbacks.onPromoteMagnetToEvent(inst) },
                        onRemove = { callbacks.onDeleteMagnetInstance(inst.instance.uuid) },
                        hoverDelayMillis = hoverDelayMillis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaListDayRow(
    date: AgendaDate,
    isToday: Boolean,
    isSelected: Boolean,
    isArmed: Boolean,
    isDropTarget: Boolean,
    events: List<AgendaCalendarEventView>,
    tasks: List<AgendaTaskView>,
    daySubtasks: List<AgendaScheduledSubtaskView> = emptyList(),
    dayNotes: List<AgendaPinnedNoteView>,
    magnets: List<AgendaMagnetInstanceView>,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    onCoordinatesKnown: (LayoutCoordinates) -> Unit,
    onRowClick: () -> Unit,
    isFocused: Boolean = false,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
    callbacks: AgendaUiCallbacks,
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val isRowHovered by rowInteraction.collectIsHoveredAsState()
    val showAddHover = isArmed && isRowHovered
    val rowBg = when {
        isDropTarget || isFocused -> Notee.colors.accent.copy(alpha = 0.12f)
        showAddHover -> Notee.colors.accent.copy(alpha = 0.08f)
        isSelected -> Notee.colors.accent.copy(alpha = 0.07f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onCoordinatesKnown(it) }
            .background(rowBg)
            .then(
                when {
                    isDropTarget || showAddHover || isFocused -> Modifier.border(1.25.dp, Notee.colors.accent)
                    isArmed -> Modifier.border(1.dp, Notee.colors.accent.copy(alpha = 0.5f))
                    else -> Modifier
                }
            )
            .then(if (isArmed) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = rowInteraction, indication = null, onClick = onRowClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Left: Day badge
        Row(
            modifier = Modifier.width(96.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            isToday -> Notee.colors.accent
                            isSelected -> Notee.colors.accent.copy(alpha = 0.18f)
                            else -> Notee.colors.insetBg
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = date.day.toString(),
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isToday -> Notee.colors.onAccent
                            isSelected -> Notee.colors.accent
                            else -> Notee.colors.text
                        },
                    ),
                )
            }
            Column {
                Text(
                    text = weekdayShortLabel(date.dayOfWeek),
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isToday) Notee.colors.accent else Notee.colors.text,
                    ),
                )
                val openCount = tasks.count { !it.task.done } + daySubtasks.count { !it.subtaskView.subtask.done }
                Text(
                    text = when {
                        showAddHover -> stringResource(Res.string.agenda_magnet_add_hover)
                        openCount > 0 -> stringResource(Res.string.agenda_tasks_count_short, openCount)
                        events.isEmpty() && magnets.isEmpty() && dayNotes.isEmpty() && daySubtasks.isEmpty() -> stringResource(Res.string.agenda_day_free)
                        else -> ""
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        fontWeight = if (showAddHover) FontWeight.Medium else FontWeight.Normal,
                        color = if (showAddHover) Notee.colors.accent else Notee.colors.textMuted,
                    ),
                )
            }
        }

        // Middle: Events + Tasks
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            events.forEach { ev ->
                val stripe = parseHexColorOrNull(ev.event.colorHex) ?: Notee.colors.accent
                val startShort = AgendaDate.startTimeShort(ev.event.startEpochMs, ev.event.allDay)
                var titleTruncated by remember(ev.event.eventId, ev.event.title) { mutableStateOf(false) }
                var noteBadgeHovered by remember(ev.event.eventId) { mutableStateOf(false) }
                val showEventHover = titleTruncated || !ev.event.allDay || !ev.event.location.isNullOrBlank() || ev.linkedNoteTitle != null
                AgendaHoverInfoBox(
                    enabled = showEventHover,
                    suppressed = noteBadgeHovered,
                    delayMillis = hoverDelayMillis,
                    popupTestTag = "agenda_list_event_hover_${ev.event.eventId}",
                    popupContent = { AgendaEventHoverCardContent(eventView = ev, stripeColor = stripe) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Notee.colors.insetBg)
                            .border(0.5.dp, Notee.colors.divider, RoundedCornerShape(7.dp))
                            .clickable { callbacks.onEditEvent(ev) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Box(Modifier.width(3.dp).height(12.dp).clip(RoundedCornerShape(2.dp)).background(stripe))
                        if (startShort.isNotEmpty()) {
                            Text(
                                text = startShort,
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                            )
                        }
                        Text(
                            text = ev.event.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { titleTruncated = it.hasVisualOverflow },
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                        )
                        if (ev.linkedNoteTitle != null) {
                            AgendaEventLinkedNoteIconBadge(
                                title = ev.linkedNoteTitle,
                                iconKey = ev.linkedNoteIcon,
                                enabled = ev.linkedNoteId != null,
                                accentBorderColor = stripe,
                                onClick = { ev.linkedNoteId?.let(callbacks.onOpenNote) },
                                onHoveredChange = { noteBadgeHovered = it },
                                modifier = Modifier.testTag("agenda_list_event_note_link_${ev.event.eventId}"),
                            )
                        }
                    }
                }
            }
            tasks.take(2).forEach { tv ->
                val done = tv.task.done
                val railColor = if (done) Notee.colors.textHint else Notee.colors.accent
                val pillBg = if (Notee.colors.isDark) {
                    Color.White.copy(alpha = if (done) 0.03f else 0.06f).compositeOver(Notee.colors.cardBg)
                } else {
                    if (done) Notee.colors.insetBg else Notee.colors.cardBg
                }
                val pillBorder = when {
                    done -> Notee.colors.divider
                    tv.task.priority -> Notee.colors.accent.copy(alpha = 0.55f)
                    else -> Notee.colors.accent.copy(alpha = 0.30f)
                }
                var titleTruncated by remember(tv.task.uuid, tv.task.title) { mutableStateOf(false) }
                AgendaHoverInfoBox(
                    enabled = titleTruncated,
                    delayMillis = hoverDelayMillis,
                    popupTestTag = "agenda_list_task_hover_${tv.task.uuid}",
                    popupContent = { AgendaSimpleHoverCardContent(title = tv.task.title, accentColor = railColor) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .alpha(if (done) 0.72f else 1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(pillBg)
                            .border(0.75.dp, pillBorder, RoundedCornerShape(6.dp))
                            .agendaTaskLeftRail(color = railColor, dashed = false)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { callbacks.onToggleTaskDone(tv.task.uuid) }
                            .padding(start = 10.5.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        AgendaCheckboxBox(done = tv.task.done, priority = tv.task.priority)
                        Text(
                            text = tv.task.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { titleTruncated = it.hasVisualOverflow },
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = when {
                                    done -> FontWeight.Normal
                                    tv.task.priority -> FontWeight.SemiBold
                                    else -> FontWeight.Medium
                                },
                                textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (done) Notee.colors.textMuted else Notee.colors.text,
                            ),
                        )
                    }
                }
            }
            daySubtasks.take(2).forEach { item ->
                val sub = item.subtaskView.subtask
                val done = sub.done
                val railColor = if (done) Notee.colors.textHint else Notee.colors.accent
                val pillBg = if (Notee.colors.isDark) {
                    Color.White.copy(alpha = if (done) 0.03f else 0.055f).compositeOver(Notee.colors.cardBg)
                } else {
                    if (done) Notee.colors.insetBg else Notee.colors.cardBg
                }
                val pillBorder = if (done) Notee.colors.divider else Notee.colors.accent.copy(alpha = 0.26f)
                AgendaHoverInfoBox(
                    enabled = true,
                    delayMillis = hoverDelayMillis,
                    popupTestTag = "agenda_list_subtask_hover_${sub.id}",
                    popupContent = {
                        AgendaSimpleHoverCardContent(
                            title = sub.title,
                            subtitle = "↳ ${item.parentTaskTitle}",
                            accentColor = railColor,
                        )
                    },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .alpha(if (done) 0.72f else 1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(pillBg)
                            .border(0.75.dp, pillBorder, RoundedCornerShape(6.dp))
                            .agendaTaskLeftRail(color = railColor, dashed = true)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { callbacks.onToggleBoardSubtask(item.parentTaskUuid, sub.id) }
                            .padding(start = 10.5.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        AgendaSubtaskCheckbox(checked = sub.done, size = 12.dp, cornerRadius = 3.dp, accentOutline = true)
                        Text(
                            text = sub.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = if (done) FontWeight.Normal else FontWeight.Medium,
                                textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (done) Notee.colors.textMuted else Notee.colors.text,
                            ),
                        )
                    }
                }
            }
            dayNotes.take(2).forEach { nv ->
                var noteTruncated by remember(nv.pinned.uuid, nv.title) { mutableStateOf(false) }
                AgendaHoverInfoBox(
                    enabled = noteTruncated,
                    delayMillis = hoverDelayMillis,
                    popupTestTag = "agenda_list_note_hover_${nv.pinned.uuid}",
                    popupContent = { AgendaSimpleHoverCardContent(title = nv.title) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Notee.colors.cardBg)
                            .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(7.dp))
                            .clickable(enabled = !nv.isLockedOrMissing) { nv.noteId?.let(callbacks.onOpenNote) }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = nv.noteIcon?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription,
                            contentDescription = null,
                            tint = Notee.colors.accent,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = nv.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { noteTruncated = it.hasVisualOverflow },
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (nv.isLockedOrMissing) Notee.colors.textMuted else Notee.colors.text,
                            ),
                        )
                    }
                }
            }
        }

        // Right: Magnets
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            magnets.forEach { inst ->
                AgendaPlacedMagnetChip(
                    view = inst,
                    showDetail = false,
                    spaceDotColor = null,
                    onToggleDone = { callbacks.onToggleMagnetDone(inst.instance.uuid) },
                    onEditDetail = { callbacks.onEditMagnetDetail(inst) },
                    onToggleRepeat = { callbacks.onToggleMagnetRepeat(inst) },
                    onPromoteToEvent = { callbacks.onPromoteMagnetToEvent(inst) },
                    onRemove = { callbacks.onDeleteMagnetInstance(inst.instance.uuid) },
                    hoverDelayMillis = hoverDelayMillis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaFocusDayPanel(
    date: AgendaDate,
    today: AgendaDate = date,
    isToday: Boolean,
    nowMillis: Long,
    snapshot: AgendaWeekSnapshot,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    expandedDayTaskUuids: Set<String> = emptySet(),
    onToggleDayTaskExpanded: (String) -> Unit = {},
    onExpandedCardCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    callbacks: AgendaUiCallbacks,
    focusTarget: AgendaCalendarFocusTarget? = null,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
) {
    val iso = date.toIso()
    val events = snapshot.eventsByDay[iso].orEmpty()
    val tasks = snapshot.dayTasksByDay[iso].orEmpty()
    val scheduledSubtasks = snapshot.daySubtasksByDay[iso].orEmpty()
    val dayNotes = snapshot.dayNotesByDay[iso].orEmpty()
    val magnets = snapshot.magnetInstancesByDay[iso].orEmpty()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = "${weekdayFullLabel(date.dayOfWeek)} ${date.day} ${monthShortLabel(date.month)}",
                style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
            )
            Text(
                text = stringResource(Res.string.agenda_focus_detail_subtitle),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
            )
        }
        Text(
            text = stringResource(Res.string.agenda_new_event_short),
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(Notee.colors.accent.copy(alpha = 0.13f))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable { callbacks.onOpenNewEvent(iso) }
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }

    // Events
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Notee.colors.insetBg)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(Res.string.agenda_google_calendar_title),
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
        )
        AgendaDayHourlyTimeline(
            date = date,
            events = events,
            isToday = isToday,
            compact = false,
            hourHeight = 46.dp,
            spaceById = spaceById,
            defaultAccent = defaultAccent,
            onEditEvent = callbacks.onEditEvent,
            onOpenNote = callbacks.onOpenNote,
            onHourClick = { hour -> callbacks.onOpenNewEventAt(iso, hour) },
            nowMillis = nowMillis,
            focusTarget = focusTarget,
            hoverDelayMillis = hoverDelayMillis,
        )
    }

    // Day tasks (only shown when scheduled board tasks/subtasks or existing day tasks are on this date)
    if (tasks.isNotEmpty() || scheduledSubtasks.isNotEmpty()) {
        val totalTasks = tasks.size + scheduledSubtasks.size
        val doneTasks = tasks.count { it.task.done } + scheduledSubtasks.count { it.subtaskView.subtask.done }
        val allTasksDone = totalTasks > 0 && doneTasks == totalTasks
        val zoneBg = if (allTasksDone) {
            Notee.colors.insetBg
        } else {
            Notee.colors.accent.copy(alpha = if (Notee.colors.isDark) 0.08f else 0.065f)
        }
        val zoneBorder = if (allTasksDone) {
            Notee.colors.divider
        } else {
            Notee.colors.accent.copy(alpha = if (Notee.colors.isDark) 0.24f else 0.22f)
        }
        val headerTint = if (allTasksDone) Notee.colors.textMuted else Notee.colors.accent
        val countBadge = if (doneTasks == 0) "$totalTasks" else "$doneTasks/$totalTasks"
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(zoneBg)
                .border(0.75.dp, zoneBorder, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = AgendaIconCheck,
                        contentDescription = null,
                        tint = headerTint,
                        modifier = Modifier.size(11.dp),
                    )
                    val listZoneTitleRes = when {
                        tasks.isEmpty() && scheduledSubtasks.size == 1 -> Res.string.agenda_day_zone_subtask_singular
                        tasks.isEmpty() -> Res.string.agenda_day_zone_subtasks_plural
                        else -> Res.string.agenda_day_tasks_title
                    }
                    Text(
                        text = stringResource(listZoneTitleRes),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = headerTint),
                    )
                }
                Text(
                    text = countBadge,
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = headerTint.copy(alpha = 0.85f)),
                )
            }
            tasks.forEach { tv ->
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
                        isFocused = focusTarget?.dateIso == iso &&
                            focusTarget.taskUuid == tv.task.uuid &&
                            focusTarget.subtaskId == null,
                        focusNonce = focusTarget?.nonce ?: 0L,
                        hoverDelayMillis = hoverDelayMillis,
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
                        onToggleExpanded = { onToggleDayTaskExpanded(tv.task.uuid) },
                        onExpandedCoordinatesKnown = { coords -> onExpandedCardCoordinatesKnown("day:${tv.task.uuid}", coords) },
                    )
                }
            }
            scheduledSubtasks.forEach { item ->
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
                        isFocused = focusTarget?.dateIso == iso &&
                            focusTarget.taskUuid == item.parentTaskUuid &&
                            focusTarget.subtaskId == item.subtaskView.subtask.id,
                        focusNonce = focusTarget?.nonce ?: 0L,
                        hoverDelayMillis = hoverDelayMillis,
                    )
                }
            }
        }
    }

    // Day notes (standalone notes attached to this day)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Notee.colors.insetBg)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.agenda_day_notes_title),
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
            Text(
                text = "+",
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { callbacks.onOpenAttachDayNote(iso) }.padding(horizontal = 4.dp),
            )
        }
        if (dayNotes.isEmpty()) {
            Text(
                text = stringResource(Res.string.agenda_day_notes_empty),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
            )
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                dayNotes.forEach { noteView ->
                    AgendaPinnedNoteChip(
                        view = noteView,
                        spaceDotColor = null,
                        onOpen = { noteView.noteId?.let(callbacks.onOpenNote) },
                        onUnpin = { callbacks.onDetachDayNote(noteView.pinned.uuid) },
                        removeLabelRes = Res.string.agenda_menu_detach_day_note,
                    )
                }
            }
        }
    }

    // Magnets
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Notee.colors.insetBg)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(Res.string.agenda_magnets_day_title),
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
        )
        if (magnets.isEmpty()) {
            Text(
                text = stringResource(Res.string.agenda_magnets_drop_hint),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
            )
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                magnets.forEach { inst ->
                    AgendaPlacedMagnetChip(
                        view = inst,
                        showDetail = true,
                        spaceDotColor = null,
                        onToggleDone = { callbacks.onToggleMagnetDone(inst.instance.uuid) },
                        onEditDetail = { callbacks.onEditMagnetDetail(inst) },
                        onToggleRepeat = { callbacks.onToggleMagnetRepeat(inst) },
                        onPromoteToEvent = { callbacks.onPromoteMagnetToEvent(inst) },
                        onRemove = { callbacks.onDeleteMagnetInstance(inst.instance.uuid) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaBottomWeekStrip(
    snapshot: AgendaWeekSnapshot,
    stripOpen: Boolean,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    callbacks: AgendaUiCallbacks,
    today: AgendaDate = AgendaDate.today(),
    boardHeightDp: Float = DEFAULT_AGENDA_BOARD_HEIGHT_DP,
    onBoardHeightChange: (Float) -> Unit = {},
) {
    AgendaBoardPanel(
        snapshot = snapshot,
        today = today,
        stripOpen = stripOpen,
        boardHeightDp = boardHeightDp,
        onBoardHeightChange = onBoardHeightChange,
        hoveredDropStatus = null,
        onColumnCoordinatesKnown = { _, _ -> },
        onTaskDragStart = { _, _, _ -> },
        onTaskDragMove = { _, _ -> },
        onTaskDragEnd = {},
        onTaskDragCancel = {},
        callbacks = callbacks,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaThisWeekVerticalPanel(
    snapshot: AgendaWeekSnapshot,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    callbacks: AgendaUiCallbacks,
    today: AgendaDate = AgendaDate.today(),
) {
    AgendaBoardCompactPanel(
        snapshot = snapshot,
        today = today,
        callbacks = callbacks,
    )
}

@Composable
fun AgendaEventRow(
    eventView: AgendaCalendarEventView,
    compact: Boolean,
    spaceDotColor: Color?,
    onClick: () -> Unit,
    onOpenNote: () -> Unit,
) {
    val ev = eventView.event
    val stripeColor = parseHexColorOrNull(ev.colorHex) ?: spaceDotColor ?: Notee.colors.accent
    val timeLabel = if (ev.allDay) {
        stringResource(Res.string.agenda_all_day)
    } else if (compact) {
        AgendaDate.startTimeShort(ev.startEpochMs, ev.allDay)
    } else {
        AgendaDate.formatTimeRange(ev.startEpochMs, ev.endEpochMs, ev.allDay)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .border(0.5.dp, Notee.colors.divider, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(stripeColor),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = timeLabel,
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                )
                if (spaceDotColor != null) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(spaceDotColor))
                }
            }
            Text(
                text = ev.title,
                maxLines = if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
            if (eventView.linkedNoteTitle != null) {
                Text(
                    text = "↗ ${eventView.linkedNoteTitle}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.accent),
                    modifier = Modifier.clickable(onClick = onOpenNote),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaTaskRow(
    taskView: AgendaTaskView,
    spaceDotColor: Color?,
    onToggleDone: () -> Unit,
    onTogglePriority: () -> Unit,
    onLinkNote: () -> Unit,
    onUnlinkNote: () -> Unit,
    onUnlinkAttachment: () -> Unit = {},
    onUnlinkEvent: () -> Unit = {},
    onUnlinkTask: () -> Unit = {},
    onDelete: () -> Unit,
    onOpenNote: () -> Unit,
    today: AgendaDate? = null,
    onOpenNoteId: (Long) -> Unit = {},
    onOpenAttachment: (AgendaResolvedAttachmentInfo) -> Unit = {},
    onOpenEvent: (AgendaResolvedEventInfo) -> Unit = {},
    onEditEvent: (AgendaResolvedEventInfo) -> Unit = {},
    onOpenTask: (AgendaResolvedTaskInfo) -> Unit = {},
    onEditTask: (AgendaResolvedTaskInfo) -> Unit = {},
    onEdit: (() -> Unit)? = null,
    onJumpToDate: (AgendaDate) -> Unit = {},
    onFocusSubtaskInCalendar: ((String, AgendaDate) -> Unit)? = null,
    isFocused: Boolean = false,
    focusNonce: Long = 0L,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
    onToggleSubtask: (String) -> Unit = {},
    onRenameSubtask: (String, String) -> Unit = { _, _ -> },
    onDeleteSubtask: (String) -> Unit = {},
    onLinkSubtaskNote: ((String) -> Unit)? = null,
    onUnlinkSubtaskNote: ((String) -> Unit)? = null,
    onUnlinkSubtaskAttachment: ((String) -> Unit)? = null,
    onUnlinkSubtaskEvent: ((String) -> Unit)? = null,
    onUnlinkSubtaskTask: ((String) -> Unit)? = null,
    onClearSubtaskDate: ((String) -> Unit)? = null,
    expanded: Boolean? = null,
    onToggleExpanded: (() -> Unit)? = null,
    onExpandedCoordinatesKnown: (LayoutCoordinates?) -> Unit = {},
    alwaysShowSubtaskActions: Boolean = false,
    comfortable: Boolean = false,
) {
    val task = taskView.task
    val subtaskViews = taskView.subtaskViews
    val subtasks = taskView.subtasks
    val subtaskPercent = taskView.subtaskCompletionPercent
    val allNotes = taskView.allLinkedNotes
    val allEvents = taskView.allLinkedEvents
    val allTasks = taskView.allLinkedTasks
    val directAttachment = taskView.linkedAttachment
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }
    var localSubstepsOpen by remember(task.uuid) { mutableStateOf(false) }
    val substepsOpen = expanded ?: localSubstepsOpen
    var editingSubtaskId by remember(task.uuid) { mutableStateOf<String?>(null) }
    var editingSubtaskDraft by remember(task.uuid) { mutableStateOf(TextFieldValue("")) }
    var rowCoords by remember(task.uuid) { mutableStateOf<LayoutCoordinates?>(null) }
    val currentSubstepsOpen by rememberUpdatedState(substepsOpen)
    val showTrailingBadges = spaceDotColor != null || (task.priority && !task.done)

    val toggleSubsteps = {
        if (onToggleExpanded != null) {
            onToggleExpanded()
        } else {
            localSubstepsOpen = !localSubstepsOpen
        }
    }

    val commitEditingSubtask = {
        val activeId = editingSubtaskId
        if (activeId != null) {
            val clean = editingSubtaskDraft.text.trim()
            val original = subtasks.firstOrNull { it.id == activeId }?.title
            editingSubtaskId = null
            if (clean.isNotEmpty() && clean != original) {
                onRenameSubtask(activeId, clean)
            }
        }
    }

    LaunchedEffect(substepsOpen) {
        if (!substepsOpen) {
            commitEditingSubtask()
            editingSubtaskId = null
        }
    }

    DisposableEffect(task.uuid, substepsOpen) {
        if (!substepsOpen) {
            onExpandedCoordinatesKnown(null)
        } else {
            rowCoords?.takeIf { it.isAttached }?.let(onExpandedCoordinatesKnown)
        }
        onDispose {
            onExpandedCoordinatesKnown(null)
        }
    }

    val cardStyle = resolveAgendaTaskCardStyle(
        done = task.done,
        priority = task.priority,
        highlighted = isFocused || substepsOpen || hovered || menuOpen,
        hoveredOrMenu = hovered || menuOpen,
    )
    val rowBringIntoView = remember(task.uuid) { BringIntoViewRequester() }
    LaunchedEffect(isFocused, focusNonce) {
        if (isFocused) {
            rowBringIntoView.bringIntoView()
        }
    }
    var isTitleTruncated by remember(task.uuid, task.title) { mutableStateOf(false) }
    val metaTruncatedByKey = remember(task.uuid) { mutableStateMapOf<String, Boolean>() }
    val isMetaTruncated = metaTruncatedByKey.values.any { it }
    val actionsInteraction = remember(task.uuid) { MutableInteractionSource() }
    val actionsHovered by actionsInteraction.collectIsHoveredAsState()

    val cardShape = RoundedCornerShape(if (comfortable) 9.dp else 6.dp)
    AgendaHoverInfoBox(
        enabled = isTitleTruncated || isMetaTruncated,
        suppressed = menuOpen || actionsHovered,
        delayMillis = hoverDelayMillis,
        popupTestTag = "agenda_day_task_hover_${task.uuid}",
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(rowBringIntoView),
        popupContent = {
            val hoverMeta = buildList {
                allNotes.forEach { ref ->
                    add(Triple(ref.icon?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription, ref.title, Notee.colors.accent))
                }
                directAttachment?.let { att ->
                    add(Triple(agendaAttachmentIcon(att.extension), att.displayName, Notee.colors.accent))
                }
                allEvents.forEach { evRef ->
                    val evTint = parseHexColorOrNull(evRef.event.colorHex) ?: Notee.colors.accent
                    add(Triple(AgendaIconCalendar, evRef.event.title, evTint))
                }
                allTasks.forEach { taskRef ->
                    add(Triple(AgendaIconTaskLink, taskRef.task.title, Notee.colors.accent))
                }
            }
            AgendaSimpleHoverCardContent(
                title = task.title,
                accentColor = cardStyle.railColor,
                metaLines = hoverMeta,
            )
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("agenda_day_task_${task.uuid}")
                .onGloballyPositioned { coords ->
                    rowCoords = coords
                    if (currentSubstepsOpen) {
                        onExpandedCoordinatesKnown(coords)
                    }
                }
                .alpha(if (task.done) 0.72f else 1f)
                .clip(cardShape)
                .background(
                    if (isFocused) Notee.colors.accent.copy(alpha = 0.10f).compositeOver(cardStyle.bg)
                    else cardStyle.bg
                )
                .border(
                    width = when {
                        isFocused -> 1.75.dp
                        (task.priority && !task.done) || substepsOpen || hovered || menuOpen -> 1.dp
                        else -> 0.75.dp
                    },
                    color = if (isFocused) Notee.colors.accent else cardStyle.border,
                    shape = cardShape,
                )
                .agendaTaskLeftRail(color = cardStyle.railColor, dashed = false)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = interaction, indication = null, onClick = onToggleDone)
                .padding(
                    start = if (comfortable) 13.dp else 10.5.dp,
                    end = if (comfortable) 10.dp else 7.dp,
                    top = if (comfortable) 10.dp else 6.dp,
                    bottom = if (comfortable) 10.dp else 6.dp,
                ),
        ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(if (comfortable) 6.dp else 4.dp),
        ) {
            val actionReservedEnd = if (alwaysShowSubtaskActions) {
                if (onEdit != null) (if (comfortable) 60.dp else 38.dp) else (if (comfortable) 32.dp else 20.dp)
            } else {
                0.dp
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (comfortable) 22.dp else 16.dp)
                    .padding(end = actionReservedEnd),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(if (comfortable) 9.dp else 6.dp),
            ) {
                Box(modifier = Modifier.height(if (comfortable) 20.dp else 16.dp), contentAlignment = Alignment.Center) {
                    AgendaCheckboxBox(done = task.done, priority = task.priority, size = if (comfortable) 17.dp else 14.dp)
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = task.title,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { isTitleTruncated = it.hasVisualOverflow },
                        style = NoteeStyle().copy(
                            fontSize = if (comfortable) 14.5.sp else 12.sp,
                            lineHeight = if (comfortable) 20.sp else 16.sp,
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.None,
                            ),
                            fontWeight = when {
                                task.done -> FontWeight.Normal
                                task.priority -> FontWeight.SemiBold
                                else -> FontWeight.Medium
                            },
                            textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (task.done) Notee.colors.textMuted else Notee.colors.text,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    if (showTrailingBadges) {
                        Row(
                            modifier = Modifier
                                .height(16.dp)
                                .alpha(if (hovered || menuOpen || alwaysShowSubtaskActions) 0f else 1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (spaceDotColor != null) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(spaceDotColor))
                            }
                            if (task.priority && !task.done) {
                                Icon(
                                    imageVector = AgendaIconUrgent,
                                    contentDescription = null,
                                    tint = Notee.colors.accent.copy(alpha = 0.85f),
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
            }
            val hasTaskDetails = subtaskPercent != null ||
                (substepsOpen && subtaskViews.isNotEmpty()) ||
                allNotes.isNotEmpty() || directAttachment != null ||
                allEvents.isNotEmpty() || allTasks.isNotEmpty()
            if (hasTaskDetails) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (subtaskPercent != null) {
                    val subtaskRowInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .testTag("agenda_day_subtasks_pill_${task.uuid}")
                            .clickable(
                                interactionSource = subtaskRowInteraction,
                                indication = null,
                                onClick = toggleSubsteps,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (comfortable) 8.dp else 6.dp),
                    ) {
                        AgendaSubtaskProgressBar(
                            percent = subtaskPercent,
                            height = if (comfortable) 4.dp else 2.5.dp,
                            modifier = Modifier.weight(1f),
                        )
                        AgendaSubtaskPercentPill(
                            percent = subtaskPercent,
                            expanded = substepsOpen,
                            onClick = toggleSubsteps,
                            comfortable = comfortable,
                        )
                    }
                    val nextSubtaskView = if (!task.done && !substepsOpen) {
                        subtaskViews.firstOrNull { !it.subtask.done }
                    } else {
                        null
                    }
                    if (nextSubtaskView != null) {
                        val nextSub = nextSubtaskView.subtask
                        AgendaNextSubtaskPreviewRow(
                            subtaskView = nextSubtaskView,
                            today = today,
                            showDueDate = nextSub.dueDateIso != null && nextSub.dueDateIso != task.dateIso,
                            onToggleDone = { onToggleSubtask(nextSub.id) },
                            onJumpToDueDate = { d ->
                                onFocusSubtaskInCalendar?.invoke(nextSub.id, d) ?: onJumpToDate(d)
                            },
                            comfortable = comfortable,
                            tagPrefix = "agenda_day",
                            parentTaskUuid = task.uuid,
                        )
                    }
                }
                if (substepsOpen && subtaskViews.isNotEmpty()) {
                    val taskRowBg = cardStyle.compositeBg
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
                    ) {
                        subtaskViews.forEach { sv ->
                            val st = sv.subtask
                            key(st.id) {
                                AgendaInlineSubtaskRow(
                                    subtaskView = sv,
                                    today = today,
                                    isEditing = editingSubtaskId == st.id,
                                    editDraft = editingSubtaskDraft,
                                    onEditDraftChange = { editingSubtaskDraft = it },
                                    onStartEdit = {
                                        commitEditingSubtask()
                                        editingSubtaskId = st.id
                                        editingSubtaskDraft = TextFieldValue(
                                            text = st.title,
                                            selection = TextRange(st.title.length),
                                        )
                                    },
                                    onCommitEdit = commitEditingSubtask,
                                    onCancelEdit = { editingSubtaskId = null },
                                    onToggle = { onToggleSubtask(st.id) },
                                    onDelete = {
                                        if (editingSubtaskId == st.id) editingSubtaskId = null
                                        onDeleteSubtask(st.id)
                                    },
                                    onLinkNote = onLinkSubtaskNote?.let { cb -> { cb(st.id) } },
                                    onUnlinkNote = onUnlinkSubtaskNote?.let { cb -> { cb(st.id) } },
                                    onUnlinkAttachment = onUnlinkSubtaskAttachment?.let { cb -> { cb(st.id) } },
                                    onUnlinkEvent = onUnlinkSubtaskEvent?.let { cb -> { cb(st.id) } },
                                    onUnlinkTask = onUnlinkSubtaskTask?.let { cb -> { cb(st.id) } },
                                    onOpenNote = onOpenNoteId,
                                    onOpenAttachment = onOpenAttachment,
                                    onOpenEvent = onOpenEvent,
                                    onEditEvent = onEditEvent,
                                    onOpenTask = onOpenTask,
                                    onEditTask = onEditTask,
                                    onJumpToDate = { d ->
                                        onFocusSubtaskInCalendar?.invoke(st.id, d) ?: onJumpToDate(d)
                                    },
                                    onClearDate = onClearSubtaskDate?.let { cb -> { cb(st.id) } },
                                    rowTagPrefix = "agenda_day_subtask",
                                    rowBaseBg = taskRowBg,
                                    alwaysShowActions = alwaysShowSubtaskActions,
                                    checkboxSize = if (comfortable) 16.dp else 12.dp,
                                    checkboxCornerRadius = if (comfortable) 4.5.dp else 3.dp,
                                    fontSize = if (comfortable) 13.5.sp else 11.sp,
                                    lineHeight = if (comfortable) 19.sp else 14.sp,
                                    verticalAlignment = Alignment.Top,
                                    checkboxContainerHeight = if (comfortable) 22.dp else 18.dp,
                                    comfortable = comfortable,
                                )
                            }
                        }
                    }
                }
                if (allNotes.isNotEmpty() || directAttachment != null || allEvents.isNotEmpty() || allTasks.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        allNotes.forEach { ref ->
                            Text(
                                text = "↗ ${ref.title}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { metaTruncatedByKey["note:${ref.noteUuid}"] = it.hasVisualOverflow },
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.accent),
                                modifier = Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable {
                                        if (ref.noteId != null) onOpenNoteId(ref.noteId) else onOpenNote()
                                    },
                            )
                        }
                        if (directAttachment != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onOpenAttachment(directAttachment) },
                            ) {
                                Icon(
                                    imageVector = agendaAttachmentIcon(directAttachment.extension),
                                    contentDescription = null,
                                    tint = Notee.colors.accent,
                                    modifier = Modifier.size(10.dp),
                                )
                                Text(
                                    text = directAttachment.displayName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { metaTruncatedByKey["att:${directAttachment.storedName}"] = it.hasVisualOverflow },
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.accent),
                                )
                            }
                        }
                        allEvents.forEach { evRef ->
                            val ev = evRef.event
                            val evTint = parseHexColorOrNull(ev.colorHex) ?: Notee.colors.accent
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onOpenEvent(ev) },
                            ) {
                                Icon(
                                    imageVector = AgendaIconCalendar,
                                    contentDescription = null,
                                    tint = evTint,
                                    modifier = Modifier.size(10.dp),
                                )
                                Text(
                                    text = ev.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { metaTruncatedByKey["ev:${ev.eventId}"] = it.hasVisualOverflow },
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = evTint),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (ev.eventEntity != null) {
                                    NoteeIconButton(
                                        icon = ActionbarIconPack.Pencil,
                                        onClick = { onEditEvent(ev) },
                                        tooltip = Res.string.agenda_event_dialog_edit,
                                        size = 13.dp,
                                        iconSize = 8.5.dp,
                                        tint = evTint.copy(alpha = if (hovered || alwaysShowSubtaskActions) 0.95f else 0.50f),
                                        canFocus = false,
                                        modifier = Modifier.testTag("agenda_day_task_edit_event_${ev.eventId}"),
                                    )
                                }
                            }
                        }
                        allTasks.forEach { taskRef ->
                            val linkedT = taskRef.task
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onOpenTask(linkedT) },
                            ) {
                                Icon(
                                    imageVector = AgendaIconTaskLink,
                                    contentDescription = null,
                                    tint = Notee.colors.accent,
                                    modifier = Modifier.size(10.dp),
                                )
                                Text(
                                    text = linkedT.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { metaTruncatedByKey["task:${linkedT.taskUuid}"] = it.hasVisualOverflow },
                                    style = NoteeStyle().copy(
                                        fontSize = 11.sp,
                                        textDecoration = if (linkedT.done) TextDecoration.LineThrough else TextDecoration.None,
                                        color = Notee.colors.accent,
                                    ),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                NoteeIconButton(
                                    icon = ActionbarIconPack.Pencil,
                                    onClick = { onEditTask(linkedT) },
                                    tooltip = Res.string.agenda_board_dialog_edit_title,
                                    size = 13.dp,
                                    iconSize = 8.5.dp,
                                    tint = Notee.colors.accent.copy(alpha = if (hovered || alwaysShowSubtaskActions) 0.95f else 0.50f),
                                    canFocus = false,
                                    modifier = Modifier.testTag("agenda_day_task_edit_linked_task_${linkedT.taskUuid}"),
                                )
                            }
                        }
                    }
                }
            }
            }
        }
        if (hovered || menuOpen || alwaysShowSubtaskActions) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .hoverable(actionsInteraction)
                    .clip(RoundedCornerShape(6.dp))
                    .background(cardStyle.compositeBg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (comfortable) 2.dp else 1.dp),
            ) {
                if (onEdit != null) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Pencil,
                        onClick = onEdit,
                        tooltip = Res.string.agenda_board_dialog_edit_title,
                        size = if (comfortable) 28.dp else 18.dp,
                        iconSize = if (comfortable) 15.dp else 11.dp,
                        tint = Notee.colors.textMuted,
                        modifier = Modifier.testTag("agenda_day_task_edit_${task.uuid}"),
                    )
                }
                Box {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Dots,
                        onClick = { menuOpen = true },
                        tooltip = Res.string.agenda_a11y_task_options,
                        size = if (comfortable) 28.dp else 18.dp,
                        iconSize = if (comfortable) 16.dp else 13.dp,
                        tint = Notee.colors.textMuted,
                    )
                    if (menuOpen) {
                        NoteeMenu(
                            expanded = true,
                            onDismissRequest = { menuOpen = false },
                            entries = listOfNotNull(
                                if (onEdit != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_board_menu_edit),
                                        icon = ActionbarIconPack.Pencil,
                                        onClick = { menuOpen = false; onEdit() },
                                    )
                                } else null,
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.agenda_menu_toggle_priority),
                                    icon = AgendaIconUrgent,
                                    onClick = { menuOpen = false; onTogglePriority() },
                                ),
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.agenda_menu_link_note),
                                    icon = AgendaIconLink,
                                    onClick = { menuOpen = false; onLinkNote() },
                                ),
                                if (task.linkedNoteUuid != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_menu_unlink_note),
                                        onClick = { menuOpen = false; onUnlinkNote() },
                                    )
                                } else null,
                                if (task.linkedAttachmentName != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_menu_unlink_attachment),
                                        onClick = { menuOpen = false; onUnlinkAttachment() },
                                    )
                                } else null,
                                if (task.linkedEventId != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_menu_unlink_event),
                                        onClick = { menuOpen = false; onUnlinkEvent() },
                                    )
                                } else null,
                                if (task.linkedTaskUuid != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_menu_unlink_task),
                                        onClick = { menuOpen = false; onUnlinkTask() },
                                    )
                                } else null,
                                NoteeMenuEntry.Divider,
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.agenda_menu_delete_task),
                                    icon = ActionbarIconPack.Trash,
                                    isDestructive = true,
                                    onClick = { menuOpen = false; onDelete() },
                                ),
                            ),
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
fun AgendaScheduledSubtaskRow(
    item: AgendaScheduledSubtaskView,
    onToggleDone: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenAttachment: (AgendaResolvedAttachmentInfo) -> Unit = {},
    onOpenEvent: (AgendaResolvedEventInfo) -> Unit = {},
    onEditEvent: (AgendaResolvedEventInfo) -> Unit = {},
    onOpenTask: (AgendaResolvedTaskInfo) -> Unit = {},
    onEditTask: (AgendaResolvedTaskInfo) -> Unit = {},
    onRenameSubtask: ((String) -> Unit)? = null,
    onLinkNote: () -> Unit,
    onUnlinkNote: () -> Unit,
    onUnlinkAttachment: () -> Unit = {},
    onUnlinkEvent: () -> Unit = {},
    onUnlinkTask: () -> Unit = {},
    onClearDate: () -> Unit,
    onDeleteSubtask: () -> Unit,
    isFocused: Boolean = false,
    focusNonce: Long = 0L,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
    dragEnabled: Boolean = false,
    onDragStart: ((LayoutCoordinates, Offset) -> Unit)? = null,
    onDragMove: ((LayoutCoordinates, Offset) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onDragCancel: (() -> Unit)? = null,
    alwaysShowActions: Boolean = false,
    comfortable: Boolean = false,
) {
    val sv = item.subtaskView
    val st = sv.subtask
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }
    var isEditing by remember(st.id) { mutableStateOf(false) }
    var editDraft by remember(st.id) { mutableStateOf(TextFieldValue(st.title)) }
    var rowCoords by remember(st.id) { mutableStateOf<LayoutCoordinates?>(null) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    val startEditing = {
        if (onRenameSubtask != null) {
            editDraft = TextFieldValue(st.title, selection = TextRange(st.title.length))
            isEditing = true
        }
    }
    val commitEdit = {
        if (isEditing) {
            val clean = editDraft.text.trim()
            isEditing = false
            if (clean.isNotEmpty() && clean != st.title) {
                onRenameSubtask?.invoke(clean)
            }
        }
    }

    val cardStyle = resolveAgendaTaskCardStyle(
        done = st.done,
        priority = false,
        highlighted = isFocused || isEditing || hovered || menuOpen,
        hoveredOrMenu = hovered || menuOpen,
    )
    val rowBringIntoView = remember(item.parentTaskUuid, st.id) { BringIntoViewRequester() }
    LaunchedEffect(isFocused, focusNonce) {
        if (isFocused) {
            rowBringIntoView.bringIntoView()
        }
    }
    var isTitleTruncated by remember(st.id, st.title) { mutableStateOf(false) }
    var isParentTruncated by remember(st.id, item.parentTaskTitle) { mutableStateOf(false) }
    val metaTruncatedByKey = remember(st.id) { mutableStateMapOf<String, Boolean>() }
    val isMetaTruncated = metaTruncatedByKey.values.any { it }
    val actionsInteraction = remember(st.id) { MutableInteractionSource() }
    val actionsHovered by actionsInteraction.collectIsHoveredAsState()

    val subCardShape = RoundedCornerShape(if (comfortable) 9.dp else 6.dp)
    AgendaHoverInfoBox(
        enabled = !isEditing && (isTitleTruncated || isParentTruncated || isMetaTruncated),
        suppressed = menuOpen || actionsHovered,
        delayMillis = hoverDelayMillis,
        popupTestTag = "agenda_day_scheduled_subtask_hover_${st.id}",
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(rowBringIntoView),
        popupContent = {
            val hoverMeta = buildList {
                sv.linkedNoteTitle?.let {
                    add(Triple(sv.linkedNoteIcon?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription, it, Notee.colors.accent))
                }
                sv.linkedAttachment?.let {
                    add(Triple(agendaAttachmentIcon(it.extension), it.displayName, Notee.colors.accent))
                }
                sv.linkedEvent?.let {
                    val evTint = parseHexColorOrNull(it.colorHex) ?: Notee.colors.accent
                    add(Triple(AgendaIconCalendar, it.title, evTint))
                }
                sv.linkedTask?.let {
                    add(Triple(AgendaIconTaskLink, it.title, Notee.colors.accent))
                }
            }
            AgendaSimpleHoverCardContent(
                title = st.title,
                subtitle = "↳ ${item.parentTaskTitle}",
                accentColor = cardStyle.railColor,
                metaLines = hoverMeta,
            )
        },
    ) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowCoords = it }
            .alpha(if (st.done) 0.72f else 1f)
            .clip(subCardShape)
            .background(
                if (isFocused) Notee.colors.accent.copy(alpha = 0.10f).compositeOver(cardStyle.bg)
                else cardStyle.bg
            )
            .border(
                width = if (isFocused) 1.75.dp else if (isEditing || hovered || menuOpen) 1.dp else 0.75.dp,
                color = if (isFocused || isEditing) Notee.colors.accent else cardStyle.border,
                shape = subCardShape,
            )
            .agendaTaskLeftRail(color = cardStyle.railColor, dashed = true)
            .testTag("agenda_day_scheduled_subtask_${st.id}")
            .then(
                if (!isEditing) {
                    Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = interaction, indication = null, onClick = onToggleDone)
                } else Modifier
            )
            .then(
                if (!isEditing && dragEnabled && onDragStart != null && onDragMove != null && onDragEnd != null && onDragCancel != null) {
                    Modifier.pointerInput(item.parentTaskUuid, st.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (down.type != PointerType.Touch && !currentEvent.buttons.isPrimaryPressed) {
                                return@awaitEachGesture
                            }
                            if (down.type == PointerType.Touch) return@awaitEachGesture
                            var dragged = false
                            var finished = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (dragged) {
                                            change.consume()
                                            finished = true
                                            currentOnDragEnd?.invoke()
                                        }
                                        break
                                    }
                                    if (!dragged && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        dragged = true
                                        rowCoords?.let { currentOnDragStart?.invoke(it, change.position) }
                                    }
                                    if (dragged) {
                                        change.consume()
                                        rowCoords?.let { currentOnDragMove?.invoke(it, change.position) }
                                    }
                                }
                            } finally {
                                if (dragged && !finished) {
                                    currentOnDragCancel?.invoke()
                                }
                            }
                        }
                    }
                } else Modifier
            )
            .padding(
                start = if (comfortable) 13.dp else 10.5.dp,
                end = if (comfortable) 10.dp else 7.dp,
                top = if (comfortable) 10.dp else 6.dp,
                bottom = if (comfortable) 10.dp else 6.dp,
            ),
    ) {
        val subActionReservedEnd = if (alwaysShowActions && !isEditing) {
            if (onRenameSubtask != null) (if (comfortable) 60.dp else 38.dp) else (if (comfortable) 32.dp else 20.dp)
        } else {
            0.dp
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (comfortable) 22.dp else 16.dp)
                .padding(end = subActionReservedEnd),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(if (comfortable) 9.dp else 6.dp),
        ) {
            Box(modifier = Modifier.height(if (comfortable) 20.dp else 16.dp), contentAlignment = Alignment.Center) {
                AgendaSubtaskCheckbox(
                    checked = st.done,
                    size = if (comfortable) 16.dp else 13.dp,
                    cornerRadius = if (comfortable) 4.5.dp else 3.5.dp,
                    accentOutline = true,
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (comfortable) 3.dp else 2.dp)) {
                if (isEditing) {
                    val focusRequester = remember(st.id) { FocusRequester() }
                    var hadFocus by remember(st.id) { mutableStateOf(false) }
                    var cancelled by remember(st.id) { mutableStateOf(false) }
                    LaunchedEffect(st.id) { focusRequester.requestFocus() }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(Notee.colors.insetBg)
                            .border(0.75.dp, Notee.colors.accent, RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        BasicTextField(
                            value = editDraft,
                            onValueChange = { editDraft = it },
                            singleLine = true,
                            textStyle = NoteeStyle().copy(fontSize = 12.sp, lineHeight = 16.sp, color = Notee.colors.text),
                            cursorBrush = SolidColor(Notee.colors.accent),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("agenda_day_scheduled_subtask_edit_input_${st.id}")
                                .focusRequester(focusRequester)
                                .onFocusChanged { fs ->
                                    if (fs.isFocused) {
                                        hadFocus = true
                                    } else if (hadFocus && !cancelled) {
                                        commitEdit()
                                    }
                                }
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown) {
                                        when (event.key) {
                                            Key.Enter, Key.NumPadEnter -> {
                                                commitEdit()
                                                true
                                            }
                                            Key.Escape -> {
                                                cancelled = true
                                                isEditing = false
                                                true
                                            }
                                            else -> false
                                        }
                                    } else false
                                },
                        )
                        if (editDraft.text.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Notee.colors.accent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .testTag("agenda_day_scheduled_subtask_edit_save_${st.id}")
                                    .clickable(onClick = commitEdit),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = AgendaIconCheck,
                                    contentDescription = null,
                                    tint = Notee.colors.onAccent,
                                    modifier = Modifier.size(10.dp),
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = st.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { isTitleTruncated = it.hasVisualOverflow },
                        style = NoteeStyle().copy(
                            fontSize = if (comfortable) 14.5.sp else 12.sp,
                            lineHeight = if (comfortable) 20.sp else 16.sp,
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.None,
                            ),
                            fontWeight = if (st.done) FontWeight.Normal else FontWeight.Medium,
                            textDecoration = if (st.done) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (st.done) Notee.colors.textMuted else Notee.colors.text,
                        ),
                    )
                }
                Text(
                    text = "↳ ${item.parentTaskTitle}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { isParentTruncated = it.hasVisualOverflow },
                    style = NoteeStyle().copy(
                        fontSize = if (comfortable) 12.5.sp else 10.5.sp,
                        lineHeight = if (comfortable) 17.sp else 14.sp,
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None,
                        ),
                        color = Notee.colors.textMuted,
                    ),
                )
                if (sv.linkedNoteTitle != null) {
                    Text(
                        text = "↗ ${sv.linkedNoteTitle}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { metaTruncatedByKey["note"] = it.hasVisualOverflow },
                        style = NoteeStyle().copy(fontSize = if (comfortable) 12.5.sp else 11.sp, color = Notee.colors.accent),
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { sv.linkedNoteId?.let(onOpenNote) },
                    )
                }
                val scheduledAtt = sv.linkedAttachment
                if (scheduledAtt != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onOpenAttachment(scheduledAtt) },
                    ) {
                        Icon(
                            imageVector = agendaAttachmentIcon(scheduledAtt.extension),
                            contentDescription = null,
                            tint = Notee.colors.accent,
                            modifier = Modifier.size(10.dp),
                        )
                        Text(
                            text = scheduledAtt.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { metaTruncatedByKey["att"] = it.hasVisualOverflow },
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.accent),
                        )
                    }
                }
                val scheduledEv = sv.linkedEvent
                if (scheduledEv != null) {
                    val evTint = parseHexColorOrNull(scheduledEv.colorHex) ?: Notee.colors.accent
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onOpenEvent(scheduledEv) },
                    ) {
                        Icon(
                            imageVector = AgendaIconCalendar,
                            contentDescription = null,
                            tint = evTint,
                            modifier = Modifier.size(10.dp),
                        )
                        Text(
                            text = scheduledEv.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { metaTruncatedByKey["ev"] = it.hasVisualOverflow },
                            style = NoteeStyle().copy(fontSize = 11.sp, color = evTint),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (scheduledEv.eventEntity != null) {
                            NoteeIconButton(
                                icon = ActionbarIconPack.Pencil,
                                onClick = { onEditEvent(scheduledEv) },
                                tooltip = Res.string.agenda_event_dialog_edit,
                                size = 13.dp,
                                iconSize = 8.5.dp,
                                tint = evTint.copy(alpha = if (hovered || alwaysShowActions) 0.95f else 0.50f),
                                canFocus = false,
                                modifier = Modifier.testTag("agenda_day_scheduled_subtask_edit_event_${scheduledEv.eventId}"),
                            )
                        }
                    }
                }
                val scheduledTask = sv.linkedTask
                if (scheduledTask != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onOpenTask(scheduledTask) },
                    ) {
                        Icon(
                            imageVector = AgendaIconTaskLink,
                            contentDescription = null,
                            tint = Notee.colors.accent,
                            modifier = Modifier.size(10.dp),
                        )
                        Text(
                            text = scheduledTask.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { metaTruncatedByKey["task"] = it.hasVisualOverflow },
                            style = NoteeStyle().copy(
                                fontSize = 11.sp,
                                textDecoration = if (scheduledTask.done) TextDecoration.LineThrough else TextDecoration.None,
                                color = Notee.colors.accent,
                            ),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        NoteeIconButton(
                            icon = ActionbarIconPack.Pencil,
                            onClick = { onEditTask(scheduledTask) },
                            tooltip = Res.string.agenda_board_dialog_edit_title,
                            size = 13.dp,
                            iconSize = 8.5.dp,
                            tint = Notee.colors.accent.copy(alpha = if (hovered || alwaysShowActions) 0.95f else 0.50f),
                            canFocus = false,
                            modifier = Modifier.testTag("agenda_day_scheduled_subtask_edit_task_${scheduledTask.taskUuid}"),
                        )
                    }
                }
            }
        }
        if (!isEditing && (hovered || menuOpen || alwaysShowActions)) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .hoverable(actionsInteraction)
                    .clip(RoundedCornerShape(6.dp))
                    .background(cardStyle.compositeBg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (comfortable) 2.dp else 1.dp),
            ) {
                if (onRenameSubtask != null) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Pencil,
                        onClick = startEditing,
                        tooltip = Res.string.agenda_board_subtask_edit_a11y,
                        size = if (comfortable) 28.dp else 18.dp,
                        iconSize = if (comfortable) 15.dp else 11.dp,
                        tint = Notee.colors.textMuted,
                        modifier = Modifier.testTag("agenda_day_scheduled_subtask_edit_${st.id}"),
                    )
                }
                Box {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Dots,
                        onClick = { menuOpen = true },
                        tooltip = Res.string.agenda_a11y_task_options,
                        size = if (comfortable) 28.dp else 18.dp,
                        iconSize = if (comfortable) 16.dp else 13.dp,
                        tint = Notee.colors.textMuted,
                    )
                    if (menuOpen) {
                        NoteeMenu(
                            expanded = true,
                            onDismissRequest = { menuOpen = false },
                            entries = listOfNotNull(
                                if (onRenameSubtask != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_board_subtask_edit_a11y),
                                        icon = ActionbarIconPack.Pencil,
                                        onClick = { menuOpen = false; startEditing() },
                                    )
                                } else null,
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.agenda_menu_link_note),
                                    icon = AgendaIconLink,
                                    onClick = { menuOpen = false; onLinkNote() },
                                ),
                                if (st.linkedNoteUuid != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_menu_unlink_note),
                                        onClick = { menuOpen = false; onUnlinkNote() },
                                    )
                                } else null,
                                if (st.linkedAttachmentName != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_menu_unlink_attachment),
                                        onClick = { menuOpen = false; onUnlinkAttachment() },
                                    )
                                } else null,
                                if (st.linkedEventId != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_menu_unlink_event),
                                        onClick = { menuOpen = false; onUnlinkEvent() },
                                    )
                                } else null,
                                if (st.linkedTaskUuid != null) {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.agenda_menu_unlink_task),
                                        onClick = { menuOpen = false; onUnlinkTask() },
                                    )
                                } else null,
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.agenda_board_subtask_remove_from_day),
                                    onClick = { menuOpen = false; onClearDate() },
                                ),
                                NoteeMenuEntry.Divider,
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.agenda_board_subtask_delete_a11y),
                                    icon = ActionbarIconPack.Trash,
                                    isDestructive = true,
                                    onClick = { menuOpen = false; onDeleteSubtask() },
                                ),
                            ),
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
fun AgendaPlacedMagnetChip(
    view: AgendaMagnetInstanceView,
    showDetail: Boolean,
    spaceDotColor: Color?,
    onToggleDone: () -> Unit,
    onEditDetail: () -> Unit,
    onToggleRepeat: () -> Unit,
    onPromoteToEvent: () -> Unit,
    onRemove: () -> Unit,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
    comfortable: Boolean = false,
) {
    val tmpl = view.template
    val swatch = magnetColorOf(tmpl?.color)
    val done = view.instance.done
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }
    var isLabelTruncated by remember(view.instance.uuid, tmpl?.label) { mutableStateOf(false) }
    var isDetailTruncated by remember(view.instance.uuid, view.instance.detail) { mutableStateOf(false) }
    val hasHiddenDetail = !showDetail && view.instance.detail.isNotBlank()
    val hasHiddenRepeat = !showDetail && view.instance.recurrenceMask != 0
    val labelText = tmpl?.label ?: "Magnet"

    AgendaHoverInfoBox(
        enabled = isLabelTruncated || isDetailTruncated || hasHiddenDetail || hasHiddenRepeat,
        suppressed = menuOpen,
        delayMillis = hoverDelayMillis,
        popupTestTag = "agenda_magnet_hover_${view.instance.uuid}",
        popupContent = {
            val subtitle = buildList {
                if (view.instance.detail.isNotBlank()) add(view.instance.detail)
                if (view.instance.recurrenceMask != 0) add("↻")
            }.joinToString(" · ").ifBlank { null }
            AgendaSimpleHoverCardContent(
                title = labelText,
                subtitle = subtitle,
                accentColor = swatch,
            )
        },
    ) {
    Box {
        val chipBgAlpha = when {
            done -> if (hovered || menuOpen) 0.13f else 0.08f
            hovered || menuOpen -> 0.21f
            else -> 0.14f
        }
        val chipBorderAlpha = when {
            done -> if (hovered || menuOpen) 0.34f else 0.20f
            hovered || menuOpen -> 0.62f
            else -> 0.34f
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (comfortable) 6.dp else 4.dp),
            modifier = Modifier
                .testTag("agenda_placed_magnet_${view.instance.uuid}")
                .clip(RoundedCornerShape(999.dp))
                .background(swatch.copy(alpha = chipBgAlpha))
                .border(0.75.dp, swatch.copy(alpha = chipBorderAlpha), RoundedCornerShape(999.dp))
                .clickable(interactionSource = interaction, indication = null, onClick = onToggleDone)
                .padding(
                    start = if (comfortable) 11.dp else 7.dp,
                    end = if (comfortable) 6.dp else 4.dp,
                    top = if (comfortable) 6.dp else 3.dp,
                    bottom = if (comfortable) 6.dp else 3.dp,
                ),
        ) {
            Icon(
                imageVector = if (done) AgendaIconCheck else agendaIconFor(tmpl?.iconKey ?: "sparkles"),
                contentDescription = null,
                tint = swatch.copy(alpha = if (done) 0.65f else 1f),
                modifier = Modifier.size(if (comfortable) 15.dp else 13.dp),
            )
            Text(
                text = labelText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { isLabelTruncated = it.hasVisualOverflow },
                style = NoteeStyle().copy(
                    fontSize = if (comfortable) 13.5.sp else 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (done) Notee.colors.textMuted else Notee.colors.text,
                ),
            )
            if (showDetail && view.instance.detail.isNotBlank()) {
                Text(
                    text = "· ${view.instance.detail}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { isDetailTruncated = it.hasVisualOverflow },
                    style = NoteeStyle().copy(fontSize = if (comfortable) 12.5.sp else 11.sp, color = Notee.colors.textMuted),
                )
            }
            if (view.instance.recurrenceMask != 0 && showDetail) {
                Text(
                    text = "↻",
                    style = NoteeStyle().copy(fontSize = 11.sp, color = swatch),
                )
            }
            if (spaceDotColor != null) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(spaceDotColor))
            }
            NoteeIconButton(
                icon = ActionbarIconPack.Dots,
                onClick = { menuOpen = true },
                tooltip = Res.string.agenda_a11y_magnet_options,
                size = 16.dp,
                iconSize = 10.dp,
                tint = Notee.colors.textMuted.copy(alpha = if (hovered || menuOpen) 0.95f else 0.38f),
            )
        }

        if (menuOpen) {
            NoteeMenu(
                expanded = true,
                onDismissRequest = { menuOpen = false },
                entries = listOf(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.agenda_menu_detail),
                        onClick = { menuOpen = false; onEditDetail() },
                    ),
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.agenda_menu_repeat_weekly),
                        icon = if (view.instance.recurrenceMask != 0) AgendaIconCheck else null,
                        onClick = { menuOpen = false; onToggleRepeat() },
                    ),
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.agenda_menu_promote_event),
                        iconTint = Notee.colors.accent,
                        onClick = { menuOpen = false; onPromoteToEvent() },
                    ),
                    NoteeMenuEntry.Divider,
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.agenda_menu_remove_magnet),
                        icon = ActionbarIconPack.Trash,
                        isDestructive = true,
                        onClick = { menuOpen = false; onRemove() },
                    ),
                ),
            )
        }
    }
    }
}

@Composable
private fun AgendaDayNoteRow(
    view: AgendaPinnedNoteView,
    spaceDotColor: Color?,
    onOpen: () -> Unit,
    onDetach: () -> Unit,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }
    var isTitleTruncated by remember(view.pinned.uuid, view.title) { mutableStateOf(false) }

    AgendaHoverInfoBox(
        enabled = isTitleTruncated,
        suppressed = menuOpen,
        delayMillis = hoverDelayMillis,
        popupTestTag = "agenda_day_note_hover_${view.pinned.uuid}",
        modifier = Modifier.fillMaxWidth(),
        popupContent = { AgendaSimpleHoverCardContent(title = view.title, accentColor = Notee.colors.accent) },
    ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agenda_day_note_${view.pinned.uuid}")
            .clip(RoundedCornerShape(7.dp))
            .background(if (hovered || menuOpen) Notee.colors.insetBgSoft else Notee.colors.insetBg)
            .border(
                0.5.dp,
                if (hovered || menuOpen) Notee.colors.accent.copy(alpha = 0.50f) else Notee.colors.divider,
                RoundedCornerShape(7.dp),
            )
            .pointerHoverIcon(if (view.isLockedOrMissing) PointerIcon.Default else PointerIcon.Hand)
            .clickable(
                enabled = !view.isLockedOrMissing,
                interactionSource = interaction,
                indication = null,
                onClick = onOpen,
            )
            .padding(start = 7.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Icon(
            imageVector = view.noteIcon?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription,
            contentDescription = null,
            tint = Notee.colors.accent,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = view.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { isTitleTruncated = it.hasVisualOverflow },
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (view.isLockedOrMissing) Notee.colors.textMuted else Notee.colors.text,
            ),
            modifier = Modifier.weight(1f),
        )
        if (spaceDotColor != null) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(spaceDotColor))
        }
        Box {
            NoteeIconButton(
                icon = ActionbarIconPack.Dots,
                onClick = { menuOpen = true },
                tooltip = Res.string.agenda_menu_detach_day_note,
                size = 16.dp,
                iconSize = 10.dp,
                tint = Notee.colors.textMuted.copy(alpha = if (hovered || menuOpen) 0.95f else 0.38f),
            )
            if (menuOpen) {
                NoteeMenu(
                    expanded = true,
                    onDismissRequest = { menuOpen = false },
                    entries = listOf(
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.agenda_menu_detach_day_note),
                            icon = ActionbarIconPack.Trash,
                            isDestructive = true,
                            onClick = { menuOpen = false; onDetach() },
                        ),
                    ),
                )
            }
        }
    }
    }
}

@Composable
fun AgendaPinnedNoteChip(
    view: AgendaPinnedNoteView,
    spaceDotColor: Color?,
    onOpen: () -> Unit,
    onUnpin: () -> Unit,
    removeLabelRes: StringResource = Res.string.agenda_menu_unpin_note,
    comfortable: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (comfortable) 7.dp else 5.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(if (comfortable) 10.dp else 8.dp))
                .background(Notee.colors.cardBg)
                .border(
                    0.5.dp,
                    if (hovered || menuOpen) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.cardBorder,
                    RoundedCornerShape(if (comfortable) 10.dp else 8.dp),
                )
                .clickable(
                    enabled = !view.isLockedOrMissing,
                    interactionSource = interaction,
                    indication = null,
                    onClick = onOpen,
                )
                .padding(
                    start = if (comfortable) 11.dp else 8.dp,
                    end = if (comfortable) 6.dp else 4.dp,
                    top = if (comfortable) 7.dp else 4.dp,
                    bottom = if (comfortable) 7.dp else 4.dp,
                ),
        ) {
            Icon(
                imageVector = view.noteIcon?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(if (comfortable) 15.dp else 13.dp),
            )
            Text(
                text = view.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = if (comfortable) 13.5.sp else 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (view.isLockedOrMissing) Notee.colors.textMuted else Notee.colors.text,
                ),
            )
            if (spaceDotColor != null) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(spaceDotColor))
            }
            NoteeIconButton(
                icon = ActionbarIconPack.Dots,
                onClick = { menuOpen = true },
                tooltip = removeLabelRes,
                size = if (comfortable) 24.dp else 16.dp,
                iconSize = if (comfortable) 13.dp else 10.dp,
                tint = Notee.colors.textMuted.copy(alpha = if (hovered || menuOpen || comfortable) 0.85f else 0.38f),
            )
        }
        if (menuOpen) {
            NoteeMenu(
                expanded = true,
                onDismissRequest = { menuOpen = false },
                entries = listOf(
                    NoteeMenuEntry.Action(
                        label = stringResource(removeLabelRes),
                        icon = ActionbarIconPack.Trash,
                        isDestructive = true,
                        onClick = { menuOpen = false; onUnpin() },
                    ),
                ),
            )
        }
    }
}

private class AgendaTaskCardStyle(
    val bg: Color,
    val border: Color,
    val railColor: Color,
    val compositeBg: Color,
)

@Composable
private fun resolveAgendaTaskCardStyle(
    done: Boolean,
    priority: Boolean,
    highlighted: Boolean,
    hoveredOrMenu: Boolean,
): AgendaTaskCardStyle {
    val isDark = Notee.colors.isDark
    val cardBg = Notee.colors.cardBg
    val bg = when {
        hoveredOrMenu && isDark -> Color.White.copy(alpha = 0.085f).compositeOver(cardBg)
        hoveredOrMenu -> Notee.colors.insetBgSoft.compositeOver(cardBg)
        isDark -> Color.White.copy(alpha = if (done) 0.03f else 0.055f).compositeOver(cardBg)
        done -> cardBg.copy(alpha = 0.78f)
        else -> cardBg
    }
    val border = when {
        priority && !done -> Notee.colors.accent.copy(alpha = 0.55f)
        highlighted -> Notee.colors.accent.copy(alpha = 0.42f)
        done -> Notee.colors.divider
        isDark -> Notee.colors.divider
        else -> Notee.colors.cardBorder
    }
    val railColor = if (done) Notee.colors.textHint else Notee.colors.accent
    return AgendaTaskCardStyle(
        bg = bg,
        border = border,
        railColor = railColor,
        compositeBg = bg.compositeOver(cardBg),
    )
}

private fun Modifier.agendaTaskLeftRail(
    color: Color,
    dashed: Boolean,
): Modifier = drawBehind {
    val railW = 2.5.dp.toPx()
    val insetX = 3.5.dp.toPx()
    val insetY = 5.5.dp.toPx()
    val availH = (size.height - insetY * 2f).coerceAtLeast(0f)
    if (availH <= 0.5f) return@drawBehind
    val corner = CornerRadius(railW / 2f, railW / 2f)
    if (!dashed) {
        drawRoundRect(
            color = color,
            topLeft = Offset(insetX, insetY),
            size = Size(railW, availH),
            cornerRadius = corner,
        )
    } else {
        val gapH = 3.dp.toPx()
        val targetDashH = 5.dp.toPx()
        val count = ((availH + gapH) / (targetDashH + gapH) + 0.5f).toInt().coerceAtLeast(2)
        val dashH = ((availH - gapH * (count - 1)) / count).coerceAtLeast(2f)
        for (i in 0 until count) {
            drawRoundRect(
                color = color,
                topLeft = Offset(insetX, insetY + i * (dashH + gapH)),
                size = Size(railW, dashH),
                cornerRadius = corner,
            )
        }
    }
}

@Composable
fun AgendaCheckboxBox(done: Boolean, priority: Boolean, size: Dp = 14.dp) {
    val corner = if (size >= 16.dp) 5.dp else 4.dp
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(
                when {
                    done -> Notee.colors.accent
                    priority -> Notee.colors.accent.copy(alpha = 0.16f)
                    else -> Color.Transparent
                },
            )
            .border(
                width = if (size >= 16.dp) 1.5.dp else 1.35.dp,
                color = when {
                    done || priority -> Notee.colors.accent
                    else -> Notee.colors.accent.copy(alpha = 0.70f)
                },
                shape = RoundedCornerShape(corner),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(
                imageVector = AgendaIconCheck,
                contentDescription = null,
                tint = Notee.colors.onAccent,
                modifier = Modifier.size(if (size >= 16.dp) 12.dp else 10.dp),
            )
        }
    }
}

@Composable
fun SegmentedTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    comfortable: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(if (comfortable) 8.dp else 6.dp))
            .background(if (selected) Notee.colors.cardBg else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (comfortable) 9.dp else 9.dp,
                vertical = if (comfortable) 7.dp else 4.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(
                fontSize = if (comfortable) 13.sp else 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Notee.colors.text else Notee.colors.textMuted,
            ),
        )
    }
}
