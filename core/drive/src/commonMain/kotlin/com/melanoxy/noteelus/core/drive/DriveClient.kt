package com.melanoxy.noteelus.core.drive

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.readRawBytes
import io.ktor.client.request.prepareRequest
import io.ktor.http.Url
import io.ktor.utils.io.ByteReadChannel
import io.ktor.http.content.ByteArrayContent
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.takeFrom
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random
import kotlin.time.Instant
import kotlin.uuid.Uuid

private const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
private const val ABOUT_URL = "https://www.googleapis.com/drive/v3/about"
private const val CHANGES_URL = "https://www.googleapis.com/drive/v3/changes"
private const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
const val FOLDER_MIME_TYPE_PUBLIC = "application/vnd.google-apps.folder"
const val GOOGLE_DOC_MIME_TYPE = "application/vnd.google-apps.document"
private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
private const val NOTE_MIME_TYPE = "text/plain"
private const val FIELDS = "id,name,parents,trashed,headRevisionId,md5Checksum,version,modifiedTime,createdTime,appProperties,size,thumbnailLink"
private const val MAX_RETRIES = 5
private const val DRIVE_TIMEOUT_MILLIS = 60_000L

// What sync writes in appProperties, its only marks on Drive. They are private to the app
const val DRIVE_KIND = "noteelus"
const val DRIVE_KIND_ROOT = "root"
const val DRIVE_KIND_SPACE = "space"
const val SPACE_COLOR = "color"
const val SPACE_POSITION = "position"
const val SPACE_DEFAULT_COLOR = "Default"
const val DRIVE_KIND_FOLDER = "folder"
const val DRIVE_KIND_CONTAINER = "container" // a folder of « Noteelus » that holds folders and notes
const val DRIVE_KIND_NOTE = "note"
const val DRIVE_KIND_ATTACHMENTS = "attachments" // the folder of « Noteelus » that holds the notes' files
const val DRIVE_KIND_ATTACHMENT = "attachment"
const val DRIVE_KIND_SHARE_MANIFESTS = "share-manifests" // the folder of « Noteelus » that holds public share manifests
const val DRIVE_KIND_SHARE_MANIFEST = "share-manifest"
const val DRIVE_SHARE_MANIFESTS_NAME = "Shared"
const val DRIVE_PUBLIC_EXPORTS_NAME = "Public Shares"
const val DRIVE_KIND_PUBLIC_EXPORT_ROOT = "publicExports"
const val DRIVE_KIND_PUBLIC_EXPORT_FOLDER = "publicExportFolder"
const val DRIVE_KIND_PUBLIC_EXPORT_DOC = "publicExportDoc"
const val DRIVE_KIND_PUBLIC_EXPORT_ATTACHMENT = "publicExportAttachment"
const val DRIVE_KIND_AGENDA = "agenda"
const val DRIVE_AGENDA_FILE_NAME = "agenda.json"
const val DRIVE_KIND_COMICS = "comics-state"
const val DRIVE_COMICS_FILE_NAME = "comics-state.json"
const val DRIVE_KIND_COMICS_CATALOG = "comics-catalog"
const val DRIVE_COMICS_CATALOG_FILE_NAME = "comics-catalog.json"
const val DRIVE_COMICS_CATALOG_HASH = "catalogHash"
const val DRIVE_KIND_COMIC_COVERS_FOLDER = "comic-covers"
const val DRIVE_COMIC_COVERS_FOLDER_NAME = "ComicCovers"
const val DRIVE_KIND_COMIC_COVER_MANIFEST = "comic-cover-manifest"
const val DRIVE_COMIC_COVER_MANIFEST_NAME = "manifest.json"
const val DRIVE_COMIC_COVER_MANIFEST_HASH = "manifestHash"
const val DRIVE_KIND_COMIC_COVER_PACK = "comic-cover-pack"
const val DRIVE_COMIC_COVER_PACK_ID = "packId"
const val DRIVE_KIND_COMIC_CLOUD_FOLDER = "comic-cloud"
const val DRIVE_COMIC_CLOUD_FOLDER_NAME = "ComicCloud"
const val DRIVE_KIND_COMIC_CLOUD_FILE = "comic-cloud-file"
const val DRIVE_COMIC_KEY = "comicKey"
const val DRIVE_COMIC_EXT = "comicExt"
const val DRIVE_KIND_EXPLORER_ORDER = "explorer-order"
const val DRIVE_EXPLORER_ORDER_FILE_NAME = "explorer-order.json"
const val DRIVE_KIND_SEMANTIC_INDEX = "semantic-index"
const val DRIVE_SEMANTIC_INDEX_FILE_NAME = "semantic-index.nidx"
const val DRIVE_KIND_COMIC_SEMANTIC_INDEX = "comic-semantic-index"
const val DRIVE_COMIC_SEMANTIC_INDEX_FILE_NAME = "comic-semantic-index.nidx"
const val DRIVE_KIND_SEALED_SEMANTIC_INDEX = "sealed-semantic-index"
const val DRIVE_SEALED_SEMANTIC_INDEX_FILE_NAME = "sealed-semantic-index.nidx"
const val DRIVE_UUID = "uuid"
const val DRIVE_STORED_NAME = "stored" // an attachment's name in the notes, which Drive's own name may stop being
const val NOTE_CONTENT_MD5 = "contentMd5" // MD5 of the last content Noteelus wrote, to detect external Drive edits
const val NOTE_SYNC_ID = "syncId" // Monotonic Noteelus write generation, private to appProperties
const val NOTE_MEDIA_STORAGE = "mediaStorage" // Per-note attachment storage policy (LOCAL / ONLINE_ONLY)
const val NOTE_ICON = "noteIcon" // Per-note custom icon wire value
const val NOTE_ICON_COLOR = "noteIconColor" // Per-note custom icon accent color name

