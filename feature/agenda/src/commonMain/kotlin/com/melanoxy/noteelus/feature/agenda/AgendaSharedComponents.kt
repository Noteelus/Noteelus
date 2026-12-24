package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaScheduledSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.agenda_a11y_next_week
import com.melanoxy.noteelus.core.resources.agenda_a11y_prev_week
import com.melanoxy.noteelus.core.resources.agenda_board_col_done
import com.melanoxy.noteelus.core.resources.agenda_board_col_todo
import com.melanoxy.noteelus.core.resources.agenda_board_col_waiting
import com.melanoxy.noteelus.core.resources.agenda_board_dialog_edit_title
import com.melanoxy.noteelus.core.resources.agenda_board_menu_edit
import com.melanoxy.noteelus.core.resources.agenda_board_menu_move_done
import com.melanoxy.noteelus.core.resources.agenda_board_menu_move_todo
import com.melanoxy.noteelus.core.resources.agenda_board_menu_move_waiting
import com.melanoxy.noteelus.core.resources.agenda_board_subtask_delete_a11y
import com.melanoxy.noteelus.core.resources.agenda_board_subtask_edit_a11y
import com.melanoxy.noteelus.core.resources.agenda_board_subtask_remove_from_day
import com.melanoxy.noteelus.core.resources.agenda_day_tasks_title
import com.melanoxy.noteelus.core.resources.agenda_day_zone_subtask_singular
import com.melanoxy.noteelus.core.resources.agenda_day_zone_subtasks_plural
import com.melanoxy.noteelus.core.resources.agenda_day_zone_task_singular
import com.melanoxy.noteelus.core.resources.agenda_google_tasks_reconnect_pill
import com.melanoxy.noteelus.core.resources.agenda_menu_delete_task
import com.melanoxy.noteelus.core.resources.agenda_menu_link_note
import com.melanoxy.noteelus.core.resources.agenda_menu_toggle_priority
import com.melanoxy.noteelus.core.resources.agenda_menu_unlink_attachment
import com.melanoxy.noteelus.core.resources.agenda_menu_unlink_event
import com.melanoxy.noteelus.core.resources.agenda_menu_unlink_note
import com.melanoxy.noteelus.core.resources.agenda_menu_unlink_task
import com.melanoxy.noteelus.core.resources.agenda_note_picker_tasks_section
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun Modifier.agendaPointerDrag(
    key: Any?,
    enabled: Boolean,
    pass: PointerEventPass = PointerEventPass.Initial,
    coordsProvider: () -> LayoutCoordinates?,
    canStart: (down: PointerInputChange, event: PointerEvent) -> Boolean = { _, _ -> true },
    onDragStart: (LayoutCoordinates, Offset) -> Unit,
    onDragMove: (LayoutCoordinates, Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onTapWithoutDrag: (() -> Unit)? = null,
): Modifier {
    if (!enabled) return this
    val currentCoordsProvider by rememberUpdatedState(coordsProvider)
    val currentCanStart by rememberUpdatedState(canStart)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    val currentOnTapWithoutDrag by rememberUpdatedState(onTapWithoutDrag)
    return this.pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
            if (down.type != PointerType.Touch && !currentEvent.buttons.isPrimaryPressed) {
                return@awaitEachGesture
            }
            if (!currentCanStart(down, currentEvent)) {
                return@awaitEachGesture
            }
            var dragged = false
            var finished = false
            try {
                while (true) {
                    val event = awaitPointerEvent(pass)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (dragged) {
                            change.consume()
                            finished = true
                            currentOnDragEnd()
                        } else if (currentOnTapWithoutDrag != null) {
                            change.consume()
                            currentOnTapWithoutDrag?.invoke()
                        }
                        break
                    }
                    if (!dragged && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        dragged = true
                        currentCoordsProvider()?.let { currentOnDragStart(it, change.position) }
                    }
                    if (dragged) {
                        change.consume()
                        currentCoordsProvider()?.let { currentOnDragMove(it, change.position) }
                    }
                }
            } finally {
                if (dragged && !finished) {
                    currentOnDragCancel()
                }
            }
        }
    }
}

