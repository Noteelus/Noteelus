package com.melanoxy.noteelus.ui.screens.keychain

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.notes.keychain.KeychainCustomField
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.PasswordGenerator
import com.melanoxy.noteelus.data.keychain.TotpGenerator
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.KeychainIcons
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Eye
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.EyeOff
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.keychain_action_generate
import com.melanoxy.noteelus.core.resources.keychain_action_hide
import com.melanoxy.noteelus.core.resources.keychain_action_reveal
import com.melanoxy.noteelus.core.resources.keychain_action_save
import com.melanoxy.noteelus.core.resources.keychain_add_custom_field
import com.melanoxy.noteelus.core.resources.keychain_add_url
import com.melanoxy.noteelus.core.resources.keychain_custom_field_conceal
import com.melanoxy.noteelus.core.resources.keychain_custom_field_label
import com.melanoxy.noteelus.core.resources.keychain_custom_field_value
import com.melanoxy.noteelus.core.resources.keychain_field_android_apps
import com.melanoxy.noteelus.core.resources.keychain_field_card_cvv
import com.melanoxy.noteelus.core.resources.keychain_field_card_expiry_month
import com.melanoxy.noteelus.core.resources.keychain_field_card_expiry_year
import com.melanoxy.noteelus.core.resources.keychain_field_card_holder
import com.melanoxy.noteelus.core.resources.keychain_field_card_number
import com.melanoxy.noteelus.core.resources.keychain_field_card_pin
import com.melanoxy.noteelus.core.resources.keychain_field_category
import com.melanoxy.noteelus.core.resources.keychain_field_notes
import com.melanoxy.noteelus.core.resources.keychain_field_password
import com.melanoxy.noteelus.core.resources.keychain_field_secret_value
import com.melanoxy.noteelus.core.resources.keychain_field_title
import com.melanoxy.noteelus.core.resources.keychain_field_totp_secret
import com.melanoxy.noteelus.core.resources.keychain_field_urls
import com.melanoxy.noteelus.core.resources.keychain_field_username
import com.melanoxy.noteelus.core.resources.keychain_kind_card
import com.melanoxy.noteelus.core.resources.keychain_kind_login
import com.melanoxy.noteelus.core.resources.keychain_kind_secret
import com.melanoxy.noteelus.core.resources.keychain_totp_invalid
import org.jetbrains.compose.resources.stringResource
import kotlin.uuid.Uuid

