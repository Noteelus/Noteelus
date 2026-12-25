package com.melanoxy.noteelus.feature.editor.items.noteDetails

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.attachmentLabelWithExtension
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.CloudDownload
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.CloudOff
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypeJpg
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.feature.comic.ComicBookIcon
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.History
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.InfoCircle
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.HardDrive
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.designsystem.utils.driveSizeText
import com.melanoxy.noteelus.core.designsystem.utils.formatDriveDateTime
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlin.time.Instant
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.note_details_action_download_local
import com.melanoxy.noteelus.core.resources.note_details_action_remove_local
import com.melanoxy.noteelus.core.resources.note_details_action_save_copy
import com.melanoxy.noteelus.core.resources.note_details_attachments_empty
import com.melanoxy.noteelus.core.resources.note_details_attachments_section
import com.melanoxy.noteelus.core.resources.note_details_created
import com.melanoxy.noteelus.core.resources.note_details_drive_offline
import com.melanoxy.noteelus.core.resources.note_details_drive_pending
import com.melanoxy.noteelus.core.resources.note_details_drive_status
import com.melanoxy.noteelus.core.resources.note_details_drive_synced
import com.melanoxy.noteelus.core.resources.note_details_location
import com.melanoxy.noteelus.core.resources.note_details_size_summary
import com.melanoxy.noteelus.core.resources.note_details_stats
import com.melanoxy.noteelus.core.resources.note_details_stats_value
import com.melanoxy.noteelus.core.resources.note_details_status_downloading
import com.melanoxy.noteelus.core.resources.note_details_status_local
import com.melanoxy.noteelus.core.resources.note_details_status_online_only
import com.melanoxy.noteelus.core.resources.note_details_status_pending_upload
import com.melanoxy.noteelus.core.resources.note_details_status_temporary
import com.melanoxy.noteelus.core.resources.note_details_storage_connect_drive
import com.melanoxy.noteelus.core.resources.note_details_storage_section
import com.melanoxy.noteelus.core.resources.note_details_title
import com.melanoxy.noteelus.core.resources.note_details_updated
import com.melanoxy.noteelus.core.resources.note_details_version_reason_conflict_drive
import com.melanoxy.noteelus.core.resources.note_details_version_reason_conflict_merge
import com.melanoxy.noteelus.core.resources.note_details_version_reason_drive_pull
import com.melanoxy.noteelus.core.resources.note_details_version_reason_inbox
import com.melanoxy.noteelus.core.resources.note_details_version_reason_restore
import com.melanoxy.noteelus.core.resources.note_details_version_reason_whiteboard_edit
import com.melanoxy.noteelus.core.resources.note_details_version_reason_mcp_edit
import com.melanoxy.noteelus.core.resources.note_details_version_restore
import com.melanoxy.noteelus.core.resources.note_details_versions_section
import com.melanoxy.noteelus.core.resources.note_storage_download_all_local
import com.melanoxy.noteelus.core.resources.note_storage_free_local
import com.melanoxy.noteelus.core.resources.note_storage_local
import com.melanoxy.noteelus.core.resources.note_storage_local_desc
import com.melanoxy.noteelus.core.resources.note_storage_online_only
import com.melanoxy.noteelus.core.resources.note_storage_online_only_desc
import com.melanoxy.noteelus.core.resources.note_storage_online_only_large
import com.melanoxy.noteelus.core.resources.note_storage_online_only_large_desc
import org.jetbrains.compose.resources.stringResource

enum class NoteAttachmentLocalStatus {
    LOCAL,
    ONLINE_ONLY,
    TEMPORARY,
    DOWNLOADING,
    PENDING_UPLOAD,
}

data class NoteDetailsAttachmentItem(
    val storedName: String,
    val displayName: String,
    val extension: String,
    val sizeBytes: Long?,
    val status: NoteAttachmentLocalStatus,
    val isOnDrive: Boolean,
    val canDownloadLocally: Boolean,
    val canRemoveLocally: Boolean,
    val canExport: Boolean,
)

