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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.accentColorOf
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_a11y_add_task
import noteelus.composeapp.generated.resources.agenda_a11y_close
import noteelus.composeapp.generated.resources.agenda_a11y_magnet_options
import noteelus.composeapp.generated.resources.agenda_a11y_next_week
import noteelus.composeapp.generated.resources.agenda_a11y_prev_week
import noteelus.composeapp.generated.resources.agenda_a11y_task_options
import noteelus.composeapp.generated.resources.agenda_add_weekly_task
import noteelus.composeapp.generated.resources.agenda_all_day
import noteelus.composeapp.generated.resources.agenda_collapse
import noteelus.composeapp.generated.resources.agenda_day_free
import noteelus.composeapp.generated.resources.agenda_day_notes_empty
import noteelus.composeapp.generated.resources.agenda_day_notes_title
import noteelus.composeapp.generated.resources.agenda_day_tasks_empty
import noteelus.composeapp.generated.resources.agenda_day_tasks_title
import noteelus.composeapp.generated.resources.agenda_expand
import noteelus.composeapp.generated.resources.agenda_focus_day_tab
import noteelus.composeapp.generated.resources.agenda_focus_detail_subtitle
import noteelus.composeapp.generated.resources.agenda_goal_label
import noteelus.composeapp.generated.resources.agenda_goal_placeholder
import noteelus.composeapp.generated.resources.agenda_google_calendar_none
import noteelus.composeapp.generated.resources.agenda_google_calendar_title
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
import noteelus.composeapp.generated.resources.agenda_menu_unlink_note
import noteelus.composeapp.generated.resources.agenda_menu_unpin_note
import noteelus.composeapp.generated.resources.agenda_new_event
import noteelus.composeapp.generated.resources.agenda_new_event_short
import noteelus.composeapp.generated.resources.agenda_notes_count_short
import noteelus.composeapp.generated.resources.agenda_pin_note_button
import noteelus.composeapp.generated.resources.agenda_pinned_notes_empty
import noteelus.composeapp.generated.resources.agenda_pinned_notes_label
import noteelus.composeapp.generated.resources.agenda_rollover_banner
import noteelus.composeapp.generated.resources.agenda_rollover_button
import noteelus.composeapp.generated.resources.agenda_rollover_dismiss
import noteelus.composeapp.generated.resources.agenda_scope_all
import noteelus.composeapp.generated.resources.agenda_tasks_count_short
import noteelus.composeapp.generated.resources.agenda_this_week_title
import noteelus.composeapp.generated.resources.agenda_today_pill
import noteelus.composeapp.generated.resources.agenda_view_columns
import noteelus.composeapp.generated.resources.agenda_view_list
import noteelus.composeapp.generated.resources.agenda_week_short
import noteelus.composeapp.generated.resources.agenda_weekly_tasks_empty
import noteelus.composeapp.generated.resources.agenda_weekly_tasks_label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

internal const val AGENDA_NOTE_MAGNET_UUID = "__agenda_note_magnet__"

