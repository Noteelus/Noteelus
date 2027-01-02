package com.melanoxy.noteelus.feature.pane.items.noteeTable

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import com.melanoxy.noteelus.core.database.model.isPaneSelectionKey
import com.melanoxy.noteelus.core.notee.NoteeClipboardPayload
import com.melanoxy.noteelus.core.platform.ProvideNoteeRichTextClipboard
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.platform.detectGboardChipPaste
import com.melanoxy.noteelus.core.platform.rememberNoteeRichClipboardController
import org.koin.compose.currentKoinScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.feature.pane.LocalPaneMenuScope
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.common.mapRangeAcrossDiff
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.isSelectAllShortcut
import com.melanoxy.noteelus.core.database.model.toShortcut
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteePaneFocus
import com.melanoxy.noteelus.data.notes.repository.noteRepository.PaneInsertionTarget
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.isNoteeSpace
import com.melanoxy.noteelus.core.notee.noteeFormattedCellOf
import com.melanoxy.noteelus.core.notee.trimNoteeSpaces
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.utils.LocalSuppressDrawerSwipe
import com.melanoxy.noteelus.feature.pane.LocalPaneBlocks
import com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import com.melanoxy.noteelus.feature.pane.LocalPaneTouchCaretTracker
import com.melanoxy.noteelus.feature.pane.formatOf
import com.melanoxy.noteelus.feature.pane.paneTouchBringIntoViewMargin
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.common.platformIsDesktop

// Where a key sends the focus from a cell: Tab to the next one, Shift+Tab to the one before, Enter
// to the one below
// Down is Enter, which stays in the table; Up and ArrowDown are the arrows, which leave it at its edge
internal enum class NoteeCellMove { Next, Previous, Down, Up, ArrowDown }

