package com.melanoxy.noteelus.ui.components.items.mediaEditor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.services.Video
import com.melanoxy.noteelus.data.services.VideoAudioTrack
import com.melanoxy.noteelus.data.services.VideoCutTimeline
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeTimeOf
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.quiet
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.words
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.icons.noteeiconpack.VolumeOff
import com.melanoxy.noteelus.ui.icons.noteeiconpack.VolumeUp
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.Notee
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_media_editor_timeline
import noteelus.composeapp.generated.resources.media_editor_video_audio_none
import noteelus.composeapp.generated.resources.media_editor_video_audio_track
import noteelus.composeapp.generated.resources.media_editor_video_audio_track_number
import noteelus.composeapp.generated.resources.media_editor_video_cut_segment
import noteelus.composeapp.generated.resources.media_editor_video_export_unavailable
import noteelus.composeapp.generated.resources.media_editor_video_frame_preview_hint
import noteelus.composeapp.generated.resources.media_editor_video_hint
import noteelus.composeapp.generated.resources.media_editor_video_keep_segment
import noteelus.composeapp.generated.resources.media_editor_video_merge
import noteelus.composeapp.generated.resources.media_editor_video_pause
import noteelus.composeapp.generated.resources.media_editor_video_play
import noteelus.composeapp.generated.resources.media_editor_video_set_end
import noteelus.composeapp.generated.resources.media_editor_video_set_end_tooltip
import noteelus.composeapp.generated.resources.media_editor_video_set_start
import noteelus.composeapp.generated.resources.media_editor_video_set_start_tooltip
import noteelus.composeapp.generated.resources.media_editor_video_split
import noteelus.composeapp.generated.resources.media_editor_video_step_back
import noteelus.composeapp.generated.resources.media_editor_video_step_back_10s
import noteelus.composeapp.generated.resources.media_editor_video_step_back_1s
import noteelus.composeapp.generated.resources.media_editor_video_step_forward
import noteelus.composeapp.generated.resources.media_editor_video_step_forward_10s
import noteelus.composeapp.generated.resources.media_editor_video_step_forward_1s
import noteelus.composeapp.generated.resources.media_editor_video_zoom_in
import noteelus.composeapp.generated.resources.media_editor_video_zoom_out
import noteelus.composeapp.generated.resources.media_editor_video_zoom_reset
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val STEP_SMALL_MS = 100L
private const val STEP_LARGE_MS = 1_000L
private const val STEP_TEN_SECONDS_MS = 10_000L

private sealed interface TimelineDragMode {
    data object Scrub : TimelineDragMode
    data object TrimStart : TimelineDragMode
    data object TrimEnd : TimelineDragMode
    data class Boundary(val leftIndex: Int) : TimelineDragMode
}

