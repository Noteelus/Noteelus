package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveQuota
import com.melanoxy.noteelus.data.drive.DriveSyncError
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.drive.TakenOutElsewhere
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.sizeText
import noteelus.composeapp.generated.resources.drive_merge_button
import noteelus.composeapp.generated.resources.drive_quota_with_limit
import noteelus.composeapp.generated.resources.drive_quota_without_limit
import noteelus.composeapp.generated.resources.drive_taken_out_button
import noteelus.composeapp.generated.resources.drive_taken_out_description
import noteelus.composeapp.generated.resources.drive_taken_out_title
import noteelus.composeapp.generated.resources.drive_unsealed_button
import noteelus.composeapp.generated.resources.drive_unsealed_description
import noteelus.composeapp.generated.resources.drive_unsealed_title
import org.jetbrains.compose.resources.pluralStringResource
import com.melanoxy.noteelus.data.services.localOffsetAt
import com.melanoxy.noteelus.ui.theme.Notee
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.drive_conflict_changed_both
import noteelus.composeapp.generated.resources.drive_conflict_choose
import noteelus.composeapp.generated.resources.drive_conflict_choose_for_all
import noteelus.composeapp.generated.resources.drive_conflict_merging_by_hand
import noteelus.composeapp.generated.resources.drive_conflicts_count
import noteelus.composeapp.generated.resources.drive_encrypted_twice_description
import noteelus.composeapp.generated.resources.drive_encrypted_twice_title
import noteelus.composeapp.generated.resources.drive_error_drive
import noteelus.composeapp.generated.resources.drive_error_must_reconnect
import noteelus.composeapp.generated.resources.drive_error_rate_limited
import noteelus.composeapp.generated.resources.drive_error_unexpected
import noteelus.composeapp.generated.resources.drive_not_set_up
import noteelus.composeapp.generated.resources.drive_open_folder
import noteelus.composeapp.generated.resources.drive_reconnect
import noteelus.composeapp.generated.resources.drive_sign_in
import noteelus.composeapp.generated.resources.drive_sign_out
import noteelus.composeapp.generated.resources.drive_sign_out_confirm_message
import noteelus.composeapp.generated.resources.drive_sign_out_confirm_title
import noteelus.composeapp.generated.resources.drive_signed_out_description
import noteelus.composeapp.generated.resources.drive_state_off
import noteelus.composeapp.generated.resources.drive_state_offline
import noteelus.composeapp.generated.resources.drive_state_synced
import noteelus.composeapp.generated.resources.drive_state_syncing
import noteelus.composeapp.generated.resources.drive_sync_now
import noteelus.composeapp.generated.resources.drive_title
import noteelus.composeapp.generated.resources.drive_untitled
import org.jetbrains.compose.resources.stringResource
import com.melanoxy.noteelus.ui.components.fileTree.explorerDateLabel
import kotlin.time.Instant

// Formats an instant in the language's own way, as the explorer's dates are: « 12 nov. 08:36 »
// or « Nov 12, 08:36 », not an ISO date. Also what the Corbeille shows.
internal fun formatDriveDateTime(instant: Instant): String {
    return try {
        explorerDateLabel(instant)
    } catch (_: Throwable) {
        instant.toString()
    }
}

@Composable
internal fun driveQuotaText(quota: DriveQuota): String {
    val used = sizeText(quota.usageBytes)
    val noteelus = sizeText(quota.noteelusBytes)
    return if (quota.limitBytes != null) {
        stringResource(Res.string.drive_quota_with_limit, used, sizeText(quota.limitBytes), noteelus)
    } else {
        stringResource(Res.string.drive_quota_without_limit, used, noteelus)
    }
}

