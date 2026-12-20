package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.NoteeIconButtonLook
import com.melanoxy.noteelus.ui.components.items.drive.AttachmentShareIconButton
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.ui.components.items.iconButtonBackground
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.ui.icons.actionbariconpack.CloudDownload
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Download
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Maximize
import com.melanoxy.noteelus.ui.screens.composition.FileType
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneSelection
import com.melanoxy.noteelus.ui.screens.composition.suppressPaneBlockClick
import com.melanoxy.noteelus.ui.screens.settings.driveSizeText
import com.melanoxy.noteelus.ui.theme.BigIconSize
import com.melanoxy.noteelus.ui.theme.IconSize
import noteelus.composeapp.generated.resources.composition_attachment_coming
import noteelus.composeapp.generated.resources.composition_attachment_failed
import noteelus.composeapp.generated.resources.composition_attachment_not_on_drive
import noteelus.composeapp.generated.resources.composition_attachment_online_only
import noteelus.composeapp.generated.resources.composition_attachment_online_only_sized
import noteelus.composeapp.generated.resources.composition_attachment_open
import noteelus.composeapp.generated.resources.composition_attachment_play
import noteelus.composeapp.generated.resources.composition_attachment_retry
import noteelus.composeapp.generated.resources.composition_video_mute
import noteelus.composeapp.generated.resources.composition_video_seek
import noteelus.composeapp.generated.resources.composition_video_unmute
import noteelus.composeapp.generated.resources.composition_video_volume
import noteelus.composeapp.generated.resources.note_details_action_download_local
import noteelus.composeapp.generated.resources.note_details_action_save_copy
import kotlin.math.roundToLong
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
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_large_fullscreen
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
    val controls = if (uiState.kind == NoteeAttachmentKind.Gallery || uiState.isVideoCard) {
        rememberNoteePictureControls(uiState, itemKey)
    } else null
    // A click opens the file at that rank in the large view: in the pane, read-only too, never in an export
    val viewer = LocalNoteeLargeViewer.current?.takeIf { LocalPictureLoads.current == null }
    val opens: ((Int) -> Unit)? = if (viewer != null && itemKey != null) { index -> viewer.open(itemKey, index) } else null
    val opensFullScreen: ((Int) -> Unit)? = if (viewer != null && itemKey != null) { index -> viewer.open(itemKey, index, fullScreen = true) } else null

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
                                    NoteePictureTile(
                                        controls = controls,
                                        file = file,
                                        index = index,
                                        modifier = tileModifier,
                                        onOpen = opens?.let { open -> { open(index) } },
                                        onOpenFullScreen = opensFullScreen?.let { openFs -> { openFs(index) } },
                                    ) {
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
                val isPickingPoster = shown != null && shown.pickingPoster == index
                // A long press on its picture opens it large; on a finger's pane a tap shows the
                // controls, « Agrandir » among them (or, with none to select, « Agrandir » for a moment)
                val open = opens?.let { open -> { open(index) } }
                val byButton = open != null && (shown?.isTouch ?: noteePaneIsTouch())
                val tap = if (byButton && shown == null) rememberNoteeTapShown() else null
                Box(Modifier.fillMaxWidth().noteePictureFrameOf(shown)) {
                    NoteePictureFrame(look = shown?.lookOf(file.look) ?: file.look, minWidth = minWidth) {
                        if (isPickingPoster) {
                            NoteeVideoPosterPicker(requireNotNull(shown), file, uiState)
                        } else {
                            NoteePictureTile(shown, file, index, Modifier.noteePictureHover(shown)) {
                                NoteeVideoPlayer(
                                    file = file,
                                    uiState = uiState,
                                    onOpenLarge = open?.let { openLarge -> { if (shown?.isBusy != true) openLarge() } },
                                    onOpenFullScreen = opensFullScreen?.let { openFs -> { if (shown?.isBusy != true) openFs(index) } },
                                    onTouchTap = when {
                                        shown != null -> { { shown.toggleTap(index) } }
                                        tap != null -> { { tap.toggle() } }
                                        else -> null
                                    },
                                    showsHoldCue = { shown?.isBusy != true },
                                    onOpenLargeForScreenReaders = open,
                                    onPicturePlaced = shown?.let { c -> c::updateVideoPicture },
                                ) {
                                    NoteePictureMenuButton(shown, file, index)
                                    NoteePictureGripControl(shown, minWidth = minWidth)
                                    if (byButton && open != null) NoteePictureOpenButton(shown, index, tap, isGif = false, open)
                                }
                            }
                        }
                    }
                    if (!isPickingPoster) NoteePicturePill(shown)
                }
            }

            NoteeAttachmentKind.Pdf -> uiState.files.forEachIndexed { index, file ->
                NoteePdfCard(
                    file = file,
                    uiState = uiState,
                    onOpenViewer = opens?.let { open -> { open(index) } },
                    onOpenFullScreen = opensFullScreen?.let { openFs -> { openFs(index) } },
                )
            }

            // A file chip: its alt text, or its name when it has none. A tap opens the file; trailing download button saves a copy
            NoteeAttachmentKind.File -> uiState.files.forEach { file ->
                NoteeFileAttachmentChip(file = file, uiState = uiState)
            }

            NoteeAttachmentKind.Missing -> uiState.files.forEach { file ->
                NoteeMissingAttachment(file, uiState)
            }

            NoteeAttachmentKind.Importing -> uiState.files.forEach { file ->
                NoteeImportingAttachment(label = attachmentLabelWithExtension(file.alt, file.name))
            }

            NoteeAttachmentKind.OnlineOnly -> uiState.files.forEachIndexed { index, file ->
                when (FileType.fromExtension(file.name.substringAfterLast('.', ""))) {
                    FileType.VIDEO -> {
                        val shown = if (index == 0) controls else null
                        val minWidth = noteeVideoCardMinWidth()
                        val open = opens?.let { openLarge -> { openLarge(index) } }
                        val byButton = open != null && (shown?.isTouch ?: noteePaneIsTouch())
                        val tap = if (byButton && shown == null) rememberNoteeTapShown() else null
                        val isPickingPoster = shown != null && shown.pickingPoster == index
                        Box(Modifier.fillMaxWidth().noteePictureFrameOf(shown)) {
                            NoteePictureFrame(look = shown?.lookOf(file.look) ?: file.look, minWidth = minWidth) {
                                if (isPickingPoster) {
                                    NoteeVideoPosterPicker(requireNotNull(shown), file, uiState)
                                } else {
                                    NoteePictureTile(shown, file, index, Modifier.noteePictureHover(shown)) {
                                        NoteeOnlineOnlyVideoCard(
                                            file = file,
                                            uiState = uiState,
                                            onOpenLarge = open?.let { openLarge -> { if (shown?.isBusy != true) openLarge() } },
                                            onOpenFullScreen = opensFullScreen?.let { openFs -> { if (shown?.isBusy != true) openFs(index) } },
                                            onTouchTap = when {
                                                shown != null && shown.isTouch -> { { shown.toggleTap(index) } }
                                                tap != null -> { { tap.toggle() } }
                                                else -> null
                                            },
                                            showsHoldCue = { shown?.isBusy != true },
                                            onPicturePlaced = shown?.let { c -> c::updateVideoPicture },
                                        ) {
                                            NoteePictureMenuButton(shown, file, index)
                                            NoteePictureGripControl(shown, minWidth = minWidth)
                                            if (byButton && open != null) NoteePictureOpenButton(shown, index, tap, isGif = false, open)
                                        }
                                    }
                                }
                            }
                            if (!isPickingPoster) NoteePicturePill(shown)
                        }
                    }
                    FileType.AUDIO -> NoteeAudioPlayer(file = file, uiState = uiState, isOnlineOnly = true)
                    else -> NoteeOnlineOnlyAttachment(file, uiState)
                }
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

// A file chip: its alt text (with its extension), or its name when it has none. A tap opens the file; a trailing button saves a copy
@Composable
private fun NoteeFileAttachmentChip(file: NoteeAttachedFile, uiState: NoteeAttachmentUiState) {
    val colors = Notee.colors
    val extStyle = attachmentExtensionStyleOf(file.name)
    val chrome = attachmentCardChrome(colors, extStyle)
    val sizeText = file.sizeBytes?.let { driveSizeText(it) }
    val emblemShape = RoundedCornerShape(8.dp)
    val emblemBg = if (chrome.accent != null) {
        chrome.accent.copy(alpha = if (colors.isDark) 0.16f else 0.11f)
    } else {
        if (colors.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
    }
    val emblemBorder = if (chrome.accent != null) {
        chrome.accent.copy(alpha = if (colors.isDark) 0.32f else 0.22f)
    } else {
        colors.cardBorder
    }

    Row(
        modifier = Modifier.fillMaxWidth()
            .attachmentCardSurface(chrome, cornerRadius = 12.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button) { uiState.onOpen(file) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(emblemShape)
                .background(emblemBg)
                .border(0.5.dp, emblemBorder, emblemShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ActionbarIconPack.FileDescription,
                contentDescription = null,
                tint = chrome.accent ?: colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = attachmentLabelWithExtension(file.alt, file.name),
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontWeight = FontWeight.Medium),
            )
            if (extStyle.badgeLabel.isNotEmpty() || sizeText != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AttachmentExtensionBadge(
                        label = extStyle.badgeLabel,
                        accent = chrome.accent,
                    )
                    if (sizeText != null) {
                        Text(
                            text = sizeText,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                        )
                    }
                }
            }
        }
        AttachmentShareIconButton(
            lanPeers = uiState.lanPeers,
            onEmail = uiState.onEmailAttachment?.let { email -> { email(file) } },
            onSendLanPeer = uiState.onSendToLanPeer?.let { send -> { peer -> send(file, peer) } },
            tint = colors.textMuted,
        )
        val onSaveCopy = uiState.onSaveCopy
        if (onSaveCopy != null) {
            NoteeIconButton(
                icon = ActionbarIconPack.Download,
                onClick = { onSaveCopy(file) },
                tooltip = Res.string.note_details_action_save_copy,
                size = 26.dp,
                iconSize = 15.dp,
                tint = colors.textMuted,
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
                label = attachmentLabelWithExtension(file.alt, file.name),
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
            label = attachmentLabelWithExtension(file.alt, file.name),
            failed = transfer == AttachmentTransfer.Failed,
            notOnDriveYet = transfer == AttachmentTransfer.NotOnDrive,
            isLanSpace = uiState.isLanSpace,
            onRetry = { uiState.onRetry?.invoke(file) },
        )
    }
}

@Composable
private fun NoteeOnlineOnlyAttachment(file: NoteeAttachedFile, uiState: NoteeAttachmentUiState) {
    val colors = Notee.colors
    val tempTransfers by uiState.tempTransfers.collectAsStateWithLifecycle()
    val transfer = tempTransfers[file.name]
    val fileType = FileType.fromExtension(file.name.substringAfterLast('.', ""))
    val extStyle = attachmentExtensionStyleOf(file.name)
    val chrome = attachmentCardChrome(colors, extStyle, emphasized = transfer != AttachmentTransfer.Failed)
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
            .attachmentCardSurface(chrome, cornerRadius = 12.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MediumPadding + 4.dp),
    ) {
        when (transfer) {
            AttachmentTransfer.Failed -> Icon(
                ActionbarIconPack.AlertTriangle,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
            AttachmentTransfer.Coming -> Icon(
                ActionbarIconPack.Download,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp).noteeQuietWait(),
            )
            else -> Icon(
                if (fileType == FileType.PDF) ActionbarIconPack.FileTypePdf else ActionbarIconPack.Cloud,
                contentDescription = null,
                tint = chrome.accent ?: colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            NoteeAttachmentEditableName(
                file = file,
                onRename = uiState.onRenameCaption,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 1,
                showExtension = true,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AttachmentExtensionBadge(
                    label = extStyle.badgeLabel,
                    accent = chrome.accent,
                )
                Text(
                    text = subtitle,
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
            AttachmentShareIconButton(
                lanPeers = uiState.lanPeers,
                onEmail = uiState.onEmailAttachment?.let { email -> { email(file) } },
                onSendLanPeer = uiState.onSendToLanPeer?.let { send -> { peer -> send(file, peer) } },
                tint = Notee.colors.textMuted,
            )
            if (uiState.onSaveCopy != null) {
                NoteeIconButton(
                    icon = ActionbarIconPack.Download,
                    onClick = { uiState.onSaveCopy.invoke(file) },
                    tooltip = Res.string.note_details_action_save_copy,
                    size = 26.dp,
                    iconSize = 15.dp,
                    tint = Notee.colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun NoteeOnlineOnlyVideoCard(
    file: NoteeAttachedFile,
    uiState: NoteeAttachmentUiState,
    onOpenLarge: (() -> Unit)? = null,
    onOpenFullScreen: (() -> Unit)? = null,
    onTouchTap: (() -> Unit)? = null,
    showsHoldCue: () -> Boolean = { true },
    onPicturePlaced: ((LayoutCoordinates) -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val tempTransfers by uiState.tempTransfers.collectAsStateWithLifecycle()
    val playback by uiState.playback.collectAsStateWithLifecycle()
    val audio by uiState.audio.collectAsStateWithLifecycle()
    val posterVersion by uiState.posterVersion.collectAsStateWithLifecycle()
    val externalPosterVersion by uiState.externalPosterVersion.collectAsStateWithLifecycle()
    val transfer = tempTransfers[file.name]
    val own = playback?.takeIf { it.matches(file) }
    val loadedVideo = own?.video
    val isStreamLoading = own?.isLoading == true
    val isPlaying = own?.isPlaying == true
    val isBusy = isStreamLoading || transfer == AttachmentTransfer.Coming
    val isShownLarge = LocalNoteeLargeViewer.current?.shownEntry?.let {
        it.kind == NoteeLargeKind.Video && it.file.name == file.name
    } == true
    val colors = Notee.colors
    var posterPath by remember(file.name, file.posterPath) { mutableStateOf(file.posterPath) }
    val targetPosterMillis = file.look.posterMillis
    var decodedPoster by remember(file.playbackKey, targetPosterMillis, externalPosterVersion) { mutableStateOf<VideoPoster?>(null) }
    var ratio by remember(file.name) { mutableFloatStateOf(16f / 9f) }
    var seenCustomPoster by remember(file.playbackKey) { mutableStateOf(targetPosterMillis != null) }
    if (targetPosterMillis != null) seenCustomPoster = true
    LaunchedEffect(file.name, file.posterPath, targetPosterMillis, posterVersion, externalPosterVersion, file.sizeBytes, loadedVideo == null) {
        if (loadedVideo == null) {
            if (posterPath == null || posterVersion > 0) {
                uiState.onlinePosterPathOf?.invoke(file)?.let { posterPath = it }
            }
            val checker = uiState.isPosterUpToDate
            val upToDate = posterPath != null && checker?.invoke(file) == true
            if (upToDate) {
                uiState.cachedPosterOf(file, 640)?.let { decodedPoster = it }
            } else if (
                targetPosterMillis != null ||
                    seenCustomPoster ||
                    (checker != null && posterPath != null) ||
                    (checker == null && posterVersion > 0)
            ) {
                uiState.posterOf(file, 640)?.let { decodedPoster = it }
            }
        }
    }
    val videoRatio = loadedVideo?.takeIf { it.width > 0 && it.height > 0 }?.let {
        (it.width / it.height.toFloat()).coerceIn(0.4f, 3f)
    } ?: decodedPoster?.takeIf { it.width > 0 && it.height > 0 }?.let {
        (it.width / it.height.toFloat()).coerceIn(0.4f, 3f)
    } ?: ratio
    val playAction: () -> Unit = {
        val stream = uiState.onPlayStream
        if (stream != null && uiState.playsItself) stream(file) else uiState.onFetchTemp?.invoke(file)
    }
    val subtitle = when {
        isStreamLoading -> stringResource(Res.string.composition_attachment_coming)
        transfer == AttachmentTransfer.Failed -> stringResource(Res.string.composition_attachment_failed)
        transfer == AttachmentTransfer.NotOnDrive -> stringResource(Res.string.composition_attachment_not_on_drive)
        transfer == AttachmentTransfer.Coming -> stringResource(Res.string.composition_attachment_coming)
        file.sizeBytes != null -> stringResource(Res.string.composition_attachment_online_only_sized, driveSizeText(file.sizeBytes))
        else -> stringResource(Res.string.composition_attachment_online_only)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(colors.insetBg),
        ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(videoRatio)
                .background(colors.inverseBar)
                .then(if (!isBusy && onTouchTap == null) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .noteeLongPress(
                    key = Triple(file.playbackKey, onOpenLarge != null, onTouchTap != null),
                    onLongPress = onOpenLarge?.let { open -> { _ -> open() } },
                    onTap = if (onTouchTap == null && !isBusy) { _ -> playAction() } else null,
                    onTouchTap = onTouchTap?.let { tap -> { _ -> tap() } },
                    onTouchDoubleTap = onOpenLarge?.let { open -> { _ -> open() } },
                    shows = showsHoldCue,
                    cueStyle = { if (!isPlaying) NoteeHoldCueStyle.AroundCenterPlay else NoteeHoldCueStyle.ExpandBadge },
                )
                .noteeOpensLargeForAccessibility(onOpenLarge)
                .then(if (onPicturePlaced != null) Modifier.onGloballyPositioned(onPicturePlaced) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val decodedBitmap = decodedPoster?.picture
            when {
                decodedBitmap != null -> Image(
                    bitmap = decodedBitmap,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
                posterPath != null -> NoteePicture(
                    path = requireNotNull(posterPath),
                    look = NoteePictureLook(),
                    fill = true,
                    modifier = Modifier.fillMaxSize(),
                    onSize = { size ->
                        if (size.width > 0f && size.height > 0f) {
                            ratio = (size.width / size.height).coerceIn(0.4f, 3f)
                        }
                    },
                    placeholderColor = colors.inverseBar,
                    cacheKeySuffix = "${posterVersion}_${targetPosterMillis ?: 0L}",
                )
            }
            if (loadedVideo != null && !isShownLarge) {
                loadedVideo.Picture(Modifier.fillMaxSize())
            }
            // Top-left Drive badge when idle or loading so it stays clear of the top-right ··· button
            if (!isPlaying) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(MediumPadding)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Cloud,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = file.sizeBytes?.let { driveSizeText(it) } ?: "Drive",
                        color = Color.White,
                        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                }
            }
            // Centered Play / Streaming / Retry emblem when not actively playing
            if (!isPlaying) {
                Box(
                    modifier = Modifier
                        .size(BigIconSize)
                        .clip(CircleShape)
                        .background(colors.cardBg.copy(alpha = 0.88f))
                        .then(
                            if (!isBusy) {
                                Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button, onClick = playAction)
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        isBusy -> Icon(
                            imageVector = ActionbarIconPack.Download,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(IconSize).noteeQuietWait(),
                        )
                        transfer == AttachmentTransfer.Failed -> Icon(
                            imageVector = ActionbarIconPack.AlertTriangle,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(IconSize),
                        )
                        else -> Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = colors.icon,
                            modifier = Modifier.size(IconSize),
                        )
                    }
                }
            }
            overlay()
        }

        if (loadedVideo != null) {
            val length = own.durationMillis.takeIf { it > 0 }
            val basePosition = if (own.hasEnded) 0L else own.positionMillis
            var scrubFraction by remember(file.name) { mutableStateOf<Float?>(null) }
            val displayedPosition = scrubFraction?.let { frac -> length?.let { (frac * it).roundToLong() } } ?: basePosition
            val seekFraction = scrubFraction ?: if (length != null && length > 0L) {
                (basePosition / length.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val isMuted = audio.isMuted || audio.effectiveVolume <= 0f
            val muteLabelRes = if (isMuted) Res.string.composition_video_unmute else Res.string.composition_video_mute
            val muteLabel = stringResource(muteLabelRes)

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
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = SmallPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = playAction) {
                    Icon(
                        imageVector = if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) Res.string.composition_audio_pause else Res.string.composition_audio_play),
                        tint = colors.icon,
                    )
                }
                NoteeAttachmentEditableName(
                    file = file,
                    onRename = uiState.onRenameCaption,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                if (cardWidth >= 340.dp) {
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
                        modifier = Modifier.width(64.dp).padding(end = SmallPadding).height(20.dp),
                        onValueChange = uiState.onVolumeChange,
                    )
                }
                if (length != null) {
                    Text(
                        modifier = Modifier.padding(horizontal = SmallPadding),
                        text = "${noteeTimeOf(displayedPosition)} / ${noteeTimeOf(length)}",
                        color = colors.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"),
                    )
                }
                if (uiState.onDownloadLocal != null) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.CloudDownload,
                        onClick = { uiState.onDownloadLocal.invoke(file) },
                        tooltip = Res.string.note_details_action_download_local,
                        size = 26.dp,
                        iconSize = 15.dp,
                        tint = colors.textMuted,
                    )
                }
                if (onOpenFullScreen != null) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Maximize,
                        onClick = onOpenFullScreen,
                        tooltip = Res.string.composition_large_fullscreen,
                        size = 26.dp,
                        iconSize = 15.dp,
                        tint = colors.icon,
                    )
                }
            }
            if (cardWidth < 340.dp) {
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
        } else {
            // Compact footer matching the card style: Play / Title + size / Download locally
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MediumPadding, vertical = MediumPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MediumPadding),
            ) {
                if (transfer == AttachmentTransfer.Failed) {
                    val retryInteraction = remember { MutableInteractionSource() }
                    Text(
                        text = stringResource(Res.string.composition_attachment_retry),
                        color = colors.accent,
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
                                onClick = playAction,
                            )
                            .padding(horizontal = MediumPadding, vertical = 4.dp),
                    )
                } else if (!isBusy) {
                    val playInteraction = remember { MutableInteractionSource() }
                    Text(
                        text = stringResource(Res.string.composition_attachment_play),
                        color = colors.accent,
                        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .clip(RoundedCornerShape(NoteeIconButtonLook.CornerRadius))
                            .background(iconButtonBackground(playInteraction))
                            .hoverable(playInteraction)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = playAction,
                            )
                            .padding(horizontal = MediumPadding, vertical = 4.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    NoteeAttachmentEditableName(
                        file = file,
                        onRename = uiState.onRenameCaption,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 1,
                    )
                    Text(
                        text = subtitle,
                        color = colors.textMuted,
                        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (uiState.onDownloadLocal != null) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.CloudDownload,
                        onClick = { uiState.onDownloadLocal.invoke(file) },
                        tooltip = Res.string.note_details_action_download_local,
                        size = 26.dp,
                        iconSize = 15.dp,
                        tint = colors.textMuted,
                    )
                }
                if (onOpenFullScreen != null) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Maximize,
                        onClick = onOpenFullScreen,
                        tooltip = Res.string.composition_large_fullscreen,
                        size = 26.dp,
                        iconSize = 15.dp,
                        tint = colors.icon,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun NoteeAbsentAttachment(file: NoteeAttachedFile) {
    Column {
        Text(
            text = attachmentLabelWithExtension(file.alt, file.name),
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

internal const val ATTACHMENT_NAME_FIELD_TEST_TAG = "attachment_name_rename_field"

internal fun attachmentExtensionOf(storedName: String): String {
    val leaf = storedName.substringAfterLast('/').substringAfterLast('\\')
    val dot = leaf.lastIndexOf('.')
    if (dot <= 0 || dot == leaf.lastIndex) return ""
    val ext = leaf.substring(dot + 1)
    return if (ext.any { it.isWhitespace() }) "" else ext
}

internal fun attachmentLabelWithExtension(
    alt: String,
    storedName: String,
    fallbackExtension: String = "",
): String {
    val base = alt.trim().ifEmpty { storedName }
    val ext = attachmentExtensionOf(storedName).ifEmpty { fallbackExtension.trim().trimStart('.') }.lowercase()
    return if (ext.isEmpty() || base.endsWith(".$ext", ignoreCase = true)) base else "$base.$ext"
}

/**
 * Displays an attachment's caption (or stored filename when empty) and lets the user double-click
 * to edit the embed alt text inline when [onRename] is provided outside exports.
 */
@Composable
internal fun NoteeAttachmentEditableName(
    file: NoteeAttachedFile,
    onRename: ((NoteeAttachedFile, String) -> Unit)?,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    style: TextStyle = NoteeStyle().copy(fontWeight = FontWeight.Normal),
    showExtension: Boolean = false,
    onEditingChange: ((Boolean) -> Unit)? = null,
) {
    val colors = Notee.colors
    val paneSelection = LocalPaneSelection.current
    val editableName = file.alt.ifEmpty { file.name }
    val displayName = if (showExtension) attachmentLabelWithExtension(file.alt, file.name) else editableName
    val canRename = onRename != null && LocalPictureLoads.current == null
    val sessionKey = file.playbackKey
    var isEditing by remember(sessionKey) { mutableStateOf(false) }
    var draft by remember(sessionKey) { mutableStateOf(TextFieldValue(editableName)) }
    val currentFile by rememberUpdatedState(file)
    val currentOnRename by rememberUpdatedState(onRename)
    val currentEditableName by rememberUpdatedState(editableName)
    val currentOnEditingChange by rememberUpdatedState(onEditingChange)

    fun setEditing(editing: Boolean) {
        if (isEditing != editing) {
            isEditing = editing
            currentOnEditingChange?.invoke(editing)
        }
    }

    LaunchedEffect(canRename) {
        if (!canRename) setEditing(false)
    }

    DisposableEffect(sessionKey) {
        onDispose { currentOnEditingChange?.invoke(false) }
    }

    if (isEditing && canRename) {
        val focusRequester = remember(sessionKey) { FocusRequester() }
        var hadFocus by remember(sessionKey) { mutableStateOf(false) }
        var finished by remember(sessionKey) { mutableStateOf(false) }
        LaunchedEffect(sessionKey) {
            runCatching { focusRequester.requestFocus() }
            withFrameNanos {}
            if (!hadFocus) runCatching { focusRequester.requestFocus() }
        }
        fun commit() {
            if (finished) return
            finished = true
            setEditing(false)
            val trimmed = draft.text.replace('\r', ' ').replace('\n', ' ').trim()
            if (trimmed.isNotEmpty() && trimmed != currentEditableName) {
                currentOnRename?.invoke(currentFile, trimmed)
            }
        }
        fun cancel() {
            if (finished) return
            finished = true
            setEditing(false)
        }
        BasicTextField(
            value = draft,
            onValueChange = { next ->
                val sanitized = next.text.replace('\r', ' ').replace('\n', ' ')
                draft = if (sanitized == next.text) {
                    next
                } else {
                    next.copy(
                        text = sanitized,
                        selection = TextRange(
                            next.selection.start.coerceIn(0, sanitized.length),
                            next.selection.end.coerceIn(0, sanitized.length),
                        ),
                    )
                }
            },
            singleLine = true,
            textStyle = style.copy(color = colors.text),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit() }),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .background(colors.cardBg, RoundedCornerShape(4.dp))
                        .border(1.dp, colors.accent.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    innerTextField()
                }
            },
            modifier = modifier
                .suppressPaneBlockClick(paneSelection)
                .focusRequester(focusRequester)
                .semantics { testTag = ATTACHMENT_NAME_FIELD_TEST_TAG }
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        paneSelection?.clearSingleBlock()
                        hadFocus = true
                    } else if (hadFocus && !finished) {
                        commit()
                    }
                }
                .onPreviewKeyEvent { event ->
                    val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter ||
                        (event.type == KeyEventType.Unknown && (event.utf16CodePoint == '\n'.code || event.utf16CodePoint == '\r'.code))
                    val isEscape = event.key == Key.Escape
                    if (!isEnter && !isEscape) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown) {
                        if (isEnter) commit() else cancel()
                    }
                    true
                }
                .onKeyEvent { event ->
                    event.key == Key.Spacebar ||
                        event.key == Key.Enter ||
                        event.key == Key.NumPadEnter ||
                        event.key == Key.Escape ||
                        event.key == Key.DirectionCenter
                },
        )
    } else {
        Text(
            modifier = modifier.then(
                if (canRename) {
                    Modifier
                        .suppressPaneBlockClick(paneSelection)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                            onDoubleClick = {
                                paneSelection?.clear()
                                draft = TextFieldValue(currentEditableName, TextRange(0, currentEditableName.length))
                                setEditing(true)
                            },
                        )
                } else {
                    Modifier
                }
            ),
            text = displayName,
            color = colors.text,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            style = style,
        )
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

// 1:05.3, or 1:02:05.3 past an hour (tenths of a second for frame scrubbing)
internal fun noteePreciseTimeOf(millis: Long): String {
    val clamped = millis.coerceAtLeast(0L)
    val tenths = (clamped % 1000L) / 100L
    return "${noteeTimeOf(clamped)}.$tenths"
}

// A wait that says nothing aloud: what waits breathes between faint and half seen. Read in its
// layer, so that the breath draws again and composes nothing
@Composable
internal fun Modifier.noteeQuietWait(): Modifier {
    val breath = rememberInfiniteTransition()
    val alpha = breath.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 700), RepeatMode.Reverse),
    )
    return graphicsLayer { this.alpha = alpha.value }
}