data class NoteDetailsVersionItem(
    val id: String,
    val title: String,
    val savedAt: Instant,
    val reason: NoteSnapshotReason,
    val lineCount: Int,
    val charCount: Int,
    val previewLine: String,
)

data class NoteDetailsUiState(
    val noteId: Long,
    val title: String,
    val locationLabel: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val wordCount: Int,
    val charCount: Int,
    val lineCount: Int,
    val isDriveConnected: Boolean,
    val isNoteSynced: Boolean,
    val mediaStorage: NoteMediaStorage,
    val totalLocalBytes: Long,
    val totalDriveBytes: Long,
    val attachments: List<NoteDetailsAttachmentItem>,
    val isReadOnly: Boolean = false,
    val isBusy: Boolean = false,
    val previousVersions: List<NoteDetailsVersionItem> = emptyList(),
)

@Composable
fun NoteDetailsDialog(
    state: NoteDetailsUiState,
    onDismiss: () -> Unit,
    onSetMediaStorage: (NoteMediaStorage) -> Unit,
    onDownloadAttachmentLocally: (String) -> Unit,
    onRemoveAttachmentLocally: (String) -> Unit,
    onSaveAttachmentCopy: (NoteDetailsAttachmentItem) -> Unit,
    onRestoreVersion: (String) -> Unit = {},
) {
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.InfoCircle,
        dialogTitleResourceId = Res.string.note_details_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = null,
        onConfirmation = {},
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        maxWidth = 520.dp,
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = state.title.ifBlank { stringResource(Res.string.file_name_untitled) },
                    style = NoteeStyle().copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.text,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                // Metadata card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.insetBg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (state.locationLabel.isNotBlank()) {
                        MetadataRow(
                            label = stringResource(Res.string.note_details_location),
                            value = state.locationLabel,
                        )
                    }
                    MetadataRow(
                        label = stringResource(Res.string.note_details_created),
                        value = formatDriveDateTime(state.createdAt),
                    )
                    MetadataRow(
                        label = stringResource(Res.string.note_details_updated),
                        value = formatDriveDateTime(state.updatedAt),
                    )
                    MetadataRow(
                        label = stringResource(Res.string.note_details_stats),
                        value = stringResource(
                            Res.string.note_details_stats_value,
                            state.wordCount,
                            state.charCount,
                            state.lineCount,
                        ),
                    )
                    MetadataRow(
                        label = stringResource(Res.string.note_details_drive_status),
                        value = when {
                            !state.isDriveConnected -> stringResource(Res.string.note_details_drive_offline)
                            state.isNoteSynced -> stringResource(Res.string.note_details_drive_synced)
                            else -> stringResource(Res.string.note_details_drive_pending)
                        },
                    )
                }

                HorizontalDivider(color = Notee.colors.border.copy(alpha = 0.6f))

                // Storage policy section
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.note_details_storage_section),
                            style = NoteeStyle().copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Notee.colors.text,
                            ),
                        )
                        if (state.attachments.isNotEmpty()) {
                            Text(
                                text = stringResource(
                                    Res.string.note_details_size_summary,
                                    driveSizeText(state.totalLocalBytes),
                                    driveSizeText(state.totalDriveBytes),
                                ),
                                style = NoteeStyle().copy(
                                    fontSize = 11.5.sp,
                                    color = Notee.colors.textMuted,
                                ),
                            )
                        }
                    }

                    val canChangeStorage = state.isDriveConnected && !state.isReadOnly && !state.isBusy
                    StoragePolicyOption(
                        selected = state.mediaStorage == NoteMediaStorage.LOCAL,
                        enabled = canChangeStorage,
                        icon = NoteeIconPack.HardDrive,
                        title = stringResource(Res.string.note_storage_local),
                        description = stringResource(Res.string.note_storage_local_desc),
                        onClick = { onSetMediaStorage(NoteMediaStorage.LOCAL) },
                    )
                    StoragePolicyOption(
                        selected = state.mediaStorage == NoteMediaStorage.ONLINE_ONLY_LARGE,
                        enabled = canChangeStorage,
                        icon = ActionbarIconPack.Cloud,
                        title = stringResource(Res.string.note_storage_online_only_large),
                        description = stringResource(Res.string.note_storage_online_only_large_desc),
                        onClick = { onSetMediaStorage(NoteMediaStorage.ONLINE_ONLY_LARGE) },
                    )
                    StoragePolicyOption(
                        selected = state.mediaStorage == NoteMediaStorage.ONLINE_ONLY,
                        enabled = canChangeStorage,
                        icon = ActionbarIconPack.CloudOff,
                        title = stringResource(Res.string.note_storage_online_only),
                        description = stringResource(Res.string.note_storage_online_only_desc),
                        onClick = { onSetMediaStorage(NoteMediaStorage.ONLINE_ONLY) },
                    )

                    if (!state.isDriveConnected) {
                        Text(
                            text = stringResource(Res.string.note_details_storage_connect_drive),
                            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                        )
                    } else if (state.attachments.isNotEmpty() && !state.isReadOnly) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            val hasLocal = state.attachments.any { it.canRemoveLocally }
                            val hasMissing = state.attachments.any { it.canDownloadLocally }
                            if (hasLocal) {
                                Text(
                                    text = stringResource(Res.string.note_storage_free_local),
                                    style = NoteeStyle().copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Notee.colors.accent,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable(enabled = !state.isBusy, role = Role.Button) {
                                            onSetMediaStorage(NoteMediaStorage.ONLINE_ONLY)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            if (hasMissing) {
                                Text(
                                    text = stringResource(Res.string.note_storage_download_all_local),
                                    style = NoteeStyle().copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Notee.colors.accent,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable(enabled = !state.isBusy, role = Role.Button) {
                                            onSetMediaStorage(NoteMediaStorage.LOCAL)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = Notee.colors.border.copy(alpha = 0.6f))

                // Attachments list
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(Res.string.note_details_attachments_section, state.attachments.size),
                        style = NoteeStyle().copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Notee.colors.text,
                        ),
                    )
                    if (state.attachments.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.note_details_attachments_empty),
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                        )
                    } else {
                        state.attachments.forEach { item ->
                            AttachmentDetailRow(
                                item = item,
                                isBusy = state.isBusy,
                                onDownloadLocally = { onDownloadAttachmentLocally(item.storedName) },
                                onRemoveLocally = { onRemoveAttachmentLocally(item.storedName) },
                                onSaveCopy = { onSaveAttachmentCopy(item) },
                            )
                        }
                    }
                }

                if (state.previousVersions.isNotEmpty() && !state.isReadOnly) {
                    HorizontalDivider(color = Notee.colors.border.copy(alpha = 0.6f))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(Res.string.note_details_versions_section, state.previousVersions.size),
                            style = NoteeStyle().copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Notee.colors.text,
                            ),
                        )
                        state.previousVersions.forEach { version ->
                            VersionHistoryRow(
                                item = version,
                                isBusy = state.isBusy,
                                onRestore = { onRestoreVersion(version.id) },
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StoragePolicyOption(
    selected: Boolean,
    enabled: Boolean,
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) Notee.colors.accent else Notee.colors.border.copy(alpha = 0.7f)
    val bgColor = if (selected) Notee.colors.accent.copy(alpha = if (Notee.colors.isDark) 0.14f else 0.08f) else Notee.colors.insetBg
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.RadioButton, onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Notee.colors.accent else Notee.colors.textMuted,
            modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
            Text(
                text = description,
                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
            )
        }
    }
}

