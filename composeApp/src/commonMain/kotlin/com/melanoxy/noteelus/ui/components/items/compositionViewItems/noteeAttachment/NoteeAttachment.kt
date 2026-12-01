package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.NoteeIconButtonLook
import com.melanoxy.noteelus.ui.components.items.iconButtonBackground
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.ui.icons.actionbariconpack.CloudDownload
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDownload
import com.melanoxy.noteelus.ui.screens.composition.FileType
import com.melanoxy.noteelus.ui.screens.settings.driveSizeText
import noteelus.composeapp.generated.resources.composition_attachment_coming
import noteelus.composeapp.generated.resources.composition_attachment_failed
import noteelus.composeapp.generated.resources.composition_attachment_not_on_drive
import noteelus.composeapp.generated.resources.composition_attachment_online_only
import noteelus.composeapp.generated.resources.composition_attachment_online_only_sized
import noteelus.composeapp.generated.resources.composition_attachment_open
import noteelus.composeapp.generated.resources.composition_attachment_play
import noteelus.composeapp.generated.resources.composition_attachment_retry
import noteelus.composeapp.generated.resources.note_details_action_download_local
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureCollage
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureFrame
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_attachment_missing
import noteelus.composeapp.generated.resources.composition_audio_loading
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_audio_plays_outside
import noteelus.composeapp.generated.resources.composition_warning_attributes_ignored
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.utils.rememberGestureClearance

// What a framed tile keeps between it and a gesture zone at a side of a phone's screen
private val FramingReach = 8.dp

