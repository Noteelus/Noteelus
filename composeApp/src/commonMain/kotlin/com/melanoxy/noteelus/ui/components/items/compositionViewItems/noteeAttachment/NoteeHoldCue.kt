package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.LocalNoteeColors
import com.melanoxy.noteelus.ui.theme.NoteeColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.time.TimeSource

// The press held on a picture, a gif or a video's poster that opens it large
// (docs/design/pictures-large.md, « The held press »): how long it is held, when it opens, and the
// cue that shows, while it is held, that holding does something and how far along it is.
//
// A mouse's opens the moment its hold ends, the button still down: the rest of that press is then
// no one's, neither a drag of the picture in the pane nor a click in the large view. A finger's
// opens when it lifts: a finger held, then moved, drags the picture, which a finger cannot start
// any other way (one that moves before its long press scrolls the pane).
//
// The cue is drawn by the picture's own modifier, which also reads the press: nothing is composed
// for it, and a picture no press is held on draws as it always did. It shows a moment after the
// press, so that a click and a double click never flash it; it goes the moment the press lifts too
// early, moves (a drag moves the picture and opens nothing), is joined by another finger or is
// taken by a control; held to its end it is whole (under a finger, until it lifts), then goes under
// the large view that fades in over it

// The two cues drawn for the owner to choose between:
// Frame: the picture eases down a little inside its place and a thin line in the accent grows round
//   it; whole, the line says « let go »
// Ring: a small ring by the pointer fills in the accent; whole, it turns to the accent with the
//   sign of « Agrandir »
internal enum class NoteeHoldCueLook { Frame, Ring }

// The cue shown: the one switch between the two
internal var noteeHoldCueLook = NoteeHoldCueLook.Frame

// A mouse's press opens it large once held this long. A finger's keeps the system's long press: the
// drag that moves a picture starts on it, and the two must be one and the same moment
internal const val NOTEE_MOUSE_HOLD_MILLIS = 350L

// The cue shows this long after the press; and stays this long after the large view is asked for,
// while it fades in over the picture
private const val CUE_DELAY_MILLIS = 80L
private const val CUE_AFTER_MILLIS = 220L

internal fun ViewConfiguration.noteeHoldMillis(type: PointerType): Long =
    if (type == PointerType.Touch) longPressTimeoutMillis else min(NOTEE_MOUSE_HOLD_MILLIS, longPressTimeoutMillis)

// For the tests: hears how far the cue shows each time it changes, -1 when it goes; and, for the
// pictures, holds the cue of a held press at one place instead of the time's
internal var noteeHoldCueProbe: ((shown: Float) -> Unit)? = null
internal var noteeHoldCueFixed: Float? = null

// A long press on a picture, gif or video's poster: held noteeHoldMillis without moving past the
// slop, it opens (a mouse's at once, a finger's when it lifts), and only if nothing inside (grip,
// pill, « ··· », gif's button, video's mark, « Agrandir ») consumed it. Optional onTap fires on
// release before that time. Read in the final pass and consuming nothing until it has opened. While
// it is held the cue shows, unless shows says no (a picture being framed, cropped or moved opens nothing)
internal fun Modifier.noteeLongPress(
    key: Any?,
    onLongPress: ((Offset) -> Unit)?,
    onTap: ((Offset) -> Unit)? = null,
    shows: () -> Boolean = { true },
): Modifier = if (onLongPress == null && onTap == null) this else this then NoteeHoldElement(key, onLongPress, onTap, shows)

private class NoteeHoldElement(
    val key: Any?,
    val onLongPress: ((Offset) -> Unit)?,
    val onTap: ((Offset) -> Unit)?,
    val shows: () -> Boolean,
) : ModifierNodeElement<NoteeHoldNode>() {
    override fun create() = NoteeHoldNode(key, onLongPress, onTap, shows)
    override fun update(node: NoteeHoldNode) = node.update(key, onLongPress, onTap, shows)
    override fun equals(other: Any?) =
        other is NoteeHoldElement && key == other.key && onLongPress === other.onLongPress && onTap === other.onTap && shows === other.shows
    override fun hashCode() = key.hashCode()
}

