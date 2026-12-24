package com.melanoxy.noteelus.ui.screens.keychain

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.keychain.entryKindIcon
import com.melanoxy.noteelus.data.notes.keychain.CardBrand
import com.melanoxy.noteelus.data.notes.keychain.KeychainCodec
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.data.keychain.KeychainRecord
import com.melanoxy.noteelus.data.keychain.PasswordGenerator
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.KeychainIcons
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.explorer_tool_delete
import com.melanoxy.noteelus.core.resources.keychain_action_autotype_full
import com.melanoxy.noteelus.core.resources.keychain_action_edit
import com.melanoxy.noteelus.core.resources.keychain_field_android_apps
import com.melanoxy.noteelus.core.resources.keychain_field_card_cvv
import com.melanoxy.noteelus.core.resources.keychain_field_card_expiry
import com.melanoxy.noteelus.core.resources.keychain_field_card_holder
import com.melanoxy.noteelus.core.resources.keychain_field_card_number
import com.melanoxy.noteelus.core.resources.keychain_field_card_pin
import com.melanoxy.noteelus.core.resources.keychain_field_category
import com.melanoxy.noteelus.core.resources.keychain_field_notes
import com.melanoxy.noteelus.core.resources.keychain_field_password
import com.melanoxy.noteelus.core.resources.keychain_field_secret_value
import com.melanoxy.noteelus.core.resources.keychain_field_urls
import com.melanoxy.noteelus.core.resources.keychain_field_username
import com.melanoxy.noteelus.core.resources.keychain_kind_card
import com.melanoxy.noteelus.core.resources.keychain_kind_login
import com.melanoxy.noteelus.core.resources.keychain_kind_secret
import com.melanoxy.noteelus.core.resources.keychain_password_history
import com.melanoxy.noteelus.core.resources.keychain_totp_label
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeychainEntryView(
    record: KeychainRecord,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopyPublic: (value: String, label: String) -> Unit,
    onCopySecret: (value: String, label: String) -> Unit,
    onAutoTypeCredentials: ((username: String, password: String) -> Unit)? = null,
    onAutoTypeText: ((text: String) -> Unit)? = null,
    fixedEpochSeconds: Long? = null,
    modifier: Modifier = Modifier,
) {
    val entry = record.entry
    val uriHandler = LocalUriHandler.current
    val supportsAutoType = KeychainPlatformActions.supportsAutoType && onAutoTypeCredentials != null

    val kindLabel = stringResource(
        when (entry.kind) {
            KeychainEntryKind.LOGIN -> Res.string.keychain_kind_login
            KeychainEntryKind.CARD -> Res.string.keychain_kind_card
            KeychainEntryKind.SECURE_NOTE -> Res.string.keychain_kind_secret
        }
    )

    val usernameLabel = stringResource(Res.string.keychain_field_username)
    val passwordLabel = stringResource(Res.string.keychain_field_password)
    val totpLabel = stringResource(Res.string.keychain_totp_label)
    val cardNumLabel = stringResource(Res.string.keychain_field_card_number)
    val cardHolderLabel = stringResource(Res.string.keychain_field_card_holder)
    val cardExpLabel = stringResource(Res.string.keychain_field_card_expiry)
    val cardCvvLabel = stringResource(Res.string.keychain_field_card_cvv)
    val cardPinLabel = stringResource(Res.string.keychain_field_card_pin)
    val secretValLabel = stringResource(Res.string.keychain_field_secret_value)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Notee.colors.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = entryKindIcon(entry.kind),
                    contentDescription = null,
                    tint = Notee.colors.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title.ifBlank { record.containerName },
                    style = NoteeStyle().copy(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${record.containerName} · $kindLabel",
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                )
            }
            OutlinedButton(
                onClick = onEdit,
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Pencil,
                    contentDescription = null,
                    tint = Notee.colors.text,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(Res.string.keychain_action_edit),
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                )
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = ActionbarIconPack.Trash,
                    contentDescription = stringResource(Res.string.explorer_tool_delete),
                    tint = Notee.colors.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (supportsAutoType && entry.kind == KeychainEntryKind.LOGIN && (entry.username.isNotEmpty() || entry.password.isNotEmpty())) {
            Button(
                onClick = { onAutoTypeCredentials?.invoke(entry.username, entry.password) },
                colors = ButtonDefaults.buttonColors(containerColor = Notee.colors.accent, contentColor = Notee.colors.onAccent),
                shape = RoundedCornerShape(CornerShapeInSize),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = KeychainIcons.AutoTypeKeyboard,
                    contentDescription = null,
                    tint = Notee.colors.onAccent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.keychain_action_autotype_full),
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.onAccent),
                )
            }
        }

        HorizontalDivider(color = Notee.colors.dividerSoft)

        when (entry.kind) {
            KeychainEntryKind.LOGIN -> {
                if (entry.username.isNotEmpty()) {
                    KeychainFieldRow(
                        label = usernameLabel,
                        value = entry.username,
                        concealed = false,
                        onCopy = { onCopyPublic(entry.username, usernameLabel) },
                        onAutoType = if (KeychainPlatformActions.supportsAutoType && onAutoTypeText != null) {
                            { onAutoTypeText(entry.username) }
                        } else null,
                    )
                }
                if (entry.password.isNotEmpty()) {
                    val strength = remember(entry.password) { PasswordGenerator.evaluateStrength(entry.password) }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        KeychainFieldRow(
                            label = passwordLabel,
                            value = entry.password,
                            concealed = true,
                            monospace = true,
                            onCopy = { onCopySecret(entry.password, passwordLabel) },
                            onAutoType = if (KeychainPlatformActions.supportsAutoType && onAutoTypeText != null) {
                                { onAutoTypeText(entry.password) }
                            } else null,
                        )
                        PasswordStrengthMeter(
                            strength = strength,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                if (entry.totpSecret.isNotBlank()) {
                    LiveTotpCard(
                        totpInput = entry.totpSecret,
                        fixedEpochSeconds = fixedEpochSeconds,
                        onCopyCode = { code -> onCopySecret(code, "2FA · $totpLabel") },
                        onAutoTypeCode = if (KeychainPlatformActions.supportsAutoType && onAutoTypeText != null) {
                            { code -> onAutoTypeText(code) }
                        } else null,
                    )
                }
                if (entry.urls.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(Res.string.keychain_field_urls),
                            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (url in entry.urls) {
                                val normalized = if ("://" in url) url else "https://$url"
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Notee.colors.insetBg)
                                        .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                                        .clickable { runCatching { uriHandler.openUri(normalized) } }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = url,
                                        style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.link),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(
                                        imageVector = KeychainIcons.ExternalUrl,
                                        contentDescription = null,
                                        tint = Notee.colors.link,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (entry.androidPackages.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(Res.string.keychain_field_android_apps),
                            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (pkg in entry.androidPackages) {
                                Text(
                                    text = pkg,
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = Notee.colors.text),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Notee.colors.insetBg)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            KeychainEntryKind.CARD -> {
                BankCardPreviewBanner(
                    cardNumber = entry.cardNumber,
                    cardholder = entry.cardholderName,
                    expiryMonth = entry.cardExpiryMonth,
                    expiryYear = entry.cardExpiryYear,
                )
                if (entry.cardholderName.isNotBlank()) {
                    KeychainFieldRow(
                        label = cardHolderLabel,
                        value = entry.cardholderName,
                        onCopy = { onCopyPublic(entry.cardholderName, cardHolderLabel) },
                    )
                }
                if (entry.cardNumber.isNotBlank()) {
                    KeychainFieldRow(
                        label = cardNumLabel,
                        value = KeychainCodec.formatCardNumber(entry.cardNumber, masked = false),
                        concealed = true,
                        monospace = true,
                        onCopy = { onCopySecret(KeychainCodec.normalizeCardDigits(entry.cardNumber), cardNumLabel) },
                    )
                }
                val expiry = listOf(entry.cardExpiryMonth, entry.cardExpiryYear).filter { it.isNotBlank() }.joinToString("/")
                if (expiry.isNotBlank()) {
                    KeychainFieldRow(
                        label = cardExpLabel,
                        value = expiry,
                        monospace = true,
                        onCopy = { onCopyPublic(expiry, cardExpLabel) },
                    )
                }
                if (entry.cardCvv.isNotBlank()) {
                    KeychainFieldRow(
                        label = cardCvvLabel,
                        value = entry.cardCvv,
                        concealed = true,
                        monospace = true,
                        onCopy = { onCopySecret(entry.cardCvv, cardCvvLabel) },
                    )
                }
                if (entry.cardPin.isNotBlank()) {
                    KeychainFieldRow(
                        label = cardPinLabel,
                        value = entry.cardPin,
                        concealed = true,
                        monospace = true,
                        onCopy = { onCopySecret(entry.cardPin, cardPinLabel) },
                    )
                }
            }

            KeychainEntryKind.SECURE_NOTE -> {
                if (entry.secretCategory.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(Res.string.keychain_field_category),
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                        )
                        Text(
                            text = entry.secretCategory,
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Notee.colors.accent.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                if (entry.secretValue.isNotBlank()) {
                    KeychainFieldRow(
                        label = secretValLabel,
                        value = entry.secretValue,
                        concealed = true,
                        monospace = true,
                        onCopy = { onCopySecret(entry.secretValue, secretValLabel) },
                        onAutoType = if (KeychainPlatformActions.supportsAutoType && onAutoTypeText != null) {
                            { onAutoTypeText(entry.secretValue) }
                        } else null,
                    )
                }
            }
        }

        // Custom fields
        for (field in entry.customFields) {
            if (field.label.isBlank() && field.value.isBlank()) continue
            val fieldLabel = field.label.ifBlank { "Field" }
            KeychainFieldRow(
                label = fieldLabel,
                value = field.value,
                concealed = field.concealed,
                monospace = field.concealed,
                onCopy = {
                    if (field.concealed) onCopySecret(field.value, fieldLabel)
                    else onCopyPublic(field.value, fieldLabel)
                },
            )
        }

        // Notes
        if (entry.notes.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornerShapeInSize))
                    .background(Notee.colors.insetBg)
                    .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(CornerShapeInSize))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.keychain_field_notes),
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                )
                Text(
                    text = entry.notes,
                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text, lineHeight = 19.sp),
                )
            }
        }

        // Password history
        if (entry.passwordHistory.isNotEmpty()) {
            var expanded by remember { mutableStateOf(false) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornerShapeInSize))
                    .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(CornerShapeInSize))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (expanded) ActionbarIconPack.ChevronDown else ActionbarIconPack.ChevronRight,
                        contentDescription = null,
                        tint = Notee.colors.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.keychain_password_history, entry.passwordHistory.size),
                        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                    )
                }
                if (expanded) {
                    for ((idx, item) in entry.passwordHistory.withIndex()) {
                        KeychainFieldRow(
                            label = "#${idx + 1}",
                            value = item.password,
                            concealed = true,
                            monospace = true,
                            onCopy = { onCopySecret(item.password, passwordLabel) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BankCardPreviewBanner(
    cardNumber: String,
    cardholder: String,
    expiryMonth: String,
    expiryYear: String,
) {
    val brand = remember(cardNumber) { KeychainCodec.detectCardBrand(cardNumber) }
    val brandLabel = when (brand) {
        CardBrand.VISA -> "VISA"
        CardBrand.MASTERCARD -> "MASTERCARD"
        CardBrand.AMEX -> "AMEX"
        CardBrand.CB -> "CB"
        CardBrand.DISCOVER -> "DISCOVER"
        CardBrand.OTHER -> "CARD"
    }
    val gradientColors = if (Notee.colors.isDark) {
        listOf(Color(0xFF2B2F3A), Color(0xFF1E222B))
    } else {
        listOf(Color(0xFF2D3340), Color(0xFF424B5E))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(gradientColors))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = KeychainIcons.KeychainCard,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = brandLabel,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacing = 1.5.sp,
                ),
            )
        }
        Text(
            text = KeychainCodec.formatCardNumber(cardNumber, masked = true).ifBlank { "•••• •••• •••• ••••" },
            style = NoteeStyle().copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                letterSpacing = 1.5.sp,
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = cardholder.ifBlank { "—" }.uppercase(),
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.88f)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val exp = listOf(expiryMonth, expiryYear).filter { it.isNotBlank() }.joinToString("/")
            Text(
                text = exp.ifBlank { "MM/YY" },
                style = NoteeStyle().copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color.White.copy(alpha = 0.88f)),
            )
        }
    }
}
