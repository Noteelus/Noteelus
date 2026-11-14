package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.key
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureRatios
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowRight
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FullWindow
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallTextSize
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

// The look of the large view: the one built, a dark scrim in both themes with glass controls, or the
// one drawn for the owner to compare, the theme's own background with the pane's round controls
internal enum class NoteeLargeLook { Dark, Theme }

internal val LocalNoteeLargeLook = staticCompositionLocalOf { NoteeLargeLook.Dark }

// How far a picture zooms past the larger of its fit and its 100 %
private const val MAX_ZOOM_PAST = 4f

// A finger's swipe that goes to the next one, or down that closes, past this
private val SwipeReach = 72.dp

// The video's bar under its picture
private val VideoBarHeight = 44.dp

// The large view of the one the viewer shows, over the whole window: nothing is composed while it is
// closed. Esc, Back, a click beside the picture or the close button close it; ← and →, the arrows or
// a finger's swipe go through the note's pictures, gifs and videos. A video it leaves is paused
@Composable
internal fun NoteeLargeView(viewer: NoteeLargeViewer, isTouch: Boolean) {
    val entry = viewer.shownEntry ?: return
    val at = viewer.shown ?: return
    NoteeFullWindow(onClose = viewer::close) {
        // What it shows plays as itself: the pane's gifs and videos under it hold still
        androidx.compose.runtime.CompositionLocalProvider(LocalNoteeLargeViewer provides null) {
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

@Composable
private fun NoteeLargeContent(viewer: NoteeLargeViewer, entry: NoteeLargeEntry, at: Int, isTouch: Boolean) {
    val look = LocalNoteeLargeLook.current
    val colors = Notee.colors
    val scrim = if (look == NoteeLargeLook.Dark) LargeScrim else colors.windowBg
    val onScrim = if (look == NoteeLargeLook.Dark) Color.White else colors.text
    val focus = remember { FocusRequester() }
    val count = viewer.entries.size
    val label = stringResource(Res.string.composition_large_view)
    // The one shown is known by its block and rank: the pane built again (a sync, the editor beside
    // it) gives new entries for the same one, which keep its zoom, its gestures and its video playing
    val shownAt = entry.itemKey to entry.index
    val zoom = remember(shownAt) { NoteeLargeZoom() }
    // The keys stay with the view as it goes from one to the next: an arrow that goes takes no focus with it
    LaunchedEffect(at) { runCatching { focus.requestFocus() } }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true, onBackCompleted = { viewer.close() })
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

    Box(
        Modifier
            .fillMaxSize()
            .background(scrim)
            .semantics { contentDescription = label }
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent event.key == Key.Escape || event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                when (event.key) {
                    Key.Escape -> viewer.close()
                    Key.DirectionLeft -> viewer.go(-1)
                    Key.DirectionRight -> viewer.go(1)
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // The band at the top: where it is among the note's, and the close button
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (count > 1) "${at + 1} / $count" else "",
                    color = onScrim.copy(alpha = 0.72f),
                    style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium),
                )
                LargeControl(NoteeIconPack.X, stringResource(Res.string.composition_large_close), look, isTouch) { viewer.close() }
            }
            // The stage takes the clicks beside the picture up to the window's edges: they close it
            Box(Modifier.weight(1f)) {
                // Each one in a stage of its own: nothing of the one before (its decoded picture, its
                // proportions) shows for a frame in the next
                key(entry.itemKey, entry.index) {
                    NoteeLargeStage(
                        entry, zoom, onScrim, look,
                        margins = if (isTouch) StageMargins(0.dp, 12.dp) else StageMargins(76.dp, 20.dp),
                        onSwipe = { by -> viewer.go(by) },
                        onClose = { viewer.close() },
                    )
                }
            }
        }
        // The arrows, at the sides: none before the first nor after the last. A finger swipes
        if (!isTouch && count > 1) {
            if (at > 0) Box(Modifier.align(Alignment.CenterStart).padding(start = 16.dp)) {
                LargeControl(ActionbarIconPack.ArrowLeft, stringResource(Res.string.composition_large_previous), look, isTouch, size = 44.dp) { viewer.go(-1) }
            }
            if (at < count - 1) Box(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)) {
                LargeControl(ActionbarIconPack.ArrowRight, stringResource(Res.string.composition_large_next), look, isTouch, size = 44.dp) { viewer.go(1) }
            }
        }
    }
}

