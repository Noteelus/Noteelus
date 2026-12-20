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
import androidx.compose.foundation.hoverable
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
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
import com.melanoxy.noteelus.data.services.PdfDocumentInfo
import com.melanoxy.noteelus.data.services.PdfPageImage
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureRatios
import com.melanoxy.noteelus.ui.components.items.drive.AttachmentShareIconButton
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.space.lanSendToPeerSubMenu
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Download
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Mail
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Maximize
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Minimize
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Share
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultElevation
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_share_attachment
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.share_attachment_by_email
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_large_close
import noteelus.composeapp.generated.resources.composition_large_exit_fullscreen
import noteelus.composeapp.generated.resources.composition_large_fullscreen
import noteelus.composeapp.generated.resources.composition_large_next
import noteelus.composeapp.generated.resources.composition_large_previous
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_pdf_next_page
import noteelus.composeapp.generated.resources.composition_pdf_open_external
import noteelus.composeapp.generated.resources.composition_pdf_preview_unavailable
import noteelus.composeapp.generated.resources.composition_pdf_previous_page
import noteelus.composeapp.generated.resources.composition_pdf_zoom_in
import noteelus.composeapp.generated.resources.composition_pdf_zoom_out
import noteelus.composeapp.generated.resources.composition_pdf_zoom_reset
import noteelus.composeapp.generated.resources.composition_video_full_window
import noteelus.composeapp.generated.resources.composition_video_mute
import noteelus.composeapp.generated.resources.composition_video_seek
import noteelus.composeapp.generated.resources.composition_video_unmute
import noteelus.composeapp.generated.resources.composition_video_volume
import noteelus.composeapp.generated.resources.note_details_action_save_copy
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// How far a picture zooms past the larger of its fit and its 100 %
private const val MAX_ZOOM_PAST = 4f

// A small picture grows to fill the stage only so far: a pixel of the file is never wider than this
// many dp, past which it is a blur
private const val MAX_FIT_DP_PER_PIXEL = 1.5f

// A finger's swipe that goes to the next one, or down that closes, past this
private val SwipeReach = 72.dp

// The picture's corners, the pane's own; its shadow
private val FrameRadius = CornerShapeInSize
private val FrameElevation = 14.dp

// The line under the picture: how far under it, between the legend and « 2 / 7 » at its end, and
// between the legend and « 2 / 7 » under it. A stage narrower than this is a phone's
private val LineTop = 14.dp
private val LineGap = 14.dp
private val LinesGap = 4.dp
private val NarrowStage = 480.dp

// A video's bar under its picture, and the gap between them
private val VideoBarHeight = 40.dp
private val VideoBarGap = 10.dp

// The round controls: the arrows, the close button, and how far they stand from the window's edge
private val ArrowSize = 40.dp
private val CloseSize = 36.dp
private val ControlInset = 18.dp

// It comes and goes in a short fade, the picture growing a little; one picture follows another in a
// shorter one. The pointer at rest this long, the round controls go
private const val COME_MILLIS = 180
private const val GO_MILLIS = 130
private const val NEXT_MILLIS = 150
private const val REST_MILLIS = 2600L

// A video played the moment before the view goes to the next one is paused if its playing shows within this
private const val LEFT_PLAYING_MILLIS = 600L

private const val VIDEO_KEY_SEEK_STEP_MILLIS = 5_000L
private const val VIDEO_KEY_VOLUME_STEP = 0.05f
private const val VIDEO_SEEK_STREAK_MILLIS = 750L
private const val VIDEO_SEEK_ZONE_FRACTION = 0.35f

internal fun videoTouchSeekDirection(tapX: Float, stageWidth: Float): Int {
    if (stageWidth <= 0f) return 0
    val zone = stageWidth * VIDEO_SEEK_ZONE_FRACTION
    return when {
        tapX <= zone -> -1
        tapX >= stageWidth - zone -> 1
        else -> 0
    }
}

private data class VideoSeekFeedback(
    val direction: Int,
    val totalSeconds: Int,
    val generation: Int,
)

private fun NoteeLargeEntry.playOrPauseMedia() {
    if (uiState.kind == NoteeAttachmentKind.OnlineOnly) {
        val stream = uiState.onPlayStream
        if (stream != null && uiState.playsItself) stream(file) else uiState.onFetchTemp?.invoke(file)
    } else {
        uiState.onPlayOrPause(file)
    }
}

