package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import org.koin.mp.KoinPlatform

private const val HOTKEY_SETTING_KEY = "keychain.desktopGlobalHotkey"

actual object KeychainPlatformActions {
    actual val isAndroid: Boolean = false
    actual val isMacOs: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
    actual val supportsAutoType: Boolean =
        System.getProperty("os.name").orEmpty().lowercase().let { "mac" in it || "win" in it }

    internal var onOpenQuickFill: (() -> Unit)? = null
    internal var onAutoTypeCredentials: ((username: String, password: String, pressEnter: Boolean) -> Boolean)? = null
    internal var onAutoTypeText: ((text: String) -> Boolean)? = null
    internal var onCheckMacAccessibility: (() -> Boolean)? = null
    internal var onRequestMacAccessibility: (() -> Unit)? = null
    internal var onHotkeyPreferenceChanged: ((Boolean) -> Unit)? = null

    actual fun isAndroidAutofillSupported(): Boolean = false
    actual fun isAndroidAutofillEnabled(): Boolean = false
    actual fun openAndroidAutofillSettings() = Unit

    actual fun isMacAccessibilityGranted(): Boolean = onCheckMacAccessibility?.invoke() ?: false

    actual fun requestMacAccessibilityPermission() {
        onRequestMacAccessibility?.invoke()
    }

    actual fun autoTypeCredentials(username: String, password: String, pressEnter: Boolean): Boolean =
        onAutoTypeCredentials?.invoke(username, password, pressEnter) ?: false

    actual fun autoTypeText(text: String): Boolean =
        onAutoTypeText?.invoke(text) ?: false

    actual fun isDesktopGlobalHotkeyEnabled(): Boolean {
        val settings = runCatching { KoinPlatform.getKoin().getOrNull<DeviceSettings>() }.getOrNull()
        return settings?.boolean(HOTKEY_SETTING_KEY) ?: true
    }

    actual fun setDesktopGlobalHotkeyEnabled(enabled: Boolean) {
        val settings = runCatching { KoinPlatform.getKoin().getOrNull<DeviceSettings>() }.getOrNull()
        settings?.setBoolean(HOTKEY_SETTING_KEY, enabled)
        onHotkeyPreferenceChanged?.invoke(enabled)
    }

    actual fun openDesktopQuickFill() {
        onOpenQuickFill?.invoke()
    }
}
