package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonLook
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.components.iconButtonBackground
import com.melanoxy.noteelus.core.designsystem.utils.driveSizeText
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_attachment_coming
import com.melanoxy.noteelus.core.resources.composition_attachment_failed
import com.melanoxy.noteelus.core.resources.composition_attachment_not_on_drive
import com.melanoxy.noteelus.core.resources.composition_attachment_online_only
import com.melanoxy.noteelus.core.resources.composition_attachment_online_only_sized
import com.melanoxy.noteelus.core.resources.composition_video_mute
import com.melanoxy.noteelus.core.resources.composition_video_unmute
import com.melanoxy.noteelus.core.resources.composition_video_volume
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

@Stable
internal class MediaScrubState(
    durationMillis: Long?,
    basePositionMillis: Long,
    onSeek: (Long) -> Unit,
) {
    var scrubFraction by mutableStateOf<Float?>(null)
        private set

    internal var durationMillis by mutableStateOf(durationMillis)
    internal var basePositionMillis by mutableLongStateOf(basePositionMillis)
    internal var onSeek = onSeek

    val isScrubbing: Boolean
        get() = scrubFraction != null

    val hasDuration: Boolean
        get() = durationMillis?.let { it > 0L } == true

    val displayedPositionMillis: Long
        get() = scrubFraction?.let { frac -> durationMillis?.let { (frac * it).roundToLong() } } ?: basePositionMillis

    val seekFraction: Float
        get() = scrubFraction ?: durationMillis?.takeIf { it > 0L }?.let { dur ->
            (basePositionMillis / dur.toFloat()).coerceIn(0f, 1f)
        } ?: 0f

    fun onScrubChange(fraction: Float) {
        if (hasDuration) scrubFraction = fraction
    }

    fun onScrubFinish(fraction: Float) {
        val dur = durationMillis
        if (dur != null && dur > 0L) {
            onSeek((fraction * dur).roundToLong())
        }
        scrubFraction = null
    }
}

@Composable
internal fun rememberMediaScrubState(
    key: Any?,
    durationMillis: Long?,
    basePositionMillis: Long,
    onSeek: (Long) -> Unit,
): MediaScrubState {
    val state = remember(key) {
        MediaScrubState(
            durationMillis = durationMillis,
            basePositionMillis = basePositionMillis,
            onSeek = onSeek,
        )
    }
    state.durationMillis = durationMillis
    state.basePositionMillis = basePositionMillis
    state.onSeek = onSeek
    return state
}

@Composable
internal fun MediaVolumeControls(
    audio: NoteeAudioState,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    sliderModifier: RowScope.() -> Modifier,
    rowModifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    buttonModifier: Modifier = Modifier,
    iconSize: Dp? = null,
    tint: Color = Notee.colors.icon,
    enabled: Boolean = true,
    showSlider: Boolean = true,
    muteButton: (@Composable (icon: ImageVector, label: String, onClick: () -> Unit) -> Unit)? = null,
) {
    val isMuted = audio.isMuted || audio.effectiveVolume <= 0f
    val muteLabelRes = if (isMuted) Res.string.composition_video_unmute else Res.string.composition_video_mute
    val muteLabel = stringResource(muteLabelRes)
    val icon = volumeIconOf(audio)
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = horizontalArrangement,
    ) {
        if (muteButton != null) {
            muteButton(icon, muteLabel, onToggleMute)
        } else {
            NoteeTooltip(labelResourceId = muteLabelRes) {
                IconButton(onClick = onToggleMute, modifier = buttonModifier) {
                    Icon(
                        imageVector = icon,
                        contentDescription = muteLabel,
                        tint = tint,
                        modifier = if (iconSize != null) Modifier.size(iconSize) else Modifier,
                    )
                }
            }
        }
        if (showSlider) {
            NoteeVideoSlider(
                value = audio.effectiveVolume,
                label = stringResource(Res.string.composition_video_volume),
                enabled = enabled,
                modifier = sliderModifier(),
                onValueChange = onVolumeChange,
            )
        }
    }
}

internal fun NoteeAttachmentUiState.playOrStream(file: NoteeAttachedFile, isOnlineOnly: Boolean) {
    if (isOnlineOnly) {
        val stream = onPlayStream
        if (stream != null && playsItself) stream(file) else onFetchTemp?.invoke(file)
    } else {
        onPlayOrPause(file)
    }
}

@Composable
internal fun onlineTransferSubtitle(
    file: NoteeAttachedFile,
    transfer: AttachmentTransfer?,
    isStreamLoading: Boolean = false,
): String = when {
    isStreamLoading -> stringResource(Res.string.composition_attachment_coming)
    transfer == AttachmentTransfer.Failed -> stringResource(Res.string.composition_attachment_failed)
    transfer == AttachmentTransfer.NotOnDrive -> stringResource(Res.string.composition_attachment_not_on_drive)
    transfer == AttachmentTransfer.Coming -> stringResource(Res.string.composition_attachment_coming)
    file.sizeBytes != null -> stringResource(Res.string.composition_attachment_online_only_sized, driveSizeText(file.sizeBytes))
    else -> stringResource(Res.string.composition_attachment_online_only)
}

@Composable
internal fun AttachmentActionTextButton(
    label: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Text(
        text = label,
        color = Notee.colors.accent,
        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.SemiBold),
        modifier = Modifier
            .clip(RoundedCornerShape(NoteeIconButtonLook.CornerRadius))
            .background(iconButtonBackground(interaction))
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = MediumPadding, vertical = 4.dp),
    )
}