// The large view of the one the viewer shows, over the whole window: nothing is composed while it is
// closed. The look is the owner's choice of 15 November (docs/design/pictures-large.md, « The look of
// 15 November »): the picture alone on the theme's backdrop, its legend and « 2 / 7 » in one calm
// line under it; with a mouse the close button and the arrows go once the pointer rests and come
// back as it moves. Esc, Back, a click beside the picture or the close button close it; ← and →, the
// arrows or a finger's swipe go through the note's pictures, gifs and videos. A video it leaves is paused
@Composable
internal fun NoteeLargeView(viewer: NoteeLargeViewer, isTouch: Boolean) {
    val entry = viewer.shownEntry ?: return
    val at = viewer.shown ?: return
    val canFullScreen = entry.kind != NoteeLargeKind.Audio
    val isFullScreen = viewer.isFullScreen && canFullScreen
    val playback by entry.uiState.playback.collectAsStateWithLifecycle()
    val ownPlayback = playback?.takeIf { it.matches(entry.file) }
    val isVideoPlaying = entry.kind == NoteeLargeKind.Video && ownPlayback?.isPlaying == true
    val stableKey = viewer.shownStableKey ?: (entry.file.name to 0)
    val initialKnownRatio = remember(stableKey, entry.file.path, entry.file.look.rotation, entry.kind) {
        when (entry.kind) {
            NoteeLargeKind.Video -> ownPlayback?.video?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() }
            NoteeLargeKind.Pdf -> 0.73f
            else -> NoteePictureRatios[entry.file.path]?.let {
                if (entry.file.look.rotation % 180 == 0) it else 1f / it
            }
        }
    }
    var knownRatio by remember(stableKey) { mutableStateOf(initialKnownRatio) }
    val preferredOrientation = if (isFullScreen) {
        preferredFullScreenOrientationFor(knownRatio)
    } else {
        MediaFullScreenOrientation.Unspecified
    }
    NoteeFullWindow(
        onClose = {
            if (isFullScreen && !viewer.openedDirectlyInFullScreen) {
                viewer.exitFullScreen()
            } else {
                viewer.close()
            }
        },
        isFullScreen = isFullScreen,
        preferredOrientation = preferredOrientation,
        keepScreenOn = isFullScreen && isVideoPlaying,
    ) {
        // What it shows plays as itself: the pane's gifs and videos under it hold still
        CompositionLocalProvider(LocalNoteeLargeViewer provides null) {
            NoteeLargeContent(
                viewer = viewer,
                entry = entry,
                at = at,
                isTouch = isTouch,
                isFullScreen = isFullScreen,
                canFullScreen = canFullScreen,
                onKnownRatio = { knownRatio = it },
            )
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
private fun NoteeLargeContent(
    viewer: NoteeLargeViewer,
    entry: NoteeLargeEntry,
    at: Int,
    isTouch: Boolean,
    isFullScreen: Boolean,
    canFullScreen: Boolean,
    onKnownRatio: (Float?) -> Unit,
) {
    val colors = Notee.colors
    val focus = remember { FocusRequester() }
    val count = viewer.entries.size
    val label = stringResource(Res.string.composition_large_view)
    // The one shown is known by its filename and occurrence rank among identical filenames: a sync
    // rebuilding the pane, sibling galleries merging/shifting itemKeys, or OnlineOnly <-> Video
    // transitions keep its zoom, its gestures, and its video playing uninterrupted
    val shownStable = viewer.shownStableKey ?: (entry.file.name to 0)
    val initialStableKey = remember { shownStable }
    var hasNavigatedInViewer by remember { mutableStateOf(false) }
    if (shownStable != initialStableKey) hasNavigatedInViewer = true
    var autoPlayOnNavigate by remember { mutableStateOf(false) }
    val zoom = remember(shownStable) { NoteeLargeZoom() }
    LaunchedEffect(isFullScreen) { zoom.fit() }
    val place = remember { NoteeLargePlace() }
    // The side the one shown comes from: 0 for the one it opened on
    val last = remember { intArrayOf(at) }
    val from = remember(shownStable) { (at - last[0]).coerceIn(-1, 1).also { last[0] = at } }
    androidx.compose.runtime.SideEffect { last[0] = at }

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
    val handleBack: () -> Unit = {
        if (isFullScreen && !viewer.openedDirectlyInFullScreen) {
            viewer.exitFullScreen()
        } else {
            leave()
        }
    }
    val go: (Int) -> Unit = { by -> if (!isLeaving) viewer.go(by) }

    // The round controls go once the pointer rests, unless it rests on one of them, and come
    // back as it moves or as a key goes to the next one. In Stage, a finger's close button stays;
    // in Full Screen, controls auto-hide on both desktop and touch and tap toggles them on touch.
    var awake by remember { mutableIntStateOf(0) }
    var overControls by remember { mutableIntStateOf(0) }
    var isAtRest by remember { mutableStateOf(false) }
    var forceHide by remember { mutableStateOf(false) }
    LaunchedEffect(isFullScreen) { forceHide = false }
    val rests = !isTouch || isFullScreen
    // Read as a flow, not in the composition: a pointer that moves composes nothing here
    LaunchedEffect(rests, isFullScreen) {
        snapshotFlow { Triple(awake, overControls > 0, forceHide) }.collectLatest { (_, isOver, hidden) ->
            if (hidden && rests) {
                isAtRest = true
            } else {
                isAtRest = false
                if (rests && !isOver) {
                    delay(REST_MILLIS)
                    isAtRest = true
                }
            }
        }
    }
    val controlsAlpha by animateFloatAsState(if (isAtRest) 0f else 1f, tween(if (isAtRest) 400 else 120))
    val controlsInteractive = !(isFullScreen && isTouch && isAtRest && controlsAlpha < 0.05f)
    // The arrow a held key goes by is lit as under the pointer
    var keyed by remember { mutableIntStateOf(0) }

    // The keys stay with the view as it goes from one to the next: an arrow that goes takes no focus with it
    LaunchedEffect(at) { runCatching { focus.requestFocus() } }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true, onBackCompleted = { handleBack() })
    // A video or audio it leaves, for another one or closed, pauses where it is — never on a mere
    // itemKey shift or stream <-> local transition for the very same media
    DisposableEffect(shownStable) {
        // The one it showed when it came, not the next one the view already composes
        val left = entry
        onDispose {
            if ((left.kind == NoteeLargeKind.Video || left.kind == NoteeLargeKind.Audio) && viewer.shownStableKey != shownStable) {
                fun pauseLeft() {
                    val explicitPause = left.uiState.onPauseIfPlaying
                    if (explicitPause != null) {
                        explicitPause(left.file)
                    } else if (left.uiState.playback.value?.let { it.matches(left.file) && it.isPlaying } == true) {
                        left.playOrPauseMedia()
                    }
                }
                val isPlaying = left.uiState.playback.value?.let { it.matches(left.file) && it.isPlaying } == true
                if (isPlaying) pauseLeft() else scope.launch {
                    // Started the moment before it was left for the next one, its playing may not be
                    // known yet: it is paused as soon as it is. Closed, the view has no such moment
                    val late = withTimeoutOrNull(LEFT_PLAYING_MILLIS) {
                        left.uiState.playback.first { it?.matches(left.file) == true && it.isPlaying }
                    }
                    if (late != null && viewer.shownStableKey != shownStable && viewer.shownEntry?.file?.playbackKey != left.file.playbackKey) pauseLeft()
                }
            }
        }
    }

    val margins = remember(isTouch, isFullScreen) {
        if (isFullScreen) {
            StageMargins(side = 0.dp, top = 0.dp, bottom = 0.dp)
        } else {
            StageMargins(
                side = if (isTouch) 12.dp else ArrowSize + ControlInset * 2,
                // A finger's close button has a band of its own at the top; a mouse's stands in the side margin
                top = if (isTouch) 56.dp else 28.dp,
                bottom = if (isTouch) 20.dp else 24.dp,
            )
        }
    }

    fun seekVideoBy(deltaMillis: Long): Boolean {
        val own = entry.uiState.playback.value?.takeIf { it.matches(entry.file) }
        if (own?.isLoading == true) return false
        if (own == null) {
            if (deltaMillis <= 0L || entry.file.path.isEmpty()) return false
            entry.uiState.onSeek(entry.file, deltaMillis)
            return true
        }
        val base = if (own.hasEnded) {
            if (deltaMillis < 0L) own.durationMillis else 0L
        } else {
            own.positionMillis
        }
        val max = own.durationMillis
        val target = (base + deltaMillis).let { if (max > 0L) it.coerceIn(0L, max) else it.coerceAtLeast(0L) }
        entry.uiState.onSeek(entry.file, target)
        return true
    }

    var seekFeedback by remember(shownStable, isFullScreen) { mutableStateOf<VideoSeekFeedback?>(null) }
    LaunchedEffect(seekFeedback?.generation) {
        if (seekFeedback != null) {
            delay(VIDEO_SEEK_STREAK_MILLIS)
            seekFeedback = null
        }
    }
    val onTouchVideoSeek: (Int) -> Unit = { direction ->
        if (direction != 0 && seekVideoBy(direction * VIDEO_KEY_SEEK_STEP_MILLIS)) {
            val stepSeconds = (VIDEO_KEY_SEEK_STEP_MILLIS / 1_000L).toInt()
            val prev = seekFeedback
            val accumulated = if (prev != null && prev.direction == direction) prev.totalSeconds + stepSeconds else stepSeconds
            seekFeedback = VideoSeekFeedback(
                direction = direction,
                totalSeconds = accumulated,
                generation = (prev?.generation ?: 0) + 1,
            )
        }
    }

    val playback by entry.uiState.playback.collectAsStateWithLifecycle()
    val ownPlayback = playback?.takeIf { it.matches(entry.file) }
    if ((entry.kind == NoteeLargeKind.Video || entry.kind == NoteeLargeKind.Audio) &&
        (ownPlayback?.isPlaying == true || ownPlayback?.isLoading == true)
    ) {
        autoPlayOnNavigate = true
    }
    LaunchedEffect(shownStable) {
        if (!hasNavigatedInViewer || !autoPlayOnNavigate) return@LaunchedEffect
        if (entry.kind != NoteeLargeKind.Video && entry.kind != NoteeLargeKind.Audio) return@LaunchedEffect
        if (!entry.uiState.playsItself) return@LaunchedEffect
        if (entry.uiState.kind == NoteeAttachmentKind.OnlineOnly && entry.uiState.onPlayStream == null) return@LaunchedEffect
        val current = entry.uiState.playback.value?.takeIf { it.matches(entry.file) }
        if (current?.isPlaying != true && current?.isLoading != true) {
            entry.playOrPauseMedia()
        }
    }
    val counter = if (count > 1) "${at + 1} / $count" else null
    val isPdf = entry.kind == NoteeLargeKind.Pdf
    var pdfInfo by remember(shownStable) { mutableStateOf<PdfDocumentInfo?>(null) }
    var pdfPageIndex by remember(shownStable) {
        val initial = if (isPdf) viewer.initialPdfPageIndex.coerceAtLeast(0) else 0
        if (initial > 0) viewer.clearInitialPdfPage()
        mutableIntStateOf(initial)
    }
    var pdfPageImage by remember(shownStable) { mutableStateOf<PdfPageImage?>(null) }
    var pdfLoadFinished by remember(shownStable) { mutableStateOf(false) }
    var pdfLoadFailed by remember(shownStable) { mutableStateOf(false) }
    val pdfDensity = LocalDensity.current
    LaunchedEffect(shownStable, isPdf) {
        if (!isPdf) return@LaunchedEffect
        val info = entry.uiState.pdfInfoOf(entry.file)
        pdfInfo = info
        if (info != null && pdfPageIndex >= info.pageCount) {
            pdfPageIndex = (info.pageCount - 1).coerceAtLeast(0)
        }
    }
    val pdfTargetWidthPx = remember(zoom.scale, zoom.box.width, pdfDensity.density) {
        val basePx = max(zoom.box.width, with(pdfDensity) { 960.dp.toPx() })
        val desired = (basePx * max(1f, zoom.scale)).roundToInt()
        ((desired + 319) / 320 * 320).coerceIn(960, 2240)
    }
    LaunchedEffect(shownStable, isPdf, pdfPageIndex, pdfTargetWidthPx) {
        if (!isPdf) return@LaunchedEffect
        pdfLoadFailed = false
        val rendered = entry.uiState.pdfPageOf(entry.file, pdfPageIndex, pdfTargetWidthPx)
        if (rendered != null) {
            pdfPageImage = rendered
            pdfLoadFailed = false
        } else {
            pdfPageImage = null
            pdfLoadFailed = true
        }
        pdfLoadFinished = true
    }
    val pdfPageCount = pdfInfo?.pageCount ?: if (pdfPageImage != null) 1 else 0
    val goPdfPage: (Int) -> Unit = { delta ->
        if (isPdf && pdfPageCount > 0) {
            val next = (pdfPageIndex + delta).coerceIn(0, pdfPageCount - 1)
            if (next != pdfPageIndex) {
                pdfPageIndex = next
                zoom.fit()
                forceHide = false
                awake++
            }
        }
    }
    val toggleTouchControls: () -> Unit = {
        if (isAtRest) {
            forceHide = false
            isAtRest = false
            awake++
        } else {
            forceHide = true
            isAtRest = true
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = coming.value }
            .background(if (isFullScreen) Color.Black else colors.windowBg)
            .semantics { contentDescription = label }
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                val isVideo = entry.kind == NoteeLargeKind.Video
                val isAudio = entry.kind == NoteeLargeKind.Audio
                val isPlayable = isVideo || isAudio
                val canControlVideo = isVideo && entry.uiState.playsItself
                val canControlPlayable = isPlayable && entry.uiState.playsItself
                val hasCommandMod = event.isCtrlPressed || event.isMetaPressed || event.isAltPressed
                val isOurs = event.key == Key.Escape ||
                    (canFullScreen && !hasCommandMod && event.key == Key.F) ||
                    (!hasCommandMod && (event.key == Key.DirectionLeft || event.key == Key.DirectionRight || event.key == Key.PageUp || event.key == Key.PageDown)) ||
                    ((isPlayable || isPdf) && !hasCommandMod && event.key == Key.Spacebar) ||
                    (isPdf && !hasCommandMod && (event.key == Key.MoveHome || event.key == Key.MoveEnd || event.key == Key.Plus || event.key == Key.Equals || event.key == Key.Minus || event.key == Key.Zero)) ||
                    (canControlPlayable && !hasCommandMod && (event.key == Key.DirectionUp || event.key == Key.DirectionDown || event.key == Key.M))
                if (event.type != KeyEventType.KeyDown) {
                    if (isOurs) keyed = 0
                    return@onPreviewKeyEvent isOurs
                }
                when (event.key) {
                    Key.Escape -> handleBack()
                    Key.F -> if (canFullScreen && !hasCommandMod) {
                        forceHide = false
                        awake++
                        viewer.toggleFullScreen()
                    } else return@onPreviewKeyEvent false
                    Key.Spacebar -> if (isPlayable && !hasCommandMod) {
                        forceHide = false
                        awake++
                        if (entry.uiState.playback.value?.takeIf { it.matches(entry.file) }?.isLoading != true) {
                            entry.playOrPauseMedia()
                        }
                    } else if (isPdf && !hasCommandMod) {
                        if (pdfPageCount > 1 && pdfPageIndex < pdfPageCount - 1) {
                            goPdfPage(1)
                        } else if (count > 1) {
                            keyed = 1
                            forceHide = false
                            awake++
                            go(1)
                        }
                    } else return@onPreviewKeyEvent false
                    Key.DirectionLeft -> if (!hasCommandMod) {
                        if (canControlVideo && !event.isShiftPressed) {
                            forceHide = false
                            awake++
                            seekVideoBy(-VIDEO_KEY_SEEK_STEP_MILLIS)
                        } else if (isPdf && pdfPageIndex > 0) {
                            goPdfPage(-1)
                        } else {
                            keyed = -1
                            forceHide = false
                            awake++
                            go(-1)
                        }
                    } else return@onPreviewKeyEvent false
                    Key.DirectionRight -> if (!hasCommandMod) {
                        if (canControlVideo && !event.isShiftPressed) {
                            forceHide = false
                            awake++
                            seekVideoBy(VIDEO_KEY_SEEK_STEP_MILLIS)
                        } else if (isPdf && pdfPageCount > 1 && pdfPageIndex < pdfPageCount - 1) {
                            goPdfPage(1)
                        } else {
                            keyed = 1
                            forceHide = false
                            awake++
                            go(1)
                        }
                    } else return@onPreviewKeyEvent false
                    Key.PageUp -> if (!hasCommandMod) {
                        if (isPdf && pdfPageIndex > 0) {
                            goPdfPage(-1)
                        } else {
                            keyed = -1
                            forceHide = false
                            awake++
                            go(-1)
                        }
                    } else return@onPreviewKeyEvent false
                    Key.PageDown -> if (!hasCommandMod) {
                        if (isPdf && pdfPageCount > 1 && pdfPageIndex < pdfPageCount - 1) {
                            goPdfPage(1)
                        } else {
                            keyed = 1
                            forceHide = false
                            awake++
                            go(1)
                        }
                    } else return@onPreviewKeyEvent false
                    Key.MoveHome -> if (isPdf && !hasCommandMod) {
                        if (pdfPageIndex > 0) goPdfPage(-pdfPageIndex)
                    } else return@onPreviewKeyEvent false
                    Key.MoveEnd -> if (isPdf && !hasCommandMod) {
                        if (pdfPageCount > 0 && pdfPageIndex < pdfPageCount - 1) goPdfPage(pdfPageCount - 1 - pdfPageIndex)
                    } else return@onPreviewKeyEvent false
                    Key.Plus, Key.Equals -> if (isPdf && !hasCommandMod) {
                        zoom.zoomTo(zoom.scale * 1.25f, zoom.box.center)
                        forceHide = false
                        awake++
                    } else return@onPreviewKeyEvent false
                    Key.Minus -> if (isPdf && !hasCommandMod) {
                        zoom.zoomTo(zoom.scale / 1.25f, zoom.box.center)
                        forceHide = false
                        awake++
                    } else return@onPreviewKeyEvent false
                    Key.Zero -> if (isPdf && !hasCommandMod) {
                        zoom.fit()
                        forceHide = false
                        awake++
                    } else return@onPreviewKeyEvent false
                    Key.DirectionUp -> if (canControlPlayable && !hasCommandMod) {
                        forceHide = false
                        awake++
                        entry.uiState.onVolumeChange((entry.uiState.audio.value.effectiveVolume + VIDEO_KEY_VOLUME_STEP).coerceIn(0f, 1f))
                    } else return@onPreviewKeyEvent false
                    Key.DirectionDown -> if (canControlPlayable && !hasCommandMod) {
                        forceHide = false
                        awake++
                        entry.uiState.onVolumeChange((entry.uiState.audio.value.effectiveVolume - VIDEO_KEY_VOLUME_STEP).coerceIn(0f, 1f))
                    } else return@onPreviewKeyEvent false
                    Key.M -> if (canControlPlayable && !hasCommandMod) {
                        forceHide = false
                        awake++
                        entry.uiState.onToggleMute()
                    } else return@onPreviewKeyEvent false
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .pointerInput(isFullScreen, isTouch) {
                awaitPointerEventScope {
                    // A pointer that went somewhere, pressed or turned the wheel wakes the controls;
                    // the move the window sends itself when what is under a still pointer changes does not
                    var wasAt = Offset.Unspecified
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val firstChange = event.changes.firstOrNull() ?: continue
                        val isAt = firstChange.position
                        val isTouchPressInFullScreen = isFullScreen && isTouch && firstChange.type == PointerType.Touch
                        val wakes = when (event.type) {
                            PointerEventType.Press -> !isTouchPressInFullScreen || !isAtRest
                            PointerEventType.Scroll -> true
                            PointerEventType.Move -> !isTouchPressInFullScreen && isAt != wasAt
                            else -> false
                        }
                        wasAt = isAt
                        if (wakes) {
                            forceHide = false
                            awake++
                        }
                    }
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (isFullScreen) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing))
        ) {
            // The stage is the whole window: the clicks beside the picture, up to its edges, close it.
            // Each one in a stage of its own: nothing of the one before (its decoded picture, its
            // proportions) shows for a frame in the next
            key(shownStable) {
                NoteeLargeStage(
                    entry = entry,
                    shownKey = shownStable,
                    zoom = zoom,
                    place = place,
                    margins = margins,
                    counter = counter,
                    from = from,
                    coming = { coming.value },
                    isFullScreen = isFullScreen,
                    isTouch = isTouch,
                    controlsAlpha = controlsAlpha,
                    onSwipe = go,
                    onClose = handleBack,
                    onEnterFullScreen = {
                        forceHide = false
                        awake++
                        viewer.enterFullScreen()
                    },
                    onKnownRatio = onKnownRatio,
                    onToggleControls = toggleTouchControls,
                    onWakeControls = {
                        forceHide = false
                        awake++
                    },
                    seekStreakDirection = { seekFeedback?.direction ?: 0 },
                    onTouchVideoSeek = onTouchVideoSeek,
                    onClearSeekStreak = { seekFeedback = null },
                    pdfInfo = pdfInfo,
                    pdfPageIndex = pdfPageIndex,
                    pdfPageCount = pdfPageCount,
                    pdfPageImage = pdfPageImage,
                    pdfLoadFinished = pdfLoadFinished,
                    pdfLoadFailed = pdfLoadFailed,
                    onPdfPage = goPdfPage,
                    onZoomIn = {
                        zoom.zoomTo(zoom.scale * 1.25f, zoom.box.center)
                        forceHide = false
                        awake++
                    },
                    onZoomOut = {
                        zoom.zoomTo(zoom.scale / 1.25f, zoom.box.center)
                        forceHide = false
                        awake++
                    },
                    onZoomReset = {
                        zoom.fit()
                        forceHide = false
                        awake++
                    },
                )
            }
        }
        val onOver: (Int) -> Unit = { by -> overControls = (overControls + by).coerceAtLeast(0) }
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (isTouch && entry.kind == NoteeLargeKind.Video) {
                LargeVideoSeekFeedbackOverlay(feedback = seekFeedback)
            }
            // The arrows, beside the picture and at its middle: none before the first nor after the
            // last. A finger swipes
            if (!isTouch && count > 1) {
                val half = with(LocalDensity.current) { (ArrowSize / 2).toPx() }
                if (at > 0) LargeButton(
                    LargeGlyph.Previous, stringResource(Res.string.composition_large_previous), ArrowSize, isTouch, isKeyed = keyed < 0, isCinemaDark = isFullScreen, enabled = controlsInteractive, onOver = onOver,
                    modifier = Modifier.align(Alignment.TopStart).offset { IntOffset(ControlInset.roundToPx(), (place.centreY - half).roundToInt()) }.graphicsLayer { alpha = controlsAlpha },
                ) { go(-1) }
                if (at < count - 1) LargeButton(
                    LargeGlyph.Next, stringResource(Res.string.composition_large_next), ArrowSize, isTouch, isKeyed = keyed > 0, isCinemaDark = isFullScreen, enabled = controlsInteractive, onOver = onOver,
                    modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(-ControlInset.roundToPx(), (place.centreY - half).roundToInt()) }.graphicsLayer { alpha = controlsAlpha },
                ) { go(1) }
            }
            // Top-right controls: Share + Full screen toggle beside Close
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = if (isTouch) 6.dp else 14.dp, end = if (isTouch) 6.dp else ControlInset + (ArrowSize - CloseSize) / 2)
                    .graphicsLayer { alpha = controlsAlpha },
                horizontalArrangement = Arrangement.spacedBy(if (isTouch) 4.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val activeEmail = entry.uiState.onEmailAttachment
                val activeLanSend = entry.uiState.onSendToLanPeer?.takeIf { entry.uiState.lanPeers.isNotEmpty() }
                if (activeEmail != null || activeLanSend != null) {
                    var shareMenuOpen by remember(entry.file.name) { mutableStateOf(false) }
                    Box {
                        LargeButton(
                            glyph = LargeGlyph.Share,
                            label = stringResource(Res.string.a11y_share_attachment),
                            size = CloseSize,
                            isTouch = isTouch,
                            isCinemaDark = isFullScreen,
                            enabled = controlsInteractive,
                            onOver = onOver,
                            onClick = {
                                forceHide = false
                                awake++
                                if (activeLanSend == null && activeEmail != null) {
                                    activeEmail(entry.file)
                                } else {
                                    shareMenuOpen = true
                                }
                            },
                        )
                        if (shareMenuOpen) {
                            val lanSub = if (activeLanSend != null) {
                                lanSendToPeerSubMenu(entry.uiState.lanPeers) { peer -> activeLanSend(entry.file, peer) }
                            } else null
                            val menuEntries = buildList<NoteeMenuEntry> {
                                if (activeEmail != null) {
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = stringResource(Res.string.share_attachment_by_email),
                                            icon = ActionbarIconPack.Mail,
                                            onClick = { activeEmail(entry.file) },
                                        )
                                    )
                                    if (lanSub != null) add(NoteeMenuEntry.Divider)
                                }
                                if (lanSub != null) add(lanSub)
                            }
                            NoteeMenu(
                                expanded = true,
                                onDismissRequest = { shareMenuOpen = false },
                                entries = menuEntries,
                            )
                        }
                    }
                }
                if (canFullScreen) {
                    LargeButton(
                        glyph = if (isFullScreen) LargeGlyph.ExitFullScreen else LargeGlyph.FullScreen,
                        label = stringResource(if (isFullScreen) Res.string.composition_large_exit_fullscreen else Res.string.composition_large_fullscreen),
                        size = CloseSize,
                        isTouch = isTouch,
                        isCinemaDark = isFullScreen,
                        enabled = controlsInteractive,
                        onOver = onOver,
                        onClick = {
                            forceHide = false
                            awake++
                            viewer.toggleFullScreen()
                        },
                    )
                }
                LargeButton(
                    glyph = LargeGlyph.Close,
                    label = stringResource(Res.string.composition_large_close),
                    size = CloseSize,
                    isTouch = isTouch,
                    isCinemaDark = isFullScreen,
                    enabled = controlsInteractive,
                    onOver = onOver,
                    onClick = leave,
                )
            }
            if (isFullScreen) {
                val isVideo = entry.kind == NoteeLargeKind.Video
                if (isVideo) {
                    LargeVideoFullScreenBar(
                        entry = entry,
                        own = ownPlayback,
                        controlsAlpha = controlsAlpha,
                        enabled = controlsInteractive,
                        onOver = onOver,
                        onExitFullScreen = { viewer.exitFullScreen() },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                } else if (isPdf) {
                    LargePdfFullScreenBar(
                        entry = entry,
                        pageIndex = pdfPageIndex,
                        pageCount = pdfPageCount,
                        zoomScale = zoom.scale,
                        controlsAlpha = controlsAlpha,
                        enabled = controlsInteractive,
                        onOver = onOver,
                        onPrevPage = { goPdfPage(-1) },
                        onNextPage = { goPdfPage(1) },
                        onZoomOut = {
                            zoom.zoomTo(zoom.scale / 1.25f, zoom.box.center)
                            forceHide = false
                            awake++
                        },
                        onZoomReset = {
                            zoom.fit()
                            forceHide = false
                            awake++
                        },
                        onZoomIn = {
                            zoom.zoomTo(zoom.scale * 1.25f, zoom.box.center)
                            forceHide = false
                            awake++
                        },
                        onExitFullScreen = { viewer.exitFullScreen() },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                } else if (zoom.scale <= 1.01f && (entry.file.alt.isNotBlank() || counter != null)) {
                    LargeFullScreenCaptionOverlay(
                        alt = entry.file.alt,
                        counter = counter,
                        controlsAlpha = controlsAlpha,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}

// The picture, gif or video as large as fits the stage, under it a video's bar and one line: its
// legend, then « 2 / 7 »; the whole in the middle of the window. A click
// beside the picture closes; a double click on a picture or a gif goes from the fit to its 100 % and
// back; the wheel and a pinch zoom, a drag moves it once zoomed; at the fit a finger's swipe goes to
// the next one, or down closes
@Composable
private fun NoteeLargeStage(
    entry: NoteeLargeEntry,
    shownKey: Any,
    zoom: NoteeLargeZoom,
    place: NoteeLargePlace,
    margins: StageMargins,
    counter: String?,
    from: Int,
    coming: () -> Float,
    isFullScreen: Boolean,
    isTouch: Boolean,
    controlsAlpha: Float,
    onSwipe: (Int) -> Unit,
    onClose: () -> Unit,
    onEnterFullScreen: () -> Unit,
    onKnownRatio: (Float?) -> Unit,
    onToggleControls: () -> Unit,
    onWakeControls: () -> Unit,
    seekStreakDirection: () -> Int = { 0 },
    onTouchVideoSeek: (Int) -> Unit = {},
    onClearSeekStreak: () -> Unit = {},
    pdfInfo: PdfDocumentInfo? = null,
    pdfPageIndex: Int = 0,
    pdfPageCount: Int = 0,
    pdfPageImage: PdfPageImage? = null,
    pdfLoadFinished: Boolean = false,
    pdfLoadFailed: Boolean = false,
    onPdfPage: (Int) -> Unit = {},
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {},
    onZoomReset: () -> Unit = {},
) {
    val colors = Notee.colors
    val file = entry.file
    val isVideo = entry.kind == NoteeLargeKind.Video
    val isAudio = entry.kind == NoteeLargeKind.Audio
    val isPdf = entry.kind == NoteeLargeKind.Pdf
    val isPlayable = isVideo || isAudio
    // The whole file, turned as the note says, never cropped
    val whole = remember(file.look.rotation) { NoteePictureLook(rotation = file.look.rotation) }
    var pictureRatio by remember(file.path) { mutableStateOf(NoteePictureRatios[file.path]) }
    var poster by remember(file.path) { mutableStateOf<VideoPoster?>(null) }
    var onlinePosterPath by remember(file.name, file.posterPath) { mutableStateOf(file.posterPath) }
    var onlinePosterRatio by remember(file.name) { mutableStateOf<Float?>(null) }
    val posterVersion by entry.uiState.posterVersion.collectAsStateWithLifecycle()
    val externalPosterVersion by entry.uiState.externalPosterVersion.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val isOnlineVideo = isVideo && entry.uiState.kind == NoteeAttachmentKind.OnlineOnly
    if (isOnlineVideo) {
        val width = with(density) { 1200.dp.roundToPx() }
        LaunchedEffect(file.name, file.posterPath, file.look.posterMillis, posterVersion, externalPosterVersion, file.sizeBytes) {
            if (onlinePosterPath == null || posterVersion > 0) {
                entry.uiState.onlinePosterPathOf?.invoke(file)?.let { onlinePosterPath = it }
            }
            val checker = entry.uiState.isPosterUpToDate
            val upToDate = onlinePosterPath != null && checker?.invoke(file) == true
            if (upToDate) {
                poster = null
            } else if (file.look.posterMillis != null || (checker != null && onlinePosterPath != null)) {
                poster = entry.uiState.posterOf(file, width)
            } else {
                poster = null
            }
        }
    } else if (isVideo) {
        val width = with(density) { 1600.dp.roundToPx() }
        LaunchedEffect(file.path, file.look.posterMillis, posterVersion) { poster = entry.uiState.posterOf(file, width) }
    }
    val playback by entry.uiState.playback.collectAsStateWithLifecycle()
    val own = playback?.takeIf { it.matches(file) }
    val actualKnownRatio = when {
        isVideo -> poster?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() }
            ?: own?.video?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() }
            ?: onlinePosterRatio
        isPdf -> pdfPageImage?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() }
            ?: pdfInfo?.firstPageAspectRatio
            ?: 0.73f
        else -> pictureRatio?.let { if (file.look.rotation % 180 == 0) it else 1f / it }
    }
    LaunchedEffect(actualKnownRatio) { onKnownRatio(actualKnownRatio) }
    val ratio = actualKnownRatio ?: if (isVideo) (16 / 9f) else (4 / 3f)
    val swipeReach = with(density) { SwipeReach.toPx() }
    val currentSwipe by rememberUpdatedState(onSwipe)
    val currentPdfPage by rememberUpdatedState(onPdfPage)
    val currentPdfPageIndex by rememberUpdatedState(pdfPageIndex)
    val currentPdfPageCount by rememberUpdatedState(pdfPageCount)
    val currentClose by rememberUpdatedState(onClose)
    val currentToggleControls by rememberUpdatedState(onToggleControls)
    val currentWakeControls by rememberUpdatedState(onWakeControls)
    val currentTouchVideoSeek by rememberUpdatedState(onTouchVideoSeek)
    val currentSeekStreakDirection by rememberUpdatedState(seekStreakDirection)
    val currentClearSeekStreak by rememberUpdatedState(onClearSeekStreak)
    val currentCanTouchVideoSeek by rememberUpdatedState(isTouch && isVideo && entry.uiState.playsItself)
    val latest by rememberUpdatedState(entry)
    val latestIsLoading by rememberUpdatedState(isVideo && own?.isLoading == true)
    var playedHere by remember(file.name) { mutableStateOf(false) }
    if (isVideo && own?.isPlaying == true) playedHere = true
    if (own == null) playedHere = false
    LaunchedEffect(isVideo, file.name, own?.hasEnded, playedHere) {
        if (isVideo && playedHere && own?.hasEnded == true) {
            latest.playOrPauseMedia()
        }
    }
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

    fun touchVideoSeekDir(position: Offset): Int {
        if (!currentCanTouchVideoSeek) return 0
        return if (isFullScreen) {
            videoTouchSeekDirection(position.x, zoom.stage.width)
        } else {
            if (!zoom.shown.contains(position)) 0
            else videoTouchSeekDirection(position.x - zoom.shown.left, zoom.shown.width)
        }
    }

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            // The wheel zooms around the pointer, and the pane under it does not scroll
            .pointerInput(shownKey) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type != PointerEventType.Scroll || isPlayable) continue
                        val change = event.changes.firstOrNull() ?: continue
                        zoom.zoomTo(zoom.scale * exp(-change.scrollDelta.y * 0.15f), change.position)
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            // Two fingers zoom; one moves a zoomed picture, or swipes at the fit; a mouse drags a zoomed one
            .pointerInput(shownKey) {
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
                        if (event.changes.any { it.isConsumed }) continue
                        val change = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (!isGesture) {
                            moved += pan
                            if (moved.getDistance() > viewConfiguration.touchSlop || change != 1f) isGesture = true
                        }
                        if (!isGesture) continue
                        when {
                            !isPlayable && (pressed > 1 || zoom.isZoomed) -> {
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
                            abs(swipe.x) > swipeReach && abs(swipe.x) > abs(swipe.y) -> {
                                if (isPdf && swipe.x < 0 && currentPdfPageCount > 1 && currentPdfPageIndex < currentPdfPageCount - 1) {
                                    currentPdfPage(1)
                                } else if (isPdf && swipe.x > 0 && currentPdfPageIndex > 0) {
                                    currentPdfPage(-1)
                                } else {
                                    currentSwipe(if (swipe.x < 0) 1 else -1)
                                }
                            }
                            swipe.y > swipeReach && swipe.y > abs(swipe.x) -> currentClose()
                        }
                    }
                }
            }
            .noteeClicks(
                key = Triple(shownKey, isFullScreen, isTouch),
                onClick = { position ->
                    val isOnIt = zoom.shown.contains(position)
                    val dir = touchVideoSeekDir(position)
                    val streakDir = currentSeekStreakDirection()
                    if (dir != 0 && dir == streakDir) {
                        currentTouchVideoSeek(dir)
                    } else {
                        if (streakDir != 0) currentClearSeekStreak()
                        when {
                            isFullScreen && isTouch -> currentToggleControls()
                            !isOnIt -> if (isFullScreen) currentWakeControls() else currentClose()
                            isVideo && !latestIsLoading -> latest.playOrPauseMedia()
                        }
                    }
                },
                onDoubleClick = { position ->
                    val dir = touchVideoSeekDir(position)
                    if (dir != 0) {
                        currentTouchVideoSeek(dir)
                    } else if (!isPlayable) {
                        if (zoom.isZoomed) zoom.fit() else {
                            val target = if (abs(zoom.oneToOne - 1f) < 0.05f) 2f else zoom.oneToOne
                            zoom.zoomTo(target, position)
                            zoom.isOneToOne = true
                        }
                    }
                },
                isDoubleClickOn = { position ->
                    if (currentCanTouchVideoSeek) {
                        val dir = touchVideoSeekDir(position)
                        dir != 0 && dir != currentSeekStreakDirection()
                    } else {
                        !isPlayable && zoom.shown.contains(position)
                    }
                },
                isDoubleClickPair = if (isTouch && isVideo) {
                    { first, second ->
                        val firstDir = touchVideoSeekDir(first)
                        firstDir != 0 && firstDir == touchVideoSeekDir(second)
                    }
                } else null,
            ),
        content = {
            // The picture, at its fit, moved and zoomed by its layer: the pane's round corners, as
            // round zoomed as at the fit, a soft shadow as the app's dialogs have, and a hairline
            // inside its edge, as thin zoomed as at the fit, so that a white picture still reads as
            // one on the light backdrop. Shadow and hairline only once its proportions are known:
            // before, the box is a guess
            if (isAudio) {
                Box(
                    Modifier
                        .graphicsLayer {
                            val grows = 0.96f + 0.04f * coming()
                            scaleX = grows
                            scaleY = grows
                            translationX = zoom.swipe.x + (1f - arriving.value) * from * slide
                            translationY = zoom.swipe.y.coerceAtLeast(0f)
                            alpha = (if (zoom.swipe.y > 0f) (1f - zoom.swipe.y / (swipeReach * 4)).coerceIn(0.3f, 1f) else 1f) * arriving.value
                            shape = RoundedCornerShape(FrameRadius)
                            clip = true
                            shadowElevation = FrameElevation.toPx()
                            ambientShadowColor = Color.Black.copy(alpha = 0.5f)
                            spotShadowColor = Color.Black.copy(alpha = 0.5f)
                        }
                        .pointerInput(Unit) {
                            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                        },
                ) {
                    NoteeAudioPlayer(file = file, uiState = entry.uiState)
                }
            } else {
                val edge = colors.menuBorder
                val isKnown = when {
                    isVideo -> poster != null || onlinePosterRatio != null || own?.video?.let { it.width > 0 && it.height > 0 } == true
                    isPdf -> pdfPageImage != null || pdfLoadFinished
                    else -> pictureRatio != null
                }
                val frameCornerPx = if (isFullScreen) 0f else with(density) { FrameRadius.toPx() }
                Box(
                    Modifier.graphicsLayer {
                        val grows = 0.96f + 0.04f * coming()
                        scaleX = zoom.scale * grows
                        scaleY = zoom.scale * grows
                        translationX = zoom.offset.x + zoom.swipe.x + (1f - arriving.value) * from * slide
                        translationY = zoom.offset.y + zoom.swipe.y.coerceAtLeast(0f)
                        alpha = (if (zoom.swipe.y > 0f) (1f - zoom.swipe.y / (swipeReach * 4)).coerceIn(0.3f, 1f) else 1f) * arriving.value
                        if (frameCornerPx > 0f) {
                            shape = RoundedCornerShape(frameCornerPx / zoom.scale)
                            clip = true
                        }
                        if (!isFullScreen && isKnown) {
                            shadowElevation = FrameElevation.toPx()
                            ambientShadowColor = Color.Black.copy(alpha = 0.5f)
                            spotShadowColor = Color.Black.copy(alpha = 0.5f)
                        }
                    }.drawWithContent {
                        drawContent()
                        if (isFullScreen || !isKnown) return@drawWithContent
                        val width = 1.dp.toPx() / zoom.scale
                        val radius = (FrameRadius.toPx() / zoom.scale - width / 2).coerceAtLeast(0f)
                        drawRoundRect(edge, topLeft = Offset(width / 2, width / 2), size = Size(size.width - width, size.height - width), cornerRadius = CornerRadius(radius), style = Stroke(width))
                    }
                ) {
                    if (isVideo) LargeVideoPicture(
                        entry = entry,
                        poster = poster,
                        own = own,
                        onlinePosterPath = onlinePosterPath,
                        posterVersion = posterVersion,
                        isFullScreen = isFullScreen,
                        isTouch = isTouch,
                        controlsAlpha = controlsAlpha,
                        onOnlinePosterRatio = { onlinePosterRatio = it },
                    ) else if (isPdf) LargePdfPage(
                        file = file,
                        uiState = entry.uiState,
                        pageImage = pdfPageImage,
                        loadFailed = pdfLoadFailed,
                    ) else NoteePicture(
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
            }
            // A video's or PDF's bar, as wide as its content
            Box(Modifier.graphicsLayer { alpha = underAlpha * arriving.value }) {
                if (isVideo && !isFullScreen) {
                    LargeVideoBar(entry, own, poster, onEnterFullScreen = onEnterFullScreen)
                } else if (isPdf && !isFullScreen) {
                    LargePdfBar(
                        entry = entry,
                        pageIndex = pdfPageIndex,
                        pageCount = pdfPageCount,
                        zoomScale = zoom.scale,
                        onPrevPage = { onPdfPage(-1) },
                        onNextPage = { onPdfPage(1) },
                        onZoomOut = onZoomOut,
                        onZoomReset = onZoomReset,
                        onZoomIn = onZoomIn,
                        onEnterFullScreen = onEnterFullScreen,
                    )
                }
            }
            // Under it: the legend, and where it is among the note's. The stage lays them out
            Box(Modifier.graphicsLayer { alpha = underAlpha * arriving.value }) {
                val captionText = if (isPdf) attachmentLabelWithExtension(file.alt, file.name) else file.alt
                if (!isFullScreen && !isAudio && captionText.isNotBlank()) Text(
                    text = captionText,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
                )
            }
            Box(Modifier.graphicsLayer { alpha = underAlpha * arriving.value }) {
                if (!isFullScreen && counter != null) LargeCounter(counter)
            }
        },
    ) { measurables, constraints ->
        val stageWidth = constraints.maxWidth
        val stageHeight = constraints.maxHeight
        val side = margins.side.roundToPx()
        val top = margins.top.roundToPx()
        val bottom = margins.bottom.roundToPx()
        val across = (stageWidth - side * 2).coerceAtLeast(1)
        // The line under the picture: the legend, then « 2 / 7 » at its end, the two in the middle.
        // In a narrow window (a phone), and where the legend leaves it no room, « 2 / 7 » has a line
        // of its own under the legend: on a phone it then stays where it is from one picture to the next
        val lineMax = min(across, 640.dp.roundToPx())
        val legendLine = measurables[2].measure(Constraints(maxWidth = lineMax))
        val counterLine = measurables[3].measure(Constraints(maxWidth = lineMax))
        val hasBoth = !isFullScreen && legendLine.height > 0 && counterLine.height > 0
        val lineGap = LineGap.roundToPx()
        val isOneLine = hasBoth && across >= NarrowStage.roundToPx() &&
            legendLine.height < counterLine.height * 2 && legendLine.width + lineGap + counterLine.width <= lineMax
        val linesGap = if (hasBoth && !isOneLine) LinesGap.roundToPx() else 0
        val lineHeight = if (isFullScreen) 0 else if (isOneLine) max(legendLine.height, counterLine.height) else legendLine.height + linesGap + counterLine.height
        val underHeight = if (!isFullScreen && lineHeight > 0) LineTop.roundToPx() + lineHeight else 0
        val hasBar = (isVideo || isPdf) && !isFullScreen
        val barRoom = if (hasBar) VideoBarGap.roundToPx() + VideoBarHeight.roundToPx() else 0
        val room = Size(across.toFloat(), (stageHeight - top - bottom - barRoom - underHeight).coerceAtLeast(1).toFloat())
        val (picture, width, height) = if (isAudio) {
            val cardWidth = min(across, 560.dp.roundToPx()).coerceAtLeast(1)
            val maxCardHeight = (stageHeight - top - bottom - underHeight).coerceAtLeast(1)
            val measured = measurables[0].measure(Constraints(minWidth = cardWidth, maxWidth = cardWidth, minHeight = 0, maxHeight = maxCardHeight))
            Triple(measured, measured.width, measured.height)
        } else {
            // As large as fits, at its own proportions; a small picture no larger than reads well
            var fitWidth = min(room.width, room.height * ratio)
            if (!isFullScreen && !isVideo && !isPdf && zoom.sourceWidth > 0f) {
                fitWidth = min(fitWidth, zoom.sourceWidth * MAX_FIT_DP_PER_PIXEL * density.density)
            }
            val w = fitWidth.roundToInt().coerceAtLeast(1)
            val h = (fitWidth / ratio).roundToInt().coerceAtLeast(1)
            Triple(measurables[0].measure(Constraints.fixed(w, h)), w, h)
        }
        val barWidth = width.coerceIn(min(across, if (isPdf) 360.dp.roundToPx() else 260.dp.roundToPx()), min(across, 640.dp.roundToPx()).coerceAtLeast(1))
        val bar = measurables[1].measure(if (hasBar) Constraints.fixed(barWidth, VideoBarHeight.roundToPx()) else Constraints())
        // The picture and what is under it, as one, in the middle of the window; between the top
        // margin and the bottom one when they are too tall for that
        val tall = height + barRoom + underHeight
        val y = ((stageHeight - tall) / 2).coerceAtMost(stageHeight - bottom - tall).coerceAtLeast(top)
        val x = (stageWidth - width) / 2
        zoom.box = Rect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat())
        zoom.stage = Size(stageWidth.toFloat(), stageHeight.toFloat())
        place.centreY = y + height / 2f
        layout(stageWidth, stageHeight) {
            picture.place(x, y)
            if (hasBar) bar.place((stageWidth - bar.width) / 2, y + height + VideoBarGap.roundToPx())
            if (!isFullScreen) {
                val lineY = y + height + barRoom + LineTop.roundToPx()
                if (isOneLine) {
                    val lineX = (stageWidth - legendLine.width - lineGap - counterLine.width) / 2
                    legendLine.place(lineX, lineY + (lineHeight - legendLine.height) / 2)
                    counterLine.place(lineX + legendLine.width + lineGap, lineY + (lineHeight - counterLine.height) / 2)
                } else {
                    legendLine.place((stageWidth - legendLine.width) / 2, lineY)
                    counterLine.place((stageWidth - counterLine.width) / 2, lineY + legendLine.height + linesGap)
                }
            }
        }
    }
}

