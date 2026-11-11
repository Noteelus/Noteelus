package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.LOCK_AWAY_MINUTES
import com.melanoxy.noteelus.data.lock.PasswordCheck
import com.melanoxy.noteelus.ui.components.items.lock.LockPasswordDialog
import com.melanoxy.noteelus.ui.components.items.lock.lockCheckMessage
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lock_change_title
import noteelus.composeapp.generated.resources.lock_confirm_password
import noteelus.composeapp.generated.resources.lock_current_password
import noteelus.composeapp.generated.resources.lock_new_password
import noteelus.composeapp.generated.resources.lock_remove_text
import noteelus.composeapp.generated.resources.lock_remove_title
import noteelus.composeapp.generated.resources.lock_settings_at_launch
import noteelus.composeapp.generated.resources.lock_settings_away
import noteelus.composeapp.generated.resources.lock_settings_away_hour
import noteelus.composeapp.generated.resources.lock_settings_away_minutes
import noteelus.composeapp.generated.resources.lock_settings_away_never
import noteelus.composeapp.generated.resources.lock_settings_change
import noteelus.composeapp.generated.resources.lock_settings_no_password
import noteelus.composeapp.generated.resources.lock_settings_password
import noteelus.composeapp.generated.resources.lock_settings_privacy
import noteelus.composeapp.generated.resources.lock_settings_remove
import noteelus.composeapp.generated.resources.lock_settings_set
import noteelus.composeapp.generated.resources.lock_settings_unavailable
import noteelus.composeapp.generated.resources.settings_section_lock
import org.jetbrains.compose.resources.stringResource

// Réglages > Verrouillage: the password, set, changed or removed, the current one asked first;
// lock at launch, lock after a time away; and the line that says what the lock does not do
@Composable
fun LockSection(appLock: AppLock) {
    val state by appLock.state.collectAsState()
    var isChanging by remember { mutableStateOf(false) }
    var isRemoving by remember { mutableStateOf(false) }

    SettingsSectionHeader(stringResource(Res.string.settings_section_lock))
    when {
        !appLock.canLock -> SettingsCard({ SettingsRow(label = stringResource(Res.string.lock_settings_unavailable)) })
        !state.hasPassword -> SettingsCard({
            SettingsRow(
                label = stringResource(Res.string.lock_settings_password),
                description = stringResource(Res.string.lock_settings_no_password),
                trailing = { SettingsAction(stringResource(Res.string.lock_settings_set), onClick = appLock::askForPassword) },
            )
        })
        else -> SettingsCard(
            {
                SettingsRow(
                    label = stringResource(Res.string.lock_settings_password),
                    trailing = { SettingsAction(stringResource(Res.string.lock_settings_change), onClick = { isChanging = true }) },
                )
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.lock_settings_at_launch),
                    checked = state.lockAtLaunch,
                    onCheckedChange = appLock::setLockAtLaunch,
                )
            },
            {
                SettingsRow(label = stringResource(Res.string.lock_settings_away), below = {
                    SettingsSegmented(
                        options = LOCK_AWAY_MINUTES.map { minutes ->
                            when (minutes) {
                                0 -> stringResource(Res.string.lock_settings_away_never)
                                60 -> stringResource(Res.string.lock_settings_away_hour)
                                else -> stringResource(Res.string.lock_settings_away_minutes, minutes.toString())
                            }
                        },
                        selectedIndex = LOCK_AWAY_MINUTES.indexOf(state.awayMinutes),
                        onSelect = { index -> appLock.setAwayMinutes(LOCK_AWAY_MINUTES[index]) },
                    )
                })
            },
            {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SettingsAction(
                        text = stringResource(Res.string.lock_settings_remove),
                        color = MaterialTheme.colorScheme.error,
                        onClick = { isRemoving = true },
                    )
                }
            },
        )
    }
    // A privacy lock only: said once, under the card
    Text(
        text = stringResource(Res.string.lock_settings_privacy),
        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp),
    )

    if (isChanging) {
        LockPasswordDialog(
            title = Res.string.lock_change_title,
            text = null,
            labels = listOf(Res.string.lock_current_password, Res.string.lock_new_password, Res.string.lock_confirm_password),
            confirmText = Res.string.lock_change_title,
            lastTwoMustMatch = true,
            onDismiss = { isChanging = false },
            onConfirm = { values ->
                val result = appLock.changePassword(current = values[0], new = values[1])
                if (result == PasswordCheck.Right) isChanging = false
                lockCheckMessage(result, appLock)
            },
        )
    }
    if (isRemoving) {
        LockPasswordDialog(
            title = Res.string.lock_remove_title,
            text = Res.string.lock_remove_text,
            labels = listOf(Res.string.lock_current_password),
            confirmText = Res.string.lock_remove_title,
            lastTwoMustMatch = false,
            onDismiss = { isRemoving = false },
            onConfirm = { values ->
                val result = appLock.removeLock(values[0])
                if (result == PasswordCheck.Right) isRemoving = false
                lockCheckMessage(result, appLock)
            },
        )
    }
}
