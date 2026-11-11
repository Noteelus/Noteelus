package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drive_sync_sign_conflicts
import noteelus.composeapp.generated.resources.drive_sync_sign_failed
import noteelus.composeapp.generated.resources.drive_sync_sign_offline
import noteelus.composeapp.generated.resources.drive_sync_sign_synced
import noteelus.composeapp.generated.resources.drive_sync_sign_syncing
import org.jetbrains.compose.resources.stringResource

// A small pill showing the Drive sync status or conflicts in the explorer. While Drive is on it is
// always there, quiet when all is well, so the explorer under it never jumps when a sync starts
@Composable
fun DriveSyncSign(
    state: DriveSyncState,
    conflictCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = when {
        conflictCount > 0 -> stringResource(Res.string.drive_sync_sign_conflicts, conflictCount)
        state is DriveSyncState.Error -> stringResource(Res.string.drive_sync_sign_failed)
        state is DriveSyncState.Syncing -> stringResource(Res.string.drive_sync_sign_syncing)
        state is DriveSyncState.Synced -> stringResource(Res.string.drive_sync_sign_synced)
        state is DriveSyncState.Offline -> stringResource(Res.string.drive_sync_sign_offline)
        else -> return
    }

    val shape = RoundedCornerShape(CornerShapeInSize)
    val textColor = if (conflictCount > 0 || state is DriveSyncState.Error) {
        Notee.colors.error
    } else {
        Notee.colors.textMuted
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Notee.colors.insetBg)
            .border(0.5.dp, Notee.colors.border, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = textColor,
            ),
        )
    }
}
