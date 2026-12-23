package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAction
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSegmented
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.data.notes.vault.CONTAINER_LOCK_MINUTES
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.resources.settings_containers
import com.melanoxy.noteelus.core.resources.settings_containers_after
import com.melanoxy.noteelus.core.resources.settings_containers_at_close
import com.melanoxy.noteelus.core.resources.settings_containers_note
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
import com.melanoxy.noteelus.data.notes.lock.SystemAnswer
import com.melanoxy.noteelus.ui.components.items.lock.methodName
import com.melanoxy.noteelus.ui.components.items.lock.reason
import com.melanoxy.noteelus.ui.components.items.lock.switchLabel
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.lock_remove_system_text
import com.melanoxy.noteelus.core.resources.lock_settings_add_password
import com.melanoxy.noteelus.core.resources.lock_settings_method
import com.melanoxy.noteelus.core.resources.lock_settings_no_lock_system
import com.melanoxy.noteelus.core.resources.lock_settings_system_only
import com.melanoxy.noteelus.core.resources.lock_system_not_verified
import com.melanoxy.noteelus.core.resources.lock_system_switch_text
import com.melanoxy.noteelus.core.common.getString
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.LOCK_AWAY_MINUTES
import com.melanoxy.noteelus.data.notes.lock.LockSettingsDialog
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.ui.components.items.lock.LockPasswordDialog
import com.melanoxy.noteelus.ui.components.items.lock.SystemOrDivider
import com.melanoxy.noteelus.ui.components.items.lock.SystemUnlockActionButton
import com.melanoxy.noteelus.ui.components.items.lock.lockCheckMessage
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.lock_change_title
import com.melanoxy.noteelus.core.resources.lock_change_button
import com.melanoxy.noteelus.core.resources.lock_remove_button
import com.melanoxy.noteelus.core.resources.lock_confirm_password
import com.melanoxy.noteelus.core.resources.lock_current_password
import com.melanoxy.noteelus.core.resources.lock_new_password
import com.melanoxy.noteelus.core.resources.lock_remove_text
import com.melanoxy.noteelus.core.resources.lock_remove_title
import com.melanoxy.noteelus.core.resources.lock_settings_at_launch
import com.melanoxy.noteelus.core.resources.lock_settings_away
import com.melanoxy.noteelus.core.resources.lock_settings_away_minutes
import com.melanoxy.noteelus.core.resources.lock_settings_away_never
import com.melanoxy.noteelus.core.resources.lock_settings_change
import com.melanoxy.noteelus.core.resources.lock_settings_lock_now
import com.melanoxy.noteelus.core.resources.lock_settings_no_password
import com.melanoxy.noteelus.core.resources.lock_settings_password
import com.melanoxy.noteelus.core.resources.lock_settings_privacy
import com.melanoxy.noteelus.core.resources.lock_settings_remove
import com.melanoxy.noteelus.core.resources.lock_settings_set
import com.melanoxy.noteelus.core.resources.lock_settings_unavailable
import com.melanoxy.noteelus.core.resources.settings_section_lock
import org.jetbrains.compose.resources.stringResource

