package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.toShortcut
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.toggleBold
import com.melanoxy.noteelus.notee.format.toggleItalic
import com.melanoxy.noteelus.notee.format.toggleUnderline
import com.melanoxy.noteelus.ui.theme.Notee
import kotlinx.coroutines.delay

// A text of the pane that can be typed in, in its laid-out look. At rest it is the text the pane
// shows, its links working; a tap puts a caret where it fell, and the same text, in the same place
// and the same look, becomes a field. What is typed is written into the note as it goes, and the
// field shows what the note then shows. A paragraph in lot 6e; a title, an item or a quote in 6f
@Composable
internal fun NoteeShownTextField(
    text: AnnotatedString,
    style: TextStyle,
    editing: NoteeShownEditing,
    modifier: Modifier = Modifier,
    startsFocused: Boolean = false,
    // The item's menu, which a right click or a long press opens: while the text is typed in, the
    // field's own menu, Couper, Copier, Coller, takes its place
    isItemMenuOpen: Boolean = false,
    closeItemMenu: () -> Unit = {},
    // The key of the pane's menu this text is in, when it gives that menu's state itself
    menuKey: String? = null,
    // What shows while the text is empty, in its style, as a callout's type: nothing is written for it
    placeholder: AnnotatedString? = null,
    // An empty text draws nothing at rest, as the body of a callout that has none
    showsNothingWhenEmpty: Boolean = false,
) {
    val editor = remember { NoteeShownTextEditor(text, editing.block, editing) }
    var isEditing by remember { mutableStateOf(startsFocused) }
    val menuScope = LocalPaneMenuScope.current
    val isMenuOpen = isItemMenuOpen || menuKey != null && menuScope?.menus?.openMenu?.key == menuKey
    val closeMenu: () -> Unit = if (menuKey != null) ({ menuScope?.menus?.close() }) else closeItemMenu

    // Each new reading of the note, once
    val read = remember { arrayOfNulls<Any>(2) }
    SideEffect {
        if (read[0] !== text || read[1] !== editing) {
            read[0] = text
            read[1] = editing
            editor.onRead(text, editing.block, editing)
        }
    }

    // The item Enter opened, or the one a Backspace went back to, takes the focus where it asks
    val focus = editing.focus
    LaunchedEffect(focus) {
        if (focus != null) {
            editor.startAt(focus.caret)
            isEditing = true
        }
    }

    if (!isEditing) {
        val rest = editor.restText(text, editing)
        if (rest.isEmpty() && showsNothingWhenEmpty) return
        // A title of spaces shows its placeholder too, as it did before it could be typed in
        val showsPlaceholder = rest.isBlank() && placeholder != null
        NoteeInlineText(
            modifier = modifier,
            text = if (showsPlaceholder) placeholder!! else rest,
            style = style,
            onTapAt = { at ->
                editor.startAt(if (showsPlaceholder) rest.length else at)
                isEditing = true
            },
        )
        return
    }

    // The colour a Text gives it, so that the field draws it the same
    val fieldStyle = style.copy(color = style.color.takeOrElse { LocalContentColor.current })
    val focusRequester = remember { FocusRequester() }
    var hadFocus by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val dotsColor = Notee.colors.textFaded
    val latestCloseItemMenu by rememberUpdatedState(closeMenu)
    // Whether the last Tab pressed was taken, so that its other events are taken too
    val tabTaken = remember { BooleanArray(1) }

    // Annuler and Rétablir go to the note's history, never to the field's own. Backspace at the very
    // start and Tab follow the rules of the kind of text, when it has some
    val keys: (KeyEvent) -> Boolean = { event ->
        val current = editor.editing
        val onKey = current.onKey
        val isTab = event.key == Key.Tab || event.utf16CodePoint == 9
        val format = formatOf(event.toShortcut())
        when {
            // Cmd+B, Cmd+I and Cmd+U do what the toolbar's buttons do, and type nothing
            format != null -> {
                if (event.type == KeyEventType.KeyDown) editor.formatSelection(format)
                true
            }
            event.toShortcut() == KeyShortcut.UNDO -> {
                if (event.type == KeyEventType.KeyDown) { current.onUndo(); editor.onUndoOrRedo() }
                true
            }
            event.toShortcut() == KeyShortcut.REDO -> {
                if (event.type == KeyEventType.KeyDown) { current.onRedo(); editor.onUndoOrRedo() }
                true
            }
            isTab && event.type == KeyEventType.KeyDown && event.key == Key.Tab -> {
                val tabText = current.tabText
                tabTaken[0] = when {
                    // Shift+Tab types nothing, and the focus stays
                    tabText != null -> { if (!event.isShiftPressed) editor.typeAtSelection(tabText); true }
                    onKey != null -> onKey(
                        if (event.isShiftPressed) NoteeShownKey.ShiftTab else NoteeShownKey.Tab,
                        editor.expectedBlock, editor.value.selection.min, editor.value.text, editor::onKeyWrote,
                    )
                    else -> false
                }
                tabTaken[0]
            }
            isTab -> tabTaken[0]
            event.key == Key.Backspace && onKey != null && editor.value.selection == TextRange.Zero && editor.value.composition == null ->
                event.type == KeyEventType.KeyDown && onKey(NoteeShownKey.BackspaceAtStart, editor.expectedBlock, 0, editor.value.text, editor::onKeyWrote)
            else -> false
        }
    }

    BasicTextField(
        value = editor.value,
        onValueChange = editor::onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hadFocus = true
                    editor.editing.onFocusChange(true, editor.expectedBlock)
                    editor.editing.toolbar?.onFocus?.invoke(editor.toolbarFocus, true)
                    // What was typed before the focus came here, as just after Enter
                    editor.editing.focus?.let(editor::typeHeld)
                } else if (hadFocus) {
                    hadFocus = false
                    editor.editing.toolbar?.onFocus?.invoke(editor.toolbarFocus, false)
                    editor.onFocusLost()
                    editor.editing.onFocusChange(false, null)
                    isEditing = false
                }
            }
            .onPreviewKeyEvent(keys)
            // After the item's menu asked to open on this press, before anything is drawn
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) latestCloseItemMenu()
                    }
                }
            }
            .drawBehind {
                val shown = editor.value.annotatedString
                val unknown = shown.getStringAnnotations(NOTEE_UNKNOWN_DIRECTIVE_TAG, 0, shown.length)
                if (unknown.isNotEmpty()) layout?.let { drawDotsUnder(it, unknown, dotsColor) }
            },
        textStyle = fieldStyle,
        cursorBrush = SolidColor(Notee.colors.text),
        visualTransformation = NoteeShownTransformation,
        onTextLayout = { layout = it },
        decorationBox = { field ->
            // The placeholder where it was at rest, under the caret
            Box {
                if (placeholder != null && editor.value.text.isEmpty()) Text(text = placeholder, style = fieldStyle)
                field()
            }
        },
    )

    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    // A text that goes from the screen with the focus tells no focus change: the toolbar goes back
    // to the editor
    DisposableEffect(Unit) { onDispose { editor.editing.toolbar?.onFocus?.invoke(editor.toolbarFocus, false) } }
    // The text the focus was sent to never took it: what was held for it is typed here after all
    val holdsFor = editor.holdsFor
    LaunchedEffect(holdsFor) {
        if (holdsFor != null) {
            delay(HELD_TEXT_MILLIS)
            editor.typeHeld(holdsFor)
        }
    }
    // A long press on a phone opens the item's menu once it has lasted: the field's selection wins
    LaunchedEffect(isMenuOpen) { if (isMenuOpen) closeMenu() }
}

