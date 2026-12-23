package com.melanoxy.noteelus.ui.components.items.lock

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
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
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.data.notes.lock.ResetOutcome
import com.melanoxy.noteelus.core.designsystem.components.NoteeDialogTextField
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Fingerprint
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_button
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.lock_cant_unlock
import com.melanoxy.noteelus.core.resources.lock_cant_unlock_text
import com.melanoxy.noteelus.core.resources.lock_cant_unlock_title
import com.melanoxy.noteelus.core.resources.lock_forgot
import com.melanoxy.noteelus.core.resources.lock_forgot_text
import com.melanoxy.noteelus.core.resources.lock_forgot_title
import com.melanoxy.noteelus.core.resources.lock_no_account_warning
import com.melanoxy.noteelus.core.resources.lock_other_account
import com.melanoxy.noteelus.core.resources.lock_password
import com.melanoxy.noteelus.core.resources.lock_reset_sign_in
import com.melanoxy.noteelus.core.resources.lock_reset_sign_in_text
import com.melanoxy.noteelus.core.resources.lock_sign_out
import com.melanoxy.noteelus.core.resources.lock_system_or
import com.melanoxy.noteelus.core.resources.lock_system_unavailable_locked
import com.melanoxy.noteelus.core.resources.lock_title
import com.melanoxy.noteelus.core.resources.lock_unlock
import com.melanoxy.noteelus.core.resources.lock_wait
import com.melanoxy.noteelus.core.resources.lock_wrong_password
import org.jetbrains.compose.resources.stringResource

