package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureRatios
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FullWindow
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultElevation
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_large_close
import noteelus.composeapp.generated.resources.composition_large_next
import noteelus.composeapp.generated.resources.composition_large_previous
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_video_full_window
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// The two looks of the large view, drawn for the owner to choose between
// (docs/design/pictures-large.md, « The two looks of 15 November »):
// Stage: the picture alone on the theme's backdrop, its legend and « 2 / 7 » in one calm line under
//   it; with a mouse, the close button and the arrows go once the pointer rests and come back as it moves
// Strip: the same stage over a strip of the note's pictures, gifs and videos, to jump between them;
//   the strip holds « 2 / 7 » and its controls stay
internal enum class NoteeLargeLook { Stage, Strip }

// The look shown: the one switch between the two
internal var noteeLargeLook = NoteeLargeLook.Stage

// How far a picture zooms past the larger of its fit and its 100 %
private const val MAX_ZOOM_PAST = 4f

// A small picture grows to fill the stage only so far: a pixel of the file is never wider than this
// many dp, past which it is a blur
private const val MAX_FIT_DP_PER_PIXEL = 2f

// A finger's swipe that goes to the next one, or down that closes, past this
private val SwipeReach = 72.dp

// The picture's corners, the pane's own; its shadow
private val FrameRadius = CornerShapeInSize
private val FrameElevation = 14.dp

// A video's bar under its picture, and the gap between them
private val VideoBarHeight = 40.dp
private val VideoBarGap = 10.dp

// The round controls: the arrows, the close button, and how far they stand from the window's edge
private val ArrowSize = 40.dp
private val CloseSize = 36.dp
private val ControlInset = 18.dp

// The strip of the Strip look
private val StripThumb = 48.dp
private val StripPadding = 8.dp
private val StripGap = 6.dp
private val StripBottom = 16.dp
private val StripRadius = 14.dp
private val StripFade = 28.dp

// It comes and goes in a short fade, the picture growing a little; one picture follows another in a
// shorter one. The pointer at rest this long, the Stage look's controls go
private const val COME_MILLIS = 180
private const val GO_MILLIS = 130
private const val NEXT_MILLIS = 150
private const val REST_MILLIS = 2600L

// The large view of the one the viewer shows, over the whole window: nothing is composed while it is
// closed. Its backdrop is the theme's own (light in the light theme, dark in the dark one). Esc, Back,
// a click beside the picture or the close button close it; ← and →, the arrows, the strip or a
// finger's swipe go through the note's pictures, gifs and videos. A video it leaves is paused
@Composable
internal fun NoteeLargeView(viewer: NoteeLargeViewer, isTouch: Boolean) {
    val entry = viewer.shownEntry ?: return
    val at = viewer.shown ?: return
    NoteeFullWindow(onClose = viewer::close) {
        // What it shows plays as itself: the pane's gifs and videos under it hold still
        CompositionLocalProvider(LocalNoteeLargeViewer provides null) {
            NoteeLargeContent(viewer, entry, at, isTouch)
        }
    }
}

// The zoom of a picture: 1 shows it whole as large as fits; offset moves it from the middle
@Stable
private class NoteeLargeZoom {
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    // The width of the largest picture decoded, in pixels: its 100 %, once the file is read at its size
    var sourceWidth by mutableFloatStateOf(0f)
    var isOneToOne by mutableStateOf(false)
    // Where the picture is at its fit, in the stage, and the stage's size
    var box = Rect.Zero
    var stage = Size.Zero
    // A finger's swipe at the fit, as it goes
    var swipe by mutableStateOf(Offset.Zero)

    val oneToOne: Float get() = if (sourceWidth > 0f && box.width > 0f) sourceWidth / box.width else 1f
    val isZoomed: Boolean get() = scale > 1.01f || scale < 0.99f

    // The picture as it shows now, in the stage
    val shown: Rect
        get() {
            val centre = box.center + offset
            return Rect(centre.x - box.width * scale / 2, centre.y - box.height * scale / 2, centre.x + box.width * scale / 2, centre.y + box.height * scale / 2)
        }

