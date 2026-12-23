package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.melanoxy.noteelus.core.designsystem.theme.BigIconSize
import com.melanoxy.noteelus.core.designsystem.theme.LocalNoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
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

// The cue is the Expand Badge: a floating disc by the press (above a finger on touch, near the
// pointer on desktop) showing the expand arrows immediately while an accent ring fills around it;
// whole, the disc flips to the accent colour with crisp white arrows to signal « ready / let go »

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

internal enum class NoteeHoldCueStyle {
    ExpandBadge,
    AroundCenterPlay,
}

// A long press on a picture, gif or video's poster (mouse) or a double tap (touch):
// - Mouse: held noteeHoldMillis without moving past slop opens at once with the hold cue, and only
//   if nothing inside consumed it.
// - Touch: when onTouchDoubleTap is supplied, a double tap opens the large view and a long press
//   is left completely untouched so touch long-press can open the context submenu (or drag the
//   picture) without any conflict.
internal fun Modifier.noteeLongPress(
    key: Any?,
    onLongPress: ((Offset) -> Unit)?,
    onTap: ((Offset) -> Unit)? = null,
    onTouchTap: ((Offset) -> Unit)? = null,
    onTouchDoubleTap: ((Offset) -> Unit)? = null,
    shows: () -> Boolean = { true },
    cueStyle: () -> NoteeHoldCueStyle = { NoteeHoldCueStyle.ExpandBadge },
): Modifier = if (onLongPress == null && onTap == null && onTouchTap == null && onTouchDoubleTap == null) this else this then NoteeHoldElement(key, onLongPress, onTap, onTouchTap, onTouchDoubleTap, shows, cueStyle)

private class NoteeHoldElement(
    val key: Any?,
    val onLongPress: ((Offset) -> Unit)?,
    val onTap: ((Offset) -> Unit)?,
    val onTouchTap: ((Offset) -> Unit)?,
    val onTouchDoubleTap: ((Offset) -> Unit)?,
    val shows: () -> Boolean,
    val cueStyle: () -> NoteeHoldCueStyle,
) : ModifierNodeElement<NoteeHoldNode>() {
    override fun create() = NoteeHoldNode(key, onLongPress, onTap, onTouchTap, onTouchDoubleTap, shows, cueStyle)
    override fun update(node: NoteeHoldNode) = node.update(key, onLongPress, onTap, onTouchTap, onTouchDoubleTap, shows, cueStyle)
    override fun equals(other: Any?) =
        other is NoteeHoldElement &&
            key == other.key &&
            onLongPress === other.onLongPress &&
            onTap === other.onTap &&
            onTouchTap === other.onTouchTap &&
            onTouchDoubleTap === other.onTouchDoubleTap &&
            shows === other.shows &&
            cueStyle === other.cueStyle
    override fun hashCode() = key.hashCode()
}