internal fun formatVideoTimeMs(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalTenths = clamped / 100L
    val tenths = (totalTenths % 10L).toInt()
    val totalSec = totalTenths / 10L
    val hours = totalSec / 3600L
    val mins = ((totalSec % 3600L) / 60L).toInt()
    val secs = (totalSec % 60L).toInt()
    val mm = mins.toString().padStart(2, '0')
    val ss = secs.toString().padStart(2, '0')
    return if (hours > 0L) "$hours:$mm:$ss.$tenths" else "$mm:$ss.$tenths"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoEditorContent(
    video: Video?,
    fallbackPoster: VideoPoster?,
    durationMs: Long,
    thumbnails: List<ImageBitmap?>,
    timeline: VideoCutTimeline,
    selectedSegmentId: Long,
    positionMs: Long,
    isPlaying: Boolean,
    supportsExport: Boolean,
    isNarrow: Boolean,
    audioTracks: List<VideoAudioTrack> = emptyList(),
    selectedAudioTrackIndex: Int? = null,
    onSelectAudioTrack: (Int) -> Unit = {},
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onSelectSegment: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onStepSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPositionMs by rememberUpdatedState(positionMs)
    val currentTimeline by rememberUpdatedState(timeline)
    val currentSupportsExport by rememberUpdatedState(supportsExport)
    val selectedSegment = remember(timeline, selectedSegmentId) {
        timeline.segments.firstOrNull { it.id == selectedSegmentId } ?: timeline.segments.firstOrNull()
    }
    val selectedIndex = remember(timeline, selectedSegment) {
        timeline.segments.indexOfFirst { it.id == selectedSegment?.id }
    }
    val canSplit = remember(timeline, positionMs) {
        timeline.splitAt(positionMs).second != null
    }
    val canToggleCut = remember(timeline, selectedSegment) {
        selectedSegment != null && timeline.toggleKept(selectedSegment.id) != timeline
    }
    val canMerge = timeline.segments.size > 1 && selectedIndex >= 0
    val mergeLeftIndex = remember(timeline, selectedIndex) {
        when {
            timeline.segments.size <= 1 -> -1
            selectedIndex < timeline.segments.lastIndex -> selectedIndex
            else -> selectedIndex - 1
        }
    }

    val videoRatio = remember(video?.width, video?.height, fallbackPoster?.width, fallbackPoster?.height) {
        val w = video?.width?.takeIf { it > 0 } ?: fallbackPoster?.width?.takeIf { it > 0 } ?: 16
        val h = video?.height?.takeIf { it > 0 } ?: fallbackPoster?.height?.takeIf { it > 0 } ?: 9
        (w.toFloat() / h.toFloat()).coerceIn(0.4f, 2.8f)
    }
    var zoomLevel by remember(durationMs) { mutableStateOf(1f) }
    val maxZoom = remember(durationMs) { (durationMs.toFloat() / 10_000f).coerceIn(4f, 512f) }

    Column(
        modifier = modifier
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Spacebar -> {
                        if (video != null) onTogglePlay()
                        true
                    }
                    Key.DirectionLeft -> {
                        onStepSeek(if (event.isShiftPressed) -STEP_LARGE_MS else -STEP_SMALL_MS)
                        true
                    }
                    Key.DirectionRight -> {
                        onStepSeek(if (event.isShiftPressed) STEP_LARGE_MS else STEP_SMALL_MS)
                        true
                    }
                    Key.I -> {
                        if (currentSupportsExport) {
                            val next = currentTimeline.trimStart(currentPositionMs)
                            if (next != currentTimeline) {
                                onTimelineChange(next)
                                next.segmentAt(currentPositionMs)?.let { onSelectSegment(it.id) }
                            }
                        }
                        true
                    }
                    Key.O -> {
                        if (currentSupportsExport) {
                            val next = currentTimeline.trimEnd(currentPositionMs)
                            if (next != currentTimeline) {
                                onTimelineChange(next)
                                next.segmentAt(currentPositionMs)?.let { onSelectSegment(it.id) }
                            }
                        }
                        true
                    }
                    Key.S -> {
                        val (next, selectedId) = currentTimeline.splitAndSelect(currentPositionMs)
                        if (selectedId != null) {
                            onTimelineChange(next)
                            onSelectSegment(selectedId)
                        }
                        true
                    }
                    else -> false
                }
            },
    ) {
        // Video Preview Stage
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(Color.Black)
                .border(1.dp, Notee.colors.dividerSoft, RoundedCornerShape(CornerShapeInSize)),
            contentAlignment = Alignment.Center,
        ) {
            val stageW = maxWidth
            val stageH = maxHeight
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .aspectRatio(videoRatio, matchHeightConstraintsFirst = (stageW / stageH) > videoRatio)
                        .clip(RoundedCornerShape(6.dp))
                        .then(
                            if (video != null) {
                                Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(onClick = onTogglePlay)
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (video != null) {
                        video.Picture(Modifier.fillMaxSize())
                    } else if (fallbackPoster?.picture != null) {
                        Image(
                            bitmap = fallbackPoster.picture,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (!isPlaying && video != null) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .shadow(4.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(Res.string.media_editor_video_play),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }

            // Timecode pill bottom-left
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "${formatVideoTimeMs(positionMs)} / ${formatVideoTimeMs(durationMs)}",
                    style = words(12.sp, FontWeight.Medium, Color.White),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Transport + Cut Controls
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val showLongJump = durationMs >= 120_000L && !isNarrow
                if (showLongJump) {
                    StepSmallButton(
                        label = "-10s",
                        tooltip = stringResource(Res.string.media_editor_video_step_back_10s),
                        enabled = durationMs > 0L,
                        onClick = { onStepSeek(-STEP_TEN_SECONDS_MS) },
                    )
                }
                StepSmallButton(
                    label = "-1s",
                    tooltip = stringResource(Res.string.media_editor_video_step_back_1s),
                    enabled = durationMs > 0L,
                    onClick = { onStepSeek(-STEP_LARGE_MS) },
                )
                TransportIconButton(
                    icon = NoteeIconPack.CaretLeft,
                    tooltip = stringResource(Res.string.media_editor_video_step_back),
                    enabled = durationMs > 0L,
                    onClick = { onStepSeek(-STEP_SMALL_MS) },
                )
                TransportIconButton(
                    icon = if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
                    tooltip = stringResource(
                        if (isPlaying) Res.string.media_editor_video_pause else Res.string.media_editor_video_play
                    ),
                    enabled = video != null,
                    highlighted = isPlaying,
                    onClick = onTogglePlay,
                )
                TransportIconButton(
                    icon = NoteeIconPack.CaretRight,
                    tooltip = stringResource(Res.string.media_editor_video_step_forward),
                    enabled = durationMs > 0L,
                    onClick = { onStepSeek(STEP_SMALL_MS) },
                )
                StepSmallButton(
                    label = "+1s",
                    tooltip = stringResource(Res.string.media_editor_video_step_forward_1s),
                    enabled = durationMs > 0L,
                    onClick = { onStepSeek(STEP_LARGE_MS) },
                )
                if (showLongJump) {
                    StepSmallButton(
                        label = "+10s",
                        tooltip = stringResource(Res.string.media_editor_video_step_forward_10s),
                        enabled = durationMs > 0L,
                        onClick = { onStepSeek(STEP_TEN_SECONDS_MS) },
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TimelineActionChip(
                    icon = SplitIcon,
                    label = stringResource(Res.string.media_editor_video_split),
                    enabled = canSplit && supportsExport,
                    onClick = {
                        val (next, selectedId) = currentTimeline.splitAndSelect(currentPositionMs)
                        if (selectedId != null) {
                            onTimelineChange(next)
                            onSelectSegment(selectedId)
                        }
                    },
                )
                val isSelectedKept = selectedSegment?.kept != false
                val cutLabel = stringResource(
                    if (isSelectedKept) Res.string.media_editor_video_cut_segment
                    else Res.string.media_editor_video_keep_segment
                )
                val cutTooltip = selectedSegment?.let { seg ->
                    "$cutLabel (${formatVideoTimeMs(seg.startMs)} – ${formatVideoTimeMs(seg.endMs)})"
                } ?: cutLabel
                NoteeTooltip(labelResourceId = null, label = cutTooltip) {
                    TimelineActionChip(
                        icon = if (isSelectedKept) ScissorsIcon else KeepCheckIcon,
                        label = cutLabel,
                        enabled = canToggleCut && supportsExport,
                        isEmphasized = !isSelectedKept,
                        onClick = {
                            selectedSegment?.let { seg ->
                                onTimelineChange(timeline.toggleKept(seg.id))
                            }
                        },
                    )
                }
                if (canMerge && supportsExport) {
                    TimelineActionChip(
                        icon = MergeIcon,
                        label = stringResource(Res.string.media_editor_video_merge),
                        enabled = true,
                        onClick = {
                            if (mergeLeftIndex >= 0) {
                                val mergedId = timeline.segments[mergeLeftIndex].id
                                onTimelineChange(timeline.mergeBoundary(mergeLeftIndex))
                                onSelectSegment(mergedId)
                            }
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Multi-segment Filmstrip Timeline with zoom & horizontal scroll
        VideoCutFilmstripTimeline(
            durationMs = durationMs,
            thumbnails = thumbnails,
            timeline = timeline,
            selectedSegmentId = selectedSegment?.id ?: -1L,
            positionMs = positionMs,
            isPlaying = isPlaying,
            supportsExport = supportsExport,
            zoomLevel = zoomLevel,
            maxZoom = maxZoom,
            onZoomChange = { zoomLevel = it.coerceIn(1f, maxZoom) },
            onTimelineChange = onTimelineChange,
            onSelectSegment = onSelectSegment,
            onSeek = onSeek,
        )

        if (audioTracks.size > 1 && supportsExport) {
            Spacer(Modifier.height(8.dp))
            AudioTrackSelectorRow(
                audioTracks = audioTracks,
                selectedAudioTrackIndex = selectedAudioTrackIndex,
                onSelectAudioTrack = onSelectAudioTrack,
            )
        }

        val hintText = when {
            !supportsExport -> stringResource(Res.string.media_editor_video_export_unavailable)
            video == null && durationMs > 0L -> stringResource(Res.string.media_editor_video_frame_preview_hint)
            !isNarrow -> stringResource(Res.string.media_editor_video_hint)
            else -> null
        }
        if (hintText != null) {
            Text(
                text = hintText,
                style = if (!supportsExport) {
                    words(12.sp, FontWeight.Medium, Notee.colors.error)
                } else {
                    quiet(12.sp)
                },
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoCutFilmstripTimeline(
    durationMs: Long,
    thumbnails: List<ImageBitmap?>,
    timeline: VideoCutTimeline,
    selectedSegmentId: Long,
    positionMs: Long,
    isPlaying: Boolean,
    supportsExport: Boolean,
    zoomLevel: Float,
    maxZoom: Float,
    onZoomChange: (Float) -> Unit,
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onSelectSegment: (Long) -> Unit,
    onSeek: (Long) -> Unit,
) {
    val density = LocalDensity.current
    val timelineA11y = stringResource(Res.string.a11y_media_editor_timeline)
    val accent = Notee.colors.accent
    val colors = Notee.colors
    val handleHitPx = with(density) { 12.dp.toPx() }
    val handleTopPx = with(density) { 9.dp.toPx() }
    val currentTimeline by rememberUpdatedState(timeline)
    val currentDuration by rememberUpdatedState(durationMs)
    val currentSupportsExport by rememberUpdatedState(supportsExport)
    val currentOnTimelineChange by rememberUpdatedState(onTimelineChange)
    val currentOnSelectSegment by rememberUpdatedState(onSelectSegment)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentZoom by rememberUpdatedState(zoomLevel)
    val currentMaxZoom by rememberUpdatedState(maxZoom)
    val currentOnZoomChange by rememberUpdatedState(onZoomChange)
    var trackWidthPx by remember { mutableStateOf(0f) }
    var isDraggingTimeline by remember { mutableStateOf(false) }
    var activeDragMs by remember { mutableStateOf<Long?>(null) }
    var activeDragXInTrack by remember { mutableStateOf(0f) }
    var dragBadgeWidthPx by remember { mutableStateOf(0) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val viewportWidthDp = maxWidth
        val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
        val padPx = with(density) { 8.dp.toPx() }
        val baseTrackWidthDp = (viewportWidthDp - 16.dp).coerceAtLeast(100.dp)
        val zoomedTrackWidthDp = baseTrackWidthDp * zoomLevel

        // Keep playhead centered when zooming in/out
        LaunchedEffect(zoomLevel, trackWidthPx, scrollState.maxValue) {
            if (zoomLevel <= 1.01f) {
                scrollState.scrollTo(0)
            } else if (trackWidthPx > 0f && durationMs > 0L) {
                val frac = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val target = (frac * trackWidthPx + padPx - viewportWidthPx / 2f)
                    .roundToInt()
                    .coerceIn(0, scrollState.maxValue)
                scrollState.scrollTo(target)
            }
        }

        // Auto-follow playhead on zoomed-in timeline (playing or paused/stepping) unless actively dragging
        LaunchedEffect(positionMs, isPlaying, zoomLevel, isDraggingTimeline) {
            if (!isDraggingTimeline && zoomLevel > 1.01f && durationMs > 0L && trackWidthPx > 0f) {
                val playX = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) * trackWidthPx + padPx
                val marginPx = with(density) { if (isPlaying) 24.dp.toPx() else 16.dp.toPx() }
                val viewStart = scrollState.value.toFloat()
                val viewEnd = viewStart + viewportWidthPx
                if (playX < viewStart + (if (isPlaying) 0f else marginPx) || playX > viewEnd - marginPx) {
                    val targetRatio = if (isPlaying) 0.25f else 0.5f
                    val target = (playX - viewportWidthPx * targetRatio).roundToInt().coerceIn(0, scrollState.maxValue)
                    scrollState.scrollTo(target)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Scroll) {
                                val delta = event.changes.firstOrNull()?.scrollDelta ?: Offset.Zero
                                if (event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed) {
                                    val factor = if (delta.y < 0f) 1.25f else 0.8f
                                    val next = (currentZoom * factor).coerceIn(1f, currentMaxZoom)
                                    currentOnZoomChange(if (next < 1.03f) 1f else next)
                                    event.changes.forEach { it.consume() }
                                } else if (currentZoom > 1.01f && abs(delta.y) > abs(delta.x) && delta.y != 0f) {
                                    scope.launch {
                                        val next = (scrollState.value + (delta.y * 48f).roundToInt())
                                            .coerceIn(0, scrollState.maxValue)
                                        scrollState.scrollTo(next)
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                },
        ) {
            if (durationMs > 0L) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val canSetStart = supportsExport && timeline.trimStart(positionMs) != timeline
                        val canSetEnd = supportsExport && timeline.trimEnd(positionMs) != timeline
                        TimelineSmallChip(
                            icon = TrimStartIcon,
                            label = stringResource(Res.string.media_editor_video_set_start),
                            tooltip = stringResource(Res.string.media_editor_video_set_start_tooltip),
                            enabled = canSetStart,
                            onClick = {
                                val next = timeline.trimStart(positionMs)
                                if (next != timeline) {
                                    onTimelineChange(next)
                                    next.segmentAt(positionMs)?.let { onSelectSegment(it.id) }
                                }
                            },
                        )
                        TimelineSmallChip(
                            icon = TrimEndIcon,
                            label = stringResource(Res.string.media_editor_video_set_end),
                            tooltip = stringResource(Res.string.media_editor_video_set_end_tooltip),
                            enabled = canSetEnd,
                            onClick = {
                                val next = timeline.trimEnd(positionMs)
                                if (next != timeline) {
                                    onTimelineChange(next)
                                    next.segmentAt(positionMs)?.let { onSelectSegment(it.id) }
                                }
                            },
                        )
                        if (zoomLevel > 1.01f && trackWidthPx > 0f) {
                            val totalSpanPx = trackWidthPx + with(density) { 16.dp.toPx() }
                            val visStartMs = ((scrollState.value.toFloat() / totalSpanPx).coerceIn(0f, 1f) * durationMs).roundToLong()
                            val visEndMs = (((scrollState.value.toFloat() + viewportWidthPx) / totalSpanPx).coerceIn(0f, 1f) * durationMs).roundToLong()
                            Text(
                                text = "${noteeTimeOf(visStartMs)} – ${noteeTimeOf(visEndMs)}",
                                style = quiet(11.5.sp),
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val zoomLabel = "${zoomLevel.roundToInt().coerceAtLeast(1)}×"
                        StepSmallButton(
                            label = "−",
                            tooltip = stringResource(Res.string.media_editor_video_zoom_out),
                            enabled = zoomLevel > 1.01f,
                            onClick = {
                                val next = (zoomLevel / 2f).coerceAtLeast(1f)
                                onZoomChange(if (next < 1.05f) 1f else next)
                            },
                        )
                        StepSmallButton(
                            label = zoomLabel,
                            tooltip = stringResource(Res.string.media_editor_video_zoom_reset),
                            enabled = zoomLevel > 1.01f,
                            onClick = { onZoomChange(1f) },
                        )
                        StepSmallButton(
                            label = "+",
                            tooltip = stringResource(Res.string.media_editor_video_zoom_in),
                            enabled = zoomLevel < maxZoom - 0.01f,
                            onClick = { onZoomChange((zoomLevel * 2f).coerceAtMost(maxZoom)) },
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState),
                ) {
                    if (durationMs > 0L) {
                        val rulerTextStyle = words(10.sp, FontWeight.Medium, colors.textFaded)
                        val tickColor = colors.dividerSoft
                        val majorTickColor = colors.textHint
                        Canvas(
                            modifier = Modifier
                                .width(zoomedTrackWidthDp + 16.dp)
                                .height(16.dp)
                                .padding(horizontal = 8.dp),
                        ) {
                            if (size.width <= 0f || durationMs <= 0L) return@Canvas
                            val candidatesMs = longArrayOf(
                                500L, 1_000L, 2_000L, 5_000L, 10_000L, 15_000L, 30_000L,
                                60_000L, 120_000L, 300_000L, 600_000L, 900_000L, 1_800_000L,
                            )
                            val minSpacingPx = 86.dp.toPx()
                            val stepMs = candidatesMs.firstOrNull { candidate ->
                                (candidate.toFloat() / durationMs.toFloat()) * size.width >= minSpacingPx
                            } ?: candidatesMs.last()
                            val minorDiv = when (stepMs) {
                                2_000L -> 4
                                15_000L -> 3
                                else -> 5
                            }
                            val minorStepMs = (stepMs / minorDiv).coerceAtLeast(100L)

                            val visStartX = (scrollState.value.toFloat() - padPx - 80.dp.toPx()).coerceIn(0f, size.width)
                            val visEndX = (scrollState.value.toFloat() + viewportWidthPx - padPx + 80.dp.toPx()).coerceIn(0f, size.width)
                            val visStartMs = ((visStartX / size.width) * durationMs).toLong().coerceAtLeast(0L)
                            val visEndMs = ((visEndX / size.width) * durationMs).toLong().coerceAtMost(durationMs)

                            val firstMinor = (visStartMs / minorStepMs) * minorStepMs
                            var tMinor = firstMinor
                            while (tMinor <= visEndMs) {
                                val x = (tMinor.toFloat() / durationMs.toFloat()) * size.width
                                val isMajor = tMinor % stepMs == 0L
                                val tickTop = if (isMajor) size.height - 6.dp.toPx() else size.height - 3.dp.toPx()
                                drawLine(
                                    color = if (isMajor) majorTickColor else tickColor,
                                    start = Offset(x, tickTop),
                                    end = Offset(x, size.height),
                                    strokeWidth = 1.dp.toPx(),
                                )
                                tMinor += minorStepMs
                            }

                            val firstMajor = (visStartMs / stepMs) * stepMs
                            var tMajor = firstMajor
                            var lastLabelRight = -1000f
                            while (tMajor <= visEndMs) {
                                val x = (tMajor.toFloat() / durationMs.toFloat()) * size.width
                                val label = if (stepMs < 1_000L) formatVideoTimeMs(tMajor) else noteeTimeOf(tMajor)
                                val measured = textMeasurer.measure(label, style = rulerTextStyle)
                                val labelLeft = (x + 3.dp.toPx()).coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
                                if (labelLeft >= lastLabelRight + 6.dp.toPx()) {
                                    drawText(measured, topLeft = Offset(labelLeft, 0f))
                                    lastLabelRight = labelLeft + measured.size.width
                                }
                                tMajor += stepMs
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(zoomedTrackWidthDp + 16.dp)
                            .height(66.dp)
                            .padding(horizontal = 8.dp)
                            .semantics { contentDescription = timelineA11y }
                            .onSizeChanged { trackWidthPx = it.width.toFloat() }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val dur = currentDuration
                        val widthPx = size.width.toFloat()
                        if (dur <= 0L || widthPx <= 0f) return@awaitEachGesture

                        val tl = currentTimeline
                        fun xToMs(x: Float): Long = ((x / widthPx).coerceIn(0f, 1f) * dur).roundToLong()
                        fun msToX(ms: Long): Float = (ms.toFloat() / dur.toFloat()) * widthPx

                        val startTrimMs = if (tl.segments.firstOrNull()?.kept == false) tl.segments.first().endMs else 0L
                        val endTrimMs = if (tl.segments.lastOrNull()?.kept == false) tl.segments.last().startMs else dur

                        var mode: TimelineDragMode = TimelineDragMode.Scrub
                        if (currentSupportsExport && down.position.y >= handleTopPx) {
                            var bestDist = handleHitPx
                            for (i in 0 until tl.segments.lastIndex) {
                                val bx = msToX(tl.segments[i].endMs)
                                val d = abs(down.position.x - bx)
                                if (d <= bestDist) {
                                    bestDist = d
                                    mode = TimelineDragMode.Boundary(i)
                                }
                            }
                            if (mode == TimelineDragMode.Scrub && abs(down.position.x - msToX(startTrimMs)) <= handleHitPx) {
                                mode = TimelineDragMode.TrimStart
                            } else if (mode == TimelineDragMode.Scrub && abs(down.position.x - msToX(endTrimMs)) <= handleHitPx) {
                                mode = TimelineDragMode.TrimEnd
                            }
                        }

                        var dragX = down.position.x.coerceIn(0f, widthPx)
                        val initialMs = xToMs(dragX)
                        isDraggingTimeline = true
                        activeDragMs = initialMs
                        activeDragXInTrack = dragX
                        if (mode == TimelineDragMode.Scrub) {
                            tl.segmentAt(initialMs)?.let { currentOnSelectSegment(it.id) }
                            currentOnSeek(initialMs)
                        }

                        down.consume()
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val delta = change.positionChange()
                                if (delta != Offset.Zero) {
                                    change.consume()
                                    val sensitivity = if (event.keyboardModifiers.isShiftPressed) 0.15f else 1f
                                    dragX = (dragX + delta.x * sensitivity).coerceIn(0f, widthPx)
                                    val ms = xToMs(dragX)
                                    activeDragMs = ms
                                    activeDragXInTrack = dragX
                                    when (val activeMode = mode) {
                                        TimelineDragMode.Scrub -> {
                                            currentTimeline.segmentAt(ms)?.let { currentOnSelectSegment(it.id) }
                                            currentOnSeek(ms)
                                        }
                                        TimelineDragMode.TrimStart -> {
                                            currentOnTimelineChange(currentTimeline.trimStart(ms))
                                            currentOnSeek(ms)
                                        }
                                        TimelineDragMode.TrimEnd -> {
                                            currentOnTimelineChange(currentTimeline.trimEnd(ms))
                                            currentOnSeek(ms)
                                        }
                                        is TimelineDragMode.Boundary -> {
                                            currentOnTimelineChange(currentTimeline.moveBoundary(activeMode.leftIndex, ms))
                                            currentOnSeek(ms)
                                        }
                                    }
                                }
                            }
                        } finally {
                            activeDragMs = null
                            isDraggingTimeline = false
                        }
                    }
                },
            contentAlignment = Alignment.TopStart,
        ) {
        // Filmstrip base bar
        Box(
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Notee.colors.insetBg)
                .border(1.dp, Notee.colors.dividerSoft, RoundedCornerShape(8.dp)),
        ) {
            if (thumbnails.isNotEmpty()) {
                Row(Modifier.fillMaxSize()) {
                    thumbnails.forEach { bmp ->
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }

            // Segment masks + hatch + boundary lines
            Canvas(Modifier.fillMaxSize()) {
                if (durationMs <= 0L) return@Canvas
                timeline.segments.forEach { seg ->
                    val leftX = (seg.startMs.toFloat() / durationMs.toFloat()) * size.width
                    val rightX = (seg.endMs.toFloat() / durationMs.toFloat()) * size.width
                    val segW = (rightX - leftX).coerceAtLeast(1f)
                    if (!seg.kept) {
                        drawRect(
                            color = Color.Black.copy(alpha = 0.68f),
                            topLeft = Offset(leftX, 0f),
                            size = androidx.compose.ui.geometry.Size(segW, size.height),
                        )
                        val spacing = 10.dp.toPx()
                        var sx = leftX - size.height
                        while (sx < rightX) {
                            val x1 = sx.coerceIn(leftX, rightX)
                            val y1 = if (sx < leftX) (leftX - sx) else 0f
                            val ex = sx + size.height
                            val x2 = ex.coerceIn(leftX, rightX)
                            val y2 = if (ex > rightX) size.height - (ex - rightX) else size.height
                            if (x2 > x1) {
                                drawLine(
                                    color = Color.White.copy(alpha = 0.28f),
                                    start = Offset(x1, y1),
                                    end = Offset(x2, y2),
                                    strokeWidth = 1.2.dp.toPx(),
                                )
                            }
                            sx += spacing
                        }
                    }
                    if (seg.id == selectedSegmentId && timeline.segments.size > 1) {
                        if (seg.kept) {
                            drawRect(
                                color = accent.copy(alpha = 0.14f),
                                topLeft = Offset(leftX, 0f),
                                size = androidx.compose.ui.geometry.Size(segW, size.height),
                            )
                        }
                        drawRect(
                            color = accent,
                            topLeft = Offset(leftX + 1.25.dp.toPx(), 1.25.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(
                                (segW - 2.5.dp.toPx()).coerceAtLeast(1f),
                                size.height - 2.5.dp.toPx(),
                            ),
                            style = Stroke(width = 2.5.dp.toPx()),
                        )
                    }
                }

                // Interior split dividers
                for (i in 0 until timeline.segments.lastIndex) {
                    val bx = (timeline.segments[i].endMs.toFloat() / durationMs.toFloat()) * size.width
                    drawLine(
                        color = Color.White,
                        start = Offset(bx, 0f),
                        end = Offset(bx, size.height),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }
        }

        // Playhead needle (drawn behind trim pills so handles stay crisp)
        if (durationMs > 0L && trackWidthPx > 0f) {
            Canvas(Modifier.matchParentSize()) {
                val playheadX = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) * size.width
                val topY = 8.dp.toPx()
                val bottomY = 62.dp.toPx()
                drawLine(
                    color = Color.Black.copy(alpha = 0.45f),
                    start = Offset(playheadX, topY),
                    end = Offset(playheadX, bottomY),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Butt,
                )
                drawLine(
                    color = Color.White,
                    start = Offset(playheadX, topY),
                    end = Offset(playheadX, bottomY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Butt,
                )
            }
        }

        // Outer trim pills + interior boundary pills
        if (durationMs > 0L && trackWidthPx > 0f && supportsExport) {
            val startTrimMs = if (timeline.segments.firstOrNull()?.kept == false) timeline.segments.first().endMs else 0L
            val endTrimMs = if (timeline.segments.lastOrNull()?.kept == false) timeline.segments.last().startMs else durationMs
            val startX = (startTrimMs.toFloat() / durationMs.toFloat()) * trackWidthPx
            val endX = (endTrimMs.toFloat() / durationMs.toFloat()) * trackWidthPx

            TrimGripPill(xPx = startX, isAccent = startTrimMs > 0L)
            TrimGripPill(xPx = endX, isAccent = endTrimMs < durationMs)

            for (i in 0 until timeline.segments.lastIndex) {
                val boundaryMs = timeline.segments[i].endMs
                if (boundaryMs != startTrimMs && boundaryMs != endTrimMs) {
                    val bx = (boundaryMs.toFloat() / durationMs.toFloat()) * trackWidthPx
                    TrimGripPill(xPx = bx, isAccent = false)
                }
            }
        }

        // Playhead top pointer above trim handles
        if (durationMs > 0L && trackWidthPx > 0f) {
            val playheadHeadColor = Notee.colors.textDefault
            val playheadHeadOutline = Notee.colors.dialogBg
            Canvas(Modifier.matchParentSize()) {
                val playheadX = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) * size.width
                val halfW = 5.dp.toPx()
                val topY = 0.5.dp.toPx()
                val shoulderY = 4.5.dp.toPx()
                val tipY = 9.dp.toPx()
                val path = Path().apply {
                    moveTo(playheadX - halfW, topY)
                    lineTo(playheadX + halfW, topY)
                    lineTo(playheadX + halfW, shoulderY)
                    lineTo(playheadX, tipY)
                    lineTo(playheadX - halfW, shoulderY)
                    close()
                }
                drawPath(
                    path = path,
                    color = playheadHeadOutline,
                    style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round),
                )
                drawPath(
                    path = path,
                    color = playheadHeadColor,
                )
            }
        }
            }
            }

                // Live floating timecode badge while dragging timeline/handles
                val dragMs = activeDragMs
                if (dragMs != null) {
                    val rawX = activeDragXInTrack + padPx - scrollState.value - dragBadgeWidthPx / 2f
                    val clampedX = rawX.roundToInt().coerceIn(0, (viewportWidthPx - dragBadgeWidthPx).roundToInt().coerceAtLeast(0))
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(clampedX, -with(density) { 4.dp.toPx() }.roundToInt()) }
                            .onSizeChanged { dragBadgeWidthPx = it.width }
                            .shadow(3.dp, RoundedCornerShape(5.dp))
                            .clip(RoundedCornerShape(5.dp))
                            .background(colors.dialogBg)
                            .border(1.dp, colors.accent, RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = formatVideoTimeMs(dragMs),
                            style = words(11.sp, FontWeight.SemiBold, colors.textDefault),
                        )
                    }
                }
            }

            if (zoomLevel > 1.01f && durationMs > 0L && scrollState.maxValue > 0 && trackWidthPx > 0f) {
                Spacer(Modifier.height(6.dp))
                val totalSpanPx = (scrollState.maxValue.toFloat() + viewportWidthPx).coerceAtLeast(1f)
                val thumbFraction = (viewportWidthPx / totalSpanPx).coerceIn(0.04f, 1f)
                val thumbOffsetFraction = (scrollState.value.toFloat() / totalSpanPx).coerceIn(0f, 1f - thumbFraction)
                val colors = Notee.colors
                var barWidthPx by remember { mutableStateOf(1f) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.insetBg)
                        .border(1.dp, colors.dividerSoft, RoundedCornerShape(5.dp))
                        .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .pointerInput(scrollState.maxValue, thumbFraction) {
                            fun panToBarX(x: Float) {
                                val clickFrac = (x / barWidthPx).coerceIn(0f, 1f)
                                val centeredFrac = (clickFrac - thumbFraction / 2f).coerceIn(0f, (1f - thumbFraction).coerceAtLeast(0f))
                                val maxFrac = (1f - thumbFraction).coerceAtLeast(0.0001f)
                                val target = ((centeredFrac / maxFrac) * scrollState.maxValue).roundToInt()
                                    .coerceIn(0, scrollState.maxValue)
                                scope.launch { scrollState.scrollTo(target) }
                            }
                            detectDragGestures(
                                onDragStart = { start ->
                                    isDraggingTimeline = true
                                    panToBarX(start.x)
                                },
                                onDragEnd = { isDraggingTimeline = false },
                                onDragCancel = { isDraggingTimeline = false },
                                onDrag = { change, _ ->
                                    change.consume()
                                    panToBarX(change.position.x)
                                },
                            )
                        },
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        timeline.segments.forEach { seg ->
                            if (!seg.kept) {
                                val lx = (seg.startMs.toFloat() / durationMs.toFloat()) * size.width
                                val rx = (seg.endMs.toFloat() / durationMs.toFloat()) * size.width
                                drawRect(
                                    color = Color.Black.copy(alpha = 0.45f),
                                    topLeft = Offset(lx, 0f),
                                    size = androidx.compose.ui.geometry.Size((rx - lx).coerceAtLeast(1f), size.height),
                                )
                            }
                        }
                        val thumbL = thumbOffsetFraction * size.width
                        val thumbW = (thumbFraction * size.width).coerceAtLeast(14.dp.toPx())
                        drawRect(
                            color = colors.accent.copy(alpha = 0.24f),
                            topLeft = Offset(thumbL, 1f),
                            size = androidx.compose.ui.geometry.Size(thumbW, (size.height - 2f).coerceAtLeast(1f)),
                        )
                        drawRect(
                            color = colors.accent,
                            topLeft = Offset(thumbL, 1f),
                            size = androidx.compose.ui.geometry.Size(thumbW, (size.height - 2f).coerceAtLeast(1f)),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                        val px = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) * size.width
                        drawLine(
                            color = colors.textDefault,
                            start = Offset(px, 0f),
                            end = Offset(px, size.height),
                            strokeWidth = 1.5.dp.toPx(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineSmallChip(
    icon: ImageVector,
    label: String,
    tooltip: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val bg by animateColorAsState(
        when {
            !enabled -> rest.copy(alpha = 0.5f)
            isHovered -> colors.menuLit.compositeOver(rest)
            else -> rest
        },
        tween(120),
    )
    NoteeTooltip(labelResourceId = null, label = tooltip) {
        Row(
            modifier = Modifier
                .height(28.dp)
                .clip(shape)
                .background(bg)
                .border(1.dp, colors.dividerSoft, shape)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .semantics { contentDescription = tooltip }
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) colors.textFaded else colors.textHint,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                maxLines = 1,
                style = words(11.5.sp, FontWeight.Medium, if (enabled) colors.textDefault else colors.textHint),
            )
        }
    }
}

@Composable
private fun TrimGripPill(xPx: Float, isAccent: Boolean) {
    val density = LocalDensity.current
    val pillW = 8.dp
    val halfPx = with(density) { (pillW / 2).toPx() }.roundToInt()
    val topPx = with(density) { 10.dp.toPx() }.roundToInt()
    Box(
        modifier = Modifier
            .offset { IntOffset(xPx.roundToInt() - halfPx, topPx) }
            .width(pillW)
            .height(54.dp)
            .shadow(2.dp, RoundedCornerShape(4.dp))
            .clip(RoundedCornerShape(4.dp))
            .background(if (isAccent) Notee.colors.accent else Notee.colors.dialogBg)
            .border(1.dp, if (isAccent) Notee.colors.accent else Notee.colors.border, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(18.dp)
                .background(if (isAccent) Notee.colors.onAccent else Notee.colors.textFaded, RoundedCornerShape(1.dp)),
        )
    }
}

@Composable
private fun TransportIconButton(
    icon: ImageVector,
    tooltip: String,
    enabled: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val bg by animateColorAsState(
        when {
            highlighted -> colors.accent
            !enabled -> rest.copy(alpha = 0.5f)
            isHovered -> colors.menuLit.compositeOver(rest)
            else -> rest
        },
        tween(120),
    )
    NoteeTooltip(labelResourceId = null, label = tooltip) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(shape)
                .background(bg)
                .border(1.dp, if (highlighted) colors.accent else colors.dividerSoft, shape)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .semantics { contentDescription = tooltip }
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    highlighted -> colors.onAccent
                    !enabled -> colors.textHint
                    else -> colors.icon
                },
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun StepSmallButton(
    label: String,
    tooltip: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val bg by animateColorAsState(
        when {
            !enabled -> rest.copy(alpha = 0.5f)
            isHovered -> colors.menuLit.compositeOver(rest)
            else -> rest
        },
        tween(120),
    )
    NoteeTooltip(labelResourceId = null, label = tooltip) {
        Box(
            modifier = Modifier
                .height(34.dp)
                .clip(shape)
                .background(bg)
                .border(1.dp, colors.dividerSoft, shape)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .semantics { contentDescription = tooltip }
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = words(12.sp, FontWeight.Medium, if (enabled) colors.textDefault else colors.textHint),
            )
        }
    }
}

@Composable
private fun TimelineActionChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    isEmphasized: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val bg by animateColorAsState(
        when {
            isEmphasized && enabled -> colors.accent.copy(alpha = if (isHovered) 0.22f else 0.14f).compositeOver(colors.dialogBg)
            !enabled -> rest.copy(alpha = 0.55f)
            isHovered -> colors.menuLit.compositeOver(rest)
            else -> rest
        },
        tween(120),
    )
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (isEmphasized && enabled) colors.accent.copy(alpha = 0.6f) else colors.dividerSoft, shape)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> colors.textHint
                isEmphasized -> colors.accent
                else -> colors.textFaded
            },
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            maxLines = 1,
            style = words(
                size = 12.5.sp,
                weight = if (isEmphasized && enabled) FontWeight.SemiBold else FontWeight.Medium,
                color = when {
                    !enabled -> colors.textHint
                    else -> colors.textDefault
                },
            ),
        )
    }
}

@Composable
private fun AudioTrackSelectorRow(
    audioTracks: List<VideoAudioTrack>,
    selectedAudioTrackIndex: Int?,
    onSelectAudioTrack: (Int) -> Unit,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val trackPrefix = stringResource(Res.string.media_editor_video_audio_track_number)
    val noAudioLabel = stringResource(Res.string.media_editor_video_audio_none)
    val audioTitle = stringResource(Res.string.media_editor_video_audio_track)
    val selectedTrack = audioTracks.firstOrNull { it.index == selectedAudioTrackIndex }
        ?: if (selectedAudioTrackIndex == -1) null else audioTracks.firstOrNull()
    val currentLabel = if (selectedAudioTrackIndex == -1) noAudioLabel else selectedTrack?.displayLabel(trackPrefix) ?: noAudioLabel
    var isMenuOpen by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val bg by animateColorAsState(if (isHovered || isMenuOpen) colors.menuLit.compositeOver(rest) else rest, tween(120))

    val entries = buildList {
        audioTracks.forEach { track ->
            val selected = selectedAudioTrackIndex == track.index ||
                (selectedAudioTrackIndex == null && track == selectedTrack)
            add(
                NoteeMenuEntry.Action(
                    label = track.displayLabel(trackPrefix),
                    icon = if (selected) Icons.Filled.Check else NoteeIconPack.VolumeUp,
                    iconTint = if (selected) colors.accent else null,
                    onClick = { onSelectAudioTrack(track.index) },
                )
            )
        }
        add(NoteeMenuEntry.Divider)
        val mutedSelected = selectedAudioTrackIndex == -1
        add(
            NoteeMenuEntry.Action(
                label = noAudioLabel,
                icon = if (mutedSelected) Icons.Filled.Check else NoteeIconPack.VolumeOff,
                iconTint = if (mutedSelected) colors.accent else null,
                onClick = { onSelectAudioTrack(-1) },
            )
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (selectedAudioTrackIndex == -1) NoteeIconPack.VolumeOff else NoteeIconPack.VolumeUp,
            contentDescription = null,
            tint = colors.textFaded,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = audioTitle,
            style = words(12.5.sp, FontWeight.Medium, colors.textFaded),
        )
        Box {
            Row(
                modifier = Modifier
                    .height(32.dp)
                    .clip(shape)
                    .background(bg)
                    .border(1.dp, colors.dividerSoft, shape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                        isMenuOpen = true
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = currentLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = words(12.5.sp, FontWeight.Medium, colors.textDefault),
                )
                Icon(
                    imageVector = NoteeIconPack.CaretRight,
                    contentDescription = null,
                    tint = colors.textFaded,
                    modifier = Modifier.size(13.dp),
                )
            }
            NoteeMenu(
                expanded = isMenuOpen,
                onDismissRequest = { isMenuOpen = false },
                entries = entries,
                at = null,
            )
        }
    }
}
