package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.notee.NoteeEditorTableAction
import com.melanoxy.noteelus.notee.NoteeEditorTableTarget
import com.melanoxy.noteelus.notee.NoteeShownText
import com.melanoxy.noteelus.notee.NoteeWideTable
import com.melanoxy.noteelus.notee.noteeEditorTableApply
import com.melanoxy.noteelus.notee.noteeEditorTableEnter
import com.melanoxy.noteelus.notee.noteeEditorTableTab
import com.melanoxy.noteelus.notee.noteeEditorTableTargetAt
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import kotlinx.coroutines.withTimeoutOrNull

internal data class EditorTablePointerTarget(
    val offset: Int,
    val target: NoteeEditorTableTarget,
)

internal data class EditorTableTouchMenu(
    val offset: Int,
    val tableText: String,
    val at: Offset,
    val target: NoteeEditorTableTarget,
)

internal data class EditorTablePlusLayout(
    val tableStart: Int,
    val tableEnd: Int,
    val tableText: String,
    val headerLastColOffset: Int,
    val columnPos: Offset?,
    val rowPos: Offset?,
    val sizePx: Float,
)

// Holds the editor's table assistance state per buffer: Tab/Enter keys, desktop right-click menu
// entries, touch long-press menu, and quiet edge '+' marks without affecting idle typing cost
@Stable
internal class EditorTableHelp {

    private var hoveredFieldTableStart by mutableStateOf<Int?>(null)
    private var lastHoveredTableStart: Int? = null
    private var colPlusLit by mutableStateOf(false)
    private var rowPlusLit by mutableStateOf(false)
    // Which of the two marks the pointer asks for, not both at once (the owner, 14 November): the one
    // for a column over the table's last column or past its right edge, the one for a row over its
    // last line or under it. Kept while the pointer goes from the table to the mark
    private var hoverAsksColumn by mutableStateOf(false)
    private var hoverAsksRow by mutableStateOf(false)
    private var activeTouchTableStart by mutableStateOf<Int?>(null)
    var touchMenu by mutableStateOf<EditorTableTouchMenu?>(null)
    var isPlusMounted by mutableStateOf(false)
        private set
    var isTouchMenuMounted by mutableStateOf(false)
        private set

    var text: String = ""
        private set
    var selection: TextRange = TextRange.Zero
        private set
    var shown: NoteeShownText? = null
        private set
    var wideTables: List<NoteeWideTable> = emptyList()
        private set
    var textWidth: Int = 0
        private set
    var isTouch: Boolean = false
        private set
    var isFocused: Boolean = false
        private set
    var layoutProvider: () -> TextLayoutResult? = { null }
        private set
    var newestValue: () -> TextFieldValue = { TextFieldValue() }
        private set
    var onMove: (TextFieldValue) -> Unit = {}
        private set
    var onStep: (((TextFieldValue) -> TextFieldValue) -> Unit) = {}
        private set
    var menuLabels: EditorTableMenuLabels? = null
        private set

    private var rightClickTarget: EditorTablePointerTarget? = null
    private val takenKeys = mutableSetOf<Key>()
    private var pendingTypedCode: Int? = null
    private var suppressLongPressWordSelection: Boolean = false

    val activePlusTableStart: Int?
        get() = if (isTouch) activeTouchTableStart
        else hoveredFieldTableStart ?: if (colPlusLit || rowPlusLit) lastHoveredTableStart else null

    val isPlusShown: Boolean
        get() = activePlusTableStart != null

    fun updateMenuLabels(labels: EditorTableMenuLabels) {
        this.menuLabels = labels
    }