    fun zoomTo(target: Float, around: Offset) {
        val low = min(1f, oneToOne)
        val high = max(1f, oneToOne) * MAX_ZOOM_PAST
        val next = target.coerceIn(low, high)
        if (next == scale) return
        val centre = box.center
        // The point of the picture under around stays under it
        offset = around - centre - (around - centre - offset) * (next / scale)
        scale = next
        isOneToOne = false
        offset = clamped(offset)
    }

    fun panBy(by: Offset) {
        offset = clamped(offset + by)
    }

    fun fit() {
        scale = 1f
        offset = Offset.Zero
        isOneToOne = false
    }

    // A picture larger than the stage never leaves a gap at an edge; a smaller one stays in its middle
    private fun clamped(wanted: Offset): Offset {
        fun axis(wanted: Float, centre: Float, side: Float, room: Float): Float {
            val half = side * scale / 2
            return if (half * 2 <= room) 0f else wanted.coerceIn(room - half - centre, half - centre)
        }
        return Offset(axis(wanted.x, box.center.x, box.width, stage.width), axis(wanted.y, box.center.y, box.height, stage.height))
    }
}

// Where the stage put its picture, for the arrows beside it: they stand at the picture's middle, not
// the window's, which the legend under the picture takes it off
@Stable
private class NoteeLargePlace {
    var centreY by mutableFloatStateOf(0f)
}

