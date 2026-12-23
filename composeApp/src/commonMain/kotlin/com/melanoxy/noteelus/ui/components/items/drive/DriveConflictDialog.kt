package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.ConflictSide
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.core.notee.isStandaloneWhiteboardNote
import com.melanoxy.noteelus.core.designsystem.components.RoundedCornerCheckbox
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Refresh
import com.melanoxy.noteelus.core.designsystem.utils.formatDriveDateTime
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drive_conflict_apply_to_all
import com.melanoxy.noteelus.core.resources.drive_conflict_changed_at
import com.melanoxy.noteelus.core.resources.drive_conflict_deleted_on_drive
import com.melanoxy.noteelus.core.resources.drive_conflict_dialog_title
import com.melanoxy.noteelus.core.resources.drive_conflict_drive
import com.melanoxy.noteelus.core.resources.drive_conflict_drive_external
import com.melanoxy.noteelus.core.resources.drive_conflict_external_title
import com.melanoxy.noteelus.core.resources.drive_conflict_in_trash
import com.melanoxy.noteelus.core.resources.drive_conflict_keep_both
import com.melanoxy.noteelus.core.resources.drive_conflict_keep_drive
import com.melanoxy.noteelus.core.resources.drive_conflict_keep_most_recent
import com.melanoxy.noteelus.core.resources.drive_conflict_keep_this_device
import com.melanoxy.noteelus.core.resources.drive_conflict_later
import com.melanoxy.noteelus.core.resources.drive_conflict_merge_by_hand
import com.melanoxy.noteelus.core.resources.drive_conflict_this_device
import com.melanoxy.noteelus.core.resources.drive_untitled
import org.jetbrains.compose.resources.stringResource

// Drops matching lines at the start and end of both texts, returning up to max differing lines of each.
internal fun firstDifferingLines(
    thisText: String,
    driveText: String,
    max: Int = 4,
): Pair<List<String>, List<String>> {
    if (thisText == driveText) return emptyList<String>() to emptyList<String>()
    val lines1 = thisText.split("\n")
    val lines2 = driveText.split("\n")

    var prefixLen = 0
    val minSize = minOf(lines1.size, lines2.size)
    while (prefixLen < minSize && lines1[prefixLen] == lines2[prefixLen]) {
        prefixLen++
    }

    val maxSuffix = minOf(lines1.size - prefixLen, lines2.size - prefixLen)
    var suffixLen = 0
    while (suffixLen < maxSuffix && lines1[lines1.size - 1 - suffixLen] == lines2[lines2.size - 1 - suffixLen]) {
        suffixLen++
    }

    val remaining1 = lines1.subList(prefixLen, lines1.size - suffixLen).take(max)
    val remaining2 = lines2.subList(prefixLen, lines2.size - suffixLen).take(max)
    return remaining1 to remaining2
}

