package com.melanoxy.noteelus.feature.pane

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

// Where a pane of two is going, for what it shows to be laid out once for there and not on every
// frame of the way: a text laid out again is a text built again, and a long note's costs more than
// a frame (docs/perf/ipad.md). Each is read while laying out, never while composing: what changes
// one lays the content out again and composes nothing
@Stable
class PaneAhead(
    // The width more, or less, the pane's card will have once there; 0 at rest
    val widthAhead: () -> Int,
    // The card is on its way out of the window: its content stays as it is
    val isLeaving: () -> Boolean,
    // A finger holds the bar between the panes: nobody knows where the card is going
    val isHeld: () -> Boolean,
    // The card's right edge is the one that stays where it is: the content stands against it
    val alignsEnd: () -> Boolean,
)

// Null where a pane is not one of two side by side: the phone, the desktop, the web
val LocalPaneAhead = staticCompositionLocalOf<PaneAhead?> { null }

// Under a finger, the note flows again every so much of the bar's way. Its lines on the screen
// cost little to lay out again: a short step, which leaves little room beside the text
internal val PaneHeldStep = 24.dp

// The width a pane's content is laid out for, given the one it was last laid out for and the one
// its card has now.
// - Under a finger, the width it has as long as it still fits and leaves less than a step of room,
//   then the nearest step below: the text flows again every few columns and not on every frame.
// - On its way out, the width it had: the card's edge passes over it.
// - Else the width the card will have: once, and the card's edge passes over it until it is there.
internal fun paneAheadWidth(laid: Int, available: Int, ahead: Int, isLeaving: Boolean, isHeld: Boolean, step: Int): Int = when {
    available <= 0 -> available
    isHeld -> when {
        laid <= 0 || step <= 1 -> available
        laid <= available && available - laid < step -> laid
        else -> ((available / step) * step).coerceAtLeast(minOf(available, step))
    }
    isLeaving && laid > 0 -> laid
    else -> (available + ahead).coerceAtLeast(1)
}

// Lays the content out for where its pane is going ([PaneAhead]) and shows of it what the pane has
// room for now. At rest, and where there is no such pane, it is the content's own layout
fun Modifier.laidOutForWhereThePaneGoes(ahead: PaneAhead?, step: Int): Modifier =
    if (ahead == null) this else this then PaneAheadElement(ahead, step)

private data class PaneAheadElement(val ahead: PaneAhead, val step: Int) : ModifierNodeElement<PaneAheadNode>() {
    override fun create() = PaneAheadNode(ahead, step)
    override fun update(node: PaneAheadNode) {
        node.ahead = ahead
        node.step = step
    }
}

private class PaneAheadNode(var ahead: PaneAhead, var step: Int) : Modifier.Node(), LayoutModifierNode, DrawModifierNode {
    private var laid = 0
    private var isCut = false

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        if (!constraints.hasBoundedWidth) {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        val available = constraints.maxWidth
        val width = paneAheadWidth(laid, available, ahead.widthAhead(), ahead.isLeaving(), ahead.isHeld(), step)
        laid = width
        val placeable = measurable.measure(
            constraints.copy(minWidth = if (constraints.hasFixedWidth) width else constraints.minWidth.coerceAtMost(width), maxWidth = width)
        )
        // A content that does not fill what it is given is not a text flowing to the width: as it is
        val shown = if (placeable.width == width) available else placeable.width.coerceAtMost(available)
        val cut = placeable.width != shown
        if (cut != isCut) {
            isCut = cut
            invalidateDraw()
        }
        val x = if (ahead.alignsEnd()) shown - placeable.width else 0
        return layout(shown, placeable.height) { placeable.place(x, 0) }
    }

    override fun ContentDrawScope.draw() {
        if (isCut) clipRect { this@draw.drawContent() } else drawContent()
    }
}