private class NoteeHoldNode(
    private var key: Any?,
    private var onLongPress: ((Offset) -> Unit)?,
    private var onTap: ((Offset) -> Unit)?,
    private var shows: () -> Boolean,
) : DelegatingNode(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    // How far the hold is, from 0 to 1, and -1 while no cue shows: read by the drawing alone
    private var shown by mutableFloatStateOf(-1f)
    // Where the press went down in the picture, and whether a finger's
    private var at = Offset.Zero
    private var byFinger = false
    private var cue: Job? = null

    private val pointer = delegate(SuspendingPointerInputModifierNode {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if (event.type != PointerEventType.Press) continue
                val down = event.changes.firstOrNull { it.pressed } ?: continue
                if (down.type != PointerType.Touch && !event.buttons.isPrimaryPressed) continue
                val hold = viewConfiguration.noteeHoldMillis(down.type)
                val byFinger = down.type == PointerType.Touch
                var isStill = onLongPress != null && !down.isConsumed && event.changes.count { it.pressed } == 1
                if (isStill && shows()) startCue(down, hold)
                val onMoved = {
                    isStill = false
                    stopCue()
                }
                // A finger's is followed until it lifts; a mouse's until its hold ends, if it has not
                // lifted before (the pictures of the cue hold it where they want it: nothing opens then)
                val lifted = if (byFinger || noteeHoldCueFixed != null) Lifted(awaitStationaryRelease(down, onMoved)) else {
                    withTimeoutOrNull(hold) { Lifted(awaitStationaryRelease(down, onMoved)) }
                }
                val release = lifted?.release
                when {
                    lifted == null -> {
                        // Held to its end, the button still down. Still, and on a picture that opens,
                        // it opens now and the rest of the press is taken; else the press goes on as
                        // it was (the drag of a picture, the framing of a tile)
                        val opens = isStill && shows()
                        if (opens) {
                            endCueUnderTheLargeView()
                            onLongPress?.invoke(down.position)
                        } else {
                            stopCue()
                        }
                        awaitTheRestOfThePress(down, takes = opens)
                    }
                    release == null -> stopCue()
                    release.durationMillis >= hold && byFinger -> {
                        endCueUnderTheLargeView()
                        onLongPress?.invoke(release.up.position)
                    }
                    else -> {
                        stopCue()
                        if (release.durationMillis < hold) onTap?.invoke(release.up.position)
                    }
                }
            }
        }
    })

    fun update(key: Any?, onLongPress: ((Offset) -> Unit)?, onTap: ((Offset) -> Unit)?, shows: () -> Boolean) {
        val isAnother = key != this.key
        this.key = key
        this.onLongPress = onLongPress
        this.onTap = onTap
        this.shows = shows
        if (isAnother) {
            stopCue()
            pointer.resetPointerInputHandler()
        }
    }

    override fun onDetach() {
        cue = null
        shown = -1f
    }

    // The cue follows the time of the wall, as the hold does, one frame after the other
    private fun startCue(down: PointerInputChange, holdMillis: Long) {
        cue?.cancel()
        at = down.position
        byFinger = down.type == PointerType.Touch
        val pressed = TimeSource.Monotonic.markNow()
        cue = coroutineScope.launch {
            delay(CUE_DELAY_MILLIS)
            while (true) {
                val held = pressed.elapsedNow().inWholeMilliseconds - CUE_DELAY_MILLIS
                show(noteeHoldCueFixed ?: (held.toFloat() / (holdMillis - CUE_DELAY_MILLIS).coerceAtLeast(1)).coerceIn(0f, 1f))
                withFrameNanos { }
            }
        }
    }

    private fun stopCue() {
        cue?.cancel()
        cue = null
        show(-1f)
    }

    // The large view fades in over the picture: the cue stays whole under it, then goes
    private fun endCueUnderTheLargeView() {
        cue?.cancel()
        cue = null
        if (shown < 0f) return
        show(1f)
        cue = coroutineScope.launch {
            delay(CUE_AFTER_MILLIS)
            show(-1f)
        }
    }

    private fun show(value: Float) {
        if (value == shown) return
        shown = value
        noteeHoldCueProbe?.invoke(value)
    }

    override fun ContentDrawScope.draw() {
        val held = shown
        if (held < 0f) {
            drawContent()
            return
        }
        val colors = currentValueOf(LocalNoteeColors)
        when (noteeHoldCueLook) {
            NoteeHoldCueLook.Frame -> frameCue(held, colors)
            NoteeHoldCueLook.Ring -> {
                drawContent()
                ringCue(held, colors, at, byFinger)
            }
        }
    }
}

// What a press lifted with: its release if it stayed still, null if it moved or was taken
private class Lifted(val release: StationaryRelease?)

// The rest of a press held to its end, until it lifts. One that opened the large view is taken, in
// the first pass, so that nothing in the pane makes a drag of it; a new press, which the pane may be
// the first to hear of when the large view had the rest, ends it untouched
private suspend fun AwaitPointerEventScope.awaitTheRestOfThePress(down: PointerInputChange, takes: Boolean) {
    while (true) {
        val event = awaitPointerEvent(if (takes) PointerEventPass.Initial else PointerEventPass.Final)
        if (takes && event.type == PointerEventType.Press) return
        if (takes) event.changes.forEach { it.consume() }
        if (event.changes.none { it.id == down.id && it.pressed }) return
    }
}

