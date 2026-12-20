package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.services.AudioWaveform
import com.melanoxy.noteelus.data.services.DEFAULT_AUDIO_WAVEFORM_BUCKETS
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.NoteeIconButtonLook
import com.melanoxy.noteelus.ui.components.items.drive.AttachmentShareIconButton
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.iconButtonBackground
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.ui.icons.actionbariconpack.CloudDownload
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Download
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Repeat
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import com.melanoxy.noteelus.ui.screens.settings.driveSizeText
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_attachment_coming
import noteelus.composeapp.generated.resources.composition_attachment_failed
import noteelus.composeapp.generated.resources.composition_attachment_not_on_drive
import noteelus.composeapp.generated.resources.composition_attachment_retry
import noteelus.composeapp.generated.resources.composition_audio_loading
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_audio_plays_outside
import noteelus.composeapp.generated.resources.composition_audio_repeat
import noteelus.composeapp.generated.resources.composition_audio_repeat_off
import noteelus.composeapp.generated.resources.composition_audio_seek
import noteelus.composeapp.generated.resources.composition_video_mute
import noteelus.composeapp.generated.resources.composition_video_unmute
import noteelus.composeapp.generated.resources.composition_video_volume
import noteelus.composeapp.generated.resources.note_details_action_download_local
import noteelus.composeapp.generated.resources.note_details_action_save_copy
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

private val AUDIO_CARD_CORNER = 12.dp
private val WAVE_WELL_CORNER = 8.dp
private val INLINE_AUDIO_VOLUME_MIN_WIDTH = 460.dp

/**
 * Audacity-style waveform audio player for both local sounds and `ONLINE_ONLY` / `ONLINE_ONLY_LARGE`
 * Drive audio cards. Renders a crisp dual-envelope (peak + RMS) curve in static/resting state,
 * supports direct tap/drag scrubbing on the curve, volume/mute controls, inline title rename,
 * and local caching/copy actions.
 */
