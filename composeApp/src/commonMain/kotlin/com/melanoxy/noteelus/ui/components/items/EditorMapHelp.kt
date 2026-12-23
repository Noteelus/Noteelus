package com.melanoxy.noteelus.ui.components.items

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.notee.NoteeEditorMapAction
import com.melanoxy.noteelus.core.notee.NoteeEditorMapTarget
import com.melanoxy.noteelus.core.notee.NoteeShownText
import com.melanoxy.noteelus.core.notee.noteeEditorMapApply
import com.melanoxy.noteelus.core.notee.noteeEditorMapEnter
import com.melanoxy.noteelus.core.notee.noteeEditorMapTab
import com.melanoxy.noteelus.core.notee.noteeEditorMapTargetAt
import com.melanoxy.noteelus.core.notee.noteeEditorMapsOf
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.RowInsertBottom
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.RowInsertTop
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.World
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.editor_map_add_step
import com.melanoxy.noteelus.core.resources.editor_map_delete
import com.melanoxy.noteelus.core.resources.editor_map_field_coords
import com.melanoxy.noteelus.core.resources.editor_map_field_country
import com.melanoxy.noteelus.core.resources.editor_map_field_date
import com.melanoxy.noteelus.core.resources.editor_map_field_mode
import com.melanoxy.noteelus.core.resources.editor_map_insert_field
import com.melanoxy.noteelus.core.resources.editor_map_step_delete
import com.melanoxy.noteelus.core.resources.editor_map_step_insert_above
import com.melanoxy.noteelus.core.resources.editor_map_step_insert_below
import com.melanoxy.noteelus.core.resources.editor_map_step_move_down
import com.melanoxy.noteelus.core.resources.editor_map_step_move_up
import com.melanoxy.noteelus.core.resources.editor_map_step_section
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Immutable
internal data class EditorMapMenuLabels(
    val stepSection: String,
    val insertAbove: String,
    val insertBelow: String,
    val moveUp: String,
    val moveDown: String,
    val deleteStep: String,
    val insertField: String,
    val fieldDate: String,
    val fieldMode: String,
    val fieldCoords: String,
    val fieldCountry: String,
    val addStep: String,
    val deleteMap: String,
)

@Composable
internal fun EditorMapMenuLabelsHost(help: EditorMapHelp) {
    val labels = EditorMapMenuLabels(
        stepSection = stringResource(Res.string.editor_map_step_section),
        insertAbove = stringResource(Res.string.editor_map_step_insert_above),
        insertBelow = stringResource(Res.string.editor_map_step_insert_below),
        moveUp = stringResource(Res.string.editor_map_step_move_up),
        moveDown = stringResource(Res.string.editor_map_step_move_down),
        deleteStep = stringResource(Res.string.editor_map_step_delete),
        insertField = stringResource(Res.string.editor_map_insert_field),
        fieldDate = stringResource(Res.string.editor_map_field_date),
        fieldMode = stringResource(Res.string.editor_map_field_mode),
        fieldCoords = stringResource(Res.string.editor_map_field_coords),
        fieldCountry = stringResource(Res.string.editor_map_field_country),
        addStep = stringResource(Res.string.editor_map_add_step),
        deleteMap = stringResource(Res.string.editor_map_delete),
    )
    help.updateMenuLabels(labels)
}

internal data class EditorMapPlusLayout(
    val blockStart: Int,
    val blockText: String,
    val pos: Offset,
)

private data class EditorMapPointerTarget(
    val offset: Int,
    val target: NoteeEditorMapTarget,
)

// Holds the raw editor's ```map block assistance state: smart Enter/Tab indentation,
// right-click contextual step menu, and a quiet '+ Ajouter une étape' pill below the hovered block.
@Stable
internal class EditorMapHelp {
    private var hoveredBlockStart by mutableStateOf<Int?>(null)
    private var lastHoveredBlockStart: Int? = null
    private var plusLit by mutableStateOf(false)
    private var activeCaretBlockStart by mutableStateOf<Int?>(null)
    var isPlusMounted by mutableStateOf(false)
        private set

    var text: String = ""
        private set
    var selection: TextRange = TextRange.Zero
        private set
    var shown: NoteeShownText? = null
        private set
    var isTouch: Boolean = false
        private set
    var isFocused: Boolean = false
        private set
    var layoutProvider: () -> TextLayoutResult? = { null }
        private set
    var newestValue: () -> TextFieldValue = { TextFieldValue() }
        private set
    var onStep: (((TextFieldValue) -> TextFieldValue) -> Unit) = {}
        private set
    var menuLabels: EditorMapMenuLabels? = null
        private set

