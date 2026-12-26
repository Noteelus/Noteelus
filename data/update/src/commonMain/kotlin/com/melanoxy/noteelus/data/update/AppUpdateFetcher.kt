package com.melanoxy.noteelus.data.update

import com.melanoxy.noteelus.core.common.parseSemVer
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpRedirect
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.readByteArray
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val MAX_MANIFEST_BYTES = 262_144L + 1
private const val MANIFEST_CONNECT_TIMEOUT_MILLIS = 10_000L
private const val MANIFEST_SOCKET_TIMEOUT_MILLIS = 30_000L
private const val MANIFEST_REQUEST_TIMEOUT_MILLIS = 15_000L
private const val DOWNLOAD_REQUEST_TIMEOUT_MILLIS = 300_000L

sealed interface UpdateFetchResult {
    data class Success(val manifest: UpdateManifest) : UpdateFetchResult
    data object Failed : UpdateFetchResult
}

fun interface UpdateManifestFetcher {
    suspend fun fetch(): UpdateFetchResult
    suspend fun fetch(channel: UpdateChannel): UpdateFetchResult = fetch()
}

fun updateHttpClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) { configureUpdateClient(MANIFEST_REQUEST_TIMEOUT_MILLIS) }

fun <T : HttpClientEngineConfig> updateHttpClient(engineFactory: HttpClientEngineFactory<T>): HttpClient =
    HttpClient(engineFactory) { configureUpdateClient(MANIFEST_REQUEST_TIMEOUT_MILLIS) }

fun updateDownloadHttpClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) { configureUpdateClient(DOWNLOAD_REQUEST_TIMEOUT_MILLIS) }

fun <T : HttpClientEngineConfig> updateDownloadHttpClient(engineFactory: HttpClientEngineFactory<T>): HttpClient =
    HttpClient(engineFactory) { configureUpdateClient(DOWNLOAD_REQUEST_TIMEOUT_MILLIS) }

private fun <T : HttpClientEngineConfig> HttpClientConfig<T>.configureUpdateClient(requestTimeout: Long) {
    followRedirects = true
    expectSuccess = false
    install(HttpRedirect) {
        allowHttpsDowngrade = false
    }
    install(HttpTimeout) {
        connectTimeoutMillis = MANIFEST_CONNECT_TIMEOUT_MILLIS
        socketTimeoutMillis = MANIFEST_SOCKET_TIMEOUT_MILLIS
        requestTimeoutMillis = requestTimeout
    }
}

/**
 * Fetches `update.json` from GitHub Pages first (no GitHub REST API rate limit),
 * falling back to the GitHub Releases `/releases/latest` endpoint when `update.json`
 * is missing or fails.
 */