@Composable
private fun NoteeLargeContent(viewer: NoteeLargeViewer, entry: NoteeLargeEntry, at: Int, isTouch: Boolean) {
    val colors = Notee.colors
    val look = noteeLargeLook
    val focus = remember { FocusRequester() }
    val count = viewer.entries.size
    val label = stringResource(Res.string.composition_large_view)
    // The one shown is known by its block and rank: the pane built again (a sync, the editor beside
    // it) gives new entries for the same one, which keep its zoom, its gestures and its video playing
    val shownAt = entry.itemKey to entry.index
    val zoom = remember(shownAt) { NoteeLargeZoom() }
    val place = remember { NoteeLargePlace() }
    // The side the one shown comes from: 0 for the one it opened on
    val last = remember { intArrayOf(at) }
    val from = remember(shownAt) { (at - last[0]).coerceIn(-1, 1).also { last[0] = at } }

    // It comes in a short fade and goes in a shorter one, never a jump. The frames' clock may stand
    // still (a window that draws nothing, a test): the time of the wall then ends each of them. What
    // closes it from outside (a lock, another note) takes it out at once, with no fade
    val coming = remember { Animatable(0f) }
    var isLeaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        withTimeoutOrNull(COME_MILLIS + 200L) { coming.animateTo(1f, tween(COME_MILLIS, easing = FastOutSlowInEasing)) }
        if (!isLeaving) coming.snapTo(1f)
    }
    val leave: () -> Unit = {
        if (!isLeaving) {
            isLeaving = true
            scope.launch {
                withTimeoutOrNull(GO_MILLIS + 120L) { coming.animateTo(0f, tween(GO_MILLIS)) }
                viewer.close()
            }
        }
    }
    val go: (Int) -> Unit = { by -> if (!isLeaving) viewer.go(by) }

    // The Stage look's controls go once the pointer rests, unless it rests on one of them, and come
    // back as it moves or as a key goes to the next one. A finger has no pointer: its close button stays
    var awake by remember { mutableIntStateOf(0) }
    var overControls by remember { mutableIntStateOf(0) }
    var isAtRest by remember { mutableStateOf(false) }
    val rests = look == NoteeLargeLook.Stage && !isTouch
    // Read as a flow, not in the composition: a pointer that moves composes nothing here
    LaunchedEffect(rests) {
        snapshotFlow { awake to (overControls > 0) }.collectLatest { (_, isOver) ->
            isAtRest = false
            if (rests && !isOver) {
                delay(REST_MILLIS)
                isAtRest = true
            }
        }
    }
    val controlsAlpha by animateFloatAsState(if (isAtRest) 0f else 1f, tween(if (isAtRest) 400 else 120))
    // The arrow a held key goes by is lit as under the pointer
    var keyed by remember { mutableIntStateOf(0) }

    // The keys stay with the view as it goes from one to the next: an arrow that goes takes no focus with it
    LaunchedEffect(at) { runCatching { focus.requestFocus() } }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true, onBackCompleted = { leave() })
    // A video it leaves, for another one or closed, stops where it is
    DisposableEffect(shownAt) {
        // The one it showed when it came, not the next one the view already composes
        val left = entry
        onDispose {
            if (left.kind == NoteeLargeKind.Video) {
                val playing = left.uiState.playback.value?.takeIf { it.path == left.file.path && it.isPlaying }
                if (playing != null) left.uiState.onPlayOrPause(left.file)
            }
        }
    }

    val hasStrip = look == NoteeLargeLook.Strip && count > 1
    val stripHeight = StripThumb + StripPadding * 2
    val margins = remember(isTouch, hasStrip) {
        StageMargins(
            side = if (isTouch) 12.dp else ArrowSize + ControlInset * 2,
            // A finger's close button has a band of its own at the top; a mouse's stands in the side margin
            top = if (isTouch) 56.dp else 28.dp,
            bottom = if (hasStrip) StripBottom + stripHeight + 12.dp else if (isTouch) 20.dp else 24.dp,
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = coming.value }
            .background(colors.windowBg)
            .semantics { contentDescription = label }
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                val isOurs = event.key == Key.Escape || event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                if (event.type != KeyEventType.KeyDown) {
                    if (isOurs) keyed = 0
                    return@onPreviewKeyEvent isOurs
                }
                when (event.key) {
                    Key.Escape -> leave()
                    Key.DirectionLeft -> { keyed = -1; awake++; go(-1) }
                    Key.DirectionRight -> { keyed = 1; awake++; go(1) }
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    // A pointer that went somewhere, pressed or turned the wheel wakes the controls;
                    // the move the window sends itself when what is under a still pointer changes does not
                    var wasAt = Offset.Unspecified
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val isAt = event.changes.firstOrNull()?.position ?: continue
                        val wakes = when (event.type) {
                            PointerEventType.Press, PointerEventType.Scroll -> true
                            PointerEventType.Move -> isAt != wasAt
                            else -> false
                        }
                        wasAt = isAt
                        if (wakes) awake++
                    }
                }
            }
    ) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // The stage is the whole window: the clicks beside the picture, up to its edges, close it.
            // Each one in a stage of its own: nothing of the one before (its decoded picture, its
            // proportions) shows for a frame in the next
            key(entry.itemKey, entry.index) {
                NoteeLargeStage(
                    entry, zoom, place, margins,
                    counter = if (count > 1 && !hasStrip) "${at + 1} / $count" else null,
                    from = from,
                    coming = { coming.value },
                    onSwipe = go,
                    onClose = leave,
                )
            }
            val onOver: (Int) -> Unit = { by -> overControls = (overControls + by).coerceAtLeast(0) }
            // The arrows, beside the picture and at its middle: none before the first nor after the
            // last. A finger swipes
            if (!isTouch && count > 1) {
                val half = with(LocalDensity.current) { (ArrowSize / 2).toPx() }
                if (at > 0) LargeButton(
                    LargeGlyph.Previous, stringResource(Res.string.composition_large_previous), ArrowSize, isTouch, isKeyed = keyed < 0, onOver = onOver,
                    modifier = Modifier.align(Alignment.TopStart).offset { IntOffset(ControlInset.roundToPx(), (place.centreY - half).roundToInt()) }.graphicsLayer { alpha = controlsAlpha },
                ) { go(-1) }
                if (at < count - 1) LargeButton(
                    LargeGlyph.Next, stringResource(Res.string.composition_large_next), ArrowSize, isTouch, isKeyed = keyed > 0, onOver = onOver,
                    modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(-ControlInset.roundToPx(), (place.centreY - half).roundToInt()) }.graphicsLayer { alpha = controlsAlpha },
                ) { go(1) }
            }
            // The close button, at the top right: in the side margin with a mouse, in its band with a finger
            LargeButton(
                LargeGlyph.Close, stringResource(Res.string.composition_large_close), CloseSize, isTouch, onOver = onOver,
                modifier = Modifier.align(Alignment.TopEnd)
                    .padding(top = if (isTouch) 6.dp else 14.dp, end = if (isTouch) 6.dp else ControlInset + (ArrowSize - CloseSize) / 2)
                    .graphicsLayer { alpha = controlsAlpha },
                onClick = leave,
            )
            if (hasStrip) LargeStrip(
                viewer, at, isTouch,
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = StripBottom),
            )
        }
    }
}