@Composable
private fun AttachmentDetailRow(
    item: NoteDetailsAttachmentItem,
    isBusy: Boolean,
    onDownloadLocally: () -> Unit,
    onRemoveLocally: () -> Unit,
    onSaveCopy: () -> Unit,
) {
    val fileIcon = when (FileType.fromExtension(item.extension)) {
        FileType.PICTURE -> ActionbarIconPack.FileTypeJpg
        FileType.PDF -> ActionbarIconPack.FileTypePdf
        FileType.COMIC -> ComicBookIcon
        else -> ActionbarIconPack.FileDescription
    }
    val statusLabel = when (item.status) {
        NoteAttachmentLocalStatus.LOCAL -> stringResource(Res.string.note_details_status_local)
        NoteAttachmentLocalStatus.ONLINE_ONLY -> stringResource(Res.string.note_details_status_online_only)
        NoteAttachmentLocalStatus.TEMPORARY -> stringResource(Res.string.note_details_status_temporary)
        NoteAttachmentLocalStatus.DOWNLOADING -> stringResource(Res.string.note_details_status_downloading)
        NoteAttachmentLocalStatus.PENDING_UPLOAD -> stringResource(Res.string.note_details_status_pending_upload)
    }
    val subtitle = listOfNotNull(
        item.sizeBytes?.let { driveSizeText(it) },
        statusLabel,
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = fileIcon,
            contentDescription = null,
            tint = Notee.colors.textMuted,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = attachmentLabelWithExtension(item.displayName, item.storedName, fallbackExtension = item.extension),
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.canDownloadLocally && !isBusy) {
            NoteeIconButton(
                icon = ActionbarIconPack.CloudDownload,
                onClick = onDownloadLocally,
                tooltip = Res.string.note_details_action_download_local,
                size = 26.dp,
                iconSize = 15.dp,
                tint = Notee.colors.accent,
            )
        }
        if (item.canRemoveLocally && !isBusy) {
            NoteeIconButton(
                icon = ActionbarIconPack.CloudOff,
                onClick = onRemoveLocally,
                tooltip = Res.string.note_details_action_remove_local,
                size = 26.dp,
                iconSize = 15.dp,
                tint = Notee.colors.textMuted,
            )
        }
        if (item.canExport && !isBusy) {
            NoteeIconButton(
                icon = ActionbarIconPack.Download,
                onClick = onSaveCopy,
                tooltip = Res.string.note_details_action_save_copy,
                size = 26.dp,
                iconSize = 15.dp,
                tint = Notee.colors.textMuted,
            )
        }
    }
}