    private var rightClickTarget: EditorMapPointerTarget? = null
    private val takenKeys = mutableSetOf<Key>()

    val activePlusBlockStart: Int?
        get() = if (isTouch) activeCaretBlockStart
        else hoveredBlockStart ?: activeCaretBlockStart ?: if (plusLit) lastHoveredBlockStart else null

    val isPlusShown: Boolean
        get() = activePlusBlockStart != null

    fun updateMenuLabels(labels: EditorMapMenuLabels) {
        this.menuLabels = labels
    }

    fun update(
        value: TextFieldValue,
        shown: NoteeShownText?,
        isTouch: Boolean,
        isFocused: Boolean,
        layoutProvider: () -> TextLayoutResult?,
        newestValue: () -> TextFieldValue,
        onStep: ((TextFieldValue) -> TextFieldValue) -> Unit,
    ) {
        this.text = value.text
        this.selection = value.selection
        this.shown = shown
        this.isTouch = isTouch
        this.isFocused = isFocused
        this.layoutProvider = layoutProvider
        this.newestValue = newestValue
        this.onStep = onStep

        activeCaretBlockStart = if (isFocused && value.selection.collapsed && "```" in value.text) {
            noteeEditorMapTargetAt(value.text, value.selection.start)?.blockStart
        } else {
            null
        }
        if (isPlusShown) isPlusMounted = true
    }

    fun onPlusLitChange(lit: Boolean) {
        plusLit = lit
    }

    fun onPlusFadedOut() {
        if (!isPlusShown) isPlusMounted = false
    }

    fun onKey(
        event: KeyEvent,
        value: TextFieldValue,
        isSuggestionOpen: Boolean,
        onStep: ((TextFieldValue) -> TextFieldValue) -> Unit,
    ): Boolean {
        if (isSuggestionOpen) return false
        if (event.type == KeyEventType.KeyUp) return takenKeys.remove(event.key)
        if (event.type != KeyEventType.KeyDown) return false
        if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return false
        if (!value.selection.collapsed || "```" !in value.text) return false

        val caret = value.selection.start
        val change = when (event.key) {
            Key.Enter, Key.NumPadEnter -> if (event.isShiftPressed) null else noteeEditorMapEnter(value.text, caret)
            Key.Tab -> noteeEditorMapTab(value.text, caret, backward = event.isShiftPressed)
            else -> null
        } ?: return false

        takenKeys += event.key
        onStep { current ->
            val applied = when (event.key) {
                Key.Enter, Key.NumPadEnter -> noteeEditorMapEnter(current.text, current.selection.start)
                Key.Tab -> noteeEditorMapTab(current.text, current.selection.start, backward = event.isShiftPressed)
                else -> change
            } ?: return@onStep current
            current.copy(text = applied.text, selection = TextRange(applied.caret), composition = null)
        }
        return true
    }

    // Soft-keyboard Enter typed as '\n' into the field
    fun onTypedLineEnd(
        old: TextFieldValue,
        new: TextFieldValue,
        isSuggestionOpen: Boolean,
        onStep: ((TextFieldValue) -> TextFieldValue) -> Unit,
    ): Boolean {
        if (isSuggestionOpen || !old.selection.collapsed || !new.selection.collapsed) return false
        if ("```" !in old.text) return false
        val at = old.selection.start
        if (new.text.length != old.text.length + 1 || new.selection.start != at + 1 || new.text[at] != '\n') return false
        if (new.text.substring(0, at) != old.text.substring(0, at) || new.text.substring(at + 1) != old.text.substring(at)) return false
        val change = noteeEditorMapEnter(old.text, at) ?: return false
        onStep { current ->
            val applied = noteeEditorMapEnter(current.text, current.selection.start) ?: change
            current.copy(text = applied.text, selection = TextRange(applied.caret), composition = null)
        }
        return true
    }

    fun onHover(position: Offset) {
        if ("```" !in text) {
            hoveredBlockStart = null
            return
        }
        val layout = layoutProvider()
        if (layout == null) {
            hoveredBlockStart = null
            return
        }
        val offset = noteOffsetAt(layout, position)
        val target = noteeEditorMapTargetAt(text, offset)
        if (target != null) {
            hoveredBlockStart = target.blockStart
            lastHoveredBlockStart = target.blockStart
            isPlusMounted = true
            return
        }
        // Keep '+' visible while pointer moves just below the map block
        val keepBelow = noteeEditorMapsOf(text).firstOrNull { block ->
            val endShown = toShown(block.end, layout)
            val bottom = layout.getLineBottom(layout.getLineForOffset(endShown))
            position.y in (bottom - 2f)..(bottom + 34f)
        }
        if (keepBelow != null) {
            hoveredBlockStart = keepBelow.start
            lastHoveredBlockStart = keepBelow.start
            isPlusMounted = true
        } else {
            hoveredBlockStart = null
        }
    }