@Composable
internal fun AgendaLinkedEntityChip(
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = tint,
    leadingIconSize: Dp = 9.5.dp,
    fontSize: TextUnit = 10.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    lineThrough: Boolean = false,
    softWrap: Boolean = true,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    tooltip: String? = null,
    cornerRadius: Dp = 4.dp,
    backgroundColor: Color? = tint.copy(alpha = 0.10f),
    borderColor: Color? = tint.copy(alpha = 0.30f),
    borderWidth: Dp = 0.5.dp,
    minHeight: Dp = Dp.Unspecified,
    horizontalSpacing: Dp = 3.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 4.dp, vertical = 1.dp),
    labelWeightModifier: Boolean = true,
    onEdit: (() -> Unit)? = null,
    editTooltip: StringResource = Res.string.agenda_board_dialog_edit_title,
    editTint: Color = tint,
    editTestTag: String? = null,
    onUnlink: (() -> Unit)? = null,
    unlinkTooltip: StringResource? = null,
    unlinkTint: Color = tint,
    unlinkCanFocus: Boolean = false,
    unlinkTestTag: String? = null,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val rowModifier = modifier
        .then(if (minHeight != Dp.Unspecified) Modifier.heightIn(min = minHeight) else Modifier)
        .then(if (backgroundColor != null || borderColor != null) Modifier.clip(shape) else Modifier)
        .then(if (backgroundColor != null) Modifier.background(backgroundColor) else Modifier)
        .then(if (borderColor != null) Modifier.border(borderWidth, borderColor, shape) else Modifier)
        .then(
            if (onClick != null) {
                Modifier
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onClick)
            } else Modifier
        )
        .padding(contentPadding)

    @Composable
    fun RowScope.LabelContent() {
        val textModifier = if (labelWeightModifier) Modifier.weight(1f, fill = false) else Modifier
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = leadingIconTint,
                modifier = Modifier.size(leadingIconSize),
            )
        }
        Text(
            text = label,
            maxLines = 1,
            softWrap = softWrap,
            overflow = if (softWrap) TextOverflow.Ellipsis else TextOverflow.Clip,
            onTextLayout = onTextLayout ?: {},
            style = NoteeStyle().copy(
                fontSize = fontSize,
                fontWeight = fontWeight,
                textDecoration = if (lineThrough) TextDecoration.LineThrough else TextDecoration.None,
                color = tint,
            ),
            modifier = textModifier,
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        modifier = rowModifier,
    ) {
        if (tooltip != null) {
            val hasTrailingActions = onEdit != null || (onUnlink != null && unlinkTooltip != null)
            NoteeTooltip(
                labelResourceId = null,
                label = tooltip,
                modifier = if (hasTrailingActions && labelWeightModifier) Modifier.weight(1f, fill = false) else Modifier,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                ) {
                    LabelContent()
                }
            }
        } else {
            LabelContent()
        }
        if (onEdit != null) {
            NoteeIconButton(
                icon = ActionbarIconPack.Pencil,
                onClick = onEdit,
                tooltip = editTooltip,
                size = 13.dp,
                iconSize = 8.5.dp,
                tint = editTint,
                canFocus = false,
                modifier = if (editTestTag != null) Modifier.testTag(editTestTag) else Modifier,
            )
        }
        if (onUnlink != null && unlinkTooltip != null) {
            NoteeIconButton(
                icon = NoteeIconPack.X,
                onClick = onUnlink,
                tooltip = unlinkTooltip,
                size = 12.dp,
                iconSize = 8.dp,
                tint = unlinkTint,
                canFocus = unlinkCanFocus,
                modifier = if (unlinkTestTag != null) Modifier.testTag(unlinkTestTag) else Modifier,
            )
        }
    }
}

