package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Eye
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.EyeOff
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_crop_cancel
import com.melanoxy.noteelus.core.resources.comic_hidden_change_password_title
import com.melanoxy.noteelus.core.resources.comic_hidden_remove_password_hint
import com.melanoxy.noteelus.core.resources.comic_hidden_remove_password_title
import com.melanoxy.noteelus.core.resources.comic_hidden_setup_password_hint
import com.melanoxy.noteelus.core.resources.comic_hidden_setup_password_title
import com.melanoxy.noteelus.core.resources.comic_hidden_system_reason_mac
import com.melanoxy.noteelus.core.resources.comic_hidden_system_reason_other
import com.melanoxy.noteelus.core.resources.comic_hidden_unlock_subtitle
import com.melanoxy.noteelus.core.resources.comic_hidden_unlock_title
import com.melanoxy.noteelus.core.resources.lock_change_button
import com.melanoxy.noteelus.core.resources.lock_confirm_password
import com.melanoxy.noteelus.core.resources.lock_could_not_save
import com.melanoxy.noteelus.core.resources.lock_current_password
import com.melanoxy.noteelus.core.resources.lock_new_password
import com.melanoxy.noteelus.core.resources.lock_password
import com.melanoxy.noteelus.core.resources.lock_passwords_differ
import com.melanoxy.noteelus.core.resources.lock_remove_button
import com.melanoxy.noteelus.core.resources.lock_set_password
import com.melanoxy.noteelus.core.resources.lock_unlock
import com.melanoxy.noteelus.core.resources.lock_wait
import com.melanoxy.noteelus.core.resources.lock_wrong_password
import com.melanoxy.noteelus.data.notes.lock.ComicHiddenLock
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.data.notes.lock.SystemAnswer
import com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind
import com.melanoxy.noteelus.feature.shell.lock.buttonLabel
import com.melanoxy.noteelus.feature.shell.lock.methodName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

enum class ComicHiddenPasswordDialogMode {
    Setup,
    Change,
    Remove,
}

internal fun SystemUnlockKind.hiddenReasonRes(): StringResource = when (this) {
    SystemUnlockKind.TouchId, SystemUnlockKind.MacPassword -> Res.string.comic_hidden_system_reason_mac
    SystemUnlockKind.WindowsHello, SystemUnlockKind.FaceId, SystemUnlockKind.IosTouchId, SystemUnlockKind.Phone ->
        Res.string.comic_hidden_system_reason_other
}

