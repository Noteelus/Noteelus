package com.melanoxy.noteelus.ui.components.items.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.cipher.RecoveryKey
import com.melanoxy.noteelus.data.cipher.RecoveryKeyReading
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.lock.AppLockState
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import com.melanoxy.noteelus.data.vault.SystemExitAnswer
import com.melanoxy.noteelus.data.vault.SystemVaultAnswer
import com.melanoxy.noteelus.data.vault.VaultAnswer
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import com.melanoxy.noteelus.ui.components.items.NoteeDialogTextField
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import com.melanoxy.noteelus.ui.components.items.lock.SystemOrDivider
import com.melanoxy.noteelus.ui.components.items.lock.SystemUnlockActionButton
import com.melanoxy.noteelus.ui.components.items.lock.containerReason
import com.melanoxy.noteelus.ui.components.items.lock.methodName
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.ui.icons.KeychainIcons
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Fingerprint
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Key as KeyIcon
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LockOff
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LockOpen
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.change_password_current
import noteelus.composeapp.generated.resources.change_password_forgot
import noteelus.composeapp.generated.resources.change_password_new
import noteelus.composeapp.generated.resources.change_password_title
import noteelus.composeapp.generated.resources.container_system_no_password_hint
import noteelus.composeapp.generated.resources.container_system_other_devices_note
import noteelus.composeapp.generated.resources.container_system_other_method
import noteelus.composeapp.generated.resources.container_system_remember
import noteelus.composeapp.generated.resources.container_system_stale
import noteelus.composeapp.generated.resources.decrypting
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.encrypt_continue
import noteelus.composeapp.generated.resources.encrypt_delete_old_backups
import noteelus.composeapp.generated.resources.encrypt_old_backups
import noteelus.composeapp.generated.resources.encrypt_stop
import noteelus.composeapp.generated.resources.encrypt_syncing
import noteelus.composeapp.generated.resources.encrypt_text
import noteelus.composeapp.generated.resources.encrypt_title
import noteelus.composeapp.generated.resources.encrypting
import noteelus.composeapp.generated.resources.encrypting_files
import noteelus.composeapp.generated.resources.lock_change_button
import noteelus.composeapp.generated.resources.lock_confirm_password
import noteelus.composeapp.generated.resources.lock_password
import noteelus.composeapp.generated.resources.lock_passwords_differ
import noteelus.composeapp.generated.resources.lock_system_not_verified
import noteelus.composeapp.generated.resources.lock_system_or
import noteelus.composeapp.generated.resources.lock_wait
import noteelus.composeapp.generated.resources.lock_wrong_password
import noteelus.composeapp.generated.resources.recovery_copy
import noteelus.composeapp.generated.resources.recovery_enter_label
import noteelus.composeapp.generated.resources.recovery_enter_title
import noteelus.composeapp.generated.resources.recovery_group_wrong
import noteelus.composeapp.generated.resources.recovery_kept
import noteelus.composeapp.generated.resources.recovery_new_password
import noteelus.composeapp.generated.resources.recovery_print
import noteelus.composeapp.generated.resources.recovery_save
import noteelus.composeapp.generated.resources.recovery_text
import noteelus.composeapp.generated.resources.recovery_title
import noteelus.composeapp.generated.resources.recovery_wrong
import noteelus.composeapp.generated.resources.recovery_wrong_length
import noteelus.composeapp.generated.resources.container_try_again_in
import noteelus.composeapp.generated.resources.remove_encryption_button
import noteelus.composeapp.generated.resources.remove_encryption_damaged
import noteelus.composeapp.generated.resources.remove_encryption_text
import noteelus.composeapp.generated.resources.remove_encryption_title
import noteelus.composeapp.generated.resources.unlock_button
import noteelus.composeapp.generated.resources.unlock_checking
import noteelus.composeapp.generated.resources.unlock_damaged
import noteelus.composeapp.generated.resources.unlock_newer
import noteelus.composeapp.generated.resources.unlock_title
import noteelus.composeapp.generated.resources.unlock_unavailable
import noteelus.composeapp.generated.resources.unlock_use_recovery
import noteelus.composeapp.generated.resources.dialog_box_text_as_it_is
import noteelus.composeapp.generated.resources.exit_password
import noteelus.composeapp.generated.resources.merge_button
import noteelus.composeapp.generated.resources.merge_old_key_line
import noteelus.composeapp.generated.resources.merge_other_device_password
import noteelus.composeapp.generated.resources.merge_text
import noteelus.composeapp.generated.resources.merge_this_device_password
import noteelus.composeapp.generated.resources.merge_title
import noteelus.composeapp.generated.resources.merge_understood
import noteelus.composeapp.generated.resources.merging
import noteelus.composeapp.generated.resources.recover_files_action
import noteelus.composeapp.generated.resources.recover_files_damaged_count
import noteelus.composeapp.generated.resources.recover_files_intro
import noteelus.composeapp.generated.resources.recover_files_key_json_label
import noteelus.composeapp.generated.resources.recover_files_keys_found
import noteelus.composeapp.generated.resources.recover_files_no_keys_found
import noteelus.composeapp.generated.resources.recover_files_none_damaged
import noteelus.composeapp.generated.resources.recover_files_nothing_recovered
import noteelus.composeapp.generated.resources.recover_files_partial
import noteelus.composeapp.generated.resources.recover_files_password_label
import noteelus.composeapp.generated.resources.recover_files_recovery_label
import noteelus.composeapp.generated.resources.recover_files_stage_downloading
import noteelus.composeapp.generated.resources.recover_files_stage_downloading_count
import noteelus.composeapp.generated.resources.recover_files_stage_drive
import noteelus.composeapp.generated.resources.recover_files_stage_drive_count
import noteelus.composeapp.generated.resources.recover_files_stage_keys
import noteelus.composeapp.generated.resources.recover_files_stage_local
import noteelus.composeapp.generated.resources.recover_files_stage_local_count
import noteelus.composeapp.generated.resources.recover_files_stage_recovering
import noteelus.composeapp.generated.resources.recover_files_stage_recovering_count
import noteelus.composeapp.generated.resources.recover_files_title
import noteelus.composeapp.generated.resources.recover_files_working
import noteelus.composeapp.generated.resources.recover_files_wrong_credentials
import com.melanoxy.noteelus.data.vault.MergeAnswer
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// A password is at least this long, in characters as a person counts them
const val CONTAINER_PASSWORD_MIN = 8

// Characters as a person counts them: an emoji made of two chars is one
fun characterCount(text: String): Int = text.length - text.count { it.isLowSurrogate() }

// The dialogs of the encrypted containers, which App shows over everything but the lock: the
// explorer's menus, the Corbeille's lines and a link's chip ask for them through ContainerDialogs
// Composed once, beside the app lock's dialogs, with arguments that do not change: App composing
// again for the lock does not compose it again, nothing more is done while no dialog is up
@Composable
fun ContainerDialogHost(dialogs: ContainerDialogs, appLockState: StateFlow<AppLockState>?) {
    val dialog by dialogs.dialog.collectAsState()
    DisposableEffect(dialogs) { onDispose { dialogs.leave() } }
    if (dialog == null) return
    // Never over the lock screen: the app lock takes the dialog away, and a key made at step 1 and
    // not given yet is wiped
    val isAppLocked = appLockState?.collectAsState()?.value?.isLocked == true
    if (isAppLocked) {
        LaunchedEffect(Unit) { dialogs.leave() }
        return
    }
    when (val shown = dialog) {
        null -> Unit
        // Each dialog's fields are its own: a new dialog starts empty
        is ContainerDialog.Encrypt -> key(shown.container.id, "encrypt") { EncryptDialog(dialogs, shown) }
        is ContainerDialog.CreateKeychain -> key(shown.name, "create_keychain") { CreateKeychainDialog(dialogs, shown) }
        is ContainerDialog.Unlock -> key(shown.container.id, "unlock") { UnlockDialog(dialogs, shown) }
        is ContainerDialog.Recovery -> key(shown.container.id, "recovery", shown.toChange) { RecoveryDialog(dialogs, shown) }
        is ContainerDialog.ChangePassword -> key(shown.container.id, "change") { ChangePasswordDialog(dialogs, shown) }
        is ContainerDialog.RemoveEncryption -> key(shown.container.id, "remove") { RemoveEncryptionDialog(dialogs, shown) }
        // A new question is a new dialog: its field starts empty, even for the same container
        is ContainerDialog.Exit -> key(shown) { ExitDialog(dialogs, shown) }
        is ContainerDialog.Merge -> key(shown.container.id, "merge") { MergeDialog(dialogs, shown) }
        is ContainerDialog.RecoverFiles -> key(shown.container.id, "recover_files") { RecoverFilesDialog(dialogs, shown) }
    }
}

// ---- THE PIECES THEY SHARE ----

// The password fields as the app lock's dialogs draw them, typed hidden, the first one focused.
// Enter in the last one confirms, Tab goes from one to the next. Their texts live in the dialog only:
// the vault is given a copy in a char array, wiped once it answered
@Composable
private fun PasswordFields(
    labels: List<StringResource>,
    values: SnapshotStateList<String>,
    onChange: () -> Unit,
    onDone: () -> Unit,
    isEnabled: Boolean = true,
    // The container a label names (« Mot de passe de « Coffre » »)
    labelArgument: String? = null,
) {
    val firstField = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            firstField.requestFocus()
        } catch (_: IllegalStateException) {
            // The dialog is not placed yet
        }
    }
    labels.forEachIndexed { index, label ->
        val isLast = index == labels.lastIndex
        NoteeDialogTextField(
            value = values[index],
            // Never cut: a password is kept whole, its emoji too
            onValueChange = { values[index] = it; onChange() },
            label = if (labelArgument != null) stringResource(label, labelArgument) else stringResource(label),
            enabled = isEnabled,
            isPassword = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrectEnabled = false,
                imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            onEnter = if (isLast) onDone else null,
            modifier = if (index == 0) Modifier.focusRequester(firstField) else Modifier,
        )
    }
}