// The picture, gif or video as large as fits the stage, under it a video's bar and one line: its
// legend, and « 2 / 7 » where no strip holds it; the whole in the middle of the window. A click
// beside the picture closes; a double click on a picture or a gif goes from the fit to its 100 % and
// back; the wheel and a pinch zoom, a drag moves it once zoomed; at the fit a finger's swipe goes to
// the next one, or down closes
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteeLargeStage(
    entry: NoteeLargeEntry,
    zoom: NoteeLargeZoom,
    place: NoteeLargePlace,
    margins: StageMargins,
    counter: String?,
    from: Int,
    coming: () -> Float,
    onSwipe: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val colors = Notee.colors
    val file = entry.file
    val isVideo = entry.kind == NoteeLargeKind.Video
    // The whole file, turned as the note says, never cropped
    val whole = remember(file.look.rotation) { NoteePictureLook(rotation = file.look.rotation) }
    var pictureRatio by remember(file.path) { mutableStateOf(NoteePictureRatios[file.path]) }
    var poster by remember(file.path) { mutableStateOf<VideoPoster?>(null) }
    val density = LocalDensity.current
    if (isVideo) {
        val width = with(density) { 1600.dp.roundToPx() }
        LaunchedEffect(file.path) { poster = entry.uiState.posterOf(file, width) }
    }
    val ratio = if (isVideo) {
        poster?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() } ?: (16 / 9f)
    } else {
        val natural = pictureRatio ?: (4 / 3f)
        if (file.look.rotation % 180 == 0) natural else 1f / natural
    }
    val swipeReach = with(density) { SwipeReach.toPx() }
    val currentSwipe by rememberUpdatedState(onSwipe)
    val currentClose by rememberUpdatedState(onClose)
    val playback by entry.uiState.playback.collectAsStateWithLifecycle()
    val own = playback?.takeIf { it.path == file.path }
    val shownAt = entry.itemKey to entry.index
    val latest by rememberUpdatedState(entry)
    // One that follows another comes from its side in a short fade; the one it opened on comes with the view
    val arriving = remember { Animatable(if (from == 0) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (from != 0) {
            withTimeoutOrNull(NEXT_MILLIS + 200L) { arriving.animateTo(1f, tween(NEXT_MILLIS, easing = FastOutSlowInEasing)) }
            arriving.snapTo(1f)
        }
    }
    val slide = with(density) { 20.dp.toPx() }
    // The line under the picture goes while it is zoomed: the picture then covers its place
    val underAlpha by animateFloatAsState(if (zoom.scale > 1.01f) 0f else 1f, tween(120))

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            // The wheel zooms around the pointer, and the pane under it does not scroll
            .pointerInput(shownAt) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type != PointerEventType.Scroll || isVideo) continue
                        val change = event.changes.firstOrNull() ?: continue
                        zoom.zoomTo(zoom.scale * exp(-change.scrollDelta.y * 0.15f), change.position)
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            // Two fingers zoom; one moves a zoomed picture, or swipes at the fit; a mouse drags a zoomed one
            .pointerInput(shownAt) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val byFinger = down.type == PointerType.Touch
                    var isGesture = false
                    var moved = Offset.Zero
                    var swiped = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed == 0) break
                        val change = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (!isGesture) {
                            moved += pan
                            if (moved.getDistance() > viewConfiguration.touchSlop || change != 1f) isGesture = true
                        }
                        if (!isGesture) continue
                        when {
                            !isVideo && (pressed > 1 || zoom.isZoomed) -> {
                                if (change != 1f) zoom.zoomTo(zoom.scale * change, event.calculateCentroid())
                                zoom.panBy(pan)
                            }
                            byFinger -> {
                                swiped = true
                                zoom.swipe += pan
                            }
                        }
                        event.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() }
                    }
                    if (swiped) {
                        val swipe = zoom.swipe
                        zoom.swipe = Offset.Zero
                        when {
                            abs(swipe.x) > swipeReach && abs(swipe.x) > abs(swipe.y) -> currentSwipe(if (swipe.x < 0) 1 else -1)
                            swipe.y > swipeReach && swipe.y > abs(swipe.x) -> currentClose()
                        }
                    }
                }
            }
            .noteeClicks(
                key = shownAt,
                onClick = { position ->
                    val isOnIt = zoom.shown.contains(position)
                    when {
                        !isOnIt -> currentClose()
                        isVideo -> latest.uiState.onPlayOrPause(latest.file)
                    }
                },
                onDoubleClick = { position ->
                    if (zoom.isZoomed) zoom.fit() else {
                        val target = if (abs(zoom.oneToOne - 1f) < 0.05f) 2f else zoom.oneToOne
                        zoom.zoomTo(target, position)
                        zoom.isOneToOne = true
                    }
                },
                isDoubleClickOn = { position -> !isVideo && zoom.shown.contains(position) },
            ),
        content = {
            // The picture, at its fit, moved and zoomed by its layer: the pane's round corners, as
            // round zoomed as at the fit, a soft shadow as the app's dialogs have, and a hairline
            // inside its edge, as thin zoomed as at the fit, so that a white picture still reads as
            // one on the light backdrop. Shadow and hairline only once its proportions are known:
            // before, the box is a guess
            val edge = colors.menuBorder
            val isKnown = if (isVideo) poster != null else pictureRatio != null
            Box(
                Modifier.graphicsLayer {
                    val grows = 0.96f + 0.04f * coming()
                    scaleX = zoom.scale * grows
                    scaleY = zoom.scale * grows
                    translationX = zoom.offset.x + zoom.swipe.x + (1f - arriving.value) * from * slide
                    translationY = zoom.offset.y + zoom.swipe.y.coerceAtLeast(0f)
                    alpha = (if (zoom.swipe.y > 0f) (1f - zoom.swipe.y / (swipeReach * 4)).coerceIn(0.3f, 1f) else 1f) * arriving.value
                    shape = RoundedCornerShape(FrameRadius.toPx() / zoom.scale)
                    clip = true
                    if (isKnown) {
                        shadowElevation = FrameElevation.toPx()
                        ambientShadowColor = Color.Black.copy(alpha = 0.5f)
                        spotShadowColor = Color.Black.copy(alpha = 0.5f)
                    }
                }.drawWithContent {
                    drawContent()
                    if (!isKnown) return@drawWithContent
                    val width = 1.dp.toPx() / zoom.scale
                    val radius = (FrameRadius.toPx() / zoom.scale - width / 2).coerceAtLeast(0f)
                    drawRoundRect(edge, topLeft = Offset(width / 2, width / 2), size = Size(size.width - width, size.height - width), cornerRadius = CornerRadius(radius), style = Stroke(width))
                }
            ) {
                if (isVideo) LargeVideoPicture(entry, poster, own) else NoteePicture(
                    path = file.path,
                    look = whole,
                    fill = true,
                    modifier = Modifier.fillMaxSize(),
                    onSize = { size ->
                        if (size.width > 0f && size.height > 0f) pictureRatio = size.width / size.height
                        val across = if (file.look.rotation % 180 == 0) size.width else size.height
                        if (across > zoom.sourceWidth) zoom.sourceWidth = across
                    },
                    original = zoom.scale > 1.01f || zoom.isOneToOne,
                    placeholderColor = Color.Transparent,
                )
            }
            // A video's bar, as wide as its picture
            Box(Modifier.graphicsLayer { alpha = underAlpha * arriving.value }) {
                if (isVideo) LargeVideoBar(entry, own, poster)
            }
            // The one line under it: the legend, then where it is among the note's. A legend too
            // long for the line takes two or three, and « 2 / 7 » goes under it
            FlowRow(
                modifier = Modifier.padding(top = 14.dp).graphicsLayer { alpha = underAlpha * arriving.value },
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (file.alt.isNotBlank()) Text(
                    text = file.alt,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
                )
                if (counter != null) LargeCounter(counter)
            }
        },
    ) { measurables, constraints ->
        val stageWidth = constraints.maxWidth
        val stageHeight = constraints.maxHeight
        val side = margins.side.roundToPx()
        val top = margins.top.roundToPx()
        val bottom = margins.bottom.roundToPx()
        val across = (stageWidth - side * 2).coerceAtLeast(1)
        val under = measurables[2].measure(Constraints(maxWidth = min(across, 640.dp.roundToPx())))
        val barRoom = if (isVideo) VideoBarGap.roundToPx() + VideoBarHeight.roundToPx() else 0
        val room = Size(across.toFloat(), (stageHeight - top - bottom - barRoom - under.height).coerceAtLeast(1).toFloat())
        // As large as fits, at its own proportions; a small picture no larger than reads well
        var fitWidth = min(room.width, room.height * ratio)
        if (!isVideo && zoom.sourceWidth > 0f) fitWidth = min(fitWidth, zoom.sourceWidth * MAX_FIT_DP_PER_PIXEL * density.density)
        val width = fitWidth.roundToInt().coerceAtLeast(1)
        val height = (fitWidth / ratio).roundToInt().coerceAtLeast(1)
        val picture = measurables[0].measure(Constraints.fixed(width, height))
        val barWidth = width.coerceIn(min(across, 260.dp.roundToPx()), min(across, 560.dp.roundToPx()).coerceAtLeast(1))
        val bar = measurables[1].measure(if (isVideo) Constraints.fixed(barWidth, VideoBarHeight.roundToPx()) else Constraints())
        // The picture and what is under it, as one, in the middle of the window; between the top
        // margin and the bottom one when they are too tall for that
        val tall = height + barRoom + under.height
        val y = ((stageHeight - tall) / 2).coerceAtMost(stageHeight - bottom - tall).coerceAtLeast(top)
        val x = (stageWidth - width) / 2
        zoom.box = Rect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat())
        zoom.stage = Size(stageWidth.toFloat(), stageHeight.toFloat())
        place.centreY = y + height / 2f
        layout(stageWidth, stageHeight) {
            picture.place(x, y)
            if (isVideo) bar.place((stageWidth - bar.width) / 2, y + height + VideoBarGap.roundToPx())
            under.place((stageWidth - under.width) / 2, y + height + barRoom)
        }
    }
}