// The toolbar function the keys of a button stand for: Cmd+B, Cmd+I, Cmd+U, Ctrl elsewhere
internal fun formatOf(shortcut: KeyShortcut?): ((TextAndSelection) -> TextAndSelection)? = when (shortcut) {
    KeyShortcut.BOLD -> TextAndSelection::toggleBold
    KeyShortcut.ITALIC -> TextAndSelection::toggleItalic
    KeyShortcut.UNDERLINE -> TextAndSelection::toggleUnderline
    else -> null
}

// How long a text holds what is typed for the text a key sent the focus to, which takes it once the
// pane has read the note again: far longer than a parse, even on a phone
private const val HELD_TEXT_MILLIS = 1_000L

// What the field draws of its text: the styles of its links too, which a field does not draw from
// their annotations
private object NoteeShownTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val links = text.getLinkAnnotations(0, text.length)
        if (links.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val linkStyles = links.mapNotNull { link ->
            (link.item as? LinkAnnotation.Url)?.styles?.style?.let { AnnotatedString.Range(it, link.start, link.end) }
        }
        // Rebuilt without the link annotations, which a field does not take
        val drawn = AnnotatedString(text = text.text, spanStyles = text.spanStyles + linkStyles, paragraphStyles = text.paragraphStyles)
        return TransformedText(drawn, OffsetMapping.Identity)
    }
}