// State text shown under the user's email when signed in.
@Composable
internal fun driveStateText(state: DriveSyncState, quota: DriveQuota? = null): String = when (state) {
    is DriveSyncState.Syncing -> stringResource(Res.string.drive_state_syncing)
    is DriveSyncState.Synced -> {
        val synced = stringResource(Res.string.drive_state_synced, formatDriveDateTime(state.at))
        if (quota == null) synced else "$synced\n${driveQuotaText(quota)}"
    }
    is DriveSyncState.Offline -> stringResource(Res.string.drive_state_offline)
    is DriveSyncState.Off -> stringResource(Res.string.drive_state_off)
    is DriveSyncState.Error -> when (state.error) {
        DriveSyncError.MustReconnect -> stringResource(Res.string.drive_error_must_reconnect)
        DriveSyncError.RateLimited -> stringResource(Res.string.drive_error_rate_limited)
        DriveSyncError.Drive -> stringResource(Res.string.drive_error_drive)
        DriveSyncError.Unexpected -> stringResource(Res.string.drive_error_unexpected)
    }
}

// Sign out row with confirmation dialog.
@Composable
private fun SignOutRow(onSignOut: () -> Unit) {
    var showConfirmDialog by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsAction(
            text = stringResource(Res.string.drive_sign_out),
            color = MaterialTheme.colorScheme.error,
            onClick = { showConfirmDialog = true },
        )
    }
    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text(stringResource(Res.string.drive_sign_out_confirm_title)) },
            text = { Text(stringResource(Res.string.drive_sign_out_confirm_message), color = Notee.colors.text) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(Res.string.drive_sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(stringResource(Res.string.dialog_box_dismiss_button))
                }
            },
        )
    }
}

