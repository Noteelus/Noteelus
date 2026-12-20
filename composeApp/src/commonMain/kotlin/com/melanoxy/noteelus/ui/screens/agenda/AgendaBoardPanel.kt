package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaLinkedNoteRef
import com.melanoxy.noteelus.data.agenda.AgendaResolvedAttachmentInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedEventInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedTaskInfo
import com.melanoxy.noteelus.data.agenda.AgendaSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.agenda.DEFAULT_AGENDA_BOARD_HEIGHT_DP
import com.melanoxy.noteelus.data.agenda.MAX_AGENDA_BOARD_HEIGHT_DP
import com.melanoxy.noteelus.data.agenda.MIN_AGENDA_BOARD_HEIGHT_DP
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Paperclip
import com.melanoxy.noteelus.ui.theme.AmberGoldColor
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.utils.verticalResizePointerIcon
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_a11y_task_options
import noteelus.composeapp.generated.resources.agenda_board_a11y_add_in_col
import noteelus.composeapp.generated.resources.agenda_board_a11y_toggle_urgent
import noteelus.composeapp.generated.resources.agenda_board_add_due
import noteelus.composeapp.generated.resources.agenda_board_add_note
import noteelus.composeapp.generated.resources.agenda_board_add_task
import noteelus.composeapp.generated.resources.agenda_board_archives_link
import noteelus.composeapp.generated.resources.agenda_board_clear_done
import noteelus.composeapp.generated.resources.agenda_board_col_done
import noteelus.composeapp.generated.resources.agenda_board_col_todo
import noteelus.composeapp.generated.resources.agenda_board_col_waiting
import noteelus.composeapp.generated.resources.agenda_board_col_waiting_short
import noteelus.composeapp.generated.resources.agenda_board_collapsed_summary
import noteelus.composeapp.generated.resources.agenda_board_dialog_edit_title
import noteelus.composeapp.generated.resources.agenda_board_drawer_archived_tab
import noteelus.composeapp.generated.resources.agenda_board_drawer_close
import noteelus.composeapp.generated.resources.agenda_board_drawer_empty
import noteelus.composeapp.generated.resources.agenda_board_drawer_expired_tab
import noteelus.composeapp.generated.resources.agenda_board_due_expired_label
import noteelus.composeapp.generated.resources.agenda_board_due_today
import noteelus.composeapp.generated.resources.agenda_board_due_tomorrow
import noteelus.composeapp.generated.resources.agenda_board_empty_col
import noteelus.composeapp.generated.resources.agenda_board_expired_count
import noteelus.composeapp.generated.resources.agenda_board_inline_placeholder
import noteelus.composeapp.generated.resources.agenda_board_menu_edit
import noteelus.composeapp.generated.resources.agenda_board_menu_move_done
import noteelus.composeapp.generated.resources.agenda_board_menu_move_todo
import noteelus.composeapp.generated.resources.agenda_board_menu_move_waiting
import noteelus.composeapp.generated.resources.agenda_board_reopen
import noteelus.composeapp.generated.resources.agenda_board_rescue_clear
import noteelus.composeapp.generated.resources.agenda_board_rescue_today
import noteelus.composeapp.generated.resources.agenda_board_subtask_clear_date_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_delete_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_edit_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_link_note_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_placeholder
import noteelus.composeapp.generated.resources.agenda_board_subtask_toggle_expand
import noteelus.composeapp.generated.resources.agenda_board_subtask_unlink_attachment_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_unlink_event_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_unlink_note_a11y
import noteelus.composeapp.generated.resources.agenda_board_subtask_unlink_task_a11y
import noteelus.composeapp.generated.resources.agenda_board_title
import noteelus.composeapp.generated.resources.agenda_collapse
import noteelus.composeapp.generated.resources.agenda_event_delete
import noteelus.composeapp.generated.resources.agenda_event_dialog_edit
import noteelus.composeapp.generated.resources.agenda_expand
import noteelus.composeapp.generated.resources.agenda_menu_delete_task
import noteelus.composeapp.generated.resources.agenda_menu_link_note
import noteelus.composeapp.generated.resources.agenda_menu_toggle_priority
import noteelus.composeapp.generated.resources.agenda_menu_unlink_attachment
import noteelus.composeapp.generated.resources.agenda_menu_unlink_event
import noteelus.composeapp.generated.resources.agenda_menu_unlink_note
import noteelus.composeapp.generated.resources.agenda_menu_unlink_task
import noteelus.composeapp.generated.resources.agenda_notes_count_short
import noteelus.composeapp.generated.resources.agenda_pin_note_button
import noteelus.composeapp.generated.resources.agenda_pinned_notes_empty
import noteelus.composeapp.generated.resources.agenda_pinned_notes_label
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private enum class BoardDrawerTab { Expired, Archived }

@Composable
private fun boardRoleColors(status: AgendaBoardStatus): Pair<Color, Color> {
    val dark = Notee.colors.isDark
    return when (status) {
        AgendaBoardStatus.TODO -> Notee.colors.insetBg to Notee.colors.text
        AgendaBoardStatus.WAITING -> {
            val bg = AmberGoldColor.copy(alpha = if (dark) 0.06f else 0.08f)
            val title = if (dark) AmberGoldColor else Color(0xFFC98516)
            bg to title
        }
        AgendaBoardStatus.DONE -> {
            val bg = ForestGreenColor.copy(alpha = if (dark) 0.06f else 0.075f)
            val title = if (dark) ForestGreenColor else Color(0xFF4B9E51)
            bg to title
        }
    }
}

@Composable
fun formatBoardDueDate(iso: String, today: AgendaDate): Pair<String, Boolean> {
    val parsed = AgendaDate.parse(iso) ?: return iso to false
    if (parsed == today) return stringResource(Res.string.agenda_board_due_today) to true
    if (parsed == today.plusDays(1)) return stringResource(Res.string.agenda_board_due_tomorrow) to false
    val weekStart = today.weekStartMonday()
    val weekEnd = weekStart.plusDays(6)
    if (parsed >= weekStart && parsed <= weekEnd) {
        return "${weekdayShortLabel(parsed.dayOfWeek)} ${parsed.day}" to false
    }
    return "${parsed.day} ${monthShortLabel(parsed.month)}" to false
}