data class AgendaUiCallbacks(
    val onClose: () -> Unit,
    val onShiftWeek: (Int) -> Unit,
    val onResetToday: () -> Unit,
    val onJumpToDate: (AgendaDate) -> Unit = {},
    val onSelectDay: (String) -> Unit,
    val onSetDesktopViewMode: (AgendaDesktopViewMode) -> Unit,
    val onToggleStripOpen: () -> Unit,
    val onSetScopeAllSpaces: (Boolean) -> Unit,
    val onSyncCalendar: () -> Unit,
    val onOpenCalendarSettings: () -> Unit,
    val onOpenNewEvent: (String) -> Unit,
    val onOpenNewEventAt: (dateIso: String, startHour: Int) -> Unit = { _, _ -> },
    val onEditEvent: (AgendaCalendarEventView) -> Unit,
    val onOpenAddDayTask: (String) -> Unit,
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
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaDesktopContent(
    snapshot: AgendaWeekSnapshot,
    today: AgendaDate,
    selectedDateIso: String,
    viewMode: AgendaDesktopViewMode,
    stripOpen: Boolean,
    scopeAllSpaces: Boolean,
    spaces: List<SpaceEntity>,
    activeSpace: SpaceEntity?,
    defaultAccent: AccentColor,
    syncStatus: AgendaCalendarSyncStatus,
    isCalendarConnected: Boolean,
    callbacks: AgendaUiCallbacks,
    nowMillis: Long? = null,
    modifier: Modifier = Modifier,
) {
    val effectiveNowMillis = rememberAgendaNowMillis(nowMillis)
    val currentNowParts = remember(effectiveNowMillis) { AgendaDate.fromEpochMillisToLocalDateTime(effectiveNowMillis) }
    val todayClockLabel = formatClockTime(currentNowParts.hour, currentNowParts.minute)
    val weekDays = remember(snapshot.weekStart) { snapshot.weekStart.weekDays() }
    val spaceById = remember(spaces) { spaces.associateBy { it.id } }
    var armedTemplate by remember { mutableStateOf<AgendaMagnetTemplateEntity?>(null) }
    var listRightTabIsWeek by remember { mutableStateOf(false) }

    // Pointer drag-and-drop state relative to the outer Agenda BoxWithConstraints coordinates
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var draggingTemplate by remember { mutableStateOf<AgendaMagnetTemplateEntity?>(null) }
    var dragPointerLocal by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Notee.colors.windowBg)
            .onGloballyPositioned { rootCoords = it },
    ) {
        val effectiveViewMode = if (maxWidth < 840.dp && viewMode != AgendaDesktopViewMode.List) {
            AgendaDesktopViewMode.List
        } else {
            viewMode
        }
        val weekDayIsos = remember(weekDays) { weekDays.map { it.toIso() }.toSet() }
        val dayCoordsMap = remember(snapshot.weekIso, effectiveViewMode) { mutableStateMapOf<String, LayoutCoordinates>() }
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
        val hoveredDropDateIso = if (draggingTemplate == null) null else findDropTarget(dragPointerLocal)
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
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            AgendaDesktopHeader(
                snapshot = snapshot,
                today = today,
                viewMode = viewMode,
                scopeAllSpaces = scopeAllSpaces,
                spaces = spaces,
                activeSpace = activeSpace,
                defaultAccent = defaultAccent,
                selectedDateIso = selectedDateIso,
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
                                isToday = day == today,
                                nowMillis = effectiveNowMillis,
                                todayClockLabel = if (day == today) todayClockLabel else null,
                                isArmed = armedTemplate != null,
                                isDropTarget = hoveredDropDateIso == day.toIso(),
                                snapshot = snapshot,
                                scopeAllSpaces = scopeAllSpaces,
                                spaceById = spaceById,
                                defaultAccent = defaultAccent,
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
                                callbacks = callbacks,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }

                    AgendaBottomWeekStrip(
                        snapshot = snapshot,
                        stripOpen = stripOpen,
                        scopeAllSpaces = scopeAllSpaces,
                        spaceById = spaceById,
                        defaultAccent = defaultAccent,
                        callbacks = callbacks,
                    )
                }

                AgendaDesktopViewMode.List -> {
                    val selectedDate = AgendaDate.parse(selectedDateIso)
                        ?.takeIf { it in weekDays }
                        ?: weekDays.firstOrNull { it == today }
                        ?: weekDays.first()

                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Left: 7 horizontal bands
                        Column(
                            modifier = Modifier
                                .weight(1.55f)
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
                                    dayNotes = snapshot.dayNotesByDay[iso].orEmpty(),
                                    magnets = snapshot.magnetInstancesByDay[iso].orEmpty(),
                                    scopeAllSpaces = scopeAllSpaces,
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
                                    callbacks = callbacks,
                                )
                            }
                        }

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
                                    label = stringResource(Res.string.agenda_week_short, snapshot.weekStart.weekNumber()),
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
                                        isToday = selectedDate == today,
                                        nowMillis = effectiveNowMillis,
                                        snapshot = snapshot,
                                        scopeAllSpaces = scopeAllSpaces,
                                        spaceById = spaceById,
                                        defaultAccent = defaultAccent,
                                        callbacks = callbacks,
                                    )
                                } else {
                                    AgendaThisWeekVerticalPanel(
                                        snapshot = snapshot,
                                        scopeAllSpaces = scopeAllSpaces,
                                        spaceById = spaceById,
                                        defaultAccent = defaultAccent,
                                        callbacks = callbacks,
                                    )
                                }
                            }
                        }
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
    }
}