// AI agent entry-point files maintained at the root of each synced « Noteelus » folder
const val DRIVE_KIND_AGENT_GUIDE = "agent-guide" // AGENTS.md
const val DRIVE_KIND_AGENT_INBOX = "agent-inbox" // INBOX.md
const val DRIVE_KIND_AGENT_INDEX = "agent-index" // INDEX.md
const val DRIVE_AGENT_DOC_VERSION = "docVersion"
const val DRIVE_AGENT_CONTENT_MD5 = "contentMd5"

// An encrypted container on Drive (docs/design/encrypted-containers.md, §6): a folder of « Noteelus »
// whose name and colour are readable, everything in it a flat file named by its uuid. Kinds and uuids
// only in appProperties: no ciphertext fits there, and no editing date is in clear
const val DRIVE_KIND_SEALED_CONTAINER = "sealed-container"
const val DRIVE_KIND_CONTAINER_KEY = "container-key" // <container uuid>.nkey, the key file
const val DRIVE_KIND_SEALED_FOLDER = "sealed-folder" // <folder uuid>.nfolder
const val DRIVE_KIND_SEALED_NOTE = "sealed-note" // <note uuid>.nnote, in Drive's trash = in the Corbeille
const val DRIVE_KIND_SEALED_FILE = "sealed-file" // <file uuid>.nfile, stored = the uuid part of its stored name
const val DRIVE_KIND_SEALED_POSTER = "sealed-poster" // <file uuid>.nposter, stored = the uuid part of its stored name
const val DRIVE_SEALED_KEY_FP = "keyFp" // zero-knowledge 16-hex-char fingerprint of the container key that sealed the file
const val DRIVE_SEALED_NOTE_FOLDER = "folder" // a sealed note's folder uuid, empty directly in its container
const val SEALED_MIME_TYPE = "application/octet-stream"

// A picture, a sound or a video can take minutes to go across, where a note takes a moment
private const val FILE_TIMEOUT_MILLIS = 30 * 60_000L
private const val UPLOAD_HOST = "https://www.googleapis.com/"

// A file goes up in pieces of this size, read from the disk one at a time: a large video never
// sits whole in memory. Drive takes pieces in multiples of 256 KiB, the last one excepted
const val UPLOAD_PIECE_BYTES = 8 * 1024 * 1024
const val UPLOAD_PIECE_UNIT = 256 * 1024
private const val RESUME_INCOMPLETE = 308

// A file or a folder on Drive, as sync reads it
data class DriveFile(
    val id: String,
    val name: String,
    val parents: List<String>,
    val trashed: Boolean,
    val revision: String, // changes when the content does, and only then
    val modifiedTime: Instant,
    val createdTime: Instant,
    val appProperties: Map<String, String>,
    val size: Long? = null, // in bytes for files (Drive reports size for any file, null for folders)
    // Drive's `version`: changes with any change, its name, place, trash and properties too. A plain
    // note's title is its name, which leaves the revision as it was (the review of K5)
    val version: String = "",
    // Drive's MD5 hex checksum of file content bytes, empty for folders or when absent
    val md5Checksum: String = "",
    val thumbnailLink: String? = null,
)

data class DrivePermission(
    val id: String,
    val type: String,
    val role: String,
)

data class DriveChange(
    val fileId: String,
    val removed: Boolean,
    val file: DriveFile?,
)

data class DriveChangesPage(
    val changes: List<DriveChange>,
    val newStartPageToken: String,
)

// What a call to Drive can end with, never with a url, a token or a text in it
sealed class DriveException(message: String) : Exception(message) {
    // No network, or no answer in time: sync waits for the next try, it is not an error to show
    class Offline : DriveException("Drive could not be reached")

    // No token, or Drive refused a fresh one too: the account must reconnect
    class Unauthorized : DriveException("Drive refused the sign-in")

    class Http(
        val status: Int,
        val reason: String?,
        val retryAfterMillis: Long? = null,
    ) : DriveException("Drive answered $status ${reason.orEmpty()}") {
        val isRateLimit: Boolean get() = status == 429 || reason in RATE_LIMIT_REASONS
    }
}

private val RATE_LIMIT_REASONS = setOf("rateLimitExceeded", "userRateLimitExceeded", "sharingRateLimitExceeded")

// A client for Drive: no redirect is followed, so the token goes to Google alone, and a status is
// read, not thrown
fun driveHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) { configureDrive() }

fun <T : HttpClientEngineConfig> driveHttpClient(engineFactory: HttpClientEngineFactory<T>): HttpClient =
    HttpClient(engineFactory) { configureDrive() }

private fun <T : HttpClientEngineConfig> HttpClientConfig<T>.configureDrive() {
    followRedirects = false
    expectSuccess = false
    install(HttpTimeout) { requestTimeoutMillis = DRIVE_TIMEOUT_MILLIS }
}

