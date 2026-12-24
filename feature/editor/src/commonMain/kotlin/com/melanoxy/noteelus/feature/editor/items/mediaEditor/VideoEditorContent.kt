package com.melanoxy.noteelus.feature.editor.items.mediaEditor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.icons.DeleteEffectIcon
import com.melanoxy.noteelus.core.designsystem.icons.EffectBlurIcon
import com.melanoxy.noteelus.core.designsystem.icons.EffectSpeedIcon
import com.melanoxy.noteelus.core.designsystem.icons.EffectSpotlightIcon
import com.melanoxy.noteelus.core.designsystem.icons.EffectTextBgIcon
import com.melanoxy.noteelus.core.designsystem.icons.EffectTextIcon
import com.melanoxy.noteelus.core.designsystem.icons.EffectZoomIcon
import com.melanoxy.noteelus.core.designsystem.icons.EffectsSparkleIcon
import com.melanoxy.noteelus.core.designsystem.icons.KeepCheckIcon
import com.melanoxy.noteelus.core.designsystem.icons.MergeIcon
import com.melanoxy.noteelus.core.designsystem.icons.RestartPlaybackIcon
import com.melanoxy.noteelus.core.designsystem.icons.ScissorsIcon
import com.melanoxy.noteelus.core.designsystem.icons.SplitIcon
import com.melanoxy.noteelus.core.designsystem.icons.TrimEndIcon
import com.melanoxy.noteelus.core.designsystem.icons.TrimStartIcon
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.VideoAudioTrack
import com.melanoxy.noteelus.core.platform.VideoCutTimeline
import com.melanoxy.noteelus.core.platform.VideoEffectSpan
import com.melanoxy.noteelus.core.platform.VideoEffectTimeline
import com.melanoxy.noteelus.core.platform.VideoEffectType
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.core.platform.evaluateVideoEffectProgress
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.noteeTimeOf
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.quiet
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.words
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.VolumeOff
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.VolumeUp
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_media_editor_effects_track
import com.melanoxy.noteelus.core.resources.a11y_media_editor_timeline
import com.melanoxy.noteelus.core.resources.media_editor_video_add_effect
import com.melanoxy.noteelus.core.resources.media_editor_video_audio_none
import com.melanoxy.noteelus.core.resources.media_editor_video_audio_track
import com.melanoxy.noteelus.core.resources.media_editor_video_audio_track_number
import com.melanoxy.noteelus.core.resources.media_editor_video_cut_segment
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_blur
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_delete
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_done
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_region_hint
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_speed
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_spotlight
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_strength_medium
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_strength_soft
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_strength_strong
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_text
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_text_bg
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_text_default
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_text_hint
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_text_placeholder
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_zoom
import com.melanoxy.noteelus.core.resources.media_editor_video_effect_zoom_hint
import com.melanoxy.noteelus.core.resources.media_editor_video_effects_track_hint
import com.melanoxy.noteelus.core.resources.media_editor_video_export_unavailable
import com.melanoxy.noteelus.core.resources.media_editor_video_frame_preview_hint
import com.melanoxy.noteelus.core.resources.media_editor_video_hint
import com.melanoxy.noteelus.core.resources.media_editor_video_keep_segment
import com.melanoxy.noteelus.core.resources.media_editor_video_merge
import com.melanoxy.noteelus.core.resources.media_editor_video_pause
import com.melanoxy.noteelus.core.resources.media_editor_video_play
import com.melanoxy.noteelus.core.resources.media_editor_video_restart
import com.melanoxy.noteelus.core.resources.media_editor_video_set_end
import com.melanoxy.noteelus.core.resources.media_editor_video_set_end_tooltip
import com.melanoxy.noteelus.core.resources.media_editor_video_set_start
import com.melanoxy.noteelus.core.resources.media_editor_video_set_start_tooltip
import com.melanoxy.noteelus.core.resources.media_editor_video_split
import com.melanoxy.noteelus.core.resources.media_editor_video_step_back
import com.melanoxy.noteelus.core.resources.media_editor_video_step_back_10s
import com.melanoxy.noteelus.core.resources.media_editor_video_step_forward
import com.melanoxy.noteelus.core.resources.media_editor_video_step_forward_10s
import com.melanoxy.noteelus.core.resources.media_editor_video_zoom_in
import com.melanoxy.noteelus.core.resources.media_editor_video_zoom_out
import com.melanoxy.noteelus.core.resources.media_editor_video_zoom_reset
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val STEP_SMALL_MS = 100L
private const val STEP_TEN_SECONDS_MS = 10_000L

private val PlayheadRed = Color(0xFFEF4444)
private val EffectZoomBlueLight = Color(0xFF2182D8)
private val EffectZoomBlueDark = Color(0xFF3A96E8)
private val EffectSpotlightAmber = Color(0xFFD97706)
private val EffectBlurPurple = Color(0xFF7C3AED)
private val EffectSpeedEmerald = Color(0xFF059669)
private val EffectTextRoseLight = Color(0xFFDB2777)
private val EffectTextRoseDark = Color(0xFFEC4899)

private val TextEffectColorPresets = listOf(
    0xFFFFFFFF.toInt(),
    0xFF111827.toInt(),
    0xFFFACC15.toInt(),
    0xFF38BDF8.toInt(),
    0xFFFB7185.toInt(),
)

private fun effectZoomBlue(isDark: Boolean): Color =
    if (isDark) EffectZoomBlueDark else EffectZoomBlueLight

private fun effectColorOf(type: VideoEffectType, isDark: Boolean): Color = when (type) {
    VideoEffectType.ZOOM -> effectZoomBlue(isDark)
    VideoEffectType.SPOTLIGHT -> EffectSpotlightAmber
    VideoEffectType.BLUR -> EffectBlurPurple
    VideoEffectType.SPEED -> EffectSpeedEmerald
    VideoEffectType.TEXT -> if (isDark) EffectTextRoseDark else EffectTextRoseLight
}

internal data class PendingEffectDrop(
    val type: VideoEffectType,
    val centerMs: Long,
)

private data class ActiveEffectDrag(
    val type: VideoEffectType,
    val pointerInRoot: Offset,
)

private class TimelineDropGeometry(
    var viewportBoundsInRoot: Rect = Rect.Zero,
    var padPx: Float = 0f,
    var trackWidthPx: Float = 0f,
    var scrollX: Float = 0f,
)

fun mapRootPointerToTimelineMs(
    pointerInRoot: Offset,
    viewportBoundsInRoot: Rect,
    padPx: Float,
    trackWidthPx: Float,
    scrollX: Float,
    durationMs: Long,
    verticalSlopPx: Float = 16f,
): Long? {
    if (durationMs <= 0L || trackWidthPx <= 0f || viewportBoundsInRoot.isEmpty) return null
    if (pointerInRoot.y < viewportBoundsInRoot.top - verticalSlopPx ||
        pointerInRoot.y > viewportBoundsInRoot.bottom + verticalSlopPx
    ) return null
    if (pointerInRoot.x < viewportBoundsInRoot.left - padPx ||
        pointerInRoot.x > viewportBoundsInRoot.right + padPx
    ) return null
    val xInTrack = (pointerInRoot.x - viewportBoundsInRoot.left) + scrollX - padPx
    val frac = (xInTrack / trackWidthPx).coerceIn(0f, 1f)
    return (frac * durationMs).roundToLong()
}

fun computeDroppedEffectStartMs(
    dropCenterMs: Long,
    durationMs: Long,
    defaultSpanMs: Long = 2_500L,
): Long {
    val span = minOf(defaultSpanMs, durationMs).coerceAtLeast(0L)
    return (dropCenterMs - span / 2L).coerceIn(0L, (durationMs - span).coerceAtLeast(0L))
}

private fun formatSpeedMultiplier(speed: Float): String {
    val rounded = (speed * 10f).roundToInt() / 10f
    return if (abs(rounded - rounded.roundToInt()) < 0.05f) {
        "${rounded.roundToInt()}×"
    } else {
        "${rounded}×"
    }
}

private fun formatCutBadgeDuration(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    return if (safe >= 1000L) {
        val sec = (safe / 1000.0).roundToInt().coerceAtLeast(1)
        "${sec}s"
    } else {
        val tenths = (safe / 100.0).roundToInt().coerceAtLeast(1)
        "0.${tenths}s"
    }
}

private sealed interface TimelineDragMode {
    data object Scrub : TimelineDragMode
    data object TrimStart : TimelineDragMode
    data object TrimEnd : TimelineDragMode
    data class Boundary(val leftIndex: Int) : TimelineDragMode
}