    fun update(
        value: TextFieldValue,
        shown: NoteeShownText?,
        wideTables: List<NoteeWideTable>,
        textWidth: Int,
        isTouch: Boolean,
        isFocused: Boolean,
        layoutProvider: () -> TextLayoutResult?,
        newestValue: () -> TextFieldValue,
        onMove: (TextFieldValue) -> Unit,
        onStep: ((TextFieldValue) -> TextFieldValue) -> Unit,
    ) {
        this.text = value.text
        this.selection = value.selection
        this.shown = shown
        this.wideTables = wideTables
        this.textWidth = textWidth
        this.isTouch = isTouch
        this.isFocused = isFocused
        this.layoutProvider = layoutProvider
        this.newestValue = newestValue
        this.onMove = onMove
        this.onStep = onStep

        val nextTouchStart = if (isTouch && isFocused && value.selection.collapsed) {
            noteeEditorTableTargetAt(value.text, value.selection.start)?.tableStart
        } else {
            null
        }
        activeTouchTableStart = nextTouchStart
        if (isPlusShown) isPlusMounted = true
    }

    fun onPlusLitChange(isColumn: Boolean, lit: Boolean) {
        if (isColumn) colPlusLit = lit else rowPlusLit = lit
        if (lit && lastHoveredTableStart != null) isPlusMounted = true
    }

    fun onPlusFadedOut() {
        if (!isPlusShown) isPlusMounted = false
    }

    fun onHoverPosition(position: Offset) {
        if (isTouch) {
            hoveredFieldTableStart = null
            return
        }
        // The line under a table holds its « + » for a row: the pointer there is still over the table
        val hit = resolveAtPosition(position, rightSlopPx = 28f)?.target?.tableStart
            ?: layoutProvider()?.takeIf { it.lineCount > 0 }?.let { layout ->
                val line = layout.getLineForVerticalPosition(position.y)
                if (line == 0) null else resolveAtPosition(Offset(position.x, layout.getLineTop(line) - 1f), rightSlopPx = 28f)?.target?.tableStart
            }
        hoveredFieldTableStart = hit
        if (hit != null) {
            lastHoveredTableStart = hit
            isPlusMounted = true
            val (column, row) = marksAskedAt(position, hit)
            hoverAsksColumn = column
            hoverAsksRow = row
        }
    }

    private fun marksAskedAt(position: Offset, tableStart: Int): Pair<Boolean, Boolean> {
        val layout = layoutProvider() ?: return false to false
        val target = noteeEditorTableTargetAt(text, tableStart) ?: return false to false
        val maxShown = layout.layoutInput.text.length
        fun toShown(offset: Int): Int = (shown?.toShown(offset) ?: offset).coerceIn(0, maxShown)
        // The pipe that opens the header's last column
        val headerEnd = lineEndInText(text, target.tableStart)
        val lastPipe = text.lastIndexOf('|', (headerEnd - 2).coerceAtLeast(target.tableStart))
        val lastColumnLeft = if (lastPipe >= target.tableStart) layout.getHorizontalPosition(toShown(lastPipe), true) else 0f
        val lastChar = (target.end - 1).coerceAtLeast(target.tableStart)
        val lastLine = layout.getLineForOffset(toShown(lineStartInText(text, lastChar)))
        return (position.x >= lastColumnLeft) to (layout.getLineForVerticalPosition(position.y) >= lastLine)
    }

    fun onHoverExit() {
        hoveredFieldTableStart = null
    }