// Between the stage's edges and the picture: at the sides, for the arrows, at the top, for a
// finger's close button, and at the bottom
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
private fun LargePdfPage(
    file: NoteeAttachedFile,
    uiState: NoteeAttachmentUiState,
    pageImage: PdfPageImage?,
    loadFailed: Boolean,
) {
    val colors = Notee.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (loadFailed) colors.cardBg else Color.White),
        contentAlignment = Alignment.Center,
    ) {
        when {
            pageImage != null -> Image(
                bitmap = pageImage.picture,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
            loadFailed -> Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = ActionbarIconPack.FileTypePdf,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(44.dp),
                )
                Text(
                    text = stringResource(Res.string.composition_pdf_preview_unavailable),
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
                )
                if (file.path.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.composition_pdf_open_external),
                        color = colors.accent,
                        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.insetBg)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button) { uiState.onOpen(file) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LargePdfBar(
    entry: NoteeLargeEntry,
    pageIndex: Int,
    pageCount: Int,
    zoomScale: Float,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomReset: () -> Unit,
    onZoomIn: () -> Unit,
    onEnterFullScreen: () -> Unit,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(VideoBarHeight / 2)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(colors.cardBg, shape).border(1.dp, colors.borderSoft, shape).pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        }
    ) {
        LargePdfBarContent(
            entry = entry,
            pageIndex = pageIndex,
            pageCount = pageCount,
            zoomScale = zoomScale,
            showZoomControls = maxWidth >= 340.dp,
            isFullScreen = false,
            enabled = true,
            tint = colors.icon,
            mutedTint = colors.textMuted,
            litColor = colors.menuLit,
            onPrevPage = onPrevPage,
            onNextPage = onNextPage,
            onZoomOut = onZoomOut,
            onZoomReset = onZoomReset,
            onZoomIn = onZoomIn,
            onToggleFullScreen = onEnterFullScreen,
        )
    }
}

