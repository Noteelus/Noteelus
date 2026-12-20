package com.melanoxy.noteelus.ui.components.items.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.cipher.RecoveryKey
import com.melanoxy.noteelus.data.cipher.RecoveryKeyReading
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import com.melanoxy.noteelus.data.vault.SystemVaultAnswer
import com.melanoxy.noteelus.data.vault.VaultAnswer
import com.melanoxy.noteelus.ui.components.items.NoteeDialogTextField
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import com.melanoxy.noteelus.ui.components.items.lock.SystemOrDivider
import com.melanoxy.noteelus.ui.components.items.lock.SystemUnlockActionButton
import com.melanoxy.noteelus.ui.components.items.lock.containerReason
import com.melanoxy.noteelus.ui.components.items.lock.methodName
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Key as KeyIcon
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.container_system_other_devices_note
import noteelus.composeapp.generated.resources.container_system_other_method
import noteelus.composeapp.generated.resources.container_system_remember
import noteelus.composeapp.generated.resources.container_system_stale
import noteelus.composeapp.generated.resources.container_try_again_in
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.encrypt_continue
import noteelus.composeapp.generated.resources.lock_passwords_differ
import noteelus.composeapp.generated.resources.lock_system_not_verified
import noteelus.composeapp.generated.resources.lock_wait
import noteelus.composeapp.generated.resources.lock_wrong_password
import noteelus.composeapp.generated.resources.recovery_copy
import noteelus.composeapp.generated.resources.recovery_enter_label
import noteelus.composeapp.generated.resources.recovery_group_wrong
import noteelus.composeapp.generated.resources.recovery_kept
import noteelus.composeapp.generated.resources.recovery_print
import noteelus.composeapp.generated.resources.recovery_save
import noteelus.composeapp.generated.resources.recovery_text
import noteelus.composeapp.generated.resources.recovery_title
import noteelus.composeapp.generated.resources.recovery_wrong_length
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// The password fields as the app lock's dialogs draw them, typed hidden, the first one focused.
// Enter in the last one confirms, Tab goes from one to the next. Their texts live in the dialog only:
// the vault is given a copy in a char array, wiped once it answered
@Composable
internal fun PasswordFieldRowList(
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

@Composable
internal fun VaultDialogBox(
    icon: ImageVector,
    title: StringResource,
    titleArgument: String? = null,
    text: StringResource? = null,
    textArgument: String? = null,
    headerIconTint: Color? = null,
    dismissText: StringResource? = Res.string.dialog_box_dismiss_button,
    onDismiss: () -> Unit,
    confirmTextResourceId: StringResource? = null,
    confirmText: String? = null,
    onConfirm: () -> Unit = {},
    isConfirmEnabled: Boolean = true,
    isConfirmDestructive: Boolean = false,
    maxWidth: Dp = 420.dp,
    footerLeadingContent: (@Composable () -> Unit)? = null,
    additionalContent: (@Composable () -> Unit)? = null,
) {
    NoteeDialogBox(
        topCenterImageVector = icon,
        headerIconTint = headerIconTint,
        dialogTitleResourceId = title,
        dialogTitleArgument = titleArgument,
        dialogTextResourceId = text,
        dialogTextArgument = textArgument,
        dismissTextResourceId = dismissText,
        onDismissRequest = onDismiss,
        confirmTextResourceId = confirmTextResourceId,
        confirmText = confirmText,
        onConfirmation = onConfirm,
        isConfirmEnabled = isConfirmEnabled,
        isConfirmDestructive = isConfirmDestructive,
        maxWidth = maxWidth,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        footerLeadingContent = footerLeadingContent,
        additionalContent = additionalContent,
    )
}

// What went wrong, in the error's red, under the fields. Its room is kept whether it says
// anything or not: a line that came and went moved the dialog's whole content by its height (the
// Pixel pass, 14 November). room holds every text the line may show here; the tallest of them,
// laid out at the dialog's width and not drawn, is the room kept, one line at least
@Composable
internal fun ErrorLine(text: String?, room: List<String> = emptyList()) {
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
internal fun wrongPasswordRoom(): String = stringResource(Res.string.lock_wait, "120")

// A quiet line under the fields, as the lock's footnote
@Composable
internal fun NoteLine(text: String) {
    Text(
        text = text,
        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
        textAlign = TextAlign.Start,
        modifier = Modifier.fillMaxWidth(),
    )
}

// « Utiliser la clé de secours », « Mot de passe oublié ? »: a compact link in the accent
@Composable
internal fun SideLink(text: StringResource, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isHovered) Notee.colors.menuLit else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(stringResource(text), style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent))
    }
}