    fun onKey(
        event: KeyEvent,
        value: TextFieldValue,
        isSuggestionOpen: Boolean,
        onMove: (TextFieldValue) -> Unit,
        onStep: ((TextFieldValue) -> TextFieldValue) -> Unit,
    ): Boolean {
        // Desktop windows send a KeyTyped event after KeyPressed for Tab and Enter; eat it too
        // when we already handled the press so neither '\t' nor '\n' slips into the field.
        if (event.type == KeyEventType.Unknown) {
            val expected = pendingTypedCode ?: return false
            val code = event.utf16CodePoint
            if (code == expected || (expected == '\n'.code && code == '\r'.code)) {
                pendingTypedCode = null
                return true
            }
            return false
        }
        val key = event.key
        val isTab = key == Key.Tab
        val isEnter = key == Key.Enter || key == Key.NumPadEnter
        if (event.type == KeyEventType.KeyDown) pendingTypedCode = null
        if (!isTab && !isEnter) return false

        if (event.type == KeyEventType.KeyUp) {
            if (takenKeys.remove(key)) {
                pendingTypedCode = null
                return true
            }
            return false
        }
        if (event.type != KeyEventType.KeyDown) return false
        if (isSuggestionOpen || !value.selection.collapsed || value.composition != null) return false
        if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return false
        if (isEnter && event.isShiftPressed) return false

        return if (isTab) {
            val backward = event.isShiftPressed
            val change = noteeEditorTableTab(value.text, value.selection.start, backward = backward) ?: return false
            if (change.text == value.text) {
                onMove(value.copy(selection = TextRange(change.caret), composition = null))
            } else {
                onStep { current ->
                    if (!current.selection.collapsed || current.composition != null) current
                    else {
                        val stepChange = noteeEditorTableTab(current.text, current.selection.start, backward = backward)
                        if (stepChange == null) current
                        else current.copy(text = stepChange.text, selection = TextRange(stepChange.caret), composition = null)
                    }
                }
            }
            takenKeys += key
            pendingTypedCode = '\t'.code
            true
        } else {
            noteeEditorTableEnter(value.text, value.selection.start) ?: return false
            enterStep(onStep)
            takenKeys += key
            pendingTypedCode = '\n'.code
            true
        }
    }

    // Enter in a table, as one step of Annuler: a row under the caret's, or the table left from an
    // empty last row. Read against the newest value, as the Tab's step is
    private fun enterStep(onStep: ((TextFieldValue) -> TextFieldValue) -> Unit) = onStep { current ->
        if (!current.selection.collapsed || current.composition != null) current
        else {
            val stepChange = noteeEditorTableEnter(current.text, current.selection.start)
            if (stepChange == null) current
            else current.copy(text = stepChange.text, selection = TextRange(stepChange.caret), composition = null)
        }
    }

    // A soft keyboard sends Enter as a line end typed at the caret, no key event: in a table it does
    // what the key does, and the line end is never written. True when the typed change is taken
    // (the caller drops it). A key outside a table costs a test of the lengths and of the one
    // character, and a typed line end outside one costs the test of its line
    fun onTypedLineEnd(
        old: TextFieldValue,
        new: TextFieldValue,
        isSuggestionOpen: Boolean,
        onStep: ((TextFieldValue) -> TextFieldValue) -> Unit,
    ): Boolean {
        if (new.text.length != old.text.length + 1 || !old.selection.collapsed) return false
        val at = old.selection.start
        if (new.selection != TextRange(at + 1) || new.text[at] != '\n') return false
        if (isSuggestionOpen || old.composition != null || new.composition != null) return false
        noteeEditorTableEnter(old.text, at) ?: return false
        if (new.text != old.text.substring(0, at) + "\n" + old.text.substring(at)) return false
        enterStep(onStep)
        return true
    }

    fun recordSecondaryPress(position: Offset) {
        rightClickTarget = resolveAtPosition(position, rightSlopPx = 4f)
    }

    fun clearSecondaryPress() {
        rightClickTarget = null
    }

    fun contextMenuEntries(): List<NoteeMenuEntry> {
        val snapshot = rightClickTarget ?: return emptyList()
        val labels = menuLabels ?: return emptyList()
        val live = noteeEditorTableTargetAt(newestValue().text, snapshot.offset) ?: return emptyList()
        if (live.tableText != snapshot.target.tableText) return emptyList()
        return editorTableMenuEntries(live, labels) { action ->
            executeAction(snapshot.offset, live.tableText, action)
        }
    }

    fun touchMenuEntries(menu: EditorTableTouchMenu): List<NoteeMenuEntry> {
        val labels = menuLabels ?: return emptyList()
        val live = noteeEditorTableTargetAt(newestValue().text, menu.offset)
        val effective = if (live != null && live.tableText == menu.tableText) live else menu.target
        return editorTableMenuEntries(effective, labels) { action ->
            executeAction(menu.offset, menu.tableText, action)
        }
    }