// A gallery, a sound, a video, a file chip, or the word that a file is not on this device. A {…} after an
// embed shows a dot and says it is ignored
@Composable
fun NoteeAttachment(
    modifier: Modifier = Modifier,
    uiState: NoteeAttachmentUiState,
    // The key of its block in the pane, which a tap on a phone selects to show its controls
    itemKey: String? = null,
) {
    // The controls of its pictures or its video, in the editable pane only
    val controls = if (uiState.kind == NoteeAttachmentKind.Gallery || uiState.kind == NoteeAttachmentKind.Video) {
        rememberNoteePictureControls(uiState, itemKey)
    } else null
    // A click opens the file at that rank in the large view: in the pane, read-only too, never in an export
    val viewer = LocalNoteeLargeViewer.current?.takeIf { LocalPictureLoads.current == null }
    val opens: ((Int) -> Unit)? = if (viewer != null && itemKey != null) { index -> viewer.open(itemKey, index) } else null

    Column(modifier = modifier.fillMaxWidth()) {

        when (uiState.kind) {

            // The first picture's size and side are the whole gallery's; the grip's drag shows on it
            NoteeAttachmentKind.Gallery -> Box(Modifier.fillMaxWidth().noteePictureFrameOf(controls)) {
                val first = uiState.files.first()
                val look = controls?.lookOf(first.look) ?: first.look
                val pictures = if (look == first.look) uiState.files else listOf(first.copy(look = look)) + uiState.files.drop(1)
                // The crop mode shows the whole of the one picture it crops, in the gallery's place
                val cropped = controls?.cropping?.let { uiState.files.getOrNull(it) }
                if (cropped != null) NoteePictureFrame(look = look) {
                    NoteePictureCropper(requireNotNull(controls), cropped)
                } else NoteePictureFrame(look = look) {
                    // The picture framed in its tile shows the part being chosen, the framing's bar under the mosaic
                    val framedIndex = controls?.framing
                    val framed = framedIndex?.let { uiState.files.getOrNull(it) }
                    val clearance = rememberGestureClearance(isOn = controls?.isTouch == true && framed != null, reach = FramingReach)
                    Column {
                        Box(Modifier.then(clearance.measure).noteeFramingClear(clearance).noteePictureHover(controls).noteePictureMove(controls)) {
                            NoteePictureCollage(
                                modifier = Modifier.fillMaxWidth(),
                                pictures = pictures,
                                // Only on the pictures it was made for: the note read again holds the new order
                                arrangement = controls?.arrangement?.takeIf { it.files == uiState.files },
                                onSlots = controls?.let { { slots -> it.slots = slots } },
                                framed = framedIndex,
                                framedLook = framed?.let { file -> controls.frameDraft?.let { file.look.copy(crop = it) } },
                                showsControls = controls?.let { shown -> { index -> shown.showsOn(index) } },
                                tile = { _, index, tileModifier, picture ->
                                    // The file as the note holds it, not as the grip shows it
                                    val file = uiState.files[index]
                                    NoteePictureTile(controls, file, index, tileModifier, onOpen = opens?.let { open -> { open(index) } }) {
                                        picture()
                                        NoteePictureMenuButton(controls, file, index)
                                    }
                                },
                            )
                            NoteePictureGripControl(controls)
                        }
                        if (framed != null) NoteeFrameBar(requireNotNull(controls), framed)
                    }
                }
                NoteePicturePill(controls)
            }

            NoteeAttachmentKind.Audio -> uiState.files.forEach { file ->
                NoteeAudioPlayer(file = file, uiState = uiState)
            }

            // A video takes the size and side a picture alone on its line would, never narrower than its controls
            // Its controls are those of its first file: a video is alone on its item
            NoteeAttachmentKind.Video -> uiState.files.forEachIndexed { index, file ->
                val shown = if (index == 0) controls else null
                val minWidth = noteeVideoCardMinWidth()
                // A long press on its picture opens it large; on a finger's pane a tap shows the
                // controls, « Agrandir » among them (or, with none to select, « Agrandir » for a moment)
                val open = opens?.let { open -> { open(index) } }
                val byButton = open != null && (shown?.isTouch ?: noteePaneIsTouch())
                val tap = if (byButton && shown == null) rememberNoteeTapShown() else null
                Box(Modifier.fillMaxWidth().noteePictureFrameOf(shown)) {
                    NoteePictureFrame(look = shown?.lookOf(file.look) ?: file.look, minWidth = minWidth) {
                        NoteePictureTile(shown, file, index, Modifier.noteePictureHover(shown)) {
                            NoteeVideoPlayer(
                                file = file,
                                uiState = uiState,
                                onOpenLarge = open?.let { openLarge -> { if (shown?.isBusy != true) openLarge() } },
                                onTouchTap = when {
                                    shown != null -> { { shown.toggleTap(index) } }
                                    tap != null -> { { tap.toggle() } }
                                    else -> null
                                },
                                onOpenLargeForScreenReaders = open,
                                onPicturePlaced = shown?.let { c -> c::updateVideoPicture },
                            ) {
                                NoteePictureMenuButton(shown, file, index)
                                NoteePictureGripControl(shown, minWidth = minWidth)
                                if (byButton && open != null) NoteePictureOpenButton(shown, index, tap, isGif = false, open)
                            }
                        }
                    }
                    NoteePicturePill(shown)
                }
            }

            // A file chip: its alt text, or its name when it has none. A tap opens the file
            NoteeAttachmentKind.File -> uiState.files.forEach { file ->
                Text(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(CornerShapeInSize))
                        .background(Notee.colors.insetBg)
                        .clickable { uiState.onOpen(file) }
                        .padding(MediumPadding),
                    text = file.alt.ifEmpty { file.name },
                    color = Notee.colors.text,
                    style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
                )
            }

            NoteeAttachmentKind.Missing -> uiState.files.forEach { file ->
                NoteeMissingAttachment(file, uiState)
            }

            NoteeAttachmentKind.OnlineOnly -> uiState.files.forEach { file ->
                NoteeOnlineOnlyAttachment(file, uiState)
            }

        }

        if (uiState.files.any { it.hasIgnoredAttributes }) {
            Text(
                text = "● " + stringResource(Res.string.composition_warning_attributes_ignored),
                style = NoteeStyle().copy(
                    color = Notee.colors.textMuted,
                    fontSize = SmallTextSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal
                )
            )
        }

    }

}