@Composable
private fun LargePdfFullScreenBar(
    entry: NoteeLargeEntry,
    pageIndex: Int,
    pageCount: Int,
    zoomScale: Float,
    controlsAlpha: Float,
    enabled: Boolean,
    onOver: (Int) -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomReset: () -> Unit,
    onZoomIn: () -> Unit,
    onExitFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val barInteractions = remember { MutableInteractionSource() }
    val isBarHovered by barInteractions.collectIsHoveredAsState()
    val over by rememberUpdatedState(onOver)
    val countHover = isBarHovered && enabled
    DisposableEffect(countHover) {
        if (countHover) over(1)
        onDispose { if (countHover) over(-1) }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = controlsAlpha }
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier
                .width(680.dp)
                .height(VideoBarHeight)
                .background(Color(0xB3141418), RoundedCornerShape(VideoBarHeight / 2))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(VideoBarHeight / 2))
                .then(if (enabled) Modifier.hoverable(barInteractions) else Modifier)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                }
        ) {
            LargePdfBarContent(
                entry = entry,
                pageIndex = pageIndex,
                pageCount = pageCount,
                zoomScale = zoomScale,
                showZoomControls = maxWidth >= 340.dp,
                isFullScreen = true,
                enabled = enabled,
                tint = Color.White,
                mutedTint = Color.White.copy(alpha = 0.72f),
                litColor = Color.White.copy(alpha = 0.18f),
                onPrevPage = onPrevPage,
                onNextPage = onNextPage,
                onZoomOut = onZoomOut,
                onZoomReset = onZoomReset,
                onZoomIn = onZoomIn,
                onToggleFullScreen = onExitFullScreen,
            )
        }
    }
}

