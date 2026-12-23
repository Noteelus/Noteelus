package com.melanoxy.noteelus.ui.components.items.whiteboard

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.ui.components.items.colorPicker.NoteeAddColorDot
import com.melanoxy.noteelus.ui.components.items.colorPicker.NoteeColorPickerPopup
import com.melanoxy.noteelus.ui.components.items.colorPicker.NoteeCustomColorPickerCard
import com.melanoxy.noteelus.core.designsystem.theme.LocalCustomColorPalette
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.colorToHex
import com.melanoxy.noteelus.core.designsystem.theme.hexToArgb
import com.melanoxy.noteelus.core.common.normalizeHexColor
import com.melanoxy.noteelus.core.designsystem.theme.parseHexColor
import com.melanoxy.noteelus.core.designsystem.theme.swatchBorderColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.notee.whiteboard.BoardAlignOp
import com.melanoxy.noteelus.core.notee.whiteboard.BoardArrowHead
import com.melanoxy.noteelus.core.notee.whiteboard.BoardColor
import com.melanoxy.noteelus.core.notee.whiteboard.BoardConnectorRouting
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.BoardFillStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardStrokeStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardStrokeWidth
import com.melanoxy.noteelus.core.notee.whiteboard.BoardTextAlign
import com.melanoxy.noteelus.core.notee.whiteboard.BoardTextSize
import com.melanoxy.noteelus.core.notee.whiteboard.BoardZOrderOp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.WhiteboardIcons
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignCenter
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeFontFamily
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_center_h
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_left
import com.melanoxy.noteelus.core.resources.whiteboard_action_align_right
import com.melanoxy.noteelus.core.resources.whiteboard_action_bring_front
import com.melanoxy.noteelus.core.resources.whiteboard_action_delete
import com.melanoxy.noteelus.core.resources.whiteboard_action_duplicate
import com.melanoxy.noteelus.core.resources.whiteboard_action_group
import com.melanoxy.noteelus.core.resources.whiteboard_action_lock
import com.melanoxy.noteelus.core.resources.whiteboard_action_send_back
import com.melanoxy.noteelus.core.resources.whiteboard_action_ungroup
import com.melanoxy.noteelus.core.resources.whiteboard_action_unlock
import com.melanoxy.noteelus.core.resources.whiteboard_color_name
import com.melanoxy.noteelus.core.resources.whiteboard_style_align
import com.melanoxy.noteelus.core.resources.whiteboard_style_arrange
import com.melanoxy.noteelus.core.resources.whiteboard_style_arrowheads
import com.melanoxy.noteelus.core.resources.whiteboard_style_dash
import com.melanoxy.noteelus.core.resources.whiteboard_style_fill
import com.melanoxy.noteelus.core.resources.whiteboard_style_fill_none
import com.melanoxy.noteelus.core.resources.whiteboard_style_fill_solid
import com.melanoxy.noteelus.core.resources.whiteboard_style_fill_tint
import com.melanoxy.noteelus.core.resources.whiteboard_style_opacity
import com.melanoxy.noteelus.core.resources.whiteboard_style_routing
import com.melanoxy.noteelus.core.resources.whiteboard_style_stroke
import com.melanoxy.noteelus.core.resources.whiteboard_style_text_size
import com.melanoxy.noteelus.core.resources.whiteboard_style_width
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val INSPECTOR_COLORS = listOf(
    BoardColor.DEFAULT,
    BoardColor.ACCENT,
    BoardColor.CORAL,
    BoardColor.BLUE,
    BoardColor.GREEN,
    BoardColor.VIOLET,
    BoardColor.GOLD,
    BoardColor.RED,
    BoardColor.TEAL,
    BoardColor.GRAY,
)