// Between the stage's edges and the picture: at the sides, for the arrows, at the top, for a
// finger's close button, and at the bottom, for the strip
internal class StageMargins(val side: Dp, val top: Dp, val bottom: Dp)

// « 2 / 7 », in the muted colour, its digits as wide as each other so that it does not move as they change
@Composable
private fun LargeCounter(text: String) {
    Text(
        text = text,
        color = Notee.colors.textMuted,
        maxLines = 1,
        softWrap = false,
        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
    )
}

// A video's picture: playing, its pictures; else its first one, with the pane's round play mark
@Composable
private fun LargeVideoPicture(entry: NoteeLargeEntry, poster: VideoPoster?, own: NoteePlayback?) {
    val colors = Notee.colors
    val video = own?.video
    val picture = poster?.picture
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        when {
            video != null -> video.Picture(Modifier.fillMaxSize())
            picture != null -> Image(bitmap = picture, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        if (own?.isPlaying != true) Box(
            Modifier.size(56.dp).shadow(DefaultElevation * 2, CircleShape).clip(CircleShape).background(colors.cardBg.copy(alpha = 0.92f), CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button) { entry.uiState.onPlayOrPause(entry.file) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(Res.string.composition_audio_play), tint = colors.icon, modifier = Modifier.size(30.dp))
        }
    }
}

// Under a video, a card as wide as its picture: play or pause, where it is along its length, and the
// system's player
@Composable
private fun LargeVideoBar(entry: NoteeLargeEntry, own: NoteePlayback?, poster: VideoPoster?) {
    val colors = Notee.colors
    val isPlaying = own?.isPlaying == true
    val length = own?.durationMillis?.takeIf { it > 0 } ?: poster?.durationMillis?.takeIf { it > 0 }
    val position = if (own?.hasEnded == true) 0L else own?.positionMillis ?: 0L
    val shape = RoundedCornerShape(VideoBarHeight / 2)
    val times = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
    Row(
        // A press on the bar is the bar's: beside its buttons it does nothing, and closes nothing
        Modifier.fillMaxSize().background(colors.cardBg, shape).border(1.dp, colors.borderSoft, shape).pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        }.padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(
            if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
            stringResource(if (isPlaying) Res.string.composition_audio_pause else Res.string.composition_audio_play),
        ) { entry.uiState.onPlayOrPause(entry.file) }
        if (length != null) Text(noteeTimeOf(position), Modifier.padding(start = 4.dp), color = colors.text, maxLines = 1, softWrap = false, style = times)
        // Where it is along its length, in the accent: it shows, it does not move the video
        val track = colors.borderSoft
        val done = colors.accent
        val part = if (length != null) (position / length.toFloat()).coerceIn(0f, 1f) else 0f
        Canvas(Modifier.weight(1f).padding(horizontal = 12.dp).height(VideoBarHeight)) {
            val y = size.height / 2
            val thick = 3.dp.toPx()
            drawLine(track, Offset(thick / 2, y), Offset(size.width - thick / 2, y), thick, StrokeCap.Round)
            if (part > 0f) drawLine(done, Offset(thick / 2, y), Offset(thick / 2 + (size.width - thick) * part, y), thick, StrokeCap.Round)
        }
        if (length != null) Text(noteeTimeOf(length), Modifier.padding(end = 4.dp), color = colors.textMuted, maxLines = 1, softWrap = false, style = times)
        BarIcon(NoteeIconPack.FullWindow, stringResource(Res.string.composition_video_full_window)) { entry.uiState.onFullWindow(entry.file) }
    }
}

