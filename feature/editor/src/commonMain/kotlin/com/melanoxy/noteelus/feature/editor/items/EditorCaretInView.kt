package com.melanoxy.noteelus.feature.editor.items

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import kotlin.math.abs
import kotlin.math.roundToInt

// The editor's field asks the scroller above it to show its caret as it takes the focus, with the
// value it was last composed with: for the tap or the click that focuses it, the caret from before
// that tap. The editor of a long note scrolled down then went to that old caret, the note's start
// for a note just opened, and a phone showed the note's first lines while its keyboard rose, the
// caret out of sight until a key was typed (the emulator's night pass of 15 November, finding 1; a
// click into a desktop editor without the focus did the same). A request of the field for a line
// that is not the caret's goes to the caret the session holds now. The rect of that caret is given
// in the text's own place, which is this modifier's when it is the field's last one
internal fun Modifier.editorCaretInView(caretRect: () -> Rect?): Modifier = this then EditorCaretInViewElement(caretRect)

private class EditorCaretInViewElement(val caretRect: () -> Rect?) : ModifierNodeElement<EditorCaretInViewNode>() {
    override fun create() = EditorCaretInViewNode(caretRect)
    override fun update(node: EditorCaretInViewNode) {
        node.caretRect = caretRect
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "editorCaretInView"
    }
    override fun equals(other: Any?) = other is EditorCaretInViewElement && other.caretRect === caretRect
    override fun hashCode() = caretRect.hashCode()
}

private class EditorCaretInViewNode(var caretRect: () -> Rect?) : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) {
        bringIntoView {
            if (!isAttached) return@bringIntoView null
            val asked = boundsProvider() ?: return@bringIntoView null
            val own = requireLayoutCoordinates()
            val inOwn = if (childCoordinates.isAttached && own.isAttached) {
                Rect(own.localPositionOf(childCoordinates, asked.topLeft), own.localPositionOf(childCoordinates, asked.bottomRight))
            } else asked
            val caret = caretRect() ?: return@bringIntoView inOwn
            // The whole field, as the focus asks for it, stays the whole field: a caret is a line high
            val isACaret = inOwn.height <= caret.height * 2f
            if (isACaret && abs(inOwn.center.y - caret.center.y) > caret.height / 2f) caret else inOwn
        }
    }
}

// A phone's keyboard that rises over the caret's line: the line stays in sight, just above it. Only
// a line that was in sight before the editor grew shorter: a caret scrolled away is left there, and
// a desktop's editor made shorter (the find bar opening) does not move. caretLine is the top and
// the bottom of the caret's line in the text, null while it is not known
@Composable
internal fun KeepsTheCaretOverTheKeyboard(scrollState: ScrollState, isOn: State<Boolean>, caretLine: State<() -> Pair<Float, Float>?>) {
    LaunchedEffect(scrollState) {
        var viewportBefore = scrollState.viewportSize
        snapshotFlow { scrollState.viewportSize }.collect { viewport ->
            val before = viewportBefore
            viewportBefore = viewport
            if (viewport >= before || viewport <= 0 || !isOn.value) return@collect
            val (top, bottom) = caretLine.value() ?: return@collect
            val scroll = scrollState.value
            val wasInSight = top >= scroll && bottom <= scroll + before
            if (wasInSight && bottom > scroll + viewport) {
                val target = (bottom - viewport + CARET_MARGIN).roundToInt().coerceIn(0, scrollState.maxValue)
                if (target > scroll) scrollState.dispatchRawDelta((target - scroll).toFloat())
            }
        }
    }
}

// The room left under the caret's line, as the editor leaves when it brings a line from below
private const val CARET_MARGIN = 50f
