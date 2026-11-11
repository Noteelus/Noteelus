package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncError
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.ui.theme.Notee
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drive_warning_conflict
import noteelus.composeapp.generated.resources.drive_warning_failed
import noteelus.composeapp.generated.resources.drive_warning_reconnect
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

// What is wrong with Drive and what settles it. Syncing, up to date, offline and not signed in
// are not problems: nothing shows for them
enum class DriveProblem(val tooltip: StringResource) {
    Conflict(Res.string.drive_warning_conflict), // a note changed on two devices: its dialog settles it
    SignIn(Res.string.drive_warning_reconnect), // Réglages, where Drive signs in again
    SyncFailed(Res.string.drive_warning_failed), // Réglages, where the reason is said
}

fun driveProblemOf(state: DriveSyncState, conflicts: List<DriveConflict>): DriveProblem? = when {
    // Those merged by hand are in the owner's hands already
    conflicts.any { !it.mergingByHand } -> DriveProblem.Conflict
    state is DriveSyncState.Error ->
        if (state.error == DriveSyncError.MustReconnect) DriveProblem.SignIn else DriveProblem.SyncFailed
    else -> null
}

// The warning icon of the window's top right, in the pin's family: line drawing, the pin's size
// and its pointer. Nothing is drawn without a problem
@Composable
fun DriveWarningIcon(
    problem: DriveProblem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
) {
    if (problem == null) return
    val label = stringResource(problem.tooltip)
    NoteeTooltip(labelResourceId = problem.tooltip) {
        Icon(
            imageVector = ActionbarIconPack.AlertTriangle,
            contentDescription = label,
            tint = Notee.colors.error,
            modifier = modifier.size(size)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onClick),
        )
    }
}

// The icon wired to Drive: a click opens the dialog of the conflicts waiting, else Réglages at the
// Drive section
@Composable
fun DriveWarning(modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val koin = currentKoinScope()
    val driveSync = koin.getOrNull<DriveSync>() ?: return
    val state by remember(driveSync) { driveSync.state }.collectAsState()
    val conflicts by remember(driveSync) { driveSync.conflicts }.collectAsState(emptyList())
    val queue = LocalDriveConflictQueue.current
    val noteeManager = koin.getOrNull<NoteeManager>()
    DriveWarningIcon(
        problem = driveProblemOf(state, conflicts),
        onClick = {
            val waiting = conflicts.filter { !it.mergingByHand }
            if (waiting.isNotEmpty()) waiting.forEach { queue.reopen(it.noteUuid) }
            else noteeManager?.requestSettingsAtDrive()
        },
        modifier = modifier,
        size = size,
    )
}