// The Frame: the picture eases down inside its place, by a few dp on each side, and a line in the
// accent grows round it, in the room it leaves, from its top left corner the way a clock's hand goes
private fun ContentDrawScope.frameCue(held: Float, colors: NoteeColors) {
    val room = min(6.dp.toPx(), size.minDimension * 0.06f) * FastOutSlowInEasing.transform(held)
    scale((size.width - room * 2) / size.width, (size.height - room * 2) / size.height, pivot = center) { this@frameCue.drawContent() }
    val thick = 2.dp.toPx()
    val left = thick / 2
    val top = thick / 2
    val right = size.width - thick / 2
    val bottom = size.height - thick / 2
    val corner = min(CornerShapeInSize.toPx(), min(right - left, bottom - top) / 2)
    val round = Path().apply {
        moveTo(left + corner, top)
        lineTo(right - corner, top)
        arcTo(Rect(right - corner * 2, top, right, top + corner * 2), -90f, 90f, false)
        lineTo(right, bottom - corner)
        arcTo(Rect(right - corner * 2, bottom - corner * 2, right, bottom), 0f, 90f, false)
        lineTo(left + corner, bottom)
        arcTo(Rect(left, bottom - corner * 2, left + corner * 2, bottom), 90f, 90f, false)
        lineTo(left, top + corner)
        arcTo(Rect(left, top, left + corner * 2, top + corner * 2), 180f, 90f, false)
        close()
    }
    val measure = PathMeasure().apply { setPath(round, forceClosed = false) }
    val line = Path()
    measure.getSegment(0f, measure.length * held, line, startWithMoveTo = true)
    drawPath(line, colors.accent, style = Stroke(thick, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// The Ring: a small disc in the card's colour over the pointer (higher over a finger, which hides
// what is under it), kept inside the picture; round it a ring that fills in the accent from its
// top; whole, the disc is the accent and carries the two arrows of « Agrandir »
private fun DrawScope.ringCue(held: Float, colors: NoteeColors, at: Offset, byFinger: Boolean) {
    val radius = 15.dp.toPx()
    val edge = radius + 4.dp.toPx()
    val wanted = at - Offset(0f, (if (byFinger) 60.dp else 32.dp).toPx())
    val centre = Offset(
        if (size.width > edge * 2) wanted.x.coerceIn(edge, size.width - edge) else size.width / 2,
        if (size.height > edge * 2) wanted.y.coerceIn(edge, size.height - edge) else size.height / 2,
    )
    // It comes in the first tenth of the hold, growing a little
    val coming = (held / 0.1f).coerceIn(0f, 1f)
    val grown = radius * (0.8f + 0.2f * coming)
    val isWhole = held >= 1f
    drawCircle(Color.Black.copy(alpha = 0.10f * coming), grown + 1.5.dp.toPx(), centre + Offset(0f, 1.dp.toPx()))
    drawCircle((if (isWhole) colors.accent else colors.cardBg).copy(alpha = coming), grown, centre)
    val thick = 2.5.dp.toPx()
    val ring = grown - thick / 2 - 1.5.dp.toPx()
    if (!isWhole) {
        drawCircle(colors.menuBorder.copy(alpha = colors.menuBorder.alpha * coming), ring, centre, style = Stroke(thick))
        drawArc(
            colors.accent, startAngle = -90f, sweepAngle = 360f * held, useCenter = false,
            topLeft = centre - Offset(ring, ring), size = Size(ring * 2, ring * 2), style = Stroke(thick, cap = StrokeCap.Round),
        )
    } else {
        // The two arrows of « Agrandir », from one corner to the other
        val reach = 4.5.dp.toPx()
        val head = 4.dp.toPx()
        val stroke = 1.6.dp.toPx()
        val sign = colors.onAccent
        val top = centre + Offset(reach, -reach)
        val bottom = centre + Offset(-reach, reach)
        drawLine(sign, bottom, top, stroke, StrokeCap.Round)
        drawLine(sign, top, top - Offset(head, 0f), stroke, StrokeCap.Round)
        drawLine(sign, top, top + Offset(0f, head), stroke, StrokeCap.Round)
        drawLine(sign, bottom, bottom + Offset(head, 0f), stroke, StrokeCap.Round)
        drawLine(sign, bottom, bottom - Offset(0f, head), stroke, StrokeCap.Round)
    }
}