// The calls of Drive v3 that sync makes. A 401 asks auth for a fresh token once; a rate limit (429,
// or 403 with a rate limit reason) and a server error are tried again after a growing pause
class DriveClient(
    private val http: HttpClient,
    private val auth: DriveAuth,
    private val pieceBytes: Int = UPLOAD_PIECE_BYTES, // smaller only in tests
    private val pause: suspend (millis: Long) -> Unit = { delay(it) },
) {

    init {
        require(pieceBytes > 0 && pieceBytes % UPLOAD_PIECE_UNIT == 0) { "a piece is a multiple of 256 KiB" }
    }

    // Builds another client sharing this HTTP engine & settings for a secondary DriveAuth account.
    fun withAuth(otherAuth: DriveAuth): DriveClient = DriveClient(http, otherAuth, pieceBytes, pause)

    // Exposes a fresh OAuth token for same-origin RAM-only Web media streaming (stream-worker.js).
    suspend fun accessToken(forceRefresh: Boolean = false): String? = auth.accessToken(forceRefresh)

    // Unauthenticated public downloader sharing this HTTP client/engine.
    fun publicDownloader(): PublicDriveDownloader = PublicDriveDownloader(http)

    // The visible « Noteelus » folder. The oldest one if two devices made one at the same time,
    // so that both pick the same
    suspend fun findRoot(): DriveFile? {
        return list("appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_ROOT' } and trashed = false").firstOrNull()
    }

    // What the account uses in all on Drive, and its limit when it has one (null on an account
    // with no limit)
    suspend fun storageQuota(): Pair<Long, Long?>? {
        val quota = json.decodeFromString<AboutQuotaJson>(
            call {
                method = HttpMethod.Get
                url.takeFrom(ABOUT_URL)
                parameter("fields", "storageQuota(limit,usage)")
            }
        ).storageQuota ?: return null
        val usage = quota.usage?.toLongOrNull() ?: return null
        return usage to quota.limit?.toLongOrNull()
    }

    // Every space, container, folder, note and the attachments folder sync made, in the Corbeille or not,
    // all pages, those of the encrypted containers too (their key files, folders and notes, not their files):
    // a device sees a container turn sealed in the very listing it reads its plain notes from. modifiedAfter only
    // lists what changed since: a deletion does not show there
    suspend fun listItems(modifiedAfter: Instant? = null): List<DriveFile> {
        val kinds = listOf(
            DRIVE_KIND_SPACE,
            DRIVE_KIND_ATTACHMENTS,
            DRIVE_KIND_CONTAINER, DRIVE_KIND_FOLDER, DRIVE_KIND_NOTE,
            DRIVE_KIND_SEALED_CONTAINER, DRIVE_KIND_CONTAINER_KEY, DRIVE_KIND_SEALED_FOLDER, DRIVE_KIND_SEALED_NOTE,
            DRIVE_KIND_AGENT_GUIDE, DRIVE_KIND_AGENT_INBOX, DRIVE_KIND_AGENT_INDEX,
            DRIVE_KIND_EXPLORER_ORDER,
        ).joinToString(" or ", "(", ")") { "appProperties has { key='$DRIVE_KIND' and value='$it' }" }
        return list(if (modifiedAfter == null) kinds else "$kinds and modifiedTime > '$modifiedAfter'")
    }

    // Same as listItems() plus DRIVE_KIND_ROOT so a full sync loads the root folder and all items
    // in a single Drive listing call instead of issuing a separate findRoot() request.
    suspend fun listSyncItems(): List<DriveFile> {
        val kinds = listOf(
            DRIVE_KIND_ROOT,
            DRIVE_KIND_SPACE,
            DRIVE_KIND_ATTACHMENTS,
            DRIVE_KIND_CONTAINER, DRIVE_KIND_FOLDER, DRIVE_KIND_NOTE,
            DRIVE_KIND_SEALED_CONTAINER, DRIVE_KIND_CONTAINER_KEY, DRIVE_KIND_SEALED_FOLDER, DRIVE_KIND_SEALED_NOTE,
            DRIVE_KIND_AGENT_GUIDE, DRIVE_KIND_AGENT_INBOX, DRIVE_KIND_AGENT_INDEX,
            DRIVE_KIND_EXPLORER_ORDER,
        ).joinToString(" or ", "(", ")") { "appProperties has { key='$DRIVE_KIND' and value='$it' }" }
        return list(kinds)
    }

    // Plain attachments, sealed files (.nfile), and sealed video posters (.nposter), trashed or not,
    // in one Drive listing request (trashed media still consumes Drive quota).
    suspend fun listAllMediaFiles(): List<DriveFile> {
        return list(
            "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_ATTACHMENT' } or " +
                "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEALED_FILE' } or " +
                "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEALED_POSTER' }"
        )
    }

    suspend fun getStartPageToken(): String {
        return json.decodeFromString<StartPageTokenJson>(
            call {
                method = HttpMethod.Get
                url.takeFrom("$CHANGES_URL/startPageToken")
                parameter("spaces", "drive")
            }
        ).startPageToken
    }

    // Lists all incremental Drive changes since [pageToken], or returns null if the token expired/invalid (400/410).
    suspend fun listChanges(pageToken: String): DriveChangesPage? {
        val changes = mutableListOf<DriveChange>()
        var currentPageToken: String? = pageToken
        var nextStartToken = pageToken
        try {
            while (currentPageToken != null) {
                val page = json.decodeFromString<ChangeListJson>(
                    call {
                        method = HttpMethod.Get
                        url.takeFrom(CHANGES_URL)
                        parameter("pageToken", currentPageToken)
                        parameter("pageSize", 1000)
                        parameter("spaces", "drive")
                        parameter("includeRemoved", "true")
                        parameter("restrictToMyDrive", "true")
                        parameter("fields", "nextPageToken,newStartPageToken,changes(fileId,removed,file($FIELDS))")
                    }
                )
                changes += page.changes.map { entry ->
                    DriveChange(
                        fileId = entry.fileId,
                        removed = entry.removed,
                        file = entry.file?.toDriveFile(),
                    )
                }
                page.newStartPageToken?.takeIf { it.isNotBlank() }?.let { nextStartToken = it }
                currentPageToken = page.nextPageToken?.takeIf { it.isNotBlank() }
            }
        } catch (expired: DriveException.Http) {
            if (expired.status == 400 || expired.status == 410) return null
            throw expired
        }
        return DriveChangesPage(changes = changes, newStartPageToken = nextStartToken)
    }

    suspend fun listTrashedSealedFiles(folderId: String): List<DriveFile> {
        return list(
            "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEALED_FILE' } " +
                "and '$folderId' in parents and trashed = true"
        ).filter { it.trashed }
    }

    // Both sealed files (.nfile) and sealed video posters (.nposter) in one Drive listing request
    suspend fun listSealedFilesAndPosters(): List<DriveFile> {
        return list(
            "(appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEALED_FILE' } or " +
                "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEALED_POSTER' }) and trashed = false"
        )
    }

    suspend fun listAgendaFiles(spaceFolderId: String): List<DriveFile> =
        list("'$spaceFolderId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_AGENDA' } and trashed = false")

    suspend fun listComicStateFiles(parentFolderId: String): List<DriveFile> =
        list("'$parentFolderId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_COMICS' } and trashed = false")

    suspend fun listComicCatalogFiles(parentFolderId: String): List<DriveFile> =
        list("'$parentFolderId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_COMICS_CATALOG' } and trashed = false")

    suspend fun findComicCoversFolder(rootId: String): DriveFile? =
        list("'$rootId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_COMIC_COVERS_FOLDER' } and trashed = false").firstOrNull()

    suspend fun findOrCreateComicCoversFolder(rootId: String): DriveFile =
        findComicCoversFolder(rootId)
            ?: createFolder(
                name = DRIVE_COMIC_COVERS_FOLDER_NAME,
                parentId = rootId,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_COMIC_COVERS_FOLDER),
            )

    suspend fun listComicCoverManifestFiles(coversFolderId: String): List<DriveFile> =
        list("'$coversFolderId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_COMIC_COVER_MANIFEST' } and trashed = false")

    suspend fun findComicCloudFolder(rootId: String): DriveFile? =
        list("'$rootId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_COMIC_CLOUD_FOLDER' } and trashed = false").firstOrNull()

    suspend fun findOrCreateComicCloudFolder(rootId: String): DriveFile =
        findComicCloudFolder(rootId)
            ?: createFolder(
                name = DRIVE_COMIC_CLOUD_FOLDER_NAME,
                parentId = rootId,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_COMIC_CLOUD_FOLDER),
            )

    suspend fun listComicCloudFiles(cloudFolderId: String): List<DriveFile> =
        list("'$cloudFolderId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_COMIC_CLOUD_FILE' } and trashed = false")

    suspend fun listSemanticIndexFiles(spaceFolderId: String): List<DriveFile> =
        list("'$spaceFolderId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEMANTIC_INDEX' } and trashed = false")

    suspend fun listComicSemanticIndexFiles(parentFolderId: String): List<DriveFile> =
        list("'$parentFolderId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_COMIC_SEMANTIC_INDEX' } and trashed = false")

    suspend fun listSealedSemanticIndexFiles(containerFolderId: String): List<DriveFile> =
        list("'$containerFolderId' in parents and appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEALED_SEMANTIC_INDEX' } and trashed = false")

    private fun escapeDriveQueryLiteral(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'")

    suspend fun listSealedPosterCopies(folderId: String, fileUuid: String): List<DriveFile> {
        return list(
            "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEALED_POSTER' } " +
                "and appProperties has { key='$DRIVE_STORED_NAME' and value='${escapeDriveQueryLiteral(fileUuid)}' } " +
                "and '${escapeDriveQueryLiteral(folderId)}' in parents and trashed = false"
        )
    }

    suspend fun findSealedFile(folderId: String, fileUuid: String): DriveFile? {
        return listSealedFileCopies(folderId, fileUuid)
            .maxWithOrNull(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })
    }

    suspend fun listSealedFileCopies(folderId: String, fileUuid: String): List<DriveFile> {
        return list(
            "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEALED_FILE' } " +
                "and appProperties has { key='$DRIVE_STORED_NAME' and value='${escapeDriveQueryLiteral(fileUuid)}' } " +
                "and '${escapeDriveQueryLiteral(folderId)}' in parents and trashed = false"
        )
    }

    suspend fun listSealedFileCopiesByUuid(fileUuid: String): List<DriveFile> {
        return list(
            "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SEALED_FILE' } " +
                "and appProperties has { key='$DRIVE_STORED_NAME' and value='${escapeDriveQueryLiteral(fileUuid)}' } " +
                "and trashed = false"
        )
    }

    private suspend fun list(query: String): List<DriveFile> {
        val files = mutableListOf<DriveFile>()
        var pageToken: String? = null
        do {
            val page = json.decodeFromString<FileListJson>(
                call {
                    method = HttpMethod.Get
                    url.takeFrom(FILES_URL)
                    parameter("q", query)
                    parameter("spaces", "drive")
                    parameter("orderBy", "createdTime")
                    parameter("pageSize", 1000)
                    parameter("fields", "nextPageToken,files($FIELDS)")
                    pageToken?.let { parameter("pageToken", it) }
                }
            )
            files += page.files.map { it.toDriveFile() }
            pageToken = page.nextPageToken
        } while (pageToken != null)
        return files
    }

    // The folder of the notes' files in the « Noteelus » folder rootId, null until one is made
    suspend fun findAttachmentsFolder(rootId: String): DriveFile? {
        return list("appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_ATTACHMENTS' } and '$rootId' in parents and trashed = false").firstOrNull()
    }

    // Every file of a note on Drive, out of the trash, oldest first
    suspend fun listAttachments(): List<DriveFile> {
        return list("appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_ATTACHMENT' } and trashed = false")
    }

    // Those in Drive's own Corbeille, where a file no note named any more on a device went
    // (docs/design/note-files.md): one a device still wants is taken back from there
    suspend fun listTrashedAttachments(): List<DriveFile> {
        return list("appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_ATTACHMENT' } and trashed = true").filter { it.trashed }
    }

    suspend fun findAttachment(storedName: String): DriveFile? {
        return list(
            "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_ATTACHMENT' } " +
                "and appProperties has { key='$DRIVE_STORED_NAME' and value='${escapeDriveQueryLiteral(storedName)}' } and trashed = false"
        ).firstOrNull()
    }

    suspend fun downloadThumbnail(thumbnailLink: String): ByteArray? {
        val upgraded = thumbnailLink.replace(Regex("=s\\d+$"), "=s640")
        val candidates = if (upgraded != thumbnailLink) listOf(upgraded, thumbnailLink) else listOf(thumbnailLink)
        for (candidate in candidates) {
            val bytes = fetchTrustedThumbnail(candidate, withAuth = false)
                ?: fetchTrustedThumbnail(candidate, withAuth = true)
            if (bytes != null && bytes.isNotEmpty()) return bytes
        }
        return null
    }

    private suspend fun fetchTrustedThumbnail(initialUrl: String, withAuth: Boolean = false): ByteArray? {
        var currentUrl = initialUrl
        var refreshed = false
        var forceRefresh = false
        repeat(3) {
            if (!isTrustedGoogleHost(currentUrl)) return null
            val sendAuth = withAuth && (runCatching { Url(currentUrl).host.lowercase() }.getOrNull() == "www.googleapis.com")
            val token = if (sendAuth) {
                runCatching { auth.accessToken(forceRefresh) }.getOrNull() ?: return null
            } else null
            forceRefresh = false
            var redirectTarget: String? = null
            var retryUnauthorized = false
            val bytes = try {
                http.prepareRequest {
                    method = HttpMethod.Get
                    url.takeFrom(currentUrl)
                    token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                }.execute { response ->
                    val code = response.status.value
                    when {
                        code in 200..299 -> response.readRawBytes()
                        code == 401 && withAuth && !refreshed -> {
                            retryUnauthorized = true
                            null
                        }
                        code in listOf(301, 302, 303, 307, 308) -> {
                            redirectTarget = response.headers[HttpHeaders.Location]
                            null
                        }
                        else -> null
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return null
            }
            if (bytes != null) return bytes
            if (retryUnauthorized) {
                refreshed = true
                forceRefresh = true
            } else if (redirectTarget != null) {
                currentUrl = redirectTarget!!
            } else {
                return null
            }
        }
        return null
    }

    private fun isTrustedGoogleHost(url: String): Boolean {
        val parsed = runCatching { Url(url) }.getOrNull() ?: return false
        if (parsed.protocol.name != "https") return false
        val host = parsed.host.lowercase()
        return host == "googleusercontent.com" || host.endsWith(".googleusercontent.com") ||
            host == "google.com" || host.endsWith(".google.com") ||
            host == "googleapis.com" || host.endsWith(".googleapis.com")
    }

    suspend fun findShareManifestsFolder(rootId: String): DriveFile? {
        return list("appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SHARE_MANIFESTS' } and '$rootId' in parents and trashed = false").firstOrNull()
    }

    suspend fun findPublicExportsFolder(rootId: String): DriveFile? {
        return list("appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_PUBLIC_EXPORT_ROOT' } and '$rootId' in parents and trashed = false").firstOrNull()
    }

    suspend fun listChildren(parentId: String): List<DriveFile> {
        return list("'$parentId' in parents and trashed = false")
    }

    suspend fun findShareManifest(manifestsFolderId: String, itemUuid: String): DriveFile? {
        return list(
            "appProperties has { key='$DRIVE_KIND' and value='$DRIVE_KIND_SHARE_MANIFEST' } " +
                "and appProperties has { key='$DRIVE_UUID' and value='$itemUuid' } " +
                "and '$manifestsFolderId' in parents and trashed = false"
        ).firstOrNull()
    }

    suspend fun listPermissions(fileId: String): List<DrivePermission> {
        val body = call {
            method = HttpMethod.Get
            url.takeFrom("$FILES_URL/$fileId/permissions")
            parameter("fields", "permissions(id,type,role)")
        }
        return json.decodeFromString<PermissionListJson>(body).permissions.map {
            DrivePermission(id = it.id, type = it.type, role = it.role)
        }
    }

    // Grants public read-only ("anyone with the link" / reader) permission idempotently.
    suspend fun setPublicReaderPermission(fileId: String): DrivePermission {
        val existing = listPermissions(fileId).filter { it.type == "anyone" }
        existing.firstOrNull { it.role == "reader" }?.let { matching ->
            existing.filter { it.id != matching.id }.forEach { extra -> deletePermission(fileId, extra.id) }
            return matching
        }
        existing.forEach { old -> deletePermission(fileId, old.id) }
        val payload = buildJsonObject {
            put("type", "anyone")
            put("role", "reader")
        }
        val body = call {
            method = HttpMethod.Post
            url.takeFrom("$FILES_URL/$fileId/permissions")
            parameter("fields", "id,type,role")
            setBody(TextContent(payload.toString(), ContentType.Application.Json))
        }
        val parsed = json.decodeFromString<PermissionJson>(body)
        return DrivePermission(id = parsed.id, type = parsed.type, role = parsed.role)
    }

    suspend fun removePublicPermission(fileId: String) {
        val existing = listPermissions(fileId).filter { it.type == "anyone" }
        existing.forEach { perm -> deletePermission(fileId, perm.id) }
    }

    private suspend fun deletePermission(fileId: String, permissionId: String) {
        try {
            call {
                method = HttpMethod.Delete
                url.takeFrom("$FILES_URL/$fileId/permissions/$permissionId")
            }
        } catch (gone: DriveException.Http) {
            if (gone.status != 404) throw gone
        }
    }

    suspend fun createFolder(name: String, parentId: String?, appProperties: Map<String, String>): DriveFile {
        val metadata = metadata(name, appProperties) {
            put("mimeType", FOLDER_MIME_TYPE)
            if (parentId != null) put("parents", buildJsonArray { add(JsonPrimitive(parentId)) })
        }
        return parse(
            call {
                method = HttpMethod.Post
                url.takeFrom(FILES_URL)
                parameter("fields", FIELDS)
                setBody(TextContent(metadata.toString(), ContentType.Application.Json))
            }
        )
    }

    // A small text file: a note, or a sealed item as Base64 in JSON (mimeType then octet-stream)
    suspend fun createFile(
        name: String,
        parentId: String,
        appProperties: Map<String, String>,
        content: String,
        mimeType: String = NOTE_MIME_TYPE,
        contentMimeType: String = mimeType,
    ): DriveFile {
        val metadata = metadata(name, appProperties) {
            put("mimeType", mimeType)
            put("parents", buildJsonArray { add(JsonPrimitive(parentId)) })
        }
        return parse(
            call {
                method = HttpMethod.Post
                url.takeFrom(UPLOAD_URL)
                parameter("uploadType", "multipart")
                parameter("fields", FIELDS)
                setBody(multipart(metadata, content, contentMimeType))
            }
        )
    }

    suspend fun copyFile(
        fileId: String,
        name: String,
        parentId: String,
        appProperties: Map<String, String> = emptyMap(),
    ): DriveFile {
        val metadata = metadata(name, appProperties) {
            put("parents", buildJsonArray { add(JsonPrimitive(parentId)) })
        }
        return parse(
            call {
                method = HttpMethod.Post
                url.takeFrom("$FILES_URL/$fileId/copy")
                parameter("fields", FIELDS)
                setBody(TextContent(metadata.toString(), ContentType.Application.Json))
            }
        )
    }

    suspend fun download(fileId: String): String {
        return call {
            method = HttpMethod.Get
            url.takeFrom("$FILES_URL/$fileId")
            parameter("alt", "media")
        }
    }

    // A file of any size, its bytes as they are, in a resumable upload: Drive's multipart upload is
    // for small files only. The first call gives the address the bytes go to, which must be Google's;
    // then each piece, read by readPiece from offset when it goes, length bytes. A piece Drive failed
    // on is sent again from where Drive says it stopped. A cut network ends the upload: Drive makes
    // the file only with its last piece, so the next pass starts a new one and nothing is left twice
    suspend fun uploadFile(
        name: String,
        parentId: String,
        appProperties: Map<String, String>,
        size: Long,
        mimeType: String,
        readPiece: suspend (offset: Long, length: Int) -> ByteArray,
    ): DriveFile {
        val metadata = metadata(name, appProperties) {
            put("mimeType", mimeType)
            put("parents", buildJsonArray { add(JsonPrimitive(parentId)) })
        }
        val session = callFor({ it.headers[HttpHeaders.Location] }) {
            method = HttpMethod.Post
            url.takeFrom(UPLOAD_URL)
            parameter("uploadType", "resumable")
            parameter("fields", FIELDS)
            header("X-Upload-Content-Type", mimeType)
            header("X-Upload-Content-Length", size.toString())
            setBody(TextContent(metadata.toString(), ContentType.Application.Json))
        }
        if (session == null || !session.startsWith(UPLOAD_HOST)) throw DriveException.Http(502, "noUploadSession")
        val type = ContentType.parse(mimeType)
        var sent = 0L
        var failures = 0
        var stalled = 0
        while (true) {
            val length = minOf(pieceBytes.toLong(), size - sent).toInt()
            val piece = readPiece(sent, length)
            // A stored file never changes: one that did is not sent half old, half new
            check(piece.size == length) { "the file changed while it went up" }
            val step = try {
                callFor(::uploadStep, accept = { it == RESUME_INCOMPLETE }, retry = false) {
                    method = HttpMethod.Put
                    url.takeFrom(session)
                    timeout { requestTimeoutMillis = FILE_TIMEOUT_MILLIS }
                    // An empty file is whole with its one empty piece
                    if (size > 0) header(HttpHeaders.ContentRange, "bytes $sent-${sent + length - 1}/$size")
                    setBody(ByteArrayContent(piece, type))
                }
            } catch (failed: DriveException.Http) {
                if (!(failed.isRateLimit || failed.status >= 500) || failures >= MAX_RETRIES) throw failed
                val backoff = (1000L shl failures) + Random.nextLong(1000)
                pause(maxOf(backoff, failed.retryAfterMillis ?: 0L))
                failures++
                // Where Drive stopped: part of the piece may have arrived
                callFor(::uploadStep, accept = { it == RESUME_INCOMPLETE }) {
                    method = HttpMethod.Put
                    url.takeFrom(session)
                    header(HttpHeaders.ContentRange, "bytes */$size")
                    setBody(ByteArrayContent(ByteArray(0), type))
                }
            }
            when (step) {
                is UploadStep.Done -> return step.file
                is UploadStep.Received -> {
                    // An answer that holds no more than before, again and again, ends the upload:
                    // a phone must not send the same piece forever
                    if (step.bytes > sent) {
                        failures = 0
                        stalled = 0
                    } else if (++stalled > MAX_RETRIES) {
                        throw DriveException.Http(502, "uploadStalled")
                    }
                    sent = step.bytes
                }
            }
        }
    }

    // The same from bytes in memory, for a small file
    suspend fun uploadFile(name: String, parentId: String, appProperties: Map<String, String>, bytes: ByteArray, mimeType: String): DriveFile =
        uploadFile(name, parentId, appProperties, bytes.size.toLong(), mimeType) { offset, length ->
            bytes.copyOfRange(offset.toInt(), offset.toInt() + length)
        }

    // A piece's answer: the file, once whole, or how many bytes Drive holds, its Range « bytes=0-N »
    // (none when it holds nothing yet)
    private suspend fun uploadStep(response: HttpResponse): UploadStep {
        if (response.status.value != RESUME_INCOMPLETE) return UploadStep.Done(parse(response.bodyAsText()))
        val last = response.headers["Range"]?.substringAfterLast('-')?.toLongOrNull()
        return UploadStep.Received(if (last == null) 0 else last + 1)
    }

    // A file's bytes as they are, handed to save as they come: a large video is never held whole
    suspend fun downloadTo(fileId: String, save: suspend (ByteReadChannel) -> Unit) {
        callFor({ save(it.bodyAsChannel()) }) {
            method = HttpMethod.Get
            url.takeFrom("$FILES_URL/$fileId")
            parameter("alt", "media")
            timeout { requestTimeoutMillis = FILE_TIMEOUT_MILLIS }
        }
    }

    // Downloads a file's raw binary payload into memory (used for bounded packs such as NCCP cover packs).
    suspend fun downloadBytes(fileId: String): ByteArray =
        callFor({ it.readRawBytes() }) {
            method = HttpMethod.Get
            url.takeFrom("$FILES_URL/$fileId")
            parameter("alt", "media")
            timeout { requestTimeoutMillis = FILE_TIMEOUT_MILLIS }
        }

    // Downloads an inclusive byte range [start, endInclusive] of a Drive file for streaming playback
    suspend fun downloadRange(fileId: String, start: Long, endInclusive: Long): ByteArray {
        require(start >= 0L && endInclusive >= start)
        return callFor({ response ->
            val raw = response.readRawBytes()
            if (response.status.value == 206) {
                raw
            } else {
                val from = start.coerceAtMost(raw.size.toLong()).toInt()
                val to = (endInclusive + 1L).coerceAtMost(raw.size.toLong()).toInt()
                if (from >= to) ByteArray(0) else raw.copyOfRange(from, to)
            }
        }, accept = { it == 206 }) {
            method = HttpMethod.Get
            url.takeFrom("$FILES_URL/$fileId")
            parameter("alt", "media")
            header(HttpHeaders.Range, "bytes=$start-$endInclusive")
            timeout { requestTimeoutMillis = DRIVE_TIMEOUT_MILLIS }
        }
    }

    // The file's current metadata now, null when it is gone.
    suspend fun fileMetadata(fileId: String): DriveFile? {
        return try {
            parse(
                call {
                    method = HttpMethod.Get
                    url.takeFrom("$FILES_URL/$fileId")
                    parameter("fields", FIELDS)
                }
            )
        } catch (gone: DriveException.Http) {
            if (gone.status == 404) null else throw gone
        }
    }

    // The file's content revision now, null when it is gone. Drive v3 has no If-Match: read just
    // before a write, it leaves a window of a moment instead of the whole sync
    suspend fun revision(fileId: String): String? = fileMetadata(fileId)?.revision

    // Each argument left null stays as it is on Drive. In appProperties a null value removes the key
    suspend fun update(
        fileId: String,
        name: String? = null,
        trashed: Boolean? = null,
        appProperties: Map<String, String?>? = null,
        moveFrom: String? = null,
        moveTo: String? = null,
        content: String? = null,
        mimeType: String = NOTE_MIME_TYPE, // of the content
        contentMimeType: String = mimeType,
        metadataMimeType: String? = null,
    ): DriveFile {
        val metadata = buildJsonObject {
            name?.let { put("name", it) }
            metadataMimeType?.let { put("mimeType", it) }
            trashed?.let { put("trashed", it) }
            appProperties?.let { properties ->
                put("appProperties", buildJsonObject { properties.forEach { (key, value) -> put(key, value?.let(::JsonPrimitive) ?: JsonNull) } })
            }
        }
        return parse(
            call {
                method = HttpMethod.Patch
                url.takeFrom(if (content == null) "$FILES_URL/$fileId" else "$UPLOAD_URL/$fileId")
                if (content != null) parameter("uploadType", "multipart")
                parameter("fields", FIELDS)
                if (moveTo != null) {
                    parameter("addParents", moveTo)
                    moveFrom?.let { parameter("removeParents", it) }
                }
                setBody(if (content == null) TextContent(metadata.toString(), ContentType.Application.Json) else multipart(metadata, content, contentMimeType))
            }
        )
    }

    suspend fun rename(fileId: String, name: String): DriveFile = update(fileId, name = name)

    suspend fun move(fileId: String, from: String, to: String): DriveFile = update(fileId, moveFrom = from, moveTo = to)

    // Into Drive's own trash, which Drive empties after 30 days
    suspend fun trash(fileId: String, trashed: Boolean = true): DriveFile = update(fileId, trashed = trashed)

    // For good. A file already gone is not an error
    suspend fun delete(fileId: String) {
        try {
            call {
                method = HttpMethod.Delete
                url.takeFrom("$FILES_URL/$fileId")
            }
        } catch (gone: DriveException.Http) {
            if (gone.status != 404) throw gone
        }
    }

    // One call, with its token and its tries. The body of a success
    private suspend fun call(setUp: HttpRequestBuilder.() -> Unit): String = callFor({ it.bodyAsText() }, setUp = setUp)

    // The same, read from a success by read, or from another status accept takes, as an upload's
    // 308. Without retry, a rate limit or a server error is thrown at once, for the caller to retry
    private suspend fun <T> callFor(
        read: suspend (HttpResponse) -> T,
        accept: (status: Int) -> Boolean = { false },
        retry: Boolean = true,
        setUp: HttpRequestBuilder.() -> Unit,
    ): T {
        var refreshed = false
        var forceRefresh = false
        var retries = 0
        while (true) {
            val token = auth.accessToken(forceRefresh) ?: throw DriveException.Unauthorized()
            forceRefresh = false
            // Read inside the call, where its body still streams: a file is not held whole
            var success: Result<T>? = null
            val (status, body, retryAfterMillis) = try {
                http.prepareRequest {
                    setUp() // not build(), which is HttpRequestBuilder's own
                    header(HttpHeaders.Authorization, "Bearer $token")
                }.execute { response ->
                    if (response.status.value in 200..299 || accept(response.status.value)) {
                        success = Result.success(read(response))
                        Triple(response.status.value, "", null)
                    } else {
                        val retryAfter = response.headers[HttpHeaders.RetryAfter]
                            ?.trim()
                            ?.toLongOrNull()
                            ?.let { (it * 1000L).coerceIn(1_000L, 60_000L) }
                        Triple(response.status.value, response.bodyAsText(), retryAfter)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                throw DriveException.Offline()
            }
            success?.let { return it.getOrThrow() }
            when {
                status == 401 && !refreshed -> {
                    refreshed = true
                    forceRefresh = true
                }
                status == 401 -> throw DriveException.Unauthorized()
                else -> {
                    val error = DriveException.Http(status, reasonOf(body), retryAfterMillis)
                    if (!retry || !(error.isRateLimit || status >= 500) || retries >= MAX_RETRIES) throw error
                    // 1, 2, 4, 8 then 16 seconds, and up to one more so that two devices do not meet again;
                    // honor Google's Retry-After header when larger.
                    val backoff = (1000L shl retries) + Random.nextLong(1000)
                    pause(maxOf(backoff, retryAfterMillis ?: 0L))
                    retries++
                }
            }
        }
    }

    private fun metadata(name: String, appProperties: Map<String, String>, more: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): JsonObject {
        return buildJsonObject {
            put("name", name)
            put("appProperties", buildJsonObject { appProperties.forEach { (key, value) -> put(key, value) } })
            more()
        }
    }

    // Drive's multipart upload: the metadata, then the text
    private fun multipart(metadata: JsonObject, content: String, mimeType: String): TextContent {
        val boundary = "noteelus-${Uuid.random()}"
        val type = if (mimeType == NOTE_MIME_TYPE || mimeType == "text/html") "$mimeType; charset=UTF-8" else mimeType
        val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n" +
            "--$boundary\r\nContent-Type: $type\r\n\r\n$content\r\n--$boundary--"
        return TextContent(body, ContentType.parse("multipart/related; boundary=$boundary"))
    }

    private fun parse(body: String): DriveFile = json.decodeFromString<FileJson>(body).toDriveFile()

    private fun reasonOf(body: String): String? {
        return try {
            json.decodeFromString<ErrorJson>(body).error.errors.firstOrNull()?.reason
        } catch (_: Exception) {
            null
        }
    }
}

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private data class FileJson(
    val id: String,
    val name: String = "",
    val parents: List<String> = emptyList(),
    val trashed: Boolean = false,
    val headRevisionId: String? = null,
    val md5Checksum: String? = null,
    val version: String? = null,
    val modifiedTime: String? = null,
    val createdTime: String? = null,
    val appProperties: Map<String, String> = emptyMap(),
    val size: String? = null, // Drive writes its int64 as a string
    val thumbnailLink: String? = null,
) {
    fun toDriveFile() = DriveFile(
        id = id,
        name = name,
        parents = parents,
        trashed = trashed,
        // A folder has no content revision, and none is needed
        revision = headRevisionId ?: md5Checksum ?: version.orEmpty(),
        modifiedTime = modifiedTime?.let(Instant::parse) ?: Instant.fromEpochMilliseconds(0),
        createdTime = createdTime?.let(Instant::parse) ?: Instant.fromEpochMilliseconds(0),
        appProperties = appProperties,
        size = size?.toLongOrNull(),
        version = version.orEmpty(),
        md5Checksum = md5Checksum.orEmpty(),
        thumbnailLink = thumbnailLink,
    )
}

private sealed interface UploadStep {
    class Done(val file: DriveFile) : UploadStep
    class Received(val bytes: Long) : UploadStep
}

@Serializable
private data class FileListJson(val files: List<FileJson> = emptyList(), val nextPageToken: String? = null)

@Serializable
private data class ErrorJson(val error: ErrorBodyJson)

@Serializable
private data class ErrorBodyJson(val errors: List<ErrorReasonJson> = emptyList())

@Serializable
private data class ErrorReasonJson(val reason: String? = null)

@Serializable
private data class AboutQuotaJson(val storageQuota: StorageQuotaJson? = null)

@Serializable
private data class StorageQuotaJson(
    val usage: String? = null,
    val limit: String? = null,
)

@Serializable
private data class PermissionJson(
    val id: String = "",
    val type: String = "",
    val role: String = "",
)

@Serializable
private data class PermissionListJson(
    val permissions: List<PermissionJson> = emptyList(),
)

@Serializable
private data class StartPageTokenJson(val startPageToken: String = "")

@Serializable
private data class ChangeJson(
    val fileId: String = "",
    val removed: Boolean = false,
    val file: FileJson? = null,
)

@Serializable
private data class ChangeListJson(
    val changes: List<ChangeJson> = emptyList(),
    val nextPageToken: String? = null,
    val newStartPageToken: String? = null,
)

// A text sent over one another device sent since the listing would be lost: the next sync
// sees both changes instead
suspend fun DriveClient.changedSinceTheListing(remote: DriveFile): Boolean {
    val now = revision(remote.id)
    return now != null && now != remote.revision
}
