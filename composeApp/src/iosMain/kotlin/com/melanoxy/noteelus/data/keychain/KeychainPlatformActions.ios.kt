package com.melanoxy.noteelus.data.keychain

actual object KeychainPlatformActions {
    actual val isAndroid: Boolean = false
    actual val isMacOs: Boolean = false
    actual val supportsAutoType: Boolean = false

    actual fun isAndroidAutofillSupported(): Boolean = false
    actual fun isAndroidAutofillEnabled(): Boolean = false
    actual fun openAndroidAutofillSettings() = Unit

    actual fun isMacAccessibilityGranted(): Boolean = false
    actual fun requestMacAccessibilityPermission() = Unit
    actual fun autoTypeCredentials(username: String, password: String, pressEnter: Boolean): Boolean = false
    actual fun autoTypeText(text: String): Boolean = false
    actual fun isDesktopGlobalHotkeyEnabled(): Boolean = false
    actual fun setDesktopGlobalHotkeyEnabled(enabled: Boolean) = Unit
    actual fun openDesktopQuickFill() = Unit
}