// Builds the rows of the Google Drive settings section.
fun driveSettingsRows(
    account: DriveAccount,
    state: DriveSyncState,
    conflicts: List<DriveConflict>,
    onSignIn: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onOpenConflict: (DriveConflict) -> Unit,
    // The « Noteelus » folder's id once Drive has it; the row opens it in the browser or the Drive app
    folderId: String? = null,
    onOpenFolder: (String) -> Unit = {},
    // The encrypted containers this device keeps out of Drive: another device encrypted them first
    keptOutOfDrive: List<String> = emptyList(),
    // Its « Fusionner… », by the container's name: the merge under the first device's key
    onMerge: ((String) -> Unit)? = null,
    // The encrypted containers open here of which another device took notes out: they wait for the
    // password here (the owner's decision of 14 November), and « Sortir aussi ici… » asks it
    takenOutElsewhere: List<TakenOutElsewhere> = emptyList(),
    onFollowOut: (TakenOutElsewhere) -> Unit = {},
    onOpenAllConflicts: ((List<DriveConflict>) -> Unit)? = null,
    quota: DriveQuota? = null,
): Array<(@Composable () -> Unit)?> {
    val rows = mutableListOf<(@Composable () -> Unit)?>()

    when (account) {
        is DriveAccount.NotSetUp -> {
            rows.add {
                SettingsRow(label = stringResource(Res.string.drive_not_set_up))
            }
        }
        is DriveAccount.SignedOut -> {
            rows.add {
                SettingsRow(
                    label = stringResource(Res.string.drive_title),
                    description = stringResource(Res.string.drive_signed_out_description),
                    trailingGoesUnderWhenNarrow = true,
                    trailing = {
                        SettingsAction(
                            text = stringResource(Res.string.drive_sign_in),
                            onClick = onSignIn,
                        )
                    },
                )
            }
        }
        is DriveAccount.SignedIn -> {
            // Drive can refuse the sign-in while the account still reads signed in: Reconnecter then
            val mustReconnect = state == DriveSyncState.Error(DriveSyncError.MustReconnect)
            rows.add {
                SettingsRow(
                    label = account.email,
                    description = driveStateText(state, quota),
                    trailing = if (!mustReconnect) null else {
                        { SettingsAction(text = stringResource(Res.string.drive_reconnect), onClick = onSignIn) }
                    },
                )
            }
            // Two encryptions of one container: said here, by its name, until the owner settles it
            keptOutOfDrive.forEach { name ->
                rows.add {
                    SettingsRow(
                        label = stringResource(Res.string.drive_encrypted_twice_title, name),
                        description = stringResource(Res.string.drive_encrypted_twice_description),
                        labelColor = Notee.colors.error,
                        trailingGoesUnderWhenNarrow = true,
                        trailing = onMerge?.let { merge -> { SettingsAction(text = stringResource(Res.string.drive_merge_button), onClick = { merge(name) }) } },
                    )
                }
            }
            // Taken out elsewhere: said by the container's name, with the question that follows it here
            takenOutElsewhere.forEach { taken ->
                rows.add {
                    SettingsRow(
                        label = if (taken.isWhole) stringResource(Res.string.drive_unsealed_title, taken.container.name)
                            else pluralStringResource(Res.plurals.drive_taken_out_title, taken.notes, taken.notes, taken.container.name),
                        description = if (taken.isWhole) stringResource(Res.string.drive_unsealed_description)
                            else stringResource(Res.string.drive_taken_out_description, taken.container.name),
                        labelColor = Notee.colors.error,
                        trailingGoesUnderWhenNarrow = true,
                        trailing = {
                            SettingsAction(
                                text = stringResource(if (taken.isWhole) Res.string.drive_unsealed_button else Res.string.drive_taken_out_button),
                                onClick = { onFollowOut(taken) },
                            )
                        },
                    )
                }
            }
            if (state !is DriveSyncState.Syncing) {
                rows.add {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingsAction(
                            text = stringResource(Res.string.drive_sync_now),
                            onClick = onSyncNow,
                        )
                    }
                }
            }
            if (folderId != null) {
                rows.add {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingsAction(
                            text = stringResource(Res.string.drive_open_folder),
                            onClick = { onOpenFolder(folderId) },
                        )
                    }
                }
            }
            rows.add {
                SignOutRow(onSignOut)
            }
        }
        is DriveAccount.MustReconnect -> {
            rows.add {
                SettingsRow(
                    label = account.email,
                    description = stringResource(Res.string.drive_error_must_reconnect),
                    trailingGoesUnderWhenNarrow = true,
                    trailing = {
                        SettingsAction(
                            text = stringResource(Res.string.drive_reconnect),
                            onClick = onSignIn,
                        )
                    },
                )
            }
            rows.add {
                SignOutRow(onSignOut)
            }
        }
    }

    if (account !is DriveAccount.NotSetUp) {
        val nonMerging = conflicts.filter { !it.mergingByHand }
        val merging = conflicts.filter { it.mergingByHand }
        if (nonMerging.size > 1 && onOpenAllConflicts != null) {
            rows.add {
                SettingsRow(
                    label = pluralStringResource(Res.plurals.drive_conflicts_count, nonMerging.size, nonMerging.size),
                    trailingGoesUnderWhenNarrow = true,
                    trailing = {
                        SettingsAction(
                            text = stringResource(Res.string.drive_conflict_choose_for_all),
                            onClick = { onOpenAllConflicts(nonMerging) },
                        )
                    },
                )
            }
        }
        for (conflict in (nonMerging + merging)) {
            rows.add {
                val title = conflict.thisDevice.title.ifBlank { stringResource(Res.string.drive_untitled) }
                val description = if (conflict.mergingByHand) {
                    stringResource(Res.string.drive_conflict_merging_by_hand)
                } else {
                    stringResource(Res.string.drive_conflict_changed_both)
                }
                SettingsRow(
                    label = title,
                    description = description,
                    trailing = if (conflict.mergingByHand) null else {
                        {
                            SettingsAction(
                                text = stringResource(Res.string.drive_conflict_choose),
                                onClick = { onOpenConflict(conflict) },
                            )
                        }
                    },
                )
            }
        }
    }

    return rows.toTypedArray()
}
