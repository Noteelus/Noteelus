package com.melanoxy.noteelus.ui.components.items.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.cipher.RecoveryKey
import com.melanoxy.noteelus.data.lock.AppLockState
import com.melanoxy.noteelus.data.vault.MergeAnswer
import com.melanoxy.noteelus.data.vault.SystemExitAnswer
import com.melanoxy.noteelus.data.vault.SystemVaultAnswer
import com.melanoxy.noteelus.data.vault.VaultAnswer
import com.melanoxy.noteelus.ui.components.items.NoteeDialogTextField
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import com.melanoxy.noteelus.ui.components.items.lock.containerReason
import com.melanoxy.noteelus.ui.components.items.lock.methodName
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.KeychainIcons
import com.melanoxy.noteelus.ui.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Key as KeyIcon
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LockOff
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LockOpen
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.change_password_current
import noteelus.composeapp.generated.resources.change_password_forgot
import noteelus.composeapp.generated.resources.change_password_new
import noteelus.composeapp.generated.resources.change_password_title
import noteelus.composeapp.generated.resources.container_try_again_in
import noteelus.composeapp.generated.resources.decrypting
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.dialog_box_text_as_it_is
import noteelus.composeapp.generated.resources.encrypt_continue
import noteelus.composeapp.generated.resources.encrypt_delete_old_backups
import noteelus.composeapp.generated.resources.encrypt_old_backups
import noteelus.composeapp.generated.resources.encrypt_stop
import noteelus.composeapp.generated.resources.encrypt_syncing
import noteelus.composeapp.generated.resources.encrypt_text
import noteelus.composeapp.generated.resources.encrypt_title
import noteelus.composeapp.generated.resources.encrypting
import noteelus.composeapp.generated.resources.encrypting_files
import noteelus.composeapp.generated.resources.exit_password
import noteelus.composeapp.generated.resources.lock_change_button
import noteelus.composeapp.generated.resources.lock_confirm_password
import noteelus.composeapp.generated.resources.lock_password
import noteelus.composeapp.generated.resources.lock_passwords_differ
import noteelus.composeapp.generated.resources.lock_wrong_password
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
import noteelus.composeapp.generated.resources.recovery_enter_title
import noteelus.composeapp.generated.resources.recovery_group_wrong
import noteelus.composeapp.generated.resources.recovery_new_password
import noteelus.composeapp.generated.resources.recovery_wrong
import noteelus.composeapp.generated.resources.recovery_wrong_length
import noteelus.composeapp.generated.resources.remove_encryption_button
import noteelus.composeapp.generated.resources.remove_encryption_conflicts_first
import noteelus.composeapp.generated.resources.remove_encryption_damaged
import noteelus.composeapp.generated.resources.remove_encryption_files_not_local
import noteelus.composeapp.generated.resources.remove_encryption_text
import noteelus.composeapp.generated.resources.remove_encryption_title
import noteelus.composeapp.generated.resources.unlock_button
import noteelus.composeapp.generated.resources.unlock_checking
import noteelus.composeapp.generated.resources.unlock_damaged
import noteelus.composeapp.generated.resources.unlock_newer
import noteelus.composeapp.generated.resources.unlock_title
import noteelus.composeapp.generated.resources.unlock_unavailable
import noteelus.composeapp.generated.resources.unlock_use_recovery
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

// ---- CHIFFRER ----

@Composable
private fun EncryptDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.Encrypt) {
    when (val step = dialog.step) {
        is EncryptStep.Checking -> if (step.isSyncing) EncryptProgress(dialogs, dialog, stringResource(Res.string.encrypt_syncing), canStop = false, isCancellable = true)
            else EncryptPasswordStep(dialogs, dialog, isChecking = true)
        EncryptStep.Password -> EncryptPasswordStep(dialogs, dialog, isChecking = false)
        is EncryptStep.Refused -> MessageDialog(dialogs, ActionbarIconPack.Lock, Res.string.encrypt_title, dialog.container, stringResource(step.message))
        is EncryptStep.Key -> RecoveryKeyDisplayDialog(dialogs, dialog.container, dialog.container.name, dialog.container.color, step.shown) {
            dialogs.confirmEncryption(dialog.container)
        }
        EncryptStep.Sealing -> EncryptProgress(dialogs, dialog, null, canStop = false, isCancellable = false)
        EncryptStep.Files -> EncryptProgress(dialogs, dialog, null, canStop = true, isCancellable = true)
    }
}

