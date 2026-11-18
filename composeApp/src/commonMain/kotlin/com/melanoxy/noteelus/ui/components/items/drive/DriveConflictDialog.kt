package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.ConflictSide
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import com.melanoxy.noteelus.ui.screens.settings.formatDriveDateTime
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drive_conflict_apply_to_all
import noteelus.composeapp.generated.resources.drive_conflict_changed_at
import noteelus.composeapp.generated.resources.drive_conflict_deleted_on_drive
import noteelus.composeapp.generated.resources.drive_conflict_dialog_title
import noteelus.composeapp.generated.resources.drive_conflict_drive
import noteelus.composeapp.generated.resources.drive_conflict_in_trash
import noteelus.composeapp.generated.resources.drive_conflict_keep_most_recent
import noteelus.composeapp.generated.resources.drive_conflict_keep_this_device
import noteelus.composeapp.generated.resources.drive_conflict_later
import noteelus.composeapp.generated.resources.drive_conflict_merge_by_hand
import noteelus.composeapp.generated.resources.drive_conflict_this_device
import noteelus.composeapp.generated.resources.drive_untitled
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
    var applyToAll by remember(conflict.noteUuid, canApplyToAll) {
        mutableStateOf(initialApplyToAll && canApplyToAll)
    }
    val choose: (ConflictChoice) -> Unit = { choice ->
        if (applyToAll && onChooseAll != null) onChooseAll(choice) else onChoose(choice)
    }
    val dismiss: () -> Unit = {
        if (applyToAll && onDismissAll != null) onDismissAll() else onDismiss()
    }

    AlertDialog(
        onDismissRequest = dismiss,
        // The app's own dialog (NoteeDialogBox) has these corners and this background
        shape = RoundedCornerShape(CornerShapeInSize),
        containerColor = Notee.colors.dialogBg,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(Res.string.drive_conflict_dialog_title),
                    style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text),
                )
                Text(
                    text = conflict.thisDevice.title.ifBlank { stringResource(Res.string.drive_untitled) },
                    style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text),
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                    header = stringResource(Res.string.drive_conflict_drive),
                    side = conflict.drive,
                    lines = driveDiffering,
                    isDeletedForGood = conflict.driveDeletedForGood,
                    showTitle = titlesDiffer,
                )
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (canApplyToAll) {
                    RoundedCornerCheckbox(
                        label = stringResource(Res.string.drive_conflict_apply_to_all, conflictsCount),
                        isChecked = applyToAll,
                        size = 18f,
                        checkedColor = Notee.colors.accent,
                        backgroundColor = Notee.colors.dialogBg,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        onValueChange = { applyToAll = it },
                    )
                }

                Button(
                    onClick = { choose(ConflictChoice.MostRecent) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(CornerShapeInSize),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.drive_conflict_keep_most_recent),
                        style = NoteeStyle().copy(color = MaterialTheme.colorScheme.onPrimary),
                    )
                }

                Button(
                    onClick = { choose(ConflictChoice.ThisDevice) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(CornerShapeInSize),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.drive_conflict_keep_this_device),
                        style = NoteeStyle().copy(color = MaterialTheme.colorScheme.onSecondary),
                    )
                }

                Button(
                    onClick = { choose(ConflictChoice.MergeByHand) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(CornerShapeInSize),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                ) {
                    Text(
                        text = stringResource(Res.string.drive_conflict_merge_by_hand),
                        style = NoteeStyle().copy(color = MaterialTheme.colorScheme.onSecondary),
                    )
                }

                TextButton(
                    onClick = dismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(Res.string.drive_conflict_later),
                        style = NoteeStyle().copy(color = Notee.colors.accent),
                    )
                }
            }
        },
    )
}

@Composable
private fun ConflictSideBlock(
    header: String,
    side: ConflictSide,
    lines: List<String>,
    isDeletedForGood: Boolean,
    showTitle: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = header,
            style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
        )
        if (showTitle) {
            Text(
                text = side.title.ifBlank { stringResource(Res.string.drive_untitled) },
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
            )
        }
        if (side.changedAt != null) {
            Text(
                text = stringResource(Res.string.drive_conflict_changed_at, formatDriveDateTime(side.changedAt)),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
            )
        }
        if (side.inCorbeille) {
            Text(
                text = stringResource(Res.string.drive_conflict_in_trash),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
            )
        }
        if (isDeletedForGood) {
            Text(
                text = stringResource(Res.string.drive_conflict_deleted_on_drive),
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.padding(vertical = 4.dp),
            )
        } else if (lines.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornerShapeInSize))
                    .background(Notee.colors.insetBg)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                lines.forEach { line ->
                    Text(
                        text = line,
                        style = EditorStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
