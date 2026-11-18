package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drive_exit_quit_now
import noteelus.composeapp.generated.resources.drive_exit_sync_message
import noteelus.composeapp.generated.resources.drive_exit_sync_title
import org.jetbrains.compose.resources.stringResource

// Shown when closing the window waits on Google Drive to finish sending recent edits
@Composable
fun DriveExitSyncDialog(
    onQuitNow: () -> Unit,
) {
    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.drive_exit_sync_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = null,
        onDismissRequest = onQuitNow,
        confirmTextResourceId = Res.string.drive_exit_quit_now,
        onConfirmation = onQuitNow,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val track = Notee.colors.accent.copy(alpha = 0.2f)
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    color = Notee.colors.accent,
                    trackColor = track,
                    gapSize = 0.dp,
                )
                Text(
                    text = stringResource(Res.string.drive_exit_sync_message),
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}