@Composable
private fun LargePdfBarContent(
    entry: NoteeLargeEntry,
    pageIndex: Int,
    pageCount: Int,
    zoomScale: Float,
    showZoomControls: Boolean,
    isFullScreen: Boolean,
    enabled: Boolean,
    tint: Color,
    mutedTint: Color,
    litColor: Color,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomReset: () -> Unit,
    onZoomIn: () -> Unit,
    onToggleFullScreen: () -> Unit,
) {
    val times = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
    val zoomResetLabel = stringResource(Res.string.composition_pdf_zoom_reset)
    Row(
        Modifier.fillMaxSize().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pageCount > 1) {
            BarIcon(
                icon = ActionbarIconPack.ChevronLeft,
                label = stringResource(Res.string.composition_pdf_previous_page),
                tint = if (pageIndex > 0) tint else mutedTint.copy(alpha = 0.4f),
                litColor = litColor,
                enabled = enabled && pageIndex > 0,
                onClick = onPrevPage,
            )
            Text(
                text = "${pageIndex + 1} / $pageCount",
                modifier = Modifier.padding(horizontal = 4.dp),
                color = tint,
                maxLines = 1,
                softWrap = false,
                style = times,
            )
            BarIcon(
                icon = ActionbarIconPack.ChevronRight,
                label = stringResource(Res.string.composition_pdf_next_page),
                tint = if (pageIndex < pageCount - 1) tint else mutedTint.copy(alpha = 0.4f),
                litColor = litColor,
                enabled = enabled && pageIndex < pageCount - 1,
                onClick = onNextPage,
            )
        } else {
            Text(
                text = "PDF",
                modifier = Modifier.padding(horizontal = 10.dp),
                color = mutedTint,
                maxLines = 1,
                softWrap = false,
                style = times,
            )
        }
        Spacer(Modifier.weight(1f))
        if (showZoomControls) {
            BarTextButton(
                text = "−",
                label = stringResource(Res.string.composition_pdf_zoom_out),
                tint = tint,
                litColor = litColor,
                enabled = enabled,
                onClick = onZoomOut,
            )
            Text(
                text = "${(zoomScale * 100f).roundToInt()}%",
                color = mutedTint,
                maxLines = 1,
                softWrap = false,
                style = times,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .focusProperties { canFocus = false }
                    .then(
                        if (enabled) {
                            Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button, onClick = onZoomReset)
                        } else Modifier
                    )
                    .semantics { contentDescription = zoomResetLabel }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
            BarTextButton(
                text = "+",
                label = stringResource(Res.string.composition_pdf_zoom_in),
                tint = tint,
                litColor = litColor,
                enabled = enabled,
                onClick = onZoomIn,
            )
        }
        AttachmentShareIconButton(
            lanPeers = entry.uiState.lanPeers,
            onEmail = entry.uiState.onEmailAttachment?.let { email -> { email(entry.file) } },
            onSendLanPeer = entry.uiState.onSendToLanPeer?.let { send -> { peer -> send(entry.file, peer) } },
            tint = tint,
            size = 28.dp,
            iconSize = 15.dp,
        )
        if (entry.uiState.onSaveCopy != null) {
            BarIcon(
                icon = ActionbarIconPack.Download,
                label = stringResource(Res.string.note_details_action_save_copy),
                tint = tint,
                litColor = litColor,
                enabled = enabled,
            ) { entry.uiState.onSaveCopy.invoke(entry.file) }
        }
        if (entry.file.path.isNotEmpty()) {
            BarIcon(
                icon = ActionbarIconPack.ExternalLink,
                label = stringResource(Res.string.composition_pdf_open_external),
                tint = tint,
                litColor = litColor,
                enabled = enabled,
            ) { entry.uiState.onOpen(entry.file) }
        }
        BarIcon(
            icon = if (isFullScreen) ActionbarIconPack.Minimize else ActionbarIconPack.Maximize,
            label = stringResource(if (isFullScreen) Res.string.composition_large_exit_fullscreen else Res.string.composition_large_fullscreen),
            tint = tint,
            litColor = litColor,
            enabled = enabled,
            onClick = onToggleFullScreen,
        )
    }
}

