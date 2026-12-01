package com.melanoxy.noteelus.data.keychain

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.autofill.AutofillManager
import org.koin.mp.KoinPlatform

actual object KeychainPlatformActions {
    actual val isAndroid: Boolean = true
    actual val isMacOs: Boolean = false
    actual val supportsAutoType: Boolean = false

    actual fun isAndroidAutofillSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    actual fun isAndroidAutofillEnabled(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val context = runCatching { KoinPlatform.getKoin().get<Context>() }.getOrNull() ?: return false
        val manager = context.getSystemService(AutofillManager::class.java) ?: return false
        return runCatching { manager.hasEnabledAutofillServices() }.getOrDefault(false)
    }

    actual fun openAndroidAutofillSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val context = runCatching { KoinPlatform.getKoin().get<Context>() }.getOrNull() ?: return
        val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    actual fun isMacAccessibilityGranted(): Boolean = false
    actual fun requestMacAccessibilityPermission() = Unit
    actual fun autoTypeCredentials(username: String, password: String, pressEnter: Boolean): Boolean = false
    actual fun autoTypeText(text: String): Boolean = false
    actual fun isDesktopGlobalHotkeyEnabled(): Boolean = false
    actual fun setDesktopGlobalHotkeyEnabled(enabled: Boolean) = Unit
    actual fun openDesktopQuickFill() = Unit
}