// A file not on this device: on its way from Drive, failed to come, or simply not here, its
// name and the word that it is absent
@Composable
private fun NoteeMissingAttachment(file: NoteeAttachedFile, uiState: NoteeAttachmentUiState) {
    if (file.isTempFetch) {
        val tempTransfers by uiState.tempTransfers.collectAsStateWithLifecycle()
        LaunchedEffect(file.name) { uiState.onFetchTemp?.invoke(file) }
        when (val transfer = tempTransfers[file.name]) {
            null -> NoteeAbsentAttachment(file)
            else -> NoteeAttachmentOnItsWay(
                label = file.alt.ifEmpty { file.name },
                failed = transfer == AttachmentTransfer.Failed,
                notOnDriveYet = transfer == AttachmentTransfer.NotOnDrive,
                onRetry = { uiState.onFetchTemp?.invoke(file) },
            )
        }
        return
    }
    val transfers by uiState.transfers.collectAsStateWithLifecycle()
    // Its note opened: Drive is asked for it first
    LaunchedEffect(file.name) { uiState.onFetch?.invoke(file) }
    when (val transfer = transfers[file.name]) {
        null -> NoteeAbsentAttachment(file)
        else -> NoteeAttachmentOnItsWay(
            label = file.alt.ifEmpty { file.name },
            failed = transfer == AttachmentTransfer.Failed,
            notOnDriveYet = transfer == AttachmentTransfer.NotOnDrive,
            onRetry = { uiState.onRetry?.invoke(file) },
        )
    }
}