@Composable
private fun BarTextButton(
    text: String,
    label: String,
    tint: Color,
    litColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    val isPressed by interactions.collectIsPressedAsState()
    val disc by animateColorAsState(
        if (isPressed) litColor.copy(alpha = (litColor.alpha * 2f).coerceAtMost(1f))
        else if (isHovered) litColor else Color.Transparent,
        tween(100),
    )
    Box(
        Modifier.size(VideoBarHeight - 4.dp)
            .focusProperties { canFocus = false }
            .then(
                if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
                else Modifier
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(30.dp).background(disc, CircleShape))
        Text(
            text = text,
            color = tint,
            style = NoteeStyle().copy(fontSize = SmallTextSize * 1.25f, fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun LargeVideoPicture(
    entry: NoteeLargeEntry,
    poster: VideoPoster?,
    own: NoteePlayback?,
    onlinePosterPath: String? = null,
    posterVersion: Int = 0,
    isFullScreen: Boolean = false,
    isTouch: Boolean = false,
    controlsAlpha: Float = 1f,
    onOnlinePosterRatio: (Float) -> Unit = {},
) {
    val colors = Notee.colors
    val video = own?.video
    val picture = poster?.picture
    val isLoading = own?.isLoading == true
    val isPlaying = own?.isPlaying == true
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        when {
            video != null -> video.Picture(Modifier.fillMaxSize())
            picture != null -> Image(bitmap = picture, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            onlinePosterPath != null -> NoteePicture(
                path = onlinePosterPath,
                look = NoteePictureLook(),
                fill = false,
                modifier = Modifier.fillMaxSize(),
                onSize = { size ->
                    if (size.width > 0f && size.height > 0f) {
                        onOnlinePosterRatio((size.width / size.height).coerceIn(0.4f, 3f))
                    }
                },
                placeholderColor = Color.Black,
                cacheKeySuffix = "${posterVersion}_${entry.file.look.posterMillis ?: 0L}",
            )
        }
        val showCenterButton = if (isFullScreen && isTouch) isLoading || controlsAlpha > 0.01f else !isPlaying
        val centerAlpha = if (isFullScreen && isTouch && !isLoading) controlsAlpha else 1f
        val centerInteractive = !isLoading && (!isFullScreen || !isTouch || controlsAlpha >= 0.05f)
        if (showCenterButton) Box(
            Modifier.size(56.dp)
                .graphicsLayer { alpha = centerAlpha }
                .shadow(DefaultElevation * 2, CircleShape)
                .clip(CircleShape)
                .background(if (isFullScreen) Color(0xB3141418) else colors.cardBg.copy(alpha = 0.92f), CircleShape)
                .focusProperties { canFocus = false }
                .then(
                    if (!centerInteractive) Modifier else Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) { entry.playOrPauseMedia() }
                ),
            contentAlignment = Alignment.Center,
        ) {
            val tint = if (isFullScreen) Color.White else colors.icon
            when {
                isLoading -> Icon(
                    ActionbarIconPack.Download,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(30.dp).noteeQuietWait(),
                )
                isPlaying -> Icon(
                    NoteeIconPack.Pause,
                    contentDescription = stringResource(Res.string.composition_audio_pause),
                    tint = tint,
                    modifier = Modifier.size(30.dp),
                )
                else -> Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = stringResource(Res.string.composition_audio_play),
                    tint = tint,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

// Under a video, a card as wide as its picture: play or pause, seek slider, sound mute/volume,
// the system's player, and in-app full screen
@Composable
private fun LargeVideoBar(
    entry: NoteeLargeEntry,
    own: NoteePlayback?,
    poster: VideoPoster?,
    onEnterFullScreen: () -> Unit,
) {
    val colors = Notee.colors
    val audio by entry.uiState.audio.collectAsStateWithLifecycle()
    val isPlaying = own?.isPlaying == true
    val length = own?.durationMillis?.takeIf { it > 0 } ?: poster?.durationMillis?.takeIf { it > 0 }
    val basePosition = if (own?.hasEnded == true) 0L else own?.positionMillis ?: 0L
    var scrubFraction by remember(entry.file.name) { mutableStateOf<Float?>(null) }
    val displayedPosition = scrubFraction?.let { frac -> length?.let { (frac * it).roundToLong() } } ?: basePosition
    val seekFraction = scrubFraction ?: if (length != null && length > 0L) (basePosition / length.toFloat()).coerceIn(0f, 1f) else 0f
    val isMuted = audio.isMuted || audio.effectiveVolume <= 0f
    val muteLabel = stringResource(if (isMuted) Res.string.composition_video_unmute else Res.string.composition_video_mute)
    val shape = RoundedCornerShape(VideoBarHeight / 2)
    val times = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
    val zoomResetLabel = stringResource(Res.string.composition_pdf_zoom_reset)
    BoxWithConstraints(
        // A press on the bar is the bar's: beside its buttons it does nothing, and closes nothing
        Modifier.fillMaxSize().background(colors.cardBg, shape).border(1.dp, colors.borderSoft, shape).pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        }
    ) {
        val showVolumeSlider = entry.uiState.playsItself && maxWidth >= 360.dp
        Row(
            Modifier.fillMaxSize().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarIcon(
                if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
                stringResource(if (isPlaying) Res.string.composition_audio_pause else Res.string.composition_audio_play),
            ) { if (own?.isLoading != true) entry.playOrPauseMedia() }
            if (length != null) Text(noteeTimeOf(displayedPosition), Modifier.padding(start = 4.dp), color = colors.text, maxLines = 1, softWrap = false, style = times)
            NoteeVideoSlider(
                value = seekFraction,
                label = stringResource(Res.string.composition_video_seek),
                enabled = entry.uiState.playsItself && length != null && length > 0L,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp).height(VideoBarHeight),
                onValueChange = { if (length != null && length > 0L) scrubFraction = it },
                onValueChangeFinished = { fraction ->
                    val dur = length
                    if (dur != null && dur > 0L) {
                        entry.uiState.onSeek(entry.file, (fraction * dur).roundToLong())
                    }
                    scrubFraction = null
                },
            )
            if (length != null) Text(noteeTimeOf(length), Modifier.padding(end = 4.dp), color = colors.textMuted, maxLines = 1, softWrap = false, style = times)
            if (entry.uiState.playsItself) {
                BarIcon(volumeIconOf(audio), muteLabel) { entry.uiState.onToggleMute() }
                if (showVolumeSlider) {
                    NoteeVideoSlider(
                        value = audio.effectiveVolume,
                        label = stringResource(Res.string.composition_video_volume),
                        modifier = Modifier.width(64.dp).padding(end = 4.dp).height(VideoBarHeight),
                        onValueChange = entry.uiState.onVolumeChange,
                    )
                }
            }
            if (entry.file.path.isNotEmpty()) {
                BarIcon(ActionbarIconPack.ExternalLink, stringResource(Res.string.composition_video_full_window)) { entry.uiState.onFullWindow(entry.file) }
            }
            BarIcon(ActionbarIconPack.Maximize, stringResource(Res.string.composition_large_fullscreen), onClick = onEnterFullScreen)
        }
    }
}

@Composable
private fun LargeVideoFullScreenBar(
    entry: NoteeLargeEntry,
    own: NoteePlayback?,
    controlsAlpha: Float,
    enabled: Boolean,
    onOver: (Int) -> Unit,
    onExitFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val audio by entry.uiState.audio.collectAsStateWithLifecycle()
    val isPlaying = own?.isPlaying == true
    val length = own?.durationMillis?.takeIf { it > 0 }
    val basePosition = if (own?.hasEnded == true) 0L else own?.positionMillis ?: 0L
    var scrubFraction by remember(entry.file.name) { mutableStateOf<Float?>(null) }
    val displayedPosition = scrubFraction?.let { frac -> length?.let { (frac * it).roundToLong() } } ?: basePosition
    val seekFraction = scrubFraction ?: if (length != null && length > 0L) (basePosition / length.toFloat()).coerceIn(0f, 1f) else 0f
    val isMuted = audio.isMuted || audio.effectiveVolume <= 0f
    val muteLabel = stringResource(if (isMuted) Res.string.composition_video_unmute else Res.string.composition_video_mute)
    val times = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
    val zoomResetLabel = stringResource(Res.string.composition_pdf_zoom_reset)
    val barInteractions = remember { MutableInteractionSource() }
    val isBarHovered by barInteractions.collectIsHoveredAsState()
    val over by rememberUpdatedState(onOver)
    val countHover = isBarHovered && enabled
    DisposableEffect(countHover) {
        if (countHover) over(1)
        onDispose { if (countHover) over(-1) }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = controlsAlpha }
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier
                .width(680.dp)
                .height(VideoBarHeight)
                .background(Color(0xB3141418), RoundedCornerShape(VideoBarHeight / 2))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(VideoBarHeight / 2))
                .then(if (enabled) Modifier.hoverable(barInteractions) else Modifier)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                }
        ) {
            val showVolumeSlider = entry.uiState.playsItself && maxWidth >= 380.dp
            Row(
                Modifier.fillMaxSize().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarIcon(
                    icon = if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
                    label = stringResource(if (isPlaying) Res.string.composition_audio_pause else Res.string.composition_audio_play),
                    tint = Color.White,
                    litColor = Color.White.copy(alpha = 0.18f),
                    enabled = enabled,
                ) { if (own?.isLoading != true) entry.playOrPauseMedia() }
                if (length != null) {
                    Text(noteeTimeOf(displayedPosition), Modifier.padding(start = 4.dp), color = Color.White, maxLines = 1, softWrap = false, style = times)
                }
                NoteeVideoSlider(
                    value = seekFraction,
                    label = stringResource(Res.string.composition_video_seek),
                    enabled = enabled && entry.uiState.playsItself && length != null && length > 0L,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp).height(VideoBarHeight),
                    onValueChange = { if (length != null && length > 0L) scrubFraction = it },
                    onValueChangeFinished = { fraction ->
                        val dur = length
                        if (dur != null && dur > 0L) {
                            entry.uiState.onSeek(entry.file, (fraction * dur).roundToLong())
                        }
                        scrubFraction = null
                    },
                )
                if (length != null) {
                    Text(noteeTimeOf(length), Modifier.padding(end = 4.dp), color = Color.White.copy(alpha = 0.72f), maxLines = 1, softWrap = false, style = times)
                }
                if (entry.uiState.playsItself) {
                    BarIcon(
                        icon = volumeIconOf(audio),
                        label = muteLabel,
                        tint = Color.White,
                        litColor = Color.White.copy(alpha = 0.18f),
                        enabled = enabled,
                    ) { entry.uiState.onToggleMute() }
                    if (showVolumeSlider) {
                        NoteeVideoSlider(
                            value = audio.effectiveVolume,
                            label = stringResource(Res.string.composition_video_volume),
                            enabled = enabled,
                            modifier = Modifier.width(64.dp).padding(end = 4.dp).height(VideoBarHeight),
                            onValueChange = entry.uiState.onVolumeChange,
                        )
                    }
                }
                if (entry.file.path.isNotEmpty()) {
                    BarIcon(
                        icon = ActionbarIconPack.ExternalLink,
                        label = stringResource(Res.string.composition_video_full_window),
                        tint = Color.White,
                        litColor = Color.White.copy(alpha = 0.18f),
                        enabled = enabled,
                    ) { entry.uiState.onFullWindow(entry.file) }
                }
                BarIcon(
                    icon = ActionbarIconPack.Minimize,
                    label = stringResource(Res.string.composition_large_exit_fullscreen),
                    tint = Color.White,
                    litColor = Color.White.copy(alpha = 0.18f),
                    enabled = enabled,
                    onClick = onExitFullScreen,
                )
            }
        }
    }
}