@Composable
internal fun <T> Modifier.collapseExpandedOnOutsideClick(
    containerCoordsProvider: () -> LayoutCoordinates?,
    expandedCoordsMap: Map<String, LayoutCoordinates>,
    captureExpandedAtDown: () -> T?,
    onCollapseAtRelease: (T) -> Unit,
): Modifier {
    val currentCapture by rememberUpdatedState(captureExpandedAtDown)
    val currentCollapse by rememberUpdatedState(onCollapseAtRelease)
    return this.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Touch && !currentEvent.buttons.isPrimaryPressed) {
                return@awaitEachGesture
            }
            val snapshot = currentCapture() ?: return@awaitEachGesture
            val container = containerCoordsProvider()
            if (container != null && container.isAttached) {
                val clickedInsideAnyExpanded = expandedCoordsMap.values.any { card ->
                    card.isAttached && container.localBoundingBoxOf(card, clipBounds = false).contains(down.position)
                }
                if (clickedInsideAnyExpanded) {
                    return@awaitEachGesture
                }
            }
            var movedTooFar = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    movedTooFar = true
                }
                if (!change.pressed) {
                    if (!movedTooFar) {
                        currentCollapse(snapshot)
                    }
                    break
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaBoardPanel(
    snapshot: AgendaWeekSnapshot,
    today: AgendaDate,
    stripOpen: Boolean,
    boardHeightDp: Float,
    onBoardHeightChange: (Float) -> Unit,
    hoveredDropStatus: AgendaBoardStatus?,
    onColumnCoordinatesKnown: (AgendaBoardStatus, LayoutCoordinates) -> Unit,
    onTaskDragStart: (AgendaTaskView, LayoutCoordinates, Offset) -> Unit,
    onTaskDragMove: (LayoutCoordinates, Offset) -> Unit,
    onTaskDragEnd: () -> Unit,
    onTaskDragCancel: () -> Unit,
    callbacks: AgendaUiCallbacks,
    focusTarget: AgendaCalendarFocusTarget? = null,
    expandedSubtaskUuids: Set<String> = emptySet(),
    onExpandedSubtaskUuidsChange: ((Set<String>) -> Unit)? = null,
    onExpandedCardCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    hoveredSubtaskReorderTarget: Pair<String, Int>? = null,
    draggingSubtaskKey: Pair<String, String>? = null,
    onSubtaskListCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    onSubtaskRowCoordinatesKnown: (String, String, LayoutCoordinates?) -> Unit = { _, _, _ -> },
    onSubtaskDragStart: ((AgendaTaskView, AgendaSubtask, LayoutCoordinates, Offset) -> Unit)? = null,
    onSubtaskDragMove: ((LayoutCoordinates, Offset) -> Unit)? = null,
    onSubtaskDragEnd: (() -> Unit)? = null,
    onSubtaskDragCancel: (() -> Unit)? = null,
) {
    val boardInteraction = remember { MutableInteractionSource() }
    val boardHovered by boardInteraction.collectIsHoveredAsState()
    val density = LocalDensity.current

    var liveHeightDp by remember {
        mutableFloatStateOf(boardHeightDp.coerceIn(MIN_AGENDA_BOARD_HEIGHT_DP, MAX_AGENDA_BOARD_HEIGHT_DP))
    }
    var resizing by remember { mutableStateOf(false) }
    LaunchedEffect(boardHeightDp) {
        if (!resizing) {
            liveHeightDp = boardHeightDp.coerceIn(MIN_AGENDA_BOARD_HEIGHT_DP, MAX_AGENDA_BOARD_HEIGHT_DP)
        }
    }
    val currentOnHeightChange by rememberUpdatedState(onBoardHeightChange)
    DisposableEffect(Unit) {
        onDispose {
            if (resizing) {
                currentOnHeightChange(liveHeightDp)
            }
        }
    }

    var drawerOpen by remember { mutableStateOf(false) }
    var drawerTab by remember { mutableStateOf(BoardDrawerTab.Expired) }
    var inlineAddingCol by remember { mutableStateOf<AgendaBoardStatus?>(null) }
    var localExpandedUuids by remember(expandedSubtaskUuids) { mutableStateOf(expandedSubtaskUuids) }
    val activeExpandedUuids = if (onExpandedSubtaskUuidsChange != null) expandedSubtaskUuids else localExpandedUuids
    val setExpandedUuids: (Set<String>) -> Unit = { next ->
        if (onExpandedSubtaskUuidsChange != null) {
            onExpandedSubtaskUuidsChange(next)
        } else {
            localExpandedUuids = next
        }
    }
    val toggleCardExpanded: (String) -> Unit = { uuid ->
        setExpandedUuids(if (uuid in activeExpandedUuids) activeExpandedUuids - uuid else setOf(uuid))
    }
    var boardBoxCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val localExpandedCardCoords = remember { mutableStateMapOf<String, LayoutCoordinates>() }
    val handleExpandedCardCoordsKnown: (String, LayoutCoordinates?) -> Unit = { uuid, coords ->
        if (coords == null) {
            localExpandedCardCoords.remove(uuid)
        } else {
            localExpandedCardCoords[uuid] = coords
        }
        onExpandedCardCoordinatesKnown(uuid, coords)
    }

    val expiredCount = snapshot.boardExpiredTasks.size
    val archivedCount = snapshot.boardArchivedTasks.size
    val amberText = if (Notee.colors.isDark) AmberGoldColor else Color(0xFFC98516)
    val greenText = if (Notee.colors.isDark) ForestGreenColor else Color(0xFF4B9E51)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { boardBoxCoords = it }
            .then(
                if (onExpandedSubtaskUuidsChange == null) {
                    Modifier.collapseExpandedOnOutsideClick(
                        containerCoordsProvider = { boardBoxCoords },
                        expandedCoordsMap = localExpandedCardCoords,
                        captureExpandedAtDown = { localExpandedUuids.takeIf { it.isNotEmpty() } },
                        onCollapseAtRelease = { atDown -> localExpandedUuids = localExpandedUuids - atDown },
                    )
                } else Modifier
            )
            .hoverable(boardInteraction)
            .clip(RoundedCornerShape(12.dp))
            .background(Notee.colors.cardBg)
            .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(12.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (stripOpen) 12.dp else 10.dp,
                    bottom = if (stripOpen) 16.dp else 10.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Single calm C1 header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = if (!stripOpen) {
                    Modifier
                        .weight(1f)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { callbacks.onToggleStripOpen() }
                } else {
                    Modifier.weight(1f)
                },
            ) {
                Text(
                    text = stringResource(Res.string.agenda_board_title),
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                )
                if (!stripOpen) {
                    val summary = buildString {
                        append(
                            stringResource(
                                Res.string.agenda_board_collapsed_summary,
                                snapshot.boardTodoTasks.size,
                                snapshot.boardWaitingTasks.size,
                            )
                        )
                        if (expiredCount > 0) {
                            append(" · ")
                            append(stringResource(Res.string.agenda_board_expired_count, expiredCount))
                        }
                        append(" · ")
                        append(stringResource(Res.string.agenda_notes_count_short, snapshot.pinnedNotes.size))
                    }
                    Text(
                        text = summary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (stripOpen) {
                    if (expiredCount > 0 || archivedCount > 0) {
                        val drawerLabel = if (expiredCount > 0) {
                            stringResource(Res.string.agenda_board_expired_count, expiredCount)
                        } else {
                            stringResource(Res.string.agenda_board_archives_link)
                        }
                        Text(
                            text = drawerLabel,
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = if (expiredCount > 0) FontWeight.Medium else FontWeight.Normal,
                                color = if (expiredCount > 0) amberText else Notee.colors.textMuted,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (drawerOpen) Notee.colors.insetBg else Color.Transparent)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable {
                                    if (!drawerOpen) {
                                        drawerTab = if (expiredCount > 0) BoardDrawerTab.Expired else BoardDrawerTab.Archived
                                    }
                                    drawerOpen = !drawerOpen
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = stringResource(Res.string.agenda_board_add_task),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Notee.colors.accent.copy(alpha = 0.12f))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { callbacks.onOpenAddBoardTask(AgendaBoardStatus.TODO) }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = stringResource(if (stripOpen) Res.string.agenda_collapse else Res.string.agenda_expand),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { callbacks.onToggleStripOpen() },
                )
            }
        }

        if (!stripOpen) return@Column

        // Collapsible hidden drawer (Expirées / Archivées)
        AnimatedVisibility(visible = drawerOpen) {
            AgendaBoardHiddenDrawer(
                expiredTasks = snapshot.boardExpiredTasks,
                archivedTasks = snapshot.boardArchivedTasks,
                today = today,
                activeTab = drawerTab,
                onSelectTab = { drawerTab = it },
                onClose = { drawerOpen = false },
                callbacks = callbacks,
            )
        }

        // 4 equal columns: À faire | En attente | Fait | Notes épinglées
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(liveHeightDp.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AgendaBoardTaskColumn(
                status = AgendaBoardStatus.TODO,
                title = stringResource(Res.string.agenda_board_col_todo),
                tasks = snapshot.boardTodoTasks,
                today = today,
                isDropTarget = hoveredDropStatus == AgendaBoardStatus.TODO,
                isInlineAdding = inlineAddingCol == AgendaBoardStatus.TODO,
                onStartInlineAdd = { inlineAddingCol = AgendaBoardStatus.TODO },
                onCancelInlineAdd = { inlineAddingCol = null },
                onSubmitInlineAdd = { title ->
                    callbacks.onQuickAddBoardTask(title, AgendaBoardStatus.TODO)
                    inlineAddingCol = null
                },
                onCoordinatesKnown = { onColumnCoordinatesKnown(AgendaBoardStatus.TODO, it) },
                onTaskDragStart = onTaskDragStart,
                onTaskDragMove = onTaskDragMove,
                onTaskDragEnd = onTaskDragEnd,
                onTaskDragCancel = onTaskDragCancel,
                callbacks = callbacks,
                focusTarget = focusTarget,
                expandedSubtaskUuids = activeExpandedUuids,
                onToggleCardExpanded = toggleCardExpanded,
                onExpandedCardCoordinatesKnown = handleExpandedCardCoordsKnown,
                hoveredSubtaskReorderTarget = hoveredSubtaskReorderTarget,
                draggingSubtaskKey = draggingSubtaskKey,
                onSubtaskListCoordinatesKnown = onSubtaskListCoordinatesKnown,
                onSubtaskRowCoordinatesKnown = onSubtaskRowCoordinatesKnown,
                onSubtaskDragStart = onSubtaskDragStart,
                onSubtaskDragMove = onSubtaskDragMove,
                onSubtaskDragEnd = onSubtaskDragEnd,
                onSubtaskDragCancel = onSubtaskDragCancel,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )

            AgendaBoardTaskColumn(
                status = AgendaBoardStatus.WAITING,
                title = stringResource(Res.string.agenda_board_col_waiting),
                tasks = snapshot.boardWaitingTasks,
                today = today,
                isDropTarget = hoveredDropStatus == AgendaBoardStatus.WAITING,
                isInlineAdding = inlineAddingCol == AgendaBoardStatus.WAITING,
                onStartInlineAdd = { inlineAddingCol = AgendaBoardStatus.WAITING },
                onCancelInlineAdd = { inlineAddingCol = null },
                onSubmitInlineAdd = { title ->
                    callbacks.onQuickAddBoardTask(title, AgendaBoardStatus.WAITING)
                    inlineAddingCol = null
                },
                onCoordinatesKnown = { onColumnCoordinatesKnown(AgendaBoardStatus.WAITING, it) },
                onTaskDragStart = onTaskDragStart,
                onTaskDragMove = onTaskDragMove,
                onTaskDragEnd = onTaskDragEnd,
                onTaskDragCancel = onTaskDragCancel,
                callbacks = callbacks,
                focusTarget = focusTarget,
                expandedSubtaskUuids = activeExpandedUuids,
                onToggleCardExpanded = toggleCardExpanded,
                onExpandedCardCoordinatesKnown = handleExpandedCardCoordsKnown,
                hoveredSubtaskReorderTarget = hoveredSubtaskReorderTarget,
                draggingSubtaskKey = draggingSubtaskKey,
                onSubtaskListCoordinatesKnown = onSubtaskListCoordinatesKnown,
                onSubtaskRowCoordinatesKnown = onSubtaskRowCoordinatesKnown,
                onSubtaskDragStart = onSubtaskDragStart,
                onSubtaskDragMove = onSubtaskDragMove,
                onSubtaskDragEnd = onSubtaskDragEnd,
                onSubtaskDragCancel = onSubtaskDragCancel,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )

            AgendaBoardTaskColumn(
                status = AgendaBoardStatus.DONE,
                title = stringResource(Res.string.agenda_board_col_done),
                tasks = snapshot.boardDoneTasks,
                today = today,
                isDropTarget = hoveredDropStatus == AgendaBoardStatus.DONE,
                isInlineAdding = false,
                onStartInlineAdd = {},
                onCancelInlineAdd = {},
                onSubmitInlineAdd = {},
                onCoordinatesKnown = { onColumnCoordinatesKnown(AgendaBoardStatus.DONE, it) },
                onTaskDragStart = onTaskDragStart,
                onTaskDragMove = onTaskDragMove,
                onTaskDragEnd = onTaskDragEnd,
                onTaskDragCancel = onTaskDragCancel,
                callbacks = callbacks,
                focusTarget = focusTarget,
                titleColorOverride = greenText,
                expandedSubtaskUuids = activeExpandedUuids,
                onToggleCardExpanded = toggleCardExpanded,
                onExpandedCardCoordinatesKnown = handleExpandedCardCoordsKnown,
                hoveredSubtaskReorderTarget = hoveredSubtaskReorderTarget,
                draggingSubtaskKey = draggingSubtaskKey,
                onSubtaskListCoordinatesKnown = onSubtaskListCoordinatesKnown,
                onSubtaskRowCoordinatesKnown = onSubtaskRowCoordinatesKnown,
                onSubtaskDragStart = onSubtaskDragStart,
                onSubtaskDragMove = onSubtaskDragMove,
                onSubtaskDragEnd = onSubtaskDragEnd,
                onSubtaskDragCancel = onSubtaskDragCancel,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )

            // Column 4: Pinned notes
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Notee.colors.insetBg)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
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
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textHint),
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    ) {
                        snapshot.pinnedNotes.forEach { pv ->
                            AgendaPinnedNoteChip(
                                view = pv,
                                spaceDotColor = null,
                                onOpen = { pv.noteId?.let(callbacks.onOpenNote) },
                                onUnpin = { callbacks.onUnpinNote(pv.pinned.uuid) },
                            )
                        }
                    }
                }
            }
        }
        }

        // Top-edge resize grip when expanded (overlaid in top padding so top & bottom white margins stay equal)
        if (stripOpen) {
            val resizeInteraction = remember { MutableInteractionSource() }
            val resizeHovered by resizeInteraction.collectIsHoveredAsState()
            var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(12.dp)
                    .testTag("agenda_board_resize_handle")
                    .onGloballyPositioned { handleCoords = it }
                    .hoverable(resizeInteraction)
                    .pointerHoverIcon(verticalResizePointerIcon())
                    .pointerInput(Unit) {
                        var dragStartRootY = Float.NaN
                        var dragStartHeightDp = 0f
                        detectVerticalDragGestures(
                            onDragStart = { startOffset ->
                                resizing = true
                                dragStartHeightDp = liveHeightDp
                                dragStartRootY = handleCoords?.localToRoot(startOffset)?.y ?: Float.NaN
                            },
                            onDragEnd = {
                                val finalHeight = liveHeightDp
                                currentOnHeightChange(finalHeight)
                                resizing = false
                            },
                            onDragCancel = {
                                val finalHeight = liveHeightDp
                                currentOnHeightChange(finalHeight)
                                resizing = false
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                val coords = handleCoords
                                val nextHeight = if (coords != null && !dragStartRootY.isNaN()) {
                                    val curRootY = coords.localToRoot(change.position).y
                                    val deltaDp = with(density) { (dragStartRootY - curRootY).toDp().value }
                                    (dragStartHeightDp + deltaDp).coerceIn(
                                        MIN_AGENDA_BOARD_HEIGHT_DP,
                                        MAX_AGENDA_BOARD_HEIGHT_DP,
                                    )
                                } else {
                                    val deltaDp = with(density) { (-dragAmount).toDp().value }
                                    (liveHeightDp + deltaDp).coerceIn(
                                        MIN_AGENDA_BOARD_HEIGHT_DP,
                                        MAX_AGENDA_BOARD_HEIGHT_DP,
                                    )
                                }
                                liveHeightDp = nextHeight
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            when {
                                resizeHovered || resizing -> Notee.colors.accent.copy(alpha = 0.85f)
                                boardHovered -> Notee.colors.textMuted.copy(alpha = 0.55f)
                                else -> Notee.colors.textMuted.copy(alpha = 0.32f)
                            }
                        ),
                )
            }
        }
    }
}

@Composable
private fun AgendaBoardTaskColumn(
    status: AgendaBoardStatus,
    title: String,
    tasks: List<AgendaTaskView>,
    today: AgendaDate,
    isDropTarget: Boolean,
    isInlineAdding: Boolean,
    onStartInlineAdd: () -> Unit,
    onCancelInlineAdd: () -> Unit,
    onSubmitInlineAdd: (String) -> Unit,
    onCoordinatesKnown: (LayoutCoordinates) -> Unit,
    onTaskDragStart: (AgendaTaskView, LayoutCoordinates, Offset) -> Unit,
    onTaskDragMove: (LayoutCoordinates, Offset) -> Unit,
    onTaskDragEnd: () -> Unit,
    onTaskDragCancel: () -> Unit,
    callbacks: AgendaUiCallbacks,
    focusTarget: AgendaCalendarFocusTarget? = null,
    titleColorOverride: Color? = null,
    expandedSubtaskUuids: Set<String> = emptySet(),
    onToggleCardExpanded: (String) -> Unit = {},
    onExpandedCardCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    hoveredSubtaskReorderTarget: Pair<String, Int>? = null,
    draggingSubtaskKey: Pair<String, String>? = null,
    onSubtaskListCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    onSubtaskRowCoordinatesKnown: (String, String, LayoutCoordinates?) -> Unit = { _, _, _ -> },
    onSubtaskDragStart: ((AgendaTaskView, AgendaSubtask, LayoutCoordinates, Offset) -> Unit)? = null,
    onSubtaskDragMove: ((LayoutCoordinates, Offset) -> Unit)? = null,
    onSubtaskDragEnd: (() -> Unit)? = null,
    onSubtaskDragCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val (roleBg, roleTitleColor) = boardRoleColors(status)
    val effectiveTitleColor = titleColorOverride ?: roleTitleColor
    val colInteraction = remember { MutableInteractionSource() }
    val colHovered by colInteraction.collectIsHoveredAsState()

    Column(
        modifier = modifier
            .onGloballyPositioned(onCoordinatesKnown)
            .hoverable(colInteraction)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isDropTarget) Notee.colors.accent.copy(alpha = 0.11f) else roleBg)
            .then(
                if (isDropTarget) Modifier.border(1.25.dp, Notee.colors.accent, RoundedCornerShape(10.dp))
                else Modifier
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (tasks.isNotEmpty()) "$title · ${tasks.size}" else title,
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = effectiveTitleColor),
            )
            if (status == AgendaBoardStatus.DONE) {
                if (tasks.isNotEmpty() && colHovered) {
                    Text(
                        text = stringResource(Res.string.agenda_board_clear_done),
                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { callbacks.onArchiveAllDoneTasks() },
                    )
                }
            } else {
                Text(
                    text = "+",
                    style = NoteeStyle().copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.accent.copy(alpha = if (colHovered || isInlineAdding) 1f else 0.72f),
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onStartInlineAdd() }
                        .padding(horizontal = 4.dp),
                )
            }
        }

        if (isInlineAdding && status != AgendaBoardStatus.DONE) {
            BoardInlineAddInput(
                onSubmit = onSubmitInlineAdd,
                onCancel = onCancelInlineAdd,
            )
        }

        if (tasks.isEmpty() && !isInlineAdding) {
            Text(
                text = stringResource(Res.string.agenda_board_empty_col),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textHint),
            )
        } else {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tasks.forEach { tv ->
                    key(tv.task.uuid) {
                        AgendaBoardTaskChip(
                            taskView = tv,
                            today = today,
                            dragEnabled = true,
                            onToggleDone = { callbacks.onToggleTaskDone(tv.task.uuid) },
                            onTogglePriority = { callbacks.onToggleTaskPriority(tv.task.uuid) },
                            onMoveStatus = { target -> callbacks.onMoveBoardTaskStatus(tv.task.uuid, target) },
                            onEdit = { callbacks.onEditBoardTask(tv) },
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
                            onJumpToDate = callbacks.onJumpToDate,
                            onFocusInCalendar = { dateIso, subtaskId ->
                                callbacks.onFocusTaskInCalendar(tv.task.uuid, dateIso, subtaskId)
                            },
                            isFocused = focusTarget?.boardTaskUuid == tv.task.uuid,
                            focusNonce = focusTarget?.nonce ?: 0L,
                            onToggleSubtask = { subId -> callbacks.onToggleBoardSubtask(tv.task.uuid, subId) },
                            onAddSubtask = { title -> callbacks.onAddBoardSubtask(tv.task.uuid, title) },
                            onRenameSubtask = { subId, newTitle -> callbacks.onRenameBoardSubtask(tv.task.uuid, subId, newTitle) },
                            onDeleteSubtask = { subId -> callbacks.onDeleteBoardSubtask(tv.task.uuid, subId) },
                            onReorderSubtasks = { orderedIds -> callbacks.onReorderBoardSubtasks(tv.task.uuid, orderedIds) },
                            onLinkSubtaskNote = { subId -> callbacks.onLinkNoteToSubtask(tv.task.uuid, subId) },
                            onUnlinkSubtaskNote = { subId -> callbacks.onUnlinkNoteFromSubtask(tv.task.uuid, subId) },
                            onUnlinkSubtaskAttachment = { subId -> callbacks.onUnlinkAttachmentFromSubtask(tv.task.uuid, subId) },
                            onUnlinkSubtaskEvent = { subId -> callbacks.onUnlinkEventFromSubtask(tv.task.uuid, subId) },
                            onUnlinkSubtaskTask = { subId -> callbacks.onUnlinkTaskFromSubtask(tv.task.uuid, subId) },
                            onClearSubtaskDate = { subId -> callbacks.onSetSubtaskDueDate(tv.task.uuid, subId, null) },
                            expanded = tv.task.uuid in expandedSubtaskUuids,
                            onToggleExpanded = { onToggleCardExpanded(tv.task.uuid) },
                            onExpandedCardCoordinatesKnown = { coords -> onExpandedCardCoordinatesKnown(tv.task.uuid, coords) },
                            onDragStart = onTaskDragStart,
                            onDragMove = onTaskDragMove,
                            onDragEnd = onTaskDragEnd,
                            onDragCancel = onTaskDragCancel,
                            hoveredReorderSlot = if (hoveredSubtaskReorderTarget?.first == tv.task.uuid) hoveredSubtaskReorderTarget.second else null,
                            draggingSubtaskId = if (draggingSubtaskKey?.first == tv.task.uuid) draggingSubtaskKey.second else null,
                            onSubtaskListCoordinatesKnown = { coords -> onSubtaskListCoordinatesKnown(tv.task.uuid, coords) },
                            onSubtaskRowCoordinatesKnown = { subId, coords -> onSubtaskRowCoordinatesKnown(tv.task.uuid, subId, coords) },
                            onSubtaskDragStart = onSubtaskDragStart?.let { cb -> { sub, coords, off -> cb(tv, sub, coords, off) } },
                            onSubtaskDragMove = onSubtaskDragMove,
                            onSubtaskDragEnd = onSubtaskDragEnd,
                            onSubtaskDragCancel = onSubtaskDragCancel,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardInlineAddInput(
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.cardBg)
            .border(1.dp, Notee.colors.accent, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        if (draft.isEmpty()) {
            Text(
                text = stringResource(Res.string.agenda_board_inline_placeholder),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
            )
        }
        BasicTextField(
            value = draft,
            onValueChange = { draft = it },
            singleLine = true,
            textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
            cursorBrush = SolidColor(Notee.colors.accent),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.Enter -> {
                                if (draft.isNotBlank()) onSubmit(draft.trim()) else onCancel()
                                true
                            }
                            Key.Escape -> {
                                onCancel()
                                true
                            }
                            else -> false
                        }
                    } else false
                },
        )
    }
}

