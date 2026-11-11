package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.toShortcut
import com.melanoxy.noteelus.ui.theme.Notee

// Where a key sends the focus from a cell: Tab to the next one, Shift+Tab to the one before, Enter
// to the one below
internal enum class NoteeCellMove { Next, Previous, Down }

// The cell that has the focus: its own text, formula and marks in, as a spreadsheet shows it. What
// is typed is written at once, and the cell shows what it wrote, as a | that became \|. Cmd+Z and
// Cmd+Shift+Z go to the note's history, never to the field's own, and the cell then shows the
// note's text. Esc gives back the text the cell had when it took the focus
@Composable
internal fun NoteeTableCellField(
    source: String,
    style: TextStyle,
    onWrite: (String) -> String?,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onMove: (NoteeCellMove) -> Unit,
    onLeave: () -> Unit,
) {
    // What the cell shows while it has the focus, ahead of the parse. Null after an undo: it shows the
    // note's text, as it comes back from the parse
    var typed by remember { mutableStateOf<TextFieldValue?>(TextFieldValue(source, TextRange(source.length))) }
    val atFocus = remember { source }
    var isRefused by remember { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val value = typed ?: TextFieldValue(source, TextRange(source.length))
    // A key can come before the next frame: it reads what the cell holds now, not what was composed
    val latestSource by rememberUpdatedState(source)
    val latestWrite by rememberUpdatedState(onWrite)
    val shownNow = { typed?.text ?: latestSource }

    fun write(text: String): String? = latestWrite(text).also { isRefused = it == null }

    val keys: (KeyEvent) -> Boolean = { event ->
        val isDown = event.type == KeyEventType.KeyDown
        when {
            event.toShortcut() == KeyShortcut.UNDO -> { onUndo(); typed = null; isRefused = false; true }
            event.toShortcut() == KeyShortcut.REDO -> { onRedo(); typed = null; isRefused = false; true }
            // The typed character of these keys too, so that no tab or line end reaches the text
            event.key == Key.Tab || event.utf16CodePoint == '\t'.code -> {
                if (isDown && event.key == Key.Tab) onMove(if (event.isShiftPressed) NoteeCellMove.Previous else NoteeCellMove.Next)
                true
            }
            event.key == Key.Enter || event.key == Key.NumPadEnter || event.utf16CodePoint == '\n'.code || event.utf16CodePoint == '\r'.code -> {
                if (isDown && event.key != Key.Unknown) onMove(NoteeCellMove.Down)
                true
            }
            event.key == Key.Escape -> {
                if (isDown) {
                    if (shownNow() != atFocus) {
                        typed = TextFieldValue(write(atFocus) ?: atFocus, TextRange(atFocus.length))
                    } else {
                        onLeave()
                    }
                }
                true
            }
            else -> false
        }
    }

    BasicTextField(
        value = value,
        onValueChange = { changed ->
            typed = if (changed.text == shownNow()) changed else {
                val written = write(changed.text)
                if (written == null || written == changed.text) changed
                else TextFieldValue(written, TextRange(caretIn(written, changed.text, changed.selection.end)))
            }
        },
        modifier = Modifier
            .focusRequester(focusRequester)
            .onFocusChanged { state -> if (state.isFocused) hadFocus = true else if (hadFocus) onLeave() }
            .onInterceptKeyBeforeSoftKeyboard(keys)
            .onPreviewKeyEvent(keys)
            // A text that would break the row is not written: the cell says so
            .then(if (isRefused) Modifier.border(1.dp, Notee.colors.error) else Modifier),
        textStyle = style,
        singleLine = true,
        cursorBrush = SolidColor(Notee.colors.text),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onMove(NoteeCellMove.Next) }),
    )

    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

// Where the caret goes in what the cell wrote, from where it was in what was typed: the written text
// is the typed one with a \ before some | and a space for each line end
internal fun caretIn(written: String, typed: String, caret: Int): Int {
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