@Composable
private fun AgendaDesktopHeader(
    snapshot: AgendaWeekSnapshot,
    today: AgendaDate,
    viewMode: AgendaDesktopViewMode,
    scopeAllSpaces: Boolean,
    spaces: List<SpaceEntity>,
    activeSpace: SpaceEntity?,
    defaultAccent: AccentColor,
    selectedDateIso: String,
    callbacks: AgendaUiCallbacks,
) {
    val isCurrentWeek = remember(snapshot.weekStart, today) { today in snapshot.weekStart.weekDays() }
    val anchorDate = remember(snapshot.weekStart) { snapshot.weekStart.plusDays(3) }
    var datePickerOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Left: fixed-position week stepper + split Today / calendar navigator + Month Year title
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

            Box {
                val todayActiveAccent = !isCurrentWeek || datePickerOpen
                val todayBorderColor = if (todayActiveAccent) {
                    Notee.colors.accent.copy(alpha = 0.35f)
                } else {
                    Notee.colors.cardBorder
                }
                val todayDividerColor = if (todayActiveAccent) {
                    Notee.colors.accent.copy(alpha = 0.30f)
                } else {
                    Notee.colors.cardBorder
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (todayActiveAccent) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg)
                        .border(0.5.dp, todayBorderColor, RoundedCornerShape(7.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                if (!isCurrentWeek) {
                                    callbacks.onResetToday()
                                    datePickerOpen = false
                                } else {
                                    datePickerOpen = !datePickerOpen
                                }
                            }
                            .padding(start = 9.dp, end = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.agenda_today_pill),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (todayActiveAccent) Notee.colors.accent else Notee.colors.textMuted,
                            ),
                        )
                    }
                    Box(Modifier.width(0.5.dp).height(14.dp).background(todayDividerColor))
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .fillMaxHeight()
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { datePickerOpen = !datePickerOpen },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (todayActiveAccent) Notee.colors.accent else Notee.colors.textMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                if (datePickerOpen) {
                    AgendaDateNavigatorPopover(
                        currentWeekStart = snapshot.weekStart,
                        today = today,
                        onJumpToDate = callbacks.onJumpToDate,
                        onResetToday = callbacks.onResetToday,
                        onDismiss = { datePickerOpen = false },
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = { datePickerOpen = !datePickerOpen })
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = monthFullLabel(anchorDate.month),
                        style = NoteeStyle().copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Notee.colors.text,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = anchorDate.year.toString(),
                        style = NoteeStyle().copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.textMuted,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        // Right: pinned single-line controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Segmented Colonnes | Liste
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

            // Space Scope switcher (Active vs All) when 2+ spaces exist
            if (spaces.size >= 2 && activeSpace != null) {
                val activeDotColor = accentColorOf(activeSpace.accentColor ?: defaultAccent)
                Row(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(8.dp))
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (!scopeAllSpaces) Notee.colors.cardBg else Color.Transparent)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { callbacks.onSetScopeAllSpaces(false) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(activeDotColor))
                        Text(
                            text = activeSpace.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 110.dp),
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (!scopeAllSpaces) Notee.colors.text else Notee.colors.textMuted,
                            ),
                        )
                    }
                    SegmentedTabPill(
                        label = stringResource(Res.string.agenda_scope_all),
                        selected = scopeAllSpaces,
                        onClick = { callbacks.onSetScopeAllSpaces(true) },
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
                    text = stringResource(Res.string.agenda_new_event),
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
    isToday: Boolean,
    nowMillis: Long,
    todayClockLabel: String?,
    isArmed: Boolean,
    isDropTarget: Boolean,
    snapshot: AgendaWeekSnapshot,
    scopeAllSpaces: Boolean,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    onCoordinatesKnown: (LayoutCoordinates) -> Unit,
    onDayClick: () -> Unit,
    callbacks: AgendaUiCallbacks,
    modifier: Modifier = Modifier,
) {
    val iso = date.toIso()
    val events = snapshot.eventsByDay[iso].orEmpty()
    val tasks = snapshot.dayTasksByDay[iso].orEmpty()
    val dayNotes = snapshot.dayNotesByDay[iso].orEmpty()
    val magnets = snapshot.magnetInstancesByDay[iso].orEmpty()

    val cardInteraction = remember { MutableInteractionSource() }
    val isCardHovered by cardInteraction.collectIsHoveredAsState()
    val showAddHover = isArmed && isCardHovered

    val borderColor = when {
        isDropTarget || showAddHover -> Notee.colors.accent
        isToday -> Notee.colors.accent.copy(alpha = 0.75f)
        isArmed -> Notee.colors.accent.copy(alpha = 0.45f)
        else -> Notee.colors.cardBorder
    }

    Column(
        modifier = modifier
            .onGloballyPositioned { onCoordinatesKnown(it) }
            .hoverable(cardInteraction)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isDropTarget || showAddHover) Notee.colors.accent.copy(alpha = 0.05f) else Notee.colors.cardBg)
            .border(if (isToday || isDropTarget || showAddHover) 1.25.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .then(if (isArmed) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(onClick = onDayClick)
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
                        onClick = { callbacks.onOpenAddDayTask(iso) },
                        tooltip = Res.string.agenda_a11y_add_task,
                        size = 24.dp,
                        iconSize = 13.dp,
                        tint = Notee.colors.textMuted,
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
            if (tasks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tasks.forEach { taskView ->
                        AgendaTaskRow(
                            taskView = taskView,
                            spaceDotColor = spaceDotColorIfNeeded(taskView.task.spaceId, scopeAllSpaces, spaceById, defaultAccent),
                            onToggleDone = { callbacks.onToggleTaskDone(taskView.task.uuid) },
                            onTogglePriority = { callbacks.onToggleTaskPriority(taskView.task.uuid) },
                            onLinkNote = { callbacks.onLinkNoteToTask(taskView.task.uuid) },
                            onUnlinkNote = { callbacks.onUnlinkNoteFromTask(taskView.task.uuid) },
                            onDelete = { callbacks.onDeleteTask(taskView.task.uuid) },
                            onOpenNote = { taskView.linkedNoteId?.let(callbacks.onOpenNote) },
                        )
                    }
                }
                HorizontalDivider(color = Notee.colors.divider)
            }
            if (dayNotes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayNotes.forEach { noteView ->
                        AgendaDayNoteRow(
                            view = noteView,
                            spaceDotColor = spaceDotColorIfNeeded(noteView.pinned.spaceId, scopeAllSpaces, spaceById, defaultAccent),
                            onOpen = { noteView.noteId?.let(callbacks.onOpenNote) },
                            onDetach = { callbacks.onDetachDayNote(noteView.pinned.uuid) },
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
                scopeAllSpaces = scopeAllSpaces,
                spaceById = spaceById,
                defaultAccent = defaultAccent,
                onEditEvent = callbacks.onEditEvent,
                onOpenNote = callbacks.onOpenNote,
                onHourClick = if (isArmed) null else { hour -> callbacks.onOpenNewEventAt(iso, hour) },
                nowMillis = nowMillis,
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
                        spaceDotColor = spaceDotColorIfNeeded(inst.instance.spaceId, scopeAllSpaces, spaceById, defaultAccent),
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
private fun AgendaListDayRow(
    date: AgendaDate,
    isToday: Boolean,
    isSelected: Boolean,
    isArmed: Boolean,
    isDropTarget: Boolean,
    events: List<AgendaCalendarEventView>,
    tasks: List<AgendaTaskView>,
    dayNotes: List<AgendaPinnedNoteView>,
    magnets: List<AgendaMagnetInstanceView>,
    scopeAllSpaces: Boolean,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    onCoordinatesKnown: (LayoutCoordinates) -> Unit,
    onRowClick: () -> Unit,
    callbacks: AgendaUiCallbacks,
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val isRowHovered by rowInteraction.collectIsHoveredAsState()
    val showAddHover = isArmed && isRowHovered
    val rowBg = when {
        isDropTarget -> Notee.colors.accent.copy(alpha = 0.12f)
        showAddHover -> Notee.colors.accent.copy(alpha = 0.08f)
        isSelected -> Notee.colors.accent.copy(alpha = 0.07f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onCoordinatesKnown(it) }
            .hoverable(rowInteraction)
            .background(rowBg)
            .then(
                when {
                    isDropTarget || showAddHover -> Modifier.border(1.dp, Notee.colors.accent)
                    isArmed -> Modifier.border(1.dp, Notee.colors.accent.copy(alpha = 0.5f))
                    else -> Modifier
                }
            )
            .then(if (isArmed) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(onClick = onRowClick)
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
                val openCount = tasks.count { !it.task.done }
                Text(
                    text = when {
                        showAddHover -> stringResource(Res.string.agenda_magnet_add_hover)
                        openCount > 0 -> stringResource(Res.string.agenda_tasks_count_short, openCount)
                        events.isEmpty() && magnets.isEmpty() && dayNotes.isEmpty() -> stringResource(Res.string.agenda_day_free)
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
                val stripe = parseHexColorOrNull(ev.event.colorHex)
                    ?: spaceDotColorIfNeeded(ev.event.spaceId, true, spaceById, defaultAccent)
                    ?: Notee.colors.accent
                val startShort = AgendaDate.startTimeShort(ev.event.startEpochMs, ev.event.allDay)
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
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                    )
                }
            }
            tasks.take(2).forEach { tv ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .clickable { callbacks.onToggleTaskDone(tv.task.uuid) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    AgendaCheckboxBox(done = tv.task.done, priority = tv.task.priority)
                    Text(
                        text = tv.task.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(
                            fontSize = 12.sp,
                            fontWeight = if (tv.task.priority && !tv.task.done) FontWeight.SemiBold else FontWeight.Normal,
                            textDecoration = if (tv.task.done) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (tv.task.done) Notee.colors.textMuted else Notee.colors.text,
                        ),
                    )
                }
            }
            dayNotes.take(2).forEach { nv ->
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
                        style = NoteeStyle().copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (nv.isLockedOrMissing) Notee.colors.textMuted else Notee.colors.text,
                        ),
                    )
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
                    spaceDotColor = spaceDotColorIfNeeded(inst.instance.spaceId, scopeAllSpaces, spaceById, defaultAccent),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaFocusDayPanel(
    date: AgendaDate,
    isToday: Boolean,
    nowMillis: Long,
    snapshot: AgendaWeekSnapshot,
    scopeAllSpaces: Boolean,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    callbacks: AgendaUiCallbacks,
) {
    val iso = date.toIso()
    val events = snapshot.eventsByDay[iso].orEmpty()
    val tasks = snapshot.dayTasksByDay[iso].orEmpty()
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
            scopeAllSpaces = scopeAllSpaces,
            spaceById = spaceById,
            defaultAccent = defaultAccent,
            onEditEvent = callbacks.onEditEvent,
            onOpenNote = callbacks.onOpenNote,
            onHourClick = { hour -> callbacks.onOpenNewEventAt(iso, hour) },
            nowMillis = nowMillis,
        )
    }

    // Day tasks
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
                text = stringResource(Res.string.agenda_day_tasks_title),
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
            Text(
                text = "+",
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { callbacks.onOpenAddDayTask(iso) }.padding(horizontal = 4.dp),
            )
        }
        if (tasks.isEmpty()) {
            Text(
                text = stringResource(Res.string.agenda_day_tasks_empty),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
            )
        } else {
            tasks.forEach { tv ->
                AgendaTaskRow(
                    taskView = tv,
                    spaceDotColor = spaceDotColorIfNeeded(tv.task.spaceId, scopeAllSpaces, spaceById, defaultAccent),
                    onToggleDone = { callbacks.onToggleTaskDone(tv.task.uuid) },
                    onTogglePriority = { callbacks.onToggleTaskPriority(tv.task.uuid) },
                    onLinkNote = { callbacks.onLinkNoteToTask(tv.task.uuid) },
                    onUnlinkNote = { callbacks.onUnlinkNoteFromTask(tv.task.uuid) },
                    onDelete = { callbacks.onDeleteTask(tv.task.uuid) },
                    onOpenNote = { tv.linkedNoteId?.let(callbacks.onOpenNote) },
                )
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
                        spaceDotColor = spaceDotColorIfNeeded(noteView.pinned.spaceId, scopeAllSpaces, spaceById, defaultAccent),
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
                        spaceDotColor = spaceDotColorIfNeeded(inst.instance.spaceId, scopeAllSpaces, spaceById, defaultAccent),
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
    scopeAllSpaces: Boolean,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    callbacks: AgendaUiCallbacks,
) {
    val openRollover = snapshot.rolloverOpenTasks
    val showRollover = openRollover.isNotEmpty() && !snapshot.rolloverDismissed
    val openWeeklyCount = snapshot.weeklyTasks.count { !it.task.done }
    val weekNumBadge = stringResource(Res.string.agenda_week_short, snapshot.weekStart.weekNumber())
    val thisWeekTitle = stringResource(Res.string.agenda_this_week_title)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Notee.colors.cardBg)
            .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!stripOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { callbacks.onToggleStripOpen() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = thisWeekTitle,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Notee.colors.insetBg)
                            .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = weekNumBadge,
                            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                        )
                    }
                    if (snapshot.weeklyGoal.isNotBlank()) {
                        Text(
                            text = snapshot.weeklyGoal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                        )
                    }
                    if (showRollover) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Notee.colors.accent.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    Res.string.agenda_rollover_banner,
                                    openRollover.size,
                                    snapshot.weekStart.minusDays(7).weekNumber(),
                                ),
                                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                            )
                        }
                    }
                }
                Text(
                    text = "${stringResource(Res.string.agenda_tasks_count_short, openWeeklyCount)} · ${stringResource(Res.string.agenda_notes_count_short, snapshot.pinnedNotes.size)} · ${stringResource(Res.string.agenda_expand)}",
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                )
            }
            return
        }

        // Expanded strip header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = thisWeekTitle,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = weekNumBadge,
                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                    )
                }
                if (showRollover) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Notee.colors.accent.copy(alpha = 0.12f))
                            .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .padding(start = 10.dp, end = 6.dp, top = 3.dp, bottom = 3.dp),
                    ) {
                        Text(
                            text = stringResource(
                                Res.string.agenda_rollover_banner,
                                openRollover.size,
                                snapshot.weekStart.minusDays(7).weekNumber(),
                            ),
                            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.text),
                        )
                        Text(
                            text = stringResource(Res.string.agenda_rollover_button),
                            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Notee.colors.accent)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { callbacks.onRolloverPreviousWeek() }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                        Text(
                            text = stringResource(Res.string.agenda_rollover_dismiss),
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { callbacks.onDismissRollover() }.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(Res.string.agenda_add_weekly_task),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(Notee.colors.insetBg)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { callbacks.onOpenAddWeeklyTask() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
                Text(
                    text = stringResource(Res.string.agenda_collapse),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { callbacks.onToggleStripOpen() },
                )
            }
        }

        // 3 calm horizontal zones
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Zone 1: Weekly Focus
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Notee.colors.insetBg)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { callbacks.onEditWeeklyGoal() }
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.agenda_goal_label),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                )
                Text(
                    text = snapshot.weeklyGoal.ifBlank { stringResource(Res.string.agenda_goal_placeholder) },
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        color = if (snapshot.weeklyGoal.isBlank()) Notee.colors.textHint else Notee.colors.text,
                    ),
                )
            }

            // Zone 2: Undated weekly tasks
            Column(
                modifier = Modifier
                    .weight(1.2f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Notee.colors.insetBg)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.agenda_weekly_tasks_label),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                )
                if (snapshot.weeklyTasks.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.agenda_weekly_tasks_empty),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                    )
                } else {
                    snapshot.weeklyTasks.forEach { tv ->
                        AgendaTaskRow(
                            taskView = tv,
                            spaceDotColor = spaceDotColorIfNeeded(tv.task.spaceId, scopeAllSpaces, spaceById, defaultAccent),
                            onToggleDone = { callbacks.onToggleTaskDone(tv.task.uuid) },
                            onTogglePriority = { callbacks.onToggleTaskPriority(tv.task.uuid) },
                            onLinkNote = { callbacks.onLinkNoteToTask(tv.task.uuid) },
                            onUnlinkNote = { callbacks.onUnlinkNoteFromTask(tv.task.uuid) },
                            onDelete = { callbacks.onDeleteTask(tv.task.uuid) },
                            onOpenNote = { tv.linkedNoteId?.let(callbacks.onOpenNote) },
                        )
                    }
                }
            }

            // Zone 3: Pinned notes
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(9.dp))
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
                        text = stringResource(Res.string.agenda_pinned_notes_label),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                    )
                    Text(
                        text = stringResource(Res.string.agenda_pin_note_button),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { callbacks.onOpenPinNotePicker() },
                    )
                }
                if (snapshot.pinnedNotes.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.agenda_pinned_notes_empty),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        snapshot.pinnedNotes.forEach { pv ->
                            AgendaPinnedNoteChip(
                                view = pv,
                                spaceDotColor = spaceDotColorIfNeeded(pv.pinned.spaceId, scopeAllSpaces, spaceById, defaultAccent),
                                onOpen = { pv.noteId?.let(callbacks.onOpenNote) },
                                onUnpin = { callbacks.onUnpinNote(pv.pinned.uuid) },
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
fun AgendaThisWeekVerticalPanel(
    snapshot: AgendaWeekSnapshot,
    scopeAllSpaces: Boolean,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    callbacks: AgendaUiCallbacks,
) {
    val openRollover = snapshot.rolloverOpenTasks
    val showRollover = openRollover.isNotEmpty() && !snapshot.rolloverDismissed

    // Goal
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Notee.colors.insetBg)
            .clickable { callbacks.onEditWeeklyGoal() }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(Res.string.agenda_goal_label),
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
        )
        Text(
            text = snapshot.weeklyGoal.ifBlank { stringResource(Res.string.agenda_goal_placeholder) },
            style = NoteeStyle().copy(
                fontSize = 12.5.sp,
                color = if (snapshot.weeklyGoal.isBlank()) Notee.colors.textHint else Notee.colors.text,
            ),
        )
    }

    // Rollover
    if (showRollover) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Notee.colors.accent.copy(alpha = 0.10f))
                .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(
                    Res.string.agenda_rollover_banner,
                    openRollover.size,
                    snapshot.weekStart.minusDays(7).weekNumber(),
                ),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.agenda_rollover_button),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(Notee.colors.accent)
                        .clickable { callbacks.onRolloverPreviousWeek() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
                Text(
                    text = stringResource(Res.string.agenda_rollover_dismiss),
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    modifier = Modifier.clickable { callbacks.onDismissRollover() }.padding(horizontal = 4.dp),
                )
            }
        }
    }

    // Weekly tasks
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
                text = stringResource(Res.string.agenda_weekly_tasks_label),
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
            Text(
                text = "+",
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                modifier = Modifier.clickable { callbacks.onOpenAddWeeklyTask() }.padding(horizontal = 4.dp),
            )
        }
        if (snapshot.weeklyTasks.isEmpty()) {
            Text(
                text = stringResource(Res.string.agenda_weekly_tasks_empty),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
            )
        } else {
            snapshot.weeklyTasks.forEach { tv ->
                AgendaTaskRow(
                    taskView = tv,
                    spaceDotColor = spaceDotColorIfNeeded(tv.task.spaceId, scopeAllSpaces, spaceById, defaultAccent),
                    onToggleDone = { callbacks.onToggleTaskDone(tv.task.uuid) },
                    onTogglePriority = { callbacks.onToggleTaskPriority(tv.task.uuid) },
                    onLinkNote = { callbacks.onLinkNoteToTask(tv.task.uuid) },
                    onUnlinkNote = { callbacks.onUnlinkNoteFromTask(tv.task.uuid) },
                    onDelete = { callbacks.onDeleteTask(tv.task.uuid) },
                    onOpenNote = { tv.linkedNoteId?.let(callbacks.onOpenNote) },
                )
            }
        }
    }

    // Pinned notes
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
                text = stringResource(Res.string.agenda_pinned_notes_label),
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
            Text(
                text = stringResource(Res.string.agenda_pin_note_button),
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                modifier = Modifier.clickable { callbacks.onOpenPinNotePicker() },
            )
        }
        if (snapshot.pinnedNotes.isEmpty()) {
            Text(
                text = stringResource(Res.string.agenda_pinned_notes_empty),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
            )
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                snapshot.pinnedNotes.forEach { pv ->
                    AgendaPinnedNoteChip(
                        view = pv,
                        spaceDotColor = spaceDotColorIfNeeded(pv.pinned.spaceId, scopeAllSpaces, spaceById, defaultAccent),
                        onOpen = { pv.noteId?.let(callbacks.onOpenNote) },
                        onUnpin = { callbacks.onUnpinNote(pv.pinned.uuid) },
                    )
                }
            }
        }
    }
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

