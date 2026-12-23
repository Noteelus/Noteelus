package com.melanoxy.noteelus.ui.screens.keychain

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.keychain.entryKindIcon
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.KeychainRecord
import com.melanoxy.noteelus.data.keychain.TotpGenerator
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.designsystem.icons.KeychainIcons
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.container_unlock
import com.melanoxy.noteelus.core.resources.keychain_action_autotype
import com.melanoxy.noteelus.core.resources.keychain_action_copy
import com.melanoxy.noteelus.core.resources.keychain_empty_entries
import com.melanoxy.noteelus.core.resources.keychain_quickfill_hint_shortcuts
import com.melanoxy.noteelus.core.resources.keychain_quickfill_mac_ax_banner
import com.melanoxy.noteelus.core.resources.keychain_quickfill_search_placeholder
import com.melanoxy.noteelus.core.resources.keychain_quickfill_title
import com.melanoxy.noteelus.core.resources.keychain_settings_mac_accessibility_allow
import com.melanoxy.noteelus.core.resources.lock_password
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

@Composable
internal fun QuickFillPaletteContent(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    records: List<KeychainRecord>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    lockedKeychains: List<ContainerEntity>,
    isAppLocked: Boolean,
    hasBiometricAppLock: Boolean,
    hasPasswordAppLock: Boolean,
    passwordInput: String,
    onPasswordInputChange: (String) -> Unit,
    errorMessage: String?,
    onUnlockAppSystem: () -> Unit,
    onUnlockAppPassword: () -> Unit,
    onUnlockContainer: (ContainerEntity) -> Unit,
    showMacAccessibilityBanner: Boolean,
    onGrantMacAccessibility: () -> Unit,
    onAutoTypeRecord: (KeychainRecord) -> Unit,
    onCopyPassword: (KeychainRecord) -> Unit,
    onCopyUsername: (KeychainRecord) -> Unit,
    onCopyTotp: (KeychainRecord) -> Unit,
    onDismiss: () -> Unit,
    requestSearchFocus: Boolean = true,
    fixedEpochSeconds: Long? = null,
    modifier: Modifier = Modifier,
) {
    val searchFocusRequester = remember { FocusRequester() }
    if (requestSearchFocus) {
        LaunchedEffect(isAppLocked) {
            if (!isAppLocked) {
                runCatching { searchFocusRequester.requestFocus() }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(Notee.colors.cardBg)
            .border(1.dp, Notee.colors.border, RoundedCornerShape(14.dp))
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val cmd = ev.isMetaPressed || ev.isCtrlPressed
                val current = records.getOrNull(selectedIndex)
                when {
                    ev.key == Key.Escape -> {
                        onDismiss()
                        true
                    }
                    ev.key == Key.DirectionDown && records.isNotEmpty() -> {
                        onSelectedIndexChange((selectedIndex + 1).coerceAtMost(records.lastIndex))
                        true
                    }
                    ev.key == Key.DirectionUp && records.isNotEmpty() -> {
                        onSelectedIndexChange((selectedIndex - 1).coerceAtLeast(0))
                        true
                    }
                    (ev.key == Key.Enter || ev.key == Key.NumPadEnter) && current != null -> {
                        onAutoTypeRecord(current)
                        true
                    }
                    cmd && ev.key == Key.C && current != null -> {
                        onCopyPassword(current)
                        true
                    }
                    cmd && ev.key == Key.U && current != null -> {
                        onCopyUsername(current)
                        true
                    }
                    cmd && ev.key == Key.T && current != null -> {
                        onCopyTotp(current)
                        true
                    }
                    else -> false
                }
            },
    ) {
        // Header / Search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Notee.colors.headerBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = KeychainIcons.ShieldKey,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            if (isAppLocked) {
                Text(
                    text = stringResource(Res.string.keychain_quickfill_title),
                    style = NoteeStyle().copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.keychain_quickfill_search_placeholder),
                            style = NoteeStyle().copy(fontSize = 15.sp, color = Notee.colors.textMuted),
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = NoteeStyle().copy(fontSize = 15.sp, color = Notee.colors.text),
                        cursorBrush = SolidColor(Notee.colors.accent),
                        modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester),
                    )
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(NoteeIconPack.X, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(16.dp))
            }
        }

        HorizontalDivider(color = Notee.colors.dividerSoft)

        if (showMacAccessibilityBanner) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Notee.colors.accent.copy(alpha = 0.1f))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.keychain_quickfill_mac_ax_banner),
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onGrantMacAccessibility) {
                    Text(
                        text = stringResource(Res.string.keychain_settings_mac_accessibility_allow),
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                    )
                }
            }
            HorizontalDivider(color = Notee.colors.dividerSoft)
        }

        if (isAppLocked) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hasBiometricAppLock) {
                    Button(
                        onClick = onUnlockAppSystem,
                        colors = ButtonDefaults.buttonColors(containerColor = Notee.colors.accent, contentColor = Notee.colors.onAccent),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(Res.string.container_unlock), style = NoteeStyle().copy(color = Notee.colors.onAccent))
                    }
                }
                if (hasPasswordAppLock) {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = onPasswordInputChange,
                        label = { Text(stringResource(Res.string.lock_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = onUnlockAppPassword,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(Res.string.container_unlock))
                    }
                }
                errorMessage?.let {
                    Text(it, style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.error))
                }
            }
        } else {
            if (lockedKeychains.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (kc in lockedKeychains) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Notee.colors.insetBg)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(KeychainIcons.ShieldKey, contentDescription = null, tint = containerSwatchOf(kc.color), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(kc.name, modifier = Modifier.weight(1f), style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text))
                            OutlinedButton(onClick = { onUnlockContainer(kc) }) {
                                Text(stringResource(Res.string.container_unlock), style = NoteeStyle().copy(fontSize = 12.sp))
                            }
                        }
                    }
                    if (records.isEmpty()) {
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = onPasswordInputChange,
                            label = { Text(stringResource(Res.string.lock_password)) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    errorMessage?.let {
                        Text(it, style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.error))
                    }
                }
            }

            if (records.isEmpty() && lockedKeychains.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.keychain_empty_entries),
                        style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                    )
                }
            } else if (records.isNotEmpty()) {
                val nowSec = fixedEpochSeconds ?: Clock.System.now().epochSeconds
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(records, key = { _, r -> r.noteId }) { idx, rec ->
                        val isSelected = idx == selectedIndex
                        val totpCode = remember(rec.entry.totpSecret, nowSec) {
                            if (rec.entry.totpSecret.isBlank()) null
                            else TotpGenerator.parseTotpInput(rec.entry.totpSecret)
                                ?.let { TotpGenerator.generateTotp(it, nowSec) }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(CornerShapeInSize))
                                .background(if (isSelected) Notee.colors.selectedBg else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) Notee.colors.accent.copy(alpha = 0.5f) else Color.Transparent,
                                    shape = RoundedCornerShape(CornerShapeInSize),
                                )
                                .clickable {
                                    onSelectedIndexChange(idx)
                                    onAutoTypeRecord(rec)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = entryKindIcon(rec.entry.kind),
                                contentDescription = null,
                                tint = if (isSelected) Notee.colors.accent else Notee.colors.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.entry.title,
                                    style = NoteeStyle().copy(
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = Notee.colors.text,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = when (rec.entry.kind) {
                                    KeychainEntryKind.LOGIN -> listOfNotNull(
                                        rec.entry.username.takeIf { it.isNotBlank() },
                                        rec.entry.urls.firstOrNull()?.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                    KeychainEntryKind.CARD -> "•••• ${rec.entry.cardNumber.takeLast(4)}"
                                    KeychainEntryKind.SECURE_NOTE -> rec.entry.secretCategory.ifBlank { rec.containerName }
                                }
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (totpCode != null) {
                                Text(
                                    text = totpCode.formatted,
                                    style = NoteeStyle().copy(
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Notee.colors.accent,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Notee.colors.accent.copy(alpha = 0.12f))
                                        .clickable { onCopyTotp(rec) }
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            IconButton(
                                onClick = { onAutoTypeRecord(rec) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = KeychainIcons.AutoTypeKeyboard,
                                    contentDescription = stringResource(Res.string.keychain_action_autotype),
                                    tint = Notee.colors.icon,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            IconButton(
                                onClick = { onCopyPassword(rec) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = KeychainIcons.CopySecret,
                                    contentDescription = stringResource(Res.string.keychain_action_copy),
                                    tint = Notee.colors.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = Notee.colors.dividerSoft)
        Text(
            text = stringResource(Res.string.keychain_quickfill_hint_shortcuts),
            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