// A bar and what it counts, for the steps that run
@Composable
internal fun ProgressLines(line: String?, done: Int?, total: Int?) {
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
internal fun secondsUntil(dialogs: ContainerDialogs, retryAtMillis: Long?): Int {
    var seconds by remember(retryAtMillis) { mutableStateOf(secondsLeft(dialogs, retryAtMillis)) }
    LaunchedEffect(retryAtMillis) {
        while (seconds > 0) {
            delay(250)
            seconds = secondsLeft(dialogs, retryAtMillis)
        }
    }
    return seconds
}

internal fun secondsLeft(dialogs: ContainerDialogs, retryAtMillis: Long?): Int =
    retryAtMillis?.let { ((it - dialogs.nowMillis() + 999) / 1000).toInt().coerceAtLeast(0) } ?: 0

// What a wrong password says: « Mot de passe incorrect. » once it may be typed again, with the
// seconds left until then
@Composable
internal fun wrongPasswordText(seconds: Int): String =
    if (seconds > 0) stringResource(Res.string.lock_wait, seconds.toString()) else stringResource(Res.string.lock_wrong_password)

// Under a password's field: the wrong password just typed, or the wait an earlier dialog left
@Composable
internal fun waitText(isWrong: Boolean, seconds: Int): String? = when {
    isWrong -> wrongPasswordText(seconds)
    seconds > 0 -> stringResource(Res.string.container_try_again_in, seconds.toString())
    else -> null
}

@Composable
internal fun waitErrorText(shownMessage: String?, seconds: Int, separator: String = " "): String? =
    if (seconds > 0) listOfNotNull(shownMessage, stringResource(Res.string.container_try_again_in, seconds.toString())).joinToString(separator)
    else shownMessage

internal fun SnapshotStateList<String>.empty() {
    for (index in indices) this[index] = ""
}

// Two new passwords that match and are non-empty
internal fun newPasswordsAreGood(first: String, second: String): Boolean =
    first.isNotEmpty() && first == second

@Composable
internal fun newPasswordProblem(first: String, second: String): String? =
    if (second.isNotEmpty() && first != second) stringResource(Res.string.lock_passwords_differ) else null

// A dialog that only says why it cannot go on, with Annuler alone
@Composable
internal fun MessageDialog(dialogs: ContainerDialogs, icon: ImageVector, title: StringResource, container: ContainerEntity, message: String) {
    VaultDialogBox(
        icon = icon,
        headerIconTint = containerSwatchOf(container.color),
        title = title,
        titleArgument = container.name,
        onDismiss = dialogs::dismiss,
        additionalContent = { Text(message, textAlign = TextAlign.Start, style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted), modifier = Modifier.fillMaxWidth()) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecoveryKeyDisplayDialog(
    dialogs: ContainerDialogs,
    container: ContainerEntity,
    containerName: String,
    containerColor: ContainerColor,
    shown: String,
    onConfirm: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var isKept by remember { mutableStateOf(false) }
    VaultDialogBox(
        icon = ActionbarIconPack.KeyIcon,
        headerIconTint = containerSwatchOf(containerColor),
        title = Res.string.recovery_title,
        text = Res.string.recovery_text,
        textArgument = containerName,
        onDismiss = dialogs::dismiss,
        confirmTextResourceId = Res.string.encrypt_continue,
        onConfirm = { if (isKept) onConfirm() },
        isConfirmEnabled = isKept,
        additionalContent = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.Start) {
                RecoveryKeyBlock(shown)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.Start), modifier = Modifier.fillMaxWidth()) {
                    if (dialogs.clipboard != null) KeyAction(Res.string.recovery_copy) { dialogs.copyRecoveryKey(shown) }
                    KeyAction(Res.string.recovery_save) { scope.launch { dialogs.saveRecoveryKey(container, shown) } }
                    if (dialogs.printer != null) KeyAction(Res.string.recovery_print) { scope.launch { dialogs.printRecoveryKey(container, shown) } }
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

@Composable
internal fun SystemRememberCheckboxBlock(
    methodName: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showOtherDevicesNote: Boolean = true,
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        RoundedCornerCheckbox(
            label = stringResource(Res.string.container_system_remember, methodName),
            isChecked = checked,
            size = 18f,
            checkedColor = Notee.colors.accent,
            backgroundColor = Notee.colors.dialogBg,
            onValueChange = onCheckedChange,
        )
    }
    if (showOtherDevicesNote && checked) {
        NoteLine(stringResource(Res.string.container_system_other_devices_note))
    }
}

internal class SystemEnrollState(
    val systemKind: SystemUnlockKind?,
    val methodName: String?,
    val systemReason: String?,
    val notVerifiedText: String,
) {
    var useSystem by mutableStateOf(systemKind != null)
    var systemError by mutableStateOf<String?>(null)
}

@Composable
internal fun rememberSystemEnrollState(
    dialogs: ContainerDialogs,
    containerName: String,
    key: Any?,
): SystemEnrollState {
    val systemKind = remember(key) { dialogs.vault.systemKind() }
    val methodName = systemKind?.let { stringResource(it.methodName) }
    val systemReason = systemKind?.let { stringResource(it.containerReason(isConfirm = true), containerName) }
    val notVerifiedText = stringResource(Res.string.lock_system_not_verified)
    return remember(key, systemKind, methodName, systemReason, notVerifiedText) {
        SystemEnrollState(systemKind, methodName, systemReason, notVerifiedText)
    }
}

@Composable
internal fun ColumnScope.NewPasswordWithSystemSection(
    labels: List<StringResource>,
    values: SnapshotStateList<String>,
    isEnabled: Boolean,
    enroll: SystemEnrollState,
    onDone: () -> Unit,
) {
    PasswordFieldRowList(labels, values, onChange = { enroll.systemError = null }, onDone = onDone, isEnabled = isEnabled)
    ErrorLine(
        newPasswordProblem(values[0], values[1]) ?: enroll.systemError,
        room = listOf(stringResource(Res.string.lock_passwords_differ), enroll.notVerifiedText),
    )
    if (enroll.systemKind != null && enroll.methodName != null) {
        SystemRememberCheckboxBlock(
            methodName = enroll.methodName,
            checked = enroll.useSystem,
            onCheckedChange = { enroll.useSystem = it; enroll.systemError = null },
        )
    }
}

internal suspend fun <T> ContainerDialogs.withPasswords(values: SnapshotStateList<String>, block: suspend (List<CharArray>) -> T): T {
    val chars = values.map { it.toCharArray() }
    return inTheAppsScope {
        try {
            block(chars)
        } finally {
            chars.forEach { it.fill(' ') }
        }
    }
}

internal suspend fun submitNewPasswordWithOptionalSystem(
    dialogs: ContainerDialogs,
    values: SnapshotStateList<String>,
    enroll: SystemEnrollState,
    onSystemPrompt: suspend (CharArray, String) -> SystemAnswer,
    onPasswordOnly: suspend (CharArray) -> Unit,
): String? {
    if (enroll.systemKind != null && enroll.useSystem) {
        val reason = enroll.systemReason ?: return null
        val answer = dialogs.withPasswords(values) { onSystemPrompt(it[0], reason) }
        if (answer == SystemAnswer.Verified) {
            values.empty()
            return null
        }
        return enroll.notVerifiedText
    }
    try {
        dialogs.withPasswords(values) { onPasswordOnly(it[0]) }
    } finally {
        values.empty()
    }
    return null
}

internal class SystemVaultUnlockState(
    val systemKind: SystemUnlockKind?,
    val systemReason: String?,
    val notVerifiedText: String,
    val staleText: String,
) {
    var showPasswordField by mutableStateOf(systemKind == null)
    var isAskingSystem by mutableStateOf(false)
    var systemError by mutableStateOf<String?>(null)
    var staleMessage by mutableStateOf<String?>(null)

    fun launchVaultPrompt(
        scope: CoroutineScope,
        isBusy: Boolean = false,
        ask: suspend (String) -> SystemVaultAnswer,
        onDone: () -> Unit,
        onRefused: (VaultAnswer) -> Unit,
    ) {
        val reason = systemReason ?: return
        if (isAskingSystem || isBusy) return
        isAskingSystem = true
        systemError = null
        scope.launch {
            val answer = try {
                ask(reason)
            } finally {
                isAskingSystem = false
            }
            when (answer) {
                SystemVaultAnswer.Done -> onDone()
                SystemVaultAnswer.StaleKey -> {
                    staleMessage = staleText
                    showPasswordField = true
                }
                is SystemVaultAnswer.Refused -> onRefused(answer.answer)
                is SystemVaultAnswer.NotVerified -> systemError = notVerifiedText
            }
        }
    }
}

@Composable
internal fun rememberSystemVaultUnlockState(
    dialogs: ContainerDialogs,
    container: ContainerEntity,
    isConfirm: Boolean,
): SystemVaultUnlockState {
    val systemKind = remember(container.uuid) {
        if (dialogs.vault.hasSystemUnlock(container.uuid)) dialogs.vault.systemKind() else null
    }
    val systemReason = systemKind?.let { stringResource(it.containerReason(isConfirm = isConfirm), container.name) }
    val notVerifiedText = stringResource(Res.string.lock_system_not_verified)
    val staleText = stringResource(Res.string.container_system_stale)
    return remember(container.uuid, systemKind, systemReason, notVerifiedText, staleText) {
        SystemVaultUnlockState(systemKind, systemReason, notVerifiedText, staleText)
    }
}

@Composable
internal fun ColumnScope.SystemVaultUnlockSection(
    state: SystemVaultUnlockState,
    onAskSystem: () -> Unit,
    passwordLabel: StringResource,
    passwordLabelArgument: String? = null,
    values: SnapshotStateList<String>,
    onPasswordChange: () -> Unit,
    onDone: () -> Unit,
    passwordErrorText: String?,
    afterPasswordFields: (@Composable ColumnScope.() -> Unit)? = null,
) {
    if (state.systemKind != null && state.staleMessage == null) {
        SystemUnlockActionButton(
            kind = state.systemKind,
            isPrimary = !state.showPasswordField,
            isBusy = state.isAskingSystem,
            onClick = onAskSystem,
        )
        if (!state.showPasswordField) {
            ErrorLine(state.systemError, room = listOf(state.notVerifiedText))
            SideLink(Res.string.container_system_other_method) {
                state.showPasswordField = true
                state.systemError = null
            }
        } else {
            SystemOrDivider()
        }
    }
    if (state.showPasswordField) {
        PasswordFieldRowList(
            labels = listOf(passwordLabel),
            values = values,
            onChange = onPasswordChange,
            onDone = onDone,
            labelArgument = passwordLabelArgument,
        )
        ErrorLine(passwordErrorText, room = listOf(wrongPasswordRoom()))
        afterPasswordFields?.invoke(this)
    }
}

internal sealed interface RecoveryKeyParseResult {
    class ParsedKey(val key: RecoveryKey) : RecoveryKeyParseResult
    class Invalid(val message: @Composable () -> String) : RecoveryKeyParseResult
}

internal fun parseRecoveryKeyInput(rawText: String): RecoveryKeyParseResult {
    val chars = rawText.toCharArray()
    return try {
        when (val reading = RecoveryKey.read(chars)) {
            is RecoveryKeyReading.Read -> RecoveryKeyParseResult.ParsedKey(reading.key)
            is RecoveryKeyReading.GroupMistyped -> RecoveryKeyParseResult.Invalid {
                stringResource(Res.string.recovery_group_wrong, reading.group)
            }
            is RecoveryKeyReading.WrongLength -> RecoveryKeyParseResult.Invalid {
                stringResource(Res.string.recovery_wrong_length, reading.characters)
            }
        }
    } finally {
        chars.fill('\u0000')
    }
}

// One field in a fixed-width font: what is typed in capitals, grouped by five with dashes as it
// is typed. The cursor stays after the same character of the key
@Composable
internal fun RecoveryKeyField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, onDone: () -> Unit) {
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
