package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PasswordGeneratorTest {

    @Test
    fun generatesExpectedLengthCharacterClassesAndExcludesAmbiguous() {
        val opts = PasswordGenOptions(
            length = 24,
            uppercase = true,
            lowercase = true,
            digits = true,
            symbols = true,
            excludeAmbiguous = true,
        )
        repeat(20) {
            val pwd = PasswordGenerator.generate(opts)
            assertEquals(24, pwd.length)
            assertTrue(pwd.any { it in 'A'..'Z' })
            assertTrue(pwd.any { it in 'a'..'z' })
            assertTrue(pwd.any { it in '0'..'9' })
            assertTrue(pwd.any { !it.isLetterOrDigit() })
            assertFalse(pwd.any { it in setOf('0', 'O', 'o', '1', 'l', 'I') })
        }
    }

    @Test
    fun generatesPassphraseWithRequestedWordsAndDigit() {
        val opts = PasswordGenOptions(
            passphraseMode = true,
            wordCount = 5,
            separator = "-",
            capitalizeWords = true,
            includeNumber = true,
        )
        val phrase = PasswordGenerator.generate(opts)
        val parts = phrase.split('-')
        assertEquals(5, parts.size)
        assertTrue(parts.all { it.first().isUpperCase() })
        assertTrue(parts.any { p -> p.any { it.isDigit() } })
    }

    @Test
    fun strengthEvaluationAndAuditDetectWeakAndReusedPasswords() {
        val strong = "K9#mP2!vX8@qL4${'$'}zR7"
        assertEquals(StrengthTier.WEAK, PasswordGenerator.evaluateStrength("123456").tier)
        assertEquals(StrengthTier.WEAK, PasswordGenerator.evaluateStrength("password").tier)
        assertEquals(StrengthTier.STRONG, PasswordGenerator.evaluateStrength(strong).tier)

        val records = listOf(
            rec(1L, "Bank", "alice", strong, totp = "JBSWY3DPEHPK3PXP"),
            rec(2L, "Forum", "alice", "123456"),
            rec(3L, "Shop", "alice", strong),
        )
        val report = PasswordGenerator.auditEntries(records)
        assertEquals(3, report.totalCount)
        assertEquals(listOf(2L), report.weakEntries.map { it.noteId })
        assertEquals(1, report.reusedGroups.size)
        assertEquals(setOf(1L, 3L), report.reusedGroups.single().map { it.noteId }.toSet())
        assertEquals(setOf(2L, 3L), report.missingTotpLogins.map { it.noteId }.toSet())
    }

    private fun rec(
        id: Long,
        title: String,
        user: String,
        pwd: String,
        totp: String = "",
    ) = KeychainRecord(
        noteId = id,
        noteUuid = "u-$id",
        containerId = 10L,
        containerUuid = "c-10",
        containerName = "Vault",
        folderId = null,
        isFavorite = false,
        entry = KeychainEntry(
            kind = KeychainEntryKind.LOGIN,
            title = title,
            username = user,
            password = pwd,
            totpSecret = totp,
        ),
        updatedAtMillis = 1L,
    )
}
