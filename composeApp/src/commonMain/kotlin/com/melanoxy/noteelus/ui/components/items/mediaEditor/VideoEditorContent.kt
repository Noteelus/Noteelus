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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.services.Video
import com.melanoxy.noteelus.data.services.VideoCutTimeline
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeTimeOf
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.quiet
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.words
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.Notee
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_media_editor_timeline
import noteelus.composeapp.generated.resources.media_editor_video_cut_segment
import noteelus.composeapp.generated.resources.media_editor_video_export_unavailable
import noteelus.composeapp.generated.resources.media_editor_video_frame_preview_hint
import noteelus.composeapp.generated.resources.media_editor_video_hint
import noteelus.composeapp.generated.resources.media_editor_video_keep_segment
import noteelus.composeapp.generated.resources.media_editor_video_merge
import noteelus.composeapp.generated.resources.media_editor_video_pause
import noteelus.composeapp.generated.resources.media_editor_video_play
import noteelus.composeapp.generated.resources.media_editor_video_split
import noteelus.composeapp.generated.resources.media_editor_video_step_back
import noteelus.composeapp.generated.resources.media_editor_video_step_back_10s
import noteelus.composeapp.generated.resources.media_editor_video_step_back_1s
import noteelus.composeapp.generated.resources.media_editor_video_step_forward
import noteelus.composeapp.generated.resources.media_editor_video_step_forward_10s
import noteelus.composeapp.generated.resources.media_editor_video_step_forward_1s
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
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onSelectSegment: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onStepSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPositionMs by rememberUpdatedState(positionMs)
    val currentTimeline by rememberUpdatedState(timeline)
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
                        onStepSeek(-STEP_SMALL_MS)
                        true
                    }
                    Key.DirectionRight -> {
                        onStepSeek(STEP_SMALL_MS)
                        true
                    }
                    Key.S -> {
                        val (next, rightId) = currentTimeline.splitAt(currentPositionMs)
                        if (rightId != null) {
                            onTimelineChange(next)
                            onSelectSegment(rightId)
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
                    text = "${noteeTimeOf(positionMs)} / ${noteeTimeOf(durationMs)}",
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
                        val (next, rightId) = currentTimeline.splitAt(currentPositionMs)
                        if (rightId != null) {
                            onTimelineChange(next)
                            onSelectSegment(rightId)
                        }
                    },
                )
                val isSelectedKept = selectedSegment?.kept != false
                TimelineActionChip(
                    icon = if (isSelectedKept) ScissorsIcon else KeepCheckIcon,
                    label = stringResource(
                        if (isSelectedKept) Res.string.media_editor_video_cut_segment
                        else Res.string.media_editor_video_keep_segment
                    ),
                    enabled = canToggleCut && supportsExport,
                    isEmphasized = !isSelectedKept,
                    onClick = {
                        selectedSegment?.let { seg ->
                            onTimelineChange(timeline.toggleKept(seg.id))
                        }
                    },
                )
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

        Spacer(Modifier.height(10.dp))

        // Multi-segment Filmstrip Timeline
        VideoCutFilmstripTimeline(
            durationMs = durationMs,
            thumbnails = thumbnails,
            timeline = timeline,
            selectedSegmentId = selectedSegment?.id ?: -1L,
            positionMs = positionMs,
            supportsExport = supportsExport,
            onTimelineChange = onTimelineChange,
            onSelectSegment = onSelectSegment,
            onSeek = onSeek,
        )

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

@Composable
private fun VideoCutFilmstripTimeline(
    durationMs: Long,
    thumbnails: List<ImageBitmap?>,
    timeline: VideoCutTimeline,
    selectedSegmentId: Long,
    positionMs: Long,
    supportsExport: Boolean,
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onSelectSegment: (Long) -> Unit,
    onSeek: (Long) -> Unit,
) {
    val density = LocalDensity.current
    val timelineA11y = stringResource(Res.string.a11y_media_editor_timeline)
    val accent = Notee.colors.accent
    val handleHitPx = with(density) { 12.dp.toPx() }
    val currentTimeline by rememberUpdatedState(timeline)
    val currentDuration by rememberUpdatedState(durationMs)
    val currentSupportsExport by rememberUpdatedState(supportsExport)
    val currentOnTimelineChange by rememberUpdatedState(onTimelineChange)
    val currentOnSelectSegment by rememberUpdatedState(onSelectSegment)
    val currentOnSeek by rememberUpdatedState(onSeek)
    var trackWidthPx by remember { mutableStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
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
                    if (currentSupportsExport) {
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

                    val initialMs = xToMs(down.position.x)
                    if (mode == TimelineDragMode.Scrub) {
                        tl.segmentAt(initialMs)?.let { currentOnSelectSegment(it.id) }
                        currentOnSeek(initialMs)
                    }

                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        if (change.positionChange() != Offset.Zero) {
                            change.consume()
                            val ms = xToMs(change.position.x)
                            when (val activeMode = mode) {
                                TimelineDragMode.Scrub -> currentOnSeek(ms)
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
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Filmstrip base bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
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
                        drawRect(
                            color = accent,
                            topLeft = Offset(leftX + 1.dp.toPx(), 1.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(
                                (segW - 2.dp.toPx()).coerceAtLeast(1f),
                                size.height - 2.dp.toPx(),
                            ),
                            style = Stroke(width = 2.dp.toPx()),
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

        // Playhead needle
        if (durationMs > 0L && trackWidthPx > 0f) {
            val playheadX = ((positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) * trackWidthPx).roundToInt()
            val needleHalfPx = with(density) { 1.5.dp.toPx() }.roundToInt()
            Column(
                modifier = Modifier.offset { IntOffset(playheadX - needleHalfPx - with(density) { 3.dp.toPx() }.roundToInt(), 0) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(54.dp)
                        .background(Color.White, RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

@Composable
private fun TrimGripPill(xPx: Float, isAccent: Boolean) {
    val density = LocalDensity.current
    val pillW = 8.dp
    val halfPx = with(density) { (pillW / 2).toPx() }.roundToInt()
    Box(
        modifier = Modifier
            .offset { IntOffset(xPx.roundToInt() - halfPx, 0) }
            .width(pillW)
            .height(56.dp)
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