// What went wrong, in the error's red, under the fields. Its room is kept whether it says
// anything or not: a line that came and went moved the dialog's whole content by its height (the
// Pixel pass, 14 November). room holds every text the line may show here; the tallest of them,
// laid out at the dialog's width and not drawn, is the room kept, one line at least
@Composable
private fun ErrorLine(text: String?, room: List<String> = emptyList()) {
    val style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.error)
    Box(Modifier.fillMaxWidth()) {
        (room + "").forEach { kept ->
            Text(
                text = kept,
                style = style,
                textAlign = TextAlign.Start,
                minLines = 1,
                modifier = Modifier.fillMaxWidth().alpha(0f).clearAndSetSemantics {},
            )
        }
        if (text != null) Text(text = text, style = style, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth())
    }
}

// What a wrong password may say, at its longest: « Mot de passe incorrect. Réessayez dans 120 s. »
@Composable
private fun wrongPasswordRoom(): String = stringResource(Res.string.lock_wait, "120")

// A quiet line under the fields, as the lock's footnote
@Composable
private fun NoteLine(text: String) {
    Text(
        text = text,
        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
        textAlign = TextAlign.Start,
        modifier = Modifier.fillMaxWidth(),
    )
}

// « Utiliser la clé de secours », « Mot de passe oublié ? »: a compact link in the accent
@Composable
private fun SideLink(text: StringResource, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isHovered) Notee.colors.menuLit else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(stringResource(text), style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent))
    }
}

// A bar and what it counts, for the steps that run
@Composable
private fun ProgressLines(line: String?, done: Int?, total: Int?) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // The accent's own track, faint: the inset grey does not show on a white dialog
        val track = Notee.colors.accent.copy(alpha = 0.2f)
        if (done != null && total != null && total > 0) {
            // One line: Material's gap between the two colours and its dot at the end are not the app's
            LinearProgressIndicator(
                progress = { done.toFloat() / total },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                color = Notee.colors.accent,
                trackColor = track,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = Notee.colors.accent, trackColor = track, gapSize = 0.dp)
        }
        if (line != null) NoteLine(line)
    }
}

// The seconds a wrong password still waits, counted down to 0 by the second
@Composable
private fun secondsUntil(dialogs: ContainerDialogs, retryAtMillis: Long?): Int {
    var seconds by remember(retryAtMillis) { mutableStateOf(secondsLeft(dialogs, retryAtMillis)) }
    LaunchedEffect(retryAtMillis) {
        while (seconds > 0) {
            delay(250)
            seconds = secondsLeft(dialogs, retryAtMillis)
        }
    }
    return seconds
}

private fun secondsLeft(dialogs: ContainerDialogs, retryAtMillis: Long?): Int =
    retryAtMillis?.let { ((it - dialogs.nowMillis() + 999) / 1000).toInt().coerceAtLeast(0) } ?: 0

// What a wrong password says: « Mot de passe incorrect. » once it may be typed again, with the
// seconds left until then
@Composable
private fun wrongPasswordText(seconds: Int): String =
    if (seconds > 0) stringResource(Res.string.lock_wait, seconds.toString()) else stringResource(Res.string.lock_wrong_password)

// Under a password's field: the wrong password just typed, or the wait an earlier dialog left
@Composable
private fun waitText(isWrong: Boolean, seconds: Int): String? = when {
    isWrong -> wrongPasswordText(seconds)
    seconds > 0 -> stringResource(Res.string.container_try_again_in, seconds.toString())
    else -> null
}

// The fields' texts in char arrays for the vault, in the app's scope, and wiped there once it
// answered: a dialog closed during a derivation must neither leave an opened key unwiped nor wipe
// a password the vault is still reading (a password changed to blanks)
private suspend fun <T> ContainerDialogs.withPasswords(values: SnapshotStateList<String>, block: suspend (List<CharArray>) -> T): T {
    val chars = values.map { it.toCharArray() }
    return inTheAppsScope {
        try {
            block(chars)
        } finally {
            chars.forEach { it.fill(' ') }
        }
    }
}

private fun SnapshotStateList<String>.empty() {
    for (index in indices) this[index] = ""
}

// Two new passwords that match and are non-empty
private fun newPasswordsAreGood(first: String, second: String): Boolean =
    first.isNotEmpty() && first == second

@Composable
private fun newPasswordProblem(first: String, second: String): String? =
    if (second.isNotEmpty() && first != second) stringResource(Res.string.lock_passwords_differ) else null

// A dialog that only says why it cannot go on, with Annuler alone
@Composable
private fun MessageDialog(dialogs: ContainerDialogs, icon: ImageVector, title: StringResource, container: ContainerEntity, message: String) {
    NoteeDialogBox(
        topCenterImageVector = icon,
        headerIconTint = containerSwatchOf(container.color),
        dialogTitleResourceId = title,
        dialogTitleArgument = container.name,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = dialogs::dismiss,
        confirmTextResourceId = null,
        onConfirmation = {},
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = { Text(message, textAlign = TextAlign.Start, style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted), modifier = Modifier.fillMaxWidth()) },
    )
}

// ---- CHIFFRER ----

@Composable
private fun EncryptDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.Encrypt) {
    when (val step = dialog.step) {
        is EncryptStep.Checking -> if (step.isSyncing) EncryptProgress(dialogs, dialog, stringResource(Res.string.encrypt_syncing), canStop = false, isCancellable = true)
            else EncryptPasswordStep(dialogs, dialog, isChecking = true)
        EncryptStep.Password -> EncryptPasswordStep(dialogs, dialog, isChecking = false)
        is EncryptStep.Refused -> MessageDialog(dialogs, ActionbarIconPack.Lock, Res.string.encrypt_title, dialog.container, stringResource(step.message))
        is EncryptStep.Key -> RecoveryKeyStep(dialogs, dialog, step.shown)
        EncryptStep.Sealing -> EncryptProgress(dialogs, dialog, null, canStop = false, isCancellable = false)
        EncryptStep.Files -> EncryptProgress(dialogs, dialog, null, canStop = true, isCancellable = true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateKeychainDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.CreateKeychain) {
    when (val step = dialog.step) {
        KeychainCreateStep.Password -> {
            val scope = rememberCoroutineScope()
            val systemKind = remember(dialogs) { dialogs.vault.systemKind() }
            var useSystem by remember(systemKind) { mutableStateOf(systemKind != null) }
            val values = remember { mutableStateListOf("", "") }
            DisposableEffect(Unit) { onDispose { values.empty() } }
            var isWorking by remember { mutableStateOf(false) }
            var systemError by remember { mutableStateOf<String?>(null) }
            val methodName = systemKind?.let { stringResource(it.methodName) }
            val systemReason = systemKind?.let { stringResource(it.containerReason(isConfirm = true), dialog.name) }
            val notVerifiedText = stringResource(Res.string.lock_system_not_verified)

            fun canConfirm() = !isWorking && newPasswordsAreGood(values[0], values[1])
            fun confirm() {
                if (!canConfirm()) return
                isWorking = true
                systemError = null
                scope.launch {
                    try {
                        if (systemKind != null && useSystem) {
                            val reason = systemReason ?: return@launch
                            val answer = dialogs.withPasswords(values) { dialogs.prepareKeychainWithPasswordAndSystem(dialog, it[0], reason) }
                            if (answer == SystemAnswer.Verified) values.empty() else systemError = notVerifiedText
                        } else {
                            try {
                                dialogs.withPasswords(values) { dialogs.prepareKeychain(dialog, it[0]) }
                            } finally {
                                values.empty()
                            }
                        }
                    } finally {
                        isWorking = false
                    }
                }
            }

            NoteeDialogBox(
                topCenterImageVector = KeychainIcons.ShieldKey,
                headerIconTint = containerSwatchOf(dialog.color),
                dialogTitleResourceId = Res.string.encrypt_title,
                dialogTitleArgument = dialog.name,
                dialogTextResourceId = Res.string.encrypt_text,
                dialogTextArgument = null,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                onDismissRequest = dialogs::dismiss,
                confirmTextResourceId = Res.string.encrypt_continue,
                onConfirmation = ::confirm,
                isConfirmEnabled = canConfirm(),
                additionalButtonTextResourceId = null,
                onAdditionalButtonClicked = {},
                additionalContent = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PasswordFields(listOf(Res.string.lock_password, Res.string.lock_confirm_password), values, onChange = { systemError = null }, onDone = ::confirm, isEnabled = !isWorking)
                        ErrorLine(newPasswordProblem(values[0], values[1]) ?: systemError, room = listOf(stringResource(Res.string.lock_passwords_differ), notVerifiedText))
                        if (systemKind != null && methodName != null) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                RoundedCornerCheckbox(
                                    label = stringResource(Res.string.container_system_remember, methodName),
                                    isChecked = useSystem,
                                    size = 18f,
                                    checkedColor = Notee.colors.accent,
                                    backgroundColor = Notee.colors.dialogBg,
                                    onValueChange = {
                                        useSystem = it
                                        systemError = null
                                    },
                                )
                            }
                            if (useSystem) {
                                NoteLine(stringResource(Res.string.container_system_other_devices_note))
                            }
                        }
                    }
                },
            )
        }
        is KeychainCreateStep.Refused -> MessageDialog(dialogs, KeychainIcons.ShieldKey, Res.string.encrypt_title, dialog.container, stringResource(step.message))
        is KeychainCreateStep.Key -> {
            val scope = rememberCoroutineScope()
            var isKept by remember { mutableStateOf(false) }
            NoteeDialogBox(
                topCenterImageVector = ActionbarIconPack.KeyIcon,
                headerIconTint = containerSwatchOf(dialog.color),
                dialogTitleResourceId = Res.string.recovery_title,
                dialogTextResourceId = Res.string.recovery_text,
                dialogTextArgument = dialog.name,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                onDismissRequest = dialogs::dismiss,
                confirmTextResourceId = Res.string.encrypt_continue,
                onConfirmation = { if (isKept) dialogs.confirmKeychainCreation(dialog) },
                isConfirmEnabled = isKept,
                additionalButtonTextResourceId = null,
                onAdditionalButtonClicked = {},
                additionalContent = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.Start) {
                        RecoveryKeyBlock(step.shown)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.Start), modifier = Modifier.fillMaxWidth()) {
                            if (dialogs.clipboard != null) KeyAction(Res.string.recovery_copy) { dialogs.copyRecoveryKey(step.shown) }
                            KeyAction(Res.string.recovery_save) { scope.launch { dialogs.saveRecoveryKey(dialog.container, step.shown) } }
                            if (dialogs.printer != null) KeyAction(Res.string.recovery_print) { scope.launch { dialogs.printRecoveryKey(dialog.container, step.shown) } }
                        }
                        RoundedCornerCheckbox(
                            label = stringResource(Res.string.recovery_kept),
                            isChecked = isKept,
                            size = 18f,
                            checkedColor = Notee.colors.accent,
                            backgroundColor = Notee.colors.dialogBg,
                            onValueChange = { isKept = it },
                        )
                    }
                },
            )
        }
        KeychainCreateStep.Creating -> EncryptProgressBox(
            name = dialog.name,
            line = null,
            done = null,
            total = null,
            isSyncing = false,
            onStop = null,
            onDismiss = null,
            onDismissRequest = dialogs::dismiss,
            headerIconTint = containerSwatchOf(dialog.color),
        )
    }
}