    fun onHoverExit() {
        hoveredBlockStart = null
    }

    fun onSecondaryPress(position: Offset) {
        val layout = layoutProvider() ?: run {
            rightClickTarget = null
            return
        }
        val offset = noteOffsetAt(layout, position)
        val target = noteeEditorMapTargetAt(text, offset)
        rightClickTarget = target?.let { EditorMapPointerTarget(offset, it) }
    }

    fun contextMenuEntries(): List<NoteeMenuEntry> {
        val labels = menuLabels ?: return emptyList()
        val picked = rightClickTarget?.takeIf { it.target.blockText in text }
            ?: (if (selection.collapsed) noteeEditorMapTargetAt(text, selection.start)?.let { EditorMapPointerTarget(selection.start, it) } else null)
            ?: return emptyList()
        val target = picked.target
        val offset = picked.offset
        val expectedBlock = target.blockText

        fun run(action: NoteeEditorMapAction) {
            executeAction(offset, expectedBlock, action)
        }

        val stepEntries = buildList<NoteeMenuEntry> {
            add(
                NoteeMenuEntry.Action(
                    label = labels.addStep,
                    icon = ToolbarIconPack.Plus,
                    onClick = { run(NoteeEditorMapAction.AddStep) },
                ),
            )
            if (target.stepIndex >= 0) {
                add(
                    NoteeMenuEntry.Action(
                        label = labels.insertAbove,
                        icon = ActionbarIconPack.RowInsertTop,
                        onClick = { run(NoteeEditorMapAction.InsertStep(below = false)) },
                    ),
                )
                add(
                    NoteeMenuEntry.Action(
                        label = labels.insertBelow,
                        icon = ActionbarIconPack.RowInsertBottom,
                        onClick = { run(NoteeEditorMapAction.InsertStep(below = true)) },
                    ),
                )
                add(NoteeMenuEntry.Divider)
                add(
                    NoteeMenuEntry.Action(
                        label = labels.moveUp,
                        icon = ActionbarIconPack.ArrowMoveUp,
                        isEnabled = target.allows(NoteeEditorMapAction.MoveStep(down = false)),
                        onClick = { run(NoteeEditorMapAction.MoveStep(down = false)) },
                    ),
                )
                add(
                    NoteeMenuEntry.Action(
                        label = labels.moveDown,
                        icon = ActionbarIconPack.ArrowMoveDown,
                        isEnabled = target.allows(NoteeEditorMapAction.MoveStep(down = true)),
                        onClick = { run(NoteeEditorMapAction.MoveStep(down = true)) },
                    ),
                )
                add(NoteeMenuEntry.Divider)
                add(
                    NoteeMenuEntry.Action(
                        label = labels.deleteStep,
                        icon = ActionbarIconPack.Trash,
                        isDestructive = true,
                        onClick = { run(NoteeEditorMapAction.DeleteStep) },
                    ),
                )
            }
        }

        val entries = mutableListOf<NoteeMenuEntry>()
        entries += NoteeMenuEntry.SubMenu(
            label = labels.stepSection,
            icon = ActionbarIconPack.RowInsertBottom,
            entries = stepEntries,
        )
        if (target.stepIndex >= 0) {
            entries += NoteeMenuEntry.SubMenu(
                label = labels.insertField,
                icon = ToolbarIconPack.World,
                entries = listOf(
                    NoteeMenuEntry.Action(labels.fieldDate, onClick = { run(NoteeEditorMapAction.InsertField("date")) }),
                    NoteeMenuEntry.Action(labels.fieldMode, onClick = { run(NoteeEditorMapAction.InsertField("mode")) }),
                    NoteeMenuEntry.Action(labels.fieldCoords, onClick = { run(NoteeEditorMapAction.InsertField("coords")) }),
                    NoteeMenuEntry.Action(labels.fieldCountry, onClick = { run(NoteeEditorMapAction.InsertField("pays")) }),
                ),
            )
        }
        entries += NoteeMenuEntry.Divider
        entries += NoteeMenuEntry.Action(
            label = labels.deleteMap,
            icon = ActionbarIconPack.Trash,
            isDestructive = true,
            onClick = { run(NoteeEditorMapAction.DeleteMap) },
        )
        return entries
    }