@Composable
internal fun AgendaHeaderCountBadge(
    icon: ImageVector,
    count: Int,
    tooltipText: String,
    tint: Color,
    comfortable: Boolean,
    testTag: String,
    onClick: () -> Unit,
    iconAlpha: Float = 0.85f,
) {
    val badgeIconSize = if (comfortable) 15.dp else 12.dp
    val badgeCountSize = if (comfortable) 11.5.sp else 10.sp
    val badgePadH = if (comfortable) 4.dp else 2.dp
    val badgePadV = if (comfortable) 3.dp else 1.dp
    NoteeTooltip(
        labelResourceId = null,
        label = tooltipText,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .testTag(testTag)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onClick)
                .padding(horizontal = badgePadH, vertical = badgePadV),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint.copy(alpha = iconAlpha),
                modifier = Modifier.size(badgeIconSize),
            )
            if (count > 1) {
                Text(
                    text = count.toString(),
                    style = NoteeStyle().copy(
                        fontSize = badgeCountSize,
                        fontWeight = FontWeight.SemiBold,
                        color = tint,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun AgendaInlineTitleEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    focusKey: Any?,
    textStyle: TextStyle,
    inputTestTag: String,
    submitTestTag: String,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember(focusKey) { FocusRequester() },
    bringIntoViewRequester: BringIntoViewRequester? = null,
    commitOnBlur: Boolean = true,
    onInputPositioned: ((LayoutCoordinates) -> Unit)? = null,
    cornerRadius: Dp = 6.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
) {
    AgendaInlineTitleEditorCore(
        hasText = value.text.isNotBlank(),
        focusKey = focusKey,
        focusRequester = focusRequester,
        bringIntoViewRequester = bringIntoViewRequester,
        requestFocusEnabled = true,
        commitOnBlur = commitOnBlur,
        onInputPositioned = onInputPositioned,
        clickContainerToFocus = false,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        inputTestTag = inputTestTag,
        submitTestTag = submitTestTag,
        onSubmit = onSubmit,
        onCancel = onCancel,
        modifier = modifier,
    ) { fieldModifier ->
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = textStyle,
            cursorBrush = SolidColor(Notee.colors.accent),
            modifier = fieldModifier,
        )
    }
}

@Composable
internal fun AgendaInlineTitleEditor(
    value: String,
    onValueChange: (String) -> Unit,
    focusKey: Any?,
    textStyle: TextStyle,
    placeholder: String,
    placeholderStyle: TextStyle,
    inputTestTag: String,
    submitTestTag: String,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    bringIntoViewRequester: BringIntoViewRequester? = null,
    requestFocusEnabled: Boolean = true,
    commitOnBlur: Boolean = false,
    onInputPositioned: ((LayoutCoordinates) -> Unit)? = null,
    clickContainerToFocus: Boolean = true,
    cornerRadius: Dp = 6.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
) {
    AgendaInlineTitleEditorCore(
        hasText = value.isNotBlank(),
        focusKey = focusKey,
        focusRequester = focusRequester,
        bringIntoViewRequester = bringIntoViewRequester,
        requestFocusEnabled = requestFocusEnabled,
        commitOnBlur = commitOnBlur,
        onInputPositioned = onInputPositioned,
        clickContainerToFocus = clickContainerToFocus,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        inputTestTag = inputTestTag,
        submitTestTag = submitTestTag,
        onSubmit = onSubmit,
        onCancel = onCancel,
        modifier = modifier,
    ) { fieldModifier ->
        Box(modifier = Modifier.fillMaxWidth()) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = placeholderStyle,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(Notee.colors.accent),
                modifier = fieldModifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AgendaInlineTitleEditorCore(
    hasText: Boolean,
    focusKey: Any?,
    focusRequester: FocusRequester,
    bringIntoViewRequester: BringIntoViewRequester?,
    requestFocusEnabled: Boolean,
    commitOnBlur: Boolean,
    onInputPositioned: ((LayoutCoordinates) -> Unit)?,
    clickContainerToFocus: Boolean,
    cornerRadius: Dp,
    contentPadding: PaddingValues,
    inputTestTag: String,
    submitTestTag: String,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier,
    field: @Composable (Modifier) -> Unit,
) {
    var hadFocus by remember(focusKey) { mutableStateOf(false) }
    var cancelled by remember(focusKey) { mutableStateOf(false) }
    LaunchedEffect(focusKey) {
        if (requestFocusEnabled) {
            focusRequester.requestFocus()
            bringIntoViewRequester?.bringIntoView()
        }
    }
    val shape = RoundedCornerShape(cornerRadius)
    val rowModifier = modifier
        .then(if (bringIntoViewRequester != null) Modifier.bringIntoViewRequester(bringIntoViewRequester) else Modifier)
        .then(if (onInputPositioned != null) Modifier.onGloballyPositioned(onInputPositioned) else Modifier)
        .clip(shape)
        .background(Notee.colors.insetBg)
        .border(0.75.dp, Notee.colors.accent, shape)
        .then(
            if (clickContainerToFocus) {
                Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { focusRequester.requestFocus() }
            } else Modifier
        )
        .padding(contentPadding)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = rowModifier,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            val fieldModifier = Modifier
                .fillMaxWidth()
                .testTag(inputTestTag)
                .focusRequester(focusRequester)
                .then(
                    if (commitOnBlur) {
                        Modifier.onFocusChanged { fs ->
                            if (fs.isFocused) {
                                hadFocus = true
                            } else if (hadFocus && !cancelled) {
                                onSubmit()
                            }
                        }
                    } else Modifier
                )
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.Enter, Key.NumPadEnter -> {
                                onSubmit()
                                true
                            }
                            Key.Escape -> {
                                cancelled = true
                                onCancel()
                                true
                            }
                            else -> false
                        }
                    } else false
                }
            field(fieldModifier)
        }
        if (hasText) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Notee.colors.accent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag(submitTestTag)
                    .clickable(onClick = onSubmit),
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