// Step 1: required password, optional OS biometric/system checkbox on this device, and old backups
@Composable
private fun EncryptPasswordStep(dialogs: ContainerDialogs, dialog: ContainerDialog.Encrypt, isChecking: Boolean) {
    val scope = rememberCoroutineScope()
    val systemKind = remember(dialogs) { dialogs.vault.systemKind() }
    var useSystem by remember(systemKind) { mutableStateOf(systemKind != null) }
    val values = remember { mutableStateListOf("", "") }
    DisposableEffect(Unit) { onDispose { values.empty() } }
    var deleteBackups by remember { mutableStateOf(true) }
    var isWorking by remember { mutableStateOf(false) }
    var systemError by remember { mutableStateOf<String?>(null) }
    val methodName = systemKind?.let { stringResource(it.methodName) }
    val systemReason = systemKind?.let { stringResource(it.containerReason(isConfirm = true), dialog.container.name) }
    val notVerifiedText = stringResource(Res.string.lock_system_not_verified)

    fun canConfirm() = !isChecking && !isWorking && newPasswordsAreGood(values[0], values[1])
    fun confirm() {
        if (!canConfirm()) return
        isWorking = true
        systemError = null
        scope.launch {
            try {
                if (systemKind != null && useSystem) {
                    val reason = systemReason ?: return@launch
                    val answer = dialogs.withPasswords(values) { dialogs.prepareWithPasswordAndSystem(dialog.container, it[0], reason, deleteBackups) }
                    if (answer == SystemAnswer.Verified) values.empty() else systemError = notVerifiedText
                } else {
                    try {
                        dialogs.withPasswords(values) { dialogs.prepare(dialog.container, it[0], deleteBackups) }
                    } finally {
                        values.empty()
                    }
                }
            } finally {
                isWorking = false
            }
        }
    }
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Lock,
        headerIconTint = containerSwatchOf(dialog.container.color),
        dialogTitleResourceId = Res.string.encrypt_title,
        dialogTitleArgument = dialog.container.name,
        dialogTextResourceId = Res.string.encrypt_text,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = dialogs::dismiss,
        confirmTextResourceId = Res.string.encrypt_continue,
        onConfirmation = ::confirm,
        isConfirmEnabled = canConfirm(),
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordFields(listOf(Res.string.lock_password, Res.string.lock_confirm_password), values, onChange = { systemError = null }, onDone = ::confirm, isEnabled = !isWorking)
                ErrorLine(newPasswordProblem(values[0], values[1]) ?: systemError, room = listOf(stringResource(Res.string.lock_passwords_differ), notVerifiedText))
                if (systemKind != null && methodName != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        RoundedCornerCheckbox(
                            label = stringResource(Res.string.container_system_remember, methodName),
                            isChecked = useSystem,
                            size = 18f,
                            checkedColor = Notee.colors.accent,
                            backgroundColor = Notee.colors.dialogBg,
                            onValueChange = {
                                useSystem = it
                                systemError = null
                            },
                        )
                    }
                    if (useSystem) {
                        NoteLine(stringResource(Res.string.container_system_other_devices_note))
                    }
                }
                NoteLine(stringResource(Res.string.encrypt_old_backups))
                Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterStart) {
                    RoundedCornerCheckbox(
                        label = stringResource(Res.string.encrypt_delete_old_backups),
                        isChecked = deleteBackups,
                        size = 18f,
                        checkedColor = Notee.colors.accent,
                        backgroundColor = Notee.colors.dialogBg,
                        onValueChange = { deleteBackups = it },
                    )
                }
            }
        },
    )
}

// Step 2: the key, once. Continuer waits for the box; Annuler here encrypts nothing
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecoveryKeyStep(dialogs: ContainerDialogs, dialog: ContainerDialog.Encrypt, shown: String) {
    val scope = rememberCoroutineScope()
    var isKept by remember { mutableStateOf(false) }
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.KeyIcon,
        headerIconTint = containerSwatchOf(dialog.container.color),
        dialogTitleResourceId = Res.string.recovery_title,
        dialogTextResourceId = Res.string.recovery_text,
        dialogTextArgument = dialog.container.name,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = dialogs::dismiss,
        confirmTextResourceId = Res.string.encrypt_continue,
        onConfirmation = { if (isKept) dialogs.confirmEncryption(dialog.container) },
        isConfirmEnabled = isKept,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.Start) {
                RecoveryKeyBlock(shown)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.Start), modifier = Modifier.fillMaxWidth()) {
                    if (dialogs.clipboard != null) KeyAction(Res.string.recovery_copy) { dialogs.copyRecoveryKey(shown) }
                    KeyAction(Res.string.recovery_save) { scope.launch { dialogs.saveRecoveryKey(dialog.container, shown) } }
                    if (dialogs.printer != null) KeyAction(Res.string.recovery_print) { scope.launch { dialogs.printRecoveryKey(dialog.container, shown) } }
                }
                RoundedCornerCheckbox(
                    label = stringResource(Res.string.recovery_kept),
                    isChecked = isKept,
                    size = 18f,
                    checkedColor = Notee.colors.accent,
                    backgroundColor = Notee.colors.dialogBg,
                    onValueChange = { isKept = it },
                )
            }
        },
    )
}

@Composable
private fun KeyAction(text: StringResource, onClick: () -> Unit) {
    TextButton(onClick = onClick, colors = ButtonDefaults.textButtonColors(contentColor = Notee.colors.accent)) {
        Text(stringResource(text), style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent))
    }
}