private sealed interface EffectDragMode {
    data class Move(val effectId: Long, val offsetMs: Long) : EffectDragMode
    data class ResizeStart(val effectId: Long) : EffectDragMode
    data class ResizeEnd(val effectId: Long) : EffectDragMode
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

private inline fun applyVideoTrim(
    timeline: VideoCutTimeline,
    positionMs: Long,
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onSelectSegment: (Long) -> Unit,
    transform: (VideoCutTimeline, Long) -> VideoCutTimeline,
) {
    val next = transform(timeline, positionMs)
    if (next != timeline) {
        onTimelineChange(next)
        next.segmentAt(positionMs)?.let { onSelectSegment(it.id) }
    }
}

internal fun applyVideoTrimStart(
    timeline: VideoCutTimeline,
    positionMs: Long,
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onSelectSegment: (Long) -> Unit,
) = applyVideoTrim(timeline, positionMs, onTimelineChange, onSelectSegment, VideoCutTimeline::trimStart)

internal fun applyVideoTrimEnd(
    timeline: VideoCutTimeline,
    positionMs: Long,
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onSelectSegment: (Long) -> Unit,
) = applyVideoTrim(timeline, positionMs, onTimelineChange, onSelectSegment, VideoCutTimeline::trimEnd)

internal fun applyVideoSplit(
    timeline: VideoCutTimeline,
    positionMs: Long,
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onSelectSegment: (Long) -> Unit,
) {
    val (next, selectedId) = timeline.splitAndSelect(positionMs)
    if (selectedId != null) {
        onTimelineChange(next)
        onSelectSegment(selectedId)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoEditorContent(
    video: Video?,
    fallbackPoster: VideoPoster?,
    durationMs: Long,
    thumbnails: List<ImageBitmap?>,
    timeline: VideoCutTimeline,
    effects: VideoEffectTimeline = VideoEffectTimeline(),
    selectedEffectId: Long? = null,
    supportsEffects: Boolean = false,
    selectedSegmentId: Long,
    positionMs: Long,
    isPlaying: Boolean,
    canPlay: Boolean = video != null,
    isPreparingPreview: Boolean = false,
    supportsExport: Boolean,
    isNarrow: Boolean,
    audioTracks: List<VideoAudioTrack> = emptyList(),
    selectedAudioTrackIndex: Int? = null,
    onSelectAudioTrack: (Int) -> Unit = {},
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onEffectsChange: (VideoEffectTimeline) -> Unit = {},
    onSelectEffect: (Long?) -> Unit = {},
    onEffectTextFocusChanged: (Boolean) -> Unit = {},
    onSelectSegment: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onStepSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onRestartPlayback: () -> Unit = { onSeek(0L) },
    modifier: Modifier = Modifier,
) {
    val currentPositionMs by rememberUpdatedState(positionMs)
    val currentTimeline by rememberUpdatedState(timeline)
    val currentEffects by rememberUpdatedState(effects)
    val selectedEffect = remember(effects, selectedEffectId) { effects.effectById(selectedEffectId) }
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
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var addEffectBtnBounds by remember { mutableStateOf(Rect.Zero) }
    val triggerHoverInteraction = remember { MutableInteractionSource() }
    val isTriggerHovered by triggerHoverInteraction.collectIsHoveredAsState()
    val trayHoverInteraction = remember { MutableInteractionSource() }
    val isTrayHovered by trayHoverInteraction.collectIsHoveredAsState()
    var isEffectsTrayPinned by remember { mutableStateOf(false) }
    var isEffectsTrayVisible by remember { mutableStateOf(false) }
    var dismissedWhileHovered by remember { mutableStateOf(false) }
    var pendingAutoFocusTextEffectId by remember { mutableStateOf<Long?>(null) }
    val defaultEffectText = stringResource(Res.string.media_editor_video_effect_text_default)
    val timelineDropGeometry = remember { TimelineDropGeometry() }
    var activeEffectDrag by remember { mutableStateOf<ActiveEffectDrag?>(null) }
    val textOverlaySizes = remember { mutableStateMapOf<Long, IntSize>() }
    val density = LocalDensity.current
    val dropVerticalSlopPx = with(density) { 18.dp.toPx() }

    LaunchedEffect(isTriggerHovered, isTrayHovered) {
        if (!isTriggerHovered && !isTrayHovered) {
            dismissedWhileHovered = false
        }
    }
    LaunchedEffect(isTriggerHovered, isTrayHovered, isEffectsTrayPinned, dismissedWhileHovered, activeEffectDrag) {
        if (activeEffectDrag != null || isEffectsTrayPinned) {
            isEffectsTrayVisible = true
        } else if ((isTriggerHovered || isTrayHovered) && !dismissedWhileHovered) {
            if (!isEffectsTrayVisible) delay(45L)
            isEffectsTrayVisible = true
        } else {
            delay(180L)
            isEffectsTrayVisible = false
        }
    }
    val pendingDropMs: Long? = activeEffectDrag?.let { drag ->
        mapRootPointerToTimelineMs(
            pointerInRoot = drag.pointerInRoot,
            viewportBoundsInRoot = timelineDropGeometry.viewportBoundsInRoot,
            padPx = timelineDropGeometry.padPx,
            trackWidthPx = timelineDropGeometry.trackWidthPx,
            scrollX = timelineDropGeometry.scrollX,
            durationMs = durationMs,
            verticalSlopPx = dropVerticalSlopPx,
        )
    }
    val pendingEffectDrop: PendingEffectDrop? = if (activeEffectDrag != null && pendingDropMs != null) {
        PendingEffectDrop(type = activeEffectDrag!!.type, centerMs = pendingDropMs)
    } else {
        null
    }

    val activeZoom = remember(effects, positionMs) {
        effects.effects
            .filter { it.type == VideoEffectType.ZOOM }
            .map { it to evaluateVideoEffectProgress(it, positionMs) }
            .filter { it.second > 0.001f }
            .maxByOrNull { (span, p) -> 1f + (span.intensity - 1f) * p }
    }
    val activeSpotlights = remember(effects, positionMs) {
        effects.effects
            .filter { it.type == VideoEffectType.SPOTLIGHT }
            .map { it to evaluateVideoEffectProgress(it, positionMs) }
            .filter { it.second > 0.001f }
    }
    val activeBlurs = remember(effects, positionMs) {
        effects.effects
            .filter { it.type == VideoEffectType.BLUR }
            .map { it to evaluateVideoEffectProgress(it, positionMs) }
            .filter { it.second > 0.001f }
    }
    val activeTexts = remember(effects, positionMs, selectedEffect, isPlaying) {
        val list = effects.effects
            .filter { it.type == VideoEffectType.TEXT && it.text.isNotBlank() }
            .map { it to evaluateVideoEffectProgress(it, positionMs) }
            .filter { it.second > 0.001f }
            .toMutableList()
        val sel = selectedEffect
        if (sel?.type == VideoEffectType.TEXT && !isPlaying && sel.text.isNotBlank() &&
            list.none { it.first.id == sel.id }
        ) {
            list += sel to 0.7f
        }
        list
    }
    val activeSpeed = remember(effects, positionMs) { effects.speedAt(positionMs) }

    Box(
        modifier = modifier
            .onGloballyPositioned { if (it.isAttached) rootCoords = it }
            .onSizeChanged { rootSize = it },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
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
            val selEff = selectedEffect
            val editZoomFocus = selEff?.type == VideoEffectType.ZOOM && !isPlaying
            val editRegion = (selEff?.type == VideoEffectType.SPOTLIGHT || selEff?.type == VideoEffectType.BLUR) && !isPlaying
            val editText = selEff?.type == VideoEffectType.TEXT && !isPlaying
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                var videoBoxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
                Box(
                    modifier = Modifier
                        .aspectRatio(videoRatio, matchHeightConstraintsFirst = (stageW / stageH) > videoRatio)
                        .clip(RoundedCornerShape(6.dp))
                        .onSizeChanged { videoBoxSize = it }
                        .then(
                            if (canPlay && !editZoomFocus && !editRegion && !editText) {
                                Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(onClick = onTogglePlay)
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    // Video content with live zoom transform
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val zPair = activeZoom
                                if (zPair != null && size.width > 1f && size.height > 1f) {
                                    val (span, p) = zPair
                                    val s = (1f + (span.intensity.coerceIn(1f, 4f) - 1f) * p).coerceAtLeast(1f)
                                    val viewW = size.width / s
                                    val viewH = size.height / s
                                    val vx = (span.focusX.coerceIn(0f, 1f) * size.width - viewW * 0.5f)
                                        .coerceIn(0f, (size.width - viewW).coerceAtLeast(0f))
                                    val vy = (span.focusY.coerceIn(0f, 1f) * size.height - viewH * 0.5f)
                                        .coerceIn(0f, (size.height - viewH).coerceAtLeast(0f))
                                    scaleX = s
                                    scaleY = s
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                                    translationX = -vx * s
                                    translationY = -vy * s
                                }
                            },
                    ) {
                        val fallbackPicture = fallbackPoster?.picture
                        if (video != null) {
                            video.Picture(Modifier.fillMaxSize())
                        } else if (fallbackPicture != null) {
                            Image(
                                bitmap = fallbackPicture,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        // Live Blur preview overlay (inside zoomed space so it tracks accurately)
                        if (activeBlurs.isNotEmpty()) {
                            Canvas(Modifier.fillMaxSize()) {
                                activeBlurs.forEach { (span, p) ->
                                    val rw = (span.regionWidth * size.width).coerceIn(8f, size.width)
                                    val rh = (span.regionHeight * size.height).coerceIn(8f, size.height)
                                    val lx = (span.focusX * size.width - rw * 0.5f).coerceIn(0f, (size.width - rw).coerceAtLeast(0f))
                                    val ty = (span.focusY * size.height - rh * 0.5f).coerceIn(0f, (size.height - rh).coerceAtLeast(0f))
                                    drawRoundRect(
                                        color = Color(0xFFB4A9D6).copy(alpha = (0.68f * span.intensity.coerceIn(0.2f, 1f) * p).coerceIn(0f, 0.85f)),
                                        topLeft = Offset(lx, ty),
                                        size = Size(rw, rh),
                                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                    )
                                    drawRoundRect(
                                        color = EffectBlurPurple.copy(alpha = 0.65f * p),
                                        topLeft = Offset(lx, ty),
                                        size = Size(rw, rh),
                                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                        style = Stroke(width = 1.5.dp.toPx()),
                                    )
                                }
                            }
                        }
                        // Live Spotlight preview overlay (inside zoomed space)
                        if (activeSpotlights.isNotEmpty()) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
                            ) {
                                activeSpotlights.forEach { (span, p) ->
                                    drawRect(Color.Black.copy(alpha = (span.intensity.coerceIn(0.1f, 0.9f) * p).coerceIn(0f, 0.9f)))
                                    val rw = (span.regionWidth * size.width).coerceIn(12f, size.width)
                                    val rh = (span.regionHeight * size.height).coerceIn(12f, size.height)
                                    val lx = (span.focusX * size.width - rw * 0.5f).coerceIn(0f, (size.width - rw).coerceAtLeast(0f))
                                    val ty = (span.focusY * size.height - rh * 0.5f).coerceIn(0f, (size.height - rh).coerceAtLeast(0f))
                                    drawRoundRect(
                                        color = Color.Transparent,
                                        topLeft = Offset(lx, ty),
                                        size = Size(rw, rh),
                                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                                        blendMode = BlendMode.Clear,
                                    )
                                }
                            }
                        }
                    }

                    // Interactive Zoom Target Reticle when a Zoom effect is selected & paused
                    if (editZoomFocus && selEff != null && videoBoxSize.width > 0 && videoBoxSize.height > 0) {
                        val curEff by rememberUpdatedState(selEff)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerHoverIcon(PointerIcon.Crosshair)
                                .pointerInput(selEff.id) {
                                    detectTapGestures { offset ->
                                        val fx = (offset.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                                        val fy = (offset.y / size.height.toFloat()).coerceIn(0.05f, 0.95f)
                                        onEffectsChange(currentEffects.updateEffect(curEff.id) { it.copy(focusX = fx, focusY = fy) })
                                    }
                                }
                                .pointerInput(selEff.id) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        val fx = (change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                                        val fy = (change.position.y / size.height.toFloat()).coerceIn(0.05f, 0.95f)
                                        onEffectsChange(currentEffects.updateEffect(curEff.id) { it.copy(focusX = fx, focusY = fy) })
                                    }
                                },
                        ) {
                            val zoomBlue = effectZoomBlue(Notee.colors.isDark)
                        Canvas(Modifier.fillMaxSize()) {
                                val cx = curEff.focusX * size.width
                                val cy = curEff.focusY * size.height
                                val r = 14.dp.toPx()
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.45f),
                                    radius = r + 2f,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 3.5.dp.toPx()),
                                )
                                drawCircle(
                                    color = zoomBlue,
                                    radius = r,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 2.5.dp.toPx()),
                                )
                                drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(cx, cy))
                                drawCircle(color = zoomBlue, radius = 2.5.dp.toPx(), center = Offset(cx, cy))
                            }
                        }
                    }

                    // Interactive Region Box for Spotlight / Blur when selected & paused
                    if (editRegion && selEff != null && videoBoxSize.width > 0 && videoBoxSize.height > 0) {
                        val curEff by rememberUpdatedState(selEff)
                        val boxColor = effectColorOf(selEff.type, Notee.colors.isDark)
                        val density = LocalDensity.current
                        val handleRadiusPx = with(density) { 14.dp.toPx() }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerHoverIcon(PointerIcon.Hand)
                                .pointerInput(selEff.id) {
                                    var resizing = false
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            val rw = curEff.regionWidth * size.width
                                            val rh = curEff.regionHeight * size.height
                                            val rx = curEff.focusX * size.width + rw * 0.5f
                                            val ry = curEff.focusY * size.height + rh * 0.5f
                                            resizing = abs(start.x - rx) <= handleRadiusPx && abs(start.y - ry) <= handleRadiusPx
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val w = size.width.toFloat().coerceAtLeast(1f)
                                            val h = size.height.toFloat().coerceAtLeast(1f)
                                            if (resizing) {
                                                val newW = (curEff.regionWidth + (dragAmount.x * 2f) / w).coerceIn(0.08f, 0.95f)
                                                val newH = (curEff.regionHeight + (dragAmount.y * 2f) / h).coerceIn(0.06f, 0.95f)
                                                onEffectsChange(currentEffects.updateEffect(curEff.id) {
                                                    it.copy(regionWidth = newW, regionHeight = newH)
                                                })
                                            } else {
                                                val nx = (curEff.focusX + dragAmount.x / w).coerceIn(0.05f, 0.95f)
                                                val ny = (curEff.focusY + dragAmount.y / h).coerceIn(0.05f, 0.95f)
                                                onEffectsChange(currentEffects.updateEffect(curEff.id) {
                                                    it.copy(focusX = nx, focusY = ny)
                                                })
                                            }
                                        },
                                    )
                                },
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                val rw = (curEff.regionWidth * size.width).coerceIn(12f, size.width)
                                val rh = (curEff.regionHeight * size.height).coerceIn(12f, size.height)
                                val lx = (curEff.focusX * size.width - rw * 0.5f).coerceIn(0f, (size.width - rw).coerceAtLeast(0f))
                                val ty = (curEff.focusY * size.height - rh * 0.5f).coerceIn(0f, (size.height - rh).coerceAtLeast(0f))
                                drawRoundRect(
                                    color = boxColor,
                                    topLeft = Offset(lx, ty),
                                    size = Size(rw, rh),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                    style = Stroke(width = 2.dp.toPx()),
                                )
                                val corner = Offset(lx + rw, ty + rh)
                                drawCircle(color = Color.White, radius = 6.dp.toPx(), center = corner)
                                drawCircle(color = boxColor, radius = 4.dp.toPx(), center = corner)
                            }
                        }
                    }

                    // Live Text Overlays (outside zoomed Box so they stay in unzoomed output screen coordinates)
                    if (activeTexts.isNotEmpty() && videoBoxSize.width > 0 && videoBoxSize.height > 0) {
                        val textAccent = effectColorOf(VideoEffectType.TEXT, Notee.colors.isDark)
                        Box(Modifier.fillMaxSize()) {
                            activeTexts.forEach { (span, p) ->
                                val scale = span.intensity.coerceIn(0.5f, 2.0f)
                                val fontSizePx = (videoBoxSize.height * 0.052f * scale).coerceAtLeast(11f)
                                val hPadPx = fontSizePx * 0.52f
                                val vPadPx = fontSizePx * 0.24f
                                val cornerPx = fontSizePx * 0.32f
                                val marginPx = (videoBoxSize.height * 0.03f).coerceAtLeast(4f)
                                val maxTextW = (videoBoxSize.width - 2f * (marginPx + hPadPx)).coerceAtLeast(40f)
                                val argb = span.textColorArgb
                                val a = ((argb ushr 24) and 0xFF).let { if (it <= 2) 255 else it } / 255f
                                val r = ((argb ushr 16) and 0xFF) / 255f
                                val g = ((argb ushr 8) and 0xFF) / 255f
                                val b = (argb and 0xFF) / 255f
                                val fgColor = Color(red = r, green = g, blue = b, alpha = a)
                                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                                val isDarkFg = lum < 0.35f
                                val bgColor = if (span.textBackground) {
                                    if (isDarkFg) Color.White.copy(alpha = 0.88f)
                                    else Color(0xFF111827).copy(alpha = 0.74f)
                                } else Color.Transparent
                                val textShadow = if (!span.textBackground) {
                                    Shadow(
                                        color = if (isDarkFg) Color.White.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.85f),
                                        offset = Offset(0f, (fontSizePx * 0.06f).coerceAtLeast(1f)),
                                        blurRadius = (fontSizePx * 0.16f).coerceAtLeast(2f),
                                    )
                                } else null
                                val measured = textOverlaySizes[span.id] ?: IntSize.Zero
                                val maxLeft = (videoBoxSize.width - measured.width - marginPx).coerceAtLeast(marginPx)
                                val maxTop = (videoBoxSize.height - measured.height - marginPx).coerceAtLeast(marginPx)
                                val leftPx = (span.focusX * videoBoxSize.width - measured.width * 0.5f).coerceIn(marginPx, maxLeft)
                                val topPx = (span.focusY * videoBoxSize.height - measured.height * 0.5f).coerceIn(marginPx, maxTop)
                                val isSelectedText = span.id == selEff?.id && !isPlaying
                                val cornerDp = with(density) { cornerPx.toDp() }
                                val hPadDp = with(density) { hPadPx.toDp() }
                                val vPadDp = with(density) { vPadPx.toDp() }
                                val maxTextWDp = with(density) { maxTextW.toDp() }
                                val fontSp = with(density) { fontSizePx.toSp() }
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                                        .onSizeChanged { textOverlaySizes[span.id] = it }
                                        .graphicsLayer { alpha = p.coerceIn(0f, 1f) }
                                        .clip(RoundedCornerShape(cornerDp))
                                        .background(bgColor)
                                        .then(
                                            if (isSelectedText) Modifier.border(1.5.dp, textAccent, RoundedCornerShape(cornerDp))
                                            else Modifier
                                        )
                                        .padding(horizontal = hPadDp, vertical = vPadDp),
                                ) {
                                    Text(
                                        text = span.text,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.widthIn(max = maxTextWDp),
                                        style = words(fontSp, FontWeight.Bold, fgColor).copy(shadow = textShadow),
                                    )
                                }
                            }
                        }
                    }

                    // Interactive positioning overlay when a Text effect is selected & paused
                    if (editText && selEff != null && videoBoxSize.width > 0 && videoBoxSize.height > 0) {
                        val curEff by rememberUpdatedState(selEff)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerHoverIcon(PointerIcon.Hand)
                                .pointerInput(selEff.id) {
                                    detectTapGestures { offset ->
                                        val fx = (offset.x / size.width.toFloat()).coerceIn(0.06f, 0.94f)
                                        val fy = (offset.y / size.height.toFloat()).coerceIn(0.06f, 0.94f)
                                        onEffectsChange(currentEffects.updateEffect(curEff.id) { it.copy(focusX = fx, focusY = fy) })
                                    }
                                }
                                .pointerInput(selEff.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val nx = (curEff.focusX + dragAmount.x / w).coerceIn(0.06f, 0.94f)
                                        val ny = (curEff.focusY + dragAmount.y / h).coerceIn(0.06f, 0.94f)
                                        onEffectsChange(currentEffects.updateEffect(curEff.id) { it.copy(focusX = nx, focusY = ny) })
                                    }
                                },
                        )
                    }

                    if (isPreparingPreview || (!isPlaying && canPlay && !editZoomFocus && !editRegion && !editText)) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .shadow(4.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isPreparingPreview) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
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
            }

            if (abs(activeSpeed - 1f) > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(EffectSpeedEmerald.copy(alpha = 0.92f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = formatSpeedMultiplier(activeSpeed),
                        style = words(11.5.sp, FontWeight.SemiBold, Color.White),
                    )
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
                TransportIconButton(
                    icon = RestartPlaybackIcon,
                    tooltip = stringResource(Res.string.media_editor_video_restart),
                    enabled = durationMs > 0L,
                    onClick = onRestartPlayback,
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
                    enabled = canPlay,
                    highlighted = isPlaying || isPreparingPreview,
                    onClick = onTogglePlay,
                )
                TransportIconButton(
                    icon = NoteeIconPack.CaretRight,
                    tooltip = stringResource(Res.string.media_editor_video_step_forward),
                    enabled = durationMs > 0L,
                    onClick = { onStepSeek(STEP_SMALL_MS) },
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
                    onClick = { applyVideoSplit(currentTimeline, currentPositionMs, onTimelineChange, onSelectSegment) },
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
                if (supportsEffects && durationMs > 0L) {
                    val triggerColors = Notee.colors
                    val triggerShape = RoundedCornerShape(CornerShapeInSize)
                    val triggerRestBg = triggerColors.insetBg.compositeOver(triggerColors.dialogBg)
                    val triggerBg by animateColorAsState(
                        when {
                            isEffectsTrayVisible -> triggerColors.menuLit.compositeOver(triggerRestBg)
                            else -> triggerRestBg
                        },
                        tween(120),
                    )
                    val triggerBorder by animateColorAsState(
                        if (isEffectsTrayVisible) triggerColors.accent.copy(alpha = 0.55f) else triggerColors.dividerSoft,
                        tween(120),
                    )
                    val addEffectLabel = stringResource(Res.string.media_editor_video_add_effect)
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .onGloballyPositioned { if (it.isAttached) addEffectBtnBounds = it.boundsInRoot() }
                            .clip(triggerShape)
                            .background(triggerBg)
                            .border(1.dp, triggerBorder, triggerShape)
                            .hoverable(triggerHoverInteraction)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = addEffectLabel }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = {
                                    when {
                                        isEffectsTrayPinned -> {
                                            isEffectsTrayPinned = false
                                            isEffectsTrayVisible = false
                                            dismissedWhileHovered = true
                                        }
                                        isEffectsTrayVisible -> {
                                            isEffectsTrayPinned = true
                                        }
                                        else -> {
                                            dismissedWhileHovered = false
                                            isEffectsTrayPinned = true
                                            isEffectsTrayVisible = true
                                        }
                                    }
                                },
                            )
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = EffectsSparkleIcon,
                            contentDescription = null,
                            tint = if (isEffectsTrayVisible) triggerColors.accent else triggerColors.textFaded,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = addEffectLabel,
                            maxLines = 1,
                            style = words(12.5.sp, FontWeight.Medium, triggerColors.textDefault),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Multi-track Effects + Filmstrip Timeline with integrated contextual effect editor
        VideoCutFilmstripTimeline(
            durationMs = durationMs,
            thumbnails = thumbnails,
            timeline = timeline,
            effects = effects,
            selectedEffectId = selectedEffectId,
            pendingAutoFocusTextEffectId = pendingAutoFocusTextEffectId,
            onClearAutoFocusText = { pendingAutoFocusTextEffectId = null },
            onEffectTextFocusChanged = onEffectTextFocusChanged,
            supportsEffects = supportsEffects,
            selectedSegmentId = selectedSegment?.id ?: -1L,
            positionMs = positionMs,
            isPlaying = isPlaying,
            supportsExport = supportsExport,
            isNarrow = isNarrow,
            zoomLevel = zoomLevel,
            maxZoom = maxZoom,
            onZoomChange = { zoomLevel = it.coerceIn(1f, maxZoom) },
            onTimelineChange = onTimelineChange,
            onEffectsChange = onEffectsChange,
            onSelectEffect = onSelectEffect,
            onSelectSegment = onSelectSegment,
            onSeek = onSeek,
            pendingEffectDrop = pendingEffectDrop,
            onUpdateDropGeometry = { bounds, padPx, trackW, scrollX ->
                timelineDropGeometry.viewportBoundsInRoot = bounds
                timelineDropGeometry.padPx = padPx
                timelineDropGeometry.trackWidthPx = trackW
                timelineDropGeometry.scrollX = scrollX
            },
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
            selectedEffect != null && supportsEffects -> {
                val effectHint = when (selectedEffect.type) {
                    VideoEffectType.ZOOM -> stringResource(Res.string.media_editor_video_effect_zoom_hint)
                    VideoEffectType.SPOTLIGHT, VideoEffectType.BLUR -> stringResource(Res.string.media_editor_video_effect_region_hint)
                    VideoEffectType.TEXT -> stringResource(Res.string.media_editor_video_effect_text_hint)
                    VideoEffectType.SPEED -> effectLabelOf(VideoEffectType.SPEED)
                }
                "$effectHint · ${formatVideoTimeMs(selectedEffect.startMs)} – ${formatVideoTimeMs(selectedEffect.endMs)}"
            }
            video == null && durationMs > 0L -> stringResource(Res.string.media_editor_video_frame_preview_hint)
            !isNarrow -> stringResource(Res.string.media_editor_video_hint)
            else -> null
        }
        if (hintText != null) {
            Text(
                text = hintText,
                maxLines = if (!supportsExport) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                style = if (!supportsExport) {
                    words(12.sp, FontWeight.Medium, Notee.colors.error)
                } else {
                    quiet(12.sp)
                },
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        }

        // Out-of-flow floating effects tray anchored directly above "Ajouter un effet"
        val validRootCoords = rootCoords?.takeIf { it.isAttached }
        if (supportsEffects && durationMs > 0L && validRootCoords != null && !addEffectBtnBounds.isEmpty) {
            var traySize by remember { mutableStateOf(IntSize.Zero) }
            val rootPos = validRootCoords.positionInRoot()
            val btnLocalTop = addEffectBtnBounds.top - rootPos.y
            val btnLocalRight = addEffectBtnBounds.right - rootPos.x
            val rawX = (btnLocalRight - traySize.width).roundToInt()
            val clampedX = rawX.coerceIn(0, (rootSize.width - traySize.width).coerceAtLeast(0))
            val clampedY = (btnLocalTop - traySize.height).roundToInt().coerceAtLeast(0)
            val maxTrayWidthDp = with(density) { rootSize.width.coerceAtLeast(160).toDp() }
            val trayShape = RoundedCornerShape(CornerShapeInSize)
            val colors = Notee.colors

            Box(
                modifier = Modifier
                    .offset { IntOffset(clampedX, clampedY) }
                    .onSizeChanged { traySize = it }
                    .hoverable(trayHoverInteraction)
                    .graphicsLayer { alpha = if (activeEffectDrag != null) 0f else 1f },
            ) {
                AnimatedVisibility(
                    visible = isEffectsTrayVisible,
                    enter = fadeIn(tween(130)) + slideInVertically(tween(130)) { it / 4 },
                    exit = fadeOut(tween(100)),
                ) {
                    Box(modifier = Modifier.padding(bottom = 6.dp)) {
                        FlowRow(
                            modifier = Modifier
                                .widthIn(max = maxTrayWidthDp)
                                .shadow(8.dp, trayShape)
                                .clip(trayShape)
                                .background(colors.dialogBg)
                                .border(1.dp, colors.dividerSoft, trayShape)
                                .padding(horizontal = 5.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            VideoEffectType.entries.forEach { type ->
                                ExpandableEffectDraggableChip(
                                    type = type,
                                    isDragging = activeEffectDrag?.type == type,
                                    onClick = {
                                        isEffectsTrayPinned = false
                                        isEffectsTrayVisible = false
                                        dismissedWhileHovered = true
                                        val (next, addedId) = currentEffects.addEffect(
                                            type = type,
                                            atMs = currentPositionMs,
                                            totalDurationMs = durationMs,
                                            defaultText = if (type == VideoEffectType.TEXT) defaultEffectText else "",
                                        )
                                        if (addedId != null) {
                                            onEffectsChange(next)
                                            onSelectEffect(addedId)
                                            if (type == VideoEffectType.TEXT) {
                                                pendingAutoFocusTextEffectId = addedId
                                            }
                                        }
                                    },
                                    onStartDrag = { pt ->
                                        if (pt != null) {
                                            activeEffectDrag = ActiveEffectDrag(type = type, pointerInRoot = pt)
                                        }
                                    },
                                    onUpdateDrag = { pt ->
                                        if (pt != null) {
                                            activeEffectDrag = activeEffectDrag?.copy(pointerInRoot = pt)
                                        }
                                    },
                                    onFinishDrag = { pt ->
                                        val dropMs = pt?.let { dropPt ->
                                            mapRootPointerToTimelineMs(
                                                pointerInRoot = dropPt,
                                                viewportBoundsInRoot = timelineDropGeometry.viewportBoundsInRoot,
                                                padPx = timelineDropGeometry.padPx,
                                                trackWidthPx = timelineDropGeometry.trackWidthPx,
                                                scrollX = timelineDropGeometry.scrollX,
                                                durationMs = durationMs,
                                                verticalSlopPx = dropVerticalSlopPx,
                                            )
                                        }
                                        activeEffectDrag = null
                                        isEffectsTrayPinned = false
                                        isEffectsTrayVisible = false
                                        dismissedWhileHovered = true
                                        if (dropMs != null) {
                                            val startMs = computeDroppedEffectStartMs(dropMs, durationMs)
                                            val (next, addedId) = currentEffects.addEffect(
                                                type = type,
                                                atMs = startMs,
                                                totalDurationMs = durationMs,
                                                defaultText = if (type == VideoEffectType.TEXT) defaultEffectText else "",
                                            )
                                            if (addedId != null) {
                                                onEffectsChange(next)
                                                onSelectEffect(addedId)
                                                onSeek(dropMs)
                                                if (type == VideoEffectType.TEXT) {
                                                    pendingAutoFocusTextEffectId = addedId
                                                }
                                            }
                                        }
                                    },
                                    onCancelDrag = {
                                        activeEffectDrag = null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating drag ghost pill while dragging an effect onto the timeline
        val drag = activeEffectDrag
        if (drag != null) {
            val localPt = rootCoords?.takeIf { it.isAttached }?.let { drag.pointerInRoot - it.positionInRoot() }
            if (localPt != null) {
                var ghostSize by remember { mutableStateOf(IntSize.Zero) }
                val ghostColor = effectColorOf(drag.type, Notee.colors.isDark)
                val ghostIcon = effectIconOf(drag.type)
                val ghostLabel = effectLabelOf(drag.type)
                val timeSuffix = pendingDropMs?.let { " · ${formatVideoTimeMs(it)}" }.orEmpty()
                val liftPx = with(density) { 8.dp.toPx() }
                Row(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (localPt.x - ghostSize.width / 2f).roundToInt(),
                                y = (localPt.y - ghostSize.height - liftPx).roundToInt(),
                            )
                        }
                        .onSizeChanged { ghostSize = it }
                        .shadow(10.dp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(ghostColor)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = ghostIcon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "$ghostLabel$timeSuffix",
                        style = words(11.5.sp, FontWeight.SemiBold, Color.White),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun effectIconOf(type: VideoEffectType): ImageVector = when (type) {
    VideoEffectType.ZOOM -> EffectZoomIcon
    VideoEffectType.SPOTLIGHT -> EffectSpotlightIcon
    VideoEffectType.BLUR -> EffectBlurIcon
    VideoEffectType.SPEED -> EffectSpeedIcon
    VideoEffectType.TEXT -> EffectTextIcon
}

@Composable
private fun effectLabelOf(type: VideoEffectType): String = when (type) {
    VideoEffectType.ZOOM -> stringResource(Res.string.media_editor_video_effect_zoom)
    VideoEffectType.SPOTLIGHT -> stringResource(Res.string.media_editor_video_effect_spotlight)
    VideoEffectType.BLUR -> stringResource(Res.string.media_editor_video_effect_blur)
    VideoEffectType.SPEED -> stringResource(Res.string.media_editor_video_effect_speed)
    VideoEffectType.TEXT -> stringResource(Res.string.media_editor_video_effect_text)
}

@Composable
private fun ExpandableEffectDraggableChip(
    type: VideoEffectType,
    isDragging: Boolean,
    onClick: () -> Unit,
    onStartDrag: (Offset?) -> Unit,
    onUpdateDrag: (Offset?) -> Unit,
    onFinishDrag: (Offset?) -> Unit,
    onCancelDrag: () -> Unit,
) {
    val colors = Notee.colors
    val effectColor = effectColorOf(type, colors.isDark)
    val label = effectLabelOf(type)
    val icon = effectIconOf(type)
    val chipInteraction = remember { MutableInteractionSource() }
    val isHovered by chipInteraction.collectIsHoveredAsState()
    var chipCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnStartDrag by rememberUpdatedState(onStartDrag)
    val currentOnUpdateDrag by rememberUpdatedState(onUpdateDrag)
    val currentOnFinishDrag by rememberUpdatedState(onFinishDrag)
    val currentOnCancelDrag by rememberUpdatedState(onCancelDrag)
    val density = LocalDensity.current
    val dragThresholdPx = with(density) { 6.dp.toPx() }
    val chipShape = RoundedCornerShape(6.dp)

    val chipBg by animateColorAsState(
        if (isHovered || isDragging) effectColor.copy(alpha = 0.14f) else Color.Transparent,
        tween(110),
    )
    val chipBorder by animateColorAsState(
        if (isHovered || isDragging) effectColor.copy(alpha = 0.42f) else Color.Transparent,
        tween(110),
    )

    Row(
        modifier = Modifier
            .height(28.dp)
            .graphicsLayer { alpha = if (isDragging) 0.45f else 1f }
            .clip(chipShape)
            .background(chipBg)
            .border(1.dp, chipBorder, chipShape)
            .hoverable(chipInteraction)
            .pointerHoverIcon(PointerIcon.Hand)
            .onGloballyPositioned { if (it.isAttached) chipCoords = it }
            .pointerInput(type) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragging = false
                    var finished = false
                    var lastRoot = chipCoords?.takeIf { it.isAttached }?.localToRoot(down.position)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            lastRoot = chipCoords?.takeIf { it.isAttached }?.localToRoot(change.position) ?: lastRoot
                            if (!change.pressed) {
                                finished = true
                                if (dragging) {
                                    change.consume()
                                    currentOnFinishDrag(lastRoot)
                                } else {
                                    val inBounds = change.position.x in -4f..(size.width + 4f) &&
                                        change.position.y in -4f..(size.height + 4f)
                                    if (inBounds) {
                                        change.consume()
                                        currentOnClick()
                                    }
                                }
                                break
                            }
                            if (!dragging && (change.position - down.position).getDistance() > dragThresholdPx) {
                                dragging = true
                                change.consume()
                                currentOnStartDrag(lastRoot)
                            } else if (dragging) {
                                change.consume()
                                currentOnUpdateDrag(lastRoot)
                            }
                        }
                    } finally {
                        if (dragging && !finished) {
                            currentOnCancelDrag()
                        }
                    }
                }
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = effectColor,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            maxLines = 1,
            style = words(12.sp, FontWeight.Medium, colors.textDefault),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoEffectInspectorPill(
    effect: VideoEffectSpan,
    isNarrow: Boolean,
    autoFocusText: Boolean,
    onAutoFocusConsumed: () -> Unit,
    onTextFocusChanged: (Boolean) -> Unit,
    onUpdate: ((VideoEffectSpan) -> VideoEffectSpan) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = Notee.colors
    val accentColor = effectColorOf(effect.type, colors.isDark)
    val typeLabel = effectLabelOf(effect.type)
    val typeIcon = effectIconOf(effect.type)
    val shape = RoundedCornerShape(CornerShapeInSize)
    val bg = colors.insetBg.compositeOver(colors.dialogBg)

    val inspectorDivider: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .width(1.dp)
                .height(16.dp)
                .background(colors.dividerSoft),
        )
    }

    val controls: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 4.dp, end = 2.dp),
        ) {
            Icon(
                imageVector = typeIcon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(14.dp),
            )
            if (effect.type != VideoEffectType.TEXT) {
                Text(
                    text = typeLabel,
                    maxLines = 1,
                    style = words(11.5.sp, FontWeight.SemiBold, colors.textDefault),
                )
            }
        }
        if (effect.type != VideoEffectType.TEXT) {
            inspectorDivider()
        }
        when (effect.type) {
            VideoEffectType.ZOOM -> {
                listOf(1.25f to "125%", 1.5f to "150%", 2.0f to "200%", 2.5f to "250%").forEach { (value, label) ->
                    InspectorPresetChip(
                        label = label,
                        active = abs(effect.intensity - value) < 0.06f,
                        accentColor = accentColor,
                    ) { onUpdate { it.copy(intensity = value) } }
                }
            }
            VideoEffectType.SPOTLIGHT -> {
                listOf(
                    0.45f to stringResource(Res.string.media_editor_video_effect_strength_soft),
                    0.65f to stringResource(Res.string.media_editor_video_effect_strength_medium),
                    0.82f to stringResource(Res.string.media_editor_video_effect_strength_strong),
                ).forEach { (value, label) ->
                    InspectorPresetChip(
                        label = label,
                        active = abs(effect.intensity - value) < 0.06f,
                        accentColor = accentColor,
                    ) { onUpdate { it.copy(intensity = value) } }
                }
            }
            VideoEffectType.BLUR -> {
                listOf(
                    0.4f to stringResource(Res.string.media_editor_video_effect_strength_soft),
                    0.7f to stringResource(Res.string.media_editor_video_effect_strength_medium),
                    1.0f to stringResource(Res.string.media_editor_video_effect_strength_strong),
                ).forEach { (value, label) ->
                    InspectorPresetChip(
                        label = label,
                        active = abs(effect.intensity - value) < 0.06f,
                        accentColor = accentColor,
                    ) { onUpdate { it.copy(intensity = value) } }
                }
            }
            VideoEffectType.SPEED -> {
                listOf(0.5f to "0.5×", 1.5f to "1.5×", 2.0f to "2×", 3.0f to "3×").forEach { (value, label) ->
                    InspectorPresetChip(
                        label = label,
                        active = abs(effect.intensity - value) < 0.06f,
                        accentColor = accentColor,
                    ) { onUpdate { it.copy(intensity = value) } }
                }
            }
            VideoEffectType.TEXT -> {
                val focusRequester = remember(effect.id) { FocusRequester() }
                val focusManager = LocalFocusManager.current
                val placeholder = stringResource(Res.string.media_editor_video_effect_text_placeholder)
                var textFieldValue by remember(effect.id) {
                    mutableStateOf(
                        TextFieldValue(
                            text = effect.text,
                            selection = if (autoFocusText) TextRange(0, effect.text.length) else TextRange(effect.text.length),
                        )
                    )
                }
                LaunchedEffect(effect.text) {
                    if (textFieldValue.text != effect.text) {
                        textFieldValue = textFieldValue.copy(text = effect.text)
                    }
                }
                LaunchedEffect(effect.id, autoFocusText) {
                    if (autoFocusText) {
                        textFieldValue = textFieldValue.copy(selection = TextRange(0, textFieldValue.text.length))
                        runCatching { focusRequester.requestFocus() }
                        onAutoFocusConsumed()
                    }
                }
                Box(
                    modifier = Modifier
                        .widthIn(min = 112.dp, max = 185.dp)
                        .height(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.dialogBg)
                        .border(1.dp, colors.dividerSoft, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (textFieldValue.text.isEmpty()) {
                        Text(
                            text = placeholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = words(11.5.sp, FontWeight.Normal, colors.textHint),
                        )
                    }
                    BasicTextField(
                        value = textFieldValue,
                        onValueChange = { next ->
                            textFieldValue = next
                            if (next.text != effect.text) {
                                onUpdate { it.copy(text = next.text) }
                            }
                        },
                        singleLine = true,
                        textStyle = words(11.5.sp, FontWeight.Medium, colors.textDefault),
                        cursorBrush = SolidColor(accentColor),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { onTextFocusChanged(it.isFocused) }
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown &&
                                    (keyEvent.key == Key.Escape || keyEvent.key == Key.Enter)
                                ) {
                                    focusManager.clearFocus()
                                    true
                                } else false
                            },
                    )
                }
                inspectorDivider()
                listOf(0.75f to "S", 1.0f to "M", 1.4f to "L").forEach { (value, label) ->
                    InspectorPresetChip(
                        label = label,
                        active = abs(effect.intensity - value) < 0.1f,
                        accentColor = accentColor,
                    ) { onUpdate { it.copy(intensity = value) } }
                }
                inspectorDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TextEffectColorPresets.forEach { swatchArgb ->
                        val active = effect.textColorArgb == swatchArgb
                        val swatchColor = Color(swatchArgb)
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (active) 1.5.dp else 0.dp,
                                    color = if (active) accentColor else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) {
                                    onUpdate { it.copy(textColorArgb = swatchArgb) }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(1.dp, colors.dividerSoft, CircleShape),
                            )
                        }
                    }
                }
                val bgTooltip = stringResource(Res.string.media_editor_video_effect_text_bg)
                NoteeTooltip(labelResourceId = null, label = bgTooltip) {
                    val bgHover = remember { MutableInteractionSource() }
                    val hovered by bgHover.collectIsHoveredAsState()
                    val active = effect.textBackground
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                when {
                                    active -> accentColor
                                    hovered -> colors.menuLit
                                    else -> Color.Transparent
                                }
                            )
                            .hoverable(bgHover)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = bgTooltip }
                            .clickable(interactionSource = bgHover, indication = null, role = Role.Button) {
                                onUpdate { it.copy(textBackground = !it.textBackground) }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = EffectTextBgIcon,
                            contentDescription = null,
                            tint = if (active) Color.White else colors.textFaded,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
        inspectorDivider()
        val deleteTooltip = stringResource(Res.string.media_editor_video_effect_delete)
        NoteeTooltip(labelResourceId = null, label = deleteTooltip) {
            val delHover = remember { MutableInteractionSource() }
            val hovered by delHover.collectIsHoveredAsState()
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (hovered) colors.error.copy(alpha = 0.12f) else Color.Transparent)
                    .hoverable(delHover)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = deleteTooltip }
                    .clickable(interactionSource = delHover, indication = null, role = Role.Button, onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = DeleteEffectIcon,
                    contentDescription = null,
                    tint = if (hovered) colors.error else colors.textFaded,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        val doneTooltip = stringResource(Res.string.media_editor_video_effect_done)
        NoteeTooltip(labelResourceId = null, label = doneTooltip) {
            val doneHover = remember { MutableInteractionSource() }
            val hovered by doneHover.collectIsHoveredAsState()
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (hovered) colors.menuLit else Color.Transparent)
                    .hoverable(doneHover)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = doneTooltip }
                    .clickable(interactionSource = doneHover, indication = null, role = Role.Button, onClick = onDone),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = null,
                    tint = if (hovered) colors.textDefault else colors.textFaded,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }

    if (isNarrow) {
        FlowRow(
            modifier = Modifier
                .heightIn(min = 32.dp)
                .clip(shape)
                .background(bg)
                .border(1.dp, colors.dividerSoft, shape)
                .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) { controls() }
    } else {
        Row(
            modifier = Modifier
                .heightIn(min = 32.dp)
                .clip(shape)
                .background(bg)
                .border(1.dp, colors.dividerSoft, shape)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) { controls() }
    }
}

@Composable
private fun InspectorPresetChip(
    label: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(6.dp)
    val bg by animateColorAsState(
        when {
            active -> accentColor
            hovered -> colors.menuLit
            else -> Color.Transparent
        },
        tween(110),
    )
    Box(
        modifier = Modifier
            .height(24.dp)
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            maxLines = 1,
            style = words(
                size = 11.sp,
                weight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) Color.White else colors.textDefault,
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoCutFilmstripTimeline(
    durationMs: Long,
    thumbnails: List<ImageBitmap?>,
    timeline: VideoCutTimeline,
    effects: VideoEffectTimeline = VideoEffectTimeline(),
    selectedEffectId: Long? = null,
    pendingAutoFocusTextEffectId: Long? = null,
    onClearAutoFocusText: () -> Unit = {},
    onEffectTextFocusChanged: (Boolean) -> Unit = {},
    supportsEffects: Boolean = false,
    selectedSegmentId: Long,
    positionMs: Long,
    isPlaying: Boolean,
    supportsExport: Boolean,
    isNarrow: Boolean = false,
    zoomLevel: Float,
    maxZoom: Float,
    onZoomChange: (Float) -> Unit,
    onTimelineChange: (VideoCutTimeline) -> Unit,
    onEffectsChange: (VideoEffectTimeline) -> Unit = {},
    onSelectEffect: (Long?) -> Unit = {},
    onSelectSegment: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    pendingEffectDrop: PendingEffectDrop? = null,
    onUpdateDropGeometry: (viewportBoundsInRoot: Rect, padPx: Float, trackWidthPx: Float, scrollX: Float) -> Unit = { _, _, _, _ -> },
) {
    val density = LocalDensity.current
    val timelineA11y = stringResource(Res.string.a11y_media_editor_timeline)
    val effectsTrackA11y = stringResource(Res.string.a11y_media_editor_effects_track)
    val effectsTrackHint = stringResource(Res.string.media_editor_video_effects_track_hint)
    val spotlightLabel = stringResource(Res.string.media_editor_video_effect_spotlight)
    val blurLabel = stringResource(Res.string.media_editor_video_effect_blur)
    val textEffectLabel = stringResource(Res.string.media_editor_video_effect_text)
    val accent = Notee.colors.accent
    val colors = Notee.colors
    val handleHitPx = with(density) { 12.dp.toPx() }
    val handleTopPx = with(density) { 9.dp.toPx() }
    val edgeHitPx = with(density) { 8.dp.toPx() }
    val currentTimeline by rememberUpdatedState(timeline)
    val currentEffects by rememberUpdatedState(effects)
    val currentDuration by rememberUpdatedState(durationMs)
    val currentSupportsExport by rememberUpdatedState(supportsExport)
    val currentOnTimelineChange by rememberUpdatedState(onTimelineChange)
    val currentOnEffectsChange by rememberUpdatedState(onEffectsChange)
    val currentOnSelectEffect by rememberUpdatedState(onSelectEffect)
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
                val activeSelectedEffectId = if (supportsEffects) effects.effectById(selectedEffectId)?.id else null
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AnimatedContent(
                        targetState = activeSelectedEffectId,
                        transitionSpec = { fadeIn(tween(130)) togetherWith fadeOut(tween(90)) },
                        label = "timelineHeaderInspector",
                    ) { targetEffId ->
                        val targetEff = targetEffId?.let { currentEffects.effectById(it) }
                        if (targetEff != null && supportsEffects) {
                            VideoEffectInspectorPill(
                                effect = targetEff,
                                isNarrow = isNarrow,
                                autoFocusText = pendingAutoFocusTextEffectId == targetEff.id,
                                onAutoFocusConsumed = onClearAutoFocusText,
                                onTextFocusChanged = onEffectTextFocusChanged,
                                onUpdate = { transform ->
                                    currentOnEffectsChange(currentEffects.updateEffect(targetEff.id, transform))
                                },
                                onDelete = {
                                    currentOnEffectsChange(currentEffects.removeEffect(targetEff.id))
                                    currentOnSelectEffect(null)
                                },
                                onDone = { currentOnSelectEffect(null) },
                            )
                        } else {
                            Row(
                                modifier = Modifier.height(32.dp),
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
                                    onClick = { applyVideoTrimStart(timeline, positionMs, onTimelineChange, onSelectSegment) },
                                )
                                TimelineSmallChip(
                                    icon = TrimEndIcon,
                                    label = stringResource(Res.string.media_editor_video_set_end),
                                    tooltip = stringResource(Res.string.media_editor_video_set_end_tooltip),
                                    enabled = canSetEnd,
                                    onClick = { applyVideoTrimEnd(timeline, positionMs, onTimelineChange, onSelectSegment) },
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
                        }
                    }
                    Row(
                        modifier = Modifier.height(32.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val zoomLabel = "${zoomLevel.roundToInt().coerceAtLeast(1)}×"
                        TimelineZoomButton(
                            label = "−",
                            tooltip = stringResource(Res.string.media_editor_video_zoom_out),
                            enabled = zoomLevel > 1.01f,
                            onClick = {
                                val next = (zoomLevel / 2f).coerceAtLeast(1f)
                                onZoomChange(if (next < 1.05f) 1f else next)
                            },
                        )
                        TimelineZoomButton(
                            label = zoomLabel,
                            tooltip = stringResource(Res.string.media_editor_video_zoom_reset),
                            enabled = zoomLevel > 1.01f,
                            onClick = { onZoomChange(1f) },
                        )
                        TimelineZoomButton(
                            label = "+",
                            tooltip = stringResource(Res.string.media_editor_video_zoom_in),
                            enabled = zoomLevel < maxZoom - 0.01f,
                            onClick = { onZoomChange((zoomLevel * 2f).coerceAtMost(maxZoom)) },
                        )
                    }
                }
            }

            var viewportBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
            LaunchedEffect(viewportBoundsInRoot, padPx, trackWidthPx, scrollState.value) {
                onUpdateDropGeometry(viewportBoundsInRoot, padPx, trackWidthPx, scrollState.value.toFloat())
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { viewportBoundsInRoot = it.boundsInRoot() },
            ) {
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

                    // Effects Track (above filmstrip, aligned pixel-for-pixel with zoom & scroll)
                    if (supportsEffects && durationMs > 0L) {
                        val baseRailBg = if (colors.isDark) Color(0xFF1A1C20) else colors.insetBg
                        val baseRailBorder = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.dividerSoft
                        val dropColor = pendingEffectDrop?.let { effectColorOf(it.type, colors.isDark) }
                        val railBg = if (dropColor != null) dropColor.copy(alpha = 0.08f).compositeOver(baseRailBg) else baseRailBg
                        val railBorder = dropColor ?: baseRailBorder
                        val railBorderWidth = if (dropColor != null) 1.5.dp else 1.dp
                        Box(
                            modifier = Modifier
                                .width(zoomedTrackWidthDp + 16.dp)
                                .height(34.dp)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .semantics { contentDescription = effectsTrackA11y }
                                .clip(RoundedCornerShape(8.dp))
                                .background(railBg)
                                .border(railBorderWidth, railBorder, RoundedCornerShape(8.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onTap = { offset ->
                                            val dur = currentDuration
                                            val wPx = size.width.toFloat()
                                            if (dur <= 0L || wPx <= 0f) return@detectTapGestures
                                            val ms = ((offset.x / wPx).coerceIn(0f, 1f) * dur).roundToLong()
                                            val hit = currentEffects.effects.lastOrNull { ms in it.startMs..it.endMs }
                                            if (hit != null) {
                                                currentOnSelectEffect(hit.id)
                                                if (ms !in hit.startMs..hit.endMs) currentOnSeek(hit.startMs)
                                            } else {
                                                currentOnSelectEffect(null)
                                                currentOnSeek(ms)
                                            }
                                        },
                                        onDoubleTap = { offset ->
                                            val dur = currentDuration
                                            val wPx = size.width.toFloat()
                                            if (dur <= 0L || wPx <= 0f) return@detectTapGestures
                                            val ms = ((offset.x / wPx).coerceIn(0f, 1f) * dur).roundToLong()
                                            val (next, addedId) = currentEffects.addEffect(
                                                type = VideoEffectType.ZOOM,
                                                atMs = (ms - 1_250L).coerceAtLeast(0L),
                                                totalDurationMs = dur,
                                            )
                                            if (addedId != null) {
                                                currentOnEffectsChange(next)
                                                currentOnSelectEffect(addedId)
                                            }
                                        },
                                    )
                                }
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val dur = currentDuration
                                        val wPx = size.width.toFloat()
                                        if (dur <= 0L || wPx <= 0f) return@awaitEachGesture
                                        fun xToMs(x: Float): Long = ((x / wPx).coerceIn(0f, 1f) * dur).roundToLong()
                                        fun msToX(ms: Long): Float = (ms.toFloat() / dur.toFloat()) * wPx

                                        val downMs = xToMs(down.position.x)
                                        val hit = currentEffects.effects.lastOrNull { eff ->
                                            val lx = msToX(eff.startMs) - edgeHitPx
                                            val rx = msToX(eff.endMs) + edgeHitPx
                                            down.position.x in lx..rx
                                        } ?: return@awaitEachGesture

                                        val lx = msToX(hit.startMs)
                                        val rx = msToX(hit.endMs)
                                        val mode = when {
                                            abs(down.position.x - lx) <= edgeHitPx -> EffectDragMode.ResizeStart(hit.id)
                                            abs(down.position.x - rx) <= edgeHitPx -> EffectDragMode.ResizeEnd(hit.id)
                                            else -> EffectDragMode.Move(hit.id, downMs - hit.startMs)
                                        }
                                        currentOnSelectEffect(hit.id)
                                        var moved = false
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!change.pressed) break
                                                val delta = change.positionChange()
                                                if (delta != Offset.Zero) {
                                                    if (!moved && abs(change.position.x - down.position.x) > 3f) {
                                                        moved = true
                                                    }
                                                    if (moved) {
                                                        change.consume()
                                                        val ms = xToMs(change.position.x)
                                                        activeDragXInTrack = change.position.x.coerceIn(0f, wPx)
                                                        activeDragMs = ms
                                                        when (mode) {
                                                            is EffectDragMode.Move -> {
                                                                currentOnEffectsChange(
                                                                    currentEffects.moveEffect(mode.effectId, ms - mode.offsetMs, dur)
                                                                )
                                                            }
                                                            is EffectDragMode.ResizeStart -> {
                                                                currentOnEffectsChange(
                                                                    currentEffects.resizeEffectStart(mode.effectId, ms)
                                                                )
                                                            }
                                                            is EffectDragMode.ResizeEnd -> {
                                                                currentOnEffectsChange(
                                                                    currentEffects.resizeEffectEnd(mode.effectId, ms, dur)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } finally {
                                            if (moved) {
                                                activeDragMs = null
                                            }
                                        }
                                    }
                                },
                        ) {
                            if (effects.isEmpty && pendingEffectDrop == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = effectsTrackHint,
                                        style = words(10.5.sp, FontWeight.Medium, colors.textHint.copy(alpha = 0.7f)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                val previewSpan = pendingEffectDrop?.let { drop ->
                                    val (previewTl, previewId) = effects.addEffect(
                                        type = drop.type,
                                        atMs = computeDroppedEffectStartMs(drop.centerMs, durationMs),
                                        totalDurationMs = durationMs,
                                    )
                                    previewTl.effectById(previewId)
                                }
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                    val trackW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                                    effects.effects.forEach { eff ->
                                        val startFrac = (eff.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                        val endFrac = (eff.endMs.toFloat() / durationMs.toFloat()).coerceIn(startFrac, 1f)
                                        val leftPx = (startFrac * trackW).roundToInt()
                                        val widthPx = ((endFrac - startFrac) * trackW).roundToInt().coerceAtLeast(22)
                                        val isSel = eff.id == selectedEffectId
                                        val pillColor = effectColorOf(eff.type, colors.isDark)
                                        val pillLabel = when (eff.type) {
                                            VideoEffectType.ZOOM -> "Zoom ${(eff.intensity * 100f).roundToInt()}%"
                                            VideoEffectType.SPOTLIGHT -> spotlightLabel
                                            VideoEffectType.BLUR -> blurLabel
                                            VideoEffectType.SPEED -> formatSpeedMultiplier(eff.intensity)
                                            VideoEffectType.TEXT -> eff.text.trim().ifBlank { textEffectLabel }
                                        }
                                        val pillW = with(density) { widthPx.toDp() }
                                        Box(
                                            modifier = Modifier
                                                .offset { IntOffset(leftPx, 0) }
                                                .width(pillW)
                                                .fillMaxHeight()
                                                .padding(vertical = 2.dp, horizontal = 1.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(pillColor.copy(alpha = if (isSel) 1f else 0.9f))
                                                .border(
                                                    width = if (isSel) 1.5.dp else 0.75.dp,
                                                    color = if (isSel) Color.White else Color.White.copy(alpha = 0.2f),
                                                    shape = RoundedCornerShape(6.dp),
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isSel && widthPx >= 36) {
                                                Box(
                                                    Modifier
                                                        .align(Alignment.CenterStart)
                                                        .padding(start = 3.dp)
                                                        .width(2.dp)
                                                        .height(10.dp)
                                                        .clip(RoundedCornerShape(1.dp))
                                                        .background(Color.White.copy(alpha = 0.85f))
                                                )
                                                Box(
                                                    Modifier
                                                        .align(Alignment.CenterEnd)
                                                        .padding(end = 3.dp)
                                                        .width(2.dp)
                                                        .height(10.dp)
                                                        .clip(RoundedCornerShape(1.dp))
                                                        .background(Color.White.copy(alpha = 0.85f))
                                                )
                                            }
                                            Text(
                                                text = pillLabel,
                                                style = words(10.5.sp, FontWeight.SemiBold, Color.White),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = if (isSel) 8.dp else 5.dp),
                                            )
                                        }
                                    }
                                    if (previewSpan != null) {
                                        val startFrac = (previewSpan.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                        val endFrac = (previewSpan.endMs.toFloat() / durationMs.toFloat()).coerceIn(startFrac, 1f)
                                        val leftPx = (startFrac * trackW).roundToInt()
                                        val widthPx = ((endFrac - startFrac) * trackW).roundToInt().coerceAtLeast(22)
                                        val pColor = effectColorOf(previewSpan.type, colors.isDark)
                                        val pLabel = effectLabelOf(previewSpan.type)
                                        Box(
                                            modifier = Modifier
                                                .offset { IntOffset(leftPx, 0) }
                                                .width(with(density) { widthPx.toDp() })
                                                .fillMaxHeight()
                                                .padding(vertical = 2.dp, horizontal = 1.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(pColor.copy(alpha = 0.42f))
                                                .border(1.5.dp, pColor, RoundedCornerShape(6.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = pLabel,
                                                style = words(10.5.sp, FontWeight.SemiBold, Color.White),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 5.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            // Red playhead line continuing across the effects rail (+ drop-guide line when dragging)
                            val playheadFrac = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            Canvas(Modifier.fillMaxSize()) {
                                val px = playheadFrac * size.width
                                drawLine(
                                    color = PlayheadRed,
                                    start = Offset(px, 0f),
                                    end = Offset(px, size.height),
                                    strokeWidth = 2.dp.toPx(),
                                )
                                if (pendingEffectDrop != null) {
                                    val dropFrac = (pendingEffectDrop.centerMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                    val dx = dropFrac * size.width
                                    drawLine(
                                        color = effectColorOf(pendingEffectDrop.type, colors.isDark),
                                        start = Offset(dx, 0f),
                                        end = Offset(dx, size.height),
                                        strokeWidth = 2.dp.toPx(),
                                    )
                                }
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

        // Playhead needle (unified red line matching effects track)
        if (durationMs > 0L && trackWidthPx > 0f) {
            Canvas(Modifier.matchParentSize()) {
                val playheadX = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) * size.width
                val topY = if (supportsEffects) 0f else 8.dp.toPx()
                val bottomY = 62.dp.toPx()
                drawLine(
                    color = Color.Black.copy(alpha = 0.45f),
                    start = Offset(playheadX, topY),
                    end = Offset(playheadX, bottomY),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Butt,
                )
                drawLine(
                    color = PlayheadRed,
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

        // Playhead top pointer above trim handles (red teardrop diamond)
        if (durationMs > 0L && trackWidthPx > 0f) {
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
                    color = PlayheadRed,
                )
            }
        }
            }

                // Cut duration badges below filmstrip (e.g. "✂ 7s")
                val cutSegments = timeline.segments.filter { !it.kept }
                if (durationMs > 0L && cutSegments.isNotEmpty()) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .width(zoomedTrackWidthDp + 16.dp)
                            .height(22.dp)
                            .padding(horizontal = 8.dp),
                    ) {
                        val trackW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val badgeBg = if (colors.isDark) Color(0xFF2B2E35) else colors.insetBg
                        val badgeBorder = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.dividerSoft
                        val badgeTextColor = if (colors.isDark) Color.White.copy(alpha = 0.85f) else colors.textFaded
                        cutSegments.forEach { seg ->
                            val midFrac = (((seg.startMs + seg.endMs) * 0.5f) / durationMs.toFloat()).coerceIn(0f, 1f)
                            val cxPx = (midFrac * trackW).roundToInt()
                            val estimatedHalfPx = with(density) { 22.dp.toPx() }.roundToInt()
                            val clampedX = (cxPx - estimatedHalfPx).coerceIn(0, (trackW.roundToInt() - estimatedHalfPx * 2).coerceAtLeast(0))
                            Row(
                                modifier = Modifier
                                    .offset { IntOffset(clampedX, 0) }
                                    .height(20.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(badgeBg)
                                    .border(1.dp, badgeBorder, RoundedCornerShape(6.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable {
                                        onSelectSegment(seg.id)
                                        onSeek(seg.startMs)
                                    }
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = ScissorsIcon,
                                    contentDescription = null,
                                    tint = badgeTextColor,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = formatCutBadgeDuration(seg.durationMs),
                                    style = words(10.5.sp, FontWeight.Medium, badgeTextColor),
                                    maxLines = 1,
                                )
                            }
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
private fun EditorPillChip(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tooltip: String? = null,
    isEmphasized: Boolean = false,
    isHighlighted: Boolean = false,
    disabledAlpha: Float = 0.5f,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val bg by animateColorAsState(
        when {
            isHighlighted -> colors.accent
            isEmphasized && enabled -> colors.accent.copy(alpha = if (isHovered) 0.22f else 0.14f).compositeOver(colors.dialogBg)
            !enabled -> rest.copy(alpha = disabledAlpha)
            isHovered -> colors.menuLit.compositeOver(rest)
            else -> rest
        },
        tween(120),
    )
    val borderColor = when {
        isHighlighted -> colors.accent
        isEmphasized && enabled -> colors.accent.copy(alpha = 0.6f)
        else -> colors.dividerSoft
    }
    val box: @Composable () -> Unit = {
        Box(
            modifier = modifier
                .clip(shape)
                .background(bg)
                .border(1.dp, borderColor, shape)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .then(if (tooltip != null) Modifier.semantics { contentDescription = tooltip } else Modifier)
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
    if (tooltip != null) {
        NoteeTooltip(labelResourceId = null, label = tooltip) { box() }
    } else {
        box()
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
    val colors = Notee.colors
    EditorPillChip(
        modifier = Modifier.height(32.dp),
        enabled = enabled,
        tooltip = tooltip,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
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
private fun TimelineZoomButton(
    label: String,
    tooltip: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    EditorPillChip(
        modifier = Modifier.height(32.dp),
        enabled = enabled,
        tooltip = tooltip,
        onClick = onClick,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 9.dp),
            style = words(12.sp, FontWeight.Medium, if (enabled) colors.textDefault else colors.textHint),
        )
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
    val colors = Notee.colors
    EditorPillChip(
        modifier = Modifier.size(34.dp),
        enabled = enabled,
        tooltip = tooltip,
        isHighlighted = highlighted,
        onClick = onClick,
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

@Composable
private fun StepSmallButton(
    label: String,
    tooltip: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    EditorPillChip(
        modifier = Modifier.height(34.dp),
        enabled = enabled,
        tooltip = tooltip,
        onClick = onClick,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 9.dp),
            style = words(12.sp, FontWeight.Medium, if (enabled) colors.textDefault else colors.textHint),
        )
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
    val colors = Notee.colors
    EditorPillChip(
        modifier = Modifier.height(34.dp),
        enabled = enabled,
        isEmphasized = isEmphasized,
        disabledAlpha = 0.55f,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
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
                    color = if (!enabled) colors.textHint else colors.textDefault,
                ),
            )
        }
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