// The whole window while the app is locked: the padlock, one password field, « Déverrouiller » and
// « Mot de passe oublié ? ». Nothing of the notes is composed under it
@Composable
fun LockScreen(appLock: AppLock, modifier: Modifier = Modifier) {
    val state by appLock.state.collectAsState()
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var wasWrong by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var isForgotOpen by remember { mutableStateOf(false) }
    var otherAccount by remember { mutableStateOf<String?>(null) }

    val isSystemOnly = !state.hasPassword && state.systemUnlock
    val fieldFocus = remember { FocusRequester() }

    // The system's prompt, when Réglages turned it on and the device can still verify. Read once
    // for this lock screen: a lock screen asks it by itself once, then only from its button
    val systemKind = remember(state.systemUnlock) { if (state.systemUnlock) appLock.systemKind() else null }
    val systemReason = systemKind?.let { stringResource(it.reason) }
    var isAskingSystem by remember { mutableStateOf(false) }
    fun askSystem() {
        val reason = systemReason ?: return
        if (isAskingSystem) return
        isAskingSystem = true
        scope.launch {
            try {
                appLock.unlockWithSystem(reason)
            } finally {
                isAskingSystem = false
            }
        }
    }
    // Asked once the window has the focus: a lock after a time away comes while the owner is in
    // another app, and the prompt must not show over it
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(systemKind) {
        if (systemKind == null) return@LaunchedEffect
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        askSystem()
    }

    // The seconds a wrong password still waits, counted down on the screen
    var secondsLeft by remember { mutableStateOf(0L) }
    LaunchedEffect(state.retryAtMillis) {
        while (true) {
            secondsLeft = (appLock.millisUntilRetry() + 999) / 1000
            if (secondsLeft == 0L) break
            delay(250)
        }
    }

    // Read when it acts, not when it was composed: Enter can come before the next frame
    fun canTry() = password.isNotEmpty() && secondsLeft == 0L && !isChecking
    fun tryToUnlock() {
        if (!canTry()) return
        val typed = password
        isChecking = true
        scope.launch {
            val result = appLock.unlock(typed)
            // The field never keeps a password that was tried
            password = ""
            isChecking = false
            wasWrong = result !is PasswordCheck.Right
            // The next try is typed at once, without a click back in the field
            if (wasWrong) runCatching { fieldFocus.requestFocus() }
        }
    }
    LaunchedEffect(state.hasPassword) {
        if (!state.hasPassword) return@LaunchedEffect
        try {
            fieldFocus.requestFocus()
        } catch (_: IllegalStateException) {
            // Not placed yet: the owner clicks in the field
        }
    }

    val scroll = rememberScrollState()
    // A wrong password shows its line: the screen goes down to the end, so that the unlock button
    // is not left at the keyboard's edge, with the way to a forgotten password under it
    LaunchedEffect(wasWrong) {
        if (wasWrong) {
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue)
        }
    }

    BoxWithConstraints(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        // With the keyboard up the room is short: the padlock's picture gives way
        val isCompact = maxHeight < 420.dp
        Column(
            Modifier.widthIn(max = 340.dp).fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!isCompact) Box(
                Modifier.size(72.dp)
                    .background(Notee.colors.cardBg, CircleShape)
                    .border(0.5.dp, Notee.colors.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Lock,
                    contentDescription = null,
                    tint = Notee.colors.icon,
                    modifier = Modifier.size(32.dp),
                )
            }
            if (!isCompact) Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(Res.string.lock_title),
                style = NoteeStyle().copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))

            if (isSystemOnly) {
                if (systemKind != null) {
                    Button(
                        onClick = { askSystem() },
                        enabled = !isAskingSystem,
                        shape = RoundedCornerShape(CornerShapeInSize),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(systemKind.buttonLabel), style = NoteeStyle().copy(fontWeight = FontWeight.Medium))
                    }
                } else {
                    Text(
                        text = stringResource(Res.string.lock_system_unavailable_locked),
                        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                TextButton(
                    onClick = { isForgotOpen = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Text(stringResource(Res.string.lock_cant_unlock), style = NoteeStyle())
                }
            } else {
                // Above the password, which stays the fallback under it
                if (systemKind != null) {
                    OutlinedButton(
                        onClick = { askSystem() },
                        enabled = !isAskingSystem,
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
                            tint = if (isAskingSystem) Notee.colors.textHint else Notee.colors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(systemKind.buttonLabel), style = NoteeStyle().copy(fontWeight = FontWeight.Medium, color = if (isAskingSystem) Notee.colors.textHint else Notee.colors.text))
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        HorizontalDivider(Modifier.weight(1f), thickness = 0.5.dp, color = Notee.colors.border)
                        Text(
                            text = stringResource(Res.string.lock_system_or),
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textHint),
                            modifier = Modifier.padding(horizontal = 10.dp),
                        )
                        HorizontalDivider(Modifier.weight(1f), thickness = 0.5.dp, color = Notee.colors.border)
                    }
                }

                NoteeDialogTextField(
                    value = password,
                    onValueChange = { password = it; wasWrong = false },
                    label = stringResource(Res.string.lock_password),
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { tryToUnlock() }),
                    onEnter = ::tryToUnlock,
                    modifier = Modifier.focusRequester(fieldFocus),
                )
                if (wasWrong) {
                    Text(
                        text = if (secondsLeft > 0) stringResource(Res.string.lock_wait, secondsLeft.toString())
                        else stringResource(Res.string.lock_wrong_password),
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.error),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { tryToUnlock() },
                    enabled = canTry(),
                    colors = ButtonDefaults.buttonColors(
                        // The grey of a selector's track, as the dialogs' button
                        disabledContainerColor = Notee.colors.insetBg,
                        disabledContentColor = Notee.colors.textHint,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(CornerShapeInSize),
                ) {
                    Text(stringResource(Res.string.lock_unlock))
                }
                TextButton(
                    onClick = { isForgotOpen = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Text(stringResource(Res.string.lock_forgot), style = NoteeStyle())
                }
            }

            // Signed out to reset the password: the way back in is the same account's sign-in
            state.resetEmail?.let { email ->
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.fillMaxWidth()
                        .background(Notee.colors.cardBg, RoundedCornerShape(10.dp))
                        .border(0.5.dp, Notee.colors.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.lock_reset_sign_in_text, email),
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                        textAlign = TextAlign.Center,
                    )
                    otherAccount?.let { other ->
                        Text(
                            text = stringResource(Res.string.lock_other_account, other),
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.error),
                            textAlign = TextAlign.Center,
                        )
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                val outcome = appLock.signInToReset()
                                otherAccount = (outcome as? ResetOutcome.OtherAccount)?.email
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Notee.colors.accent),
                    ) {
                        Text(stringResource(Res.string.lock_reset_sign_in), style = NoteeStyle().copy(fontWeight = FontWeight.Medium, color = Notee.colors.accent))
                    }
                }
            }
        }
    }

    if (isForgotOpen) {
        val account = state.accountEmail
        NoteeDialogBox(
            topCenterImageVector = ActionbarIconPack.Lock,
            dialogTitleResourceId = if (isSystemOnly) Res.string.lock_cant_unlock_title else Res.string.lock_forgot_title,
            // With no account there is nothing to sign in to: the dialog only says so
            dialogTextResourceId = when {
                account == null -> Res.string.lock_no_account_warning
                isSystemOnly -> Res.string.lock_cant_unlock_text
                else -> Res.string.lock_forgot_text
            },
            dialogTextArgument = account,
            dismissTextResourceId = if (account != null) Res.string.dialog_box_dismiss_button else null,
            onDismissRequest = { isForgotOpen = false },
            confirmTextResourceId = if (account != null) Res.string.lock_sign_out else Res.string.dialog_box_confirm_button,
            onConfirmation = {
                isForgotOpen = false
                if (account != null) scope.launch { appLock.signOutToReset() }
            },
            additionalButtonTextResourceId = null,
            onAdditionalButtonClicked = {},
            additionalContent = null,
        )
    }
}