@Composable
private fun VersionHistoryRow(
    item: NoteDetailsVersionItem,
    isBusy: Boolean,
    onRestore: () -> Unit,
) {
    val reasonLabel = stringResource(
        when (item.reason) {
            NoteSnapshotReason.DRIVE_PULL -> Res.string.note_details_version_reason_drive_pull
            NoteSnapshotReason.INBOX_UPDATE -> Res.string.note_details_version_reason_inbox
            NoteSnapshotReason.CONFLICT_DRIVE -> Res.string.note_details_version_reason_conflict_drive
            NoteSnapshotReason.CONFLICT_MERGE -> Res.string.note_details_version_reason_conflict_merge
            NoteSnapshotReason.BEFORE_RESTORE -> Res.string.note_details_version_reason_restore
            NoteSnapshotReason.MCP_EDIT -> Res.string.note_details_version_reason_mcp_edit
            NoteSnapshotReason.WHITEBOARD_EDIT -> Res.string.note_details_version_reason_whiteboard_edit
        }
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = ActionbarIconPack.History,
            contentDescription = null,
            tint = Notee.colors.textMuted,
            modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "${formatDriveDateTime(item.savedAt)} · $reasonLabel",
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detailText = if (item.previewLine.isNotBlank()) {
                "${item.lineCount} L · ${item.charCount} c — ${item.previewLine}"
            } else {
                "${item.lineCount} L · ${item.charCount} c"
            }
            Text(
                text = detailText,
                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = stringResource(Res.string.note_details_version_restore),
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.accent,
            ),
            modifier = Modifier
                .alpha(if (isBusy) 0.5f else 1f)
                .clip(RoundedCornerShape(6.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(enabled = !isBusy, role = Role.Button, onClick = onRestore)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