    fun executeAction(offset: Int, expectedBlockText: String, action: NoteeEditorMapAction) {
        onStep { current ->
            val target = noteeEditorMapTargetAt(current.text, offset.coerceIn(0, current.text.length))
                ?: return@onStep current
            if (target.blockText != expectedBlockText) return@onStep current
            val applied = noteeEditorMapApply(current.text, offset.coerceIn(0, current.text.length), action)
                ?: return@onStep current
            current.copy(text = applied.text, selection = TextRange(applied.caret), composition = null)
        }
    }

    fun plusLayout(gapPx: Float): EditorMapPlusLayout? {
        val blockStart = activePlusBlockStart ?: return null
        val layout = layoutProvider() ?: return null
        val block = noteeEditorMapsOf(text).firstOrNull { it.start == blockStart } ?: return null
        val endShown = toShown(block.end, layout)
        val endLine = layout.getLineForOffset(endShown)
        val y = layout.getLineBottom(endLine) + gapPx
        return EditorMapPlusLayout(
            blockStart = block.start,
            blockText = block.text,
            pos = Offset(0f, y),
        )
    }

    private fun noteOffsetAt(layout: TextLayoutResult, position: Offset): Int {
        val shownOffset = layout.getOffsetForPosition(position)
        val currentShown = shown
        return if (currentShown != null && currentShown.text == layout.layoutInput.text.text) {
            currentShown.toNote(shownOffset).coerceIn(0, text.length)
        } else {
            shownOffset.coerceIn(0, text.length)
        }
    }

    private fun toShown(noteOffset: Int, layout: TextLayoutResult): Int {
        val currentShown = shown
        val max = layout.layoutInput.text.length
        return if (currentShown != null && currentShown.text == layout.layoutInput.text.text) {
            currentShown.toShown(noteOffset.coerceIn(0, currentShown.noteLength)).coerceIn(0, max)
        } else {
            noteOffset.coerceIn(0, max)
        }
    }
}

internal fun Modifier.editorMapHelpPointer(help: EditorMapHelp): Modifier = pointerInput(help) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val first = event.changes.firstOrNull() ?: continue
            if (first.type == PointerType.Mouse) {
                when (event.type) {
                    PointerEventType.Move, PointerEventType.Enter -> help.onHover(first.position)
                    PointerEventType.Exit -> help.onHoverExit()
                    PointerEventType.Press -> if (event.buttons.isSecondaryPressed) help.onSecondaryPress(first.position)
                }
            }
        }
    }
}

private val EditorMapPlusShape = RoundedCornerShape(99.dp)

@Composable
internal fun EditorMapPlusOverlay(
    help: EditorMapHelp,
    linePadding: Dp,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { 4.dp.toPx() }
    val linePaddingPx = with(density) { linePadding.toPx() }

    val layoutReady = help.layoutProvider() != null
    val current = help.plusLayout(gapPx)
    var lastLayout by remember { mutableStateOf<EditorMapPlusLayout?>(null) }
    if (current != null) lastLayout = current

    val isVisible = current != null || (help.isPlusShown && !layoutReady && lastLayout != null)
    val alpha by animateFloatAsState(if (isVisible) 1f else 0f)
    if (!isVisible && alpha == 0f) {
        LaunchedEffect(Unit) { help.onPlusFadedOut() }
        return
    }
    val drawn = current ?: lastLayout ?: return

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var hovered by remember { mutableStateOf(false) }
    val onLit = rememberUpdatedState { lit: Boolean -> help.onPlusLitChange(lit) }
    DisposableEffect(Unit) { onDispose { onLit.value(false) } }

    val active = hovered || pressed
    val borderCol by animateColorAsState(if (active) Notee.colors.accent else Notee.colors.border)
    val labelCol by animateColorAsState(if (active) Notee.colors.accent else Notee.colors.textMuted)
    val label = stringResource(Res.string.editor_map_add_step)

    Row(
        modifier = Modifier
            .offset { IntOffset((linePaddingPx + drawn.pos.x).roundToInt(), drawn.pos.y.roundToInt()) }
            .alpha(alpha)
            .clip(EditorMapPlusShape)
            .background(Notee.colors.cardBg)
            .border(0.75.dp, borderCol, EditorMapPlusShape)
            .focusProperties { canFocus = false }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move -> {
                                hovered = true
                                onLit.value(true)
                            }
                            PointerEventType.Exit -> {
                                hovered = false
                                onLit.value(false)
                            }
                        }
                    }
                }
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                help.executeAction(
                    offset = drawn.blockStart,
                    expectedBlockText = drawn.blockText,
                    action = NoteeEditorMapAction.AddStep,
                )
            }
            .semantics { contentDescription = label }
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = ToolbarIconPack.Plus,
            contentDescription = null,
            tint = Notee.colors.accent,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = labelCol),
        )
    }
}