// The cell that has the focus: its own text, formula and marks in, as a spreadsheet shows it. What
// is typed is written at once, and the cell shows what it wrote, as a | that became \|. Cmd+Z and
// Cmd+Shift+Z go to the note's history, never to the field's own, and the cell then shows the
// note's text. Esc gives back the text the cell had when it took the focus
@Composable
internal fun NoteeTableCellField(
    source: String,
    style: TextStyle,
    onWrite: (expected: String, text: String) -> NoteeCellWritten,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onMove: (NoteeCellMove) -> Unit,
    onLeave: () -> Unit,
    onRefusedChange: (Boolean) -> Unit,
    // What the toolbar does in this cell, and how it writes a formatted text. Null when read-only
    toolbar: NoteeCellToolbar? = null,
    onFormat: ((expected: String, text: String) -> NoteeCellWritten)? = null,
    // Shift and an arrow, by its rows and its columns, at the edge of the text: the table grows its
    // selection of cells from this one, and says whether it did
    onExtend: (rows: Int, columns: Int) -> Boolean = { _, _ -> false },
    cellRow: Int = -2,
    cellColumn: Int = 0,
) {
    // What the cell shows while it has the focus, ahead of the parse. Null after an undo: it shows the
    // note's text, as it comes back from the parse
    var typed by remember { mutableStateOf<TextFieldValue?>(TextFieldValue(source, TextRange(source.length))) }
    // The text Esc gives back. The note's text once the cell's text changed underneath, so that Esc
    // never writes the text of another cell into this one
    var atFocus by remember { mutableStateOf<String?>(source) }
    var isRefused by remember { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val value = typed ?: TextFieldValue(source, TextRange(source.length))
    // A key can come before the next frame: it reads what the cell holds now, not what was composed
    val latestSource by rememberUpdatedState(source)
    val latestWrite by rememberUpdatedState(onWrite)
    val shownNow = { typed?.text ?: latestSource }
    // The note's text of the cell that what it shows is typed on: the one at the focus, then the one
    // it last wrote. Null while it shows the note's text, as after an undo
    var base by remember { mutableStateOf<String?>(source) }

    // Writes text, and gives what the cell then shows, or null when it shows the note's text again:
    // the note's cell changed underneath, and what was typed on the old text is not written
    fun write(text: String, refused: TextFieldValue): TextFieldValue? =
        when (val result = latestWrite(base ?: latestSource, text)) {
            is NoteeCellWritten.Written -> {
                isRefused = false
                base = result.text
                if (result.text == refused.text) refused
                else TextFieldValue(result.text, TextRange(caretIn(result.text, text, refused.selection.end)))
            }
            NoteeCellWritten.Refused -> { isRefused = true; base = base ?: latestSource; refused }
            NoteeCellWritten.Stale -> { isRefused = false; base = null; atFocus = null; null }
        }

    // A toolbar function on the cell's selection, or on the word at its caret, as one step of
    // Annuler: the cell shows the text written, the selection the function gives
    val latestFormat by rememberUpdatedState(onFormat)
    fun formatCell(function: (TextAndSelection) -> TextAndSelection) {
        val write = latestFormat ?: return
        // What a phone's keyboard composes is written already: the composing mark only goes
        val shown = (typed ?: TextFieldValue(latestSource, TextRange(latestSource.length))).copy(composition = null)
        val formatted = noteeFormattedCellOf(shown.text, shown.selection, function) ?: return
        when (val result = write(base ?: latestSource, formatted.text)) {
            is NoteeCellWritten.Written -> {
                isRefused = false
                base = result.text
                typed = if (result.text == formatted.text) TextFieldValue(formatted.text, formatted.selection)
                else TextFieldValue(result.text, TextRange(caretIn(result.text, formatted.text, formatted.selection.end)))
            }
            NoteeCellWritten.Refused -> Unit
            NoteeCellWritten.Stale -> { isRefused = false; base = null; atFocus = null; typed = null }
        }
    }
    val latestToolbar by rememberUpdatedState(toolbar)
    val latestCellRow by rememberUpdatedState(cellRow)
    val latestCellColumn by rememberUpdatedState(cellColumn)
    val paneSelection = LocalPaneSelection.current
    val systemClipboard = currentKoinScope().getOrNull<SystemClipboard>()
    val pasteCellPayload: (NoteeClipboardPayload, TextRange?) -> Boolean = { payload, overrideRange ->
        val raw = payload.rawForInline
        if (!payload.hasFormatting || raw == null || raw == payload.plain || '\n' in raw || '\r' in raw || '\t' in raw) {
            false
        } else {
            val now = (typed ?: TextFieldValue(latestSource, TextRange(latestSource.length))).copy(composition = null)
            val sel = overrideRange ?: now.selection
            val nextText = now.text.replaceRange(sel.min.coerceIn(0, now.text.length), sel.max.coerceIn(0, now.text.length), raw)
            val next = TextFieldValue(nextText, TextRange((sel.min + raw.length).coerceIn(0, nextText.length)))
            typed = write(nextText, next)
            true
        }
    }
    val clipboardController = rememberNoteeRichClipboardController(
        onPastePayload = { payload -> pasteCellPayload(payload, null) },
    )
    // What the toolbar acts on while the cell has the focus
    val toolbarFocus = remember {
        object : NoteePaneFocus {
            override val bufferId get() = latestToolbar?.bufferId ?: -1L
            override fun format(function: (TextAndSelection) -> TextAndSelection) = formatCell(function)
            override fun insertAfter(function: (TextAndSelection) -> TextAndSelection) { latestToolbar?.insertAfter?.invoke(function) }
            override fun searchStartOffset(): Int? =
                latestToolbar?.cellStartOffset?.invoke(latestCellRow, latestCellColumn) ?: latestToolbar?.startOffset?.invoke()
            override fun flushAndOffset(): Int? = flushAndSelectionRange()?.min
            override fun flushAndSelectionRange(): TextRange? {
                val current = typed ?: TextFieldValue(latestSource, TextRange(latestSource.length))
                if (current.composition != null) {
                    val flushed = current.copy(composition = null)
                    typed = if (flushed.text != (base ?: latestSource)) write(flushed.text, flushed) else flushed
                }
                val cellStart = latestToolbar?.cellStartOffset?.invoke(latestCellRow, latestCellColumn)
                    ?: return latestToolbar?.startOffset?.invoke()?.let { TextRange(it) }
                val active = typed ?: TextFieldValue(latestSource, TextRange(latestSource.length))
                return mapTableCellSelectionToSource(
                    cellStart = cellStart,
                    shownText = active.text,
                    selection = active.selection,
                    isRefused = isRefused,
                    committedText = base ?: latestSource,
                )
            }
            override fun captureInsertionTarget(): PaneInsertionTarget? =
                latestToolbar?.captureInsertionTarget?.invoke()
        }
    }

    val keys: (KeyEvent) -> Boolean = { event ->
        val isDown = event.type == KeyEventType.KeyDown
        val formatting = formatOf(event.toShortcut())
        when {
            event.isSelectAllShortcut() -> {
                val now = typed ?: TextFieldValue(latestSource, TextRange(latestSource.length))
                if (paneSelection != null && (now.text.isEmpty() || (now.selection.min == 0 && now.selection.max == now.text.length))) {
                    paneSelection.selectAll()
                } else {
                    if (typed == null) base = latestSource
                    typed = now.copy(selection = TextRange(0, now.text.length), composition = null)
                    true
                }
            }
            // Cmd+B, Cmd+I and Cmd+U do what the toolbar's buttons do, and type nothing
            formatting != null -> { if (isDown) formatCell(formatting); true }
            event.isPaneSelectionKey(Key.V) && clipboardController.pasteSync() -> true
            event.toShortcut() == KeyShortcut.UNDO -> { onUndo(); typed = null; base = null; isRefused = false; true }
            event.toShortcut() == KeyShortcut.REDO -> { onRedo(); typed = null; base = null; isRefused = false; true }
            // The typed character of these keys too, so that no tab or line end reaches the text
            event.key == Key.Tab || event.utf16CodePoint == '\t'.code -> {
                if (isDown && event.key == Key.Tab) onMove(if (event.isShiftPressed) NoteeCellMove.Previous else NoteeCellMove.Next)
                true
            }
            event.key == Key.Enter || event.key == Key.NumPadEnter || event.utf16CodePoint == '\n'.code || event.utf16CodePoint == '\r'.code -> {
                if (isDown && event.key != Key.Unknown) onMove(NoteeCellMove.Down)
                true
            }
            // ↑ and ↓ go to the cell above or under, as in a sheet: the text holds one line, where they
            // would do nothing. At the table's first and last row they leave it for the text beside it
            (event.key == Key.DirectionUp || event.key == Key.DirectionDown) &&
                !event.isShiftPressed && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed -> {
                if (isDown) onMove(if (event.key == Key.DirectionUp) NoteeCellMove.Up else NoteeCellMove.ArrowDown)
                true
            }
            // Up and down always leave the text, which holds one line. Left and right only at its
            // edge, so that Shift still selects text inside the cell
            isDown && event.isShiftPressed && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed &&
                event.key in ARROWS && run {
                    val now = typed ?: TextFieldValue(latestSource, TextRange(latestSource.length))
                    val isAtEdge = when (event.key) {
                        Key.DirectionLeft -> now.selection.collapsed && now.selection.start == 0
                        Key.DirectionRight -> now.selection.collapsed && now.selection.end == now.text.length
                        else -> true
                    }
                    val (rows, columns) = ARROWS.getValue(event.key)
                    isAtEdge && onExtend(rows, columns)
                } -> true
            event.key == Key.Escape -> {
                if (isDown) {
                    val restored = atFocus ?: latestSource
                    if (shownNow() != restored) {
                        typed = write(restored, TextFieldValue(restored, TextRange(restored.length)))
                    } else {
                        onLeave()
                    }
                }
                true
            }
            else -> false
        }
    }

    val isTouch = LocalPaneIsTouch.current ?: !platformIsDesktop()
    val isSoftKeyboardOpen = LocalIsSoftKeyboardOpen.current == true
    val touchCaretTracker = LocalPaneTouchCaretTracker.current
    val paneBlocks = LocalPaneBlocks.current
    val menuScope = LocalPaneMenuScope.current
    var cellCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val caretPadPx = with(density) { 60.dp.toPx() }
    val maxPadTargetHeightPx = with(density) { 120.dp.toPx() }

    val renderedValue = value
    val drawerSwipeSuppression = LocalSuppressDrawerSwipe.current
    val suppressDrawerSwipe = isTouch && hadFocus && !renderedValue.selection.collapsed
    DisposableEffect(drawerSwipeSuppression, suppressDrawerSwipe) {
        if (!suppressDrawerSwipe || drawerSwipeSuppression == null) {
            onDispose {}
        } else {
            drawerSwipeSuppression.acquire()
            onDispose { drawerSwipeSuppression.release() }
        }
    }
    val isDesktopPlatform = platformIsDesktop()
    ProvideNoteeRichTextClipboard(
        controller = clipboardController,
        systemClipboard = systemClipboard,
    ) {
        BasicTextField(
            value = renderedValue,
            onValueChange = { changed ->
                // Prime copy/cut payload synchronously before native Android Copy/Cut collapses or deletes selection.
                if (!renderedValue.selection.collapsed && (changed.selection.collapsed || changed.text != renderedValue.text)) {
                    clipboardController.primeCopy()
                }
                val currentShown = shownNow()
                detectGboardChipPaste(currentShown, renderedValue.text, changed, isDesktopPlatform)?.let { (from, to, payload) ->
                    if (pasteCellPayload(payload, TextRange(from, to))) {
                        return@BasicTextField
                    }
                }
                if (changed.text == currentShown) {
                    if (typed == null) base = latestSource
                    typed = changed
                } else if (changed.text == renderedValue.text) {
                    if (typed == null) base = latestSource
                    val mapped = mapRangeAcrossDiff(changed.text, currentShown, changed.selection)
                    typed = TextFieldValue(currentShown, mapped)
                } else {
                    typed = write(changed.text, changed)
                }
            },
        modifier = Modifier
            .focusRequester(focusRequester)
            .onGloballyPositioned { cellCoords = it }
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hadFocus = true
                    latestToolbar?.onFocus?.invoke(toolbarFocus, true)
                } else if (hadFocus) {
                    latestToolbar?.onFocus?.invoke(toolbarFocus, false)
                    onLeave()
                }
            }
            .onInterceptKeyBeforeSoftKeyboard(keys)
            .onPreviewKeyEvent(keys)
            .then(
                // While editing a table cell on touch, suppress Noteelus's outer long-press menu/drag
                // so Android's native text selection handles and toolbar work without conflict.
                if (!isTouch) Modifier else Modifier.pointerInput(menuScope, paneBlocks) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press) {
                                val down = event.changes.firstOrNull { it.pressed }
                                if (down != null && down.type == PointerType.Touch) {
                                    menuScope?.menus?.suppressedDown = down.uptimeMillis
                                    paneBlocks?.menus?.suppressedDown = down.uptimeMillis
                                }
                            }
                        }
                    }
                }
            )
            .then(
                if (!isTouch) Modifier
                else Modifier
                    .paneTouchBringIntoViewMargin(caretPadPx, caretPadPx, maxPadTargetHeightPx)
                    .bringIntoViewRequester(bringIntoViewRequester)
            ),
        textStyle = style,
        singleLine = true,
        cursorBrush = SolidColor(Notee.colors.text),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onMove(NoteeCellMove.Next) }),
    )
    }

    // A text that would break the row is not written: the cell says so with its ring
    SideEffect { onRefusedChange(isRefused) }

    if (isTouch) {
        LaunchedEffect(hadFocus, isSoftKeyboardOpen, cellCoords) {
            if (!hadFocus) return@LaunchedEffect
            withFrameNanos { }
            val listCoords = touchCaretTracker?.listCoordinates ?: paneBlocks?.listCoordinates
            val coords = cellCoords
            if (listCoords != null && listCoords.isAttached && coords != null && coords.isAttached) {
                val bottomInViewport = listCoords.localPositionOf(coords, Offset(0f, coords.size.height.toFloat())).y
                touchCaretTracker?.recordCaret(bottomInViewport)
            }
            runCatching { bringIntoViewRequester.bringIntoView() }
        }
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    // A cell that goes from the screen with the focus tells no focus change: the toolbar goes back to
    // the editor
    DisposableEffect(Unit) { onDispose { latestToolbar?.onFocus?.invoke(toolbarFocus, false) } }
}

