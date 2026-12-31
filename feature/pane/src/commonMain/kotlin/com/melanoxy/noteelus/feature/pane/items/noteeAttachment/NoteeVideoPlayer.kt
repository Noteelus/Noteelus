package com.melanoxy.noteelus.feature.pane.items.noteeAttachment

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.feature.shell.drive.AttachmentShareIconButton
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.PictureLoad
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Maximize
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.VolumeDown
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.VolumeOff
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.VolumeUp
import com.melanoxy.noteelus.feature.pane.LocalPaneBlocks
import com.melanoxy.noteelus.feature.pane.LocalPictureLoads
import com.melanoxy.noteelus.core.designsystem.theme.BigIconSize
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.IconSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.common.platformIsWeb
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_audio_pause
import com.melanoxy.noteelus.core.resources.composition_audio_play
import com.melanoxy.noteelus.core.resources.composition_audio_plays_outside
import com.melanoxy.noteelus.core.resources.composition_large_fullscreen
import com.melanoxy.noteelus.core.resources.composition_video_full_window
import com.melanoxy.noteelus.core.resources.composition_video_mute
import com.melanoxy.noteelus.core.resources.composition_video_seek
import com.melanoxy.noteelus.core.resources.composition_video_unmute
import com.melanoxy.noteelus.core.resources.composition_video_volume
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

// Most videos are this wide for their height: the frame of one whose size is not known yet
private const val USUAL_VIDEO_RATIO = 16 / 9f

// The width a first picture is read at when the place has none, in pixels
private const val UNBOUNDED_POSTER_WIDTH = 1_280

// How opaque the round play mark over a picture is
private const val PLAY_MARK_ALPHA = 0.85f

// The narrowest a video's card gets, whatever its w: its two buttons and its time fit. An export
// has no controls, and keeps its w
private val VIDEO_CARD_MIN_WIDTH = 200.dp

// Inline volume slider fits next to the title when the card is at least this wide; narrower cards
// place it on a compact row below so the title, time, and buttons never crowd
private val INLINE_VOLUME_MIN_WIDTH = 340.dp

// What the pointer does over a video's card, which says whether its round play mark is drawn: a
// mouse over the card shows it, and a finger that touched the card keeps it
@Stable
private class VideoPointer {
    var isHovered by mutableStateOf(false)
    var isTouched by mutableStateOf(false)
}

// Reads the pointer over the card without consuming it, so that a click, a scroll or a long press
// goes on as without it. The mouse coming over it takes back what a finger showed
private fun Modifier.noteeVideoPointer(pointer: VideoPointer): Modifier = pointerInput(pointer) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull() ?: continue
            if (change.type == PointerType.Touch) {
                pointer.isTouched = true
                pointer.isHovered = false
                continue
            }
            when (event.type) {
                PointerEventType.Enter, PointerEventType.Move -> {
                    pointer.isHovered = true
                    pointer.isTouched = false
                }
                PointerEventType.Exit -> pointer.isHovered = false
            }
        }
    }
}

@Composable
internal fun noteeVideoCardMinWidth(): Dp = if (LocalPictureLoads.current != null) 0.dp else VIDEO_CARD_MIN_WIDTH