private class NoteeHoldNode(
    private var key: Any?,
    private var onLongPress: ((Offset) -> Unit)?,
    private var onTap: ((Offset) -> Unit)?,
    private var onTouchTap: ((Offset) -> Unit)?,
    private var onTouchDoubleTap: ((Offset) -> Unit)?,
    private var shows: () -> Boolean,
    private var cueStyle: () -> NoteeHoldCueStyle,
) : DelegatingNode(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    // How far the hold is, from 0 to 1, and -1 while no cue shows: read by the drawing alone
    private var shown by mutableFloatStateOf(-1f)
    // Where the press went down in the picture, and whether a finger's
    private var at = Offset.Zero
    private var byFinger = false
    private var cue: Job? = null

    private val pointer = delegate(SuspendingPointerInputModifierNode {
        var lastTouchTapUp = 0L
        var lastTouchTapAt = Offset.Unspecified
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if (event.type != PointerEventType.Press) continue
                val down = event.changes.firstOrNull { it.pressed } ?: continue
                if (down.type != PointerType.Touch && !event.buttons.isPrimaryPressed) continue
                val hold = viewConfiguration.noteeHoldMillis(down.type)
                val byFinger = down.type == PointerType.Touch
                val touchUsesDoubleTap = byFinger && onTouchDoubleTap != null
                var isStill = !touchUsesDoubleTap && onLongPress != null && !down.isConsumed && event.changes.count { it.pressed } == 1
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
                        lastTouchTapAt = Offset.Unspecified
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
                    release == null -> {
                        lastTouchTapAt = Offset.Unspecified
                        stopCue()
                    }
                    release.durationMillis >= hold && byFinger -> {
                        lastTouchTapAt = Offset.Unspecified
                        if (!touchUsesDoubleTap) {
                            endCueUnderTheLargeView()
                            onLongPress?.invoke(release.up.position)
                        } else {
                            stopCue()
                        }
                    }
                    else -> {
                        stopCue()
                        if (release.durationMillis < hold) {
                            if (touchUsesDoubleTap) {
                                val tapPos = release.up.position
                                val tapTime = release.up.uptimeMillis
                                val doubleTapSlop = maxOf(viewConfiguration.touchSlop * 2f, 48.dp.toPx())
                                val isDouble = lastTouchTapAt != Offset.Unspecified &&
                                    (tapPos - lastTouchTapAt).getDistance() <= doubleTapSlop &&
                                    tapTime - lastTouchTapUp < viewConfiguration.doubleTapTimeoutMillis
                                if (isDouble && shows()) {
                                    lastTouchTapAt = Offset.Unspecified
                                    onTouchDoubleTap?.invoke(tapPos)
                                } else {
                                    lastTouchTapUp = tapTime
                                    lastTouchTapAt = tapPos
                                    onTap?.invoke(tapPos)
                                    onTouchTap?.invoke(tapPos)
                                }
                            } else {
                                onTap?.invoke(release.up.position)
                                if (byFinger) onTouchTap?.invoke(release.up.position)
                            }
                        }
                    }
                }
            }
        }
    })

    fun update(
        key: Any?,
        onLongPress: ((Offset) -> Unit)?,
        onTap: ((Offset) -> Unit)?,
        onTouchTap: ((Offset) -> Unit)?,
        onTouchDoubleTap: ((Offset) -> Unit)?,
        shows: () -> Boolean,
        cueStyle: () -> NoteeHoldCueStyle,
    ) {
        val isAnother = key != this.key
        this.key = key
        this.onLongPress = onLongPress
        this.onTap = onTap
        this.onTouchTap = onTouchTap
        this.onTouchDoubleTap = onTouchDoubleTap
        this.shows = shows
        this.cueStyle = cueStyle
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
        drawContent()
        val held = shown
        if (held < 0f) return
        val colors = currentValueOf(LocalNoteeColors)
        when (cueStyle()) {
            NoteeHoldCueStyle.ExpandBadge -> expandBadgeCue(held, colors, at, byFinger)
            NoteeHoldCueStyle.AroundCenterPlay -> playRingCue(held, colors)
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
        val stillHeld = event.changes.any { it.id == down.id && it.pressed }
        if (takes && (stillHeld || event.type == PointerEventType.Release)) {
            event.changes.forEach { it.consume() }
        }
        if (!stillHeld) return
    }
}