@Composable
private fun CreateKeychainDialog(dialogs: ContainerDialogs, dialog: ContainerDialog.CreateKeychain) {
    when (val step = dialog.step) {
        KeychainCreateStep.Password -> {
            val scope = rememberCoroutineScope()
            val enroll = rememberSystemEnrollState(dialogs, dialog.name, key = dialogs)
            val values = remember { mutableStateListOf("", "") }
            DisposableEffect(Unit) { onDispose { values.empty() } }
            var isWorking by remember { mutableStateOf(false) }

            fun canConfirm() = !isWorking && newPasswordsAreGood(values[0], values[1])
            fun confirm() {
                if (!canConfirm()) return
                isWorking = true
                enroll.systemError = null
                scope.launch {
                    try {
                        enroll.systemError = submitNewPasswordWithOptionalSystem(
                            dialogs = dialogs,
                            values = values,
                            enroll = enroll,
                            onSystemPrompt = { pw, reason -> dialogs.prepareKeychainWithPasswordAndSystem(dialog, pw, reason) },
                            onPasswordOnly = { pw -> dialogs.prepareKeychain(dialog, pw) },
                        )
                    } finally {
                        isWorking = false
                    }
                }
            }

            VaultDialogBox(
                icon = KeychainIcons.ShieldKey,
                headerIconTint = containerSwatchOf(dialog.color),
                title = Res.string.encrypt_title,
                titleArgument = dialog.name,
                text = Res.string.encrypt_text,
                onDismiss = dialogs::dismiss,
                confirmTextResourceId = Res.string.encrypt_continue,
                onConfirm = ::confirm,
                isConfirmEnabled = canConfirm(),
                additionalContent = {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NewPasswordWithSystemSection(
                            labels = listOf(Res.string.lock_password, Res.string.lock_confirm_password),
                            values = values,
                            isEnabled = !isWorking,
                            enroll = enroll,
                            onDone = ::confirm,
                        )
                    }
                },
            )
        }
        is KeychainCreateStep.Refused -> MessageDialog(dialogs, KeychainIcons.ShieldKey, Res.string.encrypt_title, dialog.container, stringResource(step.message))
        is KeychainCreateStep.Key -> RecoveryKeyDisplayDialog(dialogs, dialog.container, dialog.name, dialog.color, step.shown) {
            dialogs.confirmKeychainCreation(dialog)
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
    val enroll = rememberSystemEnrollState(dialogs, dialog.container.name, key = dialogs)
    val values = remember { mutableStateListOf("", "") }
    DisposableEffect(Unit) { onDispose { values.empty() } }
    var deleteBackups by remember { mutableStateOf(true) }
    var isWorking by remember { mutableStateOf(false) }

    fun canConfirm() = !isChecking && !isWorking && newPasswordsAreGood(values[0], values[1])
    fun confirm() {
        if (!canConfirm()) return
        isWorking = true
        enroll.systemError = null
        scope.launch {
            try {
                enroll.systemError = submitNewPasswordWithOptionalSystem(
                    dialogs = dialogs,
                    values = values,
                    enroll = enroll,
                    onSystemPrompt = { pw, reason -> dialogs.prepareWithPasswordAndSystem(dialog.container, pw, reason, deleteBackups) },
                    onPasswordOnly = { pw -> dialogs.prepare(dialog.container, pw, deleteBackups) },
                )
            } finally {
                isWorking = false
            }
        }
    }
    VaultDialogBox(
        icon = ActionbarIconPack.Lock,
        headerIconTint = containerSwatchOf(dialog.container.color),
        title = Res.string.encrypt_title,
        titleArgument = dialog.container.name,
        text = Res.string.encrypt_text,
        onDismiss = dialogs::dismiss,
        confirmTextResourceId = Res.string.encrypt_continue,
        onConfirm = ::confirm,
        isConfirmEnabled = canConfirm(),
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NewPasswordWithSystemSection(
                    labels = listOf(Res.string.lock_password, Res.string.lock_confirm_password),
                    values = values,
                    isEnabled = !isWorking,
                    enroll = enroll,
                    onDone = ::confirm,
                )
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
    VaultDialogBox(
        icon = ActionbarIconPack.Lock,
        headerIconTint = headerIconTint,
        title = if (isSyncing) Res.string.encrypt_title else Res.string.encrypting,
        titleArgument = name,
        dismissText = if (onDismiss != null) Res.string.dialog_box_dismiss_button else null,
        onDismiss = onDismissRequest,
        confirmTextResourceId = if (onStop != null) Res.string.encrypt_stop else null,
        onConfirm = { onStop?.invoke() },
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

    val systemState = rememberSystemVaultUnlockState(dialogs, dialog.container, isConfirm = false)
    val enrollKind = remember(dialog.container.uuid, systemState.systemKind) {
        if (systemState.systemKind == null) dialogs.vault.systemKind() else null
    }
    var rememberForSystem by remember { mutableStateOf(false) }
    val enrollReason = enrollKind?.let { stringResource(it.containerReason(isConfirm = true), dialog.container.name) }

    fun askSystem() = systemState.launchVaultPrompt(
        scope = scope,
        isBusy = isChecking,
        ask = { reason -> dialogs.unlockWithSystem(dialog.container, reason) },
        onDone = { dialogs.finish(dialog, dialog.then) },
        onRefused = { ans ->
            if (ans == VaultAnswer.NotThere) dialogs.finish(dialog, null) else blocking = dialogs.messageOf(ans)
        },
    )

    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(systemState.systemKind) {
        if (systemState.systemKind == null) return@LaunchedEffect
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        askSystem()
    }

    fun canConfirm() = systemState.showPasswordField && !isChecking && values[0].isNotEmpty() && secondsLeft(dialogs, retryAt) == 0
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
    VaultDialogBox(
        icon = ActionbarIconPack.Lock,
        headerIconTint = containerSwatchOf(dialog.container.color),
        title = Res.string.unlock_title,
        titleArgument = dialog.container.name,
        onDismiss = dialogs::dismiss,
        confirmTextResourceId = if (systemState.showPasswordField) Res.string.unlock_button else null,
        confirmText = if (systemState.showPasswordField && isChecking) stringResource(Res.string.unlock_checking) else null,
        onConfirm = ::confirm,
        isConfirmEnabled = canConfirm() || isChecking,
        footerLeadingContent = {
            SideLink(Res.string.unlock_use_recovery) { dialogs.useRecoveryKey(dialog.container, toChange = false, then = dialog.then) }
        },
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SystemVaultUnlockSection(
                    state = systemState,
                    onAskSystem = ::askSystem,
                    passwordLabel = Res.string.lock_password,
                    values = values,
                    onPasswordChange = { if (seconds == 0) isWrong = false },
                    onDone = ::confirm,
                    passwordErrorText = systemState.staleMessage ?: waitText(isWrong, seconds) ?: systemState.systemError,
                    afterPasswordFields = {
                        if (enrollKind != null) {
                            SystemRememberCheckboxBlock(
                                methodName = stringResource(enrollKind.methodName),
                                checked = rememberForSystem,
                                onCheckedChange = { rememberForSystem = it },
                                showOtherDevicesNote = false,
                            )
                        }
                    },
                )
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

    val systemState = rememberSystemVaultUnlockState(dialogs, dialog.container, isConfirm = true)

    fun askSystem() {
        val reason = systemState.systemReason ?: return
        if (systemState.isAskingSystem || isChecking) return
        systemState.isAskingSystem = true
        systemState.systemError = null
        scope.launch {
            val exit = try {
                dialogs.passToLeaveWithSystem(dialog.container, reason, exitScopeOf(dialog.question))
            } finally {
                systemState.isAskingSystem = false
            }
            when (exit) {
                is SystemExitAnswer.Granted -> dialogs.leaveWith(dialog, dialog.then, exit.pass)
                SystemExitAnswer.StaleKey -> {
                    systemState.staleMessage = systemState.staleText
                    systemState.showPasswordField = true
                }
                is SystemExitAnswer.Refused -> when (exit.answer) {
                    VaultAnswer.NotThere -> dialogs.finish(dialog, null)
                    else -> blocking = dialogs.messageOf(exit.answer)
                }
                is SystemExitAnswer.NotVerified -> systemState.systemError = systemState.notVerifiedText
            }
        }
    }

    fun canConfirm() = systemState.showPasswordField && !isChecking && values[0].isNotEmpty() && secondsLeft(dialogs, retryAt) == 0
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
    VaultDialogBox(
        icon = ActionbarIconPack.LockOpen,
        headerIconTint = containerSwatchOf(dialog.container.color),
        title = Res.string.dialog_box_text_as_it_is,
        titleArgument = words.title,
        text = words.text?.let { Res.string.dialog_box_text_as_it_is },
        textArgument = words.text,
        onDismiss = dialogs::dismiss,
        confirmTextResourceId = if (systemState.showPasswordField) words.button else null,
        confirmText = if (systemState.showPasswordField && isChecking) stringResource(Res.string.unlock_checking) else null,
        onConfirm = ::confirm,
        isConfirmEnabled = canConfirm() || isChecking,
        footerLeadingContent = {
            SideLink(Res.string.unlock_use_recovery) { dialogs.useRecoveryKey(dialog.container, toChange = false, atTheExit = dialog.then, exitScope = exitScopeOf(dialog.question)) }
        },
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SystemVaultUnlockSection(
                    state = systemState,
                    onAskSystem = ::askSystem,
                    passwordLabel = Res.string.exit_password,
                    passwordLabelArgument = dialog.container.name,
                    values = values,
                    onPasswordChange = { if (seconds == 0) isWrong = false },
                    onDone = ::confirm,
                    passwordErrorText = systemState.staleMessage ?: waitText(isWrong, seconds) ?: systemState.systemError,
                )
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
        return VaultDialogBox(
            icon = ActionbarIconPack.KeyIcon,
            headerIconTint = containerSwatchOf(dialog.container.color),
            title = Res.string.merging,
            titleArgument = dialog.container.name,
            dismissText = null,
            onDismiss = dialogs::dismiss,
            additionalContent = { ProgressLines(null, null, null) },
        )
    }

    fun hasTheirs() = if (useRecovery) typedKey.text.isNotBlank() else values[1].isNotEmpty()
    fun canConfirm() = isUnderstood && secondsLeft(dialogs, retryAt) == 0 && (if (isLockedHere) values[0].isNotEmpty() else hasTheirs())
    fun confirm() {
        if (!canConfirm()) return
        // The first device's recovery key, read before anything is tried
        val recovery = if (!useRecovery) null else {
            when (val parsed = parseRecoveryKeyInput(typedKey.text)) {
                is RecoveryKeyParseResult.ParsedKey -> parsed.key
                is RecoveryKeyParseResult.Invalid -> {
                    message = parsed.message
                    return
                }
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
    VaultDialogBox(
        icon = ActionbarIconPack.KeyIcon,
        headerIconTint = containerSwatchOf(dialog.container.color),
        title = Res.string.merge_title,
        titleArgument = dialog.container.name,
        text = Res.string.merge_text,
        textArgument = dialog.container.name,
        onDismiss = dialogs::dismiss,
        confirmTextResourceId = Res.string.merge_button,
        onConfirm = ::confirm,
        isConfirmEnabled = canConfirm(),
        footerLeadingContent = if (!useRecovery) {
            { SideLink(Res.string.unlock_use_recovery) { useRecovery = true; values[1] = "" } }
        } else null,
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val labels = listOfNotNull(Res.string.merge_this_device_password.takeIf { isLockedHere }, Res.string.merge_other_device_password.takeIf { !useRecovery })
                if (labels.isNotEmpty()) {
                    // The fields shown, the first one focused; their values by what they ask for
                    val shown = remember(labels) { mutableStateListOf<String>().apply { repeat(labels.size) { add("") } } }
                    PasswordFieldRowList(labels, shown, onChange = {
                        labels.forEachIndexed { index, label -> values[if (label == Res.string.merge_this_device_password) 0 else 1] = shown[index] }
                        if (seconds == 0) message = null
                    }, onDone = ::confirm)
                    LaunchedEffect(values[0], values[1]) {
                        // A field emptied after a wrong password shows empty
                        labels.forEachIndexed { index, label -> val value = values[if (label == Res.string.merge_this_device_password) 0 else 1]; if (shown[index] != value) shown[index] = value }
                    }
                }
                if (useRecovery) RecoveryKeyField(typedKey, onChange = { typedKey = it; message = null }, onDone = ::confirm)
                ErrorLine(waitErrorText(message?.invoke(), seconds), room = listOf(wrongPasswordRoom()))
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
            when (val parsed = parseRecoveryKeyInput(typed.text)) {
                is RecoveryKeyParseResult.ParsedKey -> {
                    readKey = parsed.key
                    message = null
                }
                is RecoveryKeyParseResult.Invalid -> message = parsed.message
            }
        }
        VaultDialogBox(
            icon = ActionbarIconPack.KeyIcon,
            headerIconTint = containerSwatchOf(dialog.container.color),
            title = Res.string.recovery_enter_title,
            titleArgument = dialog.container.name,
            onDismiss = dialogs::dismiss,
            confirmTextResourceId = Res.string.encrypt_continue,
            onConfirm = ::confirm,
            isConfirmEnabled = canConfirm(),
            additionalContent = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecoveryKeyField(typed, onChange = { typed = it; message = null }, onDone = ::confirm)
                    val wait = stringResource(Res.string.container_try_again_in, "120")
                    ErrorLine(
                        waitErrorText(message?.invoke(), seconds, separator = "\n"),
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
        val enroll = rememberSystemEnrollState(dialogs, dialog.container.name, key = dialog.container.uuid)
        DisposableEffect(Unit) { onDispose { values.empty() } }

        fun onVaultSuccess(given: com.melanoxy.noteelus.data.vault.ExitPass?) {
            key.wipe()
            readKey = null
            val atTheExit = dialog.atTheExit
            when {
                dialog.toChange -> dialogs.passwordChanged(dialog)
                atTheExit != null && given != null -> dialogs.leaveWith(dialog, atTheExit, given)
                else -> dialogs.finish(dialog, dialog.then)
            }
        }

        fun onWrongKey(retryAtMillis: Long) {
            key.wipe()
            readKey = null
            retryAt = retryAtMillis
            message = { stringResource(Res.string.recovery_wrong, dialog.container.name) }
        }

        fun canConfirm() = !isWorking && newPasswordsAreGood(values[0], values[1])
        fun confirm() {
            if (!canConfirm()) return
            isWorking = true
            enroll.systemError = null
            scope.launch {
                if (enroll.systemKind != null && enroll.useSystem) {
                    val reason = enroll.systemReason ?: return@launch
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
                            onVaultSuccess(given)
                        }
                        is SystemVaultAnswer.NotVerified -> enroll.systemError = enroll.notVerifiedText
                        is SystemVaultAnswer.Refused -> when (val va = answer.answer) {
                            is VaultAnswer.Wrong -> { values.empty(); onWrongKey(va.retryAtMillis) }
                            is VaultAnswer.Waiting -> { values.empty(); onWrongKey(va.retryAtMillis) }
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
                    VaultAnswer.Done -> onVaultSuccess(pass)
                    // Back to the key, with what to say: two whole groups swapped pass every check
                    is VaultAnswer.Wrong -> onWrongKey(answer.retryAtMillis)
                    is VaultAnswer.Waiting -> onWrongKey(answer.retryAtMillis)
                    VaultAnswer.NotThere -> dialogs.finish(dialog, null)
                    else -> blocking = dialogs.messageOf(answer)
                }
            }
        }
        VaultDialogBox(
            icon = ActionbarIconPack.KeyIcon,
            headerIconTint = containerSwatchOf(dialog.container.color),
            title = Res.string.recovery_enter_title,
            titleArgument = dialog.container.name,
            text = Res.string.recovery_new_password,
            onDismiss = dialogs::dismiss,
            confirmTextResourceId = if (dialog.toChange) Res.string.lock_change_button else Res.string.unlock_button,
            confirmText = if (isWorking) stringResource(Res.string.unlock_checking) else null,
            onConfirm = ::confirm,
            isConfirmEnabled = canConfirm() || isWorking,
            additionalContent = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NewPasswordWithSystemSection(
                        labels = listOf(Res.string.change_password_new, Res.string.lock_confirm_password),
                        values = values,
                        isEnabled = !isWorking,
                        enroll = enroll,
                        onDone = ::confirm,
                    )
                }
            },
        )
    }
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
    VaultDialogBox(
        icon = ActionbarIconPack.KeyIcon,
        headerIconTint = containerSwatchOf(dialog.container.color),
        title = Res.string.change_password_title,
        titleArgument = dialog.container.name,
        onDismiss = dialogs::dismiss,
        confirmTextResourceId = Res.string.lock_change_button,
        confirmText = if (isWorking) stringResource(Res.string.unlock_checking) else null,
        onConfirm = ::confirm,
        isConfirmEnabled = canConfirm() || isWorking,
        footerLeadingContent = {
            SideLink(Res.string.change_password_forgot) { dialogs.useRecoveryKey(dialog.container, toChange = true) }
        },
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordFieldRowList(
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
    val systemState = rememberSystemVaultUnlockState(dialogs, dialog.container, isConfirm = true)
    var useRecovery by remember(dialog.container.uuid) { mutableStateOf(false) }
    var typedKey by remember(dialog.container.uuid) { mutableStateOf(TextFieldValue("")) }
    var recoveryMessage by remember(dialog.container.uuid) { mutableStateOf<(@Composable () -> String)?>(null) }

    blocking?.let { return MessageDialog(dialogs, ActionbarIconPack.LockOff, Res.string.remove_encryption_title, dialog.container, it) }

    if (dialog.isRemoving) {
        // Its own title, as the encryption's progress: the question is answered
        return VaultDialogBox(
            icon = ActionbarIconPack.LockOff,
            title = Res.string.decrypting,
            titleArgument = dialog.container.name,
            dismissText = null,
            onDismiss = dialogs::dismiss,
            additionalContent = { ProgressLines(null, null, null) },
        )
    }
    val messages = mapOf(
        VaultAnswer.KeyFileDamaged to stringResource(Res.string.unlock_damaged, dialog.container.name),
        VaultAnswer.NewerFormat to stringResource(Res.string.unlock_newer, dialog.container.name),
        VaultAnswer.Unavailable to stringResource(Res.string.unlock_unavailable),
        VaultAnswer.FilesNotLocal to stringResource(Res.string.remove_encryption_files_not_local, dialog.container.name),
        VaultAnswer.ConflictsFirst to stringResource(Res.string.remove_encryption_conflicts_first, dialog.container.name),
    )

    fun askSystem() = systemState.launchVaultPrompt(
        scope = scope,
        ask = { reason -> dialogs.removeEncryptionWithSystem(dialog.container, reason) },
        onDone = {},
        onRefused = { va ->
            when (va) {
                VaultAnswer.NotThere -> Unit
                VaultAnswer.RowsDamaged -> blocking = damaged
                else -> blocking = messages[va] ?: damaged
            }
        },
    )

    fun canConfirm() = systemState.showPasswordField && values[0].isNotEmpty() && secondsLeft(dialogs, retryAt) == 0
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
        val recovery = when (val parsed = parseRecoveryKeyInput(typedKey.text)) {
            is RecoveryKeyParseResult.ParsedKey -> parsed.key
            is RecoveryKeyParseResult.Invalid -> {
                recoveryMessage = parsed.message
                return
            }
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

    VaultDialogBox(
        icon = ActionbarIconPack.LockOff,
        title = Res.string.remove_encryption_title,
        titleArgument = dialog.container.name,
        text = Res.string.remove_encryption_text,
        onDismiss = dialogs::dismiss,
        confirmTextResourceId = if (useRecovery || systemState.showPasswordField) Res.string.remove_encryption_button else null,
        isConfirmDestructive = true,
        onConfirm = if (useRecovery) ::confirmRecovery else ::confirm,
        isConfirmEnabled = if (useRecovery) canConfirmRecovery() else canConfirm(),
        footerLeadingContent = if (!useRecovery) {
            {
                SideLink(Res.string.unlock_use_recovery) {
                    useRecovery = true
                    systemState.systemError = null
                    systemState.staleMessage = null
                    isWrong = false
                    recoveryMessage = null
                }
            }
        } else null,
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (useRecovery) {
                    RecoveryKeyField(typedKey, onChange = { typedKey = it; recoveryMessage = null }, onDone = ::confirmRecovery)
                    ErrorLine(waitErrorText(recoveryMessage?.invoke(), seconds), room = listOf(wrongPasswordRoom()))
                } else {
                    SystemVaultUnlockSection(
                        state = systemState,
                        onAskSystem = ::askSystem,
                        passwordLabel = Res.string.lock_password,
                        values = values,
                        onPasswordChange = { if (seconds == 0) isWrong = false },
                        onDone = ::confirm,
                        passwordErrorText = systemState.staleMessage ?: waitText(isWrong, seconds) ?: systemState.systemError,
                    )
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
    val hasCount = done != null && total != null && total > 0
    return when (progress.stage) {
        RecoveryStage.ScanningLocal -> if (hasCount) stringResource(Res.string.recover_files_stage_local_count, done!!, total!!) else stringResource(Res.string.recover_files_stage_local)
        RecoveryStage.ScanningDrive -> if (hasCount) stringResource(Res.string.recover_files_stage_drive_count, done!!, total!!) else stringResource(Res.string.recover_files_stage_drive)
        RecoveryStage.CheckingDriveKeys -> stringResource(Res.string.recover_files_stage_keys)
        RecoveryStage.DownloadingFromDrive -> if (hasCount) stringResource(Res.string.recover_files_stage_downloading_count, done!!, total!!) else stringResource(Res.string.recover_files_stage_downloading)
        RecoveryStage.RecoveringFiles -> if (hasCount) stringResource(Res.string.recover_files_stage_recovering_count, done!!, total!!) else stringResource(Res.string.recover_files_stage_recovering)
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
            when (val parsed = parseRecoveryKeyInput(typedRecovery.text)) {
                is RecoveryKeyParseResult.ParsedKey -> listOf(parsed.key)
                is RecoveryKeyParseResult.Invalid -> {
                    errorText = parsed.message
                    return
                }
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

    VaultDialogBox(
        icon = ActionbarIconPack.AlertTriangle,
        title = Res.string.recover_files_title,
        titleArgument = dialog.container.name,
        text = Res.string.recover_files_intro,
        onDismiss = dialogs::dismiss,
        confirmTextResourceId = Res.string.recover_files_action,
        confirmText = if (dialog.isWorking) stringResource(Res.string.recover_files_working) else null,
        onConfirm = ::confirm,
        isConfirmEnabled = !scanning && !dialog.isWorking && damagedNames.isNotEmpty(),
        maxWidth = 480.dp,
        additionalContent = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (scanning) {
                    ProgressLines(line = recoveryProgressLabel(scanProgress), done = scanProgress.done, total = scanProgress.total)
                } else {
                    NoteLine(
                        if (damagedNames.isEmpty()) stringResource(Res.string.recover_files_none_damaged)
                        else stringResource(Res.string.recover_files_damaged_count, damagedNames.size),
                    )
                    NoteLine(
                        if (candidateKeyFiles.isNotEmpty()) stringResource(Res.string.recover_files_keys_found, candidateKeyFiles.size)
                        else stringResource(Res.string.recover_files_no_keys_found),
                    )
                }
                if (!scanning && damagedNames.isNotEmpty()) {
                    NoteeDialogTextField(
                        value = password,
                        onValueChange = { password = it; errorText = null },
                        label = stringResource(Res.string.recover_files_password_label),
                        enabled = !dialog.isWorking,
                        isPassword = true,
                        onEnter = ::confirm,
                    )
                    NoteeDialogTextField(
                        value = typedRecovery,
                        onValueChange = { typedRecovery = groupedKey(it); errorText = null },
                        label = stringResource(Res.string.recover_files_recovery_label),
                        enabled = !dialog.isWorking,
                        textStyle = NoteeStyle().copy(fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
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
                        onValueChange = { keyFileJson = it; errorText = null },
                        label = stringResource(Res.string.recover_files_key_json_label),
                        enabled = !dialog.isWorking,
                        singleLine = false,
                        textStyle = NoteeStyle().copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.text),
                        modifier = Modifier.heightIn(min = 64.dp, max = 110.dp),
                    )
                }
                if (!scanning && dialog.isWorking) {
                    val activeProgress = dialog.progress ?: RecoveryProgress(RecoveryStage.RecoveringFiles)
                    ProgressLines(line = recoveryProgressLabel(activeProgress), done = activeProgress.done, total = activeProgress.total)
                }
                ErrorLine(errorText?.invoke())
            }
        },
    )
}