@Composable
internal fun buildAgendaUnlinkMenuEntries(
    hasLinkedNote: Boolean,
    hasLinkedAttachment: Boolean,
    hasLinkedEvent: Boolean,
    hasLinkedTask: Boolean,
    onDismiss: () -> Unit,
    onUnlinkNote: () -> Unit,
    onUnlinkAttachment: () -> Unit,
    onUnlinkEvent: () -> Unit,
    onUnlinkTask: () -> Unit,
): List<NoteeMenuEntry> = listOfNotNull(
    if (hasLinkedNote) {
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_menu_unlink_note),
            onClick = { onDismiss(); onUnlinkNote() },
        )
    } else null,
    if (hasLinkedAttachment) {
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_menu_unlink_attachment),
            onClick = { onDismiss(); onUnlinkAttachment() },
        )
    } else null,
    if (hasLinkedEvent) {
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_menu_unlink_event),
            onClick = { onDismiss(); onUnlinkEvent() },
        )
    } else null,
    if (hasLinkedTask) {
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_menu_unlink_task),
            onClick = { onDismiss(); onUnlinkTask() },
        )
    } else null,
)

@Composable
internal fun buildAgendaTaskMenuEntries(
    hasLinkedNote: Boolean,
    hasLinkedAttachment: Boolean,
    hasLinkedEvent: Boolean,
    hasLinkedTask: Boolean,
    onDismiss: () -> Unit,
    currentStatus: AgendaBoardStatus? = null,
    onMoveStatus: ((AgendaBoardStatus) -> Unit)? = null,
    onEdit: (() -> Unit)?,
    onTogglePriority: () -> Unit,
    onLinkNote: () -> Unit,
    onUnlinkNote: () -> Unit,
    onUnlinkAttachment: () -> Unit,
    onUnlinkEvent: () -> Unit,
    onUnlinkTask: () -> Unit,
    onDelete: () -> Unit,
): List<NoteeMenuEntry> = buildList {
    if (currentStatus != null && onMoveStatus != null) {
        if (currentStatus != AgendaBoardStatus.TODO) {
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.agenda_board_menu_move_todo),
                    onClick = { onDismiss(); onMoveStatus(AgendaBoardStatus.TODO) },
                )
            )
        }
        if (currentStatus != AgendaBoardStatus.WAITING) {
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.agenda_board_menu_move_waiting),
                    onClick = { onDismiss(); onMoveStatus(AgendaBoardStatus.WAITING) },
                )
            )
        }
        if (currentStatus != AgendaBoardStatus.DONE) {
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.agenda_board_menu_move_done),
                    onClick = { onDismiss(); onMoveStatus(AgendaBoardStatus.DONE) },
                )
            )
        }
        add(NoteeMenuEntry.Divider)
    }
    if (onEdit != null) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.agenda_board_menu_edit),
                icon = ActionbarIconPack.Pencil,
                onClick = { onDismiss(); onEdit() },
            )
        )
    }
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_menu_toggle_priority),
            icon = AgendaIconUrgent,
            onClick = { onDismiss(); onTogglePriority() },
        )
    )
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_menu_link_note),
            icon = AgendaIconLink,
            onClick = { onDismiss(); onLinkNote() },
        )
    )
    addAll(
        buildAgendaUnlinkMenuEntries(
            hasLinkedNote = hasLinkedNote,
            hasLinkedAttachment = hasLinkedAttachment,
            hasLinkedEvent = hasLinkedEvent,
            hasLinkedTask = hasLinkedTask,
            onDismiss = onDismiss,
            onUnlinkNote = onUnlinkNote,
            onUnlinkAttachment = onUnlinkAttachment,
            onUnlinkEvent = onUnlinkEvent,
            onUnlinkTask = onUnlinkTask,
        )
    )
    add(NoteeMenuEntry.Divider)
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_menu_delete_task),
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            onClick = { onDismiss(); onDelete() },
        )
    )
}

