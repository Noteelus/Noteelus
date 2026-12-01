package com.melanoxy.noteelus.data.keychain

/**
 * Platform bridge for Keychain integrations: Android Autofill settings, macOS Accessibility
 * permission, Desktop global hotkey toggle, and Desktop Auto-Type.
 */
expect object KeychainPlatformActions {
    val isAndroid: Boolean
    val isMacOs: Boolean
    val supportsAutoType: Boolean

    fun isAndroidAutofillSupported(): Boolean
    fun isAndroidAutofillEnabled(): Boolean
    fun openAndroidAutofillSettings()

    fun isMacAccessibilityGranted(): Boolean
    fun requestMacAccessibilityPermission()

    fun autoTypeCredentials(username: String, password: String, pressEnter: Boolean = false): Boolean
    fun autoTypeText(text: String): Boolean

    fun isDesktopGlobalHotkeyEnabled(): Boolean
    fun setDesktopGlobalHotkeyEnabled(enabled: Boolean)
    fun openDesktopQuickFill()
}