// The 8 groups in a fixed-width font, two lines of four (four lines of two on a phone), selectable
@Composable
private fun RecoveryKeyBlock(shown: String) {
    val groups = shown.split('-')
    val perLine = if (LocalAppConfiguration.current.screenWidthInDp < 600.dp) 2 else 4
    val lines = groups.chunked(perLine).joinToString("\n") { it.joinToString("-") }
    SelectionContainer {
        Text(
            text = lines,
            style = NoteeStyle().copy(fontFamily = FontFamily.Monospace, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text, lineHeight = 26.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
                .background(Notee.colors.insetBg, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

// Step 3, and the sync before step 1: the bar, the files counted, Arrêter while files are left
@Composable
private fun EncryptProgress(dialogs: ContainerDialogs, dialog: ContainerDialog.Encrypt, line: String?, canStop: Boolean, isCancellable: Boolean) {
    val state by dialogs.vault.state.collectAsState()
    val left = state.filesLeft[dialog.container.uuid]
    // The first count is the whole: the files sealed are those it lost since
    var total by remember { mutableStateOf<Int?>(null) }
    if (left != null && (total == null || left > total!!)) total = left
    val counted = total
    EncryptProgressBox(
        name = dialog.container.name,
        line = line,
        done = left?.let { l -> counted?.let { it - l } },
        total = counted,
        isSyncing = line != null,
        onStop = if (canStop && left != null && left > 0) ({ dialogs.stopTheFiles(dialog.container) }) else null,
        onDismiss = if (isCancellable && line != null) dialogs::dismiss else null,
        onDismissRequest = dialogs::dismiss,
        headerIconTint = containerSwatchOf(dialog.container.color),
    )
}

// What step 3 shows: « Chiffrement de « Coffre »… », the bar, « 12 / 40 fichiers », Arrêter. Before
// step 1, the sync with Drive, its line and Annuler
@Composable
internal fun EncryptProgressBox(
    name: String,
    line: String?,
    done: Int?,
    total: Int?,
    isSyncing: Boolean,
    onStop: (() -> Unit)?,
    onDismiss: (() -> Unit)?,
    onDismissRequest: () -> Unit,
    headerIconTint: Color? = null,
) {
    val filesLine = if (line == null && done != null && total != null && total > 0) stringResource(Res.string.encrypting_files, done, total) else null
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Lock,
        headerIconTint = headerIconTint,
        dialogTitleResourceId = if (isSyncing) Res.string.encrypt_title else Res.string.encrypting,
        dialogTitleArgument = name,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = if (onDismiss != null) Res.string.dialog_box_dismiss_button else null,
        onDismissRequest = onDismissRequest,
        confirmTextResourceId = if (onStop != null) Res.string.encrypt_stop else null,
        onConfirmation = { onStop?.invoke() },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = { ProgressLines(line ?: filesLine, done = done, total = total) },
    )
}

// ---- DÉVERROUILLER ----

@Composable
private fun UnlockDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.Unlock) {
    if (!dialogs.vault.isAvailable) {
        return MessageDialog(dialogs, ActionbarIconPack.Lock, Res.string.unlock_title, dialog.container, stringResource(Res.string.unlock_unavailable))
    }
    val scope = rememberCoroutineScope()
    val values = remember { mutableStateListOf("") }
    var isChecking by remember { mutableStateOf(false) }
    // A wait still running from an earlier dialog shows from the start
    var retryAt by remember { mutableStateOf(dialogs.vault.waitsUntil(dialog.container.uuid)) }
    var isWrong by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf<StringResource?>(null) }
    val seconds = secondsUntil(dialogs, retryAt)
    blocking?.let { return MessageDialog(dialogs, ActionbarIconPack.Lock, Res.string.unlock_title, dialog.container, stringResource(it, dialog.container.name)) }

    val systemKind = remember(dialog.container.uuid) {
        if (dialogs.vault.hasSystemUnlock(dialog.container.uuid)) dialogs.vault.systemKind() else null
    }
    val enrollKind = remember(dialog.container.uuid, systemKind) {
        if (systemKind == null) dialogs.vault.systemKind() else null
    }
    var isSystemOnly by remember(dialog.container.uuid) { mutableStateOf(dialogs.vault.isSystemOnly(dialog.container.uuid)) }
    var showPasswordField by remember(dialog.container.uuid) { mutableStateOf(systemKind == null) }
    var isAskingSystem by remember { mutableStateOf(false) }
    var systemError by remember { mutableStateOf<String?>(null) }
    var staleMessage by remember { mutableStateOf<String?>(null) }
    var rememberForSystem by remember { mutableStateOf(false) }

    val systemReason = systemKind?.let { stringResource(it.containerReason(isConfirm = false), dialog.container.name) }
    val enrollReason = enrollKind?.let { stringResource(it.containerReason(isConfirm = true), dialog.container.name) }
    val notVerifiedText = stringResource(Res.string.lock_system_not_verified)
    val staleText = stringResource(Res.string.container_system_stale)

    fun askSystem() {
        val reason = systemReason ?: return
        if (isAskingSystem || isChecking) return
        isAskingSystem = true
        systemError = null
        scope.launch {
            val answer = try {
                dialogs.unlockWithSystem(dialog.container, reason)
            } finally {
                isAskingSystem = false
            }
            when (answer) {
                SystemVaultAnswer.Done -> dialogs.finish(dialog, dialog.then)
                SystemVaultAnswer.StaleKey -> {
                    staleMessage = staleText
                    isSystemOnly = false
                    showPasswordField = true
                }
                is SystemVaultAnswer.Refused -> when (answer.answer) {
                    VaultAnswer.NotThere -> dialogs.finish(dialog, null)
                    else -> blocking = dialogs.messageOf(answer.answer)
                }
                is SystemVaultAnswer.NotVerified -> systemError = notVerifiedText
            }
        }
    }

    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(systemKind) {
        if (systemKind == null) return@LaunchedEffect
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        askSystem()
    }

    fun canConfirm() = showPasswordField && !isChecking && values[0].isNotEmpty() && secondsLeft(dialogs, retryAt) == 0
    fun confirm() {
        if (!canConfirm()) return
        isChecking = true
        scope.launch {
            val answer = try {
                dialogs.withPasswords(values) { dialogs.vault.unlock(dialog.container.id, it[0]) }
            } finally {
                isChecking = false
            }
            when (answer) {
                VaultAnswer.Done -> {
                    if (rememberForSystem && enrollKind != null && enrollReason != null) {
                        dialogs.vault.enableSystemUnlock(dialog.container.id, enrollReason)
                    }
                    dialogs.finish(dialog, dialog.then)
                }
                is VaultAnswer.Wrong -> { isWrong = true; retryAt = answer.retryAtMillis; values.empty() }
                is VaultAnswer.Waiting -> { isWrong = true; retryAt = answer.retryAtMillis }
                VaultAnswer.NotThere -> dialogs.finish(dialog, null)
                else -> blocking = dialogs.messageOf(answer)
            }
        }
    }
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Lock,
        headerIconTint = containerSwatchOf(dialog.container.color),
        dialogTitleResourceId = Res.string.unlock_title,
        dialogTitleArgument = dialog.container.name,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = dialogs::dismiss,
        confirmTextResourceId = if (showPasswordField) Res.string.unlock_button else null,
        confirmText = if (showPasswordField && isChecking) stringResource(Res.string.unlock_checking) else null,
        onConfirmation = ::confirm,
        isConfirmEnabled = canConfirm() || isChecking,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        footerLeadingContent = {
            SideLink(Res.string.unlock_use_recovery) { dialogs.useRecoveryKey(dialog.container, toChange = false, then = dialog.then) }
        },
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (systemKind != null && staleMessage == null) {
                    SystemUnlockActionButton(
                        kind = systemKind,
                        isPrimary = !showPasswordField,
                        isBusy = isAskingSystem,
                        onClick = ::askSystem,
                    )
                    if (!showPasswordField) {
                        ErrorLine(systemError, room = listOf(notVerifiedText))
                        SideLink(Res.string.container_system_other_method) {
                            showPasswordField = true
                            systemError = null
                        }
                    } else {
                        SystemOrDivider()
                    }
                }
                if (showPasswordField) {
                    PasswordFields(listOf(Res.string.lock_password), values, onChange = { if (seconds == 0) isWrong = false }, onDone = ::confirm)
                    val line = staleMessage ?: waitText(isWrong, seconds) ?: systemError
                    ErrorLine(line, room = listOf(wrongPasswordRoom()))
                    if (enrollKind != null) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            RoundedCornerCheckbox(
                                label = stringResource(Res.string.container_system_remember, stringResource(enrollKind.methodName)),
                                isChecked = rememberForSystem,
                                size = 18f,
                                checkedColor = Notee.colors.accent,
                                backgroundColor = Notee.colors.dialogBg,
                                onValueChange = { rememberForSystem = it },
                            )
                        }
                    } else if (isSystemOnly) {
                        NoteLine(stringResource(Res.string.container_system_no_password_hint))
                    }
                }
            }
        },
    )
}

// ---- SORTIR (the owner's decision of 14 November) ----

// What the exit's question says, as the dialog shows it
private class ExitWords(val title: String, val text: String?, val button: StringResource, val note: String?)

@Composable
private fun exitWords(dialog: ContainerDialog.Exit): ExitWords {
    val lines = exitLinesOf(dialog)
    return ExitWords(lines.title.shown(), lines.text?.shown(), lines.button, lines.note?.shown())
}

@Composable
private fun ExitLine.shown(): String = when (this) {
    is ExitLine.Text -> stringResource(resource, *args.toTypedArray())
    is ExitLine.Plural -> pluralStringResource(resource, quantity, *args.toTypedArray())
}

// The question with the password of the container left, asked even when it is open: the count and
// the sentence of before, the field, the unlock's error line and wait (the same count of wrong tries),
// « Utiliser la clé de secours », and the action as its button. Annuler moves nothing
@Composable
private fun ExitDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.Exit) {
    val words = exitWords(dialog)
    if (!dialogs.vault.isAvailable) {
        return MessageDialog(dialogs, ActionbarIconPack.LockOpen, Res.string.unlock_title, dialog.container, stringResource(Res.string.unlock_unavailable))
    }
    val scope = rememberCoroutineScope()
    val values = remember { mutableStateListOf("") }
    var isChecking by remember { mutableStateOf(false) }
    // A wait still running from an earlier dialog, the unlock's or this one's, shows from the start
    var retryAt by remember { mutableStateOf(dialogs.vault.waitsUntil(dialog.container.uuid)) }
    var isWrong by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf<StringResource?>(null) }
    val seconds = secondsUntil(dialogs, retryAt)
    blocking?.let { return MessageDialog(dialogs, ActionbarIconPack.LockOpen, Res.string.unlock_title, dialog.container, stringResource(it, dialog.container.name)) }

    val systemKind = remember(dialog.container.uuid) {
        if (dialogs.vault.hasSystemUnlock(dialog.container.uuid)) dialogs.vault.systemKind() else null
    }
    val isSystemOnly = remember(dialog.container.uuid) { dialogs.vault.isSystemOnly(dialog.container.uuid) }
    var showPasswordField by remember(dialog.container.uuid) { mutableStateOf(systemKind == null) }
    var isAskingSystem by remember { mutableStateOf(false) }
    var systemError by remember { mutableStateOf<String?>(null) }
    var staleMessage by remember { mutableStateOf<String?>(null) }

    val systemReason = systemKind?.let { stringResource(it.containerReason(isConfirm = true), dialog.container.name) }
    val notVerifiedText = stringResource(Res.string.lock_system_not_verified)
    val staleText = stringResource(Res.string.container_system_stale)

    fun askSystem() {
        val reason = systemReason ?: return
        if (isAskingSystem || isChecking) return
        isAskingSystem = true
        systemError = null
        scope.launch {
            val exit = try {
                dialogs.passToLeaveWithSystem(dialog.container, reason, exitScopeOf(dialog.question))
            } finally {
                isAskingSystem = false
            }
            when (exit) {
                is SystemExitAnswer.Granted -> dialogs.leaveWith(dialog, dialog.then, exit.pass)
                SystemExitAnswer.StaleKey -> {
                    staleMessage = staleText
                    showPasswordField = true
                }
                is SystemExitAnswer.Refused -> when (exit.answer) {
                    VaultAnswer.NotThere -> dialogs.finish(dialog, null)
                    else -> blocking = dialogs.messageOf(exit.answer)
                }
                is SystemExitAnswer.NotVerified -> systemError = notVerifiedText
            }
        }
    }

    fun canConfirm() = showPasswordField && !isChecking && values[0].isNotEmpty() && secondsLeft(dialogs, retryAt) == 0
    fun confirm() {
        if (!canConfirm()) return
        isChecking = true
        scope.launch {
            val exit = try {
                dialogs.withPasswords(values) { dialogs.vault.passToLeave(dialog.container.id, it[0], exitScopeOf(dialog.question)) }
            } finally {
                isChecking = false
            }
            val pass = exit.pass
            when (val answer = exit.answer) {
                VaultAnswer.Done -> if (pass != null) dialogs.leaveWith(dialog, dialog.then, pass) else dialogs.finish(dialog, null)
                is VaultAnswer.Wrong -> { isWrong = true; retryAt = answer.retryAtMillis; values.empty() }
                is VaultAnswer.Waiting -> { isWrong = true; retryAt = answer.retryAtMillis }
                VaultAnswer.NotThere -> dialogs.finish(dialog, null)
                else -> blocking = dialogs.messageOf(answer)
            }
        }
    }
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.LockOpen,
        headerIconTint = containerSwatchOf(dialog.container.color),
        dialogTitleResourceId = Res.string.dialog_box_text_as_it_is,
        dialogTitleArgument = words.title,
        dialogTextResourceId = words.text?.let { Res.string.dialog_box_text_as_it_is },
        dialogTextArgument = words.text,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = dialogs::dismiss,
        confirmTextResourceId = if (showPasswordField) words.button else null,
        confirmText = if (showPasswordField && isChecking) stringResource(Res.string.unlock_checking) else null,
        onConfirmation = ::confirm,
        isConfirmEnabled = canConfirm() || isChecking,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        footerLeadingContent = {
            SideLink(Res.string.unlock_use_recovery) { dialogs.useRecoveryKey(dialog.container, toChange = false, atTheExit = dialog.then, exitScope = exitScopeOf(dialog.question)) }
        },
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (systemKind != null && staleMessage == null) {
                    SystemUnlockActionButton(
                        kind = systemKind,
                        isPrimary = !showPasswordField,
                        isBusy = isAskingSystem,
                        onClick = ::askSystem,
                    )
                    if (!showPasswordField) {
                        ErrorLine(systemError, room = listOf(notVerifiedText))
                        SideLink(Res.string.container_system_other_method) {
                            showPasswordField = true
                            systemError = null
                        }
                    } else {
                        SystemOrDivider()
                    }
                }
                if (showPasswordField) {
                    PasswordFields(listOf(Res.string.exit_password), values, onChange = { if (seconds == 0) isWrong = false }, onDone = ::confirm, labelArgument = dialog.container.name)
                    ErrorLine(staleMessage ?: waitText(isWrong, seconds) ?: systemError, room = listOf(wrongPasswordRoom()))
                    if (isSystemOnly) {
                        NoteLine(stringResource(Res.string.container_system_no_password_hint))
                    }
                }
                words.note?.let { NoteLine(it) }
            }
        },
    )
}