@Composable
internal fun KeychainEntryEditor(
    initialEntry: KeychainEntry,
    initialGeneratorOpen: Boolean = false,
    onSave: (KeychainEntry) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var kind by remember(initialEntry) { mutableStateOf(initialEntry.kind) }
    var title by remember(initialEntry) { mutableStateOf(initialEntry.title) }
    var username by remember(initialEntry) { mutableStateOf(initialEntry.username) }
    var password by remember(initialEntry) { mutableStateOf(initialEntry.password) }
    var showPassword by remember { mutableStateOf(false) }
    var showGenerator by remember { mutableStateOf(initialGeneratorOpen) }
    val urls = remember(initialEntry) {
        mutableStateListOf<String>().apply {
            addAll(initialEntry.urls.ifEmpty { listOf("") })
        }
    }
    var packagesText by remember(initialEntry) { mutableStateOf(initialEntry.androidPackages.joinToString(", ")) }
    var totpSecret by remember(initialEntry) { mutableStateOf(initialEntry.totpSecret) }
    var cardholderName by remember(initialEntry) { mutableStateOf(initialEntry.cardholderName) }
    var cardNumber by remember(initialEntry) { mutableStateOf(initialEntry.cardNumber) }
    var cardExpiryMonth by remember(initialEntry) { mutableStateOf(initialEntry.cardExpiryMonth) }
    var cardExpiryYear by remember(initialEntry) { mutableStateOf(initialEntry.cardExpiryYear) }
    var cardCvv by remember(initialEntry) { mutableStateOf(initialEntry.cardCvv) }
    var cardPin by remember(initialEntry) { mutableStateOf(initialEntry.cardPin) }
    var secretCategory by remember(initialEntry) { mutableStateOf(initialEntry.secretCategory) }
    var secretValue by remember(initialEntry) { mutableStateOf(initialEntry.secretValue) }
    var notes by remember(initialEntry) { mutableStateOf(initialEntry.notes) }
    val customFields = remember(initialEntry) {
        mutableStateListOf<KeychainCustomField>().apply { addAll(initialEntry.customFields) }
    }

    fun submit() {
        val pkgs = packagesText.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        val built = initialEntry.copy(
            kind = kind,
            title = title.trim(),
            username = username.trim(),
            password = password,
            urls = urls.map { it.trim() }.filter { it.isNotEmpty() },
            androidPackages = pkgs,
            totpSecret = totpSecret.trim(),
            cardholderName = cardholderName.trim(),
            cardNumber = cardNumber.trim(),
            cardExpiryMonth = cardExpiryMonth.trim(),
            cardExpiryYear = cardExpiryYear.trim(),
            cardCvv = cardCvv.trim(),
            cardPin = cardPin.trim(),
            secretCategory = secretCategory.trim(),
            secretValue = secretValue,
            notes = notes,
            customFields = customFields.toList().filter { it.label.isNotBlank() || it.value.isNotBlank() },
        )
        onSave(built)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Kind selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(Notee.colors.insetBg)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            KindTab(
                label = stringResource(Res.string.keychain_kind_login),
                icon = KeychainIcons.KeychainLogin,
                selected = kind == KeychainEntryKind.LOGIN,
                onClick = { kind = KeychainEntryKind.LOGIN },
                modifier = Modifier.weight(1f),
            )
            KindTab(
                label = stringResource(Res.string.keychain_kind_card),
                icon = KeychainIcons.KeychainCard,
                selected = kind == KeychainEntryKind.CARD,
                onClick = { kind = KeychainEntryKind.CARD },
                modifier = Modifier.weight(1f),
            )
            KindTab(
                label = stringResource(Res.string.keychain_kind_secret),
                icon = KeychainIcons.KeychainSecret,
                selected = kind == KeychainEntryKind.SECURE_NOTE,
                onClick = { kind = KeychainEntryKind.SECURE_NOTE },
                modifier = Modifier.weight(1f),
            )
        }

        EditorField(
            value = title,
            onValueChange = { title = it },
            label = stringResource(Res.string.keychain_field_title),
        )

        when (kind) {
            KeychainEntryKind.LOGIN -> {
                EditorField(
                    value = username,
                    onValueChange = { username = it },
                    label = stringResource(Res.string.keychain_field_username),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EditorField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(Res.string.keychain_field_password),
                            concealed = !showPassword,
                            monospace = true,
                            modifier = Modifier.weight(1f),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) ActionbarIconPack.EyeOff else ActionbarIconPack.Eye,
                                        contentDescription = stringResource(
                                            if (showPassword) Res.string.keychain_action_hide else Res.string.keychain_action_reveal
                                        ),
                                        tint = Notee.colors.icon,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                        )
                        OutlinedButton(
                            onClick = { showGenerator = !showGenerator },
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(
                                imageVector = KeychainIcons.PasswordDice,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(Res.string.keychain_action_generate),
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                            )
                        }
                    }
                    if (password.isNotEmpty()) {
                        PasswordStrengthMeter(strength = PasswordGenerator.evaluateStrength(password))
                    }
                    if (showGenerator) {
                        PasswordGeneratorSheet(
                            onUsePassword = { generated ->
                                password = generated
                                showGenerator = false
                            },
                            onDismiss = { showGenerator = false },
                        )
                    }
                }

                // URLs
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    urls.forEachIndexed { idx, urlValue ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EditorField(
                                value = urlValue,
                                onValueChange = { urls[idx] = it },
                                label = stringResource(Res.string.keychain_field_urls),
                                modifier = Modifier.weight(1f),
                            )
                            if (urls.size > 1) {
                                IconButton(onClick = { urls.removeAt(idx) }) {
                                    Icon(
                                        imageVector = NoteeIconPack.X,
                                        contentDescription = null,
                                        tint = Notee.colors.textMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = { urls.add("") }) {
                        Icon(ActionbarIconPack.Plus, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(Res.string.keychain_add_url),
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.accent),
                        )
                    }
                }

                // TOTP secret + live validation
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EditorField(
                        value = totpSecret,
                        onValueChange = { totpSecret = it },
                        label = stringResource(Res.string.keychain_field_totp_secret),
                        monospace = true,
                    )
                    if (totpSecret.isNotBlank()) {
                        val parsed = TotpGenerator.parseTotpInput(totpSecret)
                        if (parsed != null) {
                            LiveTotpCard(
                                totpInput = totpSecret,
                                onCopyCode = {},
                            )
                        } else {
                            Text(
                                text = stringResource(Res.string.keychain_totp_invalid),
                                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.error),
                            )
                        }
                    }
                }

                EditorField(
                    value = packagesText,
                    onValueChange = { packagesText = it },
                    label = stringResource(Res.string.keychain_field_android_apps),
                    monospace = true,
                )
            }

            KeychainEntryKind.CARD -> {
                EditorField(
                    value = cardholderName,
                    onValueChange = { cardholderName = it },
                    label = stringResource(Res.string.keychain_field_card_holder),
                )
                EditorField(
                    value = cardNumber,
                    onValueChange = { cardNumber = it },
                    label = stringResource(Res.string.keychain_field_card_number),
                    monospace = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorField(
                        value = cardExpiryMonth,
                        onValueChange = { cardExpiryMonth = it.take(2) },
                        label = stringResource(Res.string.keychain_field_card_expiry_month),
                        monospace = true,
                        modifier = Modifier.weight(1f),
                    )
                    EditorField(
                        value = cardExpiryYear,
                        onValueChange = { cardExpiryYear = it.take(4) },
                        label = stringResource(Res.string.keychain_field_card_expiry_year),
                        monospace = true,
                        modifier = Modifier.weight(1f),
                    )
                    EditorField(
                        value = cardCvv,
                        onValueChange = { cardCvv = it.take(6) },
                        label = stringResource(Res.string.keychain_field_card_cvv),
                        concealed = true,
                        monospace = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                EditorField(
                    value = cardPin,
                    onValueChange = { cardPin = it.take(12) },
                    label = stringResource(Res.string.keychain_field_card_pin),
                    concealed = true,
                    monospace = true,
                )
            }

            KeychainEntryKind.SECURE_NOTE -> {
                EditorField(
                    value = secretCategory,
                    onValueChange = { secretCategory = it },
                    label = stringResource(Res.string.keychain_field_category),
                )
                EditorField(
                    value = secretValue,
                    onValueChange = { secretValue = it },
                    label = stringResource(Res.string.keychain_field_secret_value),
                    monospace = true,
                    singleLine = false,
                )
            }
        }

        // Custom fields
        customFields.forEachIndexed { idx, cf ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornerShapeInSize))
                    .background(Notee.colors.insetBg)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EditorField(
                        value = cf.label,
                        onValueChange = { customFields[idx] = cf.copy(label = it) },
                        label = stringResource(Res.string.keychain_custom_field_label),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { customFields.removeAt(idx) }) {
                        Icon(NoteeIconPack.X, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(16.dp))
                    }
                }
                EditorField(
                    value = cf.value,
                    onValueChange = { customFields[idx] = cf.copy(value = it) },
                    label = stringResource(Res.string.keychain_custom_field_value),
                    monospace = cf.concealed,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { customFields[idx] = cf.copy(concealed = !cf.concealed) },
                ) {
                    Checkbox(
                        checked = cf.concealed,
                        onCheckedChange = { customFields[idx] = cf.copy(concealed = it) },
                    )
                    Text(
                        text = stringResource(Res.string.keychain_custom_field_conceal),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                    )
                }
            }
        }
        TextButton(onClick = { customFields.add(KeychainCustomField(id = Uuid.random().toString(), label = "", value = "")) }) {
            Icon(ActionbarIconPack.Plus, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(Res.string.keychain_add_custom_field),
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.accent),
            )
        }

        EditorField(
            value = notes,
            onValueChange = { notes = it },
            label = stringResource(Res.string.keychain_field_notes),
            singleLine = false,
        )

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel) {
                Text(
                    text = stringResource(Res.string.dialog_box_dismiss_button),
                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = ::submit,
                colors = ButtonDefaults.buttonColors(containerColor = Notee.colors.accent, contentColor = Notee.colors.onAccent),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.keychain_action_save),
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
                )
            }
        }
    }
}

@Composable
private fun KindTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Notee.colors.cardBg else Color.Transparent)
            .border(1.dp, if (selected) Notee.colors.accent.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Notee.colors.accent else Notee.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Notee.colors.text else Notee.colors.textMuted,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun EditorField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    concealed: Boolean = false,
    monospace: Boolean = false,
    singleLine: Boolean = true,
    trailingIcon: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = NoteeStyle().copy(fontSize = 12.sp)) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        visualTransformation = if (concealed) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = trailingIcon,
        textStyle = NoteeStyle().copy(
            fontSize = 14.sp,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            color = Notee.colors.text,
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Notee.colors.accent,
            unfocusedBorderColor = Notee.colors.borderSoft,
            focusedLabelColor = Notee.colors.accent,
            unfocusedLabelColor = Notee.colors.textMuted,
            cursorColor = Notee.colors.accent,
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    )
}