// A button of a video's bar: its icon, on a soft disc under the pointer and while it is held
@Composable
private fun BarIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = Notee.colors
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    val isPressed by interactions.collectIsPressedAsState()
    val disc by animateColorAsState(if (isPressed) colors.menuLit.copy(alpha = colors.menuLit.alpha * 2) else if (isHovered) colors.menuLit else Color.Transparent, tween(100))
    Box(
        Modifier.size(VideoBarHeight - 4.dp).pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(30.dp).background(disc, CircleShape))
        Icon(icon, contentDescription = null, tint = colors.icon, modifier = Modifier.size(18.dp))
    }
}

private enum class LargeGlyph { Previous, Next, Close }

// A round control of the large view, in the family of the pane's: the card's colour with a soft rim
// and a soft shadow at rest; the accent under the pointer, and under the key that does what it does;
// held, the accent a shade darker and the disc a little smaller. Its sign is drawn here, a chevron or
// a cross of one stroke, in the middle of the disc. A target of 44 dp under a finger
@Composable
private fun LargeButton(
    glyph: LargeGlyph,
    label: String,
    size: Dp,
    isTouch: Boolean,
    modifier: Modifier = Modifier,
    isKeyed: Boolean = false,
    onOver: (Int) -> Unit = {},
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    val isPressed by interactions.collectIsPressedAsState()
    val over by rememberUpdatedState(onOver)
    // Counted in as the pointer comes over it and out as it leaves, or as the control itself goes
    val wasHovered = isHovered
    DisposableEffect(wasHovered) {
        if (wasHovered) over(1)
        onDispose { if (wasHovered) over(-1) }
    }
    val isLit = isHovered || isPressed || isKeyed
    val isHeld = isPressed || isKeyed
    val disc by animateColorAsState(if (isLit) colors.accent else colors.cardBg, tween(120))
    val sign by animateColorAsState(if (isLit) colors.onAccent else colors.icon, tween(120))
    val rim by animateColorAsState(if (isLit) Color.Transparent else colors.borderSoft, tween(120))
    val shade by animateFloatAsState(if (isHeld) 0.14f else 0f, tween(90))
    val scale by animateFloatAsState(if (isHeld) 0.92f else 1f, tween(90))
    val target = if (isTouch) max(size.value, NoteeTouchTarget.value).dp else size
    Box(
        modifier.size(target).pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier.size(size)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .shadow(DefaultElevation, CircleShape)
                .background(disc, CircleShape)
                .border(1.dp, rim, CircleShape)
        ) {
            if (shade > 0f) drawCircle(Color.Black.copy(alpha = shade))
            val stroke = Stroke(1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val reach = 4.5.dp.toPx()
            when (glyph) {
                LargeGlyph.Close -> {
                    drawLine(sign, center + Offset(-reach, -reach), center + Offset(reach, reach), stroke.width, StrokeCap.Round)
                    drawLine(sign, center + Offset(reach, -reach), center + Offset(-reach, reach), stroke.width, StrokeCap.Round)
                }
                else -> {
                    // A chevron twice as tall as it is deep, its point toward where it goes
                    val way = if (glyph == LargeGlyph.Previous) -1f else 1f
                    val deep = 3.dp.toPx()
                    val tall = 6.dp.toPx()
                    drawPath(Path().apply {
                        moveTo(center.x - way * deep, center.y - tall)
                        lineTo(center.x + way * deep, center.y)
                        lineTo(center.x - way * deep, center.y + tall)
                    }, sign, style = stroke)
                }
            }
        }
    }
}