@Composable
internal fun buildAgendaSubtaskMenuEntries(
    hasLinkedNote: Boolean,
    hasLinkedAttachment: Boolean,
    hasLinkedEvent: Boolean,
    hasLinkedTask: Boolean,
    onDismiss: () -> Unit,
    onRename: (() -> Unit)?,
    onLinkNote: () -> Unit,
    onUnlinkNote: () -> Unit,
    onUnlinkAttachment: () -> Unit,
    onUnlinkEvent: () -> Unit,
    onUnlinkTask: () -> Unit,
    onClearDate: () -> Unit,
    onDelete: () -> Unit,
): List<NoteeMenuEntry> = buildList {
    if (onRename != null) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.agenda_board_subtask_edit_a11y),
                icon = ActionbarIconPack.Pencil,
                onClick = { onDismiss(); onRename() },
            )
        )
    }
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_menu_link_note),
            icon = AgendaIconLink,
            onClick = { onDismiss(); onLinkNote() },
        )
    )
    addAll(
        buildAgendaUnlinkMenuEntries(
            hasLinkedNote = hasLinkedNote,
            hasLinkedAttachment = hasLinkedAttachment,
            hasLinkedEvent = hasLinkedEvent,
            hasLinkedTask = hasLinkedTask,
            onDismiss = onDismiss,
            onUnlinkNote = onUnlinkNote,
            onUnlinkAttachment = onUnlinkAttachment,
            onUnlinkEvent = onUnlinkEvent,
            onUnlinkTask = onUnlinkTask,
        )
    )
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_board_subtask_remove_from_day),
            onClick = { onDismiss(); onClearDate() },
        )
    )
    add(NoteeMenuEntry.Divider)
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.agenda_board_subtask_delete_a11y),
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            onClick = { onDismiss(); onDelete() },
        )
    )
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
                horizontal = 9.dp,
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

@Composable
internal fun AgendaSegmentedPillBar(
    modifier: Modifier = Modifier,
    height: Dp = Dp.Unspecified,
    cornerRadius: Dp = 8.dp,
    borderColor: Color? = Notee.colors.cardBorder,
    innerPadding: Dp = 2.dp,
    horizontalSpacing: Dp = 0.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Row(
        modifier = modifier
            .then(if (height != Dp.Unspecified) Modifier.height(height) else Modifier)
            .clip(shape)
            .background(Notee.colors.insetBg)
            .then(if (borderColor != null) Modifier.border(0.5.dp, borderColor, shape) else Modifier)
            .padding(innerPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (horizontalSpacing > 0.dp) Arrangement.spacedBy(horizontalSpacing) else Arrangement.Start,
        content = content,
    )
}

@Composable
internal fun AgendaWeekStepper(
    onShiftWeek: (Int) -> Unit,
    comfortable: Boolean = false,
) {
    val height = if (comfortable) 36.dp else 28.dp
    val corner = if (comfortable) 10.dp else 7.dp
    val buttonSize = if (comfortable) 34.dp else 28.dp
    val iconSize = if (comfortable) 20.dp else 16.dp
    val dividerHeight = if (comfortable) 16.dp else 14.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(Notee.colors.insetBg)
            .border(0.5.dp, Notee.colors.cardBorder, RoundedCornerShape(corner)),
    ) {
        NoteeIconButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            onClick = { onShiftWeek(-1) },
            tooltip = Res.string.agenda_a11y_prev_week,
            size = buttonSize,
            iconSize = iconSize,
        )
        Box(Modifier.width(0.5.dp).height(dividerHeight).background(Notee.colors.cardBorder))
        NoteeIconButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            onClick = { onShiftWeek(1) },
            tooltip = Res.string.agenda_a11y_next_week,
            size = buttonSize,
            iconSize = iconSize,
        )
    }
}