@Composable
internal fun AgendaSubtaskCheckbox(
    checked: Boolean,
    size: Dp = 13.dp,
    cornerRadius: Dp = 3.5.dp,
    accentOutline: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (checked) Notee.colors.accent else Color.Transparent)
            .border(
                width = if (accentOutline) 1.35.dp else 1.25.dp,
                color = when {
                    checked -> Notee.colors.accent
                    accentOutline -> Notee.colors.accent.copy(alpha = 0.70f)
                    else -> Notee.colors.border
                },
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                imageVector = AgendaIconCheck,
                contentDescription = null,
                tint = Notee.colors.onAccent,
                modifier = Modifier.size((size.value * 0.68f).dp),
            )
        }
    }
}

@Composable
internal fun AgendaSubtaskPercentPill(
    percent: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    comfortable: Boolean = false,
) {
    val greenColor = if (Notee.colors.isDark) Color(0xFF4F9D54) else ForestGreenColor
    val toggleDesc = stringResource(Res.string.agenda_board_subtask_toggle_expand)
    val textColor = when {
        percent >= 100 -> greenColor
        percent > 0 -> Notee.colors.accent
        else -> Notee.colors.textMuted
    }
    val bgColor = when {
        percent >= 100 -> greenColor.copy(alpha = 0.14f)
        percent > 0 -> Notee.colors.accent.copy(alpha = 0.12f)
        else -> Notee.colors.insetBg
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(if (comfortable) 7.dp else 5.dp))
            .background(bgColor)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = toggleDesc }
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (comfortable) 8.dp else 5.dp,
                vertical = if (comfortable) 3.dp else 1.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "$percent% ${if (expanded) "▾" else "▸"}",
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = if (comfortable) 12.sp else 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
            ),
        )
    }
}

@Composable
internal fun AgendaSubtaskProgressBar(
    percent: Int,
    height: Dp = 2.5.dp,
    modifier: Modifier = Modifier,
) {
    val greenColor = if (Notee.colors.isDark) Color(0xFF4F9D54) else ForestGreenColor
    val fraction = (percent / 100f).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(Notee.colors.insetBg),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (percent >= 100) greenColor else Notee.colors.accent),
            )
        }
    }
}