// The rows and the columns each arrow moves by
internal val ARROWS = mapOf(
    Key.DirectionUp to (-1 to 0),
    Key.DirectionDown to (1 to 0),
    Key.DirectionLeft to (0 to -1),
    Key.DirectionRight to (0 to 1),
)

// Where the caret goes in what the cell wrote, from where it was in what was typed: the written text
// is the typed one with a \ before some | and a space for each line end
internal fun caretIn(written: String, typed: String, caret: Int): Int {
    // When the writer took a whole \| out for a key that cut it in half, what follows the caret in
    // what was typed ends what was written, and the caret keeps that tail: after Backspace on a | of
    // `P \| U` the text is `P  U` and the caret sits between the two spaces
    val tail = typed.substring(caret.coerceIn(0, typed.length))
    if (tail.isNotEmpty() && written.length >= tail.length && written.endsWith(tail) && written.length < typed.length) {
        return written.length - tail.length
    }
    var inTyped = 0
    var inWritten = 0
    while (inTyped < caret && inWritten < written.length) {
        when {
            typed[inTyped] == written[inWritten] -> { inTyped++; inWritten++ }
            written[inWritten] == '\\' -> inWritten++
            typed.startsWith("\r\n", inTyped) -> { inTyped += 2; inWritten++ }
            else -> { inTyped++; inWritten++ }
        }
    }
    return inWritten
}