@Composable
private fun NoteeOnlineOnlyAttachment(file: NoteeAttachedFile, uiState: NoteeAttachmentUiState) {
    val tempTransfers by uiState.tempTransfers.collectAsStateWithLifecycle()
    val transfer = tempTransfers[file.name]
    val fileType = FileType.fromExtension(file.name.substringAfterLast('.', ""))
    val isPlayable = fileType == FileType.VIDEO || fileType == FileType.AUDIO
    val subtitle = when (transfer) {
        AttachmentTransfer.Failed -> stringResource(Res.string.composition_attachment_failed)
        AttachmentTransfer.NotOnDrive -> stringResource(Res.string.composition_attachment_not_on_drive)
        AttachmentTransfer.Coming -> stringResource(Res.string.composition_attachment_coming)
        null -> if (file.sizeBytes != null) {
            stringResource(Res.string.composition_attachment_online_only_sized, driveSizeText(file.sizeBytes))
        } else {
            stringResource(Res.string.composition_attachment_online_only)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.insetBg)
            .padding(horizontal = MediumPadding + 4.dp, vertical = MediumPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MediumPadding + 4.dp),
    ) {
        when (transfer) {
            AttachmentTransfer.Failed -> Icon(
                ActionbarIconPack.AlertTriangle,
                contentDescription = null,
                tint = Notee.colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
            AttachmentTransfer.Coming -> Icon(
                ActionbarIconPack.FileDownload,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(18.dp).noteeQuietWait(),
            )
            else -> Icon(
                ActionbarIconPack.Cloud,
                contentDescription = null,
                tint = Notee.colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = file.alt.ifEmpty { file.name },
                color = Notee.colors.text,
                style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = Notee.colors.textMuted,
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (transfer == AttachmentTransfer.Failed) {
            val retryInteraction = remember { MutableInteractionSource() }
            Text(
                text = stringResource(Res.string.composition_attachment_retry),
                color = Notee.colors.accent,
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .clip(RoundedCornerShape(NoteeIconButtonLook.CornerRadius))
                    .background(iconButtonBackground(retryInteraction))
                    .hoverable(retryInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = retryInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = { uiState.onFetchTemp?.invoke(file) },
                    )
                    .padding(horizontal = MediumPadding, vertical = 4.dp),
            )
        } else if (transfer != AttachmentTransfer.Coming) {
            val actionInteraction = remember { MutableInteractionSource() }
            val actionLabel = stringResource(
                if (isPlayable) Res.string.composition_attachment_play else Res.string.composition_attachment_open
            )
            Text(
                text = actionLabel,
                color = Notee.colors.accent,
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .clip(RoundedCornerShape(NoteeIconButtonLook.CornerRadius))
                    .background(iconButtonBackground(actionInteraction))
                    .hoverable(actionInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = actionInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = { uiState.onFetchTemp?.invoke(file) },
                    )
                    .padding(horizontal = MediumPadding, vertical = 4.dp),
            )
            if (uiState.onDownloadLocal != null) {
                NoteeIconButton(
                    icon = ActionbarIconPack.CloudDownload,
                    onClick = { uiState.onDownloadLocal.invoke(file) },
                    tooltip = Res.string.note_details_action_download_local,
                    size = 26.dp,
                    iconSize = 15.dp,
                    tint = Notee.colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun NoteeAbsentAttachment(file: NoteeAttachedFile) {
    Column {
        Text(
            text = file.alt.ifEmpty { file.name },
            style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
        )
        Text(
            text = stringResource(Res.string.composition_attachment_missing),
            style = NoteeStyle().copy(
                color = Notee.colors.textMuted,
                fontSize = SmallTextSize,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Normal
            )
        )
    }
}

// A sound: a play or pause button, its alt text or name, and where it is once it has started. A
// sound the app cannot decode has a play button that opens it in the system's player, said in a
// tooltip
@Composable
private fun NoteeAudioPlayer(file: NoteeAttachedFile, uiState: NoteeAttachmentUiState) {
    val playback by uiState.playback.collectAsStateWithLifecycle()
    // An export draws the sound at rest, not as it was last played
    val own = playback?.takeIf { it.path == file.path && LocalPictureLoads.current == null }
    val isPlaying = own?.isPlaying == true
    val isLoading = own?.isLoading == true

    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.insetBg)
            .padding(horizontal = SmallPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NoteeTooltip(labelResourceId = if (uiState.playsItself) null else Res.string.composition_audio_plays_outside) {
            IconButton(onClick = { uiState.onPlayOrPause(file) }) {
                Icon(
                    imageVector = if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        when {
                            isLoading -> Res.string.composition_audio_loading
                            isPlaying -> Res.string.composition_audio_pause
                            else -> Res.string.composition_audio_play
                        }
                    ),
                    tint = Notee.colors.icon,
                    modifier = if (isLoading) Modifier.noteeQuietWait() else Modifier,
                )
            }
        }
        Text(
            modifier = Modifier.weight(1f),
            text = file.alt.ifEmpty { file.name },
            color = Notee.colors.text,
            style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
        )
        if (own != null && !isLoading) {
            Text(
                modifier = Modifier.padding(horizontal = MediumPadding),
                text = if (own.hasEnded) noteeTimeOf(own.durationMillis) else "${noteeTimeOf(own.positionMillis)} / ${noteeTimeOf(own.durationMillis)}",
                color = Notee.colors.textMuted,
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal)
            )
        }
    }
}

// 1:05, or 1:02:05 past an hour
internal fun noteeTimeOf(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = seconds / 60 % 60
    val rest = (seconds % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$rest" else "$minutes:$rest"
}

// A wait that says nothing aloud: what waits breathes between faint and half seen. Read in its
// layer, so that the breath draws again and composes nothing
@Composable
private fun Modifier.noteeQuietWait(): Modifier {
    val breath = rememberInfiniteTransition()
    val alpha = breath.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 700), RepeatMode.Reverse),
    )
    return graphicsLayer { this.alpha = alpha.value }
}
