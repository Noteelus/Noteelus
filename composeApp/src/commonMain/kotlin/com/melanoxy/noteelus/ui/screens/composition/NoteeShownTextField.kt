package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.toShortcut
import com.melanoxy.noteelus.ui.theme.Notee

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
) {
    val editor = remember { NoteeShownTextEditor(text, editing.block, editing) }
    var isEditing by remember { mutableStateOf(startsFocused) }

    // Each new reading of the note, once
    val read = remember { arrayOfNulls<Any>(2) }
    SideEffect {
        if (read[0] !== text || read[1] !== editing) {
            read[0] = text
            read[1] = editing
            editor.onRead(text, editing.block, editing)
        }
    }

    if (!isEditing) {
        NoteeInlineText(
            modifier = modifier,
            text = editor.restText(text, editing),
            style = style,
            onTapAt = { at ->
                editor.startAt(at)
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
    val latestCloseItemMenu by rememberUpdatedState(closeItemMenu)

    // Annuler and Rétablir go to the note's history, never to the field's own
    val keys: (KeyEvent) -> Boolean = { event ->
        when (event.toShortcut()) {
            KeyShortcut.UNDO -> {
                if (event.type == KeyEventType.KeyDown) { editing.onUndo(); editor.onUndoOrRedo() }
                true
            }
            KeyShortcut.REDO -> {
                if (event.type == KeyEventType.KeyDown) { editing.onRedo(); editor.onUndoOrRedo() }
                true
            }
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
                } else if (hadFocus) {
                    hadFocus = false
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
    )

    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    // A long press on a phone opens the item's menu once it has lasted: the field's selection wins
    LaunchedEffect(isItemMenuOpen) { if (isItemMenuOpen) closeItemMenu() }
}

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
