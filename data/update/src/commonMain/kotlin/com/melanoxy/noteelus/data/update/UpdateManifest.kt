package com.melanoxy.noteelus.data.update

import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.serialization.Serializable

const val DEFAULT_UPDATE_MANIFEST_URL = "https://noteelus.github.io/update.json"
const val DEFAULT_BETA_UPDATE_MANIFEST_URL = "https://noteelus.github.io/update-beta.json"
const val DEFAULT_GITHUB_RELEASES_API_URL = "https://api.github.com/repos/Noteelus/noteelus.github.io/releases/latest"
const val DEFAULT_GITHUB_RELEASES_LIST_API_URL = "https://api.github.com/repos/Noteelus/noteelus.github.io/releases?per_page=10"
const val DOWNLOAD_PAGE_URL = "https://noteelus.github.io/download/"

enum class UpdateChannel(val wireValue: String) {
    Stable("stable"),
    Beta("beta"),
}

private const val RELEASE_DOWNLOAD_PREFIX = "/Noteelus/noteelus.github.io/releases/download/"
private const val REPO_INFO_PREFIX = "/Noteelus/noteelus.github.io"
private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")

@Serializable
data class UpdateManifest(
    val schemaVersion: Int = 1,
    val version: String,
    val channel: String = UpdateChannel.Stable.wireValue,
    val publishedAt: String? = null,
    val releaseNotesUrl: String? = null,
    val summary: String? = null,
    val assets: Map<String, UpdateAsset> = emptyMap(),
) {
    val isBeta: Boolean get() = channel.equals(UpdateChannel.Beta.wireValue, ignoreCase = true)
}

@Serializable
data class UpdateDelta(
    val fromVersion: String,
    val kind: String,
    val name: String,
    val url: String,
    val size: Long? = null,
    val sha256: String? = null,
    val fromSha256: String? = null,
)

@Serializable
data class UpdateAsset(
    val name: String,
    val url: String,
    val size: Long? = null,
    val sha256: String? = null,
    val deltas: List<UpdateDelta> = emptyList(),
)

enum class UpdatePlatformKey(val key: String) {
    MAC_APPLE_SILICON("mac-apple-silicon"),
    MAC_INTEL("mac-intel"),
    WINDOWS("windows"),
    LINUX_X64("linux-x64"),
    ANDROID("android"),
    IOS("ios"),
    UNSUPPORTED("unsupported"),
}

/**
 * Accepts only HTTPS download URLs pointing directly to GitHub Releases for Noteelus,
 * rejecting userinfo credentials, other hosts, and path traversal segments.
 */
fun isTrustedDownloadUrl(rawUrl: String): Boolean {
    val url = parseSafeHttpsUrl(rawUrl) ?: return false
    if (!url.host.equals("github.com", ignoreCase = true)) return false
    val path = url.encodedPath
    if (!path.startsWith(RELEASE_DOWNLOAD_PREFIX)) return false
    return !hasTraversal(path)
}

/** Accepts only HTTPS info/release-notes links hosted on `noteelus.github.io` or Noteelus's GitHub repo. */
fun isTrustedInfoUrl(rawUrl: String): Boolean {
    val url = parseSafeHttpsUrl(rawUrl) ?: return false
    val path = url.encodedPath
    if (hasTraversal(path)) return false
    return url.host.equals("noteelus.github.io", ignoreCase = true) ||
        (url.host.equals("github.com", ignoreCase = true) && (path == REPO_INFO_PREFIX || path.startsWith("$REPO_INFO_PREFIX/")))
}

fun isValidSha256(value: String?): Boolean =
    value != null && SHA256_REGEX.matches(value.trim())

private fun parseSafeHttpsUrl(rawUrl: String): Url? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null
    val url = try {
        Url(trimmed)
    } catch (_: Exception) {
        return null
    }
    if (url.protocol != URLProtocol.HTTPS) return null
    if (url.specifiedPort != 0 && url.specifiedPort != 443) return null
    if (url.user != null || url.password != null) return null
    return url
}

private fun hasTraversal(encodedPath: String): Boolean =
    '\\' in encodedPath ||
        encodedPath.split('/').any { it == ".." || it == "." } ||
        ('%' in encodedPath && (
            encodedPath.contains("%2e", ignoreCase = true) || encodedPath.contains("%2f", ignoreCase = true) || encodedPath.contains("%5c", ignoreCase = true)
            ))