// Dialog presented when a note has changed on both this device and Google Drive.
@Composable
fun DriveConflictDialog(
    conflict: DriveConflict,
    onChoose: (ConflictChoice) -> Unit,
    onDismiss: () -> Unit,
    conflictsCount: Int = 1,
    initialApplyToAll: Boolean = false,
    onChooseAll: ((ConflictChoice) -> Unit)? = null,
    onDismissAll: (() -> Unit)? = null,
) {
    val (thisDiffering, driveDiffering) = firstDifferingLines(conflict.thisDevice.text, conflict.drive.text, max = 4)
    // A note renamed on both sides may have the same text: then its titles are what differs
    val titlesDiffer = !conflict.driveDeletedForGood && conflict.thisDevice.title != conflict.drive.title
    val canApplyToAll = conflictsCount > 1 && onChooseAll != null
    var applyToAll by remember(conflict.noteUuid, canApplyToAll, initialApplyToAll) {
        mutableStateOf(initialApplyToAll && canApplyToAll)
    }
    val choose: (ConflictChoice) -> Unit = { choice ->
        if (applyToAll && onChooseAll != null) onChooseAll(choice) else onChoose(choice)
    }
    val dismiss: () -> Unit = {
        if (applyToAll && onDismissAll != null) onDismissAll() else onDismiss()
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Refresh,
        dialogTitleResourceId = if (conflict.isExternalEdit) {
            Res.string.drive_conflict_external_title
        } else {
            Res.string.drive_conflict_dialog_title
        },
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.drive_conflict_later,
        onDismissRequest = dismiss,
        confirmTextResourceId = null,
        onConfirmation = {},
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        maxWidth = 460.dp,
        footerLeadingContent = if (canApplyToAll) {
            {
                RoundedCornerCheckbox(
                    label = stringResource(Res.string.drive_conflict_apply_to_all, conflictsCount),
                    isChecked = applyToAll,
                    size = 18f,
                    checkedColor = Notee.colors.accent,
                    backgroundColor = Notee.colors.dialogBg,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = { applyToAll = it },
                )
            }
        } else null,
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = conflict.thisDevice.title.ifBlank { stringResource(Res.string.drive_untitled) },
                    style = NoteeStyle().copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.text,
                    ),
                )

                // Block 1: This device
                ConflictSideBlock(
                    header = stringResource(Res.string.drive_conflict_this_device),
                    side = conflict.thisDevice,
                    lines = thisDiffering,
                    isDeletedForGood = false,
                    showTitle = titlesDiffer,
                )

                // Block 2: Drive
                ConflictSideBlock(
                    header = stringResource(
                        if (conflict.isExternalEdit) {
                            Res.string.drive_conflict_drive_external
                        } else {
                            Res.string.drive_conflict_drive
                        }
                    ),
                    side = conflict.drive,
                    lines = driveDiffering,
                    isDeletedForGood = conflict.driveDeletedForGood,
                    showTitle = titlesDiffer,
                )

                // Resolution actions
                val isStandaloneBoardConflict = remember(conflict.noteUuid, conflict.thisDevice.text, conflict.drive.text) {
                    isStandaloneWhiteboardNote(conflict.thisDevice.text) || isStandaloneWhiteboardNote(conflict.drive.text)
                }
                val mergeOrKeepBothLabel = stringResource(
                    if (isStandaloneBoardConflict) Res.string.drive_conflict_keep_both
                    else Res.string.drive_conflict_merge_by_hand
                )
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (conflict.isExternalEdit) {
                        ConflictActionRow(
                            label = stringResource(Res.string.drive_conflict_keep_this_device),
                            isPrimary = true,
                            onClick = { choose(ConflictChoice.ThisDevice) },
                        )
                        ConflictActionRow(
                            label = stringResource(Res.string.drive_conflict_keep_drive),
                            isPrimary = false,
                            onClick = { choose(ConflictChoice.Drive) },
                        )
                        ConflictActionRow(
                            label = mergeOrKeepBothLabel,
                            isPrimary = false,
                            onClick = { choose(ConflictChoice.MergeByHand) },
                        )
                    } else {
                        ConflictActionRow(
                            label = stringResource(Res.string.drive_conflict_keep_most_recent),
                            isPrimary = true,
                            onClick = { choose(ConflictChoice.MostRecent) },
                        )
                        ConflictActionRow(
                            label = stringResource(Res.string.drive_conflict_keep_this_device),
                            isPrimary = false,
                            onClick = { choose(ConflictChoice.ThisDevice) },
                        )
                        ConflictActionRow(
                            label = mergeOrKeepBothLabel,
                            isPrimary = false,
                            onClick = { choose(ConflictChoice.MergeByHand) },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun ConflictActionRow(
    label: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val shape = RoundedCornerShape(CornerShapeInSize)
    val bgColor = when {
        isPrimary && isHovered -> Notee.colors.accent.copy(alpha = 0.14f)
        isPrimary -> Notee.colors.accent.copy(alpha = 0.08f)
        isHovered -> Notee.colors.menuLit
        else -> Notee.colors.insetBgSoft
    }
    val borderColor = when {
        isPrimary -> Notee.colors.accent.copy(alpha = if (isHovered) 0.7f else 0.45f)
        isHovered -> Notee.colors.accent.copy(alpha = 0.45f)
        else -> Notee.colors.border
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isPrimary) Notee.colors.accent else Notee.colors.text,
            ),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "›",
            style = NoteeStyle().copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                color = if (isPrimary) Notee.colors.accent else Notee.colors.textMuted,
            ),
        )
    }
}

@Composable
private fun ConflictSideBlock(
    header: String,
    side: ConflictSide,
    lines: List<String>,
    isDeletedForGood: Boolean,
    showTitle: Boolean,
) {
    val shape = RoundedCornerShape(CornerShapeInSize)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Notee.colors.insetBgSoft)
            .border(1.dp, Notee.colors.border, shape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = header,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
            )
            val changedAt = side.changedAt
            if (changedAt != null) {
                Text(
                    text = stringResource(Res.string.drive_conflict_changed_at, formatDriveDateTime(changedAt)),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                )
            }
        }
        if (showTitle) {
            Text(
                text = side.title.ifBlank { stringResource(Res.string.drive_untitled) },
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
        }
        if (side.inCorbeille) {
            Text(
                text = stringResource(Res.string.drive_conflict_in_trash),
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
            )
        }
        if (isDeletedForGood) {
            Text(
                text = stringResource(Res.string.drive_conflict_deleted_on_drive),
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    color = Notee.colors.error,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.padding(top = 2.dp),
            )
        } else if (lines.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.insetBg)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                lines.forEach { line ->
                    Text(
                        text = line,
                        style = EditorStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