@Composable
internal fun AgendaTasksReconnectPill(
    onClick: () -> Unit,
    comfortable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val corner = if (comfortable) 9.dp else 8.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(if (comfortable) 32.dp else 28.dp)
            .clip(RoundedCornerShape(corner))
            .background(Notee.colors.accent.copy(alpha = 0.12f))
            .border(0.75.dp, Notee.colors.accent.copy(alpha = 0.45f), RoundedCornerShape(corner))
            .pointerHoverIcon(PointerIcon.Hand)
            .testTag("agenda_tasks_reconnect_pill")
            .clickable(onClick = onClick)
            .padding(horizontal = if (comfortable) 12.dp else 9.dp),
    ) {
        Text(
            text = stringResource(Res.string.agenda_google_tasks_reconnect_pill),
            maxLines = 1,
            softWrap = !comfortable,
            overflow = if (comfortable) TextOverflow.Ellipsis else TextOverflow.Clip,
            style = NoteeStyle().copy(
                fontSize = if (comfortable) 13.sp else 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.accent,
            ),
        )
    }
}

@Composable
internal fun AgendaQuickMagnetPill(
    label: String,
    icon: ImageVector,
    swatch: Color,
    modifier: Modifier = Modifier,
    armed: Boolean = false,
    comfortable: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (comfortable) 6.dp else 5.dp),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(swatch.copy(alpha = if (armed) 0.26f else if (comfortable) 0.14f else 0.13f))
            .border(
                width = if (armed) 1.5.dp else 0.75.dp,
                color = if (armed) swatch else swatch.copy(alpha = if (comfortable) 0.34f else 0.32f),
                shape = RoundedCornerShape(999.dp),
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(
                horizontal = if (comfortable) 13.dp else 9.dp,
                vertical = if (comfortable) 8.dp else 4.dp,
            ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = swatch,
            modifier = Modifier.size(if (comfortable) 16.dp else 13.dp),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = if (comfortable) 13.5.sp else 12.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.text,
            ),
        )
    }
}

internal enum class AgendaDayTasksZoneLayout {
    ColumnCompact,
    FocusPanel,
    MobileComfortable,
}

