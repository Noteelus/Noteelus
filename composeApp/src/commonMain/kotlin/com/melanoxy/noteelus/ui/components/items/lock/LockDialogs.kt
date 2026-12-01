package com.melanoxy.noteelus.ui.components.items.lock

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.PasswordCheck
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import com.melanoxy.noteelus.ui.components.items.NoteeDialogTextField
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Fingerprint
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.lock_account_reset_note
import noteelus.composeapp.generated.resources.lock_confirm_password
import noteelus.composeapp.generated.resources.lock_could_not_save
import noteelus.composeapp.generated.resources.lock_no_account_warning
import noteelus.composeapp.generated.resources.lock_password
import noteelus.composeapp.generated.resources.lock_passwords_differ
import noteelus.composeapp.generated.resources.lock_set_password
import noteelus.composeapp.generated.resources.lock_set_password_text
import noteelus.composeapp.generated.resources.lock_set_password_title
import noteelus.composeapp.generated.resources.lock_setup_password_optional_note
import noteelus.composeapp.generated.resources.lock_system_not_verified
import noteelus.composeapp.generated.resources.lock_system_or
import noteelus.composeapp.generated.resources.lock_wait
import noteelus.composeapp.generated.resources.lock_wrong_password
import org.jetbrains.compose.resources.StringResource
import com.melanoxy.noteelus.utils.getString
import org.jetbrains.compose.resources.stringResource