// The picture, gif or video as large as fits the stage, its legend under it (and a video's bar), the
// whole in the middle. A click beside the picture closes; a double click on a picture or a gif goes
// from the fit to its 100 % and back; the wheel and a pinch zoom, a drag moves it once zoomed; at the
// fit a finger's swipe goes to the next one, or down closes
@Composable
private fun NoteeLargeStage(
    entry: NoteeLargeEntry,
    zoom: NoteeLargeZoom,
    onScrim: Color,
    look: NoteeLargeLook,
    margins: StageMargins,
    onSwipe: (Int) -> Unit,
    onClose: () -> Unit,
) {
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
            // The picture, at its fit, moved and zoomed by its layer
            Box(
                Modifier.graphicsLayer {
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.offset.x + zoom.swipe.x
                    translationY = zoom.offset.y + zoom.swipe.y.coerceAtLeast(0f)
                    alpha = if (zoom.swipe.y > 0f) (1f - zoom.swipe.y / (swipeReach * 4)).coerceIn(0.3f, 1f) else 1f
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
            // Under it: a video's bar, then the legend
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isVideo) LargeVideoBar(entry, own, poster, onScrim, look)
                if (file.alt.isNotBlank()) Text(
                    text = file.alt,
                    modifier = Modifier.widthIn(max = 640.dp).padding(top = 12.dp),
                    color = onScrim.copy(alpha = 0.86f),
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
                )
            }
        },
    ) { measurables, constraints ->
        val stageWidth = constraints.maxWidth
        val stageHeight = constraints.maxHeight
        val side = margins.side.roundToPx()
        val bottom = margins.bottom.roundToPx()
        val under = measurables[1].measure(Constraints(maxWidth = (stageWidth - side * 2).coerceAtLeast(1)))
        val room = Size((stageWidth - side * 2).coerceAtLeast(1).toFloat(), (stageHeight - bottom - under.height).coerceAtLeast(1).toFloat())
        // As large as fits, at its own proportions
        val fitWidth = min(room.width, room.height * ratio)
        val fitHeight = fitWidth / ratio
        val width = fitWidth.roundToInt().coerceAtLeast(1)
        val height = fitHeight.roundToInt().coerceAtLeast(1)
        val picture = measurables[0].measure(Constraints.fixed(width, height))
        val top = ((stageHeight - bottom - height - under.height) / 2).coerceAtLeast(0)
        val left = (stageWidth - width) / 2
        zoom.box = Rect(left.toFloat(), top.toFloat(), (left + width).toFloat(), (top + height).toFloat())
        zoom.stage = Size(stageWidth.toFloat(), stageHeight.toFloat())
        layout(stageWidth, stageHeight) {
            picture.place(left, top)
            under.place((stageWidth - under.width) / 2, top + height)
        }
    }
}

// Between the stage's edges and the picture: at the sides, for the arrows, and at the bottom
internal class StageMargins(val side: Dp, val bottom: Dp)

// A video's picture: playing, its pictures; else its first one, with the round play mark
@Composable
private fun LargeVideoPicture(entry: NoteeLargeEntry, poster: VideoPoster?, own: NoteePlayback?) {
    val video = own?.video
    val picture = poster?.picture
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        when {
            video != null -> video.Picture(Modifier.fillMaxSize())
            picture != null -> Image(bitmap = picture, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        if (own?.isPlaying != true) Box(
            Modifier.size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f), CircleShape).border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                .clickable(role = Role.Button) { entry.uiState.onPlayOrPause(entry.file) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(Res.string.composition_audio_play), tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}

// Under a video: play or pause, where it is and its length, and the system's player
@Composable
private fun LargeVideoBar(entry: NoteeLargeEntry, own: NoteePlayback?, poster: VideoPoster?, onScrim: Color, look: NoteeLargeLook) {
    val isPlaying = own?.isPlaying == true
    val length = own?.durationMillis?.takeIf { it > 0 } ?: poster?.durationMillis?.takeIf { it > 0 }
    Row(
        Modifier.padding(top = 12.dp)
            .background(if (look == NoteeLargeLook.Dark) Color.White.copy(alpha = 0.10f) else Notee.colors.cardBg, RoundedCornerShape(22.dp))
            .border(1.dp, if (look == NoteeLargeLook.Dark) Color.White.copy(alpha = 0.12f) else Notee.colors.borderSoft, RoundedCornerShape(22.dp))
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(
            if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
            stringResource(if (isPlaying) Res.string.composition_audio_pause else Res.string.composition_audio_play),
            onScrim,
        ) { entry.uiState.onPlayOrPause(entry.file) }
        if (length != null) Text(
            text = "${noteeTimeOf(if (own?.hasEnded == true) 0 else own?.positionMillis ?: 0)} / ${noteeTimeOf(length)}",
            modifier = Modifier.padding(horizontal = 8.dp),
            color = onScrim.copy(alpha = 0.8f),
            maxLines = 1,
            style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
        )
        BarIcon(NoteeIconPack.FullWindow, stringResource(Res.string.composition_video_full_window), onScrim) { entry.uiState.onFullWindow(entry.file) }
    }
}

@Composable
private fun BarIcon(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(VideoBarHeight).pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

// A round control of the large view: glass over the dark scrim, lit under the pointer; with the
// theme's look, the pane's round controls
@Composable
private fun LargeControl(icon: ImageVector, label: String, look: NoteeLargeLook, isTouch: Boolean, size: Dp = 36.dp, onClick: () -> Unit) {
    val target = if (isTouch) max(size.value, NoteeTouchTarget.value).dp else size
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    Box(
        Modifier.size(target).hoverable(interactions).clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (look == NoteeLargeLook.Theme) {
            NoteeRoundControl(size = size, isLit = false, label = null) { tint ->
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
            }
        } else {
            val background by animateColorAsState(Color.White.copy(alpha = if (isHovered) 0.22f else 0.10f))
            Box(
                Modifier.size(size).background(background, CircleShape).border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape).pointerHoverIcon(PointerIcon.Hand),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(size * 0.5f))
            }
        }
    }
}

// The scrim of the look built: near black, a hint of blue, in both themes, hiding the note under it
private val LargeScrim = Color(0xFF0B0C0F)
