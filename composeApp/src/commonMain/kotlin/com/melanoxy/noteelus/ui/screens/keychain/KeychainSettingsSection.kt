package com.melanoxy.noteelus.ui.screens.keychain

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.keychain.KEYCHAIN_CLIPBOARD_CLEAR_OPTIONS
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.data.keychain.SecureClipboardController
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAction
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSegmented
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.keychain_settings_android_autofill_disabled
import com.melanoxy.noteelus.core.resources.keychain_settings_android_autofill_enable
import com.melanoxy.noteelus.core.resources.keychain_settings_android_autofill_enabled
import com.melanoxy.noteelus.core.resources.keychain_settings_android_autofill_title
import com.melanoxy.noteelus.core.resources.keychain_settings_clipboard_clear_desc
import com.melanoxy.noteelus.core.resources.keychain_settings_clipboard_clear_off
import com.melanoxy.noteelus.core.resources.keychain_settings_clipboard_clear_seconds
import com.melanoxy.noteelus.core.resources.keychain_settings_clipboard_clear_title
import com.melanoxy.noteelus.core.resources.keychain_settings_desktop_hotkey_desc
import com.melanoxy.noteelus.core.resources.keychain_settings_desktop_hotkey_title
import com.melanoxy.noteelus.core.resources.keychain_settings_desktop_open_quickfill
import com.melanoxy.noteelus.core.resources.keychain_settings_mac_accessibility_allow
import com.melanoxy.noteelus.core.resources.keychain_settings_mac_accessibility_desc
import com.melanoxy.noteelus.core.resources.keychain_settings_mac_accessibility_granted
import com.melanoxy.noteelus.core.resources.keychain_settings_mac_accessibility_title
import com.melanoxy.noteelus.core.resources.keychain_settings_section_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun KeychainSettingsSection(
    clipboardController: SecureClipboardController?,
    showHeader: Boolean = true,
) {
    if (clipboardController == null) return
    val clearSeconds by clipboardController.clearSecondsFlow.collectAsState()
    var hotkeyEnabled by remember { mutableStateOf(KeychainPlatformActions.isDesktopGlobalHotkeyEnabled()) }
    var macTrusted by remember { mutableStateOf(KeychainPlatformActions.isMacAccessibilityGranted()) }
    var androidAutofillEnabled by remember { mutableStateOf(KeychainPlatformActions.isAndroidAutofillEnabled()) }

    val options = KEYCHAIN_CLIPBOARD_CLEAR_OPTIONS.map { sec ->
        if (sec <= 0) stringResource(Res.string.keychain_settings_clipboard_clear_off)
        else stringResource(Res.string.keychain_settings_clipboard_clear_seconds, sec)
    }
    val selectedIdx = KEYCHAIN_CLIPBOARD_CLEAR_OPTIONS.indexOf(clearSeconds).coerceAtLeast(0)

    if (showHeader) {
        Spacer(Modifier.height(8.dp))
        SettingsSectionHeader(stringResource(Res.string.keychain_settings_section_title))
    }
    SettingsCard(
        {
            SettingsRow(
                label = stringResource(Res.string.keychain_settings_clipboard_clear_title),
                description = stringResource(Res.string.keychain_settings_clipboard_clear_desc),
                below = {
                    SettingsSegmented(
                        options = options,
                        selectedIndex = selectedIdx,
                        onSelect = { idx ->
                            clipboardController.setClearSeconds(KEYCHAIN_CLIPBOARD_CLEAR_OPTIONS[idx])
                        },
                    )
                },
            )
        },
        if (KeychainPlatformActions.isAndroid && KeychainPlatformActions.isAndroidAutofillSupported()) {
            {
                androidAutofillEnabled = KeychainPlatformActions.isAndroidAutofillEnabled()
                SettingsRow(
                    label = stringResource(Res.string.keychain_settings_android_autofill_title),
                    description = stringResource(
                        if (androidAutofillEnabled) Res.string.keychain_settings_android_autofill_enabled
                        else Res.string.keychain_settings_android_autofill_disabled
                    ),
                    trailingGoesUnderWhenNarrow = true,
                    trailing = {
                        SettingsAction(
                            text = stringResource(Res.string.keychain_settings_android_autofill_enable),
                            onClick = {
                                KeychainPlatformActions.openAndroidAutofillSettings()
                            },
                        )
                    },
                )
            }
        } else null,
        if (platformIsDesktop()) {
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.keychain_settings_desktop_hotkey_title),
                    description = stringResource(Res.string.keychain_settings_desktop_hotkey_desc),
                    checked = hotkeyEnabled,
                    onCheckedChange = { enabled ->
                        hotkeyEnabled = enabled
                        KeychainPlatformActions.setDesktopGlobalHotkeyEnabled(enabled)
                    },
                )
            }
        } else null,
        if (platformIsDesktop()) {
            {
                SettingsRow(
                    label = stringResource(Res.string.keychain_settings_desktop_open_quickfill),
                    trailing = {
                        SettingsAction(
                            text = stringResource(Res.string.keychain_settings_desktop_open_quickfill),
                            onClick = { KeychainPlatformActions.openDesktopQuickFill() },
                        )
                    },
                )
            }
        } else null,
        if (KeychainPlatformActions.isMacOs) {
            {
                macTrusted = KeychainPlatformActions.isMacAccessibilityGranted()
                SettingsRow(
                    label = stringResource(Res.string.keychain_settings_mac_accessibility_title),
                    description = stringResource(
                        if (macTrusted) Res.string.keychain_settings_mac_accessibility_granted
                        else Res.string.keychain_settings_mac_accessibility_desc
                    ),
                    trailingGoesUnderWhenNarrow = true,
                    trailing = if (!macTrusted) {
                        {
                            SettingsAction(
                                text = stringResource(Res.string.keychain_settings_mac_accessibility_allow),
                                color = Notee.colors.accent,
                                onClick = {
                                    KeychainPlatformActions.requestMacAccessibilityPermission()
                                    macTrusted = KeychainPlatformActions.isMacAccessibilityGranted()
                                },
                            )
                        }
                    } else null,
                )
            }
        } else null,
    )
}
