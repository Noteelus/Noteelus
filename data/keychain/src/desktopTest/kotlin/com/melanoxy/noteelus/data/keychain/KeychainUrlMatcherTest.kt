package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeychainUrlMatcherTest {

    @Test
    fun normalizesHostsAndExtractsRegistrableDomains() {
        assertEquals("github.com", KeychainUrlMatcher.normalizeHost("https://www.github.com:443/login?next=/"))
        assertEquals("accounts.google.com", KeychainUrlMatcher.normalizeHost("https://accounts.google.com/v3"))
        assertNull(KeychainUrlMatcher.normalizeHost("   "))

        assertEquals("google.com", KeychainUrlMatcher.registrableDomain("accounts.google.com"))
        assertEquals("bbc.co.uk", KeychainUrlMatcher.registrableDomain("news.bbc.co.uk"))
        assertEquals("impots.gouv.fr", KeychainUrlMatcher.registrableDomain("cfspart.impots.gouv.fr"))
    }

    @Test
    fun ranksExactHostAboveSubdomainAndPackageMatch() {
        val exact = record(1L, "GitHub Exact", urls = listOf("https://gist.github.com"))
        val sub = record(2L, "GitHub Main", urls = listOf("https://github.com"))
        val pkg = record(3L, "App GitHub", pkgs = listOf("com.github.android"))
        val unrelated = record(4L, "Example", urls = listOf("https://example.org"))

        val rankedWeb = KeychainUrlMatcher.filterAndRank(
            listOf(unrelated, sub, exact),
            webDomain = "gist.github.com",
        )
        assertEquals(listOf(1L, 2L), rankedWeb.map { it.noteId })

        val rankedPkg = KeychainUrlMatcher.filterAndRank(
            listOf(unrelated, sub, pkg),
            androidPackage = "com.github.android",
        )
        assertEquals(listOf(3L, 2L), rankedPkg.map { it.noteId })
    }

    private fun record(
        id: Long,
        title: String,
        urls: List<String> = emptyList(),
        pkgs: List<String> = emptyList(),
    ) = KeychainRecord(
        noteId = id,
        noteUuid = "u-$id",
        containerId = 1L,
        containerUuid = "c-1",
        containerName = "Trousseau",
        folderId = null,
        isFavorite = false,
        entry = KeychainEntry(
            title = title,
            urls = urls,
            androidPackages = pkgs,
        ),
        updatedAtMillis = 0L,
    )
}
