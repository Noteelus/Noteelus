package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import kotlin.test.Test
import kotlin.test.assertEquals

class KeychainCsvCodecTest {

    @Test
    fun parsesBitwardenChromeAndFirefoxCsvWithQuotedNewlines() {
        val q = '"'
        val bitwarden = """
            type,name,notes,login_uri,login_username,login_password,login_totp
            login,GitHub,${q}Line 1
            Line $q${q}2$q${q}${q},${q}https://github.com,androidapp://com.github.android${q},alice,s3cr3t,JBSWY3DPEHPK3PXP
            note,WiFi Home,"Code: 9988",,,,
        """.trimIndent()

        val bwRes = KeychainCsvCodec.parse(bitwarden)
        assertEquals(CsvSourceFormat.BITWARDEN, bwRes.format)
        assertEquals(2, bwRes.entries.size)
        assertEquals(KeychainEntryKind.LOGIN, bwRes.entries[0].kind)
        assertEquals("Line 1\nLine \"2\"", bwRes.entries[0].notes)
        assertEquals(listOf("https://github.com"), bwRes.entries[0].urls)
        assertEquals(listOf("com.github.android"), bwRes.entries[0].androidPackages)
        assertEquals("JBSWY3DPEHPK3PXP", bwRes.entries[0].totpSecret)
        assertEquals(KeychainEntryKind.SECURE_NOTE, bwRes.entries[1].kind)

        val chrome = """
            name,url,username,password,note
            Proton,https://account.proton.me,bob@pm.me,pass123,Recovery note
        """.trimIndent()
        val chRes = KeychainCsvCodec.parse(chrome)
        assertEquals(CsvSourceFormat.CHROME_OR_EDGE, chRes.format)
        assertEquals(1, chRes.entries.size)
        assertEquals("Proton", chRes.entries[0].title)
        assertEquals("bob@pm.me", chRes.entries[0].username)

        val firefox = """
            url,username,password,httpRealm
            https://news.ycombinator.com,pg,hunter2,
        """.trimIndent()
        val ffRes = KeychainCsvCodec.parse(firefox)
        assertEquals(CsvSourceFormat.FIREFOX, ffRes.format)
        assertEquals(1, ffRes.entries.size)
        assertEquals("news.ycombinator.com", ffRes.entries[0].title)
    }

    @Test
    fun exportAndReimportRoundTripPreservesLogins() {
        val original = KeychainRecord(
            noteId = 1L,
            noteUuid = "u-1",
            containerId = 1L,
            containerUuid = "c-1",
            containerName = "Vault",
            folderId = null,
            isFavorite = false,
            entry = KeychainEntry(
                kind = KeychainEntryKind.LOGIN,
                title = "GitLab",
                username = "dev@acme.io",
                password = "p@ss,with\"quotes",
                urls = listOf("https://gitlab.com"),
                androidPackages = listOf("com.gitlab.app"),
                totpSecret = "JBSWY3DPEHPK3PXP",
                notes = "Work account",
            ),
            updatedAtMillis = 0L,
        )
        val csv = KeychainCsvCodec.export(listOf(original))
        val parsed = KeychainCsvCodec.parse(csv)
        assertEquals(1, parsed.entries.size)
        val restored = parsed.entries.single()
        assertEquals(original.entry.title, restored.title)
        assertEquals(original.entry.username, restored.username)
        assertEquals(original.entry.password, restored.password)
        assertEquals(original.entry.urls, restored.urls)
        assertEquals(original.entry.androidPackages, restored.androidPackages)
        assertEquals(original.entry.totpSecret, restored.totpSecret)
    }
}
