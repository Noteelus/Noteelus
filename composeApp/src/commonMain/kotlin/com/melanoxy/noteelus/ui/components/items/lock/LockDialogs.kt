package com.melanoxy.noteelus.ui.components.items.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.PasswordCheck
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeKeysTextFieldDefaults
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
import noteelus.composeapp.generated.resources.lock_wait
import noteelus.composeapp.generated.resources.lock_wrong_password
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

// The dialog of the first password, which the padlock or Réglages ask for: the two fields, a button
// that waits until they match and says why when they do not, and what a forgotten one would mean
@Composable
fun SetPasswordDialog(appLock: AppLock) {
    val state by appLock.state.collectAsState()
    val account = appLock.resetAccount
    LockPasswordDialog(
        title = Res.string.lock_set_password_title,
        text = Res.string.lock_set_password_text,
        labels = listOf(Res.string.lock_password, Res.string.lock_confirm_password),
        confirmText = Res.string.lock_set_password,
        lastTwoMustMatch = true,
        footnote = if (account != null) stringResource(Res.string.lock_account_reset_note, account)
        else stringResource(Res.string.lock_no_account_warning),
        onDismiss = appLock::dismissPasswordRequest,
        onConfirm = { values ->
            if (appLock.setPassword(values[0], lockNow = state.locksOnceSet)) null else getString(Res.string.lock_could_not_save)
        },
    )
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

    val firstField = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            firstField.requestFocus()
        } catch (_: IllegalStateException) {
            // The dialog is not placed yet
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
        onConfirmation = { confirm() },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        isConfirmEnabled = canConfirm(),
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                labels.forEachIndexed { index, label ->
                    val isLast = index == labels.lastIndex
                    OutlinedTextField(
                        value = values[index],
                        onValueChange = { values[index] = it; error = null },
                        label = { Text(stringResource(label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false,
                            imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onDone = { confirm() }),
                        colors = NoteeKeysTextFieldDefaults.colors(),
                        modifier = Modifier.fillMaxWidth()
                            .then(if (index == 0) Modifier.focusRequester(firstField) else Modifier)
                            // Enter in the last field confirms, as Done does on a phone
                            .onPreviewKeyEvent { event ->
                                if (isLast && event.key == Key.Enter && event.type == KeyEventType.KeyDown) {
                                    confirm()
                                    true
                                } else {
                                    false
                                }
                            },
                    )
                }
                val reason = error ?: if (differ) stringResource(Res.string.lock_passwords_differ) else null
                if (reason != null) {
                    Text(
                        text = reason,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.error),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (footnote != null) {
                    Text(
                        text = footnote,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    )
}
