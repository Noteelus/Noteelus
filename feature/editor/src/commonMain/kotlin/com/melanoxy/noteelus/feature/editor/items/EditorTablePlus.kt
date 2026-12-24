package com.melanoxy.noteelus.feature.editor.items

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.notee.NoteeEditorTableAction
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.editor_table_add_column
import com.melanoxy.noteelus.core.resources.editor_table_add_row
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val EditorTablePlusSize = 14.dp
private val EditorTablePlusIconSize = 10.dp
private val EditorTablePlusBorder = 1.dp
// A square with rounded corners, not a circle (the owner, 14 November)
private val EditorTablePlusShape = RoundedCornerShape(4.dp)

// Quiet '+' marks: the one for a column to the right of a table's header, the one for a row under its last line
@Composable
internal fun EditorTablePlusOverlay(
    help: EditorTableHelp,
    linePadding: Dp,
) {
    val density = LocalDensity.current
    val sizePx = with(density) { EditorTablePlusSize.toPx() }
    val gapPx = with(density) { SmallPadding.toPx() }
    val linePaddingPx = with(density) { linePadding.toPx() }

    val layoutReady = help.layoutProvider() != null
    val current = help.plusLayout(gapPx, sizePx)
    var lastLayout by remember { mutableStateOf<EditorTablePlusLayout?>(null) }
    if (current != null) lastLayout = current

    val isVisible = current != null || (help.isPlusShown && !layoutReady && lastLayout != null)
    val alpha by animateFloatAsState(if (isVisible) 1f else 0f)
    if (!isVisible && alpha == 0f) {
        LaunchedEffect(Unit) { help.onPlusFadedOut() }
        return
    }
    val drawn = current ?: lastLayout ?: return

    drawn.columnPos?.let { pos ->
        EditorTablePlusButton(
            pos = pos,
            linePaddingPx = linePaddingPx,
            alpha = alpha,
            labelRes = Res.string.editor_table_add_column,
            onLitChange = { help.onPlusLitChange(isColumn = true, lit = it) },
            onClick = {
                help.executeAction(
                    offset = drawn.headerLastColOffset,
                    expectedTableText = drawn.tableText,
                    action = NoteeEditorTableAction.InsertColumn(right = true),
                )
            },
        )
    }

    drawn.rowPos?.let { pos ->
        EditorTablePlusButton(
            pos = pos,
            linePaddingPx = linePaddingPx,
            alpha = alpha,
            labelRes = Res.string.editor_table_add_row,
            onLitChange = { help.onPlusLitChange(isColumn = false, lit = it) },
            onClick = {
                help.executeAction(
                    offset = drawn.tableStart,
                    expectedTableText = drawn.tableText,
                    action = NoteeEditorTableAction.AddRow,
                )
            },
        )
    }
}

@Composable
private fun EditorTablePlusButton(
    pos: Offset,
    linePaddingPx: Float,
    alpha: Float,
    labelRes: StringResource,
    onLitChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isHovered by remember { mutableStateOf(false) }
    val latestOnClick by rememberUpdatedState(onClick)
    val isLit = isHovered || isPressed
    val background by animateColorAsState(if (isLit) Notee.colors.accent else Notee.colors.cardBg)
    val tint by animateColorAsState(if (isLit) Notee.colors.onAccent else Notee.colors.textMuted)
    val label = stringResource(labelRes)

    LaunchedEffect(isLit) { onLitChange(isLit) }
    DisposableEffect(Unit) {
        onDispose { onLitChange(false) }
    }

    Box(
        modifier = Modifier
            .offset { IntOffset((linePaddingPx + pos.x).roundToInt(), pos.y.roundToInt()) }
            .alpha(alpha),
    ) {
        NoteeTooltip(labelResourceId = labelRes) {
            Box(
                modifier = Modifier
                    .size(EditorTablePlusSize)
                    .clip(EditorTablePlusShape)
                    .background(background)
                    .border(EditorTablePlusBorder, if (isLit) Color.Transparent else Notee.colors.borderSoft, EditorTablePlusShape)
                    .focusProperties { canFocus = false }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                // Told at once, not a frame later: the pointer that comes from the table
                                // onto the mark has left the table's lines, and for that frame nothing held
                                // the mark, which a click then missed
                                if (event.type == PointerEventType.Enter || event.type == PointerEventType.Move) {
                                    if (!isHovered) onLitChange(true)
                                    isHovered = true
                                } else if (event.type == PointerEventType.Exit) isHovered = false
                            }
                        }
                    }
                    .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { latestOnClick() }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    ToolbarIconPack.Plus,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(EditorTablePlusIconSize),
                )
            }
        }
    }
}