@Composable
private fun LargeVideoSeekFeedbackOverlay(
    feedback: VideoSeekFeedback?,
    modifier: Modifier = Modifier,
) {
    var lastShown by remember { mutableStateOf<VideoSeekFeedback?>(null) }
    if (feedback != null) lastShown = feedback
    val alpha by animateFloatAsState(
        targetValue = if (feedback != null) 1f else 0f,
        animationSpec = tween(if (feedback != null) 80 else 220),
    )
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(feedback?.generation) {
        if (feedback != null) {
            pulse.snapTo(0.9f)
            withTimeoutOrNull(250L) {
                pulse.animateTo(1f, tween(140, easing = FastOutSlowInEasing))
            }
            pulse.snapTo(1f)
        }
    }
    val shown = lastShown ?: return
    if (alpha <= 0.01f) return
    Row(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.weight(VIDEO_SEEK_ZONE_FRACTION).fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            if (shown.direction < 0) {
                LargeVideoSeekFeedbackBadge(
                    direction = shown.direction,
                    totalSeconds = shown.totalSeconds,
                    modifier = Modifier.graphicsLayer {
                        this.alpha = alpha
                        scaleX = pulse.value
                        scaleY = pulse.value
                    },
                )
            }
        }
        Spacer(Modifier.weight(1f - VIDEO_SEEK_ZONE_FRACTION * 2f))
        Box(
            modifier = Modifier.weight(VIDEO_SEEK_ZONE_FRACTION).fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            if (shown.direction > 0) {
                LargeVideoSeekFeedbackBadge(
                    direction = shown.direction,
                    totalSeconds = shown.totalSeconds,
                    modifier = Modifier.graphicsLayer {
                        this.alpha = alpha
                        scaleX = pulse.value
                        scaleY = pulse.value
                    },
                )
            }
        }
    }
}

