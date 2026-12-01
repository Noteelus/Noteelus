package com.melanoxy.noteelus.ui.keychain

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.keychain.KeychainEntryView
import com.melanoxy.noteelus.ui.screens.keychain.PasswordGeneratorSheet
import com.melanoxy.noteelus.ui.screens.keychain.QuickFillPaletteContent
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.io.File
import java.util.Locale
import kotlin.test.Test

/**
 * Renders Light & Dark previews of Keychain screens into `docs/design/keychain/`.
 * Run with `NOTEELUS_CAPTURE_KEYCHAIN=1 ./gradlew :composeApp:desktopTest --tests "com.melanoxy.noteelus.ui.keychain.KeychainPreviewCaptureTest"`.
 */
class KeychainPreviewCaptureTest {

    private fun outDir(): File {
        val cwd = File(".").canonicalFile
        val root = if (cwd.name == "composeApp") cwd.parentFile else cwd
        return File(root, "docs/design/keychain").apply { mkdirs() }
    }

    @Test
    fun renderLightAndDarkKeychainPreviews() {
        val writeToDisk = System.getenv("NOTEELUS_CAPTURE_KEYCHAIN") == "1"
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val login = KeychainScreenTest.sampleLoginRecord()
            val card = KeychainScreenTest.sampleCardRecord()
            val dir = if (writeToDisk) outDir() else null

            listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
                TestScene(width = 1120, height = 1100, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            KeychainEntryView(
                                record = login,
                                onEdit = {},
                                onDelete = {},
                                onCopyPublic = { _, _ -> },
                                onCopySecret = { _, _ -> },
                                onAutoTypeCredentials = { _, _ -> },
                                fixedEpochSeconds = 1_700_000_005L,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    dir?.let { File(it, "keychain-login-$suffix.png").writeBytes(bytes) }
                }

                TestScene(width = 1120, height = 980, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            KeychainEntryView(
                                record = card,
                                onEdit = {},
                                onDelete = {},
                                onCopyPublic = { _, _ -> },
                                onCopySecret = { _, _ -> },
                                fixedEpochSeconds = 1_700_000_005L,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    dir?.let { File(it, "keychain-card-$suffix.png").writeBytes(bytes) }
                }

                TestScene(width = 880, height = 760, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).padding(16.dp)) {
                            PasswordGeneratorSheet(
                                initialPassword = "K9#mP2!vX8@qL4\u0024zR7",
                                onUsePassword = {},
                                onDismiss = {},
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    dir?.let { File(it, "keychain-generator-$suffix.png").writeBytes(bytes) }
                }

                TestScene(width = 960, height = 720, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).padding(12.dp)) {
                            QuickFillPaletteContent(
                                searchQuery = "",
                                onSearchQueryChange = {},
                                records = listOf(login, card),
                                selectedIndex = 0,
                                onSelectedIndexChange = {},
                                lockedKeychains = emptyList(),
                                isAppLocked = false,
                                hasBiometricAppLock = false,
                                hasPasswordAppLock = false,
                                passwordInput = "",
                                onPasswordInputChange = {},
                                errorMessage = null,
                                onUnlockAppSystem = {},
                                onUnlockAppPassword = {},
                                onUnlockContainer = {},
                                showMacAccessibilityBanner = false,
                                onGrantMacAccessibility = {},
                                onAutoTypeRecord = {},
                                onCopyPassword = {},
                                onCopyUsername = {},
                                onCopyTotp = {},
                                onDismiss = {},
                                requestSearchFocus = false,
                                fixedEpochSeconds = 1_700_000_005L,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    dir?.let { File(it, "keychain-quickfill-$suffix.png").writeBytes(bytes) }
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