/**
 * Maps a table cell's in-field [selection] into note source offsets relative to [cellStart].
 * Because `noteeCellWrite` trims surrounding Notee spaces when writing into the note, leading
 * spaces in [shownText] are subtracted and the range is clamped to the trimmed written length.
 * When [isRefused] is true, [shownText] was not written to the note so the range falls back to
 * [committedText]'s trimmed bounds to avoid slicing past the cell's `|` delimiter.
 */
internal fun mapTableCellSelectionToSource(
    cellStart: Int,
    shownText: String,
    selection: TextRange,
    isRefused: Boolean,
    committedText: String,
): TextRange {
    val safeStart = cellStart.coerceAtLeast(0)
    if (isRefused) {
        val writtenLen = committedText.trimNoteeSpaces().length
        val caret = selection.min.coerceIn(0, writtenLen)
        return TextRange(safeStart + caret)
    }
    var leadSpaces = 0
    while (leadSpaces < shownText.length && shownText[leadSpaces].isNoteeSpace()) leadSpaces++
    val writtenLen = shownText.trimNoteeSpaces().length
    val min = (selection.min - leadSpaces).coerceIn(0, writtenLen)
    val max = (selection.max - leadSpaces).coerceIn(min, writtenLen)
    return TextRange(safeStart + min, safeStart + max)
}