@Composable
internal fun NoteeAudioPlayer(
    file: NoteeAttachedFile,
    uiState: NoteeAttachmentUiState,
    isOnlineOnly: Boolean = false,
) {
    val colors = Notee.colors
    val forExport = LocalPictureLoads.current != null
    val playback by uiState.playback.collectAsStateWithLifecycle()
    val audio by uiState.audio.collectAsStateWithLifecycle()
    val tempTransfers by uiState.tempTransfers.collectAsStateWithLifecycle()

    // An export draws the sound at rest, not as it was last played
    val own = playback?.takeIf { it.matches(file) && !forExport }
    val transfer = if (isOnlineOnly) tempTransfers[file.name] else null
    val isLoading = own?.isLoading == true || transfer == AttachmentTransfer.Coming
    val isPlaying = own?.isPlaying == true

    var waveform by remember(file.playbackKey) { mutableStateOf<AudioWaveform?>(null) }
    LaunchedEffect(file.playbackKey, forExport) {
        if (!forExport) {
            waveform = uiState.waveformOf(file)
        }
    }

    val fallbackWaveform = remember { fallbackAudioWaveform() }
    val shownWaveform = waveform ?: fallbackWaveform
    val hasRealWaveform = waveform != null

    val lengthMillis = own?.durationMillis?.takeIf { it > 0L }
        ?: waveform?.durationMillis?.takeIf { it > 0L }
    val basePositionMillis = when {
        own == null -> 0L
        own.hasEnded -> own.durationMillis.coerceAtLeast(0L)
        else -> own.positionMillis.coerceAtLeast(0L)
    }

    var scrubFraction by remember(file.playbackKey) { mutableStateOf<Float?>(null) }
    val displayedPositionMillis = scrubFraction?.let { frac ->
        lengthMillis?.let { (frac * it).roundToLong() }
    } ?: basePositionMillis
    val activeProgressFraction: Float? = when {
        forExport -> null
        own == null || isLoading -> null
        own.hasEnded -> null
        lengthMillis != null && lengthMillis > 0L ->
            scrubFraction ?: (basePositionMillis / lengthMillis.toFloat()).coerceIn(0f, 1f)
        else -> null
    }

    val extLabel = file.name.substringAfterLast('.', "").uppercase().ifEmpty { "AUDIO" }
    val sizeText = file.sizeBytes?.let { driveSizeText(it) }
    val onlineStatusLabel = when (transfer) {
        AttachmentTransfer.Failed -> stringResource(Res.string.composition_attachment_failed)
        AttachmentTransfer.NotOnDrive -> stringResource(Res.string.composition_attachment_not_on_drive)
        AttachmentTransfer.Coming -> stringResource(Res.string.composition_attachment_coming)
        null -> null
    }
    val localMetaText = if (sizeText != null) "$extLabel · $sizeText" else extLabel
    val onlineMetaText = listOfNotNull("Drive", extLabel, sizeText, onlineStatusLabel).joinToString(" · ")
    val onlineShortMetaText = listOfNotNull(extLabel, sizeText, onlineStatusLabel).joinToString(" · ")
    val hasWaveformRuler = !forExport && lengthMillis != null && lengthMillis >= 10_000L

    val playAction: () -> Unit = {
        if (isOnlineOnly && own == null) {
            val stream = uiState.onPlayStream
            if (stream != null && uiState.playsItself) stream(file) else uiState.onFetchTemp?.invoke(file)
        } else {
            uiState.onPlayOrPause(file)
        }
    }

    val isMuted = audio.isMuted || audio.effectiveVolume <= 0f
    val muteLabelRes = if (isMuted) Res.string.composition_video_unmute else Res.string.composition_video_mute
    val muteLabel = stringResource(muteLabelRes)
    val playButtonDesc = stringResource(
        when {
            isLoading -> Res.string.composition_audio_loading
            isPlaying -> Res.string.composition_audio_pause
            else -> Res.string.composition_audio_play
        },
    )

    val cardBg = if (colors.isDark) colors.insetBg else Color(0xFFF5F6F8)
    val cardBorder = colors.cardBorder

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth
        val showInlineVolume = !forExport && own != null && !isLoading && uiState.playsItself && cardWidth >= INLINE_AUDIO_VOLUME_MIN_WIDTH
        val showCompactVolumeRow = !forExport && own != null && !isLoading && uiState.playsItself && cardWidth < INLINE_AUDIO_VOLUME_MIN_WIDTH

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AUDIO_CARD_CORNER))
                .background(cardBg)
                .border(1.dp, cardBorder, RoundedCornerShape(AUDIO_CARD_CORNER))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NoteeTooltip(labelResourceId = if (uiState.playsItself) null else Res.string.composition_audio_plays_outside) {
                    val btnModifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                        .then(if (!isLoading) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                        .clickable(
                            enabled = !isLoading,
                            role = Role.Button,
                            onClick = playAction,
                        )
                    Box(modifier = btnModifier, contentAlignment = Alignment.Center) {
                        when {
                            isLoading -> Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = playButtonDesc,
                                tint = colors.onAccent,
                                modifier = Modifier.size(18.dp).noteeQuietWait(),
                            )
                            isOnlineOnly && own == null && transfer == AttachmentTransfer.Failed -> Icon(
                                imageVector = ActionbarIconPack.AlertTriangle,
                                contentDescription = playButtonDesc,
                                tint = colors.onAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            isPlaying -> Icon(
                                imageVector = NoteeIconPack.Pause,
                                contentDescription = playButtonDesc,
                                tint = colors.onAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            else -> Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = playButtonDesc,
                                tint = colors.onAccent,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    NoteeAttachmentEditableName(
                        file = file,
                        onRename = uiState.onRenameCaption,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 1,
                        style = NoteeStyle().copy(fontWeight = FontWeight.Medium),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (isOnlineOnly && uiState.onDownloadLocal != null && !forExport) {
                            val keepLocalLabel = stringResource(Res.string.note_details_action_download_local)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.link.copy(alpha = if (colors.isDark) 0.15f else 0.12f))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = keepLocalLabel }
                                    .clickable(role = Role.Button) { uiState.onDownloadLocal.invoke(file) }
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.CloudDownload,
                                    contentDescription = null,
                                    tint = colors.link,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = keepLocalLabel,
                                    color = colors.link,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                )
                            }
                            Text(
                                text = "·",
                                color = colors.textHint,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = SmallTextSize),
                            )
                            Text(
                                text = onlineShortMetaText,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                            )
                        } else {
                            if (isOnlineOnly) {
                                Icon(
                                    imageVector = ActionbarIconPack.Cloud,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            Text(
                                text = if (isOnlineOnly) onlineMetaText else localMetaText,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                            )
                        }
                    }
                }

                if (showInlineVolume) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        NoteeTooltip(labelResourceId = muteLabelRes) {
                            IconButton(
                                onClick = uiState.onToggleMute,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = volumeIconOf(audio),
                                    contentDescription = muteLabel,
                                    tint = colors.icon,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        NoteeVideoSlider(
                            value = audio.effectiveVolume,
                            label = stringResource(Res.string.composition_video_volume),
                            modifier = Modifier.width(56.dp).height(20.dp),
                            onValueChange = uiState.onVolumeChange,
                        )
                    }
                }

                if (!forExport) {
                    when {
                        own != null && !isLoading -> {
                            val totalMs = own.durationMillis.coerceAtLeast(0L)
                            if (own.hasEnded) {
                                if (!hasWaveformRuler) {
                                    Text(
                                        text = noteeTimeOf(totalMs),
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(
                                            fontSize = SmallTextSize,
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
                            } else if (hasWaveformRuler) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.accent.copy(alpha = 0.14f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = noteeTimeOf(displayedPositionMillis),
                                        color = colors.accent,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(
                                            fontSize = SmallTextSize,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
                            } else {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = colors.text)) {
                                            append(noteeTimeOf(displayedPositionMillis))
                                        }
                                        withStyle(SpanStyle(color = colors.textMuted)) {
                                            append(" / ${noteeTimeOf(totalMs)}")
                                        }
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(
                                        fontSize = SmallTextSize,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                        }
                        lengthMillis != null && lengthMillis > 0L && !hasWaveformRuler -> {
                            Text(
                                text = noteeTimeOf(lengthMillis),
                                color = colors.textMuted,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(
                                    fontSize = SmallTextSize,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }

                if (!forExport && (uiState.playsItself || uiState.onSaveCopy != null)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (uiState.playsItself) {
                            NoteeIconButton(
                                icon = ActionbarIconPack.Repeat,
                                onClick = uiState.onToggleLoop,
                                tooltip = if (audio.isLooping) Res.string.composition_audio_repeat_off else Res.string.composition_audio_repeat,
                                isSelected = audio.isLooping,
                                size = 28.dp,
                                iconSize = 15.dp,
                                tint = if (audio.isLooping) colors.accent else colors.textMuted,
                                modifier = if (audio.isLooping) {
                                    Modifier.clip(RoundedCornerShape(6.dp)).background(colors.accent.copy(alpha = 0.14f))
                                } else {
                                    Modifier
                                },
                            )
                        }

                        if (!forExport) {
                            AttachmentShareIconButton(
                                lanPeers = uiState.lanPeers,
                                onEmail = uiState.onEmailAttachment?.let { email -> { email(file) } },
                                onSendLanPeer = uiState.onSendToLanPeer?.let { send -> { peer -> send(file, peer) } },
                                tint = colors.textMuted,
                                size = 28.dp,
                            )
                        }
                        if (uiState.onSaveCopy != null) {
                            NoteeIconButton(
                                icon = ActionbarIconPack.Download,
                                onClick = { uiState.onSaveCopy.invoke(file) },
                                tooltip = Res.string.note_details_action_save_copy,
                                size = 28.dp,
                                iconSize = 15.dp,
                                tint = colors.textMuted,
                            )
                        }
                    }
                }
            }

            if (showCompactVolumeRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SmallPadding),
                ) {
                    NoteeTooltip(labelResourceId = muteLabelRes) {
                        IconButton(onClick = uiState.onToggleMute, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = volumeIconOf(audio),
                                contentDescription = muteLabel,
                                tint = colors.icon,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    NoteeVideoSlider(
                        value = audio.effectiveVolume,
                        label = stringResource(Res.string.composition_video_volume),
                        modifier = Modifier.weight(1f).height(20.dp),
                        onValueChange = uiState.onVolumeChange,
                    )
                }
            }

            AudacityWaveformWell(
                waveform = shownWaveform,
                hasRealWaveform = hasRealWaveform,
                progressFraction = activeProgressFraction,
                isPlaying = isPlaying,
                isScrubbing = scrubFraction != null,
                displayedPositionMillis = displayedPositionMillis,
                totalDurationMillis = lengthMillis,
                isOnlineOnlyIdle = isOnlineOnly && own == null,
                transfer = transfer,
                forExport = forExport,
                canScrub = uiState.playsItself && !forExport && lengthMillis != null && lengthMillis > 0L && (!isOnlineOnly || own != null),
                onScrubChange = { fraction ->
                    if (lengthMillis != null && lengthMillis > 0L) {
                        scrubFraction = fraction
                    }
                },
                onScrubCommit = { fraction ->
                    val dur = lengthMillis
                    if (dur != null && dur > 0L) {
                        uiState.onSeek(file, (fraction * dur).roundToLong())
                    }
                    scrubFraction = null
                },
                onOverlayClick = playAction,
            )
        }
    }
}

@Composable
private fun AudacityWaveformWell(
    waveform: AudioWaveform,
    hasRealWaveform: Boolean,
    progressFraction: Float?,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    displayedPositionMillis: Long,
    totalDurationMillis: Long?,
    isOnlineOnlyIdle: Boolean,
    transfer: AttachmentTransfer?,
    forExport: Boolean,
    canScrub: Boolean,
    onScrubChange: (Float) -> Unit,
    onScrubCommit: (Float) -> Unit,
    onOverlayClick: () -> Unit,
) {
    val colors = Notee.colors
    val wellBg = if (colors.isDark) colors.windowBg.copy(alpha = 0.85f) else Color(0xFFEAECEF)
    val wellBorder = if (colors.isDark) colors.cardBorder else Color(0xFFDFE3EA)
    val unplayedPeak = if (colors.isDark) Color(0xFF7F91AB).copy(alpha = 0.38f) else Color(0xFF7A8A9E).copy(alpha = 0.42f)
    val unplayedRms = if (colors.isDark) Color(0xFF9FB2CC).copy(alpha = 0.68f) else Color(0xFF52647C).copy(alpha = 0.72f)
    val playedPeak = colors.accent.copy(alpha = 0.38f)
    val playedRms = colors.accent.copy(alpha = 0.90f)
    val axisColor = colors.textMuted.copy(alpha = 0.22f)
    val alphaScale = if (hasRealWaveform) 1f else 0.55f

    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction ?: 0f,
        animationSpec = if (isPlaying && !isScrubbing && progressFraction != null) {
            tween(durationMillis = 80, easing = LinearEasing)
        } else {
            snap()
        },
        label = "audioPlayhead",
    )
    val renderedProgress = if (progressFraction != null) animatedProgress else null

    val showTimeMarkers = !forExport && totalDurationMillis != null && totalDurationMillis >= 10_000L
    val wellHeight = 70.dp
    val seekLabel = stringResource(Res.string.composition_audio_seek)
    val currentOnChange by rememberUpdatedState(onScrubChange)
    val currentOnCommit by rememberUpdatedState(onScrubCommit)
    val interactions = remember { MutableInteractionSource() }
    val canClickIdleCloud = !canScrub && isOnlineOnlyIdle && !forExport && transfer != AttachmentTransfer.Coming

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(wellHeight)
            .clip(RoundedCornerShape(WAVE_WELL_CORNER))
            .background(wellBg)
            .border(1.dp, wellBorder, RoundedCornerShape(WAVE_WELL_CORNER))
            .then(if (canScrub) Modifier.pointerHoverIcon(PointerIcon.Hand).hoverable(interactions) else Modifier)
            .then(
                if (canClickIdleCloud) {
                    Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onOverlayClick)
                } else {
                    Modifier
                },
            )
            .pointerInput(canScrub) {
                if (!canScrub) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    down.consume()
                    val padPx = 10.dp.toPx()
                    fun fractionAt(x: Float): Float {
                        val span = (size.width - padPx * 2f).coerceAtLeast(1f)
                        return ((x - padPx) / span).coerceIn(0f, 1f)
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
                        currentOnCommit(last)
                    }
                }
            }
            .then(
                if (canScrub) {
                    Modifier.semantics {
                        contentDescription = seekLabel
                        progressBarRangeInfo = ProgressBarRangeInfo(progressFraction ?: 0f, 0f..1f)
                        setProgress { target ->
                            val next = target.coerceIn(0f, 1f)
                            currentOnChange(next)
                            currentOnCommit(next)
                            true
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        val density = LocalDensity.current
        val boxWidthPx = with(density) { maxWidth.toPx() }
        val padPx = with(density) { 10.dp.toPx() }
        val waveWidthPx = (boxWidthPx - padPx * 2f).coerceAtLeast(1f)
        val splitX = renderedProgress?.let { padPx + waveWidthPx * it.coerceIn(0f, 1f) }

        val peakPath = remember { Path() }
        val rmsPath = remember { Path() }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val hPad = 10.dp.toPx()
            val topPad = 8.dp.toPx()
            val bottomPad = if (showTimeMarkers) 18.dp.toPx() else 8.dp.toPx()
            val w = (size.width - hPad * 2f).coerceAtLeast(1f)
            val h = (size.height - topPad - bottomPad).coerceAtLeast(4f)
            val midY = topPad + h / 2f
            val maxAmp = h * 0.45f

            drawLine(
                color = axisColor.copy(alpha = axisColor.alpha * alphaScale),
                start = Offset(hPad, midY),
                end = Offset(hPad + w, midY),
                strokeWidth = 1.dp.toPx(),
            )

            buildEnvelopePath(peakPath, waveform.peaks, hPad, w, midY, maxAmp)
            buildEnvelopePath(rmsPath, waveform.rms, hPad, w, midY, maxAmp)

            val split = renderedProgress?.let { hPad + w * it.coerceIn(0f, 1f) }
            if (split != null) {
                clipRect(left = 0f, top = 0f, right = split, bottom = size.height) {
                    drawPath(peakPath, playedPeak.copy(alpha = playedPeak.alpha * alphaScale))
                    drawPath(rmsPath, playedRms.copy(alpha = playedRms.alpha * alphaScale))
                }
                clipRect(left = split, top = 0f, right = size.width, bottom = size.height) {
                    drawPath(peakPath, unplayedPeak.copy(alpha = unplayedPeak.alpha * alphaScale))
                    drawPath(rmsPath, unplayedRms.copy(alpha = unplayedRms.alpha * alphaScale))
                }
                // Option C (Poignée studio / Voice Memos): Coral playhead bounded above the
                // time markers with a clean centered vertical handle on the 0 dB axis.
                val playheadTop = 5.dp.toPx()
                val playheadBot = topPad + h + 1.dp.toPx()
                drawLine(
                    color = colors.accent,
                    start = Offset(split, playheadTop),
                    end = Offset(split, playheadBot),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                val cursorHandleColor = if (colors.isDark) Color(0xFFF3F5F8) else Color(0xFF313131)
                val handleW = 4.dp.toPx()
                val handleH = (if (isScrubbing) 18.dp else 16.dp).toPx()
                val haloPad = 1.5.dp.toPx()
                drawRoundRect(
                    color = wellBg,
                    topLeft = Offset(split - handleW / 2f - haloPad, midY - handleH / 2f - haloPad),
                    size = Size(handleW + haloPad * 2f, handleH + haloPad * 2f),
                    cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx()),
                )
                drawRoundRect(
                    color = cursorHandleColor,
                    topLeft = Offset(split - handleW / 2f, midY - handleH / 2f),
                    size = Size(handleW, handleH),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            } else {
                drawPath(peakPath, unplayedPeak.copy(alpha = unplayedPeak.alpha * alphaScale))
                drawPath(rmsPath, unplayedRms.copy(alpha = unplayedRms.alpha * alphaScale))
            }
        }

        if (isScrubbing && splitX != null && !forExport && totalDurationMillis != null && totalDurationMillis > 0L) {
            val badgeWidthApproxPx = with(density) { 42.dp.toPx() }
            val placeLeft = splitX + badgeWidthApproxPx + with(density) { 10.dp.toPx() } > boxWidthPx
            val badgeX = if (placeLeft) {
                (splitX - badgeWidthApproxPx - with(density) { 6.dp.toPx() }).coerceAtLeast(with(density) { 4.dp.toPx() })
            } else {
                splitX + with(density) { 6.dp.toPx() }
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(badgeX.roundToInt(), with(density) { 4.dp.roundToPx() }) }
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.accent)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = noteeTimeOf(displayedPositionMillis),
                    color = colors.onAccent,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        lineHeight = 11.sp,
                    ),
                )
            }
        }

        if (showTimeMarkers && totalDurationMillis != null) {
            val markerLabels = remember(totalDurationMillis) {
                waveformTimeMarkers(totalDurationMillis)
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                markerLabels.forEach { label ->
                    Text(
                        text = label,
                        color = colors.textHint,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Normal,
                            fontFeatureSettings = "tnum",
                            lineHeight = 11.sp,
                        ),
                    )
                }
            }
        }

        if (isOnlineOnlyIdle && !forExport && transfer == AttachmentTransfer.Failed) {
            val pillBg = if (colors.isDark) colors.cardBg.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.90f)
            val interaction = remember { MutableInteractionSource() }
            Text(
                text = stringResource(Res.string.composition_attachment_retry),
                color = colors.accent,
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(999.dp))
                    .background(pillBg)
                    .background(iconButtonBackground(interaction))
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(999.dp))
                    .hoverable(interaction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onOverlayClick,
                    )
                    .padding(horizontal = MediumPadding, vertical = 4.dp),
            )
        }
    }
}