// ---- FUSIONNER (the owner's answer of 14 November) ----

// Two sentences, then the passwords, each labelled: this device's while the container is locked
// here (left alone, the other's is tried with it: one entry when it opens both), the other device's,
// or its recovery key; the line that says this device's password and recovery key will open nothing,
// with the box to tick, as K3's dialogs ask for what cannot be undone. Fusionner, then its progress
@Composable
private fun MergeDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.Merge) {
    val scope = rememberCoroutineScope()
    val isLockedHere = remember { !dialogs.vault.isOpen(dialog.container.uuid) }
    val values = remember { mutableStateListOf("", "") }
    var useRecovery by remember { mutableStateOf(false) }
    var typedKey by remember { mutableStateOf(TextFieldValue("")) }
    var isUnderstood by remember { mutableStateOf(false) }
    var retryAt by remember { mutableStateOf(dialogs.vault.waitsUntil(dialog.container.uuid)) }
    var message by remember { mutableStateOf<(@Composable () -> String)?>(null) }
    var blocking by remember { mutableStateOf<StringResource?>(null) }
    val seconds = secondsUntil(dialogs, retryAt)
    blocking?.let { return MessageDialog(dialogs, ActionbarIconPack.KeyIcon, Res.string.merge_title, dialog.container, stringResource(it, dialog.container.name)) }

    if (dialog.isWorking) {
        return NoteeDialogBox(
            topCenterImageVector = ActionbarIconPack.KeyIcon,
            headerIconTint = containerSwatchOf(dialog.container.color),
            dialogTitleResourceId = Res.string.merging,
            dialogTitleArgument = dialog.container.name,
            dialogTextResourceId = null,
            dialogTextArgument = null,
            dismissTextResourceId = null,
            onDismissRequest = dialogs::dismiss,
            confirmTextResourceId = null,
            onConfirmation = {},
            additionalButtonTextResourceId = null,
            onAdditionalButtonClicked = {},
            additionalContent = { ProgressLines(null, null, null) },
        )
    }

    fun hasTheirs() = if (useRecovery) typedKey.text.isNotBlank() else values[1].isNotEmpty()
    fun canConfirm() = isUnderstood && secondsLeft(dialogs, retryAt) == 0 && (if (isLockedHere) values[0].isNotEmpty() else hasTheirs())
    fun confirm() {
        if (!canConfirm()) return
        // The first device's recovery key, read before anything is tried
        val recovery = if (!useRecovery) null else {
            val chars = typedKey.text.toCharArray()
            val reading = RecoveryKey.read(chars)
            chars.fill(' ')
            when (reading) {
                is RecoveryKeyReading.Read -> reading.key
                is RecoveryKeyReading.GroupMistyped -> return run { message = { stringResource(Res.string.recovery_group_wrong, reading.group) } }
                is RecoveryKeyReading.WrongLength -> return run { message = { stringResource(Res.string.recovery_wrong_length, reading.characters) } }
            }
        }
        message = null
        scope.launch {
            val answer = try {
                dialogs.withPasswords(values) { passwords ->
                    dialogs.merge(
                        dialog.container,
                        thisPassword = passwords[0].takeIf { isLockedHere && it.isNotEmpty() },
                        otherPassword = passwords[1].takeIf { !useRecovery && it.isNotEmpty() },
                        otherRecovery = recovery,
                    )
                }
            } finally {
                recovery?.wipe()
            }
            when (answer) {
                MergeAnswer.Done -> Unit
                is MergeAnswer.WrongHere -> { retryAt = answer.retryAtMillis.takeIf { it > 0 }; values[0] = ""; message = { stringResource(Res.string.lock_wrong_password) } }
                is MergeAnswer.WrongOther -> {
                    retryAt = answer.retryAtMillis
                    values[1] = ""
                    message = if (useRecovery) ({ stringResource(Res.string.recovery_wrong, dialog.container.name) }) else ({ stringResource(Res.string.lock_wrong_password) })
                }
                is MergeAnswer.Waiting -> retryAt = answer.retryAtMillis
                is MergeAnswer.Refused -> blocking = dialogs.messageOf(answer.answer) ?: Res.string.remove_encryption_damaged
            }
        }
    }
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.KeyIcon,
        headerIconTint = containerSwatchOf(dialog.container.color),
        dialogTitleResourceId = Res.string.merge_title,
        dialogTitleArgument = dialog.container.name,
        dialogTextResourceId = Res.string.merge_text,
        dialogTextArgument = dialog.container.name,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = dialogs::dismiss,
        confirmTextResourceId = Res.string.merge_button,
        onConfirmation = ::confirm,
        isConfirmEnabled = canConfirm(),
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        footerLeadingContent = if (!useRecovery) {
            { SideLink(Res.string.unlock_use_recovery) { useRecovery = true; values[1] = "" } }
        } else null,
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val labels = listOfNotNull(Res.string.merge_this_device_password.takeIf { isLockedHere }, Res.string.merge_other_device_password.takeIf { !useRecovery })
                if (labels.isNotEmpty()) {
                    // The fields shown, the first one focused; their values by what they ask for
                    val shown = remember(labels) { mutableStateListOf<String>().apply { repeat(labels.size) { add("") } } }
                    PasswordFields(labels, shown, onChange = {
                        labels.forEachIndexed { index, label -> values[if (label == Res.string.merge_this_device_password) 0 else 1] = shown[index] }
                        if (seconds == 0) message = null
                    }, onDone = ::confirm)
                    LaunchedEffect(values[0], values[1]) {
                        // A field emptied after a wrong password shows empty
                        labels.forEachIndexed { index, label -> val value = values[if (label == Res.string.merge_this_device_password) 0 else 1]; if (shown[index] != value) shown[index] = value }
                    }
                }
                if (useRecovery) RecoveryKeyField(typedKey, onChange = { typedKey = it; message = null }, onDone = ::confirm)
                val shownMessage = message?.invoke()
                ErrorLine(
                    if (seconds > 0) listOfNotNull(shownMessage, stringResource(Res.string.container_try_again_in, seconds.toString())).joinToString(" ") else shownMessage,
                    room = listOf(wrongPasswordRoom()),
                )
                NoteLine(stringResource(Res.string.merge_old_key_line))
                Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterStart) {
                    RoundedCornerCheckbox(
                        label = stringResource(Res.string.merge_understood),
                        isChecked = isUnderstood,
                        size = 18f,
                        checkedColor = Notee.colors.accent,
                        backgroundColor = Notee.colors.dialogBg,
                        onValueChange = { isUnderstood = it },
                    )
                }
            }
        },
    )
}

// ---- LA CLÉ DE SECOURS ----

