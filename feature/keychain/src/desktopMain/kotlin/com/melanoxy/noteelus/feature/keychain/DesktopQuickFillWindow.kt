package com.melanoxy.noteelus.feature.keychain

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.keychain.DesktopAutoType
import com.melanoxy.noteelus.data.keychain.KeychainPlatformActions
import com.melanoxy.noteelus.data.keychain.KeychainRecord
import com.melanoxy.noteelus.data.keychain.KeychainRepository
import com.melanoxy.noteelus.data.keychain.SecureClipboardController
import com.melanoxy.noteelus.data.keychain.TotpGenerator
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.data.notes.lock.AppLockState
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SystemVaultAnswer
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.data.notes.vault.VaultState
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.lock_wrong_password
import org.jetbrains.compose.resources.stringResource
import org.koin.core.Koin
import kotlin.time.Clock

@Composable
fun DesktopQuickFillWindow(
    visible: Boolean,
    onDismiss: () -> Unit,
    appearance: UserPreferencesEntity,
    koin: Koin,
) {
    if (!visible) return

    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(540.dp, 470.dp),
    )

    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Noteelus Quick-Fill",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        state = windowState,
    ) {
        val scope = rememberCoroutineScope()
        val vault = remember(koin) { koin.getOrNull<ContainerVault>() }
        val repo = remember(koin) { koin.getOrNull<KeychainRepository>() }
        val appLock = remember(koin) { koin.getOrNull<AppLock>() }
        val clipboard = remember(koin) { koin.getOrNull<SecureClipboardController>() }

        val appLockState by remember(appLock) { appLock?.state ?: MutableStateFlow(AppLockState()) }.collectAsState()
        val vaultState by remember(vault) { vault?.state ?: MutableStateFlow(VaultState()) }.collectAsState()
        var keychains by remember { mutableStateOf<List<ContainerEntity>>(emptyList()) }
        var records by remember { mutableStateOf<List<KeychainRecord>>(emptyList()) }
        var searchQuery by remember { mutableStateOf("") }
        var selectedIndex by remember { mutableIntStateOf(0) }
        var passwordInput by remember { mutableStateOf("") }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        var axGranted by remember { mutableStateOf(!KeychainPlatformActions.isMacOs || DesktopAutoType.isMacAccessibilityGranted()) }

        LaunchedEffect(visible, appLockState.isLocked, vaultState.open, searchQuery) {
            if (repo == null) return@LaunchedEffect
            keychains = repo.keychainContainers()
            records = if (appLockState.isLocked) {
                emptyList()
            } else {
                repo.findMatches(query = searchQuery.takeIf { it.isNotBlank() })
            }
            if (selectedIndex > records.lastIndex) {
                selectedIndex = (records.lastIndex).coerceAtLeast(0)
            }
        }

        val wrongPasswordText = stringResource(Res.string.lock_wrong_password)

        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            Box(Modifier.fillMaxSize().padding(12.dp)) {
                QuickFillPaletteContent(
                    searchQuery = searchQuery,
                    onSearchQueryChange = {
                        searchQuery = it
                        selectedIndex = 0
                    },
                    records = records,
                    selectedIndex = selectedIndex,
                    onSelectedIndexChange = { selectedIndex = it },
                    lockedKeychains = keychains.filter { it.uuid !in vaultState.open },
                    isAppLocked = appLockState.isLocked,
                    hasBiometricAppLock = appLockState.systemUnlock,
                    hasPasswordAppLock = appLockState.hasPassword,
                    passwordInput = passwordInput,
                    onPasswordInputChange = {
                        passwordInput = it
                        errorMessage = null
                    },
                    errorMessage = errorMessage,
                    onUnlockAppSystem = {
                        val lock = appLock ?: return@QuickFillPaletteContent
                        scope.launch {
                            lock.unlockWithSystem("Noteelus")
                        }
                    },
                    onUnlockAppPassword = {
                        val lock = appLock ?: return@QuickFillPaletteContent
                        scope.launch {
                            val res = lock.unlock(passwordInput)
                            if (res !is PasswordCheck.Right) errorMessage = wrongPasswordText
                            else passwordInput = ""
                        }
                    },
                    onUnlockContainer = { kc ->
                        val v = vault ?: return@QuickFillPaletteContent
                        scope.launch {
                            if (v.hasSystemUnlock(kc.uuid)) {
                                val res = v.unlockWithSystem(kc.id, kc.name)
                                if (res !is SystemVaultAnswer.Done) errorMessage = wrongPasswordText
                            } else if (passwordInput.isNotEmpty()) {
                                val chars = passwordInput.toCharArray()
                                val res = v.unlock(kc.id, chars)
                                chars.fill(' ')
                                if (res != VaultAnswer.Done) errorMessage = wrongPasswordText
                                else passwordInput = ""
                            }
                        }
                    },
                    showMacAccessibilityBanner = KeychainPlatformActions.isMacOs && !axGranted,
                    onGrantMacAccessibility = {
                        DesktopAutoType.requestMacAccessibilityPermission()
                        axGranted = DesktopAutoType.isMacAccessibilityGranted()
                    },
                    onAutoTypeRecord = { rec ->
                        onDismiss()
                        scope.launch(Dispatchers.IO) {
                            val ok = when (rec.entry.kind) {
                                KeychainEntryKind.LOGIN -> DesktopAutoType.autoTypeCredentials(
                                    rec.entry.username,
                                    rec.entry.password,
                                    pressEnter = false,
                                )
                                KeychainEntryKind.CARD -> DesktopAutoType.autoTypeText(rec.entry.cardNumber.filter { it.isDigit() })
                                KeychainEntryKind.SECURE_NOTE -> DesktopAutoType.autoTypeText(rec.entry.secretValue)
                            }
                            if (!ok) {
                                val fallback = when (rec.entry.kind) {
                                    KeychainEntryKind.LOGIN -> rec.entry.password.ifEmpty { rec.entry.username }
                                    KeychainEntryKind.CARD -> rec.entry.cardNumber.filter { it.isDigit() }
                                    KeychainEntryKind.SECURE_NOTE -> rec.entry.secretValue
                                }
                                clipboard?.copySecret(fallback, rec.entry.title)
                            }
                        }
                    },
                    onCopyPassword = { rec ->
                        val secret = when (rec.entry.kind) {
                            KeychainEntryKind.LOGIN -> rec.entry.password
                            KeychainEntryKind.CARD -> rec.entry.cardNumber.filter { it.isDigit() }
                            KeychainEntryKind.SECURE_NOTE -> rec.entry.secretValue
                        }
                        if (secret.isNotEmpty()) clipboard?.copySecret(secret, rec.entry.title)
                        onDismiss()
                    },
                    onCopyUsername = { rec ->
                        if (rec.entry.username.isNotEmpty()) clipboard?.copyPublic(rec.entry.username, rec.entry.title)
                        onDismiss()
                    },
                    onCopyTotp = { rec ->
                        val code = TotpGenerator.parseTotpInput(rec.entry.totpSecret)
                            ?.let { TotpGenerator.generateTotp(it, Clock.System.now().epochSeconds)?.code }
                        if (!code.isNullOrEmpty()) clipboard?.copySecret(code, "2FA · ${rec.entry.title}")
                        onDismiss()
                    },
                    onDismiss = onDismiss,
                )
            }
        }
    }
}