// The Expand Badge: a floating disc near the press point showing the expand icon from the first
// frame, with a circular accent progress ring that fills clockwise and turns solid at completion
private fun DrawScope.expandBadgeCue(held: Float, colors: NoteeColors, at: Offset, byFinger: Boolean) {
    val progress = held.coerceIn(0f, 1f)
    val enter = FastOutSlowInEasing.transform((progress / 0.14f).coerceIn(0f, 1f))
    val isWhole = progress >= 1f

    val maxRadius = 19.dp.toPx()
    val baseRadius = min(maxRadius, (size.minDimension * 0.36f).coerceAtLeast(min(13.dp.toPx(), size.minDimension * 0.45f)))
    if (baseRadius <= 0f) return
    val scaleFactor = baseRadius / maxRadius
    val grown = baseRadius * (0.82f + 0.18f * enter)

    val edge = baseRadius + 6.dp.toPx() * scaleFactor
    val offsetY = (if (byFinger) 56.dp else 28.dp).toPx()
    val preferredY = at.y - offsetY
    val targetY = if (byFinger && preferredY < edge && at.y + offsetY + edge <= size.height) {
        at.y + offsetY
    } else {
        preferredY
    }
    val centre = Offset(
        if (size.width > edge * 2) at.x.coerceIn(edge, size.width - edge) else size.width / 2f,
        if (size.height > edge * 2) targetY.coerceIn(edge, size.height - edge) else size.height / 2f,
    )

    // Soft two-layer shadow so the badge reads cleanly over bright or dark media
    val outerShadowAlpha = (if (colors.isDark) 0.24f else 0.12f) * enter
    val innerShadowAlpha = (if (colors.isDark) 0.30f else 0.14f) * enter
    drawCircle(
        color = Color.Black.copy(alpha = outerShadowAlpha),
        radius = grown + 3.dp.toPx() * scaleFactor,
        center = centre + Offset(0f, 2.dp.toPx() * scaleFactor),
    )
    drawCircle(
        color = Color.Black.copy(alpha = innerShadowAlpha),
        radius = grown + 1.dp.toPx() * scaleFactor,
        center = centre + Offset(0f, 1.dp.toPx() * scaleFactor),
    )

    drawCircle(
        color = if (isWhole) colors.accent else colors.menuBg.copy(alpha = 0.95f * enter),
        radius = grown,
        center = centre,
    )

    if (!isWhole) {
        val borderStroke = 1.dp.toPx()
        drawCircle(
            color = colors.menuBorder.copy(alpha = colors.menuBorder.alpha * enter),
            radius = (grown - borderStroke / 2f).coerceAtLeast(1f),
            center = centre,
            style = Stroke(borderStroke),
        )
        val trackStroke = 2.4.dp.toPx() * scaleFactor
        val ringRadius = (grown - trackStroke / 2f - 2.dp.toPx() * scaleFactor).coerceAtLeast(1f)
        drawCircle(
            color = colors.accent.copy(alpha = 0.18f * enter),
            radius = ringRadius,
            center = centre,
            style = Stroke(trackStroke),
        )
        drawArc(
            color = colors.accent,
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            topLeft = centre - Offset(ringRadius, ringRadius),
            size = Size(ringRadius * 2f, ringRadius * 2f),
            style = Stroke(trackStroke, cap = StrokeCap.Round),
        )
    }

    // ArrowsDiagonal (⤢) in a 24×24 viewport, visible from the first frame
    val iconSize = 16.dp.toPx() * scaleFactor * (0.88f + 0.12f * enter)
    val unit = iconSize / 24f
    val iconOrigin = centre - Offset(iconSize / 2f, iconSize / 2f)
    val spread = 0.85f * FastOutSlowInEasing.transform(progress)
    val iconColor = if (isWhole) colors.onAccent else colors.icon.copy(alpha = enter)
    val iconStroke = Stroke(2.1f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun pt(vx: Float, vy: Float) = Offset(iconOrigin.x + vx * unit, iconOrigin.y + vy * unit)

    val iconPath = Path().apply {
        // Top-right arrow: shaft (14,10)->(20,4), head (16,4)->(20,4)->(20,8)
        moveTo(pt(14f + spread, 10f - spread).x, pt(14f + spread, 10f - spread).y)
        lineTo(pt(20f + spread, 4f - spread).x, pt(20f + spread, 4f - spread).y)
        moveTo(pt(16f + spread, 4f - spread).x, pt(16f + spread, 4f - spread).y)
        lineTo(pt(20f + spread, 4f - spread).x, pt(20f + spread, 4f - spread).y)
        lineTo(pt(20f + spread, 8f - spread).x, pt(20f + spread, 8f - spread).y)

        // Bottom-left arrow: shaft (10,14)->(4,20), head (8,20)->(4,20)->(4,16)
        moveTo(pt(10f - spread, 14f + spread).x, pt(10f - spread, 14f + spread).y)
        lineTo(pt(4f - spread, 20f + spread).x, pt(4f - spread, 20f + spread).y)
        moveTo(pt(8f - spread, 20f + spread).x, pt(8f - spread, 20f + spread).y)
        lineTo(pt(4f - spread, 20f + spread).x, pt(4f - spread, 20f + spread).y)
        lineTo(pt(4f - spread, 16f + spread).x, pt(4f - spread, 16f + spread).y)
    }
    drawPath(iconPath, iconColor, style = iconStroke)
}

// Around the centered 52.dp Play circle on idle videos: fills an accent progress ring cleanly
// around the existing Play disc instead of spawning a second floating badge next to it
private fun DrawScope.playRingCue(held: Float, colors: NoteeColors) {
    val progress = held.coerceIn(0f, 1f)
    val enter = FastOutSlowInEasing.transform((progress / 0.14f).coerceIn(0f, 1f))
    val isWhole = progress >= 1f

    val stroke = (if (isWhole) 3.4.dp else 3.dp).toPx()
    val desiredRadius = BigIconSize.toPx() / 2f + stroke / 2f + 1.5.dp.toPx()
    val maxFitRadius = (size.minDimension / 2f - stroke).coerceAtLeast(1f)
    val ringRadius = min(desiredRadius, maxFitRadius)

    drawCircle(
        color = Color.Black.copy(alpha = (if (colors.isDark) 0.34f else 0.22f) * enter),
        radius = ringRadius,
        center = center,
        style = Stroke(stroke + 2.dp.toPx()),
    )

    if (!isWhole) {
        drawCircle(
            color = Color.White.copy(alpha = 0.28f * enter),
            radius = ringRadius,
            center = center,
            style = Stroke(stroke),
        )
        drawArc(
            color = colors.accent.copy(alpha = enter),
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            topLeft = center - Offset(ringRadius, ringRadius),
            size = Size(ringRadius * 2f, ringRadius * 2f),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    } else {
        drawCircle(
            color = colors.accent,
            radius = ringRadius,
            center = center,
            style = Stroke(stroke),
        )
    }
}