// The key typed in groups of five, in capitals, the dashes put in as it is typed; then a new
// password twice. A group mistyped is named before anything is tried
@Composable
private fun RecoveryDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.Recovery) {
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf(TextFieldValue("")) }
    var readKey by remember { mutableStateOf<RecoveryKey?>(null) }
    val values = remember { mutableStateListOf("", "") }
    var isWorking by remember { mutableStateOf(false) }
    // A wait still running from an earlier dialog shows from the start
    var retryAt by remember { mutableStateOf(dialogs.vault.waitsUntil(dialog.container.uuid)) }
    var blocking by remember { mutableStateOf<StringResource?>(null) }
    val seconds = secondsUntil(dialogs, retryAt)
    // A key read and not used is wiped when the dialog goes
    DisposableEffect(Unit) { onDispose { readKey?.wipe() } }
    blocking?.let { return MessageDialog(dialogs, ActionbarIconPack.KeyIcon, Res.string.recovery_enter_title, dialog.container, stringResource(it, dialog.container.name)) }

    var message by remember { mutableStateOf<(@Composable () -> String)?>(null) }

    val key = readKey
    if (key == null) {
        // Step A: the key
        fun canConfirm() = typed.text.isNotBlank() && secondsLeft(dialogs, retryAt) == 0
        fun confirm() {
            if (!canConfirm()) return
            val chars = typed.text.toCharArray()
            val reading = RecoveryKey.read(chars)
            chars.fill(' ')
            when (reading) {
                is RecoveryKeyReading.Read -> { readKey = reading.key; message = null }
                is RecoveryKeyReading.GroupMistyped -> message = { stringResource(Res.string.recovery_group_wrong, reading.group) }
                is RecoveryKeyReading.WrongLength -> message = { stringResource(Res.string.recovery_wrong_length, reading.characters) }
            }
        }
        NoteeDialogBox(
            topCenterImageVector = ActionbarIconPack.KeyIcon,
            headerIconTint = containerSwatchOf(dialog.container.color),
            dialogTitleResourceId = Res.string.recovery_enter_title,
            dialogTitleArgument = dialog.container.name,
            dialogTextResourceId = null,
            dialogTextArgument = null,
            dismissTextResourceId = Res.string.dialog_box_dismiss_button,
            onDismissRequest = dialogs::dismiss,
            confirmTextResourceId = Res.string.encrypt_continue,
            onConfirmation = ::confirm,
            isConfirmEnabled = canConfirm(),
            additionalButtonTextResourceId = null,
            onAdditionalButtonClicked = {},
            additionalContent = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecoveryKeyField(typed, onChange = { typed = it; message = null }, onDone = ::confirm)
                    val shownMessage = message?.invoke()
                    val wait = stringResource(Res.string.container_try_again_in, "120")
                    ErrorLine(
                        when {
                            seconds > 0 -> listOfNotNull(shownMessage, stringResource(Res.string.container_try_again_in, seconds.toString())).joinToString("\n")
                            else -> shownMessage
                        },
                        // A key that does not fit and the wait it brings, the longest of the messages
                        room = listOf(
                            stringResource(Res.string.recovery_group_wrong, 8),
                            stringResource(Res.string.recovery_wrong_length, 48),
                            stringResource(Res.string.recovery_wrong, dialog.container.name),
                        ).map { "$it\n$wait" },
                    )
                }
            },
        )
    } else {
        // Step B: new required password and optional OS biometric/system auth on this device
        val systemKind = remember(dialog.container.uuid) { dialogs.vault.systemKind() }
        var useSystem by remember(systemKind) { mutableStateOf(systemKind != null) }
        DisposableEffect(Unit) { onDispose { values.empty() } }
        var systemError by remember { mutableStateOf<String?>(null) }
        val methodName = systemKind?.let { stringResource(it.methodName) }
        val systemReason = systemKind?.let { stringResource(it.containerReason(isConfirm = true), dialog.container.name) }
        val notVerifiedText = stringResource(Res.string.lock_system_not_verified)

        fun canConfirm() = !isWorking && newPasswordsAreGood(values[0], values[1])
        fun confirm() {
            if (!canConfirm()) return
            isWorking = true
            systemError = null
            scope.launch {
                if (systemKind != null && useSystem) {
                    val reason = systemReason ?: return@launch
                    val (answer, given) = try {
                        dialogs.withPasswords(values) { passwords ->
                            dialogs.unlockWithRecoveryKeyAndPasswordWithSystem(
                                dialog.container,
                                key,
                                passwords[0],
                                reason,
                                toChange = dialog.toChange,
                                atTheExit = dialog.atTheExit != null,
                                exitScope = dialog.exitScope,
                            )
                        }
                    } finally {
                        isWorking = false
                    }
                    when (answer) {
                        SystemVaultAnswer.Done -> {
                            values.empty()
                            key.wipe()
                            readKey = null
                            val atTheExit = dialog.atTheExit
                            when {
                                dialog.toChange -> dialogs.passwordChanged(dialog)
                                atTheExit != null && given != null -> dialogs.leaveWith(dialog, atTheExit, given)
                                else -> dialogs.finish(dialog, dialog.then)
                            }
                        }
                        is SystemVaultAnswer.NotVerified -> systemError = notVerifiedText
                        is SystemVaultAnswer.Refused -> when (val va = answer.answer) {
                            is VaultAnswer.Wrong, is VaultAnswer.Waiting -> {
                                values.empty()
                                key.wipe()
                                readKey = null
                                retryAt = (va as? VaultAnswer.Wrong)?.retryAtMillis ?: (va as VaultAnswer.Waiting).retryAtMillis
                                message = { stringResource(Res.string.recovery_wrong, dialog.container.name) }
                            }
                            VaultAnswer.NotThere -> dialogs.finish(dialog, null)
                            else -> blocking = dialogs.messageOf(va)
                        }
                        SystemVaultAnswer.StaleKey -> Unit
                    }
                    return@launch
                }

                var pass: com.melanoxy.noteelus.data.vault.ExitPass? = null
                val answer = try {
                    dialogs.withPasswords(values) { passwords ->
                        dialogs.inTheAppsScope {
                            when {
                                dialog.toChange -> dialogs.vault.changePasswordWithRecoveryKey(dialog.container.id, key, passwords[0])
                                // From the exit's question: the pass, as the password would give it
                                dialog.atTheExit != null -> dialogs.vault.passWithRecoveryKey(dialog.container.id, key, passwords[0], dialog.exitScope).also { pass = it.pass }.answer
                                else -> dialogs.vault.unlockWithRecoveryKey(dialog.container.id, key, passwords[0])
                            }
                        }
                    }
                } finally {
                    isWorking = false
                    values.empty()
                }
                when (answer) {
                    VaultAnswer.Done -> {
                        key.wipe()
                        readKey = null
                        val atTheExit = dialog.atTheExit
                        val given = pass
                        when {
                            dialog.toChange -> dialogs.passwordChanged(dialog)
                            atTheExit != null && given != null -> dialogs.leaveWith(dialog, atTheExit, given)
                            else -> dialogs.finish(dialog, dialog.then)
                        }
                    }
                    is VaultAnswer.Wrong, is VaultAnswer.Waiting -> {
                        // Back to the key, with what to say: two whole groups swapped pass every check
                        key.wipe()
                        readKey = null
                        retryAt = (answer as? VaultAnswer.Wrong)?.retryAtMillis ?: (answer as VaultAnswer.Waiting).retryAtMillis
                        message = { stringResource(Res.string.recovery_wrong, dialog.container.name) }
                    }
                    VaultAnswer.NotThere -> dialogs.finish(dialog, null)
                    else -> blocking = dialogs.messageOf(answer)
                }
            }
        }
        NoteeDialogBox(
            topCenterImageVector = ActionbarIconPack.KeyIcon,
            headerIconTint = containerSwatchOf(dialog.container.color),
            dialogTitleResourceId = Res.string.recovery_enter_title,
            dialogTitleArgument = dialog.container.name,
            dialogTextResourceId = Res.string.recovery_new_password,
            dialogTextArgument = null,
            dismissTextResourceId = Res.string.dialog_box_dismiss_button,
            onDismissRequest = dialogs::dismiss,
            confirmTextResourceId = if (dialog.toChange) Res.string.lock_change_button else Res.string.unlock_button,
            confirmText = if (isWorking) stringResource(Res.string.unlock_checking) else null,
            onConfirmation = ::confirm,
            isConfirmEnabled = canConfirm() || isWorking,
            additionalButtonTextResourceId = null,
            onAdditionalButtonClicked = {},
            additionalContent = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PasswordFields(listOf(Res.string.change_password_new, Res.string.lock_confirm_password), values, onChange = { systemError = null }, onDone = ::confirm, isEnabled = !isWorking)
                    ErrorLine(newPasswordProblem(values[0], values[1]) ?: systemError, room = listOf(stringResource(Res.string.lock_passwords_differ), notVerifiedText))
                    if (systemKind != null && methodName != null) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            RoundedCornerCheckbox(
                                label = stringResource(Res.string.container_system_remember, methodName),
                                isChecked = useSystem,
                                size = 18f,
                                checkedColor = Notee.colors.accent,
                                backgroundColor = Notee.colors.dialogBg,
                                onValueChange = {
                                    useSystem = it
                                    systemError = null
                                },
                            )
                        }
                        if (useSystem) {
                            NoteLine(stringResource(Res.string.container_system_other_devices_note))
                        }
                    }
                }
            },
        )
    }
}

// One field in a fixed-width font: what is typed in capitals, grouped by five with dashes as it
// is typed. The cursor stays after the same character of the key
@Composable
private fun RecoveryKeyField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: IllegalStateException) {
        }
    }
    NoteeDialogTextField(
        value = value,
        onValueChange = { onChange(groupedKey(it)) },
        label = stringResource(Res.string.recovery_enter_label),
        textStyle = NoteeStyle().copy(fontFamily = FontFamily.Monospace, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
        // Shown as it is typed, but a password to the phone's keyboard: nothing of the key is
        // suggested, corrected or learned by it
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        onEnter = onDone,
        modifier = Modifier.focusRequester(focus),
    )
}

