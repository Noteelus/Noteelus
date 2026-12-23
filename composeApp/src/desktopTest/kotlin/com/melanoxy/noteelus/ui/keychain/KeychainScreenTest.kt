package com.melanoxy.noteelus.ui.keychain

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.notes.keychain.KeychainCustomField
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.KeychainRecord
import com.melanoxy.noteelus.data.notes.keychain.PasswordHistoryItem
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.keychain.KeychainEntryView
import com.melanoxy.noteelus.ui.screens.keychain.PasswordGeneratorSheet
import com.melanoxy.noteelus.ui.screens.keychain.QuickFillPaletteContent
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlin.test.Test
import kotlin.test.assertTrue

class KeychainScreenTest {

    @Test
    fun loginCardGeneratorAndQuickFillRenderCleanlyInLightAndDark() {
        val sampleLogin = sampleLoginRecord()
        val sampleCard = sampleCardRecord()

        listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
            TestScene(width = 680, height = 560) {
                NoteeTheme(themeMode = mode) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                        KeychainEntryView(
                            record = sampleLogin,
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
                val png = scene.png()
                val labels = scene.texts.map { it.first }
                assertTrue(labels.any { "GitHub" in it }, "Expected entry title in $mode, got $labels")
                assertTrue(labels.any { "alice@acme.io" in it }, "Expected username in $mode")
                assertTrue(labels.any { it.contains(" ") && it.replace(" ", "").all(Char::isDigit) }, "Expected 6-digit TOTP in $mode")
                assertTrue(png.isNotEmpty())
            }

            TestScene(width = 680, height = 520) {
                NoteeTheme(themeMode = mode) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                        KeychainEntryView(
                            record = sampleCard,
                            onEdit = {},
                            onDelete = {},
                            onCopyPublic = { _, _ -> },
                            onCopySecret = { _, _ -> },
                            fixedEpochSeconds = 1_700_000_005L,
                        )
                    }
                }
            }.use { scene ->
                val png = scene.png()
                val labels = scene.texts.map { it.first }
                assertTrue(labels.any { "Carte Pro" in it }, "Expected card title in $mode")
                assertTrue(png.isNotEmpty())
            }

            TestScene(width = 500, height = 460) {
                NoteeTheme(themeMode = mode) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).padding(16.dp)) {
                        PasswordGeneratorSheet(
                            initialPassword = "K9#mP2!vX8@qL4\u0024zR7",
                            onUsePassword = {},
                            onDismiss = {},
                        )
                    }
                }
            }.use { scene ->
                val png = scene.png()
                val labels = scene.texts.map { it.first }
                assertTrue(labels.any { "K9#mP2" in it }, "Expected generated password in $mode")
                assertTrue(png.isNotEmpty())
            }

            TestScene(width = 520, height = 420) {
                NoteeTheme(themeMode = mode) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).padding(12.dp)) {
                        QuickFillPaletteContent(
                            searchQuery = "git",
                            onSearchQueryChange = {},
                            records = listOf(sampleLogin, sampleCard),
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
                val png = scene.png()
                val labels = scene.texts.map { it.first }
                assertTrue(labels.any { "GitHub" in it }, "Expected QuickFill item in $mode, got $labels")
                assertTrue(png.isNotEmpty())
            }
        }
    }

    internal companion object {
        fun sampleLoginRecord() = KeychainRecord(
            noteId = 1L,
            noteUuid = "kc-login-1",
            containerId = 10L,
            containerUuid = "kc-vault-10",
            containerName = "Trousseau",
            folderId = null,
            isFavorite = true,
            entry = KeychainEntry(
                kind = KeychainEntryKind.LOGIN,
                title = "GitHub Enterprise",
                username = "alice@acme.io",
                password = "vQ7!xP9@mK2#nL5\$rT8",
                urls = listOf("https://github.com/login", "https://gist.github.com"),
                androidPackages = listOf("com.github.android"),
                totpSecret = "JBSWY3DPEHPK3PXP",
                notes = "Compte principal organisation · Backup codes dans le coffre papier.",
                customFields = listOf(
                    KeychainCustomField(id = "cf-1", label = "ID Employé", value = "EMP-4092", concealed = false),
                    KeychainCustomField(id = "cf-2", label = "Jeton PAT", value = "ghp_secret_example_token", concealed = true),
                ),
                passwordHistory = listOf(
                    PasswordHistoryItem(password = "OldPass#2025", changedAtMillis = 1_690_000_000_000L),
                ),
            ),
            updatedAtMillis = 1_700_000_000_000L,
        )

        fun sampleCardRecord() = KeychainRecord(
            noteId = 2L,
            noteUuid = "kc-card-2",
            containerId = 10L,
            containerUuid = "kc-vault-10",
            containerName = "Trousseau",
            folderId = null,
            isFavorite = false,
            entry = KeychainEntry(
                kind = KeychainEntryKind.CARD,
                title = "Carte Pro Société",
                cardholderName = "ALICE DUPONT",
                cardNumber = "4532 0198 7654 4242",
                cardExpiryMonth = "08",
                cardExpiryYear = "29",
                cardCvv = "731",
                cardPin = "4829",
                notes = "Plafond 5 000 € / mois · Paiements cloud & déplacements.",
            ),
            updatedAtMillis = 1_700_000_000_000L,
        )
    }
}