class KtorUpdateManifestFetcher(
    private val client: HttpClient,
    private val manifestUrl: String = DEFAULT_UPDATE_MANIFEST_URL,
    private val fallbackReleasesApiUrl: String? = DEFAULT_GITHUB_RELEASES_API_URL,
    private val betaManifestUrl: String = DEFAULT_BETA_UPDATE_MANIFEST_URL,
    private val fallbackReleasesListApiUrl: String? = DEFAULT_GITHUB_RELEASES_LIST_API_URL,
) : UpdateManifestFetcher {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override suspend fun fetch(): UpdateFetchResult = fetch(UpdateChannel.Stable)

    override suspend fun fetch(channel: UpdateChannel): UpdateFetchResult {
        if (channel == UpdateChannel.Beta) {
            fetchJsonText(betaManifestUrl, accept = "application/json")?.let { text ->
                parseManifest(text)?.let { return UpdateFetchResult.Success(it) }
            }
            fallbackReleasesListApiUrl?.let { listUrl ->
                fetchJsonText(listUrl, accept = "application/vnd.github+json")?.let { listText ->
                    parseGitHubReleaseList(listText)?.let { return UpdateFetchResult.Success(it) }
                }
            }
            return fetch(UpdateChannel.Stable)
        }
        fetchJsonText(manifestUrl, accept = "application/json")?.let { text ->
            parseManifest(text)?.let { return UpdateFetchResult.Success(it) }
        }
        val fallbackUrl = fallbackReleasesApiUrl ?: return UpdateFetchResult.Failed
        val fallbackText = fetchJsonText(fallbackUrl, accept = "application/vnd.github+json")
            ?: return UpdateFetchResult.Failed
        val manifest = parseGitHubRelease(fallbackText) ?: return UpdateFetchResult.Failed
        return UpdateFetchResult.Success(manifest)
    }

    private suspend fun fetchJsonText(url: String, accept: String): String? {
        return try {
            client.prepareGet(url) {
                header(HttpHeaders.Accept, accept)
            }.execute { response ->
                if (!response.status.isSuccess()) return@execute null
                val channel = response.bodyAsChannel()
                val bytes = channel.readRemaining(MAX_MANIFEST_BYTES).readByteArray()
                channel.cancel(null)
                if (bytes.size.toLong() >= MAX_MANIFEST_BYTES) return@execute null
                bytes.decodeToString()
            }
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseManifest(text: String): UpdateManifest? {
        return try {
            val manifest = json.decodeFromString(UpdateManifest.serializer(), text)
            if (parseSemVer(manifest.version) == null) null else manifest
        } catch (_: Exception) {
            null
        }
    }

    private fun parseGitHubRelease(text: String): UpdateManifest? {
        return try {
            val dto = json.decodeFromString(GitHubReleaseDto.serializer(), text)
            dtoToManifest(dto)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseGitHubReleaseList(text: String): UpdateManifest? {
        return try {
            val dtos = json.decodeFromString<List<GitHubReleaseDto>>(text)
            dtos.firstOrNull { !it.draft && parseSemVer(it.tagName.trim().removePrefix("v").removePrefix("V")) != null }
                ?.let(::dtoToManifest)
        } catch (_: Exception) {
            null
        }
    }

    private fun dtoToManifest(dto: GitHubReleaseDto): UpdateManifest? {
        val cleanVersion = dto.tagName.trim().removePrefix("v").removePrefix("V")
        if (parseSemVer(cleanVersion) == null) return null
        val deltasByPlatform = parseGitHubDeltas(dto.assets, cleanVersion)
        val mapped = buildMap {
            findAsset(dto.assets, deltasByPlatform[UpdatePlatformKey.MAC_APPLE_SILICON.key].orEmpty()) { name ->
                name.matches(MAC_APPLE_SILICON_REGEX) ||
                    (name.matches(MAC_GENERIC_PKG_REGEX) && !name.contains(INTEL_MARKER_REGEX))
            }?.let { put(UpdatePlatformKey.MAC_APPLE_SILICON.key, it) }
            findAsset(dto.assets, deltasByPlatform[UpdatePlatformKey.MAC_INTEL.key].orEmpty()) { it.matches(MAC_INTEL_REGEX) }
                ?.let { put(UpdatePlatformKey.MAC_INTEL.key, it) }
            findAsset(dto.assets, deltasByPlatform[UpdatePlatformKey.WINDOWS.key].orEmpty()) { it.matches(WINDOWS_REGEX) }
                ?.let { put(UpdatePlatformKey.WINDOWS.key, it) }
            findAsset(dto.assets, deltasByPlatform[UpdatePlatformKey.LINUX_X64.key].orEmpty()) { it.matches(LINUX_X64_REGEX) }
                ?.let { put(UpdatePlatformKey.LINUX_X64.key, it) }
            findAsset(dto.assets, deltasByPlatform[UpdatePlatformKey.ANDROID.key].orEmpty()) { it.matches(ANDROID_REGEX) }
                ?.let { put(UpdatePlatformKey.ANDROID.key, it) }
        }
        return UpdateManifest(
            schemaVersion = 1,
            version = cleanVersion,
            channel = if (dto.prerelease) UpdateChannel.Beta.wireValue else UpdateChannel.Stable.wireValue,
            publishedAt = dto.publishedAt?.take(10),
            releaseNotesUrl = dto.htmlUrl ?: "https://noteelus.github.io/release-notes/#v$cleanVersion",
            summary = null,
            assets = mapped,
        )
    }

    private fun parseGitHubDeltas(assets: List<GitHubAssetDto>, targetVersion: String): Map<String, List<UpdateDelta>> {
        val grouped = mutableMapOf<String, MutableList<UpdateDelta>>()
        for (dto in assets) {
            val match = DELTA_ASSET_REGEX.matchEntire(dto.name) ?: continue
            val fromVersion = match.groupValues[1]
            val toVersion = match.groupValues[2]
            val platformKey = match.groupValues[3]
            if (toVersion != targetVersion) continue
            if (parseSemVer(fromVersion) == null) continue
            val kind = if (platformKey == UpdatePlatformKey.LINUX_X64.key || platformKey == UpdatePlatformKey.ANDROID.key) {
                "file"
            } else {
                "tree"
            }
            val sha256 = dto.digest?.trim()?.takeIf { it.startsWith("sha256:", ignoreCase = true) }
                ?.substringAfter(':')?.lowercase()?.takeIf { isValidSha256(it) }
            grouped.getOrPut(platformKey) { mutableListOf() }.add(
                UpdateDelta(
                    fromVersion = fromVersion,
                    kind = kind,
                    name = dto.name,
                    url = dto.downloadUrl,
                    size = dto.size,
                    sha256 = sha256,
                )
            )
        }
        return grouped.mapValues { (_, list) ->
            list.sortedByDescending { parseSemVer(it.fromVersion) }
        }
    }

    private fun findAsset(
        assets: List<GitHubAssetDto>,
        deltas: List<UpdateDelta>,
        predicate: (String) -> Boolean,
    ): UpdateAsset? {
        val dto = assets.firstOrNull { predicate(it.name) } ?: return null
        val sha256 = dto.digest?.trim()?.takeIf { it.startsWith("sha256:", ignoreCase = true) }
            ?.substringAfter(':')?.lowercase()?.takeIf { isValidSha256(it) }
        return UpdateAsset(
            name = dto.name,
            url = dto.downloadUrl,
            size = dto.size,
            sha256 = sha256,
            deltas = deltas,
        )
    }

    @Serializable
    private data class GitHubReleaseDto(
        @SerialName("tag_name") val tagName: String,
        @SerialName("published_at") val publishedAt: String? = null,
        @SerialName("html_url") val htmlUrl: String? = null,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val assets: List<GitHubAssetDto> = emptyList(),
    )

    @Serializable
    private data class GitHubAssetDto(
        val name: String,
        @SerialName("browser_download_url") val downloadUrl: String,
        val size: Long? = null,
        val digest: String? = null,
    )

    private companion object {
        val MAC_APPLE_SILICON_REGEX = Regex(""".*mac.*(apple-silicon|arm64).*\.pkg$""", RegexOption.IGNORE_CASE)
        val MAC_GENERIC_PKG_REGEX = Regex(""".*mac.*\.pkg$""", RegexOption.IGNORE_CASE)
        val INTEL_MARKER_REGEX = Regex("""(intel|x86_64|x64)""", RegexOption.IGNORE_CASE)
        val MAC_INTEL_REGEX = Regex(""".*mac.*(intel|x86_64|x64).*\.pkg$""", RegexOption.IGNORE_CASE)
        val WINDOWS_REGEX = Regex(""".*windows.*\.exe$""", RegexOption.IGNORE_CASE)
        val LINUX_X64_REGEX = Regex(""".*linux.*(x86_64|amd64|x64).*\.AppImage$""", RegexOption.IGNORE_CASE)
        val ANDROID_REGEX = Regex(""".*android.*\.apk$""", RegexOption.IGNORE_CASE)
        val DELTA_ASSET_REGEX = Regex("""^Noteelus-delta-([^-]+)-to-([^-]+)-(mac-apple-silicon|mac-intel|windows|linux-x64|android)\.ndelta$""")
    }
}
