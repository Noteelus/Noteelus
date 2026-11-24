package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import com.melanoxy.noteelus.data.vault.CONTAINER_LOCK_MINUTES
import com.melanoxy.noteelus.data.vault.ContainerVault
import noteelus.composeapp.generated.resources.settings_containers
import noteelus.composeapp.generated.resources.settings_containers_after
import noteelus.composeapp.generated.resources.settings_containers_at_close
import noteelus.composeapp.generated.resources.settings_containers_note
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.ui.components.items.lock.reason
import com.melanoxy.noteelus.ui.components.items.lock.switchLabel
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.lock_system_not_verified
import noteelus.composeapp.generated.resources.lock_system_switch_text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.LOCK_AWAY_MINUTES
import com.melanoxy.noteelus.data.lock.LockSettingsDialog
import com.melanoxy.noteelus.data.lock.PasswordCheck
import com.melanoxy.noteelus.ui.components.items.lock.LockPasswordDialog
import com.melanoxy.noteelus.ui.components.items.lock.lockCheckMessage
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lock_change_title
import noteelus.composeapp.generated.resources.lock_change_button
import noteelus.composeapp.generated.resources.lock_remove_button
import noteelus.composeapp.generated.resources.lock_confirm_password
import noteelus.composeapp.generated.resources.lock_current_password
import noteelus.composeapp.generated.resources.lock_new_password
import noteelus.composeapp.generated.resources.lock_remove_text
import noteelus.composeapp.generated.resources.lock_remove_title
import noteelus.composeapp.generated.resources.lock_settings_at_launch
import noteelus.composeapp.generated.resources.lock_settings_away
import noteelus.composeapp.generated.resources.lock_settings_away_minutes
import noteelus.composeapp.generated.resources.lock_settings_away_never
import noteelus.composeapp.generated.resources.lock_settings_change
import noteelus.composeapp.generated.resources.lock_settings_lock_now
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

    // The system's prompt: offered only where the device can verify, and only once a password
    // exists. Turning it on asks the system once, to prove it works here
    val systemKind = remember(state.hasPassword) { appLock.systemKind() }
    val systemReason = systemKind?.let { stringResource(it.reason) }
    val scope = rememberCoroutineScope()
    var isProving by remember { mutableStateOf(false) }
    var notVerified by remember { mutableStateOf(false) }
    val systemRow: (@Composable () -> Unit)? = systemKind?.let { kind ->
        @Composable {
            SettingsSwitchRow(
                label = stringResource(kind.switchLabel),
                description = stringResource(if (notVerified) Res.string.lock_system_not_verified else Res.string.lock_system_switch_text),
                checked = state.systemUnlock,
                onCheckedChange = { on ->
                    val reason = systemReason
                    if (!isProving && reason != null) {
                        isProving = true
                        scope.launch {
                            try {
                                val answer = appLock.setSystemUnlock(on, reason)
                                notVerified = on && answer != SystemAnswer.Verified
                            } finally {
                                isProving = false
                            }
                        }
                    }
                },
            )
        }
    }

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
                    trailing = { SettingsAction(stringResource(Res.string.lock_settings_change), onClick = { appLock.openSettingsDialog(LockSettingsDialog.Change) }) },
                )
            },
            {
                // In full screen the Mac hides its title band, and the padlock with it: this one stays
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SettingsAction(text = stringResource(Res.string.lock_settings_lock_now), onClick = appLock::lock)
                }
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.lock_settings_at_launch),
                    checked = state.lockAtLaunch,
                    onCheckedChange = appLock::setLockAtLaunch,
                )
            },
            systemRow,
            {
                SettingsRow(label = stringResource(Res.string.lock_settings_away), below = {
                    SettingsSegmented(
                        options = LOCK_AWAY_MINUTES.map { minutes ->
                            when (minutes) {
                                0 -> stringResource(Res.string.lock_settings_away_never)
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
                        onClick = { appLock.openSettingsDialog(LockSettingsDialog.Remove) },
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
}

// Réglages > Verrouillage, the encrypted containers: after how long away they lock, and the line
// that says they lock with the app too (§7). Its own card under the app lock's, whatever the app
// lock is; with its section's header where the app lock has none
@Composable
fun ContainersLockCard(vault: ContainerVault, withHeader: Boolean = false) {
    var minutes by remember(vault) { mutableStateOf(vault.lockAfterMinutes) }
    if (withHeader) SettingsSectionHeader(stringResource(Res.string.settings_section_lock))
    Spacer(Modifier.height(10.dp))
    SettingsCard({
        SettingsRow(
            label = stringResource(Res.string.settings_containers),
            description = stringResource(Res.string.settings_containers_after),
            below = {
                SettingsSegmented(
                    options = CONTAINER_LOCK_MINUTES.map { option ->
                        if (option == 0) stringResource(Res.string.settings_containers_at_close)
                        else stringResource(Res.string.lock_settings_away_minutes, option.toString())
                    },
                    selectedIndex = CONTAINER_LOCK_MINUTES.indexOf(minutes),
                    weights = CONTAINER_LOCK_MINUTES.map { if (it == 0) 1.9f else 1f },
                    onSelect = { index ->
                        vault.lockAfterMinutes = CONTAINER_LOCK_MINUTES[index]
                        minutes = vault.lockAfterMinutes
                    },
                )
            },
        )
    })
    Text(
        text = stringResource(Res.string.settings_containers_note),
        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp),
    )
}

// The dialogs of Verrouillage, which App shows: in Réglages' scrolling list a dialog would have no
// room to measure. Each asks for the current password first
@Composable
fun LockSettingsDialogHost(appLock: AppLock, dialog: LockSettingsDialog) {
    val close = { appLock.openSettingsDialog(null) }
    if (dialog == LockSettingsDialog.Change) {
        LockPasswordDialog(
            title = Res.string.lock_change_title,
            text = null,
            labels = listOf(Res.string.lock_current_password, Res.string.lock_new_password, Res.string.lock_confirm_password),
            confirmText = Res.string.lock_change_button,
            lastTwoMustMatch = true,
            onDismiss = close,
            onConfirm = { values ->
                val result = appLock.changePassword(current = values[0], new = values[1])
                if (result == PasswordCheck.Right) close()
                lockCheckMessage(result, appLock)
            },
        )
    }
    if (dialog == LockSettingsDialog.Remove) {
        LockPasswordDialog(
            title = Res.string.lock_remove_title,
            text = Res.string.lock_remove_text,
            labels = listOf(Res.string.lock_current_password),
            confirmText = Res.string.lock_remove_button,
            lastTwoMustMatch = false,
            isConfirmDestructive = true,
            onDismiss = close,
            onConfirm = { values ->
                val result = appLock.removeLock(values[0])
                if (result == PasswordCheck.Right) close()
                lockCheckMessage(result, appLock)
            },
        )
    }
}