    fun executeAction(offset: Int, expectedTableText: String, action: NoteeEditorTableAction) {
        onStep { current ->
            val currentTarget = noteeEditorTableTargetAt(current.text, offset) ?: return@onStep current
            if (currentTarget.tableText != expectedTableText) return@onStep current
            val applied = noteeEditorTableApply(current.text, offset, action, current.selection.start)
                ?: return@onStep current
            current.copy(text = applied.text, selection = TextRange(applied.caret), composition = null)
        }
    }

    fun suppressesSelection(old: TextFieldValue, new: TextFieldValue): Boolean =
        suppressLongPressWordSelection && new.text == old.text && !new.selection.collapsed

    internal fun onTouchLongPressAt(position: Offset): Boolean {
        val hit = resolveAtPosition(position, rightSlopPx = 8f) ?: return false
        val currentText = newestValue().text
        val live = noteeEditorTableTargetAt(currentText, hit.offset) ?: return false
        if (live.tableText != hit.target.tableText) return false
        suppressLongPressWordSelection = true
        isTouchMenuMounted = true
        touchMenu = EditorTableTouchMenu(hit.offset, live.tableText, position, live)
        return true
    }

    internal fun touchHitAt(position: Offset): EditorTablePointerTarget? =
        resolveAtPosition(position, rightSlopPx = 8f)

    internal fun beginTouchGesture() {
        suppressLongPressWordSelection = false
    }

    // The caret goes to the line pressed when the field had no focus: the long press focuses it,
    // and the field then shows its caret, which stayed where it was (the note's start, the view
    // sent to the top under the menu)
    internal fun ensureTouchSelectionCollapsed(fallbackOffset: Int) {
        suppressLongPressWordSelection = true
        val current = newestValue()
        if (!current.selection.collapsed || !isFocused) {
            onMove(current.copy(selection = TextRange(fallbackOffset.coerceIn(0, current.text.length)), composition = null))
        }
    }

    internal fun endLongPressSuppression() {
        suppressLongPressWordSelection = false
    }

    fun plusLayout(gapPx: Float, sizePx: Float): EditorTablePlusLayout? {
        val start = activePlusTableStart ?: return null
        if (textWidth <= 0) return null
        val layout = layoutProvider() ?: return null
        val target = noteeEditorTableTargetAt(text, start) ?: return null
        if (wideTables.any { it.start == target.tableStart }) return null

        val maxShown = layout.layoutInput.text.length
        fun toShown(offset: Int): Int = (shown?.toShown(offset) ?: offset).coerceIn(0, maxShown)

        val headerEndNote = lineEndInText(text, target.tableStart)
        val headerLine = layout.getLineForOffset(toShown(target.tableStart))
        val headerEndLine = layout.getLineForOffset(toShown(headerEndNote))
        val headerRight = layout.getLineRight(headerLine)
        val colFits = headerLine == headerEndLine && headerRight + gapPx + sizePx <= textWidth

        val lastChar = (target.end - 1).coerceAtLeast(target.tableStart)
        val lastLineStart = lineStartInText(text, lastChar)
        val lastLineEnd = lineEndInText(text, lastChar)
        val lastLine = layout.getLineForOffset(toShown(lastLineStart))
        val lastEndLine = layout.getLineForOffset(toShown(lastLineEnd))
        val lastRight = layout.getLineRight(lastLine)
        val rowFits = lastLine == lastEndLine && lastRight + gapPx + sizePx <= textWidth

        // A finger hovers nothing: the table its caret is in shows both
        val columnPos = if (colFits && (isTouch || colPlusLit || hoverAsksColumn)) {
            Offset(
                x = headerRight + gapPx,
                y = (layout.getLineTop(headerLine) + layout.getLineBottom(headerLine) - sizePx) / 2f,
            )
        } else {
            null
        }
        // The « + » for a row sits under the table, in the middle of its width, where the next row will
        // be, and not beside the one for a column, which it was mistaken for (the owner, 14 November): on
        // the empty line under the table, or past the note's end. Text right under the table leaves no room
        val underLine = lastLine + 1
        val isRoomUnder = lastLine == lastEndLine &&
            (underLine >= layout.lineCount || layout.getLineEnd(underLine, visibleEnd = true) <= layout.getLineStart(underLine))
        val rowPos = if (isRoomUnder && (isTouch || rowPlusLit || hoverAsksRow)) {
            val lineHeight = layout.getLineBottom(lastLine) - layout.getLineTop(lastLine)
            Offset(
                x = (layout.getLineLeft(lastLine) + lastRight - sizePx) / 2f,
                y = layout.getLineBottom(lastLine) + (lineHeight - sizePx) / 2f,
            )
        } else {
            null
        }
        if (columnPos == null && rowPos == null) return null

        return EditorTablePlusLayout(
            tableStart = target.tableStart,
            tableEnd = target.end,
            tableText = target.tableText,
            headerLastColOffset = (headerEndNote - 1).coerceAtLeast(target.tableStart),
            columnPos = columnPos,
            rowPos = rowPos,
            sizePx = sizePx,
        )
    }