// The Strip look's strip, at the bottom of the window: « 2 / 7 », then the note's pictures, gifs and
// videos in their order, each a small square; the one shown is ringed in the accent, the others
// stand back until the pointer is over them; a click or a tap goes to it. A strip longer than the
// window scrolls, the one shown kept in its middle
@Composable
private fun LargeStrip(viewer: NoteeLargeViewer, at: Int, isTouch: Boolean, modifier: Modifier = Modifier) {
    val colors = Notee.colors
    val entries = viewer.entries
    val shape = RoundedCornerShape(StripRadius)
    val list = rememberLazyListState()
    val thumb = with(LocalDensity.current) { StripThumb.roundToPx() }
    LaunchedEffect(at) {
        val across = list.layoutInfo.viewportSize.width
        if (across <= 0) return@LaunchedEffect
        val offset = -(across - thumb) / 2
        withTimeoutOrNull(400L) { list.animateScrollToItem(at, offset) }
        list.scrollToItem(at, offset)
    }
    Row(
        modifier.shadow(DefaultElevation * 2, shape).background(colors.cardBg, shape).border(1.dp, colors.borderSoft, shape)
            // A press on the strip is the strip's: between two of its squares it closes nothing
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .padding(StripPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(start = 6.dp, end = 12.dp)) { LargeCounter("${at + 1} / ${entries.size}") }
        Box(Modifier.padding(end = StripPadding).width(1.dp).height(StripThumb - 16.dp).background(colors.borderSoft))
        val fade = with(LocalDensity.current) { StripFade.toPx() }
        LazyRow(
            state = list,
            horizontalArrangement = Arrangement.spacedBy(StripGap),
            modifier = Modifier.widthIn(max = 720.dp)
                // Its squares fade into the card at the side where there are more of them
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (list.canScrollBackward) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, fade), size = Size(fade, size.height), blendMode = BlendMode.DstIn)
                    if (list.canScrollForward) drawRect(
                        Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - fade, size.width),
                        topLeft = Offset(size.width - fade, 0f), size = Size(fade, size.height), blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            itemsIndexed(entries, key = { _, entry -> entry.itemKey + "/" + entry.index }) { index, entry ->
                LargeStripThumb(entry, index, entries.size, isShown = index == at, isTouch = isTouch) { viewer.open(entry.itemKey, entry.index) }
            }
        }
    }
}