@Composable
internal fun AgendaNextSubtaskPreviewRow(
    subtaskView: AgendaSubtaskView,
    today: AgendaDate?,
    showDueDate: Boolean,
    onToggleDone: () -> Unit,
    onJumpToDueDate: ((AgendaDate) -> Unit)? = null,
    comfortable: Boolean = false,
    tagPrefix: String,
    parentTaskUuid: String,
) {
    val subtask = subtaskView.subtask
    val dueIso = if (showDueDate) subtask.dueDateIso else null
    val parsedDue = dueIso?.let(AgendaDate::parse)
    val dueInfo = if (dueIso != null && today != null) formatBoardDueDate(dueIso, today) else null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_next_subtask_$parentTaskUuid")
            .padding(top = if (comfortable) 1.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (comfortable) 6.dp else 5.dp),
    ) {
        Text(
            text = "↳",
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = if (comfortable) 13.sp else 11.sp,
                color = Notee.colors.textHint,
            ),
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .testTag("${tagPrefix}_next_subtask_check_${subtask.id}")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleDone,
                )
                .padding(if (comfortable) 2.dp else 1.dp),
            contentAlignment = Alignment.Center,
        ) {
            AgendaSubtaskCheckbox(
                checked = subtask.done,
                size = if (comfortable) 15.dp else 12.dp,
                cornerRadius = if (comfortable) 4.dp else 3.dp,
                accentOutline = true,
            )
        }
        Text(
            text = subtask.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(
                fontSize = if (comfortable) 13.sp else 11.5.sp,
                lineHeight = if (comfortable) 18.sp else 15.sp,
                color = Notee.colors.textMuted,
            ),
            modifier = Modifier.weight(1f),
        )
        if (dueInfo != null) {
            val (label, isToday) = dueInfo
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = if (comfortable) 12.sp else 10.5.sp,
                    fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal,
                    color = if (isToday) Notee.colors.accent else Notee.colors.textHint,
                ),
                modifier = if (parsedDue != null && onJumpToDueDate != null) {
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onJumpToDueDate(parsedDue) }
                        .padding(horizontal = 2.dp, vertical = 1.dp)
                } else {
                    Modifier
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AgendaInlineSubtaskRow(
    subtaskView: AgendaSubtaskView,
    today: AgendaDate? = null,
    isEditing: Boolean,
    editDraft: TextFieldValue,
    onEditDraftChange: (TextFieldValue) -> Unit,
    onStartEdit: () -> Unit,
    onCommitEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onLinkNote: (() -> Unit)? = null,
    onUnlinkNote: (() -> Unit)? = null,
    onUnlinkAttachment: (() -> Unit)? = null,
    onUnlinkEvent: (() -> Unit)? = null,
    onUnlinkTask: (() -> Unit)? = null,
    onOpenNote: ((Long) -> Unit)? = null,
    onOpenAttachment: ((AgendaResolvedAttachmentInfo) -> Unit)? = null,
    onOpenEvent: ((AgendaResolvedEventInfo) -> Unit)? = null,
    onEditEvent: ((AgendaResolvedEventInfo) -> Unit)? = null,
    onOpenTask: ((AgendaResolvedTaskInfo) -> Unit)? = null,
    onEditTask: ((AgendaResolvedTaskInfo) -> Unit)? = null,
    onJumpToDate: ((AgendaDate) -> Unit)? = null,
    onClearDate: (() -> Unit)? = null,
    dragEnabled: Boolean = false,
    isDragging: Boolean = false,
    onRowPositioned: (LayoutCoordinates) -> Unit = {},
    onDragStart: ((LayoutCoordinates, Offset) -> Unit)? = null,
    onDragMove: ((LayoutCoordinates, Offset) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onDragCancel: (() -> Unit)? = null,
    rowTagPrefix: String,
    rowBaseBg: Color,
    alwaysShowActions: Boolean = false,
    checkboxSize: Dp = 13.dp,
    checkboxCornerRadius: Dp = 3.5.dp,
    fontSize: TextUnit = 11.5.sp,
    lineHeight: TextUnit = 15.sp,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    checkboxContainerHeight: Dp? = null,
    onEditInputPositioned: (LayoutCoordinates) -> Unit = {},
    comfortable: Boolean = false,
) {
    val subtask = subtaskView.subtask
    if (isEditing) {
        val focusRequester = remember(subtask.id) { FocusRequester() }
        val bringIntoViewRequester = remember(subtask.id) { BringIntoViewRequester() }
        var hadFocus by remember(subtask.id) { mutableStateOf(false) }
        var cancelled by remember(subtask.id) { mutableStateOf(false) }
        LaunchedEffect(subtask.id) {
            focusRequester.requestFocus()
            bringIntoViewRequester.bringIntoView()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { focusRequester.requestFocus() }
                .padding(vertical = 1.dp, horizontal = 2.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggle,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AgendaSubtaskCheckbox(
                    checked = subtask.done,
                    size = checkboxSize,
                    cornerRadius = checkboxCornerRadius,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned(onEditInputPositioned)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.insetBg)
                    .border(0.75.dp, Notee.colors.accent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                BasicTextField(
                    value = editDraft,
                    onValueChange = onEditDraftChange,
                    singleLine = true,
                    textStyle = NoteeStyle().copy(
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = Notee.colors.text,
                    ),
                    cursorBrush = SolidColor(Notee.colors.accent),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${rowTagPrefix}_edit_input_${subtask.id}")
                        .focusRequester(focusRequester)
                        .onFocusChanged { fs ->
                            if (fs.isFocused) {
                                hadFocus = true
                            } else if (hadFocus && !cancelled) {
                                onCommitEdit()
                            }
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown) {
                                when (event.key) {
                                    Key.Enter, Key.NumPadEnter -> {
                                        onCommitEdit()
                                        true
                                    }
                                    Key.Escape -> {
                                        cancelled = true
                                        onCancelEdit()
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
                            .testTag("${rowTagPrefix}_edit_save_${subtask.id}")
                            .clickable(onClick = onCommitEdit),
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
        }
        return
    }

    val rowInteraction = remember(subtask.id) { MutableInteractionSource() }
    val rowHovered by rowInteraction.collectIsHoveredAsState()
    val showActions = rowHovered || alwaysShowActions
    val hoverBg = Notee.colors.insetBgSoft.compositeOver(rowBaseBg)
    val actionOverlayBg = if (rowHovered) hoverBg else rowBaseBg
    var rowCoords by remember(subtask.id) { mutableStateOf<LayoutCoordinates?>(null) }
    var gripCoords by remember(subtask.id) { mutableStateOf<LayoutCoordinates?>(null) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    val dueIso = subtask.dueDateIso
    val parsedDueDate = dueIso?.let { AgendaDate.parse(it) }
    val dueLabel = dueIso?.let { iso -> today?.let { formatBoardDueDate(iso, it).first } ?: iso }
    val hasMeta = dueLabel != null ||
        subtaskView.linkedNoteTitle != null ||
        subtaskView.linkedAttachment != null ||
        subtaskView.linkedEvent != null ||
        subtaskView.linkedTask != null
    val actionCount = (if (onLinkNote != null) 1 else 0) + 2
    val actionSlotDp = if (comfortable) 28 else 19
    val reservedEndPadding = if (alwaysShowActions) (actionCount * actionSlotDp).dp else 0.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                rowCoords = coords
                onRowPositioned(coords)
            }
            .alpha(if (isDragging) 0.42f else 1f)
            .clip(RoundedCornerShape(5.dp))
            .background(if (rowHovered) Notee.colors.insetBgSoft else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .testTag("${rowTagPrefix}_row_${subtask.id}")
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = onToggle,
            )
            .then(
                if (dragEnabled && onDragStart != null && onDragMove != null && onDragEnd != null && onDragCancel != null) {
                    Modifier.pointerInput(subtask.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (down.type != PointerType.Touch && !currentEvent.buttons.isPrimaryPressed) {
                                return@awaitEachGesture
                            }
                            if (down.type == PointerType.Touch) {
                                val row = rowCoords
                                val grip = gripCoords
                                val insideGrip = row != null && grip != null && row.isAttached && grip.isAttached &&
                                    row.localBoundingBoxOf(grip, clipBounds = false).contains(down.position)
                                if (!insideGrip) {
                                    return@awaitEachGesture
                                }
                            }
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
            .padding(vertical = if (comfortable) 5.dp else 2.dp, horizontal = if (comfortable) 4.dp else 2.dp),
    ) {
        Row(
            verticalAlignment = verticalAlignment,
            horizontalArrangement = Arrangement.spacedBy(if (comfortable) 8.dp else 5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (comfortable) 26.dp else 18.dp)
                .padding(end = reservedEndPadding),
        ) {
            if (dragEnabled) {
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { gripCoords = it }
                        .size(width = 10.dp, height = checkboxContainerHeight?.coerceAtLeast(18.dp) ?: 18.dp)
                        .testTag("${rowTagPrefix}_grip_${subtask.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AgendaIconGrip,
                        contentDescription = null,
                        tint = Notee.colors.textHint.copy(alpha = if (rowHovered || isDragging) 0.9f else 0.45f),
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
            if (checkboxContainerHeight != null) {
                Box(modifier = Modifier.height(checkboxContainerHeight.coerceAtLeast(18.dp)), contentAlignment = Alignment.Center) {
                    AgendaSubtaskCheckbox(
                        checked = subtask.done,
                        size = checkboxSize,
                        cornerRadius = checkboxCornerRadius,
                    )
                }
            } else {
                AgendaSubtaskCheckbox(
                    checked = subtask.done,
                    size = checkboxSize,
                    cornerRadius = checkboxCornerRadius,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = subtask.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        textDecoration = if (subtask.done) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (subtask.done) Notee.colors.textMuted else Notee.colors.text,
                    ),
                )
                if (hasMeta) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (dueLabel != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .heightIn(min = 15.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Notee.colors.insetBg)
                                    .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(4.dp))
                                    .testTag("${rowTagPrefix}_date_chip_${subtask.id}")
                                    .then(
                                        if (parsedDueDate != null && onJumpToDate != null) {
                                            Modifier
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable { onJumpToDate(parsedDueDate) }
                                        } else Modifier
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Icon(
                                    imageVector = AgendaIconCalendar,
                                    contentDescription = null,
                                    tint = Notee.colors.textMuted,
                                    modifier = Modifier.size(9.5.dp),
                                )
                                Text(
                                    text = dueLabel,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 10.sp, color = Notee.colors.textMuted),
                                )
                                if (onClearDate != null) {
                                    NoteeIconButton(
                                        icon = NoteeIconPack.X,
                                        onClick = onClearDate,
                                        tooltip = Res.string.agenda_board_subtask_clear_date_a11y,
                                        size = 12.dp,
                                        iconSize = 8.dp,
                                        tint = Notee.colors.textMuted.copy(alpha = if (showActions) 0.95f else 0.42f),
                                        canFocus = false,
                                        modifier = Modifier.testTag("${rowTagPrefix}_clear_date_${subtask.id}"),
                                    )
                                }
                            }
                        }
                        val noteTitle = subtaskView.linkedNoteTitle
                        if (noteTitle != null) {
                            val noteId = subtaskView.linkedNoteId
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .heightIn(min = 15.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Notee.colors.accent.copy(alpha = 0.10f))
                                    .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(4.dp))
                                    .testTag("${rowTagPrefix}_note_chip_${subtask.id}")
                                    .then(
                                        if (noteId != null && onOpenNote != null) {
                                            Modifier
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable { onOpenNote(noteId) }
                                        } else Modifier
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Icon(
                                    imageVector = subtaskView.linkedNoteIcon?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription,
                                    contentDescription = null,
                                    tint = Notee.colors.accent,
                                    modifier = Modifier.size(9.5.dp),
                                )
                                Text(
                                    text = noteTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 10.sp, color = Notee.colors.accent),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (onUnlinkNote != null) {
                                    NoteeIconButton(
                                        icon = NoteeIconPack.X,
                                        onClick = onUnlinkNote,
                                        tooltip = Res.string.agenda_board_subtask_unlink_note_a11y,
                                        size = 12.dp,
                                        iconSize = 8.dp,
                                        tint = Notee.colors.accent.copy(alpha = if (showActions) 0.95f else 0.42f),
                                        canFocus = false,
                                        modifier = Modifier.testTag("${rowTagPrefix}_unlink_note_${subtask.id}"),
                                    )
                                }
                            }
                        }
                        val att = subtaskView.linkedAttachment
                        if (att != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .heightIn(min = 15.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Notee.colors.accent.copy(alpha = 0.10f))
                                    .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(4.dp))
                                    .testTag("${rowTagPrefix}_attachment_chip_${subtask.id}")
                                    .then(
                                        if (onOpenAttachment != null) {
                                            Modifier
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable { onOpenAttachment(att) }
                                        } else Modifier
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Icon(
                                    imageVector = agendaAttachmentIcon(att.extension),
                                    contentDescription = null,
                                    tint = Notee.colors.accent,
                                    modifier = Modifier.size(9.5.dp),
                                )
                                Text(
                                    text = att.displayName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 10.sp, color = Notee.colors.accent),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (onUnlinkAttachment != null) {
                                    NoteeIconButton(
                                        icon = NoteeIconPack.X,
                                        onClick = onUnlinkAttachment,
                                        tooltip = Res.string.agenda_board_subtask_unlink_attachment_a11y,
                                        size = 12.dp,
                                        iconSize = 8.dp,
                                        tint = Notee.colors.accent.copy(alpha = if (showActions) 0.95f else 0.42f),
                                        canFocus = false,
                                        modifier = Modifier.testTag("${rowTagPrefix}_unlink_attachment_${subtask.id}"),
                                    )
                                }
                            }
                        }
                        val subEvent = subtaskView.linkedEvent
                        if (subEvent != null) {
                            val evTint = parseHexColorOrNull(subEvent.colorHex) ?: Notee.colors.accent
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .heightIn(min = 15.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(evTint.copy(alpha = 0.10f))
                                    .border(0.5.dp, evTint.copy(alpha = 0.30f), RoundedCornerShape(4.dp))
                                    .testTag("${rowTagPrefix}_event_chip_${subtask.id}")
                                    .then(
                                        if (onOpenEvent != null) {
                                            Modifier
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable { onOpenEvent(subEvent) }
                                        } else Modifier
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Icon(
                                    imageVector = AgendaIconCalendar,
                                    contentDescription = null,
                                    tint = evTint,
                                    modifier = Modifier.size(9.5.dp),
                                )
                                Text(
                                    text = subEvent.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 10.sp, color = evTint),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (onEditEvent != null && subEvent.eventEntity != null) {
                                    NoteeIconButton(
                                        icon = ActionbarIconPack.Pencil,
                                        onClick = { onEditEvent(subEvent) },
                                        tooltip = Res.string.agenda_event_dialog_edit,
                                        size = 13.dp,
                                        iconSize = 8.5.dp,
                                        tint = evTint.copy(alpha = if (showActions) 0.95f else 0.50f),
                                        canFocus = false,
                                        modifier = Modifier.testTag("${rowTagPrefix}_edit_event_${subtask.id}"),
                                    )
                                }
                                if (onUnlinkEvent != null) {
                                    NoteeIconButton(
                                        icon = NoteeIconPack.X,
                                        onClick = onUnlinkEvent,
                                        tooltip = Res.string.agenda_board_subtask_unlink_event_a11y,
                                        size = 12.dp,
                                        iconSize = 8.dp,
                                        tint = evTint.copy(alpha = if (showActions) 0.95f else 0.42f),
                                        canFocus = false,
                                        modifier = Modifier.testTag("${rowTagPrefix}_unlink_event_${subtask.id}"),
                                    )
                                }
                            }
                        }
                        val subTask = subtaskView.linkedTask
                        if (subTask != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .heightIn(min = 15.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Notee.colors.accent.copy(alpha = 0.10f))
                                    .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(4.dp))
                                    .testTag("${rowTagPrefix}_task_chip_${subtask.id}")
                                    .then(
                                        if (onOpenTask != null) {
                                            Modifier
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable { onOpenTask(subTask) }
                                        } else Modifier
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Icon(
                                    imageVector = AgendaIconTaskLink,
                                    contentDescription = null,
                                    tint = Notee.colors.accent,
                                    modifier = Modifier.size(9.5.dp),
                                )
                                Text(
                                    text = subTask.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(
                                        fontSize = 10.sp,
                                        textDecoration = if (subTask.done) TextDecoration.LineThrough else TextDecoration.None,
                                        color = Notee.colors.accent,
                                    ),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (onEditTask != null) {
                                    NoteeIconButton(
                                        icon = ActionbarIconPack.Pencil,
                                        onClick = { onEditTask(subTask) },
                                        tooltip = Res.string.agenda_board_dialog_edit_title,
                                        size = 13.dp,
                                        iconSize = 8.5.dp,
                                        tint = Notee.colors.accent.copy(alpha = if (showActions) 0.95f else 0.50f),
                                        canFocus = false,
                                        modifier = Modifier.testTag("${rowTagPrefix}_edit_task_${subtask.id}"),
                                    )
                                }
                                if (onUnlinkTask != null) {
                                    NoteeIconButton(
                                        icon = NoteeIconPack.X,
                                        onClick = onUnlinkTask,
                                        tooltip = Res.string.agenda_board_subtask_unlink_task_a11y,
                                        size = 12.dp,
                                        iconSize = 8.dp,
                                        tint = Notee.colors.accent.copy(alpha = if (showActions) 0.95f else 0.42f),
                                        canFocus = false,
                                        modifier = Modifier.testTag("${rowTagPrefix}_unlink_task_${subtask.id}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showActions) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(6.dp))
                    .background(actionOverlayBg)
                    .padding(start = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (comfortable) 2.dp else 1.dp),
            ) {
                val subActionBtnSize = if (comfortable) 26.dp else 18.dp
                if (onLinkNote != null) {
                    NoteeIconButton(
                        icon = AgendaIconLink,
                        onClick = onLinkNote,
                        tooltip = Res.string.agenda_board_subtask_link_note_a11y,
                        size = subActionBtnSize,
                        iconSize = if (comfortable) 14.dp else 10.5.dp,
                        tint = if (subtask.linkedNoteUuid != null ||
                            subtask.linkedAttachmentName != null ||
                            subtask.linkedEventId != null ||
                            subtask.linkedTaskUuid != null
                        ) {
                            Notee.colors.accent
                        } else {
                            Notee.colors.textMuted
                        },
                        canFocus = false,
                        modifier = Modifier.testTag("${rowTagPrefix}_link_note_${subtask.id}"),
                    )
                }
                NoteeIconButton(
                    icon = ActionbarIconPack.Pencil,
                    onClick = onStartEdit,
                    tooltip = Res.string.agenda_board_subtask_edit_a11y,
                    size = subActionBtnSize,
                    iconSize = if (comfortable) 14.dp else 11.dp,
                    tint = Notee.colors.textMuted,
                    canFocus = false,
                    modifier = Modifier.testTag("${rowTagPrefix}_edit_${subtask.id}"),
                )
                NoteeIconButton(
                    icon = NoteeIconPack.X,
                    onClick = onDelete,
                    tooltip = Res.string.agenda_board_subtask_delete_a11y,
                    size = subActionBtnSize,
                    iconSize = if (comfortable) 13.dp else 10.dp,
                    tint = Notee.colors.textMuted,
                    canFocus = false,
                    modifier = Modifier.testTag("${rowTagPrefix}_delete_${subtask.id}"),
                )
            }
        }
    }
}

/**
 * Crisp board task card with optional click-to-expand substep checklist & completion progress,
 * zero hover layout shift, and drag-and-drop support across board columns & calendar days.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaBoardTaskChip(
    taskView: AgendaTaskView,
    today: AgendaDate,
    dragEnabled: Boolean,
    onToggleDone: () -> Unit,
    onTogglePriority: () -> Unit,
    onMoveStatus: (AgendaBoardStatus) -> Unit,
    onEdit: () -> Unit,
    onLinkNote: () -> Unit,
    onUnlinkNote: () -> Unit,
    onUnlinkAttachment: () -> Unit = {},
    onUnlinkEvent: () -> Unit = {},
    onUnlinkTask: () -> Unit = {},
    onDelete: () -> Unit,
    onOpenNote: () -> Unit,
    onOpenNoteId: (Long) -> Unit = {},
    onOpenAttachment: (AgendaResolvedAttachmentInfo) -> Unit = {},
    onOpenEvent: (AgendaResolvedEventInfo) -> Unit = {},
    onEditEvent: (AgendaResolvedEventInfo) -> Unit = {},
    onOpenTask: (AgendaResolvedTaskInfo) -> Unit = {},
    onEditTask: (AgendaResolvedTaskInfo) -> Unit = {},
    onJumpToDate: (AgendaDate) -> Unit = {},
    onFocusInCalendar: ((dateIso: String, subtaskId: String?) -> Unit)? = null,
    isFocused: Boolean = false,
    focusNonce: Long = 0L,
    onToggleSubtask: (String) -> Unit = {},
    onAddSubtask: (String) -> Unit = {},
    onRenameSubtask: (String, String) -> Unit = { _, _ -> },
    onDeleteSubtask: (String) -> Unit = {},
    onReorderSubtasks: (List<String>) -> Unit = {},
    onLinkSubtaskNote: (String) -> Unit = {},
    onUnlinkSubtaskNote: (String) -> Unit = {},
    onUnlinkSubtaskAttachment: (String) -> Unit = {},
    onUnlinkSubtaskEvent: (String) -> Unit = {},
    onUnlinkSubtaskTask: (String) -> Unit = {},
    onClearSubtaskDate: (String) -> Unit = {},
    initialSubstepsExpanded: Boolean = false,
    expanded: Boolean? = null,
    onToggleExpanded: (() -> Unit)? = null,
    onExpandedCardCoordinatesKnown: (LayoutCoordinates?) -> Unit = {},
    onDragStart: (AgendaTaskView, LayoutCoordinates, Offset) -> Unit = { _, _, _ -> },
    onDragMove: (LayoutCoordinates, Offset) -> Unit = { _, _ -> },
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    hoveredReorderSlot: Int? = null,
    draggingSubtaskId: String? = null,
    onSubtaskListCoordinatesKnown: (LayoutCoordinates?) -> Unit = {},
    onSubtaskRowCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    onSubtaskDragStart: ((AgendaSubtask, LayoutCoordinates, Offset) -> Unit)? = null,
    onSubtaskDragMove: ((LayoutCoordinates, Offset) -> Unit)? = null,
    onSubtaskDragEnd: (() -> Unit)? = null,
    onSubtaskDragCancel: (() -> Unit)? = null,
    subtaskDragEnabled: Boolean = true,
    comfortable: Boolean = false,
) {
    val task = taskView.task
    val done = task.done
    val status = AgendaBoardStatus.fromWire(task.boardStatus)
        ?: if (done) AgendaBoardStatus.DONE else AgendaBoardStatus.TODO
    val subtaskViews = taskView.subtaskViews
    val subtasks = taskView.subtasks
    val subtaskPercent = taskView.subtaskCompletionPercent
    val allNotes = taskView.allLinkedNotes
    val allEvents = taskView.allLinkedEvents
    val allTasks = taskView.allLinkedTasks
    val scheduledSubtasks = taskView.scheduledSubtasks

    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var menuOpen by remember { mutableStateOf(false) }
    var localSubstepsOpen by remember(task.uuid, initialSubstepsExpanded) { mutableStateOf(initialSubstepsExpanded) }
    val substepsOpen = expanded ?: localSubstepsOpen
    var inlineSubtaskAdding by remember(task.uuid) { mutableStateOf(false) }
    var inlineSubtaskDraft by remember(task.uuid) { mutableStateOf("") }
    var editingSubtaskId by remember(task.uuid) { mutableStateOf<String?>(null) }
    var editingSubtaskDraft by remember(task.uuid) { mutableStateOf(TextFieldValue("")) }
    val showHoverActions = hovered || menuOpen || !dragEnabled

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
    val startEditingSubtask: (AgendaSubtask) -> Unit = { st ->
        commitEditingSubtask()
        if (inlineSubtaskAdding && inlineSubtaskDraft.isBlank()) {
            inlineSubtaskAdding = false
        }
        editingSubtaskId = st.id
        editingSubtaskDraft = TextFieldValue(
            text = st.title,
            selection = TextRange(st.title.length),
        )
    }

    LaunchedEffect(substepsOpen) {
        if (!substepsOpen) {
            commitEditingSubtask()
            inlineSubtaskAdding = false
            inlineSubtaskDraft = ""
            editingSubtaskId = null
        }
    }

    var chipCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var inputBoxCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var editInputBoxCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var localSubtasksListCoords by remember(task.uuid) { mutableStateOf<LayoutCoordinates?>(null) }
    val localSubtaskRowCoords = remember(task.uuid) { mutableStateMapOf<String, LayoutCoordinates>() }
    var localDraggingSubtaskId by remember(task.uuid) { mutableStateOf<String?>(null) }
    var localHoveredSlot by remember(task.uuid) { mutableStateOf<Int?>(null) }

    val currentTaskView by rememberUpdatedState(taskView)
    val currentSubstepsOpen by rememberUpdatedState(substepsOpen)
    val currentInlineAdding by rememberUpdatedState(inlineSubtaskAdding)
    val currentEditingSubtaskId by rememberUpdatedState(editingSubtaskId)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    val currentOnReorderSubtasks by rememberUpdatedState(onReorderSubtasks)

    fun computeLocalInsertionSlot(listCoords: LayoutCoordinates, localInListY: Float): Int {
        if (!listCoords.isAttached) return 0
        var slot = 0
        for (st in subtasks) {
            val row = localSubtaskRowCoords[st.id]?.takeIf { it.isAttached } ?: continue
            val centerY = listCoords.localBoundingBoxOf(row, clipBounds = false).center.y
            if (localInListY > centerY) slot++
        }
        return slot
    }

    val dueInfo = task.dueDateIso?.let { formatBoardDueDate(it, today) }
    val effectiveHeaderDueIso = task.dueDateIso ?: taskView.nextSubtaskDueDateIso
    val effectiveHeaderDueInfo = effectiveHeaderDueIso?.let { formatBoardDueDate(it, today) }
    val toggleExpanded = {
        if (onToggleExpanded != null) {
            onToggleExpanded()
        } else {
            localSubstepsOpen = !localSubstepsOpen
            if (!localSubstepsOpen) {
                inlineSubtaskAdding = false
                inlineSubtaskDraft = ""
                editingSubtaskId = null
            }
        }
    }

    DisposableEffect(task.uuid, substepsOpen) {
        if (!substepsOpen) {
            localSubtasksListCoords = null
            onSubtaskListCoordinatesKnown(null)
            onExpandedCardCoordinatesKnown(null)
        } else {
            chipCoords?.takeIf { it.isAttached }?.let(onExpandedCardCoordinatesKnown)
        }
        onDispose {
            onSubtaskListCoordinatesKnown(null)
            onExpandedCardCoordinatesKnown(null)
        }
    }

    val cardBringIntoView = remember(task.uuid) { BringIntoViewRequester() }
    LaunchedEffect(isFocused, focusNonce) {
        if (isFocused) {
            cardBringIntoView.bringIntoView()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(cardBringIntoView)
            .onGloballyPositioned { coords ->
                chipCoords = coords
                if (currentSubstepsOpen) {
                    onExpandedCardCoordinatesKnown(coords)
                }
            }
            .clip(RoundedCornerShape(if (comfortable) 12.dp else 9.dp))
            .background(if (isFocused) Notee.colors.accent.copy(alpha = 0.08f).compositeOver(Notee.colors.cardBg) else Notee.colors.cardBg)
            .border(
                width = if (isFocused) 1.75.dp else if (substepsOpen || hovered || menuOpen || (task.priority && !done)) 1.dp else 0.75.dp,
                color = when {
                    isFocused -> Notee.colors.accent
                    substepsOpen -> Notee.colors.accent.copy(alpha = 0.42f)
                    hovered || menuOpen -> Notee.colors.border
                    task.priority && !done -> Notee.colors.accent.copy(alpha = 0.35f)
                    else -> Notee.colors.cardBorder
                },
                shape = RoundedCornerShape(if (comfortable) 12.dp else 9.dp),
            )
            .hoverable(interaction)
            .then(
                if (!substepsOpen) {
                    Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = interaction, indication = null, onClick = toggleExpanded)
                } else Modifier
            )
            .then(
                if (dragEnabled) {
                    Modifier.pointerInput(task.uuid) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (down.type != PointerType.Touch && !currentEvent.buttons.isPrimaryPressed) {
                                return@awaitEachGesture
                            }
                            val chip = chipCoords
                            if (chip != null && chip.isAttached) {
                                val insideAddInput = currentInlineAdding && inputBoxCoords?.let { input ->
                                    input.isAttached && chip.localBoundingBoxOf(input, clipBounds = false).contains(down.position)
                                } == true
                                val insideEditInput = currentEditingSubtaskId != null && editInputBoxCoords?.let { input ->
                                    input.isAttached && chip.localBoundingBoxOf(input, clipBounds = false).contains(down.position)
                                } == true
                                val insideSubtasksList = currentSubstepsOpen && localSubtasksListCoords?.let { list ->
                                    list.isAttached && chip.localBoundingBoxOf(list, clipBounds = false).contains(down.position)
                                } == true
                                if (insideAddInput || insideEditInput || insideSubtasksList) {
                                    return@awaitEachGesture
                                }
                            }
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
                                            currentOnDragEnd()
                                        }
                                        break
                                    }
                                    if (!dragged && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        dragged = true
                                        chipCoords?.let { currentOnDragStart(currentTaskView, it, change.position) }
                                    }
                                    if (dragged) {
                                        change.consume()
                                        chipCoords?.let { currentOnDragMove(it, change.position) }
                                    }
                                }
                            } finally {
                                if (dragged && !finished) {
                                    currentOnDragCancel()
                                }
                            }
                        }
                    }
                } else Modifier
            )
            .padding(
                horizontal = if (comfortable) 13.dp else 9.dp,
                vertical = if (comfortable) 11.dp else 6.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(if (comfortable) 8.dp else 5.dp),
    ) {
        val headerInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (comfortable) 26.dp else 18.dp)
                .then(
                    if (substepsOpen) {
                        Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(interactionSource = headerInteraction, indication = null, onClick = toggleExpanded)
                    } else Modifier
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (comfortable) 8.dp else 6.dp),
        ) {
            var isTitleTruncated by remember(task.uuid, task.title) { mutableStateOf(false) }
            AgendaHoverInfoBox(
                enabled = isTitleTruncated,
                suppressed = menuOpen,
                popupTestTag = "agenda_board_title_hover_${task.uuid}",
                modifier = Modifier.weight(1f),
                popupContent = {
                    AgendaSimpleHoverCardContent(title = task.title)
                },
            ) {
                Text(
                    text = task.title,
                    maxLines = if (comfortable) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { isTitleTruncated = it.hasVisualOverflow },
                    style = NoteeStyle().copy(
                        fontSize = if (comfortable) 14.5.sp else 12.sp,
                        lineHeight = if (comfortable) 20.sp else 16.sp,
                        fontWeight = if (task.priority && !done) FontWeight.Medium else FontWeight.Normal,
                        textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (done) Notee.colors.textMuted else Notee.colors.text,
                    ),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (comfortable) 6.dp else 5.dp),
            ) {
                val badgeIconSize = if (comfortable) 15.dp else 12.dp
                val badgeCountSize = if (comfortable) 11.5.sp else 10.sp
                val badgePadH = if (comfortable) 4.dp else 2.dp
                val badgePadV = if (comfortable) 3.dp else 1.dp
                if (allNotes.isNotEmpty()) {
                    val tooltipText = allNotes.joinToString(" · ") { it.title }
                    NoteeTooltip(
                        labelResourceId = null,
                        label = tooltipText,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .testTag("agenda_board_notes_badge_${task.uuid}")
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable {
                                    if (allNotes.size == 1) {
                                        val single = allNotes.first()
                                        if (single.noteId != null) onOpenNoteId(single.noteId) else onOpenNote()
                                    } else {
                                        toggleExpanded()
                                    }
                                }
                                .padding(horizontal = badgePadH, vertical = badgePadV),
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.FileDescription,
                                contentDescription = null,
                                tint = Notee.colors.accent.copy(alpha = 0.85f),
                                modifier = Modifier.size(badgeIconSize),
                            )
                            if (allNotes.size > 1) {
                                Text(
                                    text = allNotes.size.toString(),
                                    style = NoteeStyle().copy(
                                        fontSize = badgeCountSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Notee.colors.accent,
                                    ),
                                )
                            }
                        }
                    }
                } else if (taskView.allLinkedAttachments.isNotEmpty()) {
                    val linkedAtts = taskView.allLinkedAttachments
                    NoteeTooltip(
                        labelResourceId = null,
                        label = linkedAtts.joinToString(" · ") { it.displayName },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .testTag("agenda_board_attachments_badge_${task.uuid}")
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable {
                                    if (linkedAtts.size == 1) {
                                        onOpenAttachment(linkedAtts.first())
                                    } else {
                                        toggleExpanded()
                                    }
                                }
                                .padding(horizontal = badgePadH, vertical = badgePadV),
                        ) {
                            Icon(
                                imageVector = ToolbarIconPack.Paperclip,
                                contentDescription = null,
                                tint = Notee.colors.accent.copy(alpha = 0.85f),
                                modifier = Modifier.size(badgeIconSize),
                            )
                            if (linkedAtts.size > 1) {
                                Text(
                                    text = linkedAtts.size.toString(),
                                    style = NoteeStyle().copy(
                                        fontSize = badgeCountSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Notee.colors.accent,
                                    ),
                                )
                            }
                        }
                    }
                }
                if (allEvents.isNotEmpty()) {
                    NoteeTooltip(
                        labelResourceId = null,
                        label = allEvents.joinToString(" · ") { it.event.title },
                    ) {
                        val firstEvTint = parseHexColorOrNull(allEvents.first().event.colorHex) ?: Notee.colors.accent
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .testTag("agenda_board_events_badge_${task.uuid}")
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable {
                                    if (allEvents.size == 1) onOpenEvent(allEvents.first().event) else toggleExpanded()
                                }
                                .padding(horizontal = badgePadH, vertical = badgePadV),
                        ) {
                            Icon(
                                imageVector = AgendaIconCalendar,
                                contentDescription = null,
                                tint = firstEvTint.copy(alpha = 0.88f),
                                modifier = Modifier.size(badgeIconSize),
                            )
                            if (allEvents.size > 1) {
                                Text(
                                    text = allEvents.size.toString(),
                                    style = NoteeStyle().copy(
                                        fontSize = badgeCountSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = firstEvTint,
                                    ),
                                )
                            }
                        }
                    }
                }
                if (allTasks.isNotEmpty()) {
                    NoteeTooltip(
                        labelResourceId = null,
                        label = allTasks.joinToString(" · ") { it.task.title },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .testTag("agenda_board_tasks_badge_${task.uuid}")
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable {
                                    if (allTasks.size == 1) onOpenTask(allTasks.first().task) else toggleExpanded()
                                }
                                .padding(horizontal = badgePadH, vertical = badgePadV),
                        ) {
                            Icon(
                                imageVector = AgendaIconTaskLink,
                                contentDescription = null,
                                tint = Notee.colors.accent.copy(alpha = 0.85f),
                                modifier = Modifier.size(badgeIconSize),
                            )
                            if (allTasks.size > 1) {
                                Text(
                                    text = allTasks.size.toString(),
                                    style = NoteeStyle().copy(
                                        fontSize = badgeCountSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Notee.colors.accent,
                                    ),
                                )
                            }
                        }
                    }
                }
                val showHeaderDueDate = if (comfortable) {
                    task.dueDateIso != null && effectiveHeaderDueInfo != null
                } else {
                    effectiveHeaderDueInfo != null && !showHoverActions
                }
                if (showHeaderDueDate && effectiveHeaderDueInfo != null) {
                    val (label, isToday) = effectiveHeaderDueInfo
                    val isSubtaskOnlySchedule = task.dueDateIso == null && scheduledSubtasks.isNotEmpty()
                    val countSuffix = if (isSubtaskOnlySchedule && scheduledSubtasks.size > 1) {
                        " · ${scheduledSubtasks.size}"
                    } else {
                        ""
                    }
                    Text(
                        text = "$label$countSuffix",
                        style = NoteeStyle().copy(
                            fontSize = if (comfortable) 12.5.sp else 11.sp,
                            fontWeight = if (isToday && !done) FontWeight.Medium else FontWeight.Normal,
                            color = if (isToday && !done) Notee.colors.accent else Notee.colors.textMuted,
                        ),
                    )
                }
                if (showHoverActions) {
                    val chipActionSize = if (comfortable) 28.dp else 18.dp
                    val chipIconSize = if (comfortable) 15.dp else 12.dp
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (comfortable) 3.dp else 2.dp),
                    ) {
                        if (!comfortable) {
                            NoteeIconButton(
                                icon = ActionbarIconPack.Pencil,
                                onClick = onEdit,
                                tooltip = Res.string.agenda_board_dialog_edit_title,
                                size = chipActionSize,
                                iconSize = 11.5.dp,
                                tint = Notee.colors.textMuted,
                                modifier = Modifier.testTag("agenda_board_edit_${task.uuid}"),
                            )
                            NoteeIconButton(
                                icon = AgendaIconUrgent,
                                onClick = onTogglePriority,
                                tooltip = Res.string.agenda_board_a11y_toggle_urgent,
                                size = chipActionSize,
                                iconSize = chipIconSize,
                                tint = if (task.priority && !done) Notee.colors.accent else Notee.colors.textHint,
                            )
                        } else if (task.priority && !done) {
                            Icon(
                                imageVector = AgendaIconUrgent,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier
                                    .size(chipIconSize)
                                    .semantics(mergeDescendants = true) {}
                                    .testTag("agenda_board_urgent_badge_${task.uuid}"),
                            )
                        }
                        Box {
                            NoteeIconButton(
                                icon = ActionbarIconPack.Dots,
                                onClick = { menuOpen = true },
                                tooltip = Res.string.agenda_a11y_task_options,
                                size = chipActionSize,
                                iconSize = chipIconSize,
                                tint = Notee.colors.textMuted,
                                modifier = Modifier.testTag("agenda_board_options_${task.uuid}"),
                            )
                            if (menuOpen) {
                                NoteeMenu(
                                    expanded = true,
                                    onDismissRequest = { menuOpen = false },
                                    entries = listOfNotNull(
                                        if (status != AgendaBoardStatus.TODO) {
                                            NoteeMenuEntry.Action(
                                                label = stringResource(Res.string.agenda_board_menu_move_todo),
                                                onClick = { menuOpen = false; onMoveStatus(AgendaBoardStatus.TODO) },
                                            )
                                        } else null,
                                        if (status != AgendaBoardStatus.WAITING) {
                                            NoteeMenuEntry.Action(
                                                label = stringResource(Res.string.agenda_board_menu_move_waiting),
                                                onClick = { menuOpen = false; onMoveStatus(AgendaBoardStatus.WAITING) },
                                            )
                                        } else null,
                                        if (status != AgendaBoardStatus.DONE) {
                                            NoteeMenuEntry.Action(
                                                label = stringResource(Res.string.agenda_board_menu_move_done),
                                                onClick = { menuOpen = false; onMoveStatus(AgendaBoardStatus.DONE) },
                                            )
                                        } else null,
                                        NoteeMenuEntry.Divider,
                                        NoteeMenuEntry.Action(
                                            label = stringResource(Res.string.agenda_board_menu_edit),
                                            icon = ActionbarIconPack.Pencil,
                                            onClick = { menuOpen = false; onEdit() },
                                        ),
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
                } else if (task.priority && !done) {
                    Icon(
                        imageVector = AgendaIconUrgent,
                        contentDescription = null,
                        tint = Notee.colors.accent,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }

        if (subtaskPercent != null) {
            val pillRowInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(5.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag("agenda_board_subtasks_pill_${task.uuid}")
                    .clickable(
                        interactionSource = pillRowInteraction,
                        indication = null,
                        onClick = toggleExpanded,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                AgendaSubtaskProgressBar(
                    percent = subtaskPercent,
                    height = if (comfortable) 4.5.dp else 3.dp,
                    modifier = Modifier.weight(1f),
                )
                AgendaSubtaskPercentPill(
                    percent = subtaskPercent,
                    expanded = substepsOpen,
                    onClick = toggleExpanded,
                    comfortable = comfortable,
                )
            }
            val nextSubtaskView = if (!done && !substepsOpen) {
                subtaskViews.firstOrNull { !it.subtask.done }
            } else {
                null
            }
            if (nextSubtaskView != null) {
                val nextSub = nextSubtaskView.subtask
                AgendaNextSubtaskPreviewRow(
                    subtaskView = nextSubtaskView,
                    today = today,
                    showDueDate = showHoverActions || nextSub.dueDateIso != effectiveHeaderDueIso,
                    onToggleDone = { onToggleSubtask(nextSub.id) },
                    onJumpToDueDate = { date ->
                        if (onFocusInCalendar != null) {
                            onFocusInCalendar(date.toIso(), nextSub.id)
                        } else {
                            onJumpToDate(date)
                        }
                    },
                    comfortable = comfortable,
                    tagPrefix = "agenda_board",
                    parentTaskUuid = task.uuid,
                )
            }
        }

        if (substepsOpen) {
            HorizontalDivider(color = Notee.colors.divider.copy(alpha = 0.65f))
            // Details summary area: parent deadline + aggregated subtask schedule + gathered notes
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .testTag("agenda_board_due_date_${task.uuid}")
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                val dueIso = task.dueDateIso
                                if (dueInfo != null && dueIso != null) {
                                    if (onFocusInCalendar != null) {
                                        onFocusInCalendar(dueIso, null)
                                    } else {
                                        AgendaDate.parse(dueIso)?.let(onJumpToDate)
                                    }
                                } else {
                                    onEdit()
                                }
                            }
                            .padding(vertical = 1.dp, horizontal = 2.dp),
                    ) {
                        Icon(
                            imageVector = AgendaIconCalendar,
                            contentDescription = null,
                            tint = if (dueInfo?.second == true && !done) Notee.colors.accent else Notee.colors.textMuted,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = dueInfo?.first ?: stringResource(Res.string.agenda_board_add_due),
                            style = NoteeStyle().copy(
                                fontSize = 11.sp,
                                color = when {
                                    dueInfo?.second == true && !done -> Notee.colors.accent
                                    dueInfo != null -> Notee.colors.textMuted
                                    else -> Notee.colors.textHint
                                },
                            ),
                        )
                        if (dueInfo != null) {
                            NoteeIconButton(
                                icon = ActionbarIconPack.Pencil,
                                onClick = onEdit,
                                tooltip = Res.string.agenda_board_dialog_edit_title,
                                size = 14.dp,
                                iconSize = 9.dp,
                                tint = Notee.colors.textMuted,
                                canFocus = false,
                                modifier = Modifier.testTag("agenda_board_due_edit_${task.uuid}"),
                            )
                        }
                    }

                    if (scheduledSubtasks.isNotEmpty()) {
                        val firstIso = scheduledSubtasks.first().subtask.dueDateIso!!
                        val lastIso = scheduledSubtasks.last().subtask.dueDateIso!!
                        val firstLabel = formatBoardDueDate(firstIso, today).first
                        val lastLabel = formatBoardDueDate(lastIso, today).first
                        val rangeLabel = buildString {
                            append(firstLabel)
                            if (lastIso != firstIso) {
                                append(" → ")
                                append(lastLabel)
                            }
                            if (scheduledSubtasks.size > 1) {
                                append(" · ")
                                append(scheduledSubtasks.size)
                            }
                        }
                        val targetSubView = scheduledSubtasks.firstOrNull { !it.subtask.done } ?: scheduledSubtasks.first()
                        val targetSubIso = targetSubView.subtask.dueDateIso ?: firstIso
                        val jumpTarget = AgendaDate.parse(targetSubIso)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Notee.colors.insetBg)
                                .testTag("agenda_board_aggregated_schedule_${task.uuid}")
                                .then(
                                    if (jumpTarget != null) {
                                        Modifier
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable {
                                                if (onFocusInCalendar != null) {
                                                    onFocusInCalendar(targetSubIso, targetSubView.subtask.id)
                                                } else {
                                                    onJumpToDate(jumpTarget)
                                                }
                                            }
                                    } else Modifier
                                )
                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        ) {
                            Icon(
                                imageVector = AgendaIconCalendar,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(10.dp),
                            )
                            Text(
                                text = rangeLabel,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Notee.colors.textMuted,
                                ),
                            )
                        }
                    }

                    val showSingleDirectNoteInline = allNotes.size == 1 &&
                        allNotes.first().fromSubtaskId == null &&
                        allNotes.first().fromAttachmentName == null
                    val directAtt = taskView.linkedAttachment
                    if (allNotes.isEmpty() && directAtt == null && allEvents.isEmpty() && allTasks.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .testTag("agenda_board_add_link_${task.uuid}")
                                .clickable(onClick = onLinkNote)
                                .padding(vertical = 1.dp, horizontal = 2.dp),
                        ) {
                            Icon(
                                imageVector = AgendaIconLink,
                                contentDescription = null,
                                tint = Notee.colors.textHint,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = stringResource(Res.string.agenda_board_add_note),
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                            )
                        }
                    } else if (showSingleDirectNoteInline) {
                        val directRef = allNotes.first()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .testTag("agenda_board_aggregated_note_${directRef.noteUuid}")
                                .clickable {
                                    if (directRef.noteId != null) onOpenNoteId(directRef.noteId) else onOpenNote()
                                }
                                .padding(vertical = 1.dp, horizontal = 2.dp),
                        ) {
                            Icon(
                                imageVector = directRef.icon?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = directRef.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.accent),
                            )
                        }
                    }
                    if (directAtt != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Notee.colors.accent.copy(alpha = 0.10f))
                                .border(0.5.dp, Notee.colors.accent.copy(alpha = 0.30f), RoundedCornerShape(5.dp))
                                .testTag("agenda_board_task_attachment_${task.uuid}")
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onOpenAttachment(directAtt) }
                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        ) {
                            Icon(
                                imageVector = agendaAttachmentIcon(directAtt.extension),
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(10.dp),
                            )
                            Text(
                                text = directAtt.displayName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.accent),
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            NoteeIconButton(
                                icon = NoteeIconPack.X,
                                onClick = onUnlinkAttachment,
                                tooltip = Res.string.agenda_board_subtask_unlink_attachment_a11y,
                                size = 12.dp,
                                iconSize = 8.dp,
                                tint = Notee.colors.accent,
                                canFocus = false,
                                modifier = Modifier.testTag("agenda_board_task_unlink_attachment_${task.uuid}"),
                            )
                        }
                    }
                }

                val showAggregatedLinksFlow = allNotes.size > 1 ||
                    allNotes.any { it.fromSubtaskId != null || it.fromAttachmentName != null } ||
                    allEvents.isNotEmpty() ||
                    allTasks.isNotEmpty()
                if (showAggregatedLinksFlow) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().testTag("agenda_board_aggregated_notes_${task.uuid}"),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val showNotesInAggregatedFlow = allNotes.size > 1 ||
                            allNotes.any { it.fromSubtaskId != null || it.fromAttachmentName != null }
                        if (showNotesInAggregatedFlow) {
                            allNotes.forEach { ref ->
                                val tooltipLabel = listOfNotNull(
                                    ref.title,
                                    ref.fromAttachmentLabel,
                                    ref.fromSubtaskTitle,
                                ).joinToString(" · ")
                                NoteeTooltip(
                                    labelResourceId = null,
                                    label = tooltipLabel,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Notee.colors.insetBg)
                                            .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(5.dp))
                                            .testTag("agenda_board_aggregated_note_${ref.noteUuid}")
                                            .then(
                                                if (ref.noteId != null) {
                                                    Modifier
                                                        .pointerHoverIcon(PointerIcon.Hand)
                                                        .clickable { onOpenNoteId(ref.noteId) }
                                                } else Modifier
                                            )
                                            .padding(horizontal = 5.dp, vertical = 2.dp),
                                    ) {
                                        Icon(
                                            imageVector = ref.icon?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription,
                                            contentDescription = null,
                                            tint = Notee.colors.accent,
                                            modifier = Modifier.size(10.5.dp),
                                        )
                                        Text(
                                            text = ref.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = NoteeStyle().copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Notee.colors.accent,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                        allEvents.forEach { evRef ->
                            val ev = evRef.event
                            val evTint = parseHexColorOrNull(ev.colorHex) ?: Notee.colors.accent
                            val tooltipLabel = listOfNotNull(ev.title, ev.dateIso.takeIf { it.isNotBlank() }, evRef.fromSubtaskTitle).joinToString(" · ")
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(evTint.copy(alpha = 0.10f))
                                    .border(0.5.dp, evTint.copy(alpha = 0.30f), RoundedCornerShape(5.dp))
                                    .testTag("agenda_board_aggregated_event_${ev.eventId}")
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onOpenEvent(ev) }
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            ) {
                                NoteeTooltip(
                                    labelResourceId = null,
                                    label = tooltipLabel,
                                    modifier = Modifier.weight(1f, fill = false),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = AgendaIconCalendar,
                                            contentDescription = null,
                                            tint = evTint,
                                            modifier = Modifier.size(10.5.dp),
                                        )
                                        Text(
                                            text = ev.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = NoteeStyle().copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = evTint,
                                            ),
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                    }
                                }
                                if (ev.eventEntity != null) {
                                    NoteeIconButton(
                                        icon = ActionbarIconPack.Pencil,
                                        onClick = { onEditEvent(ev) },
                                        tooltip = Res.string.agenda_event_dialog_edit,
                                        size = 13.dp,
                                        iconSize = 8.5.dp,
                                        tint = evTint,
                                        canFocus = false,
                                        modifier = Modifier.testTag("agenda_board_aggregated_edit_event_${ev.eventId}"),
                                    )
                                }
                                if (evRef.fromSubtaskId == null && task.linkedEventId == ev.eventId) {
                                    NoteeIconButton(
                                        icon = NoteeIconPack.X,
                                        onClick = onUnlinkEvent,
                                        tooltip = Res.string.agenda_board_subtask_unlink_event_a11y,
                                        size = 12.dp,
                                        iconSize = 8.dp,
                                        tint = evTint,
                                        canFocus = false,
                                        modifier = Modifier.testTag("agenda_board_task_unlink_event_${task.uuid}"),
                                    )
                                }
                            }
                        }
                        allTasks.forEach { taskRef ->
                            val t = taskRef.task
                            val tooltipLabel = listOfNotNull(t.title, t.dueDateIso ?: t.dateIso, taskRef.fromSubtaskTitle).joinToString(" · ")
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Notee.colors.insetBg)
                                    .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(5.dp))
                                    .testTag("agenda_board_aggregated_task_${t.taskUuid}")
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onOpenTask(t) }
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            ) {
                                NoteeTooltip(
                                    labelResourceId = null,
                                    label = tooltipLabel,
                                    modifier = Modifier.weight(1f, fill = false),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = AgendaIconTaskLink,
                                            contentDescription = null,
                                            tint = Notee.colors.accent,
                                            modifier = Modifier.size(10.5.dp),
                                        )
                                        Text(
                                            text = t.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = NoteeStyle().copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                textDecoration = if (t.done) TextDecoration.LineThrough else TextDecoration.None,
                                                color = Notee.colors.accent,
                                            ),
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                    }
                                }
                                NoteeIconButton(
                                    icon = ActionbarIconPack.Pencil,
                                    onClick = { onEditTask(t) },
                                    tooltip = Res.string.agenda_board_dialog_edit_title,
                                    size = 13.dp,
                                    iconSize = 8.5.dp,
                                    tint = Notee.colors.accent,
                                    canFocus = false,
                                    modifier = Modifier.testTag("agenda_board_aggregated_edit_task_${t.taskUuid}"),
                                )
                                if (taskRef.fromSubtaskId == null && task.linkedTaskUuid == t.taskUuid) {
                                    NoteeIconButton(
                                        icon = NoteeIconPack.X,
                                        onClick = onUnlinkTask,
                                        tooltip = Res.string.agenda_board_subtask_unlink_task_a11y,
                                        size = 12.dp,
                                        iconSize = 8.dp,
                                        tint = Notee.colors.accent,
                                        canFocus = false,
                                        modifier = Modifier.testTag("agenda_board_task_unlink_task_${task.uuid}"),
                                    )
                                }
                            }
                        }
                        if (task.linkedNoteUuid == null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(onClick = onLinkNote)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            ) {
                                Icon(
                                    imageVector = AgendaIconLink,
                                    contentDescription = null,
                                    tint = Notee.colors.textHint,
                                    modifier = Modifier.size(10.5.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.agenda_board_add_note),
                                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                                )
                            }
                        }
                    }
                }
            }

            val effectiveHoveredSlot = hoveredReorderSlot ?: localHoveredSlot
            val effectiveDraggingSubtaskId = draggingSubtaskId ?: localDraggingSubtaskId
            val draggingIdx = subtasks.indexOfFirst { it.id == effectiveDraggingSubtaskId }
            val visibleDropSlot = effectiveHoveredSlot?.takeIf {
                draggingIdx < 0 || (it != draggingIdx && it != draggingIdx + 1)
            }
            val accentColor = Notee.colors.accent
            val useExternalSubtaskDrag =
                onSubtaskDragStart != null && onSubtaskDragMove != null && onSubtaskDragEnd != null && onSubtaskDragCancel != null

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        localSubtasksListCoords = coords
                        onSubtaskListCoordinatesKnown(coords)
                    },
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                subtaskViews.forEachIndexed { idx, sv ->
                    val st = sv.subtask
                    key(st.id) {
                        DisposableEffect(st.id) {
                            onDispose {
                                localSubtaskRowCoords.remove(st.id)
                                onSubtaskRowCoordinatesKnown(st.id, null)
                            }
                        }
                        val drawDropAbove = visibleDropSlot == idx
                        val drawDropBelow = idx == subtaskViews.lastIndex && visibleDropSlot != null && visibleDropSlot >= subtaskViews.size
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawWithContent {
                                    drawContent()
                                    val dotR = 2.5.dp.toPx()
                                    val strokeW = 2.dp.toPx()
                                    if (drawDropAbove) {
                                        val y = -1.5.dp.toPx()
                                        drawCircle(color = accentColor, radius = dotR, center = Offset(dotR, y))
                                        drawLine(
                                            color = accentColor,
                                            start = Offset(dotR * 2f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = strokeW,
                                        )
                                    }
                                    if (drawDropBelow) {
                                        val y = size.height + 1.5.dp.toPx()
                                        drawCircle(color = accentColor, radius = dotR, center = Offset(dotR, y))
                                        drawLine(
                                            color = accentColor,
                                            start = Offset(dotR * 2f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = strokeW,
                                        )
                                    }
                                },
                        ) {
                            AgendaInlineSubtaskRow(
                                subtaskView = sv,
                                today = today,
                                isEditing = editingSubtaskId == st.id,
                                editDraft = editingSubtaskDraft,
                                onEditDraftChange = { editingSubtaskDraft = it },
                                onStartEdit = { startEditingSubtask(st) },
                                onCommitEdit = commitEditingSubtask,
                                onCancelEdit = { editingSubtaskId = null },
                                onToggle = { onToggleSubtask(st.id) },
                                onDelete = {
                                    if (editingSubtaskId == st.id) editingSubtaskId = null
                                    onDeleteSubtask(st.id)
                                },
                                onLinkNote = { onLinkSubtaskNote(st.id) },
                                onUnlinkNote = { onUnlinkSubtaskNote(st.id) },
                                onUnlinkAttachment = { onUnlinkSubtaskAttachment(st.id) },
                                onUnlinkEvent = { onUnlinkSubtaskEvent(st.id) },
                                onUnlinkTask = { onUnlinkSubtaskTask(st.id) },
                                onOpenNote = onOpenNoteId,
                                onOpenAttachment = onOpenAttachment,
                                onOpenEvent = onOpenEvent,
                                onEditEvent = onEditEvent,
                                onOpenTask = onOpenTask,
                                onEditTask = onEditTask,
                                onJumpToDate = { date ->
                                    if (onFocusInCalendar != null) {
                                        onFocusInCalendar(date.toIso(), st.id)
                                    } else {
                                        onJumpToDate(date)
                                    }
                                },
                                onClearDate = { onClearSubtaskDate(st.id) },
                                dragEnabled = subtaskDragEnabled,
                                isDragging = effectiveDraggingSubtaskId == st.id,
                                onRowPositioned = { coords ->
                                    localSubtaskRowCoords[st.id] = coords
                                    onSubtaskRowCoordinatesKnown(st.id, coords)
                                },
                                onDragStart = if (useExternalSubtaskDrag) {
                                    { coords, off -> onSubtaskDragStart.invoke(st, coords, off) }
                                } else {
                                    { coords, off ->
                                        localDraggingSubtaskId = st.id
                                        val listCoords = localSubtasksListCoords
                                        if (listCoords != null && listCoords.isAttached && coords.isAttached) {
                                            val inList = listCoords.localPositionOf(coords, off)
                                            localHoveredSlot = computeLocalInsertionSlot(listCoords, inList.y)
                                        }
                                    }
                                },
                                onDragMove = if (useExternalSubtaskDrag) {
                                    onSubtaskDragMove
                                } else {
                                    { coords, off ->
                                        val listCoords = localSubtasksListCoords
                                        if (listCoords != null && listCoords.isAttached && coords.isAttached) {
                                            val inList = listCoords.localPositionOf(coords, off)
                                            localHoveredSlot = computeLocalInsertionSlot(listCoords, inList.y)
                                        }
                                    }
                                },
                                onDragEnd = if (useExternalSubtaskDrag) {
                                    onSubtaskDragEnd
                                } else {
                                    {
                                        val dragId = localDraggingSubtaskId
                                        val slot = localHoveredSlot
                                        if (dragId != null && slot != null) {
                                            val reordered = AgendaSubtaskCodec.reorderByInsertionSlot(subtasks, dragId, slot)
                                            if (reordered != subtasks) {
                                                currentOnReorderSubtasks(reordered.map { it.id })
                                            }
                                        }
                                        localDraggingSubtaskId = null
                                        localHoveredSlot = null
                                    }
                                },
                                onDragCancel = if (useExternalSubtaskDrag) {
                                    onSubtaskDragCancel
                                } else {
                                    {
                                        localDraggingSubtaskId = null
                                        localHoveredSlot = null
                                    }
                                },
                                rowTagPrefix = "agenda_board_subtask",
                                rowBaseBg = Notee.colors.cardBg,
                                alwaysShowActions = !dragEnabled,
                                checkboxSize = if (comfortable) 17.dp else 13.dp,
                                checkboxCornerRadius = if (comfortable) 4.5.dp else 3.5.dp,
                                fontSize = if (comfortable) 13.5.sp else 11.5.sp,
                                lineHeight = if (comfortable) 19.sp else 15.sp,
                                onEditInputPositioned = { editInputBoxCoords = it },
                                comfortable = comfortable,
                            )
                        }
                    }
                }

                if (inlineSubtaskAdding) {
                    val focusRequester = remember { FocusRequester() }
                    val bringIntoViewRequester = remember { BringIntoViewRequester() }
                    LaunchedEffect(subtasks.size) {
                        if (editingSubtaskId == null) {
                            focusRequester.requestFocus()
                            bringIntoViewRequester.bringIntoView()
                        }
                    }
                    val submitInlineSubtask = {
                        val clean = inlineSubtaskDraft.trim()
                        if (clean.isNotEmpty()) {
                            onAddSubtask(clean)
                            inlineSubtaskDraft = ""
                        } else {
                            inlineSubtaskAdding = false
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(bringIntoViewRequester)
                            .onGloballyPositioned { inputBoxCoords = it }
                            .clip(RoundedCornerShape(6.dp))
                            .background(Notee.colors.insetBg)
                            .border(0.75.dp, Notee.colors.accent, RoundedCornerShape(6.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { focusRequester.requestFocus() }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (inlineSubtaskDraft.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.agenda_board_subtask_placeholder),
                                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                                )
                            }
                            BasicTextField(
                                value = inlineSubtaskDraft,
                                onValueChange = { inlineSubtaskDraft = it },
                                singleLine = true,
                                textStyle = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.text),
                                cursorBrush = SolidColor(Notee.colors.accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("agenda_board_subtask_input_${task.uuid}")
                                    .focusRequester(focusRequester)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown) {
                                            when (event.key) {
                                                Key.Enter, Key.NumPadEnter -> {
                                                    submitInlineSubtask()
                                                    true
                                                }
                                                Key.Escape -> {
                                                    inlineSubtaskDraft = ""
                                                    inlineSubtaskAdding = false
                                                    true
                                                }
                                                else -> false
                                            }
                                        } else false
                                    },
                            )
                        }
                        if (inlineSubtaskDraft.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Notee.colors.accent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .testTag("agenda_board_subtask_submit_${task.uuid}")
                                    .clickable { submitInlineSubtask() },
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
                        text = "+ ${stringResource(Res.string.agenda_board_subtask_placeholder)}",
                        style = NoteeStyle().copy(fontSize = if (comfortable) 13.sp else 11.sp, color = Notee.colors.textHint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .testTag("agenda_board_subtask_add_${task.uuid}")
                            .clickable {
                                commitEditingSubtask()
                                inlineSubtaskAdding = true
                            }
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun AgendaBoardTaskDragGhost(
    taskView: AgendaTaskView,
    pointerLocal: Offset,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .zIndex(50f)
            .offset {
                IntOffset(
                    (pointerLocal.x + 14f).roundToInt(),
                    (pointerLocal.y + 12f).roundToInt(),
                )
            }
            .alpha(0.90f)
            .clip(RoundedCornerShape(9.dp))
            .background(Notee.colors.cardBg)
            .border(1.5.dp, Notee.colors.accent, RoundedCornerShape(9.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        if (taskView.task.priority) {
            Icon(
                imageVector = AgendaIconUrgent,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(
            text = taskView.task.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
        )
    }
}

@Composable
fun AgendaSubtaskDragGhost(
    @Suppress("UNUSED_PARAMETER") parentTaskTitle: String,
    subtask: AgendaSubtask,
    targetDateIso: String?,
    today: AgendaDate,
    pointerLocal: Offset,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .zIndex(50f)
            .offset {
                IntOffset(
                    (pointerLocal.x + 14f).roundToInt(),
                    (pointerLocal.y + 12f).roundToInt(),
                )
            }
            .alpha(0.88f)
            .widthIn(max = 180.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(Notee.colors.cardBg)
            .border(1.dp, Notee.colors.accent, RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        AgendaSubtaskCheckbox(checked = subtask.done, size = 10.dp, cornerRadius = 2.5.dp)
        Text(
            text = subtask.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            modifier = Modifier.weight(1f, fill = false),
        )
        if (targetDateIso != null) {
            val targetLabel = formatBoardDueDate(targetDateIso, today).first
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Notee.colors.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Icon(
                    imageVector = AgendaIconCalendar,
                    contentDescription = null,
                    tint = Notee.colors.accent,
                    modifier = Modifier.size(9.5.dp),
                )
                Text(
                    text = targetLabel,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaBoardHiddenDrawer(
    expiredTasks: List<AgendaTaskView>,
    archivedTasks: List<AgendaTaskView>,
    today: AgendaDate,
    activeTab: BoardDrawerTab,
    onSelectTab: (BoardDrawerTab) -> Unit,
    onClose: () -> Unit,
    callbacks: AgendaUiCallbacks,
) {
    val todayIso = today.toIso()
    val items = if (activeTab == BoardDrawerTab.Expired) expiredTasks else archivedTasks

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Notee.colors.insetBg)
            .border(0.75.dp, Notee.colors.cardBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(Notee.colors.cardBg)
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SegmentedTabPill(
                    label = stringResource(Res.string.agenda_board_drawer_expired_tab, expiredTasks.size),
                    selected = activeTab == BoardDrawerTab.Expired,
                    onClick = { onSelectTab(BoardDrawerTab.Expired) },
                )
                SegmentedTabPill(
                    label = stringResource(Res.string.agenda_board_drawer_archived_tab, archivedTasks.size),
                    selected = activeTab == BoardDrawerTab.Archived,
                    onClick = { onSelectTab(BoardDrawerTab.Archived) },
                )
            }
            Text(
                text = stringResource(Res.string.agenda_board_drawer_close),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClose),
            )
        }

        if (items.isEmpty()) {
            Text(
                text = stringResource(Res.string.agenda_board_drawer_empty),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textHint),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 150.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items.forEach { tv ->
                    val task = tv.task
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Notee.colors.cardBg)
                            .border(0.75.dp, Notee.colors.cardBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = task.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                            )
                            val dueLabel = task.dueDateIso?.let { formatBoardDueDate(it, today).first }
                            if (activeTab == BoardDrawerTab.Expired && dueLabel != null) {
                                Text(
                                    text = stringResource(Res.string.agenda_board_due_expired_label, dueLabel),
                                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                                )
                            }
                        }
                        if (activeTab == BoardDrawerTab.Expired) {
                            Text(
                                text = stringResource(Res.string.agenda_board_rescue_today),
                                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Notee.colors.accent.copy(alpha = 0.12f))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { callbacks.onSetTaskDueDate(task.uuid, todayIso) }
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                            Text(
                                text = stringResource(Res.string.agenda_board_rescue_clear),
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.text),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Notee.colors.insetBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { callbacks.onSetTaskDueDate(task.uuid, null) }
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                            Text(
                                text = "✓",
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Notee.colors.insetBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { callbacks.onMoveBoardTaskStatus(task.uuid, AgendaBoardStatus.DONE) }
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        } else {
                            Text(
                                text = stringResource(Res.string.agenda_board_reopen),
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.text),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Notee.colors.insetBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { callbacks.onMoveBoardTaskStatus(task.uuid, AgendaBoardStatus.TODO) }
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                        NoteeIconButton(
                            icon = ActionbarIconPack.Trash,
                            onClick = { callbacks.onDeleteTask(task.uuid) },
                            tooltip = Res.string.agenda_event_delete,
                            size = 20.dp,
                            iconSize = 12.dp,
                            tint = Notee.colors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaBoardCompactPanel(
    snapshot: AgendaWeekSnapshot,
    today: AgendaDate,
    callbacks: AgendaUiCallbacks,
    focusTarget: AgendaCalendarFocusTarget? = null,
    expandedSubtaskUuids: Set<String> = emptySet(),
    onExpandedSubtaskUuidsChange: ((Set<String>) -> Unit)? = null,
    onExpandedCardCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    hoveredSubtaskReorderTarget: Pair<String, Int>? = null,
    draggingSubtaskKey: Pair<String, String>? = null,
    onSubtaskListCoordinatesKnown: (String, LayoutCoordinates?) -> Unit = { _, _ -> },
    onSubtaskRowCoordinatesKnown: (String, String, LayoutCoordinates?) -> Unit = { _, _, _ -> },
    onSubtaskDragStart: ((AgendaTaskView, AgendaSubtask, LayoutCoordinates, Offset) -> Unit)? = null,
    onSubtaskDragMove: ((LayoutCoordinates, Offset) -> Unit)? = null,
    onSubtaskDragEnd: (() -> Unit)? = null,
    onSubtaskDragCancel: (() -> Unit)? = null,
    comfortable: Boolean = false,
) {
    var activeStatus by remember { mutableStateOf(AgendaBoardStatus.TODO) }
    LaunchedEffect(focusTarget?.nonce) {
        val targetUuid = focusTarget?.boardTaskUuid ?: return@LaunchedEffect
        activeStatus = when {
            snapshot.boardTodoTasks.any { it.task.uuid == targetUuid } -> AgendaBoardStatus.TODO
            snapshot.boardWaitingTasks.any { it.task.uuid == targetUuid } -> AgendaBoardStatus.WAITING
            snapshot.boardDoneTasks.any { it.task.uuid == targetUuid } -> AgendaBoardStatus.DONE
            else -> activeStatus
        }
    }
    var drawerOpen by remember { mutableStateOf(false) }
    var drawerTab by remember { mutableStateOf(BoardDrawerTab.Expired) }
    var compactExpandedUuids by remember(expandedSubtaskUuids) { mutableStateOf(expandedSubtaskUuids) }
    val activeExpandedUuids = if (onExpandedSubtaskUuidsChange != null) expandedSubtaskUuids else compactExpandedUuids
    val setExpandedUuids: (Set<String>) -> Unit = { next ->
        if (onExpandedSubtaskUuidsChange != null) {
            onExpandedSubtaskUuidsChange(next)
        } else {
            compactExpandedUuids = next
        }
    }
    var compactCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val localExpandedCardCoords = remember { mutableStateMapOf<String, LayoutCoordinates>() }
    val handleExpandedCardCoordsKnown: (String, LayoutCoordinates?) -> Unit = { uuid, coords ->
        if (coords == null) {
            localExpandedCardCoords.remove(uuid)
        } else {
            localExpandedCardCoords[uuid] = coords
        }
        onExpandedCardCoordinatesKnown(uuid, coords)
    }

    val expiredCount = snapshot.boardExpiredTasks.size
    val archivedCount = snapshot.boardArchivedTasks.size
    val amberText = if (Notee.colors.isDark) AmberGoldColor else Color(0xFFC98516)
    val activeItems = when (activeStatus) {
        AgendaBoardStatus.TODO -> snapshot.boardTodoTasks
        AgendaBoardStatus.WAITING -> snapshot.boardWaitingTasks
        AgendaBoardStatus.DONE -> snapshot.boardDoneTasks
    }
    val (activeBg, _) = boardRoleColors(activeStatus)

    Column(
        modifier = Modifier
            .onGloballyPositioned { compactCoords = it }
            .then(
                if (onExpandedSubtaskUuidsChange == null) {
                    Modifier.collapseExpandedOnOutsideClick(
                        containerCoordsProvider = { compactCoords },
                        expandedCoordsMap = localExpandedCardCoords,
                        captureExpandedAtDown = { compactExpandedUuids.takeIf { it.isNotEmpty() } },
                        onCollapseAtRelease = { atDown -> compactExpandedUuids = compactExpandedUuids - atDown },
                    )
                } else Modifier
            ),
        verticalArrangement = Arrangement.spacedBy(if (comfortable) 12.dp else 10.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.agenda_board_title),
                style = NoteeStyle().copy(
                    fontSize = if (comfortable) 15.5.sp else 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.text,
                ),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (comfortable) 10.dp else 8.dp)) {
                if (expiredCount > 0 || archivedCount > 0) {
                    val drawerLabel = if (expiredCount > 0) {
                        stringResource(Res.string.agenda_board_expired_count, expiredCount)
                    } else {
                        stringResource(Res.string.agenda_board_archives_link)
                    }
                    Text(
                        text = drawerLabel,
                        style = NoteeStyle().copy(
                            fontSize = if (comfortable) 13.sp else 11.5.sp,
                            color = if (expiredCount > 0) amberText else Notee.colors.textMuted,
                        ),
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                if (!drawerOpen) {
                                    drawerTab = if (expiredCount > 0) BoardDrawerTab.Expired else BoardDrawerTab.Archived
                                }
                                drawerOpen = !drawerOpen
                            },
                    )
                }
                Text(
                    text = stringResource(Res.string.agenda_board_add_task),
                    style = NoteeStyle().copy(
                        fontSize = if (comfortable) 13.5.sp else 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.accent,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(if (comfortable) 8.dp else 6.dp))
                        .background(Notee.colors.accent.copy(alpha = 0.14f))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable {
                            val target = if (activeStatus == AgendaBoardStatus.DONE) AgendaBoardStatus.TODO else activeStatus
                            callbacks.onOpenAddBoardTask(target)
                        }
                        .padding(
                            horizontal = if (comfortable) 12.dp else 7.dp,
                            vertical = if (comfortable) 7.dp else 3.dp,
                        ),
                )
            }
        }

        AnimatedVisibility(visible = drawerOpen) {
            AgendaBoardHiddenDrawer(
                expiredTasks = snapshot.boardExpiredTasks,
                archivedTasks = snapshot.boardArchivedTasks,
                today = today,
                activeTab = drawerTab,
                onSelectTab = { drawerTab = it },
                onClose = { drawerOpen = false },
                callbacks = callbacks,
            )
        }

        // Pile selector: underline tabs on mobile (comfortable), segmented pill on compact desktop
        if (comfortable) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactUnderlineTab(
                        label = stringResource(Res.string.agenda_board_col_todo),
                        count = snapshot.boardTodoTasks.size,
                        selected = activeStatus == AgendaBoardStatus.TODO,
                        onClick = { activeStatus = AgendaBoardStatus.TODO },
                    )
                    CompactUnderlineTab(
                        label = stringResource(Res.string.agenda_board_col_waiting_short),
                        count = snapshot.boardWaitingTasks.size,
                        selected = activeStatus == AgendaBoardStatus.WAITING,
                        onClick = { activeStatus = AgendaBoardStatus.WAITING },
                    )
                    CompactUnderlineTab(
                        label = stringResource(Res.string.agenda_board_col_done),
                        count = snapshot.boardDoneTasks.size,
                        selected = activeStatus == AgendaBoardStatus.DONE,
                        onClick = { activeStatus = AgendaBoardStatus.DONE },
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Notee.colors.insetBg)
                    .padding(3.dp),
            ) {
                SegmentedTabPill(
                    label = "${stringResource(Res.string.agenda_board_col_todo)} · ${snapshot.boardTodoTasks.size}",
                    selected = activeStatus == AgendaBoardStatus.TODO,
                    onClick = { activeStatus = AgendaBoardStatus.TODO },
                    modifier = Modifier.weight(1f),
                    comfortable = false,
                )
                SegmentedTabPill(
                    label = "${stringResource(Res.string.agenda_board_col_waiting_short)} · ${snapshot.boardWaitingTasks.size}",
                    selected = activeStatus == AgendaBoardStatus.WAITING,
                    onClick = { activeStatus = AgendaBoardStatus.WAITING },
                    modifier = Modifier.weight(1f),
                    comfortable = false,
                )
                SegmentedTabPill(
                    label = "${stringResource(Res.string.agenda_board_col_done)} · ${snapshot.boardDoneTasks.size}",
                    selected = activeStatus == AgendaBoardStatus.DONE,
                    onClick = { activeStatus = AgendaBoardStatus.DONE },
                    modifier = Modifier.weight(1f),
                    comfortable = false,
                )
            }
        }

        // Active pile content
        Column(
            modifier = if (comfortable) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(activeBg)
                    .padding(10.dp)
            },
            verticalArrangement = Arrangement.spacedBy(if (comfortable) 10.dp else 6.dp),
        ) {
            if (activeStatus == AgendaBoardStatus.DONE && activeItems.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = stringResource(Res.string.agenda_board_clear_done),
                        style = NoteeStyle().copy(fontSize = if (comfortable) 13.sp else 11.sp, color = Notee.colors.textMuted),
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { callbacks.onArchiveAllDoneTasks() },
                    )
                }
            }
            if (activeItems.isEmpty()) {
                if (comfortable) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(0.75.dp, Notee.colors.cardBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.agenda_board_empty_col),
                            style = NoteeStyle().copy(fontSize = 13.5.sp, color = Notee.colors.textHint),
                        )
                    }
                } else {
                    Text(
                        text = stringResource(Res.string.agenda_board_empty_col),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                    )
                }
            } else {
                activeItems.forEach { tv ->
                    key(tv.task.uuid) {
                        AgendaBoardTaskChip(
                            taskView = tv,
                            today = today,
                            dragEnabled = false,
                            onToggleDone = { callbacks.onToggleTaskDone(tv.task.uuid) },
                            onTogglePriority = { callbacks.onToggleTaskPriority(tv.task.uuid) },
                            onMoveStatus = { target -> callbacks.onMoveBoardTaskStatus(tv.task.uuid, target) },
                            onEdit = { callbacks.onEditBoardTask(tv) },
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
                            onJumpToDate = callbacks.onJumpToDate,
                            onFocusInCalendar = { dateIso, subtaskId ->
                                callbacks.onFocusTaskInCalendar(tv.task.uuid, dateIso, subtaskId)
                            },
                            isFocused = focusTarget?.boardTaskUuid == tv.task.uuid,
                            focusNonce = focusTarget?.nonce ?: 0L,
                            onToggleSubtask = { subId -> callbacks.onToggleBoardSubtask(tv.task.uuid, subId) },
                            onAddSubtask = { title -> callbacks.onAddBoardSubtask(tv.task.uuid, title) },
                            onRenameSubtask = { subId, newTitle -> callbacks.onRenameBoardSubtask(tv.task.uuid, subId, newTitle) },
                            onDeleteSubtask = { subId -> callbacks.onDeleteBoardSubtask(tv.task.uuid, subId) },
                            onReorderSubtasks = { orderedIds -> callbacks.onReorderBoardSubtasks(tv.task.uuid, orderedIds) },
                            onLinkSubtaskNote = { subId -> callbacks.onLinkNoteToSubtask(tv.task.uuid, subId) },
                            onUnlinkSubtaskNote = { subId -> callbacks.onUnlinkNoteFromSubtask(tv.task.uuid, subId) },
                            onUnlinkSubtaskAttachment = { subId -> callbacks.onUnlinkAttachmentFromSubtask(tv.task.uuid, subId) },
                            onUnlinkSubtaskEvent = { subId -> callbacks.onUnlinkEventFromSubtask(tv.task.uuid, subId) },
                            onUnlinkSubtaskTask = { subId -> callbacks.onUnlinkTaskFromSubtask(tv.task.uuid, subId) },
                            onClearSubtaskDate = { subId -> callbacks.onSetSubtaskDueDate(tv.task.uuid, subId, null) },
                            expanded = tv.task.uuid in activeExpandedUuids,
                            onToggleExpanded = {
                                setExpandedUuids(
                                    if (tv.task.uuid in activeExpandedUuids) {
                                        activeExpandedUuids - tv.task.uuid
                                    } else {
                                        setOf(tv.task.uuid)
                                    }
                                )
                            },
                            onExpandedCardCoordinatesKnown = { coords -> handleExpandedCardCoordsKnown(tv.task.uuid, coords) },
                            hoveredReorderSlot = if (hoveredSubtaskReorderTarget?.first == tv.task.uuid) hoveredSubtaskReorderTarget.second else null,
                            draggingSubtaskId = if (draggingSubtaskKey?.first == tv.task.uuid) draggingSubtaskKey.second else null,
                            onSubtaskListCoordinatesKnown = { coords -> onSubtaskListCoordinatesKnown(tv.task.uuid, coords) },
                            onSubtaskRowCoordinatesKnown = { subId, coords -> onSubtaskRowCoordinatesKnown(tv.task.uuid, subId, coords) },
                            onSubtaskDragStart = onSubtaskDragStart?.let { cb -> { sub, coords, off -> cb(tv, sub, coords, off) } },
                            onSubtaskDragMove = onSubtaskDragMove,
                            onSubtaskDragEnd = onSubtaskDragEnd,
                            onSubtaskDragCancel = onSubtaskDragCancel,
                            comfortable = comfortable,
                        )
                    }
                }
            }
        }

        // Pinned notes section below
        if (comfortable && snapshot.pinnedNotes.isEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(Res.string.agenda_pinned_notes_label),
                        style = NoteeStyle().copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.textMuted,
                        ),
                    )
                    Text(
                        text = stringResource(Res.string.agenda_pin_note_button),
                        style = NoteeStyle().copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Notee.colors.accent,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { callbacks.onOpenPinNotePicker() }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
            }
        } else {
            Column(
                modifier = if (comfortable) {
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(Notee.colors.cardBg)
                        .border(0.75.dp, Notee.colors.cardBorder, RoundedCornerShape(13.dp))
                        .padding(13.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Notee.colors.insetBg)
                        .padding(10.dp)
                },
                verticalArrangement = Arrangement.spacedBy(if (comfortable) 8.dp else 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(Res.string.agenda_pinned_notes_label),
                        style = NoteeStyle().copy(
                            fontSize = if (comfortable) 13.5.sp else 11.5.sp,
                            fontWeight = if (comfortable) FontWeight.SemiBold else FontWeight.Medium,
                            color = Notee.colors.textMuted,
                        ),
                    )
                    Text(
                        text = stringResource(Res.string.agenda_pin_note_button),
                        style = NoteeStyle().copy(
                            fontSize = if (comfortable) 13.5.sp else 11.5.sp,
                            fontWeight = if (comfortable) FontWeight.SemiBold else FontWeight.Medium,
                            color = Notee.colors.accent,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { callbacks.onOpenPinNotePicker() }
                            .padding(
                                horizontal = if (comfortable) 6.dp else 0.dp,
                                vertical = if (comfortable) 3.dp else 0.dp,
                            ),
                    )
                }
                if (snapshot.pinnedNotes.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.agenda_pinned_notes_empty),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(if (comfortable) 8.dp else 6.dp),
                        verticalArrangement = Arrangement.spacedBy(if (comfortable) 8.dp else 6.dp),
                    ) {
                        snapshot.pinnedNotes.forEach { pv ->
                            AgendaPinnedNoteChip(
                                view = pv,
                                spaceDotColor = null,
                                onOpen = { pv.noteId?.let(callbacks.onOpenNote) },
                                onUnpin = { callbacks.onUnpinNote(pv.pinned.uuid) },
                                comfortable = comfortable,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactUnderlineTab(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Notee.colors.text else Notee.colors.textMuted,
                ),
            )
            Text(
                text = count.toString(),
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        selected -> Notee.colors.accent
                        count > 0 -> Notee.colors.textMuted
                        else -> Notee.colors.textHint
                    },
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(if (selected) Notee.colors.accent else Color.Transparent),
        )
    }
}