// What is typed in capitals, every separator out, a dash after each five characters
fun groupedKey(typed: TextFieldValue): TextFieldValue {
    fun isKeyChar(c: Char) = c.isLetterOrDigit()
    val cursorKeyChars = typed.text.take(typed.selection.end).count(::isKeyChar)
    val chars = typed.text.filter(::isKeyChar).uppercase().take(RECOVERY_KEY_MOST_CHARS)
    val grouped = chars.chunked(5).joinToString("-")
    // The cursor after the same key character, past the dash that follows a whole group
    val keyCharsBefore = cursorKeyChars.coerceAtMost(chars.length)
    val at = if (keyCharsBefore == 0) 0 else keyCharsBefore + (keyCharsBefore - 1) / 5
    return TextFieldValue(grouped, TextRange(at.coerceAtMost(grouped.length)))
}

// 40 characters and a few more, so that a key typed too long says so instead of being cut
private const val RECOVERY_KEY_MOST_CHARS = 48

// ---- CHANGER LE MOT DE PASSE ----

@Composable
private fun ChangePasswordDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.ChangePassword) {
    val scope = rememberCoroutineScope()
    val values = remember { mutableStateListOf("", "", "") }
    var isWorking by remember { mutableStateOf(false) }
    // A wait still running from an earlier dialog shows from the start
    var retryAt by remember { mutableStateOf(dialogs.vault.waitsUntil(dialog.container.uuid)) }
    var isWrong by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf<StringResource?>(null) }
    val seconds = secondsUntil(dialogs, retryAt)
    blocking?.let { return MessageDialog(dialogs, ActionbarIconPack.KeyIcon, Res.string.change_password_title, dialog.container, stringResource(it, dialog.container.name)) }

    fun canConfirm() = !isWorking && values[0].isNotEmpty() && newPasswordsAreGood(values[1], values[2]) && secondsLeft(dialogs, retryAt) == 0
    fun confirm() {
        if (!canConfirm()) return
        isWorking = true
        scope.launch {
            val answer = try {
                dialogs.withPasswords(values) { dialogs.vault.changePassword(dialog.container.id, it[0], it[1]) }
            } finally {
                isWorking = false
            }
            when (answer) {
                VaultAnswer.Done -> dialogs.passwordChanged(dialog)
                is VaultAnswer.Wrong -> { isWrong = true; retryAt = answer.retryAtMillis; values[0] = "" }
                is VaultAnswer.Waiting -> { isWrong = true; retryAt = answer.retryAtMillis }
                VaultAnswer.NotThere -> dialogs.finish(dialog, null)
                else -> blocking = dialogs.messageOf(answer)
            }
        }
    }
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.KeyIcon,
        headerIconTint = containerSwatchOf(dialog.container.color),
        dialogTitleResourceId = Res.string.change_password_title,
        dialogTitleArgument = dialog.container.name,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = dialogs::dismiss,
        confirmTextResourceId = Res.string.lock_change_button,
        confirmText = if (isWorking) stringResource(Res.string.unlock_checking) else null,
        onConfirmation = ::confirm,
        isConfirmEnabled = canConfirm() || isWorking,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        footerLeadingContent = {
            SideLink(Res.string.change_password_forgot) { dialogs.useRecoveryKey(dialog.container, toChange = true) }
        },
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordFields(
                    listOf(Res.string.change_password_current, Res.string.change_password_new, Res.string.lock_confirm_password),
                    values, onChange = { if (seconds == 0) isWrong = false }, onDone = ::confirm, isEnabled = !isWorking,
                )
                ErrorLine(
                    waitText(isWrong, seconds) ?: newPasswordProblem(values[1], values[2]),
                    room = listOf(wrongPasswordRoom(), stringResource(Res.string.lock_passwords_differ)),
                )
            }
        },
    )
}

// ---- RETIRER LE CHIFFREMENT ----

@Composable
private fun RemoveEncryptionDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.RemoveEncryption) {
    val scope = rememberCoroutineScope()
    val values = remember { mutableStateListOf("") }
    // A wait still running from an earlier dialog shows from the start
    var retryAt by remember { mutableStateOf(dialogs.vault.waitsUntil(dialog.container.uuid)) }
    var isWrong by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf<String?>(null) }
    val seconds = secondsUntil(dialogs, retryAt)
    val damaged = stringResource(Res.string.remove_encryption_damaged, dialog.container.name)
    val systemKind = remember(dialog.container.uuid) {
        if (dialogs.vault.hasSystemUnlock(dialog.container.uuid)) dialogs.vault.systemKind() else null
    }
    val isSystemOnly = remember(dialog.container.uuid) { dialogs.vault.isSystemOnly(dialog.container.uuid) }
    var showPasswordField by remember(dialog.container.uuid) { mutableStateOf(systemKind == null) }
    var isAskingSystem by remember { mutableStateOf(false) }
    var systemError by remember { mutableStateOf<String?>(null) }
    var staleMessage by remember { mutableStateOf<String?>(null) }
    var useRecovery by remember(dialog.container.uuid) { mutableStateOf(false) }
    var typedKey by remember(dialog.container.uuid) { mutableStateOf(TextFieldValue("")) }
    var recoveryMessage by remember(dialog.container.uuid) { mutableStateOf<(@Composable () -> String)?>(null) }

    blocking?.let { return MessageDialog(dialogs, ActionbarIconPack.LockOff, Res.string.remove_encryption_title, dialog.container, it) }

    if (dialog.isRemoving) {
        // Its own title, as the encryption's progress: the question is answered
        return NoteeDialogBox(
            topCenterImageVector = ActionbarIconPack.LockOff,
            dialogTitleResourceId = Res.string.decrypting,
            dialogTitleArgument = dialog.container.name,
            dialogTextResourceId = null,
            dialogTextArgument = null,
            dismissTextResourceId = null,
            onDismissRequest = dialogs::dismiss,
            confirmTextResourceId = null,
            onConfirmation = {},
            additionalButtonTextResourceId = null,
            onAdditionalButtonClicked = {},
            additionalContent = { ProgressLines(null, null, null) },
        )
    }
    val messages = mapOf(
        VaultAnswer.KeyFileDamaged to stringResource(Res.string.unlock_damaged, dialog.container.name),
        VaultAnswer.NewerFormat to stringResource(Res.string.unlock_newer, dialog.container.name),
        VaultAnswer.Unavailable to stringResource(Res.string.unlock_unavailable),
    )

    val systemReason = systemKind?.let { stringResource(it.containerReason(isConfirm = true), dialog.container.name) }
    val notVerifiedText = stringResource(Res.string.lock_system_not_verified)
    val staleText = stringResource(Res.string.container_system_stale)

    fun askSystem() {
        val reason = systemReason ?: return
        if (isAskingSystem) return
        isAskingSystem = true
        systemError = null
        scope.launch {
            val answer = try {
                dialogs.removeEncryptionWithSystem(dialog.container, reason)
            } finally {
                isAskingSystem = false
            }
            when (answer) {
                SystemVaultAnswer.Done -> Unit
                SystemVaultAnswer.StaleKey -> {
                    staleMessage = staleText
                    showPasswordField = true
                }
                is SystemVaultAnswer.Refused -> when (val va = answer.answer) {
                    VaultAnswer.NotThere -> Unit
                    VaultAnswer.RowsDamaged -> blocking = damaged
                    else -> blocking = messages[va] ?: damaged
                }
                is SystemVaultAnswer.NotVerified -> systemError = notVerifiedText
            }
        }
    }

    fun canConfirm() = showPasswordField && values[0].isNotEmpty() && secondsLeft(dialogs, retryAt) == 0
    fun confirm() {
        if (!canConfirm()) return
        scope.launch {
            val answer = dialogs.withPasswords(values) { dialogs.removeEncryption(dialog.container, it[0]) }
            when (answer) {
                VaultAnswer.Done, VaultAnswer.NotThere -> Unit
                is VaultAnswer.Wrong -> { isWrong = true; retryAt = answer.retryAtMillis; values.empty() }
                is VaultAnswer.Waiting -> { isWrong = true; retryAt = answer.retryAtMillis }
                VaultAnswer.RowsDamaged -> blocking = damaged
                else -> blocking = messages[answer] ?: damaged
            }
        }
    }

    fun canConfirmRecovery() = typedKey.text.isNotBlank() && secondsLeft(dialogs, retryAt) == 0
    fun confirmRecovery() {
        if (!canConfirmRecovery()) return
        val chars = typedKey.text.toCharArray()
        val reading = RecoveryKey.read(chars)
        chars.fill(' ')
        val recovery = when (reading) {
            is RecoveryKeyReading.Read -> reading.key
            is RecoveryKeyReading.GroupMistyped -> return run { recoveryMessage = { stringResource(Res.string.recovery_group_wrong, reading.group) } }
            is RecoveryKeyReading.WrongLength -> return run { recoveryMessage = { stringResource(Res.string.recovery_wrong_length, reading.characters) } }
        }
        recoveryMessage = null
        scope.launch {
            val answer = try {
                dialogs.removeEncryptionWithRecoveryKey(dialog.container, recovery)
            } finally {
                recovery.wipe()
            }
            when (answer) {
                VaultAnswer.Done, VaultAnswer.NotThere -> Unit
                is VaultAnswer.Wrong -> {
                    retryAt = answer.retryAtMillis
                    recoveryMessage = { stringResource(Res.string.recovery_wrong, dialog.container.name) }
                }
                is VaultAnswer.Waiting -> {
                    retryAt = answer.retryAtMillis
                    recoveryMessage = { stringResource(Res.string.recovery_wrong, dialog.container.name) }
                }
                VaultAnswer.RowsDamaged -> blocking = damaged
                else -> blocking = messages[answer] ?: damaged
            }
        }
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.LockOff,
        dialogTitleResourceId = Res.string.remove_encryption_title,
        dialogTitleArgument = dialog.container.name,
        dialogTextResourceId = Res.string.remove_encryption_text,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = dialogs::dismiss,
        confirmTextResourceId = if (useRecovery || showPasswordField) Res.string.remove_encryption_button else null,
        isConfirmDestructive = true,
        onConfirmation = if (useRecovery) ::confirmRecovery else ::confirm,
        isConfirmEnabled = if (useRecovery) canConfirmRecovery() else canConfirm(),
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        footerLeadingContent = if (!useRecovery) {
            {
                SideLink(Res.string.unlock_use_recovery) {
                    useRecovery = true
                    systemError = null
                    staleMessage = null
                    isWrong = false
                    recoveryMessage = null
                }
            }
        } else null,
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (useRecovery) {
                    RecoveryKeyField(typedKey, onChange = { typedKey = it; recoveryMessage = null }, onDone = ::confirmRecovery)
                    val shownMessage = recoveryMessage?.invoke()
                    ErrorLine(
                        if (seconds > 0) listOfNotNull(shownMessage, stringResource(Res.string.container_try_again_in, seconds.toString())).joinToString(" ") else shownMessage,
                        room = listOf(wrongPasswordRoom()),
                    )
                } else {
                    if (systemKind != null && staleMessage == null) {
                        SystemUnlockActionButton(
                            kind = systemKind,
                            isPrimary = !showPasswordField,
                            isBusy = isAskingSystem,
                            onClick = ::askSystem,
                        )
                        if (!showPasswordField) {
                            ErrorLine(systemError, room = listOf(notVerifiedText))
                            SideLink(Res.string.container_system_other_method) {
                                showPasswordField = true
                                systemError = null
                            }
                        } else {
                            SystemOrDivider()
                        }
                    }
                    if (showPasswordField) {
                        PasswordFields(listOf(Res.string.lock_password), values, onChange = { if (seconds == 0) isWrong = false }, onDone = ::confirm)
                        ErrorLine(staleMessage ?: waitText(isWrong, seconds) ?: systemError, room = listOf(wrongPasswordRoom()))
                        if (isSystemOnly) {
                            NoteLine(stringResource(Res.string.container_system_no_password_hint))
                        }
                    }
                }
            }
        },
    )
}