// The dialog of the first lock, which the padlock or Réglages ask for: when the device supports
// OS authentication and none is set yet, defaults to system auth with a switch to password;
// when adding a password later or without OS auth, shows the two password fields directly
@Composable
fun SetPasswordDialog(appLock: AppLock) {
    val state by appLock.state.collectAsState()
    val account = appLock.resetAccount
    val systemKind = remember(appLock) { appLock.availableSystemKind() }
    val canChooseSystem = systemKind != null && !state.systemUnlock
    val footnote = if (account != null) stringResource(Res.string.lock_account_reset_note, account)
    else stringResource(Res.string.lock_no_account_warning)

    if (!canChooseSystem) {
        LockPasswordDialog(
            title = Res.string.lock_set_password_title,
            text = Res.string.lock_set_password_text,
            labels = listOf(Res.string.lock_password, Res.string.lock_confirm_password),
            confirmText = Res.string.lock_set_password,
            lastTwoMustMatch = true,
            footnote = footnote,
            onDismiss = appLock::dismissPasswordRequest,
            onConfirm = { values ->
                if (appLock.setPassword(values[0], lockNow = state.locksOnceSet)) null else getString(Res.string.lock_could_not_save)
            },
        )
        return
    }

    val scope = rememberCoroutineScope()
    val methodName = stringResource(systemKind.methodName)
    val systemReason = stringResource(systemKind.reason)
    var useSystem by remember { mutableStateOf(true) }
    var isVerifying by remember { mutableStateOf(false) }
    var systemError by remember { mutableStateOf<String?>(null) }

    val values = remember { mutableStateListOf("", "") }
    DisposableEffect(Unit) { onDispose { for (index in values.indices) values[index] = "" } }
    var pwError by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    val differ = values[1].isNotEmpty() && values[1] != values[0]
    val hasPasswordInput = values[0].isNotEmpty() || values[1].isNotEmpty()

    fun canConfirm(): Boolean {
        if (isVerifying || isWorking) return false
        return if (hasPasswordInput) {
            values[0].isNotEmpty() && values[0] == values[1]
        } else {
            useSystem
        }
    }

    fun confirm() {
        if (!canConfirm()) return
        systemError = null
        pwError = null
        when {
            useSystem && hasPasswordInput -> {
                val chosen = values[0]
                isVerifying = true
                scope.launch {
                    val answer = try {
                        appLock.setPasswordAndSystemLock(chosen, systemReason, lockNow = state.locksOnceSet)
                    } finally {
                        isVerifying = false
                    }
                    if (answer == SystemAnswer.Verified) {
                        values[0] = ""
                        values[1] = ""
                    } else {
                        systemError = getString(Res.string.lock_system_not_verified)
                    }
                }
            }
            useSystem -> {
                isVerifying = true
                scope.launch {
                    val answer = try {
                        appLock.enableSystemLock(systemReason, lockNow = state.locksOnceSet)
                    } finally {
                        isVerifying = false
                    }
                    if (answer != SystemAnswer.Verified) {
                        systemError = getString(Res.string.lock_system_not_verified)
                    }
                }
            }
            else -> {
                val chosen = values[0]
                isWorking = true
                scope.launch {
                    val saved = appLock.setPassword(chosen, lockNow = state.locksOnceSet)
                    isWorking = false
                    if (saved) {
                        values[0] = ""
                        values[1] = ""
                    } else {
                        pwError = getString(Res.string.lock_could_not_save)
                        values[0] = ""
                        values[1] = ""
                    }
                }
            }
        }
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Lock,
        dialogTitleResourceId = Res.string.lock_set_password_title,
        dialogTextResourceId = Res.string.lock_set_password_text,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = appLock::dismissPasswordRequest,
        confirmTextResourceId = if (useSystem && !hasPasswordInput) systemKind.buttonLabel else Res.string.lock_set_password,
        onConfirmation = ::confirm,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        isConfirmEnabled = canConfirm(),
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LockPasswordFieldsContent(
                    labels = listOf(Res.string.lock_password, Res.string.lock_confirm_password),
                    values = values,
                    error = pwError ?: systemError,
                    differ = differ,
                    footnote = null,
                    onClearError = {
                        pwError = null
                        systemError = null
                    },
                    onConfirm = ::confirm,
                )
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    RoundedCornerCheckbox(
                        label = stringResource(systemKind.switchLabel),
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
                    Text(
                        text = stringResource(Res.string.lock_setup_password_optional_note, methodName),
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    text = footnote,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}

@Composable
private fun LockPasswordFieldsContent(
    labels: List<StringResource>,
    values: SnapshotStateList<String>,
    error: String?,
    differ: Boolean,
    footnote: String?,
    onClearError: () -> Unit,
    onConfirm: () -> Unit,
) {
    val firstField = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            firstField.requestFocus()
        } catch (_: IllegalStateException) {
            // The dialog is not placed yet
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { index, label ->
            val isLast = index == labels.lastIndex
            NoteeDialogTextField(
                value = values[index],
                onValueChange = { values[index] = it; onClearError() },
                label = stringResource(label),
                isPassword = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                    imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                onEnter = if (isLast) onConfirm else null,
                modifier = if (index == 0) Modifier.focusRequester(firstField) else Modifier,
            )
        }
        val reason = error ?: if (differ) stringResource(Res.string.lock_passwords_differ) else null
        if (reason != null) {
            Text(
                text = reason,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.error),
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (footnote != null) {
            Text(
                text = footnote,
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// What a password check that failed says, with the seconds the next try waits
suspend fun lockCheckMessage(result: PasswordCheck, appLock: AppLock): String? = when (result) {
    PasswordCheck.Right -> null
    else -> {
        val seconds = (appLock.millisUntilRetry() + 999) / 1000
        if (seconds > 0) getString(Res.string.lock_wait, seconds.toString()) else getString(Res.string.lock_wrong_password)
    }
}

// A dialog of the lock in the app's dialog style: password fields, typed hidden, then the button.
// onConfirm gives what to say when it could not be done, null once it is; the fields are emptied
// after each try, so no password stays on the screen
@Composable
fun LockPasswordDialog(
    title: StringResource,
    text: StringResource?,
    labels: List<StringResource>,
    confirmText: StringResource,
    lastTwoMustMatch: Boolean,
    onDismiss: () -> Unit,
    onConfirm: suspend (List<String>) -> String?,
    footnote: String? = null,
    isConfirmDestructive: Boolean = false,
    headerContent: (@Composable () -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val values = remember { mutableStateListOf(*Array(labels.size) { "" }) }
    var error by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }

    val last = values.lastOrNull().orEmpty()
    val beforeLast = values.getOrNull(values.size - 2).orEmpty()
    val differ = lastTwoMustMatch && last.isNotEmpty() && last != beforeLast
    // Read when it acts, not when it was composed: Enter can come before the next frame
    fun canConfirm(): Boolean {
        val typed = values.toList()
        val mismatch = lastTwoMustMatch && typed.size >= 2 && typed[typed.size - 1] != typed[typed.size - 2]
        return typed.all { it.isNotEmpty() } && !mismatch && !isWorking
    }

    fun confirm() {
        if (!canConfirm()) return
        val typed = values.toList()
        isWorking = true
        scope.launch {
            val failure = onConfirm(typed)
            isWorking = false
            if (failure != null) {
                error = failure
                for (index in values.indices) values[index] = ""
            }
        }
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Lock,
        dialogTitleResourceId = title,
        dialogTextResourceId = text,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = confirmText,
        isConfirmDestructive = isConfirmDestructive,
        onConfirmation = { confirm() },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        isConfirmEnabled = canConfirm(),
        additionalContent = {
            val fields = @Composable {
                LockPasswordFieldsContent(
                    labels = labels,
                    values = values,
                    error = error,
                    differ = differ,
                    footnote = footnote,
                    onClearError = { error = null },
                    onConfirm = ::confirm,
                )
            }
            if (headerContent != null) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    headerContent()
                    fields()
                }
            } else {
                fields()
            }
        },
    )
}

// A button asking the OS to verify the user (Touch ID / Windows Hello / fingerprint), primary when
// system-only or outlined when a password field is also shown
@Composable
internal fun SystemUnlockActionButton(
    kind: SystemUnlockKind,
    isPrimary: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit,
) {
    if (isPrimary) {
        Button(
            onClick = onClick,
            enabled = !isBusy,
            shape = RoundedCornerShape(CornerShapeInSize),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = ActionbarIconPack.Fingerprint,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(kind.buttonLabel), style = NoteeStyle().copy(fontWeight = FontWeight.Medium))
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = !isBusy,
            shape = RoundedCornerShape(CornerShapeInSize),
            border = BorderStroke(0.5.dp, Notee.colors.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Notee.colors.cardBg,
                contentColor = Notee.colors.text,
                disabledContainerColor = Notee.colors.cardBg,
                disabledContentColor = Notee.colors.textHint,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = ActionbarIconPack.Fingerprint,
                contentDescription = null,
                tint = if (isBusy) Notee.colors.textHint else Notee.colors.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(kind.buttonLabel), style = NoteeStyle().copy(fontWeight = FontWeight.Medium, color = if (isBusy) Notee.colors.textHint else Notee.colors.text))
        }
    }
}

@Composable
internal fun SystemOrDivider() {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), thickness = 0.5.dp, color = Notee.colors.border)
        Text(
            text = stringResource(Res.string.lock_system_or),
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textHint),
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        HorizontalDivider(Modifier.weight(1f), thickness = 0.5.dp, color = Notee.colors.border)
    }
}