// Réglages > Verrouillage: the password, set, changed or removed, the current one asked first;
// lock at launch, lock after a time away; and the line that says what the lock does not do
@Composable
fun LockSection(appLock: AppLock, showHeader: Boolean = true) {
    val state by appLock.state.collectAsState()

    // The system's prompt: offered at setup and, when a password exists, as an optional toggle
    val availableSystemKind = remember(appLock) { appLock.availableSystemKind() }
    val systemKind = remember(state.isEnabled, state.hasPassword) { appLock.systemKind() }
    val systemReason = systemKind?.let { stringResource(it.reason) }
    val scope = rememberCoroutineScope()
    var isProving by remember { mutableStateOf(false) }
    var notVerified by remember { mutableStateOf(false) }
    val systemRow: (@Composable () -> Unit)? = systemKind?.takeIf { state.hasPassword }?.let { kind ->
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

    if (showHeader) SettingsSectionHeader(stringResource(Res.string.settings_section_lock))
    when {
        !appLock.canLock -> SettingsCard({ SettingsRow(label = stringResource(Res.string.lock_settings_unavailable)) })
        !state.isEnabled -> SettingsCard({
            SettingsRow(
                label = stringResource(Res.string.lock_settings_password),
                description = if (availableSystemKind != null) {
                    stringResource(Res.string.lock_settings_no_lock_system, stringResource(availableSystemKind.methodName))
                } else {
                    stringResource(Res.string.lock_settings_no_password)
                },
                trailing = { SettingsAction(stringResource(Res.string.lock_settings_set), onClick = appLock::askForPassword) },
            )
        })
        else -> SettingsCard(
            {
                if (state.hasPassword) {
                    SettingsRow(
                        label = stringResource(Res.string.lock_settings_password),
                        trailing = { SettingsAction(stringResource(Res.string.lock_settings_change), onClick = { appLock.openSettingsDialog(LockSettingsDialog.Change) }) },
                    )
                } else {
                    SettingsRow(
                        label = stringResource(Res.string.lock_settings_method),
                        description = systemKind?.let {
                            stringResource(Res.string.lock_settings_system_only, stringResource(it.methodName))
                        },
                        trailingGoesUnderWhenNarrow = true,
                        trailing = { SettingsAction(stringResource(Res.string.lock_settings_add_password), onClick = appLock::askForPassword) },
                    )
                }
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
fun ContainersLockCard(vault: ContainerVault, withHeader: Boolean = false, topSpacing: Boolean = true) {
    var minutes by remember(vault) { mutableStateOf(vault.lockAfterMinutes) }
    if (withHeader) SettingsSectionHeader(stringResource(Res.string.settings_section_lock))
    if (topSpacing) Spacer(Modifier.height(10.dp))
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
        val state by appLock.state.collectAsState()
        if (!state.hasPassword) {
            val systemKind = remember(appLock) { appLock.systemKind() }
            val systemReason = systemKind?.let { stringResource(it.reason) }
            val scope = rememberCoroutineScope()
            var isVerifying by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<String?>(null) }
            NoteeDialogBox(
                topCenterImageVector = ActionbarIconPack.Lock,
                dialogTitleResourceId = Res.string.lock_remove_title,
                dialogTextResourceId = Res.string.lock_remove_system_text,
                dialogTextArgument = null,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                onDismissRequest = close,
                confirmTextResourceId = Res.string.lock_remove_button,
                isConfirmDestructive = true,
                isConfirmEnabled = !isVerifying && systemReason != null,
                onConfirmation = {
                    val reason = systemReason ?: return@NoteeDialogBox
                    if (isVerifying) return@NoteeDialogBox
                    isVerifying = true
                    error = null
                    scope.launch {
                        val answer = try {
                            appLock.removeLockWithSystem(reason)
                        } finally {
                            isVerifying = false
                        }
                        if (answer == SystemAnswer.Verified) close()
                        else error = getString(Res.string.lock_system_not_verified)
                    }
                },
                additionalButtonTextResourceId = null,
                onAdditionalButtonClicked = {},
                additionalContent = error?.let { msg ->
                    {
                        Text(
                            text = msg,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.error),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
            )
            return
        }
        val systemKind = remember(appLock, state.systemUnlock) { if (state.systemUnlock) appLock.systemKind() else null }
        val systemReason = systemKind?.let { stringResource(it.reason) }
        val scope = rememberCoroutineScope()
        var isVerifying by remember { mutableStateOf(false) }
        var systemError by remember { mutableStateOf<String?>(null) }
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
            headerContent = if (systemKind != null && systemReason != null) {
                {
                    SystemUnlockActionButton(
                        kind = systemKind,
                        isPrimary = false,
                        isBusy = isVerifying,
                        onClick = {
                            if (isVerifying) return@SystemUnlockActionButton
                            isVerifying = true
                            systemError = null
                            scope.launch {
                                val answer = try {
                                    appLock.removeLockWithSystem(systemReason)
                                } finally {
                                    isVerifying = false
                                }
                                if (answer == SystemAnswer.Verified) close()
                                else systemError = getString(Res.string.lock_system_not_verified)
                            }
                        },
                    )
                    systemError?.let { msg ->
                        Text(
                            text = msg,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.error),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    SystemOrDivider()
                }
            } else null,
        )
    }
}
