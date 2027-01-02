package com.melanoxy.noteelus.data.lan

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

const val COMIC_LAN_DEFAULT_PORT = 41980
const val COMIC_LAN_DISCOVERY_PORT = 41981
const val COMIC_LAN_CODE_LENGTH = 6
const val COMIC_LAN_HEADER_CODE = "X-Noteelus-Code"
const val COMIC_LAN_BEACON_TYPE = "noteelus_comic_lan_v1"

@Serializable
data class ComicLanBeacon(
    val type: String = COMIC_LAN_BEACON_TYPE,
    val serverId: String,
    val serverName: String,
    val host: String,
    val port: Int,
    val itemCount: Int = 0,
    val sourceCount: Int = 0,
    val catalogEtag: String = "",
)

data class DiscoveredComicLanServer(
    val serverId: String,
    val serverName: String,
    val host: String,
    val port: Int,
    val itemCount: Int,
    val sourceCount: Int,
    val lastSeenAtMillis: Long,
    val catalogEtag: String = "",
)

interface ComicLanDiscovery {
    val isSupported: Boolean
    val discoveredServers: StateFlow<List<DiscoveredComicLanServer>>
    fun startListening(selfServerId: () -> String)
    fun stopListening()
    fun startAdvertising(beaconProvider: () -> ComicLanBeacon?)
    fun stopAdvertising()
    fun notifyBeaconChanged()
}

object UnavailableComicLanDiscovery : ComicLanDiscovery {
    override val isSupported: Boolean = false
    override val discoveredServers: StateFlow<List<DiscoveredComicLanServer>> = MutableStateFlow(emptyList())
    override fun startListening(selfServerId: () -> String) = Unit
    override fun stopListening() = Unit
    override fun startAdvertising(beaconProvider: () -> ComicLanBeacon?) = Unit
    override fun stopAdvertising() = Unit
    override fun notifyBeaconChanged() = Unit
}

internal val comicLanJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
data class ComicLanMetadataDto(
    val title: String? = null,
    val series: String? = null,
    val number: String? = null,
    val volume: String? = null,
    val count: Int? = null,
    val summary: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val inker: String? = null,
    val colorist: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val languageIso: String? = null,
    val manga: String = "UNKNOWN",
    val pageCount: Int? = null,
)

@Serializable
data class ComicLanSourceDto(
    val id: String,
    val displayName: String,
    val itemCount: Int,
    val updatedAtMillis: Long = 0L,
)

@Serializable
data class ComicLanEntryDto(
    val key: String,
    val sourceId: String,
    val relativePath: String,
    val fileName: String,
    val formatName: String,
    val sizeBytes: Long? = null,
    val lastModifiedMillis: Long = 0L,
    val addedAtMillis: Long = 0L,
    val pageCount: Int = 0,
    val metadata: ComicLanMetadataDto? = null,
)

@Serializable
data class ComicLanCatalogPayload(
    val serverName: String = "",
    val serverId: String = "",
    val etag: String = "",
    val updatedAtMillis: Long = 0L,
    val sources: List<ComicLanSourceDto> = emptyList(),
    val entries: List<ComicLanEntryDto> = emptyList(),
)

@Serializable
data class ComicLanPingResponse(
    val serverName: String,
    val serverId: String,
    val itemCount: Int,
    val sourceCount: Int,
)

@Serializable
data class ComicLanPageDto(
    val index: Int,
    val entryName: String,
    val pageType: String = "STORY",
    val isDoublePage: Boolean = false,
    val imageWidth: Int? = null,
    val imageHeight: Int? = null,
)

@Serializable
data class ComicLanOpenResponse(
    val formatName: String,
    val pageCount: Int,
    val pages: List<ComicLanPageDto> = emptyList(),
    val metadata: ComicLanMetadataDto? = null,
)

@Serializable
data class ComicLanDimsResponse(
    val width: Int,
    val height: Int,
)

@Serializable
data class ComicLanSemanticEntryDto(
    val itemKey: String,
    val ownerKind: String,
    val ownerUuid: String,
    val modality: String,
    val modelId: String,
    val modelVersion: String,
    val dims: Int,
    val contentHash: String,
    val vectorB64: String,
    val snippet: String? = null,
    val updatedAt: Long = 0L,
)

@Serializable
data class ComicLanSemanticPayload(
    val etag: String = "",
    val entries: List<ComicLanSemanticEntryDto> = emptyList(),
)