@Composable
internal fun ComicHiddenUnlockDialog(
    lock: ComicHiddenLock,
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit,
    preloadedSystemKind: SystemUnlockKind? = null,
    isSystemKindKnown: Boolean = false,
) {
    val colors = Notee.colors
    val scope = rememberCoroutineScope()
    val state by lock.state.collectAsState()
    var systemKind by remember(lock, isSystemKindKnown, preloadedSystemKind) {
        mutableStateOf(if (isSystemKindKnown) preloadedSystemKind else null)
    }
    var systemKindResolved by remember(lock, isSystemKindKnown) {
        mutableStateOf(isSystemKindKnown)
    }
    LaunchedEffect(lock, isSystemKindKnown) {
        if (!isSystemKindKnown) {
            systemKind = withContext(IoDispatcher) { lock.availableSystemKind() }
            systemKindResolved = true
        }
    }
    val showSystemButton = systemKind != null && state.systemUnlockEnabled
    val reasonText = systemKind?.let { stringResource(it.hiddenReasonRes()) }.orEmpty()

    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var waitSeconds by remember { mutableLongStateOf(0L) }
    var triedAutoBiometric by remember { mutableStateOf(false) }

    val wrongPasswordMsg = stringResource(Res.string.lock_wrong_password)
    val shape = RoundedCornerShape(14.dp)

    LaunchedEffect(state.retryAtMillis) {
        while (true) {
            val ms = lock.millisUntilRetry()
            if (ms <= 0L) {
                waitSeconds = 0L
                break
            }
            waitSeconds = (ms + 999L) / 1000L
            delay(250L)
        }
    }

    LaunchedEffect(systemKindResolved, showSystemButton, reasonText) {
        if (systemKindResolved && showSystemButton && !triedAutoBiometric) {
            triedAutoBiometric = true
            isBusy = true
            val answer = lock.unlockWithSystem(reasonText)
            isBusy = false
            if (answer == SystemAnswer.Verified) {
                onUnlocked()
            } else if (!state.hasPassword && answer == SystemAnswer.Cancelled) {
                onDismiss()
            }
        }
    }

    val submitPassword: () -> Unit = {
        if (!isBusy && password.isNotEmpty() && waitSeconds == 0L) {
            isBusy = true
            errorText = null
            scope.launch {
                val res = lock.unlockWithPassword(password)
                isBusy = false
                when (res) {
                    PasswordCheck.Right -> onUnlocked()
                    is PasswordCheck.Wrong -> errorText = wrongPasswordMsg
                    is PasswordCheck.Waiting -> Unit
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 420.dp)
                .clip(shape)
                .background(colors.cardBg)
                .border(1.dp, colors.cardBorder, shape)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = ComicEyeOffIcon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(Res.string.comic_hidden_unlock_title),
                    color = colors.text,
                    style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                )
            }

            Text(
                text = stringResource(Res.string.comic_hidden_unlock_subtitle),
                color = colors.textMuted,
                style = NoteeStyle().copy(fontSize = 12.5.sp),
            )

            val resolvedKind = systemKind
            if (showSystemButton && resolvedKind != null) {
                OutlinedButton(
                    onClick = {
                        if (!isBusy) {
                            isBusy = true
                            errorText = null
                            scope.launch {
                                val answer = lock.unlockWithSystem(reasonText)
                                isBusy = false
                                if (answer == SystemAnswer.Verified) {
                                    onUnlocked()
                                }
                            }
                        }
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(CornerShapeInSize),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(resolvedKind.buttonLabel),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }

            if (state.hasPassword) {
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorText = null
                    },
                    label = { Text(stringResource(Res.string.lock_password)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitPassword() }),
                    trailingIcon = {
                        NoteeIconButton(
                            icon = if (showPassword) ActionbarIconPack.EyeOff else ActionbarIconPack.Eye,
                            onClick = { showPassword = !showPassword },
                            tooltip = null,
                            size = 30.dp,
                            iconSize = 16.dp,
                            tint = colors.textMuted,
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val shownError = when {
                waitSeconds > 0L -> stringResource(Res.string.lock_wait, waitSeconds.toString())
                errorText != null -> errorText
                else -> null
            }
            if (shownError != null) {
                Text(
                    text = shownError,
                    color = colors.error,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(Res.string.comic_crop_cancel),
                        color = colors.textMuted,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    )
                }
                if (state.hasPassword) {
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = submitPassword,
                        enabled = !isBusy && password.isNotEmpty() && waitSeconds == 0L,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        shape = RoundedCornerShape(CornerShapeInSize),
                    ) {
                        Text(
                            text = stringResource(Res.string.lock_unlock),
                            color = colors.onAccent,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ComicHiddenPasswordDialog(
    mode: ComicHiddenPasswordDialogMode,
    lock: ComicHiddenLock,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit,
    preloadedSystemKind: SystemUnlockKind? = null,
    isSystemKindKnown: Boolean = false,
) {
    val colors = Notee.colors
    val scope = rememberCoroutineScope()
    var systemKind by remember(lock, isSystemKindKnown, preloadedSystemKind) {
        mutableStateOf(if (isSystemKindKnown) preloadedSystemKind else null)
    }
    LaunchedEffect(lock, isSystemKindKnown) {
        if (!isSystemKindKnown) {
            systemKind = withContext(IoDispatcher) { lock.availableSystemKind() }
        }
    }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val wrongPasswordMsg = stringResource(Res.string.lock_wrong_password)
    val passwordsDifferMsg = stringResource(Res.string.lock_passwords_differ)
    val couldNotSaveMsg = stringResource(Res.string.lock_could_not_save)
    val shape = RoundedCornerShape(14.dp)

    val titleRes = when (mode) {
        ComicHiddenPasswordDialogMode.Setup -> Res.string.comic_hidden_setup_password_title
        ComicHiddenPasswordDialogMode.Change -> Res.string.comic_hidden_change_password_title
        ComicHiddenPasswordDialogMode.Remove -> Res.string.comic_hidden_remove_password_title
    }
    val actionRes = when (mode) {
        ComicHiddenPasswordDialogMode.Setup -> Res.string.lock_set_password
        ComicHiddenPasswordDialogMode.Change -> Res.string.lock_change_button
        ComicHiddenPasswordDialogMode.Remove -> Res.string.lock_remove_button
    }

    val submit: () -> Unit = lambda@{
        if (!isBusy) {
            when (mode) {
                ComicHiddenPasswordDialogMode.Setup -> {
                    if (newPassword.isEmpty()) return@lambda
                    if (newPassword != confirmPassword) {
                        errorText = passwordsDifferMsg
                        return@lambda
                    }
                    isBusy = true
                    errorText = null
                    scope.launch {
                        val ok = lock.setPassword(newPassword)
                        isBusy = false
                        if (ok) onSuccess() else errorText = couldNotSaveMsg
                    }
                }
                ComicHiddenPasswordDialogMode.Change -> {
                    if (currentPassword.isEmpty() || newPassword.isEmpty()) return@lambda
                    if (newPassword != confirmPassword) {
                        errorText = passwordsDifferMsg
                        return@lambda
                    }
                    isBusy = true
                    errorText = null
                    scope.launch {
                        val res = lock.changePassword(currentPassword, newPassword)
                        isBusy = false
                        when (res) {
                            PasswordCheck.Right -> onSuccess()
                            is PasswordCheck.Wrong -> errorText = wrongPasswordMsg
                            is PasswordCheck.Waiting -> errorText = wrongPasswordMsg
                        }
                    }
                }
                ComicHiddenPasswordDialogMode.Remove -> {
                    if (currentPassword.isEmpty()) return@lambda
                    isBusy = true
                    errorText = null
                    scope.launch {
                        val res = lock.removePassword(currentPassword)
                        isBusy = false
                        when (res) {
                            PasswordCheck.Right -> onSuccess()
                            is PasswordCheck.Wrong -> errorText = wrongPasswordMsg
                            is PasswordCheck.Waiting -> errorText = wrongPasswordMsg
                        }
                    }
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 440.dp)
                .clip(shape)
                .background(colors.cardBg)
                .border(1.dp, colors.cardBorder, shape)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                color = colors.text,
                style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            )

            when (mode) {
                ComicHiddenPasswordDialogMode.Setup -> Text(
                    text = stringResource(Res.string.comic_hidden_setup_password_hint),
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = 12.5.sp),
                )
                ComicHiddenPasswordDialogMode.Remove -> {
                    val resolvedKind = systemKind
                    if (resolvedKind != null) {
                        Text(
                            text = stringResource(Res.string.comic_hidden_remove_password_hint, stringResource(resolvedKind.methodName)),
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 12.5.sp),
                        )
                    }
                }
                ComicHiddenPasswordDialogMode.Change -> Unit
            }

            if (mode == ComicHiddenPasswordDialogMode.Change || mode == ComicHiddenPasswordDialogMode.Remove) {
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it; errorText = null },
                    label = { Text(stringResource(Res.string.lock_current_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (mode == ComicHiddenPasswordDialogMode.Remove) ImeAction.Done else ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (mode == ComicHiddenPasswordDialogMode.Remove) submit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (mode == ComicHiddenPasswordDialogMode.Setup || mode == ComicHiddenPasswordDialogMode.Change) {
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it; errorText = null },
                    label = {
                        Text(
                            stringResource(
                                if (mode == ComicHiddenPasswordDialogMode.Setup) Res.string.lock_password
                                else Res.string.lock_new_password,
                            )
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it; errorText = null },
                    label = { Text(stringResource(Res.string.lock_confirm_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    color = colors.error,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                )
            }

            val canSubmit = when (mode) {
                ComicHiddenPasswordDialogMode.Setup -> newPassword.isNotEmpty() && confirmPassword.isNotEmpty()
                ComicHiddenPasswordDialogMode.Change -> currentPassword.isNotEmpty() && newPassword.isNotEmpty() && confirmPassword.isNotEmpty()
                ComicHiddenPasswordDialogMode.Remove -> currentPassword.isNotEmpty()
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(Res.string.comic_crop_cancel),
                        color = colors.textMuted,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = submit,
                    enabled = !isBusy && canSubmit,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (mode == ComicHiddenPasswordDialogMode.Remove) colors.error else colors.accent,
                    ),
                    shape = RoundedCornerShape(CornerShapeInSize),
                ) {
                    Text(
                        text = stringResource(actionRes),
                        color = colors.onAccent,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}