// A video: a frame at its proportions, with its first picture until it plays, then its pictures,
// and under it the controls of the audio player, a play button, its name, where it is and its
// length, with a button that shows it full window. The round play mark over its picture, which plays
// it too, is drawn while the pointer is over the card, with the fade of the picture's other controls,
// and always where there is no pointer to wait for: with a finger, and in an export. The button
// under the picture is always there, so that the video is plain to play. Drawn for an export, it is
// its first picture with the play mark and its caption, and the export waits for that picture
@Composable
internal fun NoteeVideoPlayer(
    file: NoteeAttachedFile,
    uiState: NoteeAttachmentUiState,
    // A long press on its picture opens it large, beside the round mark and the bar; on a finger's
    // pane a quick tap toggles the video's overlay controls (or « Agrandir » where there are no
    // selection controls), and onOpenLargeForScreenReaders still opens it
    onOpenLarge: (() -> Unit)? = null,
    onOpenFullScreen: (() -> Unit)? = null,
    onTouchTap: (() -> Unit)? = null,
    showsHoldCue: () -> Boolean = { true },
    onOpenLargeForScreenReaders: (() -> Unit)? = onOpenLarge,
    // Hears where its picture is, its bar left out: the pill of its sizes goes by the grip at its corner
    onPicturePlaced: ((LayoutCoordinates) -> Unit)? = null,
    // Drawn over its picture: the pane's controls of the video
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val playback by uiState.playback.collectAsStateWithLifecycle()
    val audio by uiState.audio.collectAsStateWithLifecycle()
    val forExport = LocalPictureLoads.current != null
    // An export never shows the pane's player: on Android a second view of it would take its
    // pictures from the pane
    val own = playback?.takeIf { it.matches(file) && !forExport }
    val isPlaying = own?.isPlaying == true
    val isLoading = own?.isLoading == true
    val colors = Notee.colors
    val isTouch = LocalPaneBlocks.current?.isTouch ?: !platformIsDesktop()
    val pointer = remember { VideoPointer() }
    // Shown in the large view, it plays there only: its card shows its first picture meanwhile
    val isShownLarge = LocalNoteeLargeViewer.current?.shownEntry?.let { it.kind == NoteeLargeKind.Video && it.file.name == file.name } == true

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth
        val posterWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else UNBOUNDED_POSTER_WIDTH
        val posterVersion by uiState.posterVersion.collectAsStateWithLifecycle()
        val targetPosterMillis = file.look.posterMillis
        var seenCustomPoster by remember(file.path) { mutableStateOf(targetPosterMillis != null) }
        if (targetPosterMillis != null) seenCustomPoster = true
        val needsDecode = forExport ||
            file.posterPath == null ||
            targetPosterMillis != null ||
            seenCustomPoster ||
            (posterVersion > 0 && !platformIsWeb())
        var poster by remember(file.path) { mutableStateOf<VideoPoster?>(null) }
        var posterRatio by remember(file.path, file.posterPath) { mutableStateOf<Float?>(null) }
        var isLooking by remember(file.path, file.posterPath, targetPosterMillis, posterVersion, forExport) {
            mutableStateOf(needsDecode)
        }
        LaunchedEffect(file.path, file.posterPath, targetPosterMillis, posterVersion, posterWidth, forExport) {
            // On Web, never decrypt a full video a second time for a poster while playback is
            // already loading or running.
            if (needsDecode && !(platformIsWeb() && (isLoading || own?.video != null))) {
                uiState.posterOf(file, posterWidth)?.let { poster = it }
            }
            isLooking = false
        }
        PictureLoad(isLoading = isLooking)

        val shown = poster
        val loadedVideo = own?.video
        val ratio = shown?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() }
            ?: loadedVideo?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() }
            ?: posterRatio
            ?: USUAL_VIDEO_RATIO
        val name = file.alt.ifEmpty { file.name }

        Column(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(colors.insetBg)
                .then(if (forExport) Modifier else Modifier.noteeVideoPointer(pointer))
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(ratio).background(colors.inverseBar)
                    .noteeLongPress(
                        key = Pair(onOpenLarge != null, onTouchTap != null),
                        onLongPress = onOpenLarge?.let { open -> { _ -> open() } },
                        onTouchTap = onTouchTap?.let { tap -> { _ -> tap() } },
                        onTouchDoubleTap = onOpenLarge?.let { open -> { _ -> open() } },
                        shows = showsHoldCue,
                        cueStyle = { if (!isPlaying) NoteeHoldCueStyle.AroundCenterPlay else NoteeHoldCueStyle.ExpandBadge },
                    )
                    .noteeOpensLargeForAccessibility(onOpenLargeForScreenReaders)
                    .then(if (onPicturePlaced != null) Modifier.onGloballyPositioned(onPicturePlaced) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                val video = loadedVideo?.takeIf { !isShownLarge }
                val picture = shown?.picture
                val savedPosterPath = file.posterPath
                when {
                    video != null -> video.Picture(Modifier.fillMaxSize())
                    picture != null -> Image(
                        bitmap = picture,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                    savedPosterPath != null -> NoteePicture(
                        path = savedPosterPath,
                        look = NoteePictureLook(),
                        fill = false,
                        modifier = Modifier.fillMaxSize(),
                        onSize = { size ->
                            if (size.width > 0f && size.height > 0f) {
                                posterRatio = (size.width / size.height).coerceIn(0.4f, 3f)
                            }
                        },
                        placeholderColor = colors.inverseBar,
                        cacheKeySuffix = "${posterVersion}_${targetPosterMillis ?: 0L}",
                    )
                }
                if (!isPlaying) {
                    // The round mark over the picture plays it too, as the button under it does. It
                    // stays in the tree, clickable and reachable by the keyboard, while it is not
                    // drawn: a hidden mark is a faded one, and a focused one is drawn
                    val interactions = remember { MutableInteractionSource() }
                    val isFocused by interactions.collectIsFocusedAsState()
                    val shows = isLoading || forExport || isTouch || pointer.isTouched || pointer.isHovered || isFocused
                    val alpha by animateFloatAsState(if (shows) 1f else 0f)
                    Box(
                        modifier = Modifier.size(BigIconSize)
                            .alpha(alpha)
                            .clip(CircleShape)
                            .background(colors.cardBg.copy(alpha = PLAY_MARK_ALPHA))
                            .then(if (forExport || isLoading) Modifier else Modifier.clickable(interactionSource = interactions, indication = LocalIndication.current) { uiState.onPlayOrPause(file) }),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            Icon(
                                modifier = Modifier.size(IconSize).noteeQuietWait(),
                                imageVector = ActionbarIconPack.Download,
                                contentDescription = null,
                                tint = colors.accent,
                            )
                        } else {
                            Icon(
                                modifier = Modifier.size(IconSize),
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = colors.icon
                            )
                        }
                    }
                }
                overlay()
            }

            if (forExport) {
                Text(
                    modifier = Modifier.fillMaxWidth().padding(MediumPadding),
                    text = name,
                    color = colors.text,
                    style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
                )
            } else {
                val length = own?.durationMillis?.takeIf { it > 0 } ?: shown?.durationMillis?.takeIf { it > 0 }
                val basePosition = if (own?.hasEnded == true) 0L else own?.positionMillis ?: 0L
                var scrubFraction by remember(file.path) { mutableStateOf<Float?>(null) }
                val displayedPosition = scrubFraction?.let { frac -> length?.let { (frac * it).roundToLong() } } ?: basePosition
                val seekFraction = scrubFraction ?: if (length != null && length > 0L) (basePosition / length.toFloat()).coerceIn(0f, 1f) else 0f
                val isMuted = audio.isMuted || audio.effectiveVolume <= 0f
                val muteLabelRes = if (isMuted) Res.string.composition_video_unmute else Res.string.composition_video_mute
                val muteLabel = stringResource(muteLabelRes)

                if (uiState.playsItself) {
                    NoteeVideoSlider(
                        value = seekFraction,
                        label = stringResource(Res.string.composition_video_seek),
                        enabled = length != null && length > 0L,
                        modifier = Modifier.fillMaxWidth().padding(start = MediumPadding, end = MediumPadding, top = SmallPadding).height(18.dp),
                        onValueChange = { if (length != null && length > 0L) scrubFraction = it },
                        onValueChangeFinished = { fraction ->
                            val dur = length
                            if (dur != null && dur > 0L) {
                                uiState.onSeek(file, (fraction * dur).roundToLong())
                            }
                            scrubFraction = null
                        },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SmallPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NoteeTooltip(labelResourceId = if (uiState.playsItself) null else Res.string.composition_audio_plays_outside) {
                        IconButton(onClick = { uiState.onPlayOrPause(file) }) {
                            Icon(
                                imageVector = if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(if (isPlaying) Res.string.composition_audio_pause else Res.string.composition_audio_play),
                                tint = colors.icon
                            )
                        }
                    }
                    NoteeAttachmentEditableName(
                        file = file,
                        onRename = uiState.onRenameCaption,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    if (uiState.playsItself && cardWidth >= INLINE_VOLUME_MIN_WIDTH) {
                        NoteeTooltip(labelResourceId = muteLabelRes) {
                            IconButton(onClick = uiState.onToggleMute) {
                                Icon(
                                    imageVector = volumeIconOf(audio),
                                    contentDescription = muteLabel,
                                    tint = colors.icon,
                                )
                            }
                        }
                        NoteeVideoSlider(
                            value = audio.effectiveVolume,
                            label = stringResource(Res.string.composition_video_volume),
                            modifier = Modifier.width(68.dp).padding(end = SmallPadding).height(20.dp),
                            onValueChange = uiState.onVolumeChange,
                        )
                    }
                    if (length != null) {
                        Text(
                            modifier = Modifier.padding(horizontal = MediumPadding),
                            text = "${noteeTimeOf(displayedPosition)} / ${noteeTimeOf(length)}",
                            color = colors.textMuted,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")
                        )
                    }
                    AttachmentShareIconButton(
                        lanPeers = uiState.lanPeers,
                        onSystemShare = uiState.onShareSystem?.let { share -> { share(file) } },
                        onEmail = uiState.onEmailAttachment?.let { email -> { email(file) } },
                        onSendLanPeer = uiState.onSendToLanPeer?.let { send -> { peer -> send(file, peer) } },
                        onShareByLink = uiState.onShareByLink?.let { share -> { share(file) } },
                        tint = colors.icon,
                        size = 36.dp,
                        iconSize = 18.dp,
                    )
                    NoteeTooltip(labelResourceId = Res.string.composition_video_full_window) {
                        IconButton(
                            onClick = { uiState.onFullWindow(file) },
                            modifier = if (onOpenFullScreen != null) Modifier.size(36.dp) else Modifier,
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.ExternalLink,
                                contentDescription = stringResource(Res.string.composition_video_full_window),
                                tint = colors.icon,
                                modifier = if (onOpenFullScreen != null) Modifier.size(18.dp) else Modifier,
                            )
                        }
                    }
                    if (onOpenFullScreen != null) {
                        NoteeTooltip(labelResourceId = Res.string.composition_large_fullscreen) {
                            IconButton(
                                onClick = onOpenFullScreen,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Maximize,
                                    contentDescription = stringResource(Res.string.composition_large_fullscreen),
                                    tint = colors.icon,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                if (uiState.playsItself && cardWidth < INLINE_VOLUME_MIN_WIDTH) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = SmallPadding, end = MediumPadding, bottom = SmallPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NoteeTooltip(labelResourceId = muteLabelRes) {
                            IconButton(onClick = uiState.onToggleMute, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = volumeIconOf(audio),
                                    contentDescription = muteLabel,
                                    tint = colors.icon,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        NoteeVideoSlider(
                            value = audio.effectiveVolume,
                            label = stringResource(Res.string.composition_video_volume),
                            modifier = Modifier.weight(1f).padding(start = SmallPadding).height(20.dp),
                            onValueChange = uiState.onVolumeChange,
                        )
                    }
                }
            }
        }
    }
}

internal fun volumeIconOf(audio: NoteeAudioState): ImageVector = when {
    audio.isMuted || audio.effectiveVolume <= 0f -> NoteeIconPack.VolumeOff
    audio.effectiveVolume < 0.5f -> NoteeIconPack.VolumeDown
    else -> NoteeIconPack.VolumeUp
}

@Composable
internal fun NoteeVideoSlider(
    value: Float,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (Float) -> Unit = {},
) {
    val colors = Notee.colors
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }
    val clamped = value.coerceIn(0f, 1f)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinish by rememberUpdatedState(onValueChangeFinished)
    val trackColor = colors.borderSoft
    val activeColor = if (enabled) colors.accent else colors.textMuted.copy(alpha = 0.4f)

    Box(
        modifier = modifier
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .hoverable(interactions, enabled = enabled)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    down.consume()
                    isDragging = true
                    fun fractionAt(x: Float): Float {
                        val r = 6.dp.toPx()
                        val span = (size.width - r * 2f).coerceAtLeast(1f)
                        return ((x - r) / span).coerceIn(0f, 1f)
                    }
                    var last = fractionAt(down.position.x)
                    currentOnChange(last)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val active = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: break
                            if (!active.pressed) {
                                active.consume()
                                break
                            }
                            if (active.positionChange() != Offset.Zero) {
                                active.consume()
                                last = fractionAt(active.position.x)
                                currentOnChange(last)
                            }
                        }
                    } finally {
                        isDragging = false
                        currentOnFinish(last)
                    }
                }
            }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
                setProgress { target ->
                    if (!enabled) return@setProgress false
                    val next = target.coerceIn(0f, 1f)
                    currentOnChange(next)
                    currentOnFinish(next)
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val thumbRadius = (if (isHovered || isDragging) 6.dp else 5.dp).toPx()
            val trackThickness = (if (isHovered || isDragging) 4.dp else 3.dp).toPx()
            val y = size.height / 2f
            val startX = thumbRadius
            val endX = (size.width - thumbRadius).coerceAtLeast(startX)
            val knobX = startX + (endX - startX) * clamped
            drawLine(
                color = trackColor,
                start = Offset(startX, y),
                end = Offset(endX, y),
                strokeWidth = trackThickness,
                cap = StrokeCap.Round,
            )
            if (clamped > 0f && knobX > startX) {
                drawLine(
                    color = activeColor,
                    start = Offset(startX, y),
                    end = Offset(knobX, y),
                    strokeWidth = trackThickness,
                    cap = StrokeCap.Round,
                )
            }
            if (enabled) {
                if (isHovered || isDragging) {
                    drawCircle(
                        color = activeColor.copy(alpha = 0.2f),
                        radius = thumbRadius * 1.6f,
                        center = Offset(knobX, y),
                    )
                }
                drawCircle(
                    color = activeColor,
                    radius = thumbRadius,
                    center = Offset(knobX, y),
                )
            }
        }
    }
}