@Serializable
data class ComicLanEmbedResponse(
    val modelVersion: String,
    val vectorB64: String,
)

@Serializable
data class ComicLanEndpoint(
    val host: String,
    val port: Int = COMIC_LAN_DEFAULT_PORT,
    val accessCode: String,
    val serverName: String = "",
)

data class ComicLanServerState(
    val isRunning: Boolean = false,
    val host: String? = null,
    val port: Int = COMIC_LAN_DEFAULT_PORT,
    val accessCode: String = "",
    val itemCount: Int = 0,
    val sourceCount: Int = 0,
    val lastClientAtMillis: Long = 0L,
    val error: String? = null,
)

sealed interface ComicLanPingResult {
    data class Ok(val info: ComicLanPingResponse) : ComicLanPingResult
    data object WrongCode : ComicLanPingResult
    data object RateLimited : ComicLanPingResult
    data object Unreachable : ComicLanPingResult
}

sealed interface ComicLanCatalogResult {
    data class Updated(val payload: ComicLanCatalogPayload) : ComicLanCatalogResult
    data object NotModified : ComicLanCatalogResult
    data object WrongCode : ComicLanCatalogResult
    data object Unreachable : ComicLanCatalogResult
}

sealed interface ComicLanSemanticResult {
    data class Updated(val payload: ComicLanSemanticPayload) : ComicLanSemanticResult
    data object NotModified : ComicLanSemanticResult
    data object WrongCode : ComicLanSemanticResult
    data object Unreachable : ComicLanSemanticResult
}

private val SAFE_LAN_LANG_REGEX = Regex("^[a-z]{2,3}$")
private val SAFE_LAN_PATCH_REGEX = Regex("^[A-Za-z0-9_-]{1,80}\\.png$")

fun isValidComicLanLang(lang: String): Boolean = SAFE_LAN_LANG_REGEX.matches(lang)
fun isValidComicLanPatchName(name: String): Boolean = SAFE_LAN_PATCH_REGEX.matches(name)

interface ComicLanServerProvider {
    fun currentCatalog(): ComicLanCatalogPayload
    suspend fun readCoverJpeg(comicKey: String, maxWidthPx: Int): ByteArray?
    suspend fun openComicInfo(comicKey: String): ComicLanOpenResponse?
    suspend fun renderComicPageBytes(comicKey: String, pageIndex: Int, maxWidthPx: Int): Pair<String, ByteArray>?
    suspend fun probeComicPageDimensions(comicKey: String, pageIndex: Int): Pair<Int, Int>?
    fun closeIdleSessions()
    suspend fun currentSemanticVectors(): ComicLanSemanticPayload = ComicLanSemanticPayload()
    suspend fun embedSemanticQuery(query: String): Pair<String, ByteArray>? = null
    suspend fun listComicTranslations(comicKey: String): List<String> = emptyList()
    suspend fun readTranslationManifestJson(comicKey: String, lang: String): ByteArray? = null
    suspend fun readTranslationPageJson(comicKey: String, lang: String, pageIndex: Int): ByteArray? = null
    suspend fun readTranslationPatchPng(comicKey: String, lang: String, patchName: String): ByteArray? = null
}

interface ComicLanHost {
    val isSupported: Boolean
    val state: StateFlow<ComicLanServerState>

    suspend fun start(
        preferredPort: Int = COMIC_LAN_DEFAULT_PORT,
        accessCode: String,
        provider: ComicLanServerProvider,
    ): Boolean

    fun updateAccessCode(accessCode: String)
    fun notifyCatalogUpdated(itemCount: Int, sourceCount: Int)
    fun refreshHostAddress() {}
    fun stop()
}

interface ComicLanClient {
    val isSupported: Boolean