@Composable
private fun LargeVideoSeekFeedbackBadge(
    direction: Int,
    totalSeconds: Int,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .background(Color(0xB3141418), shape)
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Canvas(Modifier.size(width = 24.dp, height = 14.dp)) {
                val stroke = Stroke(1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val way = if (direction < 0) -1f else 1f
                val deep = 3.5.dp.toPx()
                val tall = 5.dp.toPx()
                val midY = size.height / 2f
                val offsets = listOf(size.width * 0.34f, size.width * 0.66f)
                offsets.forEach { cx ->
                    drawPath(
                        Path().apply {
                            moveTo(cx - way * deep, midY - tall)
                            lineTo(cx + way * deep, midY)
                            lineTo(cx - way * deep, midY + tall)
                        },
                        Color.White,
                        style = stroke,
                    )
                }
            }
            Text(
                text = if (direction < 0) "-${totalSeconds}s" else "+${totalSeconds}s",
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = SmallTextSize,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

@Composable
private fun LargeFullScreenCaptionOverlay(
    alt: String,
    counter: String?,
    controlsAlpha: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = controlsAlpha }
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (alt.isNotBlank()) {
            Text(
                text = alt,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
            )
        }
        if (counter != null) {
            Text(
                text = counter,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
            )
        }
    }
}

// A button of a video's bar: its icon, on a soft disc under the pointer and while it is held
@Composable
private fun BarIcon(
    icon: ImageVector,
    label: String,
    tint: Color = Notee.colors.icon,
    litColor: Color = Notee.colors.menuLit,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    val isPressed by interactions.collectIsPressedAsState()
    val disc by animateColorAsState(if (isPressed) litColor.copy(alpha = (litColor.alpha * 2f).coerceAtMost(1f)) else if (isHovered) litColor else Color.Transparent, tween(100))
    Box(
        Modifier.size(VideoBarHeight - 4.dp)
            .focusProperties { canFocus = false }
            .then(
                if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
                else Modifier
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(30.dp).background(disc, CircleShape))
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

private enum class LargeGlyph { Previous, Next, Close, FullScreen, ExitFullScreen, Share }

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
    isCinemaDark: Boolean = false,
    enabled: Boolean = true,
    onOver: (Int) -> Unit = {},
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    val isPressed by interactions.collectIsPressedAsState()
    val over by rememberUpdatedState(onOver)
    // Counted in as the pointer comes over it and out as it leaves, or as the control itself goes
    val wasHovered = isHovered && enabled
    DisposableEffect(wasHovered) {
        if (wasHovered) over(1)
        onDispose { if (wasHovered) over(-1) }
    }
    val isLit = (isHovered && enabled) || (isPressed && enabled) || isKeyed
    val isHeld = (isPressed && enabled) || isKeyed
    val restDisc = if (isCinemaDark) Color(0xB3141418) else colors.cardBg
    val restSign = if (isCinemaDark) Color.White else colors.icon
    val restRim = if (isCinemaDark) Color.White.copy(alpha = 0.22f) else colors.borderSoft
    val disc by animateColorAsState(if (isLit) colors.accent else restDisc, tween(120))
    val sign by animateColorAsState(if (isLit) colors.onAccent else restSign, tween(120))
    val rim by animateColorAsState(if (isLit) Color.Transparent else restRim, tween(120))
    val shade by animateFloatAsState(if (isHeld) 0.14f else 0f, tween(90))
    val scale by animateFloatAsState(if (isHeld) 0.92f else 1f, tween(90))
    val target = if (isTouch) max(size.value, NoteeTouchTarget.value).dp else size
    Box(
        modifier.size(target)
            .then(
                if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
                else Modifier
            )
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
                LargeGlyph.Previous, LargeGlyph.Next -> {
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
                LargeGlyph.FullScreen, LargeGlyph.ExitFullScreen, LargeGlyph.Share -> Unit
            }
        }
        if (glyph == LargeGlyph.FullScreen || glyph == LargeGlyph.ExitFullScreen || glyph == LargeGlyph.Share) {
            Icon(
                imageVector = when (glyph) {
                    LargeGlyph.FullScreen -> ActionbarIconPack.Maximize
                    LargeGlyph.ExitFullScreen -> ActionbarIconPack.Minimize
                    else -> ActionbarIconPack.Share
                },
                contentDescription = null,
                tint = sign,
                modifier = Modifier.size(16.dp).graphicsLayer { scaleX = scale; scaleY = scale },
            )
        }
    }
}