@Composable
private fun LargeStripThumb(entry: NoteeLargeEntry, index: Int, count: Int, isShown: Boolean, isTouch: Boolean, onClick: () -> Unit) {
    val colors = Notee.colors
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    val isPressed by interactions.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (isShown || isHovered || isPressed) 1f else 0.55f, tween(120))
    val inset by animateFloatAsState(if (isShown) 3.5f else if (isPressed) 1.5f else 0f, tween(120))
    val ring by animateColorAsState(if (isShown) colors.accent else Color.Transparent, tween(120))
    val outer = RoundedCornerShape(CornerShapeInSize)
    val file = entry.file
    val label = file.alt.ifBlank { "${index + 1} / $count" }
    Box(
        Modifier.size(StripThumb).pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .border(2.dp, ring, outer)
            .padding(inset.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape((CornerShapeInSize.value - inset).coerceAtLeast(2f).dp))
            .background(colors.insetBg),
        contentAlignment = Alignment.Center,
    ) {
        if (entry.kind == NoteeLargeKind.Video) {
            val poster by produceState<VideoPoster?>(null, file.path) { value = entry.uiState.posterOf(file, 320) }
            Box(Modifier.fillMaxSize().background(Color.Black))
            poster?.picture?.let { Image(bitmap = it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Box(Modifier.size(20.dp).background(colors.cardBg.copy(alpha = 0.92f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = colors.icon, modifier = Modifier.size(14.dp))
            }
        } else {
            val whole = remember(file.look.rotation) { NoteePictureLook(rotation = file.look.rotation) }
            // A gif holds still in the strip: it plays above, once it is the one shown
            NoteePicture(path = file.path, look = whole, fill = true, modifier = Modifier.fillMaxSize(), animates = false, placeholderColor = Color.Transparent)
        }
    }
}