    suspend fun ping(endpoint: ComicLanEndpoint): ComicLanPingResult
    suspend fun fetchCatalog(endpoint: ComicLanEndpoint, ifNoneMatch: String? = null): ComicLanCatalogResult
    suspend fun fetchCoverJpeg(endpoint: ComicLanEndpoint, comicKey: String, maxWidthPx: Int): ByteArray?
    suspend fun openComic(endpoint: ComicLanEndpoint, comicKey: String): ComicLanOpenResponse?
    suspend fun fetchPageBytes(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int, maxWidthPx: Int): ByteArray?
    suspend fun probePageDimensions(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int): Pair<Int, Int>?
    suspend fun fetchSemanticVectors(endpoint: ComicLanEndpoint, ifNoneMatch: String? = null): ComicLanSemanticResult =
        ComicLanSemanticResult.Unreachable
    suspend fun embedSemanticQuery(endpoint: ComicLanEndpoint, query: String): Pair<String, ByteArray>? = null
    suspend fun fetchComicTranslations(endpoint: ComicLanEndpoint, comicKey: String): List<String> = emptyList()
    suspend fun fetchTranslationManifestJson(endpoint: ComicLanEndpoint, comicKey: String, lang: String): ByteArray? = null
    suspend fun fetchTranslationPageJson(endpoint: ComicLanEndpoint, comicKey: String, lang: String, pageIndex: Int): ByteArray? = null
    suspend fun fetchTranslationPatchPng(endpoint: ComicLanEndpoint, comicKey: String, lang: String, patchName: String): ByteArray? = null
    fun close() {}
}

object UnavailableComicLanHost : ComicLanHost {
    override val isSupported: Boolean = false
    override val state: StateFlow<ComicLanServerState> = MutableStateFlow(ComicLanServerState())
    override suspend fun start(preferredPort: Int, accessCode: String, provider: ComicLanServerProvider): Boolean = false
    override fun updateAccessCode(accessCode: String) = Unit
    override fun notifyCatalogUpdated(itemCount: Int, sourceCount: Int) = Unit
    override fun stop() = Unit
}

object UnavailableComicLanClient : ComicLanClient {
    override val isSupported: Boolean = false
    override suspend fun ping(endpoint: ComicLanEndpoint): ComicLanPingResult = ComicLanPingResult.Unreachable
    override suspend fun fetchCatalog(endpoint: ComicLanEndpoint, ifNoneMatch: String?): ComicLanCatalogResult =
        ComicLanCatalogResult.Unreachable
    override suspend fun fetchCoverJpeg(endpoint: ComicLanEndpoint, comicKey: String, maxWidthPx: Int): ByteArray? = null
    override suspend fun openComic(endpoint: ComicLanEndpoint, comicKey: String): ComicLanOpenResponse? = null
    override suspend fun fetchPageBytes(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int, maxWidthPx: Int): ByteArray? = null
    override suspend fun probePageDimensions(endpoint: ComicLanEndpoint, comicKey: String, pageIndex: Int): Pair<Int, Int>? = null
}

fun generateComicLanAccessCode(): String = buildString(COMIC_LAN_CODE_LENGTH) {
    repeat(COMIC_LAN_CODE_LENGTH) {
        append(Random.nextInt(10))
    }
}

fun parseComicLanHostPort(
    raw: String,
    defaultPort: Int = COMIC_LAN_DEFAULT_PORT,
): Pair<String, Int>? {
    var trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("http://", ignoreCase = true)) {
        trimmed = trimmed.substring(7)
    } else if (trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed = trimmed.substring(8)
    }
    trimmed = trimmed.substringBefore('/').substringBefore('?').trim()
    if (trimmed.isEmpty()) return null

    if (trimmed.startsWith('[')) {
        val close = trimmed.indexOf(']')
        if (close <= 1) return null
        val host = trimmed.substring(1, close).trim()
        val after = trimmed.substring(close + 1).trim()
        val port = when {
            after.isEmpty() -> defaultPort
            after.startsWith(':') -> after.substring(1).toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            else -> return null
        }
        return if (host.isNotEmpty()) host to port else null
    }

    val colon = trimmed.lastIndexOf(':')
    if (colon > 0 && trimmed.indexOf(':') == colon) {
        val host = trimmed.substring(0, colon).trim()
        val portStr = trimmed.substring(colon + 1).trim()
        val port = portStr.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        return if (host.isNotEmpty() && host.none { it.isWhitespace() }) host to port else null
    }
    return if (trimmed.none { it.isWhitespace() || it == ':' }) trimmed to defaultPort else null
}

fun isValidComicLanKey(key: String): Boolean {
    if (key.isEmpty() || key.length > 96) return false
    return key.all { ch ->
        ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_' || ch == '.' || ch == '-'
    }
}

internal fun constantTimeEquals(a: String, b: String): Boolean {
    val ab = a.encodeToByteArray()
    val bb = b.encodeToByteArray()
    var diff = ab.size xor bb.size
    val n = minOf(ab.size, bb.size)
    for (i in 0 until n) {
        diff = diff or (ab[i].toInt() xor bb[i].toInt())
    }
    return diff == 0
}