@Composable
fun AgendaTaskRow(
    taskView: AgendaTaskView,
    spaceDotColor: Color?,
    onToggleDone: () -> Unit,
    onTogglePriority: () -> Unit,
    onLinkNote: () -> Unit,
    onUnlinkNote: () -> Unit,
    onDelete: () -> Unit,
    onOpenNote: () -> Unit,
) {
    val task = taskView.task
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (hovered || menuOpen) Notee.colors.insetBgSoft else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onToggleDone)
            .padding(vertical = 2.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(modifier = Modifier.padding(top = 2.dp)) {
            AgendaCheckboxBox(done = task.done, priority = task.priority)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (task.priority && !task.done) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Notee.colors.accent))
                }
                Text(
                    text = task.title,
                    style = NoteeStyle().copy(
                        fontSize = 12.sp,
                        fontWeight = if (task.priority && !task.done) FontWeight.SemiBold else FontWeight.Normal,
                        textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (task.done) Notee.colors.textMuted else Notee.colors.text,
                    ),
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (spaceDotColor != null) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(spaceDotColor))
                }
            }
            if (taskView.linkedNoteTitle != null) {
                Text(
                    text = "↗ ${taskView.linkedNoteTitle}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.accent),
                    modifier = Modifier.clickable(onClick = onOpenNote),
                )
            }
        }
        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (hovered || menuOpen) {
                NoteeIconButton(
                    icon = ActionbarIconPack.Dots,
                    onClick = { menuOpen = true },
                    tooltip = Res.string.agenda_a11y_task_options,
                    size = 20.dp,
                    iconSize = 13.dp,
                    tint = Notee.colors.textMuted,
                )
            }
            if (menuOpen) {
                NoteeMenu(
                    expanded = true,
                    onDismissRequest = { menuOpen = false },
                    entries = listOfNotNull(
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.agenda_menu_toggle_priority),
                            icon = AgendaIconStar,
                            onClick = { menuOpen = false; onTogglePriority() },
                        ),
                        NoteeMenuEntry.Action(
                            label = stringResource(Res.string.agenda_menu_link_note),
                            icon = ActionbarIconPack.FileDescription,
                            onClick = { menuOpen = false; onLinkNote() },
                        ),
                        if (task.linkedNoteUuid != null) {
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.agenda_menu_unlink_note),
                                onClick = { menuOpen = false; onUnlinkNote() },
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
) {
    val tmpl = view.template
    val swatch = magnetColorOf(tmpl?.color)
    val done = view.instance.done
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }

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
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(swatch.copy(alpha = chipBgAlpha))
                .border(0.75.dp, swatch.copy(alpha = chipBorderAlpha), RoundedCornerShape(999.dp))
                .clickable(interactionSource = interaction, indication = null, onClick = onToggleDone)
                .padding(start = 7.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
        ) {
            Icon(
                imageVector = if (done) AgendaIconCheck else agendaIconFor(tmpl?.iconKey ?: "sparkles"),
                contentDescription = null,
                tint = swatch.copy(alpha = if (done) 0.65f else 1f),
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = tmpl?.label ?: "Magnet",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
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
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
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

@Composable
private fun AgendaDayNoteRow(
    view: AgendaPinnedNoteView,
    spaceDotColor: Color?,
    onOpen: () -> Unit,
    onDetach: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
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

@Composable
fun AgendaPinnedNoteChip(
    view: AgendaPinnedNoteView,
    spaceDotColor: Color?,
    onOpen: () -> Unit,
    onUnpin: () -> Unit,
    removeLabelRes: StringResource = Res.string.agenda_menu_unpin_note,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Notee.colors.cardBg)
                .border(
                    0.5.dp,
                    if (hovered || menuOpen) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.cardBorder,
                    RoundedCornerShape(8.dp),
                )
                .clickable(
                    enabled = !view.isLockedOrMissing,
                    interactionSource = interaction,
                    indication = null,
                    onClick = onOpen,
                )
                .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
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
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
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

@Composable
fun AgendaCheckboxBox(done: Boolean, priority: Boolean) {
    Box(
        modifier = Modifier
            .size(15.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (done) Notee.colors.accent else Color.Transparent)
            .border(
                width = 1.25.dp,
                color = when {
                    done -> Notee.colors.accent
                    priority -> Notee.colors.accent
                    else -> Notee.colors.border
                },
                shape = RoundedCornerShape(4.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(
                imageVector = AgendaIconCheck,
                contentDescription = null,
                tint = Notee.colors.onAccent,
                modifier = Modifier.size(11.dp),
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
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Notee.colors.cardBg else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Notee.colors.text else Notee.colors.textMuted,
            ),
        )
    }
}

fun spaceDotColorIfNeeded(
    spaceId: Long,
    scopeAllSpaces: Boolean,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
): Color? {
    if (!scopeAllSpaces) return null
    val space = spaceById[spaceId] ?: return accentColorOf(defaultAccent)
    return accentColorOf(space.accentColor ?: defaultAccent)
}