@Composable
internal fun AgendaDayTasksZone(
    dateIso: String,
    today: AgendaDate,
    tasks: List<AgendaTaskView>,
    scheduledSubtasks: List<AgendaScheduledSubtaskView>,
    layout: AgendaDayTasksZoneLayout,
    expandedDayTaskUuids: Set<String>,
    onToggleDayTaskExpanded: (String) -> Unit,
    onExpandedCardCoordinatesKnown: (String, LayoutCoordinates?) -> Unit,
    callbacks: AgendaUiCallbacks,
    focusTarget: AgendaCalendarFocusTarget?,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
    expandedCoordKeyPrefix: String = "day:",
    scheduledSubtaskDragEnabled: Boolean = false,
    onScheduledSubtaskDragStart: (AgendaScheduledSubtaskView, LayoutCoordinates, Offset) -> Unit = { _, _, _ -> },
    onScheduledSubtaskDragMove: (LayoutCoordinates, Offset) -> Unit = { _, _ -> },
    onScheduledSubtaskDragEnd: () -> Unit = {},
    onScheduledSubtaskDragCancel: () -> Unit = {},
) {
    if (tasks.isEmpty() && scheduledSubtasks.isEmpty()) return
    val comfortable = layout == AgendaDayTasksZoneLayout.MobileComfortable
    val isColumn = layout == AgendaDayTasksZoneLayout.ColumnCompact
    val totalTasks = tasks.size + scheduledSubtasks.size
    val doneTasks = tasks.count { it.task.done } + scheduledSubtasks.count { it.subtaskView.subtask.done }
    val allTasksDone = totalTasks > 0 && doneTasks == totalTasks
    val zoneBg = if (allTasksDone) {
        if (comfortable) Notee.colors.cardBg else Notee.colors.insetBg
    } else {
        Notee.colors.accent.copy(alpha = if (Notee.colors.isDark) 0.08f else 0.065f)
    }
    val zoneBorder = if (allTasksDone) {
        if (comfortable) Notee.colors.cardBorder else Notee.colors.divider
    } else {
        Notee.colors.accent.copy(alpha = if (Notee.colors.isDark) 0.24f else 0.22f)
    }
    val headerTint = if (allTasksDone) Notee.colors.textMuted else Notee.colors.accent
    val countBadge = if (doneTasks == 0) "$totalTasks" else "$doneTasks/$totalTasks"
    val cornerRadius = if (comfortable) 13.dp else 10.dp
    val zoneTitleRes = when {
        tasks.isEmpty() && scheduledSubtasks.size == 1 -> Res.string.agenda_day_zone_subtask_singular
        tasks.isEmpty() -> Res.string.agenda_day_zone_subtasks_plural
        isColumn && scheduledSubtasks.isEmpty() && tasks.size == 1 -> Res.string.agenda_day_zone_task_singular
        isColumn -> Res.string.agenda_note_picker_tasks_section
        else -> Res.string.agenda_day_tasks_title
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .background(zoneBg)
            .border(if (comfortable) 1.dp else 0.75.dp, zoneBorder, RoundedCornerShape(cornerRadius))
            .padding(
                horizontal = when (layout) {
                    AgendaDayTasksZoneLayout.ColumnCompact -> 5.dp
                    AgendaDayTasksZoneLayout.FocusPanel -> 10.dp
                    AgendaDayTasksZoneLayout.MobileComfortable -> 14.dp
                },
                vertical = when (layout) {
                    AgendaDayTasksZoneLayout.ColumnCompact -> 6.dp
                    AgendaDayTasksZoneLayout.FocusPanel -> 10.dp
                    AgendaDayTasksZoneLayout.MobileComfortable -> 14.dp
                },
            ),
        verticalArrangement = Arrangement.spacedBy(
            when (layout) {
                AgendaDayTasksZoneLayout.ColumnCompact -> 5.dp
                AgendaDayTasksZoneLayout.FocusPanel -> 6.dp
                AgendaDayTasksZoneLayout.MobileComfortable -> 9.dp
            }
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isColumn) Modifier.padding(horizontal = 4.dp) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    when (layout) {
                        AgendaDayTasksZoneLayout.ColumnCompact -> 4.dp
                        AgendaDayTasksZoneLayout.FocusPanel -> 5.dp
                        AgendaDayTasksZoneLayout.MobileComfortable -> 6.dp
                    }
                ),
            ) {
                Icon(
                    imageVector = AgendaIconCheck,
                    contentDescription = null,
                    tint = headerTint,
                    modifier = Modifier.size(
                        when (layout) {
                            AgendaDayTasksZoneLayout.ColumnCompact -> 10.dp
                            AgendaDayTasksZoneLayout.FocusPanel -> 11.dp
                            AgendaDayTasksZoneLayout.MobileComfortable -> 14.dp
                        }
                    ),
                )
                val titleText = stringResource(zoneTitleRes).let { if (isColumn) it.uppercase() else it }
                Text(
                    text = titleText,
                    maxLines = if (isColumn || comfortable) 1 else Int.MAX_VALUE,
                    softWrap = !isColumn,
                    overflow = if (comfortable) TextOverflow.Ellipsis else TextOverflow.Clip,
                    style = when (layout) {
                        AgendaDayTasksZoneLayout.ColumnCompact -> NoteeStyle().copy(
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.None,
                            ),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = headerTint,
                        )
                        AgendaDayTasksZoneLayout.FocusPanel -> NoteeStyle().copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = headerTint,
                        )
                        AgendaDayTasksZoneLayout.MobileComfortable -> NoteeStyle().copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = headerTint,
                        )
                    },
                )
            }
            Text(
                text = countBadge,
                maxLines = if (isColumn) 1 else Int.MAX_VALUE,
                softWrap = !isColumn,
                style = when (layout) {
                    AgendaDayTasksZoneLayout.ColumnCompact -> NoteeStyle().copy(
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = headerTint.copy(alpha = 0.85f),
                    )
                    AgendaDayTasksZoneLayout.FocusPanel -> NoteeStyle().copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = headerTint.copy(alpha = 0.85f),
                    )
                    AgendaDayTasksZoneLayout.MobileComfortable -> NoteeStyle().copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = headerTint.copy(alpha = 0.85f),
                    )
                },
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
                    isFocused = focusTarget?.dateIso == dateIso &&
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
                    onExpandedCoordinatesKnown = { coords ->
                        onExpandedCardCoordinatesKnown("$expandedCoordKeyPrefix${tv.task.uuid}", coords)
                    },
                    alwaysShowSubtaskActions = comfortable,
                    comfortable = comfortable,
                )
            }
        }
        scheduledSubtasks.forEach { item ->
            key("${item.parentTaskUuid}:${item.subtaskView.subtask.id}") {
                val subId = item.subtaskView.subtask.id
                AgendaScheduledSubtaskRow(
                    item = item,
                    onToggleDone = { callbacks.onToggleBoardSubtask(item.parentTaskUuid, subId) },
                    onOpenNote = callbacks.onOpenNote,
                    onOpenAttachment = callbacks.onOpenAttachment,
                    onOpenEvent = callbacks.onOpenLinkedEvent,
                    onEditEvent = callbacks.onEditLinkedEvent,
                    onOpenTask = callbacks.onOpenLinkedTask,
                    onEditTask = callbacks.onEditLinkedTask,
                    onRenameSubtask = { newTitle ->
                        callbacks.onRenameBoardSubtask(item.parentTaskUuid, subId, newTitle)
                    },
                    onLinkNote = { callbacks.onLinkNoteToSubtask(item.parentTaskUuid, subId) },
                    onUnlinkNote = { callbacks.onUnlinkNoteFromSubtask(item.parentTaskUuid, subId) },
                    onUnlinkAttachment = { callbacks.onUnlinkAttachmentFromSubtask(item.parentTaskUuid, subId) },
                    onUnlinkEvent = { callbacks.onUnlinkEventFromSubtask(item.parentTaskUuid, subId) },
                    onUnlinkTask = { callbacks.onUnlinkTaskFromSubtask(item.parentTaskUuid, subId) },
                    onClearDate = { callbacks.onSetSubtaskDueDate(item.parentTaskUuid, subId, null) },
                    onDeleteSubtask = { callbacks.onDeleteBoardSubtask(item.parentTaskUuid, subId) },
                    isFocused = focusTarget?.dateIso == dateIso &&
                        focusTarget.taskUuid == item.parentTaskUuid &&
                        focusTarget.subtaskId == subId,
                    focusNonce = focusTarget?.nonce ?: 0L,
                    hoverDelayMillis = hoverDelayMillis,
                    dragEnabled = scheduledSubtaskDragEnabled,
                    onDragStart = if (scheduledSubtaskDragEnabled) {
                        { coords, offset -> onScheduledSubtaskDragStart(item, coords, offset) }
                    } else null,
                    onDragMove = if (scheduledSubtaskDragEnabled) onScheduledSubtaskDragMove else null,
                    onDragEnd = if (scheduledSubtaskDragEnabled) onScheduledSubtaskDragEnd else null,
                    onDragCancel = if (scheduledSubtaskDragEnabled) onScheduledSubtaskDragCancel else null,
                    alwaysShowActions = comfortable,
                    comfortable = comfortable,
                )
            }
        }
    }
}