fun shouldShowWhiteboardInspector(state: WhiteboardEditorState): Boolean {
    if (state.isReadOnly) return false
    if (state.selectedIds.isNotEmpty()) return true
    return state.activeTool in setOf(
        WhiteboardTool.RECT,
        WhiteboardTool.ROUNDED_RECT,
        WhiteboardTool.DIAMOND,
        WhiteboardTool.ELLIPSE,
        WhiteboardTool.PILL,
        WhiteboardTool.ARROW,
        WhiteboardTool.LINE,
        WhiteboardTool.PEN,
        WhiteboardTool.HIGHLIGHTER,
        WhiteboardTool.TEXT,
        WhiteboardTool.STICKY,
        WhiteboardTool.FRAME,
    )
}

@Composable
fun WhiteboardInspectorPanel(
    state: WhiteboardEditorState,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    Surface(
        modifier = modifier
            .width(232.dp)
            .heightIn(max = 580.dp),
        shape = RoundedCornerShape(14.dp),
        color = colors.menuBg,
        border = BorderStroke(1.dp, colors.menuBorder),
        shadowElevation = 6.dp,
    ) {
        WhiteboardInspectorBody(
            state = state,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhiteboardInspectorBody(
    state: WhiteboardEditorState,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val selected = state.document.elements.filter { it.id in state.selectedIds }
    val first = selected.firstOrNull()

    val showStrokeColor = selected.any {
        it is BoardElement.Shape || it is BoardElement.Connector || it is BoardElement.Freehand ||
            it is BoardElement.TextBlock || it is BoardElement.Frame
    } || (selected.isEmpty() && state.activeTool != WhiteboardTool.STICKY)

    val showFill = selected.any { it is BoardElement.Shape || it is BoardElement.StickyNote } ||
        (selected.isEmpty() && state.activeTool in setOf(
            WhiteboardTool.RECT, WhiteboardTool.ROUNDED_RECT, WhiteboardTool.DIAMOND,
            WhiteboardTool.ELLIPSE, WhiteboardTool.PILL, WhiteboardTool.STICKY,
        ))

    val showStrokeParams = selected.any { it is BoardElement.Shape || it is BoardElement.Connector || it is BoardElement.Freehand } ||
        (selected.isEmpty() && state.activeTool in setOf(
            WhiteboardTool.RECT, WhiteboardTool.ROUNDED_RECT, WhiteboardTool.DIAMOND,
            WhiteboardTool.ELLIPSE, WhiteboardTool.PILL, WhiteboardTool.ARROW, WhiteboardTool.LINE,
            WhiteboardTool.PEN, WhiteboardTool.HIGHLIGHTER,
        ))

    val showConnector = selected.any { it is BoardElement.Connector } ||
        (selected.isEmpty() && state.activeTool in setOf(WhiteboardTool.ARROW, WhiteboardTool.LINE))

    val showTextProps = selected.any {
        it is BoardElement.Shape || it is BoardElement.TextBlock || it is BoardElement.StickyNote || it is BoardElement.Connector
    } || (selected.isEmpty() && state.activeTool in setOf(
        WhiteboardTool.TEXT, WhiteboardTool.STICKY, WhiteboardTool.RECT, WhiteboardTool.ROUNDED_RECT,
        WhiteboardTool.DIAMOND, WhiteboardTool.ELLIPSE, WhiteboardTool.PILL,
    ))

    val activeStrokeColor = selected.firstNotNullOfOrNull { el ->
        when (el) {
            is BoardElement.Shape -> el.strokeColor
            is BoardElement.Connector -> el.strokeColor
            is BoardElement.Freehand -> el.strokeColor
            is BoardElement.TextBlock -> el.color
            is BoardElement.Frame -> el.tintColor
            else -> null
        }
    } ?: state.defaultStrokeColor
    val activeFillColor = selected.firstNotNullOfOrNull { el ->
        when (el) {
            is BoardElement.Shape -> el.fillColor
            is BoardElement.StickyNote -> el.color
            else -> null
        }
    } ?: if (state.activeTool == WhiteboardTool.STICKY) state.defaultStickyColor else state.defaultFillColor
    val activeFillStyle = selected.firstNotNullOfOrNull { (it as? BoardElement.Shape)?.fillStyle } ?: state.defaultFillStyle
    val activeStrokeWidth = selected.firstNotNullOfOrNull { el ->
        when (el) {
            is BoardElement.Shape -> el.strokeWidth
            is BoardElement.Connector -> el.strokeWidth
            is BoardElement.Freehand -> el.strokeWidth
            else -> null
        }
    } ?: state.defaultStrokeWidth
    val activeStrokeStyle = selected.firstNotNullOfOrNull { el ->
        when (el) {
            is BoardElement.Shape -> el.strokeStyle
            is BoardElement.Connector -> el.strokeStyle
            else -> null
        }
    } ?: state.defaultStrokeStyle
    val activeRouting = selected.firstNotNullOfOrNull { (it as? BoardElement.Connector)?.routing } ?: state.defaultRouting
    val activeEndHead = selected.firstNotNullOfOrNull { (it as? BoardElement.Connector)?.endHead } ?: state.defaultEndHead
    val activeTextSize = selected.firstNotNullOfOrNull { el ->
        when (el) {
            is BoardElement.Shape -> el.textSize
            is BoardElement.TextBlock -> el.textSize
            is BoardElement.StickyNote -> el.textSize
            is BoardElement.Connector -> el.textSize
            else -> null
        }
    } ?: state.defaultTextSize
    val activeTextAlign = selected.firstNotNullOfOrNull { el ->
        when (el) {
            is BoardElement.Shape -> el.textAlign
            is BoardElement.TextBlock -> el.textAlign
            else -> null
        }
    } ?: state.defaultTextAlign
    val activeOpacity = first?.opacity ?: state.defaultOpacity

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showStrokeColor) {
            SectionLabel(stringResource(Res.string.whiteboard_style_stroke))
            WhiteboardColorSwatchRow(
                activeColor = activeStrokeColor,
                colors = colors,
                onSelect = { c ->
                    state.defaultStrokeColor = c
                    state.applyStyleToSelection { el ->
                        when (el) {
                            is BoardElement.Shape -> el.copy(strokeColor = c)
                            is BoardElement.Connector -> el.copy(strokeColor = c)
                            is BoardElement.Freehand -> el.copy(strokeColor = c)
                            is BoardElement.TextBlock -> el.copy(color = c)
                            is BoardElement.Frame -> el.copy(tintColor = c)
                            else -> el
                        }
                    }
                },
            )
        }

        if (showFill) {
            SectionLabel(stringResource(Res.string.whiteboard_style_fill))
            WhiteboardColorSwatchRow(
                activeColor = activeFillColor,
                colors = colors,
                onSelect = { c ->
                    if (state.activeTool == WhiteboardTool.STICKY || (selected.isNotEmpty() && selected.all { it is BoardElement.StickyNote })) {
                        state.defaultStickyColor = c
                    } else {
                        state.defaultFillColor = c
                    }
                    state.applyStyleToSelection { el ->
                        when (el) {
                            is BoardElement.Shape -> el.copy(
                                fillColor = c,
                                fillStyle = if (el.fillStyle == BoardFillStyle.NONE) BoardFillStyle.TINT else el.fillStyle,
                            )
                            is BoardElement.StickyNote -> el.copy(color = c)
                            else -> el
                        }
                    }
                },
            )

            if (selected.any { it is BoardElement.Shape } || (selected.isEmpty() && state.activeTool != WhiteboardTool.STICKY)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        BoardFillStyle.NONE to Res.string.whiteboard_style_fill_none,
                        BoardFillStyle.TINT to Res.string.whiteboard_style_fill_tint,
                        BoardFillStyle.SOLID to Res.string.whiteboard_style_fill_solid,
                    ).forEach { (style, res) ->
                        InspectorChip(
                            label = stringResource(res),
                            selected = activeFillStyle == style,
                            onClick = {
                                state.defaultFillStyle = style
                                state.applyStyleToSelection { el ->
                                    if (el is BoardElement.Shape) el.copy(fillStyle = style) else el
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (showStrokeParams) {
            SectionLabel(stringResource(Res.string.whiteboard_style_width))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(
                    BoardStrokeWidth.THIN to "S",
                    BoardStrokeWidth.MEDIUM to "M",
                    BoardStrokeWidth.THICK to "L",
                    BoardStrokeWidth.EXTRA_THICK to "XL",
                ).forEach { (w, label) ->
                    InspectorChip(
                        label = label,
                        selected = activeStrokeWidth == w,
                        onClick = {
                            state.defaultStrokeWidth = w
                            state.applyStyleToSelection { el ->
                                when (el) {
                                    is BoardElement.Shape -> el.copy(strokeWidth = w)
                                    is BoardElement.Connector -> el.copy(strokeWidth = w)
                                    is BoardElement.Freehand -> el.copy(strokeWidth = w)
                                    else -> el
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (selected.none { it is BoardElement.Freehand } && state.activeTool !in setOf(WhiteboardTool.PEN, WhiteboardTool.HIGHLIGHTER)) {
                SectionLabel(stringResource(Res.string.whiteboard_style_dash))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        BoardStrokeStyle.SOLID to "───",
                        BoardStrokeStyle.DASHED to "- -",
                        BoardStrokeStyle.DOTTED to "···",
                    ).forEach { (dash, label) ->
                        InspectorChip(
                            label = label,
                            selected = activeStrokeStyle == dash,
                            onClick = {
                                state.defaultStrokeStyle = dash
                                state.applyStyleToSelection { el ->
                                    when (el) {
                                        is BoardElement.Shape -> el.copy(strokeStyle = dash)
                                        is BoardElement.Connector -> el.copy(strokeStyle = dash)
                                        else -> el
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (showConnector) {
            SectionLabel(stringResource(Res.string.whiteboard_style_routing))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(
                    BoardConnectorRouting.STRAIGHT to "╱",
                    BoardConnectorRouting.CURVED to "∿",
                    BoardConnectorRouting.ELBOW to "┐",
                ).forEach { (r, label) ->
                    InspectorChip(
                        label = label,
                        selected = activeRouting == r,
                        onClick = {
                            state.defaultRouting = r
                            state.applyStyleToSelection { el ->
                                if (el is BoardElement.Connector) el.copy(routing = r) else el
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            SectionLabel(stringResource(Res.string.whiteboard_style_arrowheads))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(
                    BoardArrowHead.NONE to "─",
                    BoardArrowHead.OPEN to "→",
                    BoardArrowHead.FILLED to "▸",
                    BoardArrowHead.DIAMOND to "◆",
                    BoardArrowHead.DOT to "•",
                ).forEach { (head, label) ->
                    InspectorChip(
                        label = label,
                        selected = activeEndHead == head,
                        onClick = {
                            state.defaultEndHead = head
                            state.applyStyleToSelection { el ->
                                if (el is BoardElement.Connector) el.copy(endHead = head) else el
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (showTextProps) {
            SectionLabel(stringResource(Res.string.whiteboard_style_text_size))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                BoardTextSize.entries.forEach { sz ->
                    InspectorChip(
                        label = sz.name,
                        selected = activeTextSize == sz,
                        onClick = {
                            state.defaultTextSize = sz
                            state.applyStyleToSelection { el ->
                                when (el) {
                                    is BoardElement.Shape -> el.copy(textSize = sz)
                                    is BoardElement.TextBlock -> el.copy(textSize = sz)
                                    is BoardElement.StickyNote -> el.copy(textSize = sz)
                                    is BoardElement.Connector -> el.copy(textSize = sz)
                                    else -> el
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (selected.any { it is BoardElement.Shape || it is BoardElement.TextBlock } || selected.isEmpty()) {
                SectionLabel(stringResource(Res.string.whiteboard_style_align))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        Triple(BoardTextAlign.START, ActionbarIconPack.AlignLeft, Res.string.whiteboard_action_align_left),
                        Triple(BoardTextAlign.CENTER, ActionbarIconPack.AlignCenter, Res.string.whiteboard_action_align_center_h),
                        Triple(BoardTextAlign.END, ActionbarIconPack.AlignRight, Res.string.whiteboard_action_align_right),
                    ).forEach { (align, icon, cd) ->
                        InspectorIconChip(
                            icon = icon,
                            contentDescription = stringResource(cd),
                            selected = activeTextAlign == align,
                            onClick = {
                                state.defaultTextAlign = align
                                state.applyStyleToSelection { el ->
                                    when (el) {
                                        is BoardElement.Shape -> el.copy(textAlign = align)
                                        is BoardElement.TextBlock -> el.copy(textAlign = align)
                                        else -> el
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        SectionLabel("${stringResource(Res.string.whiteboard_style_opacity)} · ${(activeOpacity * 100f).roundToInt()}%")
        Slider(
            value = activeOpacity,
            onValueChange = { v ->
                state.defaultOpacity = v
                state.applyStyleToSelection { el ->
                    when (el) {
                        is BoardElement.Shape -> el.copy(opacity = v)
                        is BoardElement.Connector -> el.copy(opacity = v)
                        is BoardElement.Freehand -> el.copy(opacity = v)
                        is BoardElement.TextBlock -> el.copy(opacity = v)
                        is BoardElement.StickyNote -> el.copy(opacity = v)
                        is BoardElement.Frame -> el.copy(opacity = v)
                        is BoardElement.ImageElement -> el.copy(opacity = v)
                        is BoardElement.NoteCard -> el.copy(opacity = v)
                    }
                }
            },
            valueRange = 0.2f..1f,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.border,
            ),
            modifier = Modifier.height(26.dp),
        )

        if (selected.isNotEmpty()) {
            HorizontalDivider(color = colors.divider)
            SectionLabel(stringResource(Res.string.whiteboard_style_arrange))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                InspectorIconChip(
                    icon = WhiteboardIcons.BringFront,
                    contentDescription = stringResource(Res.string.whiteboard_action_bring_front),
                    selected = false,
                    onClick = { state.reorderSelection(BoardZOrderOp.BRING_TO_FRONT) },
                    modifier = Modifier.weight(1f),
                )
                InspectorIconChip(
                    icon = WhiteboardIcons.SendBack,
                    contentDescription = stringResource(Res.string.whiteboard_action_send_back),
                    selected = false,
                    onClick = { state.reorderSelection(BoardZOrderOp.SEND_TO_BACK) },
                    modifier = Modifier.weight(1f),
                )
                InspectorIconChip(
                    icon = WhiteboardIcons.Duplicate,
                    contentDescription = stringResource(Res.string.whiteboard_action_duplicate),
                    selected = false,
                    onClick = { state.duplicateSelection() },
                    modifier = Modifier.weight(1f),
                )
                val anyLocked = selected.any { it.locked }
                InspectorIconChip(
                    icon = if (anyLocked) WhiteboardIcons.UnlockElement else WhiteboardIcons.LockElement,
                    contentDescription = stringResource(
                        if (anyLocked) Res.string.whiteboard_action_unlock else Res.string.whiteboard_action_lock
                    ),
                    selected = anyLocked,
                    onClick = { state.toggleLockSelection() },
                    modifier = Modifier.weight(1f),
                )
                InspectorIconChip(
                    icon = ActionbarIconPack.Trash,
                    contentDescription = stringResource(Res.string.whiteboard_action_delete),
                    selected = false,
                    tint = colors.error,
                    onClick = { state.deleteSelection() },
                    modifier = Modifier.weight(1f),
                )
            }

            if (selected.size >= 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    val hasGroup = selected.any { it.groupId != null }
                    InspectorIconChip(
                        icon = if (hasGroup) WhiteboardIcons.Ungroup else WhiteboardIcons.Group,
                        contentDescription = stringResource(
                            if (hasGroup) Res.string.whiteboard_action_ungroup else Res.string.whiteboard_action_group
                        ),
                        selected = hasGroup,
                        onClick = { if (hasGroup) state.ungroupSelection() else state.groupSelection() },
                        modifier = Modifier.weight(1f),
                    )
                    InspectorIconChip(
                        icon = WhiteboardIcons.AlignElementsLeft,
                        contentDescription = stringResource(Res.string.whiteboard_action_align_left),
                        selected = false,
                        onClick = { state.alignSelection(BoardAlignOp.LEFT) },
                        modifier = Modifier.weight(1f),
                    )
                    InspectorIconChip(
                        icon = WhiteboardIcons.AlignElementsCenterH,
                        contentDescription = stringResource(Res.string.whiteboard_action_align_center_h),
                        selected = false,
                        onClick = { state.alignSelection(BoardAlignOp.CENTER_H) },
                        modifier = Modifier.weight(1f),
                    )
                    InspectorIconChip(
                        icon = WhiteboardIcons.AlignElementsRight,
                        contentDescription = stringResource(Res.string.whiteboard_action_align_right),
                        selected = false,
                        onClick = { state.alignSelection(BoardAlignOp.RIGHT) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontFamily = NoteeFontFamily(),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = Notee.colors.textMuted,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhiteboardColorSwatchRow(
    activeColor: BoardColor,
    colors: NoteeColors,
    onSelect: (BoardColor) -> Unit,
) {
    val palette = LocalCustomColorPalette.current
    var showPicker by remember { mutableStateOf(false) }
    val selectedCustomHex = (activeColor as? BoardColor.Custom)?.hex?.let(::normalizeHexColor)
    val builtInHexes = remember(colors) {
        INSPECTOR_COLORS.map { colorToHex(WhiteboardPalette.swatchColor(it, colors)) }.toSet()
    }
    val extraHexes = buildList {
        palette.colors.forEach { if (it !in builtInHexes) add(it) }
        if (selectedCustomHex != null && selectedCustomHex !in builtInHexes && selectedCustomHex !in this) {
            add(selectedCustomHex)
        }
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        INSPECTOR_COLORS.forEach { c ->
            ColorDot(
                color = WhiteboardPalette.swatchColor(c, colors),
                selected = activeColor == c,
                onClick = { onSelect(c) },
            )
        }
        extraHexes.forEach { hex ->
            val swatch = parseHexColor(hex) ?: return@forEach
            val argb = hexToArgb(hex) ?: return@forEach
            val isLit = selectedCustomHex == hex
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(
                        width = if (isLit) 2.dp else 0.75.dp,
                        color = if (isLit) colors.accent else swatchBorderColor(argb),
                        shape = CircleShape,
                    )
                    .pointerHoverIcon(PointerIcon.Hand)
                    .pointerInput(hex) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                    event.changes.forEach { it.consume() }
                                    palette.removeColor(hex)
                                }
                            }
                        }
                    }
                    .semantics { contentDescription = hex }
                    .clickable(role = Role.Button) { onSelect(BoardColor.Custom(hex)) },
            )
        }
        Box {
            NoteeAddColorDot(
                size = 22.dp,
                onClick = { showPicker = !showPicker },
            )
            if (showPicker) {
                NoteeColorPickerPopup(onDismiss = { showPicker = false }) {
                    NoteeCustomColorPickerCard(
                        initialHex = selectedCustomHex,
                        savedColors = palette.colors,
                        onSelectSaved = { hex ->
                            showPicker = false
                            onSelect(BoardColor.Custom(hex))
                        },
                        onRemoveSaved = palette.removeColor,
                        onConfirm = { hex ->
                            val saved = palette.addColor(hex) ?: hex
                            showPicker = false
                            onSelect(BoardColor.Custom(saved))
                        },
                        onCancel = { showPicker = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorDot(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val colorLabel = stringResource(Res.string.whiteboard_color_name)
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (color == Color.Transparent) colors.insetBg else color)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = CircleShape,
            )
            .semantics { contentDescription = colorLabel }
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
    )
}

@Composable
private fun InspectorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.16f) else colors.controlRestBg)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = RoundedCornerShape(7.dp),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = NoteeFontFamily(),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.accent else colors.text,
            maxLines = 1,
        )
    }
}

@Composable
private fun InspectorIconChip(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    tint: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.16f) else colors.controlRestBg)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = RoundedCornerShape(7.dp),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: if (selected) colors.accent else colors.icon,
            modifier = Modifier.size(15.dp),
        )
    }
}