    private fun resolveAtPosition(position: Offset, rightSlopPx: Float): EditorTablePointerTarget? {
        val layout = layoutProvider() ?: return null
        if (layout.lineCount == 0 || text.isEmpty()) return null
        val line = layout.getLineForVerticalPosition(position.y)
        if (position.y < layout.getLineTop(line) || position.y > layout.getLineBottom(line)) return null
        val left = layout.getLineLeft(line)
        val right = layout.getLineRight(line)
        if (right <= left || position.x < left - 4f || position.x > right + rightSlopPx) return null
        val shownOffset = layout.getOffsetForPosition(position)
        val noteOffset = (shown?.toNote(shownOffset) ?: shownOffset).coerceIn(0, text.length)
        val target = noteeEditorTableTargetAt(text, noteOffset) ?: return null
        return EditorTablePointerTarget(noteOffset, target)
    }
}

// Observes pointer hover, secondary clicks, and touch long-presses on table lines without
// consuming normal taps, drags, mouse selections, or double-taps
internal fun Modifier.editorTableHelpPointer(help: EditorTableHelp): Modifier = this
    .pointerInput(help) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull()
                when (event.type) {
                    PointerEventType.Enter, PointerEventType.Move -> {
                        if (change != null && change.type != PointerType.Touch) {
                            help.onHoverPosition(change.position)
                        }
                    }
                    PointerEventType.Exit -> help.onHoverExit()
                    PointerEventType.Press -> {
                        if (change != null && change.type != PointerType.Touch) {
                            if (event.buttons.isSecondaryPressed) help.recordSecondaryPress(change.position)
                            else help.clearSecondaryPress()
                        }
                    }
                }
            }
        }
    }
    .pointerInput(help) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            help.beginTouchGesture()
            if (down.type != PointerType.Touch) return@awaitEachGesture
            val hit = help.touchHitAt(down.position) ?: return@awaitEachGesture
            val hadSelectionAtDown = !help.newestValue().selection.collapsed
            val held = staysDownAndStill(down)
            if (!held) return@awaitEachGesture

            if (!help.onTouchLongPressAt(down.position)) return@awaitEachGesture
            if (!hadSelectionAtDown) help.ensureTouchSelectionCollapsed(hit.offset)

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) break
            }
        }
    }

private suspend fun AwaitPointerEventScope.staysDownAndStill(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var staysDown = true
        while (staysDown) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id }
            staysDown = event.changes.size == 1 &&
                change != null &&
                change.pressed &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
        }
        false
    } ?: true

private fun lineStartInText(text: String, offset: Int): Int {
    var index = offset.coerceIn(0, text.length)
    while (index > 0 && text[index - 1] != '\n' && text[index - 1] != '\r') index--
    return index
}

private fun lineEndInText(text: String, offset: Int): Int {
    var index = offset.coerceIn(0, text.length)
    while (index < text.length && text[index] != '\n' && text[index] != '\r') index++
    return index
}