private fun buildEnvelopePath(
    path: Path,
    values: FloatArray,
    left: Float,
    width: Float,
    midY: Float,
    maxAmp: Float,
) {
    path.reset()
    val count = values.size
    if (count == 0) return
    val denom = (count - 1).coerceAtLeast(1).toFloat()
    for (i in 0 until count) {
        val x = left + (i / denom) * width
        val y = midY - values[i].coerceIn(0f, 1f) * maxAmp
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    for (i in count - 1 downTo 0) {
        val x = left + (i / denom) * width
        val y = midY + values[i].coerceIn(0f, 1f) * maxAmp
        path.lineTo(x, y)
    }
    path.close()
}

private fun waveformTimeMarkers(durationMillis: Long): List<String> {
    val totalSec = (durationMillis / 1000L).coerceAtLeast(1L)
    val intervals = 4
    return (0..intervals).map { step ->
        val sec = (totalSec * step) / intervals
        noteeTimeOf(sec * 1000L)
    }
}

private fun fallbackAudioWaveform(count: Int = DEFAULT_AUDIO_WAVEFORM_BUCKETS): AudioWaveform {
    val peaks = FloatArray(count)
    val rms = FloatArray(count)
    for (i in 0 until count) {
        val t = i.toDouble() / (count - 1).coerceAtLeast(1).toDouble()
        val env = when {
            t < 0.12 -> 0.22 + (t / 0.12) * 0.26
            t < 0.34 -> 0.48 + 0.12 * sin((t - 0.12) * 34.0)
            t < 0.58 -> 0.72 + 0.14 * sin((t - 0.34) * 26.0)
            t < 0.70 -> 0.34 + 0.14 * (1.0 - sin(((t - 0.58) / 0.12) * PI))
            t < 0.90 -> 0.78 + 0.12 * cos((t - 0.70) * 30.0)
            else -> 0.65 * (1.0 - (t - 0.90) / 0.10).pow(1.4) + 0.06
        }
        val n1 = abs(sin(i * 12.9898 + 1.23) * 43758.5453)
        val r1 = n1 - floor(n1)
        val n2 = abs(sin(i * 78.233 + 4.56) * 24634.6345)
        val r2 = n2 - floor(n2)
        val p = (env * (0.64 + 0.32 * r1)).toFloat().coerceIn(0.05f, 0.94f)
        val r = (p * (0.44f + 0.20f * r2.toFloat())).coerceIn(0.02f, p * 0.78f)
        peaks[i] = p
        rms[i] = r
    }
    return AudioWaveform(peaks = peaks, rms = rms, durationMillis = 0L)
}
