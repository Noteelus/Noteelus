package com.melanoxy.noteelus.feature.shell.space

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.lan.LanJoinResult
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.designsystem.components.NoteeDialogTextField
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAccentDots
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.common.getString
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_button
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.dialog_box_text_as_it_is
import com.melanoxy.noteelus.core.resources.lan_space_create_title
import com.melanoxy.noteelus.core.resources.lan_space_create_with_peer_subtitle
import com.melanoxy.noteelus.core.resources.lan_space_password_dialog_text
import com.melanoxy.noteelus.core.resources.lan_space_password_dialog_title
import com.melanoxy.noteelus.core.resources.lan_space_password_optional_label
import com.melanoxy.noteelus.core.resources.lan_space_password_optional_placeholder
import com.melanoxy.noteelus.core.resources.lan_space_peer_unreachable
import com.melanoxy.noteelus.core.resources.lan_space_remove_password
import com.melanoxy.noteelus.core.resources.lan_space_set_password_action
import com.melanoxy.noteelus.core.resources.lan_space_wrong_password
import com.melanoxy.noteelus.core.resources.lock_confirm_password
import com.melanoxy.noteelus.core.resources.lock_could_not_save
import com.melanoxy.noteelus.core.resources.lock_password
import com.melanoxy.noteelus.core.resources.lock_passwords_differ
import com.melanoxy.noteelus.core.resources.space_accent_default
import com.melanoxy.noteelus.core.resources.space_name_hint
import com.melanoxy.noteelus.core.resources.unlock_checking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun CreateLanSpaceDialog(
    initialName: String,
    peerName: String?,
    onDismiss: () -> Unit,
    onCreate: suspend (name: String, accentColor: AccentColor?, password: String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initialName) }
    var chosenColor by remember { mutableStateOf<AccentColor?>(null) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            password = ""
            confirmPassword = ""
        }
    }

    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { nameFocus.requestFocus() }
    }

    val trimmedName = name.trim()
    val hasPassword = password.isNotEmpty()
    val passwordsDiffer = hasPassword && confirmPassword.isNotEmpty() && password != confirmPassword
    val passwordsValid = !hasPassword || password == confirmPassword
    val canConfirm = !working && trimmedName.isNotEmpty() && passwordsValid

    fun submit() {
        if (!canConfirm) return
        working = true
        val chosenPwd = password.takeIf { it.isNotEmpty() }
        scope.launch {
            try {
                onCreate(trimmedName, chosenColor, chosenPwd)
            } finally {
                password = ""
                confirmPassword = ""
                working = false
            }
        }
    }

    val swatches = accentSwatches()
    val selectedIndex = chosenColor?.let { AccentColor.entries.indexOf(it) } ?: -1

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.LanWifi,
        dialogTitleResourceId = Res.string.lan_space_create_title,
        dialogTextResourceId = peerName?.let { Res.string.lan_space_create_with_peer_subtitle },
        dialogTextArgument = peerName,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = { if (!working) onDismiss() },
        confirmTextResourceId = Res.string.dialog_box_confirm_button,
        confirmText = if (working) stringResource(Res.string.unlock_checking) else null,
        onConfirmation = ::submit,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        isConfirmEnabled = canConfirm,
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NoteeDialogTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(Res.string.space_name_hint),
                    enabled = !working,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    onEnter = { if (!hasPassword && canConfirm) submit() },
                    modifier = Modifier.focusRequester(nameFocus),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isDefault = chosenColor == null
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isDefault) Notee.colors.menuLit else Color.Transparent)
                            .border(
                                0.5.dp,
                                if (isDefault) Notee.colors.accent else Notee.colors.border,
                                RoundedCornerShape(6.dp),
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(enabled = !working) { chosenColor = null }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.space_accent_default),
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = if (isDefault) FontWeight.Medium else FontWeight.Normal,
                                color = if (isDefault) Notee.colors.text else Notee.colors.textMuted,
                            ),
                        )
                    }
                    SettingsAccentDots(
                        swatches = swatches,
                        selectedIndex = selectedIndex,
                        onSelect = { idx ->
                            if (!working) {
                                val clicked = AccentColor.entries[idx]
                                chosenColor = if (chosenColor == clicked) null else clicked
                            }
                        },
                        selectedCustomHex = (chosenColor as? AccentColor.Custom)?.hex,
                        onSelectCustomHex = { hex ->
                            if (!working) {
                                val clicked = AccentColor.Custom(hex)
                                chosenColor = if (chosenColor == clicked) null else clicked
                            }
                        },
                    )
                }

                NoteeDialogTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        if (it.isEmpty()) confirmPassword = ""
                    },
                    label = stringResource(Res.string.lan_space_password_optional_label),
                    placeholder = stringResource(Res.string.lan_space_password_optional_placeholder),
                    enabled = !working,
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = if (hasPassword) ImeAction.Next else ImeAction.Done,
                    ),
                    onEnter = { if (!hasPassword && canConfirm) submit() },
                )

                if (hasPassword) {
                    NoteeDialogTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = stringResource(Res.string.lock_confirm_password),
                        enabled = !working,
                        isError = passwordsDiffer,
                        isPassword = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        onEnter = ::submit,
                    )
                    if (passwordsDiffer) {
                        Text(
                            text = stringResource(Res.string.lock_passwords_differ),
                            style = NoteeStyle().copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Normal,
                                color = Notee.colors.error,
                            ),
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
    )
}

