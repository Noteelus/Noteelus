package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry

/**
 * Matches Keychain entries against web domains, Android package names, and user search queries.
 */
object KeychainUrlMatcher {

    private val MULTI_PART_TLDS = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au",
        "co.jp", "ne.jp", "or.jp",
        "gouv.fr", "asso.fr", "com.fr",
        "com.br", "com.mx", "co.in", "co.za", "com.cn",
        "github.io", "appspot.com", "azurewebsites.net", "co.kr", "com.tw",
    )

    private val ANDROID_GENERIC_PREFIXES = setOf(
        "com", "org", "net", "io", "fr", "de", "uk", "eu", "app", "co", "me", "dev",
        "android", "mobile", "client", "wallet", "lite", "pro", "beta", "debug",
    )

    fun normalizeHost(rawUrlOrHost: String): String? {
        var s = rawUrlOrHost.trim().lowercase()
        if (s.isEmpty()) return null
        val schemeEnd = s.indexOf("://")
        if (schemeEnd >= 0) s = s.substring(schemeEnd + 3)
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        if ('@' in s) s = s.substringAfterLast('@')
        // IPv6 bracketed host
        s = if (s.startsWith("[")) {
            s.substringAfter("[").substringBefore("]")
        } else {
            s.substringBefore(':')
        }
        s = s.trimEnd('.')
        if (s.startsWith("www.") && s.length > 4) s = s.removePrefix("www.")
        return s.takeIf { it.isNotBlank() && '.' in it || it == "localhost" }
    }

    fun registrableDomain(host: String): String {
        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return host
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        return if (lastTwo in MULTI_PART_TLDS && parts.size >= 3) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    fun domainMatchScore(
        entry: KeychainEntry,
        webDomain: String?,
        androidPackage: String?,
    ): Int {
        val targetHost = webDomain?.let(::normalizeHost)
        val targetReg = targetHost?.let(::registrableDomain)
        val pkg = androidPackage?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

        var best = 0
        if (pkg != null) {
            if (entry.androidPackages.any { it.trim().lowercase() == pkg }) {
                best = maxOf(best, 100)
            }
            val pkgParts = pkg.split('.').filter { it.isNotEmpty() && it !in ANDROID_GENERIC_PREFIXES }
            for (url in entry.urls) {
                val host = normalizeHost(url) ?: continue
                val reg = registrableDomain(host)
                val regLabel = reg.substringBefore('.')
                if (regLabel.length >= 3 && pkgParts.any { it == regLabel || it.contains(regLabel) }) {
                    best = maxOf(best, 65)
                }
            }
            if (best == 0) {
                val titleNorm = entry.title.lowercase()
                if (pkgParts.any { it.length >= 4 && it in titleNorm }) {
                    best = maxOf(best, 45)
                }
            }
        }

        if (targetHost != null && targetReg != null) {
            for (url in entry.urls) {
                val entryHost = normalizeHost(url) ?: continue
                if (entryHost == targetHost) {
                    best = maxOf(best, 100)
                } else if (registrableDomain(entryHost) == targetReg) {
                    best = maxOf(best, 80)
                }
            }
        }
        return best
    }

    fun queryMatchScore(entry: KeychainEntry, query: String): Int {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return 1
        val title = entry.title.lowercase()
        val user = entry.username.lowercase()
        val urls = entry.urls.joinToString(" ").lowercase()
        val pkgs = entry.androidPackages.joinToString(" ").lowercase()
        val category = entry.secretCategory.lowercase()
        val notes = entry.notes.lowercase()

        return when {
            title == q -> 100
            title.startsWith(q) -> 90
            q in title -> 75
            q in user -> 65
            q in urls -> 60
            q in pkgs -> 55
            q in category -> 40
            q in notes -> 25
            else -> 0
        }
    }

    fun filterAndRank(
        records: List<KeychainRecord>,
        webDomain: String? = null,
        androidPackage: String? = null,
        query: String? = null,
    ): List<KeychainRecord> {
        val hasContext = !webDomain.isNullOrBlank() || !androidPackage.isNullOrBlank()
        val q = query?.trim().orEmpty()
        return records.mapNotNull { rec ->
            val contextScore = if (hasContext) domainMatchScore(rec.entry, webDomain, androidPackage) else 0
            val queryScore = if (q.isNotEmpty()) queryMatchScore(rec.entry, q) else 0
            when {
                q.isNotEmpty() && queryScore == 0 -> null
                hasContext && q.isEmpty() && contextScore == 0 -> null
                else -> rec to (contextScore * 10 + queryScore)
            }
        }.sortedWith(
            compareByDescending<Pair<KeychainRecord, Int>> { it.second }
                .thenByDescending { it.first.isFavorite }
                .thenBy { it.first.entry.title.lowercase() }
        ).map { it.first }
    }
}