// The rows and the count a question at the border asked for: its pass moves nothing more
private fun exitScopeOf(question: ExitQuestion): com.melanoxy.noteelus.data.vault.ExitScope? =
    (question as? ExitQuestion.ByHand)?.rows?.let { com.melanoxy.noteelus.data.vault.ExitScope(it, question.notes) }

@Composable
private fun recoveryProgressLabel(progress: RecoveryProgress): String {
    val done = progress.done
    val total = progress.total
    return when (progress.stage) {
        RecoveryStage.ScanningLocal -> if (done != null && total != null && total > 0) {
            stringResource(Res.string.recover_files_stage_local_count, done, total)
        } else {
            stringResource(Res.string.recover_files_stage_local)
        }
        RecoveryStage.ScanningDrive -> if (done != null && total != null && total > 0) {
            stringResource(Res.string.recover_files_stage_drive_count, done, total)
        } else {
            stringResource(Res.string.recover_files_stage_drive)
        }
        RecoveryStage.CheckingDriveKeys -> stringResource(Res.string.recover_files_stage_keys)
        RecoveryStage.DownloadingFromDrive -> if (done != null && total != null && total > 0) {
            stringResource(Res.string.recover_files_stage_downloading_count, done, total)
        } else {
            stringResource(Res.string.recover_files_stage_downloading)
        }
        RecoveryStage.RecoveringFiles -> if (done != null && total != null && total > 0) {
            stringResource(Res.string.recover_files_stage_recovering_count, done, total)
        } else {
            stringResource(Res.string.recover_files_stage_recovering)
        }
    }
}

@Composable
private fun RecoverFilesDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.RecoverFiles) {
    val scope = rememberCoroutineScope()
    var scanning by remember(dialog.container.uuid) { mutableStateOf(true) }
    var scanProgress by remember(dialog.container.uuid) { mutableStateOf(RecoveryProgress(RecoveryStage.ScanningLocal)) }
    var scannedDamaged by remember(dialog.container.uuid) { mutableStateOf<Set<String>>(emptySet()) }
    var candidateKeyFiles by remember(dialog.container.uuid) { mutableStateOf<List<String>>(emptyList()) }
    var password by remember(dialog.container.uuid) { mutableStateOf("") }
    var typedRecovery by remember(dialog.container.uuid) { mutableStateOf(TextFieldValue("")) }
    var keyFileJson by remember(dialog.container.uuid) { mutableStateOf("") }
    var errorText by remember(dialog.container.uuid) { mutableStateOf<(@Composable () -> String)?>(null) }

    val damagedNames = dialog.damagedNames + scannedDamaged

    LaunchedEffect(dialog.container.uuid) {
        scanning = true
        scanProgress = RecoveryProgress(RecoveryStage.ScanningLocal)
        val info = dialogs.prepareRecoveryScan(
            containerUuid = dialog.container.uuid,
            knownDamaged = dialog.damagedNames,
            onProgress = { scanProgress = it },
        )
        scannedDamaged = info.damagedNames
        candidateKeyFiles = info.candidateKeyFiles
        scanning = false
    }

    fun confirm() {
        if (scanning || dialog.isWorking || damagedNames.isEmpty()) return
        val recoveryList = if (typedRecovery.text.isNotBlank()) {
            val chars = typedRecovery.text.toCharArray()
            try {
                when (val reading = RecoveryKey.read(chars)) {
                    is RecoveryKeyReading.Read -> listOf(reading.key)
                    is RecoveryKeyReading.GroupMistyped -> {
                        errorText = { stringResource(Res.string.recovery_group_wrong, reading.group) }
                        return
                    }
                    is RecoveryKeyReading.WrongLength -> {
                        errorText = { stringResource(Res.string.recovery_wrong_length, reading.characters) }
                        return
                    }
                }
            } finally {
                chars.fill('\u0000')
            }
        } else {
            emptyList()
        }
        val passwordsList = if (password.isNotEmpty()) listOf(password.toCharArray()) else emptyList()
        val extraKeys = buildList {
            addAll(candidateKeyFiles)
            val pasted = keyFileJson.trim()
            if (pasted.isNotEmpty()) add(pasted)
        }
        errorText = null
        scope.launch {
            val result = dialogs.runRecovery(
                container = dialog.container,
                passwords = passwordsList,
                recoveryKeys = recoveryList,
                extraKeyFiles = extraKeys,
                tryOtherOpenContainers = true,
            )
            scannedDamaged = dialogs.vault.damagedFiles.value[dialog.container.uuid].orEmpty()
            errorText = when {
                result.recovered > 0 && result.remainingDamaged > 0 -> {
                    password = ""
                    typedRecovery = TextFieldValue("")
                    keyFileJson = ""
                    { stringResource(Res.string.recover_files_partial, result.recovered, result.remainingDamaged) }
                }
                result.wrongCredentials -> { { stringResource(Res.string.recover_files_wrong_credentials) } }
                result.recovered == 0 && result.remainingDamaged > 0 -> { { stringResource(Res.string.recover_files_nothing_recovered) } }
                else -> null
            }
        }
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.AlertTriangle,
        dialogTitleResourceId = Res.string.recover_files_title,
        dialogTitleArgument = dialog.container.name,
        dialogTextResourceId = Res.string.recover_files_intro,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = dialogs::dismiss,
        confirmTextResourceId = Res.string.recover_files_action,
        confirmText = if (dialog.isWorking) stringResource(Res.string.recover_files_working) else null,
        onConfirmation = ::confirm,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        isConfirmEnabled = !scanning && !dialog.isWorking && damagedNames.isNotEmpty(),
        maxWidth = 480.dp,
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (scanning) {
                    ProgressLines(
                        line = recoveryProgressLabel(scanProgress),
                        done = scanProgress.done,
                        total = scanProgress.total,
                    )
                } else {
                    NoteLine(
                        if (damagedNames.isEmpty()) {
                            stringResource(Res.string.recover_files_none_damaged)
                        } else {
                            stringResource(Res.string.recover_files_damaged_count, damagedNames.size)
                        }
                    )
                    NoteLine(
                        if (candidateKeyFiles.isNotEmpty()) {
                            stringResource(Res.string.recover_files_keys_found, candidateKeyFiles.size)
                        } else {
                            stringResource(Res.string.recover_files_no_keys_found)
                        }
                    )
                }
                if (!scanning && damagedNames.isNotEmpty()) {
                    NoteeDialogTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorText = null
                        },
                        label = stringResource(Res.string.recover_files_password_label),
                        enabled = !dialog.isWorking,
                        isPassword = true,
                        onEnter = ::confirm,
                    )
                    NoteeDialogTextField(
                        value = typedRecovery,
                        onValueChange = {
                            typedRecovery = groupedKey(it)
                            errorText = null
                        },
                        label = stringResource(Res.string.recover_files_recovery_label),
                        enabled = !dialog.isWorking,
                        textStyle = NoteeStyle().copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.text,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            capitalization = KeyboardCapitalization.Characters,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Next,
                        ),
                        onEnter = ::confirm,
                    )
                    NoteeDialogTextField(
                        value = keyFileJson,
                        onValueChange = {
                            keyFileJson = it
                            errorText = null
                        },
                        label = stringResource(Res.string.recover_files_key_json_label),
                        enabled = !dialog.isWorking,
                        singleLine = false,
                        textStyle = NoteeStyle().copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.text,
                        ),
                        modifier = Modifier.heightIn(min = 64.dp, max = 110.dp),
                    )
                }
                if (!scanning && dialog.isWorking) {
                    val activeProgress = dialog.progress ?: RecoveryProgress(RecoveryStage.RecoveringFiles)
                    ProgressLines(
                        line = recoveryProgressLabel(activeProgress),
                        done = activeProgress.done,
                        total = activeProgress.total,
                    )
                }
                ErrorLine(errorText?.invoke())
            }
        },
    )
}
