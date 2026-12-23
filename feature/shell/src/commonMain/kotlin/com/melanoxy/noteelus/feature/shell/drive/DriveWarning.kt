package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncError
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drive_warning_conflict
import com.melanoxy.noteelus.core.resources.drive_warning_encrypted_twice
import com.melanoxy.noteelus.core.resources.drive_warning_failed
import com.melanoxy.noteelus.core.resources.drive_warning_offline
import com.melanoxy.noteelus.core.resources.drive_warning_reconnect
import com.melanoxy.noteelus.core.resources.drive_warning_taken_out
import org.jetbrains.compose.resources.StringResource
import org.koin.compose.currentKoinScope

// What is wrong with Drive and what settles it. Syncing, up to date and not signed in are not
// problems: nothing shows for them
enum class DriveProblem(val tooltip: StringResource) {
    Conflict(Res.string.drive_warning_conflict), // a note changed on two devices: its dialog settles it
    SignIn(Res.string.drive_warning_reconnect), // Réglages, where Drive signs in again
    SyncFailed(Res.string.drive_warning_failed), // Réglages, where the reason is said
    Offline(Res.string.drive_warning_offline), // no network: Réglages shows the state and Synchroniser maintenant
    EncryptedTwice(Res.string.drive_warning_encrypted_twice), // Réglages, where the container is named
    // Notes taken out of an encrypted container on another device, waiting for its password here:
    // Réglages, where « Sortir aussi ici… » asks it
    TakenOutElsewhere(Res.string.drive_warning_taken_out),
}

// keptOut: the containers encrypted here that Drive holds under another device's key
// takenOut: the encrypted containers open here of which notes wait for the password (14 November)
fun driveProblemOf(state: DriveSyncState, conflicts: List<DriveConflict>, keptOut: List<String> = emptyList(), takenOut: Int = 0): DriveProblem? = when {
    // Those merged by hand are in the owner's hands already
    conflicts.any { !it.mergingByHand } -> DriveProblem.Conflict
    state is DriveSyncState.Error ->
        if (state.error == DriveSyncError.MustReconnect) DriveProblem.SignIn else DriveProblem.SyncFailed
    // Nothing else tells the owner that what he writes in it here goes to no other device
    keptOut.isNotEmpty() -> DriveProblem.EncryptedTwice
    takenOut > 0 -> DriveProblem.TakenOutElsewhere
    state is DriveSyncState.Offline -> DriveProblem.Offline
    else -> null
}

// The warning icon of the window's top right, in the pin's family: line drawing, the pin's size,
// the bars' icon button around it. Nothing is drawn without a problem
@Composable
fun DriveWarningIcon(
    problem: DriveProblem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    buttonSize: Dp = size + 8.dp,
) {
    if (problem == null) return
    NoteeIconButton(
        icon = ActionbarIconPack.AlertTriangle,
        onClick = onClick,
        modifier = modifier,
        tooltip = problem.tooltip,
        size = buttonSize,
        iconSize = size,
        tint = Notee.colors.error,
    )
}

// The icon wired to Drive: a click opens the dialog of the conflicts waiting, else Réglages at the
// Drive section
@Composable
fun DriveWarning(modifier: Modifier = Modifier, size: Dp = 16.dp, buttonSize: Dp = size + 8.dp) {
    val koin = currentKoinScope()
    val driveSync = koin.getOrNull<DriveSync>() ?: return
    val state by remember(driveSync) { driveSync.state }.collectAsState()
    val conflicts by remember(driveSync) { driveSync.conflicts }.collectAsState(emptyList())
    val keptOut by remember(driveSync) { driveSync.keptOutOfDrive }.collectAsState()
    val takenOut by remember(driveSync) { driveSync.takenOutElsewhere }.collectAsState()
    val queue = LocalDriveConflictQueue.current
    val noteeManager = koin.getOrNull<NoteeManager>()
    DriveWarningIcon(
        problem = driveProblemOf(state, conflicts, keptOut, takenOut.size),
        onClick = {
            val waiting = conflicts.filter { !it.mergingByHand }
            if (waiting.isNotEmpty()) queue.reopenAll(waiting.map { it.noteUuid })
            else noteeManager?.requestSettingsAtDrive()
        },
        modifier = modifier,
        size = size,
        buttonSize = buttonSize,
    )
}