@Composable
fun ManageLanSpacePasswordDialog(
    spaceName: String,
    currentlyProtected: Boolean,
    onDismiss: () -> Unit,
    onSavePassword: suspend (String) -> Boolean,
    onRemovePassword: suspend () -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            password = ""
            confirmPassword = ""
        }
    }

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    val differ = confirmPassword.isNotEmpty() && password != confirmPassword
    val canSave = !working && password.isNotEmpty() && password == confirmPassword

    fun submitSave() {
        if (!canSave) return
        working = true
        errorText = null
        val chosen = password
        scope.launch {
            val saved = try {
                onSavePassword(chosen)
            } finally {
                working = false
            }
            if (saved) {
                password = ""
                confirmPassword = ""
            } else {
                errorText = getString(Res.string.lock_could_not_save)
            }
        }
    }

    fun submitRemove() {
        if (working) return
        working = true
        errorText = null
        scope.launch {
            val removed = try {
                onRemovePassword()
            } finally {
                working = false
            }
            if (!removed) {
                errorText = getString(Res.string.lock_could_not_save)
            }
        }
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Lock,
        dialogTitleResourceId = Res.string.lan_space_password_dialog_title,
        dialogTextResourceId = Res.string.lan_space_password_dialog_text,
        dialogTextArgument = spaceName,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = { if (!working) onDismiss() },
        confirmTextResourceId = Res.string.lan_space_set_password_action,
        confirmText = if (working) stringResource(Res.string.unlock_checking) else null,
        onConfirmation = ::submitSave,
        additionalButtonTextResourceId = if (currentlyProtected) Res.string.lan_space_remove_password else null,
        onAdditionalButtonClicked = ::submitRemove,
        isConfirmEnabled = canSave,
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NoteeDialogTextField(
                    value = password,
                    onValueChange = { password = it; errorText = null },
                    label = stringResource(Res.string.lock_password),
                    enabled = !working,
                    isError = errorText != null,
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.focusRequester(firstFocus),
                )
                NoteeDialogTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it; errorText = null },
                    label = stringResource(Res.string.lock_confirm_password),
                    enabled = !working,
                    isError = differ || errorText != null,
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitSave() }),
                    onEnter = ::submitSave,
                )
                val reason = errorText ?: if (differ) stringResource(Res.string.lock_passwords_differ) else null
                if (reason != null) {
                    Text(
                        text = reason,
                        style = NoteeStyle().copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.error,
                        ),
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    )
}

@Composable
fun LanSpacePasswordPromptDialog(
    titleRes: StringResource,
    message: String,
    confirmTextRes: StringResource,
    dismissTextRes: StringResource,
    icon: ImageVector = ActionbarIconPack.Lock,
    onDismiss: () -> Unit,
    onSubmitPassword: suspend (String) -> LanJoinResult,
) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { password = "" }
    }

    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { fieldFocus.requestFocus() }
    }

    fun submit() {
        if (checking || password.isEmpty()) return
        checking = true
        errorText = null
        val attempt = password
        scope.launch {
            val result = try {
                onSubmitPassword(attempt)
            } finally {
                checking = false
            }
            when (result) {
                is LanJoinResult.Joined -> {
                    password = ""
                }
                LanJoinResult.WrongPassword -> {
                    password = ""
                    errorText = getString(Res.string.lan_space_wrong_password)
                }
                LanJoinResult.PeerUnreachable -> {
                    errorText = getString(Res.string.lan_space_peer_unreachable)
                }
                LanJoinResult.Failed -> {
                    errorText = getString(Res.string.lock_could_not_save)
                }
            }
        }
    }

    NoteeDialogBox(
        topCenterImageVector = icon,
        dialogTitleResourceId = titleRes,
        dialogTextResourceId = Res.string.dialog_box_text_as_it_is,
        dialogTextArgument = message,
        dismissTextResourceId = dismissTextRes,
        onDismissRequest = { if (!checking) onDismiss() },
        confirmTextResourceId = confirmTextRes,
        confirmText = if (checking) stringResource(Res.string.unlock_checking) else null,
        onConfirmation = ::submit,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        isConfirmEnabled = !checking && password.isNotEmpty(),
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NoteeDialogTextField(
                    value = password,
                    onValueChange = { password = it; errorText = null },
                    label = stringResource(Res.string.lock_password),
                    enabled = !checking,
                    isError = errorText != null,
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    onEnter = ::submit,
                    modifier = Modifier.focusRequester(fieldFocus),
                )
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = NoteeStyle().copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = Notee.colors.error,
                        ),
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    )
}
