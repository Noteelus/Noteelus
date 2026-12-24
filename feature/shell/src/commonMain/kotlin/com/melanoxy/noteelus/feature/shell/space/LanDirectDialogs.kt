package com.melanoxy.noteelus.feature.shell.space

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.lan.LanDirectAcceptTarget
import com.melanoxy.noteelus.data.lan.LanDirectKind
import com.melanoxy.noteelus.data.lan.LanIncomingDirectOffer
import com.melanoxy.noteelus.core.database.model.LanReceiveDestination
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.core.designsystem.utils.driveSizeText
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_text_as_it_is
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.lan_receive_accept
import com.melanoxy.noteelus.core.resources.lan_receive_decline
import com.melanoxy.noteelus.core.resources.lan_receive_dest_current_note
import com.melanoxy.noteelus.core.resources.lan_receive_dest_disk
import com.melanoxy.noteelus.core.resources.lan_receive_dest_new_note
import com.melanoxy.noteelus.core.resources.lan_receive_destination_label
import com.melanoxy.noteelus.core.resources.lan_receive_file_single_message
import com.melanoxy.noteelus.core.resources.lan_receive_file_title
import com.melanoxy.noteelus.core.resources.lan_receive_files_message
import com.melanoxy.noteelus.core.resources.lan_receive_more_files
import com.melanoxy.noteelus.core.resources.lan_receive_note_message
import com.melanoxy.noteelus.core.resources.lan_receive_note_title
import com.melanoxy.noteelus.core.resources.lan_receive_note_with_files_message
import com.melanoxy.noteelus.core.resources.lan_receive_too_large_for_note
import com.melanoxy.noteelus.data.lan.fitInANote
import org.jetbrains.compose.resources.stringResource

@Composable
fun LanDirectReceiveDialog(
    offer: LanIncomingDirectOffer,
    defaultDestination: LanReceiveDestination,
    diskFolderLabel: String,
    canAddToCurrentNote: Boolean,
    currentNoteTitle: String?,
    onDecline: () -> Unit,
    onAccept: (LanDirectAcceptTarget) -> Unit,
) {
    val fitsInANote = remember(offer) { offer.files.fitInANote() }
    val initialTarget: LanDirectAcceptTarget = remember(offer.transferId, offer.kind, defaultDestination, canAddToCurrentNote) {
        if (offer.kind == LanDirectKind.NOTE) {
            LanDirectAcceptTarget.ImportNote
        } else if (!fitsInANote) {
            LanDirectAcceptTarget.Disk
        } else {
            when (defaultDestination) {
                LanReceiveDestination.DISK, LanReceiveDestination.ASK -> LanDirectAcceptTarget.Disk
                LanReceiveDestination.CURRENT_NOTE -> {
                    if (canAddToCurrentNote) LanDirectAcceptTarget.CurrentNote else LanDirectAcceptTarget.NewNote
                }
                LanReceiveDestination.NEW_NOTE -> LanDirectAcceptTarget.NewNote
            }
        }
    }
    var selectedTarget by remember(offer.transferId) { mutableStateOf(initialTarget) }

    val sizeText = driveSizeText(offer.totalBytes)
    val titleRes = if (offer.kind == LanDirectKind.NOTE) Res.string.lan_receive_note_title else Res.string.lan_receive_file_title
    val message = when (offer.kind) {
        LanDirectKind.NOTE -> {
            val title = offer.noteTitle?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.file_name_untitled)
            if (offer.files.isEmpty()) {
                stringResource(Res.string.lan_receive_note_message, offer.senderDeviceName, title)
            } else {
                stringResource(Res.string.lan_receive_note_with_files_message, offer.senderDeviceName, title, offer.files.size, sizeText)
            }
        }
        LanDirectKind.FILE -> {
            if (offer.files.size == 1) {
                stringResource(Res.string.lan_receive_file_single_message, offer.senderDeviceName, offer.files[0].displayName, sizeText)
            } else {
                stringResource(Res.string.lan_receive_files_message, offer.senderDeviceName, offer.files.size, sizeText)
            }
        }
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.LanWifi,
        dialogTitleResourceId = titleRes,
        dialogTextResourceId = Res.string.dialog_box_text_as_it_is,
        dialogTextArgument = message,
        dismissTextResourceId = Res.string.lan_receive_decline,
        confirmTextResourceId = Res.string.lan_receive_accept,
        onDismissRequest = onDecline,
        onConfirmation = { onAccept(selectedTarget) },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = if (offer.kind == LanDirectKind.FILE) {
            {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (offer.files.size > 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Notee.colors.insetBg)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            offer.files.take(3).forEach { file ->
                                Text(
                                    text = "${file.displayName} · ${driveSizeText(file.sizeBytes)}",
                                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (offer.files.size > 3) {
                                Text(
                                    text = stringResource(Res.string.lan_receive_more_files, offer.files.size - 3),
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(Res.string.lan_receive_destination_label),
                        style = NoteeStyle().copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.textMuted,
                        ),
                    )

                    DestinationOptionRow(
                        label = stringResource(Res.string.lan_receive_dest_disk),
                        subtitle = diskFolderLabel,
                        selected = selectedTarget == LanDirectAcceptTarget.Disk,
                        onClick = { selectedTarget = LanDirectAcceptTarget.Disk },
                    )
                    if (!fitsInANote) {
                        Text(
                            text = stringResource(Res.string.lan_receive_too_large_for_note),
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                        )
                    } else {
                        if (canAddToCurrentNote) {
                            DestinationOptionRow(
                                label = stringResource(Res.string.lan_receive_dest_current_note),
                                subtitle = currentNoteTitle,
                                selected = selectedTarget == LanDirectAcceptTarget.CurrentNote,
                                onClick = { selectedTarget = LanDirectAcceptTarget.CurrentNote },
                            )
                        }
                        DestinationOptionRow(
                            label = stringResource(Res.string.lan_receive_dest_new_note),
                            subtitle = null,
                            selected = selectedTarget == LanDirectAcceptTarget.NewNote,
                            onClick = { selectedTarget = LanDirectAcceptTarget.NewNote },
                        )
                    }
                }
            }
        } else null,
    )
}

@Composable
private fun DestinationOptionRow(
    label: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    val bg = if (selected) Notee.colors.accent.copy(alpha = 0.11f) else Notee.colors.insetBg
    val borderColor = if (selected) Notee.colors.accent else Notee.colors.border
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, borderColor, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .border(1.5.dp, if (selected) Notee.colors.accent else Notee.colors.textMuted, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Notee.colors.accent, CircleShape),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) Notee.colors.text else Notee.colors.textDefault,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
